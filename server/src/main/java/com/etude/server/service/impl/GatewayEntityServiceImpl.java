package com.etude.server.service.impl;

import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.etude.server.common.BusinessException;
import com.etude.server.common.ErrorCodes;
import com.etude.server.entity.DepartmentDO;
import com.etude.server.entity.TenantDO;
import com.etude.server.mapper.DepartmentMapper;
import com.etude.server.mapper.TenantMapper;
import com.etude.server.service.GatewayEntityService;
import com.etude.server.service.GatewayService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** 网关治理实体的本地映射：已有网关 id 直接用；没有就按名字 / 企业名懒建并回写映射。 */
@Service
public class GatewayEntityServiceImpl implements GatewayEntityService {

  private static final Logger log = LoggerFactory.getLogger(GatewayEntityServiceImpl.class);

  private final GatewayService gatewayService;
  private final TenantMapper tenantMapper;
  private final DepartmentMapper departmentMapper;

  public GatewayEntityServiceImpl(
      GatewayService gatewayService, TenantMapper tenantMapper, DepartmentMapper departmentMapper) {
    this.gatewayService = gatewayService;
    this.tenantMapper = tenantMapper;
    this.departmentMapper = departmentMapper;
  }

  /** 检查企业网关 Customer 映射，缺失时按需创建并回写本地。 */
  @Override
  public String ensureCustomerId(TenantDO tenant) {
    if (tenant.getGatewayCustomerId() != null && !tenant.getGatewayCustomerId().isBlank()) {
      return tenant.getGatewayCustomerId();
    }
    String name = tenant.getName() == null || tenant.getName().isBlank() ? tenant.getId() : tenant.getName();
    GatewayService.GatewayCustomer customer = gatewayService.createCustomer(name);
    try {
      tenantMapper.update(
          null,
          new UpdateWrapper<TenantDO>()
              .eq("id", tenant.getId())
              .set("gateway_customer_id", customer.id()));
    } catch (RuntimeException e) {
      try {
        gatewayService.deleteCustomer(customer.id());
      } catch (RuntimeException ignored) {
        log.warn("gateway customer cleanup failed: {}", customer.id());
      }
      throw e;
    }
    tenant.setGatewayCustomerId(customer.id());
    return customer.id();
  }

  /** 检查部门网关 Team 映射，缺失时按需创建并回写本地。 */
  @Override
  public String ensureTeamId(DepartmentDO department) {
    if (department.getGatewayTeamId() != null && !department.getGatewayTeamId().isBlank()) {
      return department.getGatewayTeamId();
    }
    TenantDO tenant = tenantMapper.selectById(department.getTenantId());
    if (tenant == null) {
      throw new BusinessException(ErrorCodes.TENANT_MISMATCH, 404, "租户不存在或不属于当前登录者");
    }
    String customerId = ensureCustomerId(tenant);
    GatewayService.GatewayTeam team = gatewayService.createTeam(department.getName(), customerId);
    try {
      departmentMapper.update(
          null,
          new UpdateWrapper<DepartmentDO>()
              .eq("id", department.getId())
              .set("gateway_team_id", team.id()));
    } catch (RuntimeException e) {
      try {
        gatewayService.deleteTeam(team.id());
      } catch (RuntimeException ignored) {
        log.warn("gateway team cleanup failed: {}", team.id());
      }
      throw e;
    }
    department.setGatewayTeamId(team.id());
    return team.id();
  }

  /** 在网关虚拟 Key 列表中按名称精确匹配对应记录。 */
  @Override
  public GatewayService.GatewayVirtualKey findGatewayVirtualKeyByName(String name) {
    for (GatewayService.GatewayVirtualKey key : gatewayService.listVirtualKeys()) {
      if (name.equals(key.name())) {
        return key;
      }
    }
    return null;
  }
}
