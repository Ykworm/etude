package com.etude.server.vo;

import java.util.List;

/** 本企业成员虚拟 Key 列表。 */
public record VirtualKeyListVO(List<VirtualKeyItemVO> items, PageVO page) {}
