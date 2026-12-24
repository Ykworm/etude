/* =============================================================
   Etude 原型 · 布局与菜单
   -------------------------------------------------------------
   职责：
   1. 会话管理：localStorage 'etude.session'，字段 role / userId / enterpriseId / name。
      没有会话时默认身份是 owner（主管理员）。
   2. 菜单只定义在这一处（window.ETUDE_MENU）：分组 → 页面，
      每个页面带编号 code、标题 title、文件路径 file、可见身份 roles。
   3. 画出左侧导航、顶栏、面包屑，并高亮当前页（按 body[data-page] 查编号）。
   4. 身份切换：下拉里四种身份随时切，切换后按新身份重画菜单并刷新页面。
   5. 占位页：body 带 data-stub="true" 时，自动渲染「建设中」面板。

   页面作者只需要：
   - body 上写 data-page="编号"（占位页再加 data-stub="true" data-priority="P1"）
   - 写一个 <main id="content">…</main>（会被移入外壳），或什么都不写（占位页）
   - 按 mock.js → layout.js → app.js 的顺序引入三个脚本
   ============================================================= */

(function () {
  /* ---------------- 菜单定义（只维护这一处） ----------------
     分组 roles：该组哪些身份可见；页面 item 也可单独写 roles 覆盖。 */
  var OWNER_DEPUTY = ['owner', 'deputy'];
  window.ETUDE_MENU = [
    { key: 'platform', label: '平台后台', roles: ['platform'], items: [
      { code: 'P-01', title: '企业列表', file: 'platform/p-01-enterprises.html' },
      { code: 'P-02', title: '开通企业', file: 'platform/p-02-new-enterprise.html' },
      { code: 'P-03', title: '企业详情', file: 'platform/p-03-enterprise-detail.html' }
    ] },
    { key: 'home', label: '首页', roles: OWNER_DEPUTY, items: [
      { code: 'A-01', title: '首页', file: 'admin/a-01-home.html' }
    ] },
    { key: 'org', label: '成员与组织', roles: OWNER_DEPUTY, items: [
      { code: 'A-02', title: '成员', file: 'admin/a-02-members.html' },
      { code: 'A-22', title: '虚拟 Key', file: 'admin/a-22-virtual-keys.html' },
      { code: 'A-05', title: '部门', file: 'admin/a-05-departments.html' },
      { code: 'A-06', title: '管理员', file: 'admin/a-06-admins.html' },
      { code: 'A-07', title: '登录与同步', file: 'admin/a-07-login-sync.html' }
    ] },
    { key: 'projects', label: '项目', roles: OWNER_DEPUTY, items: [
      { code: 'A-13', title: '项目', file: 'admin/a-13-projects.html' },
      { code: 'A-14', title: '项目详情', file: 'admin/a-14-project-detail.html' },
      { code: 'A-15', title: '文档', file: 'admin/a-15-documents.html' }
    ] },
    { key: 'ai', label: 'AI 资源', roles: OWNER_DEPUTY, items: [
      { code: 'A-08', title: '模型', file: 'admin/a-08-models.html' },
      { code: 'A-10', title: '技能与专家', file: 'admin/a-10-skills.html' }
    ] },
    { key: 'policy', label: '策略', roles: OWNER_DEPUTY, items: [
      { code: 'A-11', title: '功能开关', file: 'admin/a-11-feature-toggles.html' },
      { code: 'A-12', title: '企业策略', file: 'admin/a-12-policies.html' }
    ] },
    { key: 'usage', label: '用量与日志', roles: OWNER_DEPUTY, items: [
      { code: 'A-19', title: '用量', file: 'admin/a-19-usage.html' },
      { code: 'A-20', title: '日志', file: 'admin/a-20-logs.html' }
    ] },
    { key: 'settings', label: '企业设置', roles: OWNER_DEPUTY, items: [
      { code: 'A-21', title: '企业设置', file: 'admin/a-21-settings.html' }
    ] },
    { key: 'me', label: '我的', roles: ['member'], items: [
      { code: 'M-01', title: '我的项目', file: 'me/m-01-my-projects.html' },
      { code: 'M-03', title: '我的用量', file: 'me/m-03-my-usage.html' },
      { code: 'M-04', title: '个人中心', file: 'me/m-04-profile.html' }
    ] }
  ];

  /* 身份的展示名（顶栏切换器、面包屑用） */
  var ROLE_LABELS = { platform: '平台运营', owner: '主管理员', deputy: '副管理员', member: '普通成员' };
  window.ETUDE_ROLES = ROLE_LABELS;

  /* ---------------- 会话 ---------------- */
  var SESSION_KEY = 'etude.session';

  function getSession() {
    try {
      var raw = localStorage.getItem(SESSION_KEY);
      if (raw) {
        var s = JSON.parse(raw);
        if (s && s.role && ROLE_LABELS[s.role]) return s;
      }
    } catch (e) { /* 忽略坏数据 */ }
    // 没有会话：默认 owner（主管理员），演示人物来自 MOCK.demoUsers
    var d = (window.MOCK && window.MOCK.demoUsers) ? window.MOCK.demoUsers.owner : { role: 'owner', userId: 'guest', name: '访客', enterpriseId: 'E-1001' };
    return { role: d.role, userId: d.userId, enterpriseId: d.enterpriseId, name: d.name };
  }

  function setSession(session) {
    localStorage.setItem(SESSION_KEY, JSON.stringify(session));
  }

  window.EtudeSession = {
    get: getSession,
    set: setSession,
    clear: function () { localStorage.removeItem(SESSION_KEY); },
    roleLabel: function () { return ROLE_LABELS[getSession().role] || getSession().role; }
  };

  // 供 app.js 的 Etude.go 复用同一套「原型根目录」识别
  window.EtudeLayout = { rootPrefix: rootPrefix };

  /* ---------------- 工具 ---------------- */
  function esc(s) {
    return String(s == null ? '' : s).replace(/[&<>"']/g, function (c) {
      return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c];
    });
  }

  // 原型根目录（放 assets/ 的那一层）：从页面引用的 assets/*.js 自身地址推出来。
  // 这样部署在域名根路径、部署在子路径（/site/…）、本地 file:// 双击打开都能算对。
  function protoRootPath() {
    var scripts = document.getElementsByTagName('script');
    for (var i = 0; i < scripts.length; i++) {
      var src = scripts[i].getAttribute('src') || '';
      if (!src) continue;
      var abs;
      try { abs = new URL(src, document.baseURI).href; } catch (e) { continue; }
      var m = abs.match(/^(.*)\/assets\/[^/]+\.js$/);
      if (m) return m[1];
    }
    return '';
  }

  // 当前页面相对原型根目录的前缀：根目录页面 ''，platform/admin/me 下 '../'
  function rootPrefix() {
    var path = decodeURIComponent(location.pathname);
    var root = protoRootPath();
    var rootPath = '';
    if (root) { try { rootPath = new URL(root).pathname; } catch (e) { rootPath = ''; } }
    var rel;
    if (rootPath && path.indexOf(rootPath) === 0) {
      rel = path.slice(rootPath.length);
    } else {
      var marker = 'prototype/';              // 兜底：按老办法找
      var idx = path.lastIndexOf(marker);
      rel = idx >= 0 ? path.substring(idx + marker.length) : path;
    }
    rel = rel.replace(/^\/+/, '');
    var depth = (rel.match(/\//g) || []).length;
    return depth === 0 ? '' : new Array(depth + 1).join('../');
  }

  // 在菜单里按编号找页面，返回 { item, group }
  function findPage(code) {
    var groups = window.ETUDE_MENU;
    for (var i = 0; i < groups.length; i++) {
      var g = groups[i];
      for (var j = 0; j < g.items.length; j++) {
        if (g.items[j].code === code) return { item: g.items[j], group: g };
      }
    }
    return null;
  }

  function visibleGroups(role) {
    return window.ETUDE_MENU.filter(function (g) {
      if (g.roles && g.roles.indexOf(role) === -1) return false;
      var items = g.items.filter(function (it) { return !it.roles || it.roles.indexOf(role) !== -1; });
      return items.length > 0;
    });
  }

  /* ---------------- 图标（内联 SVG，16px 线性风格） ---------------- */
  var ICONS = {
    menu: '<svg width="16" height="16" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round"><path d="M2.5 4.5h11M2.5 8h11M2.5 11.5h11"/></svg>',
    chevron: '<svg width="12" height="12" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"><path d="M4 6l4 4 4-4"/></svg>',
    check: '<svg width="14" height="14" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M3 8.5l3.5 3.5L13 5"/></svg>',
    swap: '<svg width="14" height="14" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.4" stroke-linecap="round" stroke-linejoin="round"><path d="M3 5h8M9 2.5L11.5 5 9 7.5M13 11H5M7 8.5L4.5 11l2.5 2.5"/></svg>',
    out: '<svg width="14" height="14" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.4" stroke-linecap="round" stroke-linejoin="round"><path d="M6 3H3.5A1.5 1.5 0 0 0 2 4.5v8A1.5 1.5 0 0 0 3.5 14h8a1.5 1.5 0 0 0 1.5-1.5V10M9.5 2H14v4.5M14 2L7.5 8.5"/></svg>'
  };

  /* ---------------- 渲染：左侧导航 ---------------- */
  function renderSidebar(container, session) {
    var groups = visibleGroups(session.role);
    var html = '<nav class="nav">';
    groups.forEach(function (g) {
      html += '<div class="nav-group" data-group="' + g.key + '">';
      html += '<div class="nav-group-head"><span>' + esc(g.label) + '</span><span class="nav-chevron">' + ICONS.chevron + '</span></div>';
      html += '<div class="nav-group-items">';
      g.items.forEach(function (it) {
        if (it.roles && it.roles.indexOf(session.role) === -1) return;
        html += '<a class="nav-item" data-code="' + it.code + '" href="' + rootPrefix() + it.file + '">';
        html += '<span class="nav-title">' + esc(it.title) + '</span>';
        html += '</a>';
      });
      html += '</div></div>';
    });
    html += '</nav>';
    html += '<div class="nav-foot">Etude 原型 v0.1<br>数据为演示假数据，操作不保存</div>';
    container.innerHTML = html;

    // 分组折叠
    container.querySelectorAll('.nav-group-head').forEach(function (head) {
      head.addEventListener('click', function () {
        head.parentNode.classList.toggle('is-collapsed');
      });
    });
    // 高亮当前页并展开所在分组
    var code = document.body.getAttribute('data-page');
    if (code) {
      var active = container.querySelector('.nav-item[data-code="' + code + '"]');
      if (active) {
        active.classList.add('is-active');
        var grp = active.closest('.nav-group');
        if (grp) grp.classList.remove('is-collapsed');
      }
    }
  }

  /* ---------------- 渲染：顶栏 ---------------- */
  function renderTopbar(container, session) {
    var entName = '平台运营后台';
    var entDot = '';
    if (session.role !== 'platform' && window.MOCK && window.MOCK.enterprises) {
      var ent = window.MOCK.enterprises.filter(function (e) { return e.id === session.enterpriseId; })[0];
      entName = ent ? ent.name : '未选择企业';
      entDot = '<span class="ent-dot"></span>';
    }
    var roleLabel = ROLE_LABELS[session.role] || session.role;

    var html = '';
    html += '<button class="nav-toggle" id="nav-toggle" aria-label="菜单" title="菜单">' + ICONS.menu + '</button>';
    html += '<div class="brand"><div class="brand-mark">T</div><div><div class="brand-name">Etude</div></div><div class="brand-sub">' + (session.role === 'platform' ? '平台后台' : '企业控制台') + '</div></div>';
    html += '<div class="topbar-right">';
    html += '<div class="ent-chip">' + entDot + '<span>' + esc(entName) + '</span></div>';

    // 身份切换（演示四层权限用）
    html += '<div class="role-switch"><button class="role-switch-btn" id="role-switch-btn">' + ICONS.swap + '<span>' + esc(roleLabel) + '</span>' + ICONS.chevron + '</button><div class="dd" id="role-dd" style="display:none"></div></div>';

    // 当前用户 + 退出
    html += '<div class="user-menu"><div class="user-chip" id="user-chip">';
    html += '<div class="avatar">' + esc((session.name || '?').charAt(0)) + '</div>';
    html += '<div class="user-meta"><div class="user-name">' + esc(session.name || '未登录') + '</div><div class="user-role">' + esc(roleLabel) + (session.role === 'member' ? ' · ' + esc(session.deptName || '') : '') + '</div></div>';
    html += '</div><div class="dd" id="user-dd" style="display:none"></div></div>';

    html += '</div>';
    container.innerHTML = html;

    // 身份切换下拉
    var btn = document.getElementById('role-switch-btn');
    var dd = document.getElementById('role-dd');
    var people = (window.MOCK && window.MOCK.demoUsers) || {};
    var rows = ['platform', 'owner', 'deputy', 'member'].map(function (r) {
      var p = people[r] || {};
      var who = r === 'platform' ? '平台侧演示账号' : (p.name + ' · ' + (window.MOCK && window.MOCK.enterprises && p.enterpriseId ? (window.MOCK.enterprises.filter(function (e) { return e.id === p.enterpriseId; })[0] || {}).name : ''));
      return '<div class="dd-item' + (r === session.role ? ' is-current' : '') + '" data-role="' + r + '"><div><div>' + ROLE_LABELS[r] + '</div><div class="dd-sub">' + esc(who) + '</div></div>' + (r === session.role ? '<span class="dd-check">' + ICONS.check + '</span>' : '') + '</div>';
    }).join('');
    dd.innerHTML = '<div class="dd-title">切换身份（演示四层权限）</div>' + rows;

    btn.addEventListener('click', function (e) {
      e.stopPropagation();
      dd.style.display = dd.style.display === 'none' ? 'block' : 'none';
      document.getElementById('user-dd').style.display = 'none';
    });
    dd.addEventListener('click', function (e) {
      var item = e.target.closest('.dd-item');
      if (!item) return;
      var role = item.getAttribute('data-role');
      if (role === session.role) { dd.style.display = 'none'; return; }
      var p = people[role] || {};
      setSession({ role: role, userId: p.userId || role, enterpriseId: p.enterpriseId || null, name: p.name || ROLE_LABELS[role] });
      // 切完身份整页重画，并带上 identity 参数让页面顶部提示当前身份
      var url = location.pathname.replace(location.search, '');
      location.href = url + '?identity=' + role + location.hash;
    });

    // 用户下拉（退出登录）
    var chip = document.getElementById('user-chip');
    var udd = document.getElementById('user-dd');
    udd.innerHTML = '<div class="dd-item" id="logout-btn">' + ICONS.out + '退出登录</div>';
    chip.addEventListener('click', function (e) {
      e.stopPropagation();
      udd.style.display = udd.style.display === 'none' ? 'block' : 'none';
      dd.style.display = 'none';
    });
    udd.addEventListener('click', function (e) {
      if (!e.target.closest('#logout-btn')) return;
      window.EtudeSession.clear();
      location.href = rootPrefix() + 'login.html';
    });

    // 点空白处收起下拉
    document.addEventListener('click', function () {
      dd.style.display = 'none';
      udd.style.display = 'none';
    });
  }

  /* ---------------- 渲染：面包屑 ---------------- */

  // 不在菜单里的页面（成员详情、文档页）：自己给面包屑和上级页面
  var EXTRA_CRUMB = {
    'A-04': { title: '成员详情', group: 'org' }
  };

  function findGroup(key) {
    var groups = window.ETUDE_MENU;
    for (var i = 0; i < groups.length; i++) if (groups[i].key === key) return groups[i];
    return null;
  }

  // 面包屑每一级都尽量给一个能点的去处：平台后台 / 企业控制台 / 分组 / 当前页
  function crumbSegments(code) {
    var found = code ? findPage(code) : null;
    var extra = code ? EXTRA_CRUMB[code] : null;
    var group = found ? found.group : (extra ? findGroup(extra.group) : null);
    if (!group) return null;
    var segs = [];
    if (group.key === 'platform') {
      segs.push({ text: '平台后台', file: group.items[0].file });
    } else if (group.key === 'me') {
      segs.push({ text: '我的', file: group.items[0].file });
    } else {
      segs.push({ text: '企业控制台', file: 'admin/a-01-home.html' });
      segs.push({ text: group.label, file: group.items[0].file });
    }
    segs.push({ text: found ? found.item.title : extra.title });
    return segs;
  }

  function renderCrumb(container) {
    var code = document.body.getAttribute('data-page');
    var segs = crumbSegments(code);
    if (!segs) {
      var plain = document.body.getAttribute('data-crumb');
      if (plain) { container.innerHTML = '<span>' + esc(plain) + '</span>'; return; }
      container.style.display = 'none';
      return;
    }
    var extraText = document.body.getAttribute('data-crumb-extra');
    if (extraText) segs.push({ text: extraText });
    container.innerHTML = segs.map(function (s, i) {
      if (i === segs.length - 1 || !s.file) return '<span class="crumb-current">' + esc(s.text) + '</span>';
      return '<a class="crumb-link" href="' + rootPrefix() + esc(s.file) + '">' + esc(s.text) + '</a>';
    }).join('<span class="crumb-sep"> / </span>');
  }

  /* ---------------- 相关页面 ----------------
     每页底部给出邻接页面，让任意两页之间都有路可走，不用回到左侧菜单找。
     只显示当前身份能看的页面。 */
  var RELATED = {
    'A-01': [['成员', 'admin/a-02-members.html'], ['项目', 'admin/a-13-projects.html'], ['用量', 'admin/a-19-usage.html'], ['日志', 'admin/a-20-logs.html'], ['模型', 'admin/a-08-models.html'], ['功能开关', 'admin/a-11-feature-toggles.html'], ['企业设置', 'admin/a-21-settings.html']],
    'A-02': [['部门', 'admin/a-05-departments.html'], ['管理员', 'admin/a-06-admins.html'], ['登录与同步', 'admin/a-07-login-sync.html'], ['用量', 'admin/a-19-usage.html']],
    'A-04': [['成员', 'admin/a-02-members.html'], ['部门', 'admin/a-05-departments.html'], ['用量', 'admin/a-19-usage.html']],
    'A-05': [['成员', 'admin/a-02-members.html'], ['模型额度', 'admin/a-08-models.html'], ['用量', 'admin/a-19-usage.html']],
    'A-06': [['成员', 'admin/a-02-members.html'], ['企业设置', 'admin/a-21-settings.html']],
    'A-07': [['成员', 'admin/a-02-members.html'], ['企业设置', 'admin/a-21-settings.html']],
    'A-08': [['技能与专家', 'admin/a-10-skills.html'], ['部门额度', 'admin/a-05-departments.html'], ['用量', 'admin/a-19-usage.html']],
    'A-10': [['模型', 'admin/a-08-models.html']],
    'A-11': [['企业策略', 'admin/a-12-policies.html'], ['成员', 'admin/a-02-members.html']],
    'A-12': [['功能开关', 'admin/a-11-feature-toggles.html'], ['登录与同步', 'admin/a-07-login-sync.html']],
    'A-13': [['项目详情', 'admin/a-14-project-detail.html'], ['文档', 'admin/a-15-documents.html']],
    'A-14': [['项目', 'admin/a-13-projects.html'], ['文档', 'admin/a-15-documents.html']],
    'A-15': [['项目', 'admin/a-13-projects.html'], ['文档', 'admin/a-15-documents.html']],
    'A-19': [['日志', 'admin/a-20-logs.html'], ['模型', 'admin/a-08-models.html'], ['成员', 'admin/a-02-members.html'], ['部门', 'admin/a-05-departments.html']],
    'A-20': [['用量', 'admin/a-19-usage.html'], ['成员', 'admin/a-02-members.html'], ['模型', 'admin/a-08-models.html'], ['功能开关', 'admin/a-11-feature-toggles.html']],
    'A-21': [['登录与同步', 'admin/a-07-login-sync.html'], ['管理员', 'admin/a-06-admins.html'], ['成员', 'admin/a-02-members.html']],
    'P-01': [['开通企业', 'platform/p-02-new-enterprise.html'], ['企业详情', 'platform/p-03-enterprise-detail.html']],
    'P-02': [['企业列表', 'platform/p-01-enterprises.html'], ['企业详情', 'platform/p-03-enterprise-detail.html']],
    'P-03': [['企业列表', 'platform/p-01-enterprises.html'], ['开通企业', 'platform/p-02-new-enterprise.html']],
    'M-01': [['我的用量', 'me/m-03-my-usage.html'], ['个人中心', 'me/m-04-profile.html']],
    'M-03': [['我的项目', 'me/m-01-my-projects.html'], ['个人中心', 'me/m-04-profile.html']],
    'M-04': [['我的项目', 'me/m-01-my-projects.html'], ['我的用量', 'me/m-03-my-usage.html']]
  };

  function renderRelated(session) {
    var code = document.body.getAttribute('data-page');
    var list = RELATED[code];
    var content = document.getElementById('content');
    if (!list || !list.length || !content) return;
    // 只显示当前身份看得见的页面
    var allowed = {};
    visibleGroups(session.role).forEach(function (g) {
      g.items.forEach(function (it) { allowed[it.file] = true; });
    });
    var items = list.filter(function (x) { return allowed[x[1]]; });
    if (!items.length) return;
    var html = '<div class="related"><span class="related-label">相关页面</span>' +
      items.map(function (x) {
        return '<a class="related-link" href="' + rootPrefix() + esc(x[1]) + '">' + esc(x[0]) + '</a>';
      }).join('') + '</div>';
    content.insertAdjacentHTML('afterend', html);
  }

  /* ---------------- 占位页 ---------------- */
  function renderStub(content, code) {
    var found = findPage(code);
    var title = document.body.getAttribute('data-stub-title') || (found ? found.item.title : document.title || '页面');
    var priority = document.body.getAttribute('data-priority') || 'P1';
    content.innerHTML =
      '<div class="stub-panel">' +
        '<div class="stub-code">' + esc(code) + '</div>' +
        '<div class="stub-title">' + esc(title) + '</div>' +
        '<div class="stub-meta"><span class="badge neutral">优先级 ' + esc(priority) + '</span><span class="badge warning">建设中</span></div>' +
        '<div class="stub-desc">这一页还没有做。骨架已经把布局、菜单和组件准备好，<br>做这一页时把内容写进 &lt;main id="content"&gt; 即可，参照 <b>admin/a-01-home.html</b> 和 <b>admin/a-02-members.html</b>。</div>' +
      '</div>';
  }

  /* ---------------- 启动 ---------------- */
  function boot() {
    // 支持 ?identity=role 深链：带这个参数打开时直接落成该身份（演示和截图用）
    var m = location.search.match(/[?&]identity=(\w+)/);
    if (m && ROLE_LABELS[m[1]] && window.MOCK && window.MOCK.demoUsers) {
      var p = window.MOCK.demoUsers[m[1]];
      if (p) setSession({ role: p.role, userId: p.userId, enterpriseId: p.enterpriseId, name: p.name });
    }
    var session = getSession();
    if (!localStorage.getItem(SESSION_KEY)) setSession(session);

    var layout = document.createElement('div');
    layout.className = 'layout';
    layout.innerHTML = '<aside class="sidebar" id="sidebar"></aside><div class="main-col"><header class="topbar" id="topbar"></header><div class="crumbbar" id="crumbbar"></div><div id="content-slot"></div></div>';
    document.body.insertBefore(layout, document.body.firstChild);

    renderSidebar(document.getElementById('sidebar'), session);
    renderTopbar(document.getElementById('topbar'), session);
    renderCrumb(document.getElementById('crumbbar'));

    // 移动端：顶栏汉堡按钮开合左侧导航（桌面端按钮隐藏，行为不变）
    var scrim = document.createElement('div');
    scrim.className = 'nav-scrim';
    document.body.appendChild(scrim);
    scrim.addEventListener('click', function () { document.body.classList.remove('nav-open'); });
    var navToggle = document.getElementById('nav-toggle');
    if (navToggle) {
      navToggle.addEventListener('click', function (e) {
        e.stopPropagation();
        document.body.classList.toggle('nav-open');
      });
    }

    // 把页面自己写的 <main id="content"> 移进外壳；没有就当占位页
    var own = document.getElementById('content');
    var slot = document.getElementById('content-slot');
    if (own) {
      own.classList.add('content');
      slot.parentNode.replaceChild(own, slot);
    } else {
      var made = document.createElement('main');
      made.id = 'content';
      made.className = 'content';
      slot.parentNode.replaceChild(made, slot);
      if (document.body.getAttribute('data-stub') === 'true') {
        renderStub(made, document.body.getAttribute('data-page') || '');
      } else {
        made.innerHTML = '<div class="empty"><div class="empty-title">页面没有内容，也没有标记 data-stub</div><div class="empty-desc">给 body 加 data-page 和 data-stub="true"，或自己写 &lt;main id="content"&gt;。</div></div>';
      }
    }

    // 切换身份后的提示（?identity=xxx）
    var switched = location.search.match(/[?&]identity=(\w+)/);
    if (switched && window.Etude && window.Etude.toast) {
      window.Etude.toast('当前身份：' + (ROLE_LABELS[switched[1]] || switched[1]), 'info');
    }
    document.body.setAttribute('data-role', session.role);
    // 通知页面当前会话就绪
    document.dispatchEvent(new CustomEvent('etude:ready', { detail: { session: session } }));
    // 页面渲染完再补「相关页面」，放在内容区外面，页面重画时不会被覆盖
    setTimeout(function () { renderRelated(session); }, 0);
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', boot);
  } else {
    boot();
  }
})();
