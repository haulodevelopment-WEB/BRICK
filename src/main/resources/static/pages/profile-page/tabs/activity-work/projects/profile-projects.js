/**
 * Brick — My Profile Projects Sub-section (/pages/profile-page/components/profile-projects.js)
 */
(function (global) {
  'use strict';

  function render(container, projects) {
    if (!container) return;
    const isPersonal = String(document.documentElement.dataset.accountType || window.Auth?.getCurrentUser?.()?.accountType || '').toUpperCase() === 'PERSONAL';
    const list = projects || [];

    container.innerHTML = `
      <div class="profile-card-head">
        <div>
          <div class="profile-card-eyebrow">${isPersonal ? 'PERSONAL' : 'ASSIGNED &amp; OWNED'}</div>
          <h2 class="profile-card-title">Projects (${list.length})</h2>
        </div>
      </div>
      ${list.length ? `
        <div class="profile-table-wrap">
          <table class="profile-table">
            <thead>
              <tr>
                <th>Project</th>
                ${isPersonal ? '' : '<th>My Role</th><th>Owner</th><th>Team</th>'}
                <th>Status</th>
                <th>Progress</th>
                <th>Deadline</th>
              </tr>
            </thead>
            <tbody>
              ${list.map((p) => `
                <tr>
                  <td><a class="profile-item-title" href="/pages/projects/project-tabs/project-detail/project-detail.html?id=${encodeURIComponent(p.id)}">${escapeHtml(p.name)}</a></td>
                  ${isPersonal ? '' : `
                    <td><span class="profile-badge">${escapeHtml(p.role)}</span></td>
                    <td>${escapeHtml(p.ownerName || '—')}</td>
                    <td>${escapeHtml(p.teamName || 'General')}</td>
                  `}
                  <td>${escapeHtml(p.status)}</td>
                  <td>
                    <span class="profile-progress-track"><span class="profile-progress-fill" style="width:${Number(p.progress || 0)}%;"></span></span>
                    <span class="profile-item-sub" style="margin-left:0.35rem;">${Number(p.progress || 0)}%</span>
                  </td>
                  <td>${escapeHtml(p.dueDate || '—')}</td>
                </tr>
              `).join('')}
            </tbody>
          </table>
        </div>
      ` : '<p class="profile-item-sub">No projects yet.</p>'}
    `;
  }

  global.ProfileProjects = { render };
})(window);
