package com.etude.server.controller;

import com.etude.server.common.Result;
import com.etude.server.dto.AdminAppointRequest;
import com.etude.server.service.MemberAdminService;
import com.etude.server.vo.AdminListVO;
import com.etude.server.vo.MemberVO;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 管理员（企业控制台 A-06）：任命与撤销仅 owner。 */
@RestController
@RequestMapping("/api/tenants/{tenantId}/admins")
public class AdminController {

  private final MemberAdminService memberAdminService;

  public AdminController(MemberAdminService memberAdminService) {
    this.memberAdminService = memberAdminService;
  }

  /** 分页查询企业主管理员与副管理员列表。 */
  @GetMapping
  public Result<AdminListVO> list(
      @PathVariable String tenantId,
      @RequestParam(value = "page", required = false) Integer page,
      @RequestParam(value = "pageSize", required = false) Integer pageSize) {
    return Result.ok(memberAdminService.listAdmins(tenantId, page, pageSize));
  }

  /** 任命普通成员为副管理员（仅主管理员可操作）。 */
  @PostMapping
  public Result<MemberVO> appoint(
      @PathVariable String tenantId,
      @Valid @RequestBody AdminAppointRequest request,
      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
    return Result.ok(memberAdminService.appointAdmin(tenantId, request, idempotencyKey));
  }

  /** 撤销副管理员身份，恢复为普通成员（仅主管理员可操作）。 */
  @DeleteMapping("/{memberId}")
  public ResponseEntity<Void> revoke(
      @PathVariable String tenantId, @PathVariable String memberId) {
    memberAdminService.revokeAdmin(tenantId, memberId);
    return ResponseEntity.noContent().build();
  }
}
