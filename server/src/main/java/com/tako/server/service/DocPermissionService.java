package com.tako.server.service;

import com.tako.server.dto.DocPermissionRequest;
import com.tako.server.vo.DocPermissionVO;

/** 文档服务回调：判定协作连接能不能读、能不能写。 */
public interface DocPermissionService {

  DocPermissionVO check(String headerCredential, DocPermissionRequest request);
}
