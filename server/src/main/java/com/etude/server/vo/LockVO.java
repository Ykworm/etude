package com.etude.server.vo;

/** 文档写锁。 */
public record LockVO(
    String holderType, String holderId, String holderName, String taskId, String lockedAt) {}
