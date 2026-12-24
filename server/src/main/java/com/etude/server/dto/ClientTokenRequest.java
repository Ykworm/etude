package com.etude.server.dto;

import com.etude.server.common.BizConstants;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 客户端换令牌请求：一次性授权码 + deviceId + PKCE code_verifier。 */
public class ClientTokenRequest {

  @NotBlank(message = "code 不能为空")
  @Size(max = 64, message = "code 过长")
  private String code;

  @NotBlank(message = "deviceId 不能为空")
  @Size(max = BizConstants.CLIENT_DEVICE_ID_MAX_LENGTH, message = "deviceId 过长")
  private String deviceId;

  @NotBlank(message = "codeVerifier 不能为空")
  @Size(max = BizConstants.CLIENT_PKCE_VALUE_MAX_LENGTH, message = "codeVerifier 过长")
  private String codeVerifier;

  /** 客户端平台，如 macos / windows / linux；可空。 */
  @Size(max = BizConstants.CLIENT_PLATFORM_MAX_LENGTH, message = "platform 过长")
  private String platform;

  public String getCode() {
    return code;
  }

  public void setCode(String code) {
    this.code = code;
  }

  public String getDeviceId() {
    return deviceId;
  }

  public void setDeviceId(String deviceId) {
    this.deviceId = deviceId;
  }

  public String getCodeVerifier() {
    return codeVerifier;
  }

  public void setCodeVerifier(String codeVerifier) {
    this.codeVerifier = codeVerifier;
  }

  public String getPlatform() {
    return platform;
  }

  public void setPlatform(String platform) {
    this.platform = platform;
  }
}
