package com.etude.server.vo;

import java.util.List;

/** 副管理员列表信封。 */
public record DeputyListVO(List<DeputyVO> items, PageVO page) {}
