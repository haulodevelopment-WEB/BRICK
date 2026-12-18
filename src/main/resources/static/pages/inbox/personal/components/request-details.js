/**
 * Brick — Structured Personal Request Details Component (request-details.js)
 */
window.PersonalRequestDetails = (function () {
  'use strict';

  function escapeHtml(str) { return window.BrickUtils ? window.BrickUtils.esc(str) : String(str ?? ''); }

  const TRANSITION_LABELS = {
    ACCEPTED: { label: 'Accept Request', cls: 'primary', needsComment: false },
    IN_PROGRESS: { label: 'Start Work', cls: 'secondary', needsComment: false },
    SUBMITTED: { label: 'Submit Work', cls: 'lime', needsComment: false },
    COMPLETED: { label: 'Confirm Completed', cls: 'lime', needsComment: false },
    CHANGES_REQUESTED: { label: 'Request Changes', cls: 'warn', needsComment: true },
    REJECTED: { label: 'Decline', cls: 'danger', needsComment: true },
    CANCELLED: { label: 'Cancel Request', cls: 'secondary', needsComment: false }
  };

  function statusBadgeClass(status) {
    const s = String(status || 'PENDING').toUpperCase();
    if (s === 'COMPLETED') return 'req-status-completed';
    if (s === 'SUBMITTED' || s === 'ACCEPTED' || s === 'IN_PROGRESS') return 'req-status-active';
    if (s === 'OVERDUE' || s === 'REJECTED') return 'req-status-urgent';
    if (s === 'CHANGES_REQUESTED') return 'req-status-warn';
    return 'req-status-pending';
  }

  function renderRequests(requests) {
    if (!requests || requests.length === 0) return '';
    return requests.map(req => {
      const transitions = Array.isArray(req.availableTransitions) ? req.availableTransitions : [];
      const historyHtml = Array.isArray(req.history) && req.history.length > 0
        ? `<div class="personal-req-history">
            <div class="personal-req-section-label">STATUS HISTORY</div>
            ${req.history.map(h => `
              <div class="personal-req-history-row">
                <strong>${escapeHtml(h.actorName)}</strong>
                <span>&rarr; ${escapeHtml((h.newStatus || '').replace(/_/g, ' '))}</span>
                ${h.comment ? `<span class="personal-req-history-note">"${escapeHtml(h.comment)}"</span>` : ''}
                <span class="personal-req-history-time">${escapeHtml(h.timeAgo || '')}</span>
              </div>
            `).join('')}
          </div>`
        : '';

      const actionsHtml = transitions.length > 0
        ? `<div class="personal-req-actions">
            ${transitions.map(t => {
              const cfg = TRANSITION_LABELS[t] || { label: t.replace(/_/g, ' '), cls: 'secondary', needsComment: false };
              return `<button type="button"
                        class="personal-req-btn personal-req-btn--${cfg.cls}"
                        data-request-id="${escapeHtml(req.id)}"
                        data-target-status="${escapeHtml(t)}"
                        data-needs-comment="${cfg.needsComment ? 'true' : 'false'}">
                        ${escapeHtml(cfg.label)}
                      </button>`;
            }).join('')}
          </div>`
        : '';

      return `
        <div class="personal-request-card" data-request-card="${escapeHtml(req.id)}">
          <div class="personal-req-top">
            <div>
              <span class="personal-req-eyebrow">PERSONAL REQUEST</span>
              <h4 class="personal-req-title">${escapeHtml(req.title)}</h4>
            </div>
            <div class="personal-req-badges">
              <span class="personal-req-priority">${escapeHtml(req.priority || 'NORMAL')}</span>
              <span class="personal-req-status ${statusBadgeClass(req.status)}">${escapeHtml((req.status || 'PENDING').replace(/_/g, ' '))}</span>
            </div>
          </div>
          <p class="personal-req-desc">${escapeHtml(req.description || '')}</p>
          <div class="personal-req-meta-grid">
            <div>
              <span class="personal-req-meta-label">REQUESTED BY</span>
              <span class="personal-req-meta-val">${escapeHtml(req.requestedByName)}</span>
            </div>
            <div>
              <span class="personal-req-meta-label">ASSIGNED TO</span>
              <span class="personal-req-meta-val">${escapeHtml(req.assignedToName)}</span>
            </div>
            <div>
              <span class="personal-req-meta-label">DUE DATE</span>
              <span class="personal-req-meta-val ${req.status === 'OVERDUE' ? 'text-overdue' : ''}">${escapeHtml(req.dueDateStr || 'No deadline')}</span>
            </div>
            ${req.relatedEntityTitle ? `
              <div>
                <span class="personal-req-meta-label">RELATED ${(escapeHtml(req.relatedEntityType || 'RECORD')).toUpperCase()}</span>
                <a class="personal-req-meta-link" href="${escapeHtml(req.relatedEntityUrl || '#')}">${escapeHtml(req.relatedEntityTitle)} &rarr;</a>
              </div>
            ` : ''}
          </div>
          ${actionsHtml}
          ${historyHtml}
        </div>`;
    }).join('');
  }

  function bindHandlers(container, onUpdateStatus) {
    if (!container) return;
    container.querySelectorAll('[data-request-id][data-target-status]').forEach(btn => {
      btn.addEventListener('click', () => {
        const reqId = btn.getAttribute('data-request-id');
        const status = btn.getAttribute('data-target-status');
        const needsComment = btn.getAttribute('data-needs-comment') === 'true';
        let comment = '';
        if (needsComment) {
          comment = window.prompt(`Please enter notes/reason for ${status.replace(/_/g, ' ').toLowerCase()}:`) || '';
          if (!comment.trim()) return;
        } else if (status === 'SUBMITTED' || status === 'COMPLETED') {
          const note = window.prompt('Optional note (leave blank to skip):');
          if (note === null) return;
          comment = note.trim();
        }
        onUpdateStatus(reqId, status, comment);
      });
    });
  }

  return {
    renderRequests,
    bindHandlers
  };
})();
