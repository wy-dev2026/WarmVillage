package com.community.entity;

import lombok.Data;

import java.util.Date;

/** 健康指标档案记录（血压 / 血糖）。 */
@Data
public class HealthMetric {
    public Long id;
    public Long elderlyId;
    public String metricType;
    public Integer systolic;
    public Integer diastolic;
    public Integer pulse;
    public Double glucose;
    public Date measureTime;
    /** 0 正常 / 1 偏高 / 2 异常（异常值前端标红） */
    public Integer abnormal;
    public String abnormalDesc;
    public Long recorderId;
    public String recorderName;
    public String recorderRole;
    public String remark;
    public Date createdAt;
}
