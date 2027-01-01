package com.community.entity;

import lombok.Data;

import java.util.Date;

/** 家属联系人。 */
@Data
public class FamilyContact {
    public Long id;
    public Long elderlyId;
    public Long userId;
    public String name;
    public String relation;
    public String phone;
    public Integer priority;
    public Integer isPrimary;
    public Date createdAt;
}
