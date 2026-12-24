package com.etude.server.vo;

import java.util.List;

/** 成员所属项目列表信封。 */
public record MemberProjectListVO(List<MemberProjectVO> items, PageVO page) {}
