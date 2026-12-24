package com.etude.server.dto;

import jakarta.validation.constraints.NotBlank;

/** 修改组织架构同步配置请求：enabled 为开关；range + cron 为同步范围 / 频率。 */
public class SyncConfigPatchRequest {

  @NotBlank(message = "同步来源不能为空")
  private String methodId;

  private Boolean enabled;
  private String range;
  private String cron;
  private Integer version;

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

  public String getRange() {
    return range;
  }

  public void setRange(String range) {
    this.range = range;
  }

  public String getCron() {
    return cron;
  }

  public void setCron(String cron) {
    this.cron = cron;
  }

  public Integer getVersion() {
    return version;
  }

  public void setVersion(Integer version) {
    this.version = version;
  }
}
