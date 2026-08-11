CREATE TABLE `topups` (
  `id` INT NOT NULL AUTO_INCREMENT COMMENT 'Topup order identifier',
  `user_id` INT NOT NULL COMMENT 'Topup user identifier',
  `amount` BIGINT NOT NULL COMMENT 'Normalized topup amount used to calculate credited quota',
  `money` DECIMAL(18,2) NOT NULL COMMENT 'Mock payment money snapshot',
  `trade_no` VARCHAR(255) NOT NULL COMMENT 'Unique local trade number',
  `payment_method` VARCHAR(50) NOT NULL COMMENT 'Payment method, mock for local simulation',
  `payment_provider` VARCHAR(50) NOT NULL COMMENT 'Payment provider, mock for local simulation',
  `mock_session_id` VARCHAR(64) NOT NULL COMMENT 'Local mock payment session identifier',
  `status` VARCHAR(32) NOT NULL COMMENT 'Order status: pending/success/failed/expired',
  `create_time` BIGINT NOT NULL COMMENT 'Created unix timestamp',
  `complete_time` BIGINT NOT NULL DEFAULT 0 COMMENT 'Completed unix timestamp, 0 means pending',
  `completed_by` INT DEFAULT NULL COMMENT 'Administrator identifier that completed the mock order',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_topups_trade_no` (`trade_no`),
  UNIQUE KEY `uk_topups_mock_session_id` (`mock_session_id`),
  KEY `idx_topups_user_create_time` (`user_id`, `create_time`),
  KEY `idx_topups_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Mock topup orders';
