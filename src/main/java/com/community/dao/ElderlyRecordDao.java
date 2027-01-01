package com.community.dao;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 老人档案跨模块服务记录：食堂助餐订单、邻里互助求助单、养老院预约与评价，
 * 全部通过 elderly_id 挂在同一份老人档案下（一人一档，打通三块业务）。
 */
public class ElderlyRecordDao extends BaseDao {

    public List<Map<String, Object>> canteenOrders(long elderlyId) {
        return queryList("SELECT o.id, o.order_no, o.eater_name, o.order_type, o.meal_time, o.slot_time, "
                + "o.total_amount, o.pay_status, o.status, o.rating, o.evaluate, "
                + "DATE_FORMAT(o.created_at, '%Y-%m-%d %H:%i:%s') AS created_at, "
                + "(SELECT GROUP_CONCAT(CONCAT(i.dish_name, '×', i.quantity) SEPARATOR '、') "
                + " FROM canteen_order_item i WHERE i.order_id = o.id) AS items_text "
                + "FROM canteen_order o WHERE o.elderly_id=? ORDER BY o.id DESC LIMIT 20", NursingDao::row, elderlyId);
    }

    public List<Map<String, Object>> neighborRequests(long elderlyId) {
        return queryList("SELECT id, request_no, category, title, status, expert_name, dispatch_type, rating, "
                + "evaluate, proxy_type, requester_name, "
                + "DATE_FORMAT(created_at, '%Y-%m-%d %H:%i:%s') AS created_at "
                + "FROM neighbor_request WHERE elderly_id=? ORDER BY id DESC LIMIT 20", NursingDao::row, elderlyId);
    }

    public List<Map<String, Object>> nursingVisits(long elderlyId) {
        return queryList("SELECT v.id, v.home_id, h.name AS home_name, v.service_id, v.service_name, v.serve_mode, "
                + "DATE_FORMAT(v.visit_date, '%Y-%m-%d') AS service_date, "
                + "DATE_FORMAT(v.end_date, '%Y-%m-%d') AS end_date, v.time_slot, v.status, "
                + "v.review_note, v.service_record, v.service_summary, v.completed_by, "
                + "v.rating, v.evaluate, v.contact_name, "
                + "DATE_FORMAT(v.confirmed_at, '%Y-%m-%d %H:%i:%s') AS confirmed_at, "
                + "DATE_FORMAT(v.visited_at, '%Y-%m-%d %H:%i:%s') AS visited_at, "
                + "DATE_FORMAT(v.completed_at, '%Y-%m-%d %H:%i:%s') AS completed_at, "
                + "DATE_FORMAT(v.evaluated_at, '%Y-%m-%d %H:%i:%s') AS evaluated_at, "
                + "DATE_FORMAT(v.created_at, '%Y-%m-%d %H:%i:%s') AS created_at "
                + "FROM nursing_home_visit v LEFT JOIN nursing_home h ON h.id = v.home_id "
                + "WHERE v.elderly_id=? ORDER BY v.id DESC LIMIT 30", NursingDao::row, elderlyId);
    }

    public Map<String, Object> summary(long elderlyId) {
        Map<String, Object> s = new LinkedHashMap<String, Object>();
        s.put("canteenTotal", count("SELECT COUNT(*) FROM canteen_order WHERE elderly_id=?", elderlyId));
        s.put("canteenEvaluated", count("SELECT COUNT(*) FROM canteen_order WHERE elderly_id=? AND rating IS NOT NULL", elderlyId));
        s.put("neighborTotal", count("SELECT COUNT(*) FROM neighbor_request WHERE elderly_id=?", elderlyId));
        s.put("neighborDone", count("SELECT COUNT(*) FROM neighbor_request WHERE elderly_id=? AND status='已完成'", elderlyId));
        s.put("nursingTotal", count("SELECT COUNT(*) FROM nursing_home_visit WHERE elderly_id=?", elderlyId));
        s.put("nursingEvaluated", count("SELECT COUNT(*) FROM nursing_home_visit WHERE elderly_id=? AND status='已评价'", elderlyId));
        return s;
    }
}
