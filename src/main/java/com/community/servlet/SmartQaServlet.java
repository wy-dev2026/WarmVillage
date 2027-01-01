package com.community.servlet;

import com.community.gateway.LlmGateway;
import com.community.util.WebUtil;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/** 智能客服：规则（意图-槽位）优先匹配，未命中由大模型兜底并做白名单过滤。 */
@WebServlet("/api/smartqa")
public class SmartQaServlet extends BaseServlet {

    private final LlmGateway llm = LlmGateway.getInstance();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        JSONObject b = WebUtil.readJson(req);
        String question = b.optString("question", WebUtil.param(req, "question", "")).trim();
        if (question.isEmpty()) {
            fail(resp, 400, "请输入您的问题");
            return;
        }
        LlmGateway.Answer a = llm.answer(question);
        JSONObject data = new JSONObject();
        data.put("question", question);
        data.put("answer", a.text);
        data.put("hitType", a.hitType);
        okData(resp, data);
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        okData(resp, hotQuestions());
    }

    private org.json.JSONArray hotQuestions() {
        org.json.JSONArray arr = new org.json.JSONArray();
        String[] qs = {"怎么申请居家养老补贴？", "医保报销怎么办？", "平台有哪些生活服务？",
                "怎么成为社区能人？", "平安守护是怎么工作的？", "吃药提醒怎么设置？", "什么是反诈三件套？"};
        for (String q : qs) {
            arr.put(q);
        }
        return arr;
    }
}
