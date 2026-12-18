(function () {
  'use strict';

  const esc = (s) => (window.BrickUtils ? window.BrickUtils.esc(s) : String(s ?? ''));

  function formatDate(iso) {
    if (!iso) return '—';
    const d = new Date(iso);
    if (Number.isNaN(d.getTime())) return '—';
    return d.toLocaleDateString('en-GB', { day: '2-digit', month: 'short', year: 'numeric' });
  }

  function onboardingBadge(status) {
    switch ((status || '').toUpperCase()) {
      case 'PASSWORD_PENDING':
        return { label: 'Password Pending', cls: 'inv-status--invited' };
      case 'PROFILE_PENDING':
        return { label: 'Profile Pending', cls: 'inv-status--pending_verification' };
      case 'COMPLETED':
        return { label: 'Completed', cls: 'inv-status--accepted' };
      default:
        return { label: status || 'Pending', cls: 'inv-status--invited' };
    }
  }

  function initials(name) {
    const parts = String(name || 'E').trim().split(/\s+/).filter(Boolean);
    if (parts.length >= 2) return (parts[0][0] + parts[parts.length - 1][0]).toUpperCase();
    return parts[0].slice(0, 2).toUpperCase();
  }

  function cardThemeForRole(roleLabel) {
    const r = String(roleLabel || '').toLowerCase();
    if (r.includes('owner')) return 'lavender';
    if (r.includes('admin')) return 'rose';
    if (r.includes('department') || r.includes('head')) return 'peach';
    if (r.includes('lead')) return 'blue';
    return 'green';
  }

  window.InvitationTable = {
    render(mountEl, items, viewMode) {
      if (!mountEl) return;
      mountEl.classList.toggle('inv-content-card--cards', viewMode === 'CARDS');
      if (!items || items.length === 0) {
        mountEl.classList.remove('inv-content-card--cards');
        mountEl.innerHTML = `<div class="inv-empty-state"><strong>No employees found</strong><p style="margin:0.35rem 0 0;">Adjust your filters or click + Create Employee to add a new employee.</p></div>`;
        return;
      }

      if (viewMode === 'CARDS') {
        mountEl.innerHTML = `
          <div class="org-cards-grid">
            ${items.map((item) => {
              const theme = cardThemeForRole(item.roleLabel);
              const badge = onboardingBadge(item.onboardingStatus);
              const name = item.fullName || item.email || 'Employee';
              const profileUrl = `/workspace/employees/${encodeURIComponent(item.employeeId)}`;
              const deptText = item.departmentName || 'Unassigned';
              const teamText = item.teamName || 'No team';
              const subText = `${deptText}${item.teamName ? ` · ${item.teamName}` : ''} · ${item.roleLabel || 'Employee'}`;
              const descText = `${item.jobTitle || 'Workspace Member'} — ${item.email || ''}`;
              return `
                <article class="org-dir-card org-dir-card--${theme}" onclick="window.location.href='${profileUrl}'" style="cursor:pointer;">
                  <div>
                    <div class="org-dir-card-top">
                      <div class="org-dir-card-icon" style="font-weight:800;font-size:0.85rem;color:#171717;">${esc(initials(name))}</div>
                      <div class="org-dir-card-header-info">
                        <h3 class="org-dir-card-title">${esc(name)}</h3>
                        <p class="org-dir-card-sub">${esc(subText)}</p>
                      </div>
                    </div>
                    <p class="org-dir-card-desc">${esc(descText)}</p>
                    <div class="org-dir-card-badges">
                      <span class="org-meta-badge ${badge.cls}">${esc(badge.label)}</span>
                      <span class="org-meta-badge">${esc(item.accountStatus || 'ACTIVE')}</span>
                      <span class="org-meta-badge">${esc(deptText)}</span>
                      <span class="org-meta-badge">${esc(teamText)}</span>
                    </div>
                  </div>
                  <div class="org-dir-card-bottom">
                    <div class="org-dir-card-stats">Joined ${formatDate(item.joiningDate)}</div>
                    <div class="org-dir-card-actions">
                      <a href="${profileUrl}" class="org-dir-card-arrow" title="Open employee profile" onclick="event.stopPropagation();">Open profile &rarr;</a>
                    </div>
                  </div>
                </article>
              `;
            }).join('')}
          </div>
        `;
        return;
      }

      mountEl.innerHTML = `
        <div class="inv-table-wrap">
          <table class="inv-table">
            <thead>
              <tr>
                <th>Employee / Email</th>
                <th>Job Title</th>
                <th>Department</th>
                <th>Team</th>
                <th>Role</th>
                <th>Joined On</th>
                <th>Onboarding</th>
                <th>Account Status</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>
              ${items.map(item => {
                const badge = onboardingBadge(item.onboardingStatus);
                return `
                  <tr>
                    <td>
                      <strong>${esc(item.fullName || item.email)}</strong>
                      <div style="font-size:0.76rem;color:#6B6B66;">${esc(item.email)}</div>
                    </td>
                    <td>${esc(item.jobTitle || '—')}</td>
                    <td>${esc(item.departmentName || 'Unassigned')}</td>
                    <td>${esc(item.teamName || '—')}</td>
                    <td>${esc(item.roleLabel || 'Employee')}</td>
                    <td>${formatDate(item.joiningDate)}</td>
                    <td><span class="inv-status-badge ${badge.cls}">${esc(badge.label)}</span></td>
                    <td>${esc(item.accountStatus || 'ACTIVE')}</td>
                    <td>
                      <a href="/workspace/employees/${encodeURIComponent(item.employeeId)}" class="inv-mini-btn" style="text-decoration:none;">View Profile</a>
                    </td>
                  </tr>
                `;
              }).join('')}
            </tbody>
          </table>
        </div>
      `;
    }
  };
})();
