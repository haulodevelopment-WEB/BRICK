(function () {
  'use strict';

  const state = {
    status: 'ALL',
    search: '',
    departmentId: '',
    teamId: '',
    roleId: '',
    viewMode: localStorage.getItem('brick-onboarding-view') === 'CARDS' ? 'CARDS' : 'TABLE',
    page: 0,
    size: 20,
    items: [],
    summary: null,
    totalItems: 0,
    totalPages: 0,
    selectedIds: new Set(),
    refs: {
      departments: [],
      teams: [],
      roles: [],
      employees: []
    }
  };

  function showToast(msg) {
    const el = document.getElementById('inv-toast');
    if (!el) return;
    el.textContent = msg;
    el.classList.add('show');
    clearTimeout(showToast._timer);
    showToast._timer = setTimeout(() => el.classList.remove('show'), 3200);
  }

  function updateBulkButton() {
    const btn = document.getElementById('btn-bulk-actions');
    const countEl = document.getElementById('bulk-selected-count');
    if (countEl) countEl.textContent = String(state.selectedIds.size);
    if (btn) {
      btn.style.display = state.summary?.canBulkManage && state.selectedIds.size > 0 ? '' : 'none';
    }
  }

  function renderPagination() {
    const mount = document.getElementById('inv-pagination-mount');
    if (!mount) return;
    if (state.totalItems === 0) {
      mount.innerHTML = '';
      return;
    }
    const start = state.page * state.size + 1;
    const end = Math.min((state.page + 1) * state.size, state.totalItems);
    mount.innerHTML = `
      <span>Showing ${start}–${end} of ${state.totalItems} employees</span>
      <div style="display:flex;gap:0.4rem;">
        <button type="button" class="inv-mini-btn" id="inv-page-prev" ${state.page <= 0 ? 'disabled' : ''}>&larr; Prev</button>
        <button type="button" class="inv-mini-btn" id="inv-page-next" ${state.page + 1 >= state.totalPages ? 'disabled' : ''}>Next &rarr;</button>
      </div>
    `;
    document.getElementById('inv-page-prev')?.addEventListener('click', () => {
      if (state.page > 0) { state.page--; loadInvitations(); }
    });
    document.getElementById('inv-page-next')?.addEventListener('click', () => {
      if (state.page + 1 < state.totalPages) { state.page++; loadInvitations(); }
    });
  }

  async function loadInvitations() {
    try {
      const res = await window.InvitationsApi.list({
        status: state.status,
        search: state.search,
        departmentId: state.departmentId,
        teamId: state.teamId,
        roleId: state.roleId,
        page: state.page,
        size: state.size
      });
      state.summary = res.summary || null;
      state.items = res.items || [];
      state.totalItems = res.totalItems ?? state.items.length;
      state.totalPages = res.totalPages ?? 1;
      state.selectedIds.clear();

      const createBtn = document.getElementById('btn-send-invitation');
      if (createBtn) createBtn.style.display = state.summary?.canCreate ? '' : 'none';

      window.InvitationSummary.render(document.getElementById('inv-summary-mount'), state.summary);
      window.InvitationTable.render(
        document.getElementById('inv-table-mount'),
        state.items,
        state.viewMode
      );
      renderPagination();
    } catch (err) {
      showToast(err.message);
    }
  }

  async function handleRowAction(action, id) {
    const item = state.items.find(i => String(i.id) === String(id));
    if (!item) return;
    const modalRoot = document.getElementById('inv-modal-root');

    if (action === 'view') {
      window.InvitationDetailsModal.open({ modalRoot, id, onToast: showToast });
    } else if (action === 'resend') {
      window.ResendInvitationModal.open({ modalRoot, item, onSuccess: loadInvitations, onToast: showToast });
    } else if (action === 'revoke') {
      window.RevokeInvitationModal.open({ modalRoot, item, onSuccess: loadInvitations, onToast: showToast });
    } else if (action === 'edit-draft') {
      window.SendInvitationModal.open({ modalRoot, refs: state.refs, draftItem: item, onSuccess: loadInvitations, onToast: showToast });
    } else if (action === 'send-draft') {
      try {
        await window.InvitationsApi.sendDraft(id);
        showToast(`Invitation sent to ${item.email}`);
        if (window.WorkspaceScopeFilter) {
      await window.WorkspaceScopeFilter.ready();
      window.WorkspaceScopeFilter.onChange(() => loadInvitations());
    }
    await loadInvitations();
      } catch (err) {
        showToast(err.message);
      }
    } else if (action === 'delete-draft') {
      try {
        await window.InvitationsApi.deleteDraft(id);
        showToast('Draft deleted');
        if (window.WorkspaceScopeFilter) {
      await window.WorkspaceScopeFilter.ready();
      window.WorkspaceScopeFilter.onChange(() => loadInvitations());
    }
    await loadInvitations();
      } catch (err) {
        showToast(err.message);
      }
    } else if (action === 'reinvite') {
      window.SendInvitationModal.open({ modalRoot, refs: state.refs, prefillEmail: item.email, onSuccess: loadInvitations, onToast: showToast });
    }
  }

  async function init() {
    try {
      const [sbHtml, nbHtml] = await Promise.all([
        fetch('/fragments/sidebar/sidebar.html').then(r => r.text()),
        fetch('/fragments/navbar/navbar.html').then(r => r.text())
      ]);
      const sbMount = document.getElementById('sidebar-mount');
      const nbMount = document.getElementById('navbar-mount');
      if (sbMount) sbMount.innerHTML = sbHtml;
      if (nbMount) nbMount.innerHTML = nbHtml;
      if (window.Sidebar) window.Sidebar.init();
      if (window.Navbar) window.Navbar.init();
    } catch (_) {}

    if (window.Auth && window.Auth.checkSession) {
      await window.Auth.checkSession();
    }

    const [depts, teams, rolesRes, empRes] = await window.InvitationsApi.loadReferenceData();
    state.refs.departments = Array.isArray(depts) ? depts : (depts?.departments || []);
    state.refs.teams = Array.isArray(teams) ? teams : (teams?.teams || []);
    state.refs.roles = rolesRes?.roles || [];
    state.refs.employees = empRes?.employees || [];

    window.InvitationFilters.render(document.getElementById('inv-filters-mount'), state, state.refs, (patch) => {
      Object.assign(state, patch);
      if (patch.viewMode && Object.keys(patch).length === 1) {
        localStorage.setItem('brick-onboarding-view', patch.viewMode);
        window.InvitationTable.render(
          document.getElementById('inv-table-mount'),
          state.items,
          state.viewMode
        );
        return;
      }
      loadInvitations();
    });

    document.querySelectorAll('#inv-status-tabs .inv-tab-pill').forEach(btn => {
      btn.addEventListener('click', () => {
        state.status = btn.dataset.status || 'ALL';
        state.page = 0;
        document.querySelectorAll('#inv-status-tabs .inv-tab-pill').forEach(b => b.classList.toggle('active', b === btn));
        loadInvitations();
      });
    });

    document.getElementById('btn-send-invitation')?.addEventListener('click', () => {
      window.SendInvitationModal.open({
        modalRoot: document.getElementById('inv-modal-root'),
        refs: state.refs,
        onSuccess: loadInvitations,
        onToast: showToast
      });
    });

    document.getElementById('btn-bulk-actions')?.addEventListener('click', () => {
      if (state.selectedIds.size === 0) return;
      window.BulkInvitationModal.open({
        modalRoot: document.getElementById('inv-modal-root'),
        ids: Array.from(state.selectedIds),
        onSuccess: loadInvitations,
        onToast: showToast
      });
    });

    if (window.WorkspaceScopeFilter) {
      await window.WorkspaceScopeFilter.ready();
      window.WorkspaceScopeFilter.onChange(() => loadInvitations());
    }
    await loadInvitations();
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', init);
  } else {
    init();
  }
})();
