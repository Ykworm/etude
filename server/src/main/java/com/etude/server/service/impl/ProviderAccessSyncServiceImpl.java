package com.etude.server.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.etude.server.common.BizConstants;
import com.etude.server.entity.MemberDO;
import com.etude.server.entity.TenantProviderKeyDO;
import com.etude.server.entity.VirtualKeyDO;
import com.etude.server.mapper.MemberMapper;
import com.etude.server.mapper.TenantProviderKeyMapper;
import com.etude.server.mapper.VirtualKeyMapper;
import com.etude.server.service.GatewayEntityService;
import com.etude.server.service.GatewayService;
import com.etude.server.service.ProviderAccessSyncService;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** 按本企业启用密钥重算成员虚拟 Key 的 key_ids 与 allowed_models。 */
@Service
public class ProviderAccessSyncServiceImpl implements ProviderAccessSyncService {

  private static final Logger log = LoggerFactory.getLogger(ProviderAccessSyncServiceImpl.class);

  private static final String KEY_COLUMNS =
      "id, tenant_id, provider, gateway_key_id, name, enabled, status, version, created_by, created_at, updated_at";

  private final TenantProviderKeyMapper keyMapper;
  private final MemberMapper memberMapper;
  private final VirtualKeyMapper virtualKeyMapper;
  private final GatewayService gatewayService;
  private final GatewayEntityService gatewayEntityService;
  private final ObjectMapper objectMapper;

  public ProviderAccessSyncServiceImpl(
      TenantProviderKeyMapper keyMapper,
      MemberMapper memberMapper,
      VirtualKeyMapper virtualKeyMapper,
      GatewayService gatewayService,
      GatewayEntityService gatewayEntityService,
      ObjectMapper objectMapper) {
    this.keyMapper = keyMapper;
    this.memberMapper = memberMapper;
    this.virtualKeyMapper = virtualKeyMapper;
    this.gatewayService = gatewayService;
    this.gatewayEntityService = gatewayEntityService;
    this.objectMapper = objectMapper;
  }

  /** 重算并向网关下发本企业所有正常成员的虚拟 Key 供应商放行列表。 */
  @Override
  public List<String> syncTenant(String tenantId) {
    List<MemberDO> members =
        memberMapper.selectList(
            new QueryWrapper<MemberDO>()
                .select("id, tenant_id, status")
                .eq("tenant_id", tenantId)
                .eq("status", BizConstants.MEMBER_STATUS_ACTIVE));
    List<String> failed = new ArrayList<>();
    for (MemberDO member : members) {
      try {
        String gatewayId = resolveGatewayId(member.getId());
        if (gatewayId == null) {
          continue;
        }
        applyToVirtualKey(tenantId, gatewayId);
      } catch (RuntimeException e) {
        log.warn("provider access sync failed: tenant={} member={}", tenantId, member.getId());
        failed.add(member.getId());
      }
    }
    return failed;
  }

  /** 拉取指定虚拟 Key 现值，保留原有条目字段后覆盖 key_ids 与 allowed_models。 */
  @Override
  public void applyToVirtualKey(String tenantId, String virtualKeyId) {
    if (virtualKeyId == null || virtualKeyId.isBlank()) {
      return;
    }
    JsonNode current = gatewayService.getVirtualKey(virtualKeyId);
    if (current == null) {
      return;
    }
    ArrayNode configs = buildConfigs(tenantId, current.path("provider_configs"));
    gatewayService.updateVirtualKeyProviderConfigs(virtualKeyId, configs);
  }

  /** 解析成员对应的网关虚拟 Key ID（本地缺失时按名称反查网关）。 */
  private String resolveGatewayId(String memberId) {
    VirtualKeyDO vk = virtualKeyMapper.selectById(memberId);
    if (vk == null || !BizConstants.VK_STATUS_ACTIVE.equals(vk.getStatus())) {
      return null;
    }
    if (vk.getGatewayId() != null && !vk.getGatewayId().isBlank()) {
      return vk.getGatewayId();
    }
    GatewayService.GatewayVirtualKey found =
        gatewayEntityService.findGatewayVirtualKeyByName(vk.getName());
    return found == null ? null : found.id();
  }

  /** 根据本企业启用密钥与网关模型目录构造 provider_configs 数组。 */
  private ArrayNode buildConfigs(String tenantId, JsonNode existingConfigs) {
    Map<String, List<TenantProviderKeyDO>> byProvider = enabledKeys(tenantId);
    Map<String, JsonNode> existingByProvider = indexExisting(existingConfigs);
    List<GatewayService.GatewayModel> catalog = null;
    ArrayNode result = objectMapper.createArrayNode();
    for (Map.Entry<String, List<TenantProviderKeyDO>> entry : byProvider.entrySet()) {
      String provider = entry.getKey();
      List<String> keyIds = new ArrayList<>();
      Set<String> models = new LinkedHashSet<>();
      boolean allModels = false;
      for (TenantProviderKeyDO row : entry.getValue()) {
        GatewayService.GatewayProviderKey gatewayKey =
            gatewayService.getProviderKey(provider, row.getGatewayKeyId());
        if (gatewayKey == null || !gatewayKey.enabled()) {
          continue;
        }
        keyIds.add(gatewayKey.id());
        if (gatewayKey.models().contains(BizConstants.PROVIDER_KEY_ALL_MODELS)) {
          allModels = true;
        } else {
          models.addAll(gatewayKey.models());
        }
      }
      if (keyIds.isEmpty()) {
        continue;
      }
      List<String> allowed = new ArrayList<>();
      if (allModels) {
        if (catalog == null) {
          catalog = gatewayService.listModels();
        }
        for (GatewayService.GatewayModel model : catalog) {
          if (provider.equals(model.provider()) && !model.name().isBlank()) {
            allowed.add(model.name());
          }
        }
        if (allowed.isEmpty()) {
          allowed.add(BizConstants.PROVIDER_KEY_ALL_MODELS);
        }
      } else {
        allowed.addAll(models);
      }
      if (allowed.isEmpty()) {
        continue;
      }
      ObjectNode config = objectMapper.createObjectNode();
      JsonNode previous = existingByProvider.get(provider);
      if (previous != null && previous.hasNonNull("id")) {
        config.set("id", previous.get("id"));
      }
      config.put("provider", provider);
      config.put("allow_all_keys", false);
      ArrayNode keyIdNode = config.putArray("key_ids");
      for (String keyId : keyIds) {
        keyIdNode.add(keyId);
      }
      ArrayNode allowedNode = config.putArray("allowed_models");
      for (String model : allowed) {
        allowedNode.add(model);
      }
      if (previous != null) {
        copyIfPresent(previous, config, "weight");
        copyIfPresent(previous, config, "rate_limit");
        copyIfPresent(previous, config, "budgets");
      }
      result.add(config);
    }
    return result;
  }

  /** 查询本企业状态正常且已启用的供应商密钥归属，按 provider 分组。 */
  private Map<String, List<TenantProviderKeyDO>> enabledKeys(String tenantId) {
    List<TenantProviderKeyDO> rows =
        keyMapper.selectList(
            new QueryWrapper<TenantProviderKeyDO>()
                .select(KEY_COLUMNS)
                .eq("tenant_id", tenantId)
                .eq("status", BizConstants.PROVIDER_KEY_STATUS_NORMAL)
                .eq("enabled", true)
                .orderByAsc("provider")
                .orderByAsc("id"));
    Map<String, List<TenantProviderKeyDO>> grouped = new LinkedHashMap<>();
    for (TenantProviderKeyDO row : rows) {
      grouped.computeIfAbsent(row.getProvider(), key -> new ArrayList<>()).add(row);
    }
    return grouped;
  }

  /** 将网关虚拟 Key 原有 provider_configs 按供应商名称建索引。 */
  private static Map<String, JsonNode> indexExisting(JsonNode existingConfigs) {
    Map<String, JsonNode> map = new LinkedHashMap<>();
    if (existingConfigs == null || !existingConfigs.isArray()) {
      return map;
    }
    for (JsonNode node : existingConfigs) {
      String provider = node.path("provider").asText("");
      if (!provider.isBlank()) {
        map.put(provider, node);
      }
    }
    return map;
  }

  private static void copyIfPresent(JsonNode source, ObjectNode target, String field) {
    JsonNode value = source.get(field);
    if (value != null && !value.isNull() && !value.isMissingNode()) {
      target.set(field, value);
    }
  }
}
