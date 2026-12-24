package com.etude.server.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.etude.server.common.BizConstants;
import com.etude.server.common.BusinessException;
import com.etude.server.common.ErrorCodes;
import com.etude.server.entity.MemberDO;
import com.etude.server.entity.TenantDO;
import com.etude.server.mapper.DepartmentMapper;
import com.etude.server.mapper.MemberMapper;
import com.etude.server.mapper.VirtualKeyMapper;
import com.etude.server.service.GatewayEntityService;
import com.etude.server.service.GatewayService;
import com.etude.server.service.IdempotencyService;
import com.etude.server.service.ProviderAccessSyncService;
import com.etude.server.service.TenantGuardService;
import com.etude.server.service.impl.member.MemberImportHandler;
import com.etude.server.service.impl.member.MemberQueryHandler;
import com.etude.server.service.impl.member.MemberSupport;
import com.etude.server.service.impl.member.TenantAdminHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

class MemberAdminServiceImplTest {

  private TenantGuardService guard;
  private MemberSupport support;
  private MemberAdminServiceImpl service;

  @BeforeEach
  void setUp() {
    guard = mock(TenantGuardService.class);
    support = mock(MemberSupport.class);
    IdempotencyService idempotencyService = new IdempotencyServiceImpl();
    service =
        new MemberAdminServiceImpl(
            guard,
            mock(MemberMapper.class),
            mock(DepartmentMapper.class),
            mock(VirtualKeyMapper.class),
            mock(GatewayService.class),
            mock(GatewayEntityService.class),
            mock(PasswordEncoder.class),
            mock(TransactionTemplate.class),
            idempotencyService,
            mock(ProviderAccessSyncService.class),
            support,
            mock(MemberQueryHandler.class),
            mock(MemberImportHandler.class),
            mock(TenantAdminHandler.class));
  }

  @Test
  void deputyCannotDeactivateAnotherDeputy() {
    MemberDO actingDeputy = new MemberDO();
    actingDeputy.setId("M-1");
    actingDeputy.setRole(BizConstants.ROLE_DEPUTY);
    actingDeputy.setTenantId("E-1001");

    MemberDO targetDeputy = new MemberDO();
    targetDeputy.setId("M-2");
    targetDeputy.setRole(BizConstants.ROLE_DEPUTY);
    targetDeputy.setStatus(BizConstants.MEMBER_STATUS_ACTIVE);

    TenantDO tenant = new TenantDO();
    tenant.setId("E-1001");
    tenant.setStatus(BizConstants.TENANT_STATUS_ACTIVE);

    when(guard.requireConsoleAdmin("E-1001")).thenReturn(actingDeputy);
    when(guard.requireTenant("E-1001")).thenReturn(tenant);
    when(support.requireMember("E-1001", "M-2")).thenReturn(targetDeputy);

    BusinessException ex =
        assertThrows(
            BusinessException.class,
            () -> service.deactivateMember("E-1001", "M-2", null));
    assertEquals(ErrorCodes.ROLE_DENIED, ex.getCode());
    assertEquals(403, ex.getHttpStatus());
  }
}
