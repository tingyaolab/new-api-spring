-- Go 会把外部订阅订单同步为 TopUp 镜像；该记录不属于本地充值模拟会话。
ALTER TABLE topups
    MODIFY COLUMN payment_provider VARCHAR(50) NOT NULL DEFAULT '' COMMENT '支付提供方，订阅镜像可为空字符串',
    MODIFY COLUMN mock_session_id VARCHAR(64) NULL COMMENT '本地充值模拟会话标识，订阅镜像为空';

ALTER TABLE subscription_orders
    MODIFY COLUMN status VARCHAR(32) DEFAULT NULL COMMENT '订单状态：pending/success/failed/expired';
