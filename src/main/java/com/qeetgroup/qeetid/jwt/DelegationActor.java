package com.qeetgroup.qeetid.jwt;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * One actor in a delegated token's RFC 8693 chain, without the actors nested under it.
 *
 * @param sub the actor's id: an agent's, a service principal's or a person's
 * @param actorType {@code agent}, {@code service} or {@code user}, or null
 * @param agentId the agent's id when the actor is one, or null
 */
public record DelegationActor(String sub, @Nullable String actorType, @Nullable String agentId) {

  /** The server allows five exchanges; reading stops well past that. */
  private static final int MAX_CHAIN = 16;

  /**
   * Lists the actors of an {@code act} claim from the first to act for the subject to the current
   * one.
   *
   * @param act the {@code act} claim, as a map, or null
   * @return the chain; empty when nobody acts
   */
  public static List<DelegationActor> chainOf(@Nullable Object act) {
    List<DelegationActor> out = new ArrayList<>();
    Object current = act;
    while (current instanceof Map<?, ?> entry
        && entry.get("sub") instanceof String sub
        && out.size() < MAX_CHAIN) {
      out.add(
          0,
          new DelegationActor(
              sub,
              entry.get("actor_type") instanceof String type ? type : null,
              entry.get("agent_id") instanceof String agent ? agent : null));
      current = entry.get("act");
    }
    return Collections.unmodifiableList(out);
  }
}
