package com.etude.server.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.etude.server.entity.ClientProjectRow;
import com.etude.server.mapper.ProjectMapper;
import com.etude.server.service.ClientAuthService;
import com.etude.server.service.ClientSession;
import com.etude.server.vo.ClientProjectListVO;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ClientProjectServiceImplTest {

  private ClientProjectServiceImpl service;

  @BeforeEach
  void setUp() {
    ClientAuthService clientAuthService = mock(ClientAuthService.class);
    ProjectMapper projectMapper = mock(ProjectMapper.class);
    when(clientAuthService.requireAccess("Bearer at_1", "device-1"))
        .thenReturn(new ClientSession("M-1004", "E-1001", "device-1"));

    ClientProjectRow first = row("P-2001", "官网改版", "负责人");
    ClientProjectRow second = row("P-2002", "内部工具", "成员");
    when(projectMapper.listClientProjects(eq("M-1004"), eq("E-1001"), isNull(), isNull()))
        .thenReturn(List.of(first, second));
    when(projectMapper.listClientProjects(eq("M-1004"), eq("E-1001"), eq("官网"), isNull()))
        .thenReturn(List.of(first));

    service = new ClientProjectServiceImpl(clientAuthService, projectMapper);
  }

  @Test
  void listsOnlineProjectsWithPaging() {
    ClientProjectListVO vo = service.list("Bearer at_1", "device-1", 1, 1, null, null, null);

    assertEquals(1, vo.items().size());
    assertEquals("P-2001", vo.items().get(0).id());
    assertEquals("online", vo.items().get(0).source());
    assertEquals("负责人", vo.items().get(0).projectRole());
    assertEquals(2, vo.page().total());
    assertEquals(1, vo.page().pageSize());
  }

  @Test
  void filtersByNameAndRejectsNonOnlineSource() {
    ClientProjectListVO named = service.list("Bearer at_1", "device-1", 1, 20, "官网", null, "online");
    assertEquals(1, named.items().size());
    assertEquals("官网改版", named.items().get(0).name());

    ClientProjectListVO local = service.list("Bearer at_1", "device-1", 1, 20, null, null, "local");
    assertEquals(0, local.items().size());
    assertEquals(0, local.page().total());
  }

  private static ClientProjectRow row(String id, String name, String role) {
    ClientProjectRow row = new ClientProjectRow();
    row.setId(id);
    row.setName(name);
    row.setProjectRole(role);
    row.setDeptId("D-1001");
    row.setDeptName("研发部");
    row.setStatus("进行中");
    row.setDescription("desc");
    row.setDocCount(4L);
    return row;
  }
}
