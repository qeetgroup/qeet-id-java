package com.qeetgroup.qeetid.federation;

/**
 * A scope a token exchange left out, and why.
 *
 * @param scope the scope
 * @param reason {@code client_not_registered}, {@code not_consented}, {@code actor_lacks}, {@code
 *     organization_ceiling} or {@code not_requested}
 */
public record ScopeRemoval(String scope, String reason) {}
