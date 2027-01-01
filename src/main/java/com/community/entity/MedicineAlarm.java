package com.community.entity;

import lombok.Data;

import java.util.Date;

/** 吃药定点闹钟。 */
@Data
public class MedicineAlarm {
    public Long id;
    public Long elderlyId;
    /** HH:mm */
    public String alarmTime;
    public String medicineName;
    public Integer enabled;
    public Date lastFiredDate;
    public Date confirmedAt;
    public Date createdAt;
}
