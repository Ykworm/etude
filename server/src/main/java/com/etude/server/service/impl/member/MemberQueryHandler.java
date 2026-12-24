package com.etude.server.service.impl.member;

import com.etude.server.common.BizConstants;
import com.etude.server.common.BusinessException;
import com.etude.server.common.DateTimes;
import com.etude.server.common.ErrorCodes;
import com.etude.server.common.Params;
import com.etude.server.dto.MemberListQuery;
import com.etude.server.entity.DepartmentDO;
import com.etude.server.entity.MemberDO;
import com.etude.server.entity.MemberProjectRow;
import com.etude.server.entity.MemberRow;
import com.etude.server.mapper.DepartmentMapper;
import com.etude.server.mapper.MemberMapper;
import com.etude.server.mapper.ProjectMapper;
import com.etude.server.service.GatewayEntityService;
import com.etude.server.service.GatewayService;
import com.etude.server.service.TenantGuardService;
import com.etude.server.vo.MemberListVO;
import com.etude.server.vo.MemberProjectListVO;
import com.etude.server.vo.MemberProjectVO;
import com.etude.server.vo.MemberUsageVO;
import com.etude.server.vo.MemberVO;
import com.etude.server.vo.PageVO;
import com.etude.server.vo.UsageDayVO;
import com.etude.server.vo.UsageModelVO;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** 成员只读查询与用量聚合处理器。 */
@Component
public class MemberQueryHandler {

  private final TenantGuardService guard;
  private final MemberMapper memberMapper;
  private final DepartmentMapper departmentMapper;
  private final ProjectMapper projectMapper;
  private final GatewayService gatewayService;
  private final GatewayEntityService gatewayEntityService;
  private final MemberSupport support;

  public MemberQueryHandler(
      TenantGuardService guard,
      MemberMapper memberMapper,
      DepartmentMapper departmentMapper,
      ProjectMapper projectMapper,
      GatewayService gatewayService,
      GatewayEntityService gatewayEntityService,
      MemberSupport support) {
    this.guard = guard;
    this.memberMapper = memberMapper;
    this.departmentMapper = departmentMapper;
    this.projectMapper = projectMapper;
    this.gatewayService = gatewayService;
    this.gatewayEntityService = gatewayEntityService;
    this.support = support;
  }

  /** 按条件分页查询企业成员列表。 */
  public MemberListVO listMembers(String tenantId, MemberListQuery query) {
    guard.requireConsoleAdmin(tenantId);
    int page = Params.pageOf(query.getPage(), "page");
    int pageSize = Params.pageSizeOf(query.getPageSize(), BizConstants.MEMBER_PAGE_SIZE, "pageSize");
    String status = Params.trimToNull(query.getStatus());
    if (status != null && !BizConstants.MEMBER_STATUSES.contains(status)) {
      throw Params.badRequest("status", "status 取值非法");
    }
    String role = Params.trimToNull(query.getRole());
    if (role != null && !BizConstants.TENANT_ROLES.contains(role)) {
      throw Params.badRequest("role", "role 取值非法");
    }
    String sort = Params.trimToNull(query.getSort());
    if (sort == null) {
      sort = BizConstants.SORT_CREATED_AT;
    } else if (!List.of(
            BizConstants.SORT_CREATED_AT,
            BizConstants.SORT_NAME,
            BizConstants.SORT_ACCOUNT,
            BizConstants.SORT_LAST_LOGIN_AT)
        .contains(sort)) {
      throw Params.badRequest("sort", "sort 取值非法");
    }
    String order = Params.trimToNull(query.getOrder());
    if (order == null) {
      order = BizConstants.ORDER_DESC;
    } else if (!BizConstants.ORDER_ASC.equals(order) && !BizConstants.ORDER_DESC.equals(order)) {
      throw Params.badRequest("order", "order 只能取 asc / desc");
    }
    String deptId = Params.trimToNull(query.getDeptId());
    if (deptId != null) {
      DepartmentDO dept = departmentMapper.selectById(deptId);
      if (dept == null) {
        throw new BusinessException(ErrorCodes.NOT_FOUND, 404, "部门不存在");
      }
      if (!tenantId.equals(dept.getTenantId())) {
        throw new BusinessException(ErrorCodes.TENANT_MISMATCH, 404, "部门不属于本企业");
      }
    }
    String q = Params.trimToNull(query.getQ());
    long total = memberMapper.countRows(tenantId, q, deptId, status, role);
    List<MemberRow> rows =
        memberMapper.listRows(
            tenantId,
            q,
            deptId,
            status,
            role,
            sort,
            order,
            pageSize,
            (page - 1) * pageSize);
    List<MemberVO> items = new ArrayList<>();
    for (MemberRow row : rows) {
      items.add(support.toMemberVO(row, null, null, null));
    }
    return new MemberListVO(items, new PageVO(page, pageSize, total));
  }

  /** 查询成员详情及近 30 天网关调用统计。 */
  public MemberVO getMember(String tenantId, String memberId) {
    guard.requireConsoleAdmin(tenantId);
    MemberDO member = support.requireMember(tenantId, memberId);
    MemberRow row = memberMapper.selectRow(tenantId, memberId);
    if (row == null) {
      throw new BusinessException(ErrorCodes.NOT_FOUND, 404, "成员不存在");
    }
    MemberUsageVO usage = buildUsage(member, row);
    return support.toMemberVO(row, null, row.getVersion(), usage);
  }

  /** 查询成员参加的本企业项目列表。 */
  public MemberProjectListVO listMemberProjects(String tenantId, String memberId) {
    guard.requireConsoleAdmin(tenantId);
    support.requireMember(tenantId, memberId);
    List<MemberProjectRow> rows = projectMapper.listForMemberInTenant(tenantId, memberId);
    List<MemberProjectVO> items = new ArrayList<>();
    for (MemberProjectRow row : rows) {
      items.add(
          new MemberProjectVO(
              row.getId(),
              row.getName(),
              Params.blankToNull(row.getDeptId()),
              Params.blankToNull(row.getDeptName()),
              row.getRole()));
    }
    return new MemberProjectListVO(
        items, new PageVO(BizConstants.DEFAULT_PAGE, BizConstants.DEFAULT_PAGE_SIZE, items.size()));
  }

  /** 汇总成员近 30 天网关调用次数、令牌数及按日/按模型分布。 */
  private MemberUsageVO buildUsage(MemberDO member, MemberRow row) {
    LocalDate to = DateTimes.today();
    LocalDate from = to.minusDays(BizConstants.USAGE_DAYS - 1L);
    Map<LocalDate, long[]> dayStats = new HashMap<>();
    Map<String, long[]> modelStats = new LinkedHashMap<>();
    long totalCalls = 0;
    long totalTokens = 0;
    boolean activeMember = BizConstants.MEMBER_STATUS_ACTIVE.equals(member.getStatus());
    boolean activeKey =
        row.getVkStatus() != null && BizConstants.VK_STATUS_ACTIVE.equals(row.getVkStatus());
    if (activeMember && activeKey && row.getVkName() != null) {
      String gatewayId = Params.blankToNull(row.getVkGatewayId());
      if (gatewayId == null) {
        GatewayService.GatewayVirtualKey existing =
            gatewayEntityService.findGatewayVirtualKeyByName(row.getVkName());
        gatewayId = existing == null ? null : existing.id();
      }
      if (gatewayId != null) {
        List<GatewayService.GatewayLogRow> logs =
            gatewayService.listLogs(
                gatewayId, DateTimes.startOfDay(from), DateTimes.startOfDay(to.plusDays(1)));
        for (GatewayService.GatewayLogRow log : logs) {
          OffsetDateTime ts = DateTimes.parseOffsetDateTime(log.timestamp());
          if (ts == null) {
            continue;
          }
          LocalDate date = DateTimes.toLocalDate(ts);
          if (date.isBefore(from) || date.isAfter(to)) {
            continue;
          }
          long[] day = dayStats.computeIfAbsent(date, k -> new long[] {0, 0});
          day[0] += 1;
          day[1] += log.tokens();
          String model = log.model() == null || log.model().isBlank() ? "未知模型" : log.model();
          long[] modelStat = modelStats.computeIfAbsent(model, k -> new long[] {0, 0});
          modelStat[0] += 1;
          modelStat[1] += log.tokens();
          totalCalls += 1;
          totalTokens += log.tokens();
        }
      }
    }
    List<UsageDayVO> series = new ArrayList<>();
    for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
      long[] stat = dayStats.getOrDefault(d, new long[] {0, 0});
      series.add(new UsageDayVO(DateTimes.formatDate(d), stat[0], stat[1]));
    }
    List<UsageModelVO> byModel = new ArrayList<>();
    for (Map.Entry<String, long[]> e : modelStats.entrySet()) {
      byModel.add(new UsageModelVO(e.getKey(), e.getKey(), e.getValue()[0], e.getValue()[1]));
    }
    byModel.sort(Comparator.comparingLong(UsageModelVO::tokens).reversed());
    long dailyAvg = Math.round(totalCalls / (double) BizConstants.USAGE_DAYS);
    return new MemberUsageVO(
        DateTimes.formatDate(from),
        DateTimes.formatDate(to),
        totalCalls,
        totalTokens,
        dailyAvg,
        series,
        byModel);
  }
}
