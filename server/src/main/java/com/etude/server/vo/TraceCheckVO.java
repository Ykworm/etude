package com.etude.server.vo;

/** 主动探针结果：exported=true 只说明导出器 ForceFlush 未报错，落库仍需控制台抽验。 */
public record TraceCheckVO(boolean enabled, boolean exported, String traceId, String detail) {}
