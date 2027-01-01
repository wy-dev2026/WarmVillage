package com.community.entity;

import lombok.Data;

import java.util.Date;

/** 急救工单（路径 B）：发起 → 转播 → 核实 → 决策 → 回流。 */
@Data
public class EmergencyTicket {
    public Long id;
    public Long elderlyId;
    public Long callRecordId;
    public String triggerDesc;
    public Date notifyFamilyTime;
    public Date notifyGridTime;
    /** 已送医 / 无需送医，二选一。 */
    public String decision;
    public String decisionBy;
    public Date decisionTime;
    public String decisionMethod;
    public String status;          // 未闭环 / 已闭环 / 已撤销
    public Date closedAt;
    public Date createdAt;

    /** 核实时限：转播时启动计时，超时自动升级。 */
    public Date deadline;
    public Integer escalateLevel;
    public String escalateNote;

    /** ③ 核实：统一由社区管理员回填核实结果（写入 gridVerify 字段，兼容历史列），不依赖家属。 */
    public String familyVerify;
    public Date familyVerifyTime;
    public String gridVerify;
    public Date gridVerifyTime;

    /** ⑤ 回流：误报撤销三层收口——现场申请（家属/网格员）+ 管理员复核 + 全程留痕不删记录。 */
    public Integer revoked;
    public String revokeReason;
    public String revokeBy;
    public Date revokeTime;
    /** 第一层：家属或网格员现场核实后提交撤销申请（申请期间工单仍为未闭环，待管理员复核）。 */
    public String revokeRequestBy;
    public String revokeRequestReason;
    public Date revokeRequestTime;
}
