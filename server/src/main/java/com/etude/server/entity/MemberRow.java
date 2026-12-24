package com.etude.server.entity;

import java.time.OffsetDateTime;

/** 成员列表 / 详情查询行：成员字段 + 部门名 + 虚拟 Key 投影。 */
public class MemberRow {

  private String id;
  private String tenantId;
  private String name;
  private String account;
  private String email;
  private String phone;
  private String deptId;
  private String deptName;
  private String role;
  private String status;
  private String source;
  private Integer version;
  private OffsetDateTime lastLoginAt;
  private OffsetDateTime appointedAt;
  private OffsetDateTime createdAt;
  private String vkName;
  private String vkStatus;
  private String vkGatewayId;
  private OffsetDateTime vkCreatedAt;
  private OffsetDateTime vkExpiresAt;
  private OffsetDateTime vkRotatedAt;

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

  public String getAccount() {
    return account;
  }

  public void setAccount(String account) {
    this.account = account;
  }

  public String getEmail() {
    return email;
  }

  public void setEmail(String email) {
    this.email = email;
  }

  public String getPhone() {
    return phone;
  }

  public void setPhone(String phone) {
    this.phone = phone;
  }

  public String getDeptId() {
    return deptId;
  }

  public void setDeptId(String deptId) {
    this.deptId = deptId;
  }

  public String getDeptName() {
    return deptName;
  }

  public void setDeptName(String deptName) {
    this.deptName = deptName;
  }

  public String getRole() {
    return role;
  }

  public void setRole(String role) {
    this.role = role;
  }

  public String getStatus() {
    return status;
  }

  public void setStatus(String status) {
    this.status = status;
  }

  public String getSource() {
    return source;
  }

  public void setSource(String source) {
    this.source = source;
  }

  public Integer getVersion() {
    return version;
  }

  public void setVersion(Integer version) {
    this.version = version;
  }

  public OffsetDateTime getLastLoginAt() {
    return lastLoginAt;
  }

  public void setLastLoginAt(OffsetDateTime lastLoginAt) {
    this.lastLoginAt = lastLoginAt;
  }

  public OffsetDateTime getAppointedAt() {
    return appointedAt;
  }

  public void setAppointedAt(OffsetDateTime appointedAt) {
    this.appointedAt = appointedAt;
  }

  public OffsetDateTime getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(OffsetDateTime createdAt) {
    this.createdAt = createdAt;
  }

  public String getVkName() {
    return vkName;
  }

  public void setVkName(String vkName) {
    this.vkName = vkName;
  }

  public String getVkStatus() {
    return vkStatus;
  }

  public void setVkStatus(String vkStatus) {
    this.vkStatus = vkStatus;
  }

  public String getVkGatewayId() {
    return vkGatewayId;
  }

  public void setVkGatewayId(String vkGatewayId) {
    this.vkGatewayId = vkGatewayId;
  }

  public OffsetDateTime getVkCreatedAt() {
    return vkCreatedAt;
  }

  public void setVkCreatedAt(OffsetDateTime vkCreatedAt) {
    this.vkCreatedAt = vkCreatedAt;
  }

  public OffsetDateTime getVkExpiresAt() {
    return vkExpiresAt;
  }

  public void setVkExpiresAt(OffsetDateTime vkExpiresAt) {
    this.vkExpiresAt = vkExpiresAt;
  }

  public OffsetDateTime getVkRotatedAt() {
    return vkRotatedAt;
  }

  public void setVkRotatedAt(OffsetDateTime vkRotatedAt) {
    this.vkRotatedAt = vkRotatedAt;
  }
}
