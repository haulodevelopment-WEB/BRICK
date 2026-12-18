/**
 * Brick — Role-Specific Profile Sections (/pages/profile-page/components/role-sections.js)
 * Renders dynamic My Team, My Department, Organization Performance, and HR / Operations tabs.
 */
(function (global) {
  'use strict';

  function fmtDate(val) {
    if (!val) return '—';
    const d = new Date(val);
    if (Number.isNaN(d.getTime())) return String(val);
    return d.toLocaleDateString('en-GB', { day: '2-digit', month: 'short', year: 'numeric' });
  }

  function fmtPct(val) {
    if (val === null || val === undefined || Number.isNaN(Number(val))) return 'Insufficient data';
    return `${Number(val).toFixed(1)}%`;
  }

  function renderKpiPct(val) {
    const isEmpty = val === null || val === undefined || Number.isNaN(Number(val));
    if (isEmpty) {
      return '<div class="profile-kpi-num profile-kpi-num--text">Insufficient data</div>';
    }
    return `<div class="profile-kpi-num">${escapeHtml(fmtPct(val))}</div>`;
  }

  function renderActivityRows(items, emptyText) {
    if (!Array.isArray(items) || !items.length) {
      return `<p class="profile-item-sub">${escapeHtml(emptyText || 'No recent activity recorded.')}</p>`;
    }
    return `
      <div class="profile-list">
        ${items.map((ev) => `
          <div class="profile-list-item">
            <div>
              <div class="profile-item-title">${escapeHtml(ev.summary || 'Activity update')}</div>
              <div class="profile-item-sub">${escapeHtml(ev.actorName || 'System')} · ${escapeHtml(ev.category || 'GENERAL')}</div>
            </div>
            <div class="profile-item-sub">${escapeHtml(fmtDate(ev.timestamp))}</div>
          </div>
        `).join('')}
      </div>
    `;
  }

  function renderTeam(container, data) {
    if (!container) return;
    if (!data || !Array.isArray(data.teams) || !data.teams.length) {
      container.innerHTML = `
        <section class="profile-card">
          <div class="profile-card-head">
            <div>
              <div class="profile-card-eyebrow">TEAM CONTEXT</div>
              <h2 class="profile-card-title">No Team Assigned</h2>
            </div>
            <a class="profile-btn-secondary" href="/workspace/teams" style="text-decoration:none;">Browse Teams ↗</a>
          </div>
          <p class="profile-item-sub">You are not currently assigned to any active team. Once a Team Lead, Department Head, or Admin adds you to a team, team metrics and member workload summaries will appear here.</p>
        </section>
      `;
      return;
    }

    const headerActions = data.canManageAnyTeam
      ? `<a class="profile-btn-primary" href="/workspace/teams" style="text-decoration:none;">Manage Teams ↗</a>`
      : `<a class="profile-btn-secondary" href="/workspace/teams" style="text-decoration:none;">View Team Workspace ↗</a>`;

    const totalTasksNum = Number(data.totalTasks || 0);
    const doneTasksNum = Number(data.completedTasks || 0);
    const overdueTasksNum = Number(data.overdueTasks || 0);
    const openTasksNum = Math.max(0, totalTasksNum - doneTasksNum);
    const doneWidthPct = totalTasksNum > 0 ? Math.min(100, Math.round((doneTasksNum * 1000) / totalTasksNum) / 10) : 0;
    const overdueWidthPct = totalTasksNum > 0 ? Math.min(100 - doneWidthPct, Math.round((overdueTasksNum * 1000) / totalTasksNum) / 10) : 0;

    const kpis = `
      <div class="profile-kpi-grid" style="margin-bottom:0.9rem;">
        <div class="profile-kpi-card profile-kpi-card--accent">
          <div class="profile-kpi-label">${data.canManageAnyTeam ? 'Managed Teams' : 'Assigned Teams'}</div>
          <div class="profile-kpi-num">${Number(data.teamCount || 0)}</div>
          <div class="profile-item-sub">${Number(data.totalMembers || 0)} active team members</div>
        </div>
        <div class="profile-kpi-card">
          <div class="profile-kpi-label">Active Projects</div>
          <div class="profile-kpi-num">${Number(data.activeProjects || 0)}</div>
          <div class="profile-item-sub">Visible within your scope</div>
        </div>
        <div class="profile-kpi-card">
          <div class="profile-kpi-label">Tasks Completed</div>
          <div class="profile-kpi-num">${doneTasksNum}</div>
          <div class="profile-item-sub">Out of ${totalTasksNum} team tasks</div>
        </div>
        <div class="profile-kpi-card">
          <div class="profile-kpi-label">Team Delivery</div>
          ${renderKpiPct(data.completionRatePercent)}
          <div class="profile-item-sub">${overdueTasksNum} overdue · ${openTasksNum} open</div>
        </div>
      </div>
      <div class="role-delivery-bar-wrap">
        <div class="role-delivery-bar-head">
          <span><strong>Delivery Progress</strong> · ${doneTasksNum} completed, ${openTasksNum} open across ${Number(data.teamCount || 0)} team${Number(data.teamCount || 0) === 1 ? '' : 's'}</span>
          <span><strong>${escapeHtml(fmtPct(data.completionRatePercent))}</strong></span>
        </div>
        <div class="role-delivery-bar-track" role="progressbar" aria-valuenow="${doneWidthPct}" aria-valuemin="0" aria-valuemax="100">
          <div class="role-delivery-bar-fill" style="width:${doneWidthPct}%;"></div>
          ${overdueWidthPct > 0 ? `<div class="role-delivery-bar-overdue" style="width:${overdueWidthPct}%;"></div>` : ''}
        </div>
      </div>
    `;

    const expandedMembersSet = renderTeam._expandedMembers || (renderTeam._expandedMembers = new Set());
    const expandedActivitySet = renderTeam._expandedActivity || (renderTeam._expandedActivity = new Set());

    const teamBlocks = data.teams.map((t, idx) => {
      const teamKey = String(t.teamId || idx);
      const members = Array.isArray(t.memberWorkload) ? t.memberWorkload : [];
      const showAllMembers = expandedMembersSet.has(teamKey);
      const visibleMembers = showAllMembers ? members : members.slice(0, 3);

      const memberTable = members.length
        ? `
          <div class="profile-table-wrap">
            <table class="profile-table">
              <thead>
                <tr>
                  <th>Member</th>
                  <th>Role</th>
                  <th>Assigned</th>
                  <th>Open</th>
                  <th>Done</th>
                  <th>Completion</th>
                  <th>Overdue</th>
                  <th>Profile</th>
                </tr>
              </thead>
              <tbody>
                ${visibleMembers.map((m) => {
                  const mAssigned = Number(m.assignedTasks || 0);
                  const mDone = Number(m.completedTasks || 0);
                  const mPct = mAssigned > 0 ? Math.round((mDone * 100) / mAssigned) : 0;
                  return `
                    <tr>
                      <td><strong>${escapeHtml(m.fullName)}</strong></td>
                      <td>${escapeHtml(m.memberRole || 'Member')}</td>
                      <td>${mAssigned}</td>
                      <td>${Number(m.openTasks || 0)}</td>
                      <td>${mDone}</td>
                      <td>
                        <div class="workload-progress-wrap">
                          <div class="workload-progress-track"><div class="workload-progress-fill" style="width:${mPct}%;"></div></div>
                          <span class="workload-progress-pct">${mAssigned > 0 ? `${mPct}%` : '—'}</span>
                        </div>
                      </td>
                      <td>${Number(m.overdueTasks || 0) > 0 ? `<span class="po-pill po-pill--warn">${Number(m.overdueTasks)}</span>` : '0'}</td>
                      <td><a class="profile-btn-secondary" style="padding:0.25rem 0.6rem;font-size:0.75rem;text-decoration:none;" href="/workspace/employees/${encodeURIComponent(m.employeeId)}">View</a></td>
                    </tr>
                  `;
                }).join('')}
              </tbody>
            </table>
          </div>
          ${members.length > 3 ? `
            <div style="margin-top:0.65rem;">
              <button type="button" class="profile-filter-pill" data-team-members-more="${escapeHtml(teamKey)}">
                ${showAllMembers ? 'Show less' : `Read more (${members.length - 3} more)...`}
              </button>
            </div>
          ` : ''}
        `
        : '<p class="profile-item-sub">No active members in this team yet.</p>';

      const activities = Array.isArray(t.recentActivity) ? t.recentActivity : [];
      const showAllActivity = expandedActivitySet.has(teamKey);
      const visibleActivities = showAllActivity ? activities : activities.slice(0, 3);

      return `
        <section class="profile-card">
          <div class="profile-card-head">
            <div>
              <div class="profile-card-eyebrow">${escapeHtml(t.departmentName || 'Department')} · ${escapeHtml(t.teamCode || 'TEAM')}</div>
              <h2 class="profile-card-title">${escapeHtml(t.teamName)}</h2>
              <p class="profile-item-sub" style="margin-top:0.25rem;">
                Your role: <strong>${escapeHtml(t.myRoleInTeam || 'Member')}</strong> ·
                Team Lead: <strong>${escapeHtml(t.teamLeadName || 'Unassigned')}</strong>
                ${t.assistantLeadName ? ` · Assistant Lead: <strong>${escapeHtml(t.assistantLeadName)}</strong>` : ''}
                ${t.leadSince ? ` · Leading since ${escapeHtml(fmtDate(t.leadSince))}` : ''}
              </p>
            </div>
            <div style="display:flex;gap:0.5rem;align-items:center;flex-wrap:wrap;">
              <span class="profile-badge">${Number(t.memberCount || 0)} members</span>
              <span class="profile-badge">${Number(t.activeProjectsCount || 0)} projects</span>
              <span class="profile-badge">${escapeHtml(fmtPct(t.completionRatePercent))}</span>
            </div>
          </div>

          <h3 class="profile-section-subhead" style="margin:0.5rem 0 0.65rem;">Team Workload &amp; Members</h3>
          ${memberTable}

          <h3 class="profile-section-subhead" style="margin:1.15rem 0 0.65rem;">Recent Team Activity</h3>
          ${renderActivityRows(visibleActivities, 'No recent team activity logged.')}
          ${activities.length > 3 ? `
            <div style="margin-top:0.65rem;">
              <button type="button" class="profile-filter-pill" data-team-act-more="${escapeHtml(teamKey)}">
                ${showAllActivity ? 'Show less' : `Read more (${activities.length - 3} more)...`}
              </button>
            </div>
          ` : ''}
        </section>
      `;
    }).join('');

    container.innerHTML = `
      <section class="profile-card">
        <div class="profile-card-head">
          <div>
            <div class="profile-card-eyebrow">${data.canManageAnyTeam ? 'TEAM LEADERSHIP' : 'MY TEAM'}</div>
            <h2 class="profile-card-title">${data.canManageAnyTeam ? 'Team Leadership &amp; Delivery' : 'My Team Membership'}</h2>
          </div>
          ${headerActions}
        </div>
        ${kpis}
      </section>
      ${teamBlocks}
    `;

    container.querySelectorAll('[data-team-members-more]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const k = btn.dataset.teamMembersMore;
        if (expandedMembersSet.has(k)) expandedMembersSet.delete(k);
        else expandedMembersSet.add(k);
        renderTeam(container, data);
      });
    });

    container.querySelectorAll('[data-team-act-more]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const k = btn.dataset.teamActMore;
        if (expandedActivitySet.has(k)) expandedActivitySet.delete(k);
        else expandedActivitySet.add(k);
        renderTeam(container, data);
      });
    });
  }

  function renderDepartment(container, data) {
    if (!container) return;
    if (!data || !Array.isArray(data.departments) || !data.departments.length) {
      container.innerHTML = `
        <section class="profile-card">
          <div class="profile-card-head">
            <div>
              <div class="profile-card-eyebrow">DEPARTMENT SCOPE</div>
              <h2 class="profile-card-title">No Department Assigned</h2>
            </div>
            <a class="profile-btn-secondary" href="/workspace/departments" style="text-decoration:none;">Departments ↗</a>
          </div>
          <p class="profile-item-sub">You do not currently manage or hold headship over any active department.</p>
        </section>
      `;
      return;
    }

    const kpis = `
      <div class="profile-kpi-grid" style="margin-bottom:1.15rem;">
        <div class="profile-kpi-card profile-kpi-card--accent">
          <div class="profile-kpi-label">Managed Departments</div>
          <div class="profile-kpi-num">${Number(data.departmentsCount || 0)}</div>
          <div class="profile-item-sub">${Number(data.totalTeams || 0)} active teams</div>
        </div>
        <div class="profile-kpi-card">
          <div class="profile-kpi-label">Department Members</div>
          <div class="profile-kpi-num">${Number(data.totalMembers || 0)}</div>
          <div class="profile-item-sub">Active headcount in scope</div>
        </div>
        <div class="profile-kpi-card">
          <div class="profile-kpi-label">Active Projects</div>
          <div class="profile-kpi-num">${Number(data.activeProjects || 0)}</div>
          <div class="profile-item-sub">Across managed teams</div>
        </div>
        <div class="profile-kpi-card">
          <div class="profile-kpi-label">Department Delivery</div>
          ${renderKpiPct(data.completionRatePercent)}
          <div class="profile-item-sub">${Number(data.completedTasks || 0)} done · ${Number(data.overdueTasks || 0)} overdue</div>
        </div>
      </div>
    `;

    const deptBlocks = data.departments.map((d) => {
      const teams = Array.isArray(d.teams) ? d.teams : [];
      const teamsHtml = teams.length
        ? `
          <div class="profile-table-wrap">
            <table class="profile-table">
              <thead>
                <tr>
                  <th>Team</th>
                  <th>Team Lead</th>
                  <th>Members</th>
                  <th>Open Tasks</th>
                </tr>
              </thead>
              <tbody>
                ${teams.map((tm) => `
                  <tr>
                    <td><strong>${escapeHtml(tm.teamName)}</strong></td>
                    <td>${escapeHtml(tm.teamLeadName || 'Unassigned')}</td>
                    <td>${Number(tm.memberCount || 0)}</td>
                    <td>${Number(tm.openTasksCount || 0)}</td>
                  </tr>
                `).join('')}
              </tbody>
            </table>
          </div>
        `
        : '<p class="profile-item-sub">No active teams under this department yet.</p>';

      return `
        <section class="profile-card">
          <div class="profile-card-head">
            <div>
              <div class="profile-card-eyebrow">${escapeHtml(d.departmentCode || 'DEPT')} · ${escapeHtml(d.myRoleInDepartment || 'Department Lead')}</div>
              <h2 class="profile-card-title">${escapeHtml(d.departmentName)}</h2>
              <p class="profile-item-sub" style="margin-top:0.25rem;">
                Department Head: <strong>${escapeHtml(d.departmentHeadName || 'Unassigned')}</strong> ·
                ${Number(d.memberCount || 0)} members · ${Number(d.teamCount || 0)} teams · ${Number(d.activeProjectsCount || 0)} projects
              </p>
            </div>
            <span class="profile-badge">${escapeHtml(fmtPct(d.completionRatePercent))}</span>
          </div>

          <h3 class="profile-section-subhead" style="margin:0.5rem 0 0.65rem;">Teams Under Department</h3>
          ${teamsHtml}

          <h3 class="profile-section-subhead" style="margin:1.15rem 0 0.65rem;">Recent Department Activity</h3>
          ${renderActivityRows(d.recentActivity, 'No recent department activity logged.')}
        </section>
      `;
    }).join('');

    container.innerHTML = `
      <section class="profile-card">
        <div class="profile-card-head">
          <div>
            <div class="profile-card-eyebrow">DEPARTMENT MANAGEMENT</div>
            <h2 class="profile-card-title">My Department Overview</h2>
          </div>
          <a class="profile-btn-primary" href="/workspace/departments" style="text-decoration:none;">Manage Departments ↗</a>
        </div>
        ${kpis}
      </section>
      ${deptBlocks}
    `;
  }

  function renderOrganization(container, data) {
    if (!container || !data) return;
    const leaders = Array.isArray(data.leadershipAssignments) ? data.leadershipAssignments : [];
    const leaderTable = leaders.length
      ? `
        <div class="profile-table-wrap">
          <table class="profile-table">
            <thead>
              <tr>
                <th>Level</th>
                <th>Unit</th>
                <th>Leader</th>
                <th>Role</th>
              </tr>
            </thead>
            <tbody>
              ${leaders.map((l) => `
                <tr>
                  <td><span class="profile-badge">${escapeHtml(l.level || 'Unit')}</span></td>
                  <td><strong>${escapeHtml(l.unitName || '—')}</strong></td>
                  <td>${escapeHtml(l.leaderName || 'Unassigned')}</td>
                  <td>${escapeHtml(l.roleLabel || 'Lead')}</td>
                </tr>
              `).join('')}
            </tbody>
          </table>
        </div>
      `
      : '<p class="profile-item-sub">No leadership assignments visible in your current scope.</p>';

    container.innerHTML = `
      <section class="profile-card">
        <div class="profile-card-head">
          <div>
            <div class="profile-card-eyebrow">${escapeHtml(data.scopeLabel || 'ORGANIZATION PERFORMANCE')}</div>
            <h2 class="profile-card-title">${escapeHtml(data.organizationName || 'Business Unit')} · Operational Control</h2>
          </div>
          ${data.canManageOrganization ? '<a class="profile-btn-primary" href="/pages/settings/settings.html" style="text-decoration:none;">Workspace Settings ↗</a>' : ''}
        </div>

        <div class="profile-kpi-grid" style="margin-bottom:1.15rem;">
          <div class="profile-kpi-card profile-kpi-card--accent">
            <div class="profile-kpi-label">Structure Scope</div>
            <div class="profile-kpi-num">${Number(data.departmentsCount || 0)} / ${Number(data.teamsCount || 0)}</div>
            <div class="profile-item-sub">Departments / Teams · ${Number(data.employeesCount || 0)} employees</div>
          </div>
          <div class="profile-kpi-card">
            <div class="profile-kpi-label">Projects Portfolio</div>
            <div class="profile-kpi-num">${Number(data.activeProjectsCount || 0)}</div>
            <div class="profile-item-sub">${Number(data.completedProjectsCount || 0)} completed</div>
          </div>
          <div class="profile-kpi-card">
            <div class="profile-kpi-label">Task Delivery</div>
            ${renderKpiPct(data.onTimeCompletionRate)}
            <div class="profile-item-sub">${Number(data.completedTasksCount || 0)} of ${Number(data.totalTasksCount || 0)} tasks done</div>
          </div>
          <div class="profile-kpi-card">
            <div class="profile-kpi-label">Pending Approvals</div>
            <div class="profile-kpi-num">${Number((data.pendingInvitationsCount || 0) + (data.pendingTimesheetsCount || 0))}</div>
            <div class="profile-item-sub">${Number(data.pendingInvitationsCount || 0)} invites · ${Number(data.pendingTimesheetsCount || 0)} timesheets</div>
          </div>
        </div>
      </section>

      <div class="profile-two-col">
        <section class="profile-card">
          <div class="profile-card-head">
            <div>
              <div class="profile-card-eyebrow">LEADERSHIP ROSTER</div>
              <h2 class="profile-card-title">Department &amp; Team Leads</h2>
            </div>
          </div>
          ${leaderTable}
        </section>

        <section class="profile-card">
          <div class="profile-card-head">
            <div>
              <div class="profile-card-eyebrow">WORKSPACE AUDIT FEED</div>
              <h2 class="profile-card-title">Recent Scoped Activity</h2>
            </div>
          </div>
          ${renderActivityRows(data.recentActivity, 'No recent activity in your scope.')}
        </section>
      </div>
    `;
  }

  function renderHr(container, data) {
    if (!container || !data) return;
    const employees = Array.isArray(data.employees) ? data.employees : [];
    const empTable = employees.length
      ? `
        <div class="profile-table-wrap">
          <table class="profile-table">
            <thead>
              <tr>
                <th>Employee</th>
                <th>ID</th>
                <th>Department</th>
                <th>Job Title</th>
                <th>Joined</th>
                <th>Status</th>
                <th>Profile</th>
              </tr>
            </thead>
            <tbody>
              ${employees.map((e) => `
                <tr>
                  <td><strong>${escapeHtml(e.fullName)}</strong></td>
                  <td>${escapeHtml(e.employeeCode || '—')}</td>
                  <td>${escapeHtml(e.departmentName || 'Unassigned')}</td>
                  <td>${escapeHtml(e.jobTitle || 'Employee')}</td>
                  <td>${escapeHtml(fmtDate(e.joiningDate))}</td>
                  <td><span class="profile-badge">${escapeHtml(e.status || 'ACTIVE')}</span></td>
                  <td><a class="profile-btn-secondary" style="padding:0.25rem 0.6rem;font-size:0.75rem;text-decoration:none;" href="/workspace/employees/${encodeURIComponent(e.employeeId)}">Open</a></td>
                </tr>
              `).join('')}
            </tbody>
          </table>
        </div>
      `
      : '<p class="profile-item-sub">No employee records found.</p>';

    container.innerHTML = `
      <section class="profile-card">
        <div class="profile-card-head">
          <div>
            <div class="profile-card-eyebrow">HR &amp; OPERATIONS SCOPE</div>
            <h2 class="profile-card-title">Workforce &amp; Attendance Summary</h2>
          </div>
          <a class="profile-btn-primary" href="/pages/workspace/employees/employees.html" style="text-decoration:none;">Employee Directory ↗</a>
        </div>

        <div class="profile-kpi-grid" style="margin-bottom:1.15rem;">
          <div class="profile-kpi-card profile-kpi-card--accent">
            <div class="profile-kpi-label">Active Employees</div>
            <div class="profile-kpi-num">${Number(data.activeEmployeesCount || 0)}</div>
            <div class="profile-item-sub">${Number(data.pendingInvitationsCount || 0)} pending invitations</div>
          </div>
          <div class="profile-kpi-card">
            <div class="profile-kpi-label">Present Today</div>
            <div class="profile-kpi-num">${Number(data.presentTodayCount || 0)}</div>
            <div class="profile-item-sub">${Number(data.onLeaveTodayCount || 0)} on leave today</div>
          </div>
          <div class="profile-kpi-card">
            <div class="profile-kpi-label">Suspended Accounts</div>
            <div class="profile-kpi-num">${Number(data.suspendedEmployeesCount || 0)}</div>
            <div class="profile-item-sub">Restricted access</div>
          </div>
          <div class="profile-kpi-card">
            <div class="profile-kpi-label">Deactivated Accounts</div>
            <div class="profile-kpi-num">${Number(data.deactivatedEmployeesCount || 0)}</div>
            <div class="profile-item-sub">Offboarded profiles</div>
          </div>
        </div>
      </section>

      <section class="profile-card">
        <div class="profile-card-head">
          <div>
            <div class="profile-card-eyebrow">AUTHORIZED EMPLOYEE DIRECTORY</div>
            <h2 class="profile-card-title">HR Lifecycle Records</h2>
          </div>
        </div>
        ${empTable}
      </section>

      <section class="profile-card">
        <div class="profile-card-head">
          <div>
            <div class="profile-card-eyebrow">ONBOARDING &amp; LIFECYCLE</div>
            <h2 class="profile-card-title">Recent HR Events</h2>
          </div>
        </div>
        ${renderActivityRows(data.recentLifecycleActivity, 'No recent HR lifecycle activity.')}
      </section>
    `;
  }

  global.RoleProfileSections = {
    renderTeam,
    renderDepartment,
    renderOrganization,
    renderHr
  };
})(window);
