/**
 * Brick — Log Work Time Modal (/pages/profile-page/modals/log-time-modal.js)
 */
(function (global) {
  'use strict';

  function todayIsoLocal() {
    const now = new Date();
    const y = now.getFullYear();
    const m = String(now.getMonth() + 1).padStart(2, '0');
    const d = String(now.getDate()).padStart(2, '0');
    return `${y}-${m}-${d}`;
  }

  function formatMinsPreview(mins) {
    const n = Number(mins || 0);
    if (!Number.isFinite(n) || n <= 0) return '0h';
    const h = Math.floor(n / 60);
    const m = n % 60;
    if (h > 0 && m > 0) return `${h}h ${m}m`;
    if (h > 0) return `${h}h`;
    return `${m}m`;
  }

  function open(filterOptions = {}, callbacks = {}) {
    const backdrop = document.getElementById('profile-modal-backdrop');
    const body = document.getElementById('profile-modal-body');
    const titleEl = document.getElementById('profile-modal-title');
    const eyebrowEl = document.getElementById('profile-modal-eyebrow');
    if (!backdrop || !body) return;

    const projects = Array.isArray(filterOptions?.projects) ? filterOptions.projects : [];
    const tasks = Array.isArray(filterOptions?.assignableTasks) ? filterOptions.assignableTasks : [];

    eyebrowEl.textContent = 'WORK TIME LOGGING';
    titleEl.textContent = 'Log Time Entry';

    body.innerHTML = `
      <form id="log-time-form" class="profile-form-grid">
        <div class="profile-field">
          <label class="profile-label" for="lt-category">Activity Category</label>
          <select id="lt-category" class="profile-select">
            <option value="TASK">Task Work</option>
            <option value="PROJECT">Project Work</option>
            <option value="MEETING">Meeting</option>
            <option value="OTHER">Other Work</option>
          </select>
        </div>

        <div class="profile-field">
          <label class="profile-label" for="lt-date">Entry Date *</label>
          <input id="lt-date" type="date" class="profile-input" value="${escapeHtml(todayIsoLocal())}" required>
        </div>

        <div class="profile-field">
          <label class="profile-label" for="lt-project">Project (optional)</label>
          <select id="lt-project" class="profile-select">
            <option value="">— No linked project —</option>
            ${projects.map((p) => `<option value="${escapeHtml(p.id)}">${escapeHtml(p.name)}${p.projectCode ? ` (${escapeHtml(p.projectCode)})` : ''}</option>`).join('')}
          </select>
        </div>

        <div class="profile-field">
          <label class="profile-label" for="lt-task">Task (optional)</label>
          <select id="lt-task" class="profile-select">
            <option value="">— No linked task —</option>
            ${tasks.map((t) => `<option value="${escapeHtml(t.id)}" data-project-id="${escapeHtml(t.projectId || '')}">${escapeHtml(t.title)}${t.projectName ? ` · ${escapeHtml(t.projectName)}` : ''}</option>`).join('')}
          </select>
        </div>

        <div class="profile-field profile-field--full">
          <label class="profile-label" for="lt-minutes">Duration (minutes) * <span id="lt-duration-preview" style="font-weight:500;color:var(--dash-text-muted);margin-left:0.35rem;">(1h)</span></label>
          <div style="display:flex;gap:0.5rem;align-items:center;flex-wrap:wrap;">
            <input id="lt-minutes" type="number" min="1" max="1440" value="60" class="profile-input" style="max-width:160px;" required>
            <button type="button" class="profile-filter-pill" data-mins="30">30m</button>
            <button type="button" class="profile-filter-pill active" data-mins="60">1h</button>
            <button type="button" class="profile-filter-pill" data-mins="120">2h</button>
            <button type="button" class="profile-filter-pill" data-mins="240">4h</button>
            <label style="display:inline-flex;align-items:center;gap:0.4rem;font-size:0.84rem;font-weight:600;margin-left:auto;cursor:pointer;">
              <input id="lt-billable" type="checkbox" checked> Billable work
            </label>
          </div>
        </div>

        <div class="profile-field profile-field--full">
          <label class="profile-label" for="lt-description">Work Summary / Notes</label>
          <textarea id="lt-description" class="profile-textarea" rows="3" maxlength="500" placeholder="What did you accomplish during this time?"></textarea>
        </div>

        <div class="profile-field profile-field--full" id="lt-error-box" style="display:none;color:#DC2626;font-size:0.82rem;font-weight:600;"></div>

        <div class="profile-field profile-field--full" style="display:flex;justify-content:space-between;align-items:center;gap:0.65rem;flex-wrap:wrap;">
          <span class="profile-item-sub">New entries submit as <strong>PENDING</strong> until approved in your weekly timesheet.</span>
          <div style="display:flex;gap:0.65rem;">
            <button type="button" class="profile-btn-secondary" data-close-profile-modal>Cancel</button>
            <button type="submit" class="profile-btn-primary" id="lt-submit-btn">Save Time Entry</button>
          </div>
        </div>
      </form>
    `;

    backdrop.classList.add('open');

    const minsInput = document.getElementById('lt-minutes');
    const previewEl = document.getElementById('lt-duration-preview');
    const taskSelect = document.getElementById('lt-task');
    const projSelect = document.getElementById('lt-project');

    const updatePreview = () => {
      previewEl.textContent = `(${formatMinsPreview(minsInput.value)})`;
    };
    minsInput?.addEventListener('input', updatePreview);

    body.querySelectorAll('[data-mins]').forEach((btn) => {
      btn.addEventListener('click', () => {
        body.querySelectorAll('[data-mins]').forEach((b) => b.classList.remove('active'));
        btn.classList.add('active');
        minsInput.value = btn.dataset.mins;
        updatePreview();
      });
    });

    taskSelect?.addEventListener('change', () => {
      const selected = taskSelect.options[taskSelect.selectedIndex];
      const pid = selected?.dataset?.projectId;
      if (pid && projSelect) {
        projSelect.value = pid;
      }
    });

    document.getElementById('log-time-form')?.addEventListener('submit', async (e) => {
      e.preventDefault();
      const btn = document.getElementById('lt-submit-btn');
      const errBox = document.getElementById('lt-error-box');
      errBox.style.display = 'none';
      btn.disabled = true;
      btn.textContent = 'Saving...';

      try {
        const entry = await ProfileApi.logTimeEntry({
          activityCategory: document.getElementById('lt-category').value,
          entryDate: document.getElementById('lt-date').value,
          projectId: document.getElementById('lt-project').value || null,
          taskId: document.getElementById('lt-task').value || null,
          durationMinutes: Number(document.getElementById('lt-minutes').value),
          billable: Boolean(document.getElementById('lt-billable').checked),
          description: document.getElementById('lt-description').value.trim() || null
        });
        backdrop.classList.remove('open');
        callbacks.onSaved?.(entry);
      } catch (err) {
        errBox.textContent = err.message || 'Could not log time entry.';
        errBox.style.display = 'block';
        callbacks.onError?.(err.message);
      } finally {
        btn.disabled = false;
        btn.textContent = 'Save Time Entry';
      }
    });
  }

  global.LogTimeModal = { open };
})(window);
