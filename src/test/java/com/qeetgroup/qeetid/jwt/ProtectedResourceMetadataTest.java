package com.qeetgroup.qeetid.jwt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.qeetgroup.qeetid.exception.ApiError;
import com.qeetgroup.qeetid.exception.AuthenticationException;
import com.qeetgroup.qeetid.exception.PermissionDeniedException;
import com.qeetgroup.qeetid.exception.TokenVerificationException;
import com.qeetgroup.qeetid.exception.TokenVerificationException.Reason;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ProtectedResourceMetadataTest {
  private static final String RESOURCE = "https://mcp.brightleaffoods.in";
  private static final String METADATA = RESOURCE + "/.well-known/oauth-protected-resource";

  @Test
  void namesTheResourceAndQeetId() {
    ProtectedResourceMetadata metadata =
        ProtectedResourceMetadata.of(RESOURCE, "https://api.id.qeet.in", List.of("files:read"));
    assertEquals(
        "{\"resource\":\"https://mcp.brightleaffoods.in\",\"authorization_servers\":[\"https://api.id.qeet.in\"],"
            + "\"bearer_methods_supported\":[\"header\"],\"scopes_supported\":[\"files:read\"]}",
        metadata.toJson());
    assertEquals(
        "{\"resource\":\"http://localhost:8080/mcp\",\"authorization_servers\":[\"https://api.id.qeet.in\"],"
            + "\"bearer_methods_supported\":[\"header\"]}",
        ProtectedResourceMetadata.of(
                "http://localhost:8080/mcp", "https://api.id.qeet.in", List.of())
            .toJson());
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "mcp.brightleaffoods.in",
        "https://mcp.brightleaffoods.in/#tools",
        "http://mcp.brightleaffoods.in",
        ""
      })
  void refusesABadResource(String resource) {
    assertThrows(
        IllegalArgumentException.class,
        () -> ProtectedResourceMetadata.of(resource, "https://api.id.qeet.in", List.of()));
  }

  @Test
  void refusesABadAuthorizationServer() {
    assertThrows(
        IllegalArgumentException.class,
        () -> ProtectedResourceMetadata.of(RESOURCE, "qeet", List.of()));
  }

  @Test
  void quotesEscapesAndDropsEmptyValues() {
    assertEquals(
        "Bearer scope=\"files:read\", resource_metadata=\"" + METADATA + "\"",
        BearerChallenge.header(METADATA, "files:read", null, null));
    assertEquals(
        "Bearer error=\"invalid_token\", error_description=\"a \\\"bad\\\" \\\\ one\", resource_metadata=\""
            + METADATA
            + "\"",
        BearerChallenge.header(METADATA, "", "invalid_token", "a \"bad\" \\ one"));
  }

  @Test
  void answersAMissingScope403AndAnythingElse401() {
    PermissionDeniedException scope =
        new PermissionDeniedException(
            ApiError.of(403, "insufficient_scope", "The token lacks the scope files:write."));
    assertEquals(
        new BearerChallenge(
            403,
            "Bearer error=\"insufficient_scope\", error_description=\"The token lacks the scope"
                + " files:write.\", scope=\"files:write\", resource_metadata=\""
                + METADATA
                + "\""),
        BearerChallenge.forError(scope, METADATA, "files:write"));
    for (Throwable error :
        List.of(
            new AuthenticationException(ApiError.of(401, "invalid_token", "inactive")),
            new TokenVerificationException(Reason.TOKEN_EXPIRED, "expired"),
            new TokenVerificationException(Reason.INVALID_ORGANIZATION, "another organization"))) {
      assertEquals(
          new BearerChallenge(
              401, "Bearer error=\"invalid_token\", resource_metadata=\"" + METADATA + "\""),
          BearerChallenge.forError(error, METADATA, null));
    }
    assertEquals(
        new BearerChallenge(401, "Bearer resource_metadata=\"" + METADATA + "\""),
        BearerChallenge.forError(null, METADATA, null));
  }
}
