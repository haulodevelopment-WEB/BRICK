(function () {
  'use strict';

  let dashboardData = null;
  let orgTypeFilter = 'ALL';
  let orgSearch = '';

  const esc = (v) => String(v ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');

  const fmtNum = (n) => Number(n || 0).toLocaleString();

  const fmtDate = (iso) => {
    if (!iso) return '—';
    const d = new Date(iso);
    if (Number.isNaN(d.getTime())) return '—';
    return d.toLocaleDateString(undefined, { year: 'numeric', month: 'short', day: 'numeric' });
  };

  function readCookie(name) {
    const match = document.cookie.match(new RegExp('(?:^|; )' + name + '=([^;]*)'));
    return match ? decodeURIComponent(match[1]) : '';
  }

  async function ensureCsrfToken() {
    let token = readCookie('XSRF-TOKEN');
    if (!token) {
      await fetch('/api/auth/csrf', { credentials: 'same-origin' }).catch(() => {});
      token = readCookie('XSRF-TOKEN');
    }
    return token;
  }

  async function sendAction(url, method, btn) {
    showError(null);
    if (btn) btn.disabled = true;
    try {
      const csrfToken = await ensureCsrfToken();
      const headers = csrfToken ? { 'X-XSRF-TOKEN': csrfToken } : {};
      const res = await fetch(url, {
        method,
        credentials: 'same-origin',
        headers
      });
      const body = await res.json().catch(() => null);
      if (!res.ok || (body && body.success === false)) {
        throw new Error((body && body.message) || `Request failed (${res.status})`);
      }
      await loadDashboard();
    } catch (err) {
      showError(err.message || 'Action failed.');
      if (btn) btn.disabled = false;
    }
  }

  function showError(msg) {
    const el = document.getElementById('mgmt-alert');
    if (!el) return;
    if (!msg) {
      el.classList.add('d-none');
      el.textContent = '';
    } else {
      el.textContent = msg;
      el.classList.remove('d-none');
    }
  }

  function renderBars(containerId, items) {
    const container = document.getElementById(containerId);
    if (!container) return;
    if (!Array.isArray(items) || items.length === 0) {
      container.innerHTML = '<div class="mgmt-empty">No data available</div>';
      return;
    }
    const max = Math.max(1, ...items.map((i) => Number(i.count || 0)));
    container.innerHTML = items.map((item) => {
      const count = Number(item.count || 0);
      const pct = Math.round((count / max) * 100);
      return `
        <div class="mgmt-bar-row">
          <div class="mgmt-bar-meta">
            <span>${esc(item.label)}</span>
            <span>${fmtNum(count)}</span>
          </div>
          <div class="mgmt-bar-track">
            <div class="mgmt-bar-fill" style="width: ${pct}%;"></div>
          </div>
        </div>
      `;
    }).join('');
  }

  function renderKpis(d) {
    document.getElementById('kpi-total-users').textContent = fmtNum(d.totalUsers);
    document.getElementById('kpi-users-meta').textContent =
      `${fmtNum(d.activeUsers)} active · ${fmtNum(d.inactiveOrSuspendedUsers)} inactive/pending`;

    document.getElementById('kpi-total-orgs').textContent = fmtNum(d.totalOrganizations);
    document.getElementById('kpi-orgs-meta').textContent =
      `${fmtNum(d.organizationAccounts)} organization · ${fmtNum(d.personalAccounts)} personal`;

    document.getElementById('kpi-avg-size').textContent =
      `${Number(d.avgMembersPerOrganization || 0).toFixed(1)} members`;
    document.getElementById('kpi-largest-org').textContent = d.largestOrgName
      ? `Largest: ${d.largestOrgName} (${fmtNum(d.largestOrgMemberCount)})`
      : 'No organizations yet';

    const updatedEl = document.getElementById('mgmt-updated-at');
    if (updatedEl && d.generatedAt) {
      updatedEl.textContent = `Updated ${new Date(d.generatedAt).toLocaleTimeString()}`;
    }
  }

  function renderOrganizationsTable() {
    const tbody = document.getElementById('orgs-table-body');
    if (!tbody || !dashboardData) return;

    const q = orgSearch.trim().toLowerCase();
    const rows = (dashboardData.organizations || []).filter((o) => {
      const typeMatch = orgTypeFilter === 'ALL' || String(o.accountType || '').toUpperCase() === orgTypeFilter;
      if (!typeMatch) return false;
      if (!q) return true;
      return (
        String(o.name || '').toLowerCase().includes(q) ||
        String(o.industry || '').toLowerCase().includes(q) ||
        String(o.organizationEmail || '').toLowerCase().includes(q)
      );
    });

    if (rows.length === 0) {
      tbody.innerHTML = '<tr><td colspan="10" class="mgmt-empty">No matching workspaces found.</td></tr>';
      return;
    }

    tbody.innerHTML = rows.map((o) => {
      const isPersonal = String(o.accountType || '').toUpperCase() === 'PERSONAL';
      const typeBadge = isPersonal
        ? '<span class="mgmt-badge mgmt-badge--personal">Personal</span>'
        : '<span class="mgmt-badge mgmt-badge--org">Organization</span>';
      const statusStr = String(o.status || 'UNKNOWN').toUpperCase();
      const isActive = statusStr === 'ACTIVE';
      const isSuspended = statusStr === 'SUSPENDED';
      const statusClass = isActive ? 'mgmt-badge--active' : (isSuspended ? 'mgmt-badge--suspended' : 'mgmt-badge--muted');
      const statusBadge = `<span class="mgmt-badge ${statusClass}">${esc(statusStr)}</span>`;
      const toggleBtn = isSuspended
        ? `<button type="button" class="mgmt-action-btn mgmt-action-btn--unsuspend" data-kind="org" data-action="unsuspend" data-id="${esc(o.id)}" data-name="${esc(o.name)}">Unsuspend</button>`
        : `<button type="button" class="mgmt-action-btn mgmt-action-btn--suspend" data-kind="org" data-action="suspend" data-id="${esc(o.id)}" data-name="${esc(o.name)}">Suspend</button>`;
      const deleteBtn = `<button type="button" class="mgmt-action-btn mgmt-action-btn--delete" data-kind="org" data-action="delete" data-id="${esc(o.id)}" data-name="${esc(o.name)}">Delete</button>`;

      return `
        <tr>
          <td>
            <div class="mgmt-primary-cell">${esc(o.name)}</div>
            <div class="mgmt-sub-cell">${esc(o.organizationEmail || '—')}</div>
          </td>
          <td>${typeBadge}</td>
          <td>${esc(o.industry || (isPersonal ? 'Personal' : '—'))}</td>
          <td><strong>${fmtNum(o.memberCount)}</strong></td>
          <td>${fmtNum(o.employeeCount)}</td>
          <td>${fmtNum(o.departmentCount)} / ${fmtNum(o.teamCount)}</td>
          <td>${fmtNum(o.projectCount)} / ${fmtNum(o.taskCount)}</td>
          <td>${statusBadge}</td>
          <td>${fmtDate(o.createdAt)}</td>
          <td><div class="mgmt-actions-cell">${toggleBtn}${deleteBtn}</div></td>
        </tr>
      `;
    }).join('');
  }

  async function loadDashboard() {
    showError(null);
    const refreshBtn = document.getElementById('mgmt-refresh-btn');
    if (refreshBtn) refreshBtn.disabled = true;
    try {
      const res = await fetch('/api/management/dashboard', { credentials: 'same-origin' });
      const body = await res.json().catch(() => null);
      if (!res.ok || !body || body.success === false) {
        throw new Error((body && body.message) || `Failed to load dashboard (${res.status})`);
      }
      dashboardData = body.data;
      renderKpis(dashboardData);
      renderBars('chart-org-size', dashboardData.organizationsBySize);
      renderBars('chart-org-industry', dashboardData.organizationsByIndustry);
      renderOrganizationsTable();
    } catch (err) {
      showError(err.message || 'Unable to load management dashboard data.');
    } finally {
      if (refreshBtn) refreshBtn.disabled = false;
    }
  }

  document.addEventListener('DOMContentLoaded', () => {
    const savedTheme = localStorage.getItem('brick-theme') || 'light';
    document.documentElement.dataset.theme = savedTheme;
    const themeBtn = document.getElementById('mgmt-theme-btn');
    if (themeBtn) {
      themeBtn.textContent = savedTheme === 'dark' ? 'Light Mode' : 'Dark Mode';
      themeBtn.addEventListener('click', () => {
        const next = document.documentElement.dataset.theme === 'dark' ? 'light' : 'dark';
        document.documentElement.dataset.theme = next;
        localStorage.setItem('brick-theme', next);
        themeBtn.textContent = next === 'dark' ? 'Light Mode' : 'Dark Mode';
      });
    }

    document.getElementById('mgmt-refresh-btn')?.addEventListener('click', loadDashboard);

    document.querySelectorAll('#org-type-filters .mgmt-pill').forEach((btn) => {
      btn.addEventListener('click', () => {
        document.querySelectorAll('#org-type-filters .mgmt-pill').forEach((b) => b.classList.remove('active'));
        btn.classList.add('active');
        orgTypeFilter = btn.dataset.type || 'ALL';
        renderOrganizationsTable();
      });
    });

    document.getElementById('org-search-input')?.addEventListener('input', (e) => {
      orgSearch = e.target.value || '';
      renderOrganizationsTable();
    });

    document.addEventListener('click', (e) => {
      const btn = e.target.closest('.mgmt-action-btn[data-kind][data-action][data-id]');
      if (!btn) return;
      const { kind, action, id, name } = btn.dataset;
      if (kind === 'org' && action === 'delete') {
        if (!window.confirm(`Permanently delete "${name || id}" and ALL related data (projects, tasks, teams, employees, memberships)? This cannot be undone.`)) {
          return;
        }
        sendAction(`/api/management/organizations/${encodeURIComponent(id)}`, 'DELETE', btn);
        return;
      }
      if (action === 'suspend') {
        const label = kind === 'org' ? 'organization' : 'user';
        if (!window.confirm(`Suspend ${label} "${name || id}"?`)) return;
      }
      const base = kind === 'org' ? '/api/management/organizations' : '/api/management/users';
      sendAction(`${base}/${encodeURIComponent(id)}/${action}`, 'POST', btn);
    });

    loadDashboard();
  });
})();
