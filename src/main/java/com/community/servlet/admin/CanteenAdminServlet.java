package com.community.servlet.admin;

import com.community.dao.CanteenDao;
import com.community.servlet.BaseServlet;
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
 * 管理端社区食堂：分类、菜品上下架、每日菜单与库存、订餐订单状态流转。
 * GET  /api/admin/canteen/overview?date=yyyy-MM-dd
 * POST /api/admin/canteen/action
 */
@WebServlet({"/api/admin/canteen/overview", "/api/admin/canteen/action"})
public class CanteenAdminServlet extends BaseServlet {

    private final CanteenDao dao = new CanteenDao();

    private static final String[] STATUS_FLOW = {"已下单", "备餐中", "配送中", "已送达", "已评价"};

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN")) {
            return;
        }
        if (!"/api/admin/canteen/overview".equals(req.getServletPath())) {
            fail(resp, 404, "接口不存在");
            return;
        }
        String date = WebUtil.param(req, "date", new SimpleDateFormat("yyyy-MM-dd").format(new Date()));
        dao.markNoShowExpired();
        JSONObject data = new JSONObject();
        data.put("date", date);
        data.put("categories", toArray(dao.categories()));
        data.put("dishes", toArray(dao.dishes()));
        data.put("menu", toArray(dao.adminMenu(date)));
        data.put("orders", toArray(dao.listOrders(null, WebUtil.param(req, "status", ""))));
        data.put("counts", new JSONObject(dao.statusCounts()));
        data.put("reservations", toArray(dao.listReservations(null, date, WebUtil.param(req, "reserveStatus", ""))));
        data.put("reserveStats", new JSONObject(dao.reservationCounts(date)));
        okData(resp, data);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN")) {
            return;
        }
        if (!"/api/admin/canteen/action".equals(req.getServletPath())) {
            fail(resp, 404, "接口不存在");
            return;
        }
        JSONObject b = WebUtil.readJson(req);
        String action = b.optString("action", "");
        switch (action) {
            case "category/add":
                categoryAdd(resp, b);
                break;
            case "category/delete":
                categoryDelete(resp, b);
                break;
            case "dish/save":
                dishSave(resp, b);
                break;
            case "dish/status":
                dishStatus(resp, b);
                break;
            case "menu/save":
                menuSave(resp, b);
                break;
            case "menu/stock":
                menuStock(resp, b);
                break;
            case "menu/delete":
                menuDelete(resp, b);
                break;
            case "order/advance":
                orderAdvance(resp, b);
                break;
            case "menu/reserve":
                menuReserve(resp, b);
                break;
            case "reserve/verify":
                reserveVerify(resp, b);
                break;
            case "reserve/cancel":
                reserveCancel(resp, b);
                break;
            default:
                fail(resp, 400, "不支持的操作");
        }
    }

    private void categoryAdd(HttpServletResponse resp, JSONObject b) throws IOException {
        String name = b.optString("name", "").trim();
        if (name.isEmpty()) {
            fail(resp, 400, "请填写分类名称");
            return;
        }
        if (name.length() > 50) {
            fail(resp, 400, "分类名称过长");
            return;
        }
        long id = dao.addCategory(name, b.optInt("sortNo", 99));
        JSONObject data = new JSONObject();
        data.put("id", id);
        okData(resp, data);
    }

    private void categoryDelete(HttpServletResponse resp, JSONObject b) throws IOException {
        long id = b.optLong("id", 0);
        if (dao.countDishesByCategory(id) > 0) {
            fail(resp, 409, "该分类下还有菜品，不能删除");
            return;
        }
        dao.deleteCategory(id);
        ok(resp, "分类已删除");
    }

    private void dishSave(HttpServletResponse resp, JSONObject b) throws IOException {
        long id = b.optLong("id", 0);
        long categoryId = b.optLong("categoryId", 0);
        String name = b.optString("name", "").trim();
        if (categoryId <= 0) {
            fail(resp, 400, "请选择菜品分类");
            return;
        }
        if (name.isEmpty()) {
            fail(resp, 400, "请填写菜品名称");
            return;
        }
        double price = b.optDouble("price", -1);
        if (price < 0 || price > 9999) {
            fail(resp, 400, "请填写正确的价格");
            return;
        }
        String desc = trimTo(b.optString("description", ""), 300);
        String unit = b.optString("unit", "份").trim();
        if (unit.isEmpty()) {
            unit = "份";
        }
        String icon = b.optString("icon", "餐").trim();
        if (icon.isEmpty()) {
            icon = "餐";
        }
        if (icon.length() > 2) {
            icon = icon.substring(0, 2);
        }
        String tags = trimTo(b.optString("tags", ""), 100);
        String image = trimTo(b.optString("image", ""), 255);
        String status = "下架".equals(b.optString("status", "")) ? "下架" : "上架";
        if (id > 0) {
            java.util.Map<String, Object> old = dao.findDish(id);
            if (old == null) {
                fail(resp, 404, "菜品不存在");
                return;
            }
            if (!b.has("image") && old.get("image") != null) {
                image = String.valueOf(old.get("image"));
            }
            dao.updateDish(id, categoryId, name, desc, price, unit, icon, image, tags, status);
            ok(resp, "菜品已更新");
        } else {
            long newId = dao.insertDish(categoryId, name, desc, price, unit, icon, image, tags, status);
            JSONObject data = new JSONObject();
            data.put("id", newId);
            okData(resp, data);
        }
    }

    private void dishStatus(HttpServletResponse resp, JSONObject b) throws IOException {
        long id = b.optLong("id", 0);
        String status = b.optString("status", "");
        if (!"上架".equals(status) && !"下架".equals(status)) {
            fail(resp, 400, "状态只能为 上架/下架");
            return;
        }
        if (dao.findDish(id) == null) {
            fail(resp, 404, "菜品不存在");
            return;
        }
        dao.updateDishStatus(id, status);
        ok(resp, "菜品已" + status);
    }

    private void menuSave(HttpServletResponse resp, JSONObject b) throws IOException {
        long dishId = b.optLong("dishId", 0);
        String date = b.optString("date", "").trim();
        String mealType = b.optString("mealType", "午餐");
        if (date.isEmpty() || !date.matches("\\d{4}-\\d{2}-\\d{2}")) {
            fail(resp, 400, "请选择菜单日期");
            return;
        }
        if (!"午餐".equals(mealType) && !"晚餐".equals(mealType)) {
            fail(resp, 400, "餐次只能为午餐/晚餐");
            return;
        }
        if (dao.findDish(dishId) == null) {
            fail(resp, 404, "菜品不存在");
            return;
        }
        int stock = b.optInt("stock", 20);
        if (stock < 0 || stock > 9999) {
            fail(resp, 400, "库存份数需在 0-9999 之间");
            return;
        }
        dao.saveMenu(dishId, date, mealType, stock);
        ok(resp, "已加入 " + date + " " + mealType + " 菜单，共 " + stock + " 份");
    }

    private void menuStock(HttpServletResponse resp, JSONObject b) throws IOException {
        long id = b.optLong("id", 0);
        int stock = b.optInt("stock", -1);
        if (stock < 0 || stock > 9999) {
            fail(resp, 400, "库存份数需在 0-9999 之间");
            return;
        }
        if (dao.findMenu(id) == null) {
            fail(resp, 404, "菜单项不存在");
            return;
        }
        dao.updateMenuStock(id, stock);
        ok(resp, "库存已更新为 " + stock + " 份");
    }

    private void menuDelete(HttpServletResponse resp, JSONObject b) throws IOException {
        long id = b.optLong("id", 0);
        if (dao.findMenu(id) == null) {
            fail(resp, 404, "菜单项不存在");
            return;
        }
        long active = dao.count("SELECT COUNT(*) FROM canteen_reservation WHERE menu_id=? AND status='已预约'", id);
        if (active > 0) {
            fail(resp, 409, "该菜单项还有 " + active + " 条待取餐预约，请先处理后再移除");
            return;
        }
        dao.deleteMenu(id);
        ok(resp, "已从当日菜单移除");
    }

    /** 设置菜品预约：是否开放、限量总份数、预约截止时间、取餐时段。 */
    private void menuReserve(HttpServletResponse resp, JSONObject b) throws IOException {
        long id = b.optLong("id", 0);
        Map<String, Object> menu = dao.findMenu(id);
        if (menu == null) {
            fail(resp, 404, "菜单项不存在");
            return;
        }
        Object enabledRaw = b.opt("reserveEnabled");
        boolean enabled = enabledRaw instanceof Boolean ? (Boolean) enabledRaw
                : ("1".equals(String.valueOf(enabledRaw)) || "true".equalsIgnoreCase(String.valueOf(enabledRaw)));
        int limit = b.optInt("reserveLimit", 0);
        String cutoff = trimTo(b.optString("reserveCutoff", ""), 19);
        String start = trimTo(b.optString("pickupStart", ""), 5);
        String end = trimTo(b.optString("pickupEnd", ""), 5);
        int taken = CanteenDao.toInt(menu.get("reserve_taken"));
        String menuDate = String.valueOf(menu.get("menu_date"));
        if (enabled) {
            if (limit < 1 || limit > 9999) {
                fail(resp, 400, "预约总份数需在 1-9999 之间");
                return;
            }
            if (limit < taken) {
                fail(resp, 400, "预约总份数不能小于已预约份数 " + taken + " 份");
                return;
            }
            if (cutoff.length() == 16) {
                cutoff = cutoff + ":00";
            }
            if (!cutoff.matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}")) {
                fail(resp, 400, "请选择预约截止时间");
                return;
            }
            if (!start.matches("\\d{2}:\\d{2}") || !end.matches("\\d{2}:\\d{2}")) {
                fail(resp, 400, "请选择取餐开始和结束时间（HH:mm）");
                return;
            }
            if (start.compareTo(end) >= 0) {
                fail(resp, 400, "取餐结束时间必须晚于开始时间");
                return;
            }
            try {
                SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
                f.setLenient(false);
                java.util.Date cutoffDate = f.parse(cutoff);
                SimpleDateFormat f2 = new SimpleDateFormat("yyyy-MM-dd HH:mm");
                f2.setLenient(false);
                java.util.Date pickupStart = f2.parse(menuDate + " " + start);
                if (cutoffDate.after(pickupStart)) {
                    fail(resp, 400, "预约截止时间不能晚于取餐开始时间 " + start);
                    return;
                }
            } catch (Exception e) {
                fail(resp, 400, "预约截止时间或取餐时段格式不正确");
                return;
            }
        } else {
            if (limit < taken) {
                limit = taken;
            }
            if (limit < 0) {
                limit = 0;
            }
            cutoff = null;
            start = null;
            end = null;
        }
        dao.updateMenuReserve(id, enabled, limit, cutoff, start, end);
        ok(resp, enabled ? "预约设置已保存：限量 " + limit + " 份，取餐时段 " + start + "-" + end
                : "已关闭该菜品预约");
    }

    /** 管理端核销取餐码：支持按预约 id 或 6 位取餐码核销。 */
    private void reserveVerify(HttpServletResponse resp, JSONObject b) throws IOException {
        dao.markNoShowExpired();
        String date = trimTo(b.optString("date", ""), 10);
        if (!date.matches("\\d{4}-\\d{2}-\\d{2}")) {
            date = new SimpleDateFormat("yyyy-MM-dd").format(new Date());
        }
        long id = b.optLong("id", 0);
        String code = trimTo(b.optString("code", ""), 6);
        Map<String, Object> r;
        if (id > 0) {
            r = dao.findReservation(id);
        } else {
            if (!code.matches("\\d{6}")) {
                fail(resp, 400, "请输入 6 位取餐码");
                return;
            }
            r = dao.findActiveReservationByCode(code, date);
        }
        if (r == null) {
            fail(resp, 404, "未找到待取餐的预约，请核对日期和取餐码");
            return;
        }
        String status = String.valueOf(r.get("status"));
        if (!"已预约".equals(status)) {
            fail(resp, 409, "该预约状态为「" + status + "」，不能核销");
            return;
        }
        if (id > 0 && !code.isEmpty() && !code.equals(String.valueOf(r.get("verify_code")))) {
            fail(resp, 400, "取餐码与预约不匹配");
            return;
        }
        if (!dao.verifyReservation(id > 0 ? id : CanteenDao.toLong(r.get("id")))) {
            fail(resp, 409, "预约状态已变化，请刷新后重试");
            return;
        }
        okData(resp, new JSONObject().put("message", "核销成功：" + r.get("eater_name") + " · "
                + r.get("dish_name") + " × " + r.get("qty")).put("verifyCode", r.get("verify_code")));
    }

    private void reserveCancel(HttpServletResponse resp, JSONObject b) throws IOException {
        dao.markNoShowExpired();
        long id = b.optLong("id", 0);
        Map<String, Object> r = dao.findReservation(id);
        if (r == null) {
            fail(resp, 404, "预约不存在");
            return;
        }
        if (!"已预约".equals(r.get("status"))) {
            fail(resp, 409, "该预约状态为「" + r.get("status") + "」，不能取消");
            return;
        }
        if (!dao.cancelReservation(id)) {
            fail(resp, 409, "预约状态已变化，请刷新后重试");
            return;
        }
        ok(resp, "预约已取消，预约名额与库存已退回");
    }

    private void orderAdvance(HttpServletResponse resp, JSONObject b) throws IOException {
        long id = b.optLong("id", 0);
        Map<String, Object> order = dao.findOrder(id);
        if (order == null) {
            fail(resp, 404, "订单不存在");
            return;
        }
        String status = String.valueOf(order.get("status"));
        String orderType = String.valueOf(order.get("order_type"));
        String next;
        if ("已下单".equals(status)) {
            next = "备餐中";
        } else if ("备餐中".equals(status)) {
            next = "DELIVERY".equals(orderType) ? "配送中" : "已送达";
        } else if ("配送中".equals(status)) {
            next = "已送达";
        } else {
            fail(resp, 409, "订单已" + status + "，无需继续推进");
            return;
        }
        dao.updateOrderStatus(id, next);
        ok(resp, "订单已更新为「" + next + "」");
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
