package com.etude.server.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 手动添加成员请求。 */
public class MemberCreateRequest {

  @NotBlank(message = "姓名不能为空")
  @Size(max = 100, message = "姓名不能超过 100 个字符")
  private String name;

  @NotBlank(message = "账号不能为空")
  @Pattern(regexp = "^[a-zA-Z][a-zA-Z0-9._-]*$", message = "账号要以字母开头，只能包含字母、数字、点、下划线、短横线")
  @Size(max = 64, message = "账号不能超过 64 个字符")
  private String account;

  @Email(message = "邮箱格式不正确")
  @Size(max = 160, message = "邮箱不能超过 160 个字符")
  private String email;

  private String deptId;

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public String getAccount() {
    return account;
  }

  public void setAccount(String account) {
    this.account = account;
  }

  public String getEmail() {
    return email;
  }

  public void setEmail(String email) {
    this.email = email;
  }

  public String getDeptId() {
    return deptId;
  }

  public void setDeptId(String deptId) {
    this.deptId = deptId;
  }
}
