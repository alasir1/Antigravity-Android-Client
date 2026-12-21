// Shared scroll-state tracker for Antigravity shell clients.
// Usage: evaluate `(<this file>)('<bridgeName>')` in a page that exposes a JS bridge
// `window[bridgeName].setCanScrollUp(boolean)` (Android main WebView today; other
// WebView-based ports can provide the same one-method bridge).
// Tracks the window plus any inner vertical scroll container (e.g. Antigravity's
// `.ga-content` pane) so pull-to-refresh only arms at the true top of the page.
// This file is a function expression and intentionally has no trailing semicolon.
(function(bridgeName) {
  var BRIDGE = window[bridgeName];
  if (!BRIDGE || typeof BRIDGE.setCanScrollUp !== 'function') return;
  var existing = window.__agShellScrollTracker;
  if (existing && typeof existing.refresh === 'function') {
    try { existing.refresh(); } catch (e) {}
    return;
  }
  var scrolled = [];
  var last = null;
  function indexOfEl(el) {
    for (var i = 0; i < scrolled.length; i++) {
      if (scrolled[i] === el) return i;
    }
    return -1;
  }
  function addEl(el) {
    if (!el || el.nodeType !== 1) return;
    if (el === document.documentElement || el === document.body) return;
    if (indexOfEl(el) === -1) scrolled.push(el);
  }
  function anyScrolled() {
    var root = document.scrollingElement || document.documentElement;
    if ((window.scrollY || window.pageYOffset || 0) > 0) return true;
    if (root && root.scrollTop > 0) return true;
    if (document.body && document.body.scrollTop > 0) return true;
    for (var i = scrolled.length - 1; i >= 0; i--) {
      var el = scrolled[i];
      if (!el || !el.isConnected) { scrolled.splice(i, 1); continue; }
      if (el.scrollTop > 0) return true;
      scrolled.splice(i, 1);
    }
    return false;
  }
  function report() {
    var can = anyScrolled();
    if (can === last) return;
    last = can;
    try { BRIDGE.setCanScrollUp(can); } catch (e) {}
  }
  function onScroll(ev) {
    var target = ev && ev.target;
    if (target && target.nodeType === 1 && target.scrollTop > 0) addEl(target);
    report();
  }
  function scan() {
    try {
      var nodes = document.querySelectorAll('*');
      for (var i = 0; i < nodes.length; i++) {
        if (nodes[i].scrollTop > 0) addEl(nodes[i]);
      }
    } catch (e) {}
  }
  window.__agShellScrollTracker = { refresh: report };
  document.addEventListener('scroll', onScroll, true);
  window.addEventListener('scroll', report, { passive: true });
  document.addEventListener('touchstart', report, { passive: true, capture: true });
  document.addEventListener('touchend', report, { passive: true, capture: true });
  scan();
  report();
})
