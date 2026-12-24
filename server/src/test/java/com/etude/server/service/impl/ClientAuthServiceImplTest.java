package com.etude.server.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.etude.server.common.BizConstants;
import com.etude.server.common.BusinessException;
import com.etude.server.common.ErrorCodes;
import com.etude.server.dto.ClientAuthorizeRequest;
import com.etude.server.dto.ClientLogoutRequest;
import com.etude.server.dto.ClientRefreshRequest;
import com.etude.server.dto.ClientTokenRequest;
import com.etude.server.entity.MemberDO;
import com.etude.server.entity.TenantDO;
import com.etude.server.mapper.ClientAuthCodeMapper;
import com.etude.server.mapper.MemberMapper;
import com.etude.server.mapper.TenantMapper;
import com.etude.server.service.ClientSession;
import com.etude.server.service.MemberService;
import com.etude.server.vo.ClientAuthorizeVO;
import com.etude.server.vo.ClientTokenVO;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ClientAuthServiceImplTest {

  private static final String DEVICE_ID = "device-1";
  private static final String REDIRECT_URI = "http://127.0.0.1:53682/callback";
  private static final String CODE_VERIFIER = "etude-test-code-verifier-0123456789abcdefghij";
  private static final String CODE_CHALLENGE = s256(CODE_VERIFIER);

  private MemberDO member;
  private MemberService memberService;
  private MemberMapper memberMapper;
  private TenantMapper tenantMapper;
  private ClientAuthMemoryMappers store;
  private ClientAuthServiceImpl service;

  @BeforeEach
  void setUp() {
    memberService = mock(MemberService.class);
    memberMapper = mock(MemberMapper.class);
    tenantMapper = mock(TenantMapper.class);
    member = new MemberDO();
    member.setId("M-1004");
    member.setTenantId("E-1001");
    member.setName("林知远");
    member.setRole("member");
    member.setDeptId("D-1001");
    member.setSource("manual");
    member.setStatus(BizConstants.MEMBER_STATUS_ACTIVE);
    TenantDO tenant = new TenantDO();
    tenant.setId("E-1001");
    tenant.setStatus(BizConstants.TENANT_STATUS_ACTIVE);
    when(memberService.requireActive()).thenReturn(member);
    when(memberMapper.selectById("M-1004")).thenReturn(member);
    when(tenantMapper.selectById("E-1001")).thenReturn(tenant);
    store = new ClientAuthMemoryMappers();
    service =
        new ClientAuthServiceImpl(
            memberService,
            memberMapper,
            tenantMapper,
            store.deviceMapper(),
            store.authCodeMapper(),
            store.accessTokenMapper(),
            store.refreshTokenMapper());
  }

  @Test
  void authorizesLoopbackRedirectAndReturnsOneTimeCode() {
    ClientAuthorizeRequest request = pkceRequest();

    ClientAuthorizeVO first = service.authorize(request);
    ClientAuthorizeVO second = service.authorize(request);

    assertTrue(first.code().startsWith(BizConstants.CLIENT_AUTH_CODE_PREFIX));
    assertEquals(BizConstants.CLIENT_AUTH_CODE_TTL_SECONDS, first.expiresIn());
    assertEquals(REDIRECT_URI + "?code=" + first.code() + "&state=state-1", first.redirectUrl());
    assertNotEquals(first.code(), second.code());
  }

  @Test
  void keepsExistingQueryWhenBuildingRedirectUrl() {
    ClientAuthorizeRequest request = pkceRequest();
    request.setRedirectUri("http://localhost:53682/callback?state=abc");
    request.setState(null);

    ClientAuthorizeVO vo = service.authorize(request);

    assertEquals("http://localhost:53682/callback?state=abc&code=" + vo.code(), vo.redirectUrl());
  }

  @Test
  void rejectsNonLoopbackRedirectUri() {
    assertBadRequest("redirectUri", "https://evil.example.com/callback");
    assertBadRequest("redirectUri", "http://10.0.0.5:53682/callback");
    assertBadRequest("redirectUri", "http://127.0.0.1/callback");
    assertBadRequest("redirectUri", "http://127.0.0.1:53682/callback#frag");
    assertBadRequest("redirectUri", "not a uri");
  }

  @Test
  void rejectsInvalidPkceChallenge() {
    ClientAuthorizeRequest method = pkceRequest();
    method.setCodeChallengeMethod("plain");
    BusinessException methodError =
        assertThrows(BusinessException.class, () -> service.authorize(method));
    assertEquals(ErrorCodes.BAD_REQUEST, methodError.getCode());

    ClientAuthorizeRequest challenge = pkceRequest();
    challenge.setCodeChallenge("short");
    assertBadRequest("codeChallenge", challenge);
  }

  @Test
  void exchangesCodeWithPkceAndIssuesTokens() {
    ClientAuthorizeVO code = service.authorize(pkceRequest());

    ClientTokenVO tokens = service.token(tokenRequest(code.code(), CODE_VERIFIER));

    assertTrue(tokens.accessToken().startsWith(BizConstants.CLIENT_ACCESS_TOKEN_PREFIX));
    assertTrue(tokens.refreshToken().startsWith(BizConstants.CLIENT_REFRESH_TOKEN_PREFIX));
    assertEquals(BizConstants.CLIENT_ACCESS_TOKEN_TTL_SECONDS, tokens.expiresIn());
    assertEquals("M-1004", tokens.user().id());
    assertEquals("E-1001", tokens.user().enterpriseId());

    BusinessException reused =
        assertThrows(
            BusinessException.class, () -> service.token(tokenRequest(code.code(), CODE_VERIFIER)));
    assertEquals(ErrorCodes.UNAUTHORIZED, reused.getCode());
    assertEquals(401, reused.getHttpStatus());
  }

  @Test
  void rejectsCodeWhenConcurrentRequestAlreadyConsumedIt() {
    ClientAuthorizeVO code = service.authorize(pkceRequest());
    ClientAuthCodeMapper raced = mock(ClientAuthCodeMapper.class);
    when(raced.selectById(any())).thenAnswer(inv -> store.codes.get(inv.getArgument(0)));
    when(raced.deleteById(any(java.io.Serializable.class))).thenReturn(0);
    ClientAuthServiceImpl racedService =
        new ClientAuthServiceImpl(
            memberService,
            memberMapper,
            tenantMapper,
            store.deviceMapper(),
            raced,
            store.accessTokenMapper(),
            store.refreshTokenMapper());

    BusinessException e =
        assertThrows(
            BusinessException.class,
            () -> racedService.token(tokenRequest(code.code(), CODE_VERIFIER)));
    assertEquals(ErrorCodes.UNAUTHORIZED, e.getCode());
    assertEquals(401, e.getHttpStatus());
  }

  @Test
  void rejectsWrongCodeVerifierWithoutIssuingTokens() {
    ClientAuthorizeVO code = service.authorize(pkceRequest());

    BusinessException e =
        assertThrows(
            BusinessException.class,
            () -> service.token(tokenRequest(code.code(), "wrong-verifier-0123456789abcdefghijklmn")));

    assertEquals(ErrorCodes.UNAUTHORIZED, e.getCode());
    assertEquals(401, e.getHttpStatus());
  }

  @Test
  void rejectsTokenForOtherDevice() {
    ClientAuthorizeVO code = service.authorize(pkceRequest());
    ClientTokenRequest request = tokenRequest(code.code(), CODE_VERIFIER);
    request.setDeviceId("other-device");

    BusinessException e =
        assertThrows(BusinessException.class, () -> service.token(request));

    assertEquals(ErrorCodes.UNAUTHORIZED, e.getCode());
  }

  @Test
  void refreshesAndRotatesRefreshToken() {
    ClientTokenVO tokens = service.token(tokenRequest(service.authorize(pkceRequest()).code(), CODE_VERIFIER));

    ClientTokenVO refreshed = service.refresh(refreshRequest(tokens.refreshToken(), DEVICE_ID));

    assertNotEquals(tokens.accessToken(), refreshed.accessToken());
    assertNotEquals(tokens.refreshToken(), refreshed.refreshToken());
    BusinessException reused =
        assertThrows(
            BusinessException.class,
            () -> service.refresh(refreshRequest(tokens.refreshToken(), DEVICE_ID)));
    assertEquals(ErrorCodes.UNAUTHORIZED, reused.getCode());

    BusinessException otherDevice =
        assertThrows(
            BusinessException.class,
            () -> service.refresh(refreshRequest(refreshed.refreshToken(), "other-device")));
    assertEquals(ErrorCodes.UNAUTHORIZED, otherDevice.getCode());
  }

  @Test
  void logoutRevokesRefreshToken() {
    ClientTokenVO tokens = service.token(tokenRequest(service.authorize(pkceRequest()).code(), CODE_VERIFIER));

    service.logout(logoutRequest(tokens.refreshToken(), DEVICE_ID));

    BusinessException e =
        assertThrows(
            BusinessException.class,
            () -> service.refresh(refreshRequest(tokens.refreshToken(), DEVICE_ID)));
    assertEquals(ErrorCodes.UNAUTHORIZED, e.getCode());
  }

  @Test
  void requireAccessAcceptsBearerAndDevice() {
    ClientTokenVO tokens =
        service.token(tokenRequest(service.authorize(pkceRequest()).code(), CODE_VERIFIER));

    ClientSession session =
        service.requireAccess("Bearer " + tokens.accessToken(), DEVICE_ID);

    assertEquals("M-1004", session.memberId());
    assertEquals("E-1001", session.tenantId());
    assertEquals(DEVICE_ID, session.deviceId());
  }

  @Test
  void requireAccessRejectsMissingOrMismatchedDevice() {
    ClientTokenVO tokens =
        service.token(tokenRequest(service.authorize(pkceRequest()).code(), CODE_VERIFIER));

    BusinessException missing =
        assertThrows(BusinessException.class, () -> service.requireAccess("Bearer " + tokens.accessToken(), " "));
    assertEquals(ErrorCodes.UNAUTHORIZED, missing.getCode());

    BusinessException otherDevice =
        assertThrows(
            BusinessException.class,
            () -> service.requireAccess("Bearer " + tokens.accessToken(), "other-device"));
    assertEquals(ErrorCodes.UNAUTHORIZED, otherDevice.getCode());
  }

  @Test
  void requireAccessRejectsUnknownToken() {
    BusinessException e =
        assertThrows(
            BusinessException.class, () -> service.requireAccess("Bearer at_missing", DEVICE_ID));
    assertEquals(ErrorCodes.UNAUTHORIZED, e.getCode());
    assertEquals(401, e.getHttpStatus());
  }

  @Test
  void registersDeviceAndDeliversVirtualKeyPlaintextOnce() {
    service.token(tokenRequest(service.authorize(pkceRequest()).code(), CODE_VERIFIER));

    assertEquals("M-1004", store.devices.get(DEVICE_ID).getMemberId());
    assertEquals(BizConstants.CLIENT_DEVICE_STATUS_ACTIVE, store.devices.get(DEVICE_ID).getStatus());
    assertTrue(service.takeVirtualKeyPlaintext(DEVICE_ID, null));
    assertEquals(false, service.takeVirtualKeyPlaintext(DEVICE_ID, null));
  }

  @Test
  void revokeMemberSessionsDisablesDeviceAndRejectsAccess() {
    ClientTokenVO tokens =
        service.token(tokenRequest(service.authorize(pkceRequest()).code(), CODE_VERIFIER));

    service.revokeMemberSessions("M-1004");

    assertEquals(
        BizConstants.CLIENT_DEVICE_STATUS_DISABLED, store.devices.get(DEVICE_ID).getStatus());
    BusinessException e =
        assertThrows(
            BusinessException.class,
            () -> service.requireAccess("Bearer " + tokens.accessToken(), DEVICE_ID));
    assertEquals(ErrorCodes.UNAUTHORIZED, e.getCode());
  }

  @Test
  void refreshRejectedWhenMemberDisabled() {
    ClientTokenVO tokens = service.token(tokenRequest(service.authorize(pkceRequest()).code(), CODE_VERIFIER));
    member.setStatus(BizConstants.MEMBER_STATUS_DISABLED);

    BusinessException e =
        assertThrows(
            BusinessException.class,
            () -> service.refresh(refreshRequest(tokens.refreshToken(), DEVICE_ID)));

    assertEquals(ErrorCodes.STATUS_DENIED, e.getCode());
    assertEquals(403, e.getHttpStatus());
  }

  private void assertBadRequest(String field, String redirectUri) {
    ClientAuthorizeRequest request = pkceRequest();
    request.setRedirectUri(redirectUri);
    assertBadRequest(field, request);
  }

  private void assertBadRequest(String field, ClientAuthorizeRequest request) {
    BusinessException e = assertThrows(BusinessException.class, () -> service.authorize(request));
    assertEquals(ErrorCodes.BAD_REQUEST, e.getCode());
    assertEquals(400, e.getHttpStatus());
    assertEquals(field, e.getDetails().get("field"));
  }

  private ClientAuthorizeRequest pkceRequest() {
    ClientAuthorizeRequest request = new ClientAuthorizeRequest();
    request.setDeviceId(DEVICE_ID);
    request.setRedirectUri(REDIRECT_URI);
    request.setCodeChallenge(CODE_CHALLENGE);
    request.setCodeChallengeMethod("S256");
    request.setState("state-1");
    return request;
  }

  private ClientTokenRequest tokenRequest(String code, String verifier) {
    ClientTokenRequest request = new ClientTokenRequest();
    request.setCode(code);
    request.setDeviceId(DEVICE_ID);
    request.setCodeVerifier(verifier);
    return request;
  }

  private ClientRefreshRequest refreshRequest(String refreshToken, String deviceId) {
    ClientRefreshRequest request = new ClientRefreshRequest();
    request.setRefreshToken(refreshToken);
    request.setDeviceId(deviceId);
    return request;
  }

  private ClientLogoutRequest logoutRequest(String refreshToken, String deviceId) {
    ClientLogoutRequest request = new ClientLogoutRequest();
    request.setRefreshToken(refreshToken);
    request.setDeviceId(deviceId);
    return request;
  }

  private static String s256(String verifier) {
    try {
      byte[] digest =
          MessageDigest.getInstance("SHA-256")
              .digest(verifier.getBytes(StandardCharsets.US_ASCII));
      return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }
}
