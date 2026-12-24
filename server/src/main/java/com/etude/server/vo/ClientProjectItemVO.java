package com.etude.server.vo;

/** 客户端线上项目列表项。 */
public record ClientProjectItemVO(
    String id,
    String name,
    String source,
    String projectRole,
    String deptId,
    String deptName,
    String status,
    String description,
    long docCount) {}
