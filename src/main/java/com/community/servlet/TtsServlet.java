package com.community.servlet;

import com.community.gateway.TtsGateway;
import com.community.util.WebUtil;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * 全局语音无障碍能力：所有面向老人的文本均可一键转语音。
 * 后端记录播报日志；前端可用浏览器 Web Speech API 零成本发声，也可调用本接口触发。
 */
@WebServlet("/api/tts")
public class TtsServlet extends BaseServlet {

    private final TtsGateway tts = TtsGateway.getInstance();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        JSONObject b = WebUtil.readJson(req);
        String text = b.optString("text", "").trim();
        if (text.isEmpty()) {
            fail(resp, 400, "播报文本不能为空");
            return;
        }
        Long elderlyId = b.has("elderlyId") && !b.isNull("elderlyId") ? b.getLong("elderlyId") : null;
        boolean ok = tts.speak(elderlyId, text);
        JSONObject data = new JSONObject();
        data.put("spoken", ok);
        data.put("text", text);
        okData(resp, data);
    }
}
