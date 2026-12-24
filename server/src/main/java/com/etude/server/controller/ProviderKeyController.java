package com.etude.server.controller;

import com.etude.server.common.Result;
import com.etude.server.dto.ProviderKeyCreateRequest;
import com.etude.server.dto.ProviderKeyDiscoverRequest;
import com.etude.server.dto.ProviderKeyStatusRequest;
import com.etude.server.dto.ProviderKeyUpdateRequest;
import com.etude.server.service.ProviderKeyService;
import com.etude.server.vo.ProviderKeyDeletedVO;
import com.etude.server.vo.ProviderKeyListVO;
import com.etude.server.vo.ProviderKeyVO;
import com.etude.server.vo.ProviderModelDiscoverVO;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 企业控制台供应商密钥（FEAT-A08-10～14）。 */
@RestController
@RequestMapping("/api/tenants/{tenantId}/provider-keys")
public class ProviderKeyController {

  private final ProviderKeyService providerKeyService;

  public ProviderKeyController(ProviderKeyService providerKeyService) {
    this.providerKeyService = providerKeyService;
  }

  /** 查询本企业已配置的模型供应商密钥列表与可选供应商目录。 */
  @GetMapping
  public Result<ProviderKeyListVO> list(
      @PathVariable String tenantId,
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String provider,
      @RequestParam(required = false) Boolean enabled,
      @RequestParam(required = false) Integer page,
      @RequestParam(required = false) Integer pageSize) {
    return Result.ok(providerKeyService.listKeys(tenantId, q, provider, enabled, page, pageSize));
  }

  /** 使用传入 Key 或已保存 Key 向网关探测可用模型列表。 */
  @PostMapping("/discover-models")
  public Result<ProviderModelDiscoverVO> discover(
      @PathVariable String tenantId, @Valid @RequestBody ProviderKeyDiscoverRequest request) {
    return Result.ok(providerKeyService.discoverModels(tenantId, request));
  }

  /** 新增供应商密钥（真 Key 只写入网关）并同步成员虚拟 Key 放行列表。 */
  @PostMapping
  public ResponseEntity<Result<ProviderKeyVO>> create(
      @PathVariable String tenantId,
      @Valid @RequestBody ProviderKeyCreateRequest request,
      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(Result.ok(providerKeyService.createKey(tenantId, request, idempotencyKey)));
  }

  /** 更新供应商密钥名称、密钥值、可用模型或启用状态。 */
  @PutMapping("/{keyId}")
  public Result<ProviderKeyVO> update(
      @PathVariable String tenantId,
      @PathVariable String keyId,
      @Valid @RequestBody ProviderKeyUpdateRequest request) {
    return Result.ok(providerKeyService.updateKey(tenantId, keyId, request));
  }

  /** 启用或停用指定供应商密钥并重刷成员虚拟 Key。 */
  @PatchMapping("/{keyId}/status")
  public Result<ProviderKeyVO> updateStatus(
      @PathVariable String tenantId,
      @PathVariable String keyId,
      @Valid @RequestBody ProviderKeyStatusRequest request) {
    return Result.ok(providerKeyService.updateStatus(tenantId, keyId, request));
  }

  /** 删除供应商密钥：先切断成员放行，再从网关删除真 Key。 */
  @DeleteMapping("/{keyId}")
  public Result<ProviderKeyDeletedVO> delete(
      @PathVariable String tenantId, @PathVariable String keyId) {
    return Result.ok(providerKeyService.deleteKey(tenantId, keyId));
  }
}
