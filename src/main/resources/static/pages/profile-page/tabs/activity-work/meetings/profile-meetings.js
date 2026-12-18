/**
 * Brick — My Profile Meetings Sub-section (/pages/profile-page/components/profile-meetings.js)
 */
(function (global) {
  'use strict';

  function render(container, meetingsData, activeFilter, onFilterChange) {
    if (!container) return;
    const data = meetingsData || { upcoming: 0, organized: 0, attended: 0, pendingInvitations: 0, rejectedInvitations: 0, items: [] };
    const items = data.items || [];
    const filters = [
      { key: 'ALL', label: 'All' },
      { key: 'UPCOMING', label: `Upcoming (${data.upcoming})` },
      { key: 'ORGANIZED', label: `Organized (${data.organized})` },
      { key: 'ATTENDED', label: `Attended (${data.attended})` },
      { key: 'PENDING', label: `Pending (${data.pendingInvitations})` },
      { key: 'REJECTED', label: `Rejected (${data.rejectedInvitations})` }
    ];

    container.innerHTML = `
      <div class="profile-card-head">
        <div>
          <div class="profile-card-eyebrow">CALENDAR &amp; INVITATIONS</div>
          <h2 class="profile-card-title">Meetings</h2>
        </div>
        <div class="profile-filter-bar">
          ${filters.map((f) => `
            <button type="button" class="profile-filter-pill ${activeFilter === f.key ? 'active' : ''}" data-meeting-filter="${f.key}">${escapeHtml(f.label)}</button>
          `).join('')}
        </div>
      </div>
      ${items.length ? `
        <div class="profile-list-stack">
          ${items.map((m) => `
            <div class="profile-list-item">
              <div>
                <a class="profile-item-title" href="/pages/calendar/meeting-detail/meeting-detail.html?id=${encodeURIComponent(m.id)}">${escapeHtml(m.title)}</a>
                <div class="profile-item-sub">${escapeHtml(m.meetingDate || '')} · ${escapeHtml(m.startTime || '')}–${escapeHtml(m.endTime || '')} · Organizer: ${escapeHtml(m.organizerName)}</div>
              </div>
              <div style="display:flex; gap:0.45rem; align-items:center;">
                <span class="profile-badge">${escapeHtml(m.myRole)}</span>
                <span class="profile-badge ${m.myResponseStatus === 'PENDING' ? 'profile-badge--warn' : m.myResponseStatus === 'REJECTED' ? 'profile-badge--danger' : 'profile-badge--success'}">${escapeHtml(m.myResponseStatus)}</span>
              </div>
            </div>
          `).join('')}
        </div>
      ` : '<p class="profile-item-sub">No meetings match the selected filter.</p>'}
    `;

    container.querySelectorAll('[data-meeting-filter]').forEach((btn) => {
      btn.addEventListener('click', () => onFilterChange?.(btn.dataset.meetingFilter));
    });
  }

  global.ProfileMeetings = { render };
})(window);
