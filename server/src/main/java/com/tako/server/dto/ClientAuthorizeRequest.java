package com.tako.server.dto;

import com.tako.server.common.BizConstants;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 客户端登录授权请求：网页登录态下确认把本企业身份授权给指定设备。 */
public class ClientAuthorizeRequest {

  @NotBlank(message = "deviceId 不能为空")
  @Size(max = BizConstants.CLIENT_DEVICE_ID_MAX_LENGTH, message = "deviceId 过长")
  private String deviceId;

  @NotBlank(message = "redirectUri 不能为空")
  @Size(max = BizConstants.CLIENT_REDIRECT_URI_MAX_LENGTH, message = "redirectUri 过长")
  private String redirectUri;

  public String getDeviceId() {
    return deviceId;
  }

  public void setDeviceId(String deviceId) {
    this.deviceId = deviceId;
  }

  public String getRedirectUri() {
    return redirectUri;
  }

  public void setRedirectUri(String redirectUri) {
    this.redirectUri = redirectUri;
  }
}
