package com.etude.server.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.context.SaTokenContextForThreadLocal;
import cn.dev33.satoken.context.mock.SaTokenContextMockUtil;
import cn.dev33.satoken.stp.StpUtil;
import com.etude.server.common.BizConstants;
import com.etude.server.common.BusinessException;
import com.etude.server.common.ErrorCodes;
import com.etude.server.dto.LoginRequest;
import com.etude.server.dto.RefreshRequest;
import com.etude.server.entity.MemberDO;
import com.etude.server.entity.TenantDO;
import com.etude.server.mapper.LoginMethodMapper;
import com.etude.server.mapper.MemberMapper;
import com.etude.server.mapper.TenantMapper;
import com.etude.server.service.MemberService;
import com.etude.server.vo.LoginVO;
import com.etude.server.vo.RefreshVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

class AuthServiceImplTest {

  private MemberDO member;
  private TenantDO tenant;
  private AuthServiceImpl service;

  @BeforeEach
  void setUp() {
    SaManager.setSaTokenContext(new SaTokenContextForThreadLocal());
    SaTokenContextMockUtil.setMockContext();

    MemberService memberService = mock(MemberService.class);
    MemberMapper memberMapper = mock(MemberMapper.class);
    TenantMapper tenantMapper = mock(TenantMapper.class);
    LoginMethodMapper loginMethodMapper = mock(LoginMethodMapper.class);
    PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);

    member = new MemberDO();
    member.setId("M-1004");
    member.setTenantId("E-1001");
    member.setName("林知远");
    member.setRole("member");
    member.setDeptId("D-1001");
    member.setSource("manual");
    member.setStatus(BizConstants.MEMBER_STATUS_ACTIVE);
    member.setPasswordHash("hash");

    tenant = new TenantDO();
    tenant.setId("E-1001");
    tenant.setStatus(BizConstants.TENANT_STATUS_ACTIVE);

    when(memberService.getByAccountOrEmail("lin.zhiyuan")).thenReturn(member);
    when(memberMapper.selectById("M-1004")).thenReturn(member);
    when(memberMapper.update(any(), any())).thenReturn(1);
    when(tenantMapper.selectById("E-1001")).thenReturn(tenant);
    when(loginMethodMapper.selectOne("E-1001", BizConstants.METHOD_PASSWORD)).thenReturn(null);
    when(passwordEncoder.matches(anyString(), anyString())).thenReturn(true);

    service =
        new AuthServiceImpl(
            memberService, memberMapper, tenantMapper, loginMethodMapper, passwordEncoder);
  }

  @AfterEach
  void tearDown() {
    try {
      StpUtil.logout();
    } catch (RuntimeException ignored) {
      // 测试线程可能尚未登录。
    }
    SaTokenContextMockUtil.clearContext();
  }

  @Test
  void loginIssuesStoredRefreshToken() {
    LoginVO login = service.login(loginRequest());

    assertTrue(login.refreshToken().startsWith(BizConstants.WEB_REFRESH_TOKEN_PREFIX));
    assertEquals(BizConstants.WEB_ACCESS_TOKEN_TTL_SECONDS, login.expiresIn());
    assertEquals("M-1004", login.user().id());
  }

  @Test
  void refreshRotatesTokensAndRejectsReuse() {
    LoginVO login = service.login(loginRequest());

    RefreshVO refreshed = service.refresh(refreshRequest(login.refreshToken()));

    assertNotEquals(login.accessToken(), refreshed.accessToken());
    assertNotEquals(login.refreshToken(), refreshed.refreshToken());
    assertEquals(BizConstants.WEB_ACCESS_TOKEN_TTL_SECONDS, refreshed.expiresIn());
    assertEquals(
        ErrorCodes.UNAUTHORIZED,
        assertThrows(
                BusinessException.class, () -> service.refresh(refreshRequest(login.refreshToken())))
            .getCode());
  }

  @Test
  void refreshRejectsDisabledMember() {
    LoginVO login = service.login(loginRequest());
    member.setStatus(BizConstants.MEMBER_STATUS_DISABLED);

    BusinessException ex =
        assertThrows(
            BusinessException.class, () -> service.refresh(refreshRequest(login.refreshToken())));
    assertEquals(ErrorCodes.STATUS_DENIED, ex.getCode());
  }

  @Test
  void logoutRevokesRefreshToken() {
    LoginVO login = service.login(loginRequest());
    service.logout();

    BusinessException ex =
        assertThrows(
            BusinessException.class, () -> service.refresh(refreshRequest(login.refreshToken())));
    assertEquals(ErrorCodes.UNAUTHORIZED, ex.getCode());
  }

  private LoginRequest loginRequest() {
    LoginRequest request = new LoginRequest();
    request.setAccount("lin.zhiyuan");
    request.setPassword("etude1234");
    return request;
  }

  private RefreshRequest refreshRequest(String refreshToken) {
    RefreshRequest request = new RefreshRequest();
    request.setRefreshToken(refreshToken);
    return request;
  }
}
