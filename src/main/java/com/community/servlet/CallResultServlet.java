package com.community.servlet;

import com.community.engine.GuardianService;
import com.community.util.WebUtil;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * 回写外呼结果并执行两级判定与分级响应。
 * 演示时由“模拟外呼”界面传入场景，等价于云厂商语音外呼平台的回调。
 */
@WebServlet("/api/guardian/calls/*")
public class CallResultServlet extends BaseServlet {

    private final GuardianService service = new GuardianService();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN", "GRID")) {
            return;
        }
        String path = req.getPathInfo();
        if (path == null || !path.contains("/result")) {
            fail(resp, 404, "接口不存在");
            return;
        }
        try {
            // 形如 /{id}/result -> 取 id
            String[] seg = path.split("/");
            long callId = Long.parseLong(seg[1]);
            JSONObject b = WebUtil.readJson(req);
            String answerType = b.optString("answerType",
                    WebUtil.param(req, "answerType", "未接"));
            String dtmfKey = b.has("dtmfKey") && !b.isNull("dtmfKey") ? b.getString("dtmfKey") : null;
            String asrText = b.has("asrText") && !b.isNull("asrText") ? b.getString("asrText") : null;
            String message = service.handleOutcome(callId, answerType, dtmfKey, asrText);
            ok(resp, message);
        } catch (NumberFormatException e) {
            fail(resp, 400, "外呼记录 ID 不合法");
        }
    }
}
