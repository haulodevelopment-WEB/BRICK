(function () {
  'use strict';

  let currentPeriod = 'week';
  let currentWeekParam = '';
  let lastWeeklyReview = null;
  let draggedTaskId = null;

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

  function fmtDur(mins) {
    const m = Math.max(0, Number(mins || 0));
    const h = Math.floor(m / 60);
    const rem = m % 60;
    if (h === 0) return rem + 'm';
    return rem === 0 ? h + 'h' : h + 'h ' + rem + 'm';
  }

  function toast(msg) {
    const el = document.getElementById('mo-toast');
    if (!el) return;
    el.textContent = msg;
    el.style.display = 'block';
    clearTimeout(toast._t);
    toast._t = setTimeout(() => { el.style.display = 'none'; }, 2400);
  }

  async function loadFragment(url, id) {
    const el = document.getElementById(id);
    if (!el) return;
    try {
      const res = await fetch(url + (url.includes('?') ? '&' : '?') + 't=' + Date.now());
      if (res.ok) el.innerHTML = await res.text();
    } catch (_) {}
  }

  function switchTab(tab) {
    const isWeekly = tab === 'weekly';
    document.getElementById('tab-overview').classList.toggle('active', !isWeekly);
    document.getElementById('tab-weekly').classList.toggle('active', isWeekly);
    document.getElementById('pane-overview').style.display = isWeekly ? 'none' : '';
    document.getElementById('pane-weekly').style.display = isWeekly ? '' : 'none';
    if (isWeekly) loadWeeklyReview();
    else loadStats();
  }

  async function loadStats() {
    const res = await fetch(`/api/me/overview/personal-stats?period=${encodeURIComponent(currentPeriod)}`, { credentials: 'same-origin' });
    if (!res.ok) return;
    const payload = await res.json();
    const d = payload.data || payload;

    document.getElementById('btn-period-week').classList.toggle('active', currentPeriod === 'week');
    document.getElementById('btn-period-30d').classList.toggle('active', currentPeriod === '30d');
    document.getElementById('mo-stats-range').textContent = `${d.fromDate} → ${d.toDate} (${d.timezone})`;

    const cl = d.checklistCompletion || { completionPercent: 0, completedItems: 0, totalItems: 0, runsCount: 0 };
    document.getElementById('mo-stats-kpis').innerHTML = `
      <div class="mo-kpi-card"><div class="mo-kpi-label">Tasks Completed</div><div class="mo-kpi-val">${d.tasksCompleted}</div></div>
      <div class="mo-kpi-card"><div class="mo-kpi-label">In Review</div><div class="mo-kpi-val">${d.tasksInReview}</div></div>
      <div class="mo-kpi-card"><div class="mo-kpi-label">Time Logged</div><div class="mo-kpi-val">${esc(fmtDur(d.totalLoggedMinutes))}</div></div>
      <div class="mo-kpi-card"><div class="mo-kpi-label">Projects at Risk</div><div class="mo-kpi-val">${(d.projectsAtRisk || []).length}</div></div>
      <div class="mo-kpi-card"><div class="mo-kpi-label">Checklists</div><div class="mo-kpi-val">${cl.completionPercent}%</div><div class="mo-kpi-sub">${cl.completedItems}/${cl.totalItems} across ${cl.runsCount} runs</div></div>
    `;

    const timeEl = document.getElementById('mo-stats-time');
    timeEl.innerHTML = (d.timePerProject || []).length
      ? d.timePerProject.map(p => `<div class="mo-row"><span>${esc(p.projectName)}</span><strong>${esc(fmtDur(p.minutes))}</strong></div>`).join('')
      : '<div class="mo-empty">No time logged in this period.</div>';

    const riskEl = document.getElementById('mo-stats-risk');
    riskEl.innerHTML = (d.projectsAtRisk || []).length
      ? d.projectsAtRisk.map(p => `<div class="mo-row"><span>${esc(p.projectName)}</span><span class="mo-badge ${p.health === 'CRITICAL' ? 'mo-badge--crit' : 'mo-badge--risk'}">${esc(p.health)}</span></div>`).join('')
      : '<div class="mo-empty">All active projects look healthy.</div>';

    const dlEl = document.getElementById('mo-stats-deadlines');
    dlEl.innerHTML = (d.upcomingDeadlines || []).length
      ? d.upcomingDeadlines.map(item => `<div class="mo-row"><span><span class="mo-badge">${esc(item.type)}</span> ${esc(item.title)}${item.projectName && item.type !== 'PROJECT' ? ` <small style="color:#666;">· ${esc(item.projectName)}</small>` : ''}</span><strong>${esc(item.dueDate)}</strong></div>`).join('')
      : '<div class="mo-empty">No upcoming deadlines in the next 14 days.</div>';
  }

  function shiftIsoWeekMonday(mondayIso, deltaDays) {
    const [y, m, d] = mondayIso.split('-').map(Number);
    const dt = new Date(Date.UTC(y, m - 1, d));
    dt.setUTCDate(dt.getUTCDate() + deltaDays);
    // Compute ISO week string YYYY-Www
    const tmp = new Date(Date.UTC(dt.getUTCFullYear(), dt.getUTCMonth(), dt.getUTCDate()));
    const dayNum = tmp.getUTCDay() || 7;
    tmp.setUTCDate(tmp.getUTCDate() + 4 - dayNum);
    const yearStart = new Date(Date.UTC(tmp.getUTCFullYear(), 0, 1));
    const weekNo = Math.ceil((((tmp - yearStart) / 86400000) + 1) / 7);
    return `${tmp.getUTCFullYear()}-W${String(weekNo).padStart(2, '0')}`;
  }

  async function loadWeeklyReview() {
    const q = currentWeekParam ? `?week=${encodeURIComponent(currentWeekParam)}` : '';
    const res = await fetch(`/api/me/overview/weekly-review${q}`, { credentials: 'same-origin' });
    if (!res.ok) return;
    const payload = await res.json();
    const d = payload.data || payload;
    lastWeeklyReview = d;
    currentWeekParam = d.isoWeek;

    document.getElementById('wr-week-label').textContent = `${d.isoWeek} (${d.weekStart} → ${d.weekEnd})`;
    const dismissBtn = document.getElementById('btn-dismiss-review');
    dismissBtn.textContent = d.dismissed ? 'Reviewed ✓' : 'Mark reviewed';
    dismissBtn.disabled = !!d.dismissed;

    const cl = d.checklistCompletion || { completionPercent: 0, completedItems: 0, totalItems: 0, runsCount: 0 };
    document.getElementById('wr-kpis').innerHTML = `
      <div class="mo-kpi-card"><div class="mo-kpi-label">Completed</div><div class="mo-kpi-val">${d.completedTasksCount}</div></div>
      <div class="mo-kpi-card"><div class="mo-kpi-label">Hours Logged</div><div class="mo-kpi-val">${esc(fmtDur(d.totalLoggedMinutes))}</div></div>
      <div class="mo-kpi-card"><div class="mo-kpi-label">Carried Over</div><div class="mo-kpi-val">${(d.carriedOverTasks || []).length}</div></div>
      <div class="mo-kpi-card"><div class="mo-kpi-label">Checklist Rate</div><div class="mo-kpi-val">${cl.completionPercent}%</div><div class="mo-kpi-sub">${cl.completedItems}/${cl.totalItems} (${cl.runsCount} runs)</div></div>
    `;

    document.getElementById('wr-completed-tasks').innerHTML = (d.completedTasks || []).length
      ? d.completedTasks.map(t => `<div class="mo-row"><span>${esc(t.title)}</span><small style="color:#666;">${esc(t.projectName || 'No project')}</small></div>`).join('')
      : '<div class="mo-empty">No completed tasks recorded this week.</div>';

    document.getElementById('wr-hours').innerHTML = (d.hoursPerProject || []).length
      ? d.hoursPerProject.map(p => `<div class="mo-row"><span>${esc(p.projectName)}</span><strong>${esc(fmtDur(p.minutes))}</strong></div>`).join('')
      : '<div class="mo-empty">No time entries logged this week.</div>';

    document.getElementById('wr-health-changes').innerHTML = (d.healthChanges || []).length
      ? d.healthChanges.map(h => `<div class="mo-row"><span>${esc(h.projectName)}</span><span><span class="mo-badge">${esc(h.previousStatus)}</span> → <span class="mo-badge ${h.newStatus === 'CRITICAL' ? 'mo-badge--crit' : h.newStatus === 'AT_RISK' ? 'mo-badge--risk' : 'mo-badge--ok'}">${esc(h.newStatus)}</span></span></div>`).join('')
      : '<div class="mo-empty">No project health transitions this week.</div>';

    document.getElementById('wr-deadlines').innerHTML = (d.nextWeekDeadlines || []).length
      ? d.nextWeekDeadlines.map(dl => `<div class="mo-row"><span><span class="mo-badge">${esc(dl.type)}</span> ${esc(dl.title)}</span><strong>${esc(dl.dueDate)}</strong></div>`).join('')
      : '<div class="mo-empty">No deadlines next week.</div>';

    renderPlanBoard(d.carriedOverTasks || []);
  }

  function renderPlanBoard(tasks) {
    const cols = { NOW: [], NEXT: [], LATER: [] };
    tasks.forEach(t => {
      const c = (t.kanbanColumn || 'NOW').toUpperCase();
      (cols[c] || cols.NOW).push(t);
    });
    ['NOW', 'NEXT', 'LATER'].forEach(col => {
      const key = col.toLowerCase();
      document.getElementById(`wr-cnt-${key}`).textContent = String(cols[col].length);
      const wrap = document.getElementById(`wr-col-${key}`);
      wrap.innerHTML = cols[col].map(t => `
        <div class="mo-task-chip" draggable="true" data-task-id="${esc(t.id)}">
          <div class="mo-task-chip-title">${esc(t.title)}</div>
          <div style="font-size:0.72rem;color:#666;">${esc(t.projectName || 'No project')}${t.dueDate ? ` · Due ${esc(t.dueDate)}` : ''}</div>
          <div class="mo-task-chip-actions">
            ${col !== 'NOW' ? `<button type="button" class="mo-mini-btn" data-move="${esc(t.id)}" data-to="NOW">NOW</button>` : ''}
            ${col !== 'NEXT' ? `<button type="button" class="mo-mini-btn" data-move="${esc(t.id)}" data-to="NEXT">NEXT</button>` : ''}
            ${col !== 'LATER' ? `<button type="button" class="mo-mini-btn" data-move="${esc(t.id)}" data-to="LATER">LATER</button>` : ''}
          </div>
        </div>
      `).join('');

      wrap.querySelectorAll('.mo-task-chip').forEach(chip => {
        chip.addEventListener('dragstart', () => { draggedTaskId = chip.getAttribute('data-task-id'); });
      });
      wrap.querySelectorAll('[data-move]').forEach(btn => {
        btn.addEventListener('click', () => moveTask(btn.getAttribute('data-move'), btn.getAttribute('data-to')));
      });
    });
  }

  async function moveTask(taskId, targetColumn) {
    const res = await fetch(`/api/dashboard/tasks/${encodeURIComponent(taskId)}/move`, {
      method: 'PATCH',
      credentials: 'same-origin',
      headers: csrfHeaders({ 'Content-Type': 'application/json' }),
      body: JSON.stringify({ targetColumn })
    });
    if (!res.ok) {
      toast('Could not move task');
      return;
    }
    toast(`Moved to ${targetColumn}`);
    await loadWeeklyReview();
  }

  async function dismissReview() {
    const res = await fetch('/api/me/overview/weekly-review/dismiss', {
      method: 'POST',
      credentials: 'same-origin',
      headers: csrfHeaders({ 'Content-Type': 'application/json' }),
      body: JSON.stringify({ week: currentWeekParam || null })
    });
    if (res.ok) {
      toast('Weekly review marked complete');
      await loadWeeklyReview();
    }
  }

  async function init() {
    let user = null;
    try {
      if (window.Auth && typeof Auth.requireAuth === 'function') user = await Auth.requireAuth();
    } catch (_) {}
    if (!user) return;

    await Promise.all([
      loadFragment('/fragments/sidebar/sidebar.html?v=23', 'sidebar-mount'),
      loadFragment('/fragments/navbar/navbar.html', 'navbar-mount')
    ]);
    if (window.Sidebar && typeof Sidebar.init === 'function') Sidebar.init(user);
    if (window.Navbar && typeof Navbar.init === 'function') Navbar.init(user);

    document.getElementById('tab-overview').addEventListener('click', () => switchTab('overview'));
    document.getElementById('tab-weekly').addEventListener('click', () => switchTab('weekly'));
    document.getElementById('btn-period-week').addEventListener('click', () => { currentPeriod = 'week'; loadStats(); });
    document.getElementById('btn-period-30d').addEventListener('click', () => { currentPeriod = '30d'; loadStats(); });
    document.getElementById('btn-prev-week').addEventListener('click', () => {
      if (!lastWeeklyReview) return;
      currentWeekParam = shiftIsoWeekMonday(lastWeeklyReview.weekStart, -7);
      loadWeeklyReview();
    });
    document.getElementById('btn-next-week').addEventListener('click', () => {
      if (!lastWeeklyReview) return;
      currentWeekParam = shiftIsoWeekMonday(lastWeeklyReview.weekStart, 7);
      loadWeeklyReview();
    });
    document.getElementById('btn-dismiss-review').addEventListener('click', dismissReview);

    document.querySelectorAll('.mo-plan-col').forEach(col => {
      col.addEventListener('dragover', (e) => { e.preventDefault(); col.classList.add('drag-over'); });
      col.addEventListener('dragleave', () => col.classList.remove('drag-over'));
      col.addEventListener('drop', (e) => {
        e.preventDefault();
        col.classList.remove('drag-over');
        const target = col.getAttribute('data-col');
        if (draggedTaskId && target) moveTask(draggedTaskId, target);
        draggedTaskId = null;
      });
    });

    if (window.location.hash === '#weekly-review') {
      switchTab('weekly');
    } else {
      await loadStats();
    }
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', init);
  } else {
    init();
  }
})();
