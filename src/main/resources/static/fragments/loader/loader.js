/**
 * BRICK — Global Page & Navigation Loading Screen (loader.js)
 * Path: /fragments/loader/loader.js
 */
(function (window) {
  'use strict';

  if (window.BrickLoader) return;

  const LOADER_ID = 'brick-page-loader';
  const MIN_SHOW_MS = 180;
  const SAFETY_TIMEOUT_MS = 4000;

  let shownAt = Date.now();
  let hideTimer = null;
  let safetyTimer = null;

  function ensureStylesheet() {
    if (document.getElementById('brick-loader-css')) return;
    const link = document.createElement('link');
    link.id = 'brick-loader-css';
    link.rel = 'stylesheet';
    link.href = '/fragments/loader/loader.css?v=1';
    (document.head || document.documentElement).appendChild(link);
  }

  function ensureElement() {
    let el = document.getElementById(LOADER_ID);
    if (el) return el;

    el = document.createElement('div');
    el.id = LOADER_ID;
    el.className = 'brick-page-loader';
    el.setAttribute('role', 'status');
    el.setAttribute('aria-live', 'polite');
    el.setAttribute('aria-label', 'Loading');
    el.innerHTML = `
      <div class="brick-loader-card">
        <div class="brick-loader-mark" aria-hidden="true">
          <span class="brick-loader-block"></span>
          <span class="brick-loader-block"></span>
          <span class="brick-loader-block"></span>
          <span class="brick-loader-block"></span>
        </div>
        <div class="brick-loader-brand">brick<span>.</span></div>
        <p class="brick-loader-status" id="brick-loader-status">Loading workspace...</p>
        <div class="brick-loader-track" aria-hidden="true">
          <div class="brick-loader-bar"></div>
        </div>
      </div>
    `;

    const mountTarget = document.body || document.documentElement;
    if (mountTarget) {
      mountTarget.appendChild(el);
    }
    return el;
  }

  function setMessage(message) {
    const statusEl = document.getElementById('brick-loader-status');
    if (statusEl && message) {
      statusEl.textContent = String(message);
    }
  }

  function scheduleSafetyHide() {
    clearTimeout(safetyTimer);
    safetyTimer = setTimeout(() => {
      hide(true);
    }, SAFETY_TIMEOUT_MS);
  }

  function show(message) {
    ensureStylesheet();
    const el = ensureElement();
    clearTimeout(hideTimer);
    if (message) setMessage(message);
    shownAt = Date.now();
    el.classList.remove('is-hidden');
    scheduleSafetyHide();
  }

  function hide(immediate = false) {
    const el = document.getElementById(LOADER_ID);
    if (!el) return;
    clearTimeout(hideTimer);
    clearTimeout(safetyTimer);

    const elapsed = Date.now() - shownAt;
    const delay = immediate ? 0 : Math.max(0, MIN_SHOW_MS - elapsed);

    hideTimer = setTimeout(() => {
      el.classList.add('is-hidden');
    }, delay);
  }

  async function wrap(promiseOrFn, message) {
    show(message || 'Loading...');
    try {
      const target = typeof promiseOrFn === 'function' ? promiseOrFn() : promiseOrFn;
      return await target;
    } finally {
      hide();
    }
  }

  function bindNavigationTransitions() {
    document.addEventListener('click', (e) => {
      if (e.defaultPrevented || e.metaKey || e.ctrlKey || e.shiftKey || e.altKey) return;
      const anchor = e.target.closest('a[href]');
      if (!anchor) return;

      const href = anchor.getAttribute('href') || '';
      if (!href || href.startsWith('#') || href.startsWith('javascript:') || href.startsWith('mailto:') || href.startsWith('tel:')) {
        return;
      }
      if (anchor.hasAttribute('download') || (anchor.getAttribute('target') && anchor.getAttribute('target') !== '_self')) {
        return;
      }

      try {
        const dest = new URL(href, window.location.origin);
        if (dest.origin !== window.location.origin) return;
        if (dest.pathname === window.location.pathname && dest.search === window.location.search) return;
        show('Opening page...');
      } catch (_) {
        // Ignore malformed URLs
      }
    });

    window.addEventListener('pageshow', (e) => {
      if (e.persisted) hide(true);
    });
  }

  // Mount immediately on script evaluation
  ensureStylesheet();
  if (document.body) {
    show('Loading workspace...');
  } else {
    document.addEventListener('DOMContentLoaded', () => show('Loading workspace...'), { once: true });
  }

  if (document.readyState === 'complete') {
    hide();
  } else {
    window.addEventListener('load', () => hide(), { once: true });
    document.addEventListener('DOMContentLoaded', () => {
      setTimeout(() => hide(), 350);
    }, { once: true });
  }

  bindNavigationTransitions();

  window.BrickLoader = {
    show,
    hide,
    wrap,
    setMessage
  };
})(window);
