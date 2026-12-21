(function () {
  'use strict';

  const employeeId = OrgUI.resolveIdFromUrl('employees');
  const THEMES = OrgUI.CARD_THEMES || ['lavender', 'peach', 'blue', 'green'];
  let profileData = null;
  let departments = [];
  let latestPreview = null;
  let collections = null;

  function ensureCollections() {
    if (collections) return collections;
    collections = {
      teams: OrgUI.createCollectionController({
        storageKey: 'brick-ed-teams-view',
        btnCards: document.getElementById('ed-teams-btn-cards'),
        btnTable: document.getElementById('ed-teams-btn-table'),
        cardsEl: document.getElementById('ed-teams-cards'),
        tableEl: document.getElementById('ed-teams-table-wrap'),
        paginationBar: document.getElementById('ed-teams-pagination-bar'),
        paginationInfo: document.getElementById('ed-teams-pagination-info'),
        paginationControls: document.getElementById('ed-teams-pagination-controls'),
        scrollTarget: document.getElementById('tab-teams'),
        renderCards: (paged) => {
          const el = document.getElementById('ed-teams-cards');
          if (!paged.length) {
            el.innerHTML = '<div class="org-state-box" style="grid-column:1/-1;">Not assigned to any team yet.</div>';
            return;
          }
          el.innerHTML = paged.map((t, idx) => {
            const status = String(t.status || 'ACTIVE').toUpperCase();
            return `
              <article class="org-dir-card org-dir-card--${THEMES[idx % THEMES.length]}" data-url="/workspace/teams/${t.teamId}">
                <div>
                  <div class="org-dir-card-top">
                    <div class="org-dir-card-icon">${OrgUI.ICONS.users}</div>
                    <div class="org-dir-card-header-info">
                      <h3 class="org-dir-card-title">${OrgUI.esc(t.teamName)}</h3>
                      <p class="org-dir-card-sub">${OrgUI.esc(t.departmentName || '--')}</p>
                    </div>
                  </div>
                  <div class="org-dir-card-badges">
                    <span class="org-meta-badge ${OrgUI.statusBadgeClass(status)}">${OrgUI.esc(status)}</span>
                    ${t.teamCode ? `<span class="org-meta-badge">${OrgUI.esc(t.teamCode)}</span>` : ''}
                    <span class="org-meta-badge">${OrgUI.esc(t.memberRole || 'Member')}</span>
                  </div>
                </div>
                <div class="org-dir-card-bottom">
                  <div class="org-dir-card-stats">Joined ${OrgUI.esc(OrgUI.formatDate(t.joinedDate))}</div>
                  <a href="/workspace/teams/${t.teamId}" class="org-dir-card-arrow" data-stop-row>&rarr;</a>
                </div>
              </article>`;
          }).join('');
          el.querySelectorAll('.org-dir-card').forEach(c => {
            c.addEventListener('click', (e) => {
              if (!e.target.closest('[data-stop-row]')) window.location.href = c.getAttribute('data-url');
            });
          });
        },
        renderTable: (paged) => {
          const tbody = document.getElementById('ed-teams-tbody');
          tbody.innerHTML = paged.length === 0
            ? '<tr><td colspan="6" style="text-align:center; padding:1.5rem;">Not assigned to any team yet.</td></tr>'
            : paged.map(t => {
                const status = String(t.status || 'ACTIVE').toUpperCase();
                return `
                  <tr class="org-row-clickable" data-url="/workspace/teams/${t.teamId}">
                    <td><strong>${OrgUI.esc(t.teamName)}</strong> ${t.teamCode ? `<span class="org-meta-badge">${OrgUI.esc(t.teamCode)}</span>` : ''}</td>
                    <td>${OrgUI.esc(t.departmentName || '--')}</td>
                    <td>${OrgUI.esc(t.memberRole || 'Member')}</td>
                    <td><span class="org-meta-badge ${OrgUI.statusBadgeClass(status)}">${OrgUI.esc(status)}</span></td>
                    <td style="white-space:nowrap;">${OrgUI.formatDate(t.joinedDate)}</td>
                    <td><a href="/workspace/teams/${t.teamId}" class="org-btn-secondary org-btn-sm" data-stop-row>Open Team</a></td>
                  </tr>`;
              }).join('');
          tbody.querySelectorAll('tr.org-row-clickable').forEach(r => {
            r.addEventListener('click', (e) => {
              if (!e.target.closest('[data-stop-row]')) window.location.href = r.getAttribute('data-url');
            });
          });
        }
      }),
      projects: OrgUI.createCollectionController({
        storageKey: 'brick-ed-projects-view',
        btnCards: document.getElementById('ed-projects-btn-cards'),
        btnTable: document.getElementById('ed-projects-btn-table'),
        cardsEl: document.getElementById('ed-projects-cards'),
        tableEl: document.getElementById('ed-projects-table-wrap'),
        paginationBar: document.getElementById('ed-projects-pagination-bar'),
        paginationInfo: document.getElementById('ed-projects-pagination-info'),
        paginationControls: document.getElementById('ed-projects-pagination-controls'),
        scrollTarget: document.getElementById('tab-projects'),
        renderCards: (paged) => {
          const el = document.getElementById('ed-projects-cards');
          if (!paged.length) {
            el.innerHTML = '<div class="org-state-box" style="grid-column:1/-1;">No assigned or owned projects.</div>';
            return;
          }
          el.innerHTML = paged.map((pr, idx) => {
            const status = String(pr.status || 'ACTIVE').toUpperCase();
            return `
              <article class="org-dir-card org-dir-card--${THEMES[idx % THEMES.length]}">
                <div>
                  <div class="org-dir-card-top">
                    <div class="org-dir-card-icon">${OrgUI.ICONS.briefcase}</div>
                    <div class="org-dir-card-header-info">
                      <h3 class="org-dir-card-title">${OrgUI.esc(pr.projectName)}</h3>
                      <p class="org-dir-card-sub">${OrgUI.esc(pr.teamName || 'Workspace')}</p>
                    </div>
                  </div>
                  <div class="org-dir-card-badges">
                    <span class="org-meta-badge ${OrgUI.statusBadgeClass(status)}">${OrgUI.esc(status)}</span>
                    <span class="org-meta-badge">${OrgUI.esc(pr.role || 'Contributor')}</span>
                  </div>
                </div>
                <div class="org-dir-card-bottom">
                  <div class="org-dir-card-stats">${pr.progress ?? 0}% complete</div>
                </div>
              </article>`;
          }).join('');
        },
        renderTable: (paged) => {
          const tbody = document.getElementById('ed-projects-tbody');
          tbody.innerHTML = paged.length === 0
            ? '<tr><td colspan="5" style="text-align:center; padding:1.5rem;">No assigned or owned projects.</td></tr>'
            : paged.map(pr => {
                const status = String(pr.status || 'ACTIVE').toUpperCase();
                return `
                  <tr>
                    <td><strong>${OrgUI.esc(pr.projectName)}</strong></td>
                    <td>${OrgUI.esc(pr.teamName || '--')}</td>
                    <td>${OrgUI.esc(pr.role || '--')}</td>
                    <td><span class="org-meta-badge ${OrgUI.statusBadgeClass(status)}">${OrgUI.esc(status)}</span></td>
                    <td><strong>${pr.progress ?? 0}%</strong></td>
                  </tr>`;
              }).join('');
        }
      }),
      tasks: OrgUI.createCollectionController({
        storageKey: 'brick-ed-tasks-view',
        btnCards: document.getElementById('ed-tasks-btn-cards'),
        btnTable: document.getElementById('ed-tasks-btn-table'),
        cardsEl: document.getElementById('ed-tasks-cards'),
        tableEl: document.getElementById('ed-tasks-table-wrap'),
        paginationBar: document.getElementById('ed-tasks-pagination-bar'),
        paginationInfo: document.getElementById('ed-tasks-pagination-info'),
        paginationControls: document.getElementById('ed-tasks-pagination-controls'),
        scrollTarget: document.getElementById('tab-tasks'),
        renderCards: (paged) => {
          const el = document.getElementById('ed-tasks-cards');
          if (!paged.length) {
            el.innerHTML = '<div class="org-state-box" style="grid-column:1/-1;">No assigned tasks found.</div>';
            return;
          }
          el.innerHTML = paged.map((tk, idx) => {
            const status = String(tk.status || 'TODO').toUpperCase();
            return `
              <article class="org-dir-card org-dir-card--${THEMES[idx % THEMES.length]}">
                <div>
                  <div class="org-dir-card-top">
                    <div class="org-dir-card-icon">${OrgUI.ICONS.layers}</div>
                    <div class="org-dir-card-header-info">
                      <h3 class="org-dir-card-title">${OrgUI.esc(tk.title)}</h3>
                      <p class="org-dir-card-sub">${OrgUI.esc(tk.projectName || 'Workspace')}</p>
                    </div>
                  </div>
                  <div class="org-dir-card-badges">
                    <span class="org-meta-badge ${OrgUI.statusBadgeClass(status === 'COMPLETED' || status === 'DONE' ? 'ACTIVE' : (tk.blocked ? 'ARCHIVED' : 'PENDING'))}">${OrgUI.esc(status)}</span>
                    <span class="org-meta-badge">${OrgUI.esc(tk.priority || 'MEDIUM')}</span>
                    ${tk.blocked ? '<span class="org-meta-badge org-meta-badge--danger">BLOCKED</span>' : ''}
                  </div>
                </div>
                <div class="org-dir-card-bottom">
                  <div class="org-dir-card-stats">Due ${OrgUI.esc(OrgUI.formatDate(tk.dueDate))}</div>
                </div>
              </article>`;
          }).join('');
        },
        renderTable: (paged) => {
          const tbody = document.getElementById('ed-tasks-tbody');
          tbody.innerHTML = paged.length === 0
            ? '<tr><td colspan="5" style="text-align:center; padding:1.5rem;">No assigned tasks found.</td></tr>'
            : paged.map(tk => {
                const status = String(tk.status || 'TODO').toUpperCase();
                return `
                  <tr>
                    <td><strong>${OrgUI.esc(tk.title)}</strong>${tk.blocked ? ' <span class="org-meta-badge org-meta-badge--danger">BLOCKED</span>' : ''}</td>
                    <td>${OrgUI.esc(tk.projectName || 'Workspace')}</td>
                    <td><span class="org-meta-badge">${OrgUI.esc(tk.priority || 'MEDIUM')}</span></td>
                    <td><span class="org-meta-badge ${OrgUI.statusBadgeClass(status === 'COMPLETED' || status === 'DONE' ? 'ACTIVE' : (tk.blocked ? 'ARCHIVED' : 'PENDING'))}">${OrgUI.esc(status)}</span></td>
                    <td style="white-space:nowrap;">${OrgUI.formatDate(tk.dueDate)}</td>
                  </tr>`;
              }).join('');
        }
      }),
      transfers: OrgUI.createCollectionController({
        storageKey: 'brick-ed-transfers-view',
        btnCards: document.getElementById('ed-transfers-btn-cards'),
        btnTable: document.getElementById('ed-transfers-btn-table'),
        cardsEl: document.getElementById('ed-transfers-cards'),
        tableEl: document.getElementById('ed-transfers-table-wrap'),
        paginationBar: document.getElementById('ed-transfers-pagination-bar'),
        paginationInfo: document.getElementById('ed-transfers-pagination-info'),
        paginationControls: document.getElementById('ed-transfers-pagination-controls'),
        renderCards: (paged) => {
          const el = document.getElementById('ed-transfers-cards');
          if (!paged.length) {
            el.innerHTML = '<div class="org-state-box" style="grid-column:1/-1;">No department transfers recorded yet.</div>';
            return;
          }
          el.innerHTML = paged.map((tr, idx) => `
            <article class="org-dir-card org-dir-card--${THEMES[idx % THEMES.length]}">
              <div>
                <div class="org-dir-card-top">
                  <div class="org-dir-card-icon">${OrgUI.ICONS.compass}</div>
                  <div class="org-dir-card-header-info">
                    <h3 class="org-dir-card-title">${OrgUI.esc(tr.fromDepartmentName || 'Unassigned')} &rarr; ${OrgUI.esc(tr.toDepartmentName || '--')}</h3>
                    <p class="org-dir-card-sub">By ${OrgUI.esc(tr.transferredByName || 'System')}</p>
                  </div>
                </div>
                <p class="org-dir-card-desc">${OrgUI.esc(tr.reason || 'Department transfer')}</p>
                <div class="org-dir-card-badges">
                  <span class="org-meta-badge">${OrgUI.esc(tr.teamAction || '--')}</span>
                </div>
              </div>
              <div class="org-dir-card-bottom">
                <div class="org-dir-card-stats">Effective ${OrgUI.esc(OrgUI.formatDate(tr.effectiveDate))}</div>
              </div>
            </article>`).join('');
        },
        renderTable: (paged) => {
          const tbody = document.getElementById('ed-transfers-tbody');
          tbody.innerHTML = paged.length === 0
            ? '<tr><td colspan="6" style="text-align:center; padding:1.25rem;">No department transfers recorded yet.</td></tr>'
            : paged.map(tr => `
              <tr>
                <td>${OrgUI.esc(tr.fromDepartmentName || 'Unassigned')}</td>
                <td><strong>${OrgUI.esc(tr.toDepartmentName || '--')}</strong></td>
                <td style="white-space:nowrap;">${OrgUI.formatDate(tr.effectiveDate)}</td>
                <td>${OrgUI.esc(tr.reason || '--')}</td>
                <td><span class="org-meta-badge">${OrgUI.esc(tr.teamAction || '--')}</span></td>
                <td>${OrgUI.esc(tr.transferredByName || '--')}</td>
              </tr>`).join('');
        }
      }),
      deptLog: OrgUI.createCollectionController({
        storageKey: 'brick-ed-deptlog-view',
        btnCards: document.getElementById('ed-deptlog-btn-cards'),
        btnTable: document.getElementById('ed-deptlog-btn-table'),
        cardsEl: document.getElementById('ed-deptlog-cards'),
        tableEl: document.getElementById('ed-deptlog-table-wrap'),
        paginationBar: document.getElementById('ed-deptlog-pagination-bar'),
        paginationInfo: document.getElementById('ed-deptlog-pagination-info'),
        paginationControls: document.getElementById('ed-deptlog-pagination-controls'),
        renderCards: (paged) => {
          const el = document.getElementById('ed-deptlog-cards');
          if (!paged.length) {
            el.innerHTML = '<div class="org-state-box" style="grid-column:1/-1;">No department membership logs yet.</div>';
            return;
          }
          el.innerHTML = paged.map((dm, idx) => {
            const status = String(dm.membershipStatus || 'ACTIVE').toUpperCase();
            return `
              <article class="org-dir-card org-dir-card--${THEMES[idx % THEMES.length]}">
                <div>
                  <div class="org-dir-card-top">
                    <div class="org-dir-card-icon">${OrgUI.ICONS.building}</div>
                    <div class="org-dir-card-header-info">
                      <h3 class="org-dir-card-title">${OrgUI.esc(dm.departmentName || '--')}</h3>
                      <p class="org-dir-card-sub">${OrgUI.esc(dm.departmentRole || 'Member')}</p>
                    </div>
                  </div>
                  <div class="org-dir-card-badges">
                    <span class="org-meta-badge ${OrgUI.statusBadgeClass(status)}">${OrgUI.esc(status)}</span>
                    ${dm.primary ? '<span class="org-badge-auto">PRIMARY</span>' : ''}
                  </div>
                </div>
                <div class="org-dir-card-bottom">
                  <div class="org-dir-card-stats">Joined ${OrgUI.esc(OrgUI.formatDateTime(dm.joinedAt))} · ${dm.leftAt ? 'Left ' + OrgUI.esc(OrgUI.formatDateTime(dm.leftAt)) : 'Current'}</div>
                </div>
              </article>`;
          }).join('');
        },
        renderTable: (paged) => {
          const tbody = document.getElementById('ed-dept-history-tbody');
          tbody.innerHTML = paged.length === 0
            ? '<tr><td colspan="5" style="text-align:center; padding:1.25rem;">No department membership logs yet.</td></tr>'
            : paged.map(dm => {
                const status = String(dm.membershipStatus || 'ACTIVE').toUpperCase();
                return `
                  <tr>
                    <td><strong>${OrgUI.esc(dm.departmentName || '--')}</strong>${dm.primary ? ' <span class="org-badge-auto">Primary</span>' : ''}</td>
                    <td>${OrgUI.esc(dm.departmentRole || '--')}</td>
                    <td><span class="org-meta-badge ${OrgUI.statusBadgeClass(status)}">${OrgUI.esc(status)}</span></td>
                    <td>${OrgUI.formatDateTime(dm.joinedAt)}</td>
                    <td>${dm.leftAt ? OrgUI.formatDateTime(dm.leftAt) : 'Current'}</td>
                  </tr>`;
              }).join('');
        }
      })
    };
    return collections;
  }

  document.addEventListener('DOMContentLoaded', async () => {
    const user = await OrgUI.initShell();
    if (!user) return;

    document.querySelectorAll('#app-sidebar .nav-item').forEach(a => a.classList.remove('active'));
    document.getElementById('nav-employees')?.classList.add('active');

    setupTabs();
    setupActions();
    await loadProfile();

    const params = new URLSearchParams(window.location.search);
    const requestedTab = params.get('tab');
    if (requestedTab) {
      activateTab(requestedTab);
    }
    if (params.get('action') === 'transfer') {
      await openTransferModal();
    }
  });

  function setupTabs() {
    document.querySelectorAll('.org-tab-btn').forEach(btn => {
      btn.addEventListener('click', () => activateTab(btn.dataset.tab));
    });
  }

  function activateTab(tabKey) {
    document.querySelectorAll('.org-tab-btn').forEach(b => {
      b.classList.toggle('active', b.dataset.tab === tabKey);
    });
    document.querySelectorAll('.org-tab-pane').forEach(p => {
      p.classList.toggle('active', p.id === `tab-${tabKey}`);
    });
  }

  async function loadProfile() {
    if (!employeeId) {
      showError('Missing employee ID in URL.');
      return;
    }
    try {
      const [prof, deptList] = await Promise.all([
        OrgUI.apiFetch(`/api/employees/${employeeId}/profile`),
        OrgUI.apiFetch('/api/departments').catch(() => [])
      ]);
      profileData = prof;
      departments = Array.isArray(deptList) ? deptList : [];
      document.getElementById('ed-error-banner')?.classList.add('org-hidden');
      renderProfile(prof);
    } catch (err) {
      const status = err?.status;
      const msg = status === 403
        ? 'Access Denied: You do not have permission to view this employee profile.'
        : (status === 404 ? 'Employee profile not found.' : (err.message || 'Could not load employee profile.'));
      document.getElementById('ed-hero-name').textContent = status === 403 ? 'Access Denied' : 'Profile Unavailable';
      document.getElementById('ed-hero-sub').textContent = msg;
      showError(msg);
    }
  }

  function showError(msg) {
    const el = document.getElementById('ed-error-banner');
    if (!el) return;
    el.textContent = msg;
    el.classList.remove('org-hidden');
  }

  function renderStatusClass(status) {
    const s = String(status || 'ACTIVE').toUpperCase();
    if (s === 'ACTIVE') return 'ed-status-pill--active';
    if (s === 'INVITED' || s === 'PENDING_VERIFICATION') return 'ed-status-pill--warn';
    return 'ed-status-pill--danger';
  }

  function renderProfile(data) {
    const p = data.profile || {};
    const org = data.organizationInfo || {};
    const caps = data.capabilities || {};
    const vis = data.fieldVisibility || {};
    const ws = data.workSummary || null;
    const docs = data.documents || [];
    const teams = data.teams || [];
    const projects = data.projects || [];
    const tasks = data.tasks || [];
    const activity = data.activity || [];
    const transfers = data.transferHistory || [];
    const deptHistory = data.departmentHistory || [];

    document.getElementById('ed-breadcrumb-code').textContent = (p.employeeIdNumber || 'PROFILE').toUpperCase();
    const avatarEl = document.getElementById('ed-avatar');
    if (p.avatarUrl) {
      avatarEl.innerHTML = `<img src="${OrgUI.esc(p.avatarUrl)}" alt="${OrgUI.esc(p.fullName || 'Employee')}">`;
    } else {
      avatarEl.textContent = p.initials || 'BR';
    }
    document.getElementById('ed-emp-code').textContent = p.employeeIdNumber || 'EMP';

    const statusPill = document.getElementById('ed-status-pill');
    statusPill.textContent = p.status || 'ACTIVE';
    statusPill.className = `ed-status-pill ${renderStatusClass(p.status)}`;

    document.getElementById('ed-op-role-pill').textContent =
      data.accessRoleName || data.operationalRoleLabel || p.accessRoleName || p.operationalRoleLabel || 'Employee';
    const accessPill = document.getElementById('ed-access-level-pill');
    if (accessPill) {
      accessPill.textContent = data.accessLevelLabel || p.accessLevelLabel || 'LEVEL 01';
    }
    document.getElementById('ed-org-role-pill').textContent = org.organizationRole || p.organizationRole || 'MEMBER';
    document.getElementById('ed-viewer-pill').textContent = `Viewing as: ${data.viewerRelationship || 'Member'}`;

    const joined = p.joiningDate || p.joinedDate;
    document.getElementById('ed-hero-name').textContent = p.fullName || p.email || 'Employee';
    document.getElementById('ed-hero-sub').textContent =
      `${p.jobTitle || 'Workspace Contributor'} · ${org.primaryDepartmentName || p.departmentName || 'Workspace'} · Joined ${OrgUI.formatDate(joined)}`;

    document.getElementById('btn-open-transfer-modal').classList.toggle('org-hidden', !caps.canTransfer);
    document.getElementById('btn-org-change-dept').classList.toggle('org-hidden', !caps.canTransfer);

    const suspendBtn = document.getElementById('btn-toggle-suspend');
    const deactivateBtn = document.getElementById('btn-deactivate-emp');
    const roleBtn = document.getElementById('btn-open-role-modal');
    const stUpper = String(p.status || 'ACTIVE').toUpperCase();
    const isOwnerRole = String(org.organizationRole || p.organizationRole || '').toUpperCase() === 'ORG_OWNER';
    if (roleBtn) {
      roleBtn.classList.toggle('org-hidden', !caps.canManage || isOwnerRole || stUpper === 'DEACTIVATED');
    }
    if (caps.canChangeStatus) {
      suspendBtn.classList.remove('org-hidden');
      suspendBtn.textContent = stUpper === 'ACTIVE' ? 'Suspend' : 'Reactivate';
      deactivateBtn.classList.toggle('org-hidden', stUpper === 'DEACTIVATED');
    } else {
      suspendBtn.classList.add('org-hidden');
      deactivateBtn.classList.add('org-hidden');
    }

    const activeTeamsCount = teams.filter(t => String(t.status || '').toUpperCase() === 'ACTIVE').length;
    document.getElementById('count-teams').textContent = activeTeamsCount;
    document.getElementById('count-projects').textContent = projects.length;
    document.getElementById('count-tasks').textContent = tasks.length;
    document.getElementById('count-documents').textContent = docs.length;
    document.getElementById('count-activity').textContent = activity.length;
    document.getElementById('count-history').textContent = transfers.length + deptHistory.length;

    const showWorkTabs = vis.workDetailsVisible !== false;
    document.querySelector('[data-tab="projects"]')?.classList.toggle('org-hidden', !showWorkTabs);
    document.querySelector('[data-tab="tasks"]')?.classList.toggle('org-hidden', !showWorkTabs);
    document.querySelector('[data-tab="documents"]')?.classList.toggle('org-hidden', !vis.documentsVisible && docs.length === 0);
    document.querySelector('[data-tab="history"]')?.classList.toggle('org-hidden', !caps.canManage && !vis.self && transfers.length === 0 && deptHistory.length === 0);

    const deptName = org.primaryDepartmentName || p.departmentName || 'Unassigned';
    document.getElementById('kpi-dept').textContent = deptName;
    document.getElementById('kpi-dept-role').textContent = org.departmentRole || 'Primary department';
    document.getElementById('kpi-teams').textContent = activeTeamsCount;
    document.getElementById('kpi-projects').textContent = projects.length;
    document.getElementById('kpi-tasks').textContent = tasks.length;

    const wsWrap = document.getElementById('ed-work-summary-wrap');
    const wsKpis = document.getElementById('ed-work-summary-kpis');
    if (ws && vis.performanceVisible) {
      wsWrap?.classList.remove('org-hidden');
      const onTimeTxt = ws.onTimeCompletionRate === null || ws.onTimeCompletionRate === undefined
        ? 'Insufficient data'
        : `${Number(ws.onTimeCompletionRate).toFixed(1)}%`;
      wsKpis.innerHTML = `
        <div class="org-kpi-card org-kpi-card--accent">
          <span class="org-kpi-label">Projects</span>
          <span class="org-kpi-val">${Number(ws.totalProjects || 0)}</span>
          <span class="org-kpi-hint">${Number(ws.activeProjects || 0)} active · ${Number(ws.completedProjects || 0)} done</span>
        </div>
        <div class="org-kpi-card">
          <span class="org-kpi-label">Tasks Done</span>
          <span class="org-kpi-val">${Number(ws.completedTasks || 0)} / ${Number(ws.totalTasks || 0)}</span>
          <span class="org-kpi-hint">${Number(ws.pendingTasks || 0)} pending</span>
        </div>
        <div class="org-kpi-card">
          <span class="org-kpi-label">Overdue Tasks</span>
          <span class="org-kpi-val">${Number(ws.overdueTasks || 0)}</span>
          <span class="org-kpi-hint">Past deadline &amp; open</span>
        </div>
        <div class="org-kpi-card">
          <span class="org-kpi-label">On-Time Rate</span>
          <span class="org-kpi-val ed-kpi-sm">${OrgUI.esc(onTimeTxt)}</span>
          <span class="org-kpi-hint">Completed on or before due date</span>
        </div>
      `;
    } else {
      wsWrap?.classList.add('org-hidden');
    }

    const maskField = (visible, val, fallback = '--') => {
      if (!visible) return '<span class="ed-restricted-val">Restricted by privacy policy</span>';
      return val ? OrgUI.esc(val) : OrgUI.esc(fallback);
    };

    document.getElementById('ed-profile-dl').innerHTML = `
      <dt>Employee ID</dt><dd>${OrgUI.esc(p.employeeIdNumber || '--')}</dd>
      <dt>Full Name</dt><dd>${OrgUI.esc(p.fullName || '--')}</dd>
      <dt>Operational Role</dt><dd>${OrgUI.esc(data.accessRoleName || data.operationalRoleLabel || 'Employee')}</dd>
      <dt>Access Level</dt><dd>${OrgUI.esc(data.accessLevelLabel || p.accessLevelLabel || 'LEVEL 01')} · ${OrgUI.esc(data.accessRoleName || data.operationalRoleLabel || 'Employee')}</dd>
      <dt>Email</dt><dd>${maskField(vis.emailVisible !== false, p.email)}</dd>
      <dt>Phone</dt><dd>${maskField(vis.phoneVisible !== false, p.phone, 'Not provided')}</dd>
      <dt>Bio</dt><dd>${maskField(vis.bioVisible !== false, p.detailedBio || p.shortBio, 'Not added')}</dd>
      <dt>Job Title</dt><dd>${OrgUI.esc(p.jobTitle || '--')}</dd>
      <dt>Employment Type</dt><dd>${OrgUI.esc(p.employmentType || '--')}</dd>
      <dt>Work Location</dt><dd>${OrgUI.esc(p.workLocation || 'Not specified')}</dd>
      <dt>Organization Role</dt><dd>${OrgUI.esc(org.organizationRole || p.organizationRole || 'MEMBER')}</dd>
      <dt>Joined Date</dt><dd>${OrgUI.formatDate(joined)}</dd>
      ${vis.dateOfBirthVisible ? `<dt>Date of Birth</dt><dd>${OrgUI.formatDate(p.dateOfBirth)}</dd>` : ''}
      ${vis.addressVisible ? `<dt>Home Address</dt><dd>${OrgUI.esc(p.addressSummary || '--')}</dd>` : ''}
      ${vis.emergencyContactVisible ? `<dt>Emergency Contact</dt><dd>${OrgUI.esc(p.emergencyContactSummary || '--')}</dd>` : ''}
    `;

    document.getElementById('ed-documents-list').innerHTML = !vis.documentsVisible
      ? '<p class="ed-restricted-val" style="font-size:0.85rem;">Shared documents are restricted by this employee\'s privacy policy.</p>'
      : (docs.length === 0
          ? '<p style="color:var(--brick-text-secondary); font-size:0.85rem;">No shared documents listed.</p>'
          : docs.map(d => `
            <div class="ed-stack-item">
              <div>
                <strong>${OrgUI.esc(d.documentTitle)}</strong>
                <div style="font-size:0.8rem; color:var(--brick-text-secondary);">${OrgUI.esc(d.maintainedByLabel || 'Workspace Document')}</div>
              </div>
              ${d.documentUrl ? `<a href="${OrgUI.esc(d.documentUrl)}" target="_blank" rel="noopener noreferrer" class="org-btn-secondary" style="padding:0.25rem 0.65rem;font-size:0.78rem;">Open ↗</a>` : ''}
            </div>
          `).join(''));

    const resps = data.responsibilities || [];
    document.getElementById('ed-responsibilities-list').innerHTML = resps.length === 0
      ? '<p style="color:var(--brick-text-secondary); font-size:0.85rem;">No listed responsibilities.</p>'
      : resps.map(r => `<div class="ed-stack-item"><strong>${OrgUI.esc(r.title)}</strong></div>`).join('');

    const activeTeamsText = teams
      .filter(t => String(t.status || '').toUpperCase() === 'ACTIVE')
      .map(t => t.teamName)
      .join(', ') || 'None assigned';

    document.getElementById('ed-org-info-grid').innerHTML = `
      <div class="ed-org-item"><div class="ed-org-item-label">Organization</div><div class="ed-org-item-val">${OrgUI.esc(org.organizationName || 'BRICK')}</div></div>
      <div class="ed-org-item"><div class="ed-org-item-label">Primary Department</div><div class="ed-org-item-val">${OrgUI.esc(deptName)}</div></div>
      <div class="ed-org-item"><div class="ed-org-item-label">Department Role</div><div class="ed-org-item-val">${OrgUI.esc(org.departmentRole || 'Member')}</div></div>
      <div class="ed-org-item"><div class="ed-org-item-label">Teams</div><div class="ed-org-item-val">${OrgUI.esc(activeTeamsText)}</div></div>
      <div class="ed-org-item"><div class="ed-org-item-label">Job Title</div><div class="ed-org-item-val">${OrgUI.esc(p.jobTitle || '--')}</div></div>
      <div class="ed-org-item"><div class="ed-org-item-label">Reporting Manager</div><div class="ed-org-item-val">${OrgUI.esc(org.reportingManagerName || 'Not specified')}</div></div>
    `;

    const cols = ensureCollections();
    cols.teams.setItems(teams);
    cols.projects.setItems(projects);
    cols.tasks.setItems(tasks);
    cols.transfers.setItems(transfers);
    cols.deptLog.setItems(deptHistory);

    document.getElementById('ed-activity-list').innerHTML = activity.length === 0
      ? '<p style="color:var(--brick-text-secondary); font-size:0.85rem;">No recent activity logged.</p>'
      : activity.map(ev => `
        <div class="ed-stack-item">
          <div>
            <strong>${OrgUI.esc(ev.title)}</strong>
            <div style="font-size:0.8rem; color:var(--brick-text-secondary);">${OrgUI.esc(ev.summary || '')}</div>
          </div>
          <small>${OrgUI.formatDateTime(ev.createdAt)}</small>
        </div>
      `).join('');
  }

  function setupActions() {
    document.getElementById('btn-open-role-modal')?.addEventListener('click', openRoleModal);
    document.getElementById('btn-close-role-modal')?.addEventListener('click', closeRoleModal);
    document.getElementById('btn-cancel-role-modal')?.addEventListener('click', closeRoleModal);
    document.getElementById('role-form')?.addEventListener('submit', async (e) => {
      e.preventDefault();
      const roleId = document.getElementById('er-role-select')?.value;
      if (!roleId) {
        OrgUI.showToast('Please select a role / access level', true);
        return;
      }
      const btn = document.getElementById('btn-confirm-role');
      btn.disabled = true;
      try {
        await OrgUI.apiFetch(`/api/employees/${employeeId}/role`, {
          method: 'PUT',
          body: {
            roleId,
            reason: document.getElementById('er-reason')?.value.trim() || null
          }
        });
        OrgUI.showToast('Access level updated successfully');
        closeRoleModal();
        await loadProfile();
      } catch (err) {
        OrgUI.showToast(err.message || 'Could not update access level', true);
      } finally {
        btn.disabled = false;
      }
    });

    document.getElementById('btn-open-transfer-modal')?.addEventListener('click', openTransferModal);
    document.getElementById('btn-org-change-dept')?.addEventListener('click', openTransferModal);
    document.getElementById('btn-close-transfer')?.addEventListener('click', closeTransferModal);
    document.getElementById('btn-cancel-transfer')?.addEventListener('click', closeTransferModal);

    document.getElementById('tr-target-dept')?.addEventListener('change', loadTransferPreview);
    document.getElementById('tr-team-action')?.addEventListener('change', () => {
      const action = document.getElementById('tr-team-action').value;
      document.getElementById('tr-target-team-wrap').classList.toggle('org-hidden', action !== 'MOVE_TO_TARGET_TEAM');
    });

    document.getElementById('transfer-form')?.addEventListener('submit', async (e) => {
      e.preventDefault();
      const targetDepartmentId = document.getElementById('tr-target-dept').value;
      if (!targetDepartmentId) {
        OrgUI.showToast('Please select a target department', true);
        return;
      }
      if (latestPreview && !latestPreview.canTransfer) {
        OrgUI.showToast(latestPreview.blockingReason || 'Transfer is currently blocked', true);
        return;
      }

      const teamAction = document.getElementById('tr-team-action').value;
      const targetTeamId = teamAction === 'MOVE_TO_TARGET_TEAM'
        ? (document.getElementById('tr-target-team').value || null)
        : null;

      const btn = document.getElementById('btn-confirm-transfer');
      btn.disabled = true;
      try {
        await OrgUI.apiFetch(`/api/employees/${employeeId}/department-transfers`, {
          method: 'POST',
          body: {
            targetDepartmentId,
            effectiveDate: document.getElementById('tr-effective-date').value || null,
            reason: document.getElementById('tr-reason').value || null,
            newJobTitle: document.getElementById('tr-new-title').value.trim() || null,
            departmentRole: document.getElementById('tr-dept-role').value.trim() || null,
            additionalNotes: document.getElementById('tr-notes').value.trim() || null,
            teamAction,
            targetTeamId
          }
        });
        OrgUI.showToast('Employee transferred successfully');
        closeTransferModal();
        await loadProfile();
        activateTab('history');
      } catch (err) {
        OrgUI.showToast(err.message || 'Transfer failed', true);
      } finally {
        btn.disabled = false;
      }
    });

    document.getElementById('btn-toggle-suspend')?.addEventListener('click', async () => {
      if (!profileData?.profile) return;
      const current = String(profileData.profile.status || 'ACTIVE').toUpperCase();
      const next = current === 'ACTIVE' ? 'SUSPENDED' : 'ACTIVE';
      if (!confirm(`${next === 'SUSPENDED' ? 'Suspend' : 'Reactivate'} ${profileData.profile.fullName}?`)) return;
      try {
        await OrgUI.apiFetch(`/api/employees/${employeeId}/status`, {
          method: 'PATCH',
          body: { status: next }
        });
        OrgUI.showToast(`Employee status updated to ${next}`);
        await loadProfile();
      } catch (err) {
        OrgUI.showToast(err.message || 'Could not update employee status', true);
      }
    });

    document.getElementById('btn-deactivate-emp')?.addEventListener('click', async () => {
      if (!profileData?.profile) return;
      if (!confirm(`Deactivate ${profileData.profile.fullName}'s account?`)) return;
      try {
        await OrgUI.apiFetch(`/api/employees/${employeeId}/status`, {
          method: 'PATCH',
          body: { status: 'DEACTIVATED' }
        });
        OrgUI.showToast('Employee account deactivated');
        await loadProfile();
      } catch (err) {
        OrgUI.showToast(err.message || 'Could not deactivate employee', true);
      }
    });
  }

  async function openRoleModal() {
    const p = profileData?.profile || {};
    const org = profileData?.organizationInfo || {};
    const currentRoleName = profileData?.accessRoleName || profileData?.operationalRoleLabel || p.accessRoleName || p.operationalRoleLabel || 'Employee';
    const currentLevel = profileData?.accessLevelLabel || p.accessLevelLabel || '';
    const currentRoleLabel = currentLevel ? `${currentRoleName} (${currentLevel})` : currentRoleName;
    const currentCode = String(profileData?.accessRoleCode || p.accessRoleCode || org.organizationRole || p.organizationRole || '').toUpperCase();

    const currentEl = document.getElementById('er-current-role');
    if (currentEl) currentEl.textContent = currentRoleLabel;
    const reasonEl = document.getElementById('er-reason');
    if (reasonEl) reasonEl.value = '';

    const select = document.getElementById('er-role-select');
    select.innerHTML = '<option value="">Loading roles...</option>';
    OrgUI.openModal('role-modal');

    try {
      const res = await OrgUI.apiFetch('/api/org-roles');
      const roles = (res?.roles || [])
        .filter(r => !r.archived)
        .sort((a, b) => (b.accessLevel || 0) - (a.accessLevel || 0));

      select.innerHTML = '<option value="">Select role / access level...</option>'
        + roles.map(r => {
          const levelText = r.accessLevel != null
            ? `Level ${r.accessLevel}`
            : (r.referenceLevel || 'Custom');
          const selected = (currentCode && String(r.code || '').toUpperCase() === currentCode) ? 'selected' : '';
          return `<option value="${OrgUI.esc(r.id)}" ${selected}>${OrgUI.esc(r.name)} (${OrgUI.esc(levelText)})</option>`;
        }).join('');
    } catch (err) {
      select.innerHTML = '<option value="">Unable to load roles</option>';
      OrgUI.showToast(err.message || 'Could not load organization roles', true);
    }
  }

  function closeRoleModal() {
    OrgUI.closeModal('role-modal');
  }

  async function openTransferModal() {
    const currentDeptId = profileData?.organizationInfo?.primaryDepartmentId;
    const activeDepts = departments.filter(d =>
      String(d.status || 'ACTIVE').toUpperCase() === 'ACTIVE'
      && String(d.id) !== String(currentDeptId || '')
    );

    const select = document.getElementById('tr-target-dept');
    select.innerHTML = '<option value="">Select target department...</option>'
      + activeDepts.map(d => `<option value="${OrgUI.esc(d.id)}">${OrgUI.esc(d.name)}</option>`).join('');

    document.getElementById('tr-effective-date').value = new Date().toISOString().slice(0, 10);
    document.getElementById('tr-preview-box').classList.add('org-hidden');
    document.getElementById('tr-target-team-wrap').classList.add('org-hidden');
    latestPreview = null;

    OrgUI.openModal('transfer-modal');
  }

  function closeTransferModal() {
    OrgUI.closeModal('transfer-modal');
  }

  async function loadTransferPreview() {
    const targetId = document.getElementById('tr-target-dept').value;
    const previewBox = document.getElementById('tr-preview-box');
    const previewBody = document.getElementById('tr-preview-body');
    const teamSelect = document.getElementById('tr-target-team');

    if (!targetId) {
      previewBox.classList.add('org-hidden');
      latestPreview = null;
      return;
    }

    try {
      const p = await OrgUI.apiFetch(`/api/employees/${employeeId}/department-transfer-preview?targetDepartmentId=${encodeURIComponent(targetId)}`);
      latestPreview = p;
      previewBox.classList.remove('org-hidden');

      const lines = [];
      if (!p.canTransfer && p.blockingReason) {
        lines.push(`<div class="ed-preview-alert">${OrgUI.esc(p.blockingReason)}</div>`);
      }
      lines.push(`<div><strong>Department:</strong> ${OrgUI.esc(p.currentDepartmentName || 'Unassigned')} &rarr; ${OrgUI.esc(p.targetDepartmentName || '')}</div>`);
      lines.push(`<div><strong>Active team memberships:</strong> ${(p.activeTeamMemberships || []).map(t => OrgUI.esc(t.name)).join(', ') || 'None'}</div>`);
      lines.push(`<div><strong>Pending tasks:</strong> ${p.pendingTasksCount ?? 0}${Array.isArray(p.pendingTaskTitles) && p.pendingTaskTitles.length ? ' (' + p.pendingTaskTitles.map(OrgUI.esc).join(', ') + ')' : ''}</div>`);
      lines.push(`<div><strong>Owned projects:</strong> ${(p.ownedProjectNames || []).map(OrgUI.esc).join(', ') || 'None'}</div>`);
      previewBody.innerHTML = lines.join('');

      teamSelect.innerHTML = '<option value="">Select team in target department...</option>'
        + (p.targetDepartmentTeams || []).map(t => `<option value="${OrgUI.esc(t.id)}">${OrgUI.esc(t.name)}</option>`).join('');
    } catch (err) {
      previewBox.classList.remove('org-hidden');
      previewBody.innerHTML = `<div class="ed-preview-alert">${OrgUI.esc(err.message || 'Could not load preview')}</div>`;
    }
  }
})();
