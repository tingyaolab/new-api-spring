-- Go 的 tokens.key 保存不含 sk- 的随机原始值。
-- 当前 TokenKeyCodec 尚未启用加密，此迁移只规范历史明文记录。
UPDATE `tokens`
SET `key_ciphertext` = SUBSTRING(`key_ciphertext`, 4),
    `key_prefix` = SUBSTRING(`key_ciphertext`, 4, 12)
WHERE `key_ciphertext` LIKE 'sk-%';
