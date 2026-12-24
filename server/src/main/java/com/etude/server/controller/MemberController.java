package com.etude.server.controller;

import com.etude.server.common.Result;
import com.etude.server.dto.MemberCreateRequest;
import com.etude.server.dto.MemberDepartmentRequest;
import com.etude.server.dto.MemberListQuery;
import com.etude.server.service.MemberAdminService;
import com.etude.server.vo.ImportResultVO;
import com.etude.server.vo.MemberListVO;
import com.etude.server.vo.MemberProjectListVO;
import com.etude.server.vo.MemberVO;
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

  /** 按条件分页查询企业成员列表。 */
  @GetMapping
  public Result<MemberListVO> list(
      @PathVariable String tenantId, @ModelAttribute MemberListQuery query) {
    return Result.ok(memberAdminService.listMembers(tenantId, query));
  }

  /** 手动添加单个成员并在网关创建虚拟 Key。 */
  @PostMapping
  public Result<MemberVO> create(
      @PathVariable String tenantId,
      @Valid @RequestBody MemberCreateRequest request,
      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
    return Result.ok(memberAdminService.createMember(tenantId, request, idempotencyKey));
  }

  /** 上传 CSV 或 XLSX 文件批量导入企业成员。 */
  @PostMapping("/import")
  public Result<ImportResultVO> importMembers(
      @PathVariable String tenantId,
      @RequestParam(value = "file", required = false) MultipartFile file,
      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
    return Result.ok(memberAdminService.importMembers(tenantId, file, idempotencyKey));
  }

  /** 查询成员详情、虚拟 Key 状态及近 30 天模型用量。 */
  @GetMapping("/{memberId}")
  public Result<MemberVO> detail(@PathVariable String tenantId, @PathVariable String memberId) {
    return Result.ok(memberAdminService.getMember(tenantId, memberId));
  }

  /** 查询成员在本企业内参加的项目列表。 */
  @GetMapping("/{memberId}/projects")
  public Result<MemberProjectListVO> projects(
      @PathVariable String tenantId, @PathVariable String memberId) {
    return Result.ok(memberAdminService.listMemberProjects(tenantId, memberId));
  }

  /** 停用成员：吊销登录令牌、停用并删除网关虚拟 Key。 */
  @PostMapping("/{memberId}/deactivate")
  public Result<MemberVO> deactivate(
      @PathVariable String tenantId,
      @PathVariable String memberId,
      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
    return Result.ok(memberAdminService.deactivateMember(tenantId, memberId, idempotencyKey));
  }

  /** 启用已停用成员并重建网关虚拟 Key。 */
  @PostMapping("/{memberId}/activate")
  public Result<MemberVO> activate(
      @PathVariable String tenantId,
      @PathVariable String memberId,
      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
    return Result.ok(memberAdminService.activateMember(tenantId, memberId, idempotencyKey));
  }

  /** 轮换成员虚拟 Key，响应中一次性返回新密钥明文。 */
  @PostMapping("/{memberId}/rotate-key")
  public Result<MemberVO> rotateKey(
      @PathVariable String tenantId,
      @PathVariable String memberId,
      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
    return Result.ok(memberAdminService.rotateKey(tenantId, memberId, idempotencyKey));
  }

  /** 调整成员所属部门并同步更新网关 Team 归属。 */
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
