package com.tako.server.service;

import com.tako.server.vo.VirtualKeyListVO;

/** 控制台查看本企业成员虚拟 Key。明文从网关读取，网站不落库。 */
public interface VirtualKeyAdminService {

  VirtualKeyListVO list(String tenantId, String q, Integer page, Integer pageSize);
}
