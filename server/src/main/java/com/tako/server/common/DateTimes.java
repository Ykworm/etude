package com.tako.server.common;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/** 接口时间格式：日期 {@code YYYY-MM-DD}，时刻 {@code YYYY-MM-DD HH:mm:ss}，时区 Asia/Shanghai。 */
public final class DateTimes {

  private static final ZoneId ZONE = ZoneId.of(BizConstants.ZONE_SHANGHAI);
  private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");
  private static final DateTimeFormatter DATE_TIME =
      DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

  private DateTimes() {}

  public static OffsetDateTime now() {
    return OffsetDateTime.now(ZONE);
  }

  public static LocalDate today() {
    return LocalDate.now(ZONE);
  }

  public static String currentPeriod() {
    return YearMonth.now(ZONE).toString();
  }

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

  public static String formatDate(LocalDate value) {
    if (value == null) {
      return null;
    }
    return value.format(DATE);
  }

  public static OffsetDateTime startOfDay(LocalDate date) {
    return date.atStartOfDay(ZONE).toOffsetDateTime();
  }

  public static LocalDate toLocalDate(OffsetDateTime value) {
    if (value == null) {
      return null;
    }
    return value.atZoneSameInstant(ZONE).toLocalDate();
  }

  /** 解析网关返回的 RFC3339 时间；解析失败返回 null，不让网关时间格式影响主流程。 */
  public static OffsetDateTime parseOffsetDateTime(String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    try {
      return OffsetDateTime.parse(value.trim());
    } catch (DateTimeParseException e) {
      return null;
    }
  }
}
