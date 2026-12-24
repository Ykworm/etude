package com.etude.server.service;

import com.etude.server.vo.ClientProjectListVO;

/** 客户端线上项目列表：只返回该成员有权参加的网站项目。 */
public interface ClientProjectService {

  /** 分页查询当前客户端成员可见的线上项目。 */
  ClientProjectListVO list(
      String authorization,
      String deviceId,
      Integer page,
      Integer pageSize,
      String q,
      String status,
      String source);
}
