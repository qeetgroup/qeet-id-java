package com.qeetgroup.qeetid.federation;

import com.qeetgroup.qeetid.Params;
import java.util.List;

/** Replaces an organization's self-registration policy; what is left out takes its default. */
public final class SelfRegistrationPolicyParams extends Params {
  private SelfRegistrationPolicyParams(Builder builder) {
    super(builder);
  }

  /**
   * Starts building {@link SelfRegistrationPolicyParams}.
   *
   * @return a builder
   */
  public static Builder builder() {
    return new Builder();
  }

  /** Builds {@link SelfRegistrationPolicyParams}. */
  public static final class Builder extends Params.Builder<SelfRegistrationPolicyParams, Builder> {
    private Builder() {}

    /**
     * Whether self-registered applications may sign the organization's people in. Required.
     *
     * @param enabled the value
     * @return this builder
     */
    public Builder enabled(boolean enabled) {
      return set("enabled", enabled);
    }

    /**
     * The most a self-registered application may ask for; left out, openid, profile and email.
     *
     * @param scopes the value
     * @return this builder
     */
    public Builder scopes(List<String> scopes) {
      return set("scopes", listOf(scopes));
    }

    /**
     * {@code "open"} (the default), {@code "approval"} or {@code "trusted_only"}.
     *
     * @param approvalMode the value
     * @return this builder
     */
    public Builder approvalMode(String approvalMode) {
      return set("approval_mode", nonNull(approvalMode, "approvalMode"));
    }

    /**
     * Host names whose applications are trusted, each with its subdomains; at most 50.
     *
     * @param trustedDomains the value
     * @return this builder
     */
    public Builder trustedDomains(List<String> trustedDomains) {
      return set("trusted_domains", listOf(trustedDomains));
    }

    @Override
    public SelfRegistrationPolicyParams build() {
      require("enabled", "enabled");
      return new SelfRegistrationPolicyParams(this);
    }
  }
}
