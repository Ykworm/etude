package com.etude.server.vo;

import com.fasterxml.jackson.annotation.JsonInclude;

/** 部门资源。 */
public record DepartmentVO(
    String id,
    String name,
    String leadMemberId,
    String leadName,
    String leadRole,
    long memberCount,
    String createdAt,
    @JsonInclude(JsonInclude.Include.NON_NULL) Integer version) {}
