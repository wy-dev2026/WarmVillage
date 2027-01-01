package com.community.servlet.admin;

import com.community.dao.LogDao;
import com.community.servlet.BaseServlet;
import com.community.util.WebUtil;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/** 日志中心：审计、短信（模拟）、语音播报、智能客服问答。 */
@WebServlet("/api/admin/logs")
public class LogServlet extends BaseServlet {

    private final LogDao dao = new LogDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN")) {
            return;
        }
        String type = WebUtil.param(req, "type", "audit");
        int limit = WebUtil.paramInt(req, "limit", 100);
        switch (type) {
            case "sms":
                okData(resp, dao.listSms(limit));
                break;
            case "tts":
                okData(resp, dao.listTts(limit));
                break;
            case "ai":
                okData(resp, dao.listAiQuestions(limit));
                break;
            default:
                okData(resp, dao.listAudit(limit));
        }
    }
}
