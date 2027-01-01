package com.community.servlet;

import com.community.dao.MapPointDao;
import com.community.util.WebUtil;
import org.json.JSONArray;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;

/** 停车充电地图：点位查询与违停上报（上报同时生成社区直办工单）。 */
@WebServlet("/api/map/points")
public class MapPointServlet extends BaseServlet {

    private final MapPointDao dao = new MapPointDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        String type = req.getParameter("type");
        List<JSONObject> points = dao.list(type);

        int charger = 0;
        int chargerFree = 0;
        int chargerCar = 0;
        int chargerCarFree = 0;
        int chargerBike = 0;
        int chargerBikeFree = 0;
        int parking = 0;
        int parkingFree = 0;
        int violation = 0;
        for (JSONObject p : points) {
            String t = p.optString("type");
            String st = p.optString("status");
            if ("CHARGER".equals(t)) {
                charger++;
                boolean free = "空闲".equals(st);
                if (free) {
                    chargerFree++;
                }
                if ("电动自行车".equals(p.optString("chargerKind"))) {
                    chargerBike++;
                    if (free) {
                        chargerBikeFree++;
                    }
                } else {
                    chargerCar++;
                    if (free) {
                        chargerCarFree++;
                    }
                }
            } else if ("PARKING".equals(t)) {
                parking++;
                if ("空闲".equals(st)) {
                    parkingFree++;
                }
            } else if ("VIOLATION".equals(t)) {
                violation++;
            }
        }

        JSONObject counts = new JSONObject();
        counts.put("charger", charger);
        counts.put("chargerFree", chargerFree);
        counts.put("chargerCar", chargerCar);
        counts.put("chargerCarFree", chargerCarFree);
        counts.put("chargerBike", chargerBike);
        counts.put("chargerBikeFree", chargerBikeFree);
        counts.put("parking", parking);
        counts.put("parkingFree", parkingFree);
        counts.put("violation", violation);

        JSONObject data = new JSONObject();
        data.put("points", new JSONArray(points));
        data.put("counts", counts);
        okData(resp, data);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        WebUtil.UserBrief u = currentUser(req);
        if (u == null) {
            fail(resp, 401, "未登录或会话已过期");
            return;
        }
        JSONObject b = WebUtil.readJson(req);
        String location = b.optString("location", "").trim();
        if (location.isEmpty()) {
            fail(resp, 400, "请填写违停位置");
            return;
        }
        if (location.length() > 100) {
            location = location.substring(0, 100);
        }
        double x = b.optDouble("x", -1);
        double y = b.optDouble("y", -1);
        if (x < 0 || x > 100 || y < 0 || y > 100) {
            fail(resp, 400, "请在地图上点击选择违停位置");
            return;
        }
        String note = b.optString("note", "").trim();
        if (note.length() > 200) {
            note = note.substring(0, 200);
        }

        String reporter = u.realName == null || u.realName.trim().isEmpty() ? u.username : u.realName;
        long id = dao.report(u.id, location, x, y, note, reporter);

        JSONObject data = new JSONObject();
        data.put("id", id);
        data.put("message", "已上报，工单已转交社区直办，处置后点位自动撤销");
        okData(resp, data);
    }
}
