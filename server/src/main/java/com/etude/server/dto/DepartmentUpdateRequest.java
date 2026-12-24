package com.etude.server.dto;

import jakarta.validation.constraints.Size;

/** 编辑部门请求：name / leadMemberId / version 都可选；leadMemberId 传空字符串表示清空负责人。 */
public class DepartmentUpdateRequest {

  @Size(max = 30, message = "部门名称不能超过 30 个字符")
  private String name;

  private String leadMemberId;
  private Integer version;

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

  public Integer getVersion() {
    return version;
  }

  public void setVersion(Integer version) {
    this.version = version;
  }
}
