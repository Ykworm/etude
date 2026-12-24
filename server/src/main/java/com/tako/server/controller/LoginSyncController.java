package com.tako.server.controller;

import com.tako.server.common.Result;
import com.tako.server.dto.LoginMethodPatchRequest;
import com.tako.server.dto.SyncConfigPatchRequest;
import com.tako.server.dto.SyncLogQuery;
import com.tako.server.dto.SyncRunRequest;
import com.tako.server.service.OrgSettingsService;
import com.tako.server.vo.LoginMethodListVO;
import com.tako.server.vo.LoginMethodVO;
import com.tako.server.vo.SyncConfigListVO;
import com.tako.server.vo.SyncConfigVO;
import com.tako.server.vo.SyncLogListVO;
import com.tako.server.vo.SyncLogVO;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 登录与同步（企业控制台 A-07）。 */
@RestController
@RequestMapping("/api/tenants/{tenantId}")
public class LoginSyncController {

  private final OrgSettingsService orgSettingsService;

  public LoginSyncController(OrgSettingsService orgSettingsService) {
    this.orgSettingsService = orgSettingsService;
  }

  @GetMapping("/login-methods")
  public Result<LoginMethodListVO> loginMethods(@PathVariable String tenantId) {
    return Result.ok(orgSettingsService.listLoginMethods(tenantId));
  }

  @PatchMapping("/login-methods/{methodId}")
  public Result<LoginMethodVO> updateLoginMethod(
      @PathVariable String tenantId,
      @PathVariable String methodId,
      @Valid @RequestBody LoginMethodPatchRequest request) {
    return Result.ok(orgSettingsService.updateLoginMethod(tenantId, methodId, request));
  }

  @GetMapping("/sync-config")
  public Result<SyncConfigListVO> syncConfig(@PathVariable String tenantId) {
    return Result.ok(orgSettingsService.listSyncConfig(tenantId));
  }

  @PatchMapping("/sync-config")
  public Result<SyncConfigVO> updateSyncConfig(
      @PathVariable String tenantId, @Valid @RequestBody SyncConfigPatchRequest request) {
    return Result.ok(orgSettingsService.updateSyncConfig(tenantId, request));
  }

  @GetMapping("/sync-logs")
  public Result<SyncLogListVO> syncLogs(
      @PathVariable String tenantId, @ModelAttribute SyncLogQuery query) {
    return Result.ok(orgSettingsService.listSyncLogs(tenantId, query));
  }

  @PostMapping("/sync-config/run")
  public Result<SyncLogVO> runSync(
      @PathVariable String tenantId, @Valid @RequestBody SyncRunRequest request) {
    return Result.ok(orgSettingsService.runSync(tenantId, request));
  }
}
