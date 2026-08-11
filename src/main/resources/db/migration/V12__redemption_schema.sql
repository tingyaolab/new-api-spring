CREATE TABLE `redemptions` (
  `id` INT NOT NULL AUTO_INCREMENT COMMENT 'Redemption code identifier',
  `user_id` INT NOT NULL COMMENT 'Administrator who created the code',
  `key` CHAR(32) NOT NULL COMMENT 'Unique 32-character redemption key',
  `status` INT NOT NULL DEFAULT 1 COMMENT 'Status: 1=enabled, 2=disabled, 3=used',
  `name` VARCHAR(255) NOT NULL COMMENT 'Administrator-defined redemption code name',
  `quota` INT NOT NULL DEFAULT 100 COMMENT 'Quota delta applied during redemption',
  `created_time` BIGINT NOT NULL COMMENT 'Created unix timestamp',
  `redeemed_time` BIGINT NOT NULL DEFAULT 0 COMMENT 'Redeemed unix timestamp, 0 means unused',
  `used_user_id` INT NOT NULL DEFAULT 0 COMMENT 'User who redeemed the code, 0 means unused',
  `expired_time` BIGINT NOT NULL DEFAULT 0 COMMENT 'Expiry unix timestamp, 0 means never expires',
  `deleted_at` DATETIME DEFAULT NULL COMMENT 'Soft deletion time',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_redemptions_key` (`key`),
  KEY `idx_redemptions_name` (`name`),
  KEY `idx_redemptions_deleted_at` (`deleted_at`),
  KEY `idx_redemptions_status_expired_time` (`status`, `expired_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Redemption code records';
