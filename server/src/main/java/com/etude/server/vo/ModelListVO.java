package com.etude.server.vo;

import java.util.List;

/** 模型列表。 */
public record ModelListVO(List<ModelVO> items, PageVO page) {}
