package com.community.servlet;

import com.community.dao.GuardianDao;
import com.community.engine.GuardianService;
import com.community.entity.CallRecord;
import com.community.util.WebUtil;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * 外呼结果回调：接收语音厂商（阿里云）或自建网关的呼叫结果，自动回填并驱动判定。
 *
 * 请求头 X-Call-Token 或参数 token 需与 web.xml 的 call.callback.token 一致（留空则不校验，便于本地联调）。
 * 兼容字段：callNo / OutId / out_id / callId；state / status / result；
 *           dtmfKey / dtmf / key；asrText / text / content；也支持直接传 answerType。
 */
@WebServlet("/api/call/callback")
public class CallCallbackServlet extends BaseServlet {

    private final GuardianDao dao = new GuardianDao();
    private final GuardianService service = new GuardianService();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String expected = getServletContext().getInitParameter("call.callback.token");
        // 令牌未配置时拒绝服务：该接口可驱动判定与急救工单，不允许无鉴权开放。
        if (expected == null || expected.trim().isEmpty()) {
            fail(resp, 503, "回调令牌未配置，接口已禁用");
            return;
        }
        String got = req.getHeader("X-Call-Token");
        if (got == null || got.trim().isEmpty()) {
            got = req.getParameter("token");
        }
        if (!expected.trim().equals(got == null ? "" : got.trim())) {
            fail(resp, 403, "回调令牌不正确");
            return;
        }

        JSONObject b = WebUtil.readJson(req);
        String callNo = first(b, "callNo", "OutId", "out_id", "outId", "callId", "call_id");
        if (callNo.isEmpty()) {
            fail(resp, 400, "缺少 callNo / OutId，无法匹配外呼记录");
            return;
        }
        CallRecord call = dao.findCallByNo(callNo);
        if (call == null) {
            fail(resp, 404, "未找到流水号对应的外呼记录：" + callNo);
            return;
        }
        if (!"待判定".equals(call.judgedStatus)) {
            ok(resp, "该外呼已判定为“" + call.judgedStatus + "”，重复回调已忽略");
            return;
        }

        String answerType = first(b, "answerType");
        String dtmf = first(b, "dtmfKey", "dtmf", "key");
        String asr = first(b, "asrText", "text", "content");
        if (answerType.isEmpty()) {
            String state = first(b, "state", "status", "result", "callState").toUpperCase();
            boolean missed = state.contains("NO_ANSWER") || state.contains("UNANSWERED")
                    || state.contains("BUSY") || state.contains("FAIL")
                    || state.contains("CANCEL") || state.contains("未接") || state.contains("无应答");
            boolean answered = state.contains("ANSWER") || state.contains("接通") || state.contains("已接听");
            if (missed) {
                answerType = "未接";
            } else if (answered) {
                if (!dtmf.isEmpty()) {
                    answerType = "按键";
                } else {
                    answerType = "语音";
                    if (asr.isEmpty()) {
                        asr = "通话已接听（回调未携带按键与语音内容）";
                    }
                }
            } else {
                fail(resp, 400, "无法识别的呼叫状态：" + state + "，请直接传 answerType（语音/按键/未接）");
                return;
            }
        }

        String result = service.handleOutcome(call.id, answerType, dtmf, asr);
        ok(resp, "回调已处理：" + result);
    }

    private String first(JSONObject b, String... keys) {
        for (String k : keys) {
            String v = b.optString(k, "");
            if (v != null && v.trim().length() > 0) {
                return v.trim();
            }
        }
        return "";
    }
}
