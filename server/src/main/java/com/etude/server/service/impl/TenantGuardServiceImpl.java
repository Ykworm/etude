package com.etude.server.service.impl;

import com.etude.server.common.BizConstants;
import com.etude.server.common.BusinessException;
import com.etude.server.common.ErrorCodes;
import com.etude.server.common.Permissions;
import com.etude.server.entity.DepartmentDO;
import com.etude.server.entity.MemberDO;
import com.etude.server.entity.TenantDO;
import com.etude.server.mapper.DepartmentMapper;
import com.etude.server.mapper.TenantMapper;
import com.etude.server.service.MemberService;
import com.etude.server.service.TenantGuardService;
import org.springframework.stereotype.Service;

@Service
public class TenantGuardServiceImpl implements TenantGuardService {

  private final MemberService memberService;
  private final TenantMapper tenantMapper;
  private final DepartmentMapper departmentMapper;

  public TenantGuardServiceImpl(
      MemberService memberService, TenantMapper tenantMapper, DepartmentMapper departmentMapper) {
    this.memberService = memberService;
    this.tenantMapper = tenantMapper;
    this.departmentMapper = departmentMapper;
  }

  /** 校验当前登录者为本企业管理员（主管理员或副管理员）。 */
  @Override
  public MemberDO requireConsoleAdmin(String tenantId) {
    MemberDO member = memberService.requireActive();
    checkTenantMember(tenantId, member);
    if (!Permissions.isTenantAdmin(member.getRole())) {
      throw new BusinessException(ErrorCodes.FORBIDDEN, 403, "无权限访问企业控制台");
    }
    return member;
  }

  /** 校验当前登录者为本企业主管理员。 */
  @Override
  public MemberDO requireOwner(String tenantId) {
    MemberDO member = memberService.requireActive();
    checkTenantMember(tenantId, member);
    if (BizConstants.ROLE_OWNER.equals(member.getRole())) {
      return member;
    }
    if (BizConstants.ROLE_DEPUTY.equals(member.getRole())) {
      throw new BusinessException(ErrorCodes.ROLE_DENIED, 403, "副管理员不能任命或撤销管理员");
    }
    throw new BusinessException(ErrorCodes.FORBIDDEN, 403, "无权限访问企业控制台");
  }

  /** 查询租户实体，不存在按 40402 抛出。 */
  @Override
  public TenantDO requireTenant(String tenantId) {
    TenantDO tenant = tenantMapper.selectById(tenantId);
    if (tenant == null) {
      throw new BusinessException(ErrorCodes.TENANT_MISMATCH, 404, "租户不存在或不属于当前登录者");
    }
    return tenant;
  }

  /** 校验企业未处于停用状态。 */
  @Override
  public void requireTenantActive(TenantDO tenant) {
    if (BizConstants.TENANT_STATUS_DISABLED.equals(tenant.getStatus())) {
      throw new BusinessException(ErrorCodes.STATUS_DENIED, 403, "企业已停用");
    }
  }

  /** 校验部门存在且属于指定租户。 */
  @Override
  public DepartmentDO requireDepartment(String tenantId, String departmentId) {
    DepartmentDO department = departmentMapper.selectById(departmentId);
    if (department == null) {
      throw new BusinessException(ErrorCodes.NOT_FOUND, 404, "部门不存在");
    }
    if (!tenantId.equals(department.getTenantId())) {
      throw new BusinessException(ErrorCodes.TENANT_MISMATCH, 404, "部门不属于本企业");
    }
    return department;
  }

  /** 校验租户存在且登录成员属于该租户。 */
  private void checkTenantMember(String tenantId, MemberDO member) {
    TenantDO tenant = tenantMapper.selectById(tenantId);
    if (tenant == null || !tenantId.equals(member.getTenantId())) {
      throw new BusinessException(ErrorCodes.TENANT_MISMATCH, 404, "租户不存在或不属于当前登录者");
    }
  }
}
