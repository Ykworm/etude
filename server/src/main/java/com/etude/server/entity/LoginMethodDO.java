package com.etude.server.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import java.time.OffsetDateTime;

/** 登录方式与组织架构同步配置表 {@code login_method}（复合主键，按 tenant_id + method_id 查改）。 */
@TableName("login_method")
public class LoginMethodDO {

  private String tenantId;
  private String methodId;
  private Boolean enabled;
  private Boolean syncEnabled;
  private String syncRange;
  private String syncCron;
  private OffsetDateTime lastSyncAt;
  private Integer version;

  public String getTenantId() {
    return tenantId;
  }

  public void setTenantId(String tenantId) {
    this.tenantId = tenantId;
  }

  public String getMethodId() {
    return methodId;
  }

  public void setMethodId(String methodId) {
    this.methodId = methodId;
  }

  public Boolean getEnabled() {
    return enabled;
  }

  public void setEnabled(Boolean enabled) {
    this.enabled = enabled;
  }

  public Boolean getSyncEnabled() {
    return syncEnabled;
  }

  public void setSyncEnabled(Boolean syncEnabled) {
    this.syncEnabled = syncEnabled;
  }

  public String getSyncRange() {
    return syncRange;
  }

  public void setSyncRange(String syncRange) {
    this.syncRange = syncRange;
  }

  public String getSyncCron() {
    return syncCron;
  }

  public void setSyncCron(String syncCron) {
    this.syncCron = syncCron;
  }

  public OffsetDateTime getLastSyncAt() {
    return lastSyncAt;
  }

  public void setLastSyncAt(OffsetDateTime lastSyncAt) {
    this.lastSyncAt = lastSyncAt;
  }

  public Integer getVersion() {
    return version;
  }

  public void setVersion(Integer version) {
    this.version = version;
  }
}
