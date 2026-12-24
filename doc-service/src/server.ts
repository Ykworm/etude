/**
 * Tako-j 在线文档服务（第一版最小竖切）
 *
 * - 协作通道：Hocuspocus（底层 Yjs），Tiptap 客户端直连
 * - 权限判定：每个新连接在 onAuthenticate 里回调网站的 POST /api/internal/doc-permissions
 *   （FEAT-A-15-8：网站是身份与项目角色的唯一事实来源）
 * - 只读角色：连接置为只读（connectionConfig.readOnly = true），能看不能改
 * - 正文持久化：PostgreSQL 表 doc_content（Yjs 文档状态）
 */
import { Server } from '@hocuspocus/server';
import { Database } from '@hocuspocus/extension-database';
import http from 'node:http';
import pg from 'pg';

const PORT = Number(process.env.TAKO_DOC_PORT ?? 1235);
const HEALTH_PORT = Number(process.env.TAKO_DOC_HEALTH_PORT ?? 1236);
const WEBSITE_URL = process.env.TAKO_WEBSITE_URL ?? 'http://127.0.0.1:8090';
const SERVICE_CREDENTIAL =
  process.env.TAKO_SERVICE_CREDENTIAL ?? 'tako-internal-dev-7f3a9c2e';

const pool = new pg.Pool({
  host: process.env.PGHOST ?? '127.0.0.1',
  port: Number(process.env.PGPORT ?? 55432),
  user: process.env.PGUSER ?? 'tako',
  password: process.env.PGPASSWORD ?? 'tako',
  database: process.env.PGDATABASE ?? 'tako',
  max: 5,
});

type DocContext = {
  userId?: string;
  userName?: string;
  role?: string;
  canWrite?: boolean;
};

const database = new Database({
  /** 从 PostgreSQL doc_content 表加载文档的 Yjs 二进制状态。 */
  async fetch({ documentName }) {
    const { rows } = await pool.query<{ ydoc: Buffer }>(
      'select ydoc from doc_content where document_id = $1',
      [documentName],
    );
    return rows.length ? new Uint8Array(rows[0].ydoc) : null;
  },
  /** 将合并后的 Yjs 二进制状态幂等写回 PostgreSQL doc_content 表。 */
  async store({ documentName, state }) {
    await pool.query(
      `insert into doc_content (document_id, ydoc, updated_at)
       values ($1, $2, now())
       on conflict (document_id) do update set ydoc = excluded.ydoc, updated_at = now()`,
      [documentName, state],
    );
  },
});

/** 回调网站内部接口校验员工令牌及对目标文档的读写权限。 */
async function checkDocumentPermission(
  token: string,
  documentName: string,
): Promise<{ userId: string; userName: string; canRead: boolean; canWrite: boolean; role: string }> {
  const response = await fetch(`${WEBSITE_URL}/api/internal/doc-permissions`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      'X-Service-Credential': SERVICE_CREDENTIAL,
    },
    body: JSON.stringify({ token, documentId: documentName }),
  });
  const payload = (await response.json().catch(() => null)) as
    | {
        code?: string;
        message?: string;
        data?: {
          userId: string;
          userName: string;
          canRead: boolean;
          canWrite: boolean;
          role: string;
        };
      }
    | null;
  if (!response.ok || payload?.code !== '0' || !payload.data) {
    const message = payload?.message ?? `权限判定失败（HTTP ${response.status}）`;
    throw new Error(message);
  }
  return payload.data;
}

const server = new Server<DocContext>({
  port: PORT,
  address: '127.0.0.1',
  name: 'tako-doc-service',
  quiet: false,
  debounce: 800,
  maxDebounce: 4000,
  extensions: [database],
  /** 新建协作连接时实时向网站鉴权，并按 canWrite 控制只读状态。 */
  async onAuthenticate({ token, documentName, connectionConfig }) {
    if (!documentName.startsWith('DOC-')) {
      throw new Error('文档不存在');
    }
    if (!token) {
      throw new Error('未登录：缺少访问令牌');
    }
    let permission: Awaited<ReturnType<typeof checkDocumentPermission>>;
    try {
      permission = await checkDocumentPermission(token, documentName);
    } catch (err) {
      if (err instanceof TypeError) {
        // fetch 本身失败：网站不可达 → 拒绝连接，不放行未判定的连接
        throw new Error('网站不可用，请稍后重试');
      }
      throw err;
    }
    if (!permission.canRead) {
      throw new Error('无权打开这份文档');
    }
    connectionConfig.isAuthenticated = true;
    connectionConfig.readOnly = !permission.canWrite;
    return {
      userId: permission.userId,
      userName: permission.userName,
      role: permission.role,
      canWrite: permission.canWrite,
    } satisfies DocContext;
  },
  /** 服务监听就绪日志。 */
  async onListen({ port }) {
    console.log(`[tako-doc-service] 协作通道已启动 ws://127.0.0.1:${port}（权限回调 ${WEBSITE_URL}）`);
  },
  /** 连接建立成功日志（记录成员名、角色与读写模式）。 */
  async onConnect({ documentName, context }) {
    console.log(
      `[doc-service] 连接 ${documentName} ← ${context?.userName ?? '?'}（${context?.role ?? '?'}，${context?.canWrite ? '可写' : '只读'}）`,
    );
  },
});

// 健康检查单独起一个小 HTTP 端口，不碰 Hocuspocus 自己的 HTTP 处理
const health = http.createServer((req, res) => {
  res.writeHead(200, { 'Content-Type': 'application/json' });
  res.end(JSON.stringify({ status: 'ok', service: 'tako-doc-service' }));
});

server.listen().then(() => {
  health.listen(HEALTH_PORT, '127.0.0.1');
  console.log(
    `[tako-doc-service] listening on ws://127.0.0.1:${PORT}（health http://127.0.0.1:${HEALTH_PORT}）`,
  );
});

/** 优雅停机：依次关闭健康检查端口、Hocuspocus 实例与数据库连接池。 */
const shutdown = async () => {
  health.close();
  await server.destroy();
  await pool.end();
  process.exit(0);
};
process.on('SIGINT', shutdown);
process.on('SIGTERM', shutdown);
