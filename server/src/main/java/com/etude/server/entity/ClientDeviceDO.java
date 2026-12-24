package com.etude.server.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.OffsetDateTime;

/** 客户端设备登记表 {@code client_device}。 */
@TableName("client_device")
public class ClientDeviceDO {

  @TableId(type = IdType.INPUT)
  private String deviceId;

  private String memberId;
  private String tenantId;
  private String platform;
  private String status;
  private Boolean vkPlaintextPending;
  private OffsetDateTime vkDeliveredRotatedAt;
  private OffsetDateTime createdAt;
  private OffsetDateTime lastSeenAt;

  public String getDeviceId() {
    return deviceId;
  }

  public void setDeviceId(String deviceId) {
    this.deviceId = deviceId;
  }

  public String getMemberId() {
    return memberId;
  }

  public void setMemberId(String memberId) {
    this.memberId = memberId;
  }

  public String getTenantId() {
    return tenantId;
  }

  public void setTenantId(String tenantId) {
    this.tenantId = tenantId;
  }

  public String getPlatform() {
    return platform;
  }

  public void setPlatform(String platform) {
    this.platform = platform;
  }

  public String getStatus() {
    return status;
  }

  public void setStatus(String status) {
    this.status = status;
  }

  public Boolean getVkPlaintextPending() {
    return vkPlaintextPending;
  }

  public void setVkPlaintextPending(Boolean vkPlaintextPending) {
    this.vkPlaintextPending = vkPlaintextPending;
  }

  public OffsetDateTime getVkDeliveredRotatedAt() {
    return vkDeliveredRotatedAt;
  }

  public void setVkDeliveredRotatedAt(OffsetDateTime vkDeliveredRotatedAt) {
    this.vkDeliveredRotatedAt = vkDeliveredRotatedAt;
  }

  public OffsetDateTime getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(OffsetDateTime createdAt) {
    this.createdAt = createdAt;
  }

  public OffsetDateTime getLastSeenAt() {
    return lastSeenAt;
  }

  public void setLastSeenAt(OffsetDateTime lastSeenAt) {
    this.lastSeenAt = lastSeenAt;
  }
}
