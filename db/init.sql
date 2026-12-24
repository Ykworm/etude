-- Tako-j 第一版最小竖切：IAM 最小 + 在线文档
-- 仅包含本切片需要的表；成员/部门/管理员/额度等管理表后续切片再补。
-- 所有演示账号的密码都是 tako1234（BCrypt，cost 10）。

DROP TABLE IF EXISTS file_object, doc_content, doc_lock, document, project_member, project, member, tenant CASCADE;

CREATE TABLE tenant (
  id          varchar(32) PRIMARY KEY,
  name        varchar(100) NOT NULL,
  status      varchar(20)  NOT NULL DEFAULT '正常'
);

CREATE TABLE member (
  id            varchar(32)  PRIMARY KEY,
  tenant_id     varchar(32)  NOT NULL REFERENCES tenant (id),
  name          varchar(100) NOT NULL,
  account       varchar(64)  NOT NULL UNIQUE,
  email         varchar(160),
  password_hash varchar(100) NOT NULL,
  role          varchar(20)  NOT NULL DEFAULT 'member',  -- owner / deputy / member
  status        varchar(20)  NOT NULL DEFAULT '正常',    -- 正常 / 停用中 / 已停用
  source        varchar(20)  NOT NULL DEFAULT 'manual',
  created_at    timestamptz  NOT NULL DEFAULT now()
);

CREATE TABLE project (
  id          varchar(32)  PRIMARY KEY,
  tenant_id   varchar(32)  NOT NULL REFERENCES tenant (id),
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
  document_id varchar(32)  PRIMARY KEY REFERENCES document (id) ON DELETE CASCADE,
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

-- ---------- 种子数据 ----------
INSERT INTO tenant (id, name, status) VALUES
  ('E-1001', '星云智造', '正常'),
  ('E-1002', '云帆科技', '正常');

INSERT INTO member (id, tenant_id, name, account, email, password_hash, role, status) VALUES
  ('M-1001', 'E-1001', '陈立',   'chen.li',      'chen.li@xingyun.example',      '$2a$10$5BILBHgFdGalnYp4LTdSd.oCgDRRtzjDA995KIoDI/PNH2IuOu592', 'owner',   '正常'),
  ('M-1002', 'E-1001', '沈静',   'shen.jing',    'shen.jing@xingyun.example',    '$2a$10$5BILBHgFdGalnYp4LTdSd.oCgDRRtzjDA995KIoDI/PNH2IuOu592', 'deputy',  '正常'),
  ('M-1004', 'E-1001', '林知远', 'lin.zhiyuan',  'lin.zhiyuan@xingyun.example',  '$2a$10$5BILBHgFdGalnYp4LTdSd.oCgDRRtzjDA995KIoDI/PNH2IuOu592', 'member',  '正常'),
  ('M-1005', 'E-1001', '苏婉青', 'su.wanqing',   'su.wanqing@xingyun.example',   '$2a$10$5BILBHgFdGalnYp4LTdSd.oCgDRRtzjDA995KIoDI/PNH2IuOu592', 'member',  '正常'),
  ('M-1006', 'E-1001', '韩思成', 'han.sicheng',  'han.sicheng@xingyun.example',  '$2a$10$5BILBHgFdGalnYp4LTdSd.oCgDRRtzjDA995KIoDI/PNH2IuOu592', 'member',  '正常'),
  ('M-1007', 'E-1001', '吴倩文', 'wu.qianwen',   'wu.qianwen@xingyun.example',   '$2a$10$5BILBHgFdGalnYp4LTdSd.oCgDRRtzjDA995KIoDI/PNH2IuOu592', 'member',  '已停用'),
  ('M-2001', 'E-1002', '周明远', 'zhou.mingyuan','zhou.mingyuan@yunfan.example', '$2a$10$5BILBHgFdGalnYp4LTdSd.oCgDRRtzjDA995KIoDI/PNH2IuOu592', 'owner',   '正常');

INSERT INTO project (id, tenant_id, name, description, status, created_at) VALUES
  ('P-2001', 'E-1001', '官网改版',     '企业官网视觉与内容全面改版', '进行中', '2026-11-03T10:00:00+08:00'),
  ('P-2002', 'E-1001', '移动端改版',   '移动端官网与小程序改版',     '进行中', '2026-11-20T10:00:00+08:00'),
  ('P-2003', 'E-1002', '品牌升级',     '云帆科技品牌视觉升级',       '进行中', '2026-11-25T10:00:00+08:00');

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
