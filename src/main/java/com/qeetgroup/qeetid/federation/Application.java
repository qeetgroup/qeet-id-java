package com.qeetgroup.qeetid.federation;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * An application: an OAuth 2.0 / OpenID Connect client that signs people in with Qeet ID.
 *
 * @param id its id
 * @param organizationId the organization's id
 * @param clientId The OAuth {@code client_id}.
 * @param type {@code "confidential"} (has a secret) or {@code "public"} (a browser or mobile app).
 *     One of {@code "confidential"}, {@code "public"}; others may be added
 * @param name its name
 * @param redirectUris the redirect uris
 * @param postLogoutUris Where the application may send people after sign-out.
 * @param grantTypes the grant types
 * @param scopes the scopes
 * @param createdAt when it was created
 * @param pkceExemptUntil When a confidential application's exemption from PKCE ends; null for none.
 * @param backchannelLogoutUri Receives a signed logout token when someone it signed in signs out;
 *     empty for none.
 * @param frontchannelLogoutUri Loaded by the hosted signed-out page; empty for none.
 * @param logoUri the logo uri
 * @param clientUri the client uri
 * @param webOrigins Browser origins allowed to call the token endpoints.
 * @param registration How it came: {@code "administrator"}, or self-registered by an MCP client
 *     ({@code "dynamic"}, {@code "metadata_document"}); others may be added
 * @param externalClientId The client ID a self-registered application presents; empty for an
 *     administrator's.
 * @param verified False for a self-registered application.
 * @param pendingApproval A self-registered application nobody signs in to until an administrator
 *     approves it.
 * @param approvedAt when it was approved; null when not approved, or an administrator's
 * @param approvedBy who approved it; null when it needed no approval
 * @param lastUsedAt when someone last started signing in through a self-registered application
 */
public record Application(
    String id,
    @JsonProperty("organization_id") String organizationId,
    @JsonProperty("client_id") String clientId,
    String type,
    String name,
    @JsonProperty("redirect_uris") List<String> redirectUris,
    @JsonProperty("post_logout_uris") List<String> postLogoutUris,
    @JsonProperty("grant_types") List<String> grantTypes,
    List<String> scopes,
    @JsonProperty("created_at") Instant createdAt,
    @JsonProperty("pkce_exempt_until") @Nullable Instant pkceExemptUntil,
    @JsonProperty("backchannel_logout_uri") String backchannelLogoutUri,
    @JsonProperty("frontchannel_logout_uri") String frontchannelLogoutUri,
    @JsonProperty("logo_uri") String logoUri,
    @JsonProperty("client_uri") String clientUri,
    @JsonProperty("web_origins") List<String> webOrigins,
    @Nullable String registration,
    @JsonProperty("external_client_id") @Nullable String externalClientId,
    boolean verified,
    @JsonProperty("pending_approval") boolean pendingApproval,
    @JsonProperty("approved_at") @Nullable Instant approvedAt,
    @JsonProperty("approved_by") @Nullable String approvedBy,
    @JsonProperty("last_used_at") @Nullable Instant lastUsedAt) {}
