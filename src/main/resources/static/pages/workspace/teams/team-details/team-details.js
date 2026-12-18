/**
 * BRICK — Team Details Page Controller (6 Tabs)
 * Path: /pages/workspace/teams/team-details/team-details.js
 */
(async () => {
  const user = await OrgUI.initShell();
  if (!user) return;

  const teamId = OrgUI.resolveIdFromUrl('teams');
  if (!teamId) {
    window.location.href = '/workspace/teams';
    return;
  }

  const state = {
    team: null,
    options: null,
    members: [],
    projects: [],
    tasks: [],
    activeTab: new URLSearchParams(window.location.search).get('tab') || 'overview'
  };

  const THEMES = OrgUI.CARD_THEMES || ['lavender', 'peach', 'blue', 'green'];
  const MEMBER_ROLES = ['Assistant Team Lead', 'Core Contributor', 'Specialist', 'Reviewer', 'Member'];

  function bindMemberActions(rootEl) {
    rootEl.querySelectorAll('.td-role-select').forEach(sel => {
      sel.addEventListener('change', async () => {
        try {
          await OrgUI.apiFetch(`/api/teams/${teamId}/members/${sel.getAttribute('data-emp-id')}`, {
            method: 'PATCH',
            body: { memberRole: sel.value }
          });
          OrgUI.showToast('Member role updated');
        } catch (err) {
          OrgUI.showToast(err.message || 'Could not update role', true);
          loadMembers();
        }
      });
    });

    rootEl.querySelectorAll('.btn-rm-member').forEach(btn => {
      btn.addEventListener('click', () => {
        state.pendingRemoveMember = {
          employeeId: btn.getAttribute('data-emp-id'),
          fullName: btn.getAttribute('data-emp-name')
        };
        document.getElementById('trm-error').classList.add('org-hidden');
        document.getElementById('trm-intro').textContent =
          `${state.pendingRemoveMember.fullName} will be removed from ${state.team?.name || 'this team'}.`;
        document.getElementById('trm-dept-line').textContent =
          `Their ${state.team?.departmentName || 'primary'} department membership remains unchanged.`;
        OrgUI.openModal('td-remove-member-modal');
      });
    });
  }

  const membersCollection = OrgUI.createCollectionController({
    storageKey: 'brick-td-members-view',
    btnCards: document.getElementById('td-members-btn-cards'),
    btnTable: document.getElementById('td-members-btn-table'),
    cardsEl: document.getElementById('td-members-cards'),
    tableEl: document.getElementById('td-members-table-wrap'),
    paginationBar: document.getElementById('td-members-pagination-bar'),
    paginationInfo: document.getElementById('td-members-pagination-info'),
    paginationControls: document.getElementById('td-members-pagination-controls'),
    scrollTarget: document.getElementById('pane-members'),
    renderCards: (paged) => {
      const container = document.getElementById('td-members-cards');
      const caps = state.team?.capabilities || {};
      if (!paged.length) {
        container.innerHTML = `<div class="org-state-box" style="grid-column:1/-1;"><div class="org-state-title">No members match your filter</div></div>`;
        return;
      }
      container.innerHTML = paged.map((m, idx) => {
        const theme = THEMES[idx % THEMES.length];
        const status = (m.status || 'ACTIVE').toUpperCase();
        const isLead = state.team && m.employeeId === state.team.teamLeadId && status === 'ACTIVE';
        const otherTeams = (m.existingTeams || []).filter(tn => !state.team || tn !== state.team.name);
        const roleControl = (caps.canManageMembers && status === 'ACTIVE' && !isLead)
          ? `<select class="org-select td-role-select" data-emp-id="${OrgUI.esc(m.employeeId)}" style="height:30px; min-width:130px; font-size:11.5px;" data-stop-row>
               ${MEMBER_ROLES.map(r => `<option value="${OrgUI.esc(r)}" ${r === m.memberRole ? 'selected' : ''}>${OrgUI.esc(r)}</option>`).join('')}
             </select>`
          : `<span class="org-meta-badge">${OrgUI.esc(m.memberRole || 'Member')}</span>`;

        return `
          <article class="org-dir-card org-dir-card--${theme}" data-url="/workspace/employees/${OrgUI.esc(m.employeeId)}">
            <div>
              <div class="org-dir-card-top">
                <div class="org-dir-card-icon"><span style="font-weight:800;font-size:0.875rem;">${OrgUI.esc(m.initials || 'TM')}</span></div>
                <div class="org-dir-card-header-info">
                  <h3 class="org-dir-card-title">${OrgUI.esc(m.fullName)}</h3>
                  <p class="org-dir-card-sub">${OrgUI.esc(m.jobTitle || 'Member')} · ${OrgUI.esc(m.departmentName || 'Unassigned')}</p>
                </div>
              </div>
              <p class="org-dir-card-desc">${OrgUI.esc(m.email)}</p>
              <div class="org-dir-card-badges">
                <span class="org-meta-badge ${OrgUI.statusBadgeClass(status)}">${OrgUI.esc(status)}</span>
                ${isLead ? '<span class="org-badge-auto">TEAM LEAD</span>' : ''}
                ${otherTeams.length ? `<span class="org-meta-badge">Also in: ${OrgUI.esc(otherTeams.join(', '))}</span>` : ''}
              </div>
            </div>
            <div class="org-dir-card-bottom">
              <div class="org-dir-card-stats">Joined ${OrgUI.esc(OrgUI.formatDate(m.joinedDate))}</div>
              <div class="org-dir-card-actions">
                ${roleControl}
                ${(caps.canManageMembers && status === 'ACTIVE' && !isLead)
                  ? `<button type="button" class="org-btn-danger org-btn-sm btn-rm-member" data-emp-id="${OrgUI.esc(m.employeeId)}" data-emp-name="${OrgUI.esc(m.fullName)}" data-stop-row>Remove</button>`
                  : ''}
              </div>
            </div>
          </article>`;
      }).join('');
      container.querySelectorAll('.org-dir-card').forEach(c => {
        c.addEventListener('click', (e) => {
          if (!e.target.closest('[data-stop-row]')) window.location.href = c.getAttribute('data-url');
        });
      });
      bindMemberActions(container);
    },
    renderTable: (paged) => {
      const caps = state.team?.capabilities || {};
      const tbody = document.getElementById('td-members-tbody');
      if (!paged.length) {
        tbody.innerHTML = `<tr><td colspan="7"><div class="org-state-box"><div class="org-state-title">No members match your filter</div></div></td></tr>`;
        return;
      }
      tbody.innerHTML = paged.map(m => {
        const status = (m.status || 'ACTIVE').toUpperCase();
        const isLead = state.team && m.employeeId === state.team.teamLeadId && status === 'ACTIVE';
        const otherTeams = (m.existingTeams || []).filter(tn => !state.team || tn !== state.team.name);
        const teamPills = otherTeams.length
          ? otherTeams.map(tn => `<span class="org-meta-badge" style="margin-right:4px;">${OrgUI.esc(tn)}</span>`).join('')
          : `<span style="font-size:12px; color:var(--dash-text-light);">None</span>`;
        const roleCell = (caps.canManageMembers && status === 'ACTIVE' && !isLead)
          ? `<select class="org-select td-role-select" data-emp-id="${OrgUI.esc(m.employeeId)}" style="height:32px; min-width:140px; font-size:12px;" data-stop-row>
               ${MEMBER_ROLES.map(r => `<option value="${OrgUI.esc(r)}" ${r === m.memberRole ? 'selected' : ''}>${OrgUI.esc(r)}</option>`).join('')}
             </select>`
          : `<span style="font-weight:700;">${OrgUI.esc(m.memberRole)}</span>${isLead ? ' <span class="org-badge-auto">LEAD</span>' : ''}`;
        const actionCell = (caps.canManageMembers && status === 'ACTIVE' && !isLead)
          ? `<button type="button" class="org-btn-danger org-btn-sm btn-rm-member" data-emp-id="${OrgUI.esc(m.employeeId)}" data-emp-name="${OrgUI.esc(m.fullName)}" data-stop-row>Remove</button>`
          : (isLead ? `<span style="font-size:11.5px; color:var(--dash-text-light);">Active Lead</span>` : '--');

        return `
          <tr class="org-row-clickable" data-url="/workspace/employees/${OrgUI.esc(m.employeeId)}">
            <td>
              <div class="org-dir-table-person">
                <span class="org-dir-table-avatar">${OrgUI.esc(m.initials || 'TM')}</span>
                <div>
                  <div style="font-weight:700;">${OrgUI.esc(m.fullName)}</div>
                  <div class="org-dir-table-meta">${OrgUI.esc(m.jobTitle || '')} · ${OrgUI.esc(m.email)}</div>
                </div>
              </div>
            </td>
            <td>${OrgUI.esc(m.departmentName || 'Unassigned')}</td>
            <td>${roleCell}</td>
            <td>${teamPills}</td>
            <td><span class="org-meta-badge ${OrgUI.statusBadgeClass(status)}">${OrgUI.esc(status)}</span></td>
            <td style="white-space:nowrap;">${OrgUI.formatDate(m.joinedDate)}</td>
            <td>${actionCell}</td>
          </tr>`;
      }).join('');
      tbody.querySelectorAll('tr.org-row-clickable').forEach(r => {
        r.addEventListener('click', (e) => {
          if (!e.target.closest('[data-stop-row]')) window.location.href = r.getAttribute('data-url');
        });
      });
      bindMemberActions(tbody);
    }
  });

  const projectsCollection = OrgUI.createCollectionController({
    storageKey: 'brick-td-projects-view',
    btnCards: document.getElementById('td-projects-btn-cards'),
    btnTable: document.getElementById('td-projects-btn-table'),
    cardsEl: document.getElementById('td-projects-cards'),
    tableEl: document.getElementById('td-projects-table-wrap'),
    paginationBar: document.getElementById('td-projects-pagination-bar'),
    paginationInfo: document.getElementById('td-projects-pagination-info'),
    paginationControls: document.getElementById('td-projects-pagination-controls'),
    scrollTarget: document.getElementById('pane-projects'),
    renderCards: (paged) => {
      const container = document.getElementById('td-projects-cards');
      if (!paged.length) {
        container.innerHTML = `<div class="org-state-box" style="grid-column:1/-1;"><div class="org-state-title">No projects assigned to this team</div><div>Assign this team during Project creation or project team setup.</div></div>`;
        return;
      }
      container.innerHTML = paged.map((p, idx) => {
        const theme = THEMES[idx % THEMES.length];
        const status = (p.status || 'ACTIVE').toUpperCase();
        const url = `/pages/projects/project-tabs/project-detail/project-detail.html?id=${OrgUI.esc(p.id)}`;
        return `
          <article class="org-dir-card org-dir-card--${theme}" data-url="${url}">
            <div>
              <div class="org-dir-card-top">
                <div class="org-dir-card-icon">${OrgUI.ICONS.briefcase}</div>
                <div class="org-dir-card-header-info">
                  <h3 class="org-dir-card-title">${OrgUI.esc(p.name)}</h3>
                  <p class="org-dir-card-sub">Owner: ${OrgUI.esc(p.ownerName || 'Unassigned')}</p>
                </div>
              </div>
              <div class="org-dir-card-badges">
                <span class="org-meta-badge ${OrgUI.statusBadgeClass(status)}">${OrgUI.esc(status)}</span>
                <span class="org-meta-badge">${OrgUI.esc(p.projectCode || '--')}</span>
                <span class="org-meta-badge">${OrgUI.esc(p.priority || 'MEDIUM')}</span>
              </div>
            </div>
            <div class="org-dir-card-bottom">
              <div class="org-dir-card-stats">${p.progress ?? 0}% complete · Due ${OrgUI.esc(OrgUI.formatDate(p.dueDate))}</div>
              <a href="${url}" class="org-dir-card-arrow" data-stop-row>&rarr;</a>
            </div>
          </article>`;
      }).join('');
      container.querySelectorAll('.org-dir-card').forEach(c => {
        c.addEventListener('click', (e) => {
          if (!e.target.closest('[data-stop-row]')) window.location.href = c.getAttribute('data-url');
        });
      });
    },
    renderTable: (paged) => {
      const tbody = document.getElementById('td-projects-tbody');
      if (!paged.length) {
        tbody.innerHTML = `<tr><td colspan="6"><div class="org-state-box"><div class="org-state-title">No projects assigned to this team</div></div></td></tr>`;
        return;
      }
      tbody.innerHTML = paged.map(p => {
        const status = (p.status || 'ACTIVE').toUpperCase();
        const url = `/pages/projects/project-tabs/project-detail/project-detail.html?id=${OrgUI.esc(p.id)}`;
        return `
          <tr class="org-row-clickable" data-url="${url}">
            <td><div class="org-dir-table-name"><span>${OrgUI.esc(p.name)}</span><span class="org-meta-badge">${OrgUI.esc(p.projectCode || '--')}</span></div></td>
            <td>${OrgUI.esc(p.ownerName || 'Unassigned')}</td>
            <td><span class="org-meta-badge">${OrgUI.esc(p.priority || 'MEDIUM')}</span></td>
            <td><span class="org-meta-badge ${OrgUI.statusBadgeClass(status)}">${OrgUI.esc(status)}</span></td>
            <td style="white-space:nowrap;">${OrgUI.formatDate(p.dueDate)}</td>
            <td><strong>${p.progress ?? 0}%</strong></td>
          </tr>`;
      }).join('');
      tbody.querySelectorAll('tr.org-row-clickable').forEach(r => {
        r.addEventListener('click', () => window.location.href = r.getAttribute('data-url'));
      });
    }
  });

  const tasksCollection = OrgUI.createCollectionController({
    storageKey: 'brick-td-tasks-view',
    btnCards: document.getElementById('td-tasks-btn-cards'),
    btnTable: document.getElementById('td-tasks-btn-table'),
    cardsEl: document.getElementById('td-tasks-cards'),
    tableEl: document.getElementById('td-tasks-table-wrap'),
    paginationBar: document.getElementById('td-tasks-pagination-bar'),
    paginationInfo: document.getElementById('td-tasks-pagination-info'),
    paginationControls: document.getElementById('td-tasks-pagination-controls'),
    scrollTarget: document.getElementById('pane-tasks'),
    renderCards: (paged) => {
      const container = document.getElementById('td-tasks-cards');
      if (!paged.length) {
        container.innerHTML = `<div class="org-state-box" style="grid-column:1/-1;"><div class="org-state-title">No team tasks recorded</div></div>`;
        return;
      }
      container.innerHTML = paged.map((t, idx) => {
        const theme = THEMES[idx % THEMES.length];
        const status = (t.status || 'TODO').toUpperCase();
        return `
          <article class="org-dir-card org-dir-card--${theme}">
            <div>
              <div class="org-dir-card-top">
                <div class="org-dir-card-icon">${OrgUI.ICONS.layers}</div>
                <div class="org-dir-card-header-info">
                  <h3 class="org-dir-card-title">${OrgUI.esc(t.title)}</h3>
                  <p class="org-dir-card-sub">${OrgUI.esc(t.projectName || 'General')} · ${OrgUI.esc(t.assigneeName || 'Unassigned')}</p>
                </div>
              </div>
              <div class="org-dir-card-badges">
                <span class="org-meta-badge ${OrgUI.statusBadgeClass(status === 'DONE' || status === 'COMPLETED' ? 'ACTIVE' : (t.blocked ? 'ARCHIVED' : 'PENDING'))}">${OrgUI.esc(status)}</span>
                <span class="org-meta-badge">${OrgUI.esc(t.priority || 'MEDIUM')}</span>
                ${t.blocked ? '<span class="org-meta-badge org-meta-badge--danger">Blocked</span>' : ''}
              </div>
            </div>
            <div class="org-dir-card-bottom">
              <div class="org-dir-card-stats">Due ${OrgUI.esc(OrgUI.formatDate(t.dueDate))}</div>
            </div>
          </article>`;
      }).join('');
    },
    renderTable: (paged) => {
      const tbody = document.getElementById('td-tasks-tbody');
      if (!paged.length) {
        tbody.innerHTML = `<tr><td colspan="6"><div class="org-state-box"><div class="org-state-title">No team tasks recorded</div></div></td></tr>`;
        return;
      }
      tbody.innerHTML = paged.map(t => {
        const status = (t.status || 'TODO').toUpperCase();
        return `
          <tr>
            <td><div style="font-weight:700;">${OrgUI.esc(t.title)}</div>${t.blocked ? '<span class="org-meta-badge org-meta-badge--danger">Blocked</span>' : ''}</td>
            <td>${OrgUI.esc(t.projectName || 'General')}</td>
            <td>${OrgUI.esc(t.assigneeName || 'Unassigned')}</td>
            <td><span class="org-meta-badge">${OrgUI.esc(t.priority || 'MEDIUM')}</span></td>
            <td><span class="org-meta-badge ${OrgUI.statusBadgeClass(status === 'DONE' || status === 'COMPLETED' ? 'ACTIVE' : (t.blocked ? 'ARCHIVED' : 'PENDING'))}">${OrgUI.esc(status)}</span></td>
            <td style="white-space:nowrap;">${OrgUI.formatDate(t.dueDate)}</td>
          </tr>`;
      }).join('');
    }
  });

  function switchTab(tabName) {
    const caps = state.team?.capabilities || {};
    let safeTab = tabName || 'overview';
    if (safeTab === 'settings' && !caps.canEditSettings) safeTab = 'overview';
    if (safeTab === 'reports' && !caps.canViewReports) safeTab = 'overview';
    state.activeTab = safeTab;
    document.querySelectorAll('.org-tab-btn').forEach(btn => {
      btn.classList.toggle('active', btn.getAttribute('data-tab') === safeTab);
    });
    document.querySelectorAll('.org-tab-pane').forEach(pane => {
      pane.classList.toggle('active', pane.id === `pane-${safeTab}`);
    });
    const url = new URL(window.location.href);
    url.searchParams.set('tab', safeTab);
    window.history.replaceState({}, '', url.toString());

    if (safeTab === 'members') loadMembers();
    if (safeTab === 'projects') loadProjects();
    if (safeTab === 'tasks') loadTasks();
    if (safeTab === 'calendar') loadCalendar();
    if (safeTab === 'reports') loadReports();
    if (safeTab === 'activity') loadActivityAndLeadHistory();
    if (safeTab === 'settings') hydrateSettingsForm();
  }

  async function loadTeamDetail() {
    const errEl = document.getElementById('td-error-banner');
    errEl.classList.add('org-hidden');
    try {
      state.team = await OrgUI.apiFetch(`/api/teams/${teamId}`);
      document.querySelector('.org-detail-hero')?.classList.remove('org-hidden');
      renderOverview();
      switchTab(state.activeTab);
    } catch (err) {
      document.querySelector('.org-detail-hero')?.classList.add('org-hidden');
      document.querySelectorAll('.org-tab-pane').forEach(p => p.classList.remove('active'));
      errEl.innerHTML = `
        <div style="display:flex;align-items:center;justify-content:space-between;gap:12px;flex-wrap:wrap;">
          <span>${OrgUI.esc(err.message || 'Unable to load team details.')}</span>
          <a href="/workspace/teams" class="org-btn-secondary org-btn-sm">&larr; Back to Visible Teams</a>
        </div>`;
      errEl.classList.remove('org-hidden');
    }
  }

  function renderOverview() {
    const t = state.team;
    const caps = t.capabilities || {};

    document.title = `brick — ${t.name}.`;
    const deptCrumb = document.getElementById('td-dept-crumb');
    deptCrumb.textContent = (t.departmentName || 'Department').toUpperCase();
    deptCrumb.href = `/workspace/departments/${t.departmentId}`;
    document.getElementById('td-code-crumb').textContent = t.code || t.name;

    document.getElementById('td-icon').innerHTML = OrgUI.renderIconSvg(t.icon || 'users', t.logoUrl);
    document.getElementById('td-title').textContent = t.name;
    document.getElementById('td-code').textContent = t.code || '--';
    document.getElementById('td-status-badge').innerHTML = OrgUI.formatStatusBadge(t.status);
    document.getElementById('td-vis-badge').innerHTML = OrgUI.formatVisibilityBadge(t.visibility);
    document.getElementById('td-description').textContent = t.description || '';

    document.getElementById('td-meta-row').innerHTML = `
      <span>Department: <a href="/workspace/departments/${OrgUI.esc(t.departmentId)}">${OrgUI.esc(t.departmentName)}</a></span>
      <span>· Team Lead: <strong>${OrgUI.esc(t.teamLeadName || 'Unassigned')}</strong></span>
      <span>· Created ${OrgUI.formatDate(t.createdAt)}</span>
    `;

    document.getElementById('btn-td-add-members').classList.toggle('org-hidden', !caps.canManageMembers);
    document.getElementById('btn-tab-add-member').classList.toggle('org-hidden', !caps.canManageMembers);
    document.getElementById('btn-td-change-lead').classList.toggle('org-hidden', !caps.canChangeLead);
    document.getElementById('btn-tab-change-lead').classList.toggle('org-hidden', !caps.canChangeLead);
    const archBtn = document.getElementById('btn-td-archive');
    archBtn.classList.toggle('org-hidden', !caps.canArchive);
    archBtn.textContent = (t.status || '').toUpperCase() === 'ARCHIVED' ? 'Reactivate' : 'Archive';

    document.getElementById('btn-tab-settings')?.classList.toggle('org-hidden', !caps.canEditSettings);
    document.getElementById('btn-tab-reports')?.classList.toggle('org-hidden', !caps.canViewReports);

    const statusFilterEl = document.getElementById('td-member-status');
    if (statusFilterEl) {
      statusFilterEl.classList.toggle('org-hidden', !caps.canManageMembers);
      if (!caps.canManageMembers) statusFilterEl.value = 'ACTIVE';
    }

    document.getElementById('tov-members').textContent = t.memberCount ?? 0;
    document.getElementById('tov-projects').textContent = t.projectCount ?? 0;
    document.getElementById('tov-dept').textContent = t.departmentName || '--';
    document.getElementById('tov-lead').textContent = t.teamLeadName || 'Unassigned';
    document.getElementById('tov-desc').textContent = t.description || '';
    document.getElementById('tov-lead-box').textContent = t.teamLeadName || 'Unassigned';
    document.getElementById('tov-assist-box').textContent = t.assistantTeamLeadName || 'None';
    document.getElementById('tov-mgr-box').textContent = t.reportingManagerName || 'None';
    document.getElementById('tov-category').textContent = t.category || 'General';

    const perms = t.permissions || [];
    document.getElementById('tov-perm-pills').innerHTML = perms.length
      ? perms.map(p => `<span class="org-code-chip">${OrgUI.esc(p.replace(/_/g, ' '))}</span>`).join('')
      : `<span style="font-size:12px; color:var(--dash-text-light);">No enabled capabilities</span>`;

    renderTimeline('tov-recent-activity', t.recentActivity || []);
  }

  async function loadMembers() {
    const q = document.getElementById('td-member-search').value.trim();
    const st = document.getElementById('td-member-status').value;
    state.members = await OrgUI.apiFetch(`/api/teams/${teamId}/members?search=${encodeURIComponent(q)}&status=${encodeURIComponent(st)}`);
    membersCollection.setItems(state.members);
  }

  function applyProjectsFilter() {
    const q = (document.getElementById('td-projects-search')?.value || '').trim().toLowerCase();
    const filtered = (state.projects || []).filter(p => !q
      || (p.name && p.name.toLowerCase().includes(q))
      || (p.projectCode && p.projectCode.toLowerCase().includes(q))
      || (p.ownerName && p.ownerName.toLowerCase().includes(q)));
    projectsCollection.setItems(filtered);
  }

  async function loadProjects() {
    state.projects = await OrgUI.apiFetch(`/api/teams/${teamId}/projects`);
    applyProjectsFilter();
  }

  function applyTasksFilter() {
    const q = (document.getElementById('td-tasks-search')?.value || '').trim().toLowerCase();
    const filtered = (state.tasks || []).filter(t => !q
      || (t.title && t.title.toLowerCase().includes(q))
      || (t.projectName && t.projectName.toLowerCase().includes(q))
      || (t.assigneeName && t.assigneeName.toLowerCase().includes(q)));
    tasksCollection.setItems(filtered);
  }

  async function loadTasks() {
    state.tasks = await OrgUI.apiFetch(`/api/teams/${teamId}/tasks`);
    applyTasksFilter();
  }

  async function loadCalendar() {
    const listEl = document.getElementById('td-calendar-list');
    if (!listEl) return;
    listEl.innerHTML = '<div class="org-state-box">Loading calendar events...</div>';
    try {
      const events = await OrgUI.apiFetch(`/api/teams/${teamId}/calendar`);
      if (!events || !events.length) {
        listEl.innerHTML = '<div class="org-state-box">No scheduled events or meetings found for this team.</div>';
        return;
      }
      listEl.innerHTML = events.map(ev => `
        <div class="org-timeline-item">
          <span class="org-timeline-dot"></span>
          <div style="flex:1;">
            <div style="font-size:13.5px; font-weight:700;">${OrgUI.esc(ev.title)}</div>
            <div style="font-size:12px; color:var(--dash-text-muted); margin-top:3px;">
              ${OrgUI.esc(ev.date || '--')} · ${OrgUI.esc(ev.startTime || '')}–${OrgUI.esc(ev.endTime || '')}
              ${ev.project ? ` · Project: ${OrgUI.esc(ev.project)}` : ''}
              ${ev.location ? ` · ${OrgUI.esc(ev.location)}` : ''}
            </div>
          </div>
        </div>`).join('');
    } catch (err) {
      listEl.innerHTML = `<div class="org-error-banner">${OrgUI.esc(err.message || 'Unable to load calendar events.')}</div>`;
    }
  }

  async function loadReports() {
    const kpisEl = document.getElementById('td-report-kpis');
    const tbodyEl = document.getElementById('td-report-workload-body');
    const deadEl = document.getElementById('td-report-deadlines');
    if (!kpisEl || !tbodyEl || !deadEl) return;
    try {
      const rep = await OrgUI.apiFetch(`/api/teams/${teamId}/reports`);
      kpisEl.innerHTML = `
        <div class="org-kpi-card org-kpi-card--accent">
          <span class="org-kpi-label">Completion Rate</span>
          <span class="org-kpi-val">${rep.completionRatePercent ?? 0}%</span>
          <div class="tm-report-bar"><div class="tm-report-bar-fill" style="width:${Math.min(100, rep.completionRatePercent || 0)}%;"></div></div>
        </div>
        <div class="org-kpi-card">
          <span class="org-kpi-label">Total Team Tasks</span>
          <span class="org-kpi-val">${rep.totalTasks ?? 0}</span>
          <span class="org-kpi-hint">${rep.completedTasks ?? 0} completed</span>
        </div>
        <div class="org-kpi-card">
          <span class="org-kpi-label">In Progress / Review</span>
          <span class="org-kpi-val">${rep.inProgressTasks ?? 0}</span>
          <span class="org-kpi-hint">${rep.blockedTasks ?? 0} blocked</span>
        </div>
        <div class="org-kpi-card">
          <span class="org-kpi-label">Overdue Tasks</span>
          <span class="org-kpi-val">${rep.overdueTasks ?? 0}</span>
          <span class="org-kpi-hint">${rep.activeMembers ?? 0} active members</span>
        </div>`;

      const wl = rep.memberWorkload || [];
      tbodyEl.innerHTML = wl.length
        ? wl.map(w => `
            <tr>
              <td><strong>${OrgUI.esc(w.fullName)}</strong></td>
              <td>${OrgUI.esc(w.memberRole || 'Member')}</td>
              <td>${w.assignedTasks}</td>
              <td>${w.openTasks}</td>
              <td>${w.completedTasks}</td>
              <td>${w.overdueTasks > 0 ? `<span class="org-meta-badge org-meta-badge--danger">${w.overdueTasks}</span>` : '0'}</td>
            </tr>`).join('')
        : '<tr><td colspan="6"><div class="org-state-box">No workload metrics available.</div></td></tr>';

      const dl = rep.upcomingAndOverdueTasks || [];
      deadEl.innerHTML = dl.length
        ? dl.map(d => `
            <div class="org-timeline-item">
              <span class="org-timeline-dot"></span>
              <div style="flex:1;">
                <div style="font-size:13px; font-weight:700;">
                  ${OrgUI.esc(d.taskKey || '')} ${OrgUI.esc(d.title)}
                  ${d.overdue ? '<span class="org-meta-badge org-meta-badge--danger" style="margin-left:6px;">OVERDUE</span>' : ''}
                </div>
                <div style="font-size:11.5px; color:var(--dash-text-muted); margin-top:2px;">
                  ${OrgUI.esc(d.assigneeName || 'Unassigned')} · ${OrgUI.esc(d.projectName || 'General')} · Due ${OrgUI.esc(d.dueDate || 'Unscheduled')}
                </div>
              </div>
            </div>`).join('')
        : '<div class="org-state-box">No open task deadlines.</div>';

      const duMount = document.getElementById('td-report-daily-updates');
      if (duMount) {
        try {
          const duSum = await OrgUI.apiFetch(`/api/teams/${teamId}/daily-updates/summary`);
          const duUpdates = duSum.updates || [];
          const duBlockers = duSum.unresolvedBlockers || [];
          duMount.innerHTML = `
            <div class="org-kpi-grid" style="margin-bottom:0.85rem;">
              <div class="org-kpi-card"><span class="org-kpi-label">Submitted Today</span><span class="org-kpi-val">${duSum.submittedUpdates ?? 0} / ${duSum.expectedUpdates ?? 0}</span></div>
              <div class="org-kpi-card"><span class="org-kpi-label">Awaiting Review</span><span class="org-kpi-val">${duSum.awaitingReviewCount ?? 0}</span></div>
              <div class="org-kpi-card"><span class="org-kpi-label">Pending / Late</span><span class="org-kpi-val">${duSum.pendingUpdates ?? 0} / ${duSum.lateUpdates ?? 0}</span></div>
              <div class="org-kpi-card"><span class="org-kpi-label">Unresolved Blockers</span><span class="org-kpi-val">${duSum.unresolvedBlockersCount ?? 0}</span></div>
            </div>
            ${duUpdates.length ? duUpdates.slice(0, 6).map(u => `
              <div class="org-timeline-item">
                <span class="org-timeline-dot"></span>
                <div style="flex:1;">
                  <div style="font-size:13px; font-weight:700;">${OrgUI.esc(u.authorName)} · ${OrgUI.esc(u.projectName || 'Workspace')} · <span class="org-meta-badge">${OrgUI.esc(u.status)}</span></div>
                  <div style="font-size:12px; color:var(--dash-text-muted); margin-top:2px;">${OrgUI.esc(u.completedSummary || u.workCompleted || 'No completed summary')}</div>
                </div>
              </div>`).join('') : '<div class="org-state-box">No team daily updates recorded for today yet.</div>'}
            ${duBlockers.length ? `<div style="margin-top:0.75rem; font-size:12.5px; font-weight:700; color:#991B1B;">Open Blockers: ${duBlockers.map(b => OrgUI.esc(b.title + ' (' + b.reporterName + ')')).join(' · ')}</div>` : ''}
          `;
        } catch (_) {
          duMount.innerHTML = '<div class="org-state-box">Team daily updates summary unavailable.</div>';
        }
      }
    } catch (err) {
      kpisEl.innerHTML = `<div class="org-error-banner" style="grid-column:1/-1;">${OrgUI.esc(err.message || 'Unable to load reports.')}</div>`;
    }
  }

  async function loadActivityAndLeadHistory() {
    const page = await OrgUI.apiFetch(`/api/teams/${teamId}/activity?page=0&size=40`);
    renderTimeline('td-activity-timeline', (page && page.content) || []);
    const lh = state.team?.leadHistory || [];
    const lhEl = document.getElementById('td-lead-history');
    lhEl.innerHTML = lh.length
      ? lh.map(h => `
          <div class="org-timeline-item">
            <span class="org-timeline-dot"></span>
            <div style="flex:1;">
              <div style="font-size:13px; font-weight:700;">${OrgUI.esc(h.leadName)} · ${OrgUI.esc(h.roleType)} ${h.active ? '<span class="org-badge-auto">ACTIVE</span>' : ''}</div>
              <div style="font-size:11.5px; color:var(--dash-text-muted); margin-top:2px;">
                Assigned by ${OrgUI.esc(h.assignedByName)} on ${OrgUI.formatDateTime(h.assignedAt)}
                ${h.endedAt ? ` · Ended ${OrgUI.formatDateTime(h.endedAt)}` : ''}
                ${h.changeReason ? ` · "${OrgUI.esc(h.changeReason)}"` : ''}
              </div>
            </div>
          </div>`).join('')
      : `<div class="org-state-box">No leadership history recorded yet.</div>`;
  }

  function renderTimeline(containerId, items) {
    const el = document.getElementById(containerId);
    if (!items.length) {
      el.innerHTML = `<div class="org-state-box">No activity recorded yet.</div>`;
      return;
    }
    el.innerHTML = items.map(a => `
      <div class="org-timeline-item">
        <span class="org-timeline-dot"></span>
        <div style="flex:1;">
          <div style="font-size:13px; font-weight:700;">${OrgUI.esc(a.summary)}</div>
          <div style="font-size:11.5px; color:var(--dash-text-muted); margin-top:2px;">
            ${OrgUI.esc(a.actorName)} · ${OrgUI.esc(a.actionType)} · ${OrgUI.formatDateTime(a.createdAt)}
          </div>
        </div>
      </div>`).join('');
  }

  async function hydrateSettingsForm() {
    if (!state.options) state.options = await OrgUI.apiFetch('/api/teams/options');
    const t = state.team;
    const caps = t.capabilities || {};
    const deptSel = document.getElementById('ts-dept');
    const deptOpts = (state.options.departments || []);
    deptSel.innerHTML = deptOpts.map(d =>
      `<option value="${OrgUI.esc(d.id)}">${OrgUI.esc(d.name)}</option>`
    ).join('');
    if (t.departmentId && !deptOpts.some(d => d.id === t.departmentId)) {
      deptSel.insertAdjacentHTML('beforeend', `<option value="${OrgUI.esc(t.departmentId)}">${OrgUI.esc(t.departmentName || 'Department')}</option>`);
    }
    document.getElementById('ts-name').value = t.name || '';
    document.getElementById('ts-desc').value = t.description || '';
    deptSel.value = t.departmentId || '';
    deptSel.disabled = !caps.canTransfer;
    document.getElementById('ts-transfer-preview-panel')?.classList.add('org-hidden');
    state.pendingDeptTransferPreview = null;
    document.getElementById('ts-visibility').value = t.visibility || 'ORGANIZATION_WIDE';
    document.getElementById('ts-category').value = t.category || '';

    const activePerms = new Set(t.permissions || []);
    const permSec = document.getElementById('ts-perm-section');
    if (permSec) permSec.classList.toggle('org-hidden', !caps.canEditPermissions);
    document.querySelectorAll('.ts-perm-chk').forEach(chk => {
      chk.checked = activePerms.has(chk.value);
      chk.disabled = !caps.canEditPermissions;
    });
    document.getElementById('btn-save-team-settings').classList.toggle('org-hidden', !caps.canEditSettings);
  }

  async function openAddMemberModal() {
    document.getElementById('td-add-member-error').classList.add('org-hidden');
    state.options = await OrgUI.apiFetch(`/api/teams/options?departmentId=${state.team.departmentId}`);
    const existingIds = new Set((state.team.members || []).filter(m => m.status === 'ACTIVE').map(m => m.employeeId));
    const deptEmps = Array.isArray(state.options.departmentEmployees)
      ? state.options.departmentEmployees
      : (state.options.employees || []).filter(e => e.departmentId === state.team.departmentId);
    const candidates = deptEmps.filter(e => !existingIds.has(e.id));

    const renderList = (query = '') => {
      const q = query.trim().toLowerCase();
      const filtered = candidates.filter(c =>
        !q || c.name.toLowerCase().includes(q) || (c.jobTitle || '').toLowerCase().includes(q)
        || (c.departmentName || '').toLowerCase().includes(q)
      );
      document.getElementById('td-candidates-list').innerHTML = filtered.length
        ? filtered.map(c => `
            <div class="org-member-option" style="cursor:default;">
              <div class="org-member-option-left">
                <input type="checkbox" class="td-add-chk" value="${OrgUI.esc(c.id)}">
                <span class="org-avatar">${OrgUI.esc(c.initials || 'EM')}</span>
                <div>
                  <div style="font-size:12.5px; font-weight:700;">${OrgUI.esc(c.name)}</div>
                  <div style="font-size:11px; color:var(--dash-text-muted);">${OrgUI.esc(c.jobTitle)} · ${OrgUI.esc(c.departmentName || 'Unassigned')} · ${OrgUI.esc(c.status)}</div>
                </div>
              </div>
              <div style="display:flex; align-items:center; gap:6px;">
                <span class="org-code-chip">${(c.existingTeams && c.existingTeams.length) ? `${c.existingTeams.length} team(s)` : '0 teams'}</span>
                <select class="org-select td-add-role" data-emp-id="${OrgUI.esc(c.id)}" style="height:30px; min-width:120px; font-size:11.5px;">
                  <option value="Member" selected>Member</option>
                  <option value="Core Contributor">Core Contributor</option>
                  <option value="Specialist">Specialist</option>
                  <option value="Reviewer">Reviewer</option>
                </select>
              </div>
            </div>`).join('')
        : `<div class="org-state-box">No eligible employees in ${OrgUI.esc(state.team.departmentName || 'this department')} are available to add. Assign employees to the department first.</div>`;
    };

    renderList();
    document.getElementById('am-search').oninput = (e) => renderList(e.target.value);
    OrgUI.openModal('td-add-member-modal');
  }

  async function openChangeLeadModal() {
    document.getElementById('td-lead-error').classList.add('org-hidden');
    state.options = await OrgUI.apiFetch(`/api/teams/options?departmentId=${state.team.departmentId}`);
    const emps = state.options.employees || [];
    const eligibleLeads = emps.filter(e => !e.departmentId || e.departmentId === state.team.departmentId);

    const leadSel = document.getElementById('cl-new-lead');
    leadSel.innerHTML = eligibleLeads.map(e =>
      `<option value="${OrgUI.esc(e.id)}">${OrgUI.esc(e.name)} · ${OrgUI.esc(e.departmentName || 'Unassigned')}</option>`
    ).join('');
    leadSel.value = state.team.teamLeadId || '';

    const assistSel = document.getElementById('cl-assistant');
    assistSel.innerHTML = '<option value="">None</option>' +
      emps.map(e => `<option value="${OrgUI.esc(e.id)}">${OrgUI.esc(e.name)}</option>`).join('');
    assistSel.value = state.team.assistantTeamLeadId || '';
    document.getElementById('cl-reason').value = '';
    OrgUI.openModal('td-lead-modal');
  }

  // Event Bindings
  document.querySelectorAll('[data-close-modal]').forEach(b => {
    b.addEventListener('click', () => OrgUI.closeModal(b.getAttribute('data-close-modal')));
  });
  document.querySelectorAll('.org-tab-btn').forEach(b => {
    b.addEventListener('click', () => switchTab(b.getAttribute('data-tab')));
  });

  document.getElementById('btn-td-add-members').addEventListener('click', openAddMemberModal);
  document.getElementById('btn-tab-add-member').addEventListener('click', openAddMemberModal);
  document.getElementById('btn-td-change-lead').addEventListener('click', openChangeLeadModal);
  document.getElementById('btn-tab-change-lead').addEventListener('click', openChangeLeadModal);
  document.getElementById('td-member-search').addEventListener('input', loadMembers);
  document.getElementById('td-member-status').addEventListener('change', loadMembers);

  document.getElementById('td-add-member-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    const errEl = document.getElementById('td-add-member-error');
    errEl.classList.add('org-hidden');
    const selected = Array.from(document.querySelectorAll('.td-add-chk:checked')).map(chk => {
      const roleSel = document.querySelector(`.td-add-role[data-emp-id="${chk.value}"]`);
      return { employeeId: chk.value, memberRole: roleSel ? roleSel.value : 'Member' };
    });
    if (!selected.length) {
      errEl.textContent = 'Select at least one employee.';
      errEl.classList.remove('org-hidden');
      return;
    }
    try {
      await OrgUI.apiFetch(`/api/teams/${teamId}/members`, { method: 'POST', body: { members: selected } });
      OrgUI.closeModal('td-add-member-modal');
      OrgUI.showToast('Members added to team');
      await loadTeamDetail();
    } catch (err) {
      errEl.textContent = err.message || 'Failed to add members';
      errEl.classList.remove('org-hidden');
    }
  });

  document.getElementById('td-lead-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    const errEl = document.getElementById('td-lead-error');
    errEl.classList.add('org-hidden');
    const assistVal = document.getElementById('cl-assistant').value || null;
    try {
      await OrgUI.apiFetch(`/api/teams/${teamId}/lead`, {
        method: 'PUT',
        body: {
          newLeadEmployeeId: document.getElementById('cl-new-lead').value,
          assistantTeamLeadId: assistVal,
          clearAssistantTeamLead: !assistVal,
          reason: document.getElementById('cl-reason').value.trim() || null
        }
      });
      OrgUI.closeModal('td-lead-modal');
      OrgUI.showToast('Team Lead reassigned');
      await loadTeamDetail();
    } catch (err) {
      errEl.textContent = err.message || 'Could not change Team Lead';
      errEl.classList.remove('org-hidden');
    }
  });

  document.getElementById('btn-trm-confirm')?.addEventListener('click', async () => {
    if (!state.pendingRemoveMember) return;
    const errEl = document.getElementById('trm-error');
    errEl.classList.add('org-hidden');
    try {
      await OrgUI.apiFetch(`/api/teams/${teamId}/members/${state.pendingRemoveMember.employeeId}`, { method: 'DELETE' });
      OrgUI.closeModal('td-remove-member-modal');
      OrgUI.showToast(`Removed ${state.pendingRemoveMember.fullName} from team`);
      await loadTeamDetail();
    } catch (err) {
      errEl.textContent = err.message || 'Could not remove member';
      errEl.classList.remove('org-hidden');
    }
  });

  document.getElementById('ts-dept')?.addEventListener('change', async (e) => {
    const targetDeptId = e.target.value;
    const panel = document.getElementById('ts-transfer-preview-panel');
    if (!targetDeptId || targetDeptId === state.team?.departmentId) {
      panel?.classList.add('org-hidden');
      state.pendingDeptTransferPreview = null;
      return;
    }
    try {
      const prev = await OrgUI.apiFetch(`/api/teams/${teamId}/department-transfer-preview?targetDepartmentId=${encodeURIComponent(targetDeptId)}`);
      state.pendingDeptTransferPreview = prev;
      const crossCount = (prev.crossDepartmentMembers || []).length;
      document.getElementById('ts-transfer-summary').innerHTML =
        `Moving from <strong>${OrgUI.esc(prev.currentDepartmentName)}</strong> to <strong>${OrgUI.esc(prev.targetDepartmentName)}</strong>.<br/>` +
        `• Members staying as cross-department contributors: <strong>${crossCount}</strong> of ${prev.totalActiveMembers}<br/>` +
        `• Affected projects: ${prev.affectedProjects?.length ? prev.affectedProjects.map(OrgUI.esc).join(', ') : 'None'}<br/>` +
        `• Current Team Lead (${OrgUI.esc(prev.teamLeadName || '--')}): ${prev.leadEligibleInTarget ? 'Eligible in target department' : '<strong>Belongs to a different department — select replacement or approve cross-dept lead below</strong>'}`;

      const leadWrap = document.getElementById('ts-lead-decision-wrap');
      const leadSel = document.getElementById('ts-new-lead');
      const approveChk = document.getElementById('ts-approve-cross-lead');
      if (leadSel) {
        leadSel.innerHTML = '<option value="">Keep current lead (approve cross-department below)</option>' +
          (prev.eligibleTargetLeads || []).map(l => `<option value="${OrgUI.esc(l.employeeId)}">${OrgUI.esc(l.name)} (${OrgUI.esc(l.jobTitle || 'Member')})</option>`).join('');
      }
      if (approveChk) approveChk.checked = false;
      leadWrap?.classList.toggle('org-hidden', Boolean(prev.leadEligibleInTarget));
      panel?.classList.remove('org-hidden');
    } catch (err) {
      OrgUI.showToast(err.message || 'Could not preview team transfer', true);
    }
  });

  document.getElementById('td-settings-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    const errEl = document.getElementById('ts-error');
    errEl.classList.add('org-hidden');
    const caps = state.team?.capabilities || {};
    const permMap = {};
    document.querySelectorAll('.ts-perm-chk').forEach(chk => {
      permMap[chk.value] = chk.checked;
    });
    const selectedDeptId = document.getElementById('ts-dept').value;
    try {
      if (caps.canTransfer && selectedDeptId && state.team && selectedDeptId !== state.team.departmentId) {
        const newLeadEmployeeId = document.getElementById('ts-new-lead')?.value || null;
        const approveCrossDepartmentLead = document.getElementById('ts-approve-cross-lead')?.checked || false;
        await OrgUI.apiFetch(`/api/teams/${teamId}/department-transfers`, {
          method: 'POST',
          body: {
            targetDepartmentId: selectedDeptId,
            newLeadEmployeeId,
            approveCrossDepartmentLead,
            reason: document.getElementById('ts-transfer-reason')?.value.trim() || null
          }
        });
      }
      const updateBody = {
        name: document.getElementById('ts-name').value.trim(),
        description: document.getElementById('ts-desc').value.trim(),
        visibility: document.getElementById('ts-visibility').value,
        category: document.getElementById('ts-category').value.trim()
      };
      if (caps.canTransfer && selectedDeptId) {
        updateBody.departmentId = selectedDeptId;
      }
      await OrgUI.apiFetch(`/api/teams/${teamId}`, {
        method: 'PUT',
        body: updateBody
      });
      if (caps.canEditPermissions) {
        await OrgUI.apiFetch(`/api/teams/${teamId}/permissions`, {
          method: 'PUT',
          body: { permissions: permMap }
        });
      }
      OrgUI.showToast(caps.canEditPermissions ? 'Team settings & permissions saved' : 'Team settings saved');
      await loadTeamDetail();
    } catch (err) {
      errEl.textContent = err.message || 'Failed to save team settings';
      errEl.classList.remove('org-hidden');
    }
  });

  document.getElementById('btn-td-archive').addEventListener('click', () => {
    const isArchived = (state.team.status || '').toUpperCase() === 'ARCHIVED';
    document.getElementById('td-arch-title').textContent = isArchived ? 'Reactivate Team' : 'Archive Team';
    document.getElementById('td-arch-msg').textContent = isArchived
      ? `Reactivate "${state.team.name}"?`
      : `Archive "${state.team.name}"? Teams with active projects cannot be archived.`;
    document.getElementById('td-arch-error').classList.add('org-hidden');
    OrgUI.openModal('td-archive-modal');
  });

  document.getElementById('btn-td-confirm-archive').addEventListener('click', async () => {
    const nextStatus = (state.team.status || '').toUpperCase() === 'ARCHIVED' ? 'ACTIVE' : 'ARCHIVED';
    const errEl = document.getElementById('td-arch-error');
    errEl.classList.add('org-hidden');
    try {
      await OrgUI.apiFetch(`/api/teams/${teamId}/status`, {
        method: 'PATCH',
        body: { status: nextStatus, reason: document.getElementById('td-arch-reason').value.trim() || null }
      });
      OrgUI.closeModal('td-archive-modal');
      OrgUI.showToast('Team status updated');
      await loadTeamDetail();
    } catch (err) {
      errEl.textContent = err.message || 'Failed to update status';
      errEl.classList.remove('org-hidden');
    }
  });

  document.getElementById('td-projects-search')?.addEventListener('input', applyProjectsFilter);
  document.getElementById('td-tasks-search')?.addEventListener('input', applyTasksFilter);

  await loadTeamDetail();
})();
