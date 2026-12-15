package com.qeetgroup.qeetid.operations;

import com.qeetgroup.qeetid.RequestOptions;
import com.qeetgroup.qeetid.internal.ApiRequest;
import com.qeetgroup.qeetid.internal.Paths;
import com.qeetgroup.qeetid.internal.Transport;

/**
 * Reads what protects the organization's stored secrets.
 *
 * <p>Get it from {@code qeetId.encryptionKeys()}. Safe for concurrent use.
 */
public final class EncryptionKeys {
  private final Transport http;

  /**
   * Used by the client; get this from {@code qeetId.encryptionKeys()}.
   *
   * @param http the client's transport
   */
  public EncryptionKeys(Transport http) {
    this.http = http;
  }

  /**
   * The data key's strength, custody and rotation. Needs {@code policy.read}; a {@code
   * NotFoundException} while the server has key management off.
   *
   * @param organizationId the organization's id
   * @return what protects the organization's stored secrets
   */
  public OrganizationEncryptionKeys get(String organizationId) {
    return get(organizationId, RequestOptions.none());
  }

  /**
   * The data key's strength, custody and rotation. With per-call settings: see {@link
   * #get(String)}.
   *
   * @param organizationId the organization's id
   * @param options per-call settings
   * @return what protects the organization's stored secrets
   */
  public OrganizationEncryptionKeys get(String organizationId, RequestOptions options) {
    return http.execute(
        ApiRequest.get(
            Paths.of("/v1/organizations/{organizationId}/encryption-keys", organizationId)),
        options,
        OrganizationEncryptionKeys.class);
  }
}
