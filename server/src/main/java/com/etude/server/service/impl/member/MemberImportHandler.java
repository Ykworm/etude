package com.etude.server.service.impl.member;

import com.etude.server.common.BizConstants;
import com.etude.server.common.BusinessException;
import com.etude.server.common.DateTimes;
import com.etude.server.common.ErrorCodes;
import com.etude.server.common.IdGenerator;
import com.etude.server.common.Params;
import com.etude.server.common.TabularImportParser;
import com.etude.server.entity.DepartmentDO;
import com.etude.server.entity.SyncLogDO;
import com.etude.server.entity.TenantDO;
import com.etude.server.mapper.SyncLogMapper;
import com.etude.server.service.GatewayEntityService;
import com.etude.server.service.TenantGuardService;
import com.etude.server.vo.ImportFailedItemVO;
import com.etude.server.vo.ImportItemVO;
import com.etude.server.vo.ImportResultVO;
import com.etude.server.vo.MemberVO;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/** 成员批量表格导入处理器。 */
@Component
public class MemberImportHandler {

  private static final Logger log = LoggerFactory.getLogger(MemberImportHandler.class);

  /** 单行成员建号回调，由生命周期服务提供实际注册逻辑。 */
  @FunctionalInterface
  public interface MemberProvisioner {
    MemberVO provision(
        TenantDO tenant,
        String name,
        String account,
        String email,
        String deptId,
        String source);
  }

  private final TenantGuardService guard;
  private final GatewayEntityService gatewayEntityService;
  private final SyncLogMapper syncLogMapper;
  private final MemberSupport support;

  public MemberImportHandler(
      TenantGuardService guard,
      GatewayEntityService gatewayEntityService,
      SyncLogMapper syncLogMapper,
      MemberSupport support) {
    this.guard = guard;
    this.gatewayEntityService = gatewayEntityService;
    this.syncLogMapper = syncLogMapper;
    this.support = support;
  }

  /** 解析表格并逐行独立建号，完成后写入手动导入日志。 */
  public ImportResultVO doImport(
      String tenantId, MultipartFile file, MemberProvisioner provisioner) {
    TenantDO tenant = guard.requireTenant(tenantId);
    guard.requireTenantActive(tenant);
    List<TabularImportParser.Row> rows = TabularImportParser.parse(file);
    if (!rows.isEmpty()) {
      // 先确认网关可用：网关离线时整批按 50301 / 50201 失败，不做半批
      gatewayEntityService.ensureCustomerId(tenant);
    }
    int added = 0;
    List<ImportItemVO> items = new ArrayList<>();
    List<ImportFailedItemVO> failedItems = new ArrayList<>();
    for (TabularImportParser.Row row : rows) {
      try {
        String email = Params.trimToNull(row.email());
        if (email != null && !MemberSupport.EMAIL_PATTERN.matcher(email).matches()) {
          throw Params.badRequest("email", "邮箱格式不正确");
        }
        String deptId = null;
        String deptName = Params.trimToNull(row.department());
        if (deptName != null) {
          DepartmentDO dept = support.findDepartmentByName(tenantId, deptName);
          if (dept == null) {
            throw new BusinessException(
                ErrorCodes.VALIDATION_FAILED,
                422,
                "业务校验不通过",
                Map.of("reason", "部门「" + deptName + "」在本企业不存在"));
          }
          deptId = dept.getId();
        }
        MemberVO vo =
            provisioner.provision(
                tenant, row.name(), row.account(), email, deptId, BizConstants.SOURCE_IMPORT);
        items.add(
            new ImportItemVO(
                row.rowNumber(), vo.id(), vo.name(), vo.account(), vo.deptId(), vo.status()));
        added++;
      } catch (BusinessException e) {
        failedItems.add(
            new ImportFailedItemVO(
                row.rowNumber(),
                row.name() == null ? "" : row.name(),
                row.account() == null ? "" : row.account(),
                e.getCode(),
                e.getMessage()));
      } catch (RuntimeException e) {
        log.error("import row failed unexpectedly: row={}", row.rowNumber(), e);
        failedItems.add(
            new ImportFailedItemVO(
                row.rowNumber(),
                row.name() == null ? "" : row.name(),
                row.account() == null ? "" : row.account(),
                ErrorCodes.INTERNAL,
                "服务内部错误"));
      }
    }
    writeSyncLog(
        tenantId,
        BizConstants.SYNC_SOURCE_MANUAL,
        added,
        0,
        0,
        failedItems.isEmpty()
            ? BizConstants.SYNC_RESULT_SUCCESS
            : BizConstants.SYNC_RESULT_PARTIAL,
        "管理员手动批量导入");
    return new ImportResultVO(rows.size(), added, 0, failedItems.size(), items, failedItems);
  }

  private void writeSyncLog(
      String tenantId,
      String source,
      int added,
      int updated,
      int disabled,
      String result,
      String message) {
    SyncLogDO syncLog = new SyncLogDO();
    syncLog.setId(IdGenerator.nextId(BizConstants.SYNC_LOG_ID_PREFIX).toUpperCase());
    syncLog.setTenantId(tenantId);
    syncLog.setSource(source);
    syncLog.setSyncedAt(DateTimes.now());
    syncLog.setResult(result);
    syncLog.setAdded(added);
    syncLog.setUpdated(updated);
    syncLog.setDisabled(disabled);
    syncLog.setMessage(message);
    syncLogMapper.insert(syncLog);
  }
}
