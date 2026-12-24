package com.etude.server.controller;

import com.etude.server.common.Result;
import com.etude.server.dto.ClientAuthorizeRequest;
import com.etude.server.dto.ClientLogoutRequest;
import com.etude.server.dto.ClientRefreshRequest;
import com.etude.server.dto.ClientTokenRequest;
import com.etude.server.service.ClientAuthService;
import com.etude.server.vo.ClientAuthorizeVO;
import com.etude.server.vo.ClientTokenVO;
import com.etude.server.vo.LogoutVO;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 客户端登录：授权（需网页登录态）、换令牌、刷新、退出（免登录）。 */
@RestController
@RequestMapping("/api/client/auth")
public class ClientAuthController {

  private final ClientAuthService clientAuthService;

  public ClientAuthController(ClientAuthService clientAuthService) {
    this.clientAuthService = clientAuthService;
  }

  /** 网页端登录后为桌面客户端签发一次性授权码，返回回环回调地址。 */
  @PostMapping("/authorize")
  public Result<ClientAuthorizeVO> authorize(@Valid @RequestBody ClientAuthorizeRequest request) {
    return Result.ok(clientAuthService.authorize(request));
  }

  /** 用一次性授权码 + PKCE 校验值换访问令牌与刷新令牌。 */
  @PostMapping("/token")
  public Result<ClientTokenVO> token(@Valid @RequestBody ClientTokenRequest request) {
    return Result.ok(clientAuthService.token(request));
  }

  /** 刷新令牌一次性轮换，旧令牌立即作废。 */
  @PostMapping("/refresh")
  public Result<ClientTokenVO> refresh(@Valid @RequestBody ClientRefreshRequest request) {
    return Result.ok(clientAuthService.refresh(request));
  }

  /** 吊销该设备的访问令牌与刷新令牌。 */
  @PostMapping("/logout")
  public Result<LogoutVO> logout(@Valid @RequestBody ClientLogoutRequest request) {
    return Result.ok(clientAuthService.logout(request));
  }
}
