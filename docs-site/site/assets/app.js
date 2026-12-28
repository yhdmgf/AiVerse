(function () {
  'use strict';
  var $ = function (s, r) { return (r || document).querySelector(s); };
  var $$ = function (s, r) { return Array.prototype.slice.call((r || document).querySelectorAll(s)); };
  var EN = (document.documentElement.lang || '').indexOf('en') === 0;

  /* ---------------- 主题：浅色 / 深色（未设置时跟随系统，跨页面共用 localStorage） ---------------- */
  var KEY = 'aiv-kz-theme';
  var mq = window.matchMedia ? window.matchMedia('(prefers-color-scheme: dark)') : null;
  function themeSet() { try { return localStorage.getItem(KEY) || 'auto'; } catch (e) { return 'auto'; } }
  function applyTheme() {
    var s = themeSet();
    var dark = s === 'dark' || (s === 'auto' && mq && mq.matches);
    document.documentElement.dataset.theme = dark ? 'dark' : 'light';
    document.documentElement.style.colorScheme = dark ? 'dark' : 'light';
    var m = $('meta[name="theme-color"]'); if (m) m.setAttribute('content', dark ? '#101410' : '#F6FAF6');
  }
  function setTheme(s) { try { localStorage.setItem(KEY, s); } catch (e) {} applyTheme(); }
  var btnTheme = $('#btnTheme');
  if (btnTheme) btnTheme.addEventListener('click', function () { setTheme(document.documentElement.dataset.theme === 'dark' ? 'light' : 'dark'); });
  if (mq && mq.addEventListener) mq.addEventListener('change', function () { if (themeSet() === 'auto') applyTheme(); });
  applyTheme();

  /* ---------------- 顶栏滚动阴影 ---------------- */
  var topbar = $('#topbar');
  if (topbar) {
    var ticking = false;
    window.addEventListener('scroll', function () {
      if (ticking) return; ticking = true;
      requestAnimationFrame(function () { ticking = false; topbar.classList.toggle('scrolled', window.scrollY > 2); });
    }, { passive: true });
  }

  /* ---------------- 手册页：分段切换（中文 guide.html 与英文 en/guide.html 各自独立） ---------------- */
  var panels = $$('[data-gpanel]');
  if (panels.length) {
    var state = { k: 'guide' };
    try { if (new URLSearchParams(location.search).get('k') === 'advanced') state.k = 'advanced'; } catch (e) {}
    var paintGuide = function () {
      panels.forEach(function (p) { p.hidden = p.getAttribute('data-gpanel') !== state.k; });
      $$('[data-gkind]').forEach(function (b) { var on = b.getAttribute('data-gkind') === state.k; b.classList.toggle('is-on', on); b.setAttribute('aria-selected', on ? 'true' : 'false'); });
      try { history.replaceState(null, '', location.pathname + '?k=' + state.k); } catch (e) {}
    };
    document.addEventListener('click', function (e) {
      var b = e.target && e.target.closest ? e.target.closest('[data-gkind]') : null;
      if (!b) return;
      state.k = b.getAttribute('data-gkind') === 'advanced' ? 'advanced' : 'guide';
      paintGuide();
    });
    paintGuide();
  }

  /* ---------------- 关于页：贡献者实时读取 data 分支 contributors.json（页面里已有静态版本兜底） ---------------- */
  var contribs = $('#contribs');
  if (contribs) {
    var AUTHOR = 'yhdmgf';
    var URLS = ['/assets/contributors.json'];
    var AREA = EN
      ? { APP: 'App', DOCS: 'Docs', PLUGIN: 'Plugins', UI: 'UI', CORE: 'Core', BUILD: 'Build', TOOL: 'Tools', MODEL: 'Model' }
      : { APP: '客户端', DOCS: '文档', PLUGIN: '插件', UI: '界面', CORE: '核心', BUILD: '构建', TOOL: '工具', MODEL: '模型' };
    function esc(s) { return String(s).replace(/[&<>"']/g, function (c) { return ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c]; }); }
    function avatar(c) {
      var login = c.login || c.name || '';
      var url = login ? ('/avatar.php?u=' + encodeURIComponent(login)) : (c.avatarUrl || '');
      var initial = String(c.name || login || '?').trim().charAt(0).toUpperCase();
      return '<span class="ava"><span>' + esc(initial) + '</span><img src="' + esc(url) + '" alt="' + esc(c.name || login) + '" loading="lazy" decoding="async" referrerpolicy="no-referrer" onerror="this.remove()"></span>';
    }
    function render(data) {
      var list = (data && Array.isArray(data.contributors)) ? data.contributors : [];
      var others = list.filter(function (c) { return (c.login || c.name) !== AUTHOR; });
      if (!others.length) {
        contribs.innerHTML = '<div class="contrib-empty">' + (EN ? 'No other contributors yet — be the first to join.' : '暂时没有其他贡献者，欢迎成为第一位。') + '</div>';
      } else {
        contribs.innerHTML = others.map(function (c) {
          var login = c.login || c.name || '';
          var areas = (c.areas || []).map(function (a, i) { return '<span class="area' + (i % 2 ? ' p' : '') + '">' + esc(AREA[a] || a) + '</span>'; }).join('');
          var meta = (c.commits ? c.commits + (EN ? ' commits · ' : ' 次提交 · ') : '') + '@' + login;
          return '<a class="contrib" href="https://github.com/' + encodeURIComponent(login) + '" target="_blank" rel="noopener">' + avatar(c) +
            '<span class="contrib-tx"><b>' + esc(c.name || login) + '</b><small>' + esc(meta) + '</small>' +
            (areas ? '<span class="contrib-areas">' + areas + '</span>' : '') + '</span>' +
            '<span class="contrib-go ic"><svg viewBox="0 0 24 24"><path d="M7 17 17 7"/><path d="M8 7h9v9"/></svg></span></a>';
        }).join('');
      }
      var cnt = $('#contribCount');
      if (cnt) cnt.textContent = EN ? (others.length + (others.length === 1 ? ' contributor' : ' contributors')) : ('共 ' + others.length + ' 位');
      var note = $('#contribNote');
      if (note) note.textContent = EN
        ? ('Contributor data is synced by this site\'s server from contributors.json on the GitHub repository\'s data branch' + (data && data.generated ? ' · Updated ' + data.generated : ''))
        : ('贡献者数据由站点服务器同步自 GitHub 仓库 data 分支的 contributors.json' + (data && data.generated ? ' · 更新于 ' + data.generated : ''));
    }
    if (window.fetch) {
      var i = 0;
      (function next() {
        if (i >= URLS.length) return;
        fetch(URLS[i++], { cache: 'no-store' })
          .then(function (r) { if (!r.ok) throw new Error('http ' + r.status); return r.json(); })
          .then(function (d) { if (!d || !Array.isArray(d.contributors)) throw new Error('bad json'); render(d); })
          .catch(next);
      })();
    }
  }

  /* ---------------- 语言切换：保留手册页当前分段（使用手册 / 进阶教程） ---------------- */
  (function () {
    var langBtn = $('a.lang-btn');
    if (!langBtn) return;
    var path = location.pathname.replace(/\/$/, '') || '/';
    var k = 'guide';
    var tag = '';
    try {
      k = new URLSearchParams(location.search).get('k') === 'advanced' ? 'advanced' : 'guide';
      tag = (new URLSearchParams(location.search).get('tag') || '').trim();
    } catch (e) {}
    if (path === '/guide') langBtn.setAttribute('href', '/en/guide?k=' + k);
    else if (path === '/en/guide') langBtn.setAttribute('href', '/guide?k=' + k);
    else if (path === '/release' || path === '/en/release') {
      langBtn.setAttribute('href', (EN ? '/release' : '/en/release') + (tag ? '?tag=' + encodeURIComponent(tag) : ''));
    }
    else {
      var other = EN ? path.replace(/^\/en(?=\/|$)/, '') || '/' : (path === '/' ? '/en' : '/en' + path);
      langBtn.setAttribute('href', other);
    }
  })();

  /* ---------------- 版本列表：/releases.php 统一解析与最新版本选取 ---------------- */
  window.AivReleases = (function () {
    var promise = null;
    function parse(tag) {
      var m = String(tag || '').trim().match(/^v?(\d+)\.(\d+)\.(\d+)(?:-rc\.?(\d+))?$/i);
      if (!m) return null;
      return {
        major: parseInt(m[1], 10),
        minor: parseInt(m[2], 10),
        patch: parseInt(m[3], 10),
        rc: m[4] != null ? parseInt(m[4], 10) : null
      };
    }
    function isPreview(r) {
      var v = parse(r && r.tag_name);
      if (v) return v.rc !== null;
      return !!(r && (r.prerelease || /-/.test(String(r.tag_name || ''))));
    }
    function cmpBase(a, b) {
      return (b.major - a.major) || (b.minor - a.minor) || (b.patch - a.patch);
    }
    function compare(a, b) {
      var va = parse(a && a.tag_name), vb = parse(b && b.tag_name);
      if (va && vb) {
        var base = cmpBase(va, vb);
        if (base) return base;
        if (va.rc !== null && vb.rc !== null && va.rc !== vb.rc) return vb.rc - va.rc;
        if (va.rc === null && vb.rc !== null) return -1;
        if (va.rc !== null && vb.rc === null) return 1;
        return 0;
      }
      if (va) return -1;
      if (vb) return 1;
      return String((b && b.published_at) || '').localeCompare(String((a && a.published_at) || ''));
    }
    function latest(list) {
      var arr = Array.isArray(list) ? list.filter(function (r) { return r && r.tag_name; }) : [];
      var stable = arr.filter(function (r) { return !isPreview(r); }).sort(compare);
      var preview = arr.filter(isPreview).sort(compare);
      return {
        stable: stable[0] || null,
        preview: preview[0] || null,
        sorted: arr.slice().sort(compare)
      };
    }
    function apkUrl(tag, name) {
      return 'https://gitcode.com/aiverse/aiverse/releases/download/' +
        encodeURIComponent(tag) + '/' + encodeURIComponent(name);
    }
    function fetchReleases() {
      if (!promise) {
        promise = fetch('/releases.php', { cache: 'no-store' })
          .then(function (r) { if (!r.ok) throw new Error('HTTP ' + r.status); return r.json(); })
          .then(function (list) {
            if (!Array.isArray(list)) throw new Error('bad releases payload');
            return list;
          })
          .catch(function (e) { promise = null; throw e; });
      }
      return promise;
    }
    return {
      parse: parse,
      isPreview: isPreview,
      compare: compare,
      latest: latest,
      apkUrl: apkUrl,
      fetch: fetchReleases
    };
  })();

})();
