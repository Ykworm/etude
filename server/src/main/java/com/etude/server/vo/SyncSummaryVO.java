package com.etude.server.vo;

/** 登录方式上的同步摘要。 */
public record SyncSummaryVO(boolean enabled, String range, String cron, String lastSyncAt) {}
