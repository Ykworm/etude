package com.etude.server.service;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.OffsetDateTime;
import java.util.List;

/** 模型网关（Bifrost）管理接口客户端。凭据只在服务端使用。 */
public interface GatewayService {

  /** 在网关创建企业对应的 Customer。 */
  GatewayCustomer createCustomer(String name);

  /** 更新网关 Customer 名称。 */
  GatewayCustomer updateCustomer(String customerId, String name);

  /** 读企业 Customer；网关里没有时返回 null。 */
  GatewayCustomer getCustomer(String customerId);

  /** 列出网关全部 Customer。 */
  List<GatewayCustomer> listCustomers();

  /** 删除网关 Customer（不存在时按幂等成功处理）。 */
  void deleteCustomer(String customerId);

  /** 在网关 Customer 下创建部门对应的 Team。 */
  GatewayTeam createTeam(String name, String customerId);

  /** 更新网关 Team 名称或月度令牌上限。 */
  GatewayTeam updateTeam(String teamId, String name, Long tokenMaxLimit);

  /** 查询单个网关 Team 详情及令牌用量。 */
  GatewayTeam getTeam(String teamId);

  /** 列出网关全部 Team。 */
  List<GatewayTeam> listTeams();

  /** 删除网关 Team（不存在时按幂等成功处理）。 */
  void deleteTeam(String teamId);

  /** 在网关创建成员虚拟 Key（绑定所属 Team 或 Customer）。 */
  GatewayVirtualKey createVirtualKey(
      String name, String teamId, String customerId, OffsetDateTime expiresAt);

  /** 更新虚拟 Key 归属（Team/Customer）或启停状态（is_active）。 */
  GatewayVirtualKey updateVirtualKey(
      String virtualKeyId, String teamId, String customerId, Boolean active);

  /** 轮换虚拟 Key 并返回新的密钥明文。 */
  GatewayVirtualKey rotateVirtualKey(String virtualKeyId);

  /** 删除网关虚拟 Key（不存在时按幂等成功处理）。 */
  void deleteVirtualKey(String virtualKeyId);

  /** 列出网关全部虚拟 Key。 */
  List<GatewayVirtualKey> listVirtualKeys();

  /** 读虚拟 Key 完整对象，供改 provider_configs 前保留其它字段。不存在返回 null。 */
  JsonNode getVirtualKey(String virtualKeyId);

  /** 全量写回虚拟 Key 的供应商放行规则。 */
  void updateVirtualKeyProviderConfigs(String virtualKeyId, JsonNode providerConfigs);

  /** 按虚拟 Key 与时间窗口查询网关调用日志。 */
  List<GatewayLogRow> listLogs(String virtualKeyId, OffsetDateTime from, OffsetDateTime to);

  /** 检查网关中是否已注册指定供应商。 */
  boolean providerExists(String provider);

  /** 确保网关中存在指定内置供应商，缺失时自动创建。 */
  void ensureProvider(String provider);

  /** 在网关创建自定义供应商。已存在时由调用方先判断。 */
  void createCustomProvider(String provider, String baseProviderType);

  /** 读供应商配置；不存在返回 null。 */
  JsonNode getProvider(String provider);

  /**
   * 写供应商级 {@code network_config.base_url}。配置了管理员账号时走管理员会话；否则用当前管理凭据。网关拒绝时抛业务异常。
   */
  void updateProviderBaseUrl(String provider, String baseUrl);

  /** 列出指定供应商下网关保存的所有密钥（掩码）。 */
  List<GatewayProviderKey> listProviderKeys(String provider);

  /** 获取单把供应商密钥详情（含原始 JSON 结构与掩码）。 */
  GatewayProviderKey getProviderKey(String provider, String keyId);

  /** 在网关创建供应商密钥，真 Key 仅在此处发往网关。 */
  GatewayProviderKey createProviderKey(
      String provider, String name, String value, List<String> models, boolean enabled, String description);

  /** 更新网关供应商密钥配置。 */
  GatewayProviderKey updateProviderKey(String provider, String keyId, JsonNode keyBody);

  /** 删除网关供应商密钥（不存在时按幂等成功处理）。 */
  void deleteProviderKey(String provider, String keyId);

  /** 让网关用这一把 Key 重新向上游读取模型列表。 */
  void refreshProviderKeyModels(String provider, String keyId);

  /** 列出该供应商、且这把 Key 能访问的模型。 */
  List<GatewayModel> listModelsForKey(String provider, String keyId);

  /** 列出网关所有供应商的可用模型目录。 */
  List<GatewayModel> listModels();

  /** 列出网关模型定价与上下文长度等明细信息。 */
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
