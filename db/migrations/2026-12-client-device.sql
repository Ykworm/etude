-- 客户端设备与令牌：增量迁移（可重复执行，不删除已有数据）
-- 对已经跑过供应商密钥迁移的数据库执行本脚本；新库直接跑 init.sql 即可。
-- 令牌与授权码只存 SHA-256 哈希，不落明文。

CREATE TABLE IF NOT EXISTS client_device (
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

CREATE INDEX IF NOT EXISTS idx_client_device_member ON client_device (member_id);

CREATE TABLE IF NOT EXISTS client_auth_code (
  code_hash       varchar(64)  PRIMARY KEY,
  member_id       varchar(32)  NOT NULL REFERENCES member (id),
  tenant_id       varchar(32)  NOT NULL REFERENCES tenant (id),
  device_id       varchar(64)  NOT NULL,
  redirect_uri    varchar(512) NOT NULL,
  code_challenge  varchar(128),
  expires_at      timestamptz  NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_client_auth_code_expires ON client_auth_code (expires_at);

CREATE TABLE IF NOT EXISTS client_access_token (
  token_hash  varchar(64)  PRIMARY KEY,
  member_id   varchar(32)  NOT NULL REFERENCES member (id),
  tenant_id   varchar(32)  NOT NULL REFERENCES tenant (id),
  device_id   varchar(64)  NOT NULL,
  expires_at  timestamptz  NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_client_access_token_member ON client_access_token (member_id);
CREATE INDEX IF NOT EXISTS idx_client_access_token_device ON client_access_token (device_id);

CREATE TABLE IF NOT EXISTS client_refresh_token (
  token_hash         varchar(64)  PRIMARY KEY,
  member_id          varchar(32)  NOT NULL REFERENCES member (id),
  tenant_id          varchar(32)  NOT NULL REFERENCES tenant (id),
  device_id          varchar(64)  NOT NULL,
  access_token_hash  varchar(64)  NOT NULL,
  expires_at         timestamptz  NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_client_refresh_token_member ON client_refresh_token (member_id);
CREATE INDEX IF NOT EXISTS idx_client_refresh_token_device ON client_refresh_token (device_id);
