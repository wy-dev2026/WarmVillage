package com.community.entity;

import lombok.Data;

import java.util.Date;

/** 日台账。 */
@Data
public class LedgerDaily {
    public Long id;
    public Date statDate;
    public Integer callCount;
    public Integer answerCount;
    public Integer abnormalCount;
    public Integer maxResponseLevel;
    public Integer handledCount;
    public Integer unclosedCount;
    public String contentSnapshot;
    public Date generatedAt;
}
