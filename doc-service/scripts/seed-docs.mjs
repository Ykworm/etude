/**
 * 给种子文档写入初始正文（Yjs 状态），让演示打开文档时不是空白。
 *
 * Tiptap 的 Collaboration 扩展读写 Yjs 里名为 default 的 XmlFragment：
 * 节点名对应 ProseMirror 节点类型（paragraph / heading / bulletList ...），
 * 文字放在 Y.XmlText 里（格式用属性，例如 { bold: true }）。
 *
 * 用法（在 doc-service 目录）：node scripts/seed-docs.mjs
 * 会跳过 doc_content 里已有的行（不覆盖演示过程中的编辑）。
 */
import * as Y from 'yjs';
import pg from 'pg';

const pool = new pg.Pool({
  host: process.env.PGHOST ?? '127.0.0.1',
  port: Number(process.env.PGPORT ?? 55432),
  user: process.env.PGUSER ?? 'etude',
  password: process.env.PGPASSWORD ?? 'etude',
  database: process.env.PGDATABASE ?? 'etude',
});

/** 把简单的块描述写成 Yjs XmlFragment。块：{t:'h1'|'h2'|'p'|'li', text} */
function buildDoc(blocks) {
  const doc = new Y.Doc();
  const frag = doc.getXmlFragment('default');
  let list = null;
  const writeText = (el, text) => {
    const t = new Y.XmlText();
    el.push([t]);
    // 必须先挂进文档（上一行 push 让 el 集成）之后再写字
    t.insert(0, text);
  };
  for (const b of blocks) {
    if (b.t === 'ul') {
      list = new Y.XmlElement('bulletList');
      frag.push([list]);
      continue;
    }
    if (b.t === 'li') {
      if (!list) {
        list = new Y.XmlElement('bulletList');
        frag.push([list]);
      }
      const item = new Y.XmlElement('listItem');
      list.push([item]);
      const para = new Y.XmlElement('paragraph');
      item.push([para]);
      writeText(para, b.text);
      continue;
    }
    list = null;
    const el = b.t === 'h1' || b.t === 'h2' ? new Y.XmlElement('heading') : new Y.XmlElement('paragraph');
    if (b.t === 'h1' || b.t === 'h2') el.setAttribute('level', b.t === 'h1' ? 1 : 2);
    frag.push([el]);
    writeText(el, b.text);
  }
  return Y.encodeStateAsUpdate(doc);
}

const docs = {
  'DOC-3001': [
    { t: 'h1', text: '官网改版需求清单' },
    { t: 'p', text: '目标：在 2026 年 12 月底前完成企业官网视觉与内容改版，突出「工业智能」定位，并保证移动端可正常浏览。' },
    { t: 'h2', text: '一、改版范围' },
    { t: 'ul' },
    { t: 'li', text: '首页：主视觉、核心能力三栏、客户案例入口' },
    { t: 'li', text: '产品页：按「设备接入 / 数据分析 / 现场预警」重排结构' },
    { t: 'li', text: '案例页：补充 3 个行业案例与客户证言' },
    { t: 'li', text: '联系我们：保留表单，增加区域联系方式' },
    { t: 'h2', text: '二、分工' },
    { t: 'p', text: '林知远（负责人）统筹需求与验收；苏婉青（成员）负责视觉稿与首页文案；韩思成（只读）参与评审，不直接改文档。' },
    { t: 'h2', text: '三、待确认事项' },
    { t: 'ul' },
    { t: 'li', text: '首页主视觉采用实景照片还是三维渲染图？' },
    { t: 'li', text: '案例页是否公开客户名称，需要市场部确认。' },
    { t: 'li', text: '英文站是否与本次改版同步上线？' },
  ],
  'DOC-3002': [
    { t: 'h1', text: '首页视觉稿评审记录' },
    { t: 'p', text: '评审时间：2026-12-23 · 参加人：林知远、苏婉青、韩思成' },
    { t: 'h2', text: '评审结论' },
    { t: 'ul' },
    { t: 'li', text: '首屏主标题字体加大，副标题缩短为两行以内。' },
    { t: 'li', text: '核心能力三栏改为图标在上、说明在下。' },
    { t: 'li', text: '案例入口卡片补充行业标签。' },
    { t: 'h2', text: '待修改' },
    { t: 'p', text: '苏婉青在 12 月 25 日前产出第二版视觉稿，林知远确认后进入切图阶段。' },
  ],
  'DOC-3003': [
    { t: 'h1', text: '改版排期说明' },
    { t: 'p', text: '本说明用于对齐官网改版各阶段的时间点与负责人。' },
    { t: 'ul' },
    { t: 'li', text: '12-20 至 12-25：视觉稿第二版与评审' },
    { t: 'li', text: '12-26 至 12-30：前端切图与内容录入' },
    { t: 'li', text: '12-31：上线前验收' },
  ],
  'DOC-3004': [
    { t: 'h1', text: '移动端改版需求清单' },
    { t: 'p', text: '目标：移动端官网与小程序在 2027 年 1 月完成改版，首屏加载控制在 2 秒以内。' },
    { t: 'ul' },
    { t: 'li', text: '首页：主视觉与核心能力改为纵向卡片' },
    { t: 'li', text: '导航：底部固定「首页 / 产品 / 案例 / 联系」' },
    { t: 'li', text: '表单：保留姓名、公司、电话三项必填' },
  ],
  'DOC-3005': [
    { t: 'h1', text: '品牌升级需求清单' },
    { t: 'p', text: '目标：云帆科技完成品牌视觉升级，统一官网、宣传册与展会物料的视觉语言。' },
    { t: 'ul' },
    { t: 'li', text: '品牌色与辅助图形确认' },
    { t: 'li', text: '官网首页与品牌页改版' },
    { t: 'li', text: '展会物料模板两套' },
  ],
};

let inserted = 0;
for (const [documentId, blocks] of Object.entries(docs)) {
  const state = buildDoc(blocks);
  const result = await pool.query(
    `insert into doc_content (document_id, ydoc, updated_at)
     values ($1, $2, now())
     on conflict (document_id) do nothing`,
    [documentId, state],
  );
  inserted += result.rowCount ?? 0;
  console.log(
    result.rowCount ? `  ✓ ${documentId} 写入初始正文（${state.length} 字节）` : `  - ${documentId} 已有正文，跳过`,
  );
}
console.log(`完成：写入 ${inserted} 份，跳过 ${Object.keys(docs).length - inserted} 份`);
await pool.end();
