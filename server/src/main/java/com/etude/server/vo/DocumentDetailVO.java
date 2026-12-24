package com.etude.server.vo;

/** 文档详情。 */
public record DocumentDetailVO(
    String id,
    String projectId,
    String projectName,
    String title,
    String docType,
    String updatedBy,
    String updatedByName,
    String updatedAt,
    int agentBlocks,
    LockVO lock,
    int editableCount,
    int readonlyCount,
    String myRole,
    boolean canWrite) {}
