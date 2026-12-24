package com.etude.server.dto;

import com.etude.server.common.BizConstants;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 客户端刷新令牌请求：旧 refreshToken 一次性轮换，绑定 deviceId。 */
public class ClientRefreshRequest {

  @NotBlank(message = "refreshToken 不能为空")
  @Size(max = 128, message = "refreshToken 过长")
  private String refreshToken;

  @NotBlank(message = "deviceId 不能为空")
  @Size(max = BizConstants.CLIENT_DEVICE_ID_MAX_LENGTH, message = "deviceId 过长")
  private String deviceId;

  public String getRefreshToken() {
    return refreshToken;
  }

  public void setRefreshToken(String refreshToken) {
    this.refreshToken = refreshToken;
  }

  public String getDeviceId() {
    return deviceId;
  }

  public void setDeviceId(String deviceId) {
    this.deviceId = deviceId;
  }
}
