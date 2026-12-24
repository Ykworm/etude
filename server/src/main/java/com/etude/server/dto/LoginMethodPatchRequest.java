package com.etude.server.dto;

import jakarta.validation.constraints.NotNull;

/** 开关登录方式请求。 */
public class LoginMethodPatchRequest {

  @NotNull(message = "enabled 不能为空")
  private Boolean enabled;

  private Integer version;

  public Boolean getEnabled() {
    return enabled;
  }

  public void setEnabled(Boolean enabled) {
    this.enabled = enabled;
  }

  public Integer getVersion() {
    return version;
  }

  public void setVersion(Integer version) {
    this.version = version;
  }
}
