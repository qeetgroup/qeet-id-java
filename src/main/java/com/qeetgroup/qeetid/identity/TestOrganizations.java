package com.qeetgroup.qeetid.identity;

import com.qeetgroup.qeetid.ListResult;
import com.qeetgroup.qeetid.RequestOptions;
import com.qeetgroup.qeetid.internal.ApiRequest;
import com.qeetgroup.qeetid.internal.Paths;
import com.qeetgroup.qeetid.internal.Transport;

/**
 * An organization's test organizations: organizations of their own for development or staging, with
 * the parent's plan and no billing. An API key may list and read them; creating, joining, resetting
 * and deleting one are a signed-in person's actions, and refuse an API key.
 *
 * <p>Get it from {@code qeetId.organizations().testOrganizations()}. Safe for concurrent use.
 */
public final class TestOrganizations {
  private final Transport http;

  /**
   * Used by the client; get this from its parent resource.
   *
   * @param http the client's transport
   */
  public TestOrganizations(Transport http) {
    this.http = http;
  }

  /**
   * Lists the organization's test organizations, newest first. {@link ListResult#truncated()} is
   * set when the server's cap cut the list.
   *
   * @param organizationId the organization's id
   * @return the list
   */
  public ListResult<Organization> list(String organizationId) {
    return list(organizationId, RequestOptions.none());
  }

  /**
   * Lists the organization's test organizations. With per-call settings: see {@link #list(String)}.
   *
   * @param organizationId the organization's id
   * @param options per-call settings
   * @return the list
   */
  public ListResult<Organization> list(String organizationId, RequestOptions options) {
    return http.list(
        ApiRequest.get(
            Paths.of("/v1/organizations/{organizationId}/test-organizations", organizationId)),
        Organization.class,
        options);
  }

  /**
   * Fetches one of the organization's test organizations; any other id is a {@code
   * NotFoundException}.
   *
   * @param organizationId the organization's id
   * @param testOrganizationId the test organization's id
   * @return the test organization
   */
  public Organization get(String organizationId, String testOrganizationId) {
    return get(organizationId, testOrganizationId, RequestOptions.none());
  }

  /**
   * Fetches one of the organization's test organizations. With per-call settings: see {@link
   * #get(String, String)}.
   *
   * @param organizationId the organization's id
   * @param testOrganizationId the test organization's id
   * @param options per-call settings
   * @return the test organization
   */
  public Organization get(
      String organizationId, String testOrganizationId, RequestOptions options) {
    return http.execute(
        ApiRequest.get(
            Paths.of(
                "/v1/organizations/{organizationId}/test-organizations/{testOrganizationId}",
                organizationId,
                testOrganizationId)),
        options,
        Organization.class);
  }
}
