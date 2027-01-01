package com.community.dao;

import com.community.util.DbUtil;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 社区食堂：分类、菜品、每日菜单库存、订餐订单。 */
public class CanteenDao extends BaseDao {

    private static final String DISH_SELECT =
            "SELECT d.id, d.category_id, c.name AS category_name, d.name, d.description, d.price, d.unit, "
          + "d.icon, d.image, d.tags, d.status, DATE_FORMAT(d.created_at, '%Y-%m-%d %H:%i:%s') AS created_at "
          + "FROM canteen_dish d LEFT JOIN canteen_category c ON c.id = d.category_id ";

    private static final String MENU_SELECT =
            "SELECT m.id, m.dish_id, DATE_FORMAT(m.menu_date, '%Y-%m-%d') AS menu_date, m.meal_type, "
          + "m.total_stock, m.remaining_stock, m.reserve_enabled, m.reserve_limit, m.reserve_taken, "
          + "DATE_FORMAT(m.reserve_cutoff, '%Y-%m-%d %H:%i:%s') AS reserve_cutoff, m.pickup_start, m.pickup_end, "
          + "d.name, d.description, d.price, d.unit, d.icon, d.image, d.tags, "
          + "d.status AS dish_status, d.category_id, c.name AS category_name, c.sort_no "
          + "FROM canteen_menu m JOIN canteen_dish d ON d.id = m.dish_id "
          + "LEFT JOIN canteen_category c ON c.id = d.category_id ";

    private static final String RESERVATION_SELECT =
            "SELECT r.id, r.reservation_no, r.user_id, r.elderly_id, r.eater_name, r.menu_id, r.dish_id, r.dish_name, "
          + "DATE_FORMAT(r.menu_date, '%Y-%m-%d') AS menu_date, r.meal_type, r.qty, r.unit_price, r.amount, r.status, "
          + "r.verify_code, r.pay_status, r.deposit, "
          + "DATE_FORMAT(r.created_at, '%Y-%m-%d %H:%i:%s') AS created_at, "
          + "DATE_FORMAT(r.cancelled_at, '%Y-%m-%d %H:%i:%s') AS cancelled_at, "
          + "DATE_FORMAT(r.picked_at, '%Y-%m-%d %H:%i:%s') AS picked_at, "
          + "DATE_FORMAT(r.no_show_at, '%Y-%m-%d %H:%i:%s') AS no_show_at, "
          + "m.pickup_start, m.pickup_end, u.username AS account_name, u.real_name AS account_real_name "
          + "FROM canteen_reservation r JOIN canteen_menu m ON m.id = r.menu_id "
          + "LEFT JOIN user u ON u.id = r.user_id ";

    private static final String ORDER_SELECT =
            "SELECT o.id, o.order_no, o.user_id, o.elderly_id, o.eater_name, o.order_type, o.meal_time, "
          + "o.slot_time, o.delivery_address, o.contact_name, o.contact_phone, o.remark, o.total_amount, "
          + "o.pay_status, o.status, o.rating, o.evaluate, "
          + "DATE_FORMAT(o.created_at, '%Y-%m-%d %H:%i:%s') AS created_at, "
          + "DATE_FORMAT(o.updated_at, '%Y-%m-%d %H:%i:%s') AS updated_at "
          + "FROM canteen_order o ";

    // ---------------- 分类 ----------------

    public List<Map<String, Object>> categories() {
        return queryList("SELECT id, name, sort_no FROM canteen_category ORDER BY sort_no, id",
                CanteenDao::row);
    }

    public long addCategory(String name, int sortNo) {
        return insert("INSERT INTO canteen_category(name, sort_no) VALUES(?,?)", name, sortNo);
    }

    public long countDishesByCategory(long categoryId) {
        return count("SELECT COUNT(*) FROM canteen_dish WHERE category_id=?", categoryId);
    }

    public int deleteCategory(long id) {
        return update("DELETE FROM canteen_category WHERE id=?", id);
    }

    // ---------------- 菜品 ----------------

    public List<Map<String, Object>> dishes() {
        return queryList(DISH_SELECT + "ORDER BY d.category_id, d.id", CanteenDao::row);
    }

    public Map<String, Object> findDish(long id) {
        return queryOne(DISH_SELECT + "WHERE d.id=?", CanteenDao::row, id);
    }

    public long insertDish(long categoryId, String name, String description, double price,
                           String unit, String icon, String image, String tags, String status) {
        return insert("INSERT INTO canteen_dish(category_id, name, description, price, unit, icon, image, tags, status) "
                        + "VALUES(?,?,?,?,?,?,?,?,?)",
                categoryId, name, description, price, unit, icon, image, tags, status);
    }

    public int updateDish(long id, long categoryId, String name, String description, double price,
                          String unit, String icon, String image, String tags, String status) {
        return update("UPDATE canteen_dish SET category_id=?, name=?, description=?, price=?, unit=?, "
                        + "icon=?, image=?, tags=?, status=? WHERE id=?",
                categoryId, name, description, price, unit, icon, image, tags, status, id);
    }

    public int updateDishStatus(long id, String status) {
        return update("UPDATE canteen_dish SET status=? WHERE id=?", status, id);
    }

    // ---------------- 每日菜单 ----------------

    /** 居民端：仅展示上架菜品。 */
    public List<Map<String, Object>> publicMenu(String date, String mealType) {
        StringBuilder sql = new StringBuilder(MENU_SELECT);
        sql.append("WHERE m.menu_date=? AND d.status='上架' ");
        List<Object> args = new ArrayList<Object>();
        args.add(date);
        if (mealType != null && !mealType.isEmpty()) {
            sql.append("AND m.meal_type=? ");
            args.add(mealType);
        }
        sql.append("ORDER BY c.sort_no, m.id");
        return queryList(sql.toString(), CanteenDao::row, args.toArray());
    }

    /** 管理端：包含已下架菜品，便于管理菜单。 */
    public List<Map<String, Object>> adminMenu(String date) {
        return queryList(MENU_SELECT + "WHERE m.menu_date=? ORDER BY c.sort_no, m.id",
                CanteenDao::row, date);
    }

    public Map<String, Object> findMenu(long id) {
        return queryOne("SELECT id, dish_id, DATE_FORMAT(menu_date, '%Y-%m-%d') AS menu_date, meal_type, "
                        + "total_stock, remaining_stock, reserve_enabled, reserve_limit, reserve_taken, "
                        + "DATE_FORMAT(reserve_cutoff, '%Y-%m-%d %H:%i:%s') AS reserve_cutoff, pickup_start, pickup_end "
                        + "FROM canteen_menu WHERE id=?",
                CanteenDao::row, id);
    }

    /** 更新菜品预约配置（是否开放、限量份数、截止时间、取餐时段）。 */
    public int updateMenuReserve(long id, boolean enabled, int limit, String cutoff, String pickupStart, String pickupEnd) {
        return update("UPDATE canteen_menu SET reserve_enabled=?, reserve_limit=?, reserve_cutoff=?, "
                        + "pickup_start=?, pickup_end=? WHERE id=?",
                enabled ? 1 : 0, limit, cutoff, pickupStart, pickupEnd, id);
    }

    public int saveMenu(long dishId, String date, String mealType, int stock) {
        return update("INSERT INTO canteen_menu(dish_id, menu_date, meal_type, total_stock, remaining_stock) "
                        + "VALUES(?,?,?,?,?) ON DUPLICATE KEY UPDATE "
                        + "remaining_stock = GREATEST(0, remaining_stock - (total_stock - VALUES(total_stock))), "
                        + "total_stock = VALUES(total_stock)",
                dishId, date, mealType, stock, stock);
    }

    public int updateMenuStock(long id, int totalStock) {
        Map<String, Object> m = findMenu(id);
        if (m == null) {
            return 0;
        }
        int oldTotal = toInt(m.get("total_stock"));
        int oldRemain = toInt(m.get("remaining_stock"));
        int sold = Math.max(0, oldTotal - oldRemain);
        int remaining = Math.max(0, totalStock - sold);
        return update("UPDATE canteen_menu SET total_stock=?, remaining_stock=? WHERE id=?",
                totalStock, remaining, id);
    }

    public int deleteMenu(long id) {
        return update("DELETE FROM canteen_menu WHERE id=?", id);
    }

    // ---------------- 订单 ----------------

    /** 事务创建订单并扣减库存；库存不足返回 -1。 */
    public long createOrder(Map<String, Object> order, List<Map<String, Object>> items) {
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DbUtil.getConnection();
            DbUtil.begin(conn);
            for (Map<String, Object> it : items) {
                ps = conn.prepareStatement("UPDATE canteen_menu SET remaining_stock = remaining_stock - ? "
                        + "WHERE id=? AND remaining_stock >= ?");
                ps.setInt(1, toInt(it.get("quantity")));
                ps.setLong(2, toLong(it.get("menuId")));
                ps.setInt(3, toInt(it.get("quantity")));
                int rows = ps.executeUpdate();
                ps.close();
                ps = null;
                if (rows == 0) {
                    DbUtil.rollback(conn);
                    return -1L;
                }
            }
            ps = conn.prepareStatement("INSERT INTO canteen_order(order_no, user_id, elderly_id, eater_name, "
                    + "order_type, meal_time, slot_time, delivery_address, contact_name, contact_phone, remark, "
                    + "total_amount, pay_status, status) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                    PreparedStatement.RETURN_GENERATED_KEYS);
            ps.setString(1, String.valueOf(order.get("orderNo")));
            ps.setLong(2, toLong(order.get("userId")));
            Object eid = order.get("elderlyId");
            if (eid == null || toLong(eid) <= 0) {
                ps.setNull(3, java.sql.Types.BIGINT);
            } else {
                ps.setLong(3, toLong(eid));
            }
            ps.setString(4, String.valueOf(order.get("eaterName")));
            ps.setString(5, String.valueOf(order.get("orderType")));
            ps.setString(6, String.valueOf(order.get("mealTime")));
            ps.setString(7, String.valueOf(order.get("slotTime")));
            ps.setString(8, (String) order.get("deliveryAddress"));
            ps.setString(9, String.valueOf(order.get("contactName")));
            ps.setString(10, String.valueOf(order.get("contactPhone")));
            ps.setString(11, (String) order.get("remark"));
            ps.setDouble(12, toDouble(order.get("totalAmount")));
            ps.setString(13, "未支付");
            ps.setString(14, "已下单");
            ps.executeUpdate();
            rs = ps.getGeneratedKeys();
            long orderId = 0L;
            if (rs.next()) {
                orderId = rs.getLong(1);
            }
            rs.close();
            rs = null;
            ps.close();
            ps = null;
            for (Map<String, Object> it : items) {
                ps = conn.prepareStatement("INSERT INTO canteen_order_item(order_id, dish_id, dish_name, price, quantity, amount) "
                        + "VALUES(?,?,?,?,?,?)");
                ps.setLong(1, orderId);
                ps.setLong(2, toLong(it.get("dishId")));
                ps.setString(3, String.valueOf(it.get("dishName")));
                ps.setDouble(4, toDouble(it.get("price")));
                ps.setInt(5, toInt(it.get("quantity")));
                ps.setDouble(6, toDouble(it.get("amount")));
                ps.executeUpdate();
                ps.close();
                ps = null;
            }
            DbUtil.commit(conn);
            return orderId;
        } catch (SQLException e) {
            DbUtil.rollback(conn);
            throw new RuntimeException(e);
        } finally {
            DbUtil.close(conn, ps, rs);
        }
    }

    public List<Map<String, Object>> listOrders(Long userId, String status) {
        StringBuilder sql = new StringBuilder(ORDER_SELECT);
        sql.append("WHERE 1=1 ");
        List<Object> args = new ArrayList<Object>();
        if (userId != null && userId > 0) {
            sql.append("AND o.user_id=? ");
            args.add(userId);
        }
        if (status != null && !status.isEmpty()) {
            sql.append("AND o.status=? ");
            args.add(status);
        }
        sql.append("ORDER BY o.id DESC LIMIT 200");
        List<Map<String, Object>> list = queryList(sql.toString(), CanteenDao::row, args.toArray());
        for (Map<String, Object> o : list) {
            o.put("items", itemsOf(toLong(o.get("id"))));
        }
        return list;
    }

    public Map<String, Object> findOrder(long id) {
        Map<String, Object> o = queryOne(ORDER_SELECT + "WHERE o.id=?", CanteenDao::row, id);
        if (o != null) {
            o.put("items", itemsOf(id));
        }
        return o;
    }

    public List<Map<String, Object>> itemsOf(long orderId) {
        return queryList("SELECT id, order_id, dish_id, dish_name, price, quantity, amount "
                + "FROM canteen_order_item WHERE order_id=? ORDER BY id", CanteenDao::row, orderId);
    }

    public int updatePayStatus(long id, String payStatus) {
        return update("UPDATE canteen_order SET pay_status=? WHERE id=?", payStatus, id);
    }

    public int updateOrderStatus(long id, String status) {
        return update("UPDATE canteen_order SET status=? WHERE id=?", status, id);
    }

    public int evaluateOrder(long id, int rating, String evaluate) {
        return update("UPDATE canteen_order SET status='已评价', rating=?, evaluate=? WHERE id=?",
                rating, evaluate, id);
    }

    public Map<String, Object> statusCounts() {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        for (String s : new String[]{"已下单", "备餐中", "配送中", "已送达", "已评价"}) {
            m.put(s, count("SELECT COUNT(*) FROM canteen_order WHERE status=?", s));
        }
        m.put("未支付", count("SELECT COUNT(*) FROM canteen_order WHERE pay_status='未支付'"));
        m.put("总订单", count("SELECT COUNT(*) FROM canteen_order"));
        return m;
    }

    // ---------------- 菜品预约（限量先到先得 / 取餐码核销 / 爽约） ----------------

    /** 事务创建预约：原子抢占预约名额并同步扣减库存；名额或库存不足返回 -1。 */
    public long createReservation(Map<String, Object> r) {
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DbUtil.getConnection();
            DbUtil.begin(conn);
            int qty = toInt(r.get("qty"));
            ps = conn.prepareStatement("UPDATE canteen_menu SET reserve_taken = reserve_taken + ?, "
                    + "remaining_stock = remaining_stock - ? "
                    + "WHERE id=? AND reserve_enabled = 1 AND reserve_taken + ? <= reserve_limit AND remaining_stock >= ?");
            ps.setInt(1, qty);
            ps.setInt(2, qty);
            ps.setLong(3, toLong(r.get("menuId")));
            ps.setInt(4, qty);
            ps.setInt(5, qty);
            int rows = ps.executeUpdate();
            ps.close();
            ps = null;
            if (rows == 0) {
                DbUtil.rollback(conn);
                return -1L;
            }
            ps = conn.prepareStatement("INSERT INTO canteen_reservation(reservation_no, user_id, elderly_id, eater_name, "
                    + "menu_id, dish_id, dish_name, menu_date, meal_type, qty, unit_price, amount, status, verify_code, pay_status) "
                    + "VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)", PreparedStatement.RETURN_GENERATED_KEYS);
            ps.setString(1, String.valueOf(r.get("reservationNo")));
            ps.setLong(2, toLong(r.get("userId")));
            Object eid = r.get("elderlyId");
            if (eid == null || toLong(eid) <= 0) {
                ps.setNull(3, java.sql.Types.BIGINT);
            } else {
                ps.setLong(3, toLong(eid));
            }
            ps.setString(4, String.valueOf(r.get("eaterName")));
            ps.setLong(5, toLong(r.get("menuId")));
            ps.setLong(6, toLong(r.get("dishId")));
            ps.setString(7, String.valueOf(r.get("dishName")));
            ps.setString(8, String.valueOf(r.get("menuDate")));
            ps.setString(9, String.valueOf(r.get("mealType")));
            ps.setInt(10, qty);
            ps.setDouble(11, toDouble(r.get("unitPrice")));
            ps.setDouble(12, toDouble(r.get("amount")));
            ps.setString(13, "已预约");
            ps.setString(14, String.valueOf(r.get("verifyCode")));
            ps.setString(15, "到店支付");
            ps.executeUpdate();
            rs = ps.getGeneratedKeys();
            long id = rs.next() ? rs.getLong(1) : 0L;
            rs.close();
            rs = null;
            ps.close();
            ps = null;
            DbUtil.commit(conn);
            return id;
        } catch (SQLException e) {
            DbUtil.rollback(conn);
            throw new RuntimeException(e);
        } finally {
            DbUtil.close(conn, ps, rs);
        }
    }

    public List<Map<String, Object>> listReservations(Long userId, String date, String status) {
        StringBuilder sql = new StringBuilder(RESERVATION_SELECT);
        sql.append("WHERE 1=1 ");
        List<Object> args = new ArrayList<Object>();
        if (userId != null && userId > 0) {
            sql.append("AND r.user_id=? ");
            args.add(userId);
        }
        if (date != null && !date.isEmpty()) {
            sql.append("AND r.menu_date=? ");
            args.add(date);
        }
        if (status != null && !status.isEmpty()) {
            sql.append("AND r.status=? ");
            args.add(status);
        }
        sql.append("ORDER BY r.id DESC LIMIT 200");
        return queryList(sql.toString(), CanteenDao::row, args.toArray());
    }

    public Map<String, Object> findReservation(long id) {
        return queryOne(RESERVATION_SELECT + "WHERE r.id=?", CanteenDao::row, id);
    }

    public Map<String, Object> findActiveReservationByCode(String code, String date) {
        return queryOne(RESERVATION_SELECT + "WHERE r.verify_code=? AND r.status='已预约' AND r.menu_date=? "
                + "ORDER BY r.id DESC LIMIT 1", CanteenDao::row, code, date);
    }

    public long countActiveByCode(String code, String date) {
        return count("SELECT COUNT(*) FROM canteen_reservation WHERE verify_code=? AND status='已预约' AND menu_date=?",
                code, date);
    }

    /** 用户/管理员取消预约：只允许已预约状态，并退回预约名额与库存。 */
    public boolean cancelReservation(long id) {
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DbUtil.getConnection();
            DbUtil.begin(conn);
            ps = conn.prepareStatement("SELECT menu_id, qty, status FROM canteen_reservation WHERE id=? FOR UPDATE");
            ps.setLong(1, id);
            rs = ps.executeQuery();
            if (!rs.next() || !"已预约".equals(rs.getString("status"))) {
                rs.close();
                ps.close();
                DbUtil.rollback(conn);
                return false;
            }
            long menuId = rs.getLong("menu_id");
            int qty = rs.getInt("qty");
            rs.close();
            ps.close();
            ps = null;
            ps = conn.prepareStatement("UPDATE canteen_reservation SET status='已取消', cancelled_at=NOW() "
                    + "WHERE id=? AND status='已预约'");
            ps.setLong(1, id);
            int rows = ps.executeUpdate();
            ps.close();
            ps = null;
            if (rows == 0) {
                DbUtil.rollback(conn);
                return false;
            }
            ps = conn.prepareStatement("UPDATE canteen_menu SET reserve_taken = GREATEST(0, reserve_taken - ?), "
                    + "remaining_stock = LEAST(total_stock, remaining_stock + ?) WHERE id=?");
            ps.setInt(1, qty);
            ps.setInt(2, qty);
            ps.setLong(3, menuId);
            ps.executeUpdate();
            ps.close();
            ps = null;
            DbUtil.commit(conn);
            return true;
        } catch (SQLException e) {
            DbUtil.rollback(conn);
            throw new RuntimeException(e);
        } finally {
            DbUtil.close(conn, ps, rs);
        }
    }

    /** 管理端核销取餐码：已预约 → 已核销。 */
    public boolean verifyReservation(long id) {
        return update("UPDATE canteen_reservation SET status='已核销', picked_at=NOW() WHERE id=? AND status='已预约'", id) > 0;
    }

    /** 取餐时段结束后仍未核销的预约自动标记为爽约（调度器与查询前都会调用，幂等）。 */
    public int markNoShowExpired() {
        return update("UPDATE canteen_reservation r JOIN canteen_menu m ON m.id = r.menu_id "
                + "SET r.status='已爽约', r.no_show_at=NOW() "
                + "WHERE r.status='已预约' AND m.pickup_end IS NOT NULL AND m.pickup_end <> '' "
                + "AND STR_TO_DATE(CONCAT(DATE_FORMAT(m.menu_date, '%Y-%m-%d'), ' ', m.pickup_end), '%Y-%m-%d %H:%i') < NOW()");
    }

    public Map<String, Object> reservationCounts(String date) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        for (String s : new String[]{"已预约", "已核销", "已取消", "已爽约"}) {
            m.put(s, count("SELECT COUNT(*) FROM canteen_reservation WHERE menu_date=? AND status=?", date, s));
        }
        long active = toLong(m.get("已预约"));
        long picked = toLong(m.get("已核销"));
        long noShow = toLong(m.get("已爽约"));
        long canceled = toLong(m.get("已取消"));
        m.put("有效预约", active + picked + noShow);
        m.put("总预约", active + picked + noShow + canceled);
        m.put("爽约率", (active + picked + noShow) == 0 ? 0 : Math.round(noShow * 1000.0 / (active + picked + noShow)) / 10.0);
        return m;
    }

    // ---------------- 工具 ----------------

    public static Map<String, Object> row(ResultSet rs) throws SQLException {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        ResultSetMetaData md = rs.getMetaData();
        for (int i = 1; i <= md.getColumnCount(); i++) {
            m.put(md.getColumnLabel(i), rs.getObject(i));
        }
        return m;
    }

    public static int toInt(Object v) {
        if (v instanceof Number) {
            return ((Number) v).intValue();
        }
        try {
            return Integer.parseInt(String.valueOf(v));
        } catch (Exception e) {
            return 0;
        }
    }

    public static long toLong(Object v) {
        if (v instanceof Number) {
            return ((Number) v).longValue();
        }
        try {
            return Long.parseLong(String.valueOf(v));
        } catch (Exception e) {
            return 0L;
        }
    }

    public static double toDouble(Object v) {
        if (v instanceof Number) {
            return ((Number) v).doubleValue();
        }
        try {
            return Double.parseDouble(String.valueOf(v));
        } catch (Exception e) {
            return 0.0;
        }
    }
}
