package com.etude.server.entity;

import com.baomidou.mybatisplus.annotation.TableName;

/** 项目成员表 {@code project_member}。复合主键，查询走自定义 SQL。 */
@TableName("project_member")
public class ProjectMemberDO {

  private String projectId;
  private String memberId;
  private String projectRole;

  public String getProjectId() {
    return projectId;
  }

  public void setProjectId(String projectId) {
    this.projectId = projectId;
  }

  public String getMemberId() {
    return memberId;
  }

  public void setMemberId(String memberId) {
    this.memberId = memberId;
  }

  public String getProjectRole() {
    return projectRole;
  }

  public void setProjectRole(String projectRole) {
    this.projectRole = projectRole;
  }
}
