/*
 * 注入脚本：表格兜底 + 大纲提取 + 位置上报 + 定点跳转。
 * 通过 WebViewCompat.addWebMessageListener 注入的 ReaderBridge 回传数据，
 * 只在 https://appassets.androidplatform.net 这个 origin 下可见。
 */
(function () {
  if (window.__readerReady) return;
  window.__readerReady = true;

  function post(payload) {
    try {
      ReaderBridge.postMessage(JSON.stringify(payload));
    } catch (e) {
      /* 桥不可用（WebView 版本过低）时静默降级，正文仍可阅读 */
    }
  }

  /* ---------- 1. 宽表格包一层横向滚动容器 ---------- */
  function wrapTables() {
    var tables = document.querySelectorAll('table');
    for (var i = 0; i < tables.length; i++) {
      var t = tables[i];
      var p = t.parentElement;
      if (p && p.classList && p.classList.contains('__reader_scroll')) continue;
      var box = document.createElement('div');
      box.className = '__reader_scroll';
      if (t.parentNode) {
        t.parentNode.insertBefore(box, t);
        box.appendChild(t);
      }
    }
  }
  wrapTables();

  /* ---------- 2. 找出真正滚动的容器 ---------- */
  /* 少数「应用式」HTML 会把 body 设成 overflow:hidden，滚动发生在内层 div 上 */
  function findScroller() {
    var el = document.scrollingElement;
    if (el && el.scrollHeight > window.innerHeight + 8) return el;

    var best = null;
    var bestHeight = 0;
    var all = document.body ? document.body.getElementsByTagName('*') : [];
    for (var i = 0; i < all.length; i++) {
      var e = all[i];
      if (
        e.clientHeight > window.innerHeight * 0.5 &&
        e.scrollHeight > e.clientHeight + 40 &&
        e.scrollHeight > bestHeight
      ) {
        bestHeight = e.scrollHeight;
        best = e;
      }
    }
    return best || el || document.documentElement;
  }

  var root = findScroller();
  var isViewport = root === document.scrollingElement || root === document.documentElement;

  function updateScroller() {
    var next = findScroller();
    root = next;
    isViewport = root === document.scrollingElement || root === document.documentElement;
  }

  function scrollTop() {
    return isViewport ? window.scrollY : root.scrollTop;
  }

  function scrollTo(y) {
    if (isViewport) {
      window.scrollTo(0, y);
    } else {
      root.scrollTop = y;
    }
  }

  /** 元素在滚动内容坐标系里的纵坐标 */
  function offsetOf(el) {
    var r = el.getBoundingClientRect();
    if (isViewport) return r.top + scrollTop();
    return r.top - root.getBoundingClientRect().top + root.scrollTop;
  }

  /* ---------- 3. 提取大纲（支持页面 JS 动态补充标题后重新提取） ---------- */
  /* 文档自带的目录/侧栏里的标题要排掉，否则阅读器里会出现两套目录 */
  var SKIP = 'nav,aside,.toc,#toc,.table-of-contents,.toc-nav,.sidebar-nav';
  var headings = [];
  var lastOutlineSig = null;

  function collectHeadings() {
    var all = document.querySelectorAll('h1,h2,h3,h4,h5');
    var list = [];
    for (var i = 0; i < all.length; i++) {
      var h = all[i];
      var text = (h.innerText || h.textContent || '').replace(/\s+/g, ' ').trim();
      if (!text) continue;
      if (h.closest && h.closest(SKIP)) continue;
      if (!h.id) h.id = 'r-' + i;
      list.push(h);
    }
    return list;
  }

  function postOutline(force) {
    var items = headings.map(function (h) {
      return {
        id: h.id,
        level: parseInt(h.tagName.charAt(1), 10) || 1,
        text: (h.innerText || h.textContent || '').replace(/\s+/g, ' ').trim().slice(0, 80)
      };
    });
    var sig = JSON.stringify(items);
    if (!force && sig === lastOutlineSig) return;
    lastOutlineSig = sig;
    post({ type: 'outline', items: items });
  }

  function refreshStructure(force) {
    wrapTables();
    updateScroller();
    headings = collectHeadings();
    postOutline(force);
  }

  refreshStructure(true);

  // 有些 HTML 报告的正文和标题是加载后由脚本填充的：DOM 变了要补大纲和表格包裹。
  // 只监听 childList / characterData（不监听 attributes），避免改 id 和主题属性自触发。
  if (window.MutationObserver && document.body) {
    var outlineTimer = null;
    new MutationObserver(function () {
      if (outlineTimer) clearTimeout(outlineTimer);
      outlineTimer = setTimeout(function () {
        outlineTimer = null;
        refreshStructure(false);
      }, 700);
    }).observe(document.body, { childList: true, characterData: true, subtree: true });
  }

  /* ---------- 4. 上报当前位置（章节 id + 章节内百分比 + 整篇进度） ---------- */
  var lastId = null;
  var lastSentAt = 0;
  var trailTimer = null;

  function overallRatio() {
    var st = scrollTop();
    var viewport = isViewport ? window.innerHeight : root.clientHeight;
    var maxScroll = Math.max(1, root.scrollHeight - viewport);
    return Math.max(0, Math.min(1, st / maxScroll));
  }

  function report(force) {
    force = !!force;
    var st = scrollTop();
    var overall = overallRatio();

    var now = Date.now();

    if (force && trailTimer) {
      // 主动定位立即上报最新位置，清掉挂起的节流补报，避免重复
      clearTimeout(trailTimer);
      trailTimer = null;
    }

    if (!headings.length) {
      // 没有标题的文档记不了章节：ratio 直接存整篇比例，恢复时用 restoreOverall(ratio)
      var rounded = Math.round(overall * 1000) / 1000;
      if (!force && now - lastSentAt <= 600) {
        if (!trailTimer) {
          trailTimer = setTimeout(function () {
            trailTimer = null;
            report();
          }, 620);
        }
        return;
      }
      lastSentAt = now;
      post({
        type: 'position',
        id: '',
        text: '',
        ratio: rounded,
        overall: rounded
      });
      return;
    }

    var index = -1;
    for (var i = headings.length - 1; i >= 0; i--) {
      if (offsetOf(headings[i]) <= st + 120) {
        index = i;
        break;
      }
    }
    if (index < 0) index = 0;

    var cur = headings[index];
    var next = headings[index + 1];
    var start = offsetOf(cur);
    var end = next ? offsetOf(next) : root.scrollHeight;
    var ratio = end > start ? (st - start) / (end - start) : 0;
    ratio = Math.max(0, Math.min(1, ratio));

    if (!force && cur.id === lastId && now - lastSentAt <= 600) {
      // 节流中：补一次尾随上报，保证停手后的最终位置不丢
      if (!trailTimer) {
        trailTimer = setTimeout(function () {
          trailTimer = null;
          report();
        }, 620);
      }
      return;
    }

    lastId = cur.id;
    lastSentAt = now;
    post({
      type: 'position',
      id: cur.id,
      text: (cur.innerText || cur.textContent || '').replace(/\s+/g, ' ').trim().slice(0, 60),
      ratio: Math.round(ratio * 1000) / 1000,
      overall: Math.round(overall * 1000) / 1000
    });
  }

  var pending = false;
  function schedule() {
    if (pending) return;
    pending = true;
    requestAnimationFrame(function () {
      pending = false;
      report();
    });
  }

  /* 捕获阶段监听，能同时覆盖整页滚动和内层容器滚动 */
  document.addEventListener('scroll', schedule, true);
  window.addEventListener('resize', schedule, { passive: true });
  report();

  /* ---------- 5. 供 Kotlin 侧调用 ---------- */
  window.__reader = {
    /** 切换主题。只改根元素上的属性，样式全在 reader.css 里 */
    setTheme: function (name) {
      var html = document.documentElement;
      if (!html) return;
      if (name) {
        html.setAttribute('data-reader-theme', name);
      } else {
        html.removeAttribute('data-reader-theme');
      }
    },
    goto: function (id) {
      var el = document.getElementById(id);
      if (!el) return;
      scrollTo(Math.max(0, offsetOf(el) - 8));
      report(true);
    },
    restore: function (id, ratio) {
      var el = document.getElementById(id);
      if (!el) return;
      var i = headings.indexOf(el);
      var next = i >= 0 ? headings[i + 1] : null;
      var start = offsetOf(el);
      var end = next ? offsetOf(next) : root.scrollHeight;
      scrollTo(Math.max(0, start + (end - start) * (ratio || 0)));
      report(true);
    },
    /** 无标题文档兜底：按整篇滚动比例恢复 */
    restoreOverall: function (ratio) {
      var viewport = isViewport ? window.innerHeight : root.clientHeight;
      var maxScroll = Math.max(0, root.scrollHeight - viewport);
      scrollTo(Math.max(0, Math.min(maxScroll, maxScroll * (ratio || 0))));
      report(true);
    }
  };
})();
