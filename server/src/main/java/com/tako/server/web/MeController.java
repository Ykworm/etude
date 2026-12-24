package com.tako.server.web;

import com.tako.server.store.Store;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 「我的」：当前成员信息、我的项目（FEAT-M-01）。 */
@RestController
@RequestMapping("/api/me")
public class MeController {

  private final Store store;
  private final AuthSupport auth;

  public MeController(Store store, AuthSupport auth) {
    this.store = store;
    this.auth = auth;
  }

  @GetMapping("/profile")
  public Map<String, Object> profile() {
    Store.Member m = auth.requireActive();
    Map<String, Object> res = new LinkedHashMap<>();
    res.put("id", m.id());
    res.put("name", m.name());
    res.put("account", m.account());
    res.put("email", m.email());
    res.put("role", m.role());
    res.put("enterpriseId", m.tenantId());
    res.put("deptId", null);
    res.put("source", m.source());
    return res;
  }

  @GetMapping("/projects")
  public Map<String, Object> projects() {
    Store.Member m = auth.requireActive();
    List<Store.Project> projects = store.projectsForMember(m.id(), m.tenantId());
    List<Map<String, Object>> items = new ArrayList<>();
    int leadCount = 0;
    int memberCount = 0;
    int readonlyCount = 0;
    for (Store.Project p : projects) {
      items.add(projectJson(p));
      if ("负责人".equals(p.myRole())) {
        leadCount++;
      } else if ("成员".equals(p.myRole())) {
        memberCount++;
      } else if ("只读".equals(p.myRole())) {
        readonlyCount++;
      }
    }
    Map<String, Object> summary = new LinkedHashMap<>();
    summary.put("total", projects.size());
    summary.put("leadCount", leadCount);
    summary.put("memberCount", memberCount);
    summary.put("readonlyCount", readonlyCount);

    Map<String, Object> page = new LinkedHashMap<>();
    page.put("page", 1);
    page.put("pageSize", 10);
    page.put("total", projects.size());

    Map<String, Object> res = new LinkedHashMap<>();
    res.put("items", items);
    res.put("page", page);
    res.put("summary", summary);
    return res;
  }

  @GetMapping("/projects/{projectId}")
  public Map<String, Object> project(@PathVariable String projectId) {
    Store.Member m = auth.requireActive();
    Store.Project p = store.projectForMember(projectId, m.id(), m.tenantId());
    if (p == null) {
      throw new ApiException("40301", 403, "无权查看该项目，或项目不存在");
    }
    List<Store.Doc> docs = store.listDocs(m.tenantId(), projectId, null);
    List<Map<String, Object>> docItems = new ArrayList<>();
    for (Store.Doc d : docs) {
      if (!m.tenantId().equals(d.tenantId())) {
        continue;
      }
      Map<String, Object> item = new LinkedHashMap<>();
      item.put("id", d.id());
      item.put("title", d.title());
      item.put("docType", d.docType());
      item.put("updatedAt", d.updatedAt());
      item.put("lockedBy", d.lock() == null ? null : d.lock().holderType());
      docItems.add(item);
    }

    Map<String, Object> res = new LinkedHashMap<>();
    res.put("id", p.id());
    res.put("name", p.name());
    res.put("description", p.description());
    res.put("status", p.status());
    res.put("createdAt", p.createdAt());
    res.put("myRole", p.myRole());
    res.put("leadId", p.leadId());
    res.put("leadName", p.leadName());
    res.put("deptId", null);
    res.put("deptName", null);
    res.put("documents", docItems);
    return res;
  }

  private static Map<String, Object> projectJson(Store.Project p) {
    Map<String, Object> item = new LinkedHashMap<>();
    item.put("id", p.id());
    item.put("name", p.name());
    item.put("description", p.description());
    item.put("myRole", p.myRole());
    item.put("leadId", p.leadId());
    item.put("leadName", p.leadName());
    item.put("deptId", null);
    item.put("deptName", null);
    item.put("docCount", p.docCount());
    item.put("status", p.status());
    item.put("createdAt", p.createdAt());
    return item;
  }
}
