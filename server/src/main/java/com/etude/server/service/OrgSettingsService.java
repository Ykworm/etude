package com.etude.server.service;

import com.etude.server.dto.LoginMethodPatchRequest;
import com.etude.server.dto.SettingsUpdateRequest;
import com.etude.server.dto.SyncConfigPatchRequest;
import com.etude.server.dto.SyncLogQuery;
import com.etude.server.dto.SyncRunRequest;
import com.etude.server.vo.LoginMethodListVO;
import com.etude.server.vo.LoginMethodVO;
import com.etude.server.vo.SettingsVO;
import com.etude.server.vo.SyncConfigListVO;
import com.etude.server.vo.SyncConfigVO;
import com.etude.server.vo.SyncLogListVO;
import com.etude.server.vo.SyncLogVO;

/** 登录与同步（A-07）与企业设置（A-21）。 */
public interface OrgSettingsService {

  /** 查询企业支持的登录方式（账号密码/企微/飞书）及同步摘要。 */
  LoginMethodListVO listLoginMethods(String tenantId);

  /** 开启或关闭指定登录方式，至少保留一种开启。 */
  LoginMethodVO updateLoginMethod(
      String tenantId, String methodId, LoginMethodPatchRequest request);

  /** 查询企微/飞书组织架构同步配置。 */
  SyncConfigListVO listSyncConfig(String tenantId);

  /** 修改自动同步开关、同步范围及调度周期。 */
  SyncConfigVO updateSyncConfig(String tenantId, SyncConfigPatchRequest request);

  /** 按条件分页查询组织架构同步日志。 */
  SyncLogListVO listSyncLogs(String tenantId, SyncLogQuery query);

  /** 手动触发一次组织架构同步。 */
  SyncLogVO runSync(String tenantId, SyncRunRequest request);

  /** 获取企业基础设置及成员、部门、项目统计。 */
  SettingsVO getSettings(String tenantId);

  /** 修改企业名称与标识，同步更新网关 Customer 名称。 */
  SettingsVO updateSettings(String tenantId, SettingsUpdateRequest request);
}
