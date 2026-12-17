package com.qeetgroup.qeetid.operations;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * The result of suspending the account an anomaly is about.
 *
 * @param userId the suspended account's id
 * @param suspended false when the account already was suspended
 * @param resolution {@code "suspended"}
 */
public record AnomalySuspension(
    @JsonProperty("user_id") String userId, boolean suspended, String resolution) {}
