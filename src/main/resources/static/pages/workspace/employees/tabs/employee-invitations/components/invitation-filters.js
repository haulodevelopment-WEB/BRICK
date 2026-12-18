(function () {
  'use strict';

  const esc = (s) => (window.BrickUtils ? window.BrickUtils.esc(s) : String(s ?? ''));

  window.InvitationFilters = {
    render(mountEl, state, refs, onChange) {
      if (!mountEl) return;
      const depts = refs.departments || [];
      const teams = refs.teams || [];
      const roles = (refs.roles || []).filter(r => r.status === 'ACTIVE');

      mountEl.innerHTML = `
        <input id="inv-search-input" class="inv-input inv-search-input" type="search"
          placeholder="Search by name, email, department, team or inviter..." value="${esc(state.search)}" />
        <select id="inv-filter-dept" class="inv-select">
          <option value="">All Departments</option>
          ${depts.map(d => `<option value="${esc(d.id)}" ${state.departmentId === String(d.id) ? 'selected' : ''}>${esc(d.name)}</option>`).join('')}
        </select>
        <select id="inv-filter-team" class="inv-select">
          <option value="">All Teams</option>
          ${teams.map(t => `<option value="${esc(t.id)}" ${state.teamId === String(t.id) ? 'selected' : ''}>${esc(t.name)}</option>`).join('')}
        </select>
        <select id="inv-filter-role" class="inv-select">
          <option value="">All Roles</option>
          ${roles.map(r => `<option value="${esc(r.id)}" ${state.roleId === String(r.id) ? 'selected' : ''}>${esc(r.name)}</option>`).join('')}
        </select>
        <div class="inv-view-toggle" role="group" aria-label="View mode">
          <button type="button" class="inv-view-btn ${state.viewMode === 'CARDS' ? 'active' : ''}" data-view="CARDS">Cards</button>
          <button type="button" class="inv-view-btn ${state.viewMode !== 'CARDS' ? 'active' : ''}" data-view="TABLE">Table</button>
        </div>
      `;

      let timer = null;
      document.getElementById('inv-search-input')?.addEventListener('input', (e) => {
        clearTimeout(timer);
        timer = setTimeout(() => onChange({ search: e.target.value, page: 0 }), 220);
      });
      document.getElementById('inv-filter-dept')?.addEventListener('change', (e) => onChange({ departmentId: e.target.value, page: 0 }));
      document.getElementById('inv-filter-team')?.addEventListener('change', (e) => onChange({ teamId: e.target.value, page: 0 }));
      document.getElementById('inv-filter-role')?.addEventListener('change', (e) => onChange({ roleId: e.target.value, page: 0 }));
      mountEl.querySelectorAll('.inv-view-btn').forEach(btn => {
        btn.addEventListener('click', () => {
          const mode = btn.dataset.view === 'CARDS' ? 'CARDS' : 'TABLE';
          mountEl.querySelectorAll('.inv-view-btn').forEach(b => b.classList.toggle('active', b === btn));
          onChange({ viewMode: mode });
        });
      });
    }
  };
})();
