package com.tako.server.controller;

import com.tako.server.common.Result;
import com.tako.server.dto.LoginRequest;
import com.tako.server.service.AuthService;
import com.tako.server.vo.LoginVO;
import com.tako.server.vo.LogoutVO;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 登录 / 退出（FEAT-L-01-01、FEAT-L-01-04 的最小实现）。 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

  private final AuthService authService;

  public AuthController(AuthService authService) {
    this.authService = authService;
  }

  @PostMapping("/login")
  public Result<LoginVO> login(@Valid @RequestBody LoginRequest request) {
    return Result.ok(authService.login(request));
  }

  @PostMapping("/logout")
  public Result<LogoutVO> logout() {
    return Result.ok(authService.logout());
  }
}
