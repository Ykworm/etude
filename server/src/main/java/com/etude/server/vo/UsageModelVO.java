package com.etude.server.vo;

/** 按模型汇总用量。 */
public record UsageModelVO(String modelId, String modelName, long calls, long tokens) {}
