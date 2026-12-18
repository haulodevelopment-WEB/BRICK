/**
 * Brick — My Profile Tasks Sub-section (/pages/profile-page/components/profile-tasks.js)
 */
(function (global) {
  'use strict';

  function render(container, tasksData, activeFilter, onFilterChange) {
    if (!container) return;
    const data = tasksData || { totalAssigned: 0, completed: 0, inProgress: 0, overdue: 0, awaitingReview: 0, items: [] };
    const items = data.items || [];
    const filters = [
      { key: 'ALL', label: `All (${data.totalAssigned})` },
      { key: 'IN_PROGRESS', label: `In Progress (${data.inProgress})` },
      { key: 'IN_REVIEW', label: `Awaiting Review (${data.awaitingReview})` },
      { key: 'OVERDUE', label: `Overdue (${data.overdue})` },
      { key: 'COMPLETED', label: `Completed (${data.completed})` }
    ];

    container.innerHTML = `
      <div class="profile-card-head">
        <div>
          <div class="profile-card-eyebrow">ASSIGNED TASKS</div>
          <h2 class="profile-card-title">Tasks Summary</h2>
        </div>
        <div class="profile-filter-bar">
          ${filters.map((f) => `
            <button type="button" class="profile-filter-pill ${activeFilter === f.key ? 'active' : ''}" data-task-filter="${f.key}">${escapeHtml(f.label)}</button>
          `).join('')}
        </div>
      </div>
      ${items.length ? `
        <div class="profile-list-stack">
          ${items.map((t) => `
            <div class="profile-list-item">
              <div>
                <a class="profile-item-title" href="${t.projectId ? `/pages/projects/project-tabs/project-detail/project-detail.html?id=${encodeURIComponent(t.projectId)}` : '/pages/dashboard/dashboard.html'}">${escapeHtml(t.title)}</a>
                <div class="profile-item-sub">${escapeHtml(t.projectName || 'Task')} · Priority: ${escapeHtml(t.priority)} · Due: ${escapeHtml(t.dueDate || '—')}</div>
              </div>
              <div style="display:flex; gap:0.45rem; align-items:center;">
                ${t.overdue ? '<span class="profile-badge profile-badge--danger">Overdue</span>' : ''}
                <span class="profile-badge">${escapeHtml(t.status)}</span>
              </div>
            </div>
          `).join('')}
        </div>
      ` : '<p class="profile-item-sub">No tasks match the selected filter.</p>'}
    `;

    container.querySelectorAll('[data-task-filter]').forEach((btn) => {
      btn.addEventListener('click', () => onFilterChange?.(btn.dataset.taskFilter));
    });
  }

  global.ProfileTasks = { render };
})(window);
