package com.tako.server.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.tako.server.common.BizConstants;
import com.tako.server.common.BusinessException;
import com.tako.server.common.ErrorCodes;
import com.tako.server.entity.MemberDO;
import com.tako.server.entity.TenantDO;
import com.tako.server.mapper.DepartmentMapper;
import com.tako.server.mapper.MemberMapper;
import com.tako.server.mapper.VirtualKeyMapper;
import com.tako.server.service.GatewayEntityService;
import com.tako.server.service.GatewayService;
import com.tako.server.service.IdempotencyService;
import com.tako.server.service.ProviderAccessSyncService;
import com.tako.server.service.TenantGuardService;
import com.tako.server.service.impl.member.MemberImportHandler;
import com.tako.server.service.impl.member.MemberQueryHandler;
import com.tako.server.service.impl.member.MemberSupport;
import com.tako.server.service.impl.member.TenantAdminHandler;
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
