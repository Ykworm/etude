package com.etude.server.vo;

/** 可配置供应商。{@code baseUrlLocked} 为真时，接口地址由目录固定，控制台不让改。 */
public record ProviderOptionVO(
    String provider, String name, String baseUrl, boolean baseUrlLocked, String keyHint) {}
