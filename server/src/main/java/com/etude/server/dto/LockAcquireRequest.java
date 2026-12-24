package com.etude.server.dto;

/** 领写锁请求。holderType 只允许 member。 */
public class LockAcquireRequest {

  private String holderType;

  public String getHolderType() {
    return holderType;
  }

  public void setHolderType(String holderType) {
    this.holderType = holderType;
  }
}
