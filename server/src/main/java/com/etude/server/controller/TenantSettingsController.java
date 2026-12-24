package com.etude.server.controller;

import com.etude.server.common.Result;
import com.etude.server.dto.SettingsUpdateRequest;
import com.etude.server.service.OrgSettingsService;
import com.etude.server.vo.SettingsVO;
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

  /** 查询企业基础设置与成员/部门/项目统计。 */
  @GetMapping
  public Result<SettingsVO> get(@PathVariable String tenantId) {
    return Result.ok(orgSettingsService.getSettings(tenantId));
  }

  /** 更新企业名称与标识，同步更新网关 Customer 名称。 */
  @PatchMapping
  public Result<SettingsVO> update(
      @PathVariable String tenantId, @Valid @RequestBody SettingsUpdateRequest request) {
    return Result.ok(orgSettingsService.updateSettings(tenantId, request));
  }
}
