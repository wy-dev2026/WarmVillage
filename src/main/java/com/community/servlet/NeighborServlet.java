package com.community.servlet;

import com.community.dao.ElderlyDao;
import com.community.dao.NeighborDao;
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
import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * 居民端邻里互助（居民点单）：
 * 居民、家属（代发）、网格员（代发）提交求助 → 管理员审核 → 社区能人接单/管理员兜底派单
 * → 能人上传记录 → 居民确认并评价关闭。
 * GET  /api/neighbor/requests
 * POST /api/neighbor/action   create / confirm
 */
@WebServlet({"/api/neighbor/requests", "/api/neighbor/action"})
public class NeighborServlet extends BaseServlet {

    private final NeighborDao dao = new NeighborDao();
    private final ElderlyDao elderlyDao = new ElderlyDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        Elderly selfElderly = "ELDER".equals(u.role) ? elderlyDao.findByPhone(u.phone) : null;
        Long elderlyId = selfElderly == null ? null : selfElderly.id;

        JSONObject data = new JSONObject();
        data.put("list", toArray(dao.listByUser(u.id, elderlyId)));
        data.put("stats", new JSONObject(dao.myCounts(u.id, elderlyId)));
        data.put("categories", new JSONArray(NeighborDao.REQUEST_CATEGORIES));
        data.put("linkedElderly", linkedElderly(u, selfElderly));
        data.put("board", publicBoard(u, elderlyId));
        data.put("experts", publicExperts());
        JSONObject me = new JSONObject();
        me.put("id", u.id);
        me.put("name", realName(u));
        me.put("phone", u.phone == null ? "" : u.phone);
        me.put("role", u.role);
        data.put("me", me);
        okData(resp, data);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        JSONObject b = WebUtil.readJson(req);
        String action = b.optString("action", "");
        if ("create".equals(action)) {
            create(resp, u, b);
        } else if ("confirm".equals(action) || "evaluate".equals(action)) {
            confirm(resp, u, b);
        } else {
            fail(resp, 400, "不支持的操作");
        }
    }

    private void create(HttpServletResponse resp, WebUtil.UserBrief u, JSONObject b) throws IOException {
        if ("EXPERT".equals(u.role)) {
            fail(resp, 403, "社区能人账号不能发起居民求助");
            return;
        }
        String category = b.optString("category", "").trim();
        if (!NeighborDao.REQUEST_CATEGORIES.contains(category)) {
            fail(resp, 400, "求助类型只能为：" + String.join("、", NeighborDao.REQUEST_CATEGORIES));
            return;
        }
        String beforePhoto = "";
        if (NeighborDao.PUBLIC_REPAIR.equals(category)) {
            beforePhoto = trimTo(b.optString("beforePhoto", ""), 255);
            if (beforePhoto.isEmpty()) {
                fail(resp, 400, "公共报修请先上传现场照片（随手拍）");
                return;
            }
        }
        String title = b.optString("title", "").trim();
        if (title.isEmpty()) {
            fail(resp, 400, "请填写求助标题");
            return;
        }
        if (title.length() > 120) {
            title = title.substring(0, 120);
        }
        String content = trimTo(b.optString("content", ""), 500);
        String address = trimTo(b.optString("address", ""), 200);
        String preferredTime = trimTo(b.optString("preferredTime", ""), 60);
        String contactPhone = b.optString("contactPhone", "").trim();
        if (contactPhone.length() > 20) {
            contactPhone = contactPhone.substring(0, 20);
        }
        String inputName = b.optString("requesterName", "").trim();
        if (inputName.length() > 50) {
            inputName = inputName.substring(0, 50);
        }

        long elderlyId = b.optLong("elderlyId", 0);
        Elderly elderly = null;
        String proxyType;
        String proxyBy = null;
        if ("FAMILY".equals(u.role)) {
            if (elderlyId > 0) {
                elderly = resolveLinkedElderly(u.id, elderlyId);
                if (elderly == null) {
                    fail(resp, 403, "只能为已绑定的老人代发求助");
                    return;
                }
                proxyType = "家属代发";
                proxyBy = realName(u);
            } else {
                proxyType = "本人";
            }
        } else if ("ELDER".equals(u.role)) {
            Elderly self = elderlyDao.findByPhone(u.phone);
            if (self != null) {
                if (elderlyId > 0 && elderlyId != self.id) {
                    fail(resp, 403, "只能为自己发起求助");
                    return;
                }
                elderly = self;
                elderlyId = self.id;
            }
            proxyType = "本人";
        } else if ("GRID".equals(u.role)) {
            if (elderlyId <= 0) {
                fail(resp, 400, "网格员代发求助时请选择需要帮助的老人");
                return;
            }
            elderly = elderlyDao.findById(elderlyId);
            if (elderly == null) {
                fail(resp, 404, "老人档案不存在");
                return;
            }
            proxyType = "网格员代发";
            proxyBy = realName(u);
        } else {
            if (elderlyId > 0) {
                fail(resp, 403, "当前账号不能代他人发起求助");
                return;
            }
            proxyType = "本人";
        }

        String requesterName = inputName;
        if (elderly != null && elderly.name != null && !elderly.name.isEmpty()) {
            requesterName = elderly.name;
        }
        if (requesterName.isEmpty()) {
            requesterName = realName(u);
        }
        if (contactPhone.isEmpty()) {
            contactPhone = (elderly != null && elderly.phone != null && !elderly.phone.isEmpty())
                    ? elderly.phone : (u.phone == null ? "" : u.phone);
        }
        if (address.isEmpty() && elderly != null && elderly.address != null) {
            address = elderly.address.length() > 200 ? elderly.address.substring(0, 200) : elderly.address;
        }

        String requestNo = (NeighborDao.PUBLIC_REPAIR.equals(category) ? "PB" : "NH")
                + new SimpleDateFormat("yyyyMMddHHmmss").format(new Date())
                + String.format("%03d", (int) (Math.random() * 1000));
        long id = dao.insert(u.id, elderly == null ? null : elderly.id, requesterName, contactPhone, proxyType, proxyBy,
                requestNo, category, title, content, address, preferredTime, beforePhoto);
        long relatedHotspotId = b.optLong("relatedHotspotId", 0);
        if (relatedHotspotId > 0 && NeighborDao.PUBLIC_REPAIR.equals(category)) {
            try {
                new com.community.dao.PublicSpaceDao().linkRequest(relatedHotspotId, id);
            } catch (Exception ignored) {
                // 关联失败不影响报修单提交
            }
        }
        JSONObject data = new JSONObject();
        data.put("id", id);
        data.put("requestNo", requestNo);
        okData(resp, data);
    }

    private void confirm(HttpServletResponse resp, WebUtil.UserBrief u, JSONObject b) throws IOException {
        long id = b.optLong("id", 0);
        Map<String, Object> req0 = dao.find(id);
        if (req0 == null) {
            fail(resp, 404, "求助单不存在");
            return;
        }
        if (!"待确认".equals(req0.get("status"))) {
            fail(resp, 409, "只有处理完成、等待确认的求助才能确认评价（当前状态：" + req0.get("status") + "）");
            return;
        }
        int rating = Math.max(1, Math.min(5, b.optInt("rating", 5)));
        String evaluate = b.optString("evaluate", "").trim();
        if (evaluate.isEmpty()) {
            evaluate = NeighborDao.PUBLIC_REPAIR.equals(req0.get("category"))
                    ? "处理及时，公共问题已经解决" : "满意，感谢社区能人热心帮忙";
        }
        if (evaluate.length() > 300) {
            evaluate = evaluate.substring(0, 300);
        }
        Long elderlyId = null;
        if ("ELDER".equals(u.role)) {
            Elderly self = elderlyDao.findByPhone(u.phone);
            if (self != null) {
                elderlyId = self.id;
            }
        }
        int rows = dao.confirm(id, u.id, elderlyId, rating, evaluate);
        if (rows == 0) {
            fail(resp, 403, "只能确认自己的求助，或该求助状态已变化");
            return;
        }
        ok(resp, "已确认完成并评价，求助关闭");
    }

    /** 互助广场：仅返回已审核通过的公开求助，隐藏联系电话等隐私字段。 */
    private JSONArray publicBoard(WebUtil.UserBrief u, Long elderlyId) {
        JSONArray arr = new JSONArray();
        for (Map<String, Object> m : dao.listAll(null)) {
            String status = String.valueOf(m.get("status"));
            if (!"待接单".equals(status) && !"服务中".equals(status)
                    && !"待确认".equals(status) && !"已完成".equals(status)) {
                continue;
            }
            boolean mine = toLong(m.get("user_id")) == u.id
                    || (elderlyId != null && elderlyId > 0 && toLong(m.get("elderly_id")) == elderlyId);
            JSONObject o = new JSONObject();
            o.put("id", m.get("id"));
            o.put("request_no", m.get("request_no"));
            o.put("requester_name", m.get("requester_name"));
            o.put("category", m.get("category"));
            o.put("title", m.get("title"));
            o.put("content", m.get("content") == null ? "" : m.get("content"));
            o.put("address", m.get("address") == null ? "" : m.get("address"));
            o.put("preferred_time", m.get("preferred_time") == null ? "" : m.get("preferred_time"));
            o.put("status", status);
            o.put("expert_name", m.get("expert_name") == null ? "" : m.get("expert_name"));
            o.put("grid_name", m.get("grid_name") == null ? "" : m.get("grid_name"));
            o.put("dispatch_type", m.get("dispatch_type") == null ? "" : m.get("dispatch_type"));
            o.put("is_public_repair", m.get("is_public_repair"));
            o.put("service_record", m.get("service_record") == null ? "" : m.get("service_record"));
            o.put("service_summary", m.get("service_summary") == null ? "" : m.get("service_summary"));
            o.put("handle_note", m.get("handle_note") == null ? "" : m.get("handle_note"));
            o.put("before_photo", m.get("before_photo") == null ? "" : m.get("before_photo"));
            o.put("after_photo", m.get("after_photo") == null ? "" : m.get("after_photo"));
            o.put("rating", m.get("rating"));
            o.put("evaluate", m.get("evaluate") == null ? "" : m.get("evaluate"));
            o.put("created_at", m.get("created_at"));
            o.put("approved_at", m.get("approved_at"));
            o.put("accepted_at", m.get("accepted_at"));
            o.put("completed_at", m.get("completed_at"));
            o.put("confirmed_at", m.get("confirmed_at"));
            o.put("remain_seconds", m.get("remain_seconds"));
            o.put("mine", mine);
            arr.put(o);
            if (arr.length() >= 60) {
                break;
            }
        }
        return arr;
    }

    /** 热心能人榜：仅返回在岗能人及公开统计（公益时长/服务次数/评分）。 */
    private JSONArray publicExperts() {
        JSONArray arr = new JSONArray();
        for (Map<String, Object> e : dao.listExperts()) {
            if (!"在岗".equals(String.valueOf(e.get("status")))) {
                continue;
            }
            long expertId = toLong(e.get("id"));
            JSONObject o = new JSONObject();
            o.put("id", expertId);
            o.put("name", e.get("name") == null ? "" : e.get("name"));
            o.put("skills", e.get("skills") == null ? "" : e.get("skills"));
            o.put("intro", e.get("intro") == null ? "" : e.get("intro"));
            o.put("service_area", e.get("service_area") == null ? "" : e.get("service_area"));
            o.put("finished", e.get("finished") == null ? 0 : e.get("finished"));
            o.put("avg_rating", e.get("avg_rating"));
            o.put("hours", computePublicHours(dao.listByExpert(expertId)));
            arr.put(o);
        }
        return arr;
    }

    /** 与能人工作台口径一致：仅统计已完成服务，按接单至完成时长累计（不足 1 小时按 1 小时，按半小时向上取整）。 */
    private static double computePublicHours(List<Map<String, Object>> mine) {
        double total = 0;
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        for (Map<String, Object> m : mine) {
            if (!"已完成".equals(String.valueOf(m.get("status")))) {
                continue;
            }
            double h = 1.0;
            Object a = m.get("accepted_at");
            Object c = m.get("completed_at");
            if (a != null && c != null) {
                try {
                    long ms = fmt.parse(String.valueOf(c)).getTime() - fmt.parse(String.valueOf(a)).getTime();
                    if (ms > 0) {
                        double raw = ms / 3600000.0;
                        h = Math.max(1.0, Math.ceil(raw * 2 - 1e-6) / 2.0);
                    }
                } catch (Exception ignored) {
                }
            }
            total += h;
        }
        return Math.round(total * 10.0) / 10.0;
    }

    private static long toLong(Object v) {
        if (v instanceof Number) {
            return ((Number) v).longValue();
        }
        try {
            return Long.parseLong(String.valueOf(v));
        } catch (Exception e) {
            return 0L;
        }
    }

    private Elderly resolveLinkedElderly(long userId, long elderlyId) {
        for (FamilyContact c : elderlyDao.contactsByUser(userId)) {
            if (c.elderlyId != null && c.elderlyId == elderlyId) {
                return elderlyDao.findById(elderlyId);
            }
        }
        return null;
    }

    /** 当前账号可代发/关联的老人：老人=自己，家属=已绑定老人。 */
    private JSONArray linkedElderly(WebUtil.UserBrief u, Elderly selfElderly) {
        JSONArray arr = new JSONArray();
        if ("ELDER".equals(u.role)) {
            if (selfElderly != null) {
                JSONObject o = new JSONObject();
                o.put("id", selfElderly.id);
                o.put("name", selfElderly.name);
                o.put("address", selfElderly.address == null ? "" : selfElderly.address);
                o.put("phone", selfElderly.phone == null ? "" : selfElderly.phone);
                o.put("relation", "本人");
                arr.put(o);
            }
        } else if ("FAMILY".equals(u.role)) {
            for (FamilyContact c : elderlyDao.contactsByUser(u.id)) {
                Elderly e = elderlyDao.findById(c.elderlyId);
                if (e != null) {
                    JSONObject o = new JSONObject();
                    o.put("id", e.id);
                    o.put("name", e.name);
                    o.put("address", e.address == null ? "" : e.address);
                    o.put("phone", e.phone == null ? "" : e.phone);
                    o.put("relation", c.relation == null ? "家人" : c.relation);
                    arr.put(o);
                }
            }
        }
        return arr;
    }

    private static String realName(WebUtil.UserBrief u) {
        return u.realName == null || u.realName.isEmpty() ? u.username : u.realName;
    }

    private static String trimTo(String s, int max) {
        String v = s == null ? "" : s.trim();
        return v.length() > max ? v.substring(0, max) : v;
    }

    private static JSONArray toArray(List<Map<String, Object>> list) {
        JSONArray arr = new JSONArray();
        for (Map<String, Object> m : list) {
            arr.put(new JSONObject(m));
        }
        return arr;
    }
}
