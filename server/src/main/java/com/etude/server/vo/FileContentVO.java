package com.etude.server.vo;

/**
 * 读图接口返回。图片内容用 Base64 放在 JSON 里，不再直接输出二进制流。
 *
 * <p>{@code contentBase64} 是标准 Base64（不含 data URL 前缀）；调用方按 {@code mime} 自行还原。
 */
public record FileContentVO(
    String id, String name, String mime, int size, String contentBase64) {}
