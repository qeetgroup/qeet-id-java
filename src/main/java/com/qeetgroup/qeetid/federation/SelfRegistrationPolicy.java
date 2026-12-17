package com.qeetgroup.qeetid.federation;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * How an organization takes MCP clients that register themselves.
 *
 * @param enabled whether self-registered applications may sign its people in
 * @param scopes the most a self-registered application may ask for
 * @param approvalMode {@code "open"}, {@code "approval"} or {@code "trusted_only"}; others may be
 *     added
 * @param trustedDomains host names whose applications are trusted, each with its subdomains
 * @param updatedAt when it was last set; null while it is the default
 */
public record SelfRegistrationPolicy(
    boolean enabled,
    List<String> scopes,
    @JsonProperty("approval_mode") String approvalMode,
    @JsonProperty("trusted_domains") List<String> trustedDomains,
    @JsonProperty("updated_at") @Nullable Instant updatedAt) {}
