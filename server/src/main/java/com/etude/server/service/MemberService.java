package com.etude.server.service;

import com.etude.server.entity.MemberDO;

/** 成员查询与当前登录成员。 */
public interface MemberService {

  /** 按成员 ID 查询成员实体。 */
  MemberDO getById(String id);

  /** 按登录账号或邮箱查询成员实体。 */
  MemberDO getByAccountOrEmail(String account);

  /** 当前登录且状态「正常」的成员；令牌失效 40101，成员停用 40303。 */
  MemberDO requireActive();
}
