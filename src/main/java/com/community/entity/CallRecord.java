package com.community.entity;

import lombok.Data;

import java.util.Date;

/** 外呼记录。 */
@Data
public class CallRecord {
    public Long id;
    public Long elderlyId;
    public String callNo;
    public Date startTime;
    public Date endTime;
    public Integer attempt;
    public String answerType;
    public String asrText;
    public String dtmfKey;
    public String judgedStatus;
    public Integer responseLevel;
    public String recordingUrl;
    public Date createdAt;
}
