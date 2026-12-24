package com.etude.server.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.etude.server.common.BizConstants;
import com.etude.server.common.DateTimes;
import com.etude.server.entity.DepartmentDO;
import com.etude.server.entity.MemberDO;
import com.etude.server.entity.TenantDO;
import com.etude.server.entity.VirtualKeyDO;
import com.etude.server.mapper.DepartmentMapper;
import com.etude.server.mapper.MemberMapper;
import com.etude.server.mapper.TenantMapper;
import com.etude.server.mapper.VirtualKeyMapper;
import com.etude.server.service.GatewayEntityService;
import com.etude.server.service.GatewayService;
import com.etude.server.service.ProviderAccessSyncService;
import com.etude.server.service.VirtualKeyEnsureService;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

/** 种子数据和历史成员的虚拟 Key 可能只在本地有记录；启动和控制台读取时补到网关。 */
@Service
public class VirtualKeyEnsureServiceImpl implements VirtualKeyEnsureService {

  private static final Logger log = LoggerFactory.getLogger(VirtualKeyEnsureServiceImpl.class);

  private final TenantMapper tenantMapper;
  private final MemberMapper memberMapper;
  private final DepartmentMapper departmentMapper;
  private final VirtualKeyMapper virtualKeyMapper;
  private final GatewayService gatewayService;
  private final GatewayEntityService gatewayEntityService;
  private final ProviderAccessSyncService providerAccessSyncService;

  public VirtualKeyEnsureServiceImpl(
      TenantMapper tenantMapper,
      MemberMapper memberMapper,
      DepartmentMapper departmentMapper,
      VirtualKeyMapper virtualKeyMapper,
      GatewayService gatewayService,
      GatewayEntityService gatewayEntityService,
      ProviderAccessSyncService providerAccessSyncService) {
    this.tenantMapper = tenantMapper;
    this.memberMapper = memberMapper;
    this.departmentMapper = departmentMapper;
    this.virtualKeyMapper = virtualKeyMapper;
    this.gatewayService = gatewayService;
    this.gatewayEntityService = gatewayEntityService;
    this.providerAccessSyncService = providerAccessSyncService;
  }

  /** 应用启动就绪后执行全租户虚拟 Key 补齐。 */
  @EventListener(ApplicationReadyEvent.class)
  public void onReady() {
    try {
      ensureAllTenants();
    } catch (RuntimeException e) {
      log.warn("virtual key backfill skipped: {}", e.getMessage());
    }
  }

  /** 遍历所有租户补齐正常成员的网关虚拟 Key。 */
  @Override
  public void ensureAllTenants() {
    List<TenantDO> tenants =
        tenantMapper.selectList(new QueryWrapper<TenantDO>().select("id, name, status, gateway_customer_id"));
    for (TenantDO tenant : tenants) {
      try {
        ensureTenant(tenant.getId());
      } catch (RuntimeException e) {
        log.warn("virtual key backfill failed: tenant={} ({})", tenant.getId(), e.getMessage());
      }
    }
  }

  /** 补齐指定租户下所有正常成员的网关虚拟 Key。 */
  @Override
  public void ensureTenant(String tenantId) {
    TenantDO tenant = tenantMapper.selectById(tenantId);
    if (tenant == null) {
      return;
    }
    Map<String, GatewayService.GatewayVirtualKey> byName = indexByName();
    Map<String, GatewayService.GatewayVirtualKey> byId = indexById(byName);
    List<MemberDO> members =
        memberMapper.selectList(
            new QueryWrapper<MemberDO>()
                .select("id, tenant_id, dept_id, status")
                .eq("tenant_id", tenantId)
                .eq("status", BizConstants.MEMBER_STATUS_ACTIVE));
    for (MemberDO member : members) {
      ensureMember(tenant, member, byName, byId);
    }
  }

  /** 为单个正常成员检查或创建网关虚拟 Key，并下发供应商放行规则。 */
  private void ensureMember(
      TenantDO tenant,
      MemberDO member,
      Map<String, GatewayService.GatewayVirtualKey> byName,
      Map<String, GatewayService.GatewayVirtualKey> byId) {
    VirtualKeyDO vk = virtualKeyMapper.selectById(member.getId());
    if (vk != null && BizConstants.VK_STATUS_DISABLED.equals(vk.getStatus())) {
      return;
    }
    String name =
        vk != null && vk.getName() != null && !vk.getName().isBlank()
            ? vk.getName()
            : virtualKeyName(tenant.getId(), member.getId());
    GatewayService.GatewayVirtualKey existing = null;
    if (vk != null && vk.getGatewayId() != null && !vk.getGatewayId().isBlank()) {
      existing = byId.get(vk.getGatewayId());
    }
    if (existing == null) {
      existing = byName.get(name);
    }
    if (existing != null) {
      bindLocal(member, vk, name, existing.id());
      providerAccessSyncService.applyToVirtualKey(tenant.getId(), existing.id());
      return;
    }
    OffsetDateTime now = DateTimes.now();
    OffsetDateTime expires =
        vk != null && vk.getExpiresAt() != null
            ? vk.getExpiresAt()
            : now.plusMonths(BizConstants.VIRTUAL_KEY_VALID_MONTHS);
    String teamId = null;
    String customerId = null;
    if (member.getDeptId() != null && !member.getDeptId().isBlank()) {
      DepartmentDO dept = departmentMapper.selectById(member.getDeptId());
      if (dept != null && tenant.getId().equals(dept.getTenantId())) {
        teamId = gatewayEntityService.ensureTeamId(dept);
      } else {
        customerId = gatewayEntityService.ensureCustomerId(tenant);
      }
    } else {
      customerId = gatewayEntityService.ensureCustomerId(tenant);
    }
    GatewayService.GatewayVirtualKey created =
        gatewayService.createVirtualKey(name, teamId, customerId, expires);
    byName.put(name, created);
    byId.put(created.id(), created);
    bindLocal(member, vk, name, created.id());
    providerAccessSyncService.applyToVirtualKey(tenant.getId(), created.id());
  }

  /** 将网关虚拟 Key ID 与状态回写到本地 virtual_key 表。 */
  private void bindLocal(MemberDO member, VirtualKeyDO vk, String name, String gatewayId) {
    if (vk == null) {
      OffsetDateTime now = DateTimes.now();
      VirtualKeyDO row = new VirtualKeyDO();
      row.setMemberId(member.getId());
      row.setTenantId(member.getTenantId());
      row.setName(name);
      row.setStatus(BizConstants.VK_STATUS_ACTIVE);
      row.setGatewayId(gatewayId);
      row.setCreatedAt(now);
      row.setExpiresAt(now.plusMonths(BizConstants.VIRTUAL_KEY_VALID_MONTHS));
      virtualKeyMapper.insert(row);
      return;
    }
    if (gatewayId.equals(vk.getGatewayId())
        && BizConstants.VK_STATUS_ACTIVE.equals(vk.getStatus())) {
      return;
    }
    virtualKeyMapper.update(
        null,
        new UpdateWrapper<VirtualKeyDO>()
            .eq("member_id", member.getId())
            .set("name", name)
            .set("status", BizConstants.VK_STATUS_ACTIVE)
            .set("gateway_id", gatewayId));
  }

  private Map<String, GatewayService.GatewayVirtualKey> indexByName() {
    Map<String, GatewayService.GatewayVirtualKey> byName = new HashMap<>();
    for (GatewayService.GatewayVirtualKey key : gatewayService.listVirtualKeys()) {
      if (key.name() != null && !key.name().isBlank()) {
        byName.put(key.name(), key);
      }
    }
    return byName;
  }

  private static Map<String, GatewayService.GatewayVirtualKey> indexById(
      Map<String, GatewayService.GatewayVirtualKey> byName) {
    Map<String, GatewayService.GatewayVirtualKey> byId = new HashMap<>();
    for (GatewayService.GatewayVirtualKey key : byName.values()) {
      if (key.id() != null && !key.id().isBlank()) {
        byId.put(key.id(), key);
      }
    }
    return byId;
  }

  /** 生成标准虚拟 Key 名称（如 bf-E1001-M1004）。 */
  static String virtualKeyName(String tenantId, String memberId) {
    return BizConstants.VIRTUAL_KEY_PREFIX
        + tenantId.replace("-", "")
        + "-"
        + memberId.replace("-", "");
  }
}
