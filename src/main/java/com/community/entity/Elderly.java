package com.community.entity;

import lombok.Data;

import java.util.Date;

/** 老人档案。 */
@Data
public class Elderly {
    public Long id;
    public String name;
    public String gender;
    public Date birthDate;
    public String phone;
    public String address;
    public Long gridId;
    public String healthTags;
    public String livingStatus;
    public String source;
    public Integer status;
    public Date createdAt;
}
