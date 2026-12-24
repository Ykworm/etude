package com.etude.server.dto;

import jakarta.validation.constraints.NotBlank;

/** 立即同步请求。 */
public class SyncRunRequest {

  @NotBlank(message = "同步来源不能为空")
  private String methodId;

  public String getMethodId() {
    return methodId;
  }

  public void setMethodId(String methodId) {
    this.methodId = methodId;
  }
}
