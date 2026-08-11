-- Phase 6 接入 Epay 后，topups 同时保存模拟充值、真实充值和订阅镜像。
ALTER TABLE topups
    MODIFY COLUMN money DECIMAL(18,2) NOT NULL COMMENT '支付金额快照',
    MODIFY COLUMN payment_method VARCHAR(50) NOT NULL COMMENT '支付方式，如 mock、alipay、wxpay',
    MODIFY COLUMN payment_provider VARCHAR(50) NOT NULL DEFAULT '' COMMENT '支付提供方，如 mock、epay；订阅镜像可为空字符串',
    MODIFY COLUMN mock_session_id VARCHAR(64) NULL COMMENT '本地模拟支付会话标识，真实支付和订阅镜像为空',
    MODIFY COLUMN completed_by INT DEFAULT NULL COMMENT '管理员补单用户标识，网关自动结算为空';

ALTER TABLE topups COMMENT = '充值订单与订阅支付镜像';

ALTER TABLE subscription_orders
    MODIFY COLUMN payment_method VARCHAR(50) DEFAULT NULL COMMENT '下单支付方式，完成时可更新为网关实际类型',
    MODIFY COLUMN payment_provider VARCHAR(50) DEFAULT NULL COMMENT '支付提供方，如 mock、epay、balance',
    MODIFY COLUMN provider_payload TEXT COMMENT '脱敏后的支付提供方业务负载';
