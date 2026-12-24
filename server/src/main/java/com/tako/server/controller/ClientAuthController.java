package com.tako.server.controller;

import com.tako.server.common.Result;
import com.tako.server.dto.ClientAuthorizeRequest;
import com.tako.server.service.ClientAuthService;
import com.tako.server.vo.ClientAuthorizeVO;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 客户端登录授权：需网页登录态。 */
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
}
