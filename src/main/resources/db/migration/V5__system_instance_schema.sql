CREATE TABLE `system_instances` (
  `node_name` VARCHAR(128) NOT NULL COMMENT 'System instance node name',
  `info` TEXT DEFAULT NULL COMMENT 'Instance info JSON: node/role/runtime/host/resources',
  `started_at` BIGINT NOT NULL COMMENT 'Process start unix timestamp',
  `last_seen_at` BIGINT NOT NULL COMMENT 'Last heartbeat unix timestamp',
  `created_at` BIGINT NOT NULL COMMENT 'Created unix timestamp',
  `updated_at` BIGINT NOT NULL COMMENT 'Updated unix timestamp',
  PRIMARY KEY (`node_name`),
  KEY `idx_system_instances_started_at` (`started_at`),
  KEY `idx_system_instances_last_seen_at` (`last_seen_at`),
  KEY `idx_system_instances_updated_at` (`updated_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='System instance heartbeat registry';
