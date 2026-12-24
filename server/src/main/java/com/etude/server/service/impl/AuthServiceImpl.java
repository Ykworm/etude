package com.etude.server.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.etude.server.common.BizConstants;
import com.etude.server.common.BusinessException;
import com.etude.server.common.DateTimes;
import com.etude.server.common.ErrorCodes;
import com.etude.server.dto.LoginRequest;
import com.etude.server.dto.RefreshRequest;
import com.etude.server.entity.LoginMethodDO;
import com.etude.server.entity.MemberDO;
import com.etude.server.entity.TenantDO;
import com.etude.server.mapper.LoginMethodMapper;
import com.etude.server.mapper.MemberMapper;
import com.etude.server.mapper.TenantMapper;
import com.etude.server.service.AuthService;
import com.etude.server.service.MemberService;
import com.etude.server.vo.LoginVO;
import com.etude.server.vo.LogoutVO;
import com.etude.server.vo.RefreshVO;
import com.etude.server.vo.UserVO;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthServiceImpl implements AuthService {

  private static final int PRUNE_THRESHOLD = 256;

  private final MemberService memberService;
  private final MemberMapper memberMapper;
  private final TenantMapper tenantMapper;
  private final LoginMethodMapper loginMethodMapper;
  private final PasswordEncoder passwordEncoder;
  private final Map<String, RefreshSession> refreshTokens = new ConcurrentHashMap<>();
  private final Map<String, String> accessToRefresh = new ConcurrentHashMap<>();

  public AuthServiceImpl(
      MemberService memberService,
      MemberMapper memberMapper,
      TenantMapper tenantMapper,
      LoginMethodMapper loginMethodMapper,
      PasswordEncoder passwordEncoder) {
    this.memberService = memberService;
    this.memberMapper = memberMapper;
    this.tenantMapper = tenantMapper;
    this.loginMethodMapper = loginMethodMapper;
    this.passwordEncoder = passwordEncoder;
  }

  /** 校验账号密码、成员及企业状态并创建网页登录会话。 */
  @Override
  public LoginVO login(LoginRequest request) {
    String account = request.getAccount().trim();
    MemberDO member = memberService.getByAccountOrEmail(account);
    if (member == null
        || !passwordEncoder.matches(request.getPassword(), member.getPasswordHash())) {
      throw new BusinessException(ErrorCodes.UNAUTHORIZED, 401, "账号或密码错误");
    }
    requireActiveMember(member);

    StpUtil.login(member.getId());
    memberMapper.update(
        null,
        new UpdateWrapper<MemberDO>()
            .eq("id", member.getId())
            .set("last_login_at", DateTimes.now()));
    String accessToken = StpUtil.getTokenValue();
    String refreshToken = issueRefreshToken(member, accessToken);
    UserVO user =
        new UserVO(
            member.getId(),
            member.getName(),
            member.getRole(),
            member.getTenantId(),
            member.getDeptId(),
            member.getSource());
    return new LoginVO(
        accessToken,
        refreshToken,
        BizConstants.WEB_TOKEN_TYPE,
        BizConstants.WEB_ACCESS_TOKEN_TTL_SECONDS,
        user);
  }

  /** 旧 refreshToken 原子消费并轮换为新令牌对；旧访问令牌同步作废。 */
  @Override
  public RefreshVO refresh(RefreshRequest request) {
    String refreshToken = request.getRefreshToken().trim();
    RefreshSession old = refreshTokens.remove(refreshToken);
    if (old != null) {
      accessToRefresh.remove(old.accessToken, refreshToken);
    }
    if (old == null || old.expiresAt <= System.currentTimeMillis()) {
      throw unauthorized("刷新令牌无效或已过期");
    }
    MemberDO member = memberMapper.selectById(old.memberId);
    if (member == null) {
      throw unauthorized("刷新令牌无效或已过期");
    }
    requireActiveMember(member);
    logoutAccessToken(old.accessToken);
    StpUtil.login(member.getId());
    String accessToken = StpUtil.getTokenValue();
    String nextRefreshToken = issueRefreshToken(member, accessToken);
    return new RefreshVO(
        accessToken,
        nextRefreshToken,
        BizConstants.WEB_TOKEN_TYPE,
        BizConstants.WEB_ACCESS_TOKEN_TTL_SECONDS);
  }

  /** 注销当前登录会话，并吊销对应的刷新令牌。 */
  @Override
  public LogoutVO logout() {
    String accessToken = StpUtil.getTokenValue();
    revokeByAccessToken(accessToken);
    StpUtil.logout();
    return new LogoutVO(true);
  }

  private void requireActiveMember(MemberDO member) {
    if (!BizConstants.MEMBER_STATUS_ACTIVE.equals(member.getStatus())) {
      throw new BusinessException(ErrorCodes.STATUS_DENIED, 403, "成员已停用或企业已停用");
    }
    TenantDO tenant = tenantMapper.selectById(member.getTenantId());
    if (tenant == null || BizConstants.TENANT_STATUS_DISABLED.equals(tenant.getStatus())) {
      throw new BusinessException(ErrorCodes.STATUS_DENIED, 403, "成员已停用或企业已停用");
    }
    LoginMethodDO passwordMethod =
        loginMethodMapper.selectOne(member.getTenantId(), BizConstants.METHOD_PASSWORD);
    if (passwordMethod != null && Boolean.FALSE.equals(passwordMethod.getEnabled())) {
      throw new BusinessException(ErrorCodes.STATUS_DENIED, 403, "账号密码登录已关闭");
    }
  }

  private String issueRefreshToken(MemberDO member, String accessToken) {
    long now = System.currentTimeMillis();
    pruneIfNeeded(now);
    String refreshToken =
        BizConstants.WEB_REFRESH_TOKEN_PREFIX + UUID.randomUUID().toString().replace("-", "");
    refreshTokens.put(
        refreshToken,
        new RefreshSession(
            member.getId(),
            member.getTenantId(),
            accessToken,
            now + BizConstants.WEB_REFRESH_TOKEN_TTL_SECONDS * 1000L));
    accessToRefresh.put(accessToken, refreshToken);
    return refreshToken;
  }

  private void revokeByAccessToken(String accessToken) {
    if (accessToken == null || accessToken.isBlank()) {
      return;
    }
    String refreshToken = accessToRefresh.remove(accessToken);
    if (refreshToken != null) {
      refreshTokens.remove(refreshToken);
    }
  }

  private void logoutAccessToken(String accessToken) {
    if (accessToken == null || accessToken.isBlank()) {
      return;
    }
    try {
      StpUtil.logoutByTokenValue(accessToken);
    } catch (RuntimeException ignored) {
      // 旧访问令牌可能已经过期，刷新仍应继续签发新会话。
    }
  }

  private void pruneIfNeeded(long now) {
    if (refreshTokens.size() < PRUNE_THRESHOLD) {
      return;
    }
    refreshTokens
        .entrySet()
        .removeIf(
            entry -> {
              if (entry.getValue().expiresAt > now) {
                return false;
              }
              accessToRefresh.remove(entry.getValue().accessToken, entry.getKey());
              return true;
            });
  }

  private BusinessException unauthorized(String message) {
    return new BusinessException(ErrorCodes.UNAUTHORIZED, 401, message);
  }

  private record RefreshSession(
      String memberId, String tenantId, String accessToken, long expiresAt) {}
}
