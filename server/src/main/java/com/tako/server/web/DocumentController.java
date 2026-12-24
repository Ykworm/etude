package com.tako.server.web;

import com.tako.server.store.Store;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 文档列表 / 文档页信息 / 写锁（FEAT-A-15-1、15-2、15-5、15-6 的最小实现）。 */
@RestController
@RequestMapping("/api/tenants/{tenantId}/documents")
public class DocumentController {

  private final Store store;
  private final AuthSupport auth;

  public DocumentController(Store store, AuthSupport auth) {
    this.store = store;
    this.auth = auth;
  }

  private record Access(Store.Member member, Store.Doc doc, String projectRole, boolean canWrite) {}

  private Access access(String tenantId, String documentId) {
    Store.Member m = auth.requireActive();
    if (!tenantId.equals(m.tenantId())) {
      throw new ApiException("40402", 404, "资源不属于当前租户");
    }
    Store.Doc doc = store.findDoc(documentId);
    if (doc == null) {
      throw new ApiException("40401", 404, "文档不存在");
    }
    if (!doc.tenantId().equals(tenantId)) {
      throw new ApiException("40402", 404, "资源不属于当前租户");
    }
    boolean admin = "owner".equals(m.role()) || "deputy".equals(m.role());
    String role = store.projectRole(doc.projectId(), m.id());
    if (!admin && role == null) {
      throw new ApiException("40301", 403, "无权访问该文档");
    }
    boolean canWrite = admin || "负责人".equals(role) || "成员".equals(role);
    return new Access(m, doc, role == null ? "管理员" : role, canWrite);
  }

  @GetMapping
  public Map<String, Object> list(
      @PathVariable String tenantId,
      @RequestParam(required = false) String projectId,
      @RequestParam(required = false) String q,
      @RequestParam(defaultValue = "1") int page,
      @RequestParam(defaultValue = "20") int pageSize) {
    Store.Member m = auth.requireActive();
    if (!tenantId.equals(m.tenantId())) {
      throw new ApiException("40402", 404, "资源不属于当前租户");
    }
    boolean admin = "owner".equals(m.role()) || "deputy".equals(m.role());
    List<Store.Doc> docs = store.listDocs(tenantId, projectId, q);
    List<Map<String, Object>> items = new ArrayList<>();
    for (Store.Doc d : docs) {
      if (!admin && store.projectRole(d.projectId(), m.id()) == null) {
        continue;
      }
      Map<String, Object> item = new LinkedHashMap<>();
      item.put("id", d.id());
      item.put("projectId", d.projectId());
      item.put("projectName", d.projectName());
      item.put("title", d.title());
      item.put("docType", d.docType());
      item.put("updatedBy", d.updatedBy());
      item.put("updatedByName", d.updatedByName());
      item.put("updatedAt", d.updatedAt());
      item.put("lockedBy", d.lock() == null ? null : d.lock().holderType());
      item.put("agentBlocks", 0);
      items.add(item);
    }
    int from = Math.max(0, (page - 1) * pageSize);
    int to = Math.min(items.size(), from + pageSize);
    List<Map<String, Object>> pageItems = from >= items.size() ? List.of() : items.subList(from, to);

    Map<String, Object> pageInfo = new LinkedHashMap<>();
    pageInfo.put("page", page);
    pageInfo.put("pageSize", pageSize);
    pageInfo.put("total", items.size());
    Map<String, Object> counts = new LinkedHashMap<>();
    counts.put("total", items.size());

    Map<String, Object> res = new LinkedHashMap<>();
    res.put("items", pageItems);
    res.put("page", pageInfo);
    res.put("counts", counts);
    return res;
  }

  @GetMapping("/{documentId}")
  public Map<String, Object> detail(@PathVariable String tenantId, @PathVariable String documentId) {
    Access a = access(tenantId, documentId);
    Store.Doc d = a.doc();
    int[] counts = store.countProjectMembers(d.projectId());

    Map<String, Object> res = new LinkedHashMap<>();
    res.put("id", d.id());
    res.put("projectId", d.projectId());
    res.put("projectName", d.projectName());
    res.put("title", d.title());
    res.put("docType", d.docType());
    res.put("updatedBy", d.updatedBy());
    res.put("updatedByName", d.updatedByName());
    res.put("updatedAt", d.updatedAt());
    res.put("agentBlocks", 0);
    res.put("lock", Views.lock(d.lock()));
    res.put("editableCount", counts[0]);
    res.put("readonlyCount", counts[1]);
    // 前端用这两个字段决定「开始编辑 / 结束编辑」按钮与只读提示
    res.put("myRole", a.projectRole());
    res.put("canWrite", a.canWrite());
    return res;
  }

  @PostMapping("/{documentId}/locks")
  public ResponseEntity<Map<String, Object>> acquire(
      @PathVariable String tenantId,
      @PathVariable String documentId,
      @RequestBody(required = false) Map<String, Object> body) {
    Access a = access(tenantId, documentId);
    if (body != null
        && body.get("holderType") != null
        && !"member".equals(body.get("holderType"))) {
      throw new ApiException(
          "40001", 400, "holderType 只能是 member（Agent 领写锁退到第二版，D34）", Map.of("field", "holderType"));
    }
    if (!a.canWrite()) {
      throw new ApiException("40302", 403, "只读角色不能编辑");
    }
    Store.Doc fresh = store.findDoc(documentId);
    if (fresh.lock() != null) {
      if (fresh.lock().holderId().equals(a.member().id())) {
        // 同一成员重复领锁按幂等处理，返回已有的锁
        return ResponseEntity.status(201).body(Views.lockResponse(documentId, fresh.lock()));
      }
      Map<String, Object> details = new LinkedHashMap<>();
      details.put("holderType", fresh.lock().holderType());
      details.put("holderName", fresh.lock().holderName());
      throw new ApiException("40901", 409, "文档正被编辑，暂时不能取得写锁", details);
    }
    try {
      store.insertLock(documentId, "member", a.member().id(), a.member().name());
    } catch (DuplicateKeyException e) {
      throw new ApiException("40901", 409, "文档正被编辑，暂时不能取得写锁", Map.of("holderType", "member"));
    }
    Store.Doc updated = store.findDoc(documentId);
    return ResponseEntity.status(201).body(Views.lockResponse(documentId, updated.lock()));
  }

  @DeleteMapping("/{documentId}/locks")
  public Map<String, Object> release(@PathVariable String tenantId, @PathVariable String documentId) {
    Access a = access(tenantId, documentId);
    Store.Doc fresh = store.findDoc(documentId);
    if (fresh.lock() == null) {
      throw new ApiException("40401", 404, "当前没有锁可释放");
    }
    if (!fresh.lock().holderId().equals(a.member().id())) {
      throw new ApiException("40301", 403, "锁由他人持有，不能释放");
    }
    store.deleteLock(documentId, a.member().id());
    Map<String, Object> res = new LinkedHashMap<>();
    res.put("id", documentId);
    res.put("lock", null);
    return res;
  }
}
