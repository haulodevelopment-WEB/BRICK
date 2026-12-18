/**
 * BRICK Workspace Overview — Team Overview Component (Cards + Table + 10/page)
 */
window.WorkspaceComponents = window.WorkspaceComponents || {};

window.WorkspaceComponents.TeamOverview = (() => {
  const esc = (s) => (window.OrgUI ? OrgUI.esc(s) : String(s ?? ''));
  const THEMES = (window.OrgUI && OrgUI.CARD_THEMES) || ['lavender', 'peach', 'blue', 'green'];

  let state = {
    allTeams: [],
    allDepartments: [],
    deptFilter: 'ALL',
    statusFilter: 'ALL',
    search: ''
  };
  let collection = null;

  function ensureCollection() {
    if (collection) return collection;
    collection = OrgUI.createCollectionController({
      storageKey: 'brick-ws-team-overview-view',
      btnCards: document.getElementById('ws-team-btn-cards'),
      btnTable: document.getElementById('ws-team-btn-table'),
      cardsEl: document.getElementById('ws-team-cards'),
      tableEl: document.getElementById('ws-team-table-wrap'),
      paginationBar: document.getElementById('ws-team-pagination-bar'),
      paginationInfo: document.getElementById('ws-team-pagination-info'),
      paginationControls: document.getElementById('ws-team-pagination-controls'),
      scrollTarget: document.getElementById('ws-section-teams'),
      renderCards: (paged) => {
        const grid = document.getElementById('ws-team-cards');
        if (!grid) return;
        if (!paged.length) {
          const emptyMsg = state.allTeams.length === 0
            ? 'No teams created yet. Create a team inside an active department.'
            : 'No teams match the current filters.';
          grid.innerHTML = `<div class="ws-empty-inline" style="grid-column:1/-1;">${esc(emptyMsg)}</div>`;
          return;
        }
        grid.innerHTML = paged.map((t, idx) => {
          const status = (t.status || 'ACTIVE').toUpperCase();
          const leadLabel = t.teamLeadName ? `Lead: ${esc(t.teamLeadName)}` : 'Lead: Unassigned';
          return `
            <article class="org-dir-card org-dir-card--${THEMES[idx % THEMES.length]}" data-url="${esc(t.detailUrl)}">
              <div>
                <div class="org-dir-card-top">
                  <div class="org-dir-card-icon">${OrgUI.renderIconSvg(t.icon || 'users', t.logoUrl)}</div>
                  <div class="org-dir-card-header-info">
                    <h3 class="org-dir-card-title">${esc(t.name)}</h3>
                    <p class="org-dir-card-sub">${esc(t.departmentName || 'Unassigned')}</p>
                  </div>
                </div>
                <div class="org-dir-card-badges">
                  <span class="org-meta-badge ${OrgUI.statusBadgeClass(status)}">${esc(status)}</span>
                  <span class="org-meta-badge">${esc(t.code)}</span>
                  <span class="org-meta-badge">${leadLabel}</span>
                  <span class="org-meta-badge">${t.memberCount ?? 0} Members · ${t.projectCount || 0} Projects</span>
                </div>
              </div>
              <div class="org-dir-card-bottom">
                <div class="org-dir-card-stats">${esc(t.category || 'General')}</div>
                <div class="org-dir-card-actions">
                  ${t.canManageMembers ? `<a href="${esc(t.detailUrl)}?tab=members" class="org-btn-secondary org-btn-sm" data-stop-row>Members</a>` : ''}
                  <a href="${esc(t.detailUrl)}" class="org-dir-card-arrow" data-stop-row>&rarr;</a>
                </div>
              </div>
            </article>`;
        }).join('');
        grid.querySelectorAll('.org-dir-card').forEach(card => {
          card.addEventListener('click', (e) => {
            if (!e.target.closest('[data-stop-row]')) window.location.href = card.getAttribute('data-url');
          });
        });
      },
      renderTable: (paged) => {
        const tbody = document.getElementById('ws-team-tbody');
        if (!tbody) return;
        if (!paged.length) {
          const emptyMsg = state.allTeams.length === 0
            ? 'No teams created yet. Create a team inside an active department.'
            : 'No teams match the current filters.';
          tbody.innerHTML = `<tr><td colspan="6"><div class="ws-empty-inline">${esc(emptyMsg)}</div></td></tr>`;
          return;
        }
        tbody.innerHTML = paged.map(t => {
          const status = (t.status || 'ACTIVE').toUpperCase();
          const leadCell = t.teamLeadName
            ? `<div class="org-dir-table-person"><span class="org-dir-table-avatar">${esc(t.teamLeadInitials || 'TL')}</span><span>${esc(t.teamLeadName)}</span></div>`
            : `<span class="ws-unassigned-text">Unassigned</span>`;
          return `
            <tr class="org-row-clickable" data-url="${esc(t.detailUrl)}">
              <td>
                <div class="org-dir-table-entity">
                  <div class="org-dir-table-icon">${OrgUI.renderIconSvg(t.icon || 'users', t.logoUrl)}</div>
                  <div>
                    <div class="org-dir-table-name"><span>${esc(t.name)}</span><span class="org-meta-badge">${esc(t.code)}</span></div>
                    <div class="org-dir-table-meta">${t.projectCount || 0} project(s)</div>
                  </div>
                </div>
              </td>
              <td>${esc(t.departmentName || 'Unassigned')}</td>
              <td>${leadCell}</td>
              <td><strong>${t.memberCount ?? 0}</strong></td>
              <td><span class="org-meta-badge ${OrgUI.statusBadgeClass(status)}">${esc(status)}</span></td>
              <td>
                <div class="org-row-actions">
                  <a href="${esc(t.detailUrl)}" class="org-btn-secondary org-btn-sm" data-stop-row>View</a>
                  ${t.canManageMembers ? `<a href="${esc(t.detailUrl)}?tab=members" class="org-btn-secondary org-btn-sm" data-stop-row>Members</a>` : ''}
                </div>
              </td>
            </tr>`;
        }).join('');
        tbody.querySelectorAll('tr.org-row-clickable').forEach(tr => {
          tr.addEventListener('click', (e) => {
            if (!e.target.closest('[data-stop-row]')) window.location.href = tr.getAttribute('data-url');
          });
        });
      }
    });
    return collection;
  }

  function populateDeptFilter() {
    const sel = document.getElementById('ws-team-dept-filter');
    if (!sel) return;
    const prev = state.deptFilter;
    sel.innerHTML = '<option value="ALL">All Departments</option>'
      + state.allDepartments.map(d => `<option value="${esc(d.id)}">${esc(d.name)}</option>`).join('');
    sel.value = state.allDepartments.some(d => d.id === prev) ? prev : 'ALL';
    state.deptFilter = sel.value;
  }

  function filterTeams() {
    const q = (state.search || '').trim().toLowerCase();
    return state.allTeams.filter(t => {
      if (q) {
        const hit = (t.name && t.name.toLowerCase().includes(q))
          || (t.code && t.code.toLowerCase().includes(q))
          || (t.departmentName && t.departmentName.toLowerCase().includes(q))
          || (t.teamLeadName && t.teamLeadName.toLowerCase().includes(q));
        if (!hit) return false;
      }
      if (state.deptFilter !== 'ALL' && t.departmentId !== state.deptFilter) {
        return false;
      }
      switch (state.statusFilter) {
        case 'ACTIVE': return (t.status || '').toUpperCase() === 'ACTIVE';
        case 'ARCHIVED': return (t.status || '').toUpperCase() === 'ARCHIVED';
        case 'NO_LEAD': return !t.teamLeadName;
        case 'NO_MEMBERS': return (t.memberCount || 0) === 0;
        case 'NO_PROJECTS': return (t.projectCount || 0) === 0;
        default: return true;
      }
    });
  }

  function renderFiltered() {
    ensureCollection().setItems(filterTeams());
  }

  function render(overview, searchQuery) {
    state.allTeams = (overview && overview.teams) || [];
    state.allDepartments = (overview && overview.departments) || [];
    state.search = searchQuery || '';
    const perms = (overview && overview.permissions) || {};
    const createBtn = document.getElementById('ws-team-create-btn');
    if (createBtn) {
      createBtn.style.display = perms.canCreateTeam ? 'inline-flex' : 'none';
    }
    populateDeptFilter();
    renderFiltered();
  }

  function bindEvents(callbacks) {
    ensureCollection();
    const deptSel = document.getElementById('ws-team-dept-filter');
    if (deptSel) {
      deptSel.addEventListener('change', () => {
        state.deptFilter = deptSel.value;
        renderFiltered();
      });
    }
    const statusSel = document.getElementById('ws-team-filter-select');
    if (statusSel) {
      statusSel.addEventListener('change', () => {
        state.statusFilter = statusSel.value;
        renderFiltered();
      });
    }
    const createBtn = document.getElementById('ws-team-create-btn');
    if (createBtn && callbacks && callbacks.onCreateTeam) {
      createBtn.addEventListener('click', callbacks.onCreateTeam);
    }
  }

  function setSearch(q) {
    state.search = q || '';
    renderFiltered();
  }

  return { render, bindEvents, setSearch };
})();
