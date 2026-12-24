package com.tako.server.service;

import com.tako.server.dto.DocPermissionRequest;
import com.tako.server.vo.DocPermissionVO;

/** 文档服务回调：判定协作连接能不能读、能不能写。 */
public interface DocPermissionService {

  /** 校验服务间凭据与员工令牌，判定其对指定文档的读写权限。 */
  DocPermissionVO check(String headerCredential, DocPermissionRequest request);
}
