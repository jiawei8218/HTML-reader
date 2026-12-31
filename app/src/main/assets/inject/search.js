/*
 * 文档内搜索。必须在 outline.js 之后注入（它扩展 window.__reader）。
 *
 * 和标注一样用 CSS Custom Highlight API 画高亮，不改 DOM ——
 * 找到的位置能正常选中复制，也不会破坏文档里的链接和锚点。
 * 命中结果由 Kotlin 侧的搜索栏控制和翻页，这里负责查找、高亮、滚动。
 */
(function () {
  var api = window.__reader;
  if (!api || api.__searchReady) return;
  api.__searchReady = true;

  /** 上限：单字符搜索可能命中上千次，全部建 Range 会明显卡顿 */
  var MAX_MATCHES = 500;

  var index = null;
  var indexDirty = false;
  var matches = [];
  var current = -1;
  var lastTerm = '';
  var lastCapped = false;

  // 页面里的 JS 后续插入正文时，索引要作废重建，否则新内容搜不到
  if (window.MutationObserver) {
    var refreshTimer = null;
    var boot = function () {
      var target = document.body || document.documentElement;
      if (!target) return;
      new MutationObserver(function () {
        indexDirty = true;
        // 正在搜索时同步刷新高亮位置，但保留当前序号、不滚动，避免抢走用户视线
        if (lastTerm) {
          if (refreshTimer) clearTimeout(refreshTimer);
          refreshTimer = setTimeout(function () {
            refreshTimer = null;
            if (!lastTerm) return;
            var prevCurrent = current;
            collect(lastTerm);
            if (matches.length) {
              current = prevCurrent >= 0 ? prevCurrent % matches.length : 0;
              paint();
            } else {
              current = -1;
              clearHighlights();
            }
            report();
          }, 700);
        }
      }).observe(target, { childList: true, characterData: true, subtree: true });
    };
    if (document.body) boot();
    else document.addEventListener('DOMContentLoaded', boot);
  }

  function post(payload) {
    try {
      ReaderBridge.postMessage(JSON.stringify(payload));
    } catch (e) {
      /* 桥不可用时搜索静默失效，正文仍可读 */
    }
  }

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
    var text = '';
    var n;
    while ((n = walker.nextNode())) {
      nodes.push({ node: n, start: text.length });
      text += n.nodeValue;
    }
    return { nodes: nodes, text: text };
  }

  function ensureIndex() {
    if (!index || indexDirty) {
      index = buildIndex();
      indexDirty = false;
    }
    return index;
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
    var endPos = start + length;                       // 匹配区间的右端点（不含）
    // 用最后一个命中字符反查结尾节点：若直接用 endPos 查，正好落在
    // 节点边界时会掉到下一节点的 offset 0，Range 跨到多余的空节点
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

  /* ---------------- 高亮 ---------------- */

  function highlightSupported() {
    return !!(window.CSS && CSS.highlights && typeof Highlight === 'function');
  }

  function paint() {
    if (!highlightSupported()) return;
    if (!matches.length) {
      CSS.highlights.delete('reader-search');
      CSS.highlights.delete('reader-search-current');
      return;
    }
    var rest = new Highlight();
    var cur = new Highlight();
    for (var i = 0; i < matches.length; i++) {
      var r = matches[i].range;
      if (!r) continue;
      if (i === current) cur.add(r);
      else rest.add(r);
    }
    CSS.highlights.set('reader-search', rest);
    CSS.highlights.set('reader-search-current', cur);
  }

  function clearHighlights() {
    if (!highlightSupported()) return;
    CSS.highlights.delete('reader-search');
    CSS.highlights.delete('reader-search-current');
  }

  function scrollToCurrent() {
    if (current < 0 || current >= matches.length) return;
    var m = matches[current];
    if (!m || !m.range) return;
    var el = m.range.startContainer.parentElement;
    if (el && el.scrollIntoView) {
      el.scrollIntoView({ block: 'center', inline: 'nearest' });
    }
  }

  function report() {
    post({
      type: 'search',
      term: lastTerm,
      total: matches.length,
      index: current,
      capped: lastCapped
    });
  }

  /* ---------------- 查找 ---------------- */

  function escapeRegExp(s) {
    return s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  }

  function collect(term) {
    matches = [];
    lastTerm = term;
    lastCapped = false;

    if (!term) return;

    var text = ensureIndex().text;
    var re;
    try {
      // 直接在原文上做忽略大小写的正则匹配，index 天然是原文偏移，
      // 不用先 toLowerCase（个别字符转小写后长度会变，偏移会错位）
      re = new RegExp(escapeRegExp(term), 'gi');
    } catch (e) {
      return;
    }

    var m;
    while ((m = re.exec(text)) !== null) {
      if (m[0].length === 0) {
        re.lastIndex++;
        continue;
      }
      matches.push({
        start: m.index,
        length: m[0].length,
        range: rangeOf(m.index, m[0].length)
      });
      if (matches.length >= MAX_MATCHES) {
        lastCapped = true;
        break;
      }
    }
  }

  function run(term) {
    term = term || '';
    collect(term);
    current = -1;

    if (!term) {
      clearHighlights();
      report();
      return;
    }

    if (matches.length) {
      current = 0;
      paint();
      scrollToCurrent();
    } else {
      clearHighlights();
    }
    report();
  }

  function step(delta) {
    if (!matches.length) return;
    current = (current + delta + matches.length) % matches.length;
    paint();
    scrollToCurrent();
    report();
  }

  function clear() {
    matches = [];
    current = -1;
    lastTerm = '';
    lastCapped = false;
    clearHighlights();
    report();
  }

  /** 仅供测试：让索引在下次查找时重建 */
  api.__invalidateIndex = function () {
    indexDirty = true;
  };

  /* ---------------- 暴露给 Kotlin ---------------- */

  api.search = run;
  api.searchStep = step;
  api.searchClear = clear;
})();
