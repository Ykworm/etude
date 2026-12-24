package com.etude.server.vo;

/** 同步记录项。 */
public record SyncLogVO(
    String id,
    String source,
    String time,
    String result,
    int added,
    int updated,
    int disabled,
    String message) {}
