package com.etude.server.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.etude.server.common.BizConstants;
import com.etude.server.common.BusinessException;
import com.etude.server.common.DateTimes;
import com.etude.server.common.EndpointValidator;
import com.etude.server.common.ErrorCodes;
import com.etude.server.common.IdGenerator;
import com.etude.server.common.Params;
import com.etude.server.dto.ProviderKeyCreateRequest;
import com.etude.server.dto.ProviderKeyDiscoverRequest;
import com.etude.server.dto.ProviderKeyStatusRequest;
import com.etude.server.dto.ProviderKeyUpdateRequest;
import com.etude.server.entity.MemberDO;
import com.etude.server.entity.TenantProviderKeyDO;
import com.etude.server.mapper.TenantProviderKeyMapper;
import com.etude.server.service.GatewayService;
import com.etude.server.service.IdempotencyService;
import com.etude.server.service.ProviderAccessSyncService;
import com.etude.server.service.ProviderCatalog;
import com.etude.server.service.ProviderCatalogSyncService;
import com.etude.server.service.ProviderKeyService;
import com.etude.server.service.TenantGuardService;
import com.etude.server.service.impl.provider.ProviderModelHandler;
import com.etude.server.service.impl.provider.ProviderSupport;
import com.etude.server.vo.ModelListVO;
import com.etude.server.vo.ModelVO;
import com.etude.server.vo.PageVO;
import com.etude.server.vo.ProviderKeyDeletedVO;
import com.etude.server.vo.ProviderKeyListVO;
import com.etude.server.vo.ProviderKeyVO;
import com.etude.server.vo.ProviderModelDiscoverVO;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/** 供应商密钥：真 Key 只写网关，本地只存归属。 */
@Service
public class ProviderKeyServiceImpl implements ProviderKeyService {

  private static final Logger log = LoggerFactory.getLogger(ProviderKeyServiceImpl.class);

  private final TenantGuardService guard;
  private final TenantProviderKeyMapper keyMapper;
  private final GatewayService gatewayService;
  private final ProviderAccessSyncService accessSyncService;
  private final ProviderCatalog catalog;
  private final ProviderCatalogSyncService catalogSyncService;
  private final IdempotencyService idempotencyService;
  private final TransactionTemplate transactionTemplate;
  private final ObjectMapper objectMapper;
  private final ProviderSupport support;
  private final ProviderModelHandler modelHandler;

  public ProviderKeyServiceImpl(
      TenantGuardService guard,
      TenantProviderKeyMapper keyMapper,
      GatewayService gatewayService,
      ProviderAccessSyncService accessSyncService,
      ProviderCatalog catalog,
      ProviderCatalogSyncService catalogSyncService,
      IdempotencyService idempotencyService,
      TransactionTemplate transactionTemplate,
      ObjectMapper objectMapper,
      ProviderSupport support,
      ProviderModelHandler modelHandler) {
    this.guard = guard;
    this.keyMapper = keyMapper;
    this.gatewayService = gatewayService;
    this.accessSyncService = accessSyncService;
    this.catalog = catalog;
    this.catalogSyncService = catalogSyncService;
    this.idempotencyService = idempotencyService;
    this.transactionTemplate = transactionTemplate;
    this.objectMapper = objectMapper;
    this.support = support;
    this.modelHandler = modelHandler;
  }

  /** 分页查询本企业供应商密钥列表，并从网关实时读取掩码与模型白名单。 */
  @Override
  public ProviderKeyListVO listKeys(
      String tenantId, String q, String provider, Boolean enabled, Integer page, Integer pageSize) {
    guard.requireConsoleAdmin(tenantId);
    int pageNo = Params.pageOf(page);
    int size = Params.pageSizeOf(pageSize, BizConstants.DEFAULT_PAGE_SIZE);
    long total = keyMapper.selectCount(countFilter(tenantId, q, provider, enabled));
    List<TenantProviderKeyDO> rows =
        keyMapper.selectList(
            tenantFilter(tenantId, q, provider, enabled)
                .orderByDesc("updated_at")
                .last("LIMIT " + size + " OFFSET " + ((pageNo - 1) * size)));
    Map<String, Map<String, GatewayService.GatewayProviderKey>> gatewayKeys =
        support.loadGatewayKeys(rows);
    Map<String, String> baseUrls = loadBaseUrls(rows);
    List<ProviderKeyVO> items = new ArrayList<>();
    for (TenantProviderKeyDO row : rows) {
      items.add(toVO(row, gatewayKeys, baseUrls));
    }
    return new ProviderKeyListVO(items, catalog.options(), new PageVO(pageNo, size, total));
  }

  /** 幂等新增供应商密钥。 */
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

  /** 使用传入明文或已保存 Key 向网关探测可用模型列表。 */
  @Override
  public ProviderModelDiscoverVO discoverModels(
      String tenantId, ProviderKeyDiscoverRequest request) {
    return modelHandler.discoverModels(tenantId, request);
  }

  /** 更新供应商密钥：合并网关现值（未传新值时保留原掩码），同步更新本地与虚拟 Key。 */
  @Override
  public ProviderKeyVO updateKey(String tenantId, String keyId, ProviderKeyUpdateRequest request) {
    guard.requireConsoleAdmin(tenantId);
    TenantProviderKeyDO row = support.requireOwnedKey(tenantId, keyId);
    requireNormal(row);
    requireVersion(row, request.getVersion());
    if (request.getProvider() != null
        && !request.getProvider().isBlank()
        && !request.getProvider().equals(row.getProvider())) {
      throw Params.badRequest("provider", "供应商创建后不可修改");
    }
    String name = request.getName() == null ? row.getName() : request.getName().trim();
    if (name.isBlank() || name.length() > BizConstants.PROVIDER_KEY_NAME_MAX_LENGTH) {
      throw Params.badRequest("name", "密钥名称需要 1～64 个字符");
    }
    String newValue = request.getValue() == null ? "" : request.getValue().trim();
    if (!newValue.isEmpty()) {
      support.validateKeyValue(catalog.find(row.getProvider()), newValue);
    }
    List<String> models = request.getModels() == null ? null : normalizeModels(request.getModels());
    Boolean enabled = request.getEnabled();
    GatewayService.GatewayProviderKey current =
        gatewayService.getProviderKey(row.getProvider(), row.getGatewayKeyId());
    if (current == null) {
      throw new BusinessException(ErrorCodes.NOT_FOUND, 404, "密钥在网关中不存在");
    }
    applyBaseUrl(
        row.getProvider(),
        support.resolveCatalogBaseUrl(row.getProvider(), request.getBaseUrl()),
        false);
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

  /** 启用或停用供应商密钥：先改本地状态，再同步网关 Key 与成员虚拟 Key。 */
  @Override
  public ProviderKeyVO updateStatus(
      String tenantId, String keyId, ProviderKeyStatusRequest request) {
    guard.requireConsoleAdmin(tenantId);
    TenantProviderKeyDO row = support.requireOwnedKey(tenantId, keyId);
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
      syncOrFail(tenantId, row.getId());
    } catch (BusinessException e) {
      throw e;
    } catch (RuntimeException e) {
      log.warn("provider key status sync failed: {}", row.getId());
      throw new BusinessException(ErrorCodes.GATEWAY_FAILED, 502, "模型网关调用失败");
    }
    return reloadVO(tenantId, row.getId());
  }

  /** 删除供应商密钥：先标记删除中并切断成员访问，再删网关 Key 与本地归属记录。 */
  @Override
  public ProviderKeyDeletedVO deleteKey(String tenantId, String keyId) {
    guard.requireConsoleAdmin(tenantId);
    TenantProviderKeyDO row = support.requireOwnedKey(tenantId, keyId);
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
      syncOrFail(tenantId, row.getId());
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

  /** 分页列出本企业启用密钥所覆盖的可用模型及参考单价。 */
  @Override
  public ModelListVO listModels(String tenantId, String q, Integer page, Integer pageSize) {
    return modelHandler.listModels(tenantId, q, page, pageSize);
  }

  /** 列出本企业启用密钥覆盖的全部可用模型，供客户端 bootstrap 使用。 */
  @Override
  public List<ModelVO> listCoveredModels(String tenantId) {
    return modelHandler.listCoveredModels(tenantId);
  }

  private ProviderKeyVO doCreate(String tenantId, MemberDO actor, ProviderKeyCreateRequest request) {
    String provider = request.getProvider().trim();
    if (!catalog.contains(provider)) {
      throw Params.badRequest("provider", "供应商不在可配置目录中");
    }
    String name = request.getName().trim();
    String value = request.getValue().trim();
    support.validateKeyValue(catalog.require(provider), value);
    List<String> models = normalizeModels(request.getModels());
    boolean enabled = request.getEnabled() == null || request.getEnabled();
    String baseUrl = support.resolveCatalogBaseUrl(provider, request.getBaseUrl());
    catalogSyncService.ensure(provider);
    applyBaseUrl(provider, baseUrl, true);
    String id = IdGenerator.nextId(BizConstants.PROVIDER_KEY_ID_PREFIX);
    String gatewayName = "etude-" + tenantId + "-" + id;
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
    EndpointValidator.requirePublicHttpsUrl(baseUrl);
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
      throw new BusinessException(
          ErrorCodes.GATEWAY_FAILED,
          502,
          "密钥已保存，但成员虚拟 Key 同步失败",
          Map.of("id", keyId, "failedMembers", failed));
    }
  }

  private ProviderKeyVO reloadVO(String tenantId, String keyId) {
    TenantProviderKeyDO row = keyMapper.selectById(keyId);
    if (row == null || !tenantId.equals(row.getTenantId())) {
      throw new BusinessException(ErrorCodes.NOT_FOUND, 404, "密钥不存在");
    }
    Map<String, Map<String, GatewayService.GatewayProviderKey>> gatewayKeys =
        support.loadGatewayKeys(List.of(row));
    Map<String, String> baseUrls = loadBaseUrls(List.of(row));
    return toVO(row, gatewayKeys, baseUrls);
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

  private QueryWrapper<TenantProviderKeyDO> countFilter(
      String tenantId, String q, String provider, Boolean enabled) {
    return applyFilters(
        new QueryWrapper<TenantProviderKeyDO>().eq("tenant_id", tenantId), q, provider, enabled);
  }

  private QueryWrapper<TenantProviderKeyDO> tenantFilter(
      String tenantId, String q, String provider, Boolean enabled) {
    return applyFilters(
        new QueryWrapper<TenantProviderKeyDO>()
            .select(ProviderSupport.KEY_COLUMNS)
            .eq("tenant_id", tenantId),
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
}
