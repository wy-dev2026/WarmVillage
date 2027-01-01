package com.community.servlet;

import com.community.dao.FraudRaceDao;
import com.community.util.WebUtil;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/** 反诈大闯关：GET 擂主榜，POST 保存一局成绩。 */
@WebServlet("/api/fraud/race")
public class FraudRaceServlet extends BaseServlet {

    private final FraudRaceDao dao = new FraudRaceDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        okData(resp, dao.leaderboard());
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        WebUtil.UserBrief u = currentUser(req);
        if (u == null) {
            fail(resp, 401, "未登录或会话已过期");
            return;
        }
        JSONObject b = WebUtil.readJson(req);
        int score = clamp(b.optInt("score", 0));
        int opponentScore = clamp(b.optInt("opponentScore", 0));
        int steps = Math.max(0, Math.min(8, b.optInt("steps", score)));
        String result = b.optString("result", "");
        if (!"胜".equals(result) && !"负".equals(result) && !"平".equals(result)) {
            result = score > opponentScore ? "胜" : (score < opponentScore ? "负" : "平");
        }
        String name = (u.realName != null && !u.realName.trim().isEmpty()) ? u.realName.trim() : u.username;
        dao.save(u.id, name, score, opponentScore, steps, result);
        ok(resp, "成绩已保存");
    }

    private int clamp(int v) {
        return Math.max(0, Math.min(10, v));
    }
}
