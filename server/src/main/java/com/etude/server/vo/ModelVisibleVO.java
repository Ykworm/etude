package com.etude.server.vo;

import java.util.List;

/** 模型可见范围。没有本地规则时默认全部成员。 */
public record ModelVisibleVO(String type, List<String> departments, List<String> members) {}
