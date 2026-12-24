package com.etude.server.vo;

import java.util.List;

/** 客户端线上项目分页列表。 */
public record ClientProjectListVO(List<ClientProjectItemVO> items, PageVO page) {}
