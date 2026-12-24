package com.tako.server.service;

import com.tako.server.entity.DepartmentDO;
import com.tako.server.entity.MemberDO;
import com.tako.server.entity.TenantDO;

/** 企业控制台权限与租户归属校验。 */
public interface TenantGuardService {

  /** 当前登录者必须是本企业的 owner 或 deputy；member 40301，跨租户 40402。 */
  MemberDO requireConsoleAdmin(String tenantId);

  /** 仅 owner；deputy 返回 40302，member 返回 40301。 */
  MemberDO requireOwner(String tenantId);

  TenantDO requireTenant(String tenantId);

  void requireTenantActive(TenantDO tenant);

  DepartmentDO requireDepartment(String tenantId, String departmentId);
}
