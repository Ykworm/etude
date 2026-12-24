package com.etude.server.vo;

/** 登录方式列表项。 */
public record LoginMethodVO(
    String id,
    String name,
    String description,
    boolean enabled,
    SyncSummaryVO sync,
    int version) {}
