package com.tako.server.service.impl;

import com.tako.server.common.BizConstants;
import com.tako.server.common.BusinessException;
import com.tako.server.common.ErrorCodes;
import com.tako.server.dto.ClientAuthorizeRequest;
import com.tako.server.dto.ClientLogoutRequest;
import com.tako.server.dto.ClientRefreshRequest;
import com.tako.server.dto.ClientTokenRequest;
import com.tako.server.entity.MemberDO;
import com.tako.server.entity.TenantDO;
import com.tako.server.mapper.MemberMapper;
import com.tako.server.mapper.TenantMapper;
import com.tako.server.service.ClientAuthService;
import com.tako.server.service.MemberService;
import com.tako.server.vo.ClientAuthorizeVO;
import com.tako.server.vo.ClientTokenVO;
import com.tako.server.vo.LogoutVO;
import com.tako.server.vo.UserVO;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

@Service
public class ClientAuthServiceImpl implements ClientAuthService {

  private static final int PRUNE_THRESHOLD = 256;
  private static final Pattern PKCE_S256_CHALLENGE = Pattern.compile("^[A-Za-z0-9_-]{43}$");

  private final MemberService memberService;
  private final MemberMapper memberMapper;
  private final TenantMapper tenantMapper;
  private final Map<String, AuthorizationCode> codes = new ConcurrentHashMap<>();
  private final Map<String, AccessSession> accessTokens = new ConcurrentHashMap<>();
  private final Map<String, RefreshSession> refreshTokens = new ConcurrentHashMap<>();

  public ClientAuthServiceImpl(
      MemberService memberService, MemberMapper memberMapper, TenantMapper tenantMapper) {
    this.memberService = memberService;
    this.memberMapper = memberMapper;
    this.tenantMapper = tenantMapper;
  }

  /** 校验登录状态并签发绑定 deviceId、回环地址与 PKCE 的一次性授权码。 */
  @Override
  public ClientAuthorizeVO authorize(ClientAuthorizeRequest request) {
    MemberDO member = memberService.requireActive();
    String deviceId = request.getDeviceId().trim();
    String redirectUri = requireLoopbackRedirectUri(request.getRedirectUri());
    String codeChallenge =
        requirePkceChallenge(request.getCodeChallenge(), request.getCodeChallengeMethod());
    String state = request.getState() == null ? null : request.getState().trim();

    long now = System.currentTimeMillis();
    pruneIfNeeded(now);
    String code =
        BizConstants.CLIENT_AUTH_CODE_PREFIX + UUID.randomUUID().toString().replace("-", "");
    long expiresAt = now + BizConstants.CLIENT_AUTH_CODE_TTL_SECONDS * 1000L;
    codes.put(
        code,
        new AuthorizationCode(
            member.getId(),
            member.getTenantId(),
            deviceId,
            redirectUri,
            codeChallenge,
            expiresAt));

    StringBuilder redirectUrl = new StringBuilder(redirectUri);
    redirectUrl.append(redirectUri.contains("?") ? "&" : "?").append("code=").append(code);
    if (state != null && !state.isEmpty()) {
      redirectUrl.append("&state=").append(URLEncoder.encode(state, StandardCharsets.UTF_8));
    }
    return new ClientAuthorizeVO(
        code, redirectUrl.toString(), BizConstants.CLIENT_AUTH_CODE_TTL_SECONDS);
  }

  /** 授权码一次性消费：校验 deviceId 与 PKCE，通过后签发访问令牌与刷新令牌。 */
  @Override
  public ClientTokenVO token(ClientTokenRequest request) {
    String code = request.getCode().trim();
    String deviceId = request.getDeviceId().trim();
    String codeVerifier = request.getCodeVerifier().trim();

    AuthorizationCode entry = codes.remove(code);
    if (entry == null || entry.expiresAt <= System.currentTimeMillis()) {
      throw unauthorized("授权码无效或已过期");
    }
    if (!entry.deviceId.equals(deviceId)) {
      throw unauthorized("授权码与设备不匹配");
    }
    if (entry.codeChallenge != null && !pkceMatches(codeVerifier, entry.codeChallenge)) {
      throw unauthorized("PKCE 校验失败");
    }
    MemberDO member = requireActiveMember(entry.memberId, entry.tenantId);
    return issueTokens(member, deviceId);
  }

  /** 旧 refreshToken 原子消费并轮换为新令牌对；旧访问令牌同步作废。 */
  @Override
  public ClientTokenVO refresh(ClientRefreshRequest request) {
    String refreshToken = request.getRefreshToken().trim();
    String deviceId = request.getDeviceId().trim();

    RefreshSession old = refreshTokens.remove(refreshToken);
    if (old == null || old.expiresAt <= System.currentTimeMillis()) {
      throw unauthorized("刷新令牌无效或已过期");
    }
    if (!old.deviceId.equals(deviceId)) {
      throw unauthorized("刷新令牌与设备不匹配");
    }
    MemberDO member = requireActiveMember(old.memberId, old.tenantId);
    accessTokens.remove(old.accessToken);
    return issueTokens(member, deviceId);
  }

  /** 吊销该设备的刷新令牌与对应访问令牌；幂等，找不到也按成功返回。 */
  @Override
  public LogoutVO logout(ClientLogoutRequest request) {
    String refreshToken = request.getRefreshToken().trim();
    String deviceId = request.getDeviceId().trim();
    RefreshSession session = refreshTokens.get(refreshToken);
    if (session != null && session.deviceId.equals(deviceId)) {
      refreshTokens.remove(refreshToken, session);
      accessTokens.remove(session.accessToken);
    }
    return new LogoutVO(true);
  }

  private ClientTokenVO issueTokens(MemberDO member, String deviceId) {
    long now = System.currentTimeMillis();
    String accessToken =
        BizConstants.CLIENT_ACCESS_TOKEN_PREFIX + UUID.randomUUID().toString().replace("-", "");
    String refreshToken =
        BizConstants.CLIENT_REFRESH_TOKEN_PREFIX + UUID.randomUUID().toString().replace("-", "");
    accessTokens.put(
        accessToken,
        new AccessSession(
            member.getId(),
            member.getTenantId(),
            deviceId,
            now + BizConstants.CLIENT_ACCESS_TOKEN_TTL_SECONDS * 1000L));
    refreshTokens.put(
        refreshToken,
        new RefreshSession(
            member.getId(),
            member.getTenantId(),
            deviceId,
            accessToken,
            now + BizConstants.CLIENT_REFRESH_TOKEN_TTL_SECONDS * 1000L));
    UserVO user =
        new UserVO(
            member.getId(),
            member.getName(),
            member.getRole(),
            member.getTenantId(),
            member.getDeptId(),
            member.getSource());
    return new ClientTokenVO(
        accessToken,
        refreshToken,
        BizConstants.CLIENT_TOKEN_TYPE,
        BizConstants.CLIENT_ACCESS_TOKEN_TTL_SECONDS,
        user);
  }

  private MemberDO requireActiveMember(String memberId, String tenantId) {
    MemberDO member = memberMapper.selectById(memberId);
    if (member == null) {
      throw unauthorized("成员不存在");
    }
    if (!BizConstants.MEMBER_STATUS_ACTIVE.equals(member.getStatus())) {
      throw new BusinessException(ErrorCodes.STATUS_DENIED, 403, "成员已停用或企业已停用");
    }
    TenantDO tenant = tenantMapper.selectById(tenantId);
    if (tenant == null || BizConstants.TENANT_STATUS_DISABLED.equals(tenant.getStatus())) {
      throw new BusinessException(ErrorCodes.STATUS_DENIED, 403, "成员已停用或企业已停用");
    }
    return member;
  }

  private String requireLoopbackRedirectUri(String raw) {
    String value = raw == null ? "" : raw.trim();
    URI uri;
    try {
      uri = new URI(value);
    } catch (URISyntaxException e) {
      throw invalidRequest(
          "redirectUri 必须是本机回环地址，例如 http://127.0.0.1:53682/callback", "redirectUri");
    }
    String scheme = uri.getScheme();
    String host = uri.getHost();
    int port = uri.getPort();
    if (!"http".equalsIgnoreCase(scheme)
        || host == null
        || !BizConstants.CLIENT_LOOPBACK_HOSTS.contains(host.toLowerCase(Locale.ROOT))
        || port <= 0
        || port > 65535
        || uri.getRawUserInfo() != null
        || uri.getRawFragment() != null) {
      throw invalidRequest(
          "redirectUri 必须是本机回环地址，例如 http://127.0.0.1:53682/callback", "redirectUri");
    }
    return value;
  }

  private String requirePkceChallenge(String rawChallenge, String rawMethod) {
    if (rawChallenge == null || rawChallenge.isBlank()) {
      return null;
    }
    String method = rawMethod == null ? "" : rawMethod.trim();
    if (!method.isEmpty() && !BizConstants.PKCE_METHOD_S256.equalsIgnoreCase(method)) {
      throw invalidRequest("codeChallengeMethod 只支持 S256", "codeChallengeMethod");
    }
    String challenge = rawChallenge.trim();
    if (!PKCE_S256_CHALLENGE.matcher(challenge).matches()) {
      throw invalidRequest("codeChallenge 必须是 S256 的 Base64URL 值", "codeChallenge");
    }
    return challenge;
  }

  private boolean pkceMatches(String codeVerifier, String codeChallenge) {
    try {
      byte[] digest =
          MessageDigest.getInstance("SHA-256")
              .digest(codeVerifier.getBytes(StandardCharsets.US_ASCII));
      String computed = Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
      return MessageDigest.isEqual(
          computed.getBytes(StandardCharsets.US_ASCII),
          codeChallenge.getBytes(StandardCharsets.US_ASCII));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 不可用", e);
    }
  }

  private BusinessException invalidRequest(String message, String field) {
    return new BusinessException(ErrorCodes.BAD_REQUEST, 400, message, Map.of("field", field));
  }

  private BusinessException unauthorized(String message) {
    return new BusinessException(ErrorCodes.UNAUTHORIZED, 401, message);
  }

  private void pruneIfNeeded(long now) {
    if (codes.size() >= PRUNE_THRESHOLD) {
      codes.entrySet().removeIf(entry -> entry.getValue().expiresAt <= now);
    }
    if (accessTokens.size() >= PRUNE_THRESHOLD) {
      accessTokens.entrySet().removeIf(entry -> entry.getValue().expiresAt <= now);
    }
    if (refreshTokens.size() >= PRUNE_THRESHOLD) {
      refreshTokens.entrySet().removeIf(entry -> entry.getValue().expiresAt <= now);
    }
  }

  private record AuthorizationCode(
      String memberId,
      String tenantId,
      String deviceId,
      String redirectUri,
      String codeChallenge,
      long expiresAt) {}

  private record AccessSession(String memberId, String tenantId, String deviceId, long expiresAt) {}

  private record RefreshSession(
      String memberId,
      String tenantId,
      String deviceId,
      String accessToken,
      long expiresAt) {}
}
