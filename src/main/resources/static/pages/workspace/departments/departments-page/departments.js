/**
 * BRICK — Departments Listing Page Controller
 * Path: /pages/workspace/departments/departments-page/departments.js
 */
(async () => {
  const user = await OrgUI.initShell();
  if (!user) return;

  const PAGE_SIZE = OrgUI.PAGE_SIZE || 10;
  const CARD_THEMES = OrgUI.CARD_THEMES || ['lavender', 'peach', 'blue', 'green'];

  const state = {
    items: [],
    options: null,
    editingDeptId: null,
    selectedIcon: 'building',
    uploadedCoverUrl: null,
    pendingArchive: null,
    debounceTimer: null,
    viewMode: localStorage.getItem('brick-departments-view') === 'table' ? 'table' : 'cards',
    currentPage: 1,
    editTeams: [],
    editDeptMembers: []
  };

  const els = {
    search: document.getElementById('dept-search-input'),
    status: document.getElementById('dept-status-filter'),
    category: document.getElementById('dept-category-filter'),
    sort: document.getElementById('dept-sort-select'),
    cardsGrid: document.getElementById('dept-cards-container'),
    tableWrap: document.getElementById('dept-table-container'),
    tbody: document.getElementById('dept-table-body'),
    paginationBar: document.getElementById('dept-pagination-bar'),
    paginationInfo: document.getElementById('dept-pagination-info'),
    paginationControls: document.getElementById('dept-pagination-controls'),
    btnViewCards: document.getElementById('btn-dept-view-cards'),
    btnViewTable: document.getElementById('btn-dept-view-table'),
    errBanner: document.getElementById('dept-error-banner'),
    btnCreate: document.getElementById('btn-create-dept')
  };

  function applyViewMode(mode) {
    state.viewMode = OrgUI.applyViewMode({
      mode,
      storageKey: 'brick-departments-view',
      btnCards: els.btnViewCards,
      btnTable: els.btnViewTable,
      cardsEl: els.cardsGrid,
      tableEl: els.tableWrap
    });
  }

  async function loadDepartments() {
    els.errBanner.classList.add('org-hidden');
    if (window.WorkspaceScopeFilter) {
      await window.WorkspaceScopeFilter.ready();
      if (!loadDepartments._scopeBound) {
        loadDepartments._scopeBound = true;
        window.WorkspaceScopeFilter.onChange(() => loadDepartments());
      }
    }
    const [sortBy, sortDir] = (els.sort.value || 'name:asc').split(':');
    const params = new URLSearchParams({
      search: els.search.value.trim(),
      status: els.status.value,
      category: els.category.value,
      sortBy,
      sortDir,
      page: '0',
      size: '100'
    });
    if (window.WorkspaceScopeFilter) {
      window.WorkspaceScopeFilter.appendParams(params);
    }

    try {
      const data = await OrgUI.apiFetch('/api/departments/directory?' + params.toString());
      state.items = data.items || [];
      state.currentPage = 1;
      renderSummary(data.summary || {});
      renderDirectory();
      els.btnCreate.classList.toggle('org-hidden', !data.canCreateDepartment);
    } catch (err) {
      els.errBanner.textContent = err.message || 'Unable to load departments.';
      els.errBanner.classList.remove('org-hidden');
      if (els.cardsGrid) {
        els.cardsGrid.innerHTML = `<div class="org-state-box" style="grid-column: 1 / -1;">Failed to load departments.</div>`;
      }
      els.tbody.innerHTML = `<tr><td colspan="8"><div class="org-state-box">Failed to load departments.</div></td></tr>`;
      if (els.paginationBar) els.paginationBar.style.display = 'none';
    }
  }

  function renderSummary(summary) {
    document.getElementById('kpi-total-depts').textContent = summary.totalDepartments ?? 0;
    document.getElementById('kpi-active-depts').textContent = summary.activeDepartments ?? 0;
    document.getElementById('kpi-total-teams').textContent = summary.totalTeams ?? 0;
    document.getElementById('kpi-total-emps').textContent = summary.totalEmployees ?? 0;
    document.getElementById('kpi-active-projects').textContent = summary.activeProjects ?? 0;
  }

  function renderDirectory() {
    const all = state.items || [];
    const total = all.length;
    const totalPages = Math.max(1, Math.ceil(total / PAGE_SIZE));
    if (state.currentPage > totalPages) state.currentPage = totalPages;
    if (state.currentPage < 1) state.currentPage = 1;

    const startIdx = (state.currentPage - 1) * PAGE_SIZE;
    const paged = all.slice(startIdx, startIdx + PAGE_SIZE);

    renderCards(paged);
    renderTable(paged);
    OrgUI.renderPaginationBar({
      barEl: els.paginationBar,
      infoEl: els.paginationInfo,
      controlsEl: els.paginationControls,
      total,
      currentPage: state.currentPage,
      pageSize: PAGE_SIZE,
      onPageChange: (next) => {
        state.currentPage = next;
        renderDirectory();
        window.scrollTo({ top: 0, behavior: 'smooth' });
      }
    });
  }

  function renderCards(items) {
    if (!els.cardsGrid) return;
    if (!items.length) {
      els.cardsGrid.innerHTML = `
        <div class="org-state-box" style="grid-column: 1 / -1;">
          <div class="org-state-title">No departments found</div>
          <div>Create your first department or adjust search filters.</div>
        </div>`;
      return;
    }

    els.cardsGrid.innerHTML = items.map((d, idx) => {
      const theme = CARD_THEMES[idx % CARD_THEMES.length];
      const statusLabel = (d.status || 'ACTIVE').toUpperCase();
      const isArchived = statusLabel === 'ARCHIVED';
      const parentLine = d.parentDepartmentName ? ` · Parent: ${OrgUI.esc(d.parentDepartmentName)}` : '';
      const headLabel = d.headName ? `Head: ${OrgUI.esc(d.headName)}` : 'Head: Unassigned';
      const descText = d.description || d.subtitle || `${d.category || 'General'} department`;

      return `
        <article class="org-dir-card org-dir-card--${theme}" data-dept-id="${OrgUI.esc(d.id)}">
          <div>
            <div class="org-dir-card-top">
              <div class="org-dir-card-icon">${OrgUI.renderIconSvg(d.icon, d.coverImageUrl)}</div>
              <div class="org-dir-card-header-info">
                <h3 class="org-dir-card-title">${OrgUI.esc(d.name)}</h3>
                <p class="org-dir-card-sub">${OrgUI.esc(d.category || 'General')}${parentLine}</p>
              </div>
            </div>
            <p class="org-dir-card-desc">${OrgUI.esc(descText)}</p>
            <div class="org-dir-card-badges">
              <span class="org-meta-badge ${OrgUI.statusBadgeClass(statusLabel)}">${OrgUI.esc(statusLabel)}</span>
              <span class="org-meta-badge">${OrgUI.esc(d.code)}</span>
              <span class="org-meta-badge">${headLabel}</span>
              <span class="org-meta-badge">${d.teamCount} Teams · ${d.memberCount} Employees · ${d.projectCount} Projects</span>
            </div>
          </div>
          <div class="org-dir-card-bottom">
            <div class="org-dir-card-stats">Created ${OrgUI.esc(OrgUI.formatDate(d.createdAt))}</div>
            <div class="org-dir-card-actions">
              <button type="button" class="org-btn-secondary org-btn-sm btn-edit-dept" data-id="${OrgUI.esc(d.id)}" data-stop-row>Edit</button>
              <button type="button" class="org-btn-secondary org-btn-sm btn-archive-dept" data-id="${OrgUI.esc(d.id)}" data-name="${OrgUI.esc(d.name)}" data-status="${OrgUI.esc(d.status)}" data-stop-row>
                ${isArchived ? 'Activate' : 'Archive'}
              </button>
              <a href="/workspace/departments/${OrgUI.esc(d.id)}" class="org-dir-card-arrow" title="Open department details" data-stop-row>&rarr;</a>
            </div>
          </div>
        </article>`;
    }).join('');

    els.cardsGrid.querySelectorAll('.org-dir-card').forEach(card => {
      card.addEventListener('click', (e) => {
        if (e.target.closest('[data-stop-row]')) return;
        window.location.href = `/workspace/departments/${card.getAttribute('data-dept-id')}`;
      });
    });

    bindActionButtons(els.cardsGrid);
  }

  function renderTable(items) {
    if (!items.length) {
      els.tbody.innerHTML = `
        <tr><td colspan="8">
          <div class="org-state-box">
            <div class="org-state-title">No departments found</div>
            <div>Create your first department or adjust search filters.</div>
          </div>
        </td></tr>`;
      return;
    }

    els.tbody.innerHTML = items.map(d => {
      const headCell = d.headName
        ? `<div class="org-dir-table-person"><span class="org-dir-table-avatar">${OrgUI.esc(d.headInitials || 'DH')}</span><span>${OrgUI.esc(d.headName)}</span></div>`
        : `<span style="color:var(--dash-text-light);">Unassigned</span>`;
      const parentLine = d.parentDepartmentName ? ` · Parent: ${OrgUI.esc(d.parentDepartmentName)}` : '';
      const statusLabel = (d.status || 'ACTIVE').toUpperCase();
      const isArchived = statusLabel === 'ARCHIVED';

      return `
        <tr class="org-row-clickable" data-dept-id="${OrgUI.esc(d.id)}">
          <td>
            <div class="org-dir-table-entity">
              <div class="org-dir-table-icon">${OrgUI.renderIconSvg(d.icon, d.coverImageUrl)}</div>
              <div>
                <div class="org-dir-table-name">
                  <span>${OrgUI.esc(d.name)}</span>
                  <span class="org-meta-badge">${OrgUI.esc(d.code)}</span>
                </div>
                <div class="org-dir-table-meta">${OrgUI.esc(d.category || 'General')}${parentLine}</div>
              </div>
            </div>
          </td>
          <td>${headCell}</td>
          <td><strong>${d.teamCount}</strong></td>
          <td><strong>${d.memberCount}</strong></td>
          <td><strong>${d.projectCount}</strong></td>
          <td><span class="org-meta-badge ${OrgUI.statusBadgeClass(statusLabel)}">${OrgUI.esc(statusLabel)}</span></td>
          <td style="white-space:nowrap;">${OrgUI.formatDate(d.createdAt)}</td>
          <td>
            <div class="org-row-actions">
              <a href="/workspace/departments/${OrgUI.esc(d.id)}" class="org-btn-secondary org-btn-sm" data-stop-row>View</a>
              <button type="button" class="org-btn-secondary org-btn-sm btn-edit-dept" data-id="${OrgUI.esc(d.id)}" data-stop-row>Edit</button>
              <button type="button" class="org-btn-secondary org-btn-sm btn-archive-dept" data-id="${OrgUI.esc(d.id)}" data-name="${OrgUI.esc(d.name)}" data-status="${OrgUI.esc(d.status)}" data-stop-row>
                ${isArchived ? 'Activate' : 'Archive'}
              </button>
            </div>
          </td>
        </tr>`;
    }).join('');

    els.tbody.querySelectorAll('tr.org-row-clickable').forEach(row => {
      row.addEventListener('click', (e) => {
        if (e.target.closest('[data-stop-row]')) return;
        window.location.href = `/workspace/departments/${row.getAttribute('data-dept-id')}`;
      });
    });

    bindActionButtons(els.tbody);
  }

  function bindActionButtons(rootEl) {
    rootEl.querySelectorAll('.btn-edit-dept').forEach(btn => {
      btn.addEventListener('click', () => openDepartmentModal(btn.getAttribute('data-id')));
    });

    rootEl.querySelectorAll('.btn-archive-dept').forEach(btn => {
      btn.addEventListener('click', () => openArchiveModal(
        btn.getAttribute('data-id'),
        btn.getAttribute('data-name'),
        btn.getAttribute('data-status')
      ));
    });
  }

  async function openDepartmentModal(deptId = null) {
    state.editingDeptId = deptId;
    const modalErr = document.getElementById('dept-modal-error');
    modalErr.classList.add('org-hidden');
    document.getElementById('dept-modal-form').reset();

    const qs = deptId ? `?excludeDepartmentId=${encodeURIComponent(deptId)}` : '';
    try {
      state.options = await OrgUI.apiFetch('/api/departments/options' + qs);
    } catch (err) {
      OrgUI.showToast(err.message || 'Failed to load form options', true);
      return;
    }

    const catSel = document.getElementById('df-category');
    catSel.innerHTML = '<option value="">None / Uncategorized</option>'
      + (state.options.categories || []).map(c => `<option value="${OrgUI.esc(c)}">${OrgUI.esc(c)}</option>`).join('');

    const parentSel = document.getElementById('df-parent');
    parentSel.innerHTML = '<option value="">Top-level department</option>'
      + (state.options.parentDepartments || []).map(p => `<option value="${OrgUI.esc(p.id)}">${OrgUI.esc(p.name)} (${OrgUI.esc(p.code)})</option>`).join('');

    const empOptionsHtml = (state.options.employees || []).map(e =>
      `<option value="${OrgUI.esc(e.id)}">${OrgUI.esc(e.name)} · ${OrgUI.esc(e.jobTitle || 'Member')}</option>`
    ).join('');
    document.getElementById('df-head').innerHTML = '<option value="">Unassigned (optional)</option>' + empOptionsHtml;
    document.getElementById('df-assistant').innerHTML = '<option value="">None (optional)</option>' + empOptionsHtml;
    document.getElementById('df-manager').innerHTML = '<option value="">None (optional)</option>' + empOptionsHtml;

    state.selectedIcon = 'building';
    state.uploadedCoverUrl = null;
    updateCoverPreview(null);

    const tmSection = document.getElementById('df-teams-members-section');
    const tmSearch = document.getElementById('df-tm-search');
    if (tmSearch) tmSearch.value = '';
    state.editTeams = [];
    state.editDeptMembers = [];

    const existing = deptId ? state.items.find(d => d.id === deptId) : null;
    if (existing) {
      document.getElementById('dept-modal-title').textContent = 'edit department.';
      document.getElementById('btn-submit-dept-modal').textContent = 'Save Changes';
      document.getElementById('df-name').value = existing.name || '';
      document.getElementById('df-code').value = existing.code || '';
      document.getElementById('df-description').value = existing.description || '';
      catSel.value = existing.category || '';
      parentSel.value = existing.parentDepartmentId || '';
      document.getElementById('df-head').value = existing.headEmployeeId || existing.headUserId || '';
      document.getElementById('df-assistant').value = existing.assistantHeadId || '';
      document.getElementById('df-manager').value = existing.reportingManagerId || '';
      document.getElementById('df-visibility').value = existing.visibility || 'ORGANIZATION_WIDE';
      document.getElementById('df-status-display').value = existing.status || 'ACTIVE';
      document.getElementById('df-created-by').value = existing.createdByName || user.fullName || 'Workspace User';
      document.getElementById('df-created-date').value = OrgUI.formatDate(existing.createdAt);
      state.selectedIcon = existing.icon || 'building';
      if (existing.coverImageUrl) {
        state.uploadedCoverUrl = existing.coverImageUrl;
        updateCoverPreview(existing.coverImageUrl);
      }
      if (tmSection) {
        tmSection.classList.remove('org-hidden');
        const link = document.getElementById('df-manage-members-link');
        if (link) link.href = `/workspace/departments/${deptId}`;
        loadDepartmentTeamsAndMembersForModal(deptId);
      }
    } else {
      if (tmSection) tmSection.classList.add('org-hidden');
      document.getElementById('dept-modal-title').textContent = 'create department.';
      document.getElementById('btn-submit-dept-modal').textContent = 'Create Department';
      document.getElementById('df-code').value = 'DEPT-NEW-01';
      document.getElementById('df-status-display').value = 'Active (Default)';
      document.getElementById('df-created-by').value = user.fullName || user.email || 'Current User';
      document.getElementById('df-created-date').value = OrgUI.formatDate(new Date().toISOString());
    }

    OrgUI.renderIconPicker('df-icon-picker', state.options.icons || ['building', 'code', 'palette'], state.selectedIcon, (ic) => {
      state.selectedIcon = ic;
    });

    OrgUI.openModal('dept-form-modal');
  }

  async function loadDepartmentTeamsAndMembersForModal(deptId) {
    const listEl = document.getElementById('df-teams-members-list');
    const summaryEl = document.getElementById('df-tm-summary');
    if (listEl) listEl.innerHTML = '<div class="dept-empty-note">Loading teams and team members...</div>';
    try {
      const [teams, members] = await Promise.all([
        OrgUI.apiFetch(`/api/departments/${deptId}/teams`),
        OrgUI.apiFetch(`/api/departments/${deptId}/members?status=ALL`)
      ]);
      state.editTeams = teams || [];
      state.editDeptMembers = members || [];
      renderDepartmentTeamsAndMembersModal();
    } catch (err) {
      if (summaryEl) summaryEl.textContent = '0 Teams · 0 Members';
      if (listEl) listEl.innerHTML = `<div class="dept-empty-note">${OrgUI.esc(err.message || 'Could not load team members.')}</div>`;
    }
  }

  function renderDepartmentTeamsAndMembersModal() {
    OrgUI.renderDepartmentTeamsAndMembers(document.getElementById('df-teams-members-list'), {
      teams: state.editTeams || [],
      members: state.editDeptMembers || [],
      query: document.getElementById('df-tm-search')?.value || '',
      summaryEl: document.getElementById('df-tm-summary')
    });
  }

  function updateCoverPreview(url) {
    const preview = document.getElementById('df-cover-preview');
    const clearBtn = document.getElementById('btn-clear-dept-cover');
    const label = document.getElementById('df-cover-label');
    if (url) {
      preview.innerHTML = `<img src="${OrgUI.esc(url)}" alt="Department cover preview">`;
      preview.classList.remove('org-hidden');
      clearBtn.classList.remove('org-hidden');
      label.textContent = 'Cover image uploaded';
    } else {
      preview.innerHTML = '';
      preview.classList.add('org-hidden');
      clearBtn.classList.add('org-hidden');
      label.textContent = 'PNG, JPEG, WebP up to 5MB';
    }
  }

  function openArchiveModal(deptId, name, currentStatus) {
    const isArchived = (currentStatus || '').toUpperCase() === 'ARCHIVED';
    state.pendingArchive = { deptId, nextStatus: isArchived ? 'ACTIVE' : 'ARCHIVED' };
    document.getElementById('dept-archive-title').textContent = isArchived ? 'Reactivate Department' : 'Archive Department';
    document.getElementById('dept-archive-message').textContent = isArchived
      ? `Reactivate "${name}" so teams and members can be assigned again?`
      : `Archive "${name}"? Archived departments preserve history but cannot accept new teams or members.`;
    document.getElementById('dept-archive-reason').value = '';
    document.getElementById('dept-archive-error').classList.add('org-hidden');
    OrgUI.openModal('dept-archive-modal');
  }

  document.getElementById('df-tm-search')?.addEventListener('input', () => {
    renderDepartmentTeamsAndMembersModal();
  });

  // Event Listeners
  document.getElementById('df-name').addEventListener('input', (e) => {
    if (!state.editingDeptId) {
      document.getElementById('df-code').value = OrgUI.generateCodePreview(e.target.value, 'DEPT');
    }
  });

  document.getElementById('btn-choose-dept-cover').addEventListener('click', () => {
    document.getElementById('df-cover-file').click();
  });

  document.getElementById('df-cover-file').addEventListener('change', async (e) => {
    const file = e.target.files[0];
    if (!file) return;
    try {
      const uploaded = await OrgUI.uploadImage(file, 'departments');
      state.uploadedCoverUrl = uploaded.url;
      updateCoverPreview(uploaded.url);
      OrgUI.showToast('Cover image uploaded');
    } catch (err) {
      OrgUI.showToast(err.message || 'Image upload failed', true);
    }
  });

  document.getElementById('btn-clear-dept-cover').addEventListener('click', () => {
    state.uploadedCoverUrl = null;
    updateCoverPreview(null);
  });

  document.getElementById('dept-modal-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    const modalErr = document.getElementById('dept-modal-error');
    modalErr.classList.add('org-hidden');

    const name = document.getElementById('df-name').value.trim();
    const description = document.getElementById('df-description').value.trim();
    if (!name || !description) {
      modalErr.textContent = 'Department name and description are required.';
      modalErr.classList.remove('org-hidden');
      return;
    }

    const headVal = document.getElementById('df-head').value || null;
    const assistVal = document.getElementById('df-assistant').value || null;
    const mgrVal = document.getElementById('df-manager').value || null;
    const parentVal = document.getElementById('df-parent').value || null;

    const payload = {
      name,
      description,
      subtitle: description.substring(0, 120),
      category: document.getElementById('df-category').value || null,
      icon: state.selectedIcon,
      coverImageUrl: state.uploadedCoverUrl,
      parentDepartmentId: parentVal,
      departmentHeadId: headVal,
      assistantDepartmentHeadId: assistVal,
      reportingManagerId: mgrVal,
      visibility: document.getElementById('df-visibility').value
    };

    if (state.editingDeptId) {
      payload.clearParentDepartment = !parentVal;
      payload.clearDepartmentHead = !headVal;
      payload.clearAssistantDepartmentHead = !assistVal;
      payload.clearReportingManager = !mgrVal;
    }

    try {
      if (state.editingDeptId) {
        await OrgUI.apiFetch(`/api/departments/${state.editingDeptId}`, { method: 'PUT', body: payload });
        OrgUI.showToast('Department updated');
      } else {
        await OrgUI.apiFetch('/api/departments', { method: 'POST', body: payload });
        OrgUI.showToast('Department created');
      }
      OrgUI.closeModal('dept-form-modal');
      await loadDepartments();
    } catch (err) {
      modalErr.textContent = err.message || 'Failed to save department';
      modalErr.classList.remove('org-hidden');
    }
  });

  document.getElementById('btn-confirm-archive-dept').addEventListener('click', async () => {
    if (!state.pendingArchive) return;
    const errEl = document.getElementById('dept-archive-error');
    errEl.classList.add('org-hidden');
    try {
      await OrgUI.apiFetch(`/api/departments/${state.pendingArchive.deptId}/status`, {
        method: 'PATCH',
        body: {
          status: state.pendingArchive.nextStatus,
          reason: document.getElementById('dept-archive-reason').value.trim() || null
        }
      });
      OrgUI.closeModal('dept-archive-modal');
      OrgUI.showToast('Department status updated');
      await loadDepartments();
    } catch (err) {
      errEl.textContent = err.message || 'Unable to change department status';
      errEl.classList.remove('org-hidden');
    }
  });

  els.btnCreate.addEventListener('click', () => openDepartmentModal(null));
  document.getElementById('btn-close-dept-modal').addEventListener('click', () => OrgUI.closeModal('dept-form-modal'));
  document.getElementById('btn-cancel-dept-modal').addEventListener('click', () => OrgUI.closeModal('dept-form-modal'));
  document.getElementById('btn-close-archive-modal').addEventListener('click', () => OrgUI.closeModal('dept-archive-modal'));
  document.getElementById('btn-cancel-archive-modal').addEventListener('click', () => OrgUI.closeModal('dept-archive-modal'));

  if (els.btnViewCards) els.btnViewCards.addEventListener('click', () => applyViewMode('cards'));
  if (els.btnViewTable) els.btnViewTable.addEventListener('click', () => applyViewMode('table'));

  els.search.addEventListener('input', () => {
    clearTimeout(state.debounceTimer);
    state.debounceTimer = setTimeout(loadDepartments, 250);
  });
  [els.status, els.category, els.sort].forEach(sel => sel.addEventListener('change', loadDepartments));

  applyViewMode(state.viewMode);
  await loadDepartments();
})();
