package com.community.gateway;

import com.community.dao.LogDao;

/**
 * 全局语音无障碍能力（TTS 播报）适配器。
 * 所有面向老人的文本均可一键转语音，属全局能力而非某个模块的功能。
 * 前端亦可使用浏览器 Web Speech API 零成本演示；后端同时落库便于统计。
 */
public interface TtsGateway {

    boolean speak(Long elderlyId, String text);

    class Mock implements TtsGateway {
        private final LogDao logDao = new LogDao();

        @Override
        public boolean speak(Long elderlyId, String text) {
            System.out.println("[TtsGateway.Mock] elderlyId=" + elderlyId + " 播报：" + text);
            logDao.tts(elderlyId, text, "MockTTS");
            return true;
        }
    }

    static TtsGateway getInstance() {
        return new Mock();
    }
}
