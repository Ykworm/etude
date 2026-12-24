package com.etude.server.controller;

import com.etude.server.common.Result;
import com.etude.server.dto.DocPermissionRequest;
import com.etude.server.service.DocPermissionService;
import com.etude.server.vo.DocPermissionVO;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 服务间接口：在线文档服务的协作连接鉴权回调（FEAT-A-15-8）。
 * 用服务间凭据校验调用方；员工令牌用来判定身份与项目角色。
 */
@RestController
@RequestMapping("/api/internal")
public class InternalController {

  private final DocPermissionService docPermissionService;

  public InternalController(DocPermissionService docPermissionService) {
    this.docPermissionService = docPermissionService;
  }

  /** 在线文档服务回调校验员工令牌与文档读写权限。 */
  @PostMapping("/doc-permissions")
  public Result<DocPermissionVO> docPermissions(
      @RequestHeader(value = "X-Service-Credential", required = false) String headerCredential,
      @RequestBody DocPermissionRequest request) {
    return Result.ok(docPermissionService.check(headerCredential, request));
  }
}
