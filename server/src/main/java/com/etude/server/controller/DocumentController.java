package com.etude.server.controller;

import com.etude.server.common.Result;
import com.etude.server.dto.DocumentListQuery;
import com.etude.server.dto.LockAcquireRequest;
import com.etude.server.service.DocumentService;
import com.etude.server.vo.DocumentDetailVO;
import com.etude.server.vo.DocumentListVO;
import com.etude.server.vo.ImageUploadVO;
import com.etude.server.vo.LockResultVO;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** 文档列表 / 文档页信息 / 写锁（FEAT-A-15-1、15-2、15-5、15-6 的最小实现）。 */
@RestController
@RequestMapping("/api/tenants/{tenantId}/documents")
public class DocumentController {

  private final DocumentService documentService;

  public DocumentController(DocumentService documentService) {
    this.documentService = documentService;
  }

  /** 查询当前成员可见的在线文档列表。 */
  @GetMapping
  public Result<DocumentListVO> list(
      @PathVariable String tenantId, @ModelAttribute DocumentListQuery query) {
    return Result.ok(documentService.list(tenantId, query));
  }

  /** 查询在线文档元信息、项目角色及当前用户读写权限。 */
  @GetMapping("/{documentId}")
  public Result<DocumentDetailVO> detail(
      @PathVariable String tenantId, @PathVariable String documentId) {
    return Result.ok(documentService.detail(tenantId, documentId));
  }

  /** 申请文档写锁（保留接口，网页端多人编辑不再使用）。 */
  @PostMapping("/{documentId}/locks")
  public ResponseEntity<Result<LockResultVO>> acquire(
      @PathVariable String tenantId,
      @PathVariable String documentId,
      @RequestBody(required = false) LockAcquireRequest request) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(Result.ok(documentService.acquireLock(tenantId, documentId, request)));
  }

  /** 释放本人持有的文档写锁（保留接口）。 */
  @DeleteMapping("/{documentId}/locks")
  public Result<LockResultVO> release(
      @PathVariable String tenantId, @PathVariable String documentId) {
    return Result.ok(documentService.releaseLock(tenantId, documentId));
  }

  /**
   * 上传文档图片。需要登录 + 对该文档可写；只接收 PNG / JPEG / GIF / WebP。
   */
  @PostMapping("/{documentId}/images")
  public ResponseEntity<Result<ImageUploadVO>> uploadImage(
      @PathVariable String tenantId,
      @PathVariable String documentId,
      @RequestParam(value = "file", required = false) MultipartFile file) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(Result.ok(documentService.uploadImage(tenantId, documentId, file)));
  }
}
