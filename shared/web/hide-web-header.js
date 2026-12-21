// Shared "Hide web header" script for Antigravity shell clients.
// Usage: evaluate `(<this file>)(enabled)` where `enabled` is a boolean.
// This file is a function expression and intentionally has no trailing semicolon.
// The script self-gates to https://antigravity.google.com (and subdomains) so it never
// touches Google or GitHub OAuth pages. It is idempotent and reversible.
(function(enabled) {
  var host = '';
  var secure = false;
  try {
    host = (window.location.hostname || '').toLowerCase();
    secure = window.location.protocol === 'https:';
  } catch (e) {}
  if (!secure || (host !== 'antigravity.google.com' && !host.endsWith('.antigravity.google.com'))) {
    return;
  }

  var STYLE_ID = '__ag_shell_hide_header_style';
  var ATTR = 'data-ag-shell-hidden-header';
  var MARK = '__agShellHeaderHider';

  function unhide() {
    try {
      var hidden = document.querySelectorAll('[' + ATTR + ']');
      for (var i = 0; i < hidden.length; i++) {
        hidden[i].style.removeProperty('display');
        hidden[i].removeAttribute(ATTR);
      }
      var style = document.getElementById(STYLE_ID);
      if (style) style.remove();
    } catch (e) {}
    var state = window[MARK];
    if (state) {
      if (state.observer) state.observer.disconnect();
      if (state.timer) clearTimeout(state.timer);
      window[MARK] = null;
    }
  }

  function apply() {
    var state = window[MARK];
    if (!state || !state.enabled) return;
    try {
      var style = document.getElementById(STYLE_ID);
      if (!style) {
        style = document.createElement('style');
        style.id = STYLE_ID;
        (document.head || document.documentElement).appendChild(style);
      }
      style.textContent = 'ga-root .app-brand, .app-brand { display: none !important; }';
      var brand = document.querySelector('.app-brand, .app-brand-content, img.app-brand-logo, img[alt="Google Antigravity"]');
      if (!brand) return;
      var target = brand;
      var el = brand;
      for (var depth = 0; depth < 6 && el && el.parentElement; depth++) {
        var parent = el.parentElement;
        if (parent === document.body || parent === document.documentElement) break;
        var tag = parent.tagName;
        if (tag === 'GA-ROOT' || tag === 'MAIN' || parent.id === 'main-content') break;
        var rect = parent.getBoundingClientRect();
        if (rect.height > 0 && rect.height <= 140 &&
            rect.width >= Math.min(window.innerWidth * 0.75, 280) && rect.top <= 96) {
          target = parent;
          el = parent;
        } else {
          break;
        }
      }
      if (target && !target.hasAttribute(ATTR)) {
        target.setAttribute(ATTR, '1');
        target.style.setProperty('display', 'none', 'important');
      }
    } catch (e) {}
  }

  function schedule() {
    var state = window[MARK];
    if (!state || !state.enabled || state.timer) return;
    state.timer = setTimeout(function() {
      state.timer = 0;
      apply();
    }, 80);
  }

  if (!enabled) {
    unhide();
    return;
  }
  var state = window[MARK];
  if (!state) {
    state = { enabled: true, observer: null, timer: 0 };
    window[MARK] = state;
  }
  state.enabled = true;
  if (!state.observer) {
    try {
      state.observer = new MutationObserver(schedule);
      state.observer.observe(document.documentElement || document, { childList: true, subtree: true });
    } catch (e) {}
  }
  apply();
  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', apply, { once: true });
  }
})
