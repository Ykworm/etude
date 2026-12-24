package com.etude.server.vo;

import java.util.List;

/** 登录方式列表信封 + 已开启数量。 */
public record LoginMethodListVO(List<LoginMethodVO> items, PageVO page, int enabledCount) {}
