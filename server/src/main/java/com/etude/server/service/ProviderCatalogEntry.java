package com.etude.server.service;

import java.util.List;

/** 网站供应商目录里的一项。{@code baseUrl} 是写入网关的拨号根地址。 */
public record ProviderCatalogEntry(
    String id,
    String name,
    String baseProviderType,
    String baseUrl,
    List<String> keyPrefixes,
    String keyHint) {

  public boolean custom() {
    return baseProviderType != null && !baseProviderType.isBlank();
  }

  public boolean baseUrlLocked() {
    return baseUrl != null && !baseUrl.isBlank();
  }
}
