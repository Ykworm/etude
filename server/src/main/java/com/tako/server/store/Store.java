package com.tako.server.store;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;

/** 最小竖切的数据库访问：只读为主，加一张写锁表的一次写入/删除。 */
@Component
public class Store {

  private final JdbcTemplate jdbc;

  public Store(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public record Member(
      String id,
      String tenantId,
      String name,
      String account,
      String email,
      String passwordHash,
      String role,
      String status,
      String source) {}

  public record Project(
      String id,
      String tenantId,
      String name,
      String description,
      String status,
      String createdAt,
      String myRole,
      String leadId,
      String leadName,
      long docCount) {}

  public record Lock(
      String holderType,
      String holderId,
      String holderName,
      String taskId,
      String lockedAt) {}

  public record Doc(
      String id,
      String tenantId,
      String projectId,
      String projectName,
      String title,
      String docType,
      String updatedBy,
      String updatedByName,
      String updatedAt,
      Lock lock) {}

  /** 文档图片（内嵌文件存储）：content 是图片二进制。 */
  public record FileObject(
      String id,
      String tenantId,
      String documentId,
      String name,
      String mime,
      int size,
      byte[] content,
      String createdBy,
      String createdAt) {}

  private static final RowMapper<Member> MEMBER_MAPPER =
      (rs, i) ->
          new Member(
              rs.getString("id"),
              rs.getString("tenant_id"),
              rs.getString("name"),
              rs.getString("account"),
              rs.getString("email"),
              rs.getString("password_hash"),
              rs.getString("role"),
              rs.getString("status"),
              rs.getString("source"));

  public Member findMemberByAccount(String account) {
    List<Member> list =
        jdbc.query(
            "select * from member where lower(account) = lower(?) or lower(email) = lower(?) limit 1",
            MEMBER_MAPPER,
            account,
            account);
    return list.isEmpty() ? null : list.get(0);
  }

  public Member findMember(String id) {
    List<Member> list = jdbc.query("select * from member where id = ?", MEMBER_MAPPER, id);
    return list.isEmpty() ? null : list.get(0);
  }

  private static final String PROJECT_SELECT =
      """
      select p.id, p.tenant_id, p.name, coalesce(p.description, '') as description, p.status,
             to_char(p.created_at AT TIME ZONE 'Asia/Shanghai', 'YYYY-MM-DD') as created_at,
             pm.project_role as my_role,
             (select pm2.member_id from project_member pm2
               where pm2.project_id = p.id and pm2.project_role = '负责人' limit 1) as lead_id,
             (select m2.name from project_member pm2 join member m2 on m2.id = pm2.member_id
               where pm2.project_id = p.id and pm2.project_role = '负责人' limit 1) as lead_name,
             (select count(*) from document d where d.project_id = p.id) as doc_count
      from project p
      join project_member pm on pm.project_id = p.id and pm.member_id = ?
      """;

  private static final RowMapper<Project> PROJECT_MAPPER =
      (rs, i) ->
          new Project(
              rs.getString("id"),
              rs.getString("tenant_id"),
              rs.getString("name"),
              rs.getString("description"),
              rs.getString("status"),
              rs.getString("created_at"),
              rs.getString("my_role"),
              rs.getString("lead_id"),
              rs.getString("lead_name"),
              rs.getLong("doc_count"));

  public List<Project> projectsForMember(String memberId, String tenantId) {
    return jdbc.query(
        PROJECT_SELECT + " where p.tenant_id = ? order by p.created_at desc",
        PROJECT_MAPPER,
        memberId,
        tenantId);
  }

  public Project projectForMember(String projectId, String memberId, String tenantId) {
    List<Project> list =
        jdbc.query(
            PROJECT_SELECT + " where p.id = ? and p.tenant_id = ?",
            PROJECT_MAPPER,
            memberId,
            projectId,
            tenantId);
    return list.isEmpty() ? null : list.get(0);
  }

  public String projectRole(String projectId, String memberId) {
    List<String> list =
        jdbc.queryForList(
            "select project_role from project_member where project_id = ? and member_id = ?",
            String.class,
            projectId,
            memberId);
    return list.isEmpty() ? null : list.get(0);
  }

  private static final String DOC_SELECT =
      """
      select d.id, d.tenant_id, d.project_id, p.name as project_name, d.title, d.doc_type,
             d.updated_by,
             m.name as updated_by_name,
             to_char(d.updated_at AT TIME ZONE 'Asia/Shanghai', 'YYYY-MM-DD HH24:MI:SS') as updated_at,
             l.holder_type, l.holder_id, l.holder_name, l.task_id,
             to_char(l.locked_at AT TIME ZONE 'Asia/Shanghai', 'YYYY-MM-DD HH24:MI:SS') as locked_at
      from document d
      join project p on p.id = d.project_id
      left join member m on m.id = d.updated_by
      left join doc_lock l on l.document_id = d.id
      """;

  private static final RowMapper<Doc> DOC_MAPPER =
      (rs, i) -> {
        Lock lock = null;
        String holderType = rs.getString("holder_type");
        if (holderType != null) {
          lock =
              new Lock(
                  holderType,
                  rs.getString("holder_id"),
                  rs.getString("holder_name"),
                  rs.getString("task_id"),
                  rs.getString("locked_at"));
        }
        return new Doc(
            rs.getString("id"),
            rs.getString("tenant_id"),
            rs.getString("project_id"),
            rs.getString("project_name"),
            rs.getString("title"),
            rs.getString("doc_type"),
            rs.getString("updated_by"),
            rs.getString("updated_by_name"),
            rs.getString("updated_at"),
            lock);
      };

  public List<Doc> listDocs(String tenantId, String projectId, String q) {
    StringBuilder sql = new StringBuilder(DOC_SELECT).append(" where d.tenant_id = ?");
    List<Object> args = new ArrayList<>();
    args.add(tenantId);
    if (projectId != null && !projectId.isBlank()) {
      sql.append(" and d.project_id = ?");
      args.add(projectId);
    }
    if (q != null && !q.isBlank()) {
      sql.append(" and d.title ilike ?");
      args.add("%" + q.trim() + "%");
    }
    sql.append(" order by d.updated_at desc, d.id");
    return jdbc.query(sql.toString(), DOC_MAPPER, args.toArray());
  }

  public Doc findDoc(String documentId) {
    List<Doc> list = jdbc.query(DOC_SELECT + " where d.id = ?", DOC_MAPPER, documentId);
    return list.isEmpty() ? null : list.get(0);
  }

  public void insertLock(String documentId, String holderType, String holderId, String holderName) {
    jdbc.update(
        "insert into doc_lock (document_id, holder_type, holder_id, holder_name) values (?, ?, ?, ?)",
        documentId,
        holderType,
        holderId,
        holderName);
  }

  public int deleteLock(String documentId, String holderId) {
    return jdbc.update(
        "delete from doc_lock where document_id = ? and holder_id = ?", documentId, holderId);
  }

  public void insertFile(
      String id,
      String tenantId,
      String documentId,
      String name,
      String mime,
      byte[] content,
      String createdBy) {
    jdbc.update(
        "insert into file_object (id, tenant_id, document_id, name, mime, size_bytes, content, created_by)"
            + " values (?, ?, ?, ?, ?, ?, ?, ?)",
        id,
        tenantId,
        documentId,
        name,
        mime,
        content.length,
        content,
        createdBy);
  }

  public FileObject findFile(String id) {
    List<FileObject> list =
        jdbc.query(
            """
            select id, tenant_id, document_id, name, mime, size_bytes, content, created_by,
                   to_char(created_at AT TIME ZONE 'Asia/Shanghai', 'YYYY-MM-DD HH24:MI:SS') as created_at
            from file_object where id = ?
            """,
            (rs, i) ->
                new FileObject(
                    rs.getString("id"),
                    rs.getString("tenant_id"),
                    rs.getString("document_id"),
                    rs.getString("name"),
                    rs.getString("mime"),
                    rs.getInt("size_bytes"),
                    rs.getBytes("content"),
                    rs.getString("created_by"),
                    rs.getString("created_at")),
            id);
    return list.isEmpty() ? null : list.get(0);
  }

  /** 项目里可编辑（负责人/成员）与只读的人数，供「正在编辑的人」卡片的底部说明。 */
  public int[] countProjectMembers(String projectId) {
    Map<String, Object> row =
        jdbc.queryForMap(
            """
            select coalesce(sum(case when project_role in ('负责人', '成员') then 1 else 0 end), 0)::int as editable,
                   coalesce(sum(case when project_role = '只读' then 1 else 0 end), 0)::int as readonly
            from project_member where project_id = ?
            """,
            projectId);
    return new int[] {((Number) row.get("editable")).intValue(), ((Number) row.get("readonly")).intValue()};
  }
}
