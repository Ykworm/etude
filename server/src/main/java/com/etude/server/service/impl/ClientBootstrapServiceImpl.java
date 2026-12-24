package com.etude.server.service.impl;

import com.etude.server.common.BizConstants;
import com.etude.server.common.BusinessException;
import com.etude.server.common.DateTimes;
import com.etude.server.common.ErrorCodes;
import com.etude.server.config.GatewayProperties;
import com.etude.server.entity.ClientProjectRow;
import com.etude.server.entity.DepartmentDO;
import com.etude.server.entity.MemberDO;
import com.etude.server.entity.TenantDO;
import com.etude.server.entity.VirtualKeyDO;
import com.etude.server.mapper.DepartmentMapper;
import com.etude.server.mapper.MemberMapper;
import com.etude.server.mapper.ProjectMapper;
import com.etude.server.mapper.TenantMapper;
import com.etude.server.mapper.VirtualKeyMapper;
import com.etude.server.service.ClientAuthService;
import com.etude.server.service.ClientBootstrapService;
import com.etude.server.service.ClientSession;
import com.etude.server.service.GatewayService;
import com.etude.server.service.ProviderKeyService;
import com.etude.server.service.VirtualKeyEnsureService;
import com.etude.server.vo.ClientBootstrapVO;
import com.etude.server.vo.ModelVO;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/** 组装客户端 bootstrap：身份来自访问令牌，虚拟 Key 明文从网关现读。 */
@Service
public class ClientBootstrapServiceImpl implements ClientBootstrapService {

  private final ClientAuthService clientAuthService;
  private final MemberMapper memberMapper;
  private final TenantMapper tenantMapper;
  private final DepartmentMapper departmentMapper;
  private final VirtualKeyMapper virtualKeyMapper;
  private final ProjectMapper projectMapper;
  private final VirtualKeyEnsureService ensureService;
  private final GatewayService gatewayService;
  private final ProviderKeyService providerKeyService;
  private final GatewayProperties gatewayProperties;

  public ClientBootstrapServiceImpl(
      ClientAuthService clientAuthService,
      MemberMapper memberMapper,
      TenantMapper tenantMapper,
      DepartmentMapper departmentMapper,
      VirtualKeyMapper virtualKeyMapper,
      ProjectMapper projectMapper,
      VirtualKeyEnsureService ensureService,
      GatewayService gatewayService,
      ProviderKeyService providerKeyService,
      GatewayProperties gatewayProperties) {
    this.clientAuthService = clientAuthService;
    this.memberMapper = memberMapper;
    this.tenantMapper = tenantMapper;
    this.departmentMapper = departmentMapper;
    this.virtualKeyMapper = virtualKeyMapper;
    this.projectMapper = projectMapper;
    this.ensureService = ensureService;
    this.gatewayService = gatewayService;
    this.providerKeyService = providerKeyService;
    this.gatewayProperties = gatewayProperties;
  }

  /** 校验客户端会话后组装完整配置快照。 */
  @Override
  public ClientBootstrapVO bootstrap(String authorization, String deviceId, Boolean full) {
    ClientSession session = clientAuthService.requireAccess(authorization, deviceId);
    MemberDO member = memberMapper.selectById(session.memberId());
    TenantDO tenant = tenantMapper.selectById(session.tenantId());
    if (member == null || tenant == null) {
      throw new BusinessException(ErrorCodes.UNAUTHORIZED, 401, "未登录或令牌失效");
    }
    String deptName = null;
    if (member.getDeptId() != null && !member.getDeptId().isBlank()) {
      DepartmentDO dept = departmentMapper.selectById(member.getDeptId());
      if (dept != null && tenant.getId().equals(dept.getTenantId())) {
        deptName = dept.getName();
      }
    }
    ensureService.ensureTenant(tenant.getId());
    return new ClientBootstrapVO(
        gatewayProperties.resolvePublicUrl(),
        new ClientBootstrapVO.Tenant(tenant.getId(), tenant.getName()),
        new ClientBootstrapVO.Member(
            member.getId(),
            member.getName(),
            member.getAccount(),
            member.getDeptId(),
            deptName,
            member.getRole()),
        virtualKeyOf(member, session.deviceId()),
        defaultPolicies(),
        List.of(),
        modelsOf(tenant.getId()),
        projectsOf(session),
        DateTimes.formatDateTime(DateTimes.now()));
  }

  private ClientBootstrapVO.VirtualKey virtualKeyOf(MemberDO member, String deviceId) {
    VirtualKeyDO vk = virtualKeyMapper.selectById(member.getId());
    String name =
        vk != null && vk.getName() != null && !vk.getName().isBlank()
            ? vk.getName()
            : VirtualKeyEnsureServiceImpl.virtualKeyName(member.getTenantId(), member.getId());
    String status =
        vk == null || vk.getStatus() == null || vk.getStatus().isBlank()
            ? BizConstants.VK_STATUS_DISABLED
            : vk.getStatus();
    GatewayService.GatewayVirtualKey gateway = findGatewayKey(vk, name);
    String value = null;
    if (gateway != null
        && BizConstants.VK_STATUS_ACTIVE.equals(status)
        && gateway.value() != null
        && !gateway.value().isBlank()
        && clientAuthService.takeVirtualKeyPlaintext(
            deviceId, vk == null ? null : vk.getRotatedAt())) {
      value = gateway.value();
    }
    return new ClientBootstrapVO.VirtualKey(
        name,
        value,
        status,
        vk == null ? null : DateTimes.formatDate(vk.getCreatedAt()),
        vk == null ? null : DateTimes.formatDate(vk.getExpiresAt()),
        vk == null ? null : DateTimes.formatDate(vk.getRotatedAt()));
  }

  private GatewayService.GatewayVirtualKey findGatewayKey(VirtualKeyDO vk, String name) {
    Map<String, GatewayService.GatewayVirtualKey> byId = new HashMap<>();
    Map<String, GatewayService.GatewayVirtualKey> byName = new HashMap<>();
    for (GatewayService.GatewayVirtualKey key : gatewayService.listVirtualKeys()) {
      if (key.id() != null && !key.id().isBlank()) {
        byId.put(key.id(), key);
      }
      if (key.name() != null && !key.name().isBlank()) {
        byName.put(key.name(), key);
      }
    }
    if (vk != null && vk.getGatewayId() != null && !vk.getGatewayId().isBlank()) {
      GatewayService.GatewayVirtualKey byGatewayId = byId.get(vk.getGatewayId());
      if (byGatewayId != null) {
        return byGatewayId;
      }
    }
    return byName.get(name);
  }

  private List<ClientBootstrapVO.Model> modelsOf(String tenantId) {
    List<ClientBootstrapVO.Model> models = new ArrayList<>();
    for (ModelVO model : providerKeyService.listCoveredModels(tenantId)) {
      models.add(
          new ClientBootstrapVO.Model(
              model.id(),
              model.name(),
              model.vendorId(),
              model.contextLen(),
              model.priceIn(),
              model.priceOut()));
    }
    return models;
  }

  private List<ClientBootstrapVO.Project> projectsOf(ClientSession session) {
    List<ClientBootstrapVO.Project> projects = new ArrayList<>();
    for (ClientProjectRow row :
        projectMapper.listClientProjects(session.memberId(), session.tenantId(), null, null)) {
      projects.add(
          new ClientBootstrapVO.Project(
              row.getId(),
              row.getName(),
              row.getProjectRole(),
              row.getDeptName() == null || row.getDeptName().isBlank() ? null : row.getDeptName(),
              row.getStatus()));
    }
    return projects;
  }

  private static ClientBootstrapVO.Policies defaultPolicies() {
    return new ClientBootstrapVO.Policies(
        List.of(
            new ClientBootstrapVO.FixedItem(
                BizConstants.CLIENT_POLICY_CONFIRM_DELETE_FILE,
                BizConstants.CLIENT_POLICY_CONFIRM_DELETE_FILE_DETAIL)),
        List.of(
            new ClientBootstrapVO.FixedItem(
                BizConstants.CLIENT_POLICY_DENY_CREDENTIALS,
                BizConstants.CLIENT_POLICY_DENY_CREDENTIALS_DETAIL)),
        List.of(),
        BizConstants.CLIENT_POLICY_RULES);
  }
}
