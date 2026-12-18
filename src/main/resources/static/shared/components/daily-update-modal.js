/**
 * BRICK — Structured Daily Update Modal Controller (/shared/components/daily-update-modal.js)
 * Reusable across Today page (Project Card + Daily Update button), Projects, and Project Detail.
 */
(function (window) {
  'use strict';

  const BLOCKER_CATEGORIES = [
    { value: 'TECHNICAL_ISSUE', label: 'Technical issue' },
    { value: 'ACCESS_PERMISSION', label: 'Access or permission issue' },
    { value: 'EMPLOYEE_DEPENDENCY', label: 'Dependency on another employee' },
    { value: 'WAITING_APPROVAL', label: 'Waiting for approval' },
    { value: 'RESOURCE_SHORTAGE', label: 'Resource shortage' },
    { value: 'REQUIREMENT_CLARIFICATION', label: 'Requirement clarification' },
    { value: 'EXTERNAL_DEPENDENCY', label: 'External dependency' },
    { value: 'OTHER', label: 'Other' }
  ];

  const BLOCKER_SEVERITIES = [
    { value: 'LOW', label: 'Low' },
    { value: 'MEDIUM', label: 'Medium' },
    { value: 'HIGH', label: 'High' },
    { value: 'CRITICAL', label: 'Critical' }
  ];

  let state = {
    context: null,
    selectedProjectId: null,
    updateId: null,
    status: 'NOT_STARTED',
    canEdit: true,
    canResubmit: false,
    moodTag: 'ON_TRACK',
    completedTaskIds: new Map(), // taskId -> { markCompleted: bool }
    inProgressTaskIds: new Set(),
    completedSummary: '',
    otherWorkCompleted: '',
    showOtherWork: false,
    progressSummary: '',
    tomorrowPlan: '',
    additionalNotes: '',
    workingHoursLabel: '09:00 AM – 06:00 PM',
    hasBlockers: false,
    blockerItems: [],
    attachments: [],
    autosaveTimer: null,
    autosaveLabel: 'Autosave ready',
    onSuccessCallback: null,
    isSaving: false
  };

  function esc(str) { return window.BrickUtils ? window.BrickUtils.esc(str) : String(str ?? ''); }

  function toast(msg) {
    if (typeof window.showToast === 'function') {
      window.showToast(msg);
    } else {
      console.log('[DailyUpdate]', msg);
    }
  }

  function ensureModalRoot() {
    let backdrop = document.getElementById('brick-daily-update-backdrop');
    if (backdrop) return backdrop;
    backdrop = document.createElement('div');
    backdrop.id = 'brick-daily-update-backdrop';
    backdrop.className = 'du-modal-backdrop hidden';
    backdrop.innerHTML = `<div class="du-modal-shell" id="brick-daily-update-shell" role="dialog" aria-modal="true" aria-labelledby="du-modal-heading"></div>`;
    backdrop.addEventListener('click', (e) => {
      if (e.target === backdrop) {
        BrickDailyUpdate.close();
      }
    });
    document.body.appendChild(backdrop);
    return backdrop;
  }

  function statusBadgeClass(status) {
    const s = String(status || 'NOT_STARTED').toLowerCase().replace(/_/g, '-');
    return `du-status-pill du-status-${s}`;
  }

  function statusLabel(status) {
    const s = String(status || 'NOT_STARTED').toUpperCase();
    const map = {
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
    return map[s] || s;
  }

  function hydrateStateFromContext(ctx, requestedUpdateId) {
    state.context = ctx;
    state.selectedProjectId = ctx.selectedProjectId || (ctx.projects && ctx.projects[0] ? ctx.projects[0].id : null);
    const upd = ctx.currentUpdate || {};
    state.updateId = upd.id || null;
    state.status = upd.status || 'NOT_STARTED';
    state.canEdit = upd.canEdit !== false;
    state.canResubmit = !!upd.canResubmit;
    state.moodTag = upd.moodTag || 'ON_TRACK';
    state.completedSummary = upd.completedSummary || upd.workCompleted || '';
    state.otherWorkCompleted = upd.otherWorkCompleted || '';
    state.showOtherWork = !!state.otherWorkCompleted;
    state.progressSummary = upd.progressSummary || '';
    state.tomorrowPlan = upd.tomorrowPlan || upd.workPlanned || '';
    state.additionalNotes = upd.additionalNotes || '';
    state.workingHoursLabel = upd.workingHoursLabel || ctx.workingHoursLabel || '09:00 AM – 06:00 PM';
    state.hasBlockers = !!upd.hasBlockers;
    state.attachments = Array.isArray(upd.attachments) ? upd.attachments.map(a => ({ ...a })) : [];

    state.completedTaskIds = new Map();
    state.inProgressTaskIds = new Set();
    (upd.linkedTasks || []).forEach(lt => {
      if (lt.relationType === 'COMPLETED') {
        state.completedTaskIds.set(lt.taskId, { markCompleted: !!lt.markCompletedRequested });
      } else if (lt.relationType === 'IN_PROGRESS') {
        state.inProgressTaskIds.add(lt.taskId);
      }
    });

    if (Array.isArray(upd.blockerItems) && upd.blockerItems.length > 0) {
      state.blockerItems = upd.blockerItems.map(b => ({ ...b }));
      state.hasBlockers = true;
    } else if (state.hasBlockers) {
      state.blockerItems = [emptyBlocker()];
    } else {
      state.blockerItems = [];
    }

    if (requestedUpdateId && upd.id !== requestedUpdateId) {
      // Specific update loaded separately
    }
    state.autosaveLabel = state.updateId && state.status === 'DRAFT' ? `Draft saved (${upd.formattedTime || 'today'})` : 'Autosave ready';
  }

  function emptyBlocker() {
    return {
      title: '',
      description: '',
      relatedTaskId: '',
      category: 'TECHNICAL_ISSUE',
      severity: 'MEDIUM',
      assistanceNeeded: '',
      assistanceFromUserId: '',
      assistanceFromTeamId: '',
      expectedResolutionDate: '',
      attachmentUrl: '',
      attachmentName: ''
    };
  }

  function renderModal() {
    const shell = document.getElementById('brick-daily-update-shell');
    if (!shell) return;
    const ctx = state.context;
    if (!ctx) {
      shell.innerHTML = `<div style="padding:2.5rem; text-align:center; color:#666;">Loading Daily Update form...</div>`;
      return;
    }

    const upd = ctx.currentUpdate || {};
    const projects = ctx.projects || [];
    const selectedProj = projects.find(p => p.id === state.selectedProjectId) || null;
    const tasks = ctx.projectTasks || [];
    const readonlyAttr = state.canEdit ? '' : 'disabled';

    const clarificationComments = (upd.comments || []).filter(c => c.commentType === 'CLARIFICATION_REQUEST');
    const latestClarification = clarificationComments.length > 0 ? clarificationComments[clarificationComments.length - 1] : null;

    const projectOptionsHtml = projects.length > 0
      ? projects.map(p => `<option value="${esc(p.id)}" ${p.id === state.selectedProjectId ? 'selected' : ''}>${esc(p.name)}${p.projectCode ? ' (' + esc(p.projectCode) + ')' : ''}</option>`).join('')
      : `<option value="">Workspace General</option>`;

    const tasksCompletedHtml = tasks.length > 0
      ? tasks.map(t => {
          const checked = state.completedTaskIds.has(t.id);
          const markCompleted = checked ? state.completedTaskIds.get(t.id).markCompleted : false;
          const alreadyDone = t.status === 'COMPLETED';
          return `
            <div class="du-task-row">
              <label class="du-task-row-left" style="cursor:${state.canEdit ? 'pointer' : 'default'};">
                <input type="checkbox" ${checked ? 'checked' : ''} ${readonlyAttr} onchange="window.BrickDailyUpdate.toggleCompletedTask('${esc(t.id)}', this.checked)">
                <span class="du-task-code">${esc(t.taskCode)}</span>
                <span class="du-task-name">${esc(t.title)}</span>
                <span class="du-section-hint">(${esc(t.status)})</span>
              </label>
              ${checked && !alreadyDone && t.canComplete ? `
                <label class="du-task-complete-toggle">
                  <input type="checkbox" ${markCompleted ? 'checked' : ''} ${readonlyAttr} onchange="window.BrickDailyUpdate.toggleMarkTaskComplete('${esc(t.id)}', this.checked)">
                  <span>Mark Completed</span>
                </label>` : ''}
            </div>
          `;
        }).join('')
      : `<div class="du-section-hint">No tasks assigned to you in this project.</div>`;

    const activeTasks = tasks.filter(t => t.status !== 'COMPLETED' || state.inProgressTaskIds.has(t.id));
    const inProgressHtml = activeTasks.length > 0
      ? activeTasks.map(t => {
          const active = state.inProgressTaskIds.has(t.id);
          return `<button type="button" class="du-toggle-pill ${active ? 'active-lime' : ''}" ${readonlyAttr} onclick="window.BrickDailyUpdate.toggleInProgressTask('${esc(t.id)}')">${esc(t.taskCode)} · ${esc(t.title)}</button>`;
        }).join('')
      : `<div class="du-section-hint">No active tasks assigned to you in this project.</div>`;

    const blockersHtml = state.hasBlockers ? `
      <div style="display:flex; flex-direction:column; gap:0.75rem; margin-top:0.4rem;">
        ${state.blockerItems.map((b, idx) => `
          <div class="du-blocker-builder">
            <div style="display:flex; justify-content:space-between; align-items:center;">
              <strong style="font-size:0.78rem; color:#991B1B;">Blocker #${idx + 1}</strong>
              ${state.canEdit && state.blockerItems.length > 1 ? `<button type="button" class="du-btn-ghost" style="padding:0.2rem 0.55rem; font-size:0.7rem;" onclick="window.BrickDailyUpdate.removeBlocker(${idx})">Remove</button>` : ''}
            </div>
            <div class="du-grid-2">
              <div>
                <label class="du-field-label">Blocker title *</label>
                <input type="text" class="du-input" ${readonlyAttr} placeholder="e.g. Waiting for DB credentials" value="${esc(b.title)}" oninput="window.BrickDailyUpdate.updateBlockerField(${idx}, 'title', this.value)">
              </div>
              <div>
                <label class="du-field-label">Related task</label>
                <select class="du-select" ${readonlyAttr} onchange="window.BrickDailyUpdate.updateBlockerField(${idx}, 'relatedTaskId', this.value)">
                  <option value="">None / General</option>
                  ${tasks.map(t => `<option value="${esc(t.id)}" ${b.relatedTaskId === t.id ? 'selected' : ''}>${esc(t.taskCode)} · ${esc(t.title)}</option>`).join('')}
                </select>
              </div>
            </div>
            <div>
              <label class="du-field-label">Blocker description *</label>
              <textarea class="du-textarea" rows="2" ${readonlyAttr} placeholder="Describe the issue, impact, and dependency..." oninput="window.BrickDailyUpdate.updateBlockerField(${idx}, 'description', this.value)">${esc(b.description)}</textarea>
            </div>
            <div class="du-grid-2">
              <div>
                <label class="du-field-label">Category *</label>
                <select class="du-select" ${readonlyAttr} onchange="window.BrickDailyUpdate.updateBlockerField(${idx}, 'category', this.value)">
                  ${BLOCKER_CATEGORIES.map(c => `<option value="${c.value}" ${b.category === c.value ? 'selected' : ''}>${c.label}</option>`).join('')}
                </select>
              </div>
              <div>
                <label class="du-field-label">Severity *</label>
                <select class="du-select" ${readonlyAttr} onchange="window.BrickDailyUpdate.updateBlockerField(${idx}, 'severity', this.value)">
                  ${BLOCKER_SEVERITIES.map(s => `<option value="${s.value}" ${b.severity === s.value ? 'selected' : ''}>${s.label}</option>`).join('')}
                </select>
              </div>
            </div>
            <div class="du-grid-2">
              <div>
                <label class="du-field-label">Assistance needed from (Employee)</label>
                <select class="du-select" ${readonlyAttr} onchange="window.BrickDailyUpdate.updateBlockerField(${idx}, 'assistanceFromUserId', this.value)">
                  <option value="">Optional person</option>
                  ${(ctx.assistanceUsers || []).map(u => `<option value="${esc(u.id)}" ${b.assistanceFromUserId === u.id ? 'selected' : ''}>${esc(u.fullName)}${u.jobTitle ? ' · ' + esc(u.jobTitle) : ''}</option>`).join('')}
                </select>
              </div>
              <div>
                <label class="du-field-label">Expected resolution date</label>
                <input type="date" class="du-input" ${readonlyAttr} value="${esc(b.expectedResolutionDate || '')}" onchange="window.BrickDailyUpdate.updateBlockerField(${idx}, 'expectedResolutionDate', this.value)">
              </div>
            </div>
            <div>
              <label class="du-field-label">Assistance details</label>
              <input type="text" class="du-input" ${readonlyAttr} placeholder="What help is needed to unblock?" value="${esc(b.assistanceNeeded || '')}" oninput="window.BrickDailyUpdate.updateBlockerField(${idx}, 'assistanceNeeded', this.value)">
            </div>
          </div>
        `).join('')}
        ${state.canEdit ? `<button type="button" class="du-btn-ghost" style="align-self:flex-start;" onclick="window.BrickDailyUpdate.addBlocker()">+ Add another blocker</button>` : ''}
      </div>
    ` : `<div class="du-section-hint">No blocker reported for today.</div>`;

    const existingCommentsHtml = (upd.comments || []).length > 0 ? `
      <div class="du-section-card">
        <div class="du-section-head">
          <h4 class="du-section-title">Comments &amp; Review Activity</h4>
          <span class="du-section-hint">${upd.comments.length} comment(s) · Rev ${upd.revisionNumber || 1}</span>
        </div>
        <div style="display:flex; flex-direction:column; gap:0.45rem;">
          ${upd.comments.map(c => `
            <div class="du-comment-item">
              <div style="display:flex; justify-content:space-between; margin-bottom:0.2rem;">
                <strong>${esc(c.authorName)}</strong>
                <span class="du-section-hint">${esc(c.commentType)}</span>
              </div>
              <div>${esc(c.body)}</div>
            </div>
          `).join('')}
        </div>
        ${state.updateId ? `
          <div style="display:flex; gap:0.5rem; margin-top:0.35rem;">
            <input type="text" id="du-quick-comment-input" class="du-input" placeholder="Add a comment on this update...">
            <button type="button" class="du-btn-dark" onclick="window.BrickDailyUpdate.postComment()">Reply</button>
          </div>` : ''}
      </div>
    ` : '';

    shell.innerHTML = `
      <div class="du-modal-header">
        <div>
          <div class="du-eyebrow">BRICK / DAILY REPORT</div>
          <div class="du-title-row">
            <h2 class="du-modal-title" id="du-modal-heading">Daily update.</h2>
            <span class="${statusBadgeClass(state.status)}">${esc(statusLabel(state.status))}</span>
            ${upd.late ? `<span class="du-status-pill du-status-late">Late</span>` : ''}
            ${upd.revisionNumber > 1 ? `<span class="du-status-pill du-status-not-started">Rev ${upd.revisionNumber}</span>` : ''}
          </div>
          <p class="du-modal-subtitle">Share what you worked on today across your assigned project and tasks.</p>
        </div>
        <div class="du-header-right">
          <button type="button" class="du-close-btn" onclick="window.BrickDailyUpdate.close()" aria-label="Close Daily Update">&times;</button>
        </div>
      </div>

      <div class="du-modal-body">
        ${ctx.onLeaveToday ? `<div class="du-alert-banner du-alert-info"><strong>Approved Leave Notice:</strong> You are marked on approved leave today. Daily update submission is optional.</div>` : ''}
        ${!ctx.workingDayToday ? `<div class="du-alert-banner du-alert-info"><strong>Non-Working Day:</strong> Today is outside the configured reporting working days (${esc(ctx.policy?.workingDays || 'MON–FRI')}).</div>` : ''}
        ${state.status === 'NEEDS_CLARIFICATION' && latestClarification ? `
          <div class="du-alert-banner du-alert-clarification">
            <strong>Clarification Requested by ${esc(latestClarification.authorName)}:</strong>
            <span>${esc(latestClarification.body)}</span>
          </div>` : ''}

        <!-- Project & Date Context -->
        <div class="du-context-card">
          <div>
            <div class="du-context-project-label">PROJECT INFORMATION</div>
            <select id="du-project-select" class="du-context-select" ${state.updateId ? 'disabled' : ''} onchange="window.BrickDailyUpdate.switchProject(this.value)">
              ${projectOptionsHtml}
            </select>
            <div class="du-context-meta">
              ${selectedProj ? `${esc(selectedProj.projectCode || 'PRJ')} · ${esc(selectedProj.teamName || 'Workspace')}${selectedProj.leadName ? ' · Lead: ' + esc(selectedProj.leadName) : ''}` : 'Workspace daily update'}
            </div>
          </div>
          <div class="du-context-stats">
            <div class="du-context-stat-box">
              <span class="du-context-stat-label">Update date</span>
              <span class="du-context-stat-val">${esc(ctx.formattedDate || 'Today')}</span>
            </div>
            <div class="du-context-stat-box">
              <span class="du-context-stat-label">Working hours</span>
              <span class="du-context-stat-val">${esc(state.workingHoursLabel)}</span>
            </div>
          </div>
        </div>

        <!-- 1. Completed Today -->
        <section class="du-section-card">
          <div class="du-section-head">
            <h3 class="du-section-title">1. What did you complete today?</h3>
            <button type="button" class="du-btn-ghost" style="padding:0.25rem 0.6rem; font-size:0.72rem;" ${readonlyAttr} onclick="window.BrickDailyUpdate.autofillCompleted()">⚡ Auto-fill completed</button>
          </div>
          <div class="du-task-checklist">${tasksCompletedHtml}</div>
          <textarea id="du-completed-summary" class="du-textarea" rows="3" ${readonlyAttr} placeholder="Summarize completed work and outcomes..." oninput="window.BrickDailyUpdate.onFieldInput('completedSummary', this.value)">${esc(state.completedSummary)}</textarea>
          <div>
            <button type="button" class="du-btn-ghost" style="padding:0.25rem 0.6rem; font-size:0.72rem;" onclick="window.BrickDailyUpdate.toggleOtherWork()">${state.showOtherWork ? 'Hide other work completed' : '+ Other work completed (non-task)'}</button>
            ${state.showOtherWork ? `<textarea id="du-other-work" class="du-textarea" rows="2" style="margin-top:0.5rem;" ${readonlyAttr} placeholder="Non-task work such as ad-hoc support, reviews, or coordination (does not alter task records)..." oninput="window.BrickDailyUpdate.onFieldInput('otherWorkCompleted', this.value)">${esc(state.otherWorkCompleted)}</textarea>` : ''}
          </div>
        </section>

        <!-- 2. Currently Working On -->
        <section class="du-section-card">
          <div class="du-section-head">
            <h3 class="du-section-title">2. What are you currently working on?</h3>
            <span class="du-section-hint">Select active tasks in progress</span>
          </div>
          <div class="du-pill-group">${inProgressHtml}</div>
          <textarea id="du-progress-summary" class="du-textarea" rows="2" ${readonlyAttr} placeholder="Add current progress notes, milestones underway, or next checkpoint..." oninput="window.BrickDailyUpdate.onFieldInput('progressSummary', this.value)">${esc(state.progressSummary)}</textarea>
        </section>

        <!-- 3. Blockers & Assistance -->
        <section class="du-section-card">
          <div class="du-section-head">
            <h3 class="du-section-title">3. What is blocking your work? *</h3>
            <div class="du-pill-group">
              <button type="button" class="du-toggle-pill ${!state.hasBlockers ? 'active' : ''}" ${readonlyAttr} onclick="window.BrickDailyUpdate.setHasBlockers(false)">No blocker</button>
              <button type="button" class="du-toggle-pill ${state.hasBlockers ? 'active-danger' : ''}" ${readonlyAttr} onclick="window.BrickDailyUpdate.setHasBlockers(true)">Yes, I am blocked</button>
            </div>
          </div>
          ${blockersHtml}
        </section>

        <!-- 4. Tomorrow's Plan -->
        <section class="du-section-card">
          <div class="du-section-head">
            <h3 class="du-section-title">4. What will you work on next?</h3>
            <span class="du-section-hint">${ctx.policy?.requireTomorrowPlan ? 'Required' : 'Recommended'}</span>
          </div>
          <textarea id="du-tomorrow-plan" class="du-textarea" rows="2" ${readonlyAttr} placeholder="Enter tomorrow's focus and planned deliverables..." oninput="window.BrickDailyUpdate.onFieldInput('tomorrowPlan', this.value)">${esc(state.tomorrowPlan)}</textarea>
        </section>

        <!-- 5. Mood, Hours, Notes & Attachments -->
        <section class="du-section-card">
          <div class="du-section-head">
            <h3 class="du-section-title">5. Working hours, status &amp; additional notes</h3>
            <div class="du-pill-group">
              ${[
                { k: 'ON_TRACK', l: 'On Track' },
                { k: 'BLOCKED', l: 'Blocked' },
                { k: 'NEEDS_REVIEW', l: 'In Review' },
                { k: 'HIGH_VELOCITY', l: 'High Velocity' }
              ].map(m => `<button type="button" class="du-toggle-pill ${state.moodTag === m.k ? 'active' : ''}" ${readonlyAttr} onclick="window.BrickDailyUpdate.setMood('${m.k}')">${m.l}</button>`).join('')}
            </div>
          </div>
          <div class="du-grid-2">
            <div>
              <label class="du-field-label">Working hours</label>
              <input type="text" class="du-input" ${readonlyAttr} value="${esc(state.workingHoursLabel)}" oninput="window.BrickDailyUpdate.onFieldInput('workingHoursLabel', this.value)">
            </div>
            <div>
              <label class="du-field-label">Attachments</label>
              <input type="file" id="du-attachment-input" class="du-input" ${readonlyAttr} onchange="window.BrickDailyUpdate.uploadAttachment(this)">
            </div>
          </div>
          ${state.attachments.length > 0 ? `
            <div class="du-attachment-chips">
              ${state.attachments.map((att, idx) => `
                <span class="du-attachment-chip">
                  <a href="${esc(att.fileUrl)}" target="_blank" rel="noopener">${esc(att.fileName)}</a>
                  ${state.canEdit ? `<button type="button" style="border:none; background:none; cursor:pointer; font-weight:800;" onclick="window.BrickDailyUpdate.removeAttachment(${idx})">&times;</button>` : ''}
                </span>`).join('')}
            </div>` : ''}
          <textarea id="du-additional-notes" class="du-textarea" rows="2" ${readonlyAttr} placeholder="Optional notes or context for your lead..." oninput="window.BrickDailyUpdate.onFieldInput('additionalNotes', this.value)">${esc(state.additionalNotes)}</textarea>
        </section>

        ${existingCommentsHtml}
      </div>

      <div class="du-modal-footer">
        <span class="du-autosave-indicator" id="du-autosave-indicator">${esc(state.autosaveLabel)}</span>
        <div class="du-footer-actions">
          <button type="button" class="du-btn-ghost" onclick="window.BrickDailyUpdate.close()">Close</button>
          ${state.canEdit && !state.canResubmit ? `<button type="button" class="du-btn-draft" onclick="window.BrickDailyUpdate.save(false, true)">Save draft</button>` : ''}
          ${state.canResubmit ? `<button type="button" class="du-btn-submit" onclick="window.BrickDailyUpdate.resubmit()">Resubmit update</button>` : ''}
          ${state.canEdit && !state.canResubmit ? `<button type="button" class="du-btn-submit" onclick="window.BrickDailyUpdate.save(true, false)">Submit update</button>` : ''}
        </div>
      </div>
    `;
  }

  function buildPayload(statusOverride, isAutosave) {
    const completedTasks = [];
    state.completedTaskIds.forEach((val, taskId) => {
      completedTasks.push({ taskId, markCompleted: !!val.markCompleted });
    });
    const inProgressTasks = Array.from(state.inProgressTaskIds).map(taskId => ({ taskId, markCompleted: false }));

    return {
      projectId: state.selectedProjectId || null,
      reportDate: state.context?.reportDate || null,
      completedSummary: state.completedSummary,
      workCompleted: state.completedSummary,
      otherWorkCompleted: state.otherWorkCompleted,
      progressSummary: state.progressSummary,
      tomorrowPlan: state.tomorrowPlan,
      workPlanned: state.tomorrowPlan,
      additionalNotes: state.additionalNotes,
      workingHoursLabel: state.workingHoursLabel,
      totalWorkMinutes: state.context?.trackedWorkMinutesToday || 0,
      hasBlockers: state.hasBlockers,
      blockerItems: state.hasBlockers ? state.blockerItems.map(b => ({
        id: b.id || null,
        title: b.title || '',
        description: b.description || '',
        relatedTaskId: b.relatedTaskId || null,
        category: b.category || 'TECHNICAL_ISSUE',
        severity: b.severity || 'MEDIUM',
        assistanceNeeded: b.assistanceNeeded || null,
        assistanceFromUserId: b.assistanceFromUserId || null,
        assistanceFromTeamId: b.assistanceFromTeamId || null,
        expectedResolutionDate: b.expectedResolutionDate || null,
        attachmentUrl: b.attachmentUrl || null,
        attachmentName: b.attachmentName || null
      })) : [],
      completedTasks,
      inProgressTasks,
      attachments: state.attachments,
      moodTag: state.moodTag,
      status: statusOverride,
      autosave: !!isAutosave
    };
  }

  function scheduleAutosave() {
    if (!state.canEdit || state.canResubmit) return;
    if (state.status !== 'NOT_STARTED' && state.status !== 'DRAFT' && state.status !== 'PENDING_SUBMISSION') return;
    if (state.autosaveTimer) clearTimeout(state.autosaveTimer);
    state.autosaveLabel = 'Saving draft...';
    const ind = document.getElementById('du-autosave-indicator');
    if (ind) ind.textContent = state.autosaveLabel;
    state.autosaveTimer = setTimeout(() => {
      BrickDailyUpdate.save(false, false, true);
    }, 1200);
  }

  const BrickDailyUpdate = {
    async open(options = {}) {
      const backdrop = ensureModalRoot();
      backdrop.classList.remove('hidden');
      state.onSuccessCallback = typeof options.onSuccess === 'function' ? options.onSuccess : null;
      const shell = document.getElementById('brick-daily-update-shell');
      if (shell) {
        shell.innerHTML = `<div style="padding:3rem 1.5rem; text-align:center; color:#5C574F; font-weight:600;">Loading your Daily Update workspace...</div>`;
      }

      try {
        const params = new URLSearchParams();
        if (options.projectId) params.set('projectId', options.projectId);
        if (options.date) params.set('date', options.date);
        const res = await fetch(`/api/daily-updates/my/today?${params.toString()}`);
        if (!res.ok) throw new Error(`HTTP ${res.status}`);
        const ctx = await res.json();
        hydrateStateFromContext(ctx, options.updateId);

        if (options.updateId && (!ctx.currentUpdate || ctx.currentUpdate.id !== options.updateId)) {
          const detailRes = await fetch(`/api/daily-updates/${encodeURIComponent(options.updateId)}`);
          if (detailRes.ok) {
            ctx.currentUpdate = await detailRes.json();
            if (ctx.currentUpdate.projectId) {
              state.selectedProjectId = ctx.currentUpdate.projectId;
            }
            hydrateStateFromContext(ctx, options.updateId);
          }
        }
        renderModal();
      } catch (err) {
        console.error('Failed to open Daily Update modal:', err);
        toast('Could not load Daily Update form');
        this.close();
      }
    },

    close() {
      if (state.autosaveTimer) {
        clearTimeout(state.autosaveTimer);
        state.autosaveTimer = null;
      }
      const backdrop = document.getElementById('brick-daily-update-backdrop');
      if (backdrop) backdrop.classList.add('hidden');
    },

    async switchProject(projectId) {
      await this.open({ projectId, onSuccess: state.onSuccessCallback });
    },

    onFieldInput(field, val) {
      state[field] = val;
      scheduleAutosave();
    },

    toggleCompletedTask(taskId, checked) {
      if (checked) {
        const task = (state.context?.projectTasks || []).find(t => t.id === taskId);
        state.completedTaskIds.set(taskId, { markCompleted: !!(task && task.canComplete && task.status !== 'COMPLETED') });
      } else {
        state.completedTaskIds.delete(taskId);
      }
      renderModal();
      scheduleAutosave();
    },

    toggleMarkTaskComplete(taskId, checked) {
      if (state.completedTaskIds.has(taskId)) {
        state.completedTaskIds.set(taskId, { markCompleted: !!checked });
        scheduleAutosave();
      }
    },

    toggleInProgressTask(taskId) {
      if (!state.canEdit) return;
      if (state.inProgressTaskIds.has(taskId)) {
        state.inProgressTaskIds.delete(taskId);
      } else {
        state.inProgressTaskIds.add(taskId);
      }
      renderModal();
      scheduleAutosave();
    },

    toggleOtherWork() {
      state.showOtherWork = !state.showOtherWork;
      renderModal();
    },

    setHasBlockers(flag) {
      if (!state.canEdit) return;
      state.hasBlockers = !!flag;
      if (state.hasBlockers && state.blockerItems.length === 0) {
        state.blockerItems.push(emptyBlocker());
      }
      renderModal();
      scheduleAutosave();
    },

    addBlocker() {
      state.blockerItems.push(emptyBlocker());
      renderModal();
    },

    removeBlocker(idx) {
      state.blockerItems.splice(idx, 1);
      renderModal();
      scheduleAutosave();
    },

    updateBlockerField(idx, field, value) {
      if (!state.blockerItems[idx]) return;
      state.blockerItems[idx][field] = value;
      scheduleAutosave();
    },

    setMood(mood) {
      if (!state.canEdit) return;
      state.moodTag = mood;
      renderModal();
      scheduleAutosave();
    },

    autofillCompleted() {
      const done = (state.context?.projectTasks || []).filter(t => t.status === 'COMPLETED');
      if (done.length === 0) {
        toast('Select tasks from the list above to include completed work');
        return;
      }
      done.forEach(t => state.completedTaskIds.set(t.id, { markCompleted: false }));
      state.completedSummary = done.map(t => `• ${t.taskCode} — ${t.title}`).join('\n');
      renderModal();
      scheduleAutosave();
    },

    async uploadAttachment(inputEl) {
      const file = inputEl?.files?.[0];
      if (!file) return;
      const fd = new FormData();
      fd.append('file', file);
      try {
        const res = await fetch('/api/daily-updates/attachments', {
          method: 'POST',
          headers: window.Api?.csrfHeaders ? window.Api.csrfHeaders() : {},
          body: fd
        });
        if (!res.ok) throw new Error('Upload failed');
        const uploaded = await res.json();
        state.attachments.push({
          fileName: uploaded.fileName,
          fileUrl: uploaded.url,
          contentType: uploaded.contentType,
          fileSizeBytes: uploaded.fileSizeBytes || 0
        });
        renderModal();
        scheduleAutosave();
      } catch (err) {
        toast(err.message || 'Could not upload attachment');
      }
    },

    removeAttachment(idx) {
      state.attachments.splice(idx, 1);
      renderModal();
      scheduleAutosave();
    },

    async save(isSubmit, closeAfterDraft = false, silentAutosave = false) {
      if (state.isSaving) return;
      state.isSaving = true;
      try {
        const targetStatus = isSubmit ? 'SUBMITTED' : 'DRAFT';
        const payload = buildPayload(targetStatus, silentAutosave);
        let url = state.selectedProjectId
          ? `/api/projects/${encodeURIComponent(state.selectedProjectId)}/daily-updates`
          : '/api/daily-updates';
        let method = 'POST';
        if (state.updateId && !isSubmit) {
          url = `/api/daily-updates/${encodeURIComponent(state.updateId)}`;
          method = 'PUT';
        }

        const res = await fetch(url, {
          method,
          headers: window.Api?.csrfHeaders ? window.Api.csrfHeaders({ 'Content-Type': 'application/json' }) : { 'Content-Type': 'application/json' },
          body: JSON.stringify(payload)
        });
        const data = await res.json().catch(() => ({}));
        if (!res.ok) {
          throw new Error(data.message || `Server returned ${res.status}`);
        }

        state.updateId = data.id;
        state.status = data.status;
        state.canEdit = data.canEdit !== false;
        state.canResubmit = !!data.canResubmit;

        if (silentAutosave) {
          state.autosaveLabel = `Saved automatically as a draft at ${data.formattedTime || 'now'}`;
          const ind = document.getElementById('du-autosave-indicator');
          if (ind) ind.textContent = state.autosaveLabel;
          return;
        }

        toast(isSubmit
          ? (data.late ? 'Daily update submitted (marked Late after cutoff)' : 'Daily update submitted successfully')
          : 'Daily update draft saved');

        if (typeof window.refreshDashboardData === 'function') {
          await window.refreshDashboardData();
        }
        if (state.onSuccessCallback) {
          await state.onSuccessCallback(data);
        }
        if (isSubmit || closeAfterDraft) {
          this.close();
        } else {
          renderModal();
        }
      } catch (err) {
        if (!silentAutosave) {
          toast(err.message || 'Could not save daily update');
        }
      } finally {
        state.isSaving = false;
      }
    },

    async resubmit() {
      if (!state.updateId || state.isSaving) return;
      state.isSaving = true;
      try {
        const payload = buildPayload('RESUBMITTED', false);
        const res = await fetch(`/api/daily-updates/${encodeURIComponent(state.updateId)}/resubmit`, {
          method: 'POST',
          headers: window.Api?.csrfHeaders ? window.Api.csrfHeaders({ 'Content-Type': 'application/json' }) : { 'Content-Type': 'application/json' },
          body: JSON.stringify(payload)
        });
        const data = await res.json().catch(() => ({}));
        if (!res.ok) throw new Error(data.message || `Server returned ${res.status}`);
        toast('Daily update resubmitted');
        if (typeof window.refreshDashboardData === 'function') {
          await window.refreshDashboardData();
        }
        if (state.onSuccessCallback) {
          await state.onSuccessCallback(data);
        }
        this.close();
      } catch (err) {
        toast(err.message || 'Could not resubmit daily update');
      } finally {
        state.isSaving = false;
      }
    },

    async postComment() {
      const inp = document.getElementById('du-quick-comment-input');
      const body = inp ? inp.value.trim() : '';
      if (!body || !state.updateId) return;
      try {
        const res = await fetch(`/api/daily-updates/${encodeURIComponent(state.updateId)}/comments`, {
          method: 'POST',
          headers: window.Api?.csrfHeaders ? window.Api.csrfHeaders({ 'Content-Type': 'application/json' }) : { 'Content-Type': 'application/json' },
          body: JSON.stringify({ body })
        });
        if (!res.ok) throw new Error('Failed to post comment');
        await this.open({ projectId: state.selectedProjectId, updateId: state.updateId, onSuccess: state.onSuccessCallback });
      } catch (err) {
        toast(err.message || 'Could not post comment');
      }
    }
  };

  window.BrickDailyUpdate = BrickDailyUpdate;
})(window);
