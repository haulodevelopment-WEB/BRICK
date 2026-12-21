/**
 * BRICK — Workspace Overview Page Orchestrator (workspace.js)
 * Coordinates auth, shell fragments, live /api/workspace/* data, controls, modals, and components.
 */
(() => {
  const C = window.WorkspaceComponents || {};

  const state = {
    organizationId: localStorage.getItem('brick-overview-org-id') || null,
    range: localStorage.getItem('brick-overview-range') || '30d',
    fromDate: '',
    toDate: '',
    search: '',
    overview: null,
    eventsBound: false,
    debounceTimer: null
  };

  function getContextParams() {
    const scope = window.WorkspaceScopeFilter ? window.WorkspaceScopeFilter.getScope() : null;
    return {
      organizationId: state.organizationId,
      range: state.range,
      fromDate: state.fromDate,
      toDate: state.toDate,
      scopeType: scope ? scope.scopeType : null,
      departmentId: scope ? scope.departmentId : null,
      teamId: scope ? scope.teamId : null
    };
  }

  function buildOverviewUrl() {
    const params = new URLSearchParams();
    if (state.organizationId) params.set('organizationId', state.organizationId);
    params.set('range', state.range || '30d');
    if (state.range === 'custom' && state.fromDate && state.toDate) {
      params.set('fromDate', state.fromDate);
      params.set('toDate', state.toDate);
    }
    if (window.WorkspaceScopeFilter) {
      window.WorkspaceScopeFilter.appendParams(params);
    }
    return '/api/workspace/overview?' + params.toString();
  }

  function applyHeaderAndPermissions(overview) {
    const org = (overview && overview.organization) || {};
    const perms = (overview && overview.permissions) || {};
    const summary = (overview && overview.summary) || {};
    const availableOrgs = (overview && overview.availableOrganizations) || [];

    const scopeBadge = document.getElementById('ws-role-scope-badge');
    if (scopeBadge) {
      scopeBadge.textContent = `${perms.effectiveRoleLabel || 'MEMBER'} · ${perms.statisticsScope || 'LIMITED'} SCOPE`;
    }

    const statusBanner = document.getElementById('ws-org-status-banner');
    if (statusBanner) {
      if (org.archivedOrSuspended) {
        statusBanner.textContent = `Organization "${org.name || 'Workspace'}" is ${org.status || 'SUSPENDED'}. Management mutations are disabled.`;
        statusBanner.classList.remove('org-hidden');
      } else {
        statusBanner.classList.add('org-hidden');
      }
    }

    // Multi-organization selector (visible when > 1 active organization)
    const orgSel = document.getElementById('ws-org-select');
    if (orgSel) {
      if (availableOrgs.length > 1) {
        orgSel.style.display = 'inline-block';
        orgSel.innerHTML = availableOrgs.map(o =>
          `<option value="${OrgUI.esc(o.id)}" ${o.active ? 'selected' : ''}>${OrgUI.esc(o.name)} (${OrgUI.esc(o.role)})</option>`
        ).join('');
      } else {
        orgSel.style.display = 'none';
      }
    }

    // Quick create menu visibility
    const qcWrap = document.getElementById('ws-quick-create-wrap');
    const canAnyQuickAction = perms.canInviteEmployee || perms.canCreateDepartment
      || perms.canCreateTeam || perms.canAssignDepartment || perms.canCreateProject;
    if (qcWrap) {
      qcWrap.style.display = canAnyQuickAction ? 'inline-block' : 'none';
    }
    const toggleItem = (id, allowed) => {
      const el = document.getElementById(id);
      if (el) el.style.display = allowed ? 'block' : 'none';
    };
    toggleItem('ws-qc-invite', perms.canInviteEmployee);
    toggleItem('ws-qc-dept', perms.canCreateDepartment);
    toggleItem('ws-qc-team', perms.canCreateTeam);
    toggleItem('ws-qc-assign', perms.canAssignDepartment);
    toggleItem('ws-qc-transfer', perms.canTransferEmployee);
    toggleItem('ws-qc-project', perms.canCreateProject);

    // First-time empty organization guide (for ORGANIZATION owners only)
    const onboard = document.getElementById('ws-empty-onboarding');
    if (onboard) {
      const dismissKey = `brick-get-started-dismissed-${org.id || 'default'}`;
      const isDismissed = localStorage.getItem(dismissKey) === 'true';
      const isOrgOwner = String(org.accountType || 'ORGANIZATION').toUpperCase() !== 'PERSONAL'
        && (perms.canCreateDepartment || perms.canInviteEmployee);
      const isEmptyOrg = (summary.totalEmployees || 0) <= 1
        && (summary.totalDepartments || 0) === 0
        && (summary.totalTeams || 0) === 0;
      const showOnboarding = !isDismissed && isOrgOwner && isEmptyOrg;
      onboard.classList.toggle('org-hidden', !showOnboarding);

      const dismissBtn = document.getElementById('ws-dismiss-get-started');
      if (dismissBtn && !dismissBtn.dataset.bound) {
        dismissBtn.dataset.bound = 'true';
        dismissBtn.addEventListener('click', () => {
          localStorage.setItem(dismissKey, 'true');
          onboard.classList.add('org-hidden');
        });
      }
    }

    // Recent activity & scope-dependent sections visibility
    const scope = window.WorkspaceScopeFilter ? window.WorkspaceScopeFilter.getScope() : null;
    const scopeData = window.WorkspaceScopeFilter ? window.WorkspaceScopeFilter.getScopeData() : null;
    const scopeType = scope ? scope.scopeType : null;

    const deptSec = document.getElementById('ws-section-departments');
    if (deptSec) {
      const canSeeDept = (!scopeData || scopeData.canViewDepartments)
        && scopeType !== 'TEAM' && scopeType !== 'SELF';
      deptSec.style.display = canSeeDept ? '' : 'none';
    }

    const teamSec = document.getElementById('ws-section-teams');
    if (teamSec) {
      const canSeeTeams = (!scopeData || scopeData.canViewTeams) && scopeType !== 'SELF';
      teamSec.style.display = canSeeTeams ? '' : 'none';
    }

    const distSec = document.getElementById('ws-section-distribution');
    if (distSec) {
      const canSeeDist = scopeType !== 'TEAM' && scopeType !== 'SELF';
      distSec.style.display = canSeeDist ? '' : 'none';
    }

    const actSec = document.getElementById('ws-section-activity');
    if (actSec) {
      actSec.style.display = perms.canViewRecentActivity ? 'flex' : 'none';
    }
  }

  function renderLeadershipCards(overview) {
    const sec = document.getElementById('ws-section-leadership');
    const grid = document.getElementById('ws-leadership-cards');
    if (!sec || !grid) return;
    const leaders = Array.isArray(overview?.leadership) ? overview.leadership : [];
    if (leaders.length === 0) {
      sec.style.display = 'none';
      grid.innerHTML = '';
      return;
    }
    const esc = (s) => (window.OrgUI ? OrgUI.esc(s) : String(s ?? ''));
    sec.style.display = '';
    grid.innerHTML = leaders.map((l, idx) => `
      <div class="ws-leader-card">
        <div class="ws-leader-top">
          <span class="org-dir-table-avatar">${esc(l.initials || 'LD')}</span>
          <div class="ws-leader-info">
            <div class="ws-leader-name">${esc(l.fullName || 'Unassigned')}</div>
            <div class="ws-leader-meta">${esc(l.roleLabel || 'Lead')} · ${esc(l.unitName || '')}</div>
          </div>
          <span class="org-meta-badge">${esc(l.unitType === 'DEPARTMENT' ? 'Dept Head' : 'Team Lead')}</span>
        </div>
        ${l.email ? `<div class="ws-leader-email">${esc(l.email)}</div>` : ''}
        <div class="ws-leader-actions">
          <button type="button" class="org-btn-secondary org-btn-sm" data-ws-leader-contact="${idx}">Contact</button>
          <button type="button" class="org-btn-primary org-btn-sm" data-ws-leader-meet="${idx}">Schedule Meeting</button>
        </div>
      </div>
    `).join('');

    grid.querySelectorAll('[data-ws-leader-contact]').forEach(btn => {
      btn.addEventListener('click', () => {
        const leader = leaders[Number(btn.getAttribute('data-ws-leader-contact'))];
        if (leader && C.QuickModals?.openContactLeaderModal) {
          C.QuickModals.openContactLeaderModal(leader);
        }
      });
    });

    grid.querySelectorAll('[data-ws-leader-meet]').forEach(btn => {
      btn.addEventListener('click', () => {
        const leader = leaders[Number(btn.getAttribute('data-ws-leader-meet'))];
        if (leader && C.QuickModals?.openScheduleMeetingModal) {
          C.QuickModals.openScheduleMeetingModal(leader);
        }
      });
    });
  }

  async function refreshAll() {
    const errBanner = document.getElementById('ws-error-banner');
    if (errBanner) errBanner.classList.add('org-hidden');

    C.SummaryCards.renderSkeletons();

    try {
      const overview = await OrgUI.apiFetch(buildOverviewUrl());
      state.overview = overview;
      if (overview && overview.organization && overview.organization.id) {
        state.organizationId = overview.organization.id;
      }

      applyHeaderAndPermissions(overview);
      C.SummaryCards.render(overview);
      renderLeadershipCards(overview);
      C.DepartmentOverview.render(overview, state.search);
      C.TeamOverview.render(overview, state.search);
      C.EmployeeDistribution.render(overview, state.search, (empId) => {
        C.QuickModals.openAssignDepartmentModal(empId, state.overview);
      });
      C.AttentionItems.render(overview, {
        onAssignDepartment: (empId) => C.QuickModals.openAssignDepartmentModal(empId, state.overview),
        onCreateTeam: () => C.QuickModals.openCreateTeamFlow()
      });

      // Bind secondary card quick buttons (newly rendered)
      document.getElementById('ws-btn-quick-assign-unassigned')?.addEventListener('click', () => {
        C.QuickModals.openAssignDepartmentModal(null, state.overview);
      });
      document.getElementById('ws-btn-sec-invite')?.addEventListener('click', () => {
        C.QuickModals.openInviteModal();
      });

      const hierarchySearch = document.getElementById('ws-hierarchy-search')?.value || state.search;
      await Promise.all([
        C.OrganizationHierarchy.load(state.organizationId, hierarchySearch),
        overview.permissions && overview.permissions.canViewRecentActivity
          ? C.WorkspaceActivity.load(getContextParams())
          : Promise.resolve()
      ]);
    } catch (err) {
      console.error('Failed to load workspace overview:', err);
      const msgEl = document.getElementById('ws-error-msg');
      if (msgEl) msgEl.textContent = err.message || 'Unable to load Workspace Overview.';
      if (errBanner) errBanner.classList.remove('org-hidden');
    }
  }

  function bindEventsOnce() {
    if (state.eventsBound) return;
    state.eventsBound = true;

    const dateSel = document.getElementById('ws-date-range');
    const customBox = document.getElementById('ws-custom-dates');
    if (dateSel) {
      dateSel.value = state.range;
      dateSel.addEventListener('change', () => {
        state.range = dateSel.value;
        localStorage.setItem('brick-overview-range', state.range);
        if (customBox) customBox.classList.toggle('org-hidden', state.range !== 'custom');
        if (state.range !== 'custom') {
          refreshAll();
        }
      });
    }

    document.getElementById('ws-apply-dates')?.addEventListener('click', () => {
      state.fromDate = document.getElementById('ws-from-date')?.value || '';
      state.toDate = document.getElementById('ws-to-date')?.value || '';
      refreshAll();
    });

    document.getElementById('ws-org-select')?.addEventListener('change', (e) => {
      state.organizationId = e.target.value || null;
      if (state.organizationId) localStorage.setItem('brick-overview-org-id', state.organizationId);
      state.search = '';
      const searchEl = document.getElementById('ws-overview-search');
      if (searchEl) searchEl.value = '';
      refreshAll();
    });

    document.getElementById('ws-btn-refresh')?.addEventListener('click', refreshAll);
    document.getElementById('ws-btn-retry')?.addEventListener('click', refreshAll);

    // Search filters departments, teams, unassigned, and hierarchy
    document.getElementById('ws-overview-search')?.addEventListener('input', (e) => {
      state.search = e.target.value;
      clearTimeout(state.debounceTimer);
      state.debounceTimer = setTimeout(() => {
        C.DepartmentOverview.setSearch(state.search);
        C.TeamOverview.setSearch(state.search);
        C.EmployeeDistribution.render(state.overview, state.search, (empId) => {
          C.QuickModals.openAssignDepartmentModal(empId, state.overview);
        });
        C.OrganizationHierarchy.load(state.organizationId, state.search).catch(console.error);
      }, 200);
    });

    // Quick-create menu dropdown
    const qcBtn = document.getElementById('ws-btn-quick-create');
    const qcMenu = document.getElementById('ws-quick-create-menu');
    if (qcBtn && qcMenu) {
      qcBtn.addEventListener('click', (e) => {
        e.stopPropagation();
        qcMenu.classList.toggle('open');
      });
      document.addEventListener('click', () => qcMenu.classList.remove('open'));
    }

    document.getElementById('ws-qc-invite')?.addEventListener('click', () => C.QuickModals.openInviteModal());
    document.getElementById('ws-qc-dept')?.addEventListener('click', () => C.QuickModals.openCreateDepartmentModal(false));
    document.getElementById('ws-qc-team')?.addEventListener('click', () => C.QuickModals.openCreateTeamFlow());
    document.getElementById('ws-qc-assign')?.addEventListener('click', () => C.QuickModals.openAssignDepartmentModal(null, state.overview));

    document.querySelectorAll('.ws-setup-step[data-setup]').forEach(btn => {
      btn.addEventListener('click', () => {
        const s = btn.getAttribute('data-setup');
        if (s === 'invite') C.QuickModals.openInviteModal();
        else if (s === 'dept') C.QuickModals.openCreateDepartmentModal(false);
        else if (s === 'team') C.QuickModals.openCreateTeamFlow();
      });
    });

    // Hierarchy controls
    let treeTimer = null;
    document.getElementById('ws-hierarchy-search')?.addEventListener('input', (e) => {
      clearTimeout(treeTimer);
      treeTimer = setTimeout(() => {
        C.OrganizationHierarchy.load(state.organizationId, e.target.value).catch(console.error);
      }, 200);
    });
    document.getElementById('ws-btn-expand-all')?.addEventListener('click', () => C.OrganizationHierarchy.expandAll());
    document.getElementById('ws-btn-collapse-all')?.addEventListener('click', () => C.OrganizationHierarchy.collapseAll());

    // Delegate component event bindings once
    C.DepartmentOverview.bindEvents({
      onCreateDepartment: () => C.QuickModals.openCreateDepartmentModal(false)
    });
    C.TeamOverview.bindEvents({
      onCreateTeam: () => C.QuickModals.openCreateTeamFlow()
    });
    C.WorkspaceActivity.bindEvents(getContextParams);
    C.QuickModals.bindEvents(refreshAll);
  }

  document.addEventListener('DOMContentLoaded', async () => {
    const user = await OrgUI.initShell();
    if (!user) return;

    const navWorkspace = document.getElementById('nav-workspace');
    if (navWorkspace) {
      document.querySelectorAll('.nav-item.active').forEach(el => el.classList.remove('active'));
      navWorkspace.classList.add('active');
    }

    bindEventsOnce();
    if (window.WorkspaceScopeFilter) {
      await window.WorkspaceScopeFilter.ready();
      window.WorkspaceScopeFilter.onChange(() => refreshAll());
    }
    await refreshAll();
  });
})();
