CREATE TABLE `custom_oauth_providers` (
  `id` INT NOT NULL AUTO_INCREMENT COMMENT 'Provider ID',
  `name` VARCHAR(64) NOT NULL COMMENT 'Display name',
  `slug` VARCHAR(64) NOT NULL COMMENT 'URL identifier',
  `icon` VARCHAR(128) NOT NULL DEFAULT '' COMMENT 'Icon name',
  `enabled` TINYINT(1) NOT NULL DEFAULT 0 COMMENT 'Whether enabled',
  `client_id` VARCHAR(256) NOT NULL DEFAULT '' COMMENT 'OAuth client ID',
  `client_secret` VARCHAR(512) NOT NULL DEFAULT '' COMMENT 'OAuth client secret',
  `authorization_endpoint` VARCHAR(512) NOT NULL DEFAULT '' COMMENT 'Authorization URL',
  `token_endpoint` VARCHAR(512) NOT NULL DEFAULT '' COMMENT 'Token URL',
  `user_info_endpoint` VARCHAR(512) NOT NULL DEFAULT '' COMMENT 'User info URL',
  `scopes` VARCHAR(256) NOT NULL DEFAULT 'openid profile email' COMMENT 'OAuth scopes',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'Created time',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT 'Updated time',
  PRIMARY KEY (`id`),
  UNIQUE KEY `idx_custom_oauth_providers_slug` (`slug`)
) COMMENT='Custom OAuth providers';
