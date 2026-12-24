package com.tako.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tako.server.entity.MemberDO;
import com.tako.server.entity.MemberRow;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface MemberMapper extends BaseMapper<MemberDO> {

  MemberDO selectByAccountOrEmail(@Param("account") String account);

  MemberDO selectByAccount(@Param("account") String account);

  MemberRow selectRow(@Param("tenantId") String tenantId, @Param("memberId") String memberId);

  List<MemberRow> listRows(
      @Param("tenantId") String tenantId,
      @Param("q") String q,
      @Param("deptId") String deptId,
      @Param("status") String status,
      @Param("role") String role,
      @Param("sort") String sort,
      @Param("order") String order,
      @Param("limit") int limit,
      @Param("offset") int offset);

  long countRows(
      @Param("tenantId") String tenantId,
      @Param("q") String q,
      @Param("deptId") String deptId,
      @Param("status") String status,
      @Param("role") String role);

  MemberRow selectOwnerRow(@Param("tenantId") String tenantId);

  List<MemberRow> listDeputyRows(
      @Param("tenantId") String tenantId,
      @Param("limit") int limit,
      @Param("offset") int offset);

  long countDeputies(@Param("tenantId") String tenantId);

  long countMembers(@Param("tenantId") String tenantId);

  long countByRoleStatus(
      @Param("tenantId") String tenantId,
      @Param("role") String role,
      @Param("status") String status);
}
