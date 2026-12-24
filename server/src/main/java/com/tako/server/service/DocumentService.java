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

  DocumentListVO list(String tenantId, DocumentListQuery query);

  DocumentDetailVO detail(String tenantId, String documentId);

  LockResultVO acquireLock(String tenantId, String documentId, LockAcquireRequest request);

  LockResultVO releaseLock(String tenantId, String documentId);

  ImageUploadVO uploadImage(String tenantId, String documentId, MultipartFile file);
}
