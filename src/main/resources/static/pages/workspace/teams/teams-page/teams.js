/**
 * BRICK — Teams Listing & Role-Scoped Directory Controller
 * Path: /pages/workspace/teams/teams-page/teams.js
 */
(async () => {
  const user = await OrgUI.initShell();
  if (!user) return;

  const PAGE_SIZE = OrgUI.PAGE_SIZE || 10;
  const CARD_THEMES = OrgUI.CARD_THEMES || ['lavender', 'peach', 'blue', 'green'];

  const urlTab = new URLSearchParams(window.location.search).get('tab');

  const state = {
    items: [],
    allAuthorizedTeams: [],
    membersData: [],
    projectsData: [],
    membersLoaded: false,
    projectsLoaded: false,
    meta: null,
    activeTab: urlTab ? urlTab.toLowerCase() : null,
    options: null,
    editingTeamId: null,
    editingTeamCaps: null,
    selectedIcon: 'users',
    uploadedLogoUrl: null,
    pendingArchive: null,
    filtersHydrated: false,
    debounceTimer: null,
    viewMode: localStorage.getItem('brick-teams-view') === 'table' ? 'table' : 'cards',
    currentPage: 1
  };

  const els = {
    search: document.getElementById('teams-search-input'),
    deptFilter: document.getElementById('teams-dept-filter'),
    leadFilter: document.getElementById('teams-lead-filter'),
    statusFilter: document.getElementById('teams-status-filter'),
    toolbar: document.getElementById('teams-list-toolbar'),
    cardsGrid: document.getElementById('teams-cards-container'),
    tableWrap: document.getElementById('teams-table-container'),
    theadRow: document.getElementById('teams-table-head-row'),
    tbody: document.getElementById('teams-table-body'),
    paginationBar: document.getElementById('teams-pagination-bar'),
    paginationInfo: document.getElementById('teams-pagination-info'),
    paginationControls: document.getElementById('teams-pagination-controls'),
    subtabContainer: document.getElementById('teams-subtab-container'),
    btnViewCards: document.getElementById('btn-teams-view-cards'),
    btnViewTable: document.getElementById('btn-teams-view-table'),
    errBanner: document.getElementById('teams-error-banner'),
    btnCreate: document.getElementById('btn-create-team'),
    btnManageDepts: document.getElementById('btn-manage-depts'),
    rolePill: document.getElementById('tm-role-pill'),
    scopeNote: document.getElementById('tm-scope-note')
  };

  function applyViewMode(mode) {
    if (['activity', 'settings'].includes(state.activeTab)) {
      els.cardsGrid.style.display = 'none';
      els.tableWrap.style.display = 'none';
      if (els.paginationBar) els.paginationBar.style.display = 'none';
      return;
    }
    state.viewMode = OrgUI.applyViewMode({
      mode,
      storageKey: 'brick-teams-view',
      btnCards: els.btnViewCards,
      btnTable: els.btnViewTable,
      cardsEl: els.cardsGrid,
      tableEl: els.tableWrap
    });
  }

  function configureRoleTabsAndHeader(meta) {
    state.meta = meta;
    if (els.btnCreate) els.btnCreate.classList.toggle('org-hidden', !meta.canCreateTeam);
    if (els.btnManageDepts) els.btnManageDepts.classList.toggle('org-hidden', !meta.canManageDepartments);

    if (els.rolePill && meta.effectiveRoleLabel) {
      els.rolePill.textContent = meta.effectiveRoleLabel;
      els.rolePill.classList.remove('org-hidden');
    }

    const tabAll = document.getElementById('tab-btn-all');
    const tabSettings = document.getElementById('tab-btn-settings');
    const tabArchived = document.getElementById('tab-btn-archived');

    if (tabAll) tabAll.classList.toggle('org-hidden', !meta.canViewAllTeamsTab);
    if (tabSettings) tabSettings.classList.toggle('org-hidden', !meta.canViewSettingsTab);
    if (tabArchived) tabArchived.classList.toggle('org-hidden', !meta.canViewArchivedTab);

    const allowedTabs = ['my', 'members', 'projects', 'activity'];
    if (meta.canViewAllTeamsTab) allowedTabs.push('all');
    if (meta.canViewSettingsTab) allowedTabs.push('settings');
    if (meta.canViewArchivedTab) allowedTabs.push('archived');

    if (!state.activeTab || !allowedTabs.includes(state.activeTab)) {
      state.activeTab = meta.canViewAllTeamsTab ? 'all' : 'my';
    }

    document.querySelectorAll('.tm-scope-tab').forEach(btn => {
      btn.classList.toggle('active', btn.getAttribute('data-tab') === state.activeTab);
    });

    if (els.scopeNote) {
      const notes = {
        my: 'Showing teams you actively belong to or lead',
        all: meta.effectiveRoleLabel === 'Department Head'
          ? 'Showing all teams in your authorized department'
          : meta.effectiveRoleLabel === 'Assigned Manager'
            ? 'Showing teams within your assigned management scope'
            : 'Organization-wide team visibility',
        members: 'Active teammates across your visible teams',
        projects: 'Authorized projects linked to your visible teams',
        activity: 'Permitted updates and team milestones',
        settings: 'Teams you are authorized to configure',
        archived: 'Archived teams in your authorized scope'
      };
      els.scopeNote.textContent = notes[state.activeTab] || '';
    }
  }

  async function hydrateFilterOptions() {
    if (state.filtersHydrated) return;
    try {
      state.options = await OrgUI.apiFetch('/api/teams/options');
      const depts = state.options.departments || [];
      const emps = state.options.employees || [];
      els.deptFilter.innerHTML = '<option value="">All Visible Departments</option>' +
        depts.map(d => `<option value="${OrgUI.esc(d.id)}">${OrgUI.esc(d.name)}</option>`).join('');
      els.deptFilter.classList.toggle('org-hidden', depts.length <= 1);

      els.leadFilter.innerHTML = '<option value="">All Visible Leads</option>' +
        emps.map(e => `<option value="${OrgUI.esc(e.id)}">${OrgUI.esc(e.name)}</option>`).join('');
      els.leadFilter.classList.toggle('org-hidden', !emps.length);
      state.filtersHydrated = true;
    } catch (err) {
      console.warn('Options hydrate warning:', err);
    }
  }

  async function loadTeams() {
    await hydrateFilterOptions();
    els.errBanner.classList.add('org-hidden');

    const isTeamListTab = !state.activeTab || ['my', 'all', 'archived'].includes(state.activeTab);
    const scopeParam = state.activeTab === 'my' ? 'MY'
      : state.activeTab === 'archived' ? 'ARCHIVED'
      : 'ALL';

    if (window.WorkspaceScopeFilter) {
      await window.WorkspaceScopeFilter.ready();
      if (!loadTeams._scopeBound) {
        loadTeams._scopeBound = true;
        window.WorkspaceScopeFilter.onChange(() => loadTeams());
      }
    }
    const params = new URLSearchParams({
      search: els.search.value.trim(),
      scope: isTeamListTab ? scopeParam : 'ALL',
      status: state.activeTab === 'archived'
        ? 'ARCHIVED'
        : (state.activeTab === 'all' ? (els.statusFilter.value === 'ALL' ? 'ACTIVE' : els.statusFilter.value) : els.statusFilter.value),
      page: '0',
      size: '100'
    });
    if (window.WorkspaceScopeFilter) {
      window.WorkspaceScopeFilter.appendParams(params);
    }
    if (els.deptFilter.value) params.set('departmentId', els.deptFilter.value);
    if (els.leadFilter.value) params.set('leadId', els.leadFilter.value);

    try {
      const data = await OrgUI.apiFetch('/api/teams/visible?' + params.toString());
      const firstInit = state.activeTab === null;
      configureRoleTabsAndHeader(data);

      // Re-fetch with the resolved default tab if the role's default differs from initial ALL request
      let activeData = data;
      if (firstInit && state.activeTab === 'my') {
        const myParams = new URLSearchParams(params);
        myParams.set('scope', 'MY');
        myParams.set('status', 'ACTIVE');
        activeData = await OrgUI.apiFetch('/api/teams/visible?' + myParams.toString());
      }

      if (els.statusFilter) {
        els.statusFilter.classList.toggle('org-hidden', !data.canViewArchivedTab || state.activeTab === 'archived');
      }

      state.items = activeData.items || [];
      if (scopeParam === 'ALL' && !els.search.value.trim() && !els.deptFilter.value && !els.leadFilter.value) {
        state.allAuthorizedTeams = activeData.items || [];
      } else if (!state.allAuthorizedTeams.length) {
        const baseData = await OrgUI.apiFetch('/api/teams/visible?scope=ALL&size=100');
        state.allAuthorizedTeams = baseData.items || [];
      }

      state.currentPage = 1;
      renderSummary(activeData.summary || {});

      if (['members', 'projects', 'activity', 'settings'].includes(state.activeTab)) {
        await renderSecondaryTab();
      } else {
        showTeamListMode();
        renderDirectory();
      }
    } catch (err) {
      els.errBanner.textContent = err.message || 'Unable to load teams.';
      els.errBanner.classList.remove('org-hidden');
      if (els.cardsGrid) {
        els.cardsGrid.innerHTML = `<div class="org-state-box" style="grid-column: 1 / -1;">Failed to load teams.</div>`;
      }
      els.tbody.innerHTML = `<tr><td colspan="8"><div class="org-state-box">Failed to load teams.</div></td></tr>`;
      if (els.paginationBar) els.paginationBar.style.display = 'none';
    }
  }

  function syncToolbarForTab() {
    const tab = state.activeTab;
    const isCardTableTab = !tab || ['my', 'all', 'archived', 'members', 'projects'].includes(tab);
    if (els.toolbar) els.toolbar.classList.toggle('org-hidden', !isCardTableTab);

    if (els.search) {
      els.search.placeholder = tab === 'members'
        ? 'Search members by name, title, department, or team...'
        : tab === 'projects'
          ? 'Search projects by name, code, owner, or team...'
          : 'Search teams by name, code, department, or lead...';
    }

    const isTeamTab = !tab || ['my', 'all', 'archived'].includes(tab);
    const depts = state.options?.departments || [];
    const emps = state.options?.employees || [];
    if (els.deptFilter) {
      els.deptFilter.classList.toggle('org-hidden', depts.length <= 1 || tab === 'projects');
    }
    if (els.leadFilter) {
      els.leadFilter.classList.toggle('org-hidden', !isTeamTab || !emps.length);
    }
    if (els.statusFilter) {
      els.statusFilter.classList.toggle('org-hidden', !isTeamTab || !state.meta?.canViewArchivedTab || tab === 'archived');
    }
  }

  function showTeamListMode() {
    syncToolbarForTab();
    if (els.subtabContainer) els.subtabContainer.classList.add('org-hidden');
    if (els.theadRow) {
      els.theadRow.innerHTML = '<th>Team</th><th>Department</th><th>Team Lead</th><th>Members</th><th>Projects</th><th>Status</th><th>Created</th><th>Actions</th>';
    }
    applyViewMode(state.viewMode);
  }

  function renderSummary(summary) {
    const totalEl = document.getElementById('kpi-total-teams');
    const hintEl = document.getElementById('kpi-active-teams-hint');
    const memEl = document.getElementById('kpi-distinct-members');
    const projEl = document.getElementById('kpi-active-projects');
    const taskEl = document.getElementById('kpi-open-tasks');
    if (totalEl) totalEl.textContent = summary.totalTeams ?? 0;
    if (hintEl) hintEl.textContent = `${summary.activeTeams ?? 0} active in scope`;
    if (memEl) memEl.textContent = summary.totalTeamMembers ?? 0;
    if (projEl) projEl.textContent = summary.activeProjectCount ?? 0;
    if (taskEl) taskEl.textContent = summary.openTasksCount ?? 0;
  }

  function renderDirectory() {
    const all = state.items || [];
    const total = all.length;
    const totalPages = Math.max(1, Math.ceil(total / PAGE_SIZE));
    if (state.currentPage > totalPages) state.currentPage = totalPages;
    if (state.currentPage < 1) state.currentPage = 1;

    const startIdx = (state.currentPage - 1) * PAGE_SIZE;
    const paged = all.slice(startIdx, startIdx + PAGE_SIZE);

    renderCards(paged);
    renderTable(paged);
    OrgUI.renderPaginationBar({
      barEl: els.paginationBar,
      infoEl: els.paginationInfo,
      controlsEl: els.paginationControls,
      total,
      currentPage: state.currentPage,
      pageSize: PAGE_SIZE,
      onPageChange: (next) => {
        state.currentPage = next;
        renderDirectory();
        window.scrollTo({ top: 0, behavior: 'smooth' });
      }
    });
  }

  function renderCards(items) {
    if (!els.cardsGrid) return;
    if (!items.length) {
      const msg = state.activeTab === 'archived'
        ? 'No archived teams in your authorized scope.'
        : state.activeTab === 'my'
          ? 'You are not assigned to any active teams right now.'
          : 'No teams match your current filters.';
      els.cardsGrid.innerHTML = `
        <div class="org-state-box" style="grid-column: 1 / -1;">
          <div class="org-state-title">No teams found</div>
          <div>${OrgUI.esc(msg)}</div>
        </div>`;
      return;
    }

    els.cardsGrid.innerHTML = items.map((t, idx) => {
      const theme = CARD_THEMES[idx % CARD_THEMES.length];
      const statusLabel = (t.status || 'ACTIVE').toUpperCase();
      const isArchived = statusLabel === 'ARCHIVED';
      const caps = t.capabilities || {};
      const leadLabel = t.teamLeadName ? `Lead: ${OrgUI.esc(t.teamLeadName)}` : 'Lead: Unassigned';
      const descText = t.description || t.subtitle || `${t.category || 'General'} team in ${t.departmentName || 'Workspace'}`;
      const roleChip = t.myTeam
        ? `<span class="org-meta-badge org-meta-badge--active">${OrgUI.esc(t.currentUserRole || 'Member')}</span>`
        : '';

      return `
        <article class="org-dir-card org-dir-card--${theme}" data-team-id="${OrgUI.esc(t.id)}">
          <div>
            <div class="org-dir-card-top">
              <div class="org-dir-card-icon">${OrgUI.renderIconSvg(t.icon || 'users', t.logoUrl)}</div>
              <div class="org-dir-card-header-info">
                <h3 class="org-dir-card-title">${OrgUI.esc(t.name)}</h3>
                <p class="org-dir-card-sub">${OrgUI.esc(t.departmentName || 'Unassigned')} · ${leadLabel}</p>
              </div>
            </div>
            <p class="org-dir-card-desc">${OrgUI.esc(descText)}</p>
            <div class="org-dir-card-badges">
              <span class="org-meta-badge ${OrgUI.statusBadgeClass(statusLabel)}">${OrgUI.esc(statusLabel)}</span>
              ${roleChip}
              <span class="org-meta-badge">${OrgUI.esc(t.code)}</span>
              <span class="org-meta-badge">${t.memberCount} members</span>
              <span class="org-meta-badge">${t.projectCount ?? 0} projects</span>
              <span class="org-meta-badge">${t.openTaskCount ?? 0} open tasks</span>
            </div>
            ${state.activeTab === 'my' ? `<div class="org-teammates-strip" data-teammates-for="${OrgUI.esc(t.id)}" data-stop-row><div class="org-teammates-title">Teammates</div><div class="org-teammates-list"><span class="org-teammate-loading">Loading teammates…</span></div></div>` : ''}
          </div>
          <div class="org-dir-card-bottom">
            <div class="org-dir-card-stats">${OrgUI.esc(t.category || 'General')}</div>
            <div class="org-dir-card-actions">
              ${caps.canEdit ? `<button type="button" class="org-btn-secondary org-btn-sm btn-edit-team" data-id="${OrgUI.esc(t.id)}" data-stop-row>Edit</button>` : ''}
              ${caps.canArchive ? `<button type="button" class="org-btn-secondary org-btn-sm btn-arch-team" data-id="${OrgUI.esc(t.id)}" data-name="${OrgUI.esc(t.name)}" data-status="${OrgUI.esc(t.status)}" data-stop-row>${isArchived ? 'Activate' : 'Archive'}</button>` : ''}
              <a href="/workspace/teams/${OrgUI.esc(t.id)}" class="org-dir-card-arrow" title="Open team details" data-stop-row>Open team details &rarr;</a>
            </div>
          </div>
        </article>`;
    }).join('');

    els.cardsGrid.querySelectorAll('.org-dir-card').forEach(card => {
      card.addEventListener('click', (e) => {
        if (e.target.closest('[data-stop-row]')) return;
        window.location.href = `/workspace/teams/${card.getAttribute('data-team-id')}`;
      });
    });

    bindTeamActionButtons(els.cardsGrid);
    if (state.activeTab === 'my') {
      loadTeammatesForCards(items);
    }
  }

  async function loadTeammatesForCards(items) {
    state.teamMembersCache = state.teamMembersCache || {};
    await Promise.all((items || []).map(async (t) => {
      const strip = els.cardsGrid?.querySelector(`[data-teammates-for="${CSS.escape(String(t.id))}"] .org-teammates-list`);
      if (!strip) return;
      try {
        if (!state.teamMembersCache[t.id]) {
          state.teamMembersCache[t.id] = await OrgUI.apiFetch(`/api/teams/${t.id}/members?status=ACTIVE`);
        }
        const members = state.teamMembersCache[t.id] || [];
        if (!members.length) {
          strip.innerHTML = '<span class="org-teammate-loading">No active teammates</span>';
          return;
        }
        strip.innerHTML = members.map(m => `
          <div class="org-teammate-chip">
            <span class="org-teammate-avatar">${OrgUI.esc(m.initials || 'TM')}</span>
            <div class="org-teammate-info">
              <div class="org-teammate-name">${OrgUI.esc(m.fullName)}</div>
              <div class="org-teammate-meta">${OrgUI.esc(m.jobTitle || m.memberRole || 'Member')}${m.email ? ` · <a href="mailto:${OrgUI.esc(m.email)}" data-stop-row>${OrgUI.esc(m.email)}</a>` : ''}</div>
            </div>
            <span class="org-meta-badge">${OrgUI.esc(m.memberRole || 'Member')}</span>
          </div>
        `).join('');
      } catch (_) {
        strip.innerHTML = '<span class="org-teammate-loading">Unable to load teammates</span>';
      }
    }));
  }

  function renderTable(items) {
    if (!items.length) {
      els.tbody.innerHTML = `
        <tr><td colspan="8">
          <div class="org-state-box">
            <div class="org-state-title">No teams found</div>
            <div>Adjust filters or check another visible tab.</div>
          </div>
        </td></tr>`;
      return;
    }

    els.tbody.innerHTML = items.map(t => {
      const statusLabel = (t.status || 'ACTIVE').toUpperCase();
      const isArchived = statusLabel === 'ARCHIVED';
      const caps = t.capabilities || {};
      return `
        <tr class="org-row-clickable" data-team-id="${OrgUI.esc(t.id)}">
          <td>
            <div class="org-dir-table-entity">
              <div class="org-dir-table-icon">${OrgUI.renderIconSvg(t.icon || 'users', t.logoUrl)}</div>
              <div>
                <div class="org-dir-table-name">
                  <span>${OrgUI.esc(t.name)}</span>
                  <span class="org-meta-badge">${OrgUI.esc(t.code)}</span>
                </div>
                <div class="org-dir-table-meta">${OrgUI.esc(t.category || 'General')}${t.myTeam ? ` · ${OrgUI.esc(t.currentUserRole || 'Member')}` : ''}</div>
              </div>
            </div>
          </td>
          <td><a href="/workspace/departments/${OrgUI.esc(t.departmentId)}" class="org-dir-dept-link" data-stop-row>${OrgUI.esc(t.departmentName)}</a></td>
          <td>
            <div class="org-dir-table-person">
              <span class="org-dir-table-avatar">${OrgUI.esc(t.teamLeadInitials || 'TL')}</span>
              <span>${OrgUI.esc(t.teamLeadName || 'Unassigned')}</span>
            </div>
          </td>
          <td><strong>${t.memberCount}</strong></td>
          <td><strong>${t.projectCount ?? 0}</strong></td>
          <td><span class="org-meta-badge ${OrgUI.statusBadgeClass(statusLabel)}">${OrgUI.esc(statusLabel)}</span></td>
          <td style="white-space:nowrap;">${OrgUI.formatDate(t.createdAt)}</td>
          <td>
            <div class="org-row-actions">
              <a href="/workspace/teams/${OrgUI.esc(t.id)}" class="org-btn-secondary org-btn-sm" data-stop-row>Open</a>
              ${caps.canEdit ? `<button type="button" class="org-btn-secondary org-btn-sm btn-edit-team" data-id="${OrgUI.esc(t.id)}" data-stop-row>Edit</button>` : ''}
              ${caps.canArchive ? `<button type="button" class="org-btn-secondary org-btn-sm btn-arch-team" data-id="${OrgUI.esc(t.id)}" data-name="${OrgUI.esc(t.name)}" data-status="${OrgUI.esc(t.status)}" data-stop-row>${isArchived ? 'Activate' : 'Archive'}</button>` : ''}
            </div>
          </td>
        </tr>`;
    }).join('');

    els.tbody.querySelectorAll('tr.org-row-clickable').forEach(row => {
      row.addEventListener('click', (e) => {
        if (e.target.closest('[data-stop-row]')) return;
        window.location.href = `/workspace/teams/${row.getAttribute('data-team-id')}`;
      });
    });

    bindTeamActionButtons(els.tbody);
  }

  async function renderSecondaryTab() {
    syncToolbarForTab();
    const isCollectionTab = state.activeTab === 'members' || state.activeTab === 'projects';
    if (isCollectionTab) {
      if (els.subtabContainer) els.subtabContainer.classList.add('org-hidden');
      applyViewMode(state.viewMode);
    } else {
      if (els.cardsGrid) els.cardsGrid.style.display = 'none';
      if (els.tableWrap) els.tableWrap.style.display = 'none';
      if (els.paginationBar) els.paginationBar.style.display = 'none';
      if (els.subtabContainer) {
        els.subtabContainer.classList.remove('org-hidden');
        els.subtabContainer.innerHTML = '<div class="org-state-box">Loading scoped records...</div>';
      }
    }

    const activeTeams = (state.allAuthorizedTeams || []).filter(t => (t.status || '').toUpperCase() === 'ACTIVE');

    if (state.activeTab === 'settings') {
      const editable = activeTeams.filter(t => t.capabilities && t.capabilities.canEditSettings);
      if (!editable.length) {
        els.subtabContainer.innerHTML = '<div class="org-state-box"><div class="org-state-title">No editable team settings</div><div>You can only manage settings for teams you lead or govern.</div></div>';
        return;
      }
      els.subtabContainer.innerHTML = `
        <div class="org-cards-grid">
          ${editable.map((t, idx) => {
            const caps = t.capabilities || {};
            const theme = CARD_THEMES[idx % CARD_THEMES.length];
            return `
              <article class="org-dir-card org-dir-card--${theme}">
                <div>
                  <div class="org-dir-card-top">
                    <div class="org-dir-card-icon">${OrgUI.renderIconSvg(t.icon || 'users', t.logoUrl)}</div>
                    <div class="org-dir-card-header-info">
                      <h3 class="org-dir-card-title">${OrgUI.esc(t.name)}</h3>
                      <p class="org-dir-card-sub">${OrgUI.esc(t.departmentName)} · ${OrgUI.esc(t.currentUserRole || 'Manager')}</p>
                    </div>
                  </div>
                  <div class="org-dir-card-badges">
                    <span class="org-meta-badge">Visibility: ${OrgUI.esc(t.visibility || 'ORGANIZATION_WIDE')}</span>
                    ${caps.canChangeLead ? '<span class="org-meta-badge org-meta-badge--active">Lead Control</span>' : ''}
                    ${caps.canTransfer ? '<span class="org-meta-badge org-meta-badge--active">Transfer Allowed</span>' : ''}
                    ${caps.canEditPermissions ? '<span class="org-meta-badge org-meta-badge--active">Policy Control</span>' : ''}
                  </div>
                </div>
                <div class="org-dir-card-bottom">
                  <div class="org-row-actions">
                    <a href="/workspace/teams/${OrgUI.esc(t.id)}?tab=settings" class="org-btn-primary org-btn-sm">Manage Settings &rarr;</a>
                    ${caps.canEdit ? `<button type="button" class="org-btn-secondary org-btn-sm btn-sub-edit" data-id="${OrgUI.esc(t.id)}">Quick Edit</button>` : ''}
                  </div>
                </div>
              </article>`;
          }).join('')}
        </div>`;
      els.subtabContainer.querySelectorAll('.btn-sub-edit').forEach(b => b.addEventListener('click', () => openTeamModal(b.getAttribute('data-id'))));
      return;
    }

    if (!activeTeams.length) {
      if (isCollectionTab) {
        els.cardsGrid.innerHTML = '<div class="org-state-box" style="grid-column: 1 / -1;"><div class="org-state-title">No visible teams</div><div>No active teams are visible in your current role scope.</div></div>';
        els.tbody.innerHTML = '<tr><td colspan="6"><div class="org-state-box">No active teams visible.</div></td></tr>';
        if (els.paginationBar) els.paginationBar.style.display = 'none';
      } else if (els.subtabContainer) {
        els.subtabContainer.innerHTML = '<div class="org-state-box"><div class="org-state-title">No visible teams</div><div>No active teams are visible in your current role scope.</div></div>';
      }
      return;
    }

    try {
      if (state.activeTab === 'members') {
        if (!state.membersLoaded) {
          const lists = await Promise.all(activeTeams.map(t => OrgUI.apiFetch(`/api/teams/${t.id}/members?status=ACTIVE`).catch(() => [])));
          const byEmp = new Map();
          lists.forEach((members, idx) => {
            const team = activeTeams[idx];
            (members || []).forEach(m => {
              if (!byEmp.has(m.employeeId)) {
                byEmp.set(m.employeeId, { ...m, visibleTeams: [], teamRoles: [] });
              }
              const entry = byEmp.get(m.employeeId);
              entry.visibleTeams.push(`${team.name} (${m.memberRole})`);
              entry.teamRoles.push({ teamId: team.id, teamName: team.name, memberRole: m.memberRole });
            });
          });
          state.membersData = Array.from(byEmp.values());
          state.membersLoaded = true;
        }
        renderMembersCollection();
        return;
      }

      if (state.activeTab === 'projects') {
        if (!state.projectsLoaded) {
          const lists = await Promise.all(activeTeams.map(t => OrgUI.apiFetch(`/api/teams/${t.id}/projects`).catch(() => [])));
          const seen = new Map();
          lists.forEach((projs, idx) => {
            const team = activeTeams[idx];
            (projs || []).forEach(p => {
              if (!seen.has(p.id)) seen.set(p.id, { ...p, teamNames: [team.name] });
              else if (!seen.get(p.id).teamNames.includes(team.name)) seen.get(p.id).teamNames.push(team.name);
            });
          });
          state.projectsData = Array.from(seen.values());
          state.projectsLoaded = true;
        }
        renderProjectsCollection();
        return;
      }

      if (state.activeTab === 'activity') {
        const pages = await Promise.all(activeTeams.map(t => OrgUI.apiFetch(`/api/teams/${t.id}/activity?size=10`).catch(() => ({ content: [] }))));
        const feed = [];
        pages.forEach((pg, idx) => {
          const team = activeTeams[idx];
          (pg.content || []).forEach(a => feed.push({ ...a, teamName: team.name }));
        });
        feed.sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt));
        els.subtabContainer.innerHTML = feed.length
          ? `<div class="org-timeline">${feed.slice(0, 30).map(a => `
              <div class="org-timeline-item">
                <div class="org-timeline-dot"></div>
                <div style="flex:1;">
                  <div style="font-weight:700;font-size:13px;">${OrgUI.esc(a.summary)}</div>
                  <div style="font-size:11.5px;color:var(--dash-text-muted);margin-top:3px;">
                    ${OrgUI.esc(a.teamName)} · ${OrgUI.esc(a.actorName || 'System')} · ${OrgUI.formatDateTime(a.createdAt)}
                  </div>
                </div>
              </div>`).join('')}</div>`
          : '<div class="org-state-box">No team updates or activity recorded yet.</div>';
      }
    } catch (err) {
      if (isCollectionTab) {
        els.errBanner.textContent = err.message || 'Unable to load scoped tab.';
        els.errBanner.classList.remove('org-hidden');
      } else if (els.subtabContainer) {
        els.subtabContainer.innerHTML = `<div class="org-error-banner">${OrgUI.esc(err.message || 'Unable to load scoped tab.')}</div>`;
      }
    }
  }

  function renderMembersCollection() {
    if (els.theadRow) {
      els.theadRow.innerHTML = '<th>Member</th><th>Department</th><th>Visible Teams &amp; Roles</th><th>Status</th><th>Joined</th><th>Actions</th>';
    }
    const q = (els.search?.value || '').trim().toLowerCase();
    const deptId = els.deptFilter?.value || '';
    const filtered = (state.membersData || []).filter(m => {
      if (deptId && m.departmentId !== deptId) return false;
      if (!q) return true;
      return (m.fullName || '').toLowerCase().includes(q)
        || (m.jobTitle || '').toLowerCase().includes(q)
        || (m.departmentName || '').toLowerCase().includes(q)
        || (m.visibleTeams || []).some(vt => vt.toLowerCase().includes(q));
    });

    const total = filtered.length;
    const totalPages = Math.max(1, Math.ceil(total / PAGE_SIZE));
    if (state.currentPage > totalPages) state.currentPage = totalPages;
    if (state.currentPage < 1) state.currentPage = 1;
    const startIdx = (state.currentPage - 1) * PAGE_SIZE;
    const paged = filtered.slice(startIdx, startIdx + PAGE_SIZE);

    if (!paged.length) {
      els.cardsGrid.innerHTML = '<div class="org-state-box" style="grid-column: 1 / -1;"><div class="org-state-title">No members found</div><div>Adjust search or department filters.</div></div>';
      els.tbody.innerHTML = '<tr><td colspan="6"><div class="org-state-box"><div class="org-state-title">No members found</div></div></td></tr>';
    } else {
      const canOpenProfile = Boolean(state.meta?.canViewAllTeamsTab || state.meta?.canCreateTeam);
      els.cardsGrid.innerHTML = paged.map((m, idx) => {
        const theme = CARD_THEMES[idx % CARD_THEMES.length];
        const status = (m.status || 'ACTIVE').toUpperCase();
        const cardAttr = canOpenProfile ? `data-url="/workspace/employees/${OrgUI.esc(m.employeeId)}"` : '';
        const actionHtml = canOpenProfile
          ? `<a href="/workspace/employees/${OrgUI.esc(m.employeeId)}" class="org-dir-card-arrow" data-stop-row>View Profile &rarr;</a>`
          : (m.email ? `<a href="mailto:${OrgUI.esc(m.email)}" class="org-dir-card-arrow" data-stop-row>Email &rarr;</a>` : '');
        return `
          <article class="org-dir-card org-dir-card--${theme}" ${cardAttr}>
            <div>
              <div class="org-dir-card-top">
                <div class="org-dir-card-icon"><span style="font-weight:800;font-size:0.875rem;">${OrgUI.esc(m.initials || 'TM')}</span></div>
                <div class="org-dir-card-header-info">
                  <h3 class="org-dir-card-title">${OrgUI.esc(m.fullName)}</h3>
                  <p class="org-dir-card-sub">${OrgUI.esc(m.jobTitle || 'Member')} · ${OrgUI.esc(m.departmentName || 'Workspace')}</p>
                </div>
              </div>
              ${m.email ? `<p class="org-dir-card-desc">${OrgUI.esc(m.email)}</p>` : ''}
              <div class="org-dir-card-badges">
                <span class="org-meta-badge ${OrgUI.statusBadgeClass(status)}">${OrgUI.esc(status)}</span>
                ${(m.visibleTeams || []).map(lbl => `<span class="org-meta-badge">${OrgUI.esc(lbl)}</span>`).join('')}
              </div>
            </div>
            <div class="org-dir-card-bottom">
              <div class="org-dir-card-stats">Joined ${OrgUI.esc(OrgUI.formatDate(m.joinedDate))}</div>
              <div class="org-dir-card-actions">
                ${actionHtml}
              </div>
            </div>
          </article>`;
      }).join('');

      els.cardsGrid.querySelectorAll('.org-dir-card[data-url]').forEach(card => {
        card.addEventListener('click', (e) => {
          if (e.target.closest('[data-stop-row]')) return;
          window.location.href = card.getAttribute('data-url');
        });
      });

      els.tbody.innerHTML = paged.map(m => {
        const status = (m.status || 'ACTIVE').toUpperCase();
        return `
          <tr class="org-row-clickable" data-url="/workspace/employees/${OrgUI.esc(m.employeeId)}">
            <td>
              <div class="org-dir-table-person">
                <span class="org-dir-table-avatar">${OrgUI.esc(m.initials || 'TM')}</span>
                <div>
                  <div style="font-weight:700;">${OrgUI.esc(m.fullName)}</div>
                  <div class="org-dir-table-meta">${OrgUI.esc(m.jobTitle || 'Member')}${m.email ? ` · ${OrgUI.esc(m.email)}` : ''}</div>
                </div>
              </div>
            </td>
            <td>${OrgUI.esc(m.departmentName || 'Workspace')}</td>
            <td>${(m.visibleTeams || []).map(lbl => `<span class="org-meta-badge" style="margin-right:4px;">${OrgUI.esc(lbl)}</span>`).join('')}</td>
            <td><span class="org-meta-badge ${OrgUI.statusBadgeClass(status)}">${OrgUI.esc(status)}</span></td>
            <td style="white-space:nowrap;">${OrgUI.formatDate(m.joinedDate)}</td>
            <td><a href="/workspace/employees/${OrgUI.esc(m.employeeId)}" class="org-btn-secondary org-btn-sm" data-stop-row>View Profile</a></td>
          </tr>`;
      }).join('');

      els.tbody.querySelectorAll('tr.org-row-clickable').forEach(row => {
        row.addEventListener('click', (e) => {
          if (e.target.closest('[data-stop-row]')) return;
          window.location.href = row.getAttribute('data-url');
        });
      });
    }

    OrgUI.renderPaginationBar({
      barEl: els.paginationBar,
      infoEl: els.paginationInfo,
      controlsEl: els.paginationControls,
      total,
      currentPage: state.currentPage,
      pageSize: PAGE_SIZE,
      onPageChange: (next) => {
        state.currentPage = next;
        renderMembersCollection();
        window.scrollTo({ top: 0, behavior: 'smooth' });
      }
    });
  }

  function renderProjectsCollection() {
    if (els.theadRow) {
      els.theadRow.innerHTML = '<th>Project</th><th>Teams</th><th>Owner</th><th>Progress</th><th>Status</th><th>Due Date</th><th>Actions</th>';
    }
    const q = (els.search?.value || '').trim().toLowerCase();
    const filtered = (state.projectsData || []).filter(p => {
      if (!q) return true;
      return (p.name || '').toLowerCase().includes(q)
        || (p.projectCode || '').toLowerCase().includes(q)
        || (p.ownerName || '').toLowerCase().includes(q)
        || (p.teamNames || []).some(tn => tn.toLowerCase().includes(q));
    });

    const total = filtered.length;
    const totalPages = Math.max(1, Math.ceil(total / PAGE_SIZE));
    if (state.currentPage > totalPages) state.currentPage = totalPages;
    if (state.currentPage < 1) state.currentPage = 1;
    const startIdx = (state.currentPage - 1) * PAGE_SIZE;
    const paged = filtered.slice(startIdx, startIdx + PAGE_SIZE);

    if (!paged.length) {
      els.cardsGrid.innerHTML = '<div class="org-state-box" style="grid-column: 1 / -1;"><div class="org-state-title">No projects found</div><div>No authorized projects match your filter.</div></div>';
      els.tbody.innerHTML = '<tr><td colspan="7"><div class="org-state-box"><div class="org-state-title">No projects found</div></div></td></tr>';
    } else {
      els.cardsGrid.innerHTML = paged.map((p, idx) => {
        const theme = CARD_THEMES[idx % CARD_THEMES.length];
        const status = (p.status || 'ACTIVE').toUpperCase();
        return `
          <article class="org-dir-card org-dir-card--${theme}" data-url="/pages/projects/project-tabs/project-detail/project-detail.html?id=${OrgUI.esc(p.id)}">
            <div>
              <div class="org-dir-card-top">
                <div class="org-dir-card-icon">${OrgUI.renderIconSvg('layers')}</div>
                <div class="org-dir-card-header-info">
                  <h3 class="org-dir-card-title">${OrgUI.esc(p.name)}</h3>
                  <p class="org-dir-card-sub">${OrgUI.esc(p.projectCode || 'PRJ')} · Owner: ${OrgUI.esc(p.ownerName || 'Unassigned')}</p>
                </div>
              </div>
              <p class="org-dir-card-desc">${OrgUI.esc(p.description || 'Assigned team deliverable')}</p>
              <div class="org-dir-card-badges">
                <span class="org-meta-badge ${OrgUI.statusBadgeClass(status)}">${OrgUI.esc(status)}</span>
                <span class="org-meta-badge">${p.progress ?? 0}% complete</span>
                ${(p.teamNames || []).map(tn => `<span class="org-meta-badge">${OrgUI.esc(tn)}</span>`).join('')}
              </div>
            </div>
            <div class="org-dir-card-bottom">
              <div class="org-dir-card-stats">${p.dueDate ? `Due ${OrgUI.esc(OrgUI.formatDate(p.dueDate))}` : 'No due date'}</div>
              <div class="org-dir-card-actions">
                <a href="/pages/projects/project-tabs/project-detail/project-detail.html?id=${OrgUI.esc(p.id)}" class="org-dir-card-arrow" data-stop-row>Open Project &rarr;</a>
              </div>
            </div>
          </article>`;
      }).join('');

      els.cardsGrid.querySelectorAll('.org-dir-card').forEach(card => {
        card.addEventListener('click', (e) => {
          if (e.target.closest('[data-stop-row]')) return;
          window.location.href = card.getAttribute('data-url');
        });
      });

      els.tbody.innerHTML = paged.map(p => {
        const status = (p.status || 'ACTIVE').toUpperCase();
        return `
          <tr class="org-row-clickable" data-url="/pages/projects/project-tabs/project-detail/project-detail.html?id=${OrgUI.esc(p.id)}">
            <td>
              <div class="org-dir-table-entity">
                <div class="org-dir-table-icon">${OrgUI.renderIconSvg('layers')}</div>
                <div>
                  <div class="org-dir-table-name">
                    <span>${OrgUI.esc(p.name)}</span>
                    <span class="org-meta-badge">${OrgUI.esc(p.projectCode || 'PRJ')}</span>
                  </div>
                  <div class="org-dir-table-meta">${OrgUI.esc(p.priority || 'MEDIUM')} priority</div>
                </div>
              </div>
            </td>
            <td>${(p.teamNames || []).map(tn => `<span class="org-meta-badge" style="margin-right:4px;">${OrgUI.esc(tn)}</span>`).join('')}</td>
            <td>
              <div class="org-dir-table-person">
                <span class="org-dir-table-avatar">${OrgUI.esc(p.ownerInitials || '--')}</span>
                <span>${OrgUI.esc(p.ownerName || 'Unassigned')}</span>
              </div>
            </td>
            <td><strong>${p.progress ?? 0}%</strong></td>
            <td><span class="org-meta-badge ${OrgUI.statusBadgeClass(status)}">${OrgUI.esc(status)}</span></td>
            <td style="white-space:nowrap;">${OrgUI.formatDate(p.dueDate)}</td>
            <td><a href="/pages/projects/project-tabs/project-detail/project-detail.html?id=${OrgUI.esc(p.id)}" class="org-btn-secondary org-btn-sm" data-stop-row>Open</a></td>
          </tr>`;
      }).join('');

      els.tbody.querySelectorAll('tr.org-row-clickable').forEach(row => {
        row.addEventListener('click', (e) => {
          if (e.target.closest('[data-stop-row]')) return;
          window.location.href = row.getAttribute('data-url');
        });
      });
    }

    OrgUI.renderPaginationBar({
      barEl: els.paginationBar,
      infoEl: els.paginationInfo,
      controlsEl: els.paginationControls,
      total,
      currentPage: state.currentPage,
      pageSize: PAGE_SIZE,
      onPageChange: (next) => {
        state.currentPage = next;
        renderProjectsCollection();
        window.scrollTo({ top: 0, behavior: 'smooth' });
      }
    });
  }

  function bindTeamActionButtons(rootEl) {
    rootEl.querySelectorAll('.btn-edit-team').forEach(b => b.addEventListener('click', () => openTeamModal(b.getAttribute('data-id'))));
    rootEl.querySelectorAll('.btn-arch-team').forEach(b => b.addEventListener('click', () => openArchiveModal(
      b.getAttribute('data-id'), b.getAttribute('data-name'), b.getAttribute('data-status')
    )));
  }

  async function populateLeadAndMembersForDepartment(deptId, currentLeadId = null) {
    if (!state.editingTeamId && deptId) {
      try {
        state.options = await OrgUI.apiFetch(`/api/teams/options?departmentId=${encodeURIComponent(deptId)}`);
      } catch (_) {}
    }

    const emps = (state.options && (state.options.employees || state.options.departmentEmployees)) || [];
    const leadCandidates = currentLeadId && !emps.some(e => e.id === currentLeadId)
      ? [...emps, ...(state.options.employees || []).filter(e => e.id === currentLeadId)]
      : emps;

    const leadSel = document.getElementById('tf-lead');
    leadSel.innerHTML = '<option value="">Unassigned (assign later)</option>' +
      leadCandidates.map(e => `<option value="${OrgUI.esc(e.id)}">${OrgUI.esc(e.name)} · ${OrgUI.esc(e.departmentName || 'Unassigned')}</option>`).join('');
    if (currentLeadId) leadSel.value = currentLeadId;

    if (!state.editingTeamId) {
      const pickerEl = document.getElementById('tf-members-picker');
      if (pickerEl) {
        pickerEl.innerHTML = emps.length
          ? emps.map(e => `
            <div class="org-member-option" style="cursor:default;">
              <div class="org-member-option-left">
                <input type="checkbox" class="tf-member-chk" value="${OrgUI.esc(e.id)}">
                <span class="org-avatar">${OrgUI.esc(e.initials || 'EM')}</span>
                <div>
                  <div style="font-size:12.5px; font-weight:700;">${OrgUI.esc(e.name)}</div>
                  <div style="font-size:11px; color:var(--dash-text-muted);">${OrgUI.esc(e.jobTitle)} · ${OrgUI.esc(e.departmentName || 'Unassigned')} · ${OrgUI.esc(e.status || 'ACTIVE')}</div>
                </div>
              </div>
              <div style="display:flex; align-items:center; gap:6px;">
                <span class="org-code-chip">${(e.existingTeams && e.existingTeams.length) ? `${e.existingTeams.length} team(s)` : '0 teams'}</span>
                <select class="org-select tf-member-role" data-emp-id="${OrgUI.esc(e.id)}" style="height:30px; min-width:125px; font-size:11.5px;">
                  ${(state.options.memberRoles || ['Member']).filter(r => r !== 'Team Lead').map(r => `<option value="${OrgUI.esc(r)}" ${r === 'Member' ? 'selected' : ''}>${OrgUI.esc(r)}</option>`).join('')}
                </select>
              </div>
            </div>`).join('')
          : `<div class="org-state-box">No employees in this department yet — you can create the team now and assign employees later.</div>`;
      }
    }
  }

  async function openTeamModal(teamId = null) {
    state.editingTeamId = teamId;
    const existing = teamId ? state.items.find(t => t.id === teamId) || state.allAuthorizedTeams.find(t => t.id === teamId) : null;
    state.editingTeamCaps = existing ? (existing.capabilities || {}) : null;

    const modalErr = document.getElementById('tm-modal-error');
    modalErr.classList.add('org-hidden');
    document.getElementById('tm-modal-form').reset();

    state.options = await OrgUI.apiFetch('/api/teams/options');
    const depts = state.options.departments || [];
    if (!depts.length && !existing) {
      OrgUI.showToast('No authorized active Department available for creating a Team.', true);
      return;
    }

    const deptSel = document.getElementById('tf-department');
    deptSel.innerHTML = '<option value="" disabled selected>Select department</option>' +
      depts.map(d => `<option value="${OrgUI.esc(d.id)}">${OrgUI.esc(d.name)} (${OrgUI.esc(d.code)})</option>`).join('');

    const catSel = document.getElementById('tf-category');
    catSel.innerHTML = (state.options.categories || []).map(c => `<option value="${OrgUI.esc(c)}">${OrgUI.esc(c)}</option>`).join('');

    const allEmps = state.options.employees || [];
    const empOpts = allEmps.map(e => `<option value="${OrgUI.esc(e.id)}">${OrgUI.esc(e.name)} · ${OrgUI.esc(e.jobTitle || 'Member')}</option>`).join('');
    document.getElementById('tf-assistant').innerHTML = '<option value="">None (optional)</option>' + empOpts;
    document.getElementById('tf-manager').innerHTML = '<option value="">None (optional)</option>' + empOpts;

    state.selectedIcon = 'users';
    state.uploadedLogoUrl = null;
    updateTeamImgPreview(null);

    const membersSec = document.getElementById('tf-members-section');

    if (existing) {
      const caps = existing.capabilities || {};
      membersSec.classList.add('org-hidden');
      document.getElementById('tm-modal-title').textContent = 'edit team.';
      document.getElementById('btn-submit-tm-modal').textContent = 'Save Changes';
      document.getElementById('tf-name').value = existing.name || '';
      document.getElementById('tf-code').value = existing.code || '';
      document.getElementById('tf-description').value = existing.description || '';
      if (existing.departmentId && !Array.from(deptSel.options).some(o => o.value === existing.departmentId)) {
        deptSel.insertAdjacentHTML('beforeend', `<option value="${OrgUI.esc(existing.departmentId)}">${OrgUI.esc(existing.departmentName || 'Department')}</option>`);
      }
      deptSel.value = existing.departmentId || '';
      deptSel.disabled = !caps.canTransfer;
      catSel.value = existing.category || 'Development';
      await populateLeadAndMembersForDepartment(existing.departmentId, existing.teamLeadId);
      document.getElementById('tf-lead').disabled = true;
      document.getElementById('tf-assistant').value = existing.assistantTeamLeadId || '';
      document.getElementById('tf-assistant').disabled = !caps.canChangeLead;
      document.getElementById('tf-manager').value = existing.reportingManagerId || '';
      document.getElementById('tf-visibility').value = existing.visibility || 'ORGANIZATION_WIDE';
      document.getElementById('tf-status-display').value = existing.status || 'ACTIVE';
      document.getElementById('tf-created-by').value = existing.createdByName || user.fullName || 'Workspace User';
      document.getElementById('tf-created-date').value = OrgUI.formatDate(existing.createdAt);
      state.selectedIcon = existing.icon || 'users';
      if (existing.logoUrl) {
        state.uploadedLogoUrl = existing.logoUrl;
        updateTeamImgPreview(existing.logoUrl);
      }
    } else {
      membersSec.classList.remove('org-hidden');
      document.getElementById('tm-modal-title').textContent = 'create team.';
      document.getElementById('btn-submit-tm-modal').textContent = 'Create Team';
      deptSel.disabled = false;
      document.getElementById('tf-lead').disabled = false;
      document.getElementById('tf-assistant').disabled = false;
      document.getElementById('tf-code').value = 'TEAM-NEW-01';
      deptSel.value = depts[0].id;
      await populateLeadAndMembersForDepartment(depts[0].id);
      document.getElementById('tf-status-display').value = 'Active (Default)';
      document.getElementById('tf-created-by').value = user.fullName || user.email || 'Current User';
      document.getElementById('tf-created-date').value = OrgUI.formatDate(new Date().toISOString());
    }

    OrgUI.renderIconPicker('tf-icon-picker', state.options.icons || ['users', 'code', 'palette'], state.selectedIcon, (ic) => {
      state.selectedIcon = ic;
    });
    OrgUI.openModal('team-form-modal');
  }

  function updateTeamImgPreview(url) {
    const prev = document.getElementById('tf-image-preview');
    const clearBtn = document.getElementById('btn-clear-team-img');
    const label = document.getElementById('tf-image-label');
    if (url) {
      prev.innerHTML = `<img src="${OrgUI.esc(url)}" alt="Team image">`;
      prev.classList.remove('org-hidden');
      clearBtn.classList.remove('org-hidden');
      label.textContent = 'Team image uploaded';
    } else {
      prev.innerHTML = '';
      prev.classList.add('org-hidden');
      clearBtn.classList.add('org-hidden');
      label.textContent = 'PNG, JPEG, WebP up to 5MB';
    }
  }

  function openArchiveModal(teamId, name, currentStatus) {
    const isArchived = (currentStatus || '').toUpperCase() === 'ARCHIVED';
    state.pendingArchive = { teamId, nextStatus: isArchived ? 'ACTIVE' : 'ARCHIVED' };
    document.getElementById('tm-arch-title').textContent = isArchived ? 'Reactivate Team' : 'Archive Team';
    document.getElementById('tm-arch-msg').textContent = isArchived
      ? `Reactivate "${name}" so new members and projects can be assigned?`
      : `Archive "${name}"? Teams with active projects cannot be archived.`;
    document.getElementById('tm-arch-reason').value = '';
    document.getElementById('tm-arch-error').classList.add('org-hidden');
    OrgUI.openModal('tm-archive-modal');
  }

  // Event Listeners
  document.querySelectorAll('.tm-scope-tab').forEach(btn => {
    btn.addEventListener('click', async () => {
      const next = btn.getAttribute('data-tab');
      if (!next || btn.classList.contains('org-hidden')) return;
      state.activeTab = next;
      const u = new URL(window.location.href);
      u.searchParams.set('tab', next);
      window.history.replaceState({}, '', u.toString());
      await loadTeams();
    });
  });

  document.getElementById('tf-name').addEventListener('input', (e) => {
    if (!state.editingTeamId) {
      document.getElementById('tf-code').value = OrgUI.generateCodePreview(e.target.value, 'TEAM');
    }
  });
  document.getElementById('tf-department').addEventListener('change', async (e) => {
    if (!state.editingTeamId) await populateLeadAndMembersForDepartment(e.target.value);
  });

  document.getElementById('btn-choose-team-img').addEventListener('click', () => document.getElementById('tf-image-file').click());
  document.getElementById('tf-image-file').addEventListener('change', async (e) => {
    const file = e.target.files[0];
    if (!file) return;
    try {
      const up = await OrgUI.uploadImage(file, 'teams');
      state.uploadedLogoUrl = up.url;
      updateTeamImgPreview(up.url);
      OrgUI.showToast('Team image uploaded');
    } catch (err) {
      OrgUI.showToast(err.message || 'Image upload failed', true);
    }
  });
  document.getElementById('btn-clear-team-img').addEventListener('click', () => {
    state.uploadedLogoUrl = null;
    updateTeamImgPreview(null);
  });

  document.getElementById('tm-modal-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    const errEl = document.getElementById('tm-modal-error');
    errEl.classList.add('org-hidden');

    const name = document.getElementById('tf-name').value.trim();
    const description = document.getElementById('tf-description').value.trim();
    const deptId = document.getElementById('tf-department').value;
    if (!name || !description || !deptId) {
      errEl.textContent = 'Team name, description, and department are required.';
      errEl.classList.remove('org-hidden');
      return;
    }

    const assistVal = document.getElementById('tf-assistant').value || null;
    const mgrVal = document.getElementById('tf-manager').value || null;

    try {
      if (state.editingTeamId) {
        const caps = state.editingTeamCaps || {};
        const payload = {
          name,
          description,
          category: document.getElementById('tf-category').value,
          icon: state.selectedIcon,
          logoUrl: state.uploadedLogoUrl,
          reportingManagerId: mgrVal,
          clearReportingManager: !mgrVal,
          visibility: document.getElementById('tf-visibility').value
        };
        if (caps.canTransfer) payload.departmentId = deptId;
        if (caps.canChangeLead) {
          payload.assistantTeamLeadId = assistVal;
          payload.clearAssistantTeamLead = !assistVal;
        }
        await OrgUI.apiFetch(`/api/teams/${state.editingTeamId}`, {
          method: 'PUT',
          body: payload
        });
        OrgUI.showToast('Team updated');
      } else {
        const leadId = document.getElementById('tf-lead').value || null;
        const members = [];
        if (leadId) {
          members.push({ employeeId: leadId, memberRole: 'Team Lead' });
        }
        document.querySelectorAll('.tf-member-chk:checked').forEach(chk => {
          if (chk.value !== leadId) {
            const roleSel = document.querySelector(`.tf-member-role[data-emp-id="${chk.value}"]`);
            members.push({ employeeId: chk.value, memberRole: roleSel ? roleSel.value : 'Member' });
          }
        });
        await OrgUI.apiFetch('/api/teams', {
          method: 'POST',
          body: {
            name,
            description,
            departmentId: deptId,
            category: document.getElementById('tf-category').value,
            icon: state.selectedIcon,
            logoUrl: state.uploadedLogoUrl,
            teamLeadId: leadId,
            assistantTeamLeadId: assistVal,
            reportingManagerId: mgrVal,
            visibility: document.getElementById('tf-visibility').value,
            members
          }
        });
        OrgUI.showToast('Team created');
      }
      OrgUI.closeModal('team-form-modal');
      state.membersLoaded = false;
      state.projectsLoaded = false;
      await loadTeams();
    } catch (err) {
      errEl.textContent = err.message || 'Failed to save team';
      errEl.classList.remove('org-hidden');
    }
  });

  document.getElementById('btn-confirm-tm-archive').addEventListener('click', async () => {
    if (!state.pendingArchive) return;
    const errEl = document.getElementById('tm-arch-error');
    errEl.classList.add('org-hidden');
    try {
      const endpoint = state.pendingArchive.nextStatus === 'ARCHIVED'
        ? `/api/teams/${state.pendingArchive.teamId}/archive`
        : `/api/teams/${state.pendingArchive.teamId}/status`;
      await OrgUI.apiFetch(endpoint, {
        method: 'PATCH',
        body: {
          status: state.pendingArchive.nextStatus,
          reason: document.getElementById('tm-arch-reason').value.trim() || null
        }
      });
      OrgUI.closeModal('tm-archive-modal');
      state.membersLoaded = false;
      state.projectsLoaded = false;
      OrgUI.showToast('Team status updated');
      await loadTeams();
    } catch (err) {
      errEl.textContent = err.message || 'Failed to update team status';
      errEl.classList.remove('org-hidden');
    }
  });

  els.btnCreate.addEventListener('click', () => openTeamModal(null));
  document.getElementById('btn-close-tm-modal').addEventListener('click', () => OrgUI.closeModal('team-form-modal'));
  document.getElementById('btn-cancel-tm-modal').addEventListener('click', () => OrgUI.closeModal('team-form-modal'));
  document.getElementById('btn-close-tm-archive').addEventListener('click', () => OrgUI.closeModal('tm-archive-modal'));
  document.getElementById('btn-cancel-tm-archive').addEventListener('click', () => OrgUI.closeModal('tm-archive-modal'));

  if (els.btnViewCards) els.btnViewCards.addEventListener('click', () => applyViewMode('cards'));
  if (els.btnViewTable) els.btnViewTable.addEventListener('click', () => applyViewMode('table'));

  els.search.addEventListener('input', () => {
    clearTimeout(state.debounceTimer);
    if (state.activeTab === 'members') {
      state.currentPage = 1;
      state.debounceTimer = setTimeout(renderMembersCollection, 180);
      return;
    }
    if (state.activeTab === 'projects') {
      state.currentPage = 1;
      state.debounceTimer = setTimeout(renderProjectsCollection, 180);
      return;
    }
    state.debounceTimer = setTimeout(loadTeams, 250);
  });
  els.deptFilter.addEventListener('change', () => {
    if (state.activeTab === 'members') {
      state.currentPage = 1;
      renderMembersCollection();
      return;
    }
    loadTeams();
  });
  [els.leadFilter, els.statusFilter].forEach(sel => sel.addEventListener('change', loadTeams));

  applyViewMode(state.viewMode);
  await loadTeams();
})();
