package com.tako.server.common;

/** 企业角色与项目角色的读写判定。 */
public final class Permissions {

  private Permissions() {}

  public static boolean isTenantAdmin(String role) {
    return BizConstants.ROLE_OWNER.equals(role) || BizConstants.ROLE_DEPUTY.equals(role);
  }

  public static boolean canWriteDocument(boolean tenantAdmin, String projectRole) {
    return tenantAdmin
        || BizConstants.PROJECT_ROLE_LEAD.equals(projectRole)
        || BizConstants.PROJECT_ROLE_MEMBER.equals(projectRole);
  }
}
