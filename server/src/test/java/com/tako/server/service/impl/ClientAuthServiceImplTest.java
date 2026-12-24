package com.tako.server.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.tako.server.common.BizConstants;
import com.tako.server.common.BusinessException;
import com.tako.server.common.ErrorCodes;
import com.tako.server.dto.ClientAuthorizeRequest;
import com.tako.server.entity.MemberDO;
import com.tako.server.service.MemberService;
import com.tako.server.vo.ClientAuthorizeVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ClientAuthServiceImplTest {

  private ClientAuthServiceImpl service;

  @BeforeEach
  void setUp() {
    MemberService memberService = mock(MemberService.class);
    MemberDO member = new MemberDO();
    member.setId("M-1004");
    member.setTenantId("E-1001");
    when(memberService.requireActive()).thenReturn(member);
    service = new ClientAuthServiceImpl(memberService);
  }

  @Test
  void authorizesLoopbackRedirectAndReturnsOneTimeCode() {
    ClientAuthorizeRequest request = request("device-1", "http://127.0.0.1:53682/callback");

    ClientAuthorizeVO first = service.authorize(request);
    ClientAuthorizeVO second = service.authorize(request);

    assertTrue(first.code().startsWith(BizConstants.CLIENT_AUTH_CODE_PREFIX));
    assertEquals(BizConstants.CLIENT_AUTH_CODE_TTL_SECONDS, first.expiresIn());
    assertEquals(
        "http://127.0.0.1:53682/callback?code=" + first.code(), first.redirectUrl());
    assertNotEquals(first.code(), second.code());
  }

  @Test
  void keepsExistingQueryWhenBuildingRedirectUrl() {
    ClientAuthorizeVO vo =
        service.authorize(request("device-1", "http://localhost:53682/callback?state=abc"));

    assertEquals("http://localhost:53682/callback?state=abc&code=" + vo.code(), vo.redirectUrl());
  }

  @Test
  void rejectsNonLoopbackRedirectUri() {
    assertBadRequest("https://evil.example.com/callback");
    assertBadRequest("http://10.0.0.5:53682/callback");
    assertBadRequest("http://127.0.0.1/callback");
    assertBadRequest("http://127.0.0.1:53682/callback#frag");
    assertBadRequest("not a uri");
  }

  private void assertBadRequest(String redirectUri) {
    BusinessException e =
        assertThrows(
            BusinessException.class, () -> service.authorize(request("device-1", redirectUri)));
    assertEquals(ErrorCodes.BAD_REQUEST, e.getCode());
    assertEquals(400, e.getHttpStatus());
  }

  private ClientAuthorizeRequest request(String deviceId, String redirectUri) {
    ClientAuthorizeRequest request = new ClientAuthorizeRequest();
    request.setDeviceId(deviceId);
    request.setRedirectUri(redirectUri);
    return request;
  }
}
