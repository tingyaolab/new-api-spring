CREATE TABLE `authz_roles` (
  `id` INT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'Authorization role ID',
  `key` VARCHAR(64) NOT NULL COMMENT 'Stable role key, such as root or admin',
  `name` VARCHAR(100) NOT NULL COMMENT 'Display name',
  `description` TEXT DEFAULT NULL COMMENT 'Role description',
  `built_in` TINYINT(1) NOT NULL DEFAULT 0 COMMENT 'Whether this is a built-in role',
  `enabled` TINYINT(1) NOT NULL DEFAULT 1 COMMENT 'Whether this role is enabled',
  `sort` INT NOT NULL DEFAULT 0 COMMENT 'Display order',
  `created_at` BIGINT NOT NULL DEFAULT 0 COMMENT 'Created unix timestamp',
  `updated_at` BIGINT NOT NULL DEFAULT 0 COMMENT 'Updated unix timestamp',
  PRIMARY KEY (`id`),
  UNIQUE KEY `idx_authz_roles_key` (`key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Authorization role registry';

CREATE TABLE `casbin_rule` (
  `id` INT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'Casbin policy row ID',
  `ptype` VARCHAR(100) NOT NULL DEFAULT '' COMMENT 'Policy type, usually p or g',
  `v0` VARCHAR(100) NOT NULL DEFAULT '' COMMENT 'Policy subject',
  `v1` VARCHAR(100) NOT NULL DEFAULT '' COMMENT 'Policy object/resource',
  `v2` VARCHAR(100) NOT NULL DEFAULT '' COMMENT 'Policy action',
  `v3` VARCHAR(100) NOT NULL DEFAULT '' COMMENT 'Policy effect, allow or deny',
  `v4` VARCHAR(100) NOT NULL DEFAULT '' COMMENT 'Reserved policy column',
  `v5` VARCHAR(100) NOT NULL DEFAULT '' COMMENT 'Reserved policy column',
  PRIMARY KEY (`id`),
  UNIQUE KEY `idx_casbin_rule_unique` (`ptype`, `v0`, `v1`, `v2`, `v3`, `v4`, `v5`),
  KEY `idx_casbin_rule` (`ptype`, `v0`, `v1`, `v2`, `v3`, `v4`, `v5`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Authorization policy rules';
