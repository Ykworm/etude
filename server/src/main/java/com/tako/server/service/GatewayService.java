package com.tako.server.service;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.OffsetDateTime;
import java.util.List;

/** 模型网关（Bifrost）管理接口客户端。凭据只在服务端使用。 */
public interface GatewayService {

  GatewayCustomer createCustomer(String name);

  GatewayCustomer updateCustomer(String customerId, String name);

  /** 读企业 Customer；网关里没有时返回 null。 */
  GatewayCustomer getCustomer(String customerId);

  List<GatewayCustomer> listCustomers();

  void deleteCustomer(String customerId);

  GatewayTeam createTeam(String name, String customerId);

  GatewayTeam updateTeam(String teamId, String name, Long tokenMaxLimit);

  GatewayTeam getTeam(String teamId);

  List<GatewayTeam> listTeams();

  void deleteTeam(String teamId);

  GatewayVirtualKey createVirtualKey(
      String name, String teamId, String customerId, OffsetDateTime expiresAt);

  GatewayVirtualKey updateVirtualKey(
      String virtualKeyId, String teamId, String customerId, Boolean active);

  GatewayVirtualKey rotateVirtualKey(String virtualKeyId);

  void deleteVirtualKey(String virtualKeyId);

  List<GatewayVirtualKey> listVirtualKeys();

  /** 读虚拟 Key 完整对象，供改 provider_configs 前保留其它字段。不存在返回 null。 */
  JsonNode getVirtualKey(String virtualKeyId);

  /** 全量写回虚拟 Key 的供应商放行规则。 */
  void updateVirtualKeyProviderConfigs(String virtualKeyId, JsonNode providerConfigs);

  List<GatewayLogRow> listLogs(String virtualKeyId, OffsetDateTime from, OffsetDateTime to);

  boolean providerExists(String provider);

  void ensureProvider(String provider);

  /** 在网关创建自定义供应商。已存在时由调用方先判断。 */
  void createCustomProvider(String provider, String baseProviderType);

  /** 读供应商配置；不存在返回 null。 */
  JsonNode getProvider(String provider);

  /**
   * 写供应商级 {@code network_config.base_url}。配置了管理员账号时走管理员会话；否则用当前管理凭据。网关拒绝时抛业务异常。
   */
  void updateProviderBaseUrl(String provider, String baseUrl);

  List<GatewayProviderKey> listProviderKeys(String provider);

  GatewayProviderKey getProviderKey(String provider, String keyId);

  GatewayProviderKey createProviderKey(
      String provider, String name, String value, List<String> models, boolean enabled, String description);

  GatewayProviderKey updateProviderKey(String provider, String keyId, JsonNode keyBody);

  void deleteProviderKey(String provider, String keyId);

  /** 让网关用这一把 Key 重新向上游读取模型列表。 */
  void refreshProviderKeyModels(String provider, String keyId);

  /** 列出该供应商、且这把 Key 能访问的模型。 */
  List<GatewayModel> listModelsForKey(String provider, String keyId);

  List<GatewayModel> listModels();

  List<GatewayModelDetail> listModelDetails();

  record GatewayCustomer(
      String id,
      String name,
      Long tokenMaxLimit,
      long currentUsage,
      boolean quotaConfigured) {}

  record GatewayTeam(
      String id,
      String name,
      String customerId,
      Long tokenMaxLimit,
      long currentUsage,
      boolean quotaConfigured) {}

  record GatewayVirtualKey(
      String id,
      String name,
      String value,
      boolean active,
      String expiresAt,
      String rotatedAt) {}

  record GatewayLogRow(String timestamp, long tokens, String model) {}

  record GatewayProviderKey(
      String id,
      String name,
      String maskedValue,
      List<String> models,
      boolean enabled,
      String status,
      JsonNode raw) {}

  record GatewayModel(String name, String provider) {}

  record GatewayModelDetail(
      String name,
      String provider,
      Integer maxInputTokens,
      Double inputCostPerToken,
      Double outputCostPerToken) {}
}
