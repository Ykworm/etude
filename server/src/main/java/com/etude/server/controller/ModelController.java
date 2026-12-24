package com.etude.server.controller;

import com.etude.server.common.Result;
import com.etude.server.service.ProviderKeyService;
import com.etude.server.vo.ModelListVO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 本企业启用密钥覆盖的模型列表（FEAT-A08-02）。 */
@RestController
@RequestMapping("/api/tenants/{tenantId}/models")
public class ModelController {

  private final ProviderKeyService providerKeyService;

  public ModelController(ProviderKeyService providerKeyService) {
    this.providerKeyService = providerKeyService;
  }

  /** 查询本企业启用密钥所覆盖的可用模型列表。 */
  @GetMapping
  public Result<ModelListVO> list(
      @PathVariable String tenantId,
      @RequestParam(required = false) String q,
      @RequestParam(required = false) Integer page,
      @RequestParam(required = false) Integer pageSize) {
    return Result.ok(providerKeyService.listModels(tenantId, q, page, pageSize));
  }
}
