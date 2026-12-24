package com.etude.server.dto;

import com.etude.server.common.BizConstants;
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

  /** PKCE code_challenge（S256 的 Base64URL 无填充值），客户端登录应带上。 */
  @Size(max = BizConstants.CLIENT_PKCE_VALUE_MAX_LENGTH, message = "codeChallenge 过长")
  private String codeChallenge;

  /** 只支持 S256，留空按 S256 处理。 */
  @Size(max = 16, message = "codeChallengeMethod 过长")
  private String codeChallengeMethod;

  /** 防串会话的随机串，原样带回重定向地址。 */
  @Size(max = BizConstants.CLIENT_STATE_MAX_LENGTH, message = "state 过长")
  private String state;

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

  public String getCodeChallenge() {
    return codeChallenge;
  }

  public void setCodeChallenge(String codeChallenge) {
    this.codeChallenge = codeChallenge;
  }

  public String getCodeChallengeMethod() {
    return codeChallengeMethod;
  }

  public void setCodeChallengeMethod(String codeChallengeMethod) {
    this.codeChallengeMethod = codeChallengeMethod;
  }

  public String getState() {
    return state;
  }

  public void setState(String state) {
    this.state = state;
  }
}
