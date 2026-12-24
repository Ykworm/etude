package com.etude.server.controller;

import com.etude.server.common.Result;
import com.etude.server.dto.LoginRequest;
import com.etude.server.dto.RefreshRequest;
import com.etude.server.service.AuthService;
import com.etude.server.vo.LoginVO;
import com.etude.server.vo.LogoutVO;
import com.etude.server.vo.RefreshVO;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 登录 / 刷新 / 退出（FEAT-L-01-01、FEAT-L-01-04、FEAT-L-01-05）。 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

  private final AuthService authService;

  public AuthController(AuthService authService) {
    this.authService = authService;
  }

  /** 账号密码登录，签发访问令牌并返回当前用户信息。 */
  @PostMapping("/login")
  public Result<LoginVO> login(@Valid @RequestBody LoginRequest request) {
    return Result.ok(authService.login(request));
  }

  /** 刷新令牌一次性轮换，旧令牌立即作废。 */
  @PostMapping("/refresh")
  public Result<RefreshVO> refresh(@Valid @RequestBody RefreshRequest request) {
    return Result.ok(authService.refresh(request));
  }

  /** 退出当前登录会话。 */
  @PostMapping("/logout")
  public Result<LogoutVO> logout() {
    return Result.ok(authService.logout());
  }
}
