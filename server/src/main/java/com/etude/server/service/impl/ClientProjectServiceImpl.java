package com.etude.server.service.impl;

import com.etude.server.common.BizConstants;
import com.etude.server.common.Params;
import com.etude.server.entity.ClientProjectRow;
import com.etude.server.mapper.ProjectMapper;
import com.etude.server.service.ClientAuthService;
import com.etude.server.service.ClientProjectService;
import com.etude.server.service.ClientSession;
import com.etude.server.vo.ClientProjectItemVO;
import com.etude.server.vo.ClientProjectListVO;
import com.etude.server.vo.PageVO;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

/** 按客户端会话列出该成员参加的线上项目。 */
@Service
public class ClientProjectServiceImpl implements ClientProjectService {

  private final ClientAuthService clientAuthService;
  private final ProjectMapper projectMapper;

  public ClientProjectServiceImpl(ClientAuthService clientAuthService, ProjectMapper projectMapper) {
    this.clientAuthService = clientAuthService;
    this.projectMapper = projectMapper;
  }

  /** 校验客户端令牌后，按名称、状态过滤并分页返回线上项目。 */
  @Override
  public ClientProjectListVO list(
      String authorization,
      String deviceId,
      Integer page,
      Integer pageSize,
      String q,
      String status,
      String source) {
    ClientSession session = clientAuthService.requireAccess(authorization, deviceId);
    int pageNo = Params.pageOf(page);
    int size = Params.pageSizeOf(pageSize, BizConstants.DEFAULT_PAGE_SIZE);
    String sourceFilter = Params.trimToNull(source);
    if (sourceFilter != null && !BizConstants.CLIENT_PROJECT_SOURCE_ONLINE.equals(sourceFilter)) {
      return new ClientProjectListVO(List.of(), new PageVO(pageNo, size, 0));
    }
    List<ClientProjectRow> rows =
        projectMapper.listClientProjects(
            session.memberId(),
            session.tenantId(),
            Params.trimToNull(q),
            Params.trimToNull(status));
    List<ClientProjectItemVO> items = new ArrayList<>();
    for (ClientProjectRow row : rows) {
      items.add(toItem(row));
    }
    int from = Math.min((pageNo - 1) * size, items.size());
    int to = Math.min(from + size, items.size());
    return new ClientProjectListVO(items.subList(from, to), new PageVO(pageNo, size, items.size()));
  }

  static ClientProjectItemVO toItem(ClientProjectRow row) {
    long docCount = row.getDocCount() == null ? 0L : row.getDocCount();
    return new ClientProjectItemVO(
        row.getId(),
        row.getName(),
        BizConstants.CLIENT_PROJECT_SOURCE_ONLINE,
        row.getProjectRole(),
        emptyToNull(row.getDeptId()),
        emptyToNull(row.getDeptName()),
        row.getStatus(),
        row.getDescription() == null ? "" : row.getDescription(),
        docCount);
  }

  private static String emptyToNull(String value) {
    return value == null || value.isBlank() ? null : value;
  }
}
