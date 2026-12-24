-- 供应商密钥归属：增量迁移（可重复执行，不删除已有数据）
-- 对已经跑过成员与组织迁移的数据库执行本脚本；新库直接跑 init.sql 即可。

CREATE TABLE IF NOT EXISTS tenant_provider_key (
  id              varchar(32)  PRIMARY KEY,
  tenant_id       varchar(32)  NOT NULL REFERENCES tenant (id),
  provider        varchar(40)  NOT NULL,
  gateway_key_id  varchar(64)  NOT NULL,
  name            varchar(64)  NOT NULL,
  enabled         boolean      NOT NULL DEFAULT true,
  status          varchar(20)  NOT NULL DEFAULT '正常',
  version         integer      NOT NULL DEFAULT 1,
  created_by      varchar(32)  NOT NULL REFERENCES member (id),
  created_at      timestamptz  NOT NULL DEFAULT now(),
  updated_at      timestamptz  NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX IF NOT EXISTS idx_tenant_provider_key_gateway
  ON tenant_provider_key (provider, gateway_key_id);
CREATE INDEX IF NOT EXISTS idx_tenant_provider_key_tenant
  ON tenant_provider_key (tenant_id, updated_at DESC);
