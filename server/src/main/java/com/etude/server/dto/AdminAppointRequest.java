package com.etude.server.dto;

import jakarta.validation.constraints.NotBlank;

/** 任命副管理员请求。 */
public class AdminAppointRequest {

  @NotBlank(message = "成员编号不能为空")
  private String memberId;

  public String getMemberId() {
    return memberId;
  }

  public void setMemberId(String memberId) {
    this.memberId = memberId;
  }
}
