package com.community.entity;

import lombok.Data;

import java.util.Date;

/** 周台账。 */
@Data
public class LedgerWeekly {
    public Long id;
    public Date weekStart;
    public Date weekEnd;
    public Integer callCount;
    public Integer answerCount;
    public Integer abnormalCount;
    public Integer maxResponseLevel;
    public Integer handledCount;
    public Integer unclosedCount;
    public Date generatedAt;
}
