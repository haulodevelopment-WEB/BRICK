/**
 * BRICK — Department Details Page Controller
 * Path: /pages/workspace/departments/department-details/department-details.js
 */
(async () => {
  const user = await OrgUI.initShell();
  if (!user) return;

  const deptId = OrgUI.resolveIdFromUrl('departments');
  if (!deptId) {
    window.location.href = '/workspace/departments';
    return;
  }

  const state = {
    detail: null,
    teams: [],
    members: [],
    projects: [],
    activity: [],
    deptOptions: null,
    teamOptions: null,
    transferEmployeeId: null,
    activeTab: new URLSearchParams(window.location.search).get('tab') || 'overview'
  };

  function bindModalCloseHandlers() {
    document.querySelectorAll('[data-close-modal]').forEach(btn => {
      btn.addEventListener('click', () => OrgUI.closeModal(btn.getAttribute('data-close-modal')));
    });
  }

  function switchTab(tabName) {
    state.activeTab = tabName;
    document.querySelectorAll('.org-tab-btn').forEach(btn => {
      btn.classList.toggle('active', btn.getAttribute('data-tab') === tabName);
    });
    document.querySelectorAll('.org-tab-pane').forEach(pane => {
      pane.classList.toggle('active', pane.id === `pane-${tabName}`);
    });
    const url = new URL(window.location.href);
    url.searchParams.set('tab', tabName);
    window.history.replaceState({}, '', url.toString());

    if (tabName === 'teams') loadTeams();
    if (tabName === 'people') loadMembers();
    if (tabName === 'projects') loadProjects();
    if (tabName === 'activity') loadActivity();
  }

  async function loadDetail() {
    const errEl = document.getElementById('dd-error-banner');
    errEl.classList.add('org-hidden');
    try {
      state.detail = await OrgUI.apiFetch(`/api/departments/${deptId}`);
      renderOverview();
      switchTab(state.activeTab);
    } catch (err) {
      errEl.textContent = err.message || 'Unable to load department details.';
      errEl.classList.remove('org-hidden');
    }
  }

  function renderOverview() {
    const d = state.detail.department;
    const caps = state.detail.capabilities || {};

    document.title = `brick — ${d.name}.`;
    document.getElementById('dd-breadcrumb-code').textContent = d.code || d.name;
    document.getElementById('dd-title').textContent = d.name;
    document.getElementById('dd-code').textContent = d.code || '--';
    document.getElementById('dd-status-badge').innerHTML = OrgUI.formatStatusBadge(d.status);
    document.getElementById('dd-vis-badge').innerHTML = OrgUI.formatVisibilityBadge(d.visibility);
    document.getElementById('dd-description').textContent = d.description || '';
    document.getElementById('dd-hero-icon').innerHTML = OrgUI.renderIconSvg(d.icon, null);

    const coverEl = document.getElementById('dd-cover-banner');
    coverEl.innerHTML = d.coverImageUrl
      ? `<img src="${OrgUI.esc(d.coverImageUrl)}" alt="${OrgUI.esc(d.name)} cover">`
      : '';

    const parentMeta = document.getElementById('dd-parent-meta');
    const parts = [];
    if (d.parentDepartmentId) {
      parts.push(`Reports to <a href="/workspace/departments/${OrgUI.esc(d.parentDepartmentId)}">${OrgUI.esc(d.parentDepartmentName)}</a>`);
    }
    if (d.createdByName) {
      parts.push(`Created by <strong>${OrgUI.esc(d.createdByName)}</strong> on ${OrgUI.formatDate(d.createdAt)}`);
    }
    parentMeta.innerHTML = parts.join(' · ');

    document.getElementById('btn-dd-edit').classList.toggle('org-hidden', !caps.canEdit);
    document.getElementById('btn-dd-head').classList.toggle('org-hidden', !caps.canChangeHead);
    document.getElementById('btn-dd-create-team').classList.toggle('org-hidden', !caps.canCreateTeam);
    document.getElementById('btn-tab-create-team').classList.toggle('org-hidden', !caps.canCreateTeam);
    document.getElementById('btn-dd-add-members').classList.toggle('org-hidden', !caps.canManageMembers);
    const archBtn = document.getElementById('btn-dd-archive');
    archBtn.classList.toggle('org-hidden', !caps.canArchive);
    archBtn.textContent = (d.status || '').toUpperCase() === 'ARCHIVED' ? 'Reactivate' : 'Archive';

    document.getElementById('ov-team-count').textContent = d.teamCount ?? 0;
    document.getElementById('ov-member-count').textContent = d.memberCount ?? 0;
    document.getElementById('ov-project-count').textContent = d.projectCount ?? 0;
    document.getElementById('ov-created-date').textContent = OrgUI.formatDate(d.createdAt);

    document.getElementById('ov-full-desc').textContent = d.description || 'No department description recorded.';
    document.getElementById('ov-head-name').textContent = d.headName || 'Unassigned';
    document.getElementById('ov-assistant-name').textContent = d.assistantHeadName || 'None';
    document.getElementById('ov-manager-name').textContent = d.reportingManagerName || 'None';
    document.getElementById('ov-category').textContent = d.category || 'Uncategorized';

    const subWrap = document.getElementById('ov-subdepts-wrap');
    const subs = state.detail.subDepartments || [];
    subWrap.classList.toggle('org-hidden', subs.length === 0);
    document.getElementById('ov-subdepts-list').innerHTML = subs.map(s =>
      `<a href="/workspace/departments/${OrgUI.esc(s.id)}" class="org-btn-secondary org-btn-sm">${OrgUI.esc(s.name)} (${OrgUI.esc(s.code)})</a>`
    ).join('');

    renderTimeline('ov-recent-activity', state.detail.recentActivity || []);
  }

  const THEMES = OrgUI.CARD_THEMES || ['lavender', 'peach', 'blue', 'green'];

  const teamsCollection = OrgUI.createCollectionController({
    storageKey: 'brick-dd-teams-view',
    btnCards: document.getElementById('dd-teams-btn-cards'),
    btnTable: document.getElementById('dd-teams-btn-table'),
    cardsEl: document.getElementById('dd-teams-grid'),
    tableEl: document.getElementById('dd-teams-table-wrap'),
    paginationBar: document.getElementById('dd-teams-pagination-bar'),
    paginationInfo: document.getElementById('dd-teams-pagination-info'),
    paginationControls: document.getElementById('dd-teams-pagination-controls'),
    scrollTarget: document.getElementById('pane-teams'),
    renderCards: (paged) => {
      const grid = document.getElementById('dd-teams-grid');
      if (!paged.length) {
        grid.innerHTML = `<div class="org-state-box" style="grid-column:1/-1;"><div class="org-state-title">No teams in this department yet</div><div>Create a team to organize members and assign projects.</div></div>`;
        return;
      }
      grid.innerHTML = paged.map((t, idx) => {
        const theme = THEMES[idx % THEMES.length];
        const status = (t.status || 'ACTIVE').toUpperCase();
        return `
          <article class="org-dir-card org-dir-card--${theme}" data-url="/workspace/teams/${OrgUI.esc(t.id)}">
            <div>
              <div class="org-dir-card-top">
                <div class="org-dir-card-icon">${OrgUI.renderIconSvg(t.icon || 'users', t.logoUrl)}</div>
                <div class="org-dir-card-header-info">
                  <h3 class="org-dir-card-title">${OrgUI.esc(t.name)}</h3>
                  <p class="org-dir-card-sub">Lead: ${OrgUI.esc(t.teamLeadName || 'Unassigned')}</p>
                </div>
              </div>
              <p class="org-dir-card-desc">${OrgUI.esc(t.description || 'Department team')}</p>
              <div class="org-dir-card-badges">
                <span class="org-meta-badge ${OrgUI.statusBadgeClass(status)}">${OrgUI.esc(status)}</span>
                <span class="org-meta-badge">${OrgUI.esc(t.code)}</span>
                <span class="org-meta-badge">${t.memberCount} members · ${t.projectCount} projects</span>
              </div>
            </div>
            <div class="org-dir-card-bottom">
              <div class="org-dir-card-stats">${OrgUI.esc(t.category || 'General')}</div>
              <a href="/workspace/teams/${OrgUI.esc(t.id)}" class="org-dir-card-arrow" data-stop-row>&rarr;</a>
            </div>
          </article>`;
      }).join('');
      grid.querySelectorAll('.org-dir-card').forEach(c => {
        c.addEventListener('click', (e) => {
          if (!e.target.closest('[data-stop-row]')) window.location.href = c.getAttribute('data-url');
        });
      });
    },
    renderTable: (paged) => {
      const tbody = document.getElementById('dd-teams-tbody');
      if (!paged.length) {
        tbody.innerHTML = `<tr><td colspan="6"><div class="org-state-box"><div class="org-state-title">No teams in this department yet</div></div></td></tr>`;
        return;
      }
      tbody.innerHTML = paged.map(t => {
        const status = (t.status || 'ACTIVE').toUpperCase();
        return `
          <tr class="org-row-clickable" data-url="/workspace/teams/${OrgUI.esc(t.id)}">
            <td>
              <div class="org-dir-table-entity">
                <div class="org-dir-table-icon">${OrgUI.renderIconSvg(t.icon || 'users', t.logoUrl)}</div>
                <div>
                  <div class="org-dir-table-name"><span>${OrgUI.esc(t.name)}</span><span class="org-meta-badge">${OrgUI.esc(t.code)}</span></div>
                  <div class="org-dir-table-meta">${OrgUI.esc(t.category || 'General')}</div>
                </div>
              </div>
            </td>
            <td>${OrgUI.esc(t.teamLeadName || 'Unassigned')}</td>
            <td><strong>${t.memberCount ?? 0}</strong></td>
            <td><strong>${t.projectCount ?? 0}</strong></td>
            <td><span class="org-meta-badge ${OrgUI.statusBadgeClass(status)}">${OrgUI.esc(status)}</span></td>
            <td><a href="/workspace/teams/${OrgUI.esc(t.id)}" class="org-btn-secondary org-btn-sm" data-stop-row>View</a></td>
          </tr>`;
      }).join('');
      tbody.querySelectorAll('tr.org-row-clickable').forEach(r => {
        r.addEventListener('click', (e) => {
          if (!e.target.closest('[data-stop-row]')) window.location.href = r.getAttribute('data-url');
        });
      });
    }
  });

  const peopleCollection = OrgUI.createCollectionController({
    storageKey: 'brick-dd-people-view',
    btnCards: document.getElementById('dd-people-btn-cards'),
    btnTable: document.getElementById('dd-people-btn-table'),
    cardsEl: document.getElementById('dd-people-cards'),
    tableEl: document.getElementById('dd-people-table-wrap'),
    paginationBar: document.getElementById('dd-people-pagination-bar'),
    paginationInfo: document.getElementById('dd-people-pagination-info'),
    paginationControls: document.getElementById('dd-people-pagination-controls'),
    scrollTarget: document.getElementById('pane-people'),
    renderCards: (paged) => {
      const container = document.getElementById('dd-people-cards');
      const caps = state.detail?.capabilities || {};
      if (!paged.length) {
        container.innerHTML = `<div class="org-state-box" style="grid-column:1/-1;"><div class="org-state-title">No employees match your filter</div><div>Assign active employees to start building department teams.</div></div>`;
        return;
      }
      container.innerHTML = paged.map((m, idx) => {
        const theme = THEMES[idx % THEMES.length];
        const status = (m.membershipStatus || 'ACTIVE').toUpperCase();
        const roleText = m.responsibility ? `${m.departmentRole} · ${m.responsibility}` : (m.departmentRole || 'Member');
        const teamsSummary = (m.teams && m.teams.length)
          ? m.teams.map(t => t.name).join(', ')
          : 'No team yet';

        return `
          <article class="org-dir-card org-dir-card--${theme}" data-url="/workspace/employees/${OrgUI.esc(m.employeeId)}">
            <div>
              <div class="org-dir-card-top">
                <div class="org-dir-card-icon"><span style="font-weight:800;font-size:0.875rem;">${OrgUI.esc(m.initials || 'EM')}</span></div>
                <div class="org-dir-card-header-info">
                  <h3 class="org-dir-card-title">${OrgUI.esc(m.fullName)}</h3>
                  <p class="org-dir-card-sub">${OrgUI.esc(m.jobTitle || 'Member')}</p>
                </div>
              </div>
              <p class="org-dir-card-desc">${OrgUI.esc(m.email)}</p>
              <div class="org-dir-card-badges">
                <span class="org-meta-badge ${OrgUI.statusBadgeClass(status)}">${OrgUI.esc(status)}</span>
                <span class="org-meta-badge">${OrgUI.esc(roleText)}</span>
                <span class="org-meta-badge">${OrgUI.esc(teamsSummary)}</span>
              </div>
            </div>
            <div class="org-dir-card-bottom">
              <div class="org-dir-card-stats">Joined ${OrgUI.esc(OrgUI.formatDate(m.joinedAt))}</div>
              <div class="org-dir-card-actions">
                ${caps.canManageMembers && status === 'ACTIVE' ? `
                  <button type="button" class="org-btn-secondary org-btn-sm btn-transfer-emp" data-emp-id="${OrgUI.esc(m.employeeId)}" data-emp-name="${OrgUI.esc(m.fullName)}" data-stop-row>Change Dept</button>
                  <button type="button" class="org-btn-danger org-btn-sm btn-remove-dept-emp" data-emp-id="${OrgUI.esc(m.employeeId)}" data-emp-name="${OrgUI.esc(m.fullName)}" data-stop-row>Remove</button>
                ` : ''}
                <a href="/workspace/employees/${OrgUI.esc(m.employeeId)}" class="org-dir-card-arrow" data-stop-row>&rarr;</a>
              </div>
            </div>
          </article>`;
      }).join('');
      container.querySelectorAll('.org-dir-card').forEach(c => {
        c.addEventListener('click', (e) => {
          if (!e.target.closest('[data-stop-row]')) window.location.href = c.getAttribute('data-url');
        });
      });
      bindPeopleActionButtons(container);
    },
    renderTable: (paged) => {
      const caps = state.detail?.capabilities || {};
      const tbody = document.getElementById('dd-people-tbody');
      if (!paged.length) {
        tbody.innerHTML = `<tr><td colspan="7"><div class="org-state-box"><div class="org-state-title">No employees match your filter</div><div>Assign active employees to start building department teams.</div></div></td></tr>`;
        return;
      }
      tbody.innerHTML = paged.map(m => {
        const teamPills = (m.teams && m.teams.length)
          ? m.teams.map(t => `<a href="/workspace/teams/${OrgUI.esc(t.id)}" class="org-meta-badge" style="margin-right:4px;" data-stop-row>${OrgUI.esc(t.name)}</a>`).join('')
          : `<span style="color:var(--dash-text-light); font-size:12px;">No team yet</span>`;
        const roleText = m.responsibility ? `${m.departmentRole} · ${m.responsibility}` : (m.departmentRole || 'Member');
        const status = (m.membershipStatus || 'ACTIVE').toUpperCase();

        return `
          <tr class="org-row-clickable" data-url="/workspace/employees/${OrgUI.esc(m.employeeId)}">
            <td>
              <div class="org-dir-table-person">
                <span class="org-dir-table-avatar">${OrgUI.esc(m.initials || 'EM')}</span>
                <div>
                  <a href="/workspace/employees/${OrgUI.esc(m.employeeId)}" style="font-weight:700; color:inherit; text-decoration:none;" data-stop-row>${OrgUI.esc(m.fullName)}</a>
                  <div class="org-dir-table-meta">${OrgUI.esc(m.email)}</div>
                </div>
              </div>
            </td>
            <td>${OrgUI.esc(m.jobTitle || '--')}</td>
            <td>${teamPills}</td>
            <td>${OrgUI.esc(roleText)}</td>
            <td><span class="org-meta-badge ${OrgUI.statusBadgeClass(status)}">${OrgUI.esc(status)}</span></td>
            <td style="white-space:nowrap;">${OrgUI.formatDate(m.joinedAt)}</td>
            <td>
              ${caps.canManageMembers && status === 'ACTIVE' ? `
                <div class="org-row-actions">
                  <button type="button" class="org-btn-secondary org-btn-sm btn-transfer-emp" data-emp-id="${OrgUI.esc(m.employeeId)}" data-emp-name="${OrgUI.esc(m.fullName)}" data-stop-row>Change Dept</button>
                  <button type="button" class="org-btn-danger org-btn-sm btn-remove-dept-emp" data-emp-id="${OrgUI.esc(m.employeeId)}" data-emp-name="${OrgUI.esc(m.fullName)}" data-stop-row>Remove</button>
                </div>` : '--'}
            </td>
          </tr>`;
      }).join('');
      tbody.querySelectorAll('tr.org-row-clickable').forEach(r => {
        r.addEventListener('click', (e) => {
          if (!e.target.closest('[data-stop-row]')) window.location.href = r.getAttribute('data-url');
        });
      });
      bindPeopleActionButtons(tbody);
    }
  });

  const projectsCollection = OrgUI.createCollectionController({
    storageKey: 'brick-dd-projects-view',
    btnCards: document.getElementById('dd-projects-btn-cards'),
    btnTable: document.getElementById('dd-projects-btn-table'),
    cardsEl: document.getElementById('dd-projects-cards'),
    tableEl: document.getElementById('dd-projects-table-wrap'),
    paginationBar: document.getElementById('dd-projects-pagination-bar'),
    paginationInfo: document.getElementById('dd-projects-pagination-info'),
    paginationControls: document.getElementById('dd-projects-pagination-controls'),
    scrollTarget: document.getElementById('pane-projects'),
    renderCards: (paged) => {
      const container = document.getElementById('dd-projects-cards');
      if (!paged.length) {
        container.innerHTML = `<div class="org-state-box" style="grid-column:1/-1;"><div class="org-state-title">No authorized projects for this department</div><div>Assign a team in this department to a project to track progress here.</div></div>`;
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
                <span class="org-meta-badge">${OrgUI.esc(p.teamName || 'Department')}</span>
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
      const tbody = document.getElementById('dd-projects-tbody');
      if (!paged.length) {
        tbody.innerHTML = `<tr><td colspan="7"><div class="org-state-box"><div class="org-state-title">No authorized projects for this department</div></div></td></tr>`;
        return;
      }
      tbody.innerHTML = paged.map(p => {
        const status = (p.status || 'ACTIVE').toUpperCase();
        const url = `/pages/projects/project-tabs/project-detail/project-detail.html?id=${OrgUI.esc(p.id)}`;
        return `
          <tr class="org-row-clickable" data-url="${url}">
            <td><div class="org-dir-table-name"><span>${OrgUI.esc(p.name)}</span><span class="org-meta-badge">${OrgUI.esc(p.projectCode || '--')}</span></div></td>
            <td>${OrgUI.esc(p.ownerName || 'Unassigned')}</td>
            <td>${OrgUI.esc(p.teamName || '--')}</td>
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

  function bindPeopleActionButtons(rootEl) {
    rootEl.querySelectorAll('.btn-transfer-emp').forEach(btn => {
      btn.addEventListener('click', () => openTransferModal(btn.getAttribute('data-emp-id'), btn.getAttribute('data-emp-name')));
    });
    rootEl.querySelectorAll('.btn-remove-dept-emp').forEach(btn => {
      btn.addEventListener('click', () => openRemoveDeptMemberModal(
        btn.getAttribute('data-emp-id'),
        btn.getAttribute('data-emp-name')
      ));
    });
  }

  async function loadTeams() {
    const q = document.getElementById('dd-team-search').value.trim();
    const st = document.getElementById('dd-team-status').value;
    const params = new URLSearchParams({ search: q, status: st });
    state.teams = await OrgUI.apiFetch(`/api/departments/${deptId}/teams?` + params.toString());
    teamsCollection.setItems(state.teams);
  }

  async function loadMembers() {
    const teamFilterEl = document.getElementById('dd-people-team-filter');
    if (teamFilterEl) {
      const prevTeam = teamFilterEl.value;
      teamFilterEl.innerHTML = '<option value="">All Teams</option>'
        + (state.teams || []).map(t => `<option value="${OrgUI.esc(t.name)}">${OrgUI.esc(t.name)}</option>`).join('');
      if (prevTeam) teamFilterEl.value = prevTeam;
    }

    const q = document.getElementById('dd-people-search').value.trim();
    const teamFilter = teamFilterEl ? teamFilterEl.value : '';
    const statusFilter = document.getElementById('dd-people-status-filter')?.value || 'ALL';
    state.members = await OrgUI.apiFetch(`/api/departments/${deptId}/members?search=${encodeURIComponent(q)}&status=${encodeURIComponent(statusFilter)}`);
    const filteredMembers = teamFilter
      ? state.members.filter(m => Array.isArray(m.teams) && m.teams.some(t => t.name === teamFilter))
      : state.members;
    peopleCollection.setItems(filteredMembers);
  }

  async function openRemoveDeptMemberModal(empId, empName) {
    state.pendingRemoveEmpId = empId;
    document.getElementById('drm-error').classList.add('org-hidden');
    document.getElementById('drm-blocking').classList.add('org-hidden');
    const confirmBtn = document.getElementById('btn-drm-confirm');
    confirmBtn.disabled = false;

    try {
      const prev = await OrgUI.apiFetch(`/api/departments/${deptId}/members/${empId}/removal-preview`);
      document.getElementById('drm-intro').textContent =
        `Remove ${prev.employeeName || empName} from ${prev.departmentName || 'this department'}? Their BRICK account will remain ACTIVE (shown as Unassigned).`;

      if (!prev.canRemoveDirectly && prev.blockingReason) {
        const blk = document.getElementById('drm-blocking');
        blk.textContent = prev.blockingReason;
        blk.classList.remove('org-hidden');
        confirmBtn.disabled = true;
      }

      const teamNames = (prev.departmentTeams || []).map(t => t.name).join(', ') || 'None';
      document.getElementById('drm-impact-box').innerHTML =
        `<strong>Impact Summary:</strong><br/>• Department teams: ${OrgUI.esc(teamNames)}<br/>• Active team projects: ${prev.activeProjectCount ?? 0}<br/>• Open tasks: ${prev.activeTaskCount ?? 0}<br/>• Historical activity &amp; project records remain intact.`;
      document.getElementById('drm-teams-opt').style.display =
        (prev.departmentTeams && prev.departmentTeams.length) ? 'flex' : 'none';
      OrgUI.openModal('dd-remove-emp-modal');
    } catch (err) {
      OrgUI.showToast(err.message || 'Could not preview removal', true);
    }
  }

  function applyProjectsFilter() {
    const q = (document.getElementById('dd-projects-search')?.value || '').trim().toLowerCase();
    const st = (document.getElementById('dd-projects-status-filter')?.value || 'ALL').toUpperCase();
    const filtered = (state.projects || []).filter(p => {
      if (st !== 'ALL' && (p.status || 'ACTIVE').toUpperCase() !== st) return false;
      if (!q) return true;
      return (p.name && p.name.toLowerCase().includes(q))
        || (p.projectCode && p.projectCode.toLowerCase().includes(q))
        || (p.ownerName && p.ownerName.toLowerCase().includes(q))
        || (p.teamName && p.teamName.toLowerCase().includes(q));
    });
    projectsCollection.setItems(filtered);
  }

  async function loadProjects() {
    state.projects = await OrgUI.apiFetch(`/api/departments/${deptId}/projects`);
    applyProjectsFilter();
  }

  async function loadActivity() {
    const page = await OrgUI.apiFetch(`/api/departments/${deptId}/activity?page=0&size=40`);
    state.activity = (page && page.content) || [];
    renderTimeline('dd-activity-timeline', state.activity);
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

  async function openEditModal(focusHead = false) {
    document.getElementById('dd-edit-error').classList.add('org-hidden');
    state.deptOptions = await OrgUI.apiFetch(`/api/departments/options?excludeDepartmentId=${deptId}`);
    const d = state.detail.department;
    const empOpts = (state.deptOptions.employees || []).map(e =>
      `<option value="${OrgUI.esc(e.id)}">${OrgUI.esc(e.name)} · ${OrgUI.esc(e.jobTitle || 'Member')}</option>`
    ).join('');

    document.getElementById('dd-edit-modal-title').textContent = focusHead ? 'Change Department Head' : 'Edit Department';
    document.getElementById('ed-name').value = d.name || '';
    document.getElementById('ed-desc').value = d.description || '';
    document.getElementById('ed-visibility').value = d.visibility || 'ORGANIZATION_WIDE';
    document.getElementById('ed-head').innerHTML = '<option value="">Unassigned</option>' + empOpts;
    document.getElementById('ed-assistant').innerHTML = '<option value="">None</option>' + empOpts;
    document.getElementById('ed-manager').innerHTML = '<option value="">None</option>' + empOpts;
    document.getElementById('ed-head').value = d.headEmployeeId || d.headUserId || '';
    document.getElementById('ed-assistant').value = d.assistantHeadId || '';
    document.getElementById('ed-manager').value = d.reportingManagerId || '';
    document.getElementById('ed-reason').value = '';
    OrgUI.openModal('dd-edit-modal');
    renderEditModalTeamsAndMembers();
    if (focusHead) document.getElementById('ed-head').focus();
  }

  async function renderEditModalTeamsAndMembers() {
    const container = document.getElementById('ed-teams-members-list');
    if (!container) return;
    container.innerHTML = '<div class="dept-empty-note">Loading teams and team members...</div>';
    try {
      const [teams, members] = await Promise.all([
        OrgUI.apiFetch(`/api/departments/${deptId}/teams`),
        OrgUI.apiFetch(`/api/departments/${deptId}/members?status=ALL`)
      ]);
      OrgUI.renderDepartmentTeamsAndMembers(container, { teams: teams || [], members: members || [] });
    } catch (err) {
      container.innerHTML = `<div class="dept-empty-note">${OrgUI.esc(err.message || 'Could not load team members.')}</div>`;
    }
  }

  async function openCreateTeamModal() {
    document.getElementById('dd-create-team-error').classList.add('org-hidden');
    document.getElementById('dd-create-team-form').reset();
    state.teamOptions = await OrgUI.apiFetch(`/api/teams/options?departmentId=${deptId}`);

    document.getElementById('ct-code').value = 'TEAM-NEW-01';
    document.getElementById('ct-category').innerHTML = (state.teamOptions.categories || []).map(c =>
      `<option value="${OrgUI.esc(c)}">${OrgUI.esc(c)}</option>`
    ).join('');

    const allEmps = state.teamOptions.employees || [];
    const eligibleLeads = allEmps.filter(e => !e.departmentId || e.departmentId === deptId);
    const leadSel = document.getElementById('ct-lead');
    leadSel.innerHTML = '<option value="">Unassigned (assign later)</option>' +
      eligibleLeads.map(e => `<option value="${OrgUI.esc(e.id)}">${OrgUI.esc(e.name)} · ${OrgUI.esc(e.departmentName || 'Unassigned')}</option>`).join('');

    document.getElementById('ct-assistant').innerHTML = '<option value="">None (optional)</option>' +
      allEmps.map(e => `<option value="${OrgUI.esc(e.id)}">${OrgUI.esc(e.name)}</option>`).join('');

    document.getElementById('ct-members-picker').innerHTML = allEmps.map(e => `
      <label class="org-member-option">
        <div class="org-member-option-left">
          <input type="checkbox" class="ct-member-chk" value="${OrgUI.esc(e.id)}">
          <span class="org-avatar">${OrgUI.esc(e.initials || 'EM')}</span>
          <div>
            <div style="font-size:12.5px; font-weight:700;">${OrgUI.esc(e.name)}</div>
            <div style="font-size:11px; color:var(--dash-text-muted);">${OrgUI.esc(e.jobTitle)} · ${OrgUI.esc(e.departmentName || 'Unassigned')}</div>
          </div>
        </div>
        <span class="org-code-chip">${(e.existingTeams && e.existingTeams.length) ? `${e.existingTeams.length} team(s)` : 'Available'}</span>
      </label>`).join('');

    OrgUI.openModal('dd-create-team-modal');
  }

  async function openAssignMembersModal() {
    document.getElementById('dd-assign-error').classList.add('org-hidden');
    state.deptOptions = await OrgUI.apiFetch('/api/departments/options');
    const existingIds = new Set(state.members.map(m => m.employeeId));
    const candidates = (state.deptOptions.employees || []).filter(e =>
      !existingIds.has(e.id) && String(e.status || 'ACTIVE').toUpperCase() === 'ACTIVE'
    );

    document.getElementById('am-picker-list').innerHTML = candidates.length
      ? candidates.map(e => {
          const teamsStr = Array.isArray(e.existingTeams) && e.existingTeams.length ? e.existingTeams.join(', ') : 'No teams';
          return `
          <label class="org-member-option">
            <div class="org-member-option-left">
              <input type="checkbox" class="am-member-chk" value="${OrgUI.esc(e.id)}">
              <span class="org-avatar">${OrgUI.esc(e.initials || 'EM')}</span>
              <div>
                <div style="font-size:12.5px; font-weight:700;">${OrgUI.esc(e.name)} <span style="font-size:11px; font-weight:500; color:var(--dash-text-muted);">(${OrgUI.esc(e.status || 'ACTIVE')})</span></div>
                <div style="font-size:11px; color:var(--dash-text-muted);">${OrgUI.esc(e.jobTitle || 'Member')} · Dept: ${OrgUI.esc(e.departmentName || 'Unassigned')} · Teams: ${OrgUI.esc(teamsStr)}</div>
              </div>
            </div>
          </label>`;
        }).join('')
      : `<div class="org-state-box">No eligible active employees available to add to this department.</div>`;

    OrgUI.openModal('dd-assign-modal');
  }

  async function openTransferModal(employeeId, employeeName) {
    state.transferEmployeeId = employeeId;
    document.getElementById('dd-transfer-error').classList.add('org-hidden');
    document.getElementById('tr-preview-box').classList.add('org-hidden');
    document.getElementById('tr-teams-box').classList.add('org-hidden');
    document.getElementById('tr-emp-label').textContent = `Employee: ${employeeName}`;

    const depts = await OrgUI.apiFetch('/api/departments');
    const otherDepts = (depts || []).filter(d => d.id !== deptId && (d.status || 'ACTIVE') === 'ACTIVE');
    const targetSel = document.getElementById('tr-target-dept');
    targetSel.innerHTML = otherDepts.length
      ? otherDepts.map(d => `<option value="${OrgUI.esc(d.id)}">${OrgUI.esc(d.name)} (${OrgUI.esc(d.code)})</option>`).join('')
      : `<option value="">No other active departments available</option>`;

    if (otherDepts.length) {
      await loadTransferPreview(employeeId, otherDepts[0].id);
    }
    OrgUI.openModal('dd-transfer-modal');
  }

  async function loadTransferPreview(employeeId, targetDeptId) {
    if (!targetDeptId) return;
    const preview = await OrgUI.apiFetch(
      `/api/employees/${employeeId}/department-transfer-preview?targetDepartmentId=${encodeURIComponent(targetDeptId)}`
    );
    const previewBox = document.getElementById('tr-preview-box');
    const teamsBox = document.getElementById('tr-teams-box');
    const confirmBtn = document.getElementById('btn-confirm-transfer');

    if (!preview.canTransfer) {
      previewBox.textContent = preview.blockingReason || 'Transfer blocked due to active leadership role.';
      previewBox.classList.remove('org-hidden');
      confirmBtn.disabled = true;
    } else {
      previewBox.textContent = `Moving from ${preview.currentDepartmentName} to ${preview.targetDepartmentName}. Active projects (${(preview.activeProjects || []).length}) will be reviewed.`;
      previewBox.classList.remove('org-hidden');
      confirmBtn.disabled = false;
    }

    const activeTeams = preview.activeTeamMemberships || [];
    teamsBox.classList.toggle('org-hidden', activeTeams.length === 0);
    document.getElementById('tr-teams-list').innerHTML = activeTeams.map(t => `
      <label class="org-member-option">
        <div class="org-member-option-left">
          <input type="checkbox" class="tr-remove-team-chk" value="${OrgUI.esc(t.id)}">
          <div>
            <div style="font-size:12.5px; font-weight:700;">${OrgUI.esc(t.name)}</div>
            <div style="font-size:11px; color:var(--dash-text-muted);">Role: ${OrgUI.esc(t.memberRole)}</div>
          </div>
        </div>
      </label>`).join('');
  }

  // Event Bindings
  bindModalCloseHandlers();
  document.querySelectorAll('.org-tab-btn').forEach(btn => {
    btn.addEventListener('click', () => {
      const tab = btn.getAttribute('data-tab');
      switchTab(tab);
      if (tab === 'settings') populateSettingsTab();
    });
  });

  document.getElementById('btn-dd-edit').addEventListener('click', () => openEditModal(false));
  document.getElementById('btn-dd-head').addEventListener('click', () => openEditModal(true));
  document.getElementById('btn-dd-create-team').addEventListener('click', openCreateTeamModal);
  document.getElementById('btn-tab-create-team').addEventListener('click', openCreateTeamModal);
  document.getElementById('btn-dd-add-members').addEventListener('click', openAssignMembersModal);

  document.getElementById('ct-name').addEventListener('input', (e) => {
    document.getElementById('ct-code').value = OrgUI.generateCodePreview(e.target.value, 'TEAM');
  });

  document.getElementById('dd-team-search').addEventListener('input', loadTeams);
  document.getElementById('dd-team-status').addEventListener('change', loadTeams);
  document.getElementById('dd-people-search').addEventListener('input', loadMembers);
  document.getElementById('dd-people-team-filter')?.addEventListener('change', loadMembers);
  document.getElementById('dd-people-status-filter')?.addEventListener('change', loadMembers);

  document.getElementById('btn-drm-confirm')?.addEventListener('click', async () => {
    if (!state.pendingRemoveEmpId) return;
    const removeTeams = document.getElementById('drm-remove-teams')?.checked ?? true;
    const errEl = document.getElementById('drm-error');
    errEl.classList.add('org-hidden');
    try {
      await OrgUI.apiFetch(`/api/departments/${deptId}/members/${state.pendingRemoveEmpId}?removeTeams=${removeTeams}`, { method: 'DELETE' });
      OrgUI.closeModal('dd-remove-emp-modal');
      OrgUI.showToast('Employee removed from department (BRICK account remains active)');
      await loadDetail();
    } catch (err) {
      errEl.textContent = err.message || 'Could not remove employee';
      errEl.classList.remove('org-hidden');
    }
  });

  async function populateSettingsTab() {
    if (!state.detail?.department) return;
    const d = state.detail.department;
    const caps = state.detail.capabilities || {};
    state.deptOptions = await OrgUI.apiFetch(`/api/departments/options?excludeDepartmentId=${deptId}`);
    const emps = state.deptOptions.employees || [];
    const empOpts = emps.map(e => `<option value="${OrgUI.esc(e.id)}">${OrgUI.esc(e.name)} (${OrgUI.esc(e.jobTitle || 'Member')})</option>`).join('');

    document.getElementById('ds-head').innerHTML = '<option value="">Unassigned</option>' + empOpts;
    document.getElementById('ds-assistant').innerHTML = '<option value="">None</option>' + empOpts;

    document.getElementById('ds-name').value = d.name || '';
    document.getElementById('ds-category').value = d.category || '';
    document.getElementById('ds-desc').value = d.description || '';
    document.getElementById('ds-head').value = d.headEmployeeId || '';
    document.getElementById('ds-assistant').value = d.assistantHeadEmployeeId || '';
    document.getElementById('ds-visibility').value = d.visibility || 'ORGANIZATION_WIDE';
    document.getElementById('ds-allow-teams').checked = d.allowTeamCreation !== false;

    const archBtn = document.getElementById('btn-settings-archive-dept');
    if (archBtn) {
      archBtn.classList.toggle('org-hidden', !caps.canArchive);
      archBtn.textContent = String(d.status || '').toUpperCase() === 'ARCHIVED' ? 'Reactivate Department' : 'Archive Department';
    }
    document.getElementById('btn-save-dept-settings').disabled = !caps.canEdit;
  }

  document.getElementById('btn-settings-archive-dept')?.addEventListener('click', () => {
    document.getElementById('btn-dd-archive')?.click();
  });

  document.getElementById('dd-settings-form')?.addEventListener('submit', async (e) => {
    e.preventDefault();
    const errEl = document.getElementById('ds-error');
    errEl.classList.add('org-hidden');
    const headVal = document.getElementById('ds-head').value || null;
    const assistVal = document.getElementById('ds-assistant').value || null;
    try {
      await OrgUI.apiFetch(`/api/departments/${deptId}`, {
        method: 'PUT',
        body: {
          name: document.getElementById('ds-name').value.trim(),
          category: document.getElementById('ds-category').value.trim(),
          description: document.getElementById('ds-desc').value.trim(),
          headEmployeeId: headVal,
          clearHead: !headVal,
          assistantHeadEmployeeId: assistVal,
          clearAssistantHead: !assistVal,
          visibility: document.getElementById('ds-visibility').value,
          allowTeamCreation: document.getElementById('ds-allow-teams').checked
        }
      });
      OrgUI.showToast('Department settings saved');
      await loadDetail();
    } catch (err) {
      errEl.textContent = err.message || 'Could not save department settings';
      errEl.classList.remove('org-hidden');
    }
  });

  document.getElementById('dd-edit-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    const errEl = document.getElementById('dd-edit-error');
    errEl.classList.add('org-hidden');
    const headVal = document.getElementById('ed-head').value || null;
    const assistVal = document.getElementById('ed-assistant').value || null;
    const mgrVal = document.getElementById('ed-manager').value || null;
    try {
      await OrgUI.apiFetch(`/api/departments/${deptId}`, {
        method: 'PUT',
        body: {
          name: document.getElementById('ed-name').value.trim(),
          description: document.getElementById('ed-desc').value.trim(),
          visibility: document.getElementById('ed-visibility').value,
          departmentHeadId: headVal,
          clearDepartmentHead: !headVal,
          assistantDepartmentHeadId: assistVal,
          clearAssistantDepartmentHead: !assistVal,
          reportingManagerId: mgrVal,
          clearReportingManager: !mgrVal,
          changeReason: document.getElementById('ed-reason').value.trim() || null
        }
      });
      OrgUI.closeModal('dd-edit-modal');
      OrgUI.showToast('Department updated');
      await loadDetail();
    } catch (err) {
      errEl.textContent = err.message || 'Update failed';
      errEl.classList.remove('org-hidden');
    }
  });

  document.getElementById('dd-create-team-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    const errEl = document.getElementById('dd-create-team-error');
    errEl.classList.add('org-hidden');
    const leadId = document.getElementById('ct-lead').value || null;
    const members = [];
    if (leadId) {
      members.push({ employeeId: leadId, memberRole: 'Team Lead' });
    }
    document.querySelectorAll('.ct-member-chk:checked').forEach(chk => {
      if (chk.value !== leadId) members.push({ employeeId: chk.value, memberRole: 'Member' });
    });

    try {
      await OrgUI.apiFetch('/api/teams', {
        method: 'POST',
        body: {
          name: document.getElementById('ct-name').value.trim(),
          code: document.getElementById('ct-code').value.trim(),
          description: document.getElementById('ct-desc').value.trim(),
          departmentId: deptId,
          category: document.getElementById('ct-category').value,
          teamLeadId: leadId,
          assistantTeamLeadId: document.getElementById('ct-assistant').value || null,
          visibility: document.getElementById('ct-visibility').value,
          members
        }
      });
      OrgUI.closeModal('dd-create-team-modal');
      OrgUI.showToast('Team created');
      await loadDetail();
    } catch (err) {
      errEl.textContent = err.message || 'Failed to create team';
      errEl.classList.remove('org-hidden');
    }
  });

  document.getElementById('dd-assign-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    const errEl = document.getElementById('dd-assign-error');
    errEl.classList.add('org-hidden');
    const memberIds = Array.from(document.querySelectorAll('.am-member-chk:checked')).map(c => c.value);
    if (!memberIds.length) {
      errEl.textContent = 'Select at least one employee.';
      errEl.classList.remove('org-hidden');
      return;
    }
    try {
      await OrgUI.apiFetch(`/api/departments/${deptId}/members`, {
        method: 'POST',
        body: {
          memberIds,
          departmentRole: document.getElementById('am-role').value.trim() || 'Member',
          confirmReassign: document.getElementById('am-confirm-reassign').checked
        }
      });
      OrgUI.closeModal('dd-assign-modal');
      OrgUI.showToast('Employees assigned to department');
      await loadDetail();
    } catch (err) {
      errEl.textContent = err.message || 'Failed to assign employees';
      errEl.classList.remove('org-hidden');
    }
  });

  document.getElementById('tr-target-dept').addEventListener('change', (e) => {
    if (state.transferEmployeeId) loadTransferPreview(state.transferEmployeeId, e.target.value);
  });

  document.getElementById('dd-transfer-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    const errEl = document.getElementById('dd-transfer-error');
    errEl.classList.add('org-hidden');
    const targetDeptId = document.getElementById('tr-target-dept').value;
    const removeTeamIds = Array.from(document.querySelectorAll('.tr-remove-team-chk:checked')).map(c => c.value);
    try {
      await OrgUI.apiFetch(`/api/employees/${state.transferEmployeeId}/department-transfers`, {
        method: 'POST',
        body: {
          targetDepartmentId: targetDeptId,
          removeTeamIds,
          reason: document.getElementById('tr-reason').value.trim() || null
        }
      });
      OrgUI.closeModal('dd-transfer-modal');
      OrgUI.showToast('Employee transferred successfully');
      await loadDetail();
    } catch (err) {
      errEl.textContent = err.message || 'Transfer failed';
      errEl.classList.remove('org-hidden');
    }
  });

  document.getElementById('btn-dd-archive').addEventListener('click', () => {
    const d = state.detail.department;
    const isArchived = (d.status || '').toUpperCase() === 'ARCHIVED';
    document.getElementById('dd-arch-title').textContent = isArchived ? 'Reactivate Department' : 'Archive Department';
    document.getElementById('dd-arch-msg').textContent = isArchived
      ? `Reactivate "${d.name}"?`
      : `Archive "${d.name}"? Departments with active teams or sub-departments cannot be archived.`;
    document.getElementById('dd-arch-error').classList.add('org-hidden');
    OrgUI.openModal('dd-archive-modal');
  });

  document.getElementById('btn-dd-confirm-archive').addEventListener('click', async () => {
    const d = state.detail.department;
    const nextStatus = (d.status || '').toUpperCase() === 'ARCHIVED' ? 'ACTIVE' : 'ARCHIVED';
    const errEl = document.getElementById('dd-arch-error');
    errEl.classList.add('org-hidden');
    try {
      await OrgUI.apiFetch(`/api/departments/${deptId}/status`, {
        method: 'PATCH',
        body: { status: nextStatus, reason: document.getElementById('dd-arch-reason').value.trim() || null }
      });
      OrgUI.closeModal('dd-archive-modal');
      OrgUI.showToast('Department status updated');
      await loadDetail();
    } catch (err) {
      errEl.textContent = err.message || 'Failed to update status';
      errEl.classList.remove('org-hidden');
    }
  });

  document.getElementById('dd-projects-search')?.addEventListener('input', applyProjectsFilter);
  document.getElementById('dd-projects-status-filter')?.addEventListener('change', applyProjectsFilter);

  await loadDetail();
  await populateSettingsTab();
})();
