package com.etude.server.vo;

import java.util.List;

/** 文档列表。 */
public record DocumentListVO(
    List<DocumentListItemVO> items, PageVO page, DocumentCountsVO counts) {}
