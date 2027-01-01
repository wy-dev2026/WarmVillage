package com.community.entity;

import lombok.Data;

import java.util.Date;

/** 服务订单（撮合模式：直付服务商，平台不做资金池）。 */
@Data
public class ServiceOrder {
    public Long id;
    public String orderNo;
    public Long elderlyId;
    public Long userId;
    public String serviceType;
    public Long providerId;
    public String address;
    public Date appointmentTime;
    public Double amount;
    public String status;
    public String payStatus;
    public Double rating;
    public String evaluate;
    public Date createdAt;

    /** 合法状态流转（非法流转将被拒绝） */
    private static final java.util.Set<String> TRANSITIONS = new java.util.HashSet<String>();

    static {
        // 待支付 -> 待接单(支付后)
        TRANSITIONS.add("待支付>待接单");
        TRANSITIONS.add("待接单>已接单");
        TRANSITIONS.add("已接单>服务中");
        TRANSITIONS.add("服务中>待确认");
        TRANSITIONS.add("待确认>已完成");
        TRANSITIONS.add("已完成>待评价");
        TRANSITIONS.add("待评价>已评价");
        TRANSITIONS.add("待支付>已取消");
        TRANSITIONS.add("待接单>已取消");
        TRANSITIONS.add("已接单>已取消");
    }

    public static boolean canTransit(String from, String to) {
        if (from == null || to == null) {
            return false;
        }
        if (from.equals(to)) {
            return true;
        }
        return TRANSITIONS.contains(from + ">" + to);
    }
}
