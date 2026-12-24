-- Tako-j 第一版：IAM 最小 + 在线文档 + 成员与组织
-- 所有演示账号的密码都是 tako1234（BCrypt，cost 10）。
-- 注意：脚本开头会重建全部表；只用于全新数据库，不要对已有数据的开发库整脚本执行。

DROP TABLE IF EXISTS client_refresh_token, client_access_token, client_auth_code, client_device,
  tenant_provider_key, sync_log, login_method, virtual_key, department, file_object, doc_content,
  doc_lock, document, project_member, project, member, tenant CASCADE;

CREATE TABLE tenant (
  id                  varchar(32) PRIMARY KEY,
  name                varchar(100) NOT NULL,
  status              varchar(20)  NOT NULL DEFAULT '正常',
  mark                varchar(8),
  version             integer      NOT NULL DEFAULT 1,
  gateway_customer_id varchar(64),
  created_at          timestamptz  NOT NULL DEFAULT now()
);

CREATE TABLE member (
  id            varchar(32)  PRIMARY KEY,
  tenant_id     varchar(32)  NOT NULL REFERENCES tenant (id),
  name          varchar(100) NOT NULL,
  account       varchar(64)  NOT NULL UNIQUE,
  email         varchar(160),
  phone         varchar(32)  NOT NULL DEFAULT '',
  dept_id       varchar(32),
  password_hash varchar(100) NOT NULL,
  role          varchar(20)  NOT NULL DEFAULT 'member',  -- owner / deputy / member
  status        varchar(20)  NOT NULL DEFAULT '正常',    -- 正常 / 停用中 / 已停用
  source        varchar(20)  NOT NULL DEFAULT 'manual',  -- manual / wecom / feishu / import
  version       integer      NOT NULL DEFAULT 1,
  last_login_at timestamptz,
  appointed_at  timestamptz,
  created_at    timestamptz  NOT NULL DEFAULT now()
);

CREATE INDEX idx_member_tenant ON member (tenant_id);

CREATE TABLE department (
  id              varchar(32)  PRIMARY KEY,
  tenant_id       varchar(32)  NOT NULL REFERENCES tenant (id),
  name            varchar(100) NOT NULL,
  lead_member_id  varchar(32)  REFERENCES member (id),
  version         integer      NOT NULL DEFAULT 1,
  gateway_team_id varchar(64),
  created_at      timestamptz  NOT NULL DEFAULT now(),
  UNIQUE (tenant_id, name)
);

-- 成员虚拟 Key 的 IAM 侧投影（明文不落库、不落日志，只存网关 id 与状态）。
CREATE TABLE virtual_key (
  member_id  varchar(32)  PRIMARY KEY REFERENCES member (id) ON DELETE CASCADE,
  tenant_id  varchar(32)  NOT NULL REFERENCES tenant (id),
  name       varchar(120) NOT NULL,
  status     varchar(20)  NOT NULL DEFAULT '已开通',  -- 已开通 / 停用中 / 已停用
  gateway_id varchar(64),
  created_at timestamptz  NOT NULL DEFAULT now(),
  expires_at timestamptz  NOT NULL,
  rotated_at timestamptz
);

CREATE UNIQUE INDEX idx_virtual_key_name ON virtual_key (name);

-- 登录方式与组织架构同步配置：password / wecom / feishu 三种，sync_* 只对 wecom / feishu 有值。
CREATE TABLE login_method (
  tenant_id     varchar(32) NOT NULL REFERENCES tenant (id),
  method_id     varchar(20) NOT NULL,
  enabled       boolean     NOT NULL DEFAULT false,
  sync_enabled  boolean     NOT NULL DEFAULT false,
  sync_range    varchar(60),
  sync_cron     varchar(30),
  last_sync_at  timestamptz,
  version       integer     NOT NULL DEFAULT 1,
  PRIMARY KEY (tenant_id, method_id)
);

CREATE TABLE sync_log (
  id         varchar(32)  PRIMARY KEY,
  tenant_id  varchar(32)  NOT NULL REFERENCES tenant (id),
  source     varchar(20)  NOT NULL,   -- wecom / feishu / manual
  synced_at  timestamptz  NOT NULL DEFAULT now(),
  result     varchar(20)  NOT NULL,   -- 成功 / 部分失败
  added      integer      NOT NULL DEFAULT 0,
  updated    integer      NOT NULL DEFAULT 0,
  disabled   integer      NOT NULL DEFAULT 0,
  message    varchar(500) NOT NULL DEFAULT ''
);

CREATE INDEX idx_sync_log_tenant_time ON sync_log (tenant_id, synced_at DESC);

CREATE TABLE project (
  id          varchar(32)  PRIMARY KEY,
  tenant_id   varchar(32)  NOT NULL REFERENCES tenant (id),
  dept_id     varchar(32),
  name        varchar(100) NOT NULL,
  description varchar(300),
  status      varchar(20)  NOT NULL DEFAULT '进行中',
  created_at  timestamptz  NOT NULL DEFAULT now()
);

CREATE TABLE project_member (
  project_id   varchar(32) NOT NULL REFERENCES project (id) ON DELETE CASCADE,
  member_id    varchar(32) NOT NULL REFERENCES member (id),
  project_role varchar(20) NOT NULL,  -- 负责人 / 成员 / 只读
  PRIMARY KEY (project_id, member_id)
);

CREATE TABLE document (
  id         varchar(32)  PRIMARY KEY,
  tenant_id  varchar(32)  NOT NULL REFERENCES tenant (id),
  project_id varchar(32)  NOT NULL REFERENCES project (id),
  title      varchar(200) NOT NULL,
  doc_type   varchar(20)  NOT NULL DEFAULT 'rich',
  updated_by varchar(32)  REFERENCES member (id),
  updated_at timestamptz  NOT NULL DEFAULT now()
);

-- 写锁：同一份文档同时只有一个持有者。holder_type 的 agent 是第二版预留枚举（D34），
-- 第一版只会写入 member。
CREATE TABLE doc_lock (
  document_id varchar(32) PRIMARY KEY REFERENCES document (id) ON DELETE CASCADE,
  holder_type varchar(20)  NOT NULL,   -- member（agent 为第二版预留）
  holder_id   varchar(64)  NOT NULL,
  holder_name varchar(100) NOT NULL,
  task_id     varchar(64),
  locked_at   timestamptz  NOT NULL DEFAULT now()
);

-- 在线文档正文：Hocuspocus/Yjs 的文档状态（二进制）。
CREATE TABLE doc_content (
  document_id varchar(32) PRIMARY KEY REFERENCES document (id) ON DELETE CASCADE,
  ydoc        bytea       NOT NULL,
  updated_at  timestamptz NOT NULL DEFAULT now()
);

-- 文档图片：内嵌在网站里的文件存储（不另起文件服务进程），图片二进制直接存库。
-- id 是带前缀的随机串（F- + 32 位十六进制），读图接口不校验登录、靠不可枚举的 ID 访问。
CREATE TABLE file_object (
  id          varchar(40)  PRIMARY KEY,
  tenant_id   varchar(32)  NOT NULL REFERENCES tenant (id),
  document_id varchar(32)  NOT NULL REFERENCES document (id) ON DELETE CASCADE,
  name        varchar(200) NOT NULL,
  mime        varchar(64)  NOT NULL,
  size_bytes  integer      NOT NULL,
  content     bytea        NOT NULL,
  created_by  varchar(32)  NOT NULL REFERENCES member (id),
  created_at  timestamptz  NOT NULL DEFAULT now()
);

CREATE INDEX idx_file_object_document ON file_object (document_id);

-- 本企业供应商密钥归属：只存网关 key id，不存明文。掩码每次从网关读。
CREATE TABLE tenant_provider_key (
  id              varchar(32)  PRIMARY KEY,
  tenant_id       varchar(32)  NOT NULL REFERENCES tenant (id),
  provider        varchar(40)  NOT NULL,
  gateway_key_id  varchar(64)  NOT NULL,
  name            varchar(64)  NOT NULL,
  enabled         boolean      NOT NULL DEFAULT true,
  status          varchar(20)  NOT NULL DEFAULT '正常',  -- 正常 / 删除中
  version         integer      NOT NULL DEFAULT 1,
  created_by      varchar(32)  NOT NULL REFERENCES member (id),
  created_at      timestamptz  NOT NULL DEFAULT now(),
  updated_at      timestamptz  NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX idx_tenant_provider_key_gateway
  ON tenant_provider_key (provider, gateway_key_id);
CREATE INDEX idx_tenant_provider_key_tenant
  ON tenant_provider_key (tenant_id, updated_at DESC);

-- 客户端设备登记。令牌与授权码只存 SHA-256 哈希。
CREATE TABLE client_device (
  device_id                 varchar(64)  PRIMARY KEY,
  member_id                 varchar(32)  NOT NULL REFERENCES member (id),
  tenant_id                 varchar(32)  NOT NULL REFERENCES tenant (id),
  platform                  varchar(20)  NOT NULL DEFAULT '',
  status                    varchar(20)  NOT NULL DEFAULT '正常',
  vk_plaintext_pending      boolean      NOT NULL DEFAULT true,
  vk_delivered_rotated_at   timestamptz,
  created_at                timestamptz  NOT NULL DEFAULT now(),
  last_seen_at              timestamptz  NOT NULL DEFAULT now()
);

CREATE INDEX idx_client_device_member ON client_device (member_id);

CREATE TABLE client_auth_code (
  code_hash       varchar(64)  PRIMARY KEY,
  member_id       varchar(32)  NOT NULL REFERENCES member (id),
  tenant_id       varchar(32)  NOT NULL REFERENCES tenant (id),
  device_id       varchar(64)  NOT NULL,
  redirect_uri    varchar(512) NOT NULL,
  code_challenge  varchar(128),
  expires_at      timestamptz  NOT NULL
);

CREATE INDEX idx_client_auth_code_expires ON client_auth_code (expires_at);

CREATE TABLE client_access_token (
  token_hash  varchar(64)  PRIMARY KEY,
  member_id   varchar(32)  NOT NULL REFERENCES member (id),
  tenant_id   varchar(32)  NOT NULL REFERENCES tenant (id),
  device_id   varchar(64)  NOT NULL,
  expires_at  timestamptz  NOT NULL
);

CREATE INDEX idx_client_access_token_member ON client_access_token (member_id);
CREATE INDEX idx_client_access_token_device ON client_access_token (device_id);

CREATE TABLE client_refresh_token (
  token_hash         varchar(64)  PRIMARY KEY,
  member_id          varchar(32)  NOT NULL REFERENCES member (id),
  tenant_id          varchar(32)  NOT NULL REFERENCES tenant (id),
  device_id          varchar(64)  NOT NULL,
  access_token_hash  varchar(64)  NOT NULL,
  expires_at         timestamptz  NOT NULL
);

CREATE INDEX idx_client_refresh_token_member ON client_refresh_token (member_id);
CREATE INDEX idx_client_refresh_token_device ON client_refresh_token (device_id);

-- ---------- 种子数据 ----------
INSERT INTO tenant (id, name, status, mark, version, created_at) VALUES
  ('E-1001', '星云智造', '正常', '星', 1, '2026-09-01T00:00:00+08:00'),
  ('E-1002', '云帆科技', '正常', '云', 1, '2026-12-20T00:00:00+08:00');

INSERT INTO member (id, tenant_id, name, account, email, phone, dept_id, password_hash, role, status, source, version, last_login_at, appointed_at, created_at) VALUES
  ('M-1001', 'E-1001', '陈立',   'chen.li',       'chen.li@xingyun.example',       '138-0101-0001', 'D-1001', '$2a$10$5BILBHgFdGalnYp4LTdSd.oCgDRRtzjDA995KIoDI/PNH2IuOu592', 'owner',   '正常',   'manual', 1, '2026-12-23T08:47:00+08:00', NULL,                         '2026-09-01T00:00:00+08:00'),
  ('M-1002', 'E-1001', '沈静',   'shen.jing',     'shen.jing@xingyun.example',     '138-0101-0002', 'D-1002', '$2a$10$5BILBHgFdGalnYp4LTdSd.oCgDRRtzjDA995KIoDI/PNH2IuOu592', 'deputy',  '正常',   'manual', 1, '2026-12-23T09:05:00+08:00', '2026-09-02T10:00:00+08:00', '2026-09-02T00:00:00+08:00'),
  ('M-1004', 'E-1001', '林知远', 'lin.zhiyuan',   'lin.zhiyuan@xingyun.example',   '138-0101-0004', 'D-1001', '$2a$10$5BILBHgFdGalnYp4LTdSd.oCgDRRtzjDA995KIoDI/PNH2IuOu592', 'member',  '正常',   'wecom',  1, '2026-12-23T09:41:00+08:00', NULL,                         '2026-09-05T00:00:00+08:00'),
  ('M-1005', 'E-1001', '苏婉青', 'su.wanqing',    'su.wanqing@xingyun.example',    '138-0101-0005', 'D-1002', '$2a$10$5BILBHgFdGalnYp4LTdSd.oCgDRRtzjDA995KIoDI/PNH2IuOu592', 'member',  '正常',   'manual', 1, '2026-12-22T16:12:00+08:00', NULL,                         '2026-09-08T00:00:00+08:00'),
  ('M-1006', 'E-1001', '韩思成', 'han.sicheng',   'han.sicheng@xingyun.example',   '138-0101-0007', 'D-1003', '$2a$10$5BILBHgFdGalnYp4LTdSd.oCgDRRtzjDA995KIoDI/PNH2IuOu592', 'member',  '正常',   'wecom',  1, '2026-12-21T14:55:00+08:00', NULL,                         '2026-09-15T00:00:00+08:00'),
  ('M-1007', 'E-1001', '吴倩文', 'wu.qianwen',    'wu.qianwen@xingyun.example',    '138-0101-0012', 'D-1002', '$2a$10$5BILBHgFdGalnYp4LTdSd.oCgDRRtzjDA995KIoDI/PNH2IuOu592', 'member',  '已停用', 'manual', 1, '2026-12-03T09:30:00+08:00', NULL,                         '2026-11-20T00:00:00+08:00'),
  ('M-2001', 'E-1002', '周明远', 'zhou.mingyuan', 'zhou.mingyuan@yunfan.example',  '139-0202-0001', NULL,     '$2a$10$5BILBHgFdGalnYp4LTdSd.oCgDRRtzjDA995KIoDI/PNH2IuOu592', 'owner',   '正常',   'manual', 1, '2026-12-21T10:18:00+08:00', NULL,                         '2026-12-20T00:00:00+08:00');

INSERT INTO department (id, tenant_id, name, lead_member_id, version, created_at) VALUES
  ('D-1001', 'E-1001', '研发部', 'M-1004', 1, '2026-09-01T00:00:00+08:00'),
  ('D-1002', 'E-1001', '产品部', 'M-1002', 1, '2026-09-01T00:00:00+08:00'),
  ('D-1003', 'E-1001', '市场部', 'M-1006', 1, '2026-09-15T00:00:00+08:00');

INSERT INTO virtual_key (member_id, tenant_id, name, status, gateway_id, created_at, expires_at, rotated_at) VALUES
  ('M-1001', 'E-1001', 'bf-E1001-M1001', '已开通', NULL, '2026-09-01T00:00:00+08:00', '2027-03-01T00:00:00+08:00', '2026-12-01T00:00:00+08:00'),
  ('M-1002', 'E-1001', 'bf-E1001-M1002', '已开通', NULL, '2026-09-02T00:00:00+08:00', '2027-03-02T00:00:00+08:00', '2026-11-20T00:00:00+08:00'),
  ('M-1004', 'E-1001', 'bf-E1001-M1004', '已开通', NULL, '2026-09-05T00:00:00+08:00', '2027-03-05T00:00:00+08:00', NULL),
  ('M-1005', 'E-1001', 'bf-E1001-M1005', '已开通', NULL, '2026-09-08T00:00:00+08:00', '2027-03-08T00:00:00+08:00', NULL),
  ('M-1006', 'E-1001', 'bf-E1001-M1006', '已开通', NULL, '2026-09-15T00:00:00+08:00', '2027-03-15T00:00:00+08:00', NULL),
  ('M-1007', 'E-1001', 'bf-E1001-M1007', '已停用', NULL, '2026-11-20T00:00:00+08:00', '2027-05-20T00:00:00+08:00', NULL),
  ('M-2001', 'E-1002', 'bf-E1002-M2001', '已开通', NULL, '2026-12-20T00:00:00+08:00', '2027-06-20T00:00:00+08:00', NULL);

INSERT INTO login_method (tenant_id, method_id, enabled, sync_enabled, sync_range, sync_cron, last_sync_at, version) VALUES
  ('E-1001', 'password', true,  false, NULL,          NULL,          NULL,                          1),
  ('E-1001', 'wecom',    true,  true,  '全部部门',    '每天 02:00',  '2026-12-23T02:00:00+08:00',   3),
  ('E-1001', 'feishu',   false, false, '研发部、市场部', '手动',     '2026-12-15T14:30:00+08:00',   2),
  ('E-1002', 'password', true,  false, NULL,          NULL,          NULL,                          1),
  ('E-1002', 'wecom',    false, false, '全部部门',    '手动',        NULL,                          1),
  ('E-1002', 'feishu',   false, false, '全部部门',    '手动',        NULL,                          1);

INSERT INTO sync_log (id, tenant_id, source, synced_at, result, added, updated, disabled, message) VALUES
  ('SYNC-1901', 'E-1001', 'wecom',  '2026-12-23T02:00:00+08:00', '成功',     0, 3, 0, '定时同步'),
  ('SYNC-1902', 'E-1001', 'wecom',  '2026-12-22T02:00:00+08:00', '成功',     1, 2, 1, '吴倩文在企业微信侧被停用，本地同步为停用中'),
  ('SYNC-1903', 'E-1001', 'feishu', '2026-12-15T14:30:00+08:00', '部分失败', 2, 0, 0, '2 个部门匹配失败：飞书部门名与本地不一致'),
  ('SYNC-1904', 'E-1001', 'wecom',  '2026-12-15T02:00:00+08:00', '成功',     0, 5, 0, '定时同步'),
  ('SYNC-1905', 'E-1001', 'wecom',  '2026-12-08T02:00:00+08:00', '成功',     3, 1, 0, '定时同步'),
  ('SYNC-1906', 'E-1001', 'manual', '2026-12-01T10:12:00+08:00', '成功',     2, 0, 0, '管理员手动批量导入');

INSERT INTO project (id, tenant_id, dept_id, name, description, status, created_at) VALUES
  ('P-2001', 'E-1001', 'D-1001', '官网改版',     '企业官网视觉与内容全面改版', '进行中', '2026-11-03T10:00:00+08:00'),
  ('P-2002', 'E-1001', 'D-1002', '移动端改版',   '移动端官网与小程序改版',     '进行中', '2026-11-20T10:00:00+08:00'),
  ('P-2003', 'E-1002', NULL,     '品牌升级',     '云帆科技品牌视觉升级',       '进行中', '2026-11-25T10:00:00+08:00');

INSERT INTO project_member (project_id, member_id, project_role) VALUES
  ('P-2001', 'M-1004', '负责人'),
  ('P-2001', 'M-1005', '成员'),
  ('P-2001', 'M-1006', '只读'),
  ('P-2002', 'M-1001', '负责人'),
  ('P-2002', 'M-1004', '成员'),
  ('P-2002', 'M-1005', '只读'),
  ('P-2003', 'M-2001', '负责人');

INSERT INTO document (id, tenant_id, project_id, title, doc_type, updated_by, updated_at) VALUES
  ('DOC-3001', 'E-1001', 'P-2001', '官网改版需求清单',         'rich', 'M-1004', '2026-12-22T17:40:00+08:00'),
  ('DOC-3002', 'E-1001', 'P-2001', '首页视觉稿评审记录',       'rich', 'M-1005', '2026-12-23T10:22:00+08:00'),
  ('DOC-3003', 'E-1001', 'P-2001', '改版排期说明',             'rich', 'M-1004', '2026-12-20T09:12:00+08:00'),
  ('DOC-3004', 'E-1001', 'P-2002', '移动端改版需求清单',       'rich', 'M-1004', '2026-12-21T15:30:00+08:00'),
  ('DOC-3005', 'E-1002', 'P-2003', '品牌升级需求清单',         'rich', 'M-2001', '2026-12-19T11:00:00+08:00');
