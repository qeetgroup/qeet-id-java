package com.qeetgroup.qeetid.jwt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.qeetgroup.qeetid.exception.ApiException;
import com.qeetgroup.qeetid.exception.NetworkException;
import com.qeetgroup.qeetid.exception.TokenVerificationException;
import com.qeetgroup.qeetid.exception.TokenVerificationException.Reason;
import com.qeetgroup.qeetid.testing.MockServer;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class TokenVerifierTest {
  static final String ISSUER = "https://api.id.qeet.in";
  static final String AUDIENCE = "https://api.brightleaffoods.in";
  static final Instant NOW = Instant.parse("2026-11-05T10:00:00Z");
  static final String ORGANIZATION = "7d2f9a1c-3b4e-4c5d-8e6f-1a2b3c4d5e6f";
  static final String OTHER_ORGANIZATION = "3e8b1d70-9c2a-4f5e-b6d1-8a7c0e2f4b93";

  /** A clock the test moves. */
  static final class MutableClock extends Clock {
    Instant now = NOW;

    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return now;
    }

    void advance(Duration by) {
      now = now.plus(by);
    }
  }

  private final MockServer server = new MockServer();
  private final MutableClock clock = new MutableClock();
  private final Jwts.Key key1 = Jwts.key("k1");
  private final Jwts.Key key2 = Jwts.key("k2");

  @AfterEach
  void stop() {
    server.close();
  }

  private TokenVerifier verifier() {
    return TokenVerifier.builder()
        .issuer(ISSUER)
        .audience(AUDIENCE)
        .jwksUri(server.url() + "/.well-known/jwks.json")
        .clock(clock)
        .build();
  }

  private Map<String, Object> claims() {
    Map<String, Object> claims = new LinkedHashMap<>();
    claims.put("iss", ISSUER);
    claims.put("sub", "c1d2e3f4-a5b6-4c7d-8e9f-0a1b2c3d4e5f");
    claims.put("aud", List.of(AUDIENCE));
    claims.put("exp", NOW.plusSeconds(600).getEpochSecond());
    claims.put("iat", NOW.minusSeconds(10).getEpochSecond());
    claims.put("nbf", NOW.minusSeconds(10).getEpochSecond());
    claims.put("jti", "jti-1");
    claims.put("user_id", "c1d2e3f4-a5b6-4c7d-8e9f-0a1b2c3d4e5f");
    claims.put("organization_id", ORGANIZATION);
    claims.put("sid", "3f0d9a6c-0d5e-4f2c-9a7b-6e1c9d5a3b84");
    claims.put("scope", "users:read  audit:read");
    return claims;
  }

  private void serveKeys(Jwts.Key... keys) {
    server.enqueue(200, Jwts.jwks(java.util.Arrays.stream(keys).map(Jwts::jwk).toList()));
  }

  private Reason refusal(TokenVerifier verifier, String token) {
    return assertThrows(TokenVerificationException.class, () -> verifier.verify(token)).reason();
  }

  @Test
  void readsADelegationChainFirstActorFirst() {
    serveKeys(key1);
    Map<String, Object> claims = claims();
    claims.put("exchange_depth", 2);
    claims.put(
        "act",
        Map.of(
            "sub", "agent-b",
            "actor_type", "agent",
            "agent_id", "agent-b",
            "act", Map.of("sub", "agent-a", "actor_type", "agent", "agent_id", "agent-a")));
    AccessTokenClaims verified = verifier().verify(Jwts.token(key1, Map.of(), claims));
    assertTrue(verified.delegated());
    assertEquals(
        List.of(
            new DelegationActor("agent-a", "agent", "agent-a"),
            new DelegationActor("agent-b", "agent", "agent-b")),
        verified.delegationChain());
    assertEquals("agent-b", verified.actor());
  }

  @Test
  void aPersonsOwnTokenHasNoChain() {
    serveKeys(key1);
    AccessTokenClaims verified = verifier().verify(Jwts.token(key1, Map.of(), claims()));
    assertFalse(verified.delegated());
    assertTrue(verified.delegationChain().isEmpty());
  }

  @Test
  void verifiesATokenAndReadsItsClaims() {
    serveKeys(key1);
    Map<String, Object> claims = claims();
    claims.put("actor_type", "agent");
    claims.put("agent_id", "agt_1");
    claims.put("act", Map.of("sub", "svc_7"));
    claims.put("client_id", "app_1");
    claims.put("exchange_depth", 1);
    claims.put("claims", Map.of("plan", "pro"));
    AccessTokenClaims verified = verifier().verify(Jwts.token(key1, Map.of(), claims));
    assertEquals(ISSUER, verified.issuer());
    assertEquals("c1d2e3f4-a5b6-4c7d-8e9f-0a1b2c3d4e5f", verified.subject());
    assertEquals(List.of(AUDIENCE), verified.audience());
    assertEquals(NOW.plusSeconds(600), verified.expiresAt());
    assertEquals(NOW.minusSeconds(10), verified.issuedAt());
    assertEquals(NOW.minusSeconds(10), verified.notBefore());
    assertEquals("jti-1", verified.jwtId());
    assertEquals("7d2f9a1c-3b4e-4c5d-8e6f-1a2b3c4d5e6f", verified.organizationId());
    assertEquals("c1d2e3f4-a5b6-4c7d-8e9f-0a1b2c3d4e5f", verified.userId());
    assertEquals("3f0d9a6c-0d5e-4f2c-9a7b-6e1c9d5a3b84", verified.sessionId());
    assertEquals(Set.of("users:read", "audit:read"), verified.scopes());
    assertTrue(verified.hasScope("audit:read"));
    assertFalse(verified.hasScope("users:write"));
    assertEquals("agent", verified.actorType());
    assertEquals("agt_1", verified.agentId());
    assertEquals("svc_7", verified.actor());
    assertEquals("app_1", verified.clientId());
    assertEquals(1, verified.exchangeDepth());
    assertEquals(Map.of("plan", "pro"), verified.customClaims());
    assertFalse(verified.testOrganization());
    assertEquals("GET", server.onlyRequest().method());
    assertEquals("/.well-known/jwks.json", server.onlyRequest().path());
  }

  @Test
  void readsTheTestOrganizationClaim() {
    serveKeys(key1);
    Map<String, Object> claims = claims();
    claims.put("test_organization", true);
    assertTrue(verifier().verify(Jwts.token(key1, Map.of(), claims)).testOrganization());
  }

  @Test
  void acceptsASingleStringAudienceAndAnyConfiguredAudience() {
    serveKeys(key1);
    TokenVerifier verifier =
        TokenVerifier.builder()
            .issuer(ISSUER)
            .audience("other")
            .audience(AUDIENCE)
            .jwksUri(server.url() + "/jwks")
            .clock(clock)
            .build();
    Map<String, Object> claims = claims();
    claims.put("aud", AUDIENCE);
    AccessTokenClaims verified = verifier.verify(Jwts.token(key1, Map.of(), claims));
    assertEquals(List.of(AUDIENCE), verified.audience());
    assertNull(verified.actorType());
    assertEquals(0, verified.exchangeDepth());
    assertEquals(Map.of(), verified.customClaims());
  }

  @Test
  void refusesTheWrongIssuerOrAudience() {
    serveKeys(key1);
    TokenVerifier verifier = verifier();
    Map<String, Object> wrongIssuer = claims();
    wrongIssuer.put("iss", "https://evil.example");
    assertEquals(Reason.INVALID_ISSUER, refusal(verifier, Jwts.token(key1, Map.of(), wrongIssuer)));
    Map<String, Object> wrongAudience = claims();
    wrongAudience.put("aud", List.of("https://other.example"));
    assertEquals(
        Reason.INVALID_AUDIENCE, refusal(verifier, Jwts.token(key1, Map.of(), wrongAudience)));
    Map<String, Object> noAudience = claims();
    noAudience.remove("aud");
    assertEquals(
        Reason.INVALID_AUDIENCE, refusal(verifier, Jwts.token(key1, Map.of(), noAudience)));
    Map<String, Object> noSubject = claims();
    noSubject.remove("sub");
    assertEquals(Reason.MALFORMED_TOKEN, refusal(verifier, Jwts.token(key1, Map.of(), noSubject)));
  }

  // Organizations: every organization's tokens share the issuer.

  private TokenVerifier.Builder builderFor(String audience) {
    return TokenVerifier.builder()
        .issuer(ISSUER)
        .audience(audience)
        .jwksUri(server.url() + "/.well-known/jwks.json")
        .clock(clock);
  }

  /** A token whose {@code organization_id} is {@code organization}, JSON null included. */
  private String tokenIn(@Nullable Object organization) {
    Map<String, Object> claims = claims();
    claims.put("organization_id", organization);
    return Jwts.token(key1, Map.of(), claims);
  }

  private String tokenWithoutOrganization() {
    Map<String, Object> claims = claims();
    claims.remove("organization_id");
    return Jwts.token(key1, Map.of(), claims);
  }

  @Test
  void refusesATokenIssuedInAnotherOrganization() {
    serveKeys(key1);
    TokenVerifier verifier = builderFor(AUDIENCE).organizationIds(ORGANIZATION).build();
    assertEquals(List.of(ORGANIZATION), verifier.organizationIds());
    assertEquals(ORGANIZATION, verifier.verify(tokenIn(ORGANIZATION)).organizationId());

    TokenVerificationException refused =
        assertThrows(
            TokenVerificationException.class, () -> verifier.verify(tokenIn(OTHER_ORGANIZATION)));
    assertEquals(Reason.INVALID_ORGANIZATION, refused.reason());
    assertEquals("invalid_organization", refused.code());
    assertEquals("The token was issued in another organization.", refused.getMessage());
    assertEquals(Reason.INVALID_ORGANIZATION, refusal(verifier, tokenWithoutOrganization()));
    assertEquals(Reason.INVALID_ORGANIZATION, refusal(verifier, tokenIn(null)));
    assertEquals(Reason.INVALID_ORGANIZATION, refusal(verifier, tokenIn("")));
    assertEquals(Reason.INVALID_ORGANIZATION, refusal(verifier, tokenIn(List.of(ORGANIZATION))));
    assertEquals(
        Reason.INVALID_ORGANIZATION,
        refusal(verifier, tokenIn(ORGANIZATION.toUpperCase(Locale.ROOT))));

    // Checked after the audience: a token for another service is still INVALID_AUDIENCE.
    Map<String, Object> elsewhere = claims();
    elsewhere.put("aud", List.of("https://other.example"));
    elsewhere.put("organization_id", OTHER_ORGANIZATION);
    assertEquals(Reason.INVALID_AUDIENCE, refusal(verifier, Jwts.token(key1, Map.of(), elsewhere)));
  }

  @Test
  void refusesAnotherOrganizationsServicePrincipalOnThePlatformAudience() {
    serveKeys(key1);
    TokenVerifier verifier = builderFor("qeet-id").organizationIds(ORGANIZATION).build();
    Map<String, Object> service = claims();
    service.put("aud", "qeet-id");
    service.put("sub", "5b8e2c1d-7f3a-4e6b-9c0d-2a4f6e8b1c3d");
    service.put("actor_type", "service");
    service.remove("user_id");
    service.remove("sid");
    verifier.verify(Jwts.token(key1, Map.of(), service));
    service.put("organization_id", OTHER_ORGANIZATION);
    assertEquals(
        Reason.INVALID_ORGANIZATION, refusal(verifier, Jwts.token(key1, Map.of(), service)));
  }

  @Test
  void acceptsEachOfSeveralOrganizationsAndAnyWithoutTheCheck() {
    serveKeys(key1);
    TokenVerifier several =
        builderFor(AUDIENCE).organizationIds(ORGANIZATION, OTHER_ORGANIZATION).build();
    assertEquals(List.of(ORGANIZATION, OTHER_ORGANIZATION), several.organizationIds());
    several.verify(tokenIn(ORGANIZATION));
    several.verify(tokenIn(OTHER_ORGANIZATION));
    assertEquals(
        Reason.INVALID_ORGANIZATION,
        refusal(several, tokenIn("9a0b1c2d-3e4f-4a5b-8c6d-7e8f9a0b1c2d")));

    serveKeys(key1);
    TokenVerifier replaced =
        builderFor(AUDIENCE)
            .organizationIds(ORGANIZATION)
            .organizationIds(OTHER_ORGANIZATION)
            .build();
    assertEquals(List.of(OTHER_ORGANIZATION), replaced.organizationIds());
    replaced.verify(tokenIn(OTHER_ORGANIZATION));
    assertEquals(Reason.INVALID_ORGANIZATION, refusal(replaced, tokenIn(ORGANIZATION)));

    serveKeys(key1);
    TokenVerifier any = builderFor(AUDIENCE).build();
    assertEquals(List.of(), any.organizationIds());
    any.verify(tokenIn(OTHER_ORGANIZATION));
    any.verify(tokenWithoutOrganization());
  }

  @Test
  void refusesAnInvalidOrganizationConfiguration() {
    TokenVerifier.Builder builder = builderFor(AUDIENCE);
    assertThrows(IllegalArgumentException.class, () -> builder.organizationIds());
    assertThrows(IllegalArgumentException.class, () -> builder.organizationIds(""));
    assertThrows(IllegalArgumentException.class, () -> builder.organizationIds(" "));
    assertThrows(IllegalArgumentException.class, () -> builder.organizationIds(ORGANIZATION, ""));
    assertThrows(NullPointerException.class, () -> builder.organizationIds((String[]) null));
    assertThrows(NullPointerException.class, () -> builder.organizationIds(ORGANIZATION, null));
    assertEquals(List.of(), builder.build().organizationIds(), "a refused call changes nothing");
  }

  @Test
  void checksTimesWithTheClockSkew() {
    serveKeys(key1);
    TokenVerifier verifier = verifier();
    Map<String, Object> expired = claims();
    expired.put("exp", NOW.minusSeconds(31).getEpochSecond());
    assertEquals(Reason.TOKEN_EXPIRED, refusal(verifier, Jwts.token(key1, Map.of(), expired)));
    Map<String, Object> justExpired = claims();
    justExpired.put("exp", NOW.minusSeconds(29).getEpochSecond());
    verifier.verify(Jwts.token(key1, Map.of(), justExpired));
    Map<String, Object> early = claims();
    early.put("nbf", NOW.plusSeconds(31).getEpochSecond());
    assertEquals(Reason.TOKEN_NOT_YET_VALID, refusal(verifier, Jwts.token(key1, Map.of(), early)));
    Map<String, Object> future = claims();
    future.put("iat", NOW.plusSeconds(120).getEpochSecond());
    assertEquals(Reason.TOKEN_NOT_YET_VALID, refusal(verifier, Jwts.token(key1, Map.of(), future)));
    Map<String, Object> noExpiry = claims();
    noExpiry.remove("exp");
    assertEquals(Reason.MALFORMED_TOKEN, refusal(verifier, Jwts.token(key1, Map.of(), noExpiry)));
    TokenVerifier strict =
        TokenVerifier.builder()
            .issuer(ISSUER)
            .audience(AUDIENCE)
            .jwksUri(server.url() + "/jwks")
            .clockSkew(Duration.ZERO)
            .clock(clock)
            .build();
    serveKeys(key1);
    assertEquals(Reason.TOKEN_EXPIRED, refusal(strict, Jwts.token(key1, Map.of(), justExpired)));
  }

  @Test
  void refusesOtherAlgorithmsAKidlessTokenAndCriticalHeaders() {
    serveKeys(key1);
    TokenVerifier verifier = verifier();
    for (String alg : new String[] {"none", "HS256", "RS256", "ES384", "es256"}) {
      assertEquals(
          Reason.UNSUPPORTED_ALGORITHM,
          refusal(verifier, Jwts.token(key1, Map.of("alg", alg), claims())),
          alg);
    }
    Map<String, Object> noKid = new LinkedHashMap<>();
    noKid.put("kid", "");
    assertEquals(Reason.UNKNOWN_KEY, refusal(verifier, Jwts.token(key1, noKid, claims())));
    assertEquals(
        Reason.MALFORMED_TOKEN,
        refusal(verifier, Jwts.token(key1, Map.of("crit", List.of("exp")), claims())));
  }

  @Test
  void refusesMalformedTokensAndForgedSignatures() {
    serveKeys(key1);
    TokenVerifier verifier = verifier();
    for (String bad :
        new String[] {"", "a.b", "a.b.c.d", "!!.e30.e30", "W10.e30.sig", "x".repeat(20_000)}) {
      assertEquals(
          Reason.MALFORMED_TOKEN, refusal(verifier, bad), bad.length() > 30 ? "long" : bad);
    }
    assertEquals(Reason.UNSUPPORTED_ALGORITHM, refusal(verifier, "e30.e30.e30"));
    String token = Jwts.token(key1, Map.of(), claims());
    String[] parts = token.split("\\.", -1);
    Map<String, Object> elevated = claims();
    elevated.put("scope", "admin");
    String forged =
        parts[0]
            + "."
            + Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(
                    Jwts.json(elevated).getBytes(java.nio.charset.StandardCharsets.UTF_8))
            + "."
            + parts[2];
    assertEquals(Reason.INVALID_SIGNATURE, refusal(verifier, forged));
    String otherKey = Jwts.token(new Jwts.Key("k1", Jwts.key("x").pair()), Map.of(), claims());
    assertEquals(Reason.INVALID_SIGNATURE, refusal(verifier, otherKey));
    String shortSignature = parts[0] + "." + parts[1] + ".AAAA";
    assertEquals(Reason.INVALID_SIGNATURE, refusal(verifier, shortSignature));
  }

  @Test
  void cachesTheKeys() {
    serveKeys(key1);
    TokenVerifier verifier = verifier();
    for (int i = 0; i < 5; i++) {
      verifier.verify(Jwts.token(key1, Map.of(), claims()));
    }
    assertEquals(1, server.requests().size());
  }

  @Test
  void refetchesForAKeyRotatedInButAtMostOncePerCooldown() {
    serveKeys(key1);
    TokenVerifier verifier = verifier();
    verifier.verify(Jwts.token(key1, Map.of(), claims()));
    clock.advance(Duration.ofSeconds(31));
    serveKeys(key1, key2);
    verifier.verify(Jwts.token(key2, Map.of(), claims()));
    assertEquals(2, server.requests().size());

    Jwts.Key unknown = Jwts.key("made-up");
    assertEquals(Reason.UNKNOWN_KEY, refusal(verifier, Jwts.token(unknown, Map.of(), claims())));
    assertEquals(Reason.UNKNOWN_KEY, refusal(verifier, Jwts.token(unknown, Map.of(), claims())));
    assertEquals(2, server.requests().size(), "an unknown kid within the cooldown fetches nothing");

    clock.advance(Duration.ofSeconds(31));
    serveKeys(key1, key2);
    assertEquals(Reason.UNKNOWN_KEY, refusal(verifier, Jwts.token(unknown, Map.of(), claims())));
    assertEquals(3, server.requests().size());
  }

  @Test
  void refetchesWhenTheCacheExpiresAndForgetsRetiredKeys() {
    serveKeys(key1, key2);
    TokenVerifier verifier = verifier();
    verifier.verify(Jwts.token(key1, Map.of(), claims()));
    clock.advance(Duration.ofMinutes(6));
    serveKeys(key2);
    Map<String, Object> claims = claims();
    claims.put("exp", clock.now.plusSeconds(600).getEpochSecond());
    verifier.verify(Jwts.token(key2, Map.of(), claims));
    assertEquals(2, server.requests().size());
    assertEquals(Reason.UNKNOWN_KEY, refusal(verifier, Jwts.token(key1, Map.of(), claims)));
  }

  @Test
  void keepsVerifyingWithStaleKeysThroughAnOutage() {
    serveKeys(key1);
    TokenVerifier verifier = verifier();
    verifier.verify(Jwts.token(key1, Map.of(), claims()));
    clock.advance(Duration.ofMinutes(6));
    server.enqueue(503, "{}");
    Map<String, Object> claims = claims();
    claims.put("exp", clock.now.plusSeconds(600).getEpochSecond());
    verifier.verify(Jwts.token(key1, Map.of(), claims));
    verifier.verify(Jwts.token(key1, Map.of(), claims));
    assertEquals(2, server.requests().size(), "a failed refresh is not retried on every token");
  }

  @Test
  void anIssuerThatNeverAnswersIsUnavailableAndIsNotHammered() {
    server.enqueue(500, "{}");
    TokenVerifier verifier = verifier();
    assertEquals(Reason.JWKS_UNAVAILABLE, refusal(verifier, Jwts.token(key1, Map.of(), claims())));
    assertEquals(Reason.JWKS_UNAVAILABLE, refusal(verifier, Jwts.token(key1, Map.of(), claims())));
    assertEquals(1, server.requests().size());
    clock.advance(Duration.ofSeconds(31));
    server.enqueue(200, "not json");
    assertEquals(Reason.JWKS_UNAVAILABLE, refusal(verifier, Jwts.token(key1, Map.of(), claims())));
    clock.advance(Duration.ofSeconds(31));
    serveKeys(key1);
    verifier.verify(Jwts.token(key1, Map.of(), claims()));
  }

  @Test
  void skipsKeysItCannotUse() {
    Map<String, Object> rsa = new LinkedHashMap<>(Jwts.jwk(key2));
    rsa.put("kty", "RSA");
    Map<String, Object> enc = new LinkedHashMap<>(Jwts.jwk(Jwts.key("enc")));
    enc.put("use", "enc");
    Map<String, Object> broken = new LinkedHashMap<>(Jwts.jwk(Jwts.key("broken")));
    broken.put("x", "AAAA");
    server.enqueue(200, Jwts.jwks(List.of(rsa, enc, broken, Jwts.jwk(key1))));
    TokenVerifier verifier = verifier();
    verifier.verify(Jwts.token(key1, Map.of(), claims()));
    assertEquals(Reason.UNKNOWN_KEY, refusal(verifier, Jwts.token(key2, Map.of(), claims())));
  }

  @Test
  void needsAnIssuerAnAudienceAndAKeySource() {
    assertThrows(
        IllegalStateException.class,
        () -> TokenVerifier.builder().audience(AUDIENCE).jwksUri(ISSUER).build());
    assertThrows(
        IllegalStateException.class,
        () -> TokenVerifier.builder().issuer(ISSUER).jwksUri(ISSUER).build());
    assertThrows(
        IllegalStateException.class,
        () -> TokenVerifier.builder().issuer(ISSUER).audience(AUDIENCE).build());
    assertThrows(
        IllegalArgumentException.class,
        () -> TokenVerifier.builder().jwksUri("http://api.id.qeet.in/jwks"));
    assertThrows(IllegalArgumentException.class, () -> TokenVerifier.builder().audience(" "));
    assertThrows(
        IllegalArgumentException.class,
        () -> TokenVerifier.builder().clockSkew(Duration.ofSeconds(-1)));
  }

  @Test
  void discoversTheIssuerAndKeys() {
    server.enqueue(
        200,
        "{\"issuer\":\""
            + ISSUER
            + "\",\"jwks_uri\":\""
            + server.url()
            + "/.well-known/jwks.json\","
            + "\"token_endpoint\":\""
            + ISSUER
            + "/v1/oauth/token\",\"grant_types_supported\":[\"authorization_code\"],\"x_new\":1}");
    DiscoveryDocument document = Discovery.fetch(server.url() + "/");
    assertEquals("/.well-known/openid-configuration", server.onlyRequest().path());
    assertEquals(List.of("authorization_code"), document.grantTypesSupported());
    assertEquals(List.of(), document.scopesSupported());
    TokenVerifier verifier =
        TokenVerifier.builder().discovery(document).audience(AUDIENCE).clock(clock).build();
    assertEquals(ISSUER, verifier.issuer());
    serveKeys(key1);
    verifier.verify(Jwts.token(key1, Map.of(), claims()));
  }

  @Test
  void aDiscoveryFailureIsTyped() {
    server.enqueue(404, "{}").enqueue(200, "{\"no\":\"issuer\"}");
    assertEquals(
        "http_404", assertThrows(ApiException.class, () -> Discovery.fetch(server.url())).code());
    assertEquals(
        "invalid_response",
        assertThrows(ApiException.class, () -> Discovery.fetch(server.url())).code());
    server.close();
    assertThrows(NetworkException.class, () -> Discovery.fetch(server.url()));
  }

  // RS256: the tokens of a server whose default signing key is RSA.

  @Test
  void verifiesRs256TokensBesideEs256Ones() {
    Jwts.RsaKey rsa = Jwts.rsaKey("r1", 2048);
    Jwts.RsaKey rsa3072 = Jwts.rsaKey("r2", 3072);
    serve(List.of(Jwts.jwk(key1), Jwts.jwk(rsa), Jwts.jwk(rsa3072)));
    TokenVerifier verifier = verifier();
    assertEquals(ISSUER, verifier.verify(Jwts.token(rsa, Map.of(), claims())).issuer());
    assertEquals(ISSUER, verifier.verify(Jwts.token(rsa3072, Map.of(), claims())).issuer());
    assertEquals(ISSUER, verifier.verify(Jwts.token(key1, Map.of(), claims())).issuer());
    assertEquals(1, server.requests().size());
  }

  @Test
  void holdsRsaKeysToRs256AndOtherKeysToTheirOwn() {
    Jwts.RsaKey rsa = Jwts.rsaKey("r1", 2048);
    serve(List.of(Jwts.jwk(key1), Jwts.jwk(rsa)));
    TokenVerifier verifier = verifier();
    assertEquals(
        Reason.UNSUPPORTED_ALGORITHM,
        refusal(verifier, Jwts.token(rsa, Map.of("kid", "k1"), claims())));
    assertEquals(
        Reason.UNSUPPORTED_ALGORITHM,
        refusal(verifier, Jwts.token(key1, Map.of("kid", "r1"), claims())));
    assertEquals(
        Reason.UNSUPPORTED_ALGORITHM,
        refusal(verifier, Jwts.token(rsa, Map.of("alg", "HS256"), claims())));
  }

  @Test
  void refusesForgedRs256Signatures() {
    Jwts.RsaKey published = Jwts.rsaKey("r1", 2048);
    serve(List.of(Jwts.jwk(published)));
    TokenVerifier verifier = verifier();
    Jwts.RsaKey forger = new Jwts.RsaKey("r1", Jwts.rsaKey("x", 2048).pair());
    assertEquals(
        Reason.INVALID_SIGNATURE, refusal(verifier, Jwts.token(forger, Map.of(), claims())));
    String[] parts = Jwts.token(published, Map.of(), claims()).split("\\.", -1);
    Map<String, Object> changed = claims();
    changed.put("scope", "admin");
    String payload =
        Base64.getUrlEncoder()
            .withoutPadding()
            .encodeToString(Jwts.json(changed).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    assertEquals(
        Reason.INVALID_SIGNATURE, refusal(verifier, parts[0] + "." + payload + "." + parts[2]));
    assertEquals(
        Reason.INVALID_SIGNATURE,
        refusal(verifier, parts[0] + "." + parts[1] + "." + parts[2].substring(4)));
    assertEquals(Reason.INVALID_SIGNATURE, refusal(verifier, parts[0] + "." + parts[1] + ".AAAA"));
  }

  @Test
  void skipsShortOrMislabelledRsaKeys() {
    Jwts.RsaKey shortKey = Jwts.rsaKey("short", 1024);
    Jwts.RsaKey ps256 = Jwts.rsaKey("ps", 2048);
    Map<String, Object> mislabelled = new LinkedHashMap<>(Jwts.jwk(ps256));
    mislabelled.put("alg", "PS256");
    Jwts.RsaKey enc = Jwts.rsaKey("enc", 2048);
    Map<String, Object> encryption = new LinkedHashMap<>(Jwts.jwk(enc));
    encryption.put("use", "enc");
    Jwts.RsaKey noAlg = Jwts.rsaKey("plain", 2048);
    Map<String, Object> unlabelled = new LinkedHashMap<>(Jwts.jwk(noAlg));
    unlabelled.remove("alg");
    serve(List.of(Jwts.jwk(shortKey), mislabelled, encryption, unlabelled));
    TokenVerifier verifier = verifier();
    assertEquals(Reason.UNKNOWN_KEY, refusal(verifier, Jwts.token(shortKey, Map.of(), claims())));
    assertEquals(Reason.UNKNOWN_KEY, refusal(verifier, Jwts.token(ps256, Map.of(), claims())));
    assertEquals(Reason.UNKNOWN_KEY, refusal(verifier, Jwts.token(enc, Map.of(), claims())));
    verifier.verify(Jwts.token(noAlg, Map.of(), claims()));
  }

  // Rotation: a key published ahead of signing, then the old one withdrawn.

  @Test
  void followsARotationWithinTheHourTheKeySetIsCached() {
    server.enqueue(
        MockServer.Reply.json(200, Jwts.jwks(List.of(Jwts.jwk(key1), Jwts.jwk(key2))))
            .withHeader("Cache-Control", "public, max-age=3600"));
    TokenVerifier verifier = verifier();
    verifier.verify(Jwts.token(key1, Map.of(), claims()));
    clock.advance(Duration.ofMinutes(30));
    verifier.verify(Jwts.token(key2, Map.of(), claimsNow()));
    assertEquals(1, server.requests().size(), "a key published ahead verifies without a fetch");

    clock.advance(Duration.ofMinutes(30));
    server.enqueue(
        MockServer.Reply.json(200, Jwts.jwks(List.of(Jwts.jwk(key2))))
            .withHeader("Cache-Control", "public, max-age=3600"));
    verifier.verify(Jwts.token(key2, Map.of(), claimsNow()));
    assertEquals(2, server.requests().size());
    assertEquals(Reason.UNKNOWN_KEY, refusal(verifier, Jwts.token(key1, Map.of(), claimsNow())));
  }

  // ML-DSA (FIPS 204, RFC 9964): the tokens of applications that chose ML-DSA-65 or ML-DSA-87.

  private static void assumeMlDsa() {
    Assumptions.assumeTrue(Jwts.hasMlDsa(), "ML-DSA needs JDK 24 or later");
  }

  private TokenVerifier pqVerifier() {
    return TokenVerifier.builder()
        .issuer(ISSUER)
        .audience(AUDIENCE)
        .jwksUri(server.url() + "/.well-known/jwks-pq.json")
        .postQuantum()
        .clock(clock)
        .build();
  }

  private void serve(List<Map<String, Object>> jwks) {
    server.enqueue(200, Jwts.jwks(jwks));
  }

  private DiscoveryDocument discover(@Nullable String pqJwksUri) {
    server.enqueue(
        200,
        "{\"issuer\":\""
            + ISSUER
            + "\",\"jwks_uri\":\""
            + server.url()
            + "/.well-known/jwks.json\""
            + (pqJwksUri == null ? "" : ",\"pq_jwks_uri\":\"" + pqJwksUri + "\"")
            + "}");
    DiscoveryDocument document = Discovery.fetch(server.url());
    assertEquals(pqJwksUri, document.pqJwksUri());
    return document;
  }

  private Map<String, Object> claimsNow() {
    Map<String, Object> claims = claims();
    claims.put("iat", clock.now.minusSeconds(10).getEpochSecond());
    claims.put("nbf", clock.now.minusSeconds(10).getEpochSecond());
    claims.put("exp", clock.now.plusSeconds(600).getEpochSecond());
    return claims;
  }

  @Test
  void verifiesMlDsa65AndMlDsa87TokensBesideEs256Ones() {
    assumeMlDsa();
    Jwts.PqKey pq65 = Jwts.pqKey("pq65", "ML-DSA-65");
    Jwts.PqKey pq87 = Jwts.pqKey("pq87", "ML-DSA-87");
    serve(List.of(Jwts.jwk(key1), Jwts.jwk(pq65), Jwts.jwk(pq87)));
    TokenVerifier verifier = pqVerifier();
    assertEquals(ISSUER, verifier.verify(Jwts.token(pq65, Map.of(), claims())).issuer());
    assertEquals(ISSUER, verifier.verify(Jwts.token(pq87, Map.of(), claims())).issuer());
    assertEquals(ISSUER, verifier.verify(Jwts.token(key1, Map.of(), claims())).issuer());
    assertEquals("/.well-known/jwks-pq.json", server.onlyRequest().path());
  }

  @Test
  void checksTheOrganizationOfMlDsaTokens() {
    assumeMlDsa();
    Jwts.PqKey pq65 = Jwts.pqKey("pq65", "ML-DSA-65");
    Jwts.PqKey pq87 = Jwts.pqKey("pq87", "ML-DSA-87");
    serve(List.of(Jwts.jwk(key1), Jwts.jwk(pq65), Jwts.jwk(pq87)));
    TokenVerifier verifier =
        TokenVerifier.builder()
            .issuer(ISSUER)
            .audience(AUDIENCE)
            .organizationIds(ORGANIZATION)
            .jwksUri(server.url() + "/.well-known/jwks-pq.json")
            .postQuantum()
            .clock(clock)
            .build();
    Map<String, Object> theirs = claims();
    theirs.put("organization_id", OTHER_ORGANIZATION);
    for (Jwts.PqKey pq : List.of(pq65, pq87)) {
      assertEquals(
          ORGANIZATION, verifier.verify(Jwts.token(pq, Map.of(), claims())).organizationId());
      assertEquals(
          Reason.INVALID_ORGANIZATION, refusal(verifier, Jwts.token(pq, Map.of(), theirs)));
    }
    assertEquals(
        Reason.INVALID_ORGANIZATION, refusal(verifier, Jwts.token(key1, Map.of(), theirs)));
  }

  @Test
  void holdsEachKeyToItsOwnAlgorithm() {
    assumeMlDsa();
    Jwts.PqKey pq65 = Jwts.pqKey("pq65", "ML-DSA-65");
    Jwts.PqKey pq87 = Jwts.pqKey("pq87", "ML-DSA-87");
    serve(List.of(Jwts.jwk(key1), Jwts.jwk(pq65), Jwts.jwk(pq87)));
    TokenVerifier verifier = pqVerifier();
    assertEquals(
        Reason.UNSUPPORTED_ALGORITHM,
        refusal(verifier, Jwts.token(pq65, Map.of("kid", "pq87"), claims())));
    assertEquals(
        Reason.UNSUPPORTED_ALGORITHM,
        refusal(verifier, Jwts.token(pq65, Map.of("kid", "k1"), claims())));
    assertEquals(
        Reason.UNSUPPORTED_ALGORITHM,
        refusal(verifier, Jwts.token(key1, Map.of("kid", "pq65"), claims())));
    assertEquals(
        Reason.UNSUPPORTED_ALGORITHM,
        refusal(verifier, Jwts.token(pq87, Map.of("alg", "ML-DSA-65"), claims())));
  }

  @Test
  void acceptsOnlyTheAllowListedAlgorithms() {
    serveKeys(key1);
    TokenVerifier verifier = pqVerifier();
    for (String alg :
        new String[] {
          "none", "HS256", "HS512", "RS384", "PS256", "ES384", "ML-DSA-44", "ml-dsa-65", "rs256"
        }) {
      assertEquals(
          Reason.UNSUPPORTED_ALGORITHM,
          refusal(verifier, Jwts.token(key1, Map.of("alg", alg), claims())),
          alg);
    }
    assertTrue(server.requests().isEmpty(), "a refused algorithm fetches nothing");
  }

  @Test
  void refusesForgedMlDsaSignatures() {
    assumeMlDsa();
    Jwts.PqKey published = Jwts.pqKey("pq", "ML-DSA-65");
    Jwts.PqKey forger = Jwts.pqKey("pq", "ML-DSA-65");
    Jwts.PqKey published87 = Jwts.pqKey("pq87", "ML-DSA-87");
    Jwts.PqKey forger87 = Jwts.pqKey("pq87", "ML-DSA-87");
    serve(List.of(Jwts.jwk(published), Jwts.jwk(published87)));
    TokenVerifier verifier = pqVerifier();
    assertEquals(
        Reason.INVALID_SIGNATURE, refusal(verifier, Jwts.token(forger, Map.of(), claims())));
    assertEquals(
        Reason.INVALID_SIGNATURE, refusal(verifier, Jwts.token(forger87, Map.of(), claims())));
    String[] parts = Jwts.token(published, Map.of(), claims()).split("\\.", -1);
    Map<String, Object> changed = claims();
    changed.put("sub", "admin");
    String payload =
        Base64.getUrlEncoder()
            .withoutPadding()
            .encodeToString(Jwts.json(changed).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    assertEquals(
        Reason.INVALID_SIGNATURE, refusal(verifier, parts[0] + "." + payload + "." + parts[2]));
    assertEquals(
        Reason.INVALID_SIGNATURE,
        refusal(verifier, parts[0] + "." + parts[1] + "." + parts[2].substring(0, 100)));
    assertEquals(
        Reason.INVALID_SIGNATURE, refusal(verifier, Jwts.fakeToken("pq87", "ML-DSA-87", claims())));
  }

  @Test
  void skipsAkpKeysThatDontNameTheirAlgorithmOrHaveTheWrongSize() {
    assumeMlDsa();
    Jwts.PqKey pq = Jwts.pqKey("pq", "ML-DSA-65");
    Map<String, Object> noAlg = new LinkedHashMap<>(Jwts.jwk(pq));
    noAlg.remove("alg");
    Map<String, Object> wrongSize = new LinkedHashMap<>(Jwts.jwk(pq));
    wrongSize.put("alg", "ML-DSA-87");
    wrongSize.put("kid", "wrong");
    serve(List.of(noAlg, wrongSize));
    TokenVerifier verifier = pqVerifier();
    assertEquals(Reason.UNKNOWN_KEY, refusal(verifier, Jwts.token(pq, Map.of(), claims())));
    assertEquals(
        Reason.UNKNOWN_KEY,
        refusal(verifier, Jwts.token(pq, Map.of("kid", "wrong", "alg", "ML-DSA-87"), claims())));
  }

  @Test
  void withoutPostQuantumAcceptsOnlyEs256() {
    serve(List.of(Jwts.jwk(key1), Jwts.fakeJwk("pq", "ML-DSA-65")));
    TokenVerifier verifier = verifier();
    assertEquals(
        Reason.UNSUPPORTED_ALGORITHM,
        refusal(verifier, Jwts.fakeToken("pq", "ML-DSA-65", claims())));
    assertTrue(server.requests().isEmpty());
    verifier.verify(Jwts.token(key1, Map.of(), claims()));
    assertEquals(
        Reason.UNKNOWN_KEY, refusal(verifier, Jwts.token(key1, Map.of("kid", "pq"), claims())));
  }

  @Test
  void anMlDsaTokenOnARuntimeWithoutMlDsaIsUnsupportedAndEs256StillVerifies() {
    serve(List.of(Jwts.jwk(key1), Jwts.fakeJwk("pq65", "ML-DSA-65")));
    TokenVerifier verifier = pqVerifier();
    assertEquals(
        Jwts.hasMlDsa() ? Reason.INVALID_SIGNATURE : Reason.UNSUPPORTED_ALGORITHM,
        refusal(verifier, Jwts.fakeToken("pq65", "ML-DSA-65", claims())));
    verifier.verify(Jwts.token(key1, Map.of(), claims()));
    assertEquals(1, server.requests().size());
  }

  @Test
  void discoveryWithPqJwksUriReadsItOnlyWithPostQuantum() {
    assumeMlDsa();
    DiscoveryDocument document = discover(server.url() + "/.well-known/jwks-pq.json");
    TokenVerifier before =
        TokenVerifier.builder()
            .postQuantum()
            .discovery(document)
            .audience(AUDIENCE)
            .clock(clock)
            .build();
    TokenVerifier after =
        TokenVerifier.builder().discovery(document).postQuantum().audience(AUDIENCE).build();
    TokenVerifier plain = TokenVerifier.builder().discovery(document).audience(AUDIENCE).build();
    assertTrue(before.jwksUri().toString().endsWith("/.well-known/jwks-pq.json"));
    assertTrue(after.jwksUri().toString().endsWith("/.well-known/jwks-pq.json"));
    assertTrue(plain.jwksUri().toString().endsWith("/.well-known/jwks.json"));
    Jwts.PqKey pq87 = Jwts.pqKey("pq87", "ML-DSA-87");
    serve(List.of(Jwts.jwk(key1), Jwts.jwk(pq87)));
    before.verify(Jwts.token(pq87, Map.of(), claims()));
    assertEquals("/.well-known/jwks-pq.json", server.lastRequest().path());
  }

  @Test
  void discoveryWithoutPqJwksUriKeepsToJwksJsonWithoutErrors() {
    DiscoveryDocument document = discover(null);
    TokenVerifier verifier =
        TokenVerifier.builder()
            .discovery(document)
            .postQuantum()
            .audience(AUDIENCE)
            .clock(clock)
            .build();
    assertTrue(verifier.jwksUri().toString().endsWith("/.well-known/jwks.json"));
    TokenVerificationException refused =
        assertThrows(
            TokenVerificationException.class,
            () -> verifier.verify(Jwts.fakeToken("pq65", "ML-DSA-65", claims())));
    assertEquals(Reason.UNSUPPORTED_ALGORITHM, refused.reason());
    assertTrue(refused.getMessage().contains("post-quantum tokens off"), refused.getMessage());
    assertEquals(1, server.requests().size(), "refused before any key fetch");
    serveKeys(key1);
    verifier.verify(Jwts.token(key1, Map.of(), claims()));
    assertEquals("/.well-known/jwks.json", server.lastRequest().path());
  }

  @Test
  void refusesAPqJwksUriOnAnotherOrigin() {
    for (String pq :
        new String[] {
          "https://keys.example/.well-known/jwks-pq.json",
          "http://127.0.0.2:1/.well-known/jwks-pq.json",
          "not a url"
        }) {
      DiscoveryDocument document = discover(pq);
      TokenVerifier.Builder builder =
          TokenVerifier.builder().discovery(document).audience(AUDIENCE);
      assertTrue(builder.build().jwksUri().toString().endsWith("/.well-known/jwks.json"), pq);
      assertThrows(IllegalStateException.class, () -> builder.postQuantum().build(), pq);
    }
  }

  private TokenVerifier discoveredPqVerifier() {
    DiscoveryDocument document = discover(server.url() + "/.well-known/jwks-pq.json");
    return TokenVerifier.builder()
        .discovery(document)
        .postQuantum()
        .audience(AUDIENCE)
        .clock(clock)
        .build();
  }

  private List<String> paths() {
    return server.requests().stream().map(MockServer.Recorded::path).toList();
  }

  @Test
  void aPqKeySetAnswering404MeansPostQuantumIsOff() {
    TokenVerifier verifier = discoveredPqVerifier();
    server.enqueue(404, "{}");
    serveKeys(key1);
    verifier.verify(Jwts.token(key1, Map.of(), claims()));
    assertEquals(
        List.of(
            "/.well-known/openid-configuration",
            "/.well-known/jwks-pq.json",
            "/.well-known/jwks.json"),
        paths());
    TokenVerificationException refused =
        assertThrows(
            TokenVerificationException.class,
            () -> verifier.verify(Jwts.fakeToken("pq65", "ML-DSA-65", claims())));
    assertEquals(Reason.UNSUPPORTED_ALGORITHM, refused.reason());
    assertTrue(refused.getMessage().contains("post-quantum tokens off"), refused.getMessage());
    assertEquals(3, server.requests().size(), "within the cooldown nothing is fetched");

    clock.advance(Duration.ofSeconds(31));
    server.enqueue(404, "{}");
    serveKeys(key1);
    assertEquals(
        Reason.UNSUPPORTED_ALGORITHM,
        refusal(verifier, Jwts.fakeToken("pq65", "ML-DSA-65", claimsNow())));
    assertEquals(5, server.requests().size(), "an unknown kid looks once more, then is refused");
    verifier.verify(Jwts.token(key1, Map.of(), claimsNow()));
  }

  @Test
  void postQuantumTurnedBackOnIsPickedUp() {
    assumeMlDsa();
    TokenVerifier verifier = discoveredPqVerifier();
    server.enqueue(404, "{}");
    serveKeys(key1);
    verifier.verify(Jwts.token(key1, Map.of(), claims()));
    clock.advance(Duration.ofSeconds(31));
    Jwts.PqKey pq65 = Jwts.pqKey("pq65", "ML-DSA-65");
    serve(List.of(Jwts.jwk(key1), Jwts.jwk(pq65)));
    verifier.verify(Jwts.token(pq65, Map.of(), claimsNow()));
    assertEquals("/.well-known/jwks-pq.json", server.lastRequest().path());
  }

  @Test
  void anyOtherPqKeySetFailureStillFailsClosed() {
    TokenVerifier verifier = discoveredPqVerifier();
    server.enqueue(503, "{}");
    assertEquals(Reason.JWKS_UNAVAILABLE, refusal(verifier, Jwts.token(key1, Map.of(), claims())));
    assertEquals(2, server.requests().size(), "a 5xx doesn't fall back to jwks_uri");

    clock.advance(Duration.ofSeconds(31));
    server.enqueue(404, "{}").enqueue(503, "{}");
    assertEquals(Reason.JWKS_UNAVAILABLE, refusal(verifier, Jwts.token(key1, Map.of(), claims())));
    assertEquals(4, server.requests().size());

    server.enqueue(404, "{}");
    assertEquals(
        Reason.JWKS_UNAVAILABLE, refusal(pqVerifier(), Jwts.token(key1, Map.of(), claims())));
    assertEquals(
        5, server.requests().size(), "a key set given by hand has nothing to fall back to");
  }

  @Test
  void refusesAKeySetOrDiscoveryRedirectedOffHttpsOrThePqKeySetOffItsOrigin() {
    java.net.URI https = java.net.URI.create("https://api.id.qeet.in/.well-known/jwks-pq.json");
    assertTrue(TokenVerifier.redirectAllowed(https, https, true));
    assertTrue(
        TokenVerifier.redirectAllowed(
            https, java.net.URI.create("https://api.id.qeet.in/keys/pq.json"), true));
    assertTrue(
        TokenVerifier.redirectAllowed(
            https, java.net.URI.create("https://cdn.example/jwks.json"), false));
    assertFalse(
        TokenVerifier.redirectAllowed(
            https, java.net.URI.create("https://cdn.example/jwks.json"), true));
    assertFalse(
        TokenVerifier.redirectAllowed(
            https, java.net.URI.create("http://api.id.qeet.in/.well-known/jwks-pq.json"), false));
    assertFalse(
        TokenVerifier.redirectAllowed(
            https, java.net.URI.create("http://127.0.0.1:8080/jwks.json"), false));
    assertFalse(
        TokenVerifier.redirectAllowed(
            https, java.net.URI.create("https://api.id.qeet.in:8443/jwks-pq.json"), true));
    java.net.URI local = java.net.URI.create("http://127.0.0.1:8080/jwks.json");
    assertTrue(
        TokenVerifier.redirectAllowed(
            local, java.net.URI.create("http://127.0.0.1:8080/keys"), true));
    assertFalse(
        TokenVerifier.redirectAllowed(
            local, java.net.URI.create("http://keys.example/jwks.json"), false));
  }

  @Test
  void aClientThatFollowsRedirectsCantMoveThePqKeySetOffItsOrigin() {
    java.net.http.HttpClient following =
        java.net.http.HttpClient.newBuilder()
            .followRedirects(java.net.http.HttpClient.Redirect.ALWAYS)
            .build();
    try (MockServer elsewhere = new MockServer()) {
      DiscoveryDocument document = discover(server.url() + "/.well-known/jwks-pq.json");
      TokenVerifier verifier =
          TokenVerifier.builder()
              .discovery(document)
              .postQuantum()
              .audience(AUDIENCE)
              .httpClient(following)
              .clock(clock)
              .build();
      server.enqueue(
          MockServer.Reply.empty(302).withHeader("Location", elsewhere.url() + "/jwks-pq.json"));
      elsewhere.enqueue(200, Jwts.jwks(List.of(Jwts.jwk(key1))));
      assertEquals(
          Reason.JWKS_UNAVAILABLE, refusal(verifier, Jwts.token(key1, Map.of(), claims())));
      assertEquals(1, elsewhere.requests().size(), "followed by the client, then refused");

      TokenVerifier plain =
          TokenVerifier.builder()
              .discovery(document)
              .audience(AUDIENCE)
              .httpClient(following)
              .clock(clock)
              .build();
      server.enqueue(
          MockServer.Reply.empty(302).withHeader("Location", elsewhere.url() + "/jwks.json"));
      elsewhere.enqueue(200, Jwts.jwks(List.of(Jwts.jwk(key1))));
      plain.verify(Jwts.token(key1, Map.of(), claims()));
    }
  }

  @Test
  void anExplicitJwksUriReplacesTheDiscoveredKeySets() {
    DiscoveryDocument document = discover(server.url() + "/.well-known/jwks-pq.json");
    TokenVerifier verifier =
        TokenVerifier.builder()
            .discovery(document)
            .jwksUri(server.url() + "/keys")
            .postQuantum()
            .audience(AUDIENCE)
            .build();
    assertTrue(verifier.jwksUri().toString().endsWith("/keys"));
    assertTrue(verifier.toString().contains("postQuantum=true"));
  }

  @Test
  void refetchesOnceForAnUnknownMlDsaKid() {
    assumeMlDsa();
    serveKeys(key1);
    TokenVerifier verifier = pqVerifier();
    verifier.verify(Jwts.token(key1, Map.of(), claims()));
    clock.advance(Duration.ofSeconds(31));
    Jwts.PqKey rotatedIn = Jwts.pqKey("pq-next", "ML-DSA-65");
    serve(List.of(Jwts.jwk(key1), Jwts.jwk(rotatedIn)));
    verifier.verify(Jwts.token(rotatedIn, Map.of(), claimsNow()));
    assertEquals(2, server.requests().size());

    String madeUp = Jwts.fakeToken("made-up", "ML-DSA-87", claimsNow());
    assertEquals(Reason.UNKNOWN_KEY, refusal(verifier, madeUp));
    assertEquals(Reason.UNKNOWN_KEY, refusal(verifier, madeUp));
    assertEquals(2, server.requests().size(), "an unknown kid within the cooldown fetches nothing");

    clock.advance(Duration.ofSeconds(31));
    serve(List.of(Jwts.jwk(key1), Jwts.jwk(rotatedIn)));
    assertEquals(Reason.UNKNOWN_KEY, refusal(verifier, madeUp));
    assertEquals(3, server.requests().size(), "one refresh, then the kid is refused");
  }

  @Test
  void cachesForTheKeySetsMaxAgeUpToAnHour() {
    server.enqueue(
        MockServer.Reply.json(200, Jwts.jwks(List.of(Jwts.jwk(key1))))
            .withHeader("Cache-Control", "public, max-age=3600"));
    TokenVerifier verifier = pqVerifier();
    verifier.verify(Jwts.token(key1, Map.of(), claims()));
    clock.advance(Duration.ofMinutes(59));
    verifier.verify(Jwts.token(key1, Map.of(), claimsNow()));
    assertEquals(1, server.requests().size());
    clock.advance(Duration.ofMinutes(1));
    server.enqueue(
        MockServer.Reply.json(200, Jwts.jwks(List.of(Jwts.jwk(key1))))
            .withHeader("Cache-Control", "max-age=86400"));
    verifier.verify(Jwts.token(key1, Map.of(), claimsNow()));
    assertEquals(2, server.requests().size());
    clock.advance(Duration.ofHours(1));
    server.enqueue(
        MockServer.Reply.json(200, Jwts.jwks(List.of(Jwts.jwk(key1))))
            .withHeader("Cache-Control", "max-age=120"));
    verifier.verify(Jwts.token(key1, Map.of(), claimsNow()));
    assertEquals(3, server.requests().size(), "a day's max-age is held to an hour");
    clock.advance(Duration.ofSeconds(121));
    serveKeys(key1);
    verifier.verify(Jwts.token(key1, Map.of(), claimsNow()));
    assertEquals(4, server.requests().size());
  }

  @Test
  void readsMaxAgeFromCacheControlBetweenThirtySecondsAndAnHour() {
    assertEquals(Duration.ofMinutes(10), TokenVerifier.maxAge(List.of("public, max-age=600")));
    assertEquals(Duration.ofSeconds(60), TokenVerifier.maxAge(List.of("MAX-AGE=\"60\"")));
    assertEquals(Duration.ofSeconds(30), TokenVerifier.maxAge(List.of("max-age=0")));
    assertEquals(Duration.ofSeconds(30), TokenVerifier.maxAge(List.of("max-age=10")));
    assertEquals(Duration.ofSeconds(30), TokenVerifier.maxAge(List.of("no-store")));
    assertEquals(Duration.ofSeconds(30), TokenVerifier.maxAge(List.of("max-age=3600", "no-cache")));
    assertEquals(Duration.ofHours(1), TokenVerifier.maxAge(List.of("max-age=7200")));
    assertEquals(Duration.ofHours(1), TokenVerifier.maxAge(List.of("max-age=99999999999")));
    assertEquals(Duration.ofMinutes(5), TokenVerifier.maxAge(List.of("s-maxage=60")));
    assertEquals(Duration.ofMinutes(5), TokenVerifier.maxAge(List.of("max-age=soon")));
    assertEquals(Duration.ofMinutes(5), TokenVerifier.maxAge(List.of()));
  }

  @Test
  void aZeroMaxAgeOrNoStoreStillCachesForThirtySeconds() {
    server.enqueue(
        MockServer.Reply.json(200, Jwts.jwks(List.of(Jwts.jwk(key1))))
            .withHeader("Cache-Control", "max-age=0"));
    TokenVerifier verifier = verifier();
    for (int i = 0; i < 5; i++) {
      verifier.verify(Jwts.token(key1, Map.of(), claims()));
    }
    clock.advance(Duration.ofSeconds(29));
    verifier.verify(Jwts.token(key1, Map.of(), claimsNow()));
    assertEquals(1, server.requests().size());
    clock.advance(Duration.ofSeconds(1));
    server.enqueue(
        MockServer.Reply.json(200, Jwts.jwks(List.of(Jwts.jwk(key1))))
            .withHeader("Cache-Control", "no-store"));
    verifier.verify(Jwts.token(key1, Map.of(), claimsNow()));
    clock.advance(Duration.ofSeconds(29));
    verifier.verify(Jwts.token(key1, Map.of(), claimsNow()));
    assertEquals(2, server.requests().size());
    clock.advance(Duration.ofSeconds(1));
    serveKeys(key1);
    verifier.verify(Jwts.token(key1, Map.of(), claimsNow()));
    assertEquals(3, server.requests().size());
  }

  @Test
  void stopsTrustingStaleKeysAnHourAfterTheirFetch() {
    serveKeys(key1);
    TokenVerifier verifier = verifier();
    verifier.verify(Jwts.token(key1, Map.of(), claims()));
    clock.advance(Duration.ofMinutes(6));
    server.enqueue(503, "{}");
    verifier.verify(Jwts.token(key1, Map.of(), claimsNow()));
    clock.advance(Duration.ofMinutes(54));
    server.enqueue(503, "{}");
    assertEquals(
        Reason.JWKS_UNAVAILABLE, refusal(verifier, Jwts.token(key1, Map.of(), claimsNow())));
    assertEquals(
        Reason.JWKS_UNAVAILABLE, refusal(verifier, Jwts.token(key1, Map.of(), claimsNow())));
    assertEquals(3, server.requests().size());
    clock.advance(Duration.ofSeconds(31));
    serveKeys(key1);
    verifier.verify(Jwts.token(key1, Map.of(), claimsNow()));
  }
}
