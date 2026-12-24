/* =============================================================
   Tako-j 原型假数据
   -------------------------------------------------------------
   全部数据挂在 window.MOCK 上。所有页面共用这一份，数字必须能对上：
   示例企业 E-1001 有 12 名成员、3 个部门；部门用量 = 部门内成员用量之和；
   模型用量 = 各成员用量之和。这些汇总由本文件底部的代码算出，不会算错。

   约定：
   - 实体编号稳定：企业 E-xxxx、部门 D-xxxx、成员 M-xxxx、项目 P-xxxx、
     文档 DOC-xxxx、厂商 V-xxx、模型 MD-xxxx、
     额度 Q-xxxx、限流 RL-xxxx、技能 SK-xxxx、专家 EX-xxxx、
     功能开关 F-xxxx、日志 L-xxxx、同步记录 SYNC-xxxx。
   - 实体之间一律用编号引用（如文档里的 projectId、成员编号）。
   - 日期锚定在 FIXED_TODAY = '2026-12-23'，不随打开日期变化。
   - 用量、日志等大批量数据用带种子的伪随机数生成，每次打开数字一致。
   - 页面上的增删改只改内存（MOCK），刷新后恢复，这是约定好的演示行为。

   各实体字段（后面做页面的代理直接用，不要再另造字段名）：

   enterprises 企业
     id            编号，如 'E-1001'
     name          企业名称
     status        '正常' | '刚开通' | '已停用'
     ownerName     主管理员姓名（展示用）
     adminAccount  主管理员账号
     memberCount   成员数（展示用；示例企业以 members 里实际条数为准）
     createdAt     开通时间 'YYYY-MM-DD'
     note          备注

   departments 部门（session.enterpriseId 下的）
     id            编号 'D-xxxx'
     name          部门名称
     leadMemberId  负责人成员编号（可为 null）
     createdAt     建立时间

   members 成员（跨企业；控制台页面要按 enterpriseId 过滤）
     id            编号 'M-xxxx'
     enterpriseId  所属企业编号
     name          姓名
     account       账号（登录名，也是展示账号）
     email         邮箱
     phone         手机号
     deptId        部门编号
     role          'owner' | 'deputy' | 'member'（企业内角色）
     status        '正常' | '停用中' | '已停用'
     source        'manual' | 'wecom' | 'feishu' | 'import'（来源）
     vkey          虚拟 Key：{ status: '已开通'|'停用中'|'已停用',
                             name: 'bf-E1001-M1001',   // 网关里的 Key 名
                             value,                    // 演示用明文；停用中 / 已停用为 null
                             createdAt, expiresAt, rotatedAt }
     lastLoginAt   最近登录 'YYYY-MM-DD HH:mm'，可为 null
     createdAt     加入时间

   projects 项目（线上项目）
     id            编号 'P-xxxx'
     name          项目名
     deptId        挂靠部门
     leadId        负责人（成员编号）
     memberIds     成员（可编辑）
     readonlyIds   只读成员
     status        '进行中' | '已归档'
     createdAt     建立时间
     description   一句话说明

   documents 文档
     id            编号 'DOC-xxxx'
     projectId     所属项目
     title         标题
     docType       文档类型（只用于展示）：'rich'（在线文档） | 'docx' | 'xlsx' | 'pptx'
     updatedBy     最近编辑人（成员编号）
     updatedAt     'YYYY-MM-DD HH:mm'
     lockedBy      写锁：'agent' | 'member' | null（第一版网页端不领放写锁，通常为 null；'agent' 是第二版预留枚举，D34/D35）
     agentBlocks   Agent 写入的块数（第一版没有 Agent 写入，恒为 0；第二版预留）

   vendors / models 供应商 / 模型目录（provider 为 Bifrost 内置枚举名）
     vendors: { id: 'deepseek' 等 provider 名, name: 展示名 }
     models:  { id 模型名（如 deepseek-chat）, name, vendorId 对应 vendors.id, contextLen 上下文长度（万 token）,
                priceIn / priceOut 每百万令牌单价（元，参考价）,
                enabled 目录内是否有效（企业页展示时按本企业启用密钥过滤）,
                visible 可见范围 { type: 'all' | 'whitelist',
                                   departments: [部门编号], members: [成员编号] } }

   providerKeys 各企业供应商密钥归属（真 Key 只存 Bifrost，网站只存 gatewayKeyId 归属，不存明文）
     { id 'PK-xxxx', enterpriseId, gatewayKeyId（Bifrost 的 key id）, provider（供应商枚举名）,
       name, maskedValue（掩码，仅展示）, baseUrl（供应商级接口地址，空 = 官方默认）,
       models ['*'] 或模型名数组, enabled 是否启用, status '正常', updatedAt }

   enterpriseQuotas 企业额度（租户级 Customer 额度，每个企业一笔；上限由平台运营设置）
     { id 'EQ-xxxx', enterpriseId, period '2026-12', tokenQuota 月度令牌额度上限,
       usedTokens 本月已用（= 企业成员 30 天令牌之和，由代码算出） }

   quotas 部门额度（每个部门一笔，跨模型的令牌总额度）
     { id 'Q-xxxx', deptId, period '2026-12', tokenQuota 月度令牌额度,
       usedTokens 本月已用（= MOCK.usage.byDepartment 里 30 天令牌之和，由代码算出） }

   rateLimits 成员额度与限流（每名成员一笔）
     { id 'RL-xxxx', memberId, rpm 每分钟请求数,
       monthlyTokens 月度令牌上限（与部门额度、企业额度同时生效） }

   gateway 模型网关运行态（P-03 与 A-19 用）
     { name, status, lastHeartbeat, lastReconcileAt, reconcileInterval,
       providers: [{ vendorId, keyStatus, modelCount, syncedAt }],
       reconciliation: { lastAt, gatewayTokens, localTokens, diff, status },
       runs: [{ time, gatewayTokens, localTokens, diff, status }],
       pendingCompensations: [{ memberId, vkeyName, reason }] }

   skills 技能 / experts 专家
     { id 'SK-xxxx'/'EX-xxxx', name, description,
       delivery 下发策略 { mode: 'all'|'whitelist'|'blacklist'|'none',
                           departments, members }（黑名单优先）,
       updatedAt }

   featureToggles 功能开关
     { id 'F-xxxx', name, description,
       policy '允许所有成员' | '仅名单内可用' | '名单外可用' | '禁止所有成员',
       roster { departments, members }（仅名单内 / 名单外可用时有值）,
       updatedAt }

   policies 企业策略（A-12 用）
     fixedConfirm  始终需要确认（只读）
     fixedDeny     始终禁止（只读）
     items         可配置项 [{ id, name, description, level: '禁止'|'需确认'|'允许' }]
     rules         文案规则（本机任务挂起等确认）

   usage 用量（30 天，锚定 FIXED_TODAY）
     dates            30 天日期数组 ['2026-11-24', ..., '2026-12-23']
     byMember         { 成员编号: [{ date, calls, tokens }] }（跨模型合计）
     byDepartment     { 部门编号: 同上 }（= 部门内成员之和）
     byModel          { 模型编号: 同上 }（= 各成员之和）
     detail           { 成员编号: { 模型编号: [{ date, calls, tokens }] } }
     today            { calls 今日调用合计, tokens 今日令牌合计 }
     yesterday        { calls, tokens }（供首页算环比）

   logs 日志（50 条，四类都有）
     { id 'L-xxxx', time 'YYYY-MM-DD HH:mm:ss', type 'login'|'config'|'model'|'tool',
       actorId 成员编号或 'U-0000'（平台）,
       action 动作, target 对象, detail 详情, ip, result '成功'|'失败' }

   loginMethods / syncLogs 登录方式与组织架构同步记录（A-07 用）
     loginMethods: { id 'password'|'wecom'|'feishu', name, enabled,
                     sync: { enabled, range, cron, lastSyncAt } | null }
     syncLogs:     { id 'SYNC-xxxx', source 'wecom'|'feishu', time,
                     result '成功'|'部分失败', added, updated, disabled, message }

   demoUsers 四种身份对应的演示人物（身份切换用）
     { role: { role, userId, name, enterpriseId, deptName, title } }
   ============================================================= */

(function () {
  var FIXED_TODAY = '2026-12-23';

  /* ---------- 带种子的伪随机数（保证每次打开数字一致） ---------- */
  function mulberry32(seed) {
    var t = seed >>> 0;
    return function () {
      t += 0x6d2b79f5;
      var r = Math.imul(t ^ (t >>> 15), 1 | t);
      r ^= r + Math.imul(r ^ (r >>> 7), 61 | r);
      return ((r ^ (r >>> 14)) >>> 0) / 4294967296;
    };
  }
  function pad(n) { return n < 10 ? '0' + n : '' + n; }
  function addDays(dateStr, n) {
    var d = new Date(dateStr + 'T00:00:00');
    d.setDate(d.getDate() + n);
    return d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate());
  }

  /* ---------- 企业 ---------- */
  var enterprises = [
    { id: 'E-1001', name: '星云智造', status: '正常', ownerName: '沈一舟', adminAccount: 'shenyizhou', memberCount: 12, createdAt: '2026-09-01', note: '示例企业，原型里的主场景' },
    { id: 'E-1002', name: '蓝港数科', status: '刚开通', ownerName: '魏子谦', adminAccount: 'weiziqian', memberCount: 1, createdAt: '2026-12-20', note: '平台刚开通，主管理员还没添加成员' },
    { id: 'E-1003', name: '峰岭能源', status: '已停用', ownerName: '程屹', adminAccount: 'chengyi', memberCount: 1, createdAt: '2026-05-11', note: '合同到期，已整体停用' }
  ];

  /* ---------- 部门（示例企业 E-1001） ---------- */
  var departments = [
    { id: 'D-1001', name: '研发部', leadMemberId: 'M-1003', createdAt: '2026-09-01' },
    { id: 'D-1002', name: '产品部', leadMemberId: 'M-1002', createdAt: '2026-09-01' },
    { id: 'D-1003', name: '市场部', leadMemberId: 'M-1006', createdAt: '2026-09-15' }
  ];

  /* ---------- 成员 ----------
     示例企业 12 名：1 主管理员 + 2 副管理员 + 9 成员，其中 1 名停用中。
     虚拟 Key 三种状态都有：M-1011 正常但 Key 已停用（长期未登录被回收），
     M-1012 成员停用中、Key 停用中。 */
  function vkey(status, createdAt, expiresAt, rotatedAt) {
    return { status: status, name: '', createdAt: createdAt, expiresAt: expiresAt, rotatedAt: rotatedAt || null };
  }
  var members = [
    { id: 'M-1001', enterpriseId: 'E-1001', name: '沈一舟', account: 'shenyizhou', email: 'shen.yizhou@xingyun.example', phone: '138-0101-0001', deptId: 'D-1001', role: 'owner', status: '正常', source: 'manual', vkey: vkey('已开通', '2026-09-01', '2027-03-01', '2026-12-01'), lastLoginAt: '2026-12-23 08:47', createdAt: '2026-09-01' },
    { id: 'M-1002', enterpriseId: 'E-1001', name: '顾晓岚', account: 'gu.xiaolan', email: 'gu.xiaolan@xingyun.example', phone: '138-0101-0002', deptId: 'D-1002', role: 'deputy', status: '正常', source: 'manual', vkey: vkey('已开通', '2026-09-02', '2027-03-02', '2026-11-20'), lastLoginAt: '2026-12-23 09:05', createdAt: '2026-09-02' },
    { id: 'M-1003', enterpriseId: 'E-1001', name: '陆则明', account: 'lu.zeming', email: 'lu.zeming@xingyun.example', phone: '138-0101-0003', deptId: 'D-1001', role: 'deputy', status: '正常', source: 'wecom', vkey: vkey('已开通', '2026-09-03', '2027-03-03', null), lastLoginAt: '2026-12-22 18:32', createdAt: '2026-09-03' },
    { id: 'M-1004', enterpriseId: 'E-1001', name: '林知远', account: 'lin.zhiyuan', email: 'lin.zhiyuan@xingyun.example', phone: '138-0101-0004', deptId: 'D-1001', role: 'member', status: '正常', source: 'wecom', vkey: vkey('已开通', '2026-09-05', '2027-03-05', null), lastLoginAt: '2026-12-23 09:41', createdAt: '2026-09-05' },
    { id: 'M-1005', enterpriseId: 'E-1001', name: '苏婉青', account: 'su.wanqing', email: 'su.wanqing@xingyun.example', phone: '138-0101-0005', deptId: 'D-1002', role: 'member', status: '正常', source: 'manual', vkey: vkey('已开通', '2026-09-08', '2027-03-08', null), lastLoginAt: '2026-12-22 16:12', createdAt: '2026-09-08' },
    { id: 'M-1006', enterpriseId: 'E-1001', name: '周柏文', account: 'zhou.bowen', email: 'zhou.bowen@xingyun.example', phone: '138-0101-0006', deptId: 'D-1003', role: 'member', status: '正常', source: 'feishu', vkey: vkey('已开通', '2026-09-15', '2027-03-15', null), lastLoginAt: '2026-12-23 10:02', createdAt: '2026-09-15' },
    { id: 'M-1007', enterpriseId: 'E-1001', name: '韩思成', account: 'han.sicheng', email: 'han.sicheng@xingyun.example', phone: '138-0101-0007', deptId: 'D-1001', role: 'member', status: '正常', source: 'wecom', vkey: vkey('已开通', '2026-10-02', '2027-04-02', null), lastLoginAt: '2026-12-21 14:55', createdAt: '2026-10-02' },
    { id: 'M-1008', enterpriseId: 'E-1001', name: '郑雨桐', account: 'zheng.yutong', email: 'zheng.yutong@xingyun.example', phone: '138-0101-0008', deptId: 'D-1002', role: 'member', status: '正常', source: 'manual', vkey: vkey('已开通', '2026-10-11', '2027-04-11', null), lastLoginAt: '2026-12-23 08:15', createdAt: '2026-10-11' },
    { id: 'M-1009', enterpriseId: 'E-1001', name: '何俊驰', account: 'he.junchi', email: 'he.junchi@xingyun.example', phone: '138-0101-0009', deptId: 'D-1003', role: 'member', status: '正常', source: 'feishu', vkey: vkey('已开通', '2026-10-20', '2027-04-20', null), lastLoginAt: '2026-12-20 11:40', createdAt: '2026-10-20' },
    { id: 'M-1010', enterpriseId: 'E-1001', name: '冯芷晴', account: 'feng.zhiqing', email: 'feng.zhiqing@xingyun.example', phone: '138-0101-0010', deptId: 'D-1001', role: 'member', status: '正常', source: 'manual', vkey: vkey('已开通', '2026-11-05', '2027-05-05', null), lastLoginAt: '2026-12-22 20:08', createdAt: '2026-11-05' },
    { id: 'M-1011', enterpriseId: 'E-1001', name: '曹铭轩', account: 'cao.mingxuan', email: 'cao.mingxuan@xingyun.example', phone: '138-0101-0011', deptId: 'D-1003', role: 'member', status: '正常', source: 'wecom', vkey: vkey('已停用', '2026-11-12', '2026-12-12', null), lastLoginAt: '2026-11-08 17:26', createdAt: '2026-11-12' },
    { id: 'M-1012', enterpriseId: 'E-1001', name: '吴倩文', account: 'wu.qianwen', email: 'wu.qianwen@xingyun.example', phone: '138-0101-0012', deptId: 'D-1002', role: 'member', status: '停用中', source: 'manual', vkey: vkey('停用中', '2026-11-20', '2027-05-20', null), lastLoginAt: '2026-12-03 09:30', createdAt: '2026-11-20' }
  ];
  // 其他两家企业各有一名主管理员，平台后台用
  members.push(
    { id: 'M-2001', enterpriseId: 'E-1002', name: '魏子谦', account: 'weiziqian', email: 'weiziqian@langang.example', phone: '139-0202-0001', deptId: null, role: 'owner', status: '正常', source: 'manual', vkey: vkey('已开通', '2026-12-20', '2027-06-20', null), lastLoginAt: '2026-12-21 10:18', createdAt: '2026-12-20' },
    { id: 'M-3001', enterpriseId: 'E-1003', name: '程屹', account: 'chengyi', email: 'chengyi@fengling.example', phone: '137-0303-0001', deptId: null, role: 'owner', status: '已停用', source: 'manual', vkey: vkey('已停用', '2026-05-11', '2026-11-11', null), lastLoginAt: '2026-11-10 15:02', createdAt: '2026-05-11' }
  );
  // 给每个虚拟 Key 补上网关里的名字（IAM 按租户编号和成员编号生成）
  members.forEach(function (m) { m.vkey.name = 'bf-' + m.enterpriseId.replace('-', '') + '-' + m.id.replace('-', ''); });
  // 原型演示用的虚拟 Key 明文。实施时从网关现读，网站不落库。
  members.forEach(function (m) {
    if (m.vkey.status !== '已开通') {
      m.vkey.value = null;
      m.vkName = m.vkey.name;
      return;
    }
    var seed = (m.enterpriseId + m.id).replace(/-/g, '').toLowerCase();
    m.vkey.value = 'sk-bf-demo' + seed + '000000000000000000000000000000'.slice(0, Math.max(0, 32 - seed.length));
    m.vkName = m.vkey.name;
  });

  /* ---------- 项目（4 个，各有负责人 / 成员 / 只读） ---------- */
  var projects = [
    { id: 'P-2001', name: '官网改版', deptId: 'D-1001', leadId: 'M-1004', memberIds: ['M-1005', 'M-1007'], readonlyIds: ['M-1006'], status: '进行中', createdAt: '2026-11-03', description: '企业官网视觉与内容全面改版' },
    { id: 'P-2002', name: '客户数据看板', deptId: 'D-1002', leadId: 'M-1005', memberIds: ['M-1004', 'M-1008'], readonlyIds: ['M-1002'], status: '进行中', createdAt: '2026-11-18', description: '销售与交付数据的统一看板' },
    { id: 'P-2003', name: '新品发布传播', deptId: 'D-1003', leadId: 'M-1006', memberIds: ['M-1009', 'M-1011'], readonlyIds: [], status: '进行中', createdAt: '2026-12-01', description: '春季新品的全渠道传播计划' },
    { id: 'P-2004', name: '知识库梳理', deptId: 'D-1001', leadId: 'M-1010', memberIds: ['M-1007'], readonlyIds: ['M-1008', 'M-1011'], status: '进行中', createdAt: '2026-12-10', description: '把散落的工程文档整理进企业知识库' }
  ];

  /* ---------- 文档（每个项目 3-6 份，共 18 份） ---------- */
  var documents = [
    { id: 'DOC-3001', projectId: 'P-2001', title: '官网改版需求清单', docType: 'rich', updatedBy: 'M-1004', updatedAt: '2026-12-22 17:40', lockedBy: null, agentBlocks: 0 },
    { id: 'DOC-3002', projectId: 'P-2001', title: '首页视觉稿评审记录', docType: 'rich', updatedBy: 'M-1005', updatedAt: '2026-12-21 10:22', lockedBy: null, agentBlocks: 0 },
    { id: 'DOC-3003', projectId: 'P-2001', title: '栏目结构对照表.xlsx', docType: 'xlsx', updatedBy: 'M-1007', updatedAt: '2026-12-18 15:03', lockedBy: null, agentBlocks: 0 },
    { id: 'DOC-3004', projectId: 'P-2001', title: '改版排期说明', docType: 'rich', updatedBy: 'M-1004', updatedAt: '2026-12-20 09:12', lockedBy: null, agentBlocks: 0 },
    { id: 'DOC-3005', projectId: 'P-2002', title: '看板指标口径', docType: 'rich', updatedBy: 'M-1005', updatedAt: '2026-12-22 11:30', lockedBy: null, agentBlocks: 0 },
    { id: 'DOC-3006', projectId: 'P-2002', title: '数据源接入清单', docType: 'rich', updatedBy: 'M-1004', updatedAt: '2026-12-22 14:05', lockedBy: null, agentBlocks: 0 },
    { id: 'DOC-3007', projectId: 'P-2002', title: '12月销售数据.xlsx', docType: 'xlsx', updatedBy: 'M-1008', updatedAt: '2026-12-19 16:47', lockedBy: null, agentBlocks: 0 },
    { id: 'DOC-3008', projectId: 'P-2002', title: '看板原型说明.docx', docType: 'docx', updatedBy: 'M-1004', updatedAt: '2026-12-17 13:20', lockedBy: null, agentBlocks: 0 },
    { id: 'DOC-3009', projectId: 'P-2002', title: '交付组反馈汇总', docType: 'rich', updatedBy: 'M-1002', updatedAt: '2026-12-21 18:05', lockedBy: null, agentBlocks: 0 },
    { id: 'DOC-3010', projectId: 'P-2003', title: '传播节奏总表', docType: 'rich', updatedBy: 'M-1006', updatedAt: '2026-12-23 09:50', lockedBy: null, agentBlocks: 0 },
    { id: 'DOC-3011', projectId: 'P-2003', title: '媒体名单.xlsx', docType: 'xlsx', updatedBy: 'M-1009', updatedAt: '2026-12-16 10:00', lockedBy: null, agentBlocks: 0 },
    { id: 'DOC-3012', projectId: 'P-2003', title: '发布稿初稿', docType: 'rich', updatedBy: 'M-1009', updatedAt: '2026-12-23 08:35', lockedBy: null, agentBlocks: 0 },
    { id: 'DOC-3013', projectId: 'P-2003', title: '物料清单.docx', docType: 'docx', updatedBy: 'M-1011', updatedAt: '2026-12-14 11:11', lockedBy: null, agentBlocks: 0 },
    { id: 'DOC-3014', projectId: 'P-2004', title: '知识库目录结构', docType: 'rich', updatedBy: 'M-1010', updatedAt: '2026-12-22 20:15', lockedBy: null, agentBlocks: 0 },
    { id: 'DOC-3015', projectId: 'P-2004', title: '文档迁移对照表.xlsx', docType: 'xlsx', updatedBy: 'M-1007', updatedAt: '2026-12-20 14:44', lockedBy: null, agentBlocks: 0 },
    { id: 'DOC-3016', projectId: 'P-2004', title: '检索质量评估方法', docType: 'rich', updatedBy: 'M-1010', updatedAt: '2026-12-21 16:28', lockedBy: null, agentBlocks: 0 },
    { id: 'DOC-3017', projectId: 'P-2004', title: '历史评审记录归档.docx', docType: 'docx', updatedBy: 'M-1011', updatedAt: '2026-12-12 09:09', lockedBy: null, agentBlocks: 0 },
    { id: 'DOC-3018', projectId: 'P-2004', title: '待整理文档池', docType: 'rich', updatedBy: 'M-1010', updatedAt: '2026-12-22 19:02', lockedBy: null, agentBlocks: 0 }
  ];

  /* ---------- 供应商与模型（Bifrost 内置 provider 与真实模型名） ---------- */
  var vendors = [
    { id: 'deepseek', name: 'DeepSeek' },
    { id: 'openai', name: 'OpenAI' },
    { id: 'anthropic', name: 'Anthropic' },
    { id: 'gemini', name: 'Google Gemini' }
  ];
  var models = [
    { id: 'deepseek-chat', name: 'deepseek-chat', vendorId: 'deepseek', contextLen: 12.8, priceIn: 2, priceOut: 8, enabled: true, visible: { type: 'all', departments: [], members: [] } },
    { id: 'deepseek-reasoner', name: 'deepseek-reasoner', vendorId: 'deepseek', contextLen: 12.8, priceIn: 4, priceOut: 16, enabled: true, visible: { type: 'all', departments: [], members: [] } },
    { id: 'gpt-4o', name: 'gpt-4o', vendorId: 'openai', contextLen: 12.8, priceIn: 18, priceOut: 72, enabled: true, visible: { type: 'all', departments: [], members: [] } },
    { id: 'gpt-4o-mini', name: 'gpt-4o-mini', vendorId: 'openai', contextLen: 12.8, priceIn: 1.1, priceOut: 4.4, enabled: true, visible: { type: 'whitelist', departments: ['D-1001'], members: ['M-1004'] } },
    { id: 'claude-sonnet-4-5', name: 'claude-sonnet-4-5', vendorId: 'anthropic', contextLen: 20, priceIn: 21, priceOut: 105, enabled: true, visible: { type: 'all', departments: [], members: [] } },
    { id: 'claude-haiku-4-5', name: 'claude-haiku-4-5', vendorId: 'anthropic', contextLen: 20, priceIn: 5.7, priceOut: 28.5, enabled: true, visible: { type: 'all', departments: [], members: [] } },
    { id: 'gemini-2.5-pro', name: 'gemini-2.5-pro', vendorId: 'gemini', contextLen: 100, priceIn: 8.75, priceOut: 70, enabled: true, visible: { type: 'all', departments: [], members: [] } },
    { id: 'gemini-2.5-flash', name: 'gemini-2.5-flash', vendorId: 'gemini', contextLen: 100, priceIn: 2.1, priceOut: 17.5, enabled: true, visible: { type: 'all', departments: [], members: [] } }
  ];

  /* ---------- 各企业自行配置的供应商密钥（真 Key 只存网关，本地只存 key_id 归属与掩码展示） ---------- */
  var providerKeys = [
    { id: 'PK-9001', enterpriseId: 'E-1001', gatewayKeyId: 'bifrost-key-9f2a71c0', provider: 'deepseek', name: 'DeepSeek 主账号', maskedValue: 'sk-...3f9a', baseUrl: '', models: ['*'], enabled: true, status: '正常', updatedAt: '2026-12-20 14:30:00', version: 1 },
    { id: 'PK-9002', enterpriseId: 'E-1001', gatewayKeyId: 'bifrost-key-3b8e42d1', provider: 'openai', name: 'OpenAI 研发专用', maskedValue: 'sk-...c21d', baseUrl: '', models: ['gpt-4o', 'gpt-4o-mini'], enabled: true, status: '正常', updatedAt: '2026-12-22 09:15:00', version: 1 },
    { id: 'PK-9003', enterpriseId: 'E-1001', gatewayKeyId: 'bifrost-key-7d1c05e4', provider: 'anthropic', name: 'Claude 备用渠道', maskedValue: 'sk-...8e6b', baseUrl: '', models: ['*'], enabled: false, status: '正常', updatedAt: '2026-12-18 17:40:00', version: 1 },
    { id: 'PK-9004', enterpriseId: 'E-1002', gatewayKeyId: 'bifrost-key-5a6f18b9', provider: 'deepseek', name: '云帆 DeepSeek 专用', maskedValue: 'sk-...77b2', baseUrl: '', models: ['deepseek-chat'], enabled: true, status: '正常', updatedAt: '2026-12-21 11:05:00', version: 1 }
  ];

  /* ---------- 技能 / 专家 ---------- */
  var skills = [
    { id: 'SK-8001', name: '周报生成', description: '按项目文档汇总生成周报初稿', delivery: { mode: 'all', departments: [], members: [] }, updatedAt: '2026-12-01' },
    { id: 'SK-8002', name: '会议纪要整理', description: '把录音转写整理成结论和待办', delivery: { mode: 'all', departments: [], members: [] }, updatedAt: '2026-11-20' },
    { id: 'SK-8003', name: '表格校对', description: '检查表格里的口径和合计', delivery: { mode: 'whitelist', departments: ['D-1002'], members: [] }, updatedAt: '2026-12-10' },
    { id: 'SK-8004', name: '代码评审助手', description: '对补丁做第一轮评审意见', delivery: { mode: 'whitelist', departments: ['D-1001'], members: ['M-1004'] }, updatedAt: '2026-12-12' },
    { id: 'SK-8005', name: '文案润色', description: '按品牌语气统一改稿', delivery: { mode: 'blacklist', departments: [], members: ['M-1012'] }, updatedAt: '2026-11-28' },
    { id: 'SK-8006', name: '数据导出', description: '把看板数据导出成文件', delivery: { mode: 'none', departments: [], members: [] }, updatedAt: '2026-12-15' }
  ];
  var experts = [
    { id: 'EX-9001', name: '评审专家', description: '按评审清单过需求文档', delivery: { mode: 'all', departments: [], members: [] }, updatedAt: '2026-11-15' },
    { id: 'EX-9002', name: '售后客服专家', description: '按制度流程库回答售后问题', delivery: { mode: 'whitelist', departments: ['D-1003'], members: ['M-1005'] }, updatedAt: '2026-12-02' },
    { id: 'EX-9003', name: '数据分析专家', description: '解读看板数据并写结论', delivery: { mode: 'blacklist', departments: [], members: ['M-1011', 'M-1012'] }, updatedAt: '2026-12-08' }
  ];

  /* ---------- 功能开关（8 个，四种策略各两个） ---------- */
  var featureToggles = [
    { id: 'F-1101', name: '网页搜索', description: '任务里联网搜索资料', policy: '允许所有成员', roster: null, updatedAt: '2026-12-01' },
    { id: 'F-1102', name: '文件上传', description: '客户端上传本地文件到任务', policy: '允许所有成员', roster: null, updatedAt: '2026-12-01' },
    { id: 'F-1103', name: '代码解释器', description: '运行 Python 做数据计算', policy: '仅名单内可用', roster: { departments: ['D-1001'], members: ['M-1004'] }, updatedAt: '2026-12-10' },
    { id: 'F-1104', name: '图片生成', description: '调用多模态模型生成图片', policy: '仅名单内可用', roster: { departments: ['D-1003'], members: ['M-1005'] }, updatedAt: '2026-12-10' },
    { id: 'F-1105', name: '外部链接打开', description: '在会话里打开外部网页', policy: '名单外可用', roster: { departments: [], members: ['M-1012', 'M-1006'] }, updatedAt: '2026-12-12' },
    { id: 'F-1106', name: '语音输入', description: '客户端语音转写输入', policy: '名单外可用', roster: { departments: ['D-1001'], members: [] }, updatedAt: '2026-12-12' },
    { id: 'F-1107', name: '导出文档', description: '把在线文档导出为 Office 文件', policy: '禁止所有成员', roster: null, updatedAt: '2026-12-15' },
    { id: 'F-1108', name: '安装技能', description: '成员自行安装技能包', policy: '禁止所有成员', roster: null, updatedAt: '2026-12-15' }
  ];

  /* ---------- 企业策略（A-12） ---------- */
  var policies = {
    fixedConfirm: [
      { name: '删除文件', detail: '删除员工授权目录内的文件' },
      { name: '修改系统配置', detail: '改写系统环境变量、 hosts 等配置' },
      { name: '对外发送', detail: '向企业外部的邮箱、链接发送内容' },
      { name: '涉及资金的调用', detail: '支付、退款、报销类接口' }
    ],
    fixedDeny: [
      { name: '读取凭据目录', detail: '读取系统钥匙串、.ssh 等凭据位置' },
      { name: '关闭审计', detail: '停用或绕过事件日志' },
      { name: '修改企业策略', detail: '客户端不能改动网站下发的策略' }
    ],
    items: [
      { id: 'PL-01', name: '安装软件', description: '通过包管理器或安装器安装软件', level: '需确认' },
      { id: 'PL-02', name: '读取剪贴板', description: '读取系统剪贴板内容', level: '需确认' },
      { id: 'PL-03', name: '访问外部网址', description: '打开企业域名之外的网页', level: '允许' },
      { id: 'PL-04', name: '批量读取文件', description: '一次读取超过 100 个文件', level: '需确认' },
      { id: 'PL-05', name: '写入系统目录', description: '向授权目录之外的系统路径写入', level: '禁止' }
    ],
    rules: '本机任务遇到需确认的操作：挂起任务，在客户端弹出确认，超时按拒绝处理；确认后任务在本机继续执行。'
  };

  /* ---------- 企业额度 / 部门额度 / 成员额度与限流 ---------- */
  // 企业额度（租户级 Customer 层）：上限由平台运营在平台后台设置，企业管理员在控制台分配
  var enterpriseQuotas = [
    { id: 'EQ-1001', enterpriseId: 'E-1001', period: '2026-12', tokenQuota: 200000000, usedTokens: 0 }
  ];
  var quotas = [
    { id: 'Q-1001', deptId: 'D-1001', period: '2026-12', tokenQuota: 60000000, usedTokens: 0 },
    { id: 'Q-1002', deptId: 'D-1002', period: '2026-12', tokenQuota: 40000000, usedTokens: 0 },
    { id: 'Q-1003', deptId: 'D-1003', period: '2026-12', tokenQuota: 25000000, usedTokens: 0 }
  ];
  var rateLimits = members.filter(function (m) { return m.enterpriseId === 'E-1001'; }).map(function (m, i) {
    var rpm = m.role === 'member' ? [10, 10, 15, 10, 8, 12, 10, 8][i % 8] : 20;
    var monthlyTokens = m.role === 'owner' ? 20000000 : m.role === 'deputy' ? 15000000 : 10000000;
    return { id: 'RL-' + m.id.replace('M-', ''), memberId: m.id, rpm: rpm, monthlyTokens: monthlyTokens };
  });

  /* ---------- 用量：最近 30 天（成员 × 模型 × 天），汇总出部门和模型两维 ---------- */
  var dates = [];
  for (var i = -29; i <= 0; i++) dates.push(addDays(FIXED_TODAY, i));

  var e1001 = members.filter(function (m) { return m.enterpriseId === 'E-1001'; });
  var rnd = mulberry32(20261223);
  // 每名成员的活跃度基数（停用中和 Key 已停用的不产生用量）
  var baseRate = {
    'M-1001': 26, 'M-1002': 22, 'M-1003': 24, 'M-1004': 31, 'M-1005': 28, 'M-1006': 25,
    'M-1007': 18, 'M-1008': 21, 'M-1009': 16, 'M-1010': 23, 'M-1011': 12, 'M-1012': 0
  };
  var modelWeight = { 'deepseek-chat': 0.34, 'deepseek-reasoner': 0.20, 'gpt-4o': 0.14, 'gpt-4o-mini': 0.10, 'claude-sonnet-4-5': 0.06, 'claude-haiku-4-5': 0.04, 'gemini-2.5-pro': 0.08, 'gemini-2.5-flash': 0.04 };
  var detail = {};   // detail[memberId][modelId] = [{date, calls, tokens}]
  e1001.forEach(function (m) {
    detail[m.id] = {};
    var dead = m.status !== '正常' || m.vkey.status !== '已开通';
    Object.keys(modelWeight).forEach(function (mid) {
      var series = [];
      dates.forEach(function (d, di) {
        var weekday = new Date(d + 'T00:00:00').getDay();
        var work = (weekday === 0 || weekday === 6) ? 0.35 : 1;
        var grow = 0.6 + (di / 29) * 0.7;   // 近 30 天整体缓慢上涨
        var noise = 0.7 + rnd() * 0.6;
        var calls = dead ? 0 : Math.round(baseRate[m.id] * modelWeight[mid] * work * grow * noise);
        var tokens = calls === 0 ? 0 : Math.round(calls * (1800 + rnd() * 2600));
        series.push({ date: d, calls: calls, tokens: tokens });
      });
      detail[m.id][mid] = series;
    });
  });

  function sumSeries(perDay) {
    return dates.map(function (d, di) {
      var calls = 0, tokens = 0;
      perDay.forEach(function (s) { calls += s[di].calls; tokens += s[di].tokens; });
      return { date: d, calls: calls, tokens: tokens };
    });
  }
  var byMember = {}, byDepartment = {}, byModel = {};
  e1001.forEach(function (m) {
    var perDay = Object.keys(modelWeight).map(function (mid) { return detail[m.id][mid]; });
    byMember[m.id] = sumSeries(perDay);
  });
  departments.forEach(function (dep) {
    var inDept = e1001.filter(function (m) { return m.deptId === dep.id; }).map(function (m) { return byMember[m.id]; });
    byDepartment[dep.id] = sumSeries(inDept);
  });
  Object.keys(modelWeight).forEach(function (mid) {
    var perDay = e1001.map(function (m) { return detail[m.id][mid]; });
    byModel[mid] = sumSeries(perDay);
  });

  var last = dates[dates.length - 1], prev = dates[dates.length - 2];
  var totalCalls = function (series, d) { return series.reduce(function (a, s) { return a + (s.date === d ? s.calls : 0); }, 0); };
  var totalTokens = function (series, d) { return series.reduce(function (a, s) { return a + (s.date === d ? s.tokens : 0); }, 0); };
  var usage = {
    dates: dates,
    byMember: byMember,
    byDepartment: byDepartment,
    byModel: byModel,
    detail: detail,
    today: { calls: 0, tokens: 0 },
    yesterday: { calls: 0, tokens: 0 }
  };
  // 今日 / 昨日合计（跨全部成员）
  usage.today.calls = e1001.reduce(function (a, m) { return a + totalCalls(byMember[m.id], last); }, 0);
  usage.today.tokens = e1001.reduce(function (a, m) { return a + totalTokens(byMember[m.id], last); }, 0);
  usage.yesterday.calls = e1001.reduce(function (a, m) { return a + totalCalls(byMember[m.id], prev); }, 0);
  usage.yesterday.tokens = e1001.reduce(function (a, m) { return a + totalTokens(byMember[m.id], prev); }, 0);
  // 部门额度里的已用 = 该部门 30 天令牌之和
  quotas.forEach(function (q) {
    q.usedTokens = byDepartment[q.deptId].reduce(function (a, s) { return a + s.tokens; }, 0);
  });
  // 企业额度里的已用 = 企业成员 30 天令牌之和（与成员维度合计一致）
  var totalTokens30 = e1001.reduce(function (a, m) {
    return a + byMember[m.id].reduce(function (x, s) { return x + s.tokens; }, 0);
  }, 0);
  enterpriseQuotas.forEach(function (eq) {
    var entMemberIds = members.filter(function (m) { return m.enterpriseId === eq.enterpriseId; }).map(function (m) { return m.id; });
    eq.usedTokens = entMemberIds.reduce(function (a, id) {
      return a + (byMember[id] ? byMember[id].reduce(function (x, s) { return x + s.tokens; }, 0) : 0);
    }, 0);
  });

  /* ---------- 模型网关运行态（Bifrost 开源版）与对账 ---------- */
  var gateway = {
    name: 'Bifrost 开源版',
    status: '运行中',
    lastHeartbeat: FIXED_TODAY + ' 10:04',
    lastReconcileAt: FIXED_TODAY + ' 10:00',
    reconcileInterval: '每 10 分钟',
    providers: vendors.map(function (v) {
      return {
        vendorId: v.id,
        keyStatus: '正常',
        modelCount: models.filter(function (m) { return m.vendorId === v.id; }).length,
        syncedAt: FIXED_TODAY + ' 02:00'
      };
    }),
    // 网关按虚拟 Key 回传的用量汇总：与网站成员维度合计逐日核对
    reconciliation: {
      lastAt: FIXED_TODAY + ' 10:00',
      gatewayTokens: totalTokens30,
      localTokens: totalTokens30,
      diff: 0,
      status: '已对平'
    },
    runs: [
      { time: FIXED_TODAY + ' 10:00', gatewayTokens: totalTokens30, localTokens: totalTokens30, diff: 0, status: '已对平' },
      { time: FIXED_TODAY + ' 09:50', gatewayTokens: totalTokens30, localTokens: totalTokens30, diff: 0, status: '已对平' },
      { time: FIXED_TODAY + ' 09:40', gatewayTokens: totalTokens30, localTokens: totalTokens30, diff: 0, status: '已对平' }
    ],
    // 待补偿：IAM 状态没走完（停用中）但网关虚拟 Key 还没删掉的记录，由对账任务重试
    pendingCompensations: members.filter(function (m) {
      return m.enterpriseId === 'E-1001' && m.status === '停用中' && m.vkey.status !== '已停用';
    }).map(function (m) {
      return { memberId: m.id, vkeyName: m.vkey.name, reason: '成员停用中，虚拟 Key 待删除' };
    })
  };

  /* ---------- 日志（50 条，四类都有） ---------- */
  var LOG_ACTORS = ['M-1001', 'M-1002', 'M-1004', 'M-1005', 'M-1006', 'M-1008', 'M-1010'];
  var rndLog = mulberry32(1223);
  var logs = [];
  var logSeq = 1401;
  function pick(arr) { return arr[Math.floor(rndLog() * arr.length)]; }
  function logTime(day, hourBase) {
    var h = hourBase + Math.floor(rndLog() * 8);
    return '2026-12-' + day + ' ' + pad(h) + ':' + pad(Math.floor(rndLog() * 60)) + ':' + pad(Math.floor(rndLog() * 60));
  }
  var configActions = [
    ['更新功能开关「代码解释器」为仅名单内可用', '功能开关 F-1103'],
    ['调整研发部月度额度为 6000 万令牌', '部门额度 Q-1001'],
    ['任命顾晓岚为副管理员', '成员 M-1002'],
    ['轮换林知远的虚拟 Key', '虚拟 Key bf-E1001-M1004'],
    ['更新模型「claude-sonnet-4-5」可见范围为名单内', '模型 claude-sonnet-4-5'],
    ['停用成员吴倩文', '成员 M-1012'],
    ['新建项目「知识库梳理」', '项目 P-2004'],
    ['更新企业策略「写入系统目录」为禁止', '企业策略 PL-05'],
    ['调整郑雨桐限流为每分钟 10 次', '限流 RL-1008'],
    ['新增供应商密钥「DeepSeek 主账号」（deepseek）', '模型密钥 PK-9001']
  ];
  var toolActions = [
    ['doc.read 读取文档', 'DOC-3005'],
    ['doc.append 追加章节', 'DOC-3004'],
    ['fs.list 列出目录', '~/docs'],
    ['file.read 读取 Office 文件', 'DOC-3011'],
    ['doc.append 追加章节', 'DOC-3012'],
    ['fs.list 列出目录', '/tmp/build'],
    ['doc.read 读取文档', 'DOC-3010'],
    ['doc.read 读取文档', 'DOC-3006']
  ];
  // 登录 12 条
  for (i = 0; i < 12; i++) {
    var la = LOG_ACTORS[i % LOG_ACTORS.length];
    logs.push({ id: 'L-' + (logSeq++), time: logTime(['20', '21', '22', '23'][i % 4], 8), type: 'login', actorId: la, action: rndLog() > 0.92 ? '登录失败（密码错误）' : '账号密码登录', target: '企业控制台', detail: rndLog() > 0.92 ? '连续 2 次密码错误后成功' : 'Web 端登录', ip: '10.12.' + Math.floor(rndLog() * 40) + '.' + Math.floor(rndLog() * 250), result: rndLog() > 0.92 ? '失败' : '成功' });
  }
  // 配置变更 10 条
  configActions.forEach(function (ca, idx) {
    logs.push({ id: 'L-' + (logSeq++), time: logTime('2' + (idx % 4), 9), type: 'config', actorId: idx % 3 === 0 ? 'M-1001' : 'M-1002', action: ca[0], target: ca[1], detail: '企业控制台操作', ip: '10.12.0.' + (9 + idx), result: '成功' });
  });
  // 模型调用 18 条
  var modelNames = ['deepseek-chat', 'deepseek-reasoner', 'gpt-4o', 'gpt-4o-mini', 'claude-sonnet-4-5'];
  for (i = 0; i < 18; i++) {
    var mActor = pick(LOG_ACTORS);
    var mOk = rndLog() > 0.1;
    logs.push({ id: 'L-' + (logSeq++), time: logTime(['22', '23'][i % 2], 9), type: 'model', actorId: mActor, action: '调用模型 ' + pick(modelNames), target: pick(['T-4001', 'T-4002', 'T-4006', 'T-4010', '客户端会话']), detail: mOk ? ('输入 ' + (2 + Math.floor(rndLog() * 28)) + 'k / 输出 ' + (1 + Math.floor(rndLog() * 5)) + 'k 令牌') : '额度超限被网关拒绝', ip: '10.12.1.' + Math.floor(rndLog() * 200), result: mOk ? '成功' : '失败' });
  }
  // 工具调用 8 条
  toolActions.forEach(function (ta, idx) {
    var ok = rndLog() > 0.15;
    logs.push({ id: 'L-' + (logSeq++), time: logTime('2' + (idx % 3), 10), type: 'tool', actorId: pick(['M-1004', 'M-1005', 'M-1006', 'M-1010']), action: ta[0], target: ta[1], detail: ok ? '由任务调用' : '参数错误被拒绝', ip: '10.12.2.' + (30 + idx), result: ok ? '成功' : '失败' });
  });
  logs.sort(function (a, b) { return a.time < b.time ? 1 : -1; });
  logs.forEach(function (l, idx) { l.id = 'L-' + (1401 + idx); });

  /* ---------- 登录方式与组织架构同步（A-07） ---------- */
  var loginMethods = [
    { id: 'password', name: '账号密码', enabled: true, sync: null, description: 'IAM 自带，忘记密码走邮箱重置' },
    { id: 'wecom', name: '企业微信', enabled: true, sync: { enabled: true, range: '全部部门', cron: '每天 02:00', lastSyncAt: '2026-12-23 02:00' }, description: '扫码登录，可同步组织架构' },
    { id: 'feishu', name: '飞书', enabled: false, sync: { enabled: false, range: '研发部、市场部', cron: '手动', lastSyncAt: '2026-12-15 14:30' }, description: '扫码登录，可同步组织架构' }
  ];
  var syncLogs = [
    { id: 'SYNC-1901', source: 'wecom', time: '2026-12-23 02:00', result: '成功', added: 0, updated: 3, disabled: 0, message: '定时同步' },
    { id: 'SYNC-1902', source: 'wecom', time: '2026-12-22 02:00', result: '成功', added: 1, updated: 2, disabled: 1, message: '吴倩文在企业微信侧被停用，本地同步为停用中' },
    { id: 'SYNC-1903', source: 'feishu', time: '2026-12-15 14:30', result: '部分失败', added: 2, updated: 0, disabled: 0, message: '2 个部门匹配失败：飞书部门名与本地不一致' },
    { id: 'SYNC-1904', source: 'wecom', time: '2026-12-15 02:00', result: '成功', added: 0, updated: 5, disabled: 0, message: '定时同步' },
    { id: 'SYNC-1905', source: 'wecom', time: '2026-12-08 02:00', result: '成功', added: 3, updated: 1, disabled: 0, message: '定时同步' },
    { id: 'SYNC-1906', source: 'manual', time: '2026-12-01 10:12', result: '成功', added: 2, updated: 0, disabled: 0, message: '管理员手动批量导入' }
  ];

  /* ---------- 四种身份的演示人物 ---------- */
  var demoUsers = {
    platform: { role: 'platform', userId: 'U-0001', name: '王恪', enterpriseId: null, deptName: '平台运营', title: '平台运营' },
    owner: { role: 'owner', userId: 'M-1001', name: '沈一舟', enterpriseId: 'E-1001', deptName: '研发部', title: '主管理员' },
    deputy: { role: 'deputy', userId: 'M-1002', name: '顾晓岚', enterpriseId: 'E-1001', deptName: '产品部', title: '副管理员' },
    member: { role: 'member', userId: 'M-1004', name: '林知远', enterpriseId: 'E-1001', deptName: '研发部', title: '普通成员' }
  };

  window.MOCK = {
    FIXED_TODAY: FIXED_TODAY,
    enterprises: enterprises,
    departments: departments,
    members: members,
    projects: projects,
    documents: documents,
    vendors: vendors,
    models: models,
    providerKeys: providerKeys,
    enterpriseQuotas: enterpriseQuotas,
    quotas: quotas,
    rateLimits: rateLimits,
    gateway: gateway,
    skills: skills,
    experts: experts,
    featureToggles: featureToggles,
    policies: policies,
    usage: usage,
    logs: logs,
    loginMethods: loginMethods,
    syncLogs: syncLogs,
    demoUsers: demoUsers
  };

  /* ---------- 常用查询辅助（只读，不改数据） ---------- */
  var MOCK_HELP = {
    ent: function (id) { return enterprises.filter(function (e) { return e.id === id; })[0] || null; },
    dept: function (id) { return departments.filter(function (d) { return d.id === id; })[0] || null; },
    deptName: function (id) { var d = MOCK_HELP.dept(id); return d ? d.name : '—'; },
    member: function (id) { return members.filter(function (m) { return m.id === id; })[0] || null; },
    memberName: function (id) {
      if (id === 'agent') return 'Agent';
      if (id === 'U-0000' || id === 'U-0001') return '平台';
      var m = MOCK_HELP.member(id);
      return m ? m.name : id || '—';
    },
    entMembers: function (entId) { return members.filter(function (m) { return m.enterpriseId === entId; }); },
    // 功能开关对某成员是否开放（策略：允许所有成员 / 仅名单内可用 / 名单外可用 / 禁止所有成员）
    toggleAllows: function (id, memberId) {
      var t = featureToggles.filter(function (x) { return x.id === id; })[0];
      if (!t) return true;
      if (t.policy === '允许所有成员') return true;
      if (t.policy === '禁止所有成员') return false;
      var m = MOCK_HELP.member(memberId);
      var inRoster = !!(m && t.roster && (
        (t.roster.members || []).indexOf(m.id) >= 0 ||
        (t.roster.departments || []).indexOf(m.deptId) >= 0
      ));
      return t.policy === '仅名单内可用' ? inRoster : !inRoster;
    },
    entDepts: function (entId) {
      // 部门数据目前只有示例企业 E-1001 一套；其余企业暂无部门树
      return entId === 'E-1001' ? departments : [];
    },
    project: function (id) { return projects.filter(function (p) { return p.id === id; })[0] || null; },
    projectDocs: function (pid) { return documents.filter(function (d) { return d.projectId === pid; }); },
    model: function (id) { return models.filter(function (m) { return m.id === id; })[0] || null; },
    vendorName: function (id) { var v = vendors.filter(function (x) { return x.id === id; })[0]; return v ? v.name : '—'; },
    doc: function (id) { return documents.filter(function (d) { return d.id === id; })[0] || null; },
    // 参加项目的成员编号（负责人 + 成员 + 只读）
    projectMemberIds: function (p) {
      var ids = [p.leadId].concat(p.memberIds, p.readonlyIds);
      return ids.filter(function (v, i, a) { return a.indexOf(v) === i; });
    }
  };
  window.MOCK.help = MOCK_HELP;
})();
