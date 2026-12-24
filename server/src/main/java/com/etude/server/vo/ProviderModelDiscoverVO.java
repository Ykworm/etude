package com.etude.server.vo;

import java.util.List;

/** 一把 Key 当前能读到的模型名。 */
public record ProviderModelDiscoverVO(List<String> models) {}
