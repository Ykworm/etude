package com.tako.server.service;

import com.tako.server.dto.DocumentListQuery;
import com.tako.server.dto.LockAcquireRequest;
import com.tako.server.vo.DocumentDetailVO;
import com.tako.server.vo.DocumentListVO;
import com.tako.server.vo.ImageUploadVO;
import com.tako.server.vo.LockResultVO;
import org.springframework.web.multipart.MultipartFile;

/** 文档列表、详情、写锁与图片上传。 */
public interface DocumentService {

  /** 分页查询当前用户有权限查看的文档列表。 */
  DocumentListVO list(String tenantId, DocumentListQuery query);

  /** 获取文档元信息、项目角色统计及当前用户可写标志。 */
  DocumentDetailVO detail(String tenantId, String documentId);

  /** 申请文档写锁（保留接口，网页端已改为多人同时编辑）。 */
  LockResultVO acquireLock(String tenantId, String documentId, LockAcquireRequest request);

  /** 释放本人持有的文档写锁。 */
  LockResultVO releaseLock(String tenantId, String documentId);

  /** 校验文档可写权限与图片魔数，将图片存入 file_object 表并返回访问地址。 */
  ImageUploadVO uploadImage(String tenantId, String documentId, MultipartFile file);
}
