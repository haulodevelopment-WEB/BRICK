(function () {
  'use strict';

  let currentView = 'day';
  let currentDate = '';
  let serverToday = '';
  let editingId = null;
  let lastSummary = null;
  let availableProjects = [];
  let availableTasks = [];

  function esc(v) {
    return window.BrickUtils ? window.BrickUtils.esc(v) : String(v ?? '').replace(/[&<>"']/g, (c) => (
      { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]
    ));
  }

  function csrfHeaders(extra) {
    return window.Api && typeof window.Api.csrfHeaders === 'function'
      ? window.Api.csrfHeaders(extra || {})
      : Object.assign({}, extra || {});
  }

  function showToast(msg) {
    const el = document.getElementById('tm-toast');
    if (!el) return;
    el.textContent = msg;
    el.style.display = 'block';
    clearTimeout(showToast._t);
    showToast._t = setTimeout(() => { el.style.display = 'none'; }, 2600);
  }

  function fmtDuration(mins) {
    const m = Math.max(0, Number(mins || 0));
    const h = Math.floor(m / 60);
    const rem = m % 60;
    if (h === 0) return rem + 'm';
    if (rem === 0) return h + 'h';
    return h + 'h ' + rem + 'm';
  }

  function shiftIsoDate(iso, deltaDays) {
    const parts = String(iso).split('-').map(Number);
    const dt = new Date(Date.UTC(parts[0], parts[1] - 1, parts[2]));
    dt.setUTCDate(dt.getUTCDate() + deltaDays);
    return dt.toISOString().slice(0, 10);
  }

  function fmtShortDay(iso) {
    const parts = String(iso).split('-').map(Number);
    const dt = new Date(Date.UTC(parts[0], parts[1] - 1, parts[2]));
    return dt.toLocaleDateString(undefined, { weekday: 'short', month: 'short', day: 'numeric', timeZone: 'UTC' });
  }

  async function loadFragment(url, id) {
    const el = document.getElementById(id);
    if (!el) return;
    try {
      const res = await fetch(url + (url.includes('?') ? '&' : '?') + 't=' + Date.now());
      if (res.ok) el.innerHTML = await res.text();
    } catch (_) {}
  }

  async function loadOptions() {
    try {
      const [pRes, tRes] = await Promise.all([
        fetch('/api/projects', { credentials: 'same-origin' }),
        fetch('/api/tasks', { credentials: 'same-origin' })
      ]);
      if (pRes.ok) {
        const pd = await pRes.json();
        availableProjects = Array.isArray(pd) ? pd : (pd.data || pd.content || []);
      }
      if (tRes.ok) {
        const td = await tRes.json();
        availableTasks = Array.isArray(td) ? td : (td.data || td.content || []);
      }
    } catch (_) {}
    populateSelects('', '');
  }

  function populateSelects(selectedProjectId, selectedTaskId) {
    const projSel = document.getElementById('tm-project-select');
    const taskSel = document.getElementById('tm-task-select');
    if (projSel) {
      projSel.innerHTML = '<option value="">No project</option>' +
        availableProjects.map(p => `<option value="${esc(p.id)}" ${String(p.id) === String(selectedProjectId) ? 'selected' : ''}>${esc(p.name)}</option>`).join('');
    }
    if (taskSel) {
      const filteredTasks = selectedProjectId
        ? availableTasks.filter(t => !t.projectId || String(t.projectId) === String(selectedProjectId))
        : availableTasks;
      taskSel.innerHTML = '<option value="">No linked task</option>' +
        filteredTasks.map(t => `<option value="${esc(t.id)}" ${String(t.id) === String(selectedTaskId) ? 'selected' : ''}>${esc(t.title)}</option>`).join('');
    }
  }

  async function fetchSummary() {
    const params = new URLSearchParams({ view: currentView });
    if (currentDate) params.set('date', currentDate);
    const res = await fetch('/api/time-entries?' + params.toString(), { credentials: 'same-origin' });
    if (!res.ok) {
      showToast('Failed to load time entries');
      return;
    }
    const payload = await res.json();
    const data = payload.data || payload;
    lastSummary = data;
    serverToday = data.today || serverToday;
    if (!currentDate) currentDate = data.today || data.startDate;
    const dp = document.getElementById('tm-date-picker');
    if (dp) {
      dp.value = currentDate;
      if (serverToday) dp.max = serverToday;
    }
    renderSummary(data);
  }

  function renderSummary(data) {
    document.getElementById('btn-view-day')?.classList.toggle('active', data.view === 'day');
    document.getElementById('btn-view-week')?.classList.toggle('active', data.view === 'week');
    document.getElementById('tm-period-label').textContent = data.view === 'week' ? 'Week range' : 'Selected day';
    document.getElementById('tm-period-range').textContent = data.view === 'week'
      ? `${data.startDate.slice(5)} – ${data.endDate.slice(5)}`
      : fmtShortDay(data.startDate);
    document.getElementById('tm-total-duration').textContent = fmtDuration(data.totalMinutes);
    document.getElementById('tm-entry-count').textContent = String((data.entries || []).length);

    const barsEl = document.getElementById('tm-week-bars');
    if (data.view === 'week' && Array.isArray(data.dailyTotals)) {
      barsEl.style.display = 'grid';
      barsEl.innerHTML = data.dailyTotals.map(d => `
        <button type="button" class="tm-day-chip ${d.date === currentDate ? 'is-selected' : ''}" data-day="${esc(d.date)}">
          <div class="tm-day-chip-label">${esc(fmtShortDay(d.date))}</div>
          <div class="tm-day-chip-val">${esc(fmtDuration(d.totalMinutes))}</div>
        </button>
      `).join('');
      barsEl.querySelectorAll('[data-day]').forEach(btn => {
        btn.addEventListener('click', () => {
          currentView = 'day';
          currentDate = btn.getAttribute('data-day');
          fetchSummary();
        });
      });
    } else {
      barsEl.style.display = 'none';
      barsEl.innerHTML = '';
    }

    const groupsEl = document.getElementById('tm-groups');
    const groups = data.groups || [];
    if (groups.length === 0) {
      groupsEl.innerHTML = `
        <div class="tm-empty">
          <h3 style="margin:0 0 0.4rem;">No time logged yet</h3>
          <p style="margin:0 0 1rem;font-size:0.86rem;">Add manual entries by duration or start/end time.</p>
          <button type="button" class="tm-btn tm-btn--primary" id="btn-empty-log">+ Log Time</button>
        </div>
      `;
      document.getElementById('btn-empty-log')?.addEventListener('click', () => openModal());
      return;
    }

    groupsEl.innerHTML = groups.map(g => `
      <div class="tm-group-card">
        <div class="tm-group-head">
          <span class="tm-group-name">${esc(g.projectName)}</span>
          <span class="tm-group-total">${esc(fmtDuration(g.totalMinutes))}</span>
        </div>
        <div>
          ${(g.entries || []).map(e => `
            <div class="tm-entry-row">
              <span class="tm-entry-date">${esc(e.entryDate)}</span>
              <span class="tm-entry-window">${e.startTime && e.endTime ? `${esc(e.startTime.slice(0, 5))}–${esc(e.endTime.slice(0, 5))}` : 'Manual'}</span>
              <div class="tm-entry-main">
                <div class="tm-entry-task">${esc(e.taskTitle || 'General work')}</div>
                ${e.note ? `<div class="tm-entry-note" title="${esc(e.note)}">${esc(e.note)}</div>` : ''}
              </div>
              <span class="tm-entry-dur">${esc(fmtDuration(e.durationMinutes))}</span>
              <div class="tm-entry-actions">
                <button type="button" class="tm-btn" data-edit="${esc(e.id)}">Edit</button>
                <button type="button" class="tm-btn tm-btn--danger" data-del="${esc(e.id)}">Delete</button>
              </div>
            </div>
          `).join('')}
        </div>
      </div>
    `).join('');

    groupsEl.querySelectorAll('[data-edit]').forEach(btn => {
      btn.addEventListener('click', () => {
        const id = btn.getAttribute('data-edit');
        const entry = (data.entries || []).find(x => String(x.id) === String(id));
        if (entry) openModal(entry);
      });
    });
    groupsEl.querySelectorAll('[data-del]').forEach(btn => {
      btn.addEventListener('click', () => deleteEntry(btn.getAttribute('data-del')));
    });
  }

  function setError(msg) {
    const el = document.getElementById('tm-form-error');
    if (!el) return;
    if (!msg) {
      el.style.display = 'none';
      el.textContent = '';
    } else {
      el.textContent = msg;
      el.style.display = 'block';
    }
  }

  function openModal(entryOrPrefill) {
    editingId = entryOrPrefill && entryOrPrefill.id ? entryOrPrefill.id : null;
    document.getElementById('tm-modal-title').textContent = editingId ? 'Edit time entry' : 'Log time entry';
    const dInput = document.getElementById('tm-entry-date');
    dInput.value = (entryOrPrefill && entryOrPrefill.entryDate) || currentDate || serverToday || new Date().toISOString().slice(0, 10);
    if (serverToday) dInput.max = serverToday;
    document.getElementById('tm-start-time').value = entryOrPrefill && entryOrPrefill.startTime ? String(entryOrPrefill.startTime).slice(0, 5) : '';
    document.getElementById('tm-end-time').value = entryOrPrefill && entryOrPrefill.endTime ? String(entryOrPrefill.endTime).slice(0, 5) : '';
    document.getElementById('tm-duration-mins').value = entryOrPrefill && entryOrPrefill.durationMinutes ? entryOrPrefill.durationMinutes : '';
    document.getElementById('tm-note-input').value = entryOrPrefill && entryOrPrefill.note ? entryOrPrefill.note : '';
    populateSelects(
      entryOrPrefill && entryOrPrefill.projectId ? entryOrPrefill.projectId : '',
      entryOrPrefill && entryOrPrefill.taskId ? entryOrPrefill.taskId : ''
    );
    setError('');
    document.getElementById('tm-modal').classList.add('open');
  }

  function closeModal() {
    document.getElementById('tm-modal').classList.remove('open');
    editingId = null;
  }

  function syncDurationFromTimes() {
    const s = document.getElementById('tm-start-time').value;
    const e = document.getElementById('tm-end-time').value;
    if (!s || !e) return;
    const [sh, sm] = s.split(':').map(Number);
    const [eh, em] = e.split(':').map(Number);
    const diff = (eh * 60 + em) - (sh * 60 + sm);
    if (diff > 0) {
      document.getElementById('tm-duration-mins').value = String(diff);
    }
  }

  async function saveEntry(ev) {
    ev.preventDefault();
    setError('');
    const startVal = document.getElementById('tm-start-time').value || null;
    const endVal = document.getElementById('tm-end-time').value || null;
    const durRaw = document.getElementById('tm-duration-mins').value;
    const projectVal = document.getElementById('tm-project-select').value || null;
    const taskVal = document.getElementById('tm-task-select').value || null;

    const payload = {
      entryDate: document.getElementById('tm-entry-date').value,
      startTime: startVal,
      endTime: endVal,
      durationMinutes: durRaw ? parseInt(durRaw, 10) : null,
      projectId: projectVal,
      clearProject: editingId ? !projectVal : false,
      taskId: taskVal,
      clearTask: editingId ? !taskVal : false,
      note: document.getElementById('tm-note-input').value.trim() || null
    };

    const url = editingId ? `/api/time-entries/${encodeURIComponent(editingId)}` : '/api/time-entries';
    const method = editingId ? 'PUT' : 'POST';

    const res = await fetch(url, {
      method,
      credentials: 'same-origin',
      headers: csrfHeaders({ 'Content-Type': 'application/json' }),
      body: JSON.stringify(payload)
    });

    if (!res.ok) {
      const errBody = await res.json().catch(() => ({}));
      const firstField = errBody.errors ? Object.values(errBody.errors)[0] : null;
      setError(firstField || errBody.message || 'Could not save time entry');
      return;
    }

    closeModal();
    showToast(editingId ? 'Time entry updated' : 'Time entry logged');
    await fetchSummary();
  }

  async function deleteEntry(id) {
    if (!confirm('Delete this time entry?')) return;
    const res = await fetch(`/api/time-entries/${encodeURIComponent(id)}`, {
      method: 'DELETE',
      credentials: 'same-origin',
      headers: csrfHeaders()
    });
    if (!res.ok) {
      showToast('Failed to delete time entry');
      return;
    }
    showToast('Time entry deleted');
    await fetchSummary();
  }

  async function init() {
    let user = null;
    try {
      if (window.Auth && typeof Auth.requireAuth === 'function') {
        user = await Auth.requireAuth();
      }
    } catch (_) {}
    if (!user) return;

    await Promise.all([
      loadFragment('/fragments/sidebar/sidebar.html?v=23', 'sidebar-mount'),
      loadFragment('/fragments/navbar/navbar.html', 'navbar-mount')
    ]);
    if (window.Sidebar && typeof Sidebar.init === 'function') Sidebar.init(user);
    if (window.Navbar && typeof Navbar.init === 'function') Navbar.init(user);

    document.getElementById('btn-view-day').addEventListener('click', () => { currentView = 'day'; fetchSummary(); });
    document.getElementById('btn-view-week').addEventListener('click', () => { currentView = 'week'; fetchSummary(); });
    document.getElementById('btn-prev').addEventListener('click', () => {
      if (!currentDate) return;
      currentDate = shiftIsoDate(currentDate, currentView === 'week' ? -7 : -1);
      fetchSummary();
    });
    document.getElementById('btn-next').addEventListener('click', () => {
      if (!currentDate) return;
      currentDate = shiftIsoDate(currentDate, currentView === 'week' ? 7 : 1);
      fetchSummary();
    });
    document.getElementById('btn-today').addEventListener('click', () => {
      currentDate = serverToday || '';
      fetchSummary();
    });
    document.getElementById('tm-date-picker').addEventListener('change', (e) => {
      currentDate = e.target.value;
      fetchSummary();
    });
    document.getElementById('btn-log-time').addEventListener('click', () => openModal());
    document.getElementById('btn-close-modal').addEventListener('click', closeModal);
    document.getElementById('btn-cancel-modal').addEventListener('click', closeModal);
    document.getElementById('tm-start-time').addEventListener('change', syncDurationFromTimes);
    document.getElementById('tm-end-time').addEventListener('change', syncDurationFromTimes);
    document.getElementById('tm-project-select').addEventListener('change', (e) => {
      populateSelects(e.target.value, document.getElementById('tm-task-select').value);
    });
    document.getElementById('tm-form').addEventListener('submit', saveEntry);

    await Promise.all([loadOptions(), fetchSummary()]);

    const params = new URLSearchParams(window.location.search);
    if (params.get('new') === '1') {
      openModal({
        entryDate: params.get('date') || serverToday || currentDate,
        projectId: params.get('projectId') || '',
        taskId: params.get('taskId') || ''
      });
    }
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', init);
  } else {
    init();
  }
})();
