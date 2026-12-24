package com.etude.server.service.impl.provider;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.etude.server.common.BizConstants;
import com.etude.server.common.BusinessException;
import com.etude.server.common.EndpointValidator;
import com.etude.server.common.ErrorCodes;
import com.etude.server.common.Params;
import com.etude.server.dto.ProviderKeyDiscoverRequest;
import com.etude.server.entity.TenantProviderKeyDO;
import com.etude.server.mapper.TenantProviderKeyMapper;
import com.etude.server.service.GatewayService;
import com.etude.server.service.ProviderCatalog;
import com.etude.server.service.ProviderCatalogSyncService;
import com.etude.server.service.TenantGuardService;
import com.etude.server.vo.ModelListVO;
import com.etude.server.vo.ModelVO;
import com.etude.server.vo.ModelVisibleVO;
import com.etude.server.vo.PageVO;
import com.etude.server.vo.ProviderModelDiscoverVO;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** 供应商模型探测与企业可用模型目录查询处理器。 */
@Component
public class ProviderModelHandler {

  private static final Logger log = LoggerFactory.getLogger(ProviderModelHandler.class);

  private final TenantGuardService guard;
  private final TenantProviderKeyMapper keyMapper;
  private final GatewayService gatewayService;
  private final ProviderCatalog catalog;
  private final ProviderCatalogSyncService catalogSyncService;
  private final ProviderSupport support;

  public ProviderModelHandler(
      TenantGuardService guard,
      TenantProviderKeyMapper keyMapper,
      GatewayService gatewayService,
      ProviderCatalog catalog,
      ProviderCatalogSyncService catalogSyncService,
      ProviderSupport support) {
    this.guard = guard;
    this.keyMapper = keyMapper;
    this.gatewayService = gatewayService;
    this.catalog = catalog;
    this.catalogSyncService = catalogSyncService;
    this.support = support;
  }

  /** 使用传入明文（临时 Key 用完即删）或已保存 Key 向网关探测可用模型列表。 */
  public ProviderModelDiscoverVO discoverModels(
      String tenantId, ProviderKeyDiscoverRequest request) {
    guard.requireConsoleAdmin(tenantId);
    guard.requireTenantActive(guard.requireTenant(tenantId));
    String provider = request.getProvider().trim();
    if (!catalog.contains(provider)) {
      throw Params.badRequest("provider", "供应商不在可配置目录中");
    }
    String value = request.getValue() == null ? "" : request.getValue().trim();
    String keyId = request.getKeyId() == null ? "" : request.getKeyId().trim();
    catalogSyncService.ensure(provider);
    String baseUrl = support.resolveCatalogBaseUrl(provider, request.getBaseUrl());
    if (!baseUrl.isEmpty()) {
      EndpointValidator.requirePublicHttpsUrl(baseUrl);
    }
    if (!value.isEmpty()) {
      support.validateKeyValue(catalog.require(provider), value);
      return discoverWithTemporaryKey(tenantId, provider, value);
    }
    if (keyId.isEmpty()) {
      throw Params.badRequest("value", "请先填写 API Key");
    }
    TenantProviderKeyDO row = support.requireOwnedKey(tenantId, keyId);
    if (!provider.equals(row.getProvider())) {
      throw Params.badRequest("provider", "供应商与这把密钥不一致");
    }
    return new ProviderModelDiscoverVO(readModels(provider, row.getGatewayKeyId()));
  }

  /** 分页列出本企业启用密钥所覆盖的可用模型及参考单价。 */
  public ModelListVO listModels(String tenantId, String q, Integer page, Integer pageSize) {
    guard.requireConsoleAdmin(tenantId);
    int pageNo = Params.pageOf(page);
    int size = Params.pageSizeOf(pageSize, BizConstants.MODEL_PAGE_SIZE);
    Set<String> covered = coveredModels(tenantId);
    Map<String, GatewayService.GatewayModelDetail> details = new HashMap<>();
    for (GatewayService.GatewayModelDetail detail : gatewayService.listModelDetails()) {
      details.put(detail.provider() + "/" + detail.name(), detail);
    }
    String keyword = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
    List<ModelVO> all = new ArrayList<>();
    for (GatewayService.GatewayModel model : gatewayService.listModels()) {
      String id = model.provider() + "/" + model.name();
      if (!covered.contains(id) && !covered.contains(model.provider() + "/*")) {
        continue;
      }
      if (!keyword.isEmpty() && !model.name().toLowerCase(Locale.ROOT).contains(keyword)) {
        continue;
      }
      all.add(toModelVO(model, details.get(id)));
    }
    all.sort((a, b) -> a.name().compareToIgnoreCase(b.name()));
    int from = Math.min((pageNo - 1) * size, all.size());
    int to = Math.min(from + size, all.size());
    return new ModelListVO(all.subList(from, to), new PageVO(pageNo, size, all.size()));
  }

  /** 列出本企业启用密钥覆盖的全部模型，不做角色校验。 */
  public List<ModelVO> listCoveredModels(String tenantId) {
    Set<String> covered = coveredModels(tenantId);
    Map<String, GatewayService.GatewayModelDetail> details = new HashMap<>();
    for (GatewayService.GatewayModelDetail detail : gatewayService.listModelDetails()) {
      details.put(detail.provider() + "/" + detail.name(), detail);
    }
    List<ModelVO> all = new ArrayList<>();
    for (GatewayService.GatewayModel model : gatewayService.listModels()) {
      String id = model.provider() + "/" + model.name();
      if (!covered.contains(id) && !covered.contains(model.provider() + "/*")) {
        continue;
      }
      all.add(toModelVO(model, details.get(id)));
    }
    all.sort((a, b) -> a.name().compareToIgnoreCase(b.name()));
    return all;
  }

  private ProviderModelDiscoverVO discoverWithTemporaryKey(
      String tenantId, String provider, String value) {
    String gatewayName =
        "etude-discover-" + tenantId + "-" + UUID.randomUUID().toString().substring(0, 8);
    GatewayService.GatewayProviderKey created =
        gatewayService.createProviderKey(
            provider,
            gatewayName,
            value,
            List.of(BizConstants.PROVIDER_KEY_ALL_MODELS),
            true,
            "discover:" + tenantId);
    try {
      return new ProviderModelDiscoverVO(readModels(provider, created.id()));
    } finally {
      try {
        gatewayService.deleteProviderKey(provider, created.id());
      } catch (RuntimeException e) {
        log.warn("temporary model discovery key delete failed: {}", created.id());
      }
    }
  }

  private List<String> readModels(String provider, String gatewayKeyId) {
    gatewayService.refreshProviderKeyModels(provider, gatewayKeyId);
    GatewayService.GatewayProviderKey current = gatewayService.getProviderKey(provider, gatewayKeyId);
    if (current == null) {
      throw new BusinessException(ErrorCodes.GATEWAY_FAILED, 502, "模型网关调用失败");
    }
    String status = current.status() == null ? "" : current.status().toLowerCase(Locale.ROOT);
    if (status.contains("fail")) {
      throw new BusinessException(
          ErrorCodes.VALIDATION_FAILED, 422, "没能用这把 Key 读到可用模型", Map.of("field", "value"));
    }
    LinkedHashSet<String> names = new LinkedHashSet<>();
    for (GatewayService.GatewayModel model : gatewayService.listModelsForKey(provider, gatewayKeyId)) {
      names.add(model.name());
    }
    if (names.isEmpty()) {
      throw new BusinessException(
          ErrorCodes.VALIDATION_FAILED, 422, "没能用这把 Key 读到可用模型", Map.of("field", "value"));
    }
    return new ArrayList<>(names);
  }

  private Set<String> coveredModels(String tenantId) {
    List<TenantProviderKeyDO> rows =
        keyMapper.selectList(
            new QueryWrapper<TenantProviderKeyDO>()
                .select(ProviderSupport.KEY_COLUMNS)
                .eq("tenant_id", tenantId)
                .eq("status", BizConstants.PROVIDER_KEY_STATUS_NORMAL)
                .eq("enabled", true));
    Set<String> covered = new LinkedHashSet<>();
    Map<String, Map<String, GatewayService.GatewayProviderKey>> gatewayKeys =
        support.loadGatewayKeys(rows);
    for (TenantProviderKeyDO row : rows) {
      GatewayService.GatewayProviderKey gateway =
          gatewayKeys.getOrDefault(row.getProvider(), Map.of()).get(row.getGatewayKeyId());
      if (gateway == null || !gateway.enabled()) {
        continue;
      }
      if (gateway.models().contains(BizConstants.PROVIDER_KEY_ALL_MODELS)) {
        covered.add(row.getProvider() + "/*");
      } else {
        for (String model : gateway.models()) {
          covered.add(row.getProvider() + "/" + model);
        }
      }
    }
    return covered;
  }

  private ModelVO toModelVO(
      GatewayService.GatewayModel model, GatewayService.GatewayModelDetail detail) {
    Double contextLen = null;
    Double priceIn = null;
    Double priceOut = null;
    if (detail != null) {
      if (detail.maxInputTokens() != null) {
        contextLen = Math.round(detail.maxInputTokens() / 1000.0) / 10.0;
      }
      if (detail.inputCostPerToken() != null) {
        priceIn = roundPrice(detail.inputCostPerToken() * 1_000_000d);
      }
      if (detail.outputCostPerToken() != null) {
        priceOut = roundPrice(detail.outputCostPerToken() * 1_000_000d);
      }
    }
    return new ModelVO(
        model.name(),
        model.name(),
        model.provider(),
        catalog.displayName(model.provider()),
        contextLen,
        priceIn,
        priceOut,
        true,
        new ModelVisibleVO("all", List.of(), List.of()),
        null,
        1);
  }

  private static double roundPrice(double value) {
    return Math.round(value * 10000d) / 10000d;
  }
}
