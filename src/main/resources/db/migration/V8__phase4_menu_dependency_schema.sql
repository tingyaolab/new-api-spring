CREATE TABLE IF NOT EXISTS `two_fas` (
  `id` INT NOT NULL AUTO_INCREMENT COMMENT 'Two-factor record identifier',
  `user_id` INT NOT NULL COMMENT 'User identifier',
  `secret` VARCHAR(255) NOT NULL COMMENT 'TOTP secret',
  `is_enabled` TINYINT(1) NOT NULL DEFAULT 0 COMMENT 'Whether two-factor authentication is enabled',
  `failed_attempts` INT NOT NULL DEFAULT 0 COMMENT 'Consecutive failed verification attempts',
  `locked_until` DATETIME DEFAULT NULL COMMENT 'Verification lock expiration time',
  `last_used_at` DATETIME DEFAULT NULL COMMENT 'Last successful verification time',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'Creation time',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT 'Last update time',
  `deleted_at` DATETIME DEFAULT NULL COMMENT 'Soft deletion time',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_two_fas_user_id` (`user_id`),
  KEY `idx_two_fas_deleted_at` (`deleted_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='User two-factor authentication settings';

CREATE TABLE IF NOT EXISTS `two_fa_backup_codes` (
  `id` INT NOT NULL AUTO_INCREMENT COMMENT 'Backup code record identifier',
  `user_id` INT NOT NULL COMMENT 'User identifier',
  `code_hash` VARCHAR(255) NOT NULL COMMENT 'Hashed backup code',
  `is_used` TINYINT(1) NOT NULL DEFAULT 0 COMMENT 'Whether the backup code has been used',
  `used_at` DATETIME DEFAULT NULL COMMENT 'Backup code use time',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'Creation time',
  `deleted_at` DATETIME DEFAULT NULL COMMENT 'Soft deletion time',
  PRIMARY KEY (`id`),
  KEY `idx_two_fa_backup_codes_user_id` (`user_id`),
  KEY `idx_two_fa_backup_codes_deleted_at` (`deleted_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='User two-factor backup codes';

CREATE TABLE IF NOT EXISTS `passkey_credentials` (
  `id` INT NOT NULL AUTO_INCREMENT COMMENT 'Passkey credential identifier',
  `user_id` INT NOT NULL COMMENT 'User identifier',
  `credential_id` VARCHAR(512) NOT NULL COMMENT 'Base64 encoded credential identifier',
  `public_key` TEXT NOT NULL COMMENT 'Base64 encoded public key',
  `attestation_type` VARCHAR(255) DEFAULT NULL COMMENT 'Credential attestation type',
  `aaguid` VARCHAR(512) DEFAULT NULL COMMENT 'Authenticator AAGUID',
  `sign_count` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT 'Authenticator signature counter',
  `clone_warning` TINYINT(1) NOT NULL DEFAULT 0 COMMENT 'Whether clone warning is present',
  `user_present` TINYINT(1) NOT NULL DEFAULT 0 COMMENT 'Whether user presence was verified',
  `user_verified` TINYINT(1) NOT NULL DEFAULT 0 COMMENT 'Whether user verification was completed',
  `backup_eligible` TINYINT(1) NOT NULL DEFAULT 0 COMMENT 'Whether credential is backup eligible',
  `backup_state` TINYINT(1) NOT NULL DEFAULT 0 COMMENT 'Whether credential is currently backed up',
  `transports` TEXT DEFAULT NULL COMMENT 'Credential transport JSON',
  `attachment` VARCHAR(32) DEFAULT NULL COMMENT 'Authenticator attachment type',
  `last_used_at` DATETIME DEFAULT NULL COMMENT 'Last successful credential use time',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'Creation time',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT 'Last update time',
  `deleted_at` DATETIME DEFAULT NULL COMMENT 'Soft deletion time',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_passkey_credentials_user_id` (`user_id`),
  UNIQUE KEY `uk_passkey_credentials_credential_id` (`credential_id`),
  KEY `idx_passkey_credentials_deleted_at` (`deleted_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='User passkey credentials';

CREATE TABLE IF NOT EXISTS `prefill_groups` (
  `id` INT NOT NULL AUTO_INCREMENT COMMENT 'Prefill group identifier',
  `name` VARCHAR(64) NOT NULL COMMENT 'Unique group name',
  `type` VARCHAR(32) NOT NULL COMMENT 'Group type',
  `items` JSON DEFAULT NULL COMMENT 'Prefill JSON value',
  `description` VARCHAR(255) DEFAULT NULL COMMENT 'Group description',
  `created_time` BIGINT NOT NULL COMMENT 'Creation unix timestamp',
  `updated_time` BIGINT NOT NULL COMMENT 'Last update unix timestamp',
  `deleted_at` DATETIME DEFAULT NULL COMMENT 'Soft deletion time',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_prefill_groups_name` (`name`),
  KEY `idx_prefill_groups_type` (`type`),
  KEY `idx_prefill_groups_deleted_at` (`deleted_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Reusable prefill groups';
