package com.community.servlet;

import com.community.dao.MapPointDao;
import com.community.util.WebUtil;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/** 充电桩模拟器：设备侧上报桩编号、状态与功率，主数据同步写回地图点位。 */
@WebServlet("/api/map/pile-status")
public class PileSimServlet extends BaseServlet {

    private final MapPointDao dao = new MapPointDao();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN", "GRID")) {
            return;
        }
        JSONObject b = WebUtil.readJson(req);
        long pileId = b.optLong("pileId", 0);
        String pileNo = b.optString("pileNo", "").trim();
        String status = b.optString("status", "").trim();
        double power = b.optDouble("power", 0);
        boolean move = b.optBoolean("move", false);

        if (pileId <= 0 && pileNo.isEmpty()) {
            fail(resp, 400, "缺少充电桩编号");
            return;
        }
        if (!"空闲".equals(status) && !"充电中".equals(status) && !"已充满".equals(status)) {
            fail(resp, 400, "状态只支持：空闲 / 充电中 / 已充满");
            return;
        }
        if (power < 0) {
            power = 0;
        }

        int updated = dao.updatePileStatus(pileId, pileNo, status, power, move);
        if (updated == 0) {
            fail(resp, 404, "未找到对应充电桩");
            return;
        }

        JSONObject data = new JSONObject();
        data.put("pileNo", pileNo);
        data.put("status", status);
        data.put("power", power);
        data.put("move", move);
        data.put("message", "状态已同步到停车地图");
        okData(resp, data);
    }
}
