-- 与 Go 建表逻辑保持一致：两个支付开关的数据库默认值均为启用。
ALTER TABLE subscription_plans
    MODIFY COLUMN allow_balance_pay TINYINT(1) DEFAULT 1 COMMENT '是否允许余额支付',
    MODIFY COLUMN allow_wallet_overflow TINYINT(1) DEFAULT 1 COMMENT '是否允许钱包溢出扣费';
