package com.etude.server.dto;

import com.etude.server.common.BizConstants;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 客户端退出请求：吊销该设备的访问令牌与刷新令牌。 */
public class ClientLogoutRequest {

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
