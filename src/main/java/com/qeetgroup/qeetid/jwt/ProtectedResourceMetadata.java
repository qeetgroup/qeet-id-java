package com.qeetgroup.qeetid.jwt;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.qeetgroup.qeetid.internal.Json;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * RFC 9728 protected resource metadata: what an MCP server protected by Qeet ID serves at {@code
 * /.well-known/oauth-protected-resource}, so MCP clients find Qeet ID (MCP authorization, revision
 * 2025-11-25).
 *
 * @param resource the service's canonical URL: the RFC 8707 resource its organization registered
 * @param authorizationServers Qeet ID's issuer
 * @param bearerMethodsSupported {@code header}
 * @param scopesSupported the scopes it accepts; null to leave them out
 */
public record ProtectedResourceMetadata(
    String resource,
    @JsonProperty("authorization_servers") List<String> authorizationServers,
    @JsonProperty("bearer_methods_supported") List<String> bearerMethodsSupported,
    @JsonProperty("scopes_supported") @Nullable List<String> scopesSupported) {

  /**
   * The metadata of {@code resource}, naming {@code authorizationServer}.
   *
   * @param resource an absolute https URL without a fragment (http only on localhost)
   * @param authorizationServer Qeet ID's issuer, the {@code issuer} of its discovery document
   * @param scopesSupported the scopes it accepts; empty to leave them out
   * @return the metadata
   * @throws IllegalArgumentException when either URL isn't usable
   */
  public static ProtectedResourceMetadata of(
      String resource, String authorizationServer, List<String> scopesSupported) {
    URI uri = parse(resource);
    String host = uri == null ? null : uri.getHost();
    boolean local = "localhost".equals(host) || "127.0.0.1".equals(host) || "[::1]".equals(host);
    if (uri == null
        || host == null
        || resource.contains("#")
        || !("https".equals(uri.getScheme()) || ("http".equals(uri.getScheme()) && local))) {
      throw new IllegalArgumentException(
          "resource is an absolute https URL without a fragment, as your organization registered"
              + " it.");
    }
    URI server = parse(authorizationServer);
    if (server == null || server.getScheme() == null || server.getHost() == null) {
      throw new IllegalArgumentException(
          "authorizationServer is Qeet ID's issuer, an absolute URL.");
    }
    return new ProtectedResourceMetadata(
        resource,
        List.of(authorizationServer),
        List.of("header"),
        scopesSupported.isEmpty() ? null : List.copyOf(scopesSupported));
  }

  /**
   * The metadata as JSON, to serve with {@code Content-Type: application/json}.
   *
   * @return the JSON text
   */
  public String toJson() {
    return new String(Json.write(this), StandardCharsets.UTF_8);
  }

  private static @Nullable URI parse(@Nullable String value) {
    if (value == null) {
      return null;
    }
    try {
      URI uri = new URI(value);
      return uri.isAbsolute() ? uri : null;
    } catch (URISyntaxException e) {
      return null;
    }
  }
}
