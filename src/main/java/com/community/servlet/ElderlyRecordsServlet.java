package com.community.servlet;

import com.community.dao.ElderlyDao;
import com.community.dao.ElderlyRecordDao;
import com.community.entity.Elderly;
import com.community.entity.FamilyContact;
import com.community.util.WebUtil;
import org.json.JSONArray;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

/**
 * 共用老人档案服务记录（一人一档，三块业务打通）：
 * GET /api/elderly/records?elderlyId=
 * 返回老人基本信息及食堂助餐、邻里互助、养老院预约评价三类记录。
 * 权限：ADMIN/GRID 可查任意；ELDER 仅本人（按手机号）；FAMILY 仅已绑定老人。
 */
@WebServlet("/api/elderly/records")
public class ElderlyRecordsServlet extends BaseServlet {

    private final ElderlyDao elderlyDao = new ElderlyDao();
    private final ElderlyRecordDao recordDao = new ElderlyRecordDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        long elderlyId;
        try {
            elderlyId = Long.parseLong(req.getParameter("elderlyId"));
        } catch (Exception e) {
            fail(resp, 400, "请指定老人档案");
            return;
        }
        Elderly e = elderlyDao.findById(elderlyId);
        if (e == null) {
            fail(resp, 404, "老人档案不存在");
            return;
        }
        if (!canAccess(u, e)) {
            fail(resp, 403, "无权查看该老人档案");
            return;
        }
        JSONObject elderly = new JSONObject();
        elderly.put("id", e.id);
        elderly.put("name", e.name);
        elderly.put("gender", e.gender);
        elderly.put("phone", e.phone);
        elderly.put("address", e.address);
        elderly.put("healthTags", e.healthTags == null ? "" : e.healthTags);
        elderly.put("livingStatus", e.livingStatus == null ? "" : e.livingStatus);
        if (e.birthDate != null) {
            LocalDate bd = e.birthDate instanceof java.sql.Date
                    ? ((java.sql.Date) e.birthDate).toLocalDate()
                    : e.birthDate.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
            elderly.put("birthDate", bd.toString());
            elderly.put("age", Math.max(0, LocalDate.now().getYear() - bd.getYear()));
        } else {
            elderly.put("birthDate", "");
            elderly.put("age", "");
        }

        JSONObject data = new JSONObject();
        data.put("elderly", elderly);
        data.put("summary", new JSONObject(recordDao.summary(elderlyId)));
        data.put("canteenOrders", toArray(recordDao.canteenOrders(elderlyId)));
        data.put("neighborRequests", toArray(recordDao.neighborRequests(elderlyId)));
        data.put("nursingVisits", toArray(recordDao.nursingVisits(elderlyId)));
        okData(resp, data);
    }

    private boolean canAccess(WebUtil.UserBrief u, Elderly e) {
        if ("ADMIN".equals(u.role) || "GRID".equals(u.role)) {
            return true;
        }
        if ("ELDER".equals(u.role)) {
            return u.phone != null && u.phone.equals(e.phone);
        }
        if ("FAMILY".equals(u.role)) {
            List<FamilyContact> list = elderlyDao.contactsByUser(u.id);
            for (FamilyContact c : list) {
                if (c.elderlyId != null && c.elderlyId.equals(e.id)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static JSONArray toArray(List<Map<String, Object>> list) {
        JSONArray arr = new JSONArray();
        for (Map<String, Object> m : list) {
            arr.put(new JSONObject(m));
        }
        return arr;
    }
}
