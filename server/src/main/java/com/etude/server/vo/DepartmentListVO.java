package com.etude.server.vo;

import java.util.List;

/** 部门列表信封。 */
public record DepartmentListVO(List<DepartmentVO> items, PageVO page) {}
