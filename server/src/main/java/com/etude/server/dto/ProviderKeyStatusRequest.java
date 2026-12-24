package com.etude.server.dto;

import jakarta.validation.constraints.NotNull;

/** 启用或停用供应商密钥。 */
public class ProviderKeyStatusRequest {

  @NotNull(message = "enabled 不能为空")
  private Boolean enabled;

  @NotNull(message = "version 不能为空")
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
