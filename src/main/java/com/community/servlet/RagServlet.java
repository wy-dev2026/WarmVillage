package com.community.servlet;

import com.community.dao.LogDao;
import com.community.engine.RagService;
import com.community.util.WebUtil;
import org.json.JSONArray;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * 智能客服（RAG 知识库）：检索社区政策、办事指南、服务流程、活动介绍后生成回答。
 * 语音链路：前端 Web Speech API 语音识别（ASR）→ 本接口检索生成 → 前端语音合成（TTS）播报。
 */
@WebServlet({"/api/rag/ask", "/api/rag/hot", "/api/rag/kb"})
public class RagServlet extends BaseServlet {

    private RagService rag;
    private final LogDao logDao = new LogDao();

    @Override
    public void init() {
        rag = new RagService(cfg("llm.baseUrl", ""), cfg("llm.apiKey", ""), cfg("llm.model", ""));
    }

    private String cfg(String key, String def) {
        String v = com.community.util.ConfigUtil.get(getServletContext(), key);
        return v == null || v.trim().isEmpty() ? def : v.trim();
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String path = req.getServletPath();
        if ("/api/rag/hot".equals(path)) {
            JSONArray arr = new JSONArray();
            for (String q : rag.hotQuestions()) {
                arr.put(q);
            }
            okData(resp, arr);
        } else if ("/api/rag/kb".equals(path)) {
            Map<String, Object> m = rag.kbOverview(50);
            JSONObject data = new JSONObject();
            data.put("total", m.get("total"));
            data.put("categories", new JSONArray((List<?>) m.get("categories")));
            data.put("docs", new JSONArray((List<?>) m.get("docs")));
            data.put("llmEnabled", rag.llmEnabled());
            okData(resp, data);
        } else {
            fail(resp, 404, "接口不存在");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!"/api/rag/ask".equals(req.getServletPath())) {
            fail(resp, 404, "接口不存在");
            return;
        }
        if (!requireLogin(req, resp)) {
            return;
        }
        JSONObject b = WebUtil.readJson(req);
        String question = b.optString("question", "").trim();
        if (question.isEmpty()) {
            fail(resp, 400, "请输入您的问题");
            return;
        }
        if (question.length() > 200) {
            question = question.substring(0, 200);
        }
        boolean voice = b.optBoolean("voice", false);

        RagService.Result r = rag.answer(question);

        JSONArray citations = new JSONArray();
        for (RagService.Citation c : r.citations) {
            JSONObject o = new JSONObject();
            o.put("docId", c.docId);
            o.put("category", c.category);
            o.put("title", c.title);
            o.put("sourceType", c.sourceType == null ? "" : c.sourceType);
            o.put("snippet", c.snippet == null ? "" : c.snippet);
            o.put("score", c.score);
            citations.put(o);
        }

        WebUtil.UserBrief u = currentUser(req);
        String answerForLog = r.answer.length() > 1000 ? r.answer.substring(0, 1000) : r.answer;
        logDao.aiQuestion(u == null ? null : u.id, question, answerForLog,
                voice ? r.hitType + "·语音" : r.hitType);

        JSONObject data = new JSONObject();
        data.put("question", question);
        data.put("answer", r.answer);
        data.put("hitType", r.hitType);
        data.put("tookMs", r.tookMs);
        data.put("kbSize", r.kbSize);
        data.put("llm", r.llm);
        data.put("voice", voice);
        data.put("citations", citations);
        okData(resp, data);
    }
}
