package com.tako.server.controller;

import com.tako.server.common.Result;
import com.tako.server.dto.MemberCreateRequest;
import com.tako.server.dto.MemberDepartmentRequest;
import com.tako.server.dto.MemberListQuery;
import com.tako.server.service.MemberAdminService;
import com.tako.server.vo.ImportResultVO;
import com.tako.server.vo.MemberListVO;
import com.tako.server.vo.MemberProjectListVO;
import com.tako.server.vo.MemberVO;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** 成员与管理员操作（企业控制台 A-02 / A-03 / A-04）。 */
@RestController
@RequestMapping("/api/tenants/{tenantId}/members")
public class MemberController {

  private final MemberAdminService memberAdminService;

  public MemberController(MemberAdminService memberAdminService) {
    this.memberAdminService = memberAdminService;
  }

  @GetMapping
  public Result<MemberListVO> list(
      @PathVariable String tenantId, @ModelAttribute MemberListQuery query) {
    return Result.ok(memberAdminService.listMembers(tenantId, query));
  }

  @PostMapping
  public Result<MemberVO> create(
      @PathVariable String tenantId,
      @Valid @RequestBody MemberCreateRequest request,
      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
    return Result.ok(memberAdminService.createMember(tenantId, request, idempotencyKey));
  }

  @PostMapping("/import")
  public Result<ImportResultVO> importMembers(
      @PathVariable String tenantId,
      @RequestParam(value = "file", required = false) MultipartFile file,
      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
    return Result.ok(memberAdminService.importMembers(tenantId, file, idempotencyKey));
  }

  @GetMapping("/{memberId}")
  public Result<MemberVO> detail(@PathVariable String tenantId, @PathVariable String memberId) {
    return Result.ok(memberAdminService.getMember(tenantId, memberId));
  }

  @GetMapping("/{memberId}/projects")
  public Result<MemberProjectListVO> projects(
      @PathVariable String tenantId, @PathVariable String memberId) {
    return Result.ok(memberAdminService.listMemberProjects(tenantId, memberId));
  }

  @PostMapping("/{memberId}/deactivate")
  public Result<MemberVO> deactivate(
      @PathVariable String tenantId,
      @PathVariable String memberId,
      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
    return Result.ok(memberAdminService.deactivateMember(tenantId, memberId, idempotencyKey));
  }

  @PostMapping("/{memberId}/activate")
  public Result<MemberVO> activate(
      @PathVariable String tenantId,
      @PathVariable String memberId,
      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
    return Result.ok(memberAdminService.activateMember(tenantId, memberId, idempotencyKey));
  }

  @PostMapping("/{memberId}/rotate-key")
  public Result<MemberVO> rotateKey(
      @PathVariable String tenantId,
      @PathVariable String memberId,
      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
    return Result.ok(memberAdminService.rotateKey(tenantId, memberId, idempotencyKey));
  }

  @PostMapping("/{memberId}/department")
  public Result<MemberVO> changeDepartment(
      @PathVariable String tenantId,
      @PathVariable String memberId,
      @Valid @RequestBody MemberDepartmentRequest request,
      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
    return Result.ok(
        memberAdminService.changeDepartment(tenantId, memberId, request, idempotencyKey));
  }
}
