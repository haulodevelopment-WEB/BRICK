/**
 * BRICK Workspace Overview — Recent Workspace Activity Component
 */
window.WorkspaceComponents = window.WorkspaceComponents || {};

window.WorkspaceComponents.WorkspaceActivity = (() => {
  const esc = (s) => (window.OrgUI ? OrgUI.esc(s) : String(s ?? ''));

  let state = {
    page: 0,
    size: 10,
    employeeId: '',
    departmentId: '',
    teamId: '',
    eventType: 'ALL',
    showAll: false
  };

  function populateSelect(id, options, defaultLabel, currentVal) {
    const sel = document.getElementById(id);
    if (!sel) return;
    sel.innerHTML = `<option value="">${esc(defaultLabel)}</option>`
      + (options || []).map(o => `<option value="${esc(o.id)}">${esc(o.label)}</option>`).join('');
    sel.value = (options || []).some(o => o.id === currentVal) ? currentVal : '';
  }

  function renderList(items) {
    const listEl = document.getElementById('ws-activity-list');
    if (!listEl) return;
    if (!items || !items.length) {
      listEl.innerHTML = '<div class="ws-empty-inline">No workspace organizational changes recorded for the selected filters.</div>';
      return;
    }

    listEl.innerHTML = items.map(item => `
      <a href="${esc(item.targetUrl || '/pages/activity/activity.html')}" class="ws-activity-row">
        <div class="ws-activity-badge-col">
          <span class="org-meta-badge">${esc(item.targetType || 'ORG')}</span>
        </div>
        <div class="ws-activity-main">
          <div class="ws-activity-line">
            <strong>${esc(item.actorName)}</strong>
            <span>${esc(item.actionLabel)}</span>
            <strong>${esc(item.targetName)}</strong>
          </div>
          ${item.details ? `<div class="ws-activity-details">${esc(item.details)}</div>` : ''}
        </div>
        <div class="ws-activity-time">${esc(item.formattedTime || '')}</div>
      </a>
    `).join('');
  }

  async function load(ctxParams) {
    const section = document.getElementById('ws-section-activity');
    if (!section) return;

    const params = new URLSearchParams();
    if (ctxParams.organizationId) params.set('organizationId', ctxParams.organizationId);
    params.set('range', ctxParams.range || '30d');
    if (ctxParams.fromDate) params.set('fromDate', ctxParams.fromDate);
    if (ctxParams.toDate) params.set('toDate', ctxParams.toDate);
    if (state.employeeId) params.set('employeeId', state.employeeId);
    if (state.departmentId) params.set('departmentId', state.departmentId);
    if (state.teamId) params.set('teamId', state.teamId);
    if (state.eventType && state.eventType !== 'ALL') params.set('eventType', state.eventType);
    params.set('page', String(state.page));
    params.set('size', String(state.showAll ? 25 : 10));

    const data = await OrgUI.apiFetch('/api/workspace/activity?' + params.toString());

    populateSelect('ws-act-filter-dept', data.availableDepartments, 'All Departments', state.departmentId);
    populateSelect('ws-act-filter-team', data.availableTeams, 'All Teams', state.teamId);
    populateSelect('ws-act-filter-emp', data.availableEmployees, 'All Employees', state.employeeId);

    const typeSel = document.getElementById('ws-act-filter-type');
    if (typeSel) {
      const prev = state.eventType;
      typeSel.innerHTML = '<option value="ALL">All Events</option>'
        + (data.availableEventTypes || []).map(ev => `<option value="${esc(ev)}">${esc(ev.replace(/_/g, ' '))}</option>`).join('');
      typeSel.value = (data.availableEventTypes || []).includes(prev) ? prev : 'ALL';
      state.eventType = typeSel.value;
    }

    renderList(data.items || []);

    const pager = document.getElementById('ws-activity-pager');
    const pageInfo = document.getElementById('ws-activity-page-info');
    if (pager && pageInfo) {
      if ((data.totalElements || 0) === 0) {
        pager.style.display = 'none';
      } else {
        pager.style.display = 'flex';
        pageInfo.textContent = `Page ${(data.page || 0) + 1} of ${data.totalPages || 1} (${data.totalElements} events)`;
        const prevBtn = document.getElementById('ws-act-prev');
        const nextBtn = document.getElementById('ws-act-next');
        if (prevBtn) prevBtn.disabled = (data.page || 0) <= 0;
        if (nextBtn) nextBtn.disabled = (data.page || 0) + 1 >= (data.totalPages || 1);
      }
    }
  }

  function bindEvents(getCtxParams) {
    const resetAndReload = () => {
      state.page = 0;
      load(getCtxParams()).catch(console.error);
    };

    document.getElementById('ws-act-filter-dept')?.addEventListener('change', (e) => {
      state.departmentId = e.target.value;
      resetAndReload();
    });
    document.getElementById('ws-act-filter-team')?.addEventListener('change', (e) => {
      state.teamId = e.target.value;
      resetAndReload();
    });
    document.getElementById('ws-act-filter-emp')?.addEventListener('change', (e) => {
      state.employeeId = e.target.value;
      resetAndReload();
    });
    document.getElementById('ws-act-filter-type')?.addEventListener('change', (e) => {
      state.eventType = e.target.value;
      resetAndReload();
    });

    document.getElementById('ws-act-prev')?.addEventListener('click', () => {
      if (state.page > 0) {
        state.page--;
        load(getCtxParams()).catch(console.error);
      }
    });
    document.getElementById('ws-act-next')?.addEventListener('click', () => {
      state.page++;
      load(getCtxParams()).catch(console.error);
    });
    document.getElementById('ws-act-view-all-btn')?.addEventListener('click', () => {
      state.showAll = !state.showAll;
      state.page = 0;
      const btn = document.getElementById('ws-act-view-all-btn');
      if (btn) btn.textContent = state.showAll ? 'Show Compact' : 'View All Activity';
      load(getCtxParams()).catch(console.error);
    });
  }

  return { load, bindEvents };
})();
