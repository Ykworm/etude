package com.etude.server.entity;

import java.time.OffsetDateTime;

/** 部门查询行：部门字段 + 负责人姓名 / 角色 + 成员数。 */
public class DepartmentRow {

  private String id;
  private String tenantId;
  private String name;
  private String leadMemberId;
  private String leadName;
  private String leadRole;
  private Long memberCount;
  private Integer version;
  private String gatewayTeamId;
  private OffsetDateTime createdAt;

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

  public String getLeadMemberId() {
    return leadMemberId;
  }

  public void setLeadMemberId(String leadMemberId) {
    this.leadMemberId = leadMemberId;
  }

  public String getLeadName() {
    return leadName;
  }

  public void setLeadName(String leadName) {
    this.leadName = leadName;
  }

  public String getLeadRole() {
    return leadRole;
  }

  public void setLeadRole(String leadRole) {
    this.leadRole = leadRole;
  }

  public Long getMemberCount() {
    return memberCount;
  }

  public void setMemberCount(Long memberCount) {
    this.memberCount = memberCount;
  }

  public Integer getVersion() {
    return version;
  }

  public void setVersion(Integer version) {
    this.version = version;
  }

  public String getGatewayTeamId() {
    return gatewayTeamId;
  }

  public void setGatewayTeamId(String gatewayTeamId) {
    this.gatewayTeamId = gatewayTeamId;
  }

  public OffsetDateTime getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(OffsetDateTime createdAt) {
    this.createdAt = createdAt;
  }
}
