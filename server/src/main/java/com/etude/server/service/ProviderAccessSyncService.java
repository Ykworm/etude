package com.etude.server.service;

import java.util.List;

/** 把本企业启用中的供应商密钥重算到成员虚拟 Key 的 provider_configs。 */
public interface ProviderAccessSyncService {

  /** 重算并下发本企业全部正常成员。失败的成员编号放进返回列表。 */
  List<String> syncTenant(String tenantId);

  /** 给刚创建或重建的虚拟 Key 写入当前企业的放行规则。 */
  void applyToVirtualKey(String tenantId, String virtualKeyId);
}
