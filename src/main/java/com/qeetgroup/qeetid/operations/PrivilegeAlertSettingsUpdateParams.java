package com.qeetgroup.qeetid.operations;

import com.qeetgroup.qeetid.Params;
import java.util.Collection;
import java.util.Map;

/**
 * The dormant-admin and grant-spike alert settings. An update replaces every part, so each is
 * required. Values other than the saved ones or the defaults need the {@code privilege_alerts} plan
 * feature.
 */
public final class PrivilegeAlertSettingsUpdateParams extends Params {
  private PrivilegeAlertSettingsUpdateParams(Builder builder) {
    super(builder);
  }

  /**
   * Starts building {@link PrivilegeAlertSettingsUpdateParams}.
   *
   * @return a builder
   */
  public static Builder builder() {
    return new Builder();
  }

  /** Builds {@link PrivilegeAlertSettingsUpdateParams}. */
  public static final class Builder
      extends Params.Builder<PrivilegeAlertSettingsUpdateParams, Builder> {
    private Builder() {}

    /**
     * The alerts on an administrator unused for {@code days}, and on its return. Required.
     *
     * @param enabled whether they are on
     * @param days 14 to 365
     * @return this builder
     */
    public Builder dormantAdmins(boolean enabled, int days) {
      return set("dormant_admins", Map.of("enabled", enabled, "days", days));
    }

    /**
     * The alerts on unusually many grants in an hour. Required.
     *
     * @param enabled whether they are on
     * @param minGrants never alert on fewer in an hour: 3 to 1000
     * @return this builder
     */
    public Builder grantSpikes(boolean enabled, int minGrants) {
      return set("grant_spikes", Map.of("enabled", enabled, "min_grants", minGrants));
    }

    /**
     * Who the alerts are emailed to. Required.
     *
     * @param owners the organization's active owners
     * @param userIds up to 20 active members, by id
     * @param emails up to 5 other bare addresses
     * @return this builder
     */
    public Builder recipients(
        boolean owners, Collection<String> userIds, Collection<String> emails) {
      return set(
          "recipients",
          Map.of("owners", owners, "user_ids", listOf(userIds), "emails", listOf(emails)));
    }

    @Override
    public PrivilegeAlertSettingsUpdateParams build() {
      require("dormant_admins", "dormantAdmins");
      require("grant_spikes", "grantSpikes");
      require("recipients", "recipients");
      return new PrivilegeAlertSettingsUpdateParams(this);
    }
  }
}
