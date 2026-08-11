CREATE TABLE `checkins` (
  `id` INT NOT NULL AUTO_INCREMENT COMMENT 'Check-in record identifier',
  `user_id` INT NOT NULL COMMENT 'Checked-in user identifier',
  `checkin_date` VARCHAR(10) NOT NULL COMMENT 'Check-in date in YYYY-MM-DD format',
  `quota_awarded` INT NOT NULL COMMENT 'Quota awarded for this check-in',
  `created_at` BIGINT NOT NULL COMMENT 'Created unix timestamp',
  PRIMARY KEY (`id`),
  UNIQUE KEY `idx_checkins_user_id_checkin_date` (`user_id`, `checkin_date`),
  KEY `idx_checkins_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Daily check-in records';
