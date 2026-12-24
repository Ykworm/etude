package com.etude.server.service.impl;

import com.etude.server.common.BizConstants;
import com.etude.server.common.BusinessException;
import com.etude.server.common.DateTimes;
import com.etude.server.common.ErrorCodes;
import com.etude.server.dto.ClientAuthorizeRequest;
import com.etude.server.dto.ClientLogoutRequest;
import com.etude.server.dto.ClientRefreshRequest;
import com.etude.server.dto.ClientTokenRequest;
import com.etude.server.entity.ClientAccessTokenDO;
import com.etude.server.entity.ClientAuthCodeDO;
import com.etude.server.entity.ClientDeviceDO;
import com.etude.server.entity.ClientRefreshTokenDO;
import com.etude.server.entity.MemberDO;
import com.etude.server.entity.TenantDO;
import com.etude.server.mapper.ClientAccessTokenMapper;
import com.etude.server.mapper.ClientAuthCodeMapper;
import com.etude.server.mapper.ClientDeviceMapper;
import com.etude.server.mapper.ClientRefreshTokenMapper;
import com.etude.server.mapper.MemberMapper;
import com.etude.server.mapper.TenantMapper;
import com.etude.server.service.ClientAuthService;
import com.etude.server.service.ClientSession;
import com.etude.server.service.MemberService;
import com.etude.server.vo.ClientAuthorizeVO;
import com.etude.server.vo.ClientTokenVO;
import com.etude.server.vo.LogoutVO;
import com.etude.server.vo.UserVO;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 客户端登录：授权码、访问令牌与刷新令牌落库，只存 SHA-256 哈希。 */
@Service
public class ClientAuthServiceImpl implements ClientAuthService {

  private static final Pattern PKCE_S256_CHALLENGE = Pattern.compile("^[A-Za-z0-9_-]{43}$");

  private final MemberService memberService;
  private final MemberMapper memberMapper;
  private final TenantMapper tenantMapper;
  private final ClientDeviceMapper clientDeviceMapper;
  private final ClientAuthCodeMapper clientAuthCodeMapper;
  private final ClientAccessTokenMapper clientAccessTokenMapper;
  private final ClientRefreshTokenMapper clientRefreshTokenMapper;

  public ClientAuthServiceImpl(
      MemberService memberService,
      MemberMapper memberMapper,
      TenantMapper tenantMapper,
      ClientDeviceMapper clientDeviceMapper,
      ClientAuthCodeMapper clientAuthCodeMapper,
      ClientAccessTokenMapper clientAccessTokenMapper,
      ClientRefreshTokenMapper clientRefreshTokenMapper) {
    this.memberService = memberService;
    this.memberMapper = memberMapper;
    this.tenantMapper = tenantMapper;
    this.clientDeviceMapper = clientDeviceMapper;
    this.clientAuthCodeMapper = clientAuthCodeMapper;
    this.clientAccessTokenMapper = clientAccessTokenMapper;
    this.clientRefreshTokenMapper = clientRefreshTokenMapper;
  }

  /** 校验登录状态并签发绑定 deviceId、回环地址与 PKCE 的一次性授权码。 */
  @Override
  @Transactional
  public ClientAuthorizeVO authorize(ClientAuthorizeRequest request) {
    MemberDO member = memberService.requireActive();
    String deviceId = request.getDeviceId().trim();
    String redirectUri = requireLoopbackRedirectUri(request.getRedirectUri());
    String codeChallenge =
        requirePkceChallenge(request.getCodeChallenge(), request.getCodeChallengeMethod());
    String state = request.getState() == null ? null : request.getState().trim();

    pruneExpired();
    String code =
        BizConstants.CLIENT_AUTH_CODE_PREFIX + UUID.randomUUID().toString().replace("-", "");
    ClientAuthCodeDO row = new ClientAuthCodeDO();
    row.setCodeHash(hashSecret(code));
    row.setMemberId(member.getId());
    row.setTenantId(member.getTenantId());
    row.setDeviceId(deviceId);
    row.setRedirectUri(redirectUri);
    row.setCodeChallenge(codeChallenge);
    row.setExpiresAt(DateTimes.now().plusSeconds(BizConstants.CLIENT_AUTH_CODE_TTL_SECONDS));
    clientAuthCodeMapper.insert(row);

    StringBuilder redirectUrl = new StringBuilder(redirectUri);
    redirectUrl.append(redirectUri.contains("?") ? "&" : "?").append("code=").append(code);
    if (state != null && !state.isEmpty()) {
      redirectUrl.append("&state=").append(URLEncoder.encode(state, StandardCharsets.UTF_8));
    }
    return new ClientAuthorizeVO(
        code, redirectUrl.toString(), BizConstants.CLIENT_AUTH_CODE_TTL_SECONDS);
  }

  /** 授权码一次性消费：校验 deviceId 与 PKCE，通过后登记设备并签发访问令牌与刷新令牌。 */
  @Override
  @Transactional
  public ClientTokenVO token(ClientTokenRequest request) {
    String code = request.getCode().trim();
    String deviceId = request.getDeviceId().trim();
    String codeVerifier = request.getCodeVerifier().trim();
    String platform = normalizePlatform(request.getPlatform());

    String codeHash = hashSecret(code);
    ClientAuthCodeDO entry = clientAuthCodeMapper.selectById(codeHash);
    int removed = clientAuthCodeMapper.deleteById(codeHash);
    if (entry == null || removed == 0 || expired(entry.getExpiresAt())) {
      throw unauthorized("授权码无效或已过期");
    }
    if (!entry.getDeviceId().equals(deviceId)) {
      throw unauthorized("授权码与设备不匹配");
    }
    if (entry.getCodeChallenge() != null && !pkceMatches(codeVerifier, entry.getCodeChallenge())) {
      throw unauthorized("PKCE 校验失败");
    }
    MemberDO member = requireActiveMember(entry.getMemberId(), entry.getTenantId());
    registerDevice(member, deviceId, platform);
    return issueTokens(member, deviceId);
  }

  /** 旧 refreshToken 原子消费并轮换为新令牌对；旧访问令牌同步作废。 */
  @Override
  @Transactional
  public ClientTokenVO refresh(ClientRefreshRequest request) {
    String refreshToken = request.getRefreshToken().trim();
    String deviceId = request.getDeviceId().trim();

    String refreshHash = hashSecret(refreshToken);
    ClientRefreshTokenDO old = clientRefreshTokenMapper.selectById(refreshHash);
    int removed = clientRefreshTokenMapper.deleteById(refreshHash);
    if (old == null || removed == 0 || expired(old.getExpiresAt())) {
      throw unauthorized("刷新令牌无效或已过期");
    }
    if (!old.getDeviceId().equals(deviceId)) {
      throw unauthorized("刷新令牌与设备不匹配");
    }
    MemberDO member = requireActiveMember(old.getMemberId(), old.getTenantId());
    requireActiveDevice(deviceId, member.getId());
    clientAccessTokenMapper.deleteById(old.getAccessTokenHash());
    touchDevice(deviceId);
    return issueTokens(member, deviceId);
  }

  /** 吊销该设备的刷新令牌与对应访问令牌；幂等，找不到也按成功返回。 */
  @Override
  @Transactional
  public LogoutVO logout(ClientLogoutRequest request) {
    String refreshToken = request.getRefreshToken().trim();
    String deviceId = request.getDeviceId().trim();
    String refreshHash = hashSecret(refreshToken);
    ClientRefreshTokenDO session = clientRefreshTokenMapper.selectById(refreshHash);
    if (session != null && session.getDeviceId().equals(deviceId)) {
      clientRefreshTokenMapper.deleteById(refreshHash);
      clientAccessTokenMapper.deleteById(session.getAccessTokenHash());
    }
    return new LogoutVO(true);
  }

  /** 校验访问令牌与设备标识，过期与无效分开返回，便于客户端决定是否刷新。 */
  @Override
  public ClientSession requireAccess(String authorization, String deviceId) {
    String token = bearerToken(authorization);
    String device = deviceId == null ? "" : deviceId.trim();
    if (token.isEmpty() || device.isEmpty()) {
      throw unauthorized("未登录或令牌失效");
    }
    ClientAccessTokenDO session = clientAccessTokenMapper.selectById(hashSecret(token));
    if (session == null) {
      throw unauthorized("未登录或令牌失效");
    }
    if (expired(session.getExpiresAt())) {
      clientAccessTokenMapper.deleteById(session.getTokenHash());
      throw new BusinessException(ErrorCodes.TOKEN_EXPIRED, 401, "令牌过期");
    }
    if (!session.getDeviceId().equals(device)) {
      throw unauthorized("未登录或令牌失效");
    }
    requireActiveMember(session.getMemberId(), session.getTenantId());
    requireActiveDevice(device, session.getMemberId());
    touchDevice(device);
    return new ClientSession(session.getMemberId(), session.getTenantId(), session.getDeviceId());
  }

  /** 成员停用时清掉该成员的客户端令牌，并停用其设备登记。 */
  @Override
  @Transactional
  public void revokeMemberSessions(String memberId) {
    if (memberId == null || memberId.isBlank()) {
      return;
    }
    clientRefreshTokenMapper.deleteByMemberId(memberId);
    clientAccessTokenMapper.deleteByMemberId(memberId);
    clientDeviceMapper.disableByMemberId(memberId, BizConstants.CLIENT_DEVICE_STATUS_DISABLED);
  }

  /** 虚拟 Key 轮换或重建后，下次 bootstrap 再给该成员的设备下发明文。 */
  @Override
  public void markVirtualKeyPlaintextPending(String memberId) {
    if (memberId == null || memberId.isBlank()) {
      return;
    }
    clientDeviceMapper.markPlaintextPendingByMemberId(memberId);
  }

  /** 登录后首次拉取或轮换后的下一次拉取返回明文，其余时候不再下发。 */
  @Override
  @Transactional
  public boolean takeVirtualKeyPlaintext(String deviceId, OffsetDateTime rotatedAt) {
    if (deviceId == null || deviceId.isBlank()) {
      return false;
    }
    ClientDeviceDO device = clientDeviceMapper.selectById(deviceId.trim());
    if (device == null) {
      return false;
    }
    boolean pending = Boolean.TRUE.equals(device.getVkPlaintextPending());
    boolean rotated = !Objects.equals(device.getVkDeliveredRotatedAt(), rotatedAt);
    if (!pending && !rotated) {
      return false;
    }
    device.setVkPlaintextPending(false);
    device.setVkDeliveredRotatedAt(rotatedAt);
    clientDeviceMapper.updateById(device);
    return true;
  }

  private void registerDevice(MemberDO member, String deviceId, String platform) {
    OffsetDateTime now = DateTimes.now();
    clientRefreshTokenMapper.deleteByDeviceId(deviceId);
    clientAccessTokenMapper.deleteByDeviceId(deviceId);
    ClientDeviceDO existing = clientDeviceMapper.selectById(deviceId);
    if (existing == null) {
      ClientDeviceDO created = new ClientDeviceDO();
      created.setDeviceId(deviceId);
      created.setMemberId(member.getId());
      created.setTenantId(member.getTenantId());
      created.setPlatform(platform);
      created.setStatus(BizConstants.CLIENT_DEVICE_STATUS_ACTIVE);
      created.setVkPlaintextPending(true);
      created.setCreatedAt(now);
      created.setLastSeenAt(now);
      clientDeviceMapper.insert(created);
      return;
    }
    existing.setMemberId(member.getId());
    existing.setTenantId(member.getTenantId());
    if (!platform.isEmpty()) {
      existing.setPlatform(platform);
    }
    existing.setStatus(BizConstants.CLIENT_DEVICE_STATUS_ACTIVE);
    existing.setVkPlaintextPending(true);
    existing.setLastSeenAt(now);
    clientDeviceMapper.updateById(existing);
  }

  private void requireActiveDevice(String deviceId, String memberId) {
    ClientDeviceDO device = clientDeviceMapper.selectById(deviceId);
    if (device == null
        || !memberId.equals(device.getMemberId())
        || !BizConstants.CLIENT_DEVICE_STATUS_ACTIVE.equals(device.getStatus())) {
      throw unauthorized("未登录或令牌失效");
    }
  }

  private void touchDevice(String deviceId) {
    ClientDeviceDO device = clientDeviceMapper.selectById(deviceId);
    if (device == null) {
      return;
    }
    device.setLastSeenAt(DateTimes.now());
    clientDeviceMapper.updateById(device);
  }

  private ClientTokenVO issueTokens(MemberDO member, String deviceId) {
    OffsetDateTime now = DateTimes.now();
    String accessToken =
        BizConstants.CLIENT_ACCESS_TOKEN_PREFIX + UUID.randomUUID().toString().replace("-", "");
    String refreshToken =
        BizConstants.CLIENT_REFRESH_TOKEN_PREFIX + UUID.randomUUID().toString().replace("-", "");
    String accessHash = hashSecret(accessToken);
    ClientAccessTokenDO access = new ClientAccessTokenDO();
    access.setTokenHash(accessHash);
    access.setMemberId(member.getId());
    access.setTenantId(member.getTenantId());
    access.setDeviceId(deviceId);
    access.setExpiresAt(now.plusSeconds(BizConstants.CLIENT_ACCESS_TOKEN_TTL_SECONDS));
    clientAccessTokenMapper.insert(access);

    ClientRefreshTokenDO refresh = new ClientRefreshTokenDO();
    refresh.setTokenHash(hashSecret(refreshToken));
    refresh.setMemberId(member.getId());
    refresh.setTenantId(member.getTenantId());
    refresh.setDeviceId(deviceId);
    refresh.setAccessTokenHash(accessHash);
    refresh.setExpiresAt(now.plusSeconds(BizConstants.CLIENT_REFRESH_TOKEN_TTL_SECONDS));
    clientRefreshTokenMapper.insert(refresh);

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

  private static String bearerToken(String authorization) {
    if (authorization == null) {
      return "";
    }
    String value = authorization.trim();
    if (value.length() <= BizConstants.CLIENT_BEARER_PREFIX.length()
        || !value.regionMatches(
            true, 0, BizConstants.CLIENT_BEARER_PREFIX, 0, BizConstants.CLIENT_BEARER_PREFIX.length())) {
      return "";
    }
    return value.substring(BizConstants.CLIENT_BEARER_PREFIX.length()).trim();
  }

  private static String hashSecret(String raw) {
    try {
      byte[] digest = MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 不可用", e);
    }
  }

  private static boolean expired(OffsetDateTime expiresAt) {
    return expiresAt == null || !expiresAt.isAfter(DateTimes.now());
  }

  private static String normalizePlatform(String raw) {
    if (raw == null) {
      return "";
    }
    String value = raw.trim().toLowerCase(Locale.ROOT);
    if (value.length() > BizConstants.CLIENT_PLATFORM_MAX_LENGTH) {
      return value.substring(0, BizConstants.CLIENT_PLATFORM_MAX_LENGTH);
    }
    return value;
  }

  private void pruneExpired() {
    OffsetDateTime now = DateTimes.now();
    clientAuthCodeMapper.deleteExpired(now);
    clientAccessTokenMapper.deleteExpired(now);
    clientRefreshTokenMapper.deleteExpired(now);
  }

  private BusinessException invalidRequest(String message, String field) {
    return new BusinessException(ErrorCodes.BAD_REQUEST, 400, message, Map.of("field", field));
  }

  private BusinessException unauthorized(String message) {
    return new BusinessException(ErrorCodes.UNAUTHORIZED, 401, message);
  }
}
