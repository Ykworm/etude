package com.tako.server.controller;

import com.tako.server.common.Result;
import com.tako.server.service.ProjectService;
import com.tako.server.vo.ProfileVO;
import com.tako.server.vo.ProjectDetailVO;
import com.tako.server.vo.ProjectListVO;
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

  @GetMapping("/profile")
  public Result<ProfileVO> profile() {
    return Result.ok(projectService.profile());
  }

  @GetMapping("/projects")
  public Result<ProjectListVO> projects() {
    return Result.ok(projectService.listMyProjects());
  }

  @GetMapping("/projects/{projectId}")
  public Result<ProjectDetailVO> project(@PathVariable String projectId) {
    return Result.ok(projectService.getMyProject(projectId));
  }
}
