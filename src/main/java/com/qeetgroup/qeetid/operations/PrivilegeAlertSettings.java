package com.qeetgroup.qeetid.operations;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * An organization's dormant-admin and grant-spike alerts: when each fires and who is emailed.
 * Replaced whole on update, with {@link PrivilegeAlertSettingsUpdateParams}.
 *
 * @param organizationId the organization's id
 * @param dormantAdmins the alerts on an unused administrator and its return
 * @param grantSpikes the alerts on unusually many grants in an hour
 * @param recipients who the alerts are emailed to
 * @param updatedAt when they were last saved; null for the defaults
 */
public record PrivilegeAlertSettings(
    @JsonProperty("organization_id") String organizationId,
    @JsonProperty("dormant_admins") DormantAdmins dormantAdmins,
    @JsonProperty("grant_spikes") GrantSpikes grantSpikes,
    Recipients recipients,
    @JsonProperty("updated_at") @Nullable Instant updatedAt) {

  /**
   * Alerts on an administrator unused for {@code days}, and on its return.
   *
   * @param enabled whether they are on
   * @param days 14 to 365; 60 by default
   */
  public record DormantAdmins(boolean enabled, int days) {}

  /**
   * Alerts on unusually many grants in an hour.
   *
   * @param enabled whether they are on
   * @param minGrants never alert on fewer in an hour: 3 to 1000, 10 by default
   */
  public record GrantSpikes(boolean enabled, @JsonProperty("min_grants") int minGrants) {}

  /**
   * Who the alerts are emailed to; the account an alert is about never is.
   *
   * @param owners the organization's active owners
   * @param userIds up to 20 active members, by id
   * @param emails up to 5 other bare addresses
   */
  public record Recipients(
      boolean owners, @JsonProperty("user_ids") List<String> userIds, List<String> emails) {}
}
