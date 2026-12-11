package com.qeetgroup.qeetid.federation;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/**
 * A token's delegation chain explained: the person it is about, every actor, each hop's scope
 * reduction, a one-line summary and the same as readable lines.
 *
 * @param tokenId the token's jti
 * @param subject the person it is about
 * @param chain the actors, the first to act for the subject first
 * @param scope the token's scopes
 * @param depth how many exchanges deep it is
 * @param maxDepth the organization's current ceiling
 * @param complete false when an earlier hop's record is gone
 * @param hops the exchanges, the first first
 * @param summary the explanation in one sentence
 * @param trace the explanation as readable lines
 */
public record DelegationExplanation(
    @JsonProperty("token_id") String tokenId,
    DelegationParty subject,
    List<DelegationParty> chain,
    List<String> scope,
    int depth,
    @JsonProperty("max_depth") int maxDepth,
    boolean complete,
    List<DelegationHop> hops,
    String summary,
    List<String> trace) {}
