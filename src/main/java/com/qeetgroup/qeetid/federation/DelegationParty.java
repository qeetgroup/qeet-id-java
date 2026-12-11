package com.qeetgroup.qeetid.federation;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;

/**
 * The person a token is about, or one actor in its delegation chain.
 *
 * @param sub the party's id
 * @param actorType {@code agent}, {@code service} or {@code user}
 * @param agentId the agent's id when the party is one, or null
 */
public record DelegationParty(
    String sub,
    @JsonProperty("actor_type") String actorType,
    @JsonProperty("agent_id") @Nullable String agentId) {}
