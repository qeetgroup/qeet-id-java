package com.qeetgroup.qeetid.jwt;

import com.fasterxml.jackson.databind.JsonNode;
import com.qeetgroup.qeetid.exception.TokenVerificationException;
import com.qeetgroup.qeetid.exception.TokenVerificationException.Reason;
import com.qeetgroup.qeetid.internal.Json;
import java.io.IOException;
import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.AlgorithmParameters;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPublicKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.locks.ReentrantLock;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * Verifies Qeet ID access tokens locally, against the issuer's published signing keys (JWKS), with
 * the JDK's own cryptography: no network call per token once the keys are cached. Build one per
 * process and share it: it is thread-safe.
 *
 * <pre>{@code
 * TokenVerifier verifier = TokenVerifier.builder()
 *     .discovery(Discovery.fetch(QeetID.DEFAULT_BASE_URL))   // issuer and JWKS URI
 *     .audience("https://api.brightleaffoods.in")
 *     .organizationIds(organizationId)                        // your organization's ID
 *     .build();
 * AccessTokenClaims claims = verifier.verify(bearerToken);    // throws TokenVerificationException
 * }</pre>
 *
 * <p>Every organization's tokens share one issuer, so pass {@link Builder#organizationIds}: without
 * it, another organization's token is accepted.
 *
 * <p>It accepts ES256 and RS256 (with keys of 2048 bits or more), and with {@link
 * Builder#postQuantum()} ML-DSA-65 and ML-DSA-87 (FIPS 204, RFC 9964) too, each key only in its own
 * algorithm, so {@code none}, HMAC and algorithm confusion are refused. ML-DSA needs a Java runtime
 * that has it: JDK 24 or later, or a registered provider such as Bouncy Castle. It needs a known
 * {@code kid}; it checks the signature, {@code iss}, {@code aud}, {@code exp}, {@code nbf}, {@code
 * iat} and, with {@link Builder#organizationIds}, {@code organization_id}, with a clock leeway (30
 * seconds by default). Keys are cached for the key set's {@code Cache-Control: max-age}, held
 * between 30 seconds and an hour (five minutes when it has none); a token naming an unknown {@code
 * kid} refetches them at most every 30 seconds, so made-up kids can't flood the issuer. If a
 * refresh fails, the keys already held keep verifying until they are an hour old.
 *
 * <p>A token verified offline stays valid until it expires (minutes), even if its session was
 * revoked meanwhile. Where revocation must take effect at once, introspect instead ({@code
 * qeetId.oauth().introspect}).
 */
public final class TokenVerifier {
  /** The default leeway for clock differences when checking times. */
  public static final Duration DEFAULT_CLOCK_SKEW = Duration.ofSeconds(30);

  static final Duration CACHE_TTL = Duration.ofMinutes(5);
  static final Duration MAX_CACHE_TTL = Duration.ofHours(1);
  static final Duration REFRESH_COOLDOWN = Duration.ofSeconds(30);
  private static final Duration JWKS_TIMEOUT = Duration.ofSeconds(10);
  private static final int MAX_TOKEN_LENGTH = 16 * 1024;
  private static final Pattern BASE64URL = Pattern.compile("[A-Za-z0-9_-]*");
  private static final Pattern DIGITS = Pattern.compile("[0-9]+");

  /** The classical algorithms, always accepted. */
  private static final Set<String> CLASSICAL = Set.of("ES256", "RS256");

  /** The length of each ML-DSA signature in bytes (FIPS 204). */
  private static final Map<String, Integer> MLDSA_SIGNATURE_BYTES =
      Map.of("ML-DSA-65", 3309, "ML-DSA-87", 4627);

  /** The smallest RSA key accepted (RFC 7518 section 3.3). */
  private static final int MIN_RSA_BITS = 2048;

  /** The length of each ML-DSA public key in bytes (FIPS 204). */
  private static final Map<String, Integer> MLDSA_KEY_BYTES =
      Map.of("ML-DSA-65", 1952, "ML-DSA-87", 2592);

  /**
   * The DER that comes before an ML-DSA public key in its SubjectPublicKeyInfo (RFC 9881): the
   * algorithm's OID, 2.16.840.1.101.3.4.3.18 or .19, and the BIT STRING's header.
   */
  private static final Map<String, byte[]> MLDSA_SPKI_PREFIX =
      Map.of(
          "ML-DSA-65", hex("308207b2300b0609608648016503040312038207a100"),
          "ML-DSA-87", hex("30820a32300b060960864801650304031303820a2100"));

  /** A published key, the one algorithm it verifies, and the length of its signatures. */
  private record VerificationKey(String alg, PublicKey key, int signatureBytes) {}

  private final String issuer;
  private final List<String> audiences;

  /** The organizations a token may be issued in; empty when any may. */
  private final List<String> organizationIds;

  private final URI jwksUri;
  private final @Nullable URI classicJwksUri;

  /** Whether the discovery document had no {@code pq_jwks_uri}: post-quantum is off there. */
  private final boolean noPqKeySet;

  private final boolean postQuantum;
  private final Duration clockSkew;
  private final HttpClient httpClient;
  private final Clock clock;

  private final ReentrantLock lock = new ReentrantLock();
  private volatile Map<String, VerificationKey> keys = Map.of();

  /** Kids of published ML-DSA keys this runtime can't use, and their algorithm. */
  private volatile Map<String, String> unsupported = Map.of();

  /** Whether the post-quantum key set last answered 404: the issuer has post-quantum tokens off. */
  private volatile boolean postQuantumOff;

  private volatile @Nullable Instant fetchedAt;
  private volatile Duration ttl = CACHE_TTL;
  private volatile @Nullable Instant lastAttempt;

  private TokenVerifier(Builder builder, String issuer, URI jwksUri, @Nullable URI classicJwksUri) {
    this.issuer = issuer;
    this.audiences = List.copyOf(builder.audiences);
    this.organizationIds = builder.organizationIds;
    this.jwksUri = jwksUri;
    this.classicJwksUri = classicJwksUri;
    this.noPqKeySet = builder.discovered && builder.pqJwksUri == null;
    this.postQuantum = builder.postQuantum;
    this.clockSkew = builder.clockSkew;
    HttpClient client = builder.httpClient;
    this.httpClient =
        client != null
            ? client
            : HttpClient.newBuilder()
                .connectTimeout(JWKS_TIMEOUT)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    this.clock = builder.clock;
  }

  /**
   * Starts building a verifier.
   *
   * @return a builder
   */
  public static Builder builder() {
    return new Builder();
  }

  /**
   * The issuer tokens must carry.
   *
   * @return the issuer
   */
  public String issuer() {
    return issuer;
  }

  /**
   * The audiences a token may be issued for; it must name at least one.
   *
   * @return the audiences
   */
  public List<String> audiences() {
    return audiences;
  }

  /**
   * The organizations a token may be issued in ({@code organization_id}); empty when the verifier
   * was built without {@link Builder#organizationIds}, and any organization's token passes.
   *
   * @return the organization IDs
   */
  public List<String> organizationIds() {
    return organizationIds;
  }

  /**
   * Where the signing keys are fetched from.
   *
   * @return the JWKS URI
   */
  public URI jwksUri() {
    return jwksUri;
  }

  /**
   * Verifies a token and returns its claims.
   *
   * @param token the access token, without {@code Bearer }
   * @return the claims
   * @throws TokenVerificationException when the token is not one to accept
   */
  public AccessTokenClaims verify(String token) {
    if (token.length() > MAX_TOKEN_LENGTH) {
      throw malformed();
    }
    String[] parts = token.split("\\.", -1);
    if (parts.length != 3) {
      throw malformed();
    }
    JsonNode header = json(parts[0]);
    String alg = header.path("alg").asText("");
    boolean mlDsa = MLDSA_SIGNATURE_BYTES.containsKey(alg);
    if (!CLASSICAL.contains(alg) && !mlDsa) {
      throw new TokenVerificationException(
          Reason.UNSUPPORTED_ALGORITHM,
          postQuantum
              ? "Only ES256, RS256, ML-DSA-65 and ML-DSA-87 tokens are accepted."
              : "Only ES256 and RS256 tokens are accepted.");
    }
    if (mlDsa && !postQuantum) {
      throw new TokenVerificationException(
          Reason.UNSUPPORTED_ALGORITHM, "ML-DSA tokens are accepted only with postQuantum().");
    }
    if (mlDsa && noPqKeySet) {
      throw new TokenVerificationException(
          Reason.UNSUPPORTED_ALGORITHM, "The issuer has post-quantum tokens off.");
    }
    if (header.has("crit")) {
      throw new TokenVerificationException(
          Reason.MALFORMED_TOKEN,
          "The token has critical header parameters this verifier doesn't understand.");
    }
    JsonNode kid = header.get("kid");
    if (kid == null || !kid.isTextual() || kid.asText().isEmpty()) {
      throw new TokenVerificationException(
          Reason.UNKNOWN_KEY, "The token names no signing key (kid).");
    }
    VerificationKey key = key(kid.asText(), alg);
    if (!key.alg().equals(alg)) {
      throw new TokenVerificationException(
          Reason.UNSUPPORTED_ALGORITHM, "The token isn't signed with its key's algorithm.");
    }
    byte[] signature = decode(parts[2]);
    if (signature.length != key.signatureBytes()
        || !signatureValid(key, parts[0] + "." + parts[1], signature)) {
      throw new TokenVerificationException(
          Reason.INVALID_SIGNATURE, "The token's signature is not valid.");
    }

    JsonNode payload = json(parts[1]);
    JsonNode exp = payload.get("exp");
    if (exp == null || !exp.isNumber()) {
      throw new TokenVerificationException(
          Reason.MALFORMED_TOKEN, "The token has no expiry (exp).");
    }
    Instant now = clock.instant();
    if (!now.minus(clockSkew).isBefore(Instant.ofEpochSecond(exp.asLong()))) {
      throw new TokenVerificationException(Reason.TOKEN_EXPIRED, "The token has expired.");
    }
    JsonNode nbf = payload.get("nbf");
    if (nbf != null
        && nbf.isNumber()
        && now.plus(clockSkew).isBefore(Instant.ofEpochSecond(nbf.asLong()))) {
      throw new TokenVerificationException(
          Reason.TOKEN_NOT_YET_VALID, "The token is not valid yet (nbf).");
    }
    JsonNode iat = payload.get("iat");
    if (iat != null
        && iat.isNumber()
        && now.plus(clockSkew).isBefore(Instant.ofEpochSecond(iat.asLong()))) {
      throw new TokenVerificationException(
          Reason.TOKEN_NOT_YET_VALID, "The token was issued in the future (iat).");
    }
    if (!issuer.equals(payload.path("iss").asText(null))) {
      throw new TokenVerificationException(
          Reason.INVALID_ISSUER, "The token was issued by another issuer.");
    }
    if (!audienceMatches(payload.get("aud"))) {
      throw new TokenVerificationException(
          Reason.INVALID_AUDIENCE, "The token was not issued for this audience.");
    }
    JsonNode organization = payload.get("organization_id");
    if (!organizationIds.isEmpty()
        && (organization == null
            || !organization.isTextual()
            || !organizationIds.contains(organization.asText()))) {
      throw new TokenVerificationException(
          Reason.INVALID_ORGANIZATION, "The token was issued in another organization.");
    }
    if (!payload.path("sub").isTextual()) {
      throw new TokenVerificationException(
          Reason.MALFORMED_TOKEN, "The token has no subject (sub).");
    }
    @SuppressWarnings("unchecked")
    Map<String, Object> claims = Json.mapper().convertValue(payload, LinkedHashMap.class);
    return new AccessTokenClaims(claims);
  }

  @Override
  public String toString() {
    return "TokenVerifier[issuer="
        + issuer
        + ", audiences="
        + audiences
        + ", organizationIds="
        + organizationIds
        + ", jwksUri="
        + jwksUri
        + ", postQuantum="
        + postQuantum
        + "]";
  }

  private boolean audienceMatches(@Nullable JsonNode aud) {
    if (aud == null) {
      return false;
    }
    if (aud.isTextual()) {
      return audiences.contains(aud.asText());
    }
    if (aud.isArray()) {
      for (JsonNode one : aud) {
        if (one.isTextual() && audiences.contains(one.asText())) {
          return true;
        }
      }
    }
    return false;
  }

  private VerificationKey key(String kid, String alg) {
    Instant fetched = fetchedAt;
    if ((fetched == null || !clock.instant().isBefore(fetched.plus(ttl))) && !coolingDown()) {
      refresh(true);
    }
    if (!fresh(MAX_CACHE_TTL)) {
      throw unavailable(null); // never fetched, or the keys held are too old to trust
    }
    VerificationKey key = keys.get(kid);
    if (key == null && !coolingDown()) {
      // A key rotated in since the last fetch: fetch again, at most once per cooldown.
      refresh(false);
      key = keys.get(kid);
    }
    if (key == null) {
      String unusable = unsupported.get(kid);
      if (unusable != null) {
        throw new TokenVerificationException(
            Reason.UNSUPPORTED_ALGORITHM,
            "This Java runtime can't verify "
                + unusable
                + " (JDK 24 or later can, or a provider such as Bouncy Castle).");
      }
      if (postQuantumOff && MLDSA_SPKI_PREFIX.containsKey(alg)) {
        throw new TokenVerificationException(
            Reason.UNSUPPORTED_ALGORITHM, "The issuer has post-quantum tokens off.");
      }
      throw new TokenVerificationException(
          Reason.UNKNOWN_KEY, "The token's signing key is not among the issuer's keys.");
    }
    return key;
  }

  /** Whether keys are held that were fetched less than {@code age} ago. */
  private boolean fresh(Duration age) {
    Instant fetched = fetchedAt;
    return fetched != null && clock.instant().isBefore(fetched.plus(age));
  }

  /** Whether the keys were last fetched, or a fetch tried, less than the cooldown ago. */
  private boolean coolingDown() {
    Instant attempted = lastAttempt;
    return attempted != null && clock.instant().isBefore(attempted.plus(REFRESH_COOLDOWN));
  }

  /**
   * Fetches the keys; concurrent callers share one attempt. When the keys are merely stale, a
   * failed fetch keeps them.
   */
  private void refresh(boolean expired) {
    Instant attemptedBefore = lastAttempt;
    lock.lock();
    try {
      if (!Objects.equals(lastAttempt, attemptedBefore)) {
        return; // another thread tried while this one waited
      }
      try {
        load();
      } catch (TokenVerificationException e) {
        if (keys.isEmpty() || !expired || !fresh(MAX_CACHE_TTL)) {
          throw e;
        }
        // Keep verifying with the keys already held, for up to an hour after their fetch.
      }
    } finally {
      lock.unlock();
    }
  }

  private void load() {
    lastAttempt = clock.instant();
    JsonNode document;
    Duration maxAge;
    boolean off = false;
    try {
      HttpResponse<byte[]> response = fetch(jwksUri, classicJwksUri != null);
      URI classic = classicJwksUri;
      if (response.statusCode() == 404 && classic != null) {
        // The issuer has post-quantum tokens off: its other keys are in jwks_uri.
        response = fetch(classic, false);
        off = true;
      }
      if (response.statusCode() != 200) {
        throw new IOException("HTTP " + response.statusCode());
      }
      document = Json.mapper().readTree(response.body());
      maxAge = maxAge(response.headers().allValues("Cache-Control"));
    } catch (IOException e) {
      throw unavailable(e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw unavailable(e);
    }
    Map<String, VerificationKey> loaded = new HashMap<>();
    Map<String, String> unusable = new HashMap<>();
    JsonNode list = document == null ? null : document.get("keys");
    if (list != null && list.isArray()) {
      for (JsonNode jwk : list) {
        String kid = jwk.path("kid").asText("");
        String keyAlg = jwk.path("alg").asText("");
        if (postQuantum
            && "AKP".equals(jwk.path("kty").asText())
            && MLDSA_SPKI_PREFIX.containsKey(keyAlg)
            && !kid.isEmpty()
            && (!jwk.has("use") || "sig".equals(jwk.path("use").asText()))) {
          try {
            loaded.put(
                kid,
                new VerificationKey(
                    keyAlg,
                    mldsaKey(keyAlg, jwk.path("pub").asText("")),
                    MLDSA_SIGNATURE_BYTES.getOrDefault(keyAlg, 0)));
          } catch (java.security.NoSuchAlgorithmException e) {
            unusable.put(kid, keyAlg);
          } catch (GeneralSecurityException | IllegalArgumentException e) {
            // A malformed key is skipped; the others still verify.
          }
          continue;
        }
        if ("RSA".equals(jwk.path("kty").asText())
            && !kid.isEmpty()
            && (!jwk.has("use") || "sig".equals(jwk.path("use").asText()))
            && (!jwk.has("alg") || "RS256".equals(keyAlg))) {
          try {
            BigInteger modulus = new BigInteger(1, decodeKeyPart(jwk.path("n").asText("")));
            BigInteger exponent = new BigInteger(1, decodeKeyPart(jwk.path("e").asText("")));
            loaded.put(
                kid,
                new VerificationKey(
                    "RS256", rsaKey(modulus, exponent), (modulus.bitLength() + 7) / 8));
          } catch (GeneralSecurityException | IllegalArgumentException e) {
            // A malformed or short key is skipped; the others still verify.
          }
          continue;
        }
        if (!"EC".equals(jwk.path("kty").asText())
            || !"P-256".equals(jwk.path("crv").asText())
            || kid.isEmpty()
            || (jwk.has("use") && !"sig".equals(jwk.path("use").asText()))
            || (jwk.has("alg") && !"ES256".equals(jwk.path("alg").asText()))) {
          continue;
        }
        try {
          loaded.put(
              kid,
              new VerificationKey(
                  "ES256",
                  ecKey(
                      decodeKeyPart(jwk.path("x").asText("")),
                      decodeKeyPart(jwk.path("y").asText(""))),
                  64));
        } catch (GeneralSecurityException | IllegalArgumentException e) {
          // A malformed key is skipped; the others still verify.
        }
      }
    }
    keys = Map.copyOf(loaded);
    unsupported = Map.copyOf(unusable);
    postQuantumOff = off;
    ttl = maxAge;
    fetchedAt = clock.instant();
  }

  /** Fetches a key set; with {@code sameOrigin}, a redirect off its origin is refused. */
  private HttpResponse<byte[]> fetch(URI uri, boolean sameOrigin)
      throws IOException, InterruptedException {
    HttpRequest request =
        HttpRequest.newBuilder(uri)
            .timeout(JWKS_TIMEOUT)
            .header("Accept", "application/json")
            .GET()
            .build();
    HttpResponse<byte[]> response =
        httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
    if (!redirectAllowed(uri, response.uri(), sameOrigin)) {
      throw new IOException("The key set was redirected to " + response.uri());
    }
    return response;
  }

  /**
   * Whether a response to {@code requested} may be trusted from {@code landed}, where an HTTP
   * client that follows redirects took it: never from plain http after https, nor from a URL {@link
   * Builder#checkUri} refuses, and with {@code sameOrigin} only from the same origin.
   */
  static boolean redirectAllowed(URI requested, URI landed, boolean sameOrigin) {
    if (landed.equals(requested)) {
      return true;
    }
    try {
      Builder.checkUri(landed.toString());
    } catch (IllegalArgumentException e) {
      return false;
    }
    if ("https".equalsIgnoreCase(requested.getScheme())
        && !"https".equalsIgnoreCase(landed.getScheme())) {
      return false;
    }
    return !sameOrigin || Builder.origin(landed).equals(Builder.origin(requested));
  }

  /** How long a key set may be cached: its {@code max-age} held to 30 s–1 h, else five minutes. */
  static Duration maxAge(List<String> cacheControl) {
    long seconds = -1;
    for (String value : String.join(",", cacheControl).toLowerCase(Locale.ROOT).split(",", -1)) {
      String directive = value.trim();
      if (directive.equals("no-store") || directive.equals("no-cache")) {
        return REFRESH_COOLDOWN;
      }
      if (seconds < 0 && directive.startsWith("max-age=")) {
        String number = directive.substring("max-age=".length()).replaceAll("^\"|\"$", "");
        if (DIGITS.matcher(number).matches()) {
          seconds = number.length() > 9 ? Long.MAX_VALUE : Long.parseLong(number);
        }
      }
    }
    if (seconds < 0) {
      return CACHE_TTL;
    }
    return Duration.ofSeconds(
        Math.max(REFRESH_COOLDOWN.toSeconds(), Math.min(seconds, MAX_CACHE_TTL.toSeconds())));
  }

  private static TokenVerificationException unavailable(@Nullable Exception cause) {
    return new TokenVerificationException(
        Reason.JWKS_UNAVAILABLE, "The issuer's signing keys could not be fetched.", cause);
  }

  private static PublicKey ecKey(byte[] x, byte[] y) throws GeneralSecurityException {
    if (x.length != 32 || y.length != 32) {
      throw new GeneralSecurityException("not a P-256 point");
    }
    AlgorithmParameters parameters = AlgorithmParameters.getInstance("EC");
    parameters.init(new ECGenParameterSpec("secp256r1"));
    ECParameterSpec spec = parameters.getParameterSpec(ECParameterSpec.class);
    ECPoint point = new ECPoint(new BigInteger(1, x), new BigInteger(1, y));
    return KeyFactory.getInstance("EC").generatePublic(new ECPublicKeySpec(point, spec));
  }

  private static PublicKey rsaKey(BigInteger modulus, BigInteger exponent)
      throws GeneralSecurityException {
    if (modulus.bitLength() < MIN_RSA_BITS || exponent.signum() <= 0) {
      throw new GeneralSecurityException("not an RSA key of 2048 bits or more");
    }
    return KeyFactory.getInstance("RSA").generatePublic(new RSAPublicKeySpec(modulus, exponent));
  }

  /**
   * An ML-DSA public key from its RFC 9964 {@code pub}, through whichever provider has ML-DSA.
   *
   * @throws java.security.NoSuchAlgorithmException on a runtime without ML-DSA
   */
  private static PublicKey mldsaKey(String alg, String pub) throws GeneralSecurityException {
    byte[] raw = decodeKeyPart(pub);
    byte[] prefix = MLDSA_SPKI_PREFIX.get(alg);
    Integer size = MLDSA_KEY_BYTES.get(alg);
    if (prefix == null || size == null || raw.length != size) {
      throw new java.security.InvalidKeyException("not an " + alg + " public key");
    }
    byte[] spki = new byte[prefix.length + raw.length];
    System.arraycopy(prefix, 0, spki, 0, prefix.length);
    System.arraycopy(raw, 0, spki, prefix.length, raw.length);
    return KeyFactory.getInstance(alg).generatePublic(new X509EncodedKeySpec(spki));
  }

  private static byte[] hex(String value) {
    byte[] out = new byte[value.length() / 2];
    for (int i = 0; i < out.length; i++) {
      out[i] = (byte) Integer.parseInt(value.substring(2 * i, 2 * i + 2), 16);
    }
    return out;
  }

  private static boolean signatureValid(
      VerificationKey key, String signingInput, byte[] signature) {
    try {
      // JOSE ES256 signatures are R || S (RFC 7518 3.4); ML-DSA is pure, empty context (RFC 9964).
      Signature verifier =
          Signature.getInstance(
              switch (key.alg()) {
                case "ES256" -> "SHA256withECDSAinP1363Format";
                case "RS256" -> "SHA256withRSA";
                default -> key.alg();
              });
      verifier.initVerify(key.key());
      verifier.update(signingInput.getBytes(StandardCharsets.US_ASCII));
      return verifier.verify(signature);
    } catch (GeneralSecurityException e) {
      return false;
    }
  }

  private static byte[] decodeKeyPart(String part) {
    if (!BASE64URL.matcher(part).matches()) {
      throw new IllegalArgumentException("not base64url");
    }
    return Base64.getUrlDecoder().decode(part);
  }

  private static byte[] decode(String segment) {
    if (!BASE64URL.matcher(segment).matches()) {
      throw malformed();
    }
    try {
      return Base64.getUrlDecoder().decode(segment);
    } catch (IllegalArgumentException e) {
      throw malformed();
    }
  }

  private static JsonNode json(String segment) {
    try {
      JsonNode node = Json.mapper().readTree(decode(segment));
      if (node != null && node.isObject()) {
        return node;
      }
    } catch (IOException e) {
      // reported below
    }
    throw malformed();
  }

  private static TokenVerificationException malformed() {
    return new TokenVerificationException(Reason.MALFORMED_TOKEN, "The token is not a JWT.");
  }

  /** Builds a {@link TokenVerifier}. */
  public static final class Builder {
    private @Nullable String issuer;
    private final List<String> audiences = new ArrayList<>();
    private List<String> organizationIds = List.of();
    private @Nullable URI jwksUri;
    private @Nullable String pqJwksUri;
    private boolean discovered;
    private boolean postQuantum;
    private Duration clockSkew = DEFAULT_CLOCK_SKEW;
    private @Nullable HttpClient httpClient;
    private Clock clock = Clock.systemUTC();

    private Builder() {}

    /**
     * The issuer tokens must carry in {@code iss}: the discovery document's {@code issuer}.
     * Required.
     *
     * @param issuer the issuer
     * @return this builder
     */
    public Builder issuer(String issuer) {
      Objects.requireNonNull(issuer, "issuer");
      if (issuer.isBlank()) {
        throw new IllegalArgumentException("issuer must not be blank.");
      }
      this.issuer = issuer;
      return this;
    }

    /**
     * An audience a token may be issued for: the platform audience, or your service's RFC 8707
     * resource identifier. At least one is required: without it a token issued for another service
     * would pass. Call it again to accept several.
     *
     * @param audience the audience
     * @return this builder
     */
    public Builder audience(String audience) {
      Objects.requireNonNull(audience, "audience");
      if (audience.isBlank()) {
        throw new IllegalArgumentException("audience must not be blank.");
      }
      audiences.add(audience);
      return this;
    }

    /**
     * The organizations whose tokens are accepted: your organization's ID, or the IDs of the
     * organizations your API serves. A token whose {@code organization_id} is not exactly one of
     * them, or that has none, is refused with {@code INVALID_ORGANIZATION}. Every organization's
     * tokens share one issuer, and tokens asked for without a resource (a service principal's
     * always) share the audience {@code qeet-id}, so without this another organization's token is
     * accepted. A later call replaces an earlier one.
     *
     * @param organizationIds one or more organization IDs
     * @return this builder
     * @throws IllegalArgumentException when no ID is given, or one is blank
     */
    public Builder organizationIds(String... organizationIds) {
      Objects.requireNonNull(organizationIds, "organizationIds");
      if (organizationIds.length == 0) {
        throw new IllegalArgumentException(
            "organizationIds needs your organization's ID, or several.");
      }
      for (String id : organizationIds) {
        Objects.requireNonNull(id, "organizationIds");
        if (id.isBlank()) {
          throw new IllegalArgumentException("organizationIds must not be blank.");
        }
      }
      this.organizationIds = List.of(organizationIds);
      return this;
    }

    /**
     * Where the signing keys are published. Required unless given by {@link
     * #discovery(DiscoveryDocument)}, whose key sets it replaces. Must use https, except for a
     * loopback host.
     *
     * @param jwksUri the JWKS URI
     * @return this builder
     */
    public Builder jwksUri(String jwksUri) {
      this.jwksUri = checkUri(jwksUri);
      this.pqJwksUri = null;
      this.discovered = false;
      return this;
    }

    /**
     * Takes the issuer and the key sets from the discovery document: {@code jwks_uri}, or {@code
     * pq_jwks_uri} with {@link #postQuantum()} when the document has one.
     *
     * @param discovery the document, from {@link Discovery#fetch(String)}
     * @return this builder
     */
    public Builder discovery(DiscoveryDocument discovery) {
      issuer(discovery.issuer());
      jwksUri(discovery.jwksUri());
      this.pqJwksUri = discovery.pqJwksUri();
      this.discovered = true;
      return this;
    }

    /**
     * Verifies the tokens of applications signed with ML-DSA-65 or ML-DSA-87 (FIPS 204, RFC 9964)
     * too, with the keys at the discovery document's {@code pq_jwks_uri}. Where the server has
     * post-quantum tokens off, its document has no {@code pq_jwks_uri}, or that key set answers
     * 404, and ES256 tokens verify from {@code jwks_uri} as before. ML-DSA needs JDK 24 or later,
     * or a registered provider such as Bouncy Castle; elsewhere an ML-DSA token is refused with
     * {@code UNSUPPORTED_ALGORITHM}.
     *
     * @return this builder
     */
    public Builder postQuantum() {
      this.postQuantum = true;
      return this;
    }

    /**
     * The leeway for clock differences when checking {@code exp}, {@code nbf} and {@code iat}.
     * Default 30 seconds.
     *
     * @param clockSkew zero or more
     * @return this builder
     */
    public Builder clockSkew(Duration clockSkew) {
      Objects.requireNonNull(clockSkew, "clockSkew");
      if (clockSkew.isNegative()) {
        throw new IllegalArgumentException("clockSkew must not be negative.");
      }
      this.clockSkew = clockSkew;
      return this;
    }

    /**
     * The HTTP client that fetches the keys. If it follows redirects, a key set that lands on plain
     * http after https is refused, and so is a post-quantum key set that lands off its origin.
     *
     * @param httpClient the client
     * @return this builder
     */
    public Builder httpClient(HttpClient httpClient) {
      this.httpClient = Objects.requireNonNull(httpClient, "httpClient");
      return this;
    }

    /**
     * The clock "now" is read from. For tests.
     *
     * @param clock the clock
     * @return this builder
     */
    public Builder clock(Clock clock) {
      this.clock = Objects.requireNonNull(clock, "clock");
      return this;
    }

    /**
     * Builds the verifier. Makes no network call: the keys are fetched on first use.
     *
     * @return the verifier
     * @throws IllegalStateException when the issuer, an audience or the JWKS URI is missing, or
     *     with {@link #postQuantum()} the discovery document's {@code pq_jwks_uri} isn't an https
     *     URL on its {@code jwks_uri}'s origin
     */
    public TokenVerifier build() {
      String iss = issuer;
      URI uri = jwksUri;
      String pq = pqJwksUri;
      if (iss == null) {
        throw new IllegalStateException("A token verifier needs the issuer.");
      }
      if (audiences.isEmpty()) {
        throw new IllegalStateException(
            "A token verifier needs an audience: without it a token issued for another service would pass.");
      }
      if (uri == null) {
        throw new IllegalStateException(
            "A token verifier needs the JWKS URI, or a discovery document.");
      }
      if (postQuantum && pq != null) {
        return new TokenVerifier(this, iss, pqUri(pq, uri), uri);
      }
      return new TokenVerifier(this, iss, uri, null);
    }

    /** The post-quantum key set, which must be an https URL on the same origin as the other. */
    private static URI pqUri(String pq, URI jwks) {
      try {
        URI uri = checkUri(pq);
        if (origin(uri).equals(origin(jwks))) {
          return uri;
        }
      } catch (IllegalArgumentException e) {
        // reported below
      }
      throw new IllegalStateException(
          "The discovery document's pq_jwks_uri must be an https URL on its jwks_uri's origin.");
    }

    static String origin(URI uri) {
      String scheme = Objects.requireNonNull(uri.getScheme()).toLowerCase(Locale.ROOT);
      int port = uri.getPort() != -1 ? uri.getPort() : "https".equals(scheme) ? 443 : 80;
      return scheme
          + "://"
          + Objects.requireNonNull(uri.getHost()).toLowerCase(Locale.ROOT)
          + ":"
          + port;
    }

    static URI checkUri(String value) {
      URI uri;
      try {
        uri = URI.create(value.trim());
      } catch (IllegalArgumentException e) {
        throw new IllegalArgumentException("Not a URL: " + value, e);
      }
      String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
      String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
      boolean loopback =
          host.equals("localhost")
              || host.endsWith(".localhost")
              || host.startsWith("127.")
              || host.equals("[::1]");
      if (!(scheme.equals("https") || (scheme.equals("http") && loopback)) || host.isEmpty()) {
        throw new IllegalArgumentException(
            "The URL must use https (plain http is allowed only for localhost): " + value);
      }
      return uri;
    }
  }
}
