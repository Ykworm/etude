package com.etude.server.vo;

import java.util.List;

/** 客户端启动 / 登录后一次性拉取的配置快照。 */
public record ClientBootstrapVO(
    String gatewayUrl,
    Tenant tenant,
    Member member,
    VirtualKey virtualKey,
    Policies policies,
    List<FeatureToggle> featureToggles,
    List<Model> models,
    List<Project> projects,
    String syncedAt) {

  /** 企业摘要。 */
  public record Tenant(String id, String name) {}

  /** 当前登录成员摘要。 */
  public record Member(
      String id, String name, String account, String deptId, String deptName, String role) {}

  /** 成员虚拟 Key；{@code value} 在本切片从网关现读，读不到时为 {@code null}。 */
  public record VirtualKey(
      String name, String value, String status, String createdAt, String expiresAt, String rotatedAt) {}

  /** 企业策略临时口径：固定项常量 + 空的可配置项。 */
  public record Policies(
      List<FixedItem> fixedConfirm, List<FixedItem> fixedDeny, List<PolicyItem> items, String rules) {}

  /** 只读固定策略项。 */
  public record FixedItem(String name, String detail) {}

  /** 可配置策略项。 */
  public record PolicyItem(String id, String name, String description, String level) {}

  /** 功能开关；本切片表未落地，列表为空。 */
  public record FeatureToggle(String id, String name, String description, String policy) {}

  /** 本企业启用密钥覆盖、且对该成员可见的模型。 */
  public record Model(
      String id, String name, String vendorId, Double contextLen, Double priceIn, Double priceOut) {}

  /** bootstrap 里的项目摘要。 */
  public record Project(String id, String name, String projectRole, String deptName, String status) {}
}
