package com.qeetgroup.qeetid.federation;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Who may act for the organization's people (RFC 8693 section 4.4 {@code may_act}, as policy).
 *
 * @param actorTypes the kinds of actor allowed: {@code agent}, {@code service}, {@code user}
 * @param actors when not null, the only agents, service principals or people that may act
 * @param agentsActFor {@code members}, or {@code sponsor} to let an agent act only for its sponsor
 */
public record MayAct(
    @JsonProperty("actor_types") List<String> actorTypes,
    @JsonInclude(JsonInclude.Include.ALWAYS) @JsonSetter(nulls = Nulls.SET)
        @Nullable List<String> actors,
    @JsonProperty("agents_act_for") String agentsActFor) {}
