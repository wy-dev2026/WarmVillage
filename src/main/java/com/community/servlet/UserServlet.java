package com.community.servlet;

import com.community.dao.ElderlyDao;
import com.community.dao.UserDao;
import com.community.entity.Elderly;
import com.community.entity.FamilyContact;
import com.community.entity.User;
import com.community.util.SecurityUtil;
import com.community.util.WebUtil;
import org.json.JSONArray;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 当前用户资料、修改密码、关联档案与家属/老人绑定。 */
@WebServlet("/api/user/profile")
public class UserServlet extends BaseServlet {

    private final UserDao userDao = new UserDao();
    private final ElderlyDao elderlyDao = new ElderlyDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        User full = userDao.findById(u.id);
        JSONObject data = JsonUtilBridge.fromBean(full);
        data.remove("password");
        data.put("roleName", roleName(u.role));

        if ("ELDER".equals(u.role)) {
            Elderly self = elderlyDao.findByPhone(u.phone);
            data.put("elderly", elderWithGrid(self));
            data.put("familyContacts", familyContacts(self));
        }
        if ("FAMILY".equals(u.role)) {
            data.put("linkedElderly", linkedElderly(u));
        }
        okData(resp, data);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        String action = WebUtil.param(req, "action", "");
        if (!"bind".equals(action)) {
            fail(resp, 400, "不支持的操作");
            return;
        }
        if ("ELDER".equals(currentUser(req).role)) {
            bindFamily(req, resp);
            return;
        }
        if ("FAMILY".equals(currentUser(req).role)) {
            bindElderly(req, resp);
            return;
        }
        fail(resp, 403, "当前角色不支持绑定");
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        long contactId = WebUtil.paramLong(req, "contactId", 0);
        FamilyContact c = contactId <= 0 ? null : elderlyDao.findContact(contactId);
        if (c == null) {
            fail(resp, 404, "绑定关系不存在");
            return;
        }
        boolean mine;
        if ("ELDER".equals(u.role)) {
            Elderly self = elderlyDao.findByPhone(u.phone);
            mine = self != null && self.getId().equals(c.elderlyId);
        } else if ("FAMILY".equals(u.role)) {
            mine = u.id == (c.userId == null ? -1L : c.userId.longValue());
        } else {
            mine = false;
        }
        if (!mine) {
            fail(resp, 403, "无权解除该绑定");
            return;
        }
        elderlyDao.deleteContact(contactId);
        ok(resp, "已解除绑定");
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        String action = WebUtil.param(req, "action", "profile");
        if ("password".equals(action)) {
            changePassword(req, resp);
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        User full = userDao.findById(u.id);
        JSONObject b = WebUtil.readJson(req);
        if (b.has("realName")) {
            full.realName = b.optString("realName", full.realName);
        }
        if (b.has("phone")) {
            full.phone = b.optString("phone", full.phone);
        }
        userDao.update(full);
        WebUtil.setUser(req, WebUtil.toBrief(full));
        ok(resp, "资料已更新");
    }

    /** 老人端：把家属手机号绑定到自己名下。 */
    private void bindFamily(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        WebUtil.UserBrief u = currentUser(req);
        JSONObject b = WebUtil.readJson(req);
        String name = b.optString("name", WebUtil.param(req, "name", "")).trim();
        String relation = b.optString("relation", WebUtil.param(req, "relation", "")).trim();
        String phone = b.optString("phone", WebUtil.param(req, "phone", "")).trim();
        if (phone.isEmpty()) {
            fail(resp, 400, "请填写家属手机号");
            return;
        }
        if (!phone.matches("\\d{6,20}")) {
            fail(resp, 400, "手机号格式不正确");
            return;
        }
        Elderly self = ensureElderly(u);
        if (self == null) {
            fail(resp, 400, "未找到你的老人档案，请联系社区网格员");
            return;
        }
        User linked = userDao.findByPhone(phone, "FAMILY");
        FamilyContact exist = elderlyDao.findContactByPhone(self.getId(), phone);
        if (exist == null && linked != null) {
            exist = elderlyDao.findContactByUser(self.getId(), linked.getId());
        }
        String finalName = name.isEmpty() ? (linked != null && linked.realName != null ? linked.realName : "家属") : name;
        if (exist == null) {
            FamilyContact c = new FamilyContact();
            c.elderlyId = self.getId();
            c.userId = linked == null ? null : linked.getId();
            c.name = finalName;
            c.relation = relation.isEmpty() ? "家属" : relation;
            c.phone = phone;
            c.priority = elderlyDao.contacts(self.getId()).size() + 1;
            c.isPrimary = c.priority == 1 ? 1 : 0;
            elderlyDao.addContact(c);
        } else {
            exist.name = finalName;
            exist.relation = relation.isEmpty() ? exist.relation : relation;
            exist.phone = phone;
            if (linked != null) {
                exist.userId = linked.getId();
            }
            elderlyDao.updateContact(exist);
        }
        ok(resp, linked == null
                ? "已添加家属联系人，该手机号注册家属账号后会自动建立双向关联"
                : "已绑定家属账号，双方可互相查看");
    }

    /** 家属端：通过老人手机号绑定老人档案。 */
    private void bindElderly(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        WebUtil.UserBrief u = currentUser(req);
        JSONObject b = WebUtil.readJson(req);
        String phone = b.optString("phone", WebUtil.param(req, "phone", "")).trim();
        String relation = b.optString("relation", WebUtil.param(req, "relation", "")).trim();
        if (phone.isEmpty()) {
            fail(resp, 400, "请填写老人手机号");
            return;
        }
        Elderly e = elderlyDao.findByPhone(phone);
        if (e == null) {
            fail(resp, 404, "未找到该手机号对应的老人档案，请联系社区网格员核对");
            return;
        }
        FamilyContact exist = elderlyDao.findContactByUser(e.getId(), u.id);
        if (exist == null) {
            FamilyContact c = new FamilyContact();
            c.elderlyId = e.getId();
            User me = userDao.findById(u.id);
            c.userId = u.id;
            c.name = me == null || me.realName == null ? "家属" : me.realName;
            c.relation = relation.isEmpty() ? "家属" : relation;
            c.phone = me == null ? u.phone : me.phone;
            c.priority = elderlyDao.contacts(e.getId()).size() + 1;
            c.isPrimary = c.priority == 1 ? 1 : 0;
            elderlyDao.addContact(c);
        } else if (!relation.isEmpty()) {
            exist.relation = relation;
            elderlyDao.updateContact(exist);
        }
        ok(resp, "已绑定老人 " + (e.name == null ? "" : e.name) + "，老人端也会显示你的信息");
    }

    /** 老人端如果还没有档案，用注册资料补一条，保证双向绑定可用。 */
    private Elderly ensureElderly(WebUtil.UserBrief u) {
        Elderly self = elderlyDao.findByPhone(u.phone);
        if (self != null) {
            return self;
        }
        if (u.phone == null || u.phone.trim().isEmpty()) {
            return null;
        }
        User me = userDao.findById(u.id);
        Elderly e = new Elderly();
        e.name = me == null || me.realName == null || me.realName.trim().isEmpty() ? "社区老人" : me.realName;
        e.phone = u.phone;
        e.source = "居民自助登记";
        e.status = 1;
        long id = elderlyDao.insert(e);
        return elderlyDao.findById(id);
    }

    /** 老人端展示：自己名下的家属联系人，含是否已关联账号。 */
    private JSONArray familyContacts(Elderly self) {
        JSONArray arr = new JSONArray();
        if (self == null) {
            return arr;
        }
        for (FamilyContact c : elderlyDao.contacts(self.getId())) {
            JSONObject o = JsonUtilBridge.fromBean(c);
            User linked = c.userId == null ? null : userDao.findById(c.userId);
            o.put("bound", linked != null);
            o.put("boundName", linked == null || linked.realName == null ? "" : linked.realName);
            arr.put(o);
        }
        return arr;
    }

    /** 家属端展示：已绑定账号的老人 + 手机号匹配的老人，合并去重。 */
    private JSONArray linkedElderly(WebUtil.UserBrief u) {
        Map<Long, JSONObject> merged = new LinkedHashMap<Long, JSONObject>();
        for (FamilyContact c : elderlyDao.contactsByUser(u.id)) {
            Elderly e = elderlyDao.findById(c.elderlyId);
            if (e == null) {
                continue;
            }
            JSONObject o = elderWithGrid(e);
            o.put("contactId", c.id);
            o.put("relation", c.relation == null ? "家属" : c.relation);
            o.put("bound", true);
            merged.put(e.getId(), o);
        }
        if (u.phone != null && !u.phone.trim().isEmpty()) {
            for (Elderly e : elderlyDao.list(u.phone, null, 1, 50)) {
                if (merged.containsKey(e.getId())) {
                    continue;
                }
                JSONObject o = elderWithGrid(e);
                FamilyContact c = elderlyDao.findContactByUser(e.getId(), u.id);
                o.put("contactId", c == null ? 0 : c.id);
                o.put("relation", c == null || c.relation == null ? "家属" : c.relation);
                o.put("bound", c != null);
                merged.put(e.getId(), o);
            }
        }
        JSONArray arr = new JSONArray();
        for (JSONObject o : merged.values()) {
            arr.put(o);
        }
        return arr;
    }

    private void changePassword(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        WebUtil.UserBrief u = currentUser(req);
        JSONObject b = WebUtil.readJson(req);
        String oldPwd = b.optString("oldPassword", "");
        String newPwd = b.optString("newPassword", "");
        if (newPwd.length() < 6) {
            fail(resp, 400, "新密码至少 6 位");
            return;
        }
        User full = userDao.findById(u.id);
        if (!SecurityUtil.matches(oldPwd, full.password)) {
            fail(resp, 400, "原密码不正确");
            return;
        }
        userDao.updatePassword(u.id, SecurityUtil.hash(newPwd));
        ok(resp, "密码已修改");
    }

    private JSONObject elderWithGrid(Elderly e) {
        JSONObject o = JsonUtilBridge.fromBean(e);
        if (e == null || e.gridId == null) {
            return o;
        }
        User grid = userDao.findById(e.gridId);
        if (grid != null) {
            o.put("gridName", grid.realName == null ? "" : grid.realName);
            o.put("gridPhone", grid.phone == null ? "" : grid.phone);
        }
        return o;
    }

    private String roleName(String role) {
        if (role == null) {
            return "";
        }
        switch (role) {
            case "ADMIN": return "社区管理员";
            case "GRID": return "网格员";
            case "VOLUNTEER": return "社区居民";
            case "FAMILY": return "家属";
            case "PROVIDER": return "服务商";
            case "ELDER": return "老人";
            default: return role;
        }
    }

    /** 内部桥接，避免与 org.json.JSONObject 命名冲突。 */
    private static class JsonUtilBridge {
        static JSONObject fromBean(Object o) {
            return com.community.util.JsonUtil.fromBean(o);
        }
    }
}
