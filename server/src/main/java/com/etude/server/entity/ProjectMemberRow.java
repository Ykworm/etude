package com.etude.server.entity;

import java.time.OffsetDateTime;

/** 成员视角下的项目查询行：项目字段 + 角色、负责人、文档数。 */
public class ProjectMemberRow {

  private String id;
  private String tenantId;
  private String name;
  private String description;
  private String status;
  private OffsetDateTime createdAt;
  private String myRole;
  private String leadId;
  private String leadName;
  private Long docCount;

  public String getId() {
    return id;
  }

  public void setId(String id) {
    this.id = id;
  }

  public String getTenantId() {
    return tenantId;
  }

  public void setTenantId(String tenantId) {
    this.tenantId = tenantId;
  }

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public String getDescription() {
    return description;
  }

  public void setDescription(String description) {
    this.description = description;
  }

  public String getStatus() {
    return status;
  }

  public void setStatus(String status) {
    this.status = status;
  }

  public OffsetDateTime getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(OffsetDateTime createdAt) {
    this.createdAt = createdAt;
  }

  public String getMyRole() {
    return myRole;
  }

  public void setMyRole(String myRole) {
    this.myRole = myRole;
  }

  public String getLeadId() {
    return leadId;
  }

  public void setLeadId(String leadId) {
    this.leadId = leadId;
  }

  public String getLeadName() {
    return leadName;
  }

  public void setLeadName(String leadName) {
    this.leadName = leadName;
  }

  public Long getDocCount() {
    return docCount;
  }

  public void setDocCount(Long docCount) {
    this.docCount = docCount;
  }
}
