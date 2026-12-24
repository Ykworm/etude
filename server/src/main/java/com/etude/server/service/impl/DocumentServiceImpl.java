package com.etude.server.service.impl;

import com.etude.server.common.BizConstants;
import com.etude.server.common.BusinessException;
import com.etude.server.common.DateTimes;
import com.etude.server.common.ErrorCodes;
import com.etude.server.common.Permissions;
import com.etude.server.dto.DocumentListQuery;
import com.etude.server.dto.LockAcquireRequest;
import com.etude.server.entity.DocLockDO;
import com.etude.server.entity.DocumentRow;
import com.etude.server.entity.FileObjectDO;
import com.etude.server.entity.MemberDO;
import com.etude.server.entity.ProjectRoleCountRow;
import com.etude.server.mapper.DocLockMapper;
import com.etude.server.mapper.DocumentMapper;
import com.etude.server.mapper.FileObjectMapper;
import com.etude.server.mapper.ProjectMemberMapper;
import com.etude.server.service.DocumentService;
import com.etude.server.service.MemberService;
import com.etude.server.vo.DocumentCountsVO;
import com.etude.server.vo.DocumentDetailVO;
import com.etude.server.vo.DocumentListItemVO;
import com.etude.server.vo.DocumentListVO;
import com.etude.server.vo.ImageUploadVO;
import com.etude.server.vo.LockResultVO;
import com.etude.server.vo.LockVO;
import com.etude.server.vo.PageVO;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class DocumentServiceImpl implements DocumentService {

  private final MemberService memberService;
  private final DocumentMapper documentMapper;
  private final ProjectMemberMapper projectMemberMapper;
  private final DocLockMapper docLockMapper;
  private final FileObjectMapper fileObjectMapper;

  public DocumentServiceImpl(
      MemberService memberService,
      DocumentMapper documentMapper,
      ProjectMemberMapper projectMemberMapper,
      DocLockMapper docLockMapper,
      FileObjectMapper fileObjectMapper) {
    this.memberService = memberService;
    this.documentMapper = documentMapper;
    this.projectMemberMapper = projectMemberMapper;
    this.docLockMapper = docLockMapper;
    this.fileObjectMapper = fileObjectMapper;
  }

  private record Access(MemberDO member, DocumentRow doc, String projectRole, boolean canWrite) {}

  /** 校验租户归属及当前登录成员对文档的可读/可写权限。 */
  private Access access(String tenantId, String documentId) {
    MemberDO member = memberService.requireActive();
    if (!tenantId.equals(member.getTenantId())) {
      throw new BusinessException(ErrorCodes.TENANT_MISMATCH, 404, "资源不属于当前租户");
    }
    DocumentRow doc = documentMapper.selectDetail(documentId);
    if (doc == null) {
      throw new BusinessException(ErrorCodes.NOT_FOUND, 404, "文档不存在");
    }
    if (!doc.getTenantId().equals(tenantId)) {
      throw new BusinessException(ErrorCodes.TENANT_MISMATCH, 404, "资源不属于当前租户");
    }
    boolean admin = Permissions.isTenantAdmin(member.getRole());
    String role = projectMemberMapper.selectRole(doc.getProjectId(), member.getId());
    if (!admin && role == null) {
      throw new BusinessException(ErrorCodes.FORBIDDEN, 403, "无权访问该文档");
    }
    boolean canWrite = Permissions.canWriteDocument(admin, role);
    return new Access(
        member, doc, role == null ? BizConstants.PROJECT_ROLE_ADMIN : role, canWrite);
  }

  /** 分页查询当前用户可见的在线文档列表。 */
  @Override
  public DocumentListVO list(String tenantId, DocumentListQuery query) {
    MemberDO member = memberService.requireActive();
    if (!tenantId.equals(member.getTenantId())) {
      throw new BusinessException(ErrorCodes.TENANT_MISMATCH, 404, "资源不属于当前租户");
    }
    boolean admin = Permissions.isTenantAdmin(member.getRole());
    String projectId = blankToNull(query.getProjectId());
    String q = query.getQ() == null ? null : query.getQ().trim();
    if (q != null && q.isEmpty()) {
      q = null;
    }
    List<DocumentRow> docs =
        documentMapper.listVisible(tenantId, member.getId(), admin, projectId, q);
    List<DocumentListItemVO> items = new ArrayList<>();
    for (DocumentRow doc : docs) {
      items.add(
          new DocumentListItemVO(
              doc.getId(),
              doc.getProjectId(),
              doc.getProjectName(),
              doc.getTitle(),
              doc.getDocType(),
              doc.getUpdatedBy(),
              doc.getUpdatedByName(),
              DateTimes.formatDateTime(doc.getUpdatedAt()),
              doc.getHolderType(),
              0));
    }
    int page = query.getPage() == null || query.getPage() < 1 ? BizConstants.DEFAULT_PAGE : query.getPage();
    int pageSize =
        query.getPageSize() == null || query.getPageSize() < 1
            ? BizConstants.DEFAULT_PAGE_SIZE
            : query.getPageSize();
    int from = Math.max(0, (page - 1) * pageSize);
    int to = Math.min(items.size(), from + pageSize);
    List<DocumentListItemVO> pageItems = from >= items.size() ? List.of() : items.subList(from, to);
    return new DocumentListVO(
        pageItems, new PageVO(page, pageSize, items.size()), new DocumentCountsVO(items.size()));
  }

  /** 获取文档详情、项目角色人数及当前用户可写权限。 */
  @Override
  public DocumentDetailVO detail(String tenantId, String documentId) {
    Access access = access(tenantId, documentId);
    DocumentRow doc = access.doc();
    ProjectRoleCountRow counts = projectMemberMapper.countByRole(doc.getProjectId());
    int editable = counts == null || counts.getEditable() == null ? 0 : counts.getEditable();
    int readonly = counts == null || counts.getReadonly() == null ? 0 : counts.getReadonly();
    return new DocumentDetailVO(
        doc.getId(),
        doc.getProjectId(),
        doc.getProjectName(),
        doc.getTitle(),
        doc.getDocType(),
        doc.getUpdatedBy(),
        doc.getUpdatedByName(),
        DateTimes.formatDateTime(doc.getUpdatedAt()),
        0,
        toLock(doc),
        editable,
        readonly,
        access.projectRole(),
        access.canWrite());
  }

  /** 申请文档写锁（同一成员重复申请幂等返回，已被他人占用返回 40901）。 */
  @Override
  @Transactional
  public LockResultVO acquireLock(
      String tenantId, String documentId, LockAcquireRequest request) {
    Access access = access(tenantId, documentId);
    if (request != null
        && request.getHolderType() != null
        && !BizConstants.HOLDER_TYPE_MEMBER.equals(request.getHolderType())) {
      throw new BusinessException(
          ErrorCodes.BAD_REQUEST,
          400,
          "holderType 只能是 member（Agent 领写锁退到第二版，D34）",
          Map.of("field", "holderType"));
    }
    if (!access.canWrite()) {
      throw new BusinessException(ErrorCodes.ROLE_DENIED, 403, "只读角色不能编辑");
    }
    DocumentRow fresh = documentMapper.selectDetail(documentId);
    if (fresh.getHolderType() != null) {
      if (fresh.getHolderId().equals(access.member().getId())) {
        return new LockResultVO(documentId, toLock(fresh));
      }
      throw new BusinessException(
          ErrorCodes.CONFLICT,
          409,
          "文档正被编辑，暂时不能取得写锁",
          Map.of("holderType", fresh.getHolderType(), "holderName", fresh.getHolderName()));
    }
    DocLockDO lock = new DocLockDO();
    lock.setDocumentId(documentId);
    lock.setHolderType(BizConstants.HOLDER_TYPE_MEMBER);
    lock.setHolderId(access.member().getId());
    lock.setHolderName(access.member().getName());
    try {
      docLockMapper.insert(lock);
    } catch (DuplicateKeyException e) {
      throw new BusinessException(
          ErrorCodes.CONFLICT,
          409,
          "文档正被编辑，暂时不能取得写锁",
          Map.of("holderType", BizConstants.HOLDER_TYPE_MEMBER));
    }
    DocumentRow updated = documentMapper.selectDetail(documentId);
    return new LockResultVO(documentId, toLock(updated));
  }

  /** 释放本人持有的文档写锁。 */
  @Override
  @Transactional
  public LockResultVO releaseLock(String tenantId, String documentId) {
    Access access = access(tenantId, documentId);
    DocumentRow fresh = documentMapper.selectDetail(documentId);
    if (fresh.getHolderType() == null) {
      throw new BusinessException(ErrorCodes.NOT_FOUND, 404, "当前没有锁可释放");
    }
    if (!fresh.getHolderId().equals(access.member().getId())) {
      throw new BusinessException(ErrorCodes.FORBIDDEN, 403, "锁由他人持有，不能释放");
    }
    docLockMapper.deleteByDocumentAndHolder(documentId, access.member().getId());
    return new LockResultVO(documentId, null);
  }

  /** 校验可写权限与文件头魔数，保存图片到 file_object 表并返回读图路径。 */
  @Override
  @Transactional
  public ImageUploadVO uploadImage(String tenantId, String documentId, MultipartFile file) {
    Access access = access(tenantId, documentId);
    if (!access.canWrite()) {
      throw new BusinessException(ErrorCodes.ROLE_DENIED, 403, "只读角色不能编辑");
    }
    if (file == null || file.isEmpty()) {
      throw new BusinessException(ErrorCodes.FILE_EMPTY, 400, "上传文件为空");
    }
    if (file.getSize() > BizConstants.MAX_IMAGE_BYTES) {
      throw new BusinessException(
          ErrorCodes.FILE_TOO_LARGE,
          413,
          "图片不能超过 5MB",
          Map.of("maxMb", BizConstants.MAX_IMAGE_MB));
    }
    byte[] bytes;
    try {
      bytes = file.getBytes();
    } catch (IOException e) {
      throw new BusinessException(ErrorCodes.INTERNAL, 500, "读取上传文件失败");
    }
    String mime = sniffImageMime(bytes);
    if (mime == null) {
      throw new BusinessException(ErrorCodes.FILE_TYPE_UNSUPPORTED, 415, "只支持 PNG / JPEG / GIF / WebP 图片");
    }
    String id = BizConstants.FILE_ID_PREFIX + UUID.randomUUID().toString().replace("-", "");
    String name = safeImageName(file.getOriginalFilename());
    FileObjectDO stored = new FileObjectDO();
    stored.setId(id);
    stored.setTenantId(tenantId);
    stored.setDocumentId(documentId);
    stored.setName(name);
    stored.setMime(mime);
    stored.setSizeBytes(bytes.length);
    stored.setContent(bytes);
    stored.setCreatedBy(access.member().getId());
    fileObjectMapper.insert(stored);
    return new ImageUploadVO(id, "/api/files/" + id, name, mime, bytes.length);
  }

  private static LockVO toLock(DocumentRow doc) {
    if (doc == null || doc.getHolderType() == null) {
      return null;
    }
    return new LockVO(
        doc.getHolderType(),
        doc.getHolderId(),
        doc.getHolderName(),
        doc.getTaskId(),
        DateTimes.formatDateTime(doc.getLockedAt()));
  }

  private static String blankToNull(String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    return value;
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
    if (original == null) {
      return "image";
    }
    String s = original.replace('\\', '/');
    int slash = s.lastIndexOf('/');
    if (slash >= 0) {
      s = s.substring(slash + 1);
    }
    s = s.replaceAll("\\p{Cntrl}", "").trim();
    if (s.isEmpty()) {
      return "image";
    }
    return s.length() > BizConstants.FILE_NAME_MAX_LENGTH
        ? s.substring(s.length() - BizConstants.FILE_NAME_MAX_LENGTH)
        : s;
  }
}
