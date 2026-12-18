/**
 * Brick — Central API Client (api.js)
 * Robust fetch wrapper handling CSRF tokens, session state, and uniform errors.
 */

const Api = (() => {
  /**
   * Helper to get cookie value by name (used for XSRF-TOKEN)
   */
  function getCookie(name) {
    const value = `; ${document.cookie}`;
    const parts = value.split(`; ${name}=`);
    if (parts.length === 2) {
      return decodeURIComponent(parts.pop().split(';').shift());
    }
    return null;
  }

  /**
   * Performs an HTTP request with proper headers, credentials, and CSRF handling.
   */
  async function request(endpoint, options = {}) {
    const defaultHeaders = {
      'Accept': 'application/json',
      'Content-Type': 'application/json'
    };

    // Attach CSRF header on state-changing requests if token cookie is present
    const method = (options.method || 'GET').toUpperCase();
    if (['POST', 'PUT', 'DELETE', 'PATCH'].includes(method)) {
      const xsrfToken = getCookie('XSRF-TOKEN');
      if (xsrfToken) {
        defaultHeaders['X-XSRF-TOKEN'] = decodeURIComponent(xsrfToken);
      }
    }

    const { headers: customHeaders, ...restOptions } = options || {};
    const config = {
      method,
      ...restOptions,
      headers: {
        ...defaultHeaders,
        ...(customHeaders || {})
      },
      credentials: 'same-origin'
    };

    if (restOptions.body && typeof restOptions.body === 'object' && !(restOptions.body instanceof FormData)) {
      config.body = JSON.stringify(restOptions.body);
    }

    try {
      const response = await fetch(endpoint, config);

      // Handle session expiration / unauthorized
      if (response.status === 401) {
        const isAuthCheck = endpoint.includes('/api/auth/me') || endpoint.includes('/api/auth/login');
        if (!isAuthCheck) {
          Api.redirectToLogin();
        }
        const authErr = new Error('Unauthorized');
        authErr.status = 401;
        throw authErr;
      }

      let data = null;
      const contentType = response.headers.get('content-type');
      if (contentType && contentType.includes('application/json')) {
        data = await response.json();
      }

      if (!response.ok) {
        const errorMessage = (data && data.message) ? data.message : `Request failed with status ${response.status}`;
        const error = new Error(errorMessage);
        error.status = response.status;
        error.errors = (data && data.errors) ? data.errors : [];
        error.data = data;
        throw error;
      }

      if (data && typeof data === 'object' && 'success' in data && 'data' in data) {
        return data.data;
      }
      return data;

    } catch (err) {
      if (err.name === 'TypeError' && err.message.includes('fetch')) {
        const netErr = new Error('Network error. Unable to reach the server.');
        netErr.status = 0;
        throw netErr;
      }
      throw err;
    }
  }

  return {
    get: (endpoint, options = {}) => request(endpoint, { ...options, method: 'GET' }),
    post: (endpoint, body, options = {}) => request(endpoint, { ...options, method: 'POST', body }),
    put: (endpoint, body, options = {}) => request(endpoint, { ...options, method: 'PUT', body }),
    patch: (endpoint, body, options = {}) => request(endpoint, { ...options, method: 'PATCH', body }),
    delete: (endpoint, options = {}) => request(endpoint, { ...options, method: 'DELETE' }),
    getCsrfToken: () => getCookie('XSRF-TOKEN'),
    redirectToLogin: () => {
      if (window.__brickRedirectingToLogin) return;
      const path = window.location.pathname || '';
      if (path.includes('/pages/login-register/') || path.includes('/shared-profile-viewer.html')) {
        return;
      }
      window.__brickRedirectingToLogin = true;
      const loginBase = (typeof Company === 'function' ? Company('loginUrl') : '/pages/login-register/login/login.html');
      const target = path + (window.location.search || '');
      const sep = loginBase.includes('?') ? '&' : '?';
      window.location.href = target && target !== '/' ? `${loginBase}${sep}redirect=${encodeURIComponent(target)}` : loginBase;
    },
    csrfHeaders: (extra = {}) => {
      const headers = { ...extra };
      const token = getCookie('XSRF-TOKEN');
      if (token) headers['X-XSRF-TOKEN'] = token;
      return headers;
    }
  };
})();

window.csrfFetch = function (url, options = {}) {
  const opts = { ...options, credentials: options.credentials || 'same-origin' };
  const method = (opts.method || 'GET').toUpperCase();
  const headers = { ...(opts.headers || {}) };
  if (['POST', 'PUT', 'DELETE', 'PATCH'].includes(method)) {
    const rawCookie = (`; ${document.cookie}`).split('; XSRF-TOKEN=');
    if (rawCookie.length === 2) {
      headers['X-XSRF-TOKEN'] = decodeURIComponent(rawCookie.pop().split(';').shift());
    }
  }
  opts.headers = headers;
  return fetch(url, opts);
};

// Automatically attach X-XSRF-TOKEN on same-origin /api/** state-changing fetch() calls
if (!window.__brickCsrfFetchPatched && typeof window.fetch === 'function') {
  window.__brickCsrfFetchPatched = true;
  const nativeFetch = window.fetch.bind(window);
  const readXsrfCookie = () => {
    const rawCookie = (`; ${document.cookie}`).split('; XSRF-TOKEN=');
    return rawCookie.length === 2 ? decodeURIComponent(rawCookie.pop().split(';').shift()) : null;
  };
  window.fetch = async function (input, init = {}) {
    const urlStr = typeof input === 'string' ? input : (input && input.url ? input.url : '');
    const isSameOriginApi = urlStr.startsWith('/api/') || urlStr.startsWith(window.location.origin + '/api/');
    const method = ((init && init.method) || (input && typeof input !== 'string' && input.method) || 'GET').toUpperCase();
    let res;
    if (isSameOriginApi && ['POST', 'PUT', 'DELETE', 'PATCH'].includes(method)) {
      const nextInit = { ...init, credentials: (init && init.credentials) || 'same-origin' };
      const headers = new Headers((init && init.headers) || (input && typeof input !== 'string' ? input.headers : undefined) || {});
      if (!headers.has('X-XSRF-TOKEN')) {
        let token = readXsrfCookie();
        if (!token) {
          await nativeFetch('/api/auth/csrf', { credentials: 'same-origin' }).catch(() => {});
          token = readXsrfCookie();
        }
        if (token) {
          headers.set('X-XSRF-TOKEN', token);
        }
      }
      nextInit.headers = headers;
      res = await nativeFetch(input, nextInit);
    } else {
      res = await nativeFetch(input, init);
    }

    if (isSameOriginApi && res && res.status === 401) {
      const skipRedirect = urlStr.includes('/api/auth/me')
        || urlStr.includes('/api/auth/login')
        || urlStr.includes('/api/auth/csrf')
        || urlStr.includes('/api/public/')
        || urlStr.includes('/api/setup/');
      if (!skipRedirect && window.Api && typeof window.Api.redirectToLogin === 'function') {
        window.Api.redirectToLogin();
      }
    }
    return res;
  };
}

window.escapeHtml = window.escapeHtml || function (value) {
  return String(value ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
};

window.BrickUtils = window.BrickUtils || {
  esc: (value) => window.escapeHtml(value),
  escapeHtml: (value) => window.escapeHtml(value),
  getCsrfToken: () => (window.Api && typeof window.Api.getCsrfToken === 'function' ? window.Api.getCsrfToken() : null)
};

// Export globally for vanilla JS pages
window.Api = Api;

// Global bounded custom dropdown enhancer for all native <select> elements across pages
(function initGlobalBoundedSelects() {
  if (window.__brickGlobalSelectsInit) return;
  window.__brickGlobalSelectsInit = true;

  function ensureGlobalSelectStyles() {
    if (document.getElementById('brick-global-select-styles')) return;
    const style = document.createElement('style');
    style.id = 'brick-global-select-styles';
    style.textContent = `
      .brick-select-native-hidden {
        position: absolute !important;
        opacity: 0 !important;
        pointer-events: none !important;
        width: 0 !important;
        height: 0 !important;
        min-width: 0 !important;
        margin: 0 !important;
        padding: 0 !important;
        border: 0 !important;
      }
      .brick-ui-dropdown {
        position: relative;
        width: 100%;
        min-width: 0;
        max-width: 100%;
        font-family: inherit;
      }
      .brick-ui-trigger {
        width: 100%;
        min-height: 38px;
        padding: 0.42rem 0.75rem;
        font-family: inherit;
        font-size: 0.84rem;
        font-weight: 600;
        color: var(--dash-text-primary, #171717);
        background-color: var(--dash-bg-white, #FFFFFF);
        border: 1px solid var(--dash-border-strong, var(--dash-border, #DFDACF));
        border-radius: 10px;
        cursor: pointer;
        outline: none;
        display: flex;
        align-items: center;
        justify-content: space-between;
        gap: 0.5rem;
        text-align: left;
        box-sizing: border-box;
        transition: border-color 0.15s ease, box-shadow 0.15s ease;
      }
      .brick-ui-trigger:hover:not(:disabled),
      .brick-ui-trigger:focus-visible,
      .brick-ui-dropdown.open .brick-ui-trigger {
        border-color: var(--dash-text-primary, #171717);
        box-shadow: 0 0 0 3px var(--dash-accent-lime-light, rgba(212, 244, 67, 0.28));
      }
      .brick-ui-dropdown.is-disabled .brick-ui-trigger {
        opacity: 0.55;
        cursor: not-allowed;
      }
      .brick-ui-trigger-text {
        flex: 1;
        min-width: 0;
        overflow: hidden;
        text-overflow: ellipsis;
        white-space: nowrap;
      }
      .brick-ui-trigger-caret {
        flex-shrink: 0;
        color: var(--dash-text-muted, #6B7280);
        transition: transform 0.15s ease;
      }
      .brick-ui-dropdown.open .brick-ui-trigger-caret {
        transform: rotate(180deg);
      }
      .brick-ui-menu {
        display: none;
        position: absolute;
        top: calc(100% + 6px);
        left: 0;
        min-width: 100%;
        width: max-content;
        max-width: min(320px, calc(100vw - 2rem));
        max-height: 240px;
        overflow-y: auto;
        background: var(--dash-bg-white, #FFFFFF);
        border: 1px solid var(--dash-border-strong, var(--dash-border, #DFDACF));
        border-radius: 12px;
        box-shadow: 0 12px 28px rgba(17, 17, 15, 0.16);
        padding: 0.32rem;
        z-index: 600;
        box-sizing: border-box;
      }
      .brick-ui-menu.is-right {
        left: auto;
        right: 0;
      }
      .brick-ui-menu.is-up {
        top: auto;
        bottom: calc(100% + 6px);
      }
      .brick-ui-dropdown.open {
        z-index: 700;
      }
      .brick-ui-dropdown.open .brick-ui-menu {
        display: flex;
        flex-direction: column;
        gap: 0.15rem;
      }
      .brick-ui-option {
        width: 100%;
        text-align: left;
        border: none;
        background: transparent;
        border-radius: 8px;
        padding: 0.48rem 0.65rem;
        font-family: inherit;
        font-size: 0.8125rem;
        font-weight: 600;
        color: var(--dash-text-primary, #171717);
        cursor: pointer;
        display: flex;
        align-items: center;
        justify-content: space-between;
        gap: 0.5rem;
        box-sizing: border-box;
      }
      .brick-ui-option:hover:not(:disabled) {
        background: var(--dash-bg-search, #F3F0EA);
      }
      .brick-ui-option.is-selected {
        background: var(--dash-accent-lime, #DDF247);
        color: var(--dash-accent-lime-text, #111111);
      }
      .brick-ui-option:disabled {
        opacity: 0.45;
        cursor: not-allowed;
      }
      .brick-ui-option span:first-child {
        overflow: hidden;
        text-overflow: ellipsis;
        white-space: nowrap;
      }
      @media (max-width: 640px) {
        .brick-ui-menu {
          min-width: 100%;
          max-width: calc(100vw - 2.25rem);
        }
      }
    `;
    (document.head || document.documentElement).appendChild(style);
  }

  function closeAllGlobalDropdowns(exceptEl) {
    document.querySelectorAll('.brick-ui-dropdown.open').forEach((dd) => {
      if (dd !== exceptEl) {
        dd.classList.remove('open');
        const btn = dd.querySelector('.brick-ui-trigger');
        if (btn) btn.setAttribute('aria-expanded', 'false');
      }
    });
  }

  function shouldSkipSelect(selectEl) {
    if (!selectEl || selectEl.tagName !== 'SELECT' || selectEl.multiple) return true;
    if (selectEl.hasAttribute('data-native-select')) return true;
    if (selectEl._wsUiDropdown || selectEl.classList.contains('org-select-native-hidden')) return true;
    if (selectEl.closest('.ws-ui-dropdown, .custom-select, .uc-select-wrap')) return true;
    return false;
  }

  function syncGlobalSelect(selectEl) {
    if (shouldSkipSelect(selectEl) || selectEl._brickSyncing) return;
    selectEl._brickSyncing = true;
    try {
      ensureGlobalSelectStyles();
      let dd = selectEl._brickUiDropdown;
      if (!dd || !dd.isConnected) {
        dd = document.createElement('div');
        dd.className = 'brick-ui-dropdown';
        selectEl.classList.add('brick-select-native-hidden');
        selectEl.tabIndex = -1;
        selectEl.setAttribute('aria-hidden', 'true');
        selectEl.insertAdjacentElement('afterend', dd);
        selectEl._brickUiDropdown = dd;

        if (!selectEl._brickChangeBound) {
          selectEl._brickChangeBound = true;
          selectEl.addEventListener('change', () => syncGlobalSelect(selectEl));
        }
      }

      const isHidden = selectEl.style.display === 'none' || selectEl.classList.contains('d-none');
      dd.style.display = isHidden ? 'none' : '';
      dd.classList.toggle('is-disabled', Boolean(selectEl.disabled));

      const opts = Array.from(selectEl.options || []);
      const selectedOpt = opts.find((o) => o.selected) || opts[0];
      const selectedVal = selectedOpt ? selectedOpt.value : '';
      const selectedLabel = selectedOpt ? selectedOpt.textContent : 'Select...';

      const optionsHtml = opts.map((o) => {
        const isSel = o.value === selectedVal;
        const isDis = o.disabled ? 'disabled' : '';
        return `
          <button type="button" class="brick-ui-option ${isSel ? 'is-selected' : ''}" role="option" aria-selected="${isSel ? 'true' : 'false'}" data-value="${window.escapeHtml(o.value)}" ${isDis}>
            <span>${window.escapeHtml(o.textContent)}</span>
            ${isSel ? '<span aria-hidden="true">&#10003;</span>' : ''}
          </button>
        `;
      }).join('');

      dd.innerHTML = `
        <button type="button" class="brick-ui-trigger" aria-haspopup="listbox" aria-expanded="false" ${selectEl.disabled ? 'disabled' : ''}>
          <span class="brick-ui-trigger-text">${window.escapeHtml(selectedLabel)}</span>
          <svg class="brick-ui-trigger-caret" width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.3" stroke-linecap="round" stroke-linejoin="round"><polyline points="6 9 12 15 18 9"></polyline></svg>
        </button>
        <div class="brick-ui-menu" role="listbox">${optionsHtml}</div>
      `;

      const trigger = dd.querySelector('.brick-ui-trigger');
      const menu = dd.querySelector('.brick-ui-menu');
      if (trigger && menu) {
        trigger.addEventListener('click', (e) => {
          e.stopPropagation();
          if (selectEl.disabled) return;
          const willOpen = !dd.classList.contains('open');
          closeAllGlobalDropdowns(dd);
          if (willOpen) {
            menu.classList.remove('is-right', 'is-up');
            dd.classList.add('open');
            trigger.setAttribute('aria-expanded', 'true');
            const rect = menu.getBoundingClientRect();
            if (rect.right > window.innerWidth - 10) {
              menu.classList.add('is-right');
            }
            if (rect.bottom > window.innerHeight - 16) {
              menu.classList.add('is-up');
            }
          } else {
            dd.classList.remove('open');
            trigger.setAttribute('aria-expanded', 'false');
          }
        });
      }

      dd.querySelectorAll('.brick-ui-option').forEach((btn) => {
        btn.addEventListener('click', (e) => {
          e.stopPropagation();
          if (btn.disabled) return;
          const val = btn.getAttribute('data-value') ?? '';
          closeAllGlobalDropdowns(null);
          if (selectEl.value !== val) {
            selectEl.value = val;
            selectEl.dispatchEvent(new Event('change', { bubbles: true }));
          } else {
            syncGlobalSelect(selectEl);
          }
        });
      });
    } finally {
      selectEl._brickSyncing = false;
    }
  }

  let globalEventsBound = false;
  function enhanceAllGlobalSelects(root = document) {
    if (!globalEventsBound) {
      globalEventsBound = true;
      document.addEventListener('click', (e) => {
        if (!e.target.closest('.brick-ui-dropdown')) {
          closeAllGlobalDropdowns(null);
        }
      });
      document.addEventListener('keydown', (e) => {
        if (e.key === 'Escape') closeAllGlobalDropdowns(null);
      });
    }
    if (!root || !root.querySelectorAll) return;
    root.querySelectorAll('select').forEach((sel) => syncGlobalSelect(sel));
  }
  window.refreshGlobalSelects = enhanceAllGlobalSelects;

  function startObserver() {
    enhanceAllGlobalSelects(document);
    if (!document.body) return;
    let rafId = 0;
    const pendingSelects = new Set();
    let scanAll = false;

    const observer = new MutationObserver((mutations) => {
      let dirty = false;
      mutations.forEach((m) => {
        if (m.target && m.target.tagName === 'SELECT') {
          pendingSelects.add(m.target);
          dirty = true;
          return;
        }
        if (m.type === 'attributes' && m.target && m.target.tagName === 'SELECT') {
          pendingSelects.add(m.target);
          dirty = true;
          return;
        }
        const added = Array.from(m.addedNodes || []);
        for (const n of added) {
          if (n.nodeType !== 1) continue;
          if (n.classList.contains('brick-ui-dropdown') || n.classList.contains('ws-ui-dropdown')) continue;
          if (n.tagName === 'SELECT' || (n.querySelector && n.querySelector('select'))) {
            scanAll = true;
            dirty = true;
            break;
          }
        }
      });
      if (!dirty) return;
      cancelAnimationFrame(rafId);
      rafId = requestAnimationFrame(() => {
        if (scanAll) {
          scanAll = false;
          pendingSelects.clear();
          enhanceAllGlobalSelects(document);
        } else {
          pendingSelects.forEach((sel) => syncGlobalSelect(sel));
          pendingSelects.clear();
        }
      });
    });

    observer.observe(document.body, {
      childList: true,
      subtree: true,
      attributes: true,
      attributeFilter: ['disabled', 'style', 'class']
    });
  }

  if (!document.getElementById('brick-loader-js') && !window.BrickLoader) {
    const loaderScript = document.createElement('script');
    loaderScript.id = 'brick-loader-js';
    loaderScript.src = '/fragments/loader/loader.js?v=1';
    (document.head || document.documentElement).appendChild(loaderScript);
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', startObserver);
  } else {
    startObserver();
  }
})();
