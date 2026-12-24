package com.etude.server.vo;

import java.util.List;

/** 我的项目列表。 */
public record ProjectListVO(List<ProjectItemVO> items, PageVO page, ProjectSummaryVO summary) {}
