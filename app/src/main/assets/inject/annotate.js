/*
 * 标注脚本。必须在 outline.js 之后注入（它扩展 window.__reader）。
 *
 * 定位策略：text quote anchor
 *   1. 先用 start 偏移直接比对 quote（最快，文档没改过时命中率最高）
 *   2. 再用 prefix + quote 做全文搜索（文档改了一版也能命中）
 *   3. 最后退化成裸 quote 搜索
 * 渲染用 CSS Custom Highlight API —— 不改 DOM，不破坏原文的链接和锚点。
 */
(function () {
  var api = window.__reader;
  if (!api || api.__annotateReady) return;
  api.__annotateReady = true;

  function post(payload) {
    try {
      ReaderBridge.postMessage(JSON.stringify(payload));
    } catch (e) {
      /* 桥不可用则整个标注功能静默关闭 */
    }
  }

  var anns = [];
  var locatedStarts = {};   // id -> 命中后的起始偏移
  var locatedRanges = {};   // id -> Range
  var index = null;
  var indexDirty = false;

  /* ---------------- 全文文本索引 ---------------- */

  function buildIndex() {
    var walker = document.createTreeWalker(
      document.body || document.documentElement,
      NodeFilter.SHOW_TEXT,
      {
        acceptNode: function (node) {
          var p = node.parentElement;
          if (!p) return NodeFilter.FILTER_REJECT;
          var tag = p.tagName;
          if (tag === 'SCRIPT' || tag === 'STYLE' || tag === 'NOSCRIPT' || tag === 'TEXTAREA') {
            return NodeFilter.FILTER_REJECT;
          }
          return NodeFilter.FILTER_ACCEPT;
        }
      }
    );

    var nodes = [];
    var map = new Map();
    var text = '';
    var n;
    while ((n = walker.nextNode())) {
      nodes.push({ node: n, start: text.length });
      map.set(n, text.length);
      text += n.nodeValue;
    }
    return { nodes: nodes, text: text, map: map };
  }

  function ensureIndex() {
    if (!index || indexDirty) {
      index = buildIndex();
      indexDirty = false;
    }
    return index;
  }

  // 页面 JS 后续插入正文后，旧索引和旧 Range 都会失效：
  // 先标 dirty（下次定位/选区取偏移时重建索引），稍停后重新渲染高亮
  if (window.MutationObserver) {
    var annRefreshTimer = null;
    var bootObserver = function () {
      var target = document.body || document.documentElement;
      if (!target) return;
      new MutationObserver(function () {
        indexDirty = true;
        if (!anns.length) return;
        if (annRefreshTimer) clearTimeout(annRefreshTimer);
        annRefreshTimer = setTimeout(function () {
          annRefreshTimer = null;
          render();
        }, 600);
      }).observe(target, { childList: true, characterData: true, subtree: true });
    };
    if (document.body) bootObserver();
    else document.addEventListener('DOMContentLoaded', bootObserver);
  }

  function startOf(node) {
    var v = ensureIndex().map.get(node);
    return v === undefined ? -1 : v;
  }

  function nodeAtOffset(offset) {
    var nodes = ensureIndex().nodes;
    if (!nodes.length) return null;
    var lo = 0;
    var hi = nodes.length - 1;
    var ans = nodes[0];
    while (lo <= hi) {
      var mid = (lo + hi) >> 1;
      if (nodes[mid].start <= offset) {
        ans = nodes[mid];
        lo = mid + 1;
      } else {
        hi = mid - 1;
      }
    }
    return ans;
  }

  function rangeOf(start, length) {
    var entry = nodeAtOffset(start);
    if (!entry) return null;
    var endPos = start + length;                       // 选区右端点（不含）
    // 用最后一个字符反查结尾节点，避免边界处落到下一节点的 offset 0
    var endEntry = nodeAtOffset(Math.max(start, endPos - 1));
    if (!endEntry) return null;
    var aOff = Math.min(start - entry.start, entry.node.nodeValue.length);
    var bOff = Math.min(endPos - endEntry.start, endEntry.node.nodeValue.length);
    try {
      var r = document.createRange();
      r.setStart(entry.node, aOff);
      r.setEnd(endEntry.node, bOff);
      return r;
    } catch (e) {
      return null;
    }
  }

  /* ---------------- 重新定位 ---------------- */

  function locate(ann) {
    var text = ensureIndex().text;
    var quote = ann.quote || '';
    if (!quote) return null;

    if (typeof ann.start === 'number' && ann.start >= 0 &&
        text.substr(ann.start, quote.length) === quote) {
      return { start: ann.start, range: rangeOf(ann.start, quote.length) };
    }

    var withPrefix = (ann.prefix || '') + quote;
    var idx = text.indexOf(withPrefix);
    if (idx >= 0) {
      var s1 = idx + (ann.prefix || '').length;
      return { start: s1, range: rangeOf(s1, quote.length) };
    }

    idx = text.indexOf(quote);
    if (idx >= 0) {
      return { start: idx, range: rangeOf(idx, quote.length) };
    }
    return null;
  }

  function render() {
    locatedStarts = {};
    locatedRanges = {};

    var supported = !!(window.CSS && CSS.highlights && typeof Highlight === 'function');
    if (!supported) return;   // 老 WebView 上退化成「只有列表，没有高亮」

    // 只清自己 4 个色桶：CSS.highlights 是全局注册表，
    // clear() 会连带把文档内搜索的高亮一起抹掉
    for (var c = 0; c < 4; c++) CSS.highlights.delete('reader-c' + c);

    var buckets = {};

    for (var i = 0; i < anns.length; i++) {
      var ann = anns[i];
      var hit = locate(ann);
      if (!hit || !hit.range) continue;

      locatedStarts[ann.id] = hit.start;
      locatedRanges[ann.id] = hit.range;

      var name = 'reader-c' + ((ann.color || 0) % 4);
      if (!buckets[name]) buckets[name] = new Highlight();
      buckets[name].add(hit.range);
    }

    Object.keys(buckets).forEach(function (name) {
      CSS.highlights.set(name, buckets[name]);
    });
  }

  /* ---------------- 点击已有标注 ---------------- */

  function offsetFromPoint(x, y) {
    var range = null;
    if (document.caretRangeFromPoint) {
      range = document.caretRangeFromPoint(x, y);
    } else if (document.caretPositionFromPoint) {
      var pos = document.caretPositionFromPoint(x, y);
      if (pos) {
        range = document.createRange();
        range.setStart(pos.offsetNode, pos.offset);
        range.collapse(true);
      }
    }
    if (!range || !range.startContainer) return -1;
    var base = startOf(range.startContainer);
    return base < 0 ? -1 : base + range.startOffset;
  }

  document.addEventListener('click', function (e) {
    if (!Object.keys(locatedStarts).length) return;
    var offset = offsetFromPoint(e.clientX, e.clientY);
    if (offset < 0) return;

    for (var i = 0; i < anns.length; i++) {
      var ann = anns[i];
      var start = locatedStarts[ann.id];
      if (start === undefined) continue;
      if (offset >= start && offset < start + (ann.quote || '').length) {
        post({ type: 'annotationTap', id: ann.id });
        return;
      }
    }
  }, true);

  /* ---------------- 选区上报 ---------------- */

  var selectionTimer = null;

  function readSelection() {
    var sel = window.getSelection();
    if (!sel || sel.isCollapsed || sel.rangeCount === 0) {
      post({ type: 'selectionCleared' });
      return;
    }

    var range = sel.getRangeAt(0);
    var raw = range.toString();
    if (!raw || !raw.trim()) {
      post({ type: 'selectionCleared' });
      return;
    }

    var startBase = startOf(range.startContainer);
    var endBase = startOf(range.endContainer);
    if (startBase < 0 || endBase < 0) {
      post({ type: 'selectionCleared' });
      return;
    }

    var start = startBase + range.startOffset;
    var end = endBase + range.endOffset;
    if (end <= start) {
      post({ type: 'selectionCleared' });
      return;
    }

    // 一次选太长的段落没有意义，截断到 800 字
    if (end - start > 800) end = start + 800;

    var text = ensureIndex().text;
    var quote = text.slice(start, end);
    if (!quote.trim()) {
      post({ type: 'selectionCleared' });
      return;
    }

    post({
      type: 'selection',
      quote: quote,
      prefix: text.slice(Math.max(0, start - 32), start),
      suffix: text.slice(end, Math.min(text.length, end + 32)),
      start: start
    });
  }

  document.addEventListener('selectionchange', function () {
    clearTimeout(selectionTimer);
    selectionTimer = setTimeout(readSelection, 180);
  });

  /* ---------------- 暴露给 Kotlin ---------------- */

  api.setAnnotations = function (list) {
    anns = list || [];
    render();
  };

  api.clearSelection = function () {
    var sel = window.getSelection();
    if (sel) sel.removeAllRanges();
  };

  var flashTimer = null;

  api.scrollToAnnotation = function (id) {
    var range = locatedRanges[id];
    if (!range) {
      // 还没定位到（例如正文刚动态加载出来），重新渲染定位一次再试
      indexDirty = true;
      render();
      range = locatedRanges[id];
    }
    if (!range) return;
    var el = range.startContainer.parentElement;
    if (el && el.scrollIntoView) el.scrollIntoView({ block: 'center' });
    // 跳转后短暂加一层高亮闪烁提示位置；不动 DOM，也不影响原标注颜色
    if (window.CSS && CSS.highlights && typeof Highlight === 'function') {
      try {
        CSS.highlights.set('reader-flash', new Highlight(range));
        if (flashTimer) clearTimeout(flashTimer);
        flashTimer = setTimeout(function () {
          CSS.highlights.delete('reader-flash');
          flashTimer = null;
        }, 1500);
      } catch (e) {
        /* 忽略绘制异常 */
      }
    }
  };
})();
