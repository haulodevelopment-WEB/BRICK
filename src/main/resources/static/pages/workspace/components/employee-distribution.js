/**
 * BRICK Workspace Overview — Employee Distribution Component
 * Shows horizontal department bar chart, team membership distribution (multi-team clarified),
 * and unassigned active employees with inline Assign Department shortcut.
 */
window.WorkspaceComponents = window.WorkspaceComponents || {};

window.WorkspaceComponents.EmployeeDistribution = (() => {
  const esc = (s) => (window.OrgUI ? OrgUI.esc(s) : String(s ?? ''));

  function render(overview, searchQuery, onAssignClick) {
    const summary = (overview && overview.summary) || {};
    const perms = (overview && overview.permissions) || {};
    const deptDist = (overview && overview.departmentDistribution) || [];
    const teamDist = (overview && overview.teamDistribution) || [];
    const unassigned = (overview && overview.unassignedEmployees) || [];
    const q = (searchQuery || '').trim().toLowerCase();

    // A. Department horizontal bars
    const deptBox = document.getElementById('ws-dist-departments');
    if (deptBox) {
      const assignedTotal = summary.assignedDepartmentEmployees ?? 0;
      const unassignedCount = summary.unassignedEmployees ?? 0;
      const noteEl = document.getElementById('ws-dist-dept-note');
      if (noteEl) {
        noteEl.textContent = `${assignedTotal} distinct assigned employee(s)`
          + (perms.canViewUnassignedEmployees ? ` · ${unassignedCount} unassigned excluded from 100% share` : '');
      }

      if (!deptDist.length) {
        deptBox.innerHTML = '<div class="ws-empty-inline">No active departments available to visualize distribution.</div>';
      } else {
        const barColors = ['lavender', 'peach', 'blue', 'green'];
        deptBox.innerHTML = deptDist.map((item, idx) => {
          const pct = Math.min(100, Math.max(0, Number(item.sharePercent) || 0));
          const tone = barColors[idx % barColors.length];
          return `
            <a href="/workspace/departments/${esc(item.departmentId)}" class="ws-bar-row">
              <div class="ws-bar-label-row">
                <span class="ws-bar-name">${esc(item.departmentName)} <span class="org-meta-badge">${esc(item.departmentCode)}</span></span>
                <span class="ws-bar-meta">${item.employeeCount} employees · <strong>${pct.toFixed(1)}%</strong></span>
              </div>
              <div class="ws-bar-track">
                <div class="ws-bar-fill ws-bar-fill--${tone}" style="width: ${pct}%;"></div>
              </div>
              <div class="ws-bar-sub">${item.activeTeamCount} active teams · ${item.activeProjectCount} active projects</div>
            </a>
          `;
        }).join('');
      }
    }

    // B. Employees by team (clarifying multi-team totals)
    const teamBox = document.getElementById('ws-dist-teams');
    if (teamBox) {
      const teamNoteEl = document.getElementById('ws-dist-team-note');
      if (teamNoteEl) {
        teamNoteEl.textContent = `${summary.totalTeamMemberships ?? 0} total team memberships across ${summary.totalEmployees ?? 0} active employees (${summary.multiTeamEmployees ?? 0} belong to 2+ teams).`;
      }

      if (!teamDist.length) {
        teamBox.innerHTML = '<div class="ws-empty-inline">No active teams available.</div>';
      } else {
        teamBox.innerHTML = teamDist.map(t => `
          <a href="/workspace/teams/${esc(t.teamId)}" class="ws-team-dist-row">
            <div class="ws-team-dist-left">
              <div class="ws-team-dist-title">${esc(t.teamName)} <span class="org-meta-badge">${esc(t.teamCode)}</span></div>
              <div class="ws-team-dist-sub">${esc(t.departmentName || 'Unassigned')} · Lead: ${esc(t.teamLeadName || 'Unassigned')}</div>
            </div>
            <div class="ws-team-dist-counts">
              <span class="ws-count-pill">${t.memberCount} members</span>
              <span class="ws-count-pill ws-count-pill--muted">${t.projectCount} projects</span>
            </div>
          </a>
        `).join('');
      }
    }

    // C. Unassigned Employees card
    const unassignedSection = document.getElementById('ws-unassigned-block');
    const unassignedListEl = document.getElementById('ws-unassigned-list');
    if (unassignedSection && unassignedListEl) {
      if (!perms.canViewUnassignedEmployees) {
        unassignedSection.style.display = 'none';
        return;
      }
      unassignedSection.style.display = 'block';

      const filteredUnassigned = q
        ? unassigned.filter(u =>
            (u.fullName && u.fullName.toLowerCase().includes(q))
            || (u.email && u.email.toLowerCase().includes(q))
            || (u.jobTitle && u.jobTitle.toLowerCase().includes(q)))
        : unassigned;

      const countBadge = document.getElementById('ws-unassigned-badge');
      if (countBadge) countBadge.textContent = String(unassigned.length);

      if (!filteredUnassigned.length) {
        unassignedListEl.innerHTML = '<div class="ws-empty-inline">All active employees are assigned to a primary department.</div>';
      } else {
        unassignedListEl.innerHTML = filteredUnassigned.map(emp => `
          <div class="ws-unassigned-row">
            <div class="ws-unassigned-person">
              <span class="org-dir-table-avatar">${esc(emp.initials || 'EM')}</span>
              <div>
                <a href="${esc(emp.detailUrl)}" class="ws-unassigned-name">${esc(emp.fullName)}</a>
                <div class="ws-unassigned-meta">${esc(emp.jobTitle || 'Employee')} · ${esc(emp.email)}</div>
              </div>
            </div>
            <div class="ws-unassigned-actions">
              ${perms.canAssignDepartment
                ? `<button type="button" class="org-btn-primary org-btn-sm ws-btn-assign-emp" data-emp-id="${esc(emp.employeeId)}">Assign Department</button>`
                : `<a href="${esc(emp.detailUrl)}" class="org-btn-secondary org-btn-sm">View</a>`}
            </div>
          </div>
        `).join('');

        unassignedListEl.querySelectorAll('.ws-btn-assign-emp').forEach(btn => {
          btn.addEventListener('click', () => {
            if (typeof onAssignClick === 'function') {
              onAssignClick(btn.getAttribute('data-emp-id'));
            }
          });
        });
      }
    }
  }

  return { render };
})();
