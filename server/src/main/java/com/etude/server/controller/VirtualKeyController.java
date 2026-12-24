package com.etude.server.controller;

import com.etude.server.common.Result;
import com.etude.server.service.VirtualKeyAdminService;
import com.etude.server.vo.VirtualKeyListVO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 企业控制台虚拟 Key 列表。明文只从网关现读，不落库。 */
@RestController
@RequestMapping("/api/tenants/{tenantId}/virtual-keys")
public class VirtualKeyController {

  private final VirtualKeyAdminService virtualKeyAdminService;

  public VirtualKeyController(VirtualKeyAdminService virtualKeyAdminService) {
    this.virtualKeyAdminService = virtualKeyAdminService;
  }

  /** 分页查询本企业成员虚拟 Key 列表（从网关现读明文）。 */
  @GetMapping
  public Result<VirtualKeyListVO> list(
      @PathVariable String tenantId,
      @RequestParam(required = false) String q,
      @RequestParam(required = false) Integer page,
      @RequestParam(required = false) Integer pageSize) {
    return Result.ok(virtualKeyAdminService.list(tenantId, q, page, pageSize));
  }
}
