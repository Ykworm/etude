/* =============================================================
   Etude 原型 · 通用组件与工具函数（window.Etude）
   -------------------------------------------------------------
   十个组件都在这一处，_components.html 里有每个的可运行示例。
   全部是纯 DOM + 字符串模板，没有依赖。概览：

     Etude.esc(s)                       HTML 转义
     Etude.el(html)                     字符串 → DOM 节点
     Etude.icon(name)                   内联 SVG 图标字符串
     Etude.toast(msg, kind)             顶部提示（'success'|'warning'|'danger'|'info'）
     Etude.badge(text, tone)            彩色标签字符串
     Etude.statusTag(value)             按业务状态自动配色的标签
     Etude.confirm(opts) → Promise      确认弹窗
     Etude.modal(opts) → {el, close}    通用弹窗（表单弹窗的底座）
     Etude.drawer(opts) → {el, close}   右侧抽屉
     Etude.tabs(mount, items) → handle  标签页
     Etude.table(mount, opts) → handle  表格（搜索、筛选、分页、行内操作）
     Etude.validateForm(root)           表单校验，返回 { ok, errors }
     Etude.clearFormErrors(root)        清除校验提示
     Etude.policyCard(mount, opts)      策略卡片（四选一 + 名单）
     Etude.rosterPicker(mount, opts)    名单选择器（部门 / 成员）
     Etude.statCard(opts)               统计卡片字符串
     Etude.trendChart(values, opts)     内联 SVG 趋势图
     Etude.sparkline(values, opts)      内联 SVG 迷你走势
     Etude.empty(opts)                  空状态字符串
     Etude.noPermission(opts)           无权限提示字符串
     Etude.hasRole(...roles)            当前身份判断
     Etude.restrictOwner(el, msg)       只给主管理员用的控件（其余身份点了提示）
     Etude.fmtNumber / fmtTokens / relativeTime / go(file)
   ============================================================= */

(function () {
  var Etude = {};

  /* ---------- 基础工具 ---------- */
  Etude.esc = function (s) {
    return String(s == null ? '' : s).replace(/[&<>"']/g, function (c) {
      return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c];
    });
  };

  Etude.el = function (html) {
    var t = document.createElement('template');
    t.innerHTML = html.trim();
    return t.content.firstElementChild;
  };

  // 页面跳转：file 相对原型根目录（如 'admin/a-13-projects.html'），自动补 ../
  Etude.go = function (file) {
    // 相对「原型根目录」跳转：优先用 layout.js 的根目录识别（部署在根路径或子路径都对）
    if (window.EtudeLayout && window.EtudeLayout.rootPrefix) {
      location.href = window.EtudeLayout.rootPrefix() + file;
      return;
    }
    var path = decodeURIComponent(location.pathname);
    var idx = path.lastIndexOf('prototype/');
    var depth = idx >= 0
      ? (path.substring(idx + 'prototype/'.length).match(/\//g) || []).length
      : (path.match(/\//g) || []).length;
    location.href = new Array(depth + 1).join('../') + file;
  };

  Etude.fmtNumber = function (n) {
    return String(n).replace(/\B(?=(\d{3})+(?!\d))/g, ',');
  };
  // 令牌数：万为单位显示，保留 1 位小数
  Etude.fmtTokens = function (n) {
    if (n == null) return '—';
    if (n < 10000) return String(n);
    return (n / 10000).toFixed(n >= 100000000 ? 0 : 1) + ' 万';
  };
  // '2026-12-23 09:41' → '今天 09:41' / '昨天 16:12' / '12-20 11:40'
  Etude.relativeTime = function (s) {
    if (!s) return '—';
    var today = (window.MOCK && window.MOCK.FIXED_TODAY) || '';
    var datePart = s.split(' ')[0], timePart = s.split(' ')[1] || '';
    if (datePart === today) return '今天 ' + timePart;
    var d = new Date(today + 'T00:00:00');
    d.setDate(d.getDate() - 1);
    var yest = d.toISOString().slice(0, 10);
    if (datePart === yest) return '昨天 ' + timePart;
    return datePart.slice(5) + ' ' + timePart;
  };

  /* ---------- 图标 ---------- */
  var P = 'fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round"';
  function svg(inner, size) { return '<svg width="' + (size || 16) + '" height="' + (size || 16) + '" viewBox="0 0 16 16" ' + P + '>' + inner + '</svg>'; }
  var ICONS = {
    search: function (s) { return svg('<circle cx="7" cy="7" r="4.2"/><path d="M10.2 10.2L14 14"/>', s); },
    plus: function (s) { return svg('<path d="M8 3v10M3 8h10"/>', s); },
    close: function (s) { return svg('<path d="M4 4l8 8M12 4l-8 8"/>', s); },
    check: function (s) { return svg('<path d="M3 8.5l3.5 3.5L13 5"/>', s); },
    warn: function (s) { return svg('<path d="M8 2L1.5 13.5h13L8 2z"/><path d="M8 6.5v3.5M8 12.2v.1"/>', s); },
    lock: function (s) { return svg('<rect x="3.5" y="7" width="9" height="6.5" rx="1.5"/><path d="M5.5 7V5a2.5 2.5 0 0 1 5 0v2"/>', s); },
    info: function (s) { return svg('<circle cx="8" cy="8" r="6.2"/><path d="M8 7.5v3.5M8 5v.1"/>', s); },
    ban: function (s) { return svg('<circle cx="8" cy="8" r="6"/><path d="M4 4l8 8"/>', s); },
    refresh: function (s) { return svg('<path d="M13 8a5 5 0 1 1-1.5-3.5M13 2.5V5h-2.5"/>', s); },
    download: function (s) { return svg('<path d="M8 2.5v7M5 7l3 3 3-3M3 12.5h10"/>', s); },
    upload: function (s) { return svg('<path d="M8 9.5v-7M5 5l3-3 3 3M3 12.5h10"/>', s); },
    doc: function (s) { return svg('<path d="M4 2h5.5L13 5.5V14H4V2z"/><path d="M9.5 2v3.5H13"/>', s); },
    folder: function (s) { return svg('<path d="M2 4.5A1.5 1.5 0 0 1 3.5 3h3l1.5 2h4.5A1.5 1.5 0 0 1 14 6.5v6A1.5 1.5 0 0 1 12.5 14h-9A1.5 1.5 0 0 1 2 12.5v-8z"/>', s); },
    user: function (s) { return svg('<circle cx="8" cy="5.5" r="2.5"/><path d="M2.5 13.5c.8-2.6 3-4 5.5-4s4.7 1.4 5.5 4"/>', s); },
    users: function (s) { return svg('<circle cx="6" cy="5.5" r="2.3"/><path d="M1.5 13.5c.7-2.4 2.6-3.7 4.5-3.7s3.8 1.3 4.5 3.7"/><path d="M10.5 3.4a2.3 2.3 0 0 1 0 4.2M11.5 9.9c1.5.4 2.7 1.6 3 3.6"/>', s); },
    key: function (s) { return svg('<circle cx="5.5" cy="10.5" r="3"/><path d="M7.5 8.5L13 3M11 3h2v2M10.5 5.5l1.5 1.5"/>', s); },
    task: function (s) { return svg('<path d="M3 3.5h7M3 8h10M3 12.5h7"/><circle cx="13" cy="3.5" r="1"/>', s); },
    arrow: function (s) { return svg('<path d="M3 8h9M9 4.5L12.5 8 9 11.5"/>', s); },
    edit: function (s) { return svg('<path d="M11.5 2.5l2 2L6 12l-3 .8.8-3 7.7-7.3z"/>', s); },
    chart: function (s) { return svg('<path d="M2.5 2.5v11h11"/><path d="M5 10.5l3-3.5 2.5 2L13.5 5"/>', s); },
    list: function (s) { return svg('<path d="M5 4h9M5 8h9M5 12h9"/><circle cx="2.3" cy="4" r="0.9" fill="currentColor" stroke="none"/><circle cx="2.3" cy="8" r="0.9" fill="currentColor" stroke="none"/><circle cx="2.3" cy="12" r="0.9" fill="currentColor" stroke="none"/>', s); },
    settings: function (s) { return svg('<circle cx="8" cy="8" r="2.2"/><path d="M8 1.8l1 2 2.2-.6 1.6 1.6-.6 2.2 2 1-2 1 .6 2.2-1.6 1.6-2.2-.6-1 2-1-2-2.2.6-1.6-1.6.6-2.2-2-1 2-1-.6-2.2L4.8 3.2 7 3.8l1-2z"/>', s); },
    shield: function (s) { return svg('<path d="M8 1.8l5 1.8v4.2c0 3.2-2 5.6-5 6.9-3-1.3-5-3.7-5-6.9V3.6L8 1.8z"/><path d="M5.8 8l1.6 1.6L10.5 6.4"/>', s); },
    log: function (s) { return svg('<path d="M3.5 2h9v12h-9z"/><path d="M5.5 5h5M5.5 8h5M5.5 11h3"/>', s); },
    home: function (s) { return svg('<path d="M2.5 7.5L8 2.5l5.5 5v6h-4v-3.5h-3V13.5h-4v-6z"/>', s); },
    book: function (s) { return svg('<path d="M2.5 3.5A1.5 1.5 0 0 1 4 2h4v11.5H4a1.5 1.5 0 0 0-1.5 1.5v-11z"/><path d="M13.5 3.5A1.5 1.5 0 0 0 12 2H8M13.5 3.5v11.5a1.5 1.5 0 0 0-1.5-1.5"/>', s); },
    spark: function (s) { return svg('<path d="M8 1.5l1.4 4.1L13.5 7l-4.1 1.4L8 12.5 6.6 8.4 2.5 7l4.1-1.4L8 1.5z"/>', s); },
    robot: function (s) { return svg('<rect x="3" y="5" width="10" height="7" rx="1.5"/><path d="M8 2.5V5M1.5 8h1.5M13 8h1.5"/><circle cx="6" cy="8.5" r="0.8" fill="currentColor" stroke="none"/><circle cx="10" cy="8.5" r="0.8" fill="currentColor" stroke="none"/>', s); },
    inbox: function (s) { return svg('<path d="M2 9l2-6h8l2 6v3.5a1.5 1.5 0 0 1-1.5 1.5h-9A1.5 1.5 0 0 1 2 12.5V9z"/><path d="M2 9h3.5a2.5 2.5 0 0 0 5 0H14"/>', s); },
    enterprise: function (s) { return svg('<path d="M3 13.5V4l5-2v11.5M8 6.5l5 1.5v5.5M2 13.5h12"/><path d="M5 6.5h1M5 9h1M10.5 10h1"/>', s); },
    play: function (s) { return svg('<path d="M5 3.5l7.5 4.5L5 12.5v-9z"/>', s); }
  };
  Etude.icon = function (name, size) {
    var f = ICONS[name];
    return f ? f(size || 16) : '';
  };

  /* ---------- Toast ---------- */
  Etude.toast = function (msg, kind) {
    var wrap = document.querySelector('.toast-wrap');
    if (!wrap) {
      wrap = document.createElement('div');
      wrap.className = 'toast-wrap';
      document.body.appendChild(wrap);
    }
    var t = document.createElement('div');
    t.className = 'toast ' + (kind || '');
    var ic = kind === 'success' ? 'check' : kind === 'warning' ? 'warn' : kind === 'danger' ? 'ban' : 'info';
    t.innerHTML = Etude.icon(ic, 14) + '<span>' + Etude.esc(msg) + '</span>';
    wrap.appendChild(t);
    setTimeout(function () {
      t.style.transition = 'opacity .3s';
      t.style.opacity = '0';
      setTimeout(function () { t.remove(); }, 320);
    }, 2600);
  };

  /* ---------- 标签 ---------- */
  Etude.badge = function (text, tone, withDot) {
    return '<span class="badge ' + (tone || 'neutral') + '">' + (withDot === false ? '' : '<span class="dot"></span>') + Etude.esc(text) + '</span>';
  };

  // 业务状态 → 配色（成员状态、虚拟 Key、任务、企业、同步结果等）
  Etude.STATUS_TONE = {
    '正常': 'success', '停用中': 'warning', '已停用': 'neutral', '刚开通': 'info',
    '已开通': 'success', '已启用': 'success',
    '启动中': 'info', '运行中': 'primary', '完成': 'success', '失败': 'danger', '待确认': 'warning',
    '进行中': 'primary', '已归档': 'neutral',
    '成功': 'success', '部分失败': 'warning',
    '允许': 'success', '需确认': 'warning', '禁止': 'danger',
    '允许所有成员': 'success', '仅名单内可用': 'info', '名单外可用': 'warning', '禁止所有成员': 'danger',
    'all': 'success', 'whitelist': 'info', 'blacklist': 'warning', 'none': 'danger',
    '负责人': 'primary', '成员': 'info', '只读': 'neutral',
    'owner': 'primary', 'deputy': 'info', 'member': 'neutral',
    '主管理员': 'primary', '副管理员': 'info', '普通成员': 'neutral'
  };
  Etude.statusTag = function (value) {
    var tone = Etude.STATUS_TONE[value] || 'neutral';
    return Etude.badge(value, tone);
  };

  // 文档类型徽标（文档一律在线；类型只用于展示，能不能在线编辑由编辑器支持范围决定）
  Etude.DOC_TYPE_LABEL = { rich: '在线文档', docx: 'DOCX', xlsx: 'XLSX', pptx: 'PPTX' };
  Etude.docTypeBadge = function (doc) {
    var type = (doc && doc.docType) || 'rich';
    var label = Etude.DOC_TYPE_LABEL[type] || '在线文档';
    return Etude.badge(label, type === 'rich' ? 'info' : 'neutral', false);
  };

  /* ---------- 弹窗 ---------- */
  function overlayEl(onClose) {
    var ov = document.createElement('div');
    ov.className = 'overlay';
    ov.addEventListener('click', function (e) { if (e.target === ov) close(); });
    function close() { onClose && onClose(); }
    ov._close = close;
    return ov;
  }
  function escHandler(root, onClose) {
    function onKey(e) { if (e.key === 'Escape') { onClose && onClose(); } }
    document.addEventListener('keydown', onKey);
    root._removeKey = function () { document.removeEventListener('keydown', onKey); };
  }
  function closeBtn() {
    return '<button class="icon-btn" data-close title="关闭">' + Etude.icon('close', 14) + '</button>';
  }

  // 确认弹窗：Etude.confirm({...}).then(function(ok){...})
  Etude.confirm = function (opts) {
    opts = opts || {};
    return new Promise(function (resolve) {
      var ov = overlayEl(function () { finish(false); });
      var tone = opts.tone || (opts.danger ? 'danger' : 'warn');
      var ic = tone === 'danger' ? 'ban' : tone === 'info' ? 'info' : 'warn';
      ov.innerHTML =
        '<div class="modal" style="width:' + (opts.width || 440) + 'px">' +
          '<div class="modal-body" style="padding:20px 20px 4px">' +
            '<div class="modal-confirm-body">' +
              '<div class="modal-confirm-icon ' + tone + '">' + Etude.icon(ic, 18) + '</div>' +
              '<div><div class="modal-title" style="margin-bottom:4px">' + Etude.esc(opts.title || '确认操作') + '</div>' +
              '<div class="modal-confirm-text">' + Etude.esc(opts.message || '') +
              (opts.sub ? '<div class="sub">' + Etude.esc(opts.sub) + '</div>' : '') + '</div></div>' +
            '</div>' +
          '</div>' +
          '<div class="modal-foot">' +
            '<button class="btn" data-cancel>取消</button>' +
            '<button class="btn ' + (tone === 'danger' ? 'btn-danger' : 'btn-primary') + '" data-ok>' + Etude.esc(opts.confirmText || '确认') + '</button>' +
          '</div>' +
        '</div>';
      document.body.appendChild(ov);
      escHandler(ov, function () { finish(false); });
      ov.querySelector('[data-cancel]').addEventListener('click', function () { finish(false); });
      ov.querySelector('[data-ok]').addEventListener('click', function () { finish(true); });
      function finish(ok) {
        if (ov._done) return;
        ov._done = true;
        ov._removeKey && ov._removeKey();
        ov.remove();
        resolve(ok);
      }
      ov._close = function () { finish(false); };
    });
  };

  // 通用弹窗：content / footer 传节点或 HTML 字符串
  Etude.modal = function (opts) {
    opts = opts || {};
    var ov = overlayEl(function () { api.close(); });
    ov.innerHTML =
      '<div class="modal" style="width:' + (opts.width || 520) + 'px">' +
        '<div class="modal-head"><div class="modal-title">' + Etude.esc(opts.title || '') + '</div>' + closeBtn() + '</div>' +
        '<div class="modal-body"></div>' +
        (opts.footer === null ? '' : '<div class="modal-foot"></div>') +
      '</div>';
    var body = ov.querySelector('.modal-body');
    if (typeof opts.content === 'string') body.innerHTML = opts.content;
    else if (opts.content) body.appendChild(opts.content);
    var foot = ov.querySelector('.modal-foot');
    if (foot) {
      if (!foot.querySelector('button')) {
        foot.innerHTML = '<button class="btn" data-cancel>取消</button><button class="btn btn-primary" data-ok>' + Etude.esc(opts.confirmText || '确定') + '</button>';
      }
      var cancel = foot.querySelector('[data-cancel]');
      if (cancel) cancel.addEventListener('click', function () { api.close(); });
    }
    ov.querySelectorAll('[data-close]').forEach(function (b) { b.addEventListener('click', function () { api.close(); }); });
    document.body.appendChild(ov);
    escHandler(ov, function () { api.close(); });
    var api = {
      el: ov,
      body: body,
      foot: foot,
      close: function () {
        if (ov._done) return;
        ov._done = true;
        ov._removeKey && ov._removeKey();
        ov.remove();
        opts.onClose && opts.onClose();
      }
    };
    return api;
  };

  /* ---------- 抽屉 ---------- */
  Etude.drawer = function (opts) {
    opts = opts || {};
    var ov = document.createElement('div');
    ov.className = 'drawer-overlay';
    // 只有点在遮罩本身才关闭：抽屉内部的点击会冒泡到遮罩，不能因此把抽屉关掉
    ov.addEventListener('click', function (e) { if (e.target === ov) api.close(); });
    var dr = document.createElement('div');
    dr.className = 'drawer';
    dr.style.width = (opts.width || 480) + 'px';
    dr.innerHTML =
      '<div class="drawer-head"><div class="drawer-title">' + Etude.esc(opts.title || '') + '</div>' + closeBtn() + '</div>' +
      '<div class="drawer-body"></div>' +
      (opts.footer ? '<div class="drawer-foot"></div>' : '');
    var body = dr.querySelector('.drawer-body');
    if (typeof opts.content === 'string') body.innerHTML = opts.content;
    else if (opts.content) body.appendChild(opts.content);
    if (opts.footer) {
      var foot = dr.querySelector('.drawer-foot');
      if (typeof opts.footer === 'string') foot.innerHTML = opts.footer;
      else foot.appendChild(opts.footer);
    }
    dr.querySelectorAll('[data-close]').forEach(function (b) { b.addEventListener('click', function () { api.close(); }); });
    ov.appendChild(dr);
    document.body.appendChild(ov);
    escHandler(document.body, function () { api.close(); });
    var api = {
      el: dr,
      overlay: ov,
      close: function () {
        if (ov._done) return;
        ov._done = true;
        ov._removeKey && ov._removeKey();
        ov.remove();
        opts.onClose && opts.onClose();
      }
    };
    return api;
  };

  /* ---------- 标签页 ---------- */
  // items: [{ key, label, render(el) }]；返回 { setActive(key), activeKey }
  Etude.tabs = function (mount, items, opts) {
    opts = opts || {};
    var bar = document.createElement('div');
    bar.className = 'tabs-bar';
    var bodyEl = document.createElement('div');
    bodyEl.className = 'tabs-body';
    var active = opts.initial || (items[0] && items[0].key);
    items.forEach(function (it) {
      var b = document.createElement('button');
      b.className = 'tab';
      b.setAttribute('data-key', it.key);
      b.textContent = it.label;
      b.addEventListener('click', function () { api.setActive(it.key); });
      bar.appendChild(b);
    });
    mount.innerHTML = '';
    mount.appendChild(bar);
    mount.appendChild(bodyEl);
    var api = {
      el: mount,
      body: bodyEl,
      get activeKey() { return active; },
      setActive: function (key) {
        active = key;
        bar.querySelectorAll('.tab').forEach(function (t) { t.classList.toggle('is-active', t.getAttribute('data-key') === key); });
        var it = items.filter(function (x) { return x.key === key; })[0];
        bodyEl.innerHTML = '';
        if (it && it.render) it.render(bodyEl);
        opts.onChange && opts.onChange(key);
      }
    };
    api.setActive(active);
    return api;
  };

  /* ---------- 表格（搜索、筛选、分页、行内操作） ---------- */
  // opts = {
  //   columns: [{ key, title, width?, align?, render?(row) , titleHtml? }],
  //   data: [...],
  //   search?: { placeholder, keys: ['name','account'] },
  //   filters?: [{ key, label, options: [{value,label}] }],   // 精确匹配 row[key]
  //   pageSize?: 10,
  //   empty?: html 字符串（默认用 Etude.empty）
  //   onRowClick?: (row) => void
  // }
  // 返回 { el, update(data), getFiltered(), params() }
  Etude.table = function (mount, opts) {
    var columns = opts.columns || [];
    var data = (opts.data || []).slice();
    var pageSize = opts.pageSize || 10;
    var state = { q: '', page: 1, filters: {} };

    mount.innerHTML = '';
    var toolbar = document.createElement('div');
    toolbar.className = 'tbl-toolbar';
    var wrap = document.createElement('div');
    var footer = document.createElement('div');
    footer.className = 'tbl-footer';
    mount.appendChild(toolbar);
    mount.appendChild(wrap);
    mount.appendChild(footer);

    // 工具栏：搜索 + 筛选 + 右侧插槽
    var toolsSlot = document.createElement('div');
    toolsSlot.className = 'tbl-tools';
    if (opts.search && opts.search.keys) {
      var s = document.createElement('div');
      s.className = 'tbl-search';
      s.innerHTML = '<span class="tbl-search-icon">' + Etude.icon('search', 14) + '</span>';
      var input = document.createElement('input');
      input.type = 'text';
      input.placeholder = opts.search.placeholder || '搜索';
      s.appendChild(input);
      toolbar.appendChild(s);
      input.addEventListener('input', function () { state.q = input.value.trim(); state.page = 1; render(); });
    }
    (opts.filters || []).forEach(function (f) {
      var lab = document.createElement('label');
      lab.className = 'tbl-filter';
      lab.innerHTML = '<span>' + Etude.esc(f.label) + '</span>';
      var sel = document.createElement('select');
      sel.innerHTML = '<option value="">全部</option>' + f.options.map(function (o) {
        return '<option value="' + Etude.esc(o.value) + '">' + Etude.esc(o.label) + '</option>';
      }).join('');
      sel.addEventListener('change', function () { state.filters[f.key] = sel.value; state.page = 1; render(); });
      lab.appendChild(sel);
      toolbar.appendChild(lab);
      state.filters[f.key] = '';
    });
    toolbar.appendChild(toolsSlot);

    function filtered() {
      return data.filter(function (row) {
        for (var k in state.filters) {
          if (state.filters[k] && String(row[k]) !== state.filters[k]) return false;
        }
        if (state.q && opts.search && opts.search.keys) {
          var hit = opts.search.keys.some(function (key) {
            return String(row[key] == null ? '' : row[key]).indexOf(state.q) !== -1;
          });
          if (!hit) return false;
        }
        return true;
      });
    }

    function render() {
      var rows = filtered();
      var pages = Math.max(1, Math.ceil(rows.length / pageSize));
      if (state.page > pages) state.page = pages;
      var slice = rows.slice((state.page - 1) * pageSize, state.page * pageSize);

      var html = '<div class="tbl-wrap"><table class="tbl"><thead><tr>';
      columns.forEach(function (c) {
        html += '<th' + (c.width ? ' style="width:' + c.width + '"' : '') + (c.align ? ' style="text-align:' + c.align + '"' : '') + '>' + (c.titleHtml || Etude.esc(c.title)) + '</th>';
      });
      html += '</tr></thead><tbody>';
      if (!slice.length) {
        html += '<tr><td colspan="' + columns.length + '">' + (opts.empty || Etude.empty({ title: '没有匹配的记录', description: '换一个关键词或清空筛选试试' })) + '</td></tr>';
      }
      slice.forEach(function (row) {
        html += '<tr' + (opts.onRowClick ? ' class="is-clickable" data-row-id="' + Etude.esc(row.id || '') + '"' : '') + '>';
        columns.forEach(function (c) {
          var content = c.render ? c.render(row) : Etude.esc(row[c.key]);
          html += '<td' + (c.align ? ' style="text-align:' + c.align + '"' : '') + '>' + content + '</td>';
        });
        html += '</tr>';
      });
      html += '</tbody></table></div>';
      wrap.innerHTML = html;

      footer.innerHTML = '<span>共 ' + rows.length + ' 条' + (rows.length !== data.length ? '（全部 ' + data.length + ' 条）' : '') + '</span>';
      if (pages > 1 || rows.length > pageSize) {
        var pager = '<div class="pager">';
        pager += '<button data-pg="prev"' + (state.page === 1 ? ' disabled' : '') + '>上一页</button>';
        for (var p = 1; p <= pages; p++) {
          pager += '<button data-pg="' + p + '" class="' + (p === state.page ? 'is-current' : '') + '">' + p + '</button>';
        }
        pager += '<button data-pg="next"' + (state.page === pages ? ' disabled' : '') + '>下一页</button></div>';
        footer.innerHTML += pager;
      }
      footer.querySelectorAll('[data-pg]').forEach(function (b) {
        b.addEventListener('click', function () {
          var v = b.getAttribute('data-pg');
          var rowsNow = filtered();
          var pagesNow = Math.max(1, Math.ceil(rowsNow.length / pageSize));
          if (v === 'prev') state.page = Math.max(1, state.page - 1);
          else if (v === 'next') state.page = Math.min(pagesNow, state.page + 1);
          else state.page = parseInt(v, 10);
          render();
        });
      });
      if (opts.onRowClick) {
        wrap.querySelectorAll('tr.is-clickable').forEach(function (tr) {
          tr.addEventListener('click', function (e) {
            if (e.target.closest('button, a, select, input')) return;
            var id = tr.getAttribute('data-row-id');
            var row = data.filter(function (r) { return String(r.id) === id; })[0];
            if (row) opts.onRowClick(row);
          });
        });
      }
    }

    render();
    return {
      el: mount,
      toolsSlot: toolsSlot,
      update: function (newData) { data = (newData || []).slice(); state.page = 1; render(); },
      getFiltered: filtered,
      params: function () { return JSON.parse(JSON.stringify(state)); }
    };
  };

  /* ---------- 表单校验 ----------
     结构约定：
     <div class="form-item">
       <label class="form-label">姓名 <span class="req">*</span></label>
       <input class="form-input" name="name" data-required data-label="姓名">
       <div class="form-error"></div>
     </div>
     规则：data-required 非空；data-type="email" 邮箱格式；
          data-minlen="n" 最短长度；data-pattern="..." 正则。
     校验失败时给 .form-item 加 .is-error 并写 .form-error 文案。 */
  Etude.validateForm = function (root) {
    var errors = [];
    root.querySelectorAll('[data-required], [data-type], [data-minlen], [data-pattern]').forEach(function (input) {
      var item = input.closest('.form-item');
      var label = input.getAttribute('data-label') || (item ? (item.querySelector('.form-label') || {}).textContent : '') || '这一项';
      label = label.replace('*', '').trim();
      var v = (input.value || '').trim();
      var msg = '';
      if (input.hasAttribute('data-required') && !v) msg = label + '不能为空';
      else if (v && input.getAttribute('data-type') === 'email' && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(v)) msg = '邮箱格式不对';
      else if (v && input.getAttribute('data-minlen') && v.length < parseInt(input.getAttribute('data-minlen'), 10)) msg = label + '至少 ' + input.getAttribute('data-minlen') + ' 个字符';
      else if (v && input.getAttribute('data-pattern')) {
        try { if (!new RegExp(input.getAttribute('data-pattern')).test(v)) msg = label + '格式不对'; } catch (e) { /* 忽略 */ }
      }
      if (item) {
        item.classList.toggle('is-error', !!msg);
        var err = item.querySelector('.form-error');
        if (err) err.textContent = msg;
      }
      if (msg) errors.push({ name: input.name || label, message: msg });
    });
    return { ok: errors.length === 0, errors: errors };
  };
  Etude.clearFormErrors = function (root) {
    root.querySelectorAll('.form-item.is-error').forEach(function (i) { i.classList.remove('is-error'); });
    root.querySelectorAll('.form-error').forEach(function (e) { e.textContent = ''; });
  };

  /* ---------- 名单选择器（部门 / 成员） ----------
     opts = { departments, members, value: { departments: [], members: [] }, onChange }
     members 里用 deptId 分组展示。返回 { el, get value(), set value(v) } */
  Etude.rosterPicker = function (mount, opts) {
    var departments = opts.departments || [];
    var members = (opts.members || []).filter(function (m) { return m.status !== '已停用'; });
    var value = {
      departments: ((opts.value || {}).departments || []).slice(),
      members: ((opts.value || {}).members || []).slice()
    };
    var q = '';

    mount.innerHTML =
      '<div class="roster">' +
        '<div class="roster-pane">' +
          '<div class="roster-pane-head"><span>待选择（部门或成员）</span><span class="roster-count"></span></div>' +
          '<div class="roster-search"><input type="text" placeholder="搜索部门 / 成员"></div>' +
          '<div class="roster-list"></div>' +
        '</div>' +
        '<div class="roster-pane">' +
          '<div class="roster-pane-head"><span>已选择</span><span class="roster-chosen-count"></span></div>' +
          '<div class="roster-chosen"></div>' +
        '</div>' +
      '</div>';

    var searchInput = mount.querySelector('.roster-search input');
    searchInput.addEventListener('input', function () { q = searchInput.value.trim(); renderList(); });

    function label(id) {
      var d = departments.filter(function (x) { return x.id === id; })[0];
      if (d) return { name: d.name, sub: '部门' };
      var m = members.filter(function (x) { return x.id === id; })[0];
      if (m) return { name: m.name, sub: m.account || '' };
      return { name: id, sub: '' };
    }

    function renderList() {
      var list = mount.querySelector('.roster-list');
      var html = '';
      var deptCount = 0, memberCount = 0;
      departments.forEach(function (d) {
        if (q && d.name.indexOf(q) === -1) return;
        deptCount++;
        var picked = value.departments.indexOf(d.id) !== -1;
        html += '<label class="roster-item' + (picked ? ' is-picked' : '') + '" data-id="' + d.id + '"><input type="checkbox" data-kind="department"' + (picked ? ' checked disabled' : '') + '>' + Etude.icon('folder', 14) + '<span>' + Etude.esc(d.name) + '</span><span class="roster-item-sub">部门</span></label>';
      });
      departments.forEach(function (d) {
        var inDept = members.filter(function (m) { return m.deptId === d.id && (!q || m.name.indexOf(q) !== -1 || (m.account || '').indexOf(q) !== -1); });
        if (inDept.length) {
          html += '<div class="roster-group-label">' + Etude.esc(d.name) + '</div>';
          inDept.forEach(function (m) {
            memberCount++;
            var picked = value.members.indexOf(m.id) !== -1;
            html += '<label class="roster-item' + (picked ? ' is-picked' : '') + '" data-id="' + m.id + '"><input type="checkbox" data-kind="member"' + (picked ? ' checked disabled' : '') + '>' + Etude.icon('user', 14) + '<span>' + Etude.esc(m.name) + '</span><span class="roster-item-sub">' + Etude.esc(m.account || '') + '</span></label>';
          });
        }
      });
      if (!deptCount && !memberCount) html = '<div class="roster-empty">没有匹配的部门或成员</div>';
      list.innerHTML = html;
      mount.querySelector('.roster-count').textContent = deptCount + ' 个部门 · ' + memberCount + ' 名成员';
      list.querySelectorAll('input[type="checkbox"]').forEach(function (cb) {
        cb.addEventListener('change', function () {
          var id = cb.closest('.roster-item').getAttribute('data-id');
          var kind = cb.getAttribute('data-kind') === 'department' ? 'departments' : 'members';
          if (cb.checked && value[kind].indexOf(id) === -1) value[kind].push(id);
          renderList();
          renderChosen();
          opts.onChange && opts.onChange(JSON.parse(JSON.stringify(value)));
        });
      });
    }

    function renderChosen() {
      var box = mount.querySelector('.roster-chosen');
      var total = value.departments.length + value.members.length;
      mount.querySelector('.roster-chosen-count').textContent = '已选 ' + total + ' 项';
      if (!total) { box.innerHTML = '<div class="roster-empty">从左侧选择部门或成员</div>'; return; }
      var html = '';
      value.departments.forEach(function (id) {
        var l = label(id);
        html += '<span class="chip dept">' + Etude.icon('folder', 12) + Etude.esc(l.name) + '<span class="chip-x" data-kind="departments" data-id="' + id + '">' + Etude.icon('close', 11) + '</span></span>';
      });
      value.members.forEach(function (id) {
        var l = label(id);
        html += '<span class="chip">' + Etude.icon('user', 12) + Etude.esc(l.name) + '<span class="chip-x" data-kind="members" data-id="' + id + '">' + Etude.icon('close', 11) + '</span></span>';
      });
      if (total > 1) html += '<span class="chip neutral" style="border-style:dashed;background:transparent;color:var(--c-text-3)" data-clear>清空</span>';
      box.innerHTML = html;
      box.querySelectorAll('.chip-x').forEach(function (x) {
        x.addEventListener('click', function () {
          var kind = x.getAttribute('data-kind'), id = x.getAttribute('data-id');
          value[kind] = value[kind].filter(function (v) { return v !== id; });
          renderList(); renderChosen();
          opts.onChange && opts.onChange(JSON.parse(JSON.stringify(value)));
        });
      });
      var clear = box.querySelector('[data-clear]');
      if (clear) clear.addEventListener('click', function () {
        value.departments = []; value.members = [];
        renderList(); renderChosen();
        opts.onChange && opts.onChange(JSON.parse(JSON.stringify(value)));
      });
    }

    renderList(); renderChosen();
    return {
      el: mount,
      get value() { return JSON.parse(JSON.stringify(value)); },
      set value(v) {
        value = { departments: ((v || {}).departments || []).slice(), members: ((v || {}).members || []).slice() };
        renderList(); renderChosen();
      }
    };
  };

  /* ---------- 策略卡片（四选一，功能开关用） ----------
     opts = { value: 'all'|'whitelist'|'blacklist'|'none',
              roster: { departments, members, value }（配了才显示名单区）,
              onChange(value, rosterValue) }
     四种取值：all 允许所有成员 / whitelist 仅名单内可用 /
              blacklist 名单外可用 / none 禁止所有成员 */
  var POLICY_OPTIONS = [
    { v: 'all', label: '允许所有成员', desc: '企业内全部成员可用' },
    { v: 'whitelist', label: '仅名单内可用', desc: '只有名单里的部门和成员可用' },
    { v: 'blacklist', label: '名单外可用', desc: '名单之外的人可用，名单内禁用' },
    { v: 'none', label: '禁止所有成员', desc: '企业内全部成员不可用' }
  ];
  Etude.policyCard = function (mount, opts) {
    opts = opts || {};
    var value = opts.value || 'none';
    var rosterHandle = null;

    mount.innerHTML =
      '<div class="policy-opts">' +
        POLICY_OPTIONS.map(function (o) {
          return '<div class="policy-opt" data-v="' + o.v + '">' +
            '<div class="policy-opt-title"><span class="radio"></span>' + o.label + '</div>' +
            '<div class="policy-opt-desc">' + o.desc + '</div></div>';
        }).join('') +
      '</div>' +
      '<div class="policy-roster" style="display:none">' +
        '<div class="policy-roster-tip">选择名单：选部门默认包含部门下所有成员；也可以直接选成员。</div>' +
        '<div class="policy-roster-mount"></div>' +
      '</div>';

    var rosterBox = mount.querySelector('.policy-roster');
    var rosterMount = mount.querySelector('.policy-roster-mount');

    function syncRoster() {
      var needRoster = (value === 'whitelist' || value === 'blacklist') && opts.roster;
      rosterBox.style.display = needRoster ? 'block' : 'none';
      if (needRoster && !rosterHandle) {
        rosterHandle = Etude.rosterPicker(rosterMount, {
          departments: opts.roster.departments,
          members: opts.roster.members,
          value: opts.roster.value,
          onChange: function (v) { opts.onChange && opts.onChange(value, v); }
        });
      }
    }

    function apply() {
      mount.querySelectorAll('.policy-opt').forEach(function (el) {
        el.classList.toggle('is-active', el.getAttribute('data-v') === value);
      });
      syncRoster();
    }

    mount.querySelectorAll('.policy-opt').forEach(function (el) {
      el.addEventListener('click', function () {
        value = el.getAttribute('data-v');
        apply();
        opts.onChange && opts.onChange(value, rosterHandle ? rosterHandle.value : (opts.roster || {}).value);
      });
    });
    apply();

    return {
      el: mount,
      get value() { return value; },
      set value(v) { value = v; apply(); },
      get rosterValue() { return rosterHandle ? rosterHandle.value : (opts.roster || {}).value; },
      set rosterValue(v) { if (rosterHandle) rosterHandle.value = v; }
    };
  };

  /* ---------- 统计卡片 / 趋势图 ---------- */
  // Etude.statCard({ label, value, unit, hint, hintTone }) → HTML 字符串
  Etude.statCard = function (o) {
    return '<div class="stat-card">' +
      '<div class="stat-label">' + Etude.esc(o.label) + '</div>' +
      '<div class="stat-value">' + Etude.esc(o.value) + (o.unit ? '<span class="unit">' + Etude.esc(o.unit) + '</span>' : '') + '</div>' +
      (o.hint ? '<div class="stat-hint' + (o.hintTone ? ' ' + o.hintTone : '') + '">' + o.hint + '</div>' : '') +
      '</div>';
  };

  // 迷你走势：Etude.sparkline([1,2,3], { width, height, color })
  Etude.sparkline = function (values, o) {
    o = o || {};
    var w = o.width || 120, h = o.height || 36;
    var vs = values.length ? values : [0, 0];
    var max = Math.max.apply(null, vs), min = Math.min.apply(null, vs);
    var span = max - min || 1;
    var step = w / (vs.length - 1 || 1);
    var pts = vs.map(function (v, i) {
      return (i * step).toFixed(1) + ',' + (h - 3 - ((v - min) / span) * (h - 6)).toFixed(1);
    });
    var color = o.color || 'var(--c-primary)';
    return '<svg width="' + w + '" height="' + h + '" viewBox="0 0 ' + w + ' ' + h + '">' +
      '<polyline points="' + pts.join(' ') + '" fill="none" stroke="' + color + '" stroke-width="1.6" stroke-linejoin="round"/>' +
      '</svg>';
  };

  // 趋势图：Etude.trendChart([30 个值], { width, height, color, labels, unit })
  // 带横向网格、面积填充、首尾与最大值标注。
  Etude.trendChart = function (values, o) {
    o = o || {};
    var w = o.width || 720, h = o.height || 200;
    var padL = 44, padR = 14, padT = 14, padB = 26;
    var vs = values && values.length ? values : [0];
    var max = Math.max.apply(null, vs);
    max = max === 0 ? 4 : max * 1.15;
    var iw = w - padL - padR, ih = h - padT - padB;
    var step = iw / (vs.length - 1 || 1);
    function x(i) { return padL + i * step; }
    function y(v) { return padT + ih - (v / max) * ih; }
    var color = o.color || 'var(--c-primary)';
    var grid = '', yLabels = '';
    var rows = 4;
    for (var g = 0; g <= rows; g++) {
      var gy = padT + (ih / rows) * g;
      var gv = Math.round(max * (1 - g / rows));
      grid += '<line x1="' + padL + '" y1="' + gy + '" x2="' + (w - padR) + '" y2="' + gy + '" stroke="var(--c-border-2)" stroke-width="1"/>';
      yLabels += '<text x="' + (padL - 6) + '" y="' + (gy + 4) + '" text-anchor="end" font-size="10" fill="var(--c-text-3)">' + (o.yFormat ? o.yFormat(gv) : gv) + '</text>';
    }
    var pts = vs.map(function (v, i) { return x(i).toFixed(1) + ',' + y(v).toFixed(1); });
    var area = pts.length ? 'M' + pts[0] + ' L' + pts.join(' L') + ' L' + x(vs.length - 1).toFixed(1) + ',' + (padT + ih) + ' L' + padL + ',' + (padT + ih) + ' Z' : '';
    var line = pts.length ? '<polyline points="' + pts.join(' ') + '" fill="none" stroke="' + color + '" stroke-width="2" stroke-linejoin="round" stroke-linecap="round"/>' : '';
    // 最大值与末值标点
    var maxIdx = vs.indexOf(Math.max.apply(null, vs));
    var lastIdx = vs.length - 1;
    var dots =
      '<circle cx="' + x(maxIdx) + '" cy="' + y(vs[maxIdx]) + '" r="3.5" fill="' + color + '"/>' +
      '<circle cx="' + x(lastIdx) + '" cy="' + y(vs[lastIdx]) + '" r="3.5" fill="var(--c-card)" stroke="' + color + '" stroke-width="2"/>';
    var labels = '';
    if (o.labels && o.labels.length === vs.length) {
      [0, Math.floor((vs.length - 1) / 2), vs.length - 1].forEach(function (i) {
        labels += '<text x="' + x(i) + '" y="' + (h - 8) + '" text-anchor="' + (i === 0 ? 'start' : i === vs.length - 1 ? 'end' : 'middle') + '" font-size="10" fill="var(--c-text-3)">' + Etude.esc(o.labels[i]) + '</text>';
      });
    }
    return '<svg width="' + w + '" height="' + h + '" viewBox="0 0 ' + w + ' ' + h + '" style="max-width:100%">' +
      grid + yLabels +
      '<path d="' + area + '" fill="' + color + '" opacity="0.08"/>' +
      line + dots + labels +
      '</svg>';
  };

  /* ---------- 空状态 / 无权限 ---------- */
  Etude.empty = function (o) {
    o = o || {};
    return '<div class="empty">' +
      '<div class="empty-icon">' + Etude.icon(o.icon || 'inbox', 36) + '</div>' +
      '<div class="empty-title">' + Etude.esc(o.title || '暂无数据') + '</div>' +
      (o.description ? '<div class="empty-desc">' + Etude.esc(o.description) + '</div>' : '') +
      (o.actionText ? '<button class="btn btn-primary" data-empty-action>' + Etude.esc(o.actionText) + '</button>' : '') +
      '</div>';
  };

  Etude.noPermission = function (o) {
    o = o || {};
    return '<div class="noperm">' +
      Etude.icon('lock', 30) +
      '<div class="noperm-title">' + Etude.esc(o.title || '没有查看权限') + '</div>' +
      '<div class="noperm-desc">' + Etude.esc(o.description || '这一页只有主管理员和副管理员能看。用顶栏的身份切换换一个身份试试。') + '</div>' +
      '</div>';
  };

  /* ---------- 身份判断 ---------- */
  Etude.session = function () { return window.EtudeSession ? window.EtudeSession.get() : { role: 'owner' }; };
  Etude.hasRole = function () {
    var role = Etude.session().role;
    for (var i = 0; i < arguments.length; i++) if (arguments[i] === role) return true;
    return false;
  };
  // 只给主管理员用的按钮：其余身份禁用并提示。例：Etude.restrictOwner(btn, '只有主管理员能任命')
  Etude.restrictOwner = function (el, message) {
    if (!Etude.hasRole('owner')) {
      el.classList.add('is-disabled');
      // 不用 disabled：原生禁用的按钮不派发 click，下面的提示就永远弹不出来
      el.setAttribute('aria-disabled', 'true');
      el.title = message;
      el.addEventListener('click', function (e) {
        e.preventDefault();
        e.stopPropagation();
        Etude.toast(message, 'warning');
      }, true);
    }
    return el;
  };

  /* ---------- 跨页演示数据 ----------
     业务数据本身不落盘（刷新即恢复），但为了让「开通企业 → 企业列表」「新建项目 → 项目列表」
     这两条流程能跨页串起来，这里单独存一份「本次浏览期间新增的演示数据」，
     放在 sessionStorage：同一个标签页里跳来跳去都在，关掉标签页就没了。 */
  var DEMO_KEY = 'etude.demo';

  function demoRead() {
    try { return JSON.parse(sessionStorage.getItem(DEMO_KEY)) || {}; } catch (e) { return {}; }
  }
  function demoWrite(patch) {
    var d = demoRead();
    Object.keys(patch).forEach(function (k) { d[k] = patch[k]; });
    try { sessionStorage.setItem(DEMO_KEY, JSON.stringify(d)); } catch (e) { /* 忽略隐私模式下的写入失败 */ }
    return d;
  }

  Etude.demo = {
    read: demoRead,
    write: demoWrite,
    clear: function () { try { sessionStorage.removeItem(DEMO_KEY); } catch (e) { /* 忽略 */ } },
    addEnterprise: function (ent, owner) {
      var d = demoRead();
      d.enterprises = d.enterprises || [];
      d.members = d.members || [];
      if (!d.enterprises.some(function (x) { return x.id === ent.id; })) d.enterprises.push(ent);
      if (owner && !d.members.some(function (x) { return x.id === owner.id; })) d.members.push(owner);
      return demoWrite({ enterprises: d.enterprises, members: d.members });
    },
    addProject: function (p) {
      var d = demoRead();
      d.projects = d.projects || [];
      if (!d.projects.some(function (x) { return x.id === p.id; })) d.projects.unshift(p);
      return demoWrite({ projects: d.projects });
    },
  };

  // 把存下来的演示数据并回 MOCK，页面读数时不用各自处理
  (function applyDemoToMock() {
    var d = demoRead();
    var M = window.MOCK;
    if (!M) return;
    if (d.enterprises) d.enterprises.forEach(function (e) {
      if (!M.enterprises.some(function (x) { return x.id === e.id; })) M.enterprises.push(e);
    });
    if (d.members) d.members.forEach(function (m) {
      if (!M.members.some(function (x) { return x.id === m.id; })) M.members.push(m);
    });
    if (d.projects) d.projects.slice().reverse().forEach(function (p) {
      if (!M.projects.some(function (x) { return x.id === p.id; })) M.projects.unshift(p);
    });
    if (!d.usage || !d.usage.length) return;

    var u = M.usage;
    var lastDate = u.dates[u.dates.length - 1];
    var addTo = function (series, delta) {
      if (!series) return;
      for (var i = 0; i < series.length; i++) {
        if (series[i].date === lastDate) {
          series[i].calls += delta.calls;
          series[i].tokens += delta.tokens;
          return;
        }
      }
    };
    d.usage.forEach(function (delta) {
      addTo(u.byMember[delta.memberId], delta);
      addTo(u.byDepartment[delta.deptId], delta);
      addTo(u.byModel[delta.modelId], delta);
      if (u.detail[delta.memberId] && u.detail[delta.memberId][delta.modelId]) {
        addTo(u.detail[delta.memberId][delta.modelId], delta);
      }
      u.today.calls += delta.calls;
      u.today.tokens += delta.tokens;
      var member = M.help.member(delta.memberId);
      var quota = member && M.quotas.filter(function (q) { return q.deptId === member.deptId; })[0];
      if (quota) quota.usedTokens += delta.tokens;
    });
  })();

  window.Etude = Etude;
})();
