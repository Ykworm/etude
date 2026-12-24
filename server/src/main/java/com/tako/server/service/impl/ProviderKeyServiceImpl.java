package com.tako.server.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tako.server.common.BizConstants;
import com.tako.server.common.BusinessException;
import com.tako.server.common.DateTimes;
import com.tako.server.common.ErrorCodes;
import com.tako.server.dto.ProviderKeyCreateRequest;
import com.tako.server.dto.ProviderKeyDiscoverRequest;
import com.tako.server.dto.ProviderKeyStatusRequest;
import com.tako.server.dto.ProviderKeyUpdateRequest;
import com.tako.server.entity.MemberDO;
import com.tako.server.entity.TenantProviderKeyDO;
import com.tako.server.mapper.TenantProviderKeyMapper;
import com.tako.server.service.GatewayService;
import com.tako.server.service.IdempotencyService;
import com.tako.server.service.ProviderAccessSyncService;
import com.tako.server.service.ProviderCatalog;
import com.tako.server.service.ProviderCatalogEntry;
import com.tako.server.service.ProviderCatalogSyncService;
import com.tako.server.service.ProviderKeyService;
import com.tako.server.service.TenantGuardService;
import com.tako.server.vo.ModelListVO;
import com.tako.server.vo.ModelVO;
import com.tako.server.vo.ModelVisibleVO;
import com.tako.server.vo.PageVO;
import com.tako.server.vo.ProviderKeyDeletedVO;
import com.tako.server.vo.ProviderKeyListVO;
import com.tako.server.vo.ProviderKeyVO;
import com.tako.server.vo.ProviderModelDiscoverVO;
import java.net.URI;
import java.time.OffsetDateTime;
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
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/** 供应商密钥：真 Key 只写网关，本地只存归属。 */
@Service
public class ProviderKeyServiceImpl implements ProviderKeyService {

  private static final Logger log = LoggerFactory.getLogger(ProviderKeyServiceImpl.class);

  private static final String KEY_COLUMNS =
      "id, tenant_id, provider, gateway_key_id, name, enabled, status, version, created_by, created_at, updated_at";

  private final TenantGuardService guard;
  private final TenantProviderKeyMapper keyMapper;
  private final GatewayService gatewayService;
  private final ProviderAccessSyncService accessSyncService;
  private final ProviderCatalog catalog;
  private final ProviderCatalogSyncService catalogSyncService;
  private final IdempotencyService idempotencyService;
  private final TransactionTemplate transactionTemplate;
  private final ObjectMapper objectMapper;

  public ProviderKeyServiceImpl(
      TenantGuardService guard,
      TenantProviderKeyMapper keyMapper,
      GatewayService gatewayService,
      ProviderAccessSyncService accessSyncService,
      ProviderCatalog catalog,
      ProviderCatalogSyncService catalogSyncService,
      IdempotencyService idempotencyService,
      TransactionTemplate transactionTemplate,
      ObjectMapper objectMapper) {
    this.guard = guard;
    this.keyMapper = keyMapper;
    this.gatewayService = gatewayService;
    this.accessSyncService = accessSyncService;
    this.catalog = catalog;
    this.catalogSyncService = catalogSyncService;
    this.idempotencyService = idempotencyService;
    this.transactionTemplate = transactionTemplate;
    this.objectMapper = objectMapper;
  }

  @Override
  public ProviderKeyListVO listKeys(
      String tenantId, String q, String provider, Boolean enabled, Integer page, Integer pageSize) {
    guard.requireConsoleAdmin(tenantId);
    int pageNo = pageOf(page);
    int size = pageSizeOf(pageSize, BizConstants.DEFAULT_PAGE_SIZE);
    long total = keyMapper.selectCount(countFilter(tenantId, q, provider, enabled));
    List<TenantProviderKeyDO> rows =
        keyMapper.selectList(
            tenantFilter(tenantId, q, provider, enabled)
                .orderByDesc("updated_at")
                .last("LIMIT " + size + " OFFSET " + ((pageNo - 1) * size)));
    Map<String, Map<String, GatewayService.GatewayProviderKey>> gatewayKeys = loadGatewayKeys(rows);
    Map<String, String> baseUrls = loadBaseUrls(rows);
    List<ProviderKeyVO> items = new ArrayList<>();
    for (TenantProviderKeyDO row : rows) {
      items.add(toVO(row, gatewayKeys, baseUrls));
    }
    return new ProviderKeyListVO(items, catalog.options(), new PageVO(pageNo, size, total));
  }

  @Override
  public ProviderKeyVO createKey(
      String tenantId, ProviderKeyCreateRequest request, String idempotencyKey) {
    MemberDO actor = guard.requireConsoleAdmin(tenantId);
    guard.requireTenantActive(guard.requireTenant(tenantId));
    return idempotencyService.execute(
        "provider-key-create:" + tenantId + ":" + actor.getId(),
        idempotencyKey,
        () -> doCreate(tenantId, actor, request));
  }

  @Override
  public ProviderModelDiscoverVO discoverModels(String tenantId, ProviderKeyDiscoverRequest request) {
    guard.requireConsoleAdmin(tenantId);
    guard.requireTenantActive(guard.requireTenant(tenantId));
    String provider = request.getProvider().trim();
    if (!catalog.contains(provider)) {
      throw badRequest("provider", "供应商不在可配置目录中");
    }
    String value = request.getValue() == null ? "" : request.getValue().trim();
    String keyId = request.getKeyId() == null ? "" : request.getKeyId().trim();
    catalogSyncService.ensure(provider);
    String baseUrl = catalogBaseUrl(provider, request.getBaseUrl());
    if (!baseUrl.isEmpty()) {
      requireBaseUrl(baseUrl);
      applyBaseUrl(provider, baseUrl, true);
    }
    if (!value.isEmpty()) {
      requireValue(value);
      requireKeyPrefix(catalog.require(provider), value);
      return discoverWithTemporaryKey(tenantId, provider, value);
    }
    if (keyId.isEmpty()) {
      throw badRequest("value", "请先填写 API Key");
    }
    TenantProviderKeyDO row = requireOwnedKey(tenantId, keyId);
    if (!provider.equals(row.getProvider())) {
      throw badRequest("provider", "供应商与这把密钥不一致");
    }
    return new ProviderModelDiscoverVO(readModels(provider, row.getGatewayKeyId()));
  }

  @Override
  public ProviderKeyVO updateKey(String tenantId, String keyId, ProviderKeyUpdateRequest request) {
    guard.requireConsoleAdmin(tenantId);
    TenantProviderKeyDO row = requireOwnedKey(tenantId, keyId);
    requireNormal(row);
    requireVersion(row, request.getVersion());
    if (request.getProvider() != null
        && !request.getProvider().isBlank()
        && !request.getProvider().equals(row.getProvider())) {
      throw badRequest("provider", "供应商创建后不可修改");
    }
    String name = request.getName() == null ? row.getName() : request.getName().trim();
    if (name.isBlank() || name.length() > BizConstants.PROVIDER_KEY_NAME_MAX_LENGTH) {
      throw badRequest("name", "密钥名称需要 1～64 个字符");
    }
    String newValue = request.getValue() == null ? "" : request.getValue().trim();
    if (!newValue.isEmpty()) {
      requireValue(newValue);
      requireKeyPrefix(catalog.find(row.getProvider()), newValue);
    }
    List<String> models = request.getModels() == null ? null : normalizeModels(request.getModels());
    Boolean enabled = request.getEnabled();
    GatewayService.GatewayProviderKey current =
        gatewayService.getProviderKey(row.getProvider(), row.getGatewayKeyId());
    if (current == null) {
      throw new BusinessException(ErrorCodes.NOT_FOUND, 404, "密钥在网关中不存在");
    }
    applyBaseUrl(row.getProvider(), catalogBaseUrl(row.getProvider(), request.getBaseUrl()), false);
    ObjectNode body = mergeKeyBody(current.raw(), name, newValue, models, enabled);
    gatewayService.updateProviderKey(row.getProvider(), row.getGatewayKeyId(), body);
    int nextVersion = row.getVersion() + 1;
    OffsetDateTime now = DateTimes.now();
    transactionTemplate.executeWithoutResult(
        status -> {
          int updated =
              keyMapper.update(
                  null,
                  new UpdateWrapper<TenantProviderKeyDO>()
                      .eq("id", row.getId())
                      .eq("tenant_id", tenantId)
                      .eq("version", row.getVersion())
                      .set("name", name)
                      .set("enabled", enabled == null ? row.getEnabled() : enabled)
                      .set("version", nextVersion)
                      .set("updated_at", now));
          if (updated == 0) {
            throw new BusinessException(ErrorCodes.VERSION_CONFLICT, 409, "版本冲突");
          }
        });
    syncOrFail(tenantId, row.getId());
    return reloadVO(tenantId, row.getId());
  }

  @Override
  public ProviderKeyVO updateStatus(
      String tenantId, String keyId, ProviderKeyStatusRequest request) {
    guard.requireConsoleAdmin(tenantId);
    TenantProviderKeyDO row = requireOwnedKey(tenantId, keyId);
    requireNormal(row);
    requireVersion(row, request.getVersion());
    boolean target = Boolean.TRUE.equals(request.getEnabled());
    if (Boolean.TRUE.equals(row.getEnabled()) == target) {
      GatewayService.GatewayProviderKey current =
          gatewayService.getProviderKey(row.getProvider(), row.getGatewayKeyId());
      if (current != null && current.enabled() == target) {
        return reloadVO(tenantId, row.getId());
      }
    }
    OffsetDateTime now = DateTimes.now();
    int nextVersion = row.getVersion() + 1;
    transactionTemplate.executeWithoutResult(
        status -> {
          int updated =
              keyMapper.update(
                  null,
                  new UpdateWrapper<TenantProviderKeyDO>()
                      .eq("id", row.getId())
                      .eq("version", row.getVersion())
                      .set("enabled", target)
                      .set("version", nextVersion)
                      .set("updated_at", now));
          if (updated == 0) {
            throw new BusinessException(ErrorCodes.VERSION_CONFLICT, 409, "版本冲突");
          }
        });
    try {
      GatewayService.GatewayProviderKey current =
          gatewayService.getProviderKey(row.getProvider(), row.getGatewayKeyId());
      if (current != null) {
        ObjectNode body = mergeKeyBody(current.raw(), row.getName(), "", null, target);
        gatewayService.updateProviderKey(row.getProvider(), row.getGatewayKeyId(), body);
      }
      List<String> failed = accessSyncService.syncTenant(tenantId);
      if (!failed.isEmpty()) {
        throw syncFailed(row.getId(), failed);
      }
    } catch (BusinessException e) {
      throw e;
    } catch (RuntimeException e) {
      log.warn("provider key status sync failed: {}", row.getId());
      throw new BusinessException(ErrorCodes.GATEWAY_FAILED, 502, "模型网关调用失败");
    }
    return reloadVO(tenantId, row.getId());
  }

  @Override
  public ProviderKeyDeletedVO deleteKey(String tenantId, String keyId) {
    guard.requireConsoleAdmin(tenantId);
    TenantProviderKeyDO row = requireOwnedKey(tenantId, keyId);
    transactionTemplate.executeWithoutResult(
        status ->
            keyMapper.update(
                null,
                new UpdateWrapper<TenantProviderKeyDO>()
                    .eq("id", row.getId())
                    .eq("tenant_id", tenantId)
                    .set("status", BizConstants.PROVIDER_KEY_STATUS_DELETING)
                    .set("updated_at", DateTimes.now())));
    try {
      List<String> failed = accessSyncService.syncTenant(tenantId);
      if (!failed.isEmpty()) {
        throw syncFailed(row.getId(), failed);
      }
      gatewayService.deleteProviderKey(row.getProvider(), row.getGatewayKeyId());
      transactionTemplate.executeWithoutResult(status -> keyMapper.deleteById(row.getId()));
    } catch (BusinessException e) {
      throw e;
    } catch (RuntimeException e) {
      log.warn("provider key delete incomplete: {}", row.getId());
      throw new BusinessException(
          ErrorCodes.GATEWAY_FAILED, 502, "模型网关调用失败", Map.of("id", row.getId()));
    }
    return new ProviderKeyDeletedVO(row.getId(), true);
  }

  @Override
  public ModelListVO listModels(String tenantId, String q, Integer page, Integer pageSize) {
    guard.requireConsoleAdmin(tenantId);
    int pageNo = pageOf(page);
    int size = pageSizeOf(pageSize, BizConstants.MODEL_PAGE_SIZE);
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
      GatewayService.GatewayModelDetail detail = details.get(id);
      all.add(toModelVO(model, detail));
    }
    all.sort((a, b) -> a.name().compareToIgnoreCase(b.name()));
    int from = Math.min((pageNo - 1) * size, all.size());
    int to = Math.min(from + size, all.size());
    return new ModelListVO(all.subList(from, to), new PageVO(pageNo, size, all.size()));
  }

  private ProviderModelDiscoverVO discoverWithTemporaryKey(
      String tenantId, String provider, String value) {
    String gatewayName = "tako-discover-" + tenantId + "-" + UUID.randomUUID().toString().substring(0, 8);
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

  private ProviderKeyVO doCreate(String tenantId, MemberDO actor, ProviderKeyCreateRequest request) {
    String provider = request.getProvider().trim();
    if (!catalog.contains(provider)) {
      throw badRequest("provider", "供应商不在可配置目录中");
    }
    String name = request.getName().trim();
    String value = request.getValue().trim();
    requireValue(value);
    requireKeyPrefix(catalog.require(provider), value);
    List<String> models = normalizeModels(request.getModels());
    boolean enabled = request.getEnabled() == null || request.getEnabled();
    String baseUrl = catalogBaseUrl(provider, request.getBaseUrl());
    if (!baseUrl.isEmpty()) {
      requireBaseUrl(baseUrl);
    }
    catalogSyncService.ensure(provider);
    applyBaseUrl(provider, baseUrl, true);
    String id = newKeyId();
    String gatewayName = "tako-" + tenantId + "-" + id;
    GatewayService.GatewayProviderKey created =
        gatewayService.createProviderKey(
            provider, gatewayName, value, models, enabled, "tenant:" + tenantId);
    OffsetDateTime now = DateTimes.now();
    try {
      transactionTemplate.executeWithoutResult(
          status -> {
            TenantProviderKeyDO row = new TenantProviderKeyDO();
            row.setId(id);
            row.setTenantId(tenantId);
            row.setProvider(provider);
            row.setGatewayKeyId(created.id());
            row.setName(name);
            row.setEnabled(enabled);
            row.setStatus(BizConstants.PROVIDER_KEY_STATUS_NORMAL);
            row.setVersion(1);
            row.setCreatedBy(actor.getId());
            row.setCreatedAt(now);
            row.setUpdatedAt(now);
            keyMapper.insert(row);
          });
    } catch (RuntimeException e) {
      try {
        gatewayService.deleteProviderKey(provider, created.id());
      } catch (RuntimeException cleanup) {
        log.warn("provider key compensation delete failed: {}", created.id());
      }
      throw e;
    }
    syncOrFail(tenantId, id);
    return reloadVO(tenantId, id);
  }

  private void applyBaseUrl(String provider, String requested, boolean creating) {
    if (requested == null) {
      return;
    }
    String baseUrl = requested.trim();
    String current = currentBaseUrl(provider);
    if (baseUrl.isEmpty()) {
      if (!creating && !current.isEmpty()) {
        throw new BusinessException(
            ErrorCodes.VALIDATION_FAILED,
            422,
            "供应商接口地址设置后不能清空",
            Map.of("field", "baseUrl"));
      }
      return;
    }
    requireBaseUrl(baseUrl);
    if (current.isEmpty()) {
      gatewayService.updateProviderBaseUrl(provider, baseUrl);
      return;
    }
    if (!current.equals(baseUrl)) {
      throw new BusinessException(
          ErrorCodes.VALIDATION_FAILED,
          422,
          "接口地址与该供应商当前配置冲突",
          Map.of("field", "baseUrl"));
    }
  }

  private String currentBaseUrl(String provider) {
    JsonNode node = gatewayService.getProvider(provider);
    if (node == null) {
      return "";
    }
    return node.path("network_config").path("base_url").asText("");
  }

  private ObjectNode mergeKeyBody(
      JsonNode raw, String displayIgnored, String newValue, List<String> models, Boolean enabled) {
    ObjectNode body = raw != null && raw.isObject() ? raw.deepCopy() : objectMapper.createObjectNode();
    if (newValue != null && !newValue.isBlank()) {
      body.put("value", newValue);
    }
    if (models != null) {
      ArrayNode modelNode = body.putArray("models");
      for (String model : models) {
        modelNode.add(model);
      }
    }
    if (enabled != null) {
      body.put("enabled", enabled);
    }
    return body;
  }

  private void syncOrFail(String tenantId, String keyId) {
    List<String> failed = accessSyncService.syncTenant(tenantId);
    if (!failed.isEmpty()) {
      throw syncFailed(keyId, failed);
    }
  }

  private static BusinessException syncFailed(String keyId, List<String> failed) {
    return new BusinessException(
        ErrorCodes.GATEWAY_FAILED,
        502,
        "密钥已保存，但成员虚拟 Key 同步失败",
        Map.of("id", keyId, "failedMembers", failed));
  }

  private ProviderKeyVO reloadVO(String tenantId, String keyId) {
    TenantProviderKeyDO row = keyMapper.selectById(keyId);
    if (row == null || !tenantId.equals(row.getTenantId())) {
      throw new BusinessException(ErrorCodes.NOT_FOUND, 404, "密钥不存在");
    }
    Map<String, Map<String, GatewayService.GatewayProviderKey>> gatewayKeys =
        loadGatewayKeys(List.of(row));
    Map<String, String> baseUrls = loadBaseUrls(List.of(row));
    return toVO(row, gatewayKeys, baseUrls);
  }

  private Map<String, Map<String, GatewayService.GatewayProviderKey>> loadGatewayKeys(
      List<TenantProviderKeyDO> rows) {
    Map<String, Map<String, GatewayService.GatewayProviderKey>> result = new HashMap<>();
    Set<String> providers = new LinkedHashSet<>();
    for (TenantProviderKeyDO row : rows) {
      providers.add(row.getProvider());
    }
    for (String provider : providers) {
      Map<String, GatewayService.GatewayProviderKey> byId = new HashMap<>();
      for (GatewayService.GatewayProviderKey key : gatewayService.listProviderKeys(provider)) {
        byId.put(key.id(), key);
      }
      result.put(provider, byId);
    }
    return result;
  }

  private Map<String, String> loadBaseUrls(List<TenantProviderKeyDO> rows) {
    Map<String, String> result = new HashMap<>();
    for (TenantProviderKeyDO row : rows) {
      result.computeIfAbsent(row.getProvider(), this::currentBaseUrl);
    }
    return result;
  }

  private ProviderKeyVO toVO(
      TenantProviderKeyDO row,
      Map<String, Map<String, GatewayService.GatewayProviderKey>> gatewayKeys,
      Map<String, String> baseUrls) {
    GatewayService.GatewayProviderKey gateway =
        gatewayKeys.getOrDefault(row.getProvider(), Map.of()).get(row.getGatewayKeyId());
    String status = row.getStatus();
    String masked = "****";
    List<String> models = List.of(BizConstants.PROVIDER_KEY_ALL_MODELS);
    boolean enabled = Boolean.TRUE.equals(row.getEnabled());
    if (gateway == null) {
      if (!BizConstants.PROVIDER_KEY_STATUS_DELETING.equals(status)) {
        status = BizConstants.PROVIDER_KEY_STATUS_MISSING;
      }
    } else {
      masked = gateway.maskedValue();
      models = gateway.models();
      enabled = gateway.enabled();
    }
    return new ProviderKeyVO(
        row.getId(),
        row.getGatewayKeyId(),
        row.getProvider(),
        catalog.displayName(row.getProvider()),
        row.getName(),
        masked,
        baseUrls.getOrDefault(row.getProvider(), ""),
        models,
        enabled,
        status,
        DateTimes.formatDateTime(row.getUpdatedAt()),
        row.getVersion() == null ? 1 : row.getVersion());
  }

  private Set<String> coveredModels(String tenantId) {
    List<TenantProviderKeyDO> rows =
        keyMapper.selectList(
            new QueryWrapper<TenantProviderKeyDO>()
                .select(KEY_COLUMNS)
                .eq("tenant_id", tenantId)
                .eq("status", BizConstants.PROVIDER_KEY_STATUS_NORMAL)
                .eq("enabled", true));
    Set<String> covered = new LinkedHashSet<>();
    Map<String, Map<String, GatewayService.GatewayProviderKey>> gatewayKeys = loadGatewayKeys(rows);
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

  private QueryWrapper<TenantProviderKeyDO> countFilter(
      String tenantId, String q, String provider, Boolean enabled) {
    return applyFilters(new QueryWrapper<TenantProviderKeyDO>().eq("tenant_id", tenantId), q, provider, enabled);
  }

  private QueryWrapper<TenantProviderKeyDO> tenantFilter(
      String tenantId, String q, String provider, Boolean enabled) {
    return applyFilters(
        new QueryWrapper<TenantProviderKeyDO>().select(KEY_COLUMNS).eq("tenant_id", tenantId),
        q,
        provider,
        enabled);
  }

  private static QueryWrapper<TenantProviderKeyDO> applyFilters(
      QueryWrapper<TenantProviderKeyDO> wrapper, String q, String provider, Boolean enabled) {
    if (q != null && !q.isBlank()) {
      wrapper.like("name", q.trim());
    }
    if (provider != null && !provider.isBlank()) {
      wrapper.eq("provider", provider.trim());
    }
    if (enabled != null) {
      wrapper.eq("enabled", enabled);
    }
    return wrapper;
  }

  private TenantProviderKeyDO requireOwnedKey(String tenantId, String keyId) {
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

  private static void requireNormal(TenantProviderKeyDO row) {
    if (!BizConstants.PROVIDER_KEY_STATUS_NORMAL.equals(row.getStatus())) {
      throw new BusinessException(ErrorCodes.TARGET_STATUS_INVALID, 422, "密钥正在删除，不能再修改");
    }
  }

  private static void requireVersion(TenantProviderKeyDO row, Integer version) {
    int current = row.getVersion() == null ? 1 : row.getVersion();
    if (version == null || version != current) {
      throw new BusinessException(ErrorCodes.VERSION_CONFLICT, 409, "版本冲突");
    }
  }

  private String catalogBaseUrl(String provider, String requested) {
    ProviderCatalogEntry entry = catalog.find(provider);
    String baseUrl = requested == null ? "" : requested.trim();
    if (entry == null || !entry.baseUrlLocked()) {
      return baseUrl;
    }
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

  private static void requireKeyPrefix(ProviderCatalogEntry entry, String value) {
    if (entry == null || entry.keyPrefixes() == null || entry.keyPrefixes().isEmpty()) {
      return;
    }
    for (String prefix : entry.keyPrefixes()) {
      if (value.startsWith(prefix)) {
        return;
      }
    }
    String hint = entry.keyHint() == null || entry.keyHint().isBlank() ? "API Key 格式不符合该供应商" : entry.keyHint();
    throw badRequest("value", hint);
  }

  private static void requireValue(String value) {
    if (value.length() < BizConstants.PROVIDER_KEY_VALUE_MIN_LENGTH
        || value.length() > BizConstants.PROVIDER_KEY_VALUE_MAX_LENGTH) {
      throw badRequest("value", "API Key 长度需要 8～512 个字符");
    }
  }

  private static List<String> normalizeModels(List<String> models) {
    if (models == null || models.isEmpty()) {
      return List.of(BizConstants.PROVIDER_KEY_ALL_MODELS);
    }
    LinkedHashSet<String> unique = new LinkedHashSet<>();
    for (String model : models) {
      if (model == null) {
        continue;
      }
      String trimmed = model.trim();
      if (trimmed.isEmpty() || BizConstants.PROVIDER_KEY_ALL_MODELS.equals(trimmed)) {
        continue;
      }
      unique.add(trimmed);
    }
    if (unique.isEmpty()) {
      return List.of(BizConstants.PROVIDER_KEY_ALL_MODELS);
    }
    return new ArrayList<>(unique);
  }

  private static void requireBaseUrl(String baseUrl) {
    if (baseUrl.length() > BizConstants.PROVIDER_KEY_BASE_URL_MAX_LENGTH) {
      throw badRequest("baseUrl", "接口地址不能超过 255 个字符");
    }
    URI uri;
    try {
      uri = URI.create(baseUrl);
    } catch (IllegalArgumentException e) {
      throw badRequest("baseUrl", "接口地址不合法");
    }
    String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
    String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
    if (host.isBlank() || uri.getUserInfo() != null) {
      throw badRequest("baseUrl", "接口地址不合法");
    }
    if ("https".equals(scheme)) {
      return;
    }
    if ("http".equals(scheme) && isPrivateHost(host)) {
      return;
    }
    throw badRequest("baseUrl", "接口地址只接受 https，或内网 http");
  }

  private static boolean isPrivateHost(String host) {
    if ("localhost".equals(host) || "127.0.0.1".equals(host) || "::1".equals(host)) {
      return true;
    }
    if (host.startsWith("10.") || host.startsWith("192.168.") || host.startsWith("169.254.")) {
      return true;
    }
    if (host.startsWith("172.")) {
      String[] parts = host.split("\\.");
      if (parts.length > 1) {
        try {
          int second = Integer.parseInt(parts[1]);
          return second >= 16 && second <= 31;
        } catch (NumberFormatException ignored) {
          return false;
        }
      }
    }
    return false;
  }

  private static BusinessException badRequest(String field, String message) {
    return new BusinessException(ErrorCodes.BAD_REQUEST, 400, message, Map.of("field", field));
  }

  private static int pageOf(Integer page) {
    if (page == null) {
      return BizConstants.DEFAULT_PAGE;
    }
    if (page < 1) {
      throw badRequest("page", "page 必须大于 0");
    }
    return page;
  }

  private static int pageSizeOf(Integer pageSize, int defaultSize) {
    if (pageSize == null) {
      return defaultSize;
    }
    if (pageSize < 1 || pageSize > BizConstants.MAX_PAGE_SIZE) {
      throw badRequest("pageSize", "pageSize 超出范围");
    }
    return pageSize;
  }

  private static String newKeyId() {
    return BizConstants.PROVIDER_KEY_ID_PREFIX
        + UUID.randomUUID().toString().replace("-", "").substring(0, BizConstants.GENERATED_ID_LENGTH);
  }

  private static double roundPrice(double value) {
    return Math.round(value * 10000d) / 10000d;
  }
}
