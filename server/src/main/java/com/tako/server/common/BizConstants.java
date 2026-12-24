package com.tako.server.common;

/** 业务常量，避免魔法值散落在各层。 */
public final class BizConstants {

  private BizConstants() {}

  public static final String MEMBER_STATUS_ACTIVE = "正常";

  public static final String ROLE_OWNER = "owner";
  public static final String ROLE_DEPUTY = "deputy";
  public static final String ROLE_MEMBER = "member";

  public static final String PROJECT_ROLE_LEAD = "负责人";
  public static final String PROJECT_ROLE_MEMBER = "成员";
  public static final String PROJECT_ROLE_READONLY = "只读";
  public static final String PROJECT_ROLE_ADMIN = "管理员";

  public static final String HOLDER_TYPE_MEMBER = "member";

  public static final String FILE_ID_PREFIX = "F-";
  public static final int FILE_NAME_MAX_LENGTH = 120;
  public static final long MAX_IMAGE_BYTES = 5L * 1024 * 1024;
  public static final int MAX_IMAGE_MB = 5;

  public static final int DEFAULT_PAGE = 1;
  public static final int DEFAULT_PAGE_SIZE = 20;
  public static final int ME_PROJECT_PAGE_SIZE = 10;

  public static final String ZONE_SHANGHAI = "Asia/Shanghai";
}
