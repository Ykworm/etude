package com.etude.server.service.impl;

import com.etude.server.common.BizConstants;
import com.etude.server.common.BusinessException;
import com.etude.server.common.DateTimes;
import com.etude.server.common.ErrorCodes;
import com.etude.server.entity.DocumentRow;
import com.etude.server.entity.MemberDO;
import com.etude.server.entity.ProjectMemberRow;
import com.etude.server.mapper.DocumentMapper;
import com.etude.server.mapper.ProjectMapper;
import com.etude.server.service.MemberService;
import com.etude.server.service.ProjectService;
import com.etude.server.vo.PageVO;
import com.etude.server.vo.ProfileVO;
import com.etude.server.vo.ProjectDetailVO;
import com.etude.server.vo.ProjectDocItemVO;
import com.etude.server.vo.ProjectItemVO;
import com.etude.server.vo.ProjectListVO;
import com.etude.server.vo.ProjectSummaryVO;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class ProjectServiceImpl implements ProjectService {

  private final MemberService memberService;
  private final ProjectMapper projectMapper;
  private final DocumentMapper documentMapper;

  public ProjectServiceImpl(
      MemberService memberService, ProjectMapper projectMapper, DocumentMapper documentMapper) {
    this.memberService = memberService;
    this.projectMapper = projectMapper;
    this.documentMapper = documentMapper;
  }

  /** 返回当前成员的个人资料。 */
  @Override
  public ProfileVO profile() {
    MemberDO member = memberService.requireActive();
    return new ProfileVO(
        member.getId(),
        member.getName(),
        member.getAccount(),
        member.getEmail(),
        member.getRole(),
        member.getTenantId(),
        member.getDeptId(),
        member.getSource());
  }

  /** 查询当前成员参与的线上项目及角色分布统计。 */
  @Override
  public ProjectListVO listMyProjects() {
    MemberDO member = memberService.requireActive();
    List<ProjectMemberRow> rows =
        projectMapper.listForMember(member.getId(), member.getTenantId());
    List<ProjectItemVO> items = new ArrayList<>();
    int leadCount = 0;
    int memberCount = 0;
    int readonlyCount = 0;
    for (ProjectMemberRow row : rows) {
      items.add(toItem(row));
      if (BizConstants.PROJECT_ROLE_LEAD.equals(row.getMyRole())) {
        leadCount++;
      } else if (BizConstants.PROJECT_ROLE_MEMBER.equals(row.getMyRole())) {
        memberCount++;
      } else if (BizConstants.PROJECT_ROLE_READONLY.equals(row.getMyRole())) {
        readonlyCount++;
      }
    }
    return new ProjectListVO(
        items,
        new PageVO(BizConstants.DEFAULT_PAGE, BizConstants.ME_PROJECT_PAGE_SIZE, rows.size()),
        new ProjectSummaryVO(rows.size(), leadCount, memberCount, readonlyCount));
  }

  /** 查询单个项目详情与文档列表（校验成员归属）。 */
  @Override
  public ProjectDetailVO getMyProject(String projectId) {
    MemberDO member = memberService.requireActive();
    ProjectMemberRow row =
        projectMapper.selectForMember(projectId, member.getId(), member.getTenantId());
    if (row == null) {
      throw new BusinessException(ErrorCodes.FORBIDDEN, 403, "无权查看该项目，或项目不存在");
    }
    List<DocumentRow> docs =
        documentMapper.listVisible(member.getTenantId(), member.getId(), true, projectId, null);
    List<ProjectDocItemVO> documents = new ArrayList<>();
    for (DocumentRow doc : docs) {
      if (!member.getTenantId().equals(doc.getTenantId())) {
        continue;
      }
      documents.add(
          new ProjectDocItemVO(
              doc.getId(),
              doc.getTitle(),
              doc.getDocType(),
              DateTimes.formatDateTime(doc.getUpdatedAt()),
              doc.getHolderType()));
    }
    return new ProjectDetailVO(
        row.getId(),
        row.getName(),
        row.getDescription(),
        row.getStatus(),
        DateTimes.formatDate(row.getCreatedAt()),
        row.getMyRole(),
        row.getLeadId(),
        row.getLeadName(),
        null,
        null,
        documents);
  }

  /** 将项目查询行转换为列表展示对象。 */
  private static ProjectItemVO toItem(ProjectMemberRow row) {
    long docCount = row.getDocCount() == null ? 0L : row.getDocCount();
    return new ProjectItemVO(
        row.getId(),
        row.getName(),
        row.getDescription(),
        row.getMyRole(),
        row.getLeadId(),
        row.getLeadName(),
        null,
        null,
        docCount,
        row.getStatus(),
        DateTimes.formatDate(row.getCreatedAt()));
  }
}
