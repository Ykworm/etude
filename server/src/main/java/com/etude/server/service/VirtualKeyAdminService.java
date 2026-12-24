package com.etude.server.service;

import com.etude.server.vo.VirtualKeyListVO;

/** 控制台查看本企业成员虚拟 Key。明文从网关读取，网站不落库。 */
public interface VirtualKeyAdminService {

  /** 分页查询本企业成员虚拟 Key 列表，已开通成员从网关读取明文。 */
  VirtualKeyListVO list(String tenantId, String q, Integer page, Integer pageSize);
}
