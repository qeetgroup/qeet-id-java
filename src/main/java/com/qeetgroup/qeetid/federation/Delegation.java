package com.qeetgroup.qeetid.federation;

import com.qeetgroup.qeetid.RequestOptions;
import com.qeetgroup.qeetid.internal.ApiRequest;
import com.qeetgroup.qeetid.internal.Paths;
import com.qeetgroup.qeetid.internal.Transport;

/**
 * The organization's ceilings on delegation by token exchange, and explanations of its delegated
 * tokens.
 *
 * <p>Get it from {@code qeetId.applications().delegation()}. Safe for concurrent use.
 */
public final class Delegation {
  private final Transport http;

  /**
   * Used by the client; get this from its parent resource.
   *
   * @param http the client's transport
   */
  public Delegation(Transport http) {
    this.http = http;
  }

  /**
   * The policy, or the default when the organization set none.
   *
   * @param organizationId the organization's id
   * @return the policy
   */
  public DelegationPolicy getPolicy(String organizationId) {
    return getPolicy(organizationId, RequestOptions.none());
  }

  /**
   * The policy. With per-call settings: see {@link #getPolicy(String)}.
   *
   * @param organizationId the organization's id
   * @param options per-call settings
   * @return the policy
   */
  public DelegationPolicy getPolicy(String organizationId, RequestOptions options) {
    return http.execute(
        ApiRequest.get(
            Paths.of("/v1/organizations/{organizationId}/oidc/delegation-policy", organizationId)),
        options,
        DelegationPolicy.class);
  }

  /**
   * Replaces the policy. Needs {@code connection.write}, a recent step-up and a plan with token
   * exchange.
   *
   * @param organizationId the organization's id
   * @param params the new policy
   * @return the policy
   */
  public DelegationPolicy setPolicy(String organizationId, DelegationPolicyParams params) {
    return setPolicy(organizationId, params, RequestOptions.none());
  }

  /**
   * Replaces the policy. With per-call settings: see {@link #setPolicy(String,
   * DelegationPolicyParams)}.
   *
   * @param organizationId the organization's id
   * @param params the new policy
   * @param options per-call settings
   * @return the policy
   */
  public DelegationPolicy setPolicy(
      String organizationId, DelegationPolicyParams params, RequestOptions options) {
    return http.execute(
        ApiRequest.of(
                "PUT",
                Paths.of(
                    "/v1/organizations/{organizationId}/oidc/delegation-policy", organizationId))
            .json(params),
        options,
        DelegationPolicy.class);
  }

  /**
   * Explains one delegated token by its jti (an audit event's {@code token_id}). Needs {@code
   * audit.read}.
   *
   * @param organizationId the organization's id
   * @param tokenId the token's jti
   * @return the explanation
   */
  public DelegationExplanation explain(String organizationId, String tokenId) {
    return explain(organizationId, tokenId, RequestOptions.none());
  }

  /**
   * Explains one delegated token. With per-call settings: see {@link #explain(String, String)}.
   *
   * @param organizationId the organization's id
   * @param tokenId the token's jti
   * @param options per-call settings
   * @return the explanation
   */
  public DelegationExplanation explain(
      String organizationId, String tokenId, RequestOptions options) {
    return http.execute(
        ApiRequest.get(
            Paths.of(
                "/v1/organizations/{organizationId}/oidc/delegations/{tokenId}",
                organizationId,
                tokenId)),
        options,
        DelegationExplanation.class);
  }
}
