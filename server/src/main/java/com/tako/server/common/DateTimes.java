package com.tako.server.common;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/** 接口时间格式：日期 {@code YYYY-MM-DD}，时刻 {@code YYYY-MM-DD HH:mm:ss}，时区 Asia/Shanghai。 */
public final class DateTimes {

  private static final ZoneId ZONE = ZoneId.of(BizConstants.ZONE_SHANGHAI);
  private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");
  private static final DateTimeFormatter DATE_TIME =
      DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

  private DateTimes() {}

  public static String formatDate(OffsetDateTime value) {
    if (value == null) {
      return null;
    }
    return value.atZoneSameInstant(ZONE).format(DATE);
  }

  public static String formatDateTime(OffsetDateTime value) {
    if (value == null) {
      return null;
    }
    return value.atZoneSameInstant(ZONE).format(DATE_TIME);
  }
}
