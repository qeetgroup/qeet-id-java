package com.qeetgroup.qeetid.jwt;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.interfaces.ECPublicKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Makes ES256, RS256 and ML-DSA keys, JWKS documents and signed tokens for tests, with the JDK
 * alone.
 */
final class Jwts {
  private static final ObjectMapper MAPPER = new ObjectMapper();
  private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();

  private Jwts() {}

  record Key(String kid, KeyPair pair) {}

  static Key key(String kid) {
    try {
      KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
      generator.initialize(new ECGenParameterSpec("secp256r1"));
      return new Key(kid, generator.generateKeyPair());
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }

  static Map<String, Object> jwk(Key key) {
    ECPublicKey pub = (ECPublicKey) key.pair().getPublic();
    Map<String, Object> jwk = new LinkedHashMap<>();
    jwk.put("kty", "EC");
    jwk.put("crv", "P-256");
    jwk.put("kid", key.kid());
    jwk.put("use", "sig");
    jwk.put("alg", "ES256");
    jwk.put("x", B64.encodeToString(fixed(pub.getW().getAffineX())));
    jwk.put("y", B64.encodeToString(fixed(pub.getW().getAffineY())));
    return jwk;
  }

  static String jwks(List<Map<String, Object>> jwks) {
    return json(Map.of("keys", jwks));
  }

  static String token(Key key, Map<String, Object> header, Map<String, Object> claims) {
    Map<String, Object> h = new LinkedHashMap<>();
    h.put("alg", "ES256");
    h.put("typ", "JWT");
    h.put("kid", key.kid());
    h.putAll(header);
    h.values().removeIf(v -> v == null);
    String input =
        B64.encodeToString(json(h).getBytes(StandardCharsets.UTF_8))
            + "."
            + B64.encodeToString(json(claims).getBytes(StandardCharsets.UTF_8));
    try {
      Signature signer = Signature.getInstance("SHA256withECDSAinP1363Format");
      signer.initSign(key.pair().getPrivate());
      signer.update(input.getBytes(StandardCharsets.US_ASCII));
      return input + "." + B64.encodeToString(signer.sign());
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }

  /** An RSA key, published as an RS256 JWK. */
  record RsaKey(String kid, KeyPair pair) {}

  static RsaKey rsaKey(String kid, int bits) {
    try {
      KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
      generator.initialize(bits);
      return new RsaKey(kid, generator.generateKeyPair());
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }

  static Map<String, Object> jwk(RsaKey key) {
    RSAPublicKey pub = (RSAPublicKey) key.pair().getPublic();
    Map<String, Object> jwk = new LinkedHashMap<>();
    jwk.put("kty", "RSA");
    jwk.put("kid", key.kid());
    jwk.put("use", "sig");
    jwk.put("alg", "RS256");
    jwk.put("n", B64.encodeToString(unsigned(pub.getModulus())));
    jwk.put("e", B64.encodeToString(unsigned(pub.getPublicExponent())));
    return jwk;
  }

  static String token(RsaKey key, Map<String, Object> header, Map<String, Object> claims) {
    Map<String, Object> h = new LinkedHashMap<>();
    h.put("alg", "RS256");
    h.put("typ", "JWT");
    h.put("kid", key.kid());
    h.putAll(header);
    String input =
        B64.encodeToString(json(h).getBytes(StandardCharsets.UTF_8))
            + "."
            + B64.encodeToString(json(claims).getBytes(StandardCharsets.UTF_8));
    try {
      Signature signer = Signature.getInstance("SHA256withRSA");
      signer.initSign(key.pair().getPrivate());
      signer.update(input.getBytes(StandardCharsets.US_ASCII));
      return input + "." + B64.encodeToString(signer.sign());
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }

  private static byte[] unsigned(BigInteger value) {
    byte[] raw = value.toByteArray();
    return raw[0] == 0 && raw.length > 1 ? Arrays.copyOfRange(raw, 1, raw.length) : raw;
  }

  /** Whether this runtime has ML-DSA: JDK 24 or later, or a registered provider. */
  static boolean hasMlDsa() {
    try {
      KeyFactory.getInstance("ML-DSA-65");
      return true;
    } catch (GeneralSecurityException e) {
      return false;
    }
  }

  /** An ML-DSA key, published as an AKP JWK (RFC 9964). */
  record PqKey(String kid, String alg, KeyPair pair) {}

  static PqKey pqKey(String kid, String alg) {
    try {
      return new PqKey(kid, alg, KeyPairGenerator.getInstance(alg).generateKeyPair());
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }

  static Map<String, Object> jwk(PqKey key) {
    byte[] spki = key.pair().getPublic().getEncoded();
    int size = "ML-DSA-65".equals(key.alg()) ? 1952 : 2592;
    Map<String, Object> jwk = new LinkedHashMap<>();
    jwk.put("kty", "AKP");
    jwk.put("alg", key.alg());
    jwk.put("kid", key.kid());
    jwk.put("use", "sig");
    jwk.put("pub", B64.encodeToString(Arrays.copyOfRange(spki, spki.length - size, spki.length)));
    return jwk;
  }

  static String token(PqKey key, Map<String, Object> header, Map<String, Object> claims) {
    Map<String, Object> h = new LinkedHashMap<>();
    h.put("alg", key.alg());
    h.put("typ", "JWT");
    h.put("kid", key.kid());
    h.putAll(header);
    String input =
        B64.encodeToString(json(h).getBytes(StandardCharsets.UTF_8))
            + "."
            + B64.encodeToString(json(claims).getBytes(StandardCharsets.UTF_8));
    try {
      Signature signer = Signature.getInstance("ML-DSA");
      signer.initSign(key.pair().getPrivate());
      signer.update(input.getBytes(StandardCharsets.US_ASCII));
      return input + "." + B64.encodeToString(signer.sign());
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }

  /** An AKP JWK of random bytes, which any runtime can publish. */
  static Map<String, Object> fakeJwk(String kid, String alg) {
    Map<String, Object> jwk = new LinkedHashMap<>();
    jwk.put("kty", "AKP");
    jwk.put("alg", alg);
    jwk.put("kid", kid);
    jwk.put("use", "sig");
    jwk.put("pub", B64.encodeToString(random("ML-DSA-65".equals(alg) ? 1952 : 2592)));
    return jwk;
  }

  /** A token in an ML-DSA algorithm with a random signature of the right length. */
  static String fakeToken(String kid, String alg, Map<String, Object> claims) {
    Map<String, Object> h = new LinkedHashMap<>();
    h.put("alg", alg);
    h.put("typ", "JWT");
    h.put("kid", kid);
    return B64.encodeToString(json(h).getBytes(StandardCharsets.UTF_8))
        + "."
        + B64.encodeToString(json(claims).getBytes(StandardCharsets.UTF_8))
        + "."
        + B64.encodeToString(random("ML-DSA-65".equals(alg) ? 3309 : 4627));
  }

  private static byte[] random(int size) {
    byte[] bytes = new byte[size];
    new SecureRandom().nextBytes(bytes);
    return bytes;
  }

  static String json(Object value) {
    try {
      return MAPPER.writeValueAsString(value);
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  private static byte[] fixed(BigInteger value) {
    byte[] raw = value.toByteArray();
    if (raw.length == 32) {
      return raw;
    }
    byte[] out = new byte[32];
    if (raw.length > 32) {
      return Arrays.copyOfRange(raw, raw.length - 32, raw.length);
    }
    System.arraycopy(raw, 0, out, 32 - raw.length, raw.length);
    return out;
  }
}
