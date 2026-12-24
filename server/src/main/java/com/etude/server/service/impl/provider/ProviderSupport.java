package com.etude.server.service.impl.provider;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.etude.server.common.BizConstants;
import com.etude.server.common.BusinessException;
import com.etude.server.common.EndpointValidator;
import com.etude.server.common.ErrorCodes;
import com.etude.server.common.Params;
import com.etude.server.entity.TenantProviderKeyDO;
import com.etude.server.mapper.TenantProviderKeyMapper;
import com.etude.server.service.GatewayService;
import com.etude.server.service.ProviderCatalog;
import com.etude.server.service.ProviderCatalogEntry;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** 供应商密钥与模型共用的查询与校验支撑组件。 */
@Component
public class ProviderSupport {

  public static final String KEY_COLUMNS =
      "id, tenant_id, provider, gateway_key_id, name, enabled, status, version, created_by, created_at, updated_at";

  private final TenantProviderKeyMapper keyMapper;
  private final GatewayService gatewayService;
  private final ProviderCatalog catalog;

  public ProviderSupport(
      TenantProviderKeyMapper keyMapper, GatewayService gatewayService, ProviderCatalog catalog) {
    this.keyMapper = keyMapper;
    this.gatewayService = gatewayService;
    this.catalog = catalog;
  }

  /** 校验归属记录存在且属于当前租户。 */
  public TenantProviderKeyDO requireOwnedKey(String tenantId, String keyId) {
    TenantProviderKeyDO row =
        keyMapper.selectOne(
            new QueryWrapper<TenantProviderKeyDO>().select(KEY_COLUMNS).eq("id", keyId));
    if (row == null) {
      throw new BusinessException(ErrorCodes.NOT_FOUND, 404, "密钥不存在");
    }
    if (!tenantId.equals(row.getTenantId())) {
      throw new BusinessException(ErrorCodes.TENANT_MISMATCH, 404, "密钥不属于本企业");
    }
    return row;
  }

  /** 批量加载本地密钥在网关侧对应的详情。 */
  public Map<String, Map<String, GatewayService.GatewayProviderKey>> loadGatewayKeys(
      List<TenantProviderKeyDO> rows) {
    Map<String, Map<String, GatewayService.GatewayProviderKey>> byProvider = new HashMap<>();
    for (TenantProviderKeyDO row : rows) {
      if (byProvider.containsKey(row.getProvider())) {
        continue;
      }
      Map<String, GatewayService.GatewayProviderKey> map = new HashMap<>();
      for (GatewayService.GatewayProviderKey key : gatewayService.listProviderKeys(row.getProvider())) {
        map.put(key.id(), key);
      }
      byProvider.put(row.getProvider(), map);
    }
    return byProvider;
  }

  /** 解析并校验供应商允许的 baseUrl。 */
  public String resolveCatalogBaseUrl(String provider, String requested) {
    ProviderCatalogEntry entry = catalog.find(provider);
    String baseUrl = requested == null ? "" : requested.trim();
    if (entry == null) {
      return baseUrl;
    }
    if (entry.baseUrlLocked()) {
      if (!baseUrl.isEmpty()
          && !baseUrl.equals(entry.baseUrl())
          && !stripV1(baseUrl).equals(entry.baseUrl())) {
        throw new BusinessException(
            ErrorCodes.VALIDATION_FAILED,
            422,
            "该供应商的接口地址由目录固定，不能改",
            Map.of("field", "baseUrl"));
      }
      return entry.baseUrl();
    }
    // 内置共享供应商不允许租户覆盖全局 base_url，防止跨租户流量劫持
    if (!baseUrl.isEmpty() && (entry.baseProviderType() == null || entry.baseProviderType().isBlank())) {
      throw new BusinessException(
          ErrorCodes.VALIDATION_FAILED,
          422,
          "内置供应商不允许自定义接口地址",
          Map.of("field", "baseUrl"));
    }
    if (!baseUrl.isEmpty()) {
      EndpointValidator.requirePublicHttpsUrl(baseUrl);
    }
    return baseUrl;
  }

  /** 校验 API Key 长度与前缀格式。 */
  public void validateKeyValue(ProviderCatalogEntry entry, String value) {
    if (value.length() < BizConstants.PROVIDER_KEY_VALUE_MIN_LENGTH
        || value.length() > BizConstants.PROVIDER_KEY_VALUE_MAX_LENGTH) {
      throw Params.badRequest("value", "API Key 长度需要 8～512 个字符");
    }
    if (entry == null || entry.keyPrefixes() == null || entry.keyPrefixes().isEmpty()) {
      return;
    }
    for (String prefix : entry.keyPrefixes()) {
      if (value.startsWith(prefix)) {
        return;
      }
    }
    String hint =
        entry.keyHint() == null || entry.keyHint().isBlank()
            ? "API Key 格式不符合该供应商"
            : entry.keyHint();
    throw Params.badRequest("value", hint);
  }

  private static String stripV1(String baseUrl) {
    String url = baseUrl;
    while (url.endsWith("/")) {
      url = url.substring(0, url.length() - 1);
    }
    if (url.endsWith("/v1")) {
      return url.substring(0, url.length() - 3);
    }
    return url;
  }
}
