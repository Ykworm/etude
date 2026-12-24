package com.tako.server.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.tako.server.common.BusinessException;
import com.tako.server.common.ErrorCodes;
import com.tako.server.service.GatewayService;
import com.tako.server.service.ProviderCatalog;
import com.tako.server.service.ProviderCatalogEntry;
import com.tako.server.service.ProviderCatalogSyncService;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

/** 启动和添加密钥时，把目录里的供应商同步到网关。 */
@Service
public class ProviderCatalogSyncServiceImpl implements ProviderCatalogSyncService {

  private static final Logger log = LoggerFactory.getLogger(ProviderCatalogSyncServiceImpl.class);

  private final ProviderCatalog catalog;
  private final GatewayService gatewayService;

  public ProviderCatalogSyncServiceImpl(ProviderCatalog catalog, GatewayService gatewayService) {
    this.catalog = catalog;
    this.gatewayService = gatewayService;
  }

  @EventListener(ApplicationReadyEvent.class)
  public void onReady() {
    ensureAll();
  }

  @Override
  public void ensureAll() {
    for (ProviderCatalogEntry entry : catalog.all()) {
      try {
        sync(entry);
      } catch (RuntimeException e) {
        log.warn("provider catalog sync failed: {} ({})", entry.id(), e.getMessage());
      }
    }
  }

  @Override
  public void ensure(String provider) {
    sync(catalog.require(provider));
  }

  private void sync(ProviderCatalogEntry entry) {
    if (entry.custom()) {
      ensureCustom(entry);
    } else if (!gatewayService.providerExists(entry.id())) {
      gatewayService.ensureProvider(entry.id());
    }
    if (entry.baseUrlLocked()) {
      applyCatalogBaseUrl(entry);
    }
  }

  private void ensureCustom(ProviderCatalogEntry entry) {
    JsonNode current = gatewayService.getProvider(entry.id());
    if (current == null) {
      gatewayService.createCustomProvider(entry.id(), entry.baseProviderType());
      current = gatewayService.getProvider(entry.id());
    }
    if (current == null) {
      throw new BusinessException(ErrorCodes.GATEWAY_FAILED, 502, "模型网关调用失败");
    }
    String actualType = current.path("custom_provider_config").path("base_provider_type").asText("");
    if (!entry.baseProviderType().equals(actualType)) {
      throw new BusinessException(
          ErrorCodes.VALIDATION_FAILED,
          422,
          "网关上的供应商类型与目录不一致",
          Map.of("field", "provider", "provider", entry.id()));
    }
  }

  private void applyCatalogBaseUrl(ProviderCatalogEntry entry) {
    String current = currentBaseUrl(entry.id());
    if (current.isEmpty()) {
      gatewayService.updateProviderBaseUrl(entry.id(), entry.baseUrl());
      return;
    }
    if (!sameBaseUrl(current, entry.baseUrl())) {
      throw new BusinessException(
          ErrorCodes.VALIDATION_FAILED,
          422,
          "接口地址与该供应商当前配置冲突",
          Map.of("field", "baseUrl", "provider", entry.id()));
    }
  }

  private String currentBaseUrl(String provider) {
    JsonNode node = gatewayService.getProvider(provider);
    if (node == null) {
      return "";
    }
    return trimSlash(node.path("network_config").path("base_url").asText(""));
  }

  private static boolean sameBaseUrl(String left, String right) {
    return trimSlash(left).equals(trimSlash(right));
  }

  private static String trimSlash(String value) {
    if (value == null) {
      return "";
    }
    String url = value.trim();
    while (url.endsWith("/")) {
      url = url.substring(0, url.length() - 1);
    }
    return url;
  }
}
