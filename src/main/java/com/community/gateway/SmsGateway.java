package com.community.gateway;

import com.community.dao.LogDao;

/** 短信适配器接口（站内信/短信统一走此接口）。 */
public interface SmsGateway {

    boolean send(String phone, String scene, String content);

    class Mock implements SmsGateway {
        private final LogDao logDao = new LogDao();

        @Override
        public boolean send(String phone, String scene, String content) {
            System.out.println("[SmsGateway.Mock] to=" + phone + " scene=" + scene + " content=" + content);
            logDao.sms(phone, scene, content);
            return true;
        }
    }

    static SmsGateway getInstance() {
        return new Mock();
    }
}
