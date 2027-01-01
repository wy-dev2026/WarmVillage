package com.community.servlet.admin;

import com.community.dao.PublicSpaceDao;
import com.community.servlet.BaseServlet;
import com.community.util.WebUtil;
import org.json.JSONArray;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 管理端公共空间全景点位与热点维护（仅管理员）。 */
@WebServlet("/api/admin/public-space")
public class PublicSpaceAdminServlet extends BaseServlet {

    private static final Set<String> HOTSPOT_TYPES = new HashSet<String>(
            Arrays.asList("导览", "隐患", "设施", "提示"));
    private static final Set<String> SEVERITIES = new HashSet<String>(
            Arrays.asList("一般", "较重", "严重"));

    private final PublicSpaceDao dao = new PublicSpaceDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN")) {
            return;
        }
        List<Map<String, Object>> spaces = dao.listSpaces(false);
        JSONArray arr = new JSONArray();
        for (Map<String, Object> s : spaces) {
            long id = ((Number) s.get("id")).longValue();
            JSONObject o = new JSONObject(s);
            JSONArray hs = new JSONArray();
            for (Map<String, Object> h : dao.listHotspots(id, false)) {
                hs.put(new JSONObject(h));
            }
            o.put("hotspots", hs);
            arr.put(o);
        }
        JSONObject data = new JSONObject();
        data.put("spaces", arr);
        data.put("hotspots", new JSONArray(dao.listAllHotspots(false)));
        okData(resp, data);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN")) {
            return;
        }
        JSONObject b = WebUtil.readJson(req);
        String action = b.optString("action", WebUtil.param(req, "action", ""));
        switch (action) {
            case "saveSpace":
                saveSpace(req, resp, b);
                break;
            case "deleteSpace":
                deleteSpace(resp, b.optLong("id", 0));
                break;
            case "saveHotspot":
                saveHotspot(resp, b);
                break;
            case "deleteHotspot":
                deleteHotspot(resp, b.optLong("id", 0));
                break;
            default:
                fail(resp, 400, "不支持的操作");
        }
    }

    private void saveSpace(HttpServletRequest req, HttpServletResponse resp, JSONObject b) throws IOException {
        long id = b.optLong("id", 0);
        if (id > 0 && !dao.spaceExists(id)) {
            fail(resp, 404, "点位不存在");
            return;
        }
        String name = clip(b.optString("name", ""), 100);
        if (name.isEmpty()) {
            fail(resp, 400, "请填写点位名称");
            return;
        }
        String panoramaUrl = clip(b.optString("panoramaUrl", ""), 255);
        int up = panoramaUrl.indexOf("/uploads/");
        if (up < 0) {
            fail(resp, 400, "请先上传全景图片");
            return;
        }
        panoramaUrl = panoramaUrl.substring(up);
        if (panoramaUrl.length() > 255) {
            fail(resp, 400, "全景图片地址过长");
            return;
        }
        double initYaw = clamp(b.optDouble("initYaw", 0), -180, 180);
        double initPitch = clamp(b.optDouble("initPitch", 0), -90, 90);
        String building = clip(b.optString("building", ""), 50);
        String unit = clip(b.optString("unit", ""), 50);
        String floor = clip(b.optString("floor", ""), 20);
        String spaceType = clip(b.optString("spaceType", "楼道"), 20);
        if (spaceType.isEmpty()) {
            spaceType = "楼道";
        }
        String remark = clip(b.optString("remark", ""), 255);
        int sortNo = Math.max(0, b.optInt("sortNo", 10));
        String status = "停用".equals(b.optString("status", "启用")) ? "停用" : "启用";
        if (id > 0) {
            dao.updateSpace(id, name, building, unit, floor, spaceType, panoramaUrl,
                    initYaw, initPitch, remark, sortNo, status);
            okData(resp, dao.findSpace(id));
        } else {
            long newId = dao.addSpace(name, building, unit, floor, spaceType, panoramaUrl,
                    initYaw, initPitch, remark, sortNo, status);
            okData(resp, dao.findSpace(newId));
        }
    }

    private void deleteSpace(HttpServletResponse resp, long id) throws IOException {
        if (id <= 0) {
            fail(resp, 400, "缺少 id");
            return;
        }
        if (!dao.spaceExists(id)) {
            fail(resp, 404, "点位不存在");
            return;
        }
        dao.deleteSpace(id);
        ok(resp, "已删除点位及其热点");
    }

    private void saveHotspot(HttpServletResponse resp, JSONObject b) throws IOException {
        long id = b.optLong("id", 0);
        if (id > 0 && dao.findHotspot(id) == null) {
            fail(resp, 404, "热点不存在");
            return;
        }
        long spaceId = b.optLong("spaceId", 0);
        if (spaceId <= 0 || !dao.spaceExists(spaceId)) {
            fail(resp, 400, "请选择所属点位");
            return;
        }
        String hotspotType = b.optString("hotspotType", "提示");
        if (!HOTSPOT_TYPES.contains(hotspotType)) {
            fail(resp, 400, "热点类型只能为：导览、隐患、设施、提示");
            return;
        }
        String title = clip(b.optString("title", ""), 120);
        if (title.isEmpty()) {
            fail(resp, 400, "请填写热点标题");
            return;
        }
        String description = clip(b.optString("description", ""), 500);
        double yaw = clamp(b.optDouble("yaw", 0), -180, 180);
        double pitch = clamp(b.optDouble("pitch", 0), -90, 90);
        String severity = b.optString("severity", "一般");
        if (!SEVERITIES.contains(severity)) {
            severity = "一般";
        }
        String status = "停用".equals(b.optString("status", "启用")) ? "停用" : "启用";
        Long targetId = null;
        if (b.has("targetSpaceId") && !b.isNull("targetSpaceId")) {
            long t = b.optLong("targetSpaceId", 0);
            if (t > 0) {
                if (t == spaceId) {
                    fail(resp, 400, "导览目标不能是当前点位本身");
                    return;
                }
                if (!dao.spaceExists(t)) {
                    fail(resp, 400, "导览目标点位不存在");
                    return;
                }
                targetId = t;
            }
        }
        if (id > 0) {
            dao.updateHotspot(id, spaceId, targetId, hotspotType, title, description, yaw, pitch, severity, status);
            okData(resp, dao.findHotspot(id));
        } else {
            long newId = dao.addHotspot(spaceId, targetId, hotspotType, title, description, yaw, pitch, severity, status);
            okData(resp, dao.findHotspot(newId));
        }
    }

    private void deleteHotspot(HttpServletResponse resp, long id) throws IOException {
        if (id <= 0) {
            fail(resp, 400, "缺少 id");
            return;
        }
        if (dao.findHotspot(id) == null) {
            fail(resp, 404, "热点不存在");
            return;
        }
        dao.deleteHotspot(id);
        ok(resp, "已删除热点");
    }

    private static double clamp(double v, double min, double max) {
        if (Double.isNaN(v)) {
            return 0;
        }
        return Math.max(min, Math.min(max, v));
    }

    private static String clip(String s, int max) {
        if (s == null) {
            return "";
        }
        s = s.trim();
        return s.length() > max ? s.substring(0, max) : s;
    }
}
