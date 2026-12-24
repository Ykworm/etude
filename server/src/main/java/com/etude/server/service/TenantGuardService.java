package com.etude.server.service;

import com.etude.server.entity.DepartmentDO;
import com.etude.server.entity.MemberDO;
import com.etude.server.entity.TenantDO;

/** 企业控制台权限与租户归属校验。 */
public interface TenantGuardService {

  /** 当前登录者必须是本企业的 owner 或 deputy；member 40301，跨租户 40402。 */
  MemberDO requireConsoleAdmin(String tenantId);

  /** 仅 owner；deputy 返回 40302，member 返回 40301。 */
  MemberDO requireOwner(String tenantId);

  /** 查询租户实体，不存在时返回 40402（对外统一按跨租户/不存在处理）。 */
  TenantDO requireTenant(String tenantId);

  /** 校验企业状态未停用，已停用抛出 40303。 */
  void requireTenantActive(TenantDO tenant);

  /** 查询并校验部门属于指定企业，否则抛出 40401 / 40402。 */
  DepartmentDO requireDepartment(String tenantId, String departmentId);
}
