package com.etude.server.service;

import com.etude.server.vo.ProfileVO;
import com.etude.server.vo.ProjectDetailVO;
import com.etude.server.vo.ProjectListVO;

/** 「我的」资料与项目。 */
public interface ProjectService {

  /** 获取当前登录成员的个人资料与所属组织信息。 */
  ProfileVO profile();

  /** 查询当前成员有权访问的线上项目列表与角色汇总。 */
  ProjectListVO listMyProjects();

  /** 查询单个项目详情及所属文档列表（需为项目成员）。 */
  ProjectDetailVO getMyProject(String projectId);
}
