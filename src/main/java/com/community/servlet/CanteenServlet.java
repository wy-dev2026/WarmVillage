package com.community.servlet;

import com.community.dao.CanteenDao;
import com.community.dao.ElderlyDao;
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
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 居民端社区食堂：今日菜单、下单（到店/送餐）、模拟支付、评价、菜品限量预约与取餐码。
 * GET  /api/canteen/menu         菜单（含分类、份数、预约名额）
 * GET  /api/canteen/orders       我的订餐
 * GET  /api/canteen/reservations 我的预约
 * POST /api/canteen/order        下单
 * POST /api/canteen/reserve      菜品预约（先到先得）
 * POST /api/canteen/action       pay / evaluate / cancelReserve
 */
@WebServlet({"/api/canteen/menu", "/api/canteen/orders", "/api/canteen/order",
        "/api/canteen/action", "/api/canteen/reservations", "/api/canteen/reserve"})
public class CanteenServlet extends BaseServlet {

    private final CanteenDao dao = new CanteenDao();
    private final ElderlyDao elderlyDao = new ElderlyDao();
    private static final java.security.SecureRandom CODE_RANDOM = new java.security.SecureRandom();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        String path = req.getServletPath();
        if ("/api/canteen/menu".equals(path)) {
            dao.markNoShowExpired();
            String date = WebUtil.param(req, "date", new SimpleDateFormat("yyyy-MM-dd").format(new Date()));
            String mealType = WebUtil.param(req, "mealType", "");
            JSONObject data = new JSONObject();
            data.put("date", date);
            data.put("serverTime", new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()));
            data.put("categories", toArray(dao.categories()));
            data.put("dishes", toArray(dao.publicMenu(date, mealType)));
            data.put("linkedElderly", linkedElderly(u));
            data.put("me", meInfo(u));
            okData(resp, data);
        } else if ("/api/canteen/orders".equals(path)) {
            JSONObject data = new JSONObject();
            data.put("list", toArray(dao.listOrders(u.id, WebUtil.param(req, "status", ""))));
            data.put("counts", new JSONObject(dao.statusCounts()));
            okData(resp, data);
        } else if ("/api/canteen/reservations".equals(path)) {
            dao.markNoShowExpired();
            JSONObject data = new JSONObject();
            data.put("list", toArray(dao.listReservations(u.id, "", "")));
            data.put("serverTime", new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()));
            okData(resp, data);
        } else {
            fail(resp, 404, "接口不存在");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        JSONObject b = WebUtil.readJson(req);
        String path = req.getServletPath();
        if ("/api/canteen/order".equals(path)) {
            create(req, resp, u, b);
        } else if ("/api/canteen/reserve".equals(path)) {
            createReserve(req, resp, u, b);
        } else if ("/api/canteen/action".equals(path)) {
            String action = b.optString("action", "");
            if ("cancelReserve".equals(action)) {
                cancelReserve(resp, u, b);
                return;
            }
            long id = b.optLong("id", 0);
            Map<String, Object> order = dao.findOrder(id);
            if (order == null) {
                fail(resp, 404, "订单不存在");
                return;
            }
            if (CanteenDao.toLong(order.get("user_id")) != u.id) {
                fail(resp, 403, "只能操作自己的订单");
                return;
            }
            if ("pay".equals(action)) {
                if ("已支付".equals(order.get("pay_status"))) {
                    fail(resp, 409, "订单已支付，无需重复支付");
                    return;
                }
                dao.updatePayStatus(id, "已支付");
                ok(resp, "支付成功（模拟支付）");
            } else if ("evaluate".equals(action)) {
                if (!"已送达".equals(order.get("status"))) {
                    fail(resp, 409, "订单送达后才能评价");
                    return;
                }
                int rating = Math.max(1, Math.min(5, b.optInt("rating", 5)));
                String evaluate = b.optString("evaluate", "").trim();
                if (evaluate.isEmpty()) {
                    evaluate = "满意";
                }
                if (evaluate.length() > 300) {
                    evaluate = evaluate.substring(0, 300);
                }
                dao.evaluateOrder(id, rating, evaluate);
                ok(resp, "评价成功，感谢您的反馈");
            } else {
                fail(resp, 400, "不支持的操作");
            }
        } else {
            fail(resp, 404, "接口不存在");
        }
    }

    /** 菜品限量预约：名额与库存原子抢占，先到先得，生成 6 位取餐码。 */
    private void createReserve(HttpServletRequest req, HttpServletResponse resp, WebUtil.UserBrief u, JSONObject b)
            throws IOException {
        long menuId = b.optLong("menuId", 0);
        int qty = b.optInt("quantity", 1);
        if (qty <= 0 || qty > 20) {
            fail(resp, 400, "预约份数不合法");
            return;
        }
        dao.markNoShowExpired();
        Map<String, Object> menu = dao.findMenu(menuId);
        if (menu == null) {
            fail(resp, 404, "所选菜品不在菜单中");
            return;
        }
        Map<String, Object> dish = dao.findDish(CanteenDao.toLong(menu.get("dish_id")));
        if (dish == null || !"上架".equals(dish.get("status"))) {
            fail(resp, 409, "所选菜品已下架，请刷新菜单");
            return;
        }
        if (!flag(menu.get("reserve_enabled"))) {
            fail(resp, 409, "该菜品未开放预约");
            return;
        }
        String menuDate = String.valueOf(menu.get("menu_date"));
        String today = new SimpleDateFormat("yyyy-MM-dd").format(new Date());
        if (menuDate.compareTo(today) < 0) {
            fail(resp, 409, "该菜单日期已过，无法预约");
            return;
        }
        Date now = new Date();
        Date cutoff = parseDateTime(String.valueOf(menu.get("reserve_cutoff")), "yyyy-MM-dd HH:mm:ss");
        if (cutoff != null && !now.before(cutoff)) {
            fail(resp, 409, "预约已截止（截止时间 " + String.valueOf(menu.get("reserve_cutoff")) + "）");
            return;
        }
        Date pickupEnd = parseDateTime(menuDate + " " + (menu.get("pickup_end") == null ? "" : menu.get("pickup_end")),
                "yyyy-MM-dd HH:mm");
        if (pickupEnd != null && !now.before(pickupEnd)) {
            fail(resp, 409, "取餐时段已结束，无法预约");
            return;
        }
        int limit = CanteenDao.toInt(menu.get("reserve_limit"));
        int taken = CanteenDao.toInt(menu.get("reserve_taken"));
        int left = Math.max(0, limit - taken);
        if (left < qty) {
            fail(resp, 409, left <= 0 ? "预约名额已满，下次早点来哦" : "预约名额不足，仅剩 " + left + " 份");
            return;
        }
        int remain = CanteenDao.toInt(menu.get("remaining_stock"));
        if (remain < qty) {
            fail(resp, 409, "该菜品剩余 " + remain + " 份，库存不足");
            return;
        }

        // 为本人或已绑定的老人预约
        long elderlyId = b.optLong("elderlyId", 0);
        Elderly target = null;
        if (elderlyId > 0) {
            target = resolveAllowedElderly(u, elderlyId);
            if (target == null) {
                fail(resp, 403, "只能为本人或已绑定的老人预约");
                return;
            }
        }
        String eaterName = target != null && target.name != null && !target.name.isEmpty()
                ? target.name
                : (u.realName == null || u.realName.isEmpty() ? u.username : u.realName);

        // 生成当日唯一取餐码（6 位数字）
        String verifyCode = null;
        for (int i = 0; i < 30; i++) {
            String code = String.format("%06d", CODE_RANDOM.nextInt(1000000));
            if (dao.countActiveByCode(code, menuDate) == 0) {
                verifyCode = code;
                break;
            }
        }
        if (verifyCode == null) {
            fail(resp, 500, "取餐码生成失败，请稍后重试");
            return;
        }
        double price = CanteenDao.toDouble(dish.get("price"));
        double amount = Math.round(price * qty * 100.0) / 100.0;
        Map<String, Object> r = new LinkedHashMap<String, Object>();
        String reservationNo = "CR" + new SimpleDateFormat("yyyyMMddHHmmss").format(now)
                + String.format("%03d", (int) (Math.random() * 1000));
        r.put("reservationNo", reservationNo);
        r.put("userId", u.id);
        r.put("elderlyId", target == null ? null : target.id);
        r.put("eaterName", eaterName);
        r.put("menuId", menuId);
        r.put("dishId", dish.get("id"));
        r.put("dishName", dish.get("name"));
        r.put("menuDate", menuDate);
        r.put("mealType", menu.get("meal_type"));
        r.put("qty", qty);
        r.put("unitPrice", price);
        r.put("amount", amount);
        r.put("verifyCode", verifyCode);

        long id = dao.createReservation(r);
        if (id <= 0) {
            fail(resp, 409, "预约名额已满或库存不足，请刷新后重试");
            return;
        }
        JSONObject data = new JSONObject();
        data.put("id", id);
        data.put("reservationNo", reservationNo);
        data.put("verifyCode", verifyCode);
        data.put("qty", qty);
        data.put("amount", amount);
        data.put("dishName", dish.get("name"));
        data.put("menuDate", menuDate);
        data.put("mealType", menu.get("meal_type"));
        data.put("pickupStart", menu.get("pickup_start") == null ? "" : menu.get("pickup_start"));
        data.put("pickupEnd", menu.get("pickup_end") == null ? "" : menu.get("pickup_end"));
        okData(resp, data);
    }

    /** 取餐时段开始前可取消预约，退回预约名额与库存。 */
    private void cancelReserve(HttpServletResponse resp, WebUtil.UserBrief u, JSONObject b) throws IOException {
        dao.markNoShowExpired();
        long id = b.optLong("id", 0);
        Map<String, Object> r = dao.findReservation(id);
        if (r == null) {
            fail(resp, 404, "预约不存在");
            return;
        }
        if (CanteenDao.toLong(r.get("user_id")) != u.id) {
            fail(resp, 403, "只能取消自己的预约");
            return;
        }
        if (!"已预约".equals(r.get("status"))) {
            fail(resp, 409, "当前预约状态为「" + r.get("status") + "」，不能取消");
            return;
        }
        Date pickupStart = parseDateTime(String.valueOf(r.get("menu_date")) + " "
                + (r.get("pickup_start") == null ? "" : r.get("pickup_start")), "yyyy-MM-dd HH:mm");
        if (pickupStart != null && !new Date().before(pickupStart)) {
            fail(resp, 409, "取餐时段已开始，不能取消预约");
            return;
        }
        if (!dao.cancelReservation(id)) {
            fail(resp, 409, "预约状态已变化，请刷新后重试");
            return;
        }
        ok(resp, "预约已取消，名额已释放");
    }

    private static boolean flag(Object v) {
        if (v instanceof Boolean) {
            return (Boolean) v;
        }
        if (v instanceof Number) {
            return ((Number) v).intValue() != 0;
        }
        String s = String.valueOf(v);
        return "1".equals(s) || "true".equalsIgnoreCase(s);
    }

    private static Date parseDateTime(String s, String pattern) {
        if (s == null || s.trim().isEmpty() || "null".equals(s.trim())) {
            return null;
        }
        try {
            SimpleDateFormat f = new SimpleDateFormat(pattern);
            f.setLenient(false);
            return f.parse(s.trim());
        } catch (Exception e) {
            return null;
        }
    }

    private void create(HttpServletRequest req, HttpServletResponse resp, WebUtil.UserBrief u, JSONObject b)
            throws IOException {
        JSONArray items = b.optJSONArray("items");
        if (items == null || items.length() == 0) {
            fail(resp, 400, "请先选择菜品");
            return;
        }
        if (items.length() > 20) {
            fail(resp, 400, "一次最多选择 20 道菜");
            return;
        }
        String orderType = b.optString("orderType", "DINE_IN");
        if (!"DINE_IN".equals(orderType) && !"DELIVERY".equals(orderType)) {
            fail(resp, 400, "用餐方式只能选择到店就餐或送餐上门");
            return;
        }
        String address = b.optString("deliveryAddress", "").trim();
        if ("DELIVERY".equals(orderType) && address.isEmpty()) {
            fail(resp, 400, "送餐上门请填写送餐地址");
            return;
        }
        if (address.length() > 200) {
            address = address.substring(0, 200);
        }
        String mealType = b.optString("mealTime", "午餐");
        if (!"午餐".equals(mealType) && !"晚餐".equals(mealType)) {
            mealType = "午餐";
        }
        String slotTime = b.optString("slotTime", "").trim();
        if (slotTime.isEmpty()) {
            fail(resp, 400, "请选择就餐/配送时段");
            return;
        }

        // 为本人或已绑定的老人订餐
        long elderlyId = b.optLong("elderlyId", 0);
        Elderly target = null;
        if (elderlyId > 0) {
            target = resolveAllowedElderly(u, elderlyId);
            if (target == null) {
                fail(resp, 403, "只能为本人或已绑定的老人订餐");
                return;
            }
        }
        String eaterName = b.optString("eaterName", "").trim();
        if (target != null && target.name != null && !target.name.isEmpty()) {
            eaterName = target.name;
        }
        if (eaterName.isEmpty()) {
            eaterName = u.realName == null || u.realName.isEmpty() ? u.username : u.realName;
        }
        String contactName = b.optString("contactName", "").trim();
        if (contactName.isEmpty()) {
            contactName = u.realName == null || u.realName.isEmpty() ? u.username : u.realName;
        }
        String contactPhone = b.optString("contactPhone", "").trim();
        if (contactPhone.isEmpty()) {
            contactPhone = u.phone == null ? "" : u.phone;
        }
        String remark = b.optString("remark", "").trim();
        if (remark.length() > 300) {
            remark = remark.substring(0, 300);
        }

        // 以服务端菜单与价格为准，校验库存与上架状态
        List<Map<String, Object>> orderItems = new ArrayList<Map<String, Object>>();
        double total = 0;
        for (int i = 0; i < items.length(); i++) {
            JSONObject it = items.getJSONObject(i);
            long menuId = it.optLong("menuId", 0);
            int qty = it.optInt("quantity", 0);
            if (qty <= 0 || qty > 20) {
                fail(resp, 400, "菜品份数不合法");
                return;
            }
            Map<String, Object> menu = dao.findMenu(menuId);
            if (menu == null) {
                fail(resp, 404, "所选菜品不在今日菜单中");
                return;
            }
            Map<String, Object> dish = dao.findDish(CanteenDao.toLong(menu.get("dish_id")));
            if (dish == null || !"上架".equals(dish.get("status"))) {
                fail(resp, 409, "所选菜品已下架，请刷新菜单");
                return;
            }
            int remain = CanteenDao.toInt(menu.get("remaining_stock"));
            if (remain < qty) {
                fail(resp, 409, "「" + dish.get("name") + "」剩余 " + remain + " 份，库存不足");
                return;
            }
            double price = CanteenDao.toDouble(dish.get("price"));
            double amount = Math.round(price * qty * 100.0) / 100.0;
            total += amount;
            Map<String, Object> row = new LinkedHashMap<String, Object>();
            row.put("menuId", menuId);
            row.put("dishId", dish.get("id"));
            row.put("dishName", dish.get("name"));
            row.put("price", price);
            row.put("quantity", qty);
            row.put("amount", amount);
            orderItems.add(row);
        }
        total = Math.round(total * 100.0) / 100.0;

        Map<String, Object> order = new LinkedHashMap<String, Object>();
        order.put("orderNo", "CO" + new SimpleDateFormat("yyyyMMddHHmmss").format(new Date())
                + String.format("%03d", (int) (Math.random() * 1000)));
        order.put("userId", u.id);
        order.put("elderlyId", target == null ? null : target.id);
        order.put("eaterName", eaterName);
        order.put("orderType", orderType);
        order.put("mealTime", mealType);
        order.put("slotTime", slotTime);
        order.put("deliveryAddress", "DELIVERY".equals(orderType) ? address : null);
        order.put("contactName", contactName);
        order.put("contactPhone", contactPhone);
        order.put("remark", remark.isEmpty() ? null : remark);
        order.put("totalAmount", total);

        long orderId = dao.createOrder(order, orderItems);
        if (orderId <= 0) {
            fail(resp, 409, "菜品库存不足，请刷新菜单后重试");
            return;
        }
        JSONObject data = new JSONObject();
        data.put("id", orderId);
        data.put("orderNo", order.get("orderNo"));
        data.put("totalAmount", total);
        okData(resp, data);
    }

    /** 老人只能给自己订，家属只能为已绑定老人订，其他居民可为自己订。 */
    private Elderly resolveAllowedElderly(WebUtil.UserBrief u, long elderlyId) {
        Elderly e = elderlyDao.findById(elderlyId);
        if (e == null) {
            return null;
        }
        if ("ELDER".equals(u.role)) {
            return (u.phone != null && u.phone.equals(e.getPhone())) ? e : null;
        }
        if ("FAMILY".equals(u.role)) {
            for (FamilyContact c : elderlyDao.contactsByUser(u.id)) {
                if (c.elderlyId != null && c.elderlyId == elderlyId) {
                    return e;
                }
            }
        }
        return null;
    }

    /** 当前账号可代订的老人列表：老人=自己，家属=已绑定老人。 */
    private JSONArray linkedElderly(WebUtil.UserBrief u) {
        JSONArray arr = new JSONArray();
        if ("ELDER".equals(u.role)) {
            Elderly self = elderlyDao.findByPhone(u.phone);
            if (self != null) {
                JSONObject o = new JSONObject();
                o.put("id", self.id);
                o.put("name", self.name);
                o.put("address", self.address == null ? "" : self.address);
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
                    o.put("relation", c.relation == null ? "家人" : c.relation);
                    arr.put(o);
                }
            }
        }
        return arr;
    }

    private JSONObject meInfo(WebUtil.UserBrief u) {
        JSONObject o = new JSONObject();
        o.put("id", u.id);
        o.put("name", u.realName == null || u.realName.isEmpty() ? u.username : u.realName);
        o.put("phone", u.phone == null ? "" : u.phone);
        o.put("role", u.role);
        return o;
    }

    private static JSONArray toArray(List<Map<String, Object>> list) {
        JSONArray arr = new JSONArray();
        for (Map<String, Object> m : list) {
            arr.put(new JSONObject(m));
        }
        return arr;
    }
}
