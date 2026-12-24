package com.etude.server.service;

import com.etude.server.entity.DepartmentDO;
import com.etude.server.entity.TenantDO;

/** IAM 实体到网关治理实体（Customer / Team / 虚拟 Key）的映射与懒建。 */
public interface GatewayEntityService {

  /** 确保企业已关联网关 Customer，若尚未创建则按需创建并回写映射。 */
  String ensureCustomerId(TenantDO tenant);

  /** 确保部门已关联网关 Team，若尚未创建则按需创建并回写映射。 */
  String ensureTeamId(DepartmentDO department);

  /** 按虚拟 Key 名称（如 bf-E1001-M1004）在网关中反查虚拟 Key。 */
  GatewayService.GatewayVirtualKey findGatewayVirtualKeyByName(String name);
}
