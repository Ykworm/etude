-- 成员与组织：增量迁移（可重复执行，不删除已有数据）
-- 对已经跑过旧版 init.sql 的数据库执行本脚本；新库直接跑 init.sql 即可。

ALTER TABLE tenant ADD COLUMN IF NOT EXISTS mark varchar(8);
ALTER TABLE tenant ADD COLUMN IF NOT EXISTS version integer NOT NULL DEFAULT 1;
ALTER TABLE tenant ADD COLUMN IF NOT EXISTS gateway_customer_id varchar(64);
ALTER TABLE tenant ADD COLUMN IF NOT EXISTS created_at timestamptz NOT NULL DEFAULT now();

ALTER TABLE member ADD COLUMN IF NOT EXISTS phone varchar(32) NOT NULL DEFAULT '';
ALTER TABLE member ADD COLUMN IF NOT EXISTS dept_id varchar(32);
ALTER TABLE member ADD COLUMN IF NOT EXISTS version integer NOT NULL DEFAULT 1;
ALTER TABLE member ADD COLUMN IF NOT EXISTS last_login_at timestamptz;
ALTER TABLE member ADD COLUMN IF NOT EXISTS appointed_at timestamptz;

ALTER TABLE project ADD COLUMN IF NOT EXISTS dept_id varchar(32);

CREATE TABLE IF NOT EXISTS department (
  id              varchar(32)  PRIMARY KEY,
  tenant_id       varchar(32)  NOT NULL REFERENCES tenant (id),
  name            varchar(100) NOT NULL,
  lead_member_id  varchar(32)  REFERENCES member (id),
  version         integer      NOT NULL DEFAULT 1,
  gateway_team_id varchar(64),
  created_at      timestamptz  NOT NULL DEFAULT now(),
  UNIQUE (tenant_id, name)
);

CREATE TABLE IF NOT EXISTS virtual_key (
  member_id  varchar(32)  PRIMARY KEY REFERENCES member (id) ON DELETE CASCADE,
  tenant_id  varchar(32)  NOT NULL REFERENCES tenant (id),
  name       varchar(120) NOT NULL,
  status     varchar(20)  NOT NULL DEFAULT '已开通',
  gateway_id varchar(64),
  created_at timestamptz  NOT NULL DEFAULT now(),
  expires_at timestamptz  NOT NULL,
  rotated_at timestamptz
);

CREATE UNIQUE INDEX IF NOT EXISTS idx_virtual_key_name ON virtual_key (name);

CREATE TABLE IF NOT EXISTS login_method (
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

CREATE TABLE IF NOT EXISTS sync_log (
  id         varchar(32)  PRIMARY KEY,
  tenant_id  varchar(32)  NOT NULL REFERENCES tenant (id),
  source     varchar(20)  NOT NULL,
  synced_at  timestamptz  NOT NULL DEFAULT now(),
  result     varchar(20)  NOT NULL,
  added      integer      NOT NULL DEFAULT 0,
  updated    integer      NOT NULL DEFAULT 0,
  disabled   integer      NOT NULL DEFAULT 0,
  message    varchar(500) NOT NULL DEFAULT ''
);

CREATE INDEX IF NOT EXISTS idx_sync_log_tenant_time ON sync_log (tenant_id, synced_at DESC);

-- 种子补齐：只补空值，不覆盖管理员在控制台改过的内容。
UPDATE tenant SET mark = '星' WHERE id = 'E-1001' AND (mark IS NULL OR mark = '');
UPDATE tenant SET mark = '云' WHERE id = 'E-1002' AND (mark IS NULL OR mark = '');
UPDATE tenant SET created_at = '2026-09-01T00:00:00+08:00' WHERE id = 'E-1001';
UPDATE tenant SET created_at = '2026-12-20T00:00:00+08:00' WHERE id = 'E-1002';

UPDATE member SET phone = '138-0101-0001', created_at = '2026-09-01T00:00:00+08:00' WHERE id = 'M-1001' AND phone = '';
UPDATE member SET phone = '138-0101-0002', created_at = '2026-09-02T00:00:00+08:00' WHERE id = 'M-1002' AND phone = '';
UPDATE member SET phone = '138-0101-0004', created_at = '2026-09-05T00:00:00+08:00' WHERE id = 'M-1004' AND phone = '';
UPDATE member SET phone = '138-0101-0005', created_at = '2026-09-08T00:00:00+08:00' WHERE id = 'M-1005' AND phone = '';
UPDATE member SET phone = '138-0101-0007', created_at = '2026-09-15T00:00:00+08:00' WHERE id = 'M-1006' AND phone = '';
UPDATE member SET phone = '138-0101-0012', created_at = '2026-11-20T00:00:00+08:00' WHERE id = 'M-1007' AND phone = '';
UPDATE member SET phone = '139-0202-0001', created_at = '2026-12-20T00:00:00+08:00' WHERE id = 'M-2001' AND phone = '';

UPDATE member SET dept_id = 'D-1001' WHERE id IN ('M-1001', 'M-1004') AND dept_id IS NULL;
UPDATE member SET dept_id = 'D-1002' WHERE id IN ('M-1002', 'M-1005', 'M-1007') AND dept_id IS NULL;
UPDATE member SET dept_id = 'D-1003' WHERE id = 'M-1006' AND dept_id IS NULL;

UPDATE member SET last_login_at = '2026-12-23T08:47:00+08:00' WHERE id = 'M-1001' AND last_login_at IS NULL;
UPDATE member SET last_login_at = '2026-12-23T09:05:00+08:00', appointed_at = '2026-09-02T10:00:00+08:00' WHERE id = 'M-1002' AND last_login_at IS NULL;
UPDATE member SET last_login_at = '2026-12-23T09:41:00+08:00' WHERE id = 'M-1004' AND last_login_at IS NULL;
UPDATE member SET last_login_at = '2026-12-22T16:12:00+08:00' WHERE id = 'M-1005' AND last_login_at IS NULL;
UPDATE member SET last_login_at = '2026-12-21T14:55:00+08:00' WHERE id = 'M-1006' AND last_login_at IS NULL;
UPDATE member SET last_login_at = '2026-12-03T09:30:00+08:00' WHERE id = 'M-1007' AND last_login_at IS NULL;
UPDATE member SET last_login_at = '2026-12-21T10:18:00+08:00' WHERE id = 'M-2001' AND last_login_at IS NULL;

INSERT INTO department (id, tenant_id, name, lead_member_id, version, created_at) VALUES
  ('D-1001', 'E-1001', '研发部', 'M-1004', 1, '2026-09-01T00:00:00+08:00'),
  ('D-1002', 'E-1001', '产品部', 'M-1002', 1, '2026-09-01T00:00:00+08:00'),
  ('D-1003', 'E-1001', '市场部', 'M-1006', 1, '2026-09-15T00:00:00+08:00')
ON CONFLICT (id) DO NOTHING;

INSERT INTO virtual_key (member_id, tenant_id, name, status, gateway_id, created_at, expires_at, rotated_at) VALUES
  ('M-1001', 'E-1001', 'bf-E1001-M1001', '已开通', NULL, '2026-09-01T00:00:00+08:00', '2027-03-01T00:00:00+08:00', '2026-12-01T00:00:00+08:00'),
  ('M-1002', 'E-1001', 'bf-E1001-M1002', '已开通', NULL, '2026-09-02T00:00:00+08:00', '2027-03-02T00:00:00+08:00', '2026-11-20T00:00:00+08:00'),
  ('M-1004', 'E-1001', 'bf-E1001-M1004', '已开通', NULL, '2026-09-05T00:00:00+08:00', '2027-03-05T00:00:00+08:00', NULL),
  ('M-1005', 'E-1001', 'bf-E1001-M1005', '已开通', NULL, '2026-09-08T00:00:00+08:00', '2027-03-08T00:00:00+08:00', NULL),
  ('M-1006', 'E-1001', 'bf-E1001-M1006', '已开通', NULL, '2026-09-15T00:00:00+08:00', '2027-03-15T00:00:00+08:00', NULL),
  ('M-1007', 'E-1001', 'bf-E1001-M1007', '已停用', NULL, '2026-11-20T00:00:00+08:00', '2027-05-20T00:00:00+08:00', NULL),
  ('M-2001', 'E-1002', 'bf-E1002-M2001', '已开通', NULL, '2026-12-20T00:00:00+08:00', '2027-06-20T00:00:00+08:00', NULL)
ON CONFLICT (member_id) DO NOTHING;

INSERT INTO login_method (tenant_id, method_id, enabled, sync_enabled, sync_range, sync_cron, last_sync_at, version) VALUES
  ('E-1001', 'password', true,  false, NULL,          NULL,          NULL,                          1),
  ('E-1001', 'wecom',    true,  true,  '全部部门',    '每天 02:00',  '2026-12-23T02:00:00+08:00',   3),
  ('E-1001', 'feishu',   false, false, '研发部、市场部', '手动',     '2026-12-15T14:30:00+08:00',   2),
  ('E-1002', 'password', true,  false, NULL,          NULL,          NULL,                          1),
  ('E-1002', 'wecom',    false, false, '全部部门',    '手动',        NULL,                          1),
  ('E-1002', 'feishu',   false, false, '全部部门',    '手动',        NULL,                          1)
ON CONFLICT (tenant_id, method_id) DO NOTHING;

INSERT INTO sync_log (id, tenant_id, source, synced_at, result, added, updated, disabled, message) VALUES
  ('SYNC-1901', 'E-1001', 'wecom',  '2026-12-23T02:00:00+08:00', '成功',     0, 3, 0, '定时同步'),
  ('SYNC-1902', 'E-1001', 'wecom',  '2026-12-22T02:00:00+08:00', '成功',     1, 2, 1, '吴倩文在企业微信侧被停用，本地同步为停用中'),
  ('SYNC-1903', 'E-1001', 'feishu', '2026-12-15T14:30:00+08:00', '部分失败', 2, 0, 0, '2 个部门匹配失败：飞书部门名与本地不一致'),
  ('SYNC-1904', 'E-1001', 'wecom',  '2026-12-15T02:00:00+08:00', '成功',     0, 5, 0, '定时同步'),
  ('SYNC-1905', 'E-1001', 'wecom',  '2026-12-08T02:00:00+08:00', '成功',     3, 1, 0, '定时同步'),
  ('SYNC-1906', 'E-1001', 'manual', '2026-12-01T10:12:00+08:00', '成功',     2, 0, 0, '管理员手动批量导入')
ON CONFLICT (id) DO NOTHING;

UPDATE project SET dept_id = 'D-1001' WHERE id = 'P-2001' AND dept_id IS NULL;
UPDATE project SET dept_id = 'D-1002' WHERE id = 'P-2002' AND dept_id IS NULL;
