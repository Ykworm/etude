package com.etude.server.common;

/** 企业角色与项目角色的读写判定。 */
public final class Permissions {

  private Permissions() {}

  /** 判断角色是否为企业管理员（主管理员或副管理员）。 */
  public static boolean isTenantAdmin(String role) {
    return BizConstants.ROLE_OWNER.equals(role) || BizConstants.ROLE_DEPUTY.equals(role);
  }

  /** 判断成员对在线文档是否有写权限（企业管理员或项目负责人/成员）。 */
  public static boolean canWriteDocument(boolean tenantAdmin, String projectRole) {
    return tenantAdmin
        || BizConstants.PROJECT_ROLE_LEAD.equals(projectRole)
        || BizConstants.PROJECT_ROLE_MEMBER.equals(projectRole);
  }
}
