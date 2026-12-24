package com.tako.server.controller;

import com.tako.server.common.Result;
import com.tako.server.dto.ProviderKeyCreateRequest;
import com.tako.server.dto.ProviderKeyDiscoverRequest;
import com.tako.server.dto.ProviderKeyStatusRequest;
import com.tako.server.dto.ProviderKeyUpdateRequest;
import com.tako.server.service.ProviderKeyService;
import com.tako.server.vo.ProviderKeyDeletedVO;
import com.tako.server.vo.ProviderKeyListVO;
import com.tako.server.vo.ProviderKeyVO;
import com.tako.server.vo.ProviderModelDiscoverVO;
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

  @PostMapping("/discover-models")
  public Result<ProviderModelDiscoverVO> discover(
      @PathVariable String tenantId, @Valid @RequestBody ProviderKeyDiscoverRequest request) {
    return Result.ok(providerKeyService.discoverModels(tenantId, request));
  }

  @PostMapping
  public ResponseEntity<Result<ProviderKeyVO>> create(
      @PathVariable String tenantId,
      @Valid @RequestBody ProviderKeyCreateRequest request,
      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(Result.ok(providerKeyService.createKey(tenantId, request, idempotencyKey)));
  }

  @PutMapping("/{keyId}")
  public Result<ProviderKeyVO> update(
      @PathVariable String tenantId,
      @PathVariable String keyId,
      @Valid @RequestBody ProviderKeyUpdateRequest request) {
    return Result.ok(providerKeyService.updateKey(tenantId, keyId, request));
  }

  @PatchMapping("/{keyId}/status")
  public Result<ProviderKeyVO> updateStatus(
      @PathVariable String tenantId,
      @PathVariable String keyId,
      @Valid @RequestBody ProviderKeyStatusRequest request) {
    return Result.ok(providerKeyService.updateStatus(tenantId, keyId, request));
  }

  @DeleteMapping("/{keyId}")
  public Result<ProviderKeyDeletedVO> delete(
      @PathVariable String tenantId, @PathVariable String keyId) {
    return Result.ok(providerKeyService.deleteKey(tenantId, keyId));
  }
}
