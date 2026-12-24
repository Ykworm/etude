package com.tako.server.service;

import com.tako.server.dto.LoginMethodPatchRequest;
import com.tako.server.dto.SettingsUpdateRequest;
import com.tako.server.dto.SyncConfigPatchRequest;
import com.tako.server.dto.SyncLogQuery;
import com.tako.server.dto.SyncRunRequest;
import com.tako.server.vo.LoginMethodListVO;
import com.tako.server.vo.LoginMethodVO;
import com.tako.server.vo.SettingsVO;
import com.tako.server.vo.SyncConfigListVO;
import com.tako.server.vo.SyncConfigVO;
import com.tako.server.vo.SyncLogListVO;
import com.tako.server.vo.SyncLogVO;

/** 登录与同步（A-07）与企业设置（A-21）。 */
public interface OrgSettingsService {

  LoginMethodListVO listLoginMethods(String tenantId);

  LoginMethodVO updateLoginMethod(
      String tenantId, String methodId, LoginMethodPatchRequest request);

  SyncConfigListVO listSyncConfig(String tenantId);

  SyncConfigVO updateSyncConfig(String tenantId, SyncConfigPatchRequest request);

  SyncLogListVO listSyncLogs(String tenantId, SyncLogQuery query);

  SyncLogVO runSync(String tenantId, SyncRunRequest request);

  SettingsVO getSettings(String tenantId);

  SettingsVO updateSettings(String tenantId, SettingsUpdateRequest request);
}
