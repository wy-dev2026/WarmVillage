package com.community.dao;

import com.community.entity.ServiceOrder;
import com.community.entity.ServiceProvider;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

/** 生活服务 DAO：服务商（撮合）+ 服务订单。 */
public class ProviderDao extends BaseDao {

    public static final String P_COLS = "id,user_id,company_name,qualification,service_scope,service_area,contact_name,"
            + "contact_phone,agreement_status,rating,status,created_at";

    public static final String O_COLS = "id,order_no,elderly_id,user_id,service_type,provider_id,address,"
            + "appointment_time,amount,status,pay_status,rating,evaluate,created_at";

    public static ServiceProvider mapProvider(ResultSet rs) throws SQLException {
        ServiceProvider p = new ServiceProvider();
        p.id = getLong(rs, "id");
        p.userId = getLong(rs, "user_id");
        p.companyName = rs.getString("company_name");
        p.qualification = rs.getString("qualification");
        p.serviceScope = rs.getString("service_scope");
        p.serviceArea = rs.getString("service_area");
        p.contactName = rs.getString("contact_name");
        p.contactPhone = rs.getString("contact_phone");
        p.agreementStatus = rs.getString("agreement_status");
        p.rating = getDouble(rs, "rating");
        p.status = rs.getString("status");
        p.createdAt = rs.getTimestamp("created_at");
        return p;
    }

    public static ServiceOrder mapOrder(ResultSet rs) throws SQLException {
        ServiceOrder o = new ServiceOrder();
        o.id = getLong(rs, "id");
        o.orderNo = rs.getString("order_no");
        o.elderlyId = getLong(rs, "elderly_id");
        o.userId = getLong(rs, "user_id");
        o.serviceType = rs.getString("service_type");
        o.providerId = getLong(rs, "provider_id");
        o.address = rs.getString("address");
        o.appointmentTime = rs.getTimestamp("appointment_time");
        o.amount = getDouble(rs, "amount");
        o.status = rs.getString("status");
        o.payStatus = rs.getString("pay_status");
        o.rating = getDouble(rs, "rating");
        o.evaluate = rs.getString("evaluate");
        o.createdAt = rs.getTimestamp("created_at");
        return o;
    }

    // -------------------- 服务商 --------------------

    public List<ServiceProvider> listProviders(String keyword, String status) {
        StringBuilder sql = new StringBuilder("SELECT " + P_COLS + " FROM service_provider WHERE 1=1");
        java.util.List<Object> args = new java.util.ArrayList<Object>();
        if (keyword != null && keyword.trim().length() > 0) {
            sql.append(" AND (company_name LIKE ? OR service_scope LIKE ?)");
            String k = "%" + keyword.trim() + "%";
            args.add(k); args.add(k);
        }
        if (status != null && status.trim().length() > 0) {
            sql.append(" AND status=?"); args.add(status.trim());
        }
        sql.append(" ORDER BY id DESC");
        return queryList(sql.toString(), ProviderDao::mapProvider, args.toArray());
    }

    public ServiceProvider findProvider(Long id) {
        return queryOne("SELECT " + P_COLS + " FROM service_provider WHERE id=?", ProviderDao::mapProvider, id);
    }

    public long addProvider(ServiceProvider p) {
        return insert("INSERT INTO service_provider(user_id,company_name,qualification,service_scope,service_area,contact_name,"
                        + "contact_phone,agreement_status,rating,status) VALUES(?,?,?,?,?,?,?,?,?,?)",
                p.userId, p.companyName, p.qualification, p.serviceScope, p.serviceArea, p.contactName, p.contactPhone,
                p.agreementStatus == null ? "未签署" : p.agreementStatus,
                p.rating == null ? 5.0 : p.rating,
                p.status == null ? "待审核" : p.status);
    }

    /** 按登录账号查服务商。 */
    public ServiceProvider findByUserId(Long userId) {
        if (userId == null) {
            return null;
        }
        return queryOne("SELECT " + P_COLS + " FROM service_provider WHERE user_id=? LIMIT 1",
                ProviderDao::mapProvider, userId);
    }

    public int updateProvider(ServiceProvider p) {
        return update("UPDATE service_provider SET company_name=?,qualification=?,service_scope=?,service_area=?,"
                        + "contact_name=?,contact_phone=?,agreement_status=?,rating=?,status=? WHERE id=?",
                p.companyName, p.qualification, p.serviceScope, p.serviceArea, p.contactName, p.contactPhone,
                p.agreementStatus, p.rating, p.status, p.id);
    }

    /** 准入/停用：必须已签署服务协议。 */
    public int changeProviderStatus(Long id, String status) {
        return update("UPDATE service_provider SET status=? WHERE id=?", status, id);
    }

    /** 签署服务协议。 */
    public int updateAgreement(Long id, String agreementStatus) {
        return update("UPDATE service_provider SET agreement_status=? WHERE id=?", agreementStatus, id);
    }

    // -------------------- 订单 --------------------

    public ServiceOrder findOrder(Long id) {
        return queryOne("SELECT " + O_COLS + " FROM service_order WHERE id=?", ProviderDao::mapOrder, id);
    }

    public ServiceOrder findByOrderNo(String orderNo) {
        return queryOne("SELECT " + O_COLS + " FROM service_order WHERE order_no=?", ProviderDao::mapOrder, orderNo);
    }

    public List<ServiceOrder> listOrders(Long elderlyId, Long providerId, String status, String keyword) {
        StringBuilder sql = new StringBuilder("SELECT " + O_COLS + " FROM service_order WHERE 1=1");
        java.util.List<Object> args = new java.util.ArrayList<Object>();
        if (elderlyId != null) { sql.append(" AND elderly_id=?"); args.add(elderlyId); }
        if (providerId != null) { sql.append(" AND provider_id=?"); args.add(providerId); }
        if (status != null && status.trim().length() > 0) { sql.append(" AND status=?"); args.add(status.trim()); }
        if (keyword != null && keyword.trim().length() > 0) {
            sql.append(" AND order_no LIKE ?");
            args.add("%" + keyword.trim() + "%");
        }
        sql.append(" ORDER BY id DESC");
        return queryList(sql.toString(), ProviderDao::mapOrder, args.toArray());
    }

    public long addOrder(ServiceOrder o) {
        return insert("INSERT INTO service_order(order_no,elderly_id,user_id,service_type,provider_id,address,"
                        + "appointment_time,amount,status,pay_status) VALUES(?,?,?,?,?,?,?,?,?,?)",
                o.orderNo, o.elderlyId, o.userId, o.serviceType, o.providerId, o.address,
                o.appointmentTime, o.amount, o.status == null ? "待支付" : o.status,
                o.payStatus == null ? "未支付" : o.payStatus);
    }

    /** 状态流转：非法流转返回 0。 */
    public int transit(Long id, String from, String to) {
        if (!ServiceOrder.canTransit(from, to)) {
            return 0;
        }
        return update("UPDATE service_order SET status=? WHERE id=? AND status=?", to, id, from);
    }

    /** 直付服务商：平台仅记录支付状态，不做资金池。 */
    public int markPaid(Long id, String payStatus) {
        return update("UPDATE service_order SET pay_status=?,status='待接单' WHERE id=? AND status='待支付'",
                payStatus, id);
    }

    public int evaluate(Long id, Double rating, String evaluate) {
        return update("UPDATE service_order SET rating=?,evaluate=?,status='已评价' WHERE id=? AND status IN ('已完成','待评价')",
                rating, evaluate, id);
    }

    public long countByStatus(String status) {
        return count("SELECT COUNT(1) FROM service_order WHERE status=?", status);
    }
}
