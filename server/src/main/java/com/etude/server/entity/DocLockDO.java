package com.etude.server.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.OffsetDateTime;

/** 写锁表 {@code doc_lock} 对应的数据对象。 */
@TableName("doc_lock")
public class DocLockDO {

  @TableId(value = "document_id", type = IdType.INPUT)
  private String documentId;

  private String holderType;
  private String holderId;
  private String holderName;
  private String taskId;
  private OffsetDateTime lockedAt;

  public String getDocumentId() {
    return documentId;
  }

  public void setDocumentId(String documentId) {
    this.documentId = documentId;
  }

  public String getHolderType() {
    return holderType;
  }

  public void setHolderType(String holderType) {
    this.holderType = holderType;
  }

  public String getHolderId() {
    return holderId;
  }

  public void setHolderId(String holderId) {
    this.holderId = holderId;
  }

  public String getHolderName() {
    return holderName;
  }

  public void setHolderName(String holderName) {
    this.holderName = holderName;
  }

  public String getTaskId() {
    return taskId;
  }

  public void setTaskId(String taskId) {
    this.taskId = taskId;
  }

  public OffsetDateTime getLockedAt() {
    return lockedAt;
  }

  public void setLockedAt(OffsetDateTime lockedAt) {
    this.lockedAt = lockedAt;
  }
}
