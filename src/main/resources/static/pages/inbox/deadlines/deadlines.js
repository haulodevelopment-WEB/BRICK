(function () {
  'use strict';

  async function loadFragment(url, mountId) {
    try {
      const res = await fetch(url);
      if (!res.ok) return;
      const html = await res.text();
      const mount = document.getElementById(mountId);
      if (mount) mount.innerHTML = html;
    } catch (_) {}
  }

  let currentUserAccountType = '';

  function isPersonalWorkspace() {
    return String(currentUserAccountType || document.documentElement.dataset.accountType || '').toUpperCase() === 'PERSONAL';
  }

  async function init() {
    await Promise.all([
      loadFragment('/fragments/sidebar/sidebar.html?v=23', 'sidebar-mount'),
      loadFragment('/fragments/navbar/navbar.html', 'navbar-mount')
    ]);
    try {
      const res = await fetch('/api/auth/me', { credentials: 'same-origin' });
      const raw = res.ok ? await res.json() : null;
      const user = raw?.data ?? raw;
      currentUserAccountType = user?.accountType || '';
      if (window.Sidebar) Sidebar.init(user);
      if (window.Navbar) Navbar.init(user);
    } catch (_) {
      if (window.Sidebar) Sidebar.init(null);
      if (window.Navbar) Navbar.init(null);
    }

    if (isPersonalWorkspace()) {
      ['dl-filter-dept', 'dl-filter-team', 'dl-filter-assignee'].forEach(id => {
        const el = document.getElementById(id);
        if (el) { el.value = ''; el.style.display = 'none'; }
      });
    } else {
      await loadDropdownFilters();
    }
    bindFilters();
    await loadDeadlines();
  }

  async function loadDropdownFilters() {
    try {
      const [deptsRes, teamsRes, empRes] = await Promise.all([
        fetch('/api/departments/directory').catch(() => null),
        fetch('/api/teams/directory').catch(() => null),
        fetch('/api/employees').catch(() => null)
      ]);
      const unwrapList = (payload, keys) => {
        if (Array.isArray(payload)) return payload;
        if (!payload || typeof payload !== 'object') return [];
        for (const k of keys) {
          if (Array.isArray(payload[k])) return payload[k];
        }
        return [];
      };
      if (deptsRes && deptsRes.ok) {
        const rawDepts = await deptsRes.json();
        const list = unwrapList(rawDepts, ['items', 'departments', 'data']);
        const sel = document.getElementById('dl-filter-dept');
        if (sel) {
          list.forEach(d => sel.insertAdjacentHTML('beforeend', `<option value="${esc(d.id)}">${esc(d.name)}</option>`));
        }
      }
      if (teamsRes && teamsRes.ok) {
        const rawTeams = await teamsRes.json();
        const list = unwrapList(rawTeams, ['items', 'teams', 'data']);
        const sel = document.getElementById('dl-filter-team');
        if (sel) {
          list.forEach(t => sel.insertAdjacentHTML('beforeend', `<option value="${esc(t.id)}">${esc(t.name)}</option>`));
        }
      }
      if (empRes && empRes.ok) {
        const rawEmps = await empRes.json();
        const list = unwrapList(rawEmps, ['items', 'employees', 'data']);
        const sel = document.getElementById('dl-filter-assignee');
        if (sel) {
          list.filter(e => e.userId).forEach(e => {
            sel.insertAdjacentHTML('beforeend', `<option value="${esc(e.userId)}">${esc(e.fullName || e.email)}</option>`);
          });
        }
      }
    } catch (_) {}
  }

  function bindFilters() {
    ['dl-filter-type', 'dl-filter-dept', 'dl-filter-team', 'dl-filter-assignee',
      'dl-filter-priority', 'dl-filter-group', 'dl-filter-start', 'dl-filter-end'].forEach(id => {
      document.getElementById(id)?.addEventListener('change', loadDeadlines);
    });
    document.getElementById('dl-btn-reset')?.addEventListener('click', () => {
      document.getElementById('dl-filter-type').value = 'ALL';
      document.getElementById('dl-filter-dept').value = '';
      document.getElementById('dl-filter-team').value = '';
      document.getElementById('dl-filter-assignee').value = '';
      document.getElementById('dl-filter-priority').value = 'ALL';
      document.getElementById('dl-filter-group').value = 'ALL';
      document.getElementById('dl-filter-start').value = '';
      document.getElementById('dl-filter-end').value = '';
      loadDeadlines();
    });
  }

  async function loadDeadlines() {
    const isPersonal = isPersonalWorkspace();
    const params = {
      entityType: document.getElementById('dl-filter-type')?.value || 'ALL',
      departmentId: isPersonal ? '' : (document.getElementById('dl-filter-dept')?.value || ''),
      teamId: isPersonal ? '' : (document.getElementById('dl-filter-team')?.value || ''),
      assigneeId: isPersonal ? '' : (document.getElementById('dl-filter-assignee')?.value || ''),
      priority: document.getElementById('dl-filter-priority')?.value || 'ALL',
      statusGroup: document.getElementById('dl-filter-group')?.value || 'ALL',
      startDate: document.getElementById('dl-filter-start')?.value || '',
      endDate: document.getElementById('dl-filter-end')?.value || ''
    };
    const mount = document.getElementById('dl-sections-mount');
    try {
      const data = await InboxApi.getDeadlines(params);
      const c = data.counts || {};
      const set = (id, v) => { const el = document.getElementById(id); if (el) el.textContent = v ?? 0; };
      set('stat-overdue', c.overdue);
      set('stat-today', c.dueToday);
      set('stat-upcoming', c.upcoming7Days);
      set('stat-30', c.next30Days);
      set('stat-rescheduled', c.rescheduled);
      set('stat-completed', c.completed);

      const sections = [
        { key: 'overdue', title: 'Overdue', items: data.overdue || [], urgent: true },
        { key: 'dueToday', title: 'Due Today', items: data.dueToday || [], today: true },
        { key: 'upcoming7Days', title: 'Upcoming (Next 7 Days)', items: data.upcoming7Days || [] },
        { key: 'next30Days', title: 'Next 30 Days', items: data.next30Days || [] },
        { key: 'rescheduled', title: 'Rescheduled Deadlines', items: data.rescheduled || [] },
        { key: 'completed', title: 'Completed Tasks & Milestones', items: data.completed || [] }
      ];

      mount.innerHTML = sections.map(sec => `
        <section class="dl-section-card">
          <div class="dl-section-head">
            <h2 class="dl-section-title">${esc(sec.title)} <span class="dl-count-badge">${sec.items.length}</span></h2>
          </div>
          ${sec.items.length === 0
            ? `<div class="dl-empty">No items in ${esc(sec.title.toLowerCase())}.</div>`
            : `<div class="dl-list">${sec.items.map(item => renderRow(item, sec)).join('')}</div>`}
        </section>
      `).join('');
    } catch (err) {
      if (mount) mount.innerHTML = `<div class="dl-section-card"><div class="dl-empty">${esc(err.message)}</div></div>`;
    }
  }

  function renderRow(item, sec) {
    const chipClass = sec.urgent ? 'dl-chip-overdue' : (sec.today ? 'dl-chip-today' : '');
    const metaParts = [item.subtitle, item.departmentName, item.teamName, item.assigneeName].filter(Boolean);
    const rescheduledNote = item.rescheduledFromDate ? ` · Rescheduled from ${esc(item.rescheduledFromDate)}` : '';

    return `
      <div class="dl-row">
        <div class="dl-row-main">
          <div class="dl-row-title">
            <span class="dl-chip ${chipClass}">${esc(item.entityType)}</span>
            <span>${esc(item.title)}</span>
            <span class="dl-chip">${esc(item.priority || 'NORMAL')}</span>
          </div>
          <div class="dl-row-meta">${esc(metaParts.join(' · '))}${rescheduledNote}</div>
        </div>
        <div class="dl-row-right">
          <div class="dl-due-meta">
            <div class="dl-due-date">${esc(item.dueDate || '—')}</div>
            <div class="dl-remaining">${esc(item.timeRemainingLabel || '')}</div>
          </div>
          <a href="${esc(item.actionUrl || '#')}" class="dl-btn">View ${item.entityType === 'TASK' ? 'Task' : 'Project'} &rarr;</a>
        </div>
      </div>`;
  }

  function esc(s) { return window.BrickUtils ? window.BrickUtils.esc(s) : String(s ?? ''); }

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', init);
  else init();
})();
