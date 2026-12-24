package com.etude.server.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.etude.server.common.BusinessException;
import com.etude.server.common.ErrorCodes;
import com.etude.server.service.GatewayService;
import com.etude.server.service.ProviderCatalog;
import com.etude.server.service.ProviderCatalogEntry;
import com.etude.server.service.ProviderCatalogSyncService;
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

  /** 应用启动就绪后同步供应商目录到网关。 */
  @EventListener(ApplicationReadyEvent.class)
  public void onReady() {
    ensureAll();
  }

  /** 遍历目录同步所有供应商（单条失败记警告日志不阻断启动）。 */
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

  /** 确保单个供应商已在网关注册且锁定地址对齐。 */
  @Override
  public void ensure(String provider) {
    sync(catalog.require(provider));
  }

  /** 同步单个供应商到网关（区分内置供应商与自定义供应商）。 */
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

  /** 确保自定义供应商存在且 base_provider_type 与目录一致。 */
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

  /** 为锁定接口地址的供应商写入或校验网关 network_config.base_url。 */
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
