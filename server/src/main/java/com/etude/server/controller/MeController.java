package com.etude.server.controller;

import com.etude.server.common.Result;
import com.etude.server.service.ProjectService;
import com.etude.server.vo.ProfileVO;
import com.etude.server.vo.ProjectDetailVO;
import com.etude.server.vo.ProjectListVO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 「我的」：当前成员信息、我的项目（FEAT-M-01）。 */
@RestController
@RequestMapping("/api/me")
public class MeController {

  private final ProjectService projectService;

  public MeController(ProjectService projectService) {
    this.projectService = projectService;
  }

  /** 获取当前登录成员的个人资料与所属企业/部门信息。 */
  @GetMapping("/profile")
  public Result<ProfileVO> profile() {
    return Result.ok(projectService.profile());
  }

  /** 查询当前成员有权参加的线上项目列表与角色汇总。 */
  @GetMapping("/projects")
  public Result<ProjectListVO> projects() {
    return Result.ok(projectService.listMyProjects());
  }

  /** 查询单个线上项目详情及其包含的在线文档列表。 */
  @GetMapping("/projects/{projectId}")
  public Result<ProjectDetailVO> project(@PathVariable String projectId) {
    return Result.ok(projectService.getMyProject(projectId));
  }
}
