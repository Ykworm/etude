package com.tako.server.controller;

import com.tako.server.common.Result;
import com.tako.server.dto.SettingsUpdateRequest;
import com.tako.server.service.OrgSettingsService;
import com.tako.server.vo.SettingsVO;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 企业设置（企业控制台 A-21）。 */
@RestController
@RequestMapping("/api/tenants/{tenantId}/settings")
public class TenantSettingsController {

  private final OrgSettingsService orgSettingsService;

  public TenantSettingsController(OrgSettingsService orgSettingsService) {
    this.orgSettingsService = orgSettingsService;
  }

  @GetMapping
  public Result<SettingsVO> get(@PathVariable String tenantId) {
    return Result.ok(orgSettingsService.getSettings(tenantId));
  }

  @PatchMapping
  public Result<SettingsVO> update(
      @PathVariable String tenantId, @Valid @RequestBody SettingsUpdateRequest request) {
    return Result.ok(orgSettingsService.updateSettings(tenantId, request));
  }
}
