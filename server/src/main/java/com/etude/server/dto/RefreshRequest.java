package com.etude.server.dto;

import com.etude.server.common.BizConstants;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 网页刷新令牌请求：旧 refreshToken 一次性轮换。 */
public class RefreshRequest {

  @NotBlank(message = "refreshToken 不能为空")
  @Size(max = BizConstants.WEB_REFRESH_TOKEN_MAX_LENGTH, message = "refreshToken 过长")
  private String refreshToken;

  public String getRefreshToken() {
    return refreshToken;
  }

  public void setRefreshToken(String refreshToken) {
    this.refreshToken = refreshToken;
  }
}
