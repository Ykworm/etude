package com.etude.server.vo;

/** 文档列表项。 */
public record DocumentListItemVO(
    String id,
    String projectId,
    String projectName,
    String title,
    String docType,
    String updatedBy,
    String updatedByName,
    String updatedAt,
    String lockedBy,
    int agentBlocks) {}
