package com.etude.server.common;

import java.util.List;

/** 业务常量，避免魔法值散落在各层。 */
public final class BizConstants {

  private BizConstants() {}

  public static final String MEMBER_STATUS_ACTIVE = "正常";
  public static final String MEMBER_STATUS_SUSPENDING = "停用中";
  public static final String MEMBER_STATUS_DISABLED = "已停用";
  public static final List<String> MEMBER_STATUSES =
      List.of(MEMBER_STATUS_ACTIVE, MEMBER_STATUS_SUSPENDING, MEMBER_STATUS_DISABLED);

  public static final String TENANT_STATUS_ACTIVE = "正常";
  public static final String TENANT_STATUS_NEW = "刚开通";
  public static final String TENANT_STATUS_DISABLED = "已停用";

  public static final String VK_STATUS_ACTIVE = "已开通";
  public static final String VK_STATUS_SUSPENDING = "停用中";
  public static final String VK_STATUS_DISABLED = "已停用";

  public static final String ROLE_OWNER = "owner";
  public static final String ROLE_DEPUTY = "deputy";
  public static final String ROLE_MEMBER = "member";
  public static final List<String> TENANT_ROLES = List.of(ROLE_OWNER, ROLE_DEPUTY, ROLE_MEMBER);

  public static final String PROJECT_ROLE_LEAD = "负责人";
  public static final String PROJECT_ROLE_MEMBER = "成员";
  public static final String PROJECT_ROLE_READONLY = "只读";
  public static final String PROJECT_ROLE_ADMIN = "管理员";

  public static final String HOLDER_TYPE_MEMBER = "member";

  public static final String SOURCE_MANUAL = "manual";
  public static final String SOURCE_WECOM = "wecom";
  public static final String SOURCE_FEISHU = "feishu";
  public static final String SOURCE_IMPORT = "import";
  public static final String SYNC_SOURCE_MANUAL = "manual";

  public static final String METHOD_PASSWORD = "password";
  public static final String METHOD_WECOM = "wecom";
  public static final String METHOD_FEISHU = "feishu";
  public static final List<String> LOGIN_METHODS =
      List.of(METHOD_PASSWORD, METHOD_WECOM, METHOD_FEISHU);
  public static final List<String> SYNC_METHODS = List.of(METHOD_WECOM, METHOD_FEISHU);

  public static final String LOGIN_NAME_PASSWORD = "账号密码";
  public static final String LOGIN_DESC_PASSWORD = "IAM 自带，忘记密码走邮箱重置";
  public static final String LOGIN_NAME_WECOM = "企业微信";
  public static final String LOGIN_NAME_FEISHU = "飞书";
  public static final String LOGIN_DESC_SYNC = "扫码登录，可同步组织架构";

  public static final String SYNC_RESULT_SUCCESS = "成功";
  public static final String SYNC_RESULT_PARTIAL = "部分失败";
  public static final List<String> SYNC_RESULTS = List.of(SYNC_RESULT_SUCCESS, SYNC_RESULT_PARTIAL);

  public static final String SYNC_RANGE_ALL = "全部部门";
  public static final List<String> SYNC_RANGES =
      List.of("全部部门", "研发部、市场部", "仅研发部", "仅产品部", "仅市场部");
  public static final String SYNC_CRON_02 = "每天 02:00";
  public static final String SYNC_CRON_08 = "每天 08:00";
  public static final String SYNC_CRON_6H = "每 6 小时";
  public static final String SYNC_CRON_MANUAL = "手动";
  public static final List<String> SYNC_CRONS =
      List.of(SYNC_CRON_02, SYNC_CRON_08, SYNC_CRON_6H, SYNC_CRON_MANUAL);

  public static final String ACCOUNT_PATTERN = "^[a-zA-Z][a-zA-Z0-9._-]*$";
  public static final String QUOTA_PERIOD_PATTERN = "^\\d{4}-(0[1-9]|1[0-2])$";
  public static final List<String> IMPORT_COLUMNS = List.of("姓名", "账号", "部门", "邮箱");
  public static final int IMPORT_MAX_MB = 5;
  public static final long IMPORT_MAX_BYTES = 5L * 1024 * 1024;
  public static final String DEFAULT_MEMBER_PASSWORD = "etude1234";
  public static final int VIRTUAL_KEY_VALID_MONTHS = 6;
  public static final String VIRTUAL_KEY_PREFIX = "bf-";
  public static final String TOKEN_RESET_DURATION_MONTH = "1M";
  public static final int USAGE_DAYS = 30;

  public static final int TENANT_NAME_MAX_LENGTH = 80;
  public static final int MARK_MAX_LENGTH = 4;
  public static final int DEPARTMENT_NAME_MAX_LENGTH = 30;
  public static final List<String> SETTINGS_READONLY_FIELDS =
      List.of("id", "ownerName", "adminAccount", "createdAt", "status");

  public static final String MEMBER_ID_PREFIX = "M-";
  public static final String DEPARTMENT_ID_PREFIX = "D-";
  public static final String SYNC_LOG_ID_PREFIX = "SYNC-";
  public static final String PROVIDER_KEY_ID_PREFIX = "PK-";

  public static final String PROVIDER_KEY_STATUS_NORMAL = "正常";
  public static final String PROVIDER_KEY_STATUS_DELETING = "删除中";
  public static final String PROVIDER_KEY_STATUS_MISSING = "网关中不存在";
  public static final String PROVIDER_KEY_ALL_MODELS = "*";
  public static final int PROVIDER_KEY_NAME_MAX_LENGTH = 64;
  public static final int PROVIDER_KEY_VALUE_MIN_LENGTH = 8;
  public static final int PROVIDER_KEY_VALUE_MAX_LENGTH = 512;
  public static final int PROVIDER_KEY_BASE_URL_MAX_LENGTH = 255;
  public static final int MODEL_PAGE_SIZE = 10;
  public static final int DEPARTMENT_QUOTA_PAGE_SIZE = 10;
  public static final String QUOTA_RESET_DURATION = "1M";
  public static final String ENTERPRISE_QUOTA_ID_PREFIX = "EQ-";
  public static final String DEPARTMENT_QUOTA_ID_PREFIX = "Q-";
  public static final int GENERATED_ID_LENGTH = 12;

  public static final String FILE_ID_PREFIX = "F-";
  public static final int FILE_NAME_MAX_LENGTH = 120;
  public static final long MAX_IMAGE_BYTES = 5L * 1024 * 1024;
  public static final int MAX_IMAGE_MB = 5;

  public static final int DEFAULT_PAGE = 1;
  public static final int DEFAULT_PAGE_SIZE = 20;
  public static final int MEMBER_PAGE_SIZE = 10;
  public static final int MAX_PAGE_SIZE = 100;
  public static final int ME_PROJECT_PAGE_SIZE = 10;

  public static final String SORT_CREATED_AT = "createdAt";
  public static final String SORT_NAME = "name";
  public static final String SORT_ACCOUNT = "account";
  public static final String SORT_LAST_LOGIN_AT = "lastLoginAt";
  public static final String SORT_TIME = "time";
  public static final String ORDER_ASC = "asc";
  public static final String ORDER_DESC = "desc";

  public static final String ZONE_SHANGHAI = "Asia/Shanghai";

  public static final String CLIENT_AUTH_CODE_PREFIX = "ac_";
  public static final int CLIENT_AUTH_CODE_TTL_SECONDS = 300;
  public static final int CLIENT_DEVICE_ID_MAX_LENGTH = 64;
  public static final int CLIENT_REDIRECT_URI_MAX_LENGTH = 512;
  public static final List<String> CLIENT_LOOPBACK_HOSTS =
      List.of("127.0.0.1", "localhost", "[::1]");
  public static final String CLIENT_ACCESS_TOKEN_PREFIX = "at_";
  public static final String CLIENT_REFRESH_TOKEN_PREFIX = "rt_";
  public static final int CLIENT_ACCESS_TOKEN_TTL_SECONDS = 1800;
  public static final int CLIENT_REFRESH_TOKEN_TTL_SECONDS = 2592000;
  public static final String PKCE_METHOD_S256 = "S256";
  public static final int CLIENT_PKCE_VALUE_MAX_LENGTH = 128;
  public static final int CLIENT_STATE_MAX_LENGTH = 128;
  public static final String CLIENT_TOKEN_TYPE = "Bearer";

  public static final String WEB_REFRESH_TOKEN_PREFIX = "rt_";
  public static final int WEB_ACCESS_TOKEN_TTL_SECONDS = 86400;
  public static final int WEB_REFRESH_TOKEN_TTL_SECONDS = 604800;
  public static final String WEB_TOKEN_TYPE = "Bearer";
  public static final int WEB_REFRESH_TOKEN_MAX_LENGTH = 128;

  public static final String CLIENT_HEADER_DEVICE_ID = "X-Device-Id";
  public static final String CLIENT_BEARER_PREFIX = "Bearer ";
  public static final String CLIENT_PROJECT_SOURCE_ONLINE = "online";
  public static final String CLIENT_POLICY_RULES =
      "本机任务遇到需确认的操作：挂起任务，在客户端弹出确认，超时按拒绝处理。";
  public static final String CLIENT_POLICY_CONFIRM_DELETE_FILE = "删除文件";
  public static final String CLIENT_POLICY_CONFIRM_DELETE_FILE_DETAIL = "删除员工授权目录内的文件";
  public static final String CLIENT_POLICY_DENY_CREDENTIALS = "读取凭据目录";
  public static final String CLIENT_POLICY_DENY_CREDENTIALS_DETAIL = "读取系统钥匙串、.ssh 等凭据位置";
  public static final String CLIENT_DEVICE_STATUS_ACTIVE = "正常";
  public static final String CLIENT_DEVICE_STATUS_DISABLED = "已停用";
  public static final String CLIENT_PLATFORM_MACOS = "macos";
  public static final String CLIENT_PLATFORM_WINDOWS = "windows";
  public static final String CLIENT_PLATFORM_LINUX = "linux";
  public static final int CLIENT_PLATFORM_MAX_LENGTH = 20;
}
