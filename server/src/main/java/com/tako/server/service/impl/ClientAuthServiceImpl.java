package com.tako.server.service.impl;

import com.tako.server.common.BizConstants;
import com.tako.server.common.BusinessException;
import com.tako.server.common.ErrorCodes;
import com.tako.server.dto.ClientAuthorizeRequest;
import com.tako.server.entity.MemberDO;
import com.tako.server.service.ClientAuthService;
import com.tako.server.service.MemberService;
import com.tako.server.vo.ClientAuthorizeVO;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

@Service
public class ClientAuthServiceImpl implements ClientAuthService {

  private static final int PRUNE_THRESHOLD = 256;

  private final MemberService memberService;
  private final Map<String, AuthorizationCode> codes = new ConcurrentHashMap<>();

  public ClientAuthServiceImpl(MemberService memberService) {
    this.memberService = memberService;
  }

  /** 校验登录状态并签发绑定 deviceId 与回环地址的一次性授权码。 */
  @Override
  public ClientAuthorizeVO authorize(ClientAuthorizeRequest request) {
    MemberDO member = memberService.requireActive();
    String deviceId = request.getDeviceId().trim();
    String redirectUri = requireLoopbackRedirectUri(request.getRedirectUri());

    long now = System.currentTimeMillis();
    pruneIfNeeded(now);
    String code =
        BizConstants.CLIENT_AUTH_CODE_PREFIX + UUID.randomUUID().toString().replace("-", "");
    long expiresAt = now + BizConstants.CLIENT_AUTH_CODE_TTL_SECONDS * 1000L;
    codes.put(
        code,
        new AuthorizationCode(
            member.getId(), member.getTenantId(), deviceId, redirectUri, expiresAt));

    String separator = redirectUri.contains("?") ? "&" : "?";
    return new ClientAuthorizeVO(
        code, redirectUri + separator + "code=" + code, BizConstants.CLIENT_AUTH_CODE_TTL_SECONDS);
  }

  /** 校验 redirectUri 必须为本机回环 HTTP 地址且带有效端口。 */
  private String requireLoopbackRedirectUri(String raw) {
    String value = raw == null ? "" : raw.trim();
    URI uri;
    try {
      uri = new URI(value);
    } catch (URISyntaxException e) {
      throw invalidRedirectUri();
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
      throw invalidRedirectUri();
    }
    return value;
  }

  /** 构造非法的回调地址异常。 */
  private BusinessException invalidRedirectUri() {
    return new BusinessException(
        ErrorCodes.BAD_REQUEST,
        400,
        "redirectUri 必须是本机回环地址，例如 http://127.0.0.1:53682/callback",
        Map.of("field", "redirectUri"));
  }

  /** 超过阈值时清理内存中已过期的授权码。 */
  private void pruneIfNeeded(long now) {
    if (codes.size() < PRUNE_THRESHOLD) {
      return;
    }
    codes.entrySet().removeIf(entry -> entry.getValue().expiresAt <= now);
  }

  private record AuthorizationCode(
      String memberId, String tenantId, String deviceId, String redirectUri, long expiresAt) {}
}
