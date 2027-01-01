package com.community.servlet;

import com.community.dao.PublicSpaceDao;
import org.json.JSONArray;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/** 居民端公共空间 360° 全景数据（仅启用中的点位与热点，含上一段/下一段导航）。 */
@WebServlet("/api/public-space")
public class PublicSpaceServlet extends BaseServlet {

    private final PublicSpaceDao dao = new PublicSpaceDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        List<Map<String, Object>> spaces = dao.listSpaces(true);
        JSONArray arr = new JSONArray();
        for (int i = 0; i < spaces.size(); i++) {
            Map<String, Object> s = spaces.get(i);
            long id = ((Number) s.get("id")).longValue();
            JSONObject o = new JSONObject(s);
            JSONArray hotspots = new JSONArray();
            for (Map<String, Object> h : dao.listHotspots(id, true)) {
                hotspots.put(new JSONObject(h));
            }
            o.put("hotspots", hotspots);
            if (i > 0) {
                o.put("prev_space_id", spaces.get(i - 1).get("id"));
            } else {
                o.put("prev_space_id", JSONObject.NULL);
            }
            if (i < spaces.size() - 1) {
                o.put("next_space_id", spaces.get(i + 1).get("id"));
            } else {
                o.put("next_space_id", JSONObject.NULL);
            }
            arr.put(o);
        }
        JSONObject data = new JSONObject();
        data.put("spaces", arr);
        okData(resp, data);
    }
}
