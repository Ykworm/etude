package com.etude.server.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.OffsetDateTime;

/** 部门表 {@code department} 对应的数据对象。 */
@TableName("department")
public class DepartmentDO {

  @TableId(type = IdType.INPUT)
  private String id;

  private String tenantId;
  private String name;
  private String leadMemberId;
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
