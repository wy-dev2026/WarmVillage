package com.community.gateway;

import com.community.dao.LogDao;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 外呼适配器接口。
 * 通过 web.xml 的 call.provider 选择实现：mock（默认，模拟线路）/ aliyun（阿里云语音单呼）/ http（自建 CTI/SIP 网关）。
 */
public interface CallGateway {

    /** 外呼结果。 */
    class Outcome {
        public boolean accepted;
        public String message;
        public String callNo;

        public Outcome(boolean accepted, String message, String callNo) {
            this.accepted = accepted;
            this.message = message;
            this.callNo = callNo;
        }
    }

    /**
     * 发起一次外呼。
     *
     * @param elderlyId 老人档案 ID
     * @param callNo    呼叫流水号
     * @param attempt   第几次拨打
     */
    Outcome placeCall(Long elderlyId, String callNo, int attempt);

    /** 运行期配置（由 BootstrapListener 从 web.xml 注入）。 */
    Map<String, String> CONFIG = new ConcurrentHashMap<>();

    static void configure(Map<String, String> cfg) {
        CONFIG.clear();
        if (cfg != null) {
            CONFIG.putAll(cfg);
        }
    }

    static String cfg(String key, String def) {
        String v = CONFIG.get(key);
        return v == null ? def : v.trim();
    }

    /** 按配置返回外呼通道；未配置或配置不完整时回退 Mock，保证演示不中断。 */
    static CallGateway getInstance() {
        String provider = cfg("call.provider", "mock").toLowerCase();
        if ("aliyun".equals(provider)) {
            String ak = cfg("call.aliyun.accessKeyId", "");
            String sk = cfg("call.aliyun.accessKeySecret", "");
            String show = cfg("call.aliyun.calledShowNumber", "");
            String tts = cfg("call.aliyun.ttsCode", "");
            if (!ak.isEmpty() && !sk.isEmpty() && !show.isEmpty() && !tts.isEmpty()) {
                return new AliyunVoiceGateway(ak, sk, show, tts);
            }
            System.out.println("[CallGateway] 阿里云参数不完整，已回退模拟外呼");
        } else if ("http".equals(provider)) {
            String url = cfg("call.http.url", "");
            if (!url.isEmpty()) {
                return new HttpVoiceGateway(url, cfg("call.http.token", ""));
            }
            System.out.println("[CallGateway] call.http.url 未配置，已回退模拟外呼");
        }
        return new Mock();
    }

    /** Mock 外呼：不落真实线路，只写审计与短信日志，演示状态机。 */
    class Mock implements CallGateway {
        private final LogDao logDao = new LogDao();

        @Override
        public Outcome placeCall(Long elderlyId, String callNo, int attempt) {
            String msg = "MockCallGateway 已受理外呼：elderlyId=" + elderlyId + ", callNo=" + callNo
                    + ", attempt=" + attempt;
            System.out.println("[CallGateway.Mock] " + msg);
            logDao.audit(null, "MOCK_CALL", msg, "127.0.0.1");
            return new Outcome(true, msg, callNo);
        }
    }
}
