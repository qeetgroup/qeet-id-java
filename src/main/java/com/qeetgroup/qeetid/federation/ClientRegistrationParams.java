package com.qeetgroup.qeetid.federation;

import com.qeetgroup.qeetid.Params;
import java.util.List;

/** RFC 7591 client metadata a public client registers itself with. */
public final class ClientRegistrationParams extends Params {
  private ClientRegistrationParams(Builder builder) {
    super(builder);
  }

  /**
   * Starts building {@link ClientRegistrationParams}.
   *
   * @return a builder
   */
  public static Builder builder() {
    return new Builder();
  }

  /** Builds {@link ClientRegistrationParams}. */
  public static final class Builder extends Params.Builder<ClientRegistrationParams, Builder> {
    private Builder() {}

    /**
     * Where codes may be sent: https, or http on a loopback address for a native app; at most 10.
     * Required.
     *
     * @param redirectUris the value
     * @return this builder
     */
    public Builder redirectUris(List<String> redirectUris) {
      return set("redirect_uris", listOf(redirectUris));
    }

    /**
     * The name the consent screen shows, marked unverified.
     *
     * @param clientName the value
     * @return this builder
     */
    public Builder clientName(String clientName) {
      return set("client_name", nonNull(clientName, "clientName"));
    }

    /**
     * {@code authorization_code} (required) and {@code refresh_token}; others are dropped.
     *
     * @param grantTypes the value
     * @return this builder
     */
    public Builder grantTypes(List<String> grantTypes) {
      return set("grant_types", listOf(grantTypes));
    }

    /**
     * The scopes asked for, space-separated; only the server's are kept.
     *
     * @param scope the value
     * @return this builder
     */
    public Builder scope(String scope) {
      return set("scope", nonNull(scope, "scope"));
    }

    /**
     * The software's id.
     *
     * @param softwareId the value
     * @return this builder
     */
    public Builder softwareId(String softwareId) {
      return set("software_id", nonNull(softwareId, "softwareId"));
    }

    /**
     * The software's version.
     *
     * @param softwareVersion the value
     * @return this builder
     */
    public Builder softwareVersion(String softwareVersion) {
      return set("software_version", nonNull(softwareVersion, "softwareVersion"));
    }

    @Override
    public ClientRegistrationParams build() {
      require("redirect_uris", "redirectUris");
      set("token_endpoint_auth_method", "none");
      return new ClientRegistrationParams(this);
    }
  }
}
