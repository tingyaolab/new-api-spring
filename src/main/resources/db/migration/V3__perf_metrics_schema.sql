CREATE TABLE `perf_metrics` (
  `id` INT NOT NULL AUTO_INCREMENT COMMENT 'Performance metric identifier',
  `model_name` VARCHAR(128) NOT NULL COMMENT 'Model name',
  `group` VARCHAR(64) NOT NULL COMMENT 'Usage group',
  `bucket_ts` BIGINT NOT NULL COMMENT 'Bucket unix timestamp',
  `request_count` BIGINT NOT NULL DEFAULT 0 COMMENT 'Request count',
  `success_count` BIGINT NOT NULL DEFAULT 0 COMMENT 'Success request count',
  `total_latency_ms` BIGINT NOT NULL DEFAULT 0 COMMENT 'Total latency in milliseconds',
  `ttft_sum_ms` BIGINT NOT NULL DEFAULT 0 COMMENT 'Total time to first token in milliseconds',
  `ttft_count` BIGINT NOT NULL DEFAULT 0 COMMENT 'TTFT sample count',
  `output_tokens` BIGINT NOT NULL DEFAULT 0 COMMENT 'Output token count',
  `generation_ms` BIGINT NOT NULL DEFAULT 0 COMMENT 'Generation duration in milliseconds',
  PRIMARY KEY (`id`),
  UNIQUE KEY `idx_perf_model_group_bucket` (`model_name`, `group`, `bucket_ts`),
  KEY `idx_perf_bucket_ts` (`bucket_ts`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Relay performance metrics';
