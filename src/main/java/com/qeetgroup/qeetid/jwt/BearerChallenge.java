package com.qeetgroup.qeetid.jwt;

import com.qeetgroup.qeetid.exception.AuthenticationException;
import com.qeetgroup.qeetid.exception.PermissionDeniedException;
import com.qeetgroup.qeetid.exception.TokenVerificationException;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A {@code WWW-Authenticate} Bearer challenge (RFC 6750 section 3, RFC 9728 section 5.1) an MCP
 * server answers a refused token with, pointing MCP clients to its protected resource metadata.
 *
 * @param status 401, or 403 for a missing scope
 * @param header the {@code WWW-Authenticate} header's value
 */
public record BearerChallenge(int status, String header) {

  /**
   * The challenge for a refused token: 403 and {@code insufficient_scope} for a {@code
   * TokenGuard}'s missing scope, 401 and {@code invalid_token} for any other refusal, and 401 alone
   * for none.
   *
   * @param error what refused the token; null when there was no token
   * @param resourceMetadataUrl the address of the protected resource metadata
   * @param scope the scopes the request needs, space-separated; null for none
   * @return the challenge
   */
  public static BearerChallenge forError(
      @Nullable Throwable error, String resourceMetadataUrl, @Nullable String scope) {
    if (error instanceof PermissionDeniedException denied
        && "insufficient_scope".equals(denied.code())) {
      return new BearerChallenge(
          403,
          header(resourceMetadataUrl, scope, "insufficient_scope", denied.apiError().message()));
    }
    boolean known =
        error instanceof AuthenticationException || error instanceof TokenVerificationException;
    return new BearerChallenge(
        401, header(resourceMetadataUrl, scope, known ? "invalid_token" : null, null));
  }

  /**
   * Builds the header's value: each parameter quoted and escaped, empty ones left out.
   *
   * @param resourceMetadataUrl the address of the protected resource metadata
   * @param scope the scopes the request needs, space-separated; null for none
   * @param error {@code invalid_token}, {@code insufficient_scope} or {@code invalid_request}; null
   *     for none
   * @param errorDescription a description for people; null for none
   * @return the header's value
   */
  public static String header(
      String resourceMetadataUrl,
      @Nullable String scope,
      @Nullable String error,
      @Nullable String errorDescription) {
    List<String> params = new ArrayList<>();
    add(params, "error", error);
    add(params, "error_description", errorDescription);
    add(params, "scope", scope);
    add(params, "resource_metadata", resourceMetadataUrl);
    return params.isEmpty() ? "Bearer" : "Bearer " + String.join(", ", params);
  }

  private static void add(List<String> params, String name, @Nullable String value) {
    if (value != null && !value.isEmpty()) {
      params.add(name + "=\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"");
    }
  }
}
