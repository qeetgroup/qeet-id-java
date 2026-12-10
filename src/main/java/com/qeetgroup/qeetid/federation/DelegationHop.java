package com.qeetgroup.qeetid.federation;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * One token exchange in a delegation chain, and how the scopes narrowed.
 *
 * @param depth how many exchanges deep the token it issued is
 * @param grant the RFC 8693 grant type
 * @param tokenId the jti of the token it issued
 * @param parentTokenId the jti of the token it exchanged
 * @param clientId the application that exchanged it
 * @param actor the actor it named, or null for an exchange without one, which keeps the chain
 * @param scopesHeld the scopes of the token it exchanged
 * @param scopesGranted the scopes of the token it issued
 * @param scopesRemoved each scope left out, and why
 * @param resource the RFC 8707 resource the token was issued for, or null
 * @param exchangedAt when it happened
 * @param expiresAt when the token it issued expires
 */
public record DelegationHop(
    int depth,
    String grant,
    @JsonProperty("token_id") String tokenId,
    @JsonProperty("parent_token_id") String parentTokenId,
    @JsonProperty("client_id") String clientId,
    @Nullable DelegationParty actor,
    @JsonProperty("scopes_held") List<String> scopesHeld,
    @JsonProperty("scopes_granted") List<String> scopesGranted,
    @JsonProperty("scopes_removed") List<ScopeRemoval> scopesRemoved,
    @Nullable String resource,
    @JsonProperty("exchanged_at") Instant exchangedAt,
    @JsonProperty("expires_at") Instant expiresAt) {}
