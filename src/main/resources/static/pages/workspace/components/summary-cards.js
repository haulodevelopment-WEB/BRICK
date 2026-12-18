/**
 * BRICK Workspace Overview — Summary Cards Component
 * Renders primary KPI cards, period deltas, and secondary attention counters.
 */
window.WorkspaceComponents = window.WorkspaceComponents || {};

window.WorkspaceComponents.SummaryCards = (() => {
  const esc = (s) => (window.OrgUI ? OrgUI.esc(s) : String(s ?? ''));

  function formatDelta(current, previous, suffix) {
    const cur = Number(current) || 0;
    const prev = Number(previous) || 0;
    if (cur === 0 && prev === 0) return '';
    const diff = cur - prev;
    if (diff > 0) return `<span class="ws-delta ws-delta--up">+${diff} ${esc(suffix)}</span>`;
    if (diff < 0) return `<span class="ws-delta ws-delta--down">${diff} ${esc(suffix)}</span>`;
    return `<span class="ws-delta">${cur} ${esc(suffix)}</span>`;
  }

  function renderSkeletons() {
    const primaryEl = document.getElementById('ws-primary-kpi-grid');
    if (primaryEl) {
      primaryEl.innerHTML = Array.from({ length: 4 }).map(() => `
        <div class="ws-kpi-card ws-skeleton-card">
          <div class="ws-skeleton ws-skeleton--sm"></div>
          <div class="ws-skeleton ws-skeleton--lg"></div>
          <div class="ws-skeleton ws-skeleton--md"></div>
        </div>
      `).join('');
    }
    const secEl = document.getElementById('ws-secondary-kpi-grid');
    if (secEl) {
      secEl.innerHTML = Array.from({ length: 2 }).map(() => `
        <div class="ws-secondary-card ws-skeleton-card">
          <div class="ws-skeleton ws-skeleton--md"></div>
        </div>
      `).join('');
    }
  }

  function render(overview) {
    const summary = (overview && overview.summary) || {};
    const perms = (overview && overview.permissions) || {};
    const dateRange = (overview && overview.dateRange) || {};
    const periodLabel = dateRange.rangeKey === 'all' ? 'total' : `in ${dateRange.rangeKey || '30d'}`;

    const primaryEl = document.getElementById('ws-primary-kpi-grid');
    if (primaryEl) {
      const cards = [
        {
          accent: true,
          label: 'Total Employees',
          value: summary.totalEmployees ?? 0,
          desc: `${summary.activeEmployees ?? 0} active workforce (${summary.assignedDepartmentEmployees ?? 0} assigned)`,
          delta: formatDelta(summary.newEmployeesInRange, summary.newEmployeesPreviousRange, `joined ${periodLabel}`),
          href: '/pages/workspace/employees/employees.html',
          linkText: 'Manage Employees →',
          icon: OrgUI.ICONS.users
        },
        {
          accent: false,
          label: 'Departments',
          value: summary.activeDepartments ?? 0,
          desc: `${summary.totalDepartments ?? 0} total units across workspace`,
          delta: '',
          href: '/workspace/departments',
          linkText: 'View Departments →',
          icon: OrgUI.ICONS.building
        },
        {
          accent: false,
          label: 'Teams',
          value: summary.activeTeams ?? 0,
          desc: `${summary.totalTeamMemberships ?? 0} memberships (${summary.multiTeamEmployees ?? 0} multi-team)`,
          delta: '',
          href: '/workspace/teams',
          linkText: 'View Teams →',
          icon: OrgUI.ICONS.layers
        },
        {
          accent: false,
          label: 'Active Projects',
          value: summary.activeProjects ?? 0,
          desc: 'Currently operating across teams',
          delta: formatDelta(summary.projectsCreatedInRange, summary.projectsCreatedPreviousRange, `created ${periodLabel}`),
          href: '/pages/projects/projects.html',
          linkText: 'View Projects →',
          icon: OrgUI.ICONS.briefcase
        }
      ];

      primaryEl.innerHTML = cards.map(c => `
        <article class="ws-kpi-card ${c.accent ? 'ws-kpi-card--accent' : ''}">
          <div class="ws-kpi-head">
            <span class="ws-kpi-label">${esc(c.label)}</span>
            <span class="ws-kpi-icon">${c.icon}</span>
          </div>
          <div class="ws-kpi-num-row">
            <span class="ws-kpi-val">${Number(c.value) || 0}</span>
            ${c.delta || ''}
          </div>
          <p class="ws-kpi-desc">${esc(c.desc)}</p>
          <a href="${esc(c.href)}" class="ws-kpi-link">${esc(c.linkText)}</a>
        </article>
      `).join('');
    }

    const secEl = document.getElementById('ws-secondary-kpi-grid');
    if (secEl) {
      const showUnassigned = Boolean(perms.canViewUnassignedEmployees);
      const showInvites = Boolean(perms.canViewPendingInvitations);
      if (!showUnassigned && !showInvites) {
        secEl.style.display = 'none';
        return;
      }

      secEl.style.display = 'grid';
      const secCards = [];
      if (showUnassigned) {
        const unassignedCount = summary.unassignedEmployees ?? 0;
        secCards.push(`
          <div class="ws-secondary-card ${unassignedCount > 0 ? 'ws-secondary-card--warn' : ''}">
            <div>
              <span class="ws-secondary-label">Unassigned Employees</span>
              <div class="ws-secondary-val-row">
                <strong class="ws-secondary-val">${unassignedCount}</strong>
                <span class="ws-secondary-desc">Active employees without a primary department</span>
              </div>
            </div>
            <div class="ws-secondary-actions">
              ${unassignedCount > 0 && perms.canAssignDepartment
                ? `<button type="button" class="org-btn-primary org-btn-sm" id="ws-btn-quick-assign-unassigned">Assign Department</button>`
                : `<a href="/pages/workspace/employees/employees.html" class="org-btn-secondary org-btn-sm">Review Roster</a>`}
            </div>
          </div>
        `);
      }

      if (showInvites) {
        const pendingCount = summary.pendingInvitations ?? 0;
        const expiringCount = summary.expiringInvitations ?? 0;
        secCards.push(`
          <div class="ws-secondary-card ${expiringCount > 0 ? 'ws-secondary-card--warn' : ''}">
            <div>
              <span class="ws-secondary-label">Pending Invitations</span>
              <div class="ws-secondary-val-row">
                <strong class="ws-secondary-val">${pendingCount}</strong>
                <span class="ws-secondary-desc">${expiringCount > 0 ? `${expiringCount} expiring within 3 days · ` : ''}${summary.invitationsSentInRange ?? 0} sent ${esc(periodLabel)}</span>
              </div>
            </div>
            <div class="ws-secondary-actions">
              <a href="/pages/workspace/employees/employees.html" class="org-btn-secondary org-btn-sm">View Invitations</a>
              ${perms.canInviteEmployee ? `<button type="button" class="org-btn-secondary org-btn-sm" id="ws-btn-sec-invite">+ Invite</button>` : ''}
            </div>
          </div>
        `);
      }

      secEl.innerHTML = secCards.join('');
    }
  }

  return { renderSkeletons, render };
})();
