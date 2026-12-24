package com.etude.server.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.OffsetDateTime;

/** 企业（租户）表 {@code tenant} 对应的数据对象。 */
@TableName("tenant")
public class TenantDO {

  @TableId(type = IdType.INPUT)
  private String id;

  private String name;
  private String status;
  private String mark;
  private Integer version;
  private String gatewayCustomerId;
  private OffsetDateTime createdAt;

  public String getId() {
    return id;
  }

  public void setId(String id) {
    this.id = id;
  }

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public String getStatus() {
    return status;
  }

  public void setStatus(String status) {
    this.status = status;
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

  public String getGatewayCustomerId() {
    return gatewayCustomerId;
  }

  public void setGatewayCustomerId(String gatewayCustomerId) {
    this.gatewayCustomerId = gatewayCustomerId;
  }

  public OffsetDateTime getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(OffsetDateTime createdAt) {
    this.createdAt = createdAt;
  }
}
