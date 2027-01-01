package com.community.servlet.admin;

import com.community.dao.ElderlyDao;
import com.community.dao.NeighborDao;
import com.community.dao.UserDao;
import com.community.entity.Elderly;
import com.community.entity.User;
import com.community.servlet.BaseServlet;
import com.community.util.DbUtil;
import com.community.util.SecurityUtil;
import com.community.util.WebUtil;
import org.json.JSONArray;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * 管理端邻里互助（社区派单）：
 * 审核求助（通过/驳回）、15 分钟超时兜底派单、回访统计、社区能人库；
 * 网格员可代老人发起求助（代发）。
 * GET  /api/admin/neighbor/requests
 * POST /api/admin/neighbor/action
 */
@WebServlet({"/api/admin/neighbor/requests", "/api/admin/neighbor/action"})
public class NeighborAdminServlet extends BaseServlet {

    private final NeighborDao dao = new NeighborDao();
    private final ElderlyDao elderlyDao = new ElderlyDao();
    private final UserDao userDao = new UserDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN", "GRID")) {
            return;
        }
        if (!"/api/admin/neighbor/requests".equals(req.getServletPath())) {
            fail(resp, 404, "接口不存在");
            return;
        }
        JSONObject data = new JSONObject();
        data.put("list", toArray(dao.listAll(WebUtil.param(req, "status", ""))));
        data.put("counts", new JSONObject(dao.statusCounts()));
        data.put("summary", new JSONObject(dao.summaryStats()));
        data.put("experts", toArray(dao.listExperts()));
        data.put("grids", toArray(dao.listGrids()));
        data.put("categories", new JSONArray(NeighborDao.CATEGORIES));
        data.put("timeoutMinutes", NeighborDao.TIMEOUT_MINUTES);
        okData(resp, data);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN", "GRID")) {
            return;
        }
        if (!"/api/admin/neighbor/action".equals(req.getServletPath())) {
            fail(resp, 404, "接口不存在");
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        JSONObject b = WebUtil.readJson(req);
        String action = b.optString("action", "");
        if ("proxy/create".equals(action)) {
            proxyCreate(resp, u, b);
            return;
        }
        if ("public/handle".equals(action)) {
            publicHandle(resp, u, b);
            return;
        }
        if (!"ADMIN".equals(u.role)) {
            fail(resp, 403, "只有社区管理员可以审核求助、派单、回访和管理能人库");
            return;
        }
        if ("review".equals(action)) {
            review(resp, b);
        } else if ("dispatch".equals(action)) {
            dispatch(resp, u, b);
        } else if ("public/dispatch".equals(action)) {
            publicDispatch(resp, u, b);
        } else if ("revisit".equals(action)) {
            revisit(resp, u, b);
        } else if ("expert/save".equals(action)) {
            expertSave(resp, b);
        } else if ("expert/status".equals(action)) {
            expertStatus(resp, b);
        } else {
            fail(resp, 400, "不支持的操作");
        }
    }

    // ---------------- 网格员 / 管理员代发求助 ----------------

    private void proxyCreate(HttpServletResponse resp, WebUtil.UserBrief u, JSONObject b) throws IOException {
        long elderlyId = b.optLong("elderlyId", 0);
        Elderly elderly = elderlyId > 0 ? elderlyDao.findById(elderlyId) : null;
        if (elderly == null) {
            fail(resp, 400, "代发求助请选择需要帮助的老人档案");
            return;
        }
        String category = b.optString("category", "").trim();
        if (!NeighborDao.CATEGORIES.contains(category)) {
            fail(resp, 400, "求助类型只能为：" + String.join("、", NeighborDao.CATEGORIES));
            return;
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
        if (address.isEmpty() && elderly.address != null) {
            address = elderly.address.length() > 200 ? elderly.address.substring(0, 200) : elderly.address;
        }
        String preferredTime = trimTo(b.optString("preferredTime", ""), 60);
        String contactPhone = b.optString("contactPhone", "").trim();
        if (contactPhone.isEmpty()) {
            contactPhone = elderly.phone == null ? (u.phone == null ? "" : u.phone) : elderly.phone;
        }
        if (contactPhone.length() > 20) {
            contactPhone = contactPhone.substring(0, 20);
        }
        String proxyType = "GRID".equals(u.role) ? "网格员代发" : "管理员代发";
        String proxyBy = u.realName == null || u.realName.isEmpty() ? u.username : u.realName;
        String requestNo = "NH" + new SimpleDateFormat("yyyyMMddHHmmss").format(new Date())
                + String.format("%03d", (int) (Math.random() * 1000));
        long id = dao.insert(u.id, elderly.id, elderly.name, contactPhone, proxyType, proxyBy, requestNo,
                category, title, content, address, preferredTime, "");
        JSONObject data = new JSONObject();
        data.put("id", id);
        data.put("requestNo", requestNo);
        okData(resp, data);
    }

    // ---------------- 审核 ----------------

    private void review(HttpServletResponse resp, JSONObject b) throws IOException {
        long id = b.optLong("id", 0);
        Map<String, Object> request = dao.find(id);
        if (request == null) {
            fail(resp, 404, "求助单不存在");
            return;
        }
        if (!"待审核".equals(request.get("status"))) {
            fail(resp, 409, "只有待审核的求助才能审核（当前状态：" + request.get("status") + "）");
            return;
        }
        String decision = b.optString("decision", "");
        if ("approve".equals(decision)) {
            if (NeighborDao.PUBLIC_REPAIR.equals(request.get("category"))) {
                fail(resp, 400, "公共报修需由管理员受理并派给网格员，请使用「受理派网格员」");
                return;
            }
            int rows = dao.approve(id);
            if (rows == 0) {
                fail(resp, 409, "求助状态已变化，请刷新后重试");
                return;
            }
            ok(resp, "审核通过，已进入待接单，社区能人可按技能接单");
        } else if ("reject".equals(decision)) {
            String reason = b.optString("reason", "").trim();
            if (reason.isEmpty()) {
                fail(resp, 400, "驳回求助时请填写驳回原因");
                return;
            }
            if (reason.length() > 300) {
                reason = reason.substring(0, 300);
            }
            int rows = dao.reject(id, reason);
            if (rows == 0) {
                fail(resp, 409, "求助状态已变化，请刷新后重试");
                return;
            }
            ok(resp, "已驳回该求助，驳回原因将展示给居民");
        } else {
            fail(resp, 400, "审核结果只能是通过或驳回");
        }
    }

    // ---------------- 15 分钟超时兜底派单 ----------------

    private void dispatch(HttpServletResponse resp, WebUtil.UserBrief u, JSONObject b) throws IOException {
        long id = b.optLong("id", 0);
        long expertId = b.optLong("expertId", 0);
        Map<String, Object> request = dao.find(id);
        if (request == null) {
            fail(resp, 404, "求助单不存在");
            return;
        }
        if (NeighborDao.PUBLIC_REPAIR.equals(request.get("category"))) {
            fail(resp, 400, "公共报修需派给网格员处理，不能派给社区能人");
            return;
        }
        if (!"待接单".equals(request.get("status"))) {
            fail(resp, 409, "只有待接单的求助才能兜底派单（当前状态：" + request.get("status") + "）");
            return;
        }
        Map<String, Object> expert = dao.findExpert(expertId);
        if (expert == null) {
            fail(resp, 404, "所选社区能人不存在");
            return;
        }
        if (!"在岗".equals(expert.get("status"))) {
            fail(resp, 409, "该社区能人已停用，请选择在岗能人");
            return;
        }
        String category = String.valueOf(request.get("category"));
        if (!splitSkills(expert.get("skills")).contains(category)) {
            fail(resp, 400, "所选能人不具备「" + category + "」技能，请选择匹配技能的能人");
            return;
        }
        Object remainObj = request.get("remain_seconds");
        if (remainObj instanceof Number && ((Number) remainObj).longValue() > 0) {
            long remain = ((Number) remainObj).longValue();
            long minutes = (remain + 59) / 60;
            fail(resp, 409, "尚未超过 " + NeighborDao.TIMEOUT_MINUTES
                    + " 分钟接单时限（还剩约 " + minutes + " 分钟），请等待社区能人接单，超时后再兜底派单");
            return;
        }
        String name = String.valueOf(expert.get("name"));
        String phone = expert.get("phone") == null ? "" : String.valueOf(expert.get("phone"));
        int rows = dao.adminDispatch(id, expertId, name, phone);
        if (rows == 0) {
            fail(resp, 409, "求助状态已变化（可能已被能人接单），请刷新后重试");
            return;
        }
        ok(resp, "已兜底派单给社区能人「" + name + "」，服务开始");
    }

    // ---------------- 随手拍公共报修：管理员受理派网格员 / 网格员处理回传照片 ----------------

    private void publicDispatch(HttpServletResponse resp, WebUtil.UserBrief u, JSONObject b) throws IOException {
        long id = b.optLong("id", 0);
        Map<String, Object> request = dao.find(id);
        if (request == null) {
            fail(resp, 404, "报修单不存在");
            return;
        }
        if (!NeighborDao.PUBLIC_REPAIR.equals(request.get("category"))) {
            fail(resp, 400, "只有公共报修才能派给网格员");
            return;
        }
        if (!"待审核".equals(request.get("status"))) {
            fail(resp, 409, "只有待审核的公共报修才能受理派单（当前状态：" + request.get("status") + "）");
            return;
        }
        long gridId = b.optLong("gridId", 0);
        Map<String, Object> grid = dao.findGrid(gridId);
        if (grid == null) {
            fail(resp, 404, "所选网格员不存在或已停用");
            return;
        }
        String gridName = String.valueOf(grid.get("name"));
        String gridPhone = grid.get("phone") == null ? "" : String.valueOf(grid.get("phone"));
        int rows = dao.dispatchGrid(id, gridId, gridName, gridPhone);
        if (rows == 0) {
            fail(resp, 409, "报修状态已变化，请刷新后重试");
            return;
        }
        ok(resp, "已受理并派给网格员「" + gridName + "」，等待处理并回传照片");
    }

    private void publicHandle(HttpServletResponse resp, WebUtil.UserBrief u, JSONObject b) throws IOException {
        if (!"GRID".equals(u.role)) {
            fail(resp, 403, "只有被指派的网格员可以回传处理结果");
            return;
        }
        long id = b.optLong("id", 0);
        Map<String, Object> request = dao.find(id);
        if (request == null) {
            fail(resp, 404, "报修单不存在");
            return;
        }
        if (!NeighborDao.PUBLIC_REPAIR.equals(request.get("category"))) {
            fail(resp, 400, "该求助不是公共报修，不能按公共报修流程处理");
            return;
        }
        if (!"服务中".equals(request.get("status"))) {
            fail(resp, 409, "只有处理中的公共报修才能回传处理结果（当前状态：" + request.get("status") + "）");
            return;
        }
        Object gridObj = request.get("grid_id");
        long gridId = gridObj instanceof Number ? ((Number) gridObj).longValue() : 0;
        if (gridId != u.id) {
            fail(resp, 403, "只能处理派给自己的公共报修");
            return;
        }
        String afterPhoto = trimTo(b.optString("afterPhoto", ""), 255);
        if (afterPhoto.isEmpty()) {
            fail(resp, 400, "请上传处理完成后的现场照片");
            return;
        }
        String note = trimTo(b.optString("handleNote", ""), 500);
        if (note.isEmpty()) {
            note = "已处理完成，现场已恢复";
        }
        int rows = dao.gridHandle(id, u.id, afterPhoto, note);
        if (rows == 0) {
            fail(resp, 409, "报修状态已变化，请刷新后重试");
            return;
        }
        ok(resp, "处理结果与照片已回传，等待居民确认评价");
    }

    // ---------------- 回访 ----------------

    private void revisit(HttpServletResponse resp, WebUtil.UserBrief u, JSONObject b) throws IOException {
        long id = b.optLong("id", 0);
        Map<String, Object> request = dao.find(id);
        if (request == null) {
            fail(resp, 404, "求助单不存在");
            return;
        }
        if (!"已完成".equals(request.get("status"))) {
            fail(resp, 409, "只有已完成的求助才能回访");
            return;
        }
        String result = b.optString("result", "").trim();
        if (!"满意".equals(result) && !"一般".equals(result) && !"不满意".equals(result)) {
            fail(resp, 400, "回访结果只能为：满意、一般、不满意");
            return;
        }
        String note = trimTo(b.optString("note", ""), 300);
        String by = u.realName == null || u.realName.isEmpty() ? u.username : u.realName;
        dao.revisit(id, result, note, by);
        ok(resp, "回访记录已保存");
    }

    // ---------------- 社区能人库 ----------------

    private void expertSave(HttpServletResponse resp, JSONObject b) throws IOException {
        long id = b.optLong("id", 0);
        String name = b.optString("name", "").trim();
        String phone = b.optString("phone", "").trim();
        String intro = trimTo(b.optString("intro", ""), 300);
        String area = trimTo(b.optString("serviceArea", ""), 100);
        if (name.isEmpty()) {
            fail(resp, 400, "请填写能人姓名");
            return;
        }
        if (name.length() > 50) {
            name = name.substring(0, 50);
        }
        if (phone.isEmpty() || phone.length() > 20) {
            fail(resp, 400, "请填写正确的联系电话");
            return;
        }
        if (dao.countExpertByPhone(phone, id) > 0) {
            fail(resp, 409, "该手机号已登记为社区能人");
            return;
        }
        List<String> skills = parseSkills(b);
        if (skills.isEmpty()) {
            fail(resp, 400, "请至少选择一项能人技能");
            return;
        }
        for (String s : skills) {
            if (!NeighborDao.CATEGORIES.contains(s)) {
                fail(resp, 400, "技能只能从以下类型中选择：" + String.join("、", NeighborDao.CATEGORIES));
                return;
            }
        }
        String skillsCsv = String.join(",", skills);
        String status = "停用".equals(b.optString("status", "")) ? "停用" : "在岗";
        final String finalName = name;
        if (id > 0) {
            Map<String, Object> old = dao.findExpert(id);
            if (old == null) {
                fail(resp, 404, "社区能人不存在");
                return;
            }
            final int finalStatus = "在岗".equals(status) ? 1 : 0;
            DbUtil.inTransaction(conn -> {
                dao.updateExpert(id, finalName, phone, skillsCsv, intro, area, status);
                dao.syncExpertUser(id, finalName, phone, finalStatus);
                return null;
            });
            ok(resp, "社区能人信息已更新");
            return;
        }
        // 新增能人：自动创建登录账号（role=EXPERT），初始密码 expert123
        String username = generateUsername(phone);
        User nu = new User();
        nu.username = username;
        nu.password = SecurityUtil.hash("expert123");
        nu.realName = name;
        nu.phone = phone;
        nu.role = "EXPERT";
        nu.gridName = null;
        nu.status = "在岗".equals(status) ? 1 : 0;
        long expertId = DbUtil.inTransaction(conn -> {
            long uid = userDao.insert(nu);
            return dao.insertExpert(uid, finalName, phone, skillsCsv, intro, area, status);
        });
        JSONObject data = new JSONObject();
        data.put("id", expertId);
        data.put("username", username);
        data.put("initialPassword", "expert123");
        okData(resp, data);
    }

    private void expertStatus(HttpServletResponse resp, JSONObject b) throws IOException {
        long id = b.optLong("id", 0);
        String status = b.optString("status", "");
        if (!"在岗".equals(status) && !"停用".equals(status)) {
            fail(resp, 400, "状态只能为 在岗/停用");
            return;
        }
        Map<String, Object> e = dao.findExpert(id);
        if (e == null) {
            fail(resp, 404, "社区能人不存在");
            return;
        }
        final int finalStatus = "在岗".equals(status) ? 1 : 0;
        DbUtil.inTransaction(conn -> {
            dao.updateExpertStatus(id, status);
            dao.syncExpertUser(id, String.valueOf(e.get("name")),
                    e.get("phone") == null ? "" : String.valueOf(e.get("phone")), finalStatus);
            return null;
        });
        ok(resp, "能人状态已改为「" + status + "」");
    }

    private String generateUsername(String phone) {
        String digits = phone.replaceAll("\\D", "");
        String base = "nr" + (digits.length() >= 4 ? digits.substring(digits.length() - 4) : digits);
        String username = base;
        int i = 1;
        while (userDao.existsUsername(username)) {
            username = base + "_" + i;
            i++;
        }
        return username;
    }

    private List<String> parseSkills(JSONObject b) {
        List<String> list = new ArrayList<String>();
        JSONArray arr = b.optJSONArray("skills");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                String v = arr.optString(i, "").trim();
                if (!v.isEmpty() && !list.contains(v)) {
                    list.add(v);
                }
            }
        } else {
            for (String s : b.optString("skills", "").split("[,，]")) {
                String v = s.trim();
                if (!v.isEmpty() && !list.contains(v)) {
                    list.add(v);
                }
            }
        }
        return list;
    }

    private static List<String> splitSkills(Object raw) {
        List<String> list = new ArrayList<String>();
        if (raw == null) {
            return list;
        }
        for (String s : String.valueOf(raw).split("[,，]")) {
            String v = s.trim();
            if (!v.isEmpty()) {
                list.add(v);
            }
        }
        return list;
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
