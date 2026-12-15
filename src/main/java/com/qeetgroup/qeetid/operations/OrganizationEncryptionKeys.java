package com.qeetgroup.qeetid.operations;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * What protects an organization's stored secrets.
 *
 * @param algorithm how stored secrets are sealed, such as {@code "AES-256-GCM"}
 * @param strengthBits the data key's size: 128, 192 or 256
 * @param custody where the data key is kept: {@code "aws_kms"} (wrapped by a master key in AWS KMS)
 *     or {@code "server_setting"} (a setting given to the server); others may be added
 * @param lastRotatedAt when the data key last changed; null when it hasn't since records began
 * @param rotationDays how often the data key changes; also at once on suspicion
 * @param backupsKeptDays how long backups are kept, so how long a deleted organization's data stays
 *     in them after it is purged
 * @param purgeAfterDays how long a deleted organization waits, and can be restored, before its data
 *     is purged
 */
public record OrganizationEncryptionKeys(
    String algorithm,
    @JsonProperty("strength_bits") int strengthBits,
    String custody,
    @JsonProperty("last_rotated_at") @Nullable Instant lastRotatedAt,
    @JsonProperty("rotation_days") int rotationDays,
    @JsonProperty("backups_kept_days") int backupsKeptDays,
    @JsonProperty("purge_after_days") int purgeAfterDays) {}
