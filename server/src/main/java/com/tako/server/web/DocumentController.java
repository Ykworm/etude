package com.tako.server.web;

import com.tako.server.store.Store;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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
import org.springframework.web.multipart.MultipartFile;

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

  /** 文档图片上传上限（字节）。 */
  private static final long MAX_IMAGE_BYTES = 5L * 1024 * 1024;

  /**
   * 上传文档图片（内嵌文件存储，存进 file_object 表，不另起文件服务进程）。
   * 需要登录 + 对该文档可写（项目负责人 / 成员或企业 owner / deputy）；只接收 PNG / JPEG / GIF / WebP，
   * 类型按文件头（魔数）判定，不信客户端传的 Content-Type；不接受 SVG（可夹带脚本）。
   */
  @PostMapping("/{documentId}/images")
  public ResponseEntity<Map<String, Object>> uploadImage(
      @PathVariable String tenantId,
      @PathVariable String documentId,
      @RequestParam(value = "file", required = false) MultipartFile file)
      throws IOException {
    Access a = access(tenantId, documentId);
    if (!a.canWrite()) {
      throw new ApiException("40302", 403, "只读角色不能编辑");
    }
    if (file == null || file.isEmpty()) {
      throw new ApiException("40004", 400, "上传文件为空");
    }
    if (file.getSize() > MAX_IMAGE_BYTES) {
      throw new ApiException("40002", 413, "图片不能超过 5MB", Map.of("maxMb", 5));
    }
    byte[] bytes = file.getBytes();
    String mime = sniffImageMime(bytes);
    if (mime == null) {
      throw new ApiException("40003", 415, "只支持 PNG / JPEG / GIF / WebP 图片");
    }
    String id = "F-" + UUID.randomUUID().toString().replace("-", "");
    String name = safeImageName(file.getOriginalFilename());
    store.insertFile(id, tenantId, documentId, name, mime, bytes, a.member().id());

    Map<String, Object> res = new LinkedHashMap<>();
    res.put("id", id);
    res.put("url", "/api/files/" + id);
    res.put("name", name);
    res.put("mime", mime);
    res.put("size", bytes.length);
    return ResponseEntity.status(201).body(res);
  }

  /** 按文件头判断图片类型；不认识的（含 SVG、HTML、文本等）返回 null。 */
  private static String sniffImageMime(byte[] b) {
    if (b.length >= 8
        && (b[0] & 0xFF) == 0x89
        && b[1] == 'P'
        && b[2] == 'N'
        && b[3] == 'G'
        && b[4] == 0x0D
        && b[5] == 0x0A
        && b[6] == 0x1A
        && b[7] == 0x0A) {
      return "image/png";
    }
    if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
      return "image/jpeg";
    }
    if (b.length >= 6
        && b[0] == 'G'
        && b[1] == 'I'
        && b[2] == 'F'
        && b[3] == '8'
        && (b[4] == '7' || b[4] == '9')
        && b[5] == 'a') {
      return "image/gif";
    }
    if (b.length >= 12
        && b[0] == 'R'
        && b[1] == 'I'
        && b[2] == 'F'
        && b[3] == 'F'
        && b[8] == 'W'
        && b[9] == 'E'
        && b[10] == 'B'
        && b[11] == 'P') {
      return "image/webp";
    }
    return null;
  }

  /** 只保留文件名本身（去掉路径/控制字符），过长截尾保留扩展名，空则给个默认名。 */
  private static String safeImageName(String original) {
    if (original == null) return "image";
    String s = original.replace('\\', '/');
    int slash = s.lastIndexOf('/');
    if (slash >= 0) s = s.substring(slash + 1);
    s = s.replaceAll("\\p{Cntrl}", "").trim();
    if (s.isEmpty()) return "image";
    return s.length() > 120 ? s.substring(s.length() - 120) : s;
  }
}
