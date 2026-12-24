package com.tako.server.service;

import com.tako.server.entity.MemberDO;

/** 成员查询与当前登录成员。 */
public interface MemberService {

  MemberDO getById(String id);

  MemberDO getByAccountOrEmail(String account);

  /** 当前登录且状态「正常」的成员；令牌失效 40101，成员停用 40303。 */
  MemberDO requireActive();
}
