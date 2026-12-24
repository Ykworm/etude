package com.etude.server.observability;

/** 主动探针结果：exported=true 只代表导出器 ForceFlush 未报错，不保证控制台已落库。 */
public record TraceCheckResult(boolean enabled, boolean exported, String traceId, String detail) {}
