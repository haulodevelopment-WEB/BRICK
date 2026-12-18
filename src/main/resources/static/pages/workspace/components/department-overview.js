/**
 * BRICK Workspace Overview — Department Overview Component (Cards + Table + 10/page)
 */
window.WorkspaceComponents = window.WorkspaceComponents || {};

window.WorkspaceComponents.DepartmentOverview = (() => {
  const esc = (s) => (window.OrgUI ? OrgUI.esc(s) : String(s ?? ''));
  const THEMES = (window.OrgUI && OrgUI.CARD_THEMES) || ['lavender', 'peach', 'blue', 'green'];

  let state = {
    allDepartments: [],
    filter: 'ALL',
    search: ''
  };
  let collection = null;

  function ensureCollection() {
    if (collection) return collection;
    collection = OrgUI.createCollectionController({
      storageKey: 'brick-ws-dept-overview-view',
      btnCards: document.getElementById('ws-dept-btn-cards'),
      btnTable: document.getElementById('ws-dept-btn-table'),
      cardsEl: document.getElementById('ws-dept-cards'),
      tableEl: document.getElementById('ws-dept-table-wrap'),
      paginationBar: document.getElementById('ws-dept-pagination-bar'),
      paginationInfo: document.getElementById('ws-dept-pagination-info'),
      paginationControls: document.getElementById('ws-dept-pagination-controls'),
      scrollTarget: document.getElementById('ws-section-departments'),
      renderCards: (paged) => {
        const grid = document.getElementById('ws-dept-cards');
        if (!grid) return;
        if (!paged.length) {
          const emptyMsg = state.allDepartments.length === 0
            ? 'No departments created yet. Create a department to structure your organization.'
            : 'No departments match the current filter.';
          grid.innerHTML = `<div class="ws-empty-inline" style="grid-column:1/-1;">${esc(emptyMsg)}</div>`;
          return;
        }
        grid.innerHTML = paged.map((d, idx) => {
          const status = (d.status || 'ACTIVE').toUpperCase();
          const headLabel = d.headName ? `Head: ${esc(d.headName)}` : 'Head: Not assigned';
          return `
            <article class="org-dir-card org-dir-card--${THEMES[idx % THEMES.length]}" data-url="${esc(d.detailUrl)}">
              <div>
                <div class="org-dir-card-top">
                  <div class="org-dir-card-icon">${OrgUI.renderIconSvg(d.icon, d.coverImageUrl)}</div>
                  <div class="org-dir-card-header-info">
                    <h3 class="org-dir-card-title">${esc(d.name)}</h3>
                    <p class="org-dir-card-sub">${esc(d.category || 'General')} · ${d.activeProjectCount || 0} active projects</p>
                  </div>
                </div>
                <div class="org-dir-card-badges">
                  <span class="org-meta-badge ${OrgUI.statusBadgeClass(status)}">${esc(status)}</span>
                  <span class="org-meta-badge">${esc(d.code)}</span>
                  <span class="org-meta-badge">${headLabel}</span>
                  <span class="org-meta-badge">${d.teamCount ?? 0} Teams · ${d.employeeCount ?? 0} Employees</span>
                </div>
              </div>
              <div class="org-dir-card-bottom">
                <div class="org-dir-card-stats">${d.activeTeamCount ?? d.teamCount ?? 0} active teams</div>
                <div class="org-dir-card-actions">
                  ${d.canManageEmployees ? `<a href="${esc(d.detailUrl)}?tab=people" class="org-btn-secondary org-btn-sm" data-stop-row>People</a>` : ''}
                  <a href="${esc(d.detailUrl)}" class="org-dir-card-arrow" data-stop-row>&rarr;</a>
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
        const tbody = document.getElementById('ws-dept-tbody');
        if (!tbody) return;
        if (!paged.length) {
          const emptyMsg = state.allDepartments.length === 0
            ? 'No departments created yet. Create a department to structure your organization.'
            : 'No departments match the current filter.';
          tbody.innerHTML = `<tr><td colspan="6"><div class="ws-empty-inline">${esc(emptyMsg)}</div></td></tr>`;
          return;
        }
        tbody.innerHTML = paged.map(d => {
          const status = (d.status || 'ACTIVE').toUpperCase();
          const headCell = d.headName
            ? `<div class="org-dir-table-person"><span class="org-dir-table-avatar">${esc(d.headInitials || 'DH')}</span><span>${esc(d.headName)}</span></div>`
            : `<span class="ws-unassigned-text">Not assigned</span>`;
          return `
            <tr class="org-row-clickable" data-url="${esc(d.detailUrl)}">
              <td>
                <div class="org-dir-table-entity">
                  <div class="org-dir-table-icon">${OrgUI.renderIconSvg(d.icon, d.coverImageUrl)}</div>
                  <div>
                    <div class="org-dir-table-name"><span>${esc(d.name)}</span><span class="org-meta-badge">${esc(d.code)}</span></div>
                    <div class="org-dir-table-meta">${esc(d.category || 'General')} · ${d.activeProjectCount || 0} active projects</div>
                  </div>
                </div>
              </td>
              <td>${headCell}</td>
              <td><strong>${d.teamCount ?? 0}</strong></td>
              <td><strong>${d.employeeCount ?? 0}</strong></td>
              <td><span class="org-meta-badge ${OrgUI.statusBadgeClass(status)}">${esc(status)}</span></td>
              <td>
                <div class="org-row-actions">
                  <a href="${esc(d.detailUrl)}" class="org-btn-secondary org-btn-sm" data-stop-row>View</a>
                  ${d.canManageEmployees ? `<a href="${esc(d.detailUrl)}?tab=people" class="org-btn-secondary org-btn-sm" data-stop-row>People</a>` : ''}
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

  function filterDepartments() {
    const q = (state.search || '').trim().toLowerCase();
    return state.allDepartments.filter(d => {
      if (q) {
        const hit = (d.name && d.name.toLowerCase().includes(q))
          || (d.code && d.code.toLowerCase().includes(q))
          || (d.headName && d.headName.toLowerCase().includes(q));
        if (!hit) return false;
      }
      switch (state.filter) {
        case 'ACTIVE': return (d.status || '').toUpperCase() === 'ACTIVE';
        case 'ARCHIVED': return (d.status || '').toUpperCase() === 'ARCHIVED';
        case 'NO_HEAD': return !d.headName;
        case 'NO_TEAMS': return (d.teamCount || 0) === 0;
        case 'NO_EMPLOYEES': return (d.employeeCount || 0) === 0;
        default: return true;
      }
    });
  }

  function renderFiltered() {
    ensureCollection().setItems(filterDepartments());
  }

  function render(overview, searchQuery) {
    state.allDepartments = (overview && overview.departments) || [];
    state.search = searchQuery || '';
    const perms = (overview && overview.permissions) || {};
    const createBtn = document.getElementById('ws-dept-create-btn');
    if (createBtn) {
      createBtn.style.display = perms.canCreateDepartment ? 'inline-flex' : 'none';
    }
    renderFiltered();
  }

  function bindEvents(callbacks) {
    ensureCollection();
    const filterSel = document.getElementById('ws-dept-filter-select');
    if (filterSel) {
      filterSel.addEventListener('change', () => {
        state.filter = filterSel.value;
        renderFiltered();
      });
    }
    const createBtn = document.getElementById('ws-dept-create-btn');
    if (createBtn && callbacks && callbacks.onCreateDepartment) {
      createBtn.addEventListener('click', callbacks.onCreateDepartment);
    }
  }

  function setSearch(q) {
    state.search = q || '';
    renderFiltered();
  }

  return { render, bindEvents, setSearch };
})();
