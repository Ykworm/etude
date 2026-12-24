package com.etude.server.vo;

import java.util.List;

/** 成员列表信封。 */
public record MemberListVO(List<MemberVO> items, PageVO page) {}
