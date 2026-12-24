package com.etude.server.vo;

/** 项目详情里的文档摘要。 */
public record ProjectDocItemVO(
    String id, String title, String docType, String updatedAt, String lockedBy) {}
