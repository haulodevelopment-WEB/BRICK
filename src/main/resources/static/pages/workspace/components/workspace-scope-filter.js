/**
 * BRICK — Workspace Hierarchical Access Filter (workspace-scope-filter.js)
 * Fetches /api/workspace/scopes, renders the hierarchical Department -> Team scope bar
 * below .ws-workspace-subnav, and notifies Workspace tabs when the selected scope changes.
 */
(() => {
  const listeners = new Set();
  let scopeData = null;
  let current = null; // { scopeType, departmentId, teamId, label }
  let initPromise = null;

  function esc(str) {
    return String(str ?? '')
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;');
  }

  function storageKey() {
    return scopeData && scopeData.organizationId
      ? `brick-ws-scope-${scopeData.organizationId}`
      : 'brick-ws-scope';
  }

  function isScopeAuthorized(candidate) {
    if (!candidate || !scopeData) return false;
    const st = String(candidate.scopeType || '').toUpperCase();
    const list = scopeData.availableScopes || [];
    return list.some(o =>
      String(o.scopeType || '').toUpperCase() === st
      && String(o.departmentId || '') === String(candidate.departmentId || '')
      && String(o.teamId || '') === String(candidate.teamId || '')
    );
  }

  function resolveInitialScope() {
    if (!scopeData) return null;
    try {
      const raw = sessionStorage.getItem(storageKey());
      if (raw) {
        const parsed = JSON.parse(raw);
        if (isScopeAuthorized(parsed)) {
          return parsed;
        }
      }
    } catch (_) {
      // ignore storage errors
    }
    return { ...scopeData.defaultScope };
  }

  function persistScope() {
    if (!current || !scopeData) return;
    try {
      sessionStorage.setItem(storageKey(), JSON.stringify(current));
    } catch (_) {
      // ignore
    }
  }

  function notifyListeners() {
    listeners.forEach(fn => {
      try {
        fn(current, scopeData);
      } catch (err) {
        console.error('[WorkspaceScopeFilter] listener error:', err);
      }
    });
    applyTabVisibility();
  }

  function ensureMountNode() {
    let mount = document.getElementById('ws-scope-filter-mount');
    if (mount) return mount;
    const subnav = document.querySelector('.ws-workspace-subnav, .org-subnav, nav[aria-label="Workspace sections"]');
    if (!subnav || !subnav.parentElement) return null;
    mount = document.createElement('div');
    mount.id = 'ws-scope-filter-mount';
    subnav.insertAdjacentElement('afterend', mount);
    return mount;
  }

  function buildScopeLabel(sel) {
    if (!scopeData || !sel) return '';
    if (sel.scopeType === 'ORGANIZATION') return 'Entire Organization';
    if (sel.scopeType === 'SELF') return 'My Workspace';
    const dept = (scopeData.departments || []).find(d => String(d.id) === String(sel.departmentId || ''));
    if (sel.scopeType === 'DEPARTMENT') {
      return dept ? `${dept.name} · All Teams` : (sel.label || 'Department');
    }
    if (sel.scopeType === 'TEAM') {
      const opt = (scopeData.availableScopes || []).find(o => o.scopeType === 'TEAM' && String(o.teamId) === String(sel.teamId));
      const teamName = opt ? opt.label : (sel.label || 'Team');
      return dept ? `${dept.name} · ${teamName}` : teamName;
    }
    return sel.label || 'Workspace';
  }

  let globalDropdownListenerBound = false;

  function closeAllDropdowns(exceptEl) {
    document.querySelectorAll('.ws-sf-dropdown.open').forEach(dd => {
      if (dd !== exceptEl) {
        dd.classList.remove('open');
        const btn = dd.querySelector('.ws-sf-trigger');
        if (btn) btn.setAttribute('aria-expanded', 'false');
      }
    });
  }

  function bindGlobalDropdownClose() {
    if (globalDropdownListenerBound) return;
    globalDropdownListenerBound = true;
    document.addEventListener('click', (e) => {
      if (!e.target.closest('.ws-sf-dropdown')) {
        closeAllDropdowns(null);
      }
    });
    document.addEventListener('keydown', (e) => {
      if (e.key === 'Escape') {
        closeAllDropdowns(null);
      }
    });
  }

  function ensureStyles() {
    if (document.getElementById('ws-scope-filter-styles')) return;
    const style = document.createElement('style');
    style.id = 'ws-scope-filter-styles';
    style.textContent = `
      #ws-scope-filter-mount {
        padding: 0 1.75rem;
        margin: 0.75rem 0 0.25rem;
        box-sizing: border-box;
      }
      .ws-scope-filter-bar {
        display: flex;
        align-items: center;
        justify-content: space-between;
        flex-wrap: wrap;
        gap: 0.75rem 1.25rem;
        background: #FFFFFF;
        border: 1px solid #EAE5DB;
        border-radius: 14px;
        padding: 0.65rem 1rem;
        box-shadow: 0 2px 8px rgba(17, 17, 15, 0.03);
        font-family: var(--font-family-base, 'Montserrat', 'Inter', -apple-system, sans-serif);
        box-sizing: border-box;
      }
      .ws-sf-left {
        display: flex;
        align-items: center;
        gap: 0.75rem;
        flex-wrap: wrap;
      }
      .ws-sf-role-badge {
        display: inline-flex;
        align-items: center;
        padding: 0.28rem 0.7rem;
        border-radius: 999px;
        background: #141414;
        color: #D9F94E;
        font-size: 0.6875rem;
        font-weight: 800;
        letter-spacing: 0.05em;
        text-transform: uppercase;
        line-height: 1.2;
      }
      .ws-sf-indicator {
        display: inline-flex;
        align-items: center;
        gap: 0.45rem;
        font-size: 0.85rem;
        color: #171717;
      }
      .ws-sf-dot {
        width: 8px;
        height: 8px;
        border-radius: 999px;
        background: #16A34A;
        flex-shrink: 0;
      }
      .ws-sf-controls {
        display: flex;
        align-items: center;
        gap: 0.65rem;
        flex-wrap: wrap;
      }
      .ws-sf-field {
        display: inline-flex;
        align-items: center;
        gap: 0.45rem;
        margin: 0;
        min-width: 0;
      }
      .ws-sf-label {
        font-size: 0.7rem;
        font-weight: 800;
        text-transform: uppercase;
        letter-spacing: 0.06em;
        color: #6B655B;
        white-space: nowrap;
      }
      .ws-sf-dropdown {
        position: relative;
        min-width: 175px;
        max-width: 100%;
      }
      .ws-sf-trigger {
        width: 100%;
        min-height: 38px;
        padding: 0.4rem 0.75rem;
        font-family: inherit;
        font-size: 0.8125rem;
        font-weight: 600;
        color: #141414;
        background: #FAF7F1;
        border: 1px solid #DFDACF;
        border-radius: 10px;
        cursor: pointer;
        outline: none;
        display: flex;
        align-items: center;
        justify-content: space-between;
        gap: 0.45rem;
        text-align: left;
        box-sizing: border-box;
        transition: border-color 0.15s ease, background-color 0.15s ease, box-shadow 0.15s ease;
      }
      .ws-sf-trigger:hover,
      .ws-sf-trigger:focus-visible,
      .ws-sf-dropdown.open .ws-sf-trigger {
        border-color: #141414;
        background: #FFFFFF;
        box-shadow: 0 0 0 3px rgba(212, 244, 67, 0.25);
      }
      .ws-sf-trigger-text {
        overflow: hidden;
        text-overflow: ellipsis;
        white-space: nowrap;
        min-width: 0;
      }
      .ws-sf-trigger-caret {
        flex-shrink: 0;
        color: #6B655B;
        transition: transform 0.15s ease;
      }
      .ws-sf-dropdown.open .ws-sf-trigger-caret {
        transform: rotate(180deg);
      }
      .ws-sf-menu {
        display: none;
        position: absolute;
        top: calc(100% + 6px);
        left: 0;
        right: 0;
        min-width: 100%;
        max-width: 100%;
        max-height: 220px;
        overflow-y: auto;
        background: #FFFFFF;
        border: 1px solid #DFDACF;
        border-radius: 12px;
        box-shadow: 0 12px 28px rgba(17, 17, 15, 0.14);
        padding: 0.32rem;
        z-index: 120;
        box-sizing: border-box;
      }
      .ws-sf-dropdown.open .ws-sf-menu {
        display: flex;
        flex-direction: column;
        gap: 0.15rem;
      }
      .ws-sf-option {
        width: 100%;
        text-align: left;
        border: none;
        background: transparent;
        border-radius: 8px;
        padding: 0.48rem 0.65rem;
        font-family: inherit;
        font-size: 0.8125rem;
        font-weight: 600;
        color: #171717;
        cursor: pointer;
        display: flex;
        align-items: center;
        justify-content: space-between;
        gap: 0.4rem;
        box-sizing: border-box;
      }
      .ws-sf-option span:first-child {
        overflow: hidden;
        text-overflow: ellipsis;
        white-space: nowrap;
      }
      .ws-sf-option:hover {
        background: #F3EFE7;
      }
      .ws-sf-option.is-selected {
        background: #141414;
        color: #FFFFFF;
      }
      .ws-sf-context-pill {
        display: inline-flex;
        align-items: center;
        padding: 0.32rem 0.75rem;
        border-radius: 999px;
        background: #FAF7F1;
        border: 1px solid #EAE5DB;
        font-size: 0.78rem;
        font-weight: 700;
        color: #3F3B34;
      }
      .ws-sf-reset-btn {
        padding: 0.38rem 0.8rem;
        border-radius: 999px;
        border: 1px solid #DFDACF;
        background: #FFFFFF;
        color: #141414;
        font-family: inherit;
        font-size: 0.76rem;
        font-weight: 700;
        cursor: pointer;
        transition: background-color 0.15s ease, border-color 0.15s ease;
      }
      .ws-sf-reset-btn:hover {
        background: #F3EFE7;
        border-color: #141414;
      }
      @media (max-width: 768px) {
        #ws-scope-filter-mount {
          padding: 0 1rem;
          margin: 0.65rem 0 0.15rem;
        }
        .ws-scope-filter-bar {
          padding: 0.85rem 0.95rem;
          gap: 0.7rem;
          align-items: stretch;
        }
        .ws-sf-left {
          width: 100%;
          justify-content: space-between;
          gap: 0.5rem;
        }
        .ws-sf-controls {
          display: grid;
          grid-template-columns: repeat(2, minmax(0, 1fr));
          gap: 0.6rem;
          width: 100%;
        }
        .ws-sf-field {
          display: flex;
          flex-direction: column;
          align-items: stretch;
          gap: 0.25rem;
          min-width: 0;
          width: 100%;
        }
        .ws-sf-label {
          font-size: 0.65rem;
        }
        .ws-sf-dropdown {
          min-width: 0;
          width: 100%;
        }
        .ws-sf-reset-btn {
          grid-column: 1 / -1;
          justify-self: start;
        }
      }
      @media (max-width: 480px) {
        #ws-scope-filter-mount {
          padding: 0 0.75rem;
        }
        .ws-scope-filter-bar {
          padding: 0.75rem 0.85rem;
        }
        .ws-sf-controls {
          gap: 0.5rem;
        }
      }
    `;
    document.head.appendChild(style);
  }

  function renderDropdown(id, labelText, options, selectedValue) {
    const activeOpt = options.find(o => String(o.value) === String(selectedValue || '')) || options[0] || { value: '', label: '' };
    const optionsHtml = options.map(o => {
      const isSelected = String(o.value) === String(activeOpt.value);
      return `
        <button type="button" class="ws-sf-option ${isSelected ? 'is-selected' : ''}" role="option" aria-selected="${isSelected ? 'true' : 'false'}" data-value="${esc(o.value)}">
          <span>${esc(o.label)}</span>
          ${isSelected ? '<span aria-hidden="true">&#10003;</span>' : ''}
        </button>
      `;
    }).join('');
    return `
      <div class="ws-sf-field">
        <span class="ws-sf-label">${esc(labelText)}</span>
        <div class="ws-sf-dropdown" id="${esc(id)}">
          <button type="button" class="ws-sf-trigger" aria-haspopup="listbox" aria-expanded="false">
            <span class="ws-sf-trigger-text">${esc(activeOpt.label)}</span>
            <svg class="ws-sf-trigger-caret" width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.3" stroke-linecap="round" stroke-linejoin="round"><polyline points="6 9 12 15 18 9"></polyline></svg>
          </button>
          <div class="ws-sf-menu" role="listbox">${optionsHtml}</div>
        </div>
      </div>
    `;
  }

  function render() {
    ensureStyles();
    bindGlobalDropdownClose();
    const mount = ensureMountNode();
    if (!mount || !scopeData || !current) return;

    const depts = scopeData.departments || [];
    const selectedDeptId = current.departmentId ? String(current.departmentId) : '';
    const selectedTeamId = current.teamId ? String(current.teamId) : '';

    // Teams available under current department (or all authorized teams for multi-team Team Lead)
    let teamOptions = [];
    if (selectedDeptId) {
      const d = depts.find(item => String(item.id) === selectedDeptId);
      if (d && Array.isArray(d.teams)) teamOptions = d.teams;
    } else if (scopeData.accessLevel === 'ORGANIZATION') {
      depts.forEach(d => {
        (d.teams || []).forEach(t => teamOptions.push(t));
      });
    } else {
      teamOptions = (scopeData.availableScopes || [])
        .filter(o => o.scopeType === 'TEAM')
        .map(o => ({ id: o.teamId, name: o.label, departmentId: o.departmentId }));
    }

    const showDeptSelect = Boolean(scopeData.canSelectDepartment);
    const showTeamSelect = Boolean(scopeData.canSelectTeam) && (teamOptions.length > 0 || scopeData.accessLevel === 'DEPARTMENT');
    const isDefault = String(current.scopeType || '') === String(scopeData.defaultScope?.scopeType || '')
      && String(current.departmentId || '') === String(scopeData.defaultScope?.departmentId || '')
      && String(current.teamId || '') === String(scopeData.defaultScope?.teamId || '');

    let deptHtml = '';
    if (showDeptSelect) {
      const deptChoices = [];
      if (scopeData.accessLevel === 'ORGANIZATION') {
        deptChoices.push({ value: '', label: 'All Departments' });
      }
      depts.forEach(d => deptChoices.push({ value: String(d.id), label: d.name }));
      deptHtml = renderDropdown('ws-sf-dept-dd', 'Department', deptChoices, selectedDeptId);
    } else if (depts.length === 1 && scopeData.accessLevel === 'DEPARTMENT') {
      deptHtml = `<span class="ws-sf-context-pill" title="Assigned department">${esc(depts[0].name)}</span>`;
    }

    let teamHtml = '';
    if (showTeamSelect) {
      const allTeamsLabel = selectedDeptId ? 'All Department Teams' : 'All Teams';
      const teamChoices = [];
      if (scopeData.accessLevel === 'ORGANIZATION' || scopeData.accessLevel === 'DEPARTMENT') {
        teamChoices.push({ value: '', label: allTeamsLabel });
      }
      teamOptions.forEach(t => teamChoices.push({ value: String(t.id), label: t.name }));
      teamHtml = renderDropdown('ws-sf-team-dd', 'Team', teamChoices, selectedTeamId);
    }

    mount.innerHTML = `
      <section class="ws-scope-filter-bar" aria-label="Workspace hierarchical access filter">
        <div class="ws-sf-left">
          <span class="ws-sf-role-badge">${esc(scopeData.effectiveRoleLabel || 'Member')}</span>
          <div class="ws-sf-indicator">
            <span class="ws-sf-dot"></span>
            <strong id="ws-sf-current-label">${esc(buildScopeLabel(current))}</strong>
          </div>
        </div>
        <div class="ws-sf-controls">
          ${deptHtml}
          ${teamHtml}
          ${!isDefault ? `<button type="button" id="ws-sf-reset" class="ws-sf-reset-btn">Reset scope</button>` : ''}
        </div>
      </section>
    `;

    function wireDropdown(ddId, onSelectValue) {
      const dd = mount.querySelector(`#${ddId}`);
      if (!dd) return;
      const trigger = dd.querySelector('.ws-sf-trigger');
      if (trigger) {
        trigger.addEventListener('click', (e) => {
          e.stopPropagation();
          const willOpen = !dd.classList.contains('open');
          closeAllDropdowns(dd);
          dd.classList.toggle('open', willOpen);
          trigger.setAttribute('aria-expanded', willOpen ? 'true' : 'false');
        });
      }
      dd.querySelectorAll('.ws-sf-option').forEach(optBtn => {
        optBtn.addEventListener('click', (e) => {
          e.stopPropagation();
          const val = optBtn.getAttribute('data-value') || '';
          closeAllDropdowns(null);
          onSelectValue(val);
        });
      });
    }

    wireDropdown('ws-sf-dept-dd', (nextDeptId) => {
      if (!nextDeptId) {
        current = { scopeType: 'ORGANIZATION', departmentId: null, teamId: null, label: 'Entire Organization' };
      } else {
        const d = depts.find(item => String(item.id) === String(nextDeptId));
        current = { scopeType: 'DEPARTMENT', departmentId: nextDeptId, teamId: null, label: d ? d.name : 'Department' };
      }
      persistScope();
      render();
      notifyListeners();
    });

    wireDropdown('ws-sf-team-dd', (nextTeamId) => {
      if (!nextTeamId) {
        if (selectedDeptId) {
          const d = depts.find(item => String(item.id) === selectedDeptId);
          current = { scopeType: 'DEPARTMENT', departmentId: selectedDeptId, teamId: null, label: d ? d.name : 'Department' };
        } else {
          current = { scopeType: 'ORGANIZATION', departmentId: null, teamId: null, label: 'Entire Organization' };
        }
      } else {
        const chosen = teamOptions.find(t => String(t.id) === String(nextTeamId));
        current = {
          scopeType: 'TEAM',
          departmentId: chosen?.departmentId || selectedDeptId || null,
          teamId: nextTeamId,
          label: chosen ? chosen.name : 'Team'
        };
      }
      persistScope();
      render();
      notifyListeners();
    });

    const resetBtn = mount.querySelector('#ws-sf-reset');
    if (resetBtn) {
      resetBtn.addEventListener('click', () => {
        current = { ...scopeData.defaultScope };
        persistScope();
        render();
        notifyListeners();
      });
    }
  }

  function applyTabVisibility() {
    if (!scopeData) return;
    const isPersonal = String(document.body?.dataset?.accountType || '').toUpperCase() === 'PERSONAL';
    const isTeamSelected = current && current.scopeType === 'TEAM';
    const links = document.querySelectorAll('.ws-workspace-subnav a, .org-subnav a, nav[aria-label="Workspace sections"] a');
    links.forEach(el => {
      const href = (el.getAttribute('href') || '').toLowerCase();
      let allowed = true;
      if (href.includes('roles-permissions')) {
        allowed = !isPersonal && Boolean(scopeData.canManageRoles);
      } else if (href.includes('invitations') || href.includes('onboarding')) {
        allowed = !isPersonal && Boolean(scopeData.canManageInvitations);
      } else if (href.includes('/departments')) {
        allowed = !isPersonal && Boolean(scopeData.canViewDepartments) && !isTeamSelected;
      } else if (href.includes('/teams')) {
        allowed = !isPersonal && Boolean(scopeData.canViewTeams);
      } else if (href.includes('#structure')) {
        allowed = !isPersonal && Boolean(scopeData.canViewStructure);
      } else if (href === '#people' || href.includes('employees.html')) {
        allowed = !isPersonal && Boolean(scopeData.canViewEmployees);
      } else if (href.includes('/workspace/organization')) {
        allowed = !isPersonal;
      } else if (href.includes('workspace.html')) {
        allowed = !isPersonal;
      }
      el.hidden = !allowed;
      el.style.display = allowed ? '' : 'none';
    });
    syncAndScrollActiveSubnav();
  }

  function syncAndScrollActiveSubnav() {
    const nav = document.querySelector('.ws-workspace-subnav, .org-subnav, nav[aria-label="Workspace sections"]');
    if (!nav) return;

    const path = window.location.pathname.toLowerCase();
    const hash = window.location.hash.toLowerCase();
    const isOrgSubnav = nav.classList.contains('org-subnav');
    const activeCls = isOrgSubnav ? 'active' : 'ws-subnav-tab--active';

    let activeEl = nav.querySelector('.ws-subnav-tab--active, .org-subnav-link.active');
    if (hash === '#structure' || (path.includes('employees') && hash === '#people')) {
      const targetHash = hash === '#structure' ? '#structure' : '#people';
      const targetLink = Array.from(nav.querySelectorAll('a')).find(a => (a.getAttribute('href') || '').toLowerCase().includes(targetHash));
      if (targetLink) {
        nav.querySelectorAll('a').forEach(a => a.classList.remove('active', 'ws-subnav-tab--active'));
        targetLink.classList.add(activeCls);
        activeEl = targetLink;
      }
    }

    if (!activeEl) {
      const links = Array.from(nav.querySelectorAll('a'));
      const matched = links.find(a => {
        const href = (a.getAttribute('href') || '').toLowerCase();
        if (hash === '#structure' && href.includes('#structure')) return true;
        if (path.includes('department') && href.includes('/departments')) return true;
        if (path.includes('team') && !path.includes('team-libraries') && href.includes('/teams')) return true;
        if (path.includes('roles-permissions') && href.includes('roles-permissions')) return true;
        if (path.includes('invitations') && href.includes('invitations')) return true;
        if (path.includes('employees') && hash !== '#structure' && (href === '#people' || href.endsWith('/employees.html'))) return true;
        if (path.includes('/workspace/organization') && href.includes('/workspace/organization')) return true;
        if (path.endsWith('/workspace.html') && href.endsWith('/workspace.html')) return true;
        return false;
      });
      if (matched) {
        matched.classList.add(activeCls);
        activeEl = matched;
      }
    }

    if (activeEl && activeEl.style.display !== 'none') {
      const centerTab = () => {
        if (!activeEl || activeEl.style.display === 'none') return;
        if (typeof activeEl.scrollIntoView === 'function') {
          activeEl.scrollIntoView({ behavior: 'auto', block: 'nearest', inline: 'center' });
        } else {
          const targetLeft = activeEl.offsetLeft - (nav.clientWidth / 2) + (activeEl.offsetWidth / 2);
          nav.scrollLeft = Math.max(0, targetLeft);
        }
      };
      requestAnimationFrame(centerTab);
      setTimeout(centerTab, 120);
      setTimeout(centerTab, 350);
    }
  }

  async function init() {
    if (initPromise) return initPromise;
    initPromise = (async () => {
      try {
        const res = await fetch('/api/workspace/scopes', { credentials: 'same-origin' });
        if (!res.ok) return null;
        scopeData = await res.json();
        current = resolveInitialScope();
        persistScope();
        render();
        applyTabVisibility();
        return current;
      } catch (err) {
        console.warn('[WorkspaceScopeFilter] Unable to load scopes:', err);
        return null;
      }
    })();
    return initPromise;
  }

  window.WorkspaceScopeFilter = {
    ready: init,
    getScope: () => (current ? { ...current } : null),
    getScopeData: () => scopeData,
    appendParams(searchParams) {
      if (!current || !searchParams) return searchParams;
      if (current.scopeType) searchParams.set('scopeType', current.scopeType);
      if (current.departmentId) searchParams.set('departmentId', current.departmentId);
      if (current.teamId) searchParams.set('teamId', current.teamId);
      return searchParams;
    },
    onChange(fn) {
      if (typeof fn === 'function') listeners.add(fn);
      return () => listeners.delete(fn);
    }
  };

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', () => {
      syncAndScrollActiveSubnav();
      init();
    });
  } else {
    syncAndScrollActiveSubnav();
    init();
  }
  window.addEventListener('load', syncAndScrollActiveSubnav);
  window.addEventListener('hashchange', syncAndScrollActiveSubnav);
})();
