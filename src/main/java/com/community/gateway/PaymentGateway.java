package com.community.gateway;

import com.community.dao.LogDao;

/**
 * 支付适配器接口。
 * 订单金额直付服务商，平台不做资金池；此处仅模拟支付网关返回支付状态。
 */
public interface PaymentGateway {

    class PayResult {
        public boolean success;
        public String tradeNo;
        public String message;

        public PayResult(boolean success, String tradeNo, String message) {
            this.success = success;
            this.tradeNo = tradeNo;
            this.message = message;
        }
    }

    PayResult pay(String orderNo, double amount, String providerName);

    class Mock implements PaymentGateway {
        private final LogDao logDao = new LogDao();

        @Override
        public PayResult pay(String orderNo, double amount, String providerName) {
            String tradeNo = "PAY" + System.currentTimeMillis();
            System.out.println("[PaymentGateway.Mock] orderNo=" + orderNo + " amount=" + amount
                    + " 直付服务商=" + providerName + " tradeNo=" + tradeNo);
            logDao.audit(null, "MOCK_PAY", "订单 " + orderNo + " 直付服务商 " + providerName
                    + " 金额 " + amount + " 元", "127.0.0.1");
            return new PayResult(true, tradeNo, "已直付服务商（Mock）");
        }
    }

    static PaymentGateway getInstance() {
        return new Mock();
    }
}
