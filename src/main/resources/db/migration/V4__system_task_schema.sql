CREATE TABLE `system_tasks` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT 'System task row identifier',
  `task_id` VARCHAR(64) NOT NULL COMMENT 'Business task identifier, prefixed with systask_',
  `type` VARCHAR(64) NOT NULL COMMENT 'Task type: log_cleanup/channel_test/model_update/midjourney_poll/async_task_poll',
  `status` VARCHAR(32) NOT NULL COMMENT 'Task status: pending/running/succeeded/failed',
  `active_key` VARCHAR(64) DEFAULT NULL COMMENT 'Unique active task key, null after terminal status',
  `payload` TEXT DEFAULT NULL COMMENT 'Task payload JSON',
  `state` TEXT DEFAULT NULL COMMENT 'Task progress state JSON',
  `result` TEXT DEFAULT NULL COMMENT 'Task result JSON',
  `error` TEXT DEFAULT NULL COMMENT 'Task error message',
  `locked_by` VARCHAR(128) DEFAULT NULL COMMENT 'Runner identifier currently holding the task',
  `created_at` BIGINT NOT NULL COMMENT 'Created unix timestamp',
  `updated_at` BIGINT NOT NULL COMMENT 'Updated unix timestamp',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_system_tasks_task_id` (`task_id`),
  UNIQUE KEY `uk_system_tasks_active_key` (`active_key`),
  KEY `idx_system_tasks_type_status_id` (`type`, `status`, `id`),
  KEY `idx_system_tasks_updated_at` (`updated_at`),
  KEY `idx_system_tasks_locked_by` (`locked_by`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='System background tasks';

CREATE TABLE `system_task_locks` (
  `type` VARCHAR(64) NOT NULL COMMENT 'Task type lock key',
  `task_id` VARCHAR(64) NOT NULL COMMENT 'Locked task identifier',
  `locked_by` VARCHAR(128) NOT NULL COMMENT 'Runner identifier holding this lock',
  `locked_until` BIGINT NOT NULL COMMENT 'Lease expiration unix timestamp',
  `updated_at` BIGINT NOT NULL COMMENT 'Updated unix timestamp',
  PRIMARY KEY (`type`),
  KEY `idx_system_task_locks_task_id` (`task_id`),
  KEY `idx_system_task_locks_locked_by` (`locked_by`),
  KEY `idx_system_task_locks_locked_until` (`locked_until`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='System task type leases';
