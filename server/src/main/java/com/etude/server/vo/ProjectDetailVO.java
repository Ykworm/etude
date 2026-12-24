package com.etude.server.vo;

import java.util.List;

/** 项目详情。 */
public record ProjectDetailVO(
    String id,
    String name,
    String description,
    String status,
    String createdAt,
    String myRole,
    String leadId,
    String leadName,
    String deptId,
    String deptName,
    List<ProjectDocItemVO> documents) {}
