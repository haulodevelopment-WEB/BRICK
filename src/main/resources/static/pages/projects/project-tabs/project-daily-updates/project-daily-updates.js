/**
 * BRICK — Project Detail "Daily Updates" Tab Component
 */
(function (window) {
  'use strict';

  let currentProjectId = null;
  let currentContainer = null;
  let currentOverview = null;
  let cachedTemplateHtml = null;
  let activeSubView = 'updates'; // 'updates' | 'blockers'
  let activeFilter = 'ALL'; // ALL | AWAITING_REVIEW | NEEDS_CLARIFICATION | BLOCKED
  let viewMode = 'cards'; // 'cards' | 'table'
  let filterDate = '';

  async function ensureTemplateLoaded() {
    if (cachedTemplateHtml) return cachedTemplateHtml;
    const res = await fetch(`/pages/projects/project-tabs/project-daily-updates/project-daily-updates.html?t=${Date.now()}`);
    if (!res.ok) throw new Error(`Template HTTP ${res.status}`);
    cachedTemplateHtml = await res.text();
    return cachedTemplateHtml;
  }

  function esc(str) { return window.BrickUtils ? window.BrickUtils.esc(str) : String(str ?? ''); }

  function toast(msg) {
    if (typeof window.showToast === 'function') {
      window.showToast(msg);
    } else {
      console.log('[ProjectDailyUpdates]', msg);
    }
  }

  function openNoteModal({
    eyebrow = 'DAILY UPDATE REVIEW',
    title = 'Add a note',
    subtitle = '',
    label = 'Note',
    placeholder = 'Write a note...',
    confirmText = 'Confirm',
    required = false
  } = {}) {
    return new Promise((resolve) => {
      const existing = document.getElementById('pdu-note-modal-backdrop');
      if (existing) existing.remove();

      const backdrop = document.createElement('div');
      backdrop.id = 'pdu-note-modal-backdrop';
      backdrop.style.cssText = [
        'position:fixed', 'inset:0', 'z-index:10050',
        'background:rgba(17,17,17,0.45)', 'backdrop-filter:blur(4px)',
        'display:flex', 'align-items:center', 'justify-content:center',
        'padding:1rem'
      ].join(';');

      backdrop.innerHTML = `
        <div role="dialog" aria-modal="true" aria-labelledby="pdu-modal-title"
          style="width:100%;max-width:460px;background:#faf9f6;border:1px solid #e6e4de;border-radius:16px;box-shadow:0 24px 48px rgba(0,0,0,0.18);overflow:hidden;font-family:inherit;">
          <div style="padding:1.25rem 1.4rem 0.9rem;border-bottom:1px solid #eceae3;display:flex;align-items:flex-start;justify-content:space-between;gap:1rem;">
            <div>
              <div style="font-size:0.68rem;font-weight:700;letter-spacing:0.08em;text-transform:uppercase;color:#73716b;margin-bottom:0.25rem;">${esc(eyebrow)}</div>
              <h3 id="pdu-modal-title" style="margin:0;font-size:1.1rem;font-weight:700;color:#141414;">${esc(title)}</h3>
              ${subtitle ? `<p style="margin:0.3rem 0 0;font-size:0.82rem;color:#5c5a54;">${esc(subtitle)}</p>` : ''}
            </div>
            <button type="button" id="pdu-modal-close" aria-label="Close"
              style="background:none;border:none;font-size:1.25rem;line-height:1;color:#73716b;cursor:pointer;padding:0.2rem 0.35rem;">&times;</button>
          </div>
          <div style="padding:1.1rem 1.4rem;">
            <label for="pdu-modal-input" style="display:block;font-size:0.75rem;font-weight:600;color:#3c3b37;margin-bottom:0.45rem;">
              ${esc(label)}${required ? ' <span style="color:#b91c1c;">*</span>' : ' <span style="color:#73716b;font-weight:400;">(optional)</span>'}
            </label>
            <textarea id="pdu-modal-input" rows="3" placeholder="${esc(placeholder)}"
              style="width:100%;box-sizing:border-box;padding:0.65rem 0.8rem;border:1px solid #d6d3cb;border-radius:10px;background:#ffffff;color:#141414;font-family:inherit;font-size:0.875rem;resize:vertical;outline:none;"></textarea>
            <div id="pdu-modal-error" style="display:none;margin-top:0.4rem;font-size:0.78rem;color:#b91c1c;font-weight:500;"></div>
          </div>
          <div style="padding:0.9rem 1.4rem 1.2rem;display:flex;justify-content:flex-end;gap:0.6rem;border-top:1px solid #eceae3;background:#f4f2ec;">
            <button type="button" id="pdu-modal-cancel"
              style="padding:0.55rem 1rem;border:1px solid #d6d3cb;border-radius:999px;background:#ffffff;color:#141414;font-size:0.82rem;font-weight:600;cursor:pointer;">Cancel</button>
            <button type="button" id="pdu-modal-confirm"
              style="padding:0.55rem 1.15rem;border:none;border-radius:999px;background:#141414;color:#ffffff;font-size:0.82rem;font-weight:600;cursor:pointer;">${esc(confirmText)}</button>
          </div>
        </div>
      `;

      document.body.appendChild(backdrop);

      const input = backdrop.querySelector('#pdu-modal-input');
      const errEl = backdrop.querySelector('#pdu-modal-error');
      const cleanup = (val) => {
        document.removeEventListener('keydown', onKeyDown);
        backdrop.remove();
        resolve(val);
      };
      const onKeyDown = (e) => {
        if (e.key === 'Escape') cleanup(null);
      };
      document.addEventListener('keydown', onKeyDown);

      backdrop.addEventListener('click', (e) => {
        if (e.target === backdrop) cleanup(null);
      });
      backdrop.querySelector('#pdu-modal-close').addEventListener('click', () => cleanup(null));
      backdrop.querySelector('#pdu-modal-cancel').addEventListener('click', () => cleanup(null));
      backdrop.querySelector('#pdu-modal-confirm').addEventListener('click', () => {
        const val = (input.value || '').trim();
        if (required && !val) {
          errEl.textContent = 'Please enter a comment before continuing.';
          errEl.style.display = 'block';
          input.focus();
          return;
        }
        cleanup(val);
      });

      setTimeout(() => input && input.focus(), 20);
    });
  }

  function statusBadge(status, isLate) {
    const cls = `du-status-pill du-status-${String(status || 'NOT_STARTED').toLowerCase().replace(/_/g, '-')}`;
    const labelMap = {
      NOT_STARTED: 'Not Started',
      DRAFT: 'Draft',
      PENDING_SUBMISSION: 'Pending Submission',
      SUBMITTED: 'Submitted',
      REVIEWED: 'Reviewed',
      NEEDS_CLARIFICATION: 'Needs Clarification',
      RESUBMITTED: 'Resubmitted',
      LATE: 'Late',
      MISSED: 'Missed'
    };
    return `<span class="${cls}">${esc(labelMap[status] || status)}</span>${isLate && status !== 'LATE' ? '<span class="du-status-pill du-status-late" style="margin-left:0.35rem;">Late</span>' : ''}`;
  }

  async function fetchOverview() {
    if (!currentProjectId) return null;
    const params = new URLSearchParams();
    if (filterDate) params.set('date', filterDate);
    if (activeFilter && activeFilter !== 'ALL') params.set('status', activeFilter);
    const res = await fetch(`/api/projects/${encodeURIComponent(currentProjectId)}/daily-updates?${params.toString()}`);
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    currentOverview = await res.json();
    return currentOverview;
  }

  function render() {
    if (!currentContainer || !currentOverview || !cachedTemplateHtml) return;
    const o = currentOverview;
    const del = o.deliverySummary || {};
    const updates = o.updates || [];
    const blockers = o.allBlockers || [];
    const riskCls = 'pdu-risk-' + String(del.deadlineRisk || 'ON_TRACK').toLowerCase();

    currentContainer.innerHTML = cachedTemplateHtml;

    const addBtn = currentContainer.querySelector('#pdu-add-update-btn');
    if (addBtn) addBtn.style.display = o.canSubmitUpdate ? '' : 'none';

    const setText = (id, text) => {
      const el = currentContainer.querySelector('#' + id);
      if (el) el.textContent = text;
    };

    setText('pdu-kpi-submitted', `${o.submittedTodayCount || 0} / ${o.expectedSubmitters || 0}`);
    setText('pdu-kpi-submitted-sub', `${o.lateTodayCount || 0} late today`);
    setText('pdu-kpi-awaiting', `${o.awaitingReviewCount || 0}`);
    setText('pdu-kpi-awaiting-sub', `${o.needsClarificationCount || 0} clarification requested`);
    setText('pdu-kpi-blockers', `${del.unresolvedBlockersCount || 0}`);
    setText('pdu-kpi-blockers-sub', `${del.criticalBlockersCount || 0} critical escalated`);
    setText('pdu-kpi-progress', `${del.weightedTaskProgress || 0}%`);
    setText('pdu-kpi-progress-sub', `${del.tasksCompletedToday || 0} task(s) completed today`);

    const filterTabsEl = currentContainer.querySelector('#pdu-filter-tabs');
    if (filterTabsEl) {
      filterTabsEl.innerHTML = `
        <button type="button" class="pdu-filter-btn ${activeSubView === 'updates' && activeFilter === 'ALL' ? 'active' : ''}" onclick="window.ProjectDailyUpdates.setFilter('updates', 'ALL')">All Updates</button>
        <button type="button" class="pdu-filter-btn ${activeSubView === 'updates' && activeFilter === 'AWAITING_REVIEW' ? 'active' : ''}" onclick="window.ProjectDailyUpdates.setFilter('updates', 'AWAITING_REVIEW')">Awaiting Review (${o.awaitingReviewCount || 0})</button>
        <button type="button" class="pdu-filter-btn ${activeSubView === 'updates' && activeFilter === 'NEEDS_CLARIFICATION' ? 'active' : ''}" onclick="window.ProjectDailyUpdates.setFilter('updates', 'NEEDS_CLARIFICATION')">Clarification (${o.needsClarificationCount || 0})</button>
        <button type="button" class="pdu-filter-btn ${activeSubView === 'updates' && activeFilter === 'BLOCKED' ? 'active' : ''}" onclick="window.ProjectDailyUpdates.setFilter('updates', 'BLOCKED')">With Blockers</button>
        <button type="button" class="pdu-filter-btn ${activeSubView === 'blockers' ? 'active' : ''}" onclick="window.ProjectDailyUpdates.setFilter('blockers', 'ALL')">Project Blockers (${(o.openBlockers || []).length} open)</button>
      `;
    }

    const dateInput = currentContainer.querySelector('#pdu-date-filter');
    if (dateInput) dateInput.value = filterDate || '';
    const clearBtn = currentContainer.querySelector('#pdu-date-clear-btn');
    if (clearBtn) clearBtn.style.display = filterDate ? '' : 'none';

    currentContainer.querySelectorAll('.pdu-view-btn').forEach(btn => {
      const isActive = (btn.getAttribute('data-view') || 'cards') === viewMode;
      btn.classList.toggle('active', isActive);
      btn.setAttribute('aria-pressed', isActive ? 'true' : 'false');
    });

    const feedEl = currentContainer.querySelector('#pdu-feed-container');
    if (feedEl) {
      feedEl.innerHTML = activeSubView === 'blockers'
        ? renderBlockersFeed(blockers)
        : renderUpdatesFeed(updates);
    }

    const riskPill = currentContainer.querySelector('#pdu-risk-pill');
    if (riskPill) {
      riskPill.className = `pdu-risk-pill ${riskCls}`;
      riskPill.textContent = String(del.deadlineRisk || 'ON_TRACK').replace('_', ' ');
    }
    setText('pdu-due-summary', del.projectDueDate
      ? `Due ${del.projectDueDate}${del.daysRemaining != null ? ` (${del.daysRemaining}d left)` : ''}`
      : 'No project deadline set');
    setText('pdu-completed-today', `${del.tasksCompletedToday || 0}`);
    setText('pdu-in-progress', `${del.tasksInProgress || 0}`);
    setText('pdu-open-remaining', `${del.openTasksRemaining || 0}`);
    setText('pdu-overdue-tasks', `${del.overdueTasks || 0}`);
    setText('pdu-milestones-progress', `${del.milestonesCompleted || 0} / ${del.milestonesTotal || 0}`);
    setText('pdu-reporting-cutoff', `${o.policy?.submissionDeadlineTime || '17:30'}`);
  }

  function getUpdateTimestamp(u) {
    const raw = u.resubmittedAt || u.submittedAt || u.reviewedAt || u.updatedAt || u.createdAt || u.updateDate;
    const parsed = raw ? Date.parse(raw) : 0;
    return Number.isNaN(parsed) ? 0 : parsed;
  }

  function formatRelativeWait(isoStr) {
    if (!isoStr) return '';
    const ts = Date.parse(isoStr);
    if (Number.isNaN(ts)) return '';
    const diffMins = Math.max(0, Math.floor((Date.now() - ts) / 60000));
    if (diffMins < 60) return `${diffMins}m waiting`;
    const diffHours = Math.floor(diffMins / 60);
    if (diffHours < 24) return `${diffHours}h waiting`;
    const diffDays = Math.floor(diffHours / 24);
    return `${diffDays}d waiting`;
  }

  function formatReviewTime(isoStr) {
    if (!isoStr) return '';
    const d = new Date(isoStr);
    if (Number.isNaN(d.getTime())) return '';
    return d.toLocaleString([], { day: '2-digit', month: 'short', hour: '2-digit', minute: '2-digit' });
  }

  function isWaitingReview(u) {
    return ['SUBMITTED', 'RESUBMITTED', 'LATE', 'NEEDS_CLARIFICATION'].includes(String(u.status || '').toUpperCase());
  }

  function renderUpdateCard(u) {
    const completedTasks = (u.linkedTasks || []).filter(t => t.relationType === 'COMPLETED');
    const inProgressTasks = (u.linkedTasks || []).filter(t => t.relationType === 'IN_PROGRESS');
    const openBlockers = (u.blockerItems || []);
    const waiting = isWaitingReview(u);
    const isRead = Boolean(u.acknowledgedAt);
    const reviewTimeMeta = u.status === 'REVIEWED' && u.reviewedAt
      ? `Reviewed ${u.reviewerName ? `by ${esc(u.reviewerName)} · ` : ''}${esc(formatReviewTime(u.reviewedAt))}`
      : (isRead
          ? `Read ${u.reviewerName ? `by ${esc(u.reviewerName)} · ` : ''}${esc(formatReviewTime(u.acknowledgedAt))}`
          : (waiting ? formatRelativeWait(u.resubmittedAt || u.submittedAt) : ''));

    return `
      <article class="pdu-card">
        <div class="pdu-card-head">
          <div class="pdu-author-wrap">
            <span class="pdu-avatar">${esc(u.authorInitials)}</span>
            <div>
              <div class="pdu-author-name">${esc(u.authorName)}</div>
              <div class="pdu-author-meta">${esc(u.authorJobTitle || 'Member')} · ${esc(u.formattedDate || u.updateDate)} · ${esc(u.formattedTime || '')} · Rev ${u.revisionNumber || 1}${reviewTimeMeta ? ` · <strong>${reviewTimeMeta}</strong>` : ''}</div>
            </div>
          </div>
          <div style="display:flex;align-items:center;gap:0.4rem;flex-wrap:wrap;">
            ${isRead && u.status !== 'REVIEWED' ? `<span class="pdu-read-pill">Read</span>` : ''}
            ${(u.commentsCount || 0) > 0 ? `<span class="pdu-comment-count-pill">${u.commentsCount} ${u.commentsCount === 1 ? 'comment' : 'comments'}</span>` : ''}
            ${statusBadge(u.status, u.late)}
          </div>
        </div>

        <div class="pdu-section-grid">
          <div class="pdu-block-box">
            <strong>Completed</strong>
            ${completedTasks.length > 0 ? `<div style="margin-bottom:0.3rem;">${completedTasks.map(t => `<span class="du-task-code" style="margin-right:0.25rem;">${esc(t.taskCode)}</span> ${esc(t.taskTitle)}`).join('<br>')}</div>` : ''}
            <div>${esc(u.completedSummary || u.workCompleted || 'No completed summary')}</div>
            ${u.otherWorkCompleted ? `<div style="margin-top:0.3rem; color:#5C574F;">Other: ${esc(u.otherWorkCompleted)}</div>` : ''}
          </div>
          <div class="pdu-block-box">
            <strong>In Progress &amp; Next Plan</strong>
            ${inProgressTasks.length > 0 ? `<div style="margin-bottom:0.3rem;">${inProgressTasks.map(t => `<span class="du-task-code">${esc(t.taskCode)}</span> ${esc(t.taskTitle)}`).join('<br>')}</div>` : ''}
            <div>${esc(u.progressSummary || '—')}</div>
            ${u.tomorrowPlan ? `<div style="margin-top:0.35rem; color:#3F3B34;"><em>Next:</em> ${esc(u.tomorrowPlan)}</div>` : ''}
          </div>
        </div>

        ${openBlockers.length > 0 ? openBlockers.map(b => `
          <div class="pdu-blocker-alert">
            <strong>[${esc(b.severity)}] ${esc(b.title)} — ${esc(b.status)}</strong>
            <div>${esc(b.description)}</div>
            ${b.assistanceNeeded ? `<div style="margin-top:0.2rem;">Assistance: ${esc(b.assistanceNeeded)}</div>` : ''}
          </div>
        `).join('') : ''}

        <div class="pdu-card-actions">
          <button type="button" class="du-btn-ghost" onclick="window.ProjectDailyUpdates.openDetailModal('${esc(u.id)}')">View details &amp; reply</button>
          ${u.canEdit ? `<button type="button" class="du-btn-draft" onclick="window.ProjectDailyUpdates.openEditModal('${esc(u.id)}')">${u.canResubmit ? 'Edit &amp; Resubmit' : 'Edit update'}</button>` : ''}
          ${u.canReview && !u.acknowledgedAt && u.status !== 'REVIEWED' ? `
            <button type="button" class="du-btn-ghost" onclick="window.ProjectDailyUpdates.markAsRead('${esc(u.id)}')">Mark as Read</button>
          ` : ''}
          ${u.canReview ? `
            <button type="button" class="du-btn-dark" onclick="window.ProjectDailyUpdates.openDetailModal('${esc(u.id)}', { reviewMode: true })">Review</button>
          ` : ''}
        </div>
      </article>
    `;
  }

  function renderUpdateTableRow(u) {
    const waiting = isWaitingReview(u);
    const reviewTimeMeta = u.status === 'REVIEWED' && u.reviewedAt
      ? `Reviewed ${u.reviewerName ? `by ${esc(u.reviewerName)} · ` : ''}${esc(formatReviewTime(u.reviewedAt))}`
      : (waiting ? formatRelativeWait(u.resubmittedAt || u.submittedAt) : '');
    const openBlockers = (u.blockerItems || []);
    const completedText = u.completedSummary || u.workCompleted || 'No completed summary';
    const progressText = u.progressSummary || '—';

    return `
      <tr>
        <td>
          <div class="pdu-author-wrap">
            <span class="pdu-avatar" style="width:30px;height:30px;font-size:0.7rem;flex-shrink:0;">${esc(u.authorInitials)}</span>
            <div>
              <div class="pdu-author-name" style="font-size:0.84rem;">${esc(u.authorName)}</div>
              <div class="pdu-author-meta">${esc(u.authorJobTitle || 'Member')} · Rev ${u.revisionNumber || 1}</div>
            </div>
          </div>
        </td>
        <td>
          <div style="font-weight:700;color:#111111;">${esc(u.formattedDate || u.updateDate)}</div>
          <div class="pdu-author-meta">${esc(u.formattedTime || '')}${reviewTimeMeta ? `<br><strong>${reviewTimeMeta}</strong>` : ''}</div>
        </td>
        <td>${statusBadge(u.status, u.late)}</td>
        <td>
          <div class="pdu-td-summary"><strong>Completed:</strong> ${esc(completedText)}</div>
          <div class="pdu-td-summary"><strong>Progress:</strong> ${esc(progressText)}</div>
          ${u.tomorrowPlan ? `<div class="pdu-td-summary" style="color:#5C574F;"><strong>Next:</strong> ${esc(u.tomorrowPlan)}</div>` : ''}
          ${openBlockers.length > 0 ? `<div style="margin-top:0.3rem;"><span class="du-status-pill du-status-needs-clarification">${openBlockers.length} blocker(s)</span></div>` : ''}
        </td>
        <td>
          <div class="pdu-table-actions">
            <button type="button" class="du-btn-ghost" onclick="window.ProjectDailyUpdates.openDetailModal('${esc(u.id)}')">Details &amp; Reply</button>
            ${u.canEdit ? `<button type="button" class="du-btn-draft" onclick="window.ProjectDailyUpdates.openEditModal('${esc(u.id)}')">${u.canResubmit ? 'Resubmit' : 'Edit'}</button>` : ''}
            ${u.canReview && !u.acknowledgedAt && u.status !== 'REVIEWED' ? `
              <button type="button" class="du-btn-ghost" onclick="window.ProjectDailyUpdates.markAsRead('${esc(u.id)}')">Mark as Read</button>
            ` : ''}
            ${u.canReview ? `
              <button type="button" class="du-btn-dark" onclick="window.ProjectDailyUpdates.openDetailModal('${esc(u.id)}', { reviewMode: true })">Review</button>
            ` : ''}
          </div>
        </td>
      </tr>
    `;
  }

  function renderUpdatesTable(sorted) {
    const wrapTable = (rowsHtml) => `
      <div class="pdu-table-wrap">
        <table class="pdu-table">
          <thead>
            <tr>
              <th>Member</th>
              <th>Time &amp; Wait</th>
              <th>Status</th>
              <th>Summary &amp; Plan</th>
              <th>Actions</th>
            </tr>
          </thead>
          <tbody>${rowsHtml}</tbody>
        </table>
      </div>
    `;

    if (activeFilter !== 'ALL') {
      return wrapTable(sorted.map(renderUpdateTableRow).join(''));
    }

    const waitingList = sorted.filter(isWaitingReview);
    const otherList = sorted.filter(u => !isWaitingReview(u));
    let rows = '';
    if (waitingList.length > 0) {
      rows += `<tr class="pdu-table-section-row"><td colspan="5">Waiting for Review (${waitingList.length}) · Ordered by latest time</td></tr>`;
      rows += waitingList.map(renderUpdateTableRow).join('');
    }
    if (otherList.length > 0) {
      rows += `<tr class="pdu-table-section-row"><td colspan="5">Reviewed &amp; History (${otherList.length}) · Ordered by latest time</td></tr>`;
      rows += otherList.map(renderUpdateTableRow).join('');
    }
    return wrapTable(rows);
  }

  function renderUpdatesFeed(updates) {
    if (!updates || updates.length === 0) {
      return `
        <div class="pdu-card" style="text-align:center; padding:2rem;">
          <strong>No daily updates match this filter yet.</strong>
          <span class="du-section-hint">Click "+ Add daily update" to share today's completed work, progress, and blockers.</span>
        </div>`;
    }

    const sorted = [...updates].sort((a, b) => getUpdateTimestamp(b) - getUpdateTimestamp(a));
    if (viewMode === 'table') {
      return renderUpdatesTable(sorted);
    }
    if (activeFilter !== 'ALL') {
      return sorted.map(renderUpdateCard).join('');
    }

    const waitingList = sorted.filter(isWaitingReview);
    const otherList = sorted.filter(u => !isWaitingReview(u));
    let html = '';

    if (waitingList.length > 0) {
      html += `
        <div style="display:flex;align-items:center;justify-content:space-between;margin:0.25rem 0 0.65rem;">
          <span style="font-size:0.72rem;font-weight:800;letter-spacing:0.08em;text-transform:uppercase;color:#6B655B;">Waiting for Review (${waitingList.length})</span>
          <span style="font-size:0.72rem;color:#8A8377;">Ordered by latest time</span>
        </div>
        ${waitingList.map(renderUpdateCard).join('')}
      `;
    }

    if (otherList.length > 0) {
      html += `
        <div style="display:flex;align-items:center;justify-content:space-between;margin:${waitingList.length > 0 ? '1.35rem' : '0.25rem'} 0 0.65rem;">
          <span style="font-size:0.72rem;font-weight:800;letter-spacing:0.08em;text-transform:uppercase;color:#6B655B;">Reviewed &amp; History (${otherList.length})</span>
          <span style="font-size:0.72rem;color:#8A8377;">Ordered by latest time</span>
        </div>
        ${otherList.map(renderUpdateCard).join('')}
      `;
    }

    return html;
  }

  function renderBlockersFeed(blockers) {
    if (!blockers || blockers.length === 0) {
      return `<div class="pdu-card" style="text-align:center; padding:2rem;"><strong>No blockers reported on this project.</strong></div>`;
    }

    if (viewMode === 'table') {
      const rows = blockers.map(b => `
        <tr>
          <td>
            <div style="font-weight:800;color:#111111;">${esc(b.title)}</div>
            <div class="pdu-td-summary">${esc(b.description)}</div>
            ${b.assistanceNeeded ? `<div class="pdu-author-meta">Assistance: ${esc(b.assistanceNeeded)}</div>` : ''}
          </td>
          <td>
            <div style="font-weight:700;">${esc(b.reporterName)}</div>
            <div class="pdu-author-meta">${esc(b.category)}</div>
          </td>
          <td><strong>${esc(b.severity)}</strong></td>
          <td>
            <div style="display:flex;gap:0.35rem;flex-wrap:wrap;">
              ${b.escalated ? `<span class="du-status-pill du-status-needs-clarification">Escalated</span>` : ''}
              <span class="du-status-pill du-status-draft">${esc(b.status)}</span>
            </div>
          </td>
          <td>
            ${b.canManage ? `
              <div class="pdu-table-actions">
                ${b.status !== 'IN_PROGRESS' && b.status !== 'RESOLVED' && b.status !== 'CLOSED' ? `<button type="button" class="du-btn-ghost" onclick="window.ProjectDailyUpdates.updateBlockerStatus('${esc(b.id)}', 'IN_PROGRESS')">In Progress</button>` : ''}
                ${b.status !== 'RESOLVED' && b.status !== 'CLOSED' ? `<button type="button" class="du-btn-dark" onclick="window.ProjectDailyUpdates.updateBlockerStatus('${esc(b.id)}', 'RESOLVED')">Resolve</button>` : ''}
                ${b.status === 'RESOLVED' ? `<button type="button" class="du-btn-submit" onclick="window.ProjectDailyUpdates.updateBlockerStatus('${esc(b.id)}', 'CLOSED')">Close</button>` : ''}
                ${!b.escalated && b.status !== 'CLOSED' ? `<button type="button" class="du-btn-ghost" style="color:#991B1B;" onclick="window.ProjectDailyUpdates.escalateBlocker('${esc(b.id)}')">Escalate</button>` : ''}
              </div>` : '<span class="pdu-author-meta">—</span>'}
          </td>
        </tr>
      `).join('');

      return `
        <div class="pdu-table-wrap">
          <table class="pdu-table">
            <thead>
              <tr>
                <th>Blocker</th>
                <th>Reporter &amp; Category</th>
                <th>Severity</th>
                <th>Status</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>${rows}</tbody>
          </table>
        </div>
      `;
    }

    return blockers.map(b => `
      <article class="pdu-card">
        <div class="pdu-card-head">
          <div>
            <div style="font-size:0.95rem; font-weight:800;">${esc(b.title)}</div>
            <div class="pdu-author-meta">Reported by ${esc(b.reporterName)} · ${esc(b.category)} · Severity: <strong>${esc(b.severity)}</strong></div>
          </div>
          <div style="display:flex; gap:0.4rem; align-items:center;">
            ${b.escalated ? `<span class="du-status-pill du-status-needs-clarification">Escalated</span>` : ''}
            <span class="du-status-pill du-status-draft">${esc(b.status)}</span>
          </div>
        </div>
        <div style="font-size:0.84rem; line-height:1.5;">${esc(b.description)}</div>
        ${b.assistanceNeeded ? `<div class="du-section-hint">Assistance needed: ${esc(b.assistanceNeeded)}</div>` : ''}
        ${b.resolutionNotes ? `<div class="pdu-block-box"><strong>Resolution Notes</strong>${esc(b.resolutionNotes)}</div>` : ''}
        ${b.canManage ? `
          <div class="pdu-card-actions">
            ${b.status !== 'IN_PROGRESS' && b.status !== 'RESOLVED' && b.status !== 'CLOSED' ? `<button type="button" class="du-btn-ghost" onclick="window.ProjectDailyUpdates.updateBlockerStatus('${esc(b.id)}', 'IN_PROGRESS')">Mark In Progress</button>` : ''}
            ${b.status !== 'RESOLVED' && b.status !== 'CLOSED' ? `<button type="button" class="du-btn-dark" onclick="window.ProjectDailyUpdates.updateBlockerStatus('${esc(b.id)}', 'RESOLVED')">Mark Resolved</button>` : ''}
            ${b.status === 'RESOLVED' ? `<button type="button" class="du-btn-submit" onclick="window.ProjectDailyUpdates.updateBlockerStatus('${esc(b.id)}', 'CLOSED')">Confirm &amp; Close</button>` : ''}
            ${!b.escalated && b.status !== 'CLOSED' ? `<button type="button" class="du-btn-ghost" style="color:#991B1B;" onclick="window.ProjectDailyUpdates.escalateBlocker('${esc(b.id)}')">Escalate Blocker</button>` : ''}
          </div>` : ''}
      </article>
    `).join('');
  }

  const ProjectDailyUpdates = {
    async mount(container, projectId) {
      currentContainer = container;
      currentProjectId = projectId;
      container.innerHTML = `<div style="padding:2rem 0; color:#6B655B; font-size:0.85rem;">Loading project daily updates...</div>`;
      try {
        await Promise.all([ensureTemplateLoaded(), fetchOverview()]);
        render();
      } catch (err) {
        console.error('Failed loading project daily updates:', err);
        container.innerHTML = `<div class="pdu-card">Could not load project daily updates right now.</div>`;
      }
    },

    async reload() {
      await Promise.all([ensureTemplateLoaded(), fetchOverview()]);
      render();
    },

    async setFilter(subView, filter) {
      activeSubView = subView;
      activeFilter = filter;
      await this.reload();
    },

    setViewMode(nextView) {
      viewMode = nextView === 'table' ? 'table' : 'cards';
      render();
    },

    async setDate(val) {
      filterDate = val || '';
      await this.reload();
    },

    openAddModal() {
      if (window.BrickDailyUpdate) {
        window.BrickDailyUpdate.open({
          projectId: currentProjectId,
          onSuccess: async () => this.reload()
        });
      }
    },

    openEditModal(updateId) {
      if (window.BrickDailyUpdate) {
        window.BrickDailyUpdate.open({
          projectId: currentProjectId,
          updateId,
          onSuccess: async () => this.reload()
        });
      }
    },

    async markAsRead(updateId) {
      try {
        const res = await fetch(`/api/daily-updates/${encodeURIComponent(updateId)}/review`, {
          method: 'POST',
          headers: window.Api?.csrfHeaders ? window.Api.csrfHeaders({ 'Content-Type': 'application/json' }) : { 'Content-Type': 'application/json' },
          body: JSON.stringify({ action: 'ACKNOWLEDGE', comment: '' })
        });
        const data = await res.json().catch(() => ({}));
        if (!res.ok) throw new Error(data.message || 'Could not mark as read');
        toast('Marked as read');
        await this.reload();
      } catch (err) {
        toast(err.message || 'Could not mark as read');
      }
    },

    async openDetailModal(updateId, options = {}) {
      try {
        const [detailRes, histRes] = await Promise.all([
          fetch(`/api/daily-updates/${encodeURIComponent(updateId)}`),
          fetch(`/api/daily-updates/${encodeURIComponent(updateId)}/history`)
        ]);
        if (!detailRes.ok) throw new Error('Failed to load details');
        const detail = await detailRes.json();
        const history = histRes.ok ? await histRes.json() : { versions: [], reviews: [], comments: [] };

        const comments = history.comments || [];
        const threadHtml = comments.length > 0
          ? comments.map(c => {
              const cType = (c.commentType || 'COMMENT').toUpperCase();
              const when = c.createdAt ? formatReviewTime(c.createdAt) : '';
              return `
                <div class="pdu-thread-item">
                  <div class="pdu-thread-head">
                    <span><strong>${esc(c.authorName || 'Member')}</strong> ${when ? `· <span style="color:#6B7280;">${esc(when)}</span>` : ''}</span>
                    <span class="pdu-thread-type pdu-thread-type--${esc(cType)}">${esc(cType)}</span>
                  </div>
                  <div style="font-size:0.8rem;color:#1F2937;white-space:pre-wrap;">${esc(c.body || '')}</div>
                </div>
              `;
            }).join('')
          : '<div class="du-section-hint">No comments, questions, or replies yet.</div>';

        const versionsHtml = (history.versions || []).map(v => `
          <div class="du-version-item">
            <strong>Revision ${v.versionNumber} · ${esc(v.statusAtVersion)}</strong>
            <div class="du-section-hint">${esc(v.changeSummary || '')} · by ${esc(v.createdByName)}</div>
          </div>
        `).join('') || '<div class="du-section-hint">No submitted versions yet.</div>';

        const isReviewer = Boolean(detail.canReview);
        const readBadge = detail.acknowledgedAt
          ? `<span class="pdu-read-pill">Read${detail.reviewerName ? ` by ${esc(detail.reviewerName)}` : ''}</span>`
          : '';

        const composerHtml = isReviewer
          ? `
            <div style="border-top:1px solid #EAE5DC;padding-top:0.75rem;display:flex;flex-direction:column;gap:0.55rem;">
              <div style="display:flex;align-items:center;justify-content:space-between;gap:0.5rem;flex-wrap:wrap;">
                <strong style="font-size:0.78rem;">Team Lead Review &amp; Feedback</strong>
                <select id="du-comment-type-select" class="du-note-input" style="width:auto;padding:0.3rem 0.6rem;font-size:0.75rem;">
                  <option value="COMMENT">Comment</option>
                  <option value="QUESTION">Ask Question</option>
                  <option value="FEEDBACK">Send Feedback</option>
                </select>
              </div>
              <textarea id="du-thread-reply-input" class="du-note-input" rows="2" placeholder="Write a comment, ask a question, or send feedback..."></textarea>
              <div style="display:flex;align-items:center;justify-content:space-between;gap:0.5rem;flex-wrap:wrap;">
                <div style="display:flex;gap:0.45rem;flex-wrap:wrap;">
                  ${!detail.acknowledgedAt && detail.status !== 'REVIEWED' ? `<button type="button" class="du-btn-ghost" id="du-modal-mark-read-btn">Mark as Read</button>` : ''}
                  ${detail.status !== 'REVIEWED' ? `<button type="button" class="du-btn-ghost" id="du-modal-mark-reviewed-btn">Mark Reviewed</button>` : ''}
                  ${detail.status !== 'REVIEWED' ? `<button type="button" class="du-btn-ghost" style="color:#991B1B;border-color:#FECACA;" id="du-modal-clarify-btn">Request Clarification</button>` : ''}
                </div>
                <button type="button" class="du-btn-dark" id="du-modal-send-comment-btn">Send</button>
              </div>
            </div>
          `
          : `
            <div style="border-top:1px solid #EAE5DC;padding-top:0.75rem;display:flex;flex-direction:column;gap:0.5rem;">
              <strong style="font-size:0.78rem;">Reply to Team Lead</strong>
              <textarea id="du-thread-reply-input" class="du-note-input" rows="2" placeholder="Write your reply..."></textarea>
              <div style="display:flex;justify-content:flex-end;">
                <button type="button" class="du-btn-dark" id="du-modal-send-comment-btn">Send Reply</button>
              </div>
            </div>
          `;

        const modalBody = `
          <div style="display:flex; flex-direction:column; gap:0.85rem;">
            <div style="display:flex;align-items:center;gap:0.45rem;flex-wrap:wrap;">
              <strong>${esc(detail.authorName)}</strong> · ${esc(detail.formattedDate)} ${readBadge} ${statusBadge(detail.status, detail.late)}
            </div>
            <div class="pdu-block-box"><strong>Completed Summary</strong>${esc(detail.completedSummary || '—')}</div>
            <div class="pdu-block-box"><strong>Progress Notes</strong>${esc(detail.progressSummary || '—')}</div>
            <div class="pdu-block-box"><strong>Tomorrow's Plan</strong>${esc(detail.tomorrowPlan || '—')}</div>
            <div>
              <strong style="font-size:0.75rem;">Discussion &amp; Feedback (${comments.length})</strong>
              <div class="pdu-thread-list" style="margin-top:0.35rem;">${threadHtml}</div>
            </div>
            ${composerHtml}
            <div><strong style="font-size:0.75rem;">Version History (${(history.versions || []).length})</strong><div style="display:flex; flex-direction:column; gap:0.4rem; margin-top:0.35rem;">${versionsHtml}</div></div>
          </div>
        `;
        const modalTitle = options.reviewMode
          ? `Review Daily Update — ${detail.authorName}`
          : `Daily Update & Discussion — ${detail.authorName}`;

        if (typeof window.openModal === 'function') {
          window.openModal(modalTitle, modalBody);
          const sendBtn = document.getElementById('du-modal-send-comment-btn');
          const inputEl = document.getElementById('du-thread-reply-input');
          const typeEl = document.getElementById('du-comment-type-select');
          if (sendBtn && inputEl) {
            sendBtn.addEventListener('click', async () => {
              const body = (inputEl.value || '').trim();
              if (!body) { toast('Please enter a message'); return; }
              const commentType = typeEl ? typeEl.value : 'REPLY';
              sendBtn.disabled = true;
              try {
                const res = await fetch(`/api/daily-updates/${encodeURIComponent(updateId)}/comments`, {
                  method: 'POST',
                  headers: window.Api?.csrfHeaders ? window.Api.csrfHeaders({ 'Content-Type': 'application/json' }) : { 'Content-Type': 'application/json' },
                  body: JSON.stringify({ body, commentType })
                });
                if (!res.ok) throw new Error('Failed to post message');
                toast(isReviewer ? 'Feedback posted' : 'Reply sent');
                await this.reload();
                await this.openDetailModal(updateId, options);
              } catch (err) {
                toast(err.message || 'Could not send message');
              } finally {
                sendBtn.disabled = false;
              }
            });
          }
          document.getElementById('du-modal-mark-read-btn')?.addEventListener('click', async () => {
            await this.markAsRead(updateId);
            await this.openDetailModal(updateId, options);
          });
          document.getElementById('du-modal-mark-reviewed-btn')?.addEventListener('click', async () => {
            const note = (inputEl?.value || '').trim();
            const res = await fetch(`/api/daily-updates/${encodeURIComponent(updateId)}/review`, {
              method: 'POST',
              headers: window.Api?.csrfHeaders ? window.Api.csrfHeaders({ 'Content-Type': 'application/json' }) : { 'Content-Type': 'application/json' },
              body: JSON.stringify({ action: 'MARK_REVIEWED', comment: note })
            });
            if (res.ok) {
              toast('Daily update marked reviewed');
              window.closeModal?.();
              await this.reload();
            }
          });
          document.getElementById('du-modal-clarify-btn')?.addEventListener('click', async () => {
            const note = (inputEl?.value || '').trim();
            if (!note) {
              toast('Enter a question or clarification note above first');
              inputEl?.focus();
              return;
            }
            const res = await fetch(`/api/daily-updates/${encodeURIComponent(updateId)}/clarification`, {
              method: 'POST',
              headers: window.Api?.csrfHeaders ? window.Api.csrfHeaders({ 'Content-Type': 'application/json' }) : { 'Content-Type': 'application/json' },
              body: JSON.stringify({ comment: note })
            });
            if (res.ok) {
              toast('Clarification requested — employee notified');
              window.closeModal?.();
              await this.reload();
            }
          });
        } else {
          window.BrickDailyUpdate?.open({ projectId: currentProjectId, updateId });
        }
      } catch (err) {
        toast('Could not load update details');
      }
    },

    async reviewAction(updateId, action) {
      const isReview = action === 'MARK_REVIEWED';
      let comment = '';
      if (!isReview) {
        comment = await openNoteModal({
          eyebrow: 'DAILY UPDATE REVIEW',
          title: 'Acknowledge daily update',
          subtitle: 'Let the team member know you have seen their update.',
          label: 'Acknowledgement note',
          placeholder: 'Add feedback or follow-up notes...',
          confirmText: 'Acknowledge',
          required: false
        });
        if (comment === null) return;
      }
      try {
        const res = await fetch(`/api/daily-updates/${encodeURIComponent(updateId)}/review`, {
          method: 'POST',
          headers: window.Api?.csrfHeaders ? window.Api.csrfHeaders({ 'Content-Type': 'application/json' }) : { 'Content-Type': 'application/json' },
          body: JSON.stringify({ action, comment })
        });
        const data = await res.json().catch(() => ({}));
        if (!res.ok) throw new Error(data.message || 'Review failed');
        toast(isReview ? 'Daily update marked reviewed' : 'Daily update acknowledged');
        await this.reload();
      } catch (err) {
        toast(err.message || 'Action failed');
      }
    },

    async promptClarification(updateId) {
      const comment = await openNoteModal({
        eyebrow: 'DAILY UPDATE REVIEW',
        title: 'Request clarification',
        subtitle: 'Ask the employee to provide missing details or update their report.',
        label: 'Clarification request',
        placeholder: 'Describe what needs clarification...',
        confirmText: 'Send Request',
        required: true
      });
      if (comment === null) return;
      try {
        const res = await fetch(`/api/daily-updates/${encodeURIComponent(updateId)}/clarification`, {
          method: 'POST',
          headers: window.Api?.csrfHeaders ? window.Api.csrfHeaders({ 'Content-Type': 'application/json' }) : { 'Content-Type': 'application/json' },
          body: JSON.stringify({ comment })
        });
        const data = await res.json().catch(() => ({}));
        if (!res.ok) throw new Error(data.message || 'Clarification request failed');
        toast('Clarification requested — employee notified');
        await this.reload();
      } catch (err) {
        toast(err.message || 'Clarification request failed');
      }
    },

    async updateBlockerStatus(blockerId, nextStatus) {
      let resolutionNotes = null;
      if (nextStatus === 'RESOLVED' || nextStatus === 'CLOSED') {
        resolutionNotes = await openNoteModal({
          eyebrow: 'BLOCKER MANAGEMENT',
          title: nextStatus === 'RESOLVED' ? 'Resolve blocker' : 'Close blocker',
          subtitle: 'Record how this blocker was resolved for project history.',
          label: 'Resolution notes',
          placeholder: 'Describe the resolution...',
          confirmText: nextStatus === 'RESOLVED' ? 'Mark Resolved' : 'Close Blocker',
          required: false
        });
        if (resolutionNotes === null) return;
      }
      try {
        const res = await fetch(`/api/daily-updates/blockers/${encodeURIComponent(blockerId)}`, {
          method: 'PATCH',
          headers: window.Api?.csrfHeaders ? window.Api.csrfHeaders({ 'Content-Type': 'application/json' }) : { 'Content-Type': 'application/json' },
          body: JSON.stringify({ status: nextStatus, resolutionNotes })
        });
        const data = await res.json().catch(() => ({}));
        if (!res.ok) throw new Error(data.message || 'Blocker update failed');
        toast(`Blocker updated to ${nextStatus}`);
        await this.reload();
      } catch (err) {
        toast(err.message || 'Could not update blocker');
      }
    },

    async escalateBlocker(blockerId) {
      const comment = await openNoteModal({
        eyebrow: 'BLOCKER ESCALATION',
        title: 'Escalate blocker',
        subtitle: 'Notify department and project leadership that this blocker needs attention.',
        label: 'Escalation reason',
        placeholder: 'Explain why this blocker is being escalated...',
        confirmText: 'Escalate',
        required: false
      });
      if (comment === null) return;
      try {
        const res = await fetch(`/api/daily-updates/blockers/${encodeURIComponent(blockerId)}/escalate`, {
          method: 'POST',
          headers: window.Api?.csrfHeaders ? window.Api.csrfHeaders({ 'Content-Type': 'application/json' }) : { 'Content-Type': 'application/json' },
          body: JSON.stringify({ comment })
        });
        if (!res.ok) throw new Error('Escalation failed');
        toast('Blocker escalated to department/project leadership');
        await this.reload();
      } catch (err) {
        toast(err.message || 'Could not escalate blocker');
      }
    }
  };

  window.ProjectDailyUpdates = ProjectDailyUpdates;
})(window);
