package com.etude.server.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.etude.server.common.BizConstants;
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
import com.etude.server.service.ClientSession;
import com.etude.server.service.GatewayService;
import com.etude.server.service.ProviderKeyService;
import com.etude.server.service.VirtualKeyEnsureService;
import com.etude.server.vo.ClientBootstrapVO;
import com.etude.server.vo.ModelVO;
import com.etude.server.vo.ModelVisibleVO;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ClientBootstrapServiceImplTest {

  private ClientBootstrapServiceImpl service;

  @BeforeEach
  void setUp() {
    ClientAuthService clientAuthService = mock(ClientAuthService.class);
    MemberMapper memberMapper = mock(MemberMapper.class);
    TenantMapper tenantMapper = mock(TenantMapper.class);
    DepartmentMapper departmentMapper = mock(DepartmentMapper.class);
    VirtualKeyMapper virtualKeyMapper = mock(VirtualKeyMapper.class);
    ProjectMapper projectMapper = mock(ProjectMapper.class);
    VirtualKeyEnsureService ensureService = mock(VirtualKeyEnsureService.class);
    GatewayService gatewayService = mock(GatewayService.class);
    ProviderKeyService providerKeyService = mock(ProviderKeyService.class);
    GatewayProperties gatewayProperties = new GatewayProperties();
    gatewayProperties.setBaseUrl("http://127.0.0.1:8080/");
    gatewayProperties.setPublicUrl("");

    when(clientAuthService.requireAccess("Bearer at_1", "device-1"))
        .thenReturn(new ClientSession("M-1004", "E-1001", "device-1"));
    when(clientAuthService.takeVirtualKeyPlaintext(eq("device-1"), any())).thenReturn(true);

    MemberDO member = new MemberDO();
    member.setId("M-1004");
    member.setTenantId("E-1001");
    member.setName("林知远");
    member.setAccount("lin.zhiyuan");
    member.setDeptId("D-1001");
    member.setRole("member");
    when(memberMapper.selectById("M-1004")).thenReturn(member);

    TenantDO tenant = new TenantDO();
    tenant.setId("E-1001");
    tenant.setName("星云智造");
    when(tenantMapper.selectById("E-1001")).thenReturn(tenant);

    DepartmentDO dept = new DepartmentDO();
    dept.setId("D-1001");
    dept.setTenantId("E-1001");
    dept.setName("研发部");
    when(departmentMapper.selectById("D-1001")).thenReturn(dept);

    VirtualKeyDO vk = new VirtualKeyDO();
    vk.setMemberId("M-1004");
    vk.setName("bf-E1001-M1004");
    vk.setStatus(BizConstants.VK_STATUS_ACTIVE);
    vk.setGatewayId("vk-1");
    vk.setCreatedAt(OffsetDateTime.of(2026, 9, 5, 0, 0, 0, 0, ZoneOffset.ofHours(8)));
    vk.setExpiresAt(OffsetDateTime.of(2027, 3, 5, 0, 0, 0, 0, ZoneOffset.ofHours(8)));
    when(virtualKeyMapper.selectById("M-1004")).thenReturn(vk);

    when(gatewayService.listVirtualKeys())
        .thenReturn(
            List.of(
                new GatewayService.GatewayVirtualKey(
                    "vk-1", "bf-E1001-M1004", "sk-bf-plain", true, null, null)));
    when(providerKeyService.listCoveredModels("E-1001"))
        .thenReturn(
            List.of(
                new ModelVO(
                    "deepseek-chat",
                    "deepseek-chat",
                    "deepseek",
                    "DeepSeek",
                    12.8,
                    2d,
                    8d,
                    true,
                    new ModelVisibleVO("all", List.of(), List.of()),
                    null,
                    1)));

    ClientProjectRow project = new ClientProjectRow();
    project.setId("P-2001");
    project.setName("官网改版");
    project.setProjectRole("负责人");
    project.setDeptName("研发部");
    project.setStatus("进行中");
    when(projectMapper.listClientProjects(eq("M-1004"), eq("E-1001"), any(), any()))
        .thenReturn(List.of(project));

    service =
        new ClientBootstrapServiceImpl(
            clientAuthService,
            memberMapper,
            tenantMapper,
            departmentMapper,
            virtualKeyMapper,
            projectMapper,
            ensureService,
            gatewayService,
            providerKeyService,
            gatewayProperties);
  }

  @Test
  void bootstrapReturnsGatewayVirtualKeyModelsAndProjects() {
    ClientBootstrapVO vo = service.bootstrap("Bearer at_1", "device-1", true);

    assertEquals("http://127.0.0.1:8080", vo.gatewayUrl());
    assertEquals("E-1001", vo.tenant().id());
    assertEquals("星云智造", vo.tenant().name());
    assertEquals("lin.zhiyuan", vo.member().account());
    assertEquals("研发部", vo.member().deptName());
    assertEquals("bf-E1001-M1004", vo.virtualKey().name());
    assertEquals("sk-bf-plain", vo.virtualKey().value());
    assertEquals("已开通", vo.virtualKey().status());
    assertEquals("2026-09-05", vo.virtualKey().createdAt());
    assertEquals(1, vo.models().size());
    assertEquals("deepseek-chat", vo.models().get(0).id());
    assertEquals("deepseek", vo.models().get(0).vendorId());
    assertEquals(1, vo.projects().size());
    assertEquals("P-2001", vo.projects().get(0).id());
    assertEquals("负责人", vo.projects().get(0).projectRole());
    assertEquals(0, vo.featureToggles().size());
    assertEquals(0, vo.policies().items().size());
    assertEquals("删除文件", vo.policies().fixedConfirm().get(0).name());
  }

  @Test
  void publicUrlOverridesBaseUrl() {
    GatewayProperties properties = new GatewayProperties();
    properties.setBaseUrl("http://127.0.0.1:8080");
    properties.setPublicUrl("https://gateway.example/");
    assertEquals("https://gateway.example", properties.resolvePublicUrl());
    properties.setPublicUrl("  ");
    assertEquals("http://127.0.0.1:8080", properties.resolvePublicUrl());
  }

  @Test
  void disabledVirtualKeyOmitsPlaintext() {
    ClientAuthService clientAuthService = mock(ClientAuthService.class);
    MemberMapper memberMapper = mock(MemberMapper.class);
    TenantMapper tenantMapper = mock(TenantMapper.class);
    DepartmentMapper departmentMapper = mock(DepartmentMapper.class);
    VirtualKeyMapper virtualKeyMapper = mock(VirtualKeyMapper.class);
    ProjectMapper projectMapper = mock(ProjectMapper.class);
    VirtualKeyEnsureService ensureService = mock(VirtualKeyEnsureService.class);
    GatewayService gatewayService = mock(GatewayService.class);
    ProviderKeyService providerKeyService = mock(ProviderKeyService.class);
    GatewayProperties gatewayProperties = new GatewayProperties();

    when(clientAuthService.requireAccess("Bearer at_1", "device-1"))
        .thenReturn(new ClientSession("M-1004", "E-1001", "device-1"));
    when(clientAuthService.takeVirtualKeyPlaintext(eq("device-1"), any())).thenReturn(true);
    MemberDO member = new MemberDO();
    member.setId("M-1004");
    member.setTenantId("E-1001");
    member.setName("林知远");
    member.setAccount("lin.zhiyuan");
    member.setRole("member");
    when(memberMapper.selectById("M-1004")).thenReturn(member);
    TenantDO tenant = new TenantDO();
    tenant.setId("E-1001");
    tenant.setName("星云智造");
    when(tenantMapper.selectById("E-1001")).thenReturn(tenant);
    VirtualKeyDO vk = new VirtualKeyDO();
    vk.setMemberId("M-1004");
    vk.setName("bf-E1001-M1004");
    vk.setStatus(BizConstants.VK_STATUS_DISABLED);
    vk.setGatewayId("vk-1");
    when(virtualKeyMapper.selectById("M-1004")).thenReturn(vk);
    when(gatewayService.listVirtualKeys())
        .thenReturn(
            List.of(
                new GatewayService.GatewayVirtualKey(
                    "vk-1", "bf-E1001-M1004", "sk-bf-plain", true, null, null)));
    when(providerKeyService.listCoveredModels("E-1001")).thenReturn(List.of());
    when(projectMapper.listClientProjects(eq("M-1004"), eq("E-1001"), any(), any()))
        .thenReturn(List.of());

    ClientBootstrapServiceImpl disabled =
        new ClientBootstrapServiceImpl(
            clientAuthService,
            memberMapper,
            tenantMapper,
            departmentMapper,
            virtualKeyMapper,
            projectMapper,
            ensureService,
            gatewayService,
            providerKeyService,
            gatewayProperties);

    ClientBootstrapVO vo = disabled.bootstrap("Bearer at_1", "device-1", false);
    assertEquals("已停用", vo.virtualKey().status());
    assertNull(vo.virtualKey().value());
  }

  @Test
  void laterBootstrapOmitsVirtualKeyPlaintext() {
    ClientAuthService clientAuthService = mock(ClientAuthService.class);
    MemberMapper memberMapper = mock(MemberMapper.class);
    TenantMapper tenantMapper = mock(TenantMapper.class);
    DepartmentMapper departmentMapper = mock(DepartmentMapper.class);
    VirtualKeyMapper virtualKeyMapper = mock(VirtualKeyMapper.class);
    ProjectMapper projectMapper = mock(ProjectMapper.class);
    VirtualKeyEnsureService ensureService = mock(VirtualKeyEnsureService.class);
    GatewayService gatewayService = mock(GatewayService.class);
    ProviderKeyService providerKeyService = mock(ProviderKeyService.class);
    GatewayProperties gatewayProperties = new GatewayProperties();

    when(clientAuthService.requireAccess("Bearer at_1", "device-1"))
        .thenReturn(new ClientSession("M-1004", "E-1001", "device-1"));
    when(clientAuthService.takeVirtualKeyPlaintext(eq("device-1"), any())).thenReturn(false);
    MemberDO member = new MemberDO();
    member.setId("M-1004");
    member.setTenantId("E-1001");
    member.setName("林知远");
    member.setAccount("lin.zhiyuan");
    member.setRole("member");
    when(memberMapper.selectById("M-1004")).thenReturn(member);
    TenantDO tenant = new TenantDO();
    tenant.setId("E-1001");
    tenant.setName("星云智造");
    when(tenantMapper.selectById("E-1001")).thenReturn(tenant);
    VirtualKeyDO vk = new VirtualKeyDO();
    vk.setMemberId("M-1004");
    vk.setName("bf-E1001-M1004");
    vk.setStatus(BizConstants.VK_STATUS_ACTIVE);
    vk.setGatewayId("vk-1");
    when(virtualKeyMapper.selectById("M-1004")).thenReturn(vk);
    when(gatewayService.listVirtualKeys())
        .thenReturn(
            List.of(
                new GatewayService.GatewayVirtualKey(
                    "vk-1", "bf-E1001-M1004", "sk-bf-plain", true, null, null)));
    when(providerKeyService.listCoveredModels("E-1001")).thenReturn(List.of());
    when(projectMapper.listClientProjects(eq("M-1004"), eq("E-1001"), any(), any()))
        .thenReturn(List.of());

    ClientBootstrapServiceImpl later =
        new ClientBootstrapServiceImpl(
            clientAuthService,
            memberMapper,
            tenantMapper,
            departmentMapper,
            virtualKeyMapper,
            projectMapper,
            ensureService,
            gatewayService,
            providerKeyService,
            gatewayProperties);

    ClientBootstrapVO vo = later.bootstrap("Bearer at_1", "device-1", true);
    assertEquals("bf-E1001-M1004", vo.virtualKey().name());
    assertNull(vo.virtualKey().value());
  }
}
