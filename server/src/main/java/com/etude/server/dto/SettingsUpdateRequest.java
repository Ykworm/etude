package com.etude.server.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 保存企业名称与标识请求。只读字段也接住，由业务层检测传入后返回 40001。 */
public class SettingsUpdateRequest {

  @NotBlank(message = "企业名称不能为空")
  @Size(max = 80, message = "企业名称不能超过 80 个字符")
  private String name;

  @NotBlank(message = "企业标识不能为空")
  @Size(max = 4, message = "企业标识不能超过 4 个字符")
  private String mark;

  private Integer version;

  // 只读字段：客户端传入即 40001
  private String id;
  private String ownerName;
  private String adminAccount;
  private String createdAt;
  private String status;

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public String getMark() {
    return mark;
  }

  public void setMark(String mark) {
    this.mark = mark;
  }

  public Integer getVersion() {
    return version;
  }

  public void setVersion(Integer version) {
    this.version = version;
  }

  public String getId() {
    return id;
  }

  public void setId(String id) {
    this.id = id;
  }

  public String getOwnerName() {
    return ownerName;
  }

  public void setOwnerName(String ownerName) {
    this.ownerName = ownerName;
  }

  public String getAdminAccount() {
    return adminAccount;
  }

  public void setAdminAccount(String adminAccount) {
    this.adminAccount = adminAccount;
  }

  public String getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(String createdAt) {
    this.createdAt = createdAt;
  }

  public String getStatus() {
    return status;
  }

  public void setStatus(String status) {
    this.status = status;
  }
}
