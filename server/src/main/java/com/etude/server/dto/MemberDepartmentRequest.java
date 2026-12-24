package com.etude.server.dto;

import jakarta.validation.constraints.NotBlank;

/** 调整成员部门请求。 */
public class MemberDepartmentRequest {

  @NotBlank(message = "目标部门不能为空")
  private String deptId;

  private Integer version;

  public String getDeptId() {
    return deptId;
  }

  public void setDeptId(String deptId) {
    this.deptId = deptId;
  }

  public Integer getVersion() {
    return version;
  }

  public void setVersion(Integer version) {
    this.version = version;
  }
}
