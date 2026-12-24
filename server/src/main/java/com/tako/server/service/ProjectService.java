package com.tako.server.service;

import com.tako.server.vo.ProfileVO;
import com.tako.server.vo.ProjectDetailVO;
import com.tako.server.vo.ProjectListVO;

/** 「我的」资料与项目。 */
public interface ProjectService {

  ProfileVO profile();

  ProjectListVO listMyProjects();

  ProjectDetailVO getMyProject(String projectId);
}
