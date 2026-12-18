/**
 * Brick — Activity Timeline & Documents Component (/pages/profile-page/components/activity-timeline.js)
 */
(function (global) {
  'use strict';

  let timelineExpanded = false;
  let lastRenderedRange = null;

  function formatDateLabel(ts) {
    if (!ts) return '—';
    const d = new Date(ts);
    if (Number.isNaN(d.getTime())) return '—';
    const today = new Date();
    const yesterday = new Date(Date.now() - 86400000);
    if (d.toDateString() === today.toDateString()) return `Today · ${d.toLocaleTimeString('en-GB', { hour: '2-digit', minute: '2-digit' })}`;
    if (d.toDateString() === yesterday.toDateString()) return `Yesterday · ${d.toLocaleTimeString('en-GB', { hour: '2-digit', minute: '2-digit' })}`;
    return d.toLocaleDateString('en-GB', { day: '2-digit', month: 'short', year: 'numeric' });
  }

  function renderDocuments(container, docsData) {
    if (!container) return;
    const docs = docsData || { uploaded: [], sharedWithMe: [], recentlyAccessed: [] };
    const sections = [
      { title: `Uploaded / Authored (${docs.uploaded?.length || 0})`, rows: docs.uploaded || [] },
      { title: `Shared With Me (${docs.sharedWithMe?.length || 0})`, rows: docs.sharedWithMe || [] },
      { title: `Recently Accessed (${docs.recentlyAccessed?.length || 0})`, rows: docs.recentlyAccessed || [] }
    ];

    container.innerHTML = `
      <div class="profile-card-head">
        <div>
          <div class="profile-card-eyebrow">PERMITTED WORKSPACE FILES</div>
          <h2 class="profile-card-title">Documents</h2>
        </div>
      </div>
      <div class="profile-two-col" style="margin-bottom:0;">
        ${sections.slice(0, 2).map((sec) => `
          <div>
            <div class="profile-strip-label" style="margin-bottom:0.5rem;">${escapeHtml(sec.title)}</div>
            ${sec.rows.length ? `
              <div class="profile-list-stack">
                ${sec.rows.slice(0, 6).map((d) => `
                  <div class="profile-list-item">
                    <div>
                      <div class="profile-item-title">${escapeHtml(d.title)}</div>
                      <div class="profile-item-sub">${escapeHtml(d.projectName || 'Workspace')} · ${escapeHtml(d.authorName || '')} · ${escapeHtml(d.category || 'Doc')}</div>
                    </div>
                    ${d.fileUrl ? `<a class="profile-btn-secondary" href="${escapeHtml(d.fileUrl)}" target="_blank" rel="noopener noreferrer" style="text-decoration:none;">Open ↗</a>` : ''}
                  </div>
                `).join('')}
              </div>
            ` : '<p class="profile-item-sub">No documents in this category.</p>'}
          </div>
        `).join('')}
      </div>
    `;
  }

  function renderTimeline(container, events, dateRange, onRangeChange) {
    if (!container) return;
    const items = events || [];
    if (lastRenderedRange !== dateRange) {
      timelineExpanded = false;
      lastRenderedRange = dateRange;
    }
    const visibleItems = timelineExpanded ? items : items.slice(0, 3);
    const remaining = items.length - 3;
    const ranges = [
      { key: 'ALL', label: 'All Time' },
      { key: 'today', label: 'Today' },
      { key: '7d', label: 'Last 7 Days' },
      { key: '30d', label: 'Last 30 Days' }
    ];

    container.innerHTML = `
      <div class="profile-card-head">
        <div>
          <div class="profile-card-eyebrow">DATE-FILTERED HISTORY</div>
          <h2 class="profile-card-title">Activity Timeline</h2>
        </div>
        <div class="profile-filter-bar">
          ${ranges.map((r) => `
            <button type="button" class="profile-filter-pill ${dateRange === r.key ? 'active' : ''}" data-act-range="${r.key}">${escapeHtml(r.label)}</button>
          `).join('')}
        </div>
      </div>
      ${items.length ? `
        <div class="profile-table-wrap">
          <table class="profile-table">
            <thead>
              <tr>
                <th style="width:180px;">Date</th>
                <th>Activity</th>
                <th style="width:160px;">Project / Context</th>
              </tr>
            </thead>
            <tbody>
              ${visibleItems.map((ev) => `
                <tr>
                  <td>${escapeHtml(formatDateLabel(ev.timestamp))}</td>
                  <td>
                    <a class="profile-item-title" href="${escapeHtml(ev.url || '/pages/activity/activity.html')}">${escapeHtml(ev.title)}</a>
                    ${ev.description ? `<div class="profile-item-sub">${escapeHtml(ev.description)}</div>` : ''}
                  </td>
                  <td><span class="profile-badge">${escapeHtml(ev.projectName || ev.category || 'Workspace')}</span></td>
                </tr>
              `).join('')}
            </tbody>
          </table>
        </div>
        ${items.length > 3 ? `
          <div style="margin-top:0.75rem; display:flex; justify-content:flex-start;">
            <button type="button" class="profile-filter-pill" id="btn-timeline-readmore">
              ${timelineExpanded ? 'Show less' : `Read more (${remaining} more)...`}
            </button>
          </div>
        ` : ''}
      ` : '<p class="profile-item-sub">No permitted activity found for the selected time window.</p>'}
    `;

    container.querySelectorAll('[data-act-range]').forEach((btn) => {
      btn.addEventListener('click', () => {
        timelineExpanded = false;
        onRangeChange?.(btn.dataset.actRange);
      });
    });

    container.querySelector('#btn-timeline-readmore')?.addEventListener('click', () => {
      timelineExpanded = !timelineExpanded;
      renderTimeline(container, events, dateRange, onRangeChange);
    });
  }

  global.ActivityTimeline = { renderDocuments, renderTimeline };
})(window);
