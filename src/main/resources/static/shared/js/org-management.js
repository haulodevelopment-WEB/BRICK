/**
 * BRICK — Shared Department & Team UI Helpers
 * Path: /shared/js/org-management.js
 */
const OrgUI = (() => {
  const ICONS = {
    building: '<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><rect x="4" y="2" width="16" height="20" rx="2"/><line x1="9" y1="22" x2="9" y2="12"/><line x1="15" y1="22" x2="15" y2="12"/><path d="M9 6h.01M15 6h.01M9 9h.01M15 9h.01"/></svg>',
    code: '<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="16 18 22 12 16 6"/><polyline points="8 6 2 12 8 18"/></svg>',
    palette: '<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="13.5" cy="6.5" r=".5"/><circle cx="17.5" cy="10.5" r=".5"/><circle cx="8.5" cy="7.5" r=".5"/><circle cx="6.5" cy="12.5" r=".5"/><path d="M12 2C6.5 2 2 6.5 2 12s4.5 10 10 10c.9 0 1.7-.8 1.7-1.7 0-.4-.2-.8-.4-1.1-.3-.3-.4-.7-.4-1.1 0-.9.8-1.7 1.7-1.7H17c2.8 0 5-2.2 5-5 0-4.9-4.5-9.4-10-9.4z"/></svg>',
    megaphone: '<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="m3 11 18-5v12L3 14v-3z"/><path d="M11.6 16.8a3 3 0 1 1-5.8-1.6"/></svg>',
    'trending-up': '<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="23 6 13.5 15.5 8.5 10.5 1 18"/><polyline points="17 6 23 6 23 12"/></svg>',
    users: '<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M23 21v-2a4 4 0 0 0-3-3.87"/><path d="M16 3.13a4 4 0 0 1 0 7.75"/></svg>',
    wallet: '<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M21 12V7H5a2 2 0 0 1 0-4h14v4"/><path d="M3 5v14a2 2 0 0 0 2 2h16v-5"/><path d="M18 12a2 2 0 0 0 0 4h4v-4Z"/></svg>',
    cog: '<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 1 1-4 0v-.09A1.65 1.65 0 0 0 9 19.4a1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 1 1 0-4h.09A1.65 1.65 0 0 0 4.6 9a1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 1 1 2.83-2.83l.06.06a1.65 1.65 0 0 0 1.82.33H9a1.65 1.65 0 0 0 1-1.51V3a2 2 0 1 1 4 0v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 1 1 2.83 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82V9c.26.604.852.997 1.51 1H21a2 2 0 1 1 0 4h-.09a1.65 1.65 0 0 0-1.51 1z"/></svg>',
    headphones: '<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M3 18v-6a9 9 0 0 1 18 0v6"/><path d="M21 19a2 2 0 0 1-2 2h-1a2 2 0 0 1-2-2v-3a2 2 0 0 1 2-2h3zM3 19a2 2 0 0 0 2 2h1a2 2 0 0 0 2-2v-3a2 2 0 0 0-2-2H3z"/></svg>',
    layers: '<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polygon points="12 2 2 7 12 12 22 7 12 2"/><polyline points="2 17 12 22 22 17"/><polyline points="2 12 12 17 22 12"/></svg>',
    rocket: '<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M4.5 16.5c-1.5 1.26-2 5-2 5s3.74-.5 5-2c.71-.84.7-2.13-.09-2.91a2.18 2.18 0 0 0-2.91-.09z"/><path d="m12 15-3-3a22 22 0 0 1 2-3.95A12.88 12.88 0 0 1 22 2c0 2.72-.78 7.5-6 11a22.35 22.35 0 0 1-4 2z"/></svg>',
    shield: '<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/></svg>',
    compass: '<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="12" r="10"/><polygon points="16.24 7.76 14.12 14.12 7.76 16.24 9.88 9.88 16.24 7.76"/></svg>',
    sparkles: '<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="m12 3-1.9 5.8a2 2 0 0 1-1.3 1.3L3 12l5.8 1.9a2 2 0 0 1 1.3 1.3L12 21l1.9-5.8a2 2 0 0 1 1.3-1.3L21 12l-5.8-1.9a2 2 0 0 1-1.3-1.3L12 3z"/></svg>',
    briefcase: '<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><rect x="2" y="7" width="20" height="14" rx="2"/><path d="M16 21V5a2 2 0 0 0-2-2h-4a2 2 0 0 0-2 2v16"/></svg>',
    cpu: '<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><rect x="4" y="4" width="16" height="16" rx="2"/><rect x="9" y="9" width="6" height="6"/><line x1="9" y1="1" x2="9" y2="4"/><line x1="15" y1="1" x2="15" y2="4"/><line x1="9" y1="20" x2="9" y2="23"/><line x1="15" y1="20" x2="15" y2="23"/></svg>'
  };

  function esc(str) { return window.BrickUtils ? window.BrickUtils.esc(str) : String(str ?? ''); }

  async function initShell() {
    const loadFrag = async (url, targetId) => {
      const target = document.getElementById(targetId);
      if (!target) return;
      const cacheUrl = url + (url.includes('?') ? '&' : '?') + 't=' + Date.now();
      const res = await fetch(cacheUrl);
      if (res.ok) target.innerHTML = await res.text();
    };
    await Promise.all([
      loadFrag('/fragments/sidebar/sidebar.html?v=23', 'sidebar-mount'),
      loadFrag('/fragments/navbar/navbar.html?v=15', 'navbar-mount')
    ]);

    let user = null;
    if (window.Auth && typeof Auth.checkSession === 'function') {
      try {
        user = await Auth.checkSession();
      } catch (e) {
        user = null;
      }
    }
    if (!user) {
      try {
        const res = await fetch('/api/auth/me', { credentials: 'same-origin' });
        if (res.ok) {
          const payload = await res.json();
          user = (payload && payload.data) ? payload.data : payload;
        }
      } catch (e) {
        user = null;
      }
    }
    if (!user) {
      window.location.href = '/pages/login-register/login/login.html?redirect=' + encodeURIComponent(window.location.pathname + window.location.search);
      return null;
    }

    if (window.Sidebar && typeof Sidebar.init === 'function') Sidebar.init(user);
    if (window.Navbar && typeof Navbar.init === 'function') Navbar.init(user);
    return user;
  }

  async function apiFetch(url, options = {}) {
    const method = (options.method || 'GET').toUpperCase();
    const xsrfHeaders = ['POST', 'PUT', 'PATCH', 'DELETE'].includes(method) && window.Api
      ? window.Api.csrfHeaders({})
      : {};
    const headers = {
      Accept: 'application/json',
      ...(options.body && !(options.body instanceof FormData) ? { 'Content-Type': 'application/json' } : {}),
      ...xsrfHeaders,
      ...(options.headers || {})
    };
    const res = await fetch(url, {
      method,
      headers,
      credentials: 'same-origin',
      body: options.body && !(options.body instanceof FormData) && typeof options.body === 'object'
        ? JSON.stringify(options.body)
        : options.body
    });

    if (res.status === 401) {
      window.location.href = '/pages/login-register/login/login.html';
      throw new Error('Authentication required');
    }

    let json = null;
    const ct = res.headers.get('content-type') || '';
    if (ct.includes('application/json')) {
      json = await res.json();
    }

    if (!res.ok) {
      const msg = (json && (json.message || json.error || (Array.isArray(json.errors) && json.errors[0])))
        || `Request failed (${res.status})`;
      const err = new Error(msg);
      err.status = res.status;
      err.payload = json;
      throw err;
    }
    return json;
  }

  async function uploadImage(file, scope) {
    const fd = new FormData();
    fd.append('file', file);
    return apiFetch(`/api/uploads/images?scope=${encodeURIComponent(scope)}`, {
      method: 'POST',
      body: fd
    });
  }

  function resolveIdFromUrl(segmentPrefix) {
    const params = new URLSearchParams(window.location.search);
    if (params.get('id')) return params.get('id');
    const parts = window.location.pathname.split('/').filter(Boolean);
    const idx = parts.indexOf(segmentPrefix);
    if (idx !== -1 && parts[idx + 1]) return parts[idx + 1];
    return parts[parts.length - 1] || null;
  }

  function renderIconSvg(name, imageUrl) {
    if (imageUrl) {
      return `<img src="${esc(imageUrl)}" alt="Cover" />`;
    }
    return ICONS[name] || ICONS.building;
  }

  function renderIconPicker(containerId, iconList, selectedIcon, onSelect) {
    const el = document.getElementById(containerId);
    if (!el) return;
    el.innerHTML = iconList.map(key => `
      <button type="button" class="org-icon-choice ${key === selectedIcon ? 'selected' : ''}" data-icon="${esc(key)}" title="${esc(key)}">
        ${ICONS[key] || ICONS.building}
      </button>
    `).join('');
    el.querySelectorAll('.org-icon-choice').forEach(btn => {
      btn.addEventListener('click', () => {
        el.querySelectorAll('.org-icon-choice').forEach(b => b.classList.remove('selected'));
        btn.classList.add('selected');
        if (onSelect) onSelect(btn.getAttribute('data-icon'));
      });
    });
  }

  function generateCodePreview(name, prefixLabel) {
    const clean = (name || '').replace(/[^a-zA-Z0-9]/g, '').toUpperCase();
    const short = (clean + prefixLabel).substring(0, 4);
    return `${prefixLabel}-${short}-01`;
  }

  function formatStatusBadge(status) {
    const s = String(status || 'ACTIVE').toUpperCase();
    const cls = s === 'ACTIVE' ? 'org-status-pill--active' : 'org-status-pill--archived';
    const label = s === 'ACTIVE' ? 'Active' : s.charAt(0) + s.slice(1).toLowerCase();
    return `<span class="org-status-pill ${cls}">${esc(label)}</span>`;
  }

  function formatVisibilityBadge(vis) {
    const v = String(vis || 'ORGANIZATION_WIDE').toUpperCase();
    const isRestricted = v === 'RESTRICTED';
    return `<span class="org-vis-pill ${isRestricted ? 'org-vis-pill--restricted' : ''}">${isRestricted ? 'Restricted' : 'Organization-wide'}</span>`;
  }

  function formatDate(iso) {
    if (!iso) return '--';
    const d = new Date(iso);
    if (Number.isNaN(d.getTime())) return String(iso);
    return d.toLocaleDateString(undefined, { month: 'short', day: 'numeric', year: 'numeric' });
  }

  function formatDateTime(iso) {
    if (!iso) return '--';
    const d = new Date(iso);
    if (Number.isNaN(d.getTime())) return String(iso);
    return d.toLocaleString(undefined, { month: 'short', day: 'numeric', hour: '2-digit', minute: '2-digit' });
  }

  function openModal(id) {
    const el = document.getElementById(id);
    if (el) el.classList.add('open');
  }

  function closeModal(id) {
    const el = document.getElementById(id);
    if (el) el.classList.remove('open');
  }

  function showToast(msg, isError = false) {
    let toast = document.getElementById('org-global-toast');
    if (!toast) {
      toast = document.createElement('div');
      toast.id = 'org-global-toast';
      toast.className = 'org-toast';
      document.body.appendChild(toast);
    }
    toast.textContent = msg;
    toast.classList.toggle('org-toast--error', Boolean(isError));
    toast.classList.add('show');
    clearTimeout(toast._timer);
    toast._timer = setTimeout(() => toast.classList.remove('show'), 3600);
  }

  const CARD_THEMES = ['lavender', 'peach', 'blue', 'green'];
  const PAGE_SIZE = 10;

  function statusBadgeClass(status) {
    const s = (status || 'ACTIVE').toUpperCase();
    if (s === 'ACTIVE') return 'org-meta-badge--active';
    if (s === 'ARCHIVED' || s === 'DEACTIVATED') return 'org-meta-badge--danger';
    return 'org-meta-badge--warn';
  }

  function applyViewMode({ mode, storageKey, btnCards, btnTable, cardsEl, tableEl }) {
    const normalized = mode === 'table' ? 'table' : 'cards';
    if (storageKey) localStorage.setItem(storageKey, normalized);
    if (btnCards) btnCards.classList.toggle('active', normalized === 'cards');
    if (btnTable) btnTable.classList.toggle('active', normalized === 'table');
    if (cardsEl) cardsEl.style.display = normalized === 'cards' ? 'grid' : 'none';
    if (tableEl) tableEl.style.display = normalized === 'table' ? 'block' : 'none';
    return normalized;
  }

  function renderPaginationBar({ barEl, infoEl, controlsEl, total, currentPage, pageSize = PAGE_SIZE, onPageChange }) {
    if (!barEl || !infoEl || !controlsEl) return;
    if (!total) {
      barEl.style.display = 'none';
      return;
    }

    const totalPages = Math.max(1, Math.ceil(total / pageSize));
    const safePage = Math.min(Math.max(1, currentPage), totalPages);
    const startIdx = (safePage - 1) * pageSize;
    const from = startIdx + 1;
    const to = Math.min(startIdx + pageSize, total);

    barEl.style.display = 'flex';
    if (totalPages <= 1) {
      infoEl.textContent = `Showing ${from}–${to} of ${total}`;
      controlsEl.innerHTML = '';
      controlsEl.style.display = 'none';
      return;
    }

    infoEl.textContent = `Showing ${from}–${to} of ${total} (${pageSize} per page)`;
    controlsEl.style.display = 'inline-flex';

    const btns = [];
    btns.push(`<button type="button" class="org-page-btn" data-page="${safePage - 1}" ${safePage <= 1 ? 'disabled' : ''}>Prev</button>`);
    for (let p = 1; p <= totalPages; p++) {
      btns.push(`<button type="button" class="org-page-btn ${p === safePage ? 'active' : ''}" data-page="${p}">${p}</button>`);
    }
    btns.push(`<button type="button" class="org-page-btn" data-page="${safePage + 1}" ${safePage >= totalPages ? 'disabled' : ''}>Next</button>`);

    controlsEl.innerHTML = btns.join('');
    controlsEl.querySelectorAll('.org-page-btn').forEach(btn => {
      btn.addEventListener('click', () => {
        const next = parseInt(btn.dataset.page, 10);
        if (!Number.isNaN(next) && next >= 1 && next <= totalPages && next !== safePage && typeof onPageChange === 'function') {
          onPageChange(next);
        }
      });
    });
  }

  function createCollectionController({
    storageKey,
    defaultMode = 'cards',
    btnCards,
    btnTable,
    cardsEl,
    tableEl,
    paginationBar,
    paginationInfo,
    paginationControls,
    pageSize = PAGE_SIZE,
    renderCards,
    renderTable,
    scrollTarget
  }) {
    let items = [];
    let currentPage = 1;
    let mode = (storageKey && localStorage.getItem(storageKey)) || defaultMode;
    mode = mode === 'table' ? 'table' : 'cards';

    const syncMode = (nextMode) => {
      mode = applyViewMode({
        mode: nextMode,
        storageKey,
        btnCards,
        btnTable,
        cardsEl,
        tableEl
      });
    };

    if (btnCards) btnCards.addEventListener('click', () => syncMode('cards'));
    if (btnTable) btnTable.addEventListener('click', () => syncMode('table'));
    syncMode(mode);

    const render = () => {
      const total = items.length;
      const totalPages = Math.max(1, Math.ceil(total / pageSize));
      if (currentPage > totalPages) currentPage = totalPages;
      if (currentPage < 1) currentPage = 1;

      const startIdx = (currentPage - 1) * pageSize;
      const paged = items.slice(startIdx, startIdx + pageSize);

      if (typeof renderCards === 'function') renderCards(paged, total);
      if (typeof renderTable === 'function') renderTable(paged, total);
      renderPaginationBar({
        barEl: paginationBar,
        infoEl: paginationInfo,
        controlsEl: paginationControls,
        total,
        currentPage,
        pageSize,
        onPageChange: (next) => {
          currentPage = next;
          render();
          if (scrollTarget && typeof scrollTarget.scrollIntoView === 'function') {
            scrollTarget.scrollIntoView({ behavior: 'smooth', block: 'start' });
          }
        }
      });
    };

    return {
      setItems(nextItems, resetPage = true) {
        items = Array.isArray(nextItems) ? nextItems : [];
        if (resetPage) currentPage = 1;
        render();
      },
      setPage(nextPage) {
        currentPage = nextPage;
        render();
      },
      setMode: syncMode,
      getMode: () => mode,
      render
    };
  }

  function renderDepartmentTeamsAndMembers(listEl, { teams = [], members = [], query = '', summaryEl = null } = {}) {
    if (!listEl) return;
    const q = (query || '').trim().toLowerCase();
    const assignedEmpIds = new Set();
    let totalTeamMembers = 0;

    const renderMemberCard = (m, roleLabel) => `
      <a class="dept-member-card" href="/workspace/employees/${esc(m.employeeId)}">
        <div class="dept-member-left">
          <span class="org-avatar">${esc(m.initials || 'EM')}</span>
          <div class="dept-member-info">
            <div class="dept-member-name">${esc(m.fullName)}</div>
            <div class="dept-member-title">${esc(m.jobTitle || m.email || 'Member')}</div>
          </div>
        </div>
        <span class="dept-member-role-chip">${esc(roleLabel || 'Member')}</span>
      </a>`;

    const blocksHtml = teams.map(team => {
      const tMembers = Array.isArray(team.members) ? team.members : [];
      tMembers.forEach(m => { if (m.employeeId) assignedEmpIds.add(m.employeeId); });
      totalTeamMembers += tMembers.length;

      const teamMatches = !q
        || (team.name || '').toLowerCase().includes(q)
        || (team.code || '').toLowerCase().includes(q)
        || (team.teamLeadName || '').toLowerCase().includes(q);

      const filteredMembers = q && !teamMatches
        ? tMembers.filter(m =>
            (m.fullName || '').toLowerCase().includes(q)
            || (m.jobTitle || '').toLowerCase().includes(q)
            || (m.memberRole || '').toLowerCase().includes(q)
            || (m.email || '').toLowerCase().includes(q))
        : tMembers;

      if (q && !teamMatches && filteredMembers.length === 0) {
        return '';
      }

      const membersGrid = filteredMembers.length > 0
        ? `<div class="dept-members-grid">${filteredMembers.map(m => renderMemberCard(m, m.memberRole)).join('')}</div>`
        : '<div class="dept-empty-note" style="padding:10px;">No active members assigned to this team yet.</div>';

      return `
        <div class="dept-team-block">
          <div class="dept-team-block-head">
            <div>
              <div class="dept-team-title-row">
                <span class="dept-team-name">${esc(team.name)}</span>
                <span class="org-code-chip">${esc(team.code)}</span>
                <span class="org-badge">${esc(team.status || 'ACTIVE')}</span>
              </div>
              <div class="dept-team-meta">
                Lead: <strong>${esc(team.teamLeadName || 'Unassigned')}</strong> &middot; ${tMembers.length} member(s)
              </div>
            </div>
            <a class="dept-team-link" href="/workspace/teams/${esc(team.id)}">Open Team &rarr;</a>
          </div>
          ${membersGrid}
        </div>`;
    }).filter(Boolean);

    const directOnly = members.filter(dm => dm.employeeId && !assignedEmpIds.has(dm.employeeId));
    const filteredDirect = q
      ? directOnly.filter(m =>
          (m.fullName || '').toLowerCase().includes(q)
          || (m.jobTitle || '').toLowerCase().includes(q)
          || (m.departmentRole || '').toLowerCase().includes(q)
          || (m.email || '').toLowerCase().includes(q))
      : directOnly;

    if (filteredDirect.length > 0) {
      blocksHtml.push(`
        <div class="dept-team-block">
          <div class="dept-team-block-head">
            <div>
              <div class="dept-team-title-row">
                <span class="dept-team-name">Unassigned to a Team</span>
                <span class="org-code-chip">DEPARTMENT ROSTER</span>
              </div>
              <div class="dept-team-meta">${directOnly.length} member(s) directly in department</div>
            </div>
          </div>
          <div class="dept-members-grid">${filteredDirect.map(m => renderMemberCard(m, m.departmentRole)).join('')}</div>
        </div>`);
    }

    const distinctCount = new Set([...assignedEmpIds, ...directOnly.map(m => m.employeeId)]).size;
    if (summaryEl) {
      summaryEl.textContent = `${teams.length} Team${teams.length === 1 ? '' : 's'} · ${distinctCount} Distinct Member${distinctCount === 1 ? '' : 's'} (${totalTeamMembers} team assignments)`;
    }

    listEl.innerHTML = blocksHtml.length > 0
      ? blocksHtml.join('')
      : '<div class="dept-empty-note">No teams or team members found for this department.</div>';
  }

  /* ========================================================================
     AUTOMATIC CUSTOM DROPDOWNS FOR ALL .org-select ELEMENTS
     Replaces OS-native <select> popups that overflow mobile viewports.
     ======================================================================== */
  let uiDropdownGlobalBound = false;
  let uiDropdownObserver = null;

  function closeAllUiDropdowns(exceptEl) {
    document.querySelectorAll('.ws-ui-dropdown.open').forEach(dd => {
      if (dd !== exceptEl) {
        dd.classList.remove('open');
        const btn = dd.querySelector('.ws-ui-trigger');
        if (btn) btn.setAttribute('aria-expanded', 'false');
      }
    });
  }

  function syncCustomSelect(selectEl) {
    if (!selectEl || selectEl.multiple) return;
    if (selectEl._brickUiDropdown || selectEl.classList.contains('brick-select-native-hidden')) {
      if (selectEl._wsUiDropdown) {
        selectEl._wsUiDropdown.remove();
        selectEl._wsUiDropdown = null;
      }
      return;
    }
    let dd = selectEl._wsUiDropdown;
    if (dd && dd.classList.contains('open')) return;
    if (!dd || !dd.isConnected) {
      dd = document.createElement('div');
      dd.className = 'ws-ui-dropdown';
      if (selectEl.classList.contains('ws-control-select')) dd.classList.add('ws-control-select');
      if (selectEl.classList.contains('ws-mini-select')) dd.classList.add('ws-mini-select');
      selectEl.classList.add('org-select-native-hidden');
      selectEl.tabIndex = -1;
      selectEl.setAttribute('aria-hidden', 'true');
      selectEl.insertAdjacentElement('afterend', dd);
      selectEl._wsUiDropdown = dd;

      selectEl.addEventListener('change', () => syncCustomSelect(selectEl));
    }

    // Mirror visibility and disabled state
    const isHidden = selectEl.style.display === 'none' || selectEl.classList.contains('org-hidden');
    dd.style.display = isHidden ? 'none' : '';
    dd.classList.toggle('is-disabled', Boolean(selectEl.disabled));

    const opts = Array.from(selectEl.options || []);
    const selectedOpt = opts.find(o => o.selected) || opts[0];
    const selectedVal = selectedOpt ? selectedOpt.value : '';
    const selectedLabel = selectedOpt ? selectedOpt.textContent : 'Select...';

    const optionsHtml = opts.map(o => {
      const isSel = o.value === selectedVal;
      const isDis = o.disabled ? 'disabled' : '';
      return `
        <button type="button" class="ws-ui-option ${isSel ? 'is-selected' : ''}" role="option" aria-selected="${isSel ? 'true' : 'false'}" data-value="${esc(o.value)}" ${isDis}>
          <span>${esc(o.textContent)}</span>
          ${isSel ? '<span aria-hidden="true">&#10003;</span>' : ''}
        </button>
      `;
    }).join('');

    dd.innerHTML = `
      <button type="button" class="ws-ui-trigger" aria-haspopup="listbox" aria-expanded="false" ${selectEl.disabled ? 'disabled' : ''}>
        <span class="ws-ui-trigger-text">${esc(selectedLabel)}</span>
        <svg class="ws-ui-trigger-caret" width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.3" stroke-linecap="round" stroke-linejoin="round"><polyline points="6 9 12 15 18 9"></polyline></svg>
      </button>
      <div class="ws-ui-menu" role="listbox">${optionsHtml}</div>
    `;

    const trigger = dd.querySelector('.ws-ui-trigger');
    const menu = dd.querySelector('.ws-ui-menu');
    if (trigger && menu) {
      trigger.addEventListener('click', (e) => {
        e.stopPropagation();
        if (selectEl.disabled) return;
        const willOpen = !dd.classList.contains('open');
        closeAllUiDropdowns(dd);
        if (willOpen) {
          menu.classList.remove('ws-ui-menu--right');
          dd.classList.add('open');
          trigger.setAttribute('aria-expanded', 'true');
          const rect = menu.getBoundingClientRect();
          if (rect.right > window.innerWidth - 10) {
            menu.classList.add('ws-ui-menu--right');
          }
        } else {
          dd.classList.remove('open');
          trigger.setAttribute('aria-expanded', 'false');
        }
      });
    }

    dd.querySelectorAll('.ws-ui-option').forEach(btn => {
      btn.addEventListener('click', (e) => {
        e.stopPropagation();
        if (btn.disabled) return;
        const val = btn.getAttribute('data-value') ?? '';
        closeAllUiDropdowns(null);
        if (selectEl.value !== val) {
          selectEl.value = val;
          selectEl.dispatchEvent(new Event('change', { bubbles: true }));
        } else {
          syncCustomSelect(selectEl);
        }
      });
    });
  }

  function enhanceAllOrgSelects(root = document) {
    if (typeof window.refreshGlobalSelects === 'function') {
      window.refreshGlobalSelects(root);
    }
    if (!uiDropdownGlobalBound) {
      uiDropdownGlobalBound = true;
      document.addEventListener('click', (e) => {
        if (!e.target.closest('.ws-ui-dropdown')) {
          closeAllUiDropdowns(null);
        }
      });
      document.addEventListener('keydown', (e) => {
        if (e.key === 'Escape') closeAllUiDropdowns(null);
      });
    }

    (root.querySelectorAll ? root.querySelectorAll('select.org-select') : []).forEach(sel => {
      syncCustomSelect(sel);
    });

    if (!uiDropdownObserver && document.body) {
      let pending = false;
      uiDropdownObserver = new MutationObserver(() => {
        if (pending) return;
        pending = true;
        requestAnimationFrame(() => {
          pending = false;
          document.querySelectorAll('select.org-select').forEach(sel => syncCustomSelect(sel));
        });
      });
      uiDropdownObserver.observe(document.body, {
        childList: true,
        subtree: true,
        attributes: true,
        attributeFilter: ['style', 'class', 'disabled']
      });
    }
  }

  if (typeof document !== 'undefined') {
    if (document.readyState === 'loading') {
      document.addEventListener('DOMContentLoaded', () => enhanceAllOrgSelects(document));
    } else {
      enhanceAllOrgSelects(document);
    }
  }

  return {
    ICONS,
    CARD_THEMES,
    PAGE_SIZE,
    esc,
    initShell,
    apiFetch,
    uploadImage,
    resolveIdFromUrl,
    renderIconSvg,
    renderIconPicker,
    generateCodePreview,
    formatStatusBadge,
    formatVisibilityBadge,
    formatDate,
    formatDateTime,
    statusBadgeClass,
    applyViewMode,
    renderPaginationBar,
    createCollectionController,
    renderDepartmentTeamsAndMembers,
    enhanceAllOrgSelects,
    openModal,
    closeModal,
    showToast
  };
})();
