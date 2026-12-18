/**
 * Brick — Shared Notification Preferences Renderer (notification-preferences.js)
 * Reusable across:
 *   1. /pages/settings/notifications/notifications.html (standalone)
 *   2. /pages/settings/settings.html?tab=notifications (integrated tab)
 *   3. /pages/inbox/inbox.html (quick slide-over / modal)
 */
window.BrickNotificationPrefs = (function () {
  'use strict';

  function esc(str) { return window.BrickUtils ? window.BrickUtils.esc(str) : String(str ?? ''); }

  async function fetchPreferences() {
    const res = await fetch('/api/settings/notifications');
    if (!res.ok) {
      throw new Error(`Failed to load notification preferences (HTTP ${res.status})`);
    }
    return res.json();
  }

  async function savePreferences(payload) {
    const res = await fetch('/api/settings/notifications', {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload)
    });
    if (!res.ok) {
      const text = await res.text().catch(() => '');
      throw new Error(text || `Failed to save preferences (HTTP ${res.status})`);
    }
    return res.json();
  }

  async function unmuteThread(threadId) {
    const res = await fetch(`/api/inbox/threads/${encodeURIComponent(threadId)}/mute`, {
      method: 'DELETE'
    });
    if (!res.ok) {
      throw new Error(`Failed to unmute thread (HTTP ${res.status})`);
    }
  }

  const CATEGORY_ROWS = [
    { key: 'notifyTasks', label: 'Task assignments & status changes', desc: 'Assigned tasks, due date updates, review requests, and completions.' },
    { key: 'notifyDeadlines', label: 'Project & task deadlines and overdue alerts', desc: 'Upcoming deadline countdowns, due-today reminders, and overdue alerts.' },
    { key: 'notifyMilestones', label: 'Project milestones', desc: 'Upcoming milestone reminders, overdue milestones, and completions.' },
    { key: 'notifyCalendar', label: 'Calendar & meeting updates', desc: 'Meeting updates, schedule changes, and cancelled calendar events.' },
    { key: 'notifyMentions', label: 'Mentions & comments', desc: 'Direct @mentions, replies, and comment threads where you are tagged.' },
    { key: 'notifyProjects', label: 'Project updates & lifecycle', desc: 'Project creations, team/lead updates, status changes, and handoffs.' },
    { key: 'notifyApprovals', label: 'Approvals & action requests', desc: 'Requests waiting on your approval or review decision.' },
    { key: 'notifyDecisions', label: 'Project decisions & sign-offs', desc: 'Pending project decisions and completed decision notices.' },
    { key: 'notifyTeams', label: 'Team roster changes', desc: 'Team membership additions, transfers, and lead changes.' },
    { key: 'notifyDepartments', label: 'Department updates', desc: 'Department head assignments and unit organizational updates.' },
    { key: 'notifyEmployees', label: 'Employee invitations & onboarding', desc: 'Workspace invitations, onboarding completions, and status updates.' },
    { key: 'notifyDocuments', label: 'Documents & deliverables', desc: 'Shared specification updates and document uploads.' },
    { key: 'notifyOwnerDeadlines', label: 'Deadline alerts for projects I own', desc: 'Notify me on upcoming/overdue milestones and tasks in projects I own.' },
    { key: 'notifyLeadDeadlines', label: 'Deadline alerts for teams I lead', desc: 'Notify me as Team Lead when team deadlines approach or go overdue.' },
    { key: 'notifySystem', label: 'System & security alerts', desc: 'Mandatory workspace security notices and permission changes.', locked: true }
  ];

  async function mount(containerEl, options = {}) {
    if (!containerEl) return;
    const onToast = typeof options.onToast === 'function' ? options.onToast : () => {};
    containerEl.innerHTML = `<div style="padding:20px;color:var(--dash-text-muted);font-size:13px;">Loading notification preferences...</div>`;

    let prefs;
    try {
      prefs = await fetchPreferences();
    } catch (err) {
      containerEl.innerHTML = `<div style="padding:20px;color:#b91c1c;font-size:13px;">${esc(err.message)}</div>`;
      return;
    }

    render(containerEl, prefs, options, onToast);
  }

  function render(containerEl, prefs, options, onToast) {
    const compact = Boolean(options.compact);
    const muted = Array.isArray(prefs.mutedThreads) ? prefs.mutedThreads : [];

    containerEl.innerHTML = `
      <div class="bnp-shell ${compact ? 'bnp-compact' : ''}">
        <div class="bnp-card">
          <div class="bnp-card-head">
            <div>
              <div class="bnp-eyebrow">01 / EVENT CATEGORIES</div>
              <h3 class="bnp-title">Choose what enters your Inbox</h3>
            </div>
            <label class="bnp-inline-toggle">
              <input type="checkbox" data-pref-key="inAppEnabled" ${prefs.inAppEnabled ? 'checked' : ''}>
              <span>In-App Inbox Enabled</span>
            </label>
          </div>
          <div class="bnp-list">
            ${CATEGORY_ROWS.map(row => `
              <div class="bnp-row ${row.locked ? 'bnp-row-locked' : ''}">
                <div class="bnp-row-info">
                  <div class="bnp-row-title">
                    ${esc(row.label)}
                    ${row.locked ? '<span class="bnp-lock-badge">Required</span>' : ''}
                  </div>
                  <div class="bnp-row-desc">${esc(row.desc)}</div>
                </div>
                <label class="bnp-switch">
                  <input type="checkbox" data-pref-key="${row.key}" ${(row.locked || prefs[row.key]) ? 'checked' : ''} ${row.locked ? 'disabled' : ''}>
                  <span class="bnp-slider"></span>
                </label>
              </div>
            `).join('')}
          </div>
        </div>

        <div class="bnp-card">
          <div class="bnp-card-head">
            <div>
              <div class="bnp-eyebrow">02 / DELIVERY, QUIET HOURS &amp; AUDIO</div>
              <h3 class="bnp-title">Timing &amp; focus schedule</h3>
            </div>
          </div>

          <div class="bnp-grid">
            <label class="bnp-field">
              <span class="bnp-field-label">Digest Frequency (Phase 4 Preview)</span>
              <select class="bnp-input" data-pref-val="digestFrequency">
                <option value="IMMEDIATE" ${prefs.digestFrequency === 'IMMEDIATE' ? 'selected' : ''}>Immediate (Real-Time)</option>
                <option value="HOURLY" ${prefs.digestFrequency === 'HOURLY' ? 'selected' : ''}>Hourly Summary</option>
                <option value="DAILY" ${prefs.digestFrequency === 'DAILY' ? 'selected' : ''}>Daily Digest</option>
                <option value="WEEKLY" ${prefs.digestFrequency === 'WEEKLY' ? 'selected' : ''}>Weekly Digest</option>
              </select>
            </label>

            <label class="bnp-field">
              <span class="bnp-field-label">Timezone</span>
              <select class="bnp-input" data-pref-val="timezone">
                ${['UTC', 'Asia/Kolkata', 'America/New_York', 'America/Los_Angeles', 'Europe/London', 'Europe/Berlin', 'Asia/Singapore']
                  .map(tz => `<option value="${tz}" ${prefs.timezone === tz ? 'selected' : ''}>${tz}</option>`).join('')}
              </select>
            </label>
          </div>

          <div class="bnp-list" style="margin-top:14px;">
            <div class="bnp-row">
              <div class="bnp-row-info">
                <div class="bnp-row-title">Sound effects on urgent alerts</div>
                <div class="bnp-row-desc">Subtle notification chime when high-priority actions arrive.</div>
              </div>
              <label class="bnp-switch">
                <input type="checkbox" data-pref-key="soundEnabled" ${prefs.soundEnabled ? 'checked' : ''}>
                <span class="bnp-slider"></span>
              </label>
            </div>

            <div class="bnp-row">
              <div class="bnp-row-info">
                <div class="bnp-row-title">Do Not Disturb (Quiet Hours)</div>
                <div class="bnp-row-desc">Pause non-urgent badges during your quiet schedule.</div>
              </div>
              <label class="bnp-switch">
                <input type="checkbox" data-pref-key="dndEnabled" ${prefs.dndEnabled ? 'checked' : ''}>
                <span class="bnp-slider"></span>
              </label>
            </div>
          </div>

          <div class="bnp-grid" style="margin-top:12px;">
            <label class="bnp-field">
              <span class="bnp-field-label">DND Start</span>
              <input type="time" class="bnp-input" data-pref-val="dndStart" value="${esc(prefs.dndStart || '22:00')}">
            </label>
            <label class="bnp-field">
              <span class="bnp-field-label">DND End</span>
              <input type="time" class="bnp-input" data-pref-val="dndEnd" value="${esc(prefs.dndEnd || '08:00')}">
            </label>
            <label class="bnp-field">
              <span class="bnp-field-label">Working Hours Start</span>
              <input type="time" class="bnp-input" data-pref-val="workingHoursStart" value="${esc(prefs.workingHoursStart || '09:00')}">
            </label>
            <label class="bnp-field">
              <span class="bnp-field-label">Working Hours End</span>
              <input type="time" class="bnp-input" data-pref-val="workingHoursEnd" value="${esc(prefs.workingHoursEnd || '18:00')}">
            </label>
          </div>
        </div>

        <div class="bnp-card">
          <div class="bnp-card-head">
            <div>
              <div class="bnp-eyebrow">03 / MUTED THREADS (${muted.length})</div>
              <h3 class="bnp-title">Muted discussions</h3>
            </div>
          </div>
          ${muted.length === 0
            ? '<div class="bnp-empty">No muted threads. You can mute noisy threads directly from Inbox.</div>'
            : `<div class="bnp-muted-list">
                ${muted.map(m => `
                  <div class="bnp-muted-item">
                    <div>
                      <div class="bnp-row-title">${esc(m.threadTitle || 'Muted Thread')}</div>
                      <div class="bnp-row-desc">${esc(m.entityType || 'THREAD')} ${m.mutedUntil ? '· Until ' + new Date(m.mutedUntil).toLocaleString() : '· Indefinitely muted'}</div>
                    </div>
                    <button type="button" class="bnp-btn-secondary" data-unmute-thread="${esc(m.threadId)}">Unmute</button>
                  </div>
                `).join('')}
              </div>`
          }
        </div>

        ${prefs.canConfigureOrgDeadlines ? `
        <div class="bnp-card">
          <div class="bnp-card-head">
            <div>
              <div class="bnp-eyebrow">04 / ADMIN DEADLINE SCHEDULE</div>
              <h3 class="bnp-title">Workspace reminder intervals &amp; recipients</h3>
            </div>
          </div>
          <div class="bnp-grid">
            <label class="bnp-field">
              <span class="bnp-field-label">Project Reminder Days Before Due Date</span>
              <input type="text" class="bnp-input" data-pref-val="projectReminderDays" value="${esc(prefs.projectReminderDays || '14,7,3,1,0')}" placeholder="14,7,3,1,0">
            </label>
            <label class="bnp-field">
              <span class="bnp-field-label">Task &amp; Milestone Reminder Days</span>
              <input type="text" class="bnp-input" data-pref-val="taskReminderDays" value="${esc(prefs.taskReminderDays || '3,1,0')}" placeholder="3,1,0">
            </label>
            <label class="bnp-field">
              <span class="bnp-field-label">Default Recipient Policy</span>
              <select class="bnp-input" data-pref-val="deadlineRecipientPolicy">
                <option value="ASSIGNED_AND_LEADERS" ${prefs.deadlineRecipientPolicy !== 'ASSIGNED_ONLY' ? 'selected' : ''}>Assigned Employees + Project Owner &amp; Team Lead</option>
                <option value="ASSIGNED_ONLY" ${prefs.deadlineRecipientPolicy === 'ASSIGNED_ONLY' ? 'selected' : ''}>Assigned Employees Only</option>
              </select>
            </label>
            <label class="bnp-field" style="justify-content:center;">
              <span class="bnp-field-label">Overdue Alerts</span>
              <span class="bnp-inline-toggle">
                <input type="checkbox" data-pref-key="overdueRemindersEnabled" ${prefs.overdueRemindersEnabled !== false ? 'checked' : ''}>
                <span>Send overdue reminders after due date</span>
              </span>
            </label>
          </div>
        </div>` : ''}

        <div class="bnp-actions-bar">
          ${options.fullPageUrl ? `<a class="bnp-link-full" href="${esc(options.fullPageUrl)}">Open full Notification Preferences page &rarr;</a>` : '<span></span>'}
          <button type="button" class="bnp-btn-primary" id="bnp-save-btn">Save Notification Preferences</button>
        </div>
      </div>
    `;

    injectStyles();

    const saveBtn = containerEl.querySelector('#bnp-save-btn');
    if (saveBtn) {
      saveBtn.addEventListener('click', async () => {
        saveBtn.disabled = true;
        saveBtn.textContent = 'Saving...';
        try {
          const payload = { ...prefs };
          containerEl.querySelectorAll('[data-pref-key]').forEach(el => {
            const k = el.getAttribute('data-pref-key');
            payload[k] = el.checked;
          });
          containerEl.querySelectorAll('[data-pref-val]').forEach(el => {
            const k = el.getAttribute('data-pref-val');
            payload[k] = el.value;
          });
          payload.notifySystem = true;
          const updated = await savePreferences(payload);
          onToast('Notification preferences saved');
          if (typeof options.onSaved === 'function') options.onSaved(updated);
        } catch (err) {
          onToast(err.message || 'Failed to save preferences');
        } finally {
          saveBtn.disabled = false;
          saveBtn.textContent = 'Save Notification Preferences';
        }
      });
    }

    containerEl.querySelectorAll('[data-unmute-thread]').forEach(btn => {
      btn.addEventListener('click', async () => {
        const tid = btn.getAttribute('data-unmute-thread');
        try {
          await unmuteThread(tid);
          onToast('Thread unmuted');
          await mount(containerEl, options);
          if (typeof options.onSaved === 'function') options.onSaved();
        } catch (err) {
          onToast(err.message || 'Failed to unmute thread');
        }
      });
    });
  }

  function injectStyles() {
    if (document.getElementById('brick-notif-prefs-css')) return;
    const style = document.createElement('style');
    style.id = 'brick-notif-prefs-css';
    style.textContent = `
      .bnp-shell { display: flex; flex-direction: column; gap: 18px; }
      .bnp-card {
        background: var(--dash-surface, #fff);
        border: 1px solid var(--dash-border, #e7e5e0);
        border-radius: 16px;
        padding: 20px 22px;
      }
      .bnp-card-head {
        display: flex; align-items: center; justify-content: space-between; gap: 12px;
        margin-bottom: 14px;
      }
      .bnp-eyebrow {
        font-size: 10px; font-weight: 800; letter-spacing: 0.12em;
        color: var(--dash-text-muted, #6f6c66); text-transform: uppercase; margin-bottom: 4px;
      }
      .bnp-title { margin: 0; font-size: 16px; font-weight: 800; color: var(--dash-text-primary, #111); }
      .bnp-list { display: flex; flex-direction: column; divide-y: 1px solid #f0ede7; }
      .bnp-row {
        display: flex; align-items: center; justify-content: space-between; gap: 16px;
        padding: 11px 0; border-top: 1px solid var(--dash-border, #eeeae3);
      }
      .bnp-row:first-child { border-top: none; }
      .bnp-row-title { font-size: 13.5px; font-weight: 700; color: var(--dash-text-primary, #141414); display: flex; align-items: center; gap: 8px; }
      .bnp-row-desc { font-size: 12px; color: var(--dash-text-muted, #6f6c66); margin-top: 2px; }
      .bnp-lock-badge {
        font-size: 10px; font-weight: 800; text-transform: uppercase; letter-spacing: 0.06em;
        padding: 2px 7px; border-radius: 999px; background: #ede9fe; color: #5b21b6;
      }
      .bnp-switch { position: relative; display: inline-block; width: 40px; height: 22px; flex-shrink: 0; }
      .bnp-switch input { opacity: 0; width: 0; height: 0; }
      .bnp-slider {
        position: absolute; inset: 0; cursor: pointer; background: #d6d3cd; border-radius: 999px; transition: .2s;
      }
      .bnp-slider::before {
        content: ""; position: absolute; height: 16px; width: 16px; left: 3px; bottom: 3px;
        background: #fff; border-radius: 50%; transition: .2s;
      }
      .bnp-switch input:checked + .bnp-slider { background: #141414; }
      .bnp-switch input:checked + .bnp-slider::before { transform: translateX(18px); }
      .bnp-switch input:disabled + .bnp-slider { opacity: 0.55; cursor: not-allowed; }
      .bnp-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; }
      .bnp-field { display: flex; flex-direction: column; gap: 5px; }
      .bnp-field-label { font-size: 11px; font-weight: 700; color: var(--dash-text-muted, #6f6c66); text-transform: uppercase; letter-spacing: 0.06em; }
      .bnp-input {
        height: 38px; padding: 0 12px; border-radius: 10px;
        border: 1px solid var(--dash-border, #ddd8cf); background: var(--dash-bg-canvas, #fbfaf7);
        font-size: 13px; color: var(--dash-text-primary, #111);
      }
      .bnp-inline-toggle { display: inline-flex; align-items: center; gap: 8px; font-size: 12px; font-weight: 700; cursor: pointer; }
      .bnp-muted-list { display: flex; flex-direction: column; gap: 10px; }
      .bnp-muted-item {
        display: flex; align-items: center; justify-content: space-between; gap: 12px;
        padding: 10px 12px; border-radius: 10px; background: var(--dash-bg-canvas, #faf8f4);
        border: 1px solid var(--dash-border, #eeeae3);
      }
      .bnp-empty { font-size: 12.5px; color: var(--dash-text-muted, #6f6c66); padding: 8px 0; }
      .bnp-actions-bar { display: flex; align-items: center; justify-content: space-between; gap: 12px; padding-top: 4px; }
      .bnp-link-full { font-size: 12.5px; font-weight: 700; color: var(--dash-text-primary, #141414); text-decoration: underline; }
      .bnp-btn-primary {
        background: var(--dash-accent-lime, #d9f94e); color: #111; border: 1px solid #c5e63a;
        padding: 10px 18px; border-radius: 12px; font-weight: 800; font-size: 13px; cursor: pointer;
      }
      .bnp-btn-secondary {
        background: #fff; border: 1px solid var(--dash-border, #ddd8cf);
        padding: 6px 12px; border-radius: 8px; font-size: 12px; font-weight: 700; cursor: pointer;
      }
      @media (max-width: 680px) { .bnp-grid { grid-template-columns: 1fr; } }
    `;
    document.head.appendChild(style);
  }

  return { mount, fetchPreferences, savePreferences, unmuteThread };
})();
