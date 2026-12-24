package com.etude.server.vo;

/** 我的项目列表项。 */
public record ProjectItemVO(
    String id,
    String name,
    String description,
    String myRole,
    String leadId,
    String leadName,
    String deptId,
    String deptName,
    long docCount,
    String status,
    String createdAt) {}
