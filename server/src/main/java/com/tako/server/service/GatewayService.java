package com.tako.server.service;

import java.time.OffsetDateTime;
import java.util.List;

/** 模型网关（Bifrost）管理接口客户端。凭据只在服务端使用。 */
public interface GatewayService {

  GatewayCustomer createCustomer(String name);

  GatewayCustomer updateCustomer(String customerId, String name);

  List<GatewayCustomer> listCustomers();

  void deleteCustomer(String customerId);

  GatewayTeam createTeam(String name, String customerId);

  GatewayTeam updateTeam(String teamId, String name, Long tokenMaxLimit);

  GatewayTeam getTeam(String teamId);

  void deleteTeam(String teamId);

  GatewayVirtualKey createVirtualKey(
      String name, String teamId, String customerId, OffsetDateTime expiresAt);

  GatewayVirtualKey updateVirtualKey(
      String virtualKeyId, String teamId, String customerId, Boolean active);

  GatewayVirtualKey rotateVirtualKey(String virtualKeyId);

  void deleteVirtualKey(String virtualKeyId);

  List<GatewayVirtualKey> listVirtualKeys();

  List<GatewayLogRow> listLogs(String virtualKeyId, OffsetDateTime from, OffsetDateTime to);

  record GatewayCustomer(String id, String name) {}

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
}
