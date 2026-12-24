package com.tako.server.service;

import com.tako.server.entity.DepartmentDO;
import com.tako.server.entity.TenantDO;

/** IAM 实体到网关治理实体（Customer / Team / 虚拟 Key）的映射与懒建。 */
public interface GatewayEntityService {

  String ensureCustomerId(TenantDO tenant);

  String ensureTeamId(DepartmentDO department);

  GatewayService.GatewayVirtualKey findGatewayVirtualKeyByName(String name);
}
