package com.qeetgroup.qeetid.federation;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The organization's ceilings on delegation by token exchange.
 *
 * @param maxDepth how many exchanges deep a token may be, 1 to 5
 * @param scopes the only scopes a delegated token may hold, or null for no list of its own
 * @param mayAct who may act for its people
 * @param updatedAt when it last changed, or null while the organization keeps the default
 */
public record DelegationPolicy(
    @JsonProperty("max_depth") int maxDepth,
    @JsonInclude(JsonInclude.Include.ALWAYS) @JsonSetter(nulls = Nulls.SET)
        @Nullable List<String> scopes,
    @JsonProperty("may_act") MayAct mayAct,
    @JsonProperty("updated_at") @Nullable Instant updatedAt) {}
