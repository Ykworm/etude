package com.etude.server.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 新建部门请求。 */
public class DepartmentCreateRequest {

  @NotBlank(message = "部门名称不能为空")
  @Size(max = 30, message = "部门名称不能超过 30 个字符")
  private String name;

  private String leadMemberId;

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public String getLeadMemberId() {
    return leadMemberId;
  }

  public void setLeadMemberId(String leadMemberId) {
    this.leadMemberId = leadMemberId;
  }
}
