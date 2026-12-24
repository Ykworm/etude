package com.etude.server.vo;

import java.util.List;

/** 成员近 30 天用量。 */
public record MemberUsageVO(
    String from,
    String to,
    long calls,
    long tokens,
    long dailyAvgCalls,
    List<UsageDayVO> series,
    List<UsageModelVO> byModel) {}
