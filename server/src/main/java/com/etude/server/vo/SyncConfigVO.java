package com.etude.server.vo;

/** 组织架构同步配置项。 */
public record SyncConfigVO(
    String methodId,
    String name,
    boolean enabled,
    String range,
    String cron,
    String lastSyncAt,
    int version) {}
