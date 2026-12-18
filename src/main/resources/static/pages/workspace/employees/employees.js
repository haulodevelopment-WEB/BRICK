/**
 * Brick — Employees / People, Invitations & Roles Logic (employees.js)
 * Path: /pages/workspace/employees/employees.js
 */

(function () {
  'use strict';

  let currentTab = 'PEOPLE';
  let activeEmployeeId = null;
  let directoryData = null;
  let searchDebounceTimer = null;
  let currentUser = null;
  let cachedDepartments = [];
  let cachedTeams = [];
  let selectedDeptFilter = '';
  let selectedLevelFilter = '';
  let selectedTeamFilter = '';
  let selectedPlacementFilter = '';
  let selectedStatusFilter = 'ALL';
  let orgHierarchyData = null;
  let activePlacementDetail = null;
  let directoryViewMode = localStorage.getItem('brick-employees-view') === 'table' ? 'table' : 'cards';
  const EMP_PAGE_SIZE = 10;
  let currentPage = 1;

  document.addEventListener('DOMContentLoaded', async () => {
    await initShellFragments();
    setupEventListeners();
    applyDirectoryViewMode(directoryViewMode);
    await Promise.all([loadDirectory(), loadPlacementOptions()]);
    applyHashRoute();
  });

  function applyHashRoute() {
    const hash = window.location.hash;
    if (hash === '#roles') {
      window.location.href = '/pages/workspace/roles-permissions/roles-permissions.html';
    } else if (hash === '#structure') {
      activateWorkspaceTab('STRUCTURE');
    } else if (hash === '#invite') {
      document.getElementById('btn-open-add-member')?.click();
    } else {
      activateWorkspaceTab('PEOPLE');
    }
  }

  async function initShellFragments() {
    try {
      try {
        if (window.Auth && typeof Auth.requireAuth === 'function') {
          currentUser = await Auth.requireAuth();
        } else if (window.Auth && typeof Auth.checkSession === 'function') {
          currentUser = await Auth.checkSession();
        } else {
          const uRes = await fetch('/api/auth/me', { credentials: 'same-origin' });
          if (uRes.ok) {
            const payload = await uRes.json();
            currentUser = payload && payload.data ? payload.data : payload;
          }
        }
      } catch (_) {}
      if (!currentUser) {
        if (window.Api && typeof window.Api.redirectToLogin === 'function') {
          window.Api.redirectToLogin();
        }
        return;
      }

      const sidebarMount = document.getElementById('sidebar-mount');
      if (sidebarMount) {
        const res = await fetch('/fragments/sidebar/sidebar.html?v=17&t=' + Date.now());
        if (res.ok) {
          sidebarMount.innerHTML = await res.text();
          if (window.Sidebar && typeof window.Sidebar.init === 'function') {
            window.Sidebar.init(currentUser);
          }
          document.querySelectorAll('#app-sidebar .nav-item').forEach(a => a.classList.remove('active'));
          document.getElementById('nav-employees')?.classList.add('active');
        }
      }

      const navbarMount = document.getElementById('navbar-mount');
      if (navbarMount) {
        const res = await fetch('/fragments/navbar/navbar.html?v=15&t=' + Date.now());
        if (res.ok) {
          navbarMount.innerHTML = await res.text();
          if (window.Navbar && typeof window.Navbar.init === 'function') {
            window.Navbar.init(currentUser);
          }
        }
      }
    } catch (err) {
      console.error('Failed to initialize shell fragments:', err);
    }
  }

  async function loadPlacementOptions() {
    try {
      const [deptRes, teamRes] = await Promise.all([
        fetch('/api/departments', { credentials: 'same-origin' }),
        fetch('/api/teams', { credentials: 'same-origin' })
      ]);
      if (deptRes.ok) {
        const dJson = await deptRes.json();
        cachedDepartments = Array.isArray(dJson) ? dJson.filter(d => (d.status || 'ACTIVE').toUpperCase() === 'ACTIVE') : [];
      }
      if (teamRes.ok) {
        const tJson = await teamRes.json();
        cachedTeams = Array.isArray(tJson) ? tJson.filter(t => (t.status || 'ACTIVE').toUpperCase() === 'ACTIVE') : [];
      }
    } catch (err) {
      console.warn('Could not load departments/teams options:', err);
    }

    populateDepartmentFilter();
    populateTeamFilter();
    populateInvitationPlacementDropdowns();
  }

  function populateTeamFilter() {
    const teamFilterEl = document.getElementById('emp-filter-team');
    if (!teamFilterEl) return;
    const prev = teamFilterEl.value;
    const opts = ['<option value="">All Teams</option>'];
    cachedTeams.forEach(t => {
      opts.push(`<option value="${escapeHtml(t.name)}">${escapeHtml(t.name)}</option>`);
    });
    teamFilterEl.innerHTML = opts.join('');
    if (prev) teamFilterEl.value = prev;
  }

  function populateDepartmentFilter() {
    const filterEl = document.getElementById('emp-filter-dept');
    if (!filterEl) return;
    const prev = filterEl.value;
    const opts = [
      '<option value="">All Departments</option>',
      '<option value="Unassigned">Unassigned</option>'
    ];
    cachedDepartments.forEach(d => {
      opts.push(`<option value="${escapeHtml(d.name)}">${escapeHtml(d.name)}</option>`);
    });
    filterEl.innerHTML = opts.join('');
    if (prev) filterEl.value = prev;
  }

  function populateInvitationPlacementDropdowns() {
    const deptSelect = document.getElementById('emp-select-dept');
    const deptHint = document.getElementById('emp-dept-hint');
    if (deptSelect) {
      if (cachedDepartments.length === 0) {
        deptSelect.innerHTML = '<option value="">No departments created yet — assign later</option>';
        deptSelect.disabled = true;
        if (deptHint) deptHint.textContent = 'Create a department first or leave unassigned and assign later.';
      } else {
        deptSelect.disabled = false;
        const prev = deptSelect.value;
        deptSelect.innerHTML = '<option value="">Unassigned — assign later</option>'
          + cachedDepartments.map(d => `<option value="${escapeHtml(d.id)}">${escapeHtml(d.name)}</option>`).join('');
        if (prev) deptSelect.value = prev;
        if (deptHint) deptHint.textContent = 'Employee belongs to one primary department.';
      }
    }

    const ownerOpt = document.getElementById('opt-org-role-owner');
    const roleVal = String(currentUser?.role || currentUser?.organizationRole || '').toUpperCase();
    if (ownerOpt) {
      ownerOpt.style.display = roleVal === 'OWNER' ? '' : 'none';
    }

    syncTeamDropdownForDepartment();
    populateReportingManagerDropdown();
  }

  function populateReportingManagerDropdown() {
    const rmSelect = document.getElementById('emp-select-reporting-manager');
    if (!rmSelect) return;
    const prev = rmSelect.value;
    const list = (directoryData && Array.isArray(directoryData.employees))
      ? directoryData.employees.filter(e => String(e.status || 'ACTIVE').toUpperCase() === 'ACTIVE')
      : [];
    if (list.length === 0) {
      rmSelect.innerHTML = '<option value="">No active managers available yet</option>';
      return;
    }
    rmSelect.innerHTML = '<option value="">No reporting manager selected</option>'
      + list.map(e => `<option value="${escapeHtml(e.id)}">${escapeHtml(e.fullName)}${e.jobTitle ? ' — ' + escapeHtml(e.jobTitle) : ''}</option>`).join('');
    if (prev) rmSelect.value = prev;
  }

  function syncTeamDropdownForDepartment() {
    const deptSelect = document.getElementById('emp-select-dept');
    const teamSelect = document.getElementById('emp-select-team');
    const teamHint = document.getElementById('emp-team-hint');
    if (!teamSelect) return;

    const selectedDeptId = deptSelect ? deptSelect.value : '';
    const eligibleTeams = selectedDeptId
      ? cachedTeams.filter(t => String(t.departmentId || '') === String(selectedDeptId))
      : cachedTeams;

    if (cachedTeams.length === 0) {
      teamSelect.innerHTML = '<option value="">No teams created yet — assign later</option>';
      teamSelect.disabled = true;
      if (teamHint) teamHint.textContent = 'No teams exist yet. You can add them to teams later.';
      return;
    }

    if (eligibleTeams.length === 0) {
      teamSelect.innerHTML = '<option value="">No active teams in selected department</option>';
      teamSelect.disabled = true;
      if (teamHint) teamHint.textContent = 'Selected department currently has no teams.';
      return;
    }

    teamSelect.disabled = false;
    teamSelect.innerHTML = '<option value="">No initial team</option>'
      + eligibleTeams.map(t => `<option value="${escapeHtml(t.id)}">${escapeHtml(t.name)}${t.departmentName ? ' (' + escapeHtml(t.departmentName) + ')' : ''}</option>`).join('');
    if (teamHint) teamHint.textContent = 'Optional: employee will be added as an active member upon accepting.';
  }

  function setupEventListeners() {
    const tabs = document.querySelectorAll('.emp-tab');
    tabs.forEach(tab => {
      tab.addEventListener('click', () => {
        tabs.forEach(t => {
          t.classList.remove('active');
          t.setAttribute('aria-selected', 'false');
        });
        tab.classList.add('active');
        tab.setAttribute('aria-selected', 'true');
        currentTab = tab.dataset.tab;
        switchView(currentTab);
      });
    });

    const searchInput = document.getElementById('emp-search-input');
    if (searchInput) {
      searchInput.addEventListener('input', (e) => {
        clearTimeout(searchDebounceTimer);
        searchDebounceTimer = setTimeout(() => {
          currentPage = 1;
          loadDirectory(e.target.value.trim(), activeEmployeeId);
        }, 220);
      });
    }

    document.getElementById('emp-filter-level')?.addEventListener('change', (e) => {
      selectedLevelFilter = e.target.value || '';
      currentPage = 1;
      if (directoryData) renderEmployeeCards(directoryData.employees);
    });
    document.getElementById('emp-filter-dept')?.addEventListener('change', (e) => {
      selectedDeptFilter = e.target.value || '';
      currentPage = 1;
      if (directoryData) renderEmployeeCards(directoryData.employees);
    });
    document.getElementById('emp-filter-team')?.addEventListener('change', (e) => {
      selectedTeamFilter = e.target.value || '';
      currentPage = 1;
      if (directoryData) renderEmployeeCards(directoryData.employees);
    });
    document.getElementById('emp-filter-placement')?.addEventListener('change', (e) => {
      selectedPlacementFilter = e.target.value || '';
      currentPage = 1;
      if (directoryData) renderEmployeeCards(directoryData.employees);
    });
    document.getElementById('emp-filter-status')?.addEventListener('change', (e) => {
      selectedStatusFilter = e.target.value || 'ALL';
      currentPage = 1;
      if (directoryData) renderEmployeeCards(directoryData.employees);
    });

    document.getElementById('emp-select-dept')?.addEventListener('change', syncTeamDropdownForDepartment);
    document.getElementById('emp-select-org-role')?.addEventListener('change', (e) => {
      const badge = document.getElementById('invite-org-role-level-badge');
      if (!badge) return;
      const v = String(e.target.value || 'MEMBER').toUpperCase();
      const map = {
        OWNER: ['LEVEL 05 · Organization Owner', 'level-badge--l5'],
        ADMIN: ['LEVEL 04 · Organization Admin', 'level-badge--l4'],
        MANAGER: ['LEVEL 02 · Team Lead / Manager', 'level-badge--l2'],
        MEMBER: ['LEVEL 01 · Employee', 'level-badge--l1']
      };
      const [label, cls] = map[v] || map.MEMBER;
      badge.textContent = label;
      badge.className = `level-badge ${cls}`;
    });

    const openAddBtn = document.getElementById('btn-open-add-member');
    const inviteSubnav = document.getElementById('ws-tab-invitations');
    const modal = document.getElementById('add-employee-modal');
    const closeAddBtn = document.getElementById('btn-close-add-modal');
    const cancelAddBtn = document.getElementById('btn-cancel-add-modal');
    const addForm = document.getElementById('add-employee-form');
    const successPanel = document.getElementById('invite-success-panel');

    function resetInviteModalView() {
      if (addForm) {
        addForm.style.display = 'flex';
        addForm.reset();
      }
      if (successPanel) successPanel.style.display = 'none';
      syncTeamDropdownForDepartment();
    }

    async function openModal() {
      await loadPlacementOptions();
      resetInviteModalView();
      if (modal) {
        modal.style.display = 'flex';
        document.getElementById('emp-input-email')?.focus();
      }
    }

    function closeModal() {
      if (modal) {
        modal.style.display = 'none';
        resetInviteModalView();
      }
    }

    openAddBtn?.addEventListener('click', openModal);
    inviteSubnav?.addEventListener('click', (e) => { e.preventDefault(); openModal(); });
    closeAddBtn?.addEventListener('click', closeModal);
    cancelAddBtn?.addEventListener('click', closeModal);
    document.getElementById('btn-done-invite-modal')?.addEventListener('click', closeModal);
    document.getElementById('btn-invite-another')?.addEventListener('click', resetInviteModalView);
    document.getElementById('btn-copy-invite-url')?.addEventListener('click', async () => {
      const urlVal = document.getElementById('invite-result-url')?.value || '';
      await copyText(urlVal, 'Login credentials copied to clipboard');
    });

    modal?.addEventListener('click', (e) => {
      if (e.target === modal) closeModal();
    });

    document.addEventListener('keydown', (e) => {
      if (e.key === 'Escape') closeModal();
    });

    addForm?.addEventListener('submit', async (e) => {
      e.preventDefault();
      const fullName = document.getElementById('emp-input-fullname')?.value.trim() || '';
      const email = document.getElementById('emp-input-email')?.value.trim() || '';
      const password = document.getElementById('emp-input-password')?.value || '';
      const jobTitle = document.getElementById('emp-input-jobtitle')?.value.trim() || '';
      const employmentType = document.getElementById('emp-select-type')?.value || 'Full-time';
      const orgRole = document.getElementById('emp-select-org-role')?.value || 'MEMBER';
      const departmentId = document.getElementById('emp-select-dept')?.value || null;
      const teamId = document.getElementById('emp-select-team')?.value || null;
      const rmSelect = document.getElementById('emp-select-reporting-manager');
      const reportingManagerName = rmSelect && rmSelect.value
        ? rmSelect.options[rmSelect.selectedIndex]?.textContent?.trim() || null
        : null;

      if (!fullName) {
        showToast('Please enter the employee full name');
        return;
      }
      if (!email || !email.includes('@')) {
        showToast('Please enter a valid work email');
        return;
      }
      if (!password) {
        showToast('Please enter a temporary password');
        return;
      }
      if (!jobTitle) {
        showToast('Please enter a job title');
        return;
      }

      const submitBtn = document.getElementById('btn-submit-add-modal');
      if (submitBtn) submitBtn.disabled = true;

      try {
        const empCsrfHeaders = (extra = {}) => {
          return window.Api ? window.Api.csrfHeaders(extra) : { ...extra };
        };
        const res = await fetch('/api/employees', {
          method: 'POST',
          headers: empCsrfHeaders({ 'Content-Type': 'application/json' }),
          credentials: 'same-origin',
          body: JSON.stringify({
            fullName,
            email,
            password,
            jobTitle,
            employmentType,
            departmentId,
            teamId,
            reportingManagerName,
            orgRole
          })
        });
        const data = await res.json().catch(() => ({}));
        if (!res.ok) {
          showToast(data.message || 'Failed to create employee');
          return;
        }

        document.getElementById('invite-result-url').value = `Email: ${email} | Temporary Password: ${password}`;
        const metaEl = document.getElementById('invite-success-meta');
        if (metaEl) {
          metaEl.textContent = `${data.fullName || fullName} (${data.email || email}) has been created. On first login they must update their password and complete their profile.`;
        }
        addForm.style.display = 'none';
        if (successPanel) successPanel.style.display = 'block';
        showToast(`Employee created: ${data.email || email}`);
        await loadDirectory('', data.id || activeEmployeeId);
      } catch (err) {
        console.error(err);
        showToast('Network error creating employee');
      } finally {
        if (submitBtn) submitBtn.disabled = false;
      }
    });

    const optBtn = document.getElementById('btn-drawer-options');
    const menuDropdown = document.getElementById('drawer-menu-dropdown');
    if (optBtn && menuDropdown) {
      optBtn.addEventListener('click', (e) => {
        e.stopPropagation();
        menuDropdown.classList.toggle('show');
      });
      document.addEventListener('click', () => menuDropdown.classList.remove('show'));
    }

    document.getElementById('menu-opt-edit')?.addEventListener('click', () => {
      if (activeEmployeeId) window.location.href = `/workspace/employees/${activeEmployeeId}`;
    });
    document.getElementById('menu-opt-role')?.addEventListener('click', () => {
      if (window.BrickRolesManager && directoryData && Array.isArray(directoryData.employees)) {
        const emp = directoryData.employees.find(e => String(e.id) === String(activeEmployeeId));
        if (emp) {
          window.BrickRolesManager.openAssignRoleForUser(emp);
          return;
        }
      }
      activateWorkspaceTab('ROLES');
    });
    document.getElementById('menu-opt-dept')?.addEventListener('click', () => {
      if (activeEmployeeId) window.location.href = `/workspace/employees/${activeEmployeeId}?tab=organization&action=transfer`;
    });
    document.getElementById('menu-opt-deactivate')?.addEventListener('click', async () => {
      if (activeEmployeeId && confirm('Are you sure you want to deactivate this employee?')) {
        try {
          const headers = window.Api ? window.Api.csrfHeaders({ 'Content-Type': 'application/json' }) : { 'Content-Type': 'application/json' };
          const res = await fetch(`/api/employees/${activeEmployeeId}/status`, {
            method: 'PATCH',
            headers,
            credentials: 'same-origin',
            body: JSON.stringify({ status: 'DEACTIVATED' })
          });
          if (!res.ok) {
            const err = await res.json().catch(() => ({}));
            throw new Error(err.message || `Failed to deactivate (${res.status})`);
          }
          showToast('Employee deactivated');
          await loadDirectory('', activeEmployeeId);
        } catch (err) {
          showToast(err.message || 'Could not deactivate employee');
        }
      }
    });

    function closeProfileDrawer() {
      document.getElementById('employees-layout-container')?.classList.add('drawer-closed');
      document.getElementById('employee-profile-drawer')?.classList.remove('mobile-open');
    }

    function openProfileDrawer() {
      document.getElementById('employees-layout-container')?.classList.remove('drawer-closed');
      if (window.innerWidth <= 860) {
        document.getElementById('employee-profile-drawer')?.classList.add('mobile-open');
      }
    }

    document.getElementById('btn-close-profile-drawer')?.addEventListener('click', closeProfileDrawer);

    document.getElementById('btn-add-responsibility-inline')?.addEventListener('click', async () => {
      if (!activeEmployeeId) return;
      const title = prompt('Enter new area of responsibility:');
      if (!title || !title.trim()) return;
      try {
        const headers = window.Api ? window.Api.csrfHeaders({ 'Content-Type': 'application/json' }) : { 'Content-Type': 'application/json' };
        const res = await fetch(`/api/employees/${activeEmployeeId}/responsibilities`, {
          method: 'POST',
          headers,
          credentials: 'same-origin',
          body: JSON.stringify({ title: title.trim() })
        });
        if (!res.ok) {
          const err = await res.json().catch(() => ({}));
          throw new Error(err.message || 'Could not add responsibility');
        }
        showToast('Responsibility added');
        await refreshActiveEmployee();
        await loadDirectory('', activeEmployeeId);
      } catch (e) {
        console.error(e);
        showToast(e.message || 'Could not add responsibility');
      }
    });

    document.getElementById('ws-tab-employees')?.addEventListener('click', (e) => {
      e.preventDefault();
      activateWorkspaceTab('PEOPLE');
    });
    document.getElementById('ws-tab-structure-nav')?.addEventListener('click', (e) => {
      e.preventDefault();
      activateWorkspaceTab('STRUCTURE');
    });
    document.getElementById('btn-toggle-all-structure')?.addEventListener('click', (e) => {
      const btn = e.currentTarget;
      const details = Array.from(document.querySelectorAll('#structure-tree-container details.hierarchy-collapsible'));
      const anyOpen = details.some(d => d.open);
      const nextOpen = !anyOpen;
      details.forEach(d => { d.open = nextOpen; });
      btn.dataset.expanded = nextOpen ? 'true' : 'false';
      btn.textContent = nextOpen ? 'Collapse All' : 'Expand All';
    });

    document.getElementById('btn-edit-reporting-manager')?.addEventListener('click', openReportingManagerModal);
    document.getElementById('btn-close-rm-modal')?.addEventListener('click', closeReportingManagerModal);
    document.getElementById('btn-cancel-rm-modal')?.addEventListener('click', closeReportingManagerModal);
    document.getElementById('btn-save-rm-modal')?.addEventListener('click', saveReportingManagerChange);

    document.getElementById('btn-view-cards')?.addEventListener('click', () => applyDirectoryViewMode('cards'));
    document.getElementById('btn-view-table')?.addEventListener('click', () => applyDirectoryViewMode('table'));
  }

  function applyDirectoryViewMode(mode) {
    directoryViewMode = mode === 'table' ? 'table' : 'cards';
    localStorage.setItem('brick-employees-view', directoryViewMode);

    document.getElementById('btn-view-cards')?.classList.toggle('active', directoryViewMode === 'cards');
    document.getElementById('btn-view-table')?.classList.toggle('active', directoryViewMode === 'table');

    const cardsEl = document.getElementById('employee-cards-container');
    const tableEl = document.getElementById('employee-table-container');
    if (cardsEl) cardsEl.style.display = directoryViewMode === 'cards' ? 'grid' : 'none';
    if (tableEl) tableEl.style.display = directoryViewMode === 'table' ? 'block' : 'none';
  }

  function activateWorkspaceTab(tabKey) {
    if (tabKey === 'ROLES') {
      window.location.href = '/pages/workspace/roles-permissions/roles-permissions.html';
      return;
    }
    currentTab = tabKey || 'PEOPLE';
    const map = {
      PEOPLE: 'ws-tab-employees',
      STRUCTURE: 'ws-tab-structure-nav'
    };
    ['ws-tab-employees', 'ws-tab-structure-nav'].forEach(id => {
      document.getElementById(id)?.classList.remove('ws-subnav-tab--active');
    });
    const activeId = map[currentTab];
    if (activeId) {
      const activeTabEl = document.getElementById(activeId);
      if (activeTabEl) {
        activeTabEl.classList.add('ws-subnav-tab--active');
        const nav = activeTabEl.closest('.ws-workspace-subnav');
        if (nav) {
          requestAnimationFrame(() => {
            if (typeof activeTabEl.scrollIntoView === 'function') {
              activeTabEl.scrollIntoView({ behavior: 'auto', block: 'nearest', inline: 'center' });
            } else {
              nav.scrollLeft = Math.max(0, activeTabEl.offsetLeft - (nav.clientWidth / 2) + (activeTabEl.offsetWidth / 2));
            }
          });
        }
      }
    }
    switchView(currentTab);
    if (currentTab === 'STRUCTURE') {
      loadOrganizationHierarchyTree();
    }
  }

  function switchView(tabKey) {
    const viewPeople = document.getElementById('view-people');
    const viewRoles = document.getElementById('view-roles');
    const viewStructure = document.getElementById('view-structure');
    const searchWrap = document.getElementById('emp-search-filter-wrap');

    if (viewPeople) viewPeople.style.display = tabKey === 'PEOPLE' ? 'block' : 'none';
    if (viewRoles) viewRoles.style.display = tabKey === 'ROLES' ? 'block' : 'none';
    if (viewStructure) viewStructure.style.display = tabKey === 'STRUCTURE' ? 'block' : 'none';
    if (searchWrap) searchWrap.style.display = tabKey === 'PEOPLE' ? 'flex' : 'none';
  }

  async function loadDirectory(searchQuery, preferredActiveId) {
    try {
      if (window.WorkspaceScopeFilter) {
        await window.WorkspaceScopeFilter.ready();
        if (!loadDirectory._scopeBound) {
          loadDirectory._scopeBound = true;
          window.WorkspaceScopeFilter.onChange(() => loadDirectory('', null));
        }
      }
      const url = new URL('/api/employees', window.location.origin);
      if (searchQuery) url.searchParams.set('search', searchQuery);
      if (preferredActiveId || activeEmployeeId) {
        url.searchParams.set('activeId', preferredActiveId || activeEmployeeId);
      }
      if (window.WorkspaceScopeFilter) {
        window.WorkspaceScopeFilter.appendParams(url.searchParams);
      }

      const res = await fetch(url.toString(), { credentials: 'same-origin' });
      if (!res.ok) return;

      directoryData = await res.json();
      if (directoryData.activeEmployee && directoryData.activeEmployee.profile) {
        activeEmployeeId = directoryData.activeEmployee.profile.id;
      } else if (Array.isArray(directoryData.employees) && directoryData.employees.length > 0) {
        activeEmployeeId = directoryData.employees[0].id;
      }

      renderCounts(directoryData);
      renderEmployeeCards(directoryData.employees);
      renderInvitations(directoryData.invitations || []);
      loadOrganizationHierarchyTree();

      if (window.BrickRolesManager && !loadDirectory._rolesInit) {
        loadDirectory._rolesInit = true;
        window.BrickRolesManager.init({
          getEmployeesDirectory: () => directoryData?.employees || [],
          onAssigned: () => loadDirectory('', activeEmployeeId),
          toastFn: showToast
        });
      }

      if (directoryData.activeEmployee) {
        renderActiveEmployeeDetail(directoryData.activeEmployee);
      } else if (activeEmployeeId) {
        await refreshActiveEmployee();
      }
      populateReportingManagerDropdown();
      syncEmployeeCapabilitiesUI();
    } catch (err) {
      console.error('Failed to load employee directory:', err);
    }
  }

  async function syncEmployeeCapabilitiesUI() {
    try {
      const res = await fetch('/api/workspace/permissions', { credentials: 'same-origin' });
      if (!res.ok) return;
      const perms = await res.json();
      const canInvite = !!perms.canInviteEmployee;
      const canManageOrg = !!perms.canManageOrganization;
      const inviteBtn = document.getElementById('btn-open-add-member');
      const inviteSubnav = document.getElementById('ws-tab-invitations');
      const createRoleBtn = document.getElementById('btn-create-role');
      if (inviteBtn) inviteBtn.style.display = canInvite ? '' : 'none';
      if (inviteSubnav) inviteSubnav.style.display = canInvite ? '' : 'none';
      if (createRoleBtn) createRoleBtn.style.display = canManageOrg ? '' : 'none';
    } catch (_) {}
  }

  async function refreshActiveEmployee() {
    if (!activeEmployeeId) return;
    try {
      const res = await fetch(`/api/employees/${activeEmployeeId}`, { credentials: 'same-origin' });
      if (res.ok) {
        const detail = await res.json();
        renderActiveEmployeeDetail(detail);
      }
    } catch (e) {
      console.error(e);
    }
  }

  function renderCounts(data) {
    const pCountEl = document.getElementById('people-tab-count');
    const deptMemberCount = document.getElementById('dept-member-count');

    if (pCountEl) pCountEl.textContent = data.peopleCount ?? (data.employees ? data.employees.length : 0);
    if (deptMemberCount) deptMemberCount.textContent = data.employees ? data.employees.length : 0;
  }

  function statusBadgeClass(status) {
    const s = String(status || 'ACTIVE').toUpperCase();
    if (s === 'ACTIVE') return 'emp-meta-badge--active';
    if (s === 'INVITED' || s === 'PENDING_VERIFICATION') return 'emp-meta-badge--warn';
    if (s === 'SUSPENDED' || s === 'DEACTIVATED') return 'emp-meta-badge--danger';
    return '';
  }

  function renderEmployeeCards(employees) {
    const container = document.getElementById('employee-cards-container');
    if (!container) return;

    const filtered = (employees || []).filter(emp => {
      const deptVal = emp.departmentName || 'Unassigned';
      if (selectedDeptFilter && deptVal.toLowerCase() !== selectedDeptFilter.toLowerCase()) {
        return false;
      }
      if (selectedLevelFilter && String(emp.accessLevel || '') !== String(selectedLevelFilter)) {
        return false;
      }
      if (selectedTeamFilter) {
        const tNames = Array.isArray(emp.teamNames) ? emp.teamNames : [];
        if (!tNames.some(t => String(t).toLowerCase() === selectedTeamFilter.toLowerCase())) {
          return false;
        }
      }
      if (selectedPlacementFilter === 'UNASSIGNED' && !emp.unassigned) {
        return false;
      }
      if (selectedPlacementFilter === 'TEAM_LEAD') {
        const leadsAnyTeam = Array.isArray(emp.teams) && emp.teams.some(t => t.teamLead);
        if (!leadsAnyTeam && String(emp.accessRoleCode || '').toUpperCase() !== 'TEAM_LEAD') {
          return false;
        }
      }
      if (selectedPlacementFilter === 'DEPT_HEAD' && String(emp.accessRoleCode || '').toUpperCase() !== 'DEPARTMENT_HEAD' && String(emp.operationalRole || '').toUpperCase() !== 'DEPARTMENT_HEAD') {
        return false;
      }
      if (selectedStatusFilter && selectedStatusFilter !== 'ALL'
          && String(emp.status || '').toUpperCase() !== selectedStatusFilter.toUpperCase()) {
        return false;
      }
      return true;
    });

    const deptCountEl = document.getElementById('dept-member-count');
    if (deptCountEl) deptCountEl.textContent = filtered.length;

    const total = filtered.length;
    const totalPages = Math.max(1, Math.ceil(total / EMP_PAGE_SIZE));
    currentPage = Math.min(Math.max(1, currentPage), totalPages);
    const startIdx = (currentPage - 1) * EMP_PAGE_SIZE;
    const paged = filtered.slice(startIdx, startIdx + EMP_PAGE_SIZE);

    renderPagination(total, totalPages, startIdx, paged.length);

    if (total === 0) {
      container.innerHTML = `
        <div style="grid-column: 1 / -1; padding: 3rem; text-align: center; color: var(--emp-text-muted);">
          <p style="font-size: 1.05rem; font-weight: 700; color: var(--emp-text-primary);">No matching employees</p>
          <p style="font-size: 0.85rem;">Invite an employee or clear your department/status filters.</p>
        </div>
      `;
      renderEmployeeTable([]);
      return;
    }

    container.innerHTML = paged.map(emp => {
      const themeClass = `employee-card--${emp.cardTheme || 'lavender'}`;
      const isSelected = activeEmployeeId === emp.id ? 'is-active' : '';
      const deptLabel = emp.departmentName || 'Unassigned';
      const statusLabel = emp.status || 'ACTIVE';
      const levelNum = emp.accessLevel || 1;
      const levelBadge = `L0${levelNum}`;
      const roleLabel = emp.accessRoleName || emp.operationalRoleLabel || emp.roleTitle || 'Employee';
      const teamsText = Array.isArray(emp.teamNames) && emp.teamNames.length > 0
        ? emp.teamNames.join(', ')
        : 'Unassigned';
      const mgrText = emp.reportingManagerName ? `Reports to ${emp.reportingManagerName}` : (levelNum === 5 ? 'Organization Owner' : 'No manager');

      return `
        <div class="employee-card ${themeClass} ${isSelected}" data-emp-id="${emp.id}">
          <div class="employee-card-top">
            <div class="card-avatar">${escapeHtml(emp.initials)}</div>
            <div class="card-header-info">
              <div class="card-title-line">
                <h3 class="card-full-name">${escapeHtml(emp.fullName)}</h3>
                <span class="level-badge level-badge--l${levelNum}">${escapeHtml(levelBadge)} · ${escapeHtml(roleLabel)}</span>
              </div>
              <p class="card-job-title">${escapeHtml(emp.jobTitle || 'Workspace Member')}</p>
            </div>
          </div>
          <p class="card-description">${escapeHtml(emp.email || emp.shortBio || '')}</p>
          <div class="emp-card-meta-badges">
            <span class="emp-meta-badge ${statusBadgeClass(statusLabel)}">${escapeHtml(statusLabel)}</span>
            <span class="emp-meta-badge">${escapeHtml(deptLabel)}</span>
            <span class="emp-meta-badge">${escapeHtml(teamsText)}</span>
            <span class="emp-meta-badge">${escapeHtml(mgrText)}</span>
          </div>
          <div class="card-bottom-row">
            <div class="card-responsibilities-count">
              <span>${escapeHtml(emp.employeeIdNumber || '')}</span>
            </div>
            <a href="/workspace/employees/${emp.id}" class="card-arrow" title="Open employee profile" onclick="event.stopPropagation();">&rarr;</a>
          </div>
        </div>
      `;
    }).join('');

    container.querySelectorAll('.employee-card').forEach(card => {
      card.addEventListener('click', async () => {
        container.querySelectorAll('.employee-card').forEach(c => c.classList.remove('is-active'));
        card.classList.add('is-active');
        activeEmployeeId = card.dataset.empId;
        document.getElementById('employees-layout-container')?.classList.remove('drawer-closed');
        await refreshActiveEmployee();
        if (window.innerWidth <= 860) {
          document.getElementById('employee-profile-drawer')?.classList.add('mobile-open');
        }
      });
    });

    renderEmployeeTable(paged);
  }

  function renderPagination(total, totalPages, startIdx, sliceLen) {
    const bar = document.getElementById('emp-pagination-bar');
    const info = document.getElementById('emp-pagination-info');
    const controls = document.getElementById('emp-pagination-controls');
    if (!bar || !info || !controls) return;

    if (total === 0) {
      bar.style.display = 'none';
      return;
    }

    bar.style.display = 'flex';
    const from = startIdx + 1;
    const to = startIdx + sliceLen;
    info.textContent = `Showing ${from}–${to} of ${total} (${EMP_PAGE_SIZE} per page)`;

    const pageBtns = [];
    pageBtns.push(`<button type="button" class="emp-page-btn" data-page="${currentPage - 1}" ${currentPage <= 1 ? 'disabled' : ''}>Prev</button>`);
    for (let p = 1; p <= totalPages; p++) {
      pageBtns.push(`<button type="button" class="emp-page-btn ${p === currentPage ? 'active' : ''}" data-page="${p}">${p}</button>`);
    }
    pageBtns.push(`<button type="button" class="emp-page-btn" data-page="${currentPage + 1}" ${currentPage >= totalPages ? 'disabled' : ''}>Next</button>`);

    controls.innerHTML = pageBtns.join('');
    controls.querySelectorAll('.emp-page-btn').forEach(btn => {
      btn.addEventListener('click', () => {
        const next = parseInt(btn.dataset.page, 10);
        if (!Number.isNaN(next) && next >= 1 && next <= totalPages && next !== currentPage) {
          currentPage = next;
          if (directoryData) renderEmployeeCards(directoryData.employees);
          document.getElementById('view-people')?.scrollIntoView({ behavior: 'smooth', block: 'start' });
        }
      });
    });
  }

  function renderEmployeeTable(filtered) {
    const tbody = document.getElementById('employee-table-tbody');
    if (!tbody) return;

    if (!filtered || filtered.length === 0) {
      tbody.innerHTML = `
        <tr>
          <td colspan="8" style="text-align:center; padding:2.5rem; color:var(--emp-text-muted);">
            <strong>No matching employees</strong> — Invite an employee or clear your filters.
          </td>
        </tr>
      `;
      return;
    }

    tbody.innerHTML = filtered.map(emp => {
      const isSelected = activeEmployeeId === emp.id ? 'is-active' : '';
      const deptLabel = emp.departmentName && emp.departmentName !== 'Unassigned' ? emp.departmentName : '—';
      const statusLabel = emp.status || 'ACTIVE';
      const levelNum = emp.accessLevel || 1;
      const roleLabel = emp.accessRoleName || emp.operationalRoleLabel || 'Employee';
      const teamsText = Array.isArray(emp.teamNames) && emp.teamNames.length > 0
        ? emp.teamNames.join(', ')
        : '—';
      const mgrText = emp.reportingManagerName || '—';

      return `
        <tr class="emp-table-row ${isSelected}" data-emp-id="${emp.id}">
          <td>
            <div class="emp-table-person">
              <span class="emp-table-avatar">${escapeHtml(emp.initials || 'BR')}</span>
              <div>
                <div class="emp-table-name">${escapeHtml(emp.fullName)}</div>
                <div class="emp-table-email">${escapeHtml(emp.email || '')}</div>
              </div>
            </div>
          </td>
          <td><span class="level-badge level-badge--l${levelNum}">L0${levelNum} ${escapeHtml(roleLabel)}</span></td>
          <td>${escapeHtml(emp.jobTitle || 'Workspace Member')}</td>
          <td>${escapeHtml(deptLabel)}</td>
          <td>${escapeHtml(teamsText)}</td>
          <td>${escapeHtml(mgrText)}</td>
          <td><span class="emp-meta-badge ${statusBadgeClass(statusLabel)}">${escapeHtml(statusLabel)}</span></td>
          <td><a href="/workspace/employees/${emp.id}" class="emp-table-profile-link" onclick="event.stopPropagation();">Profile &rarr;</a></td>
        </tr>
      `;
    }).join('');

    tbody.querySelectorAll('.emp-table-row').forEach(row => {
      row.addEventListener('click', async () => {
        tbody.querySelectorAll('.emp-table-row').forEach(r => r.classList.remove('is-active'));
        row.classList.add('is-active');
        document.querySelectorAll('.employee-card').forEach(c => {
          c.classList.toggle('is-active', c.dataset.empId === row.dataset.empId);
        });
        activeEmployeeId = row.dataset.empId;
        document.getElementById('employees-layout-container')?.classList.remove('drawer-closed');
        await refreshActiveEmployee();
        if (window.innerWidth <= 860) {
          document.getElementById('employee-profile-drawer')?.classList.add('mobile-open');
        }
      });
    });
  }

  function renderInvitations(invitations) {
    const panel = document.getElementById('emp-invitations-panel');
    const listEl = document.getElementById('emp-invitations-list');
    const countEl = document.getElementById('invitations-count');
    if (!panel || !listEl) return;

    const visible = (invitations || []).filter(i => String(i.status || '').toUpperCase() !== 'CANCELLED');
    if (visible.length === 0) {
      panel.style.display = 'none';
      return;
    }

    panel.style.display = 'block';
    if (countEl) countEl.textContent = visible.length;

    listEl.innerHTML = visible.map(inv => {
      const st = String(inv.status || 'INVITED').toUpperCase();
      const canAct = st === 'INVITED' || st === 'PENDING_VERIFICATION' || st === 'EXPIRED';
      const inviteUrl = inv.inviteUrl
        ? (window.location.origin + inv.inviteUrl)
        : (inv.token ? (window.location.origin + `/accept-invitation?token=${inv.token}`) : '');
      const deptPart = inv.departmentName ? inv.departmentName : 'Unassigned';
      const teamPart = inv.teamName ? ` · ${inv.teamName}` : '';
      const managerPart = inv.reportingManagerName ? ` · Reports to: ${inv.reportingManagerName}` : '';
      return `
        <div class="emp-invitation-row" data-invite-id="${inv.id}">
          <div class="emp-invitation-info">
            <div class="emp-invitation-email">
              ${escapeHtml(inv.email)}
              <span class="emp-meta-badge ${statusBadgeClass(st)}" style="margin-left:0.4rem;">${escapeHtml(st)}</span>
            </div>
            <div class="emp-invitation-meta">
              Role: ${escapeHtml(inv.orgRole || 'MEMBER')} · Dept: ${escapeHtml(deptPart)}${escapeHtml(teamPart)}${escapeHtml(managerPart)}${inv.jobTitle ? ' · ' + escapeHtml(inv.jobTitle) : ''}
            </div>
          </div>
          <div class="emp-invitation-actions">
            ${canAct && inviteUrl ? `<button type="button" class="emp-mini-btn btn-inv-copy" data-url="${escapeHtml(inviteUrl)}">Copy Link</button>` : ''}
            ${canAct ? `<button type="button" class="emp-mini-btn btn-inv-resend" data-id="${inv.id}">Resend</button>` : ''}
            ${canAct ? `<button type="button" class="emp-mini-btn emp-mini-btn--danger btn-inv-cancel" data-id="${inv.id}">Cancel</button>` : ''}
          </div>
        </div>
      `;
    }).join('');

    listEl.querySelectorAll('.btn-inv-copy').forEach(btn => {
      btn.addEventListener('click', () => copyText(btn.dataset.url || '', 'Registration link copied'));
    });

    listEl.querySelectorAll('.btn-inv-resend').forEach(btn => {
      btn.addEventListener('click', async () => {
        const headers = window.Api ? window.Api.csrfHeaders({}) : {};
        const res = await fetch(`/api/employees/invitations/${btn.dataset.id}/resend`, {
          method: 'POST',
          headers,
          credentials: 'same-origin'
        });
        if (res.ok) {
          const resent = await res.json().catch(() => null);
          if (resent && resent.inviteUrl) {
            copyText(window.location.origin + resent.inviteUrl, 'Invitation resent and new link copied');
          } else {
            showToast('Invitation resent and expiration extended');
          }
          await loadDirectory('', activeEmployeeId);
        } else {
          const err = await res.json().catch(() => ({}));
          showToast(err.message || 'Could not resend invitation');
        }
      });
    });

    listEl.querySelectorAll('.btn-inv-cancel').forEach(btn => {
      btn.addEventListener('click', async () => {
        if (!confirm('Cancel this employee invitation?')) return;
        const headers = window.Api ? window.Api.csrfHeaders({}) : {};
        const res = await fetch(`/api/employees/invitations/${btn.dataset.id}`, {
          method: 'DELETE',
          headers,
          credentials: 'same-origin'
        });
        if (res.ok) {
          showToast('Invitation cancelled');
          await loadDirectory('', activeEmployeeId);
        } else {
          const err = await res.json().catch(() => ({}));
          showToast(err.message || 'Could not cancel invitation');
        }
      });
    });
  }

  function renderActiveEmployeeDetail(detail) {
    if (!detail || !detail.profile) return;
    const p = detail.profile;
    const pl = detail.organizationPlacement || null;
    const rh = detail.reportingHierarchy || null;
    activePlacementDetail = pl;

    const crumbEl = document.getElementById('drawer-member-crumb');
    const avatarEl = document.getElementById('drawer-avatar');
    const nameEl = document.getElementById('drawer-name');
    const titleEl = document.getElementById('drawer-job-title');
    const roleBadgesEl = document.getElementById('drawer-role-badges');
    const deptCompanyEl = document.getElementById('drawer-dept-company');
    const bioEl = document.getElementById('drawer-bio');
    const mentionLabel = document.getElementById('btn-mention-label');
    const ownsTitle = document.getElementById('drawer-owns-title');
    const fullProfileLink = document.getElementById('btn-open-full-profile');

    const firstName = (p.fullName || 'Employee').split(' ')[0];
    const deptDisplay = (pl && pl.departmentName) || p.departmentName || 'Unassigned';
    const teamDisplay = (pl && pl.primaryTeamName && pl.primaryTeamName !== 'Unassigned')
      ? pl.primaryTeamName
      : (Array.isArray(p.teamNames) && p.teamNames.length > 0 ? p.teamNames[0] : 'UNASSIGNED TEAM');
    const levelNum = (pl && pl.accessLevel) || p.accessLevel || 1;
    const levelText = (pl && pl.accessLevelLabel) || p.accessLevelLabel || `LEVEL 0${levelNum}`;
    const roleName = (pl && pl.accessRoleName) || p.accessRoleName || p.operationalRoleLabel || 'Employee';
    const statusText = p.status || 'ACTIVE';

    if (crumbEl) crumbEl.textContent = `${deptDisplay.toUpperCase()} / ${teamDisplay.toUpperCase()} / ${p.employeeIdNumber || 'MEMBER'}`;
    if (avatarEl) {
      avatarEl.textContent = p.initials || 'BR';
      avatarEl.className = 'profile-large-avatar';
      if (p.cardTheme === 'peach') avatarEl.style.backgroundColor = 'var(--emp-peach-bg)';
      else if (p.cardTheme === 'blue') avatarEl.style.backgroundColor = 'var(--emp-blue-bg)';
      else if (p.cardTheme === 'green') avatarEl.style.backgroundColor = 'var(--emp-green-bg)';
      else avatarEl.style.backgroundColor = 'var(--emp-lavender-bg)';
    }
    if (nameEl) nameEl.textContent = p.fullName;
    if (titleEl) titleEl.textContent = p.jobTitle || 'Workspace Member';
    if (roleBadgesEl) {
      roleBadgesEl.innerHTML = `
        <span class="level-badge level-badge--l${levelNum}">${escapeHtml(levelText)}</span>
        <span class="emp-meta-badge">${escapeHtml(roleName)}</span>
        <span class="emp-meta-badge ${statusBadgeClass(statusText)}">${escapeHtml(statusText)}</span>
      `;
    }
    if (deptCompanyEl) deptCompanyEl.textContent = p.companyName ? `${deptDisplay} · ${p.companyName}` : deptDisplay;
    if (bioEl) bioEl.textContent = p.detailedBio || p.shortBio || 'Dedicated workspace contributor.';
    if (mentionLabel) mentionLabel.textContent = `Mention ${firstName}`;
    if (ownsTitle) ownsTitle.textContent = `What ${firstName} owns.`;
    if (fullProfileLink) fullProfileLink.href = `/workspace/employees/${p.id}`;

    // Render Organizational Placement section
    const placementGrid = document.getElementById('drawer-org-placement-grid');
    const editRmBtn = document.getElementById('btn-edit-reporting-manager');
    if (editRmBtn) {
      editRmBtn.style.display = (pl && pl.canChangeReportingManager) ? '' : 'none';
    }
    if (placementGrid) {
      const teamListHtml = (pl && Array.isArray(pl.teams) && pl.teams.length > 0)
        ? pl.teams.map(t => `${escapeHtml(t.teamName)}${t.teamLead ? ' (Lead)' : ''}`).join(', ')
        : 'Unassigned';
      const leadText = (pl && pl.teamLeadName) || p.teamLeadName || '—';
      const headText = (pl && pl.departmentHeadName) || p.departmentHeadName || '—';
      const ownerText = (pl && pl.organizationOwnerName) || p.organizationOwnerName || '—';
      const mgrText = (pl && pl.reportingManagerName) || p.reportingManagerName || '—';
      placementGrid.innerHTML = `
        <div class="placement-kv-item"><span class="pk">Department</span><strong class="pv">${escapeHtml(deptDisplay)}</strong></div>
        <div class="placement-kv-item"><span class="pk">Team(s)</span><strong class="pv">${teamListHtml}</strong></div>
        <div class="placement-kv-item"><span class="pk">Team Lead</span><strong class="pv">${escapeHtml(leadText)}</strong></div>
        <div class="placement-kv-item"><span class="pk">Department Head</span><strong class="pv">${escapeHtml(headText)}</strong></div>
        <div class="placement-kv-item"><span class="pk">Organization Owner</span><strong class="pv">${escapeHtml(ownerText)}</strong></div>
        <div class="placement-kv-item"><span class="pk">Reporting Manager</span><strong class="pv">${escapeHtml(mgrText)}</strong></div>
      `;
    }

    // Render Reporting Hierarchy chain
    const chainEl = document.getElementById('drawer-reporting-hierarchy-chain');
    if (chainEl) {
      const chain = (rh && Array.isArray(rh.chain)) ? rh.chain : [];
      chainEl.innerHTML = chain.length === 0
        ? `<p style="font-size:0.78rem; color:var(--emp-text-muted); margin:0;">No reporting chain configured.</p>`
        : chain.map((node, idx) => `
          <div class="hierarchy-chain-step ${String(node.employeeId) === String(p.id) ? 'is-self' : ''}" data-emp-id="${node.employeeId || ''}">
            <div class="chain-avatar">${escapeHtml(node.initials || 'BR')}</div>
            <div class="chain-meta">
              <div class="chain-name">${escapeHtml(node.fullName)}</div>
              <div class="chain-sub">${escapeHtml(node.relationLabel || '')}${node.jobTitle ? ' · ' + escapeHtml(node.jobTitle) : ''}</div>
            </div>
            <span class="level-badge level-badge--l${node.accessLevel || 1}">${escapeHtml(node.accessLevelLabel || `LEVEL 0${node.accessLevel || 1}`)}</span>
          </div>
          ${idx < chain.length - 1 ? '<div class="chain-connector" aria-hidden="true">↓</div>' : ''}
        `).join('');
    }

    const viewWorkBtn = document.getElementById('btn-view-work');
    if (viewWorkBtn) {
      viewWorkBtn.onclick = () => {
        window.location.href = `/workspace/employees/${p.id}?tab=work`;
      };
    }

    const respContainer = document.getElementById('drawer-responsibilities-list');
    if (respContainer) {
      if (!detail.responsibilities || detail.responsibilities.length === 0) {
        respContainer.innerHTML = `<p style="font-size:0.78rem; color:var(--emp-text-muted); margin:0;">No responsibilities assigned yet.</p>`;
      } else {
        respContainer.innerHTML = detail.responsibilities.map((r, idx) => `
          <div class="resp-row ${r.highlighted || idx === 0 ? 'is-highlight' : ''}">
            <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
              <path d="M12 2L2 7l10 5 10-5-10-5z"></path>
              <path d="M2 17l10 5 10-5"></path>
              <path d="M2 12l10 5 10-5"></path>
            </svg>
            <span class="resp-title">${escapeHtml(r.title)}</span>
            <button type="button" class="resp-delete-btn" data-resp-id="${r.id}" title="Remove responsibility">&times;</button>
          </div>
        `).join('');

        respContainer.querySelectorAll('.resp-delete-btn').forEach(btn => {
          btn.addEventListener('click', async (e) => {
            e.stopPropagation();
            try {
              const headers = window.Api ? window.Api.csrfHeaders({}) : {};
              const res = await fetch(`/api/employees/${activeEmployeeId}/responsibilities/${btn.dataset.respId}`, {
                method: 'DELETE',
                headers,
                credentials: 'same-origin'
              });
              if (!res.ok) throw new Error('Could not remove responsibility');
              showToast('Responsibility removed');
              await refreshActiveEmployee();
            } catch (err) {
              showToast(err.message || 'Could not remove responsibility');
            }
          });
        });
      }
    }

    const workContainer = document.getElementById('drawer-work-motion-list');
    if (workContainer) {
      const items = detail.workInMotion || [];
      workContainer.innerHTML = items.length === 0
        ? `<p style="font-size:0.78rem; color:var(--emp-text-muted); margin:0;">No active tasks assigned.</p>`
        : items.map(item => {
          const pillTheme = item.statusTheme === 'peach' || item.statusTheme === 'green' ? item.statusTheme : 'blue';
          const statusLabel = item.statusLabel || item.status || 'Active';
          return `
            <div class="work-motion-card">
              <div class="work-motion-left">
                <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
                  <circle cx="12" cy="12" r="9"></circle>
                  ${item.completed ? '<polyline points="9 12 11 14 15 10"></polyline>' : ''}
                </svg>
                <span class="work-motion-title" title="${escapeHtml(item.projectName || '')}">${escapeHtml(item.title)}</span>
              </div>
              <span class="work-motion-status-pill work-motion-status-pill--${pillTheme}">${escapeHtml(statusLabel)}</span>
            </div>
          `;
        }).join('');
    }

    const collabContainer = document.getElementById('drawer-working-together-list');
    if (collabContainer) {
      const collabs = detail.workingTogether || [];
      collabContainer.innerHTML = collabs.length === 0
        ? `<p style="font-size:0.78rem; color:var(--emp-text-muted); margin:0;">No active project collaborations yet.</p>`
        : collabs.map(c => `
          <div class="working-together-card">
            <div class="partner-avatar">${escapeHtml(c.badgeLetters || 'PR')}</div>
            <div class="collab-info">
              <h4 class="collab-project-title">${escapeHtml(c.projectName)}</h4>
              <p class="collab-status-text">${escapeHtml(c.collaborationSummary || '')}</p>
            </div>
          </div>
        `).join('');
    }

    const docsContainer = document.getElementById('drawer-shared-knowledge-list');
    if (docsContainer) {
      const docs = detail.sharedKnowledge || [];
      docsContainer.innerHTML = docs.length === 0
        ? `<p style="font-size:0.78rem; color:var(--emp-text-muted); margin:0;">No shared documents found.</p>`
        : docs.map(d => `
          <a href="/pages/workspace/workspace.html" class="shared-doc-card">
            <div class="doc-icon-box">
              <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
                <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"></path>
                <polyline points="14 2 14 8 20 8"></polyline>
              </svg>
            </div>
            <div class="doc-details-info">
              <h4 class="doc-name">${escapeHtml(d.documentTitle)}</h4>
              <p class="doc-meta">${escapeHtml(d.documentMeta || '')}</p>
            </div>
          </a>
        `).join('');
    }

    const mentionBtn = document.getElementById('btn-mention-emp');
    if (mentionBtn) {
      mentionBtn.onclick = () => copyText(`@${(p.fullName || '').replace(/\s+/g, '')}`, `Mention handle copied`);
    }
  }

  function renderRoles(roles) {
    const container = document.getElementById('roles-cards-container');
    if (!container || !roles) return;
    container.innerHTML = roles.map(r => `
      <div class="role-card">
        <div>
          <div class="role-card-header">
            <h3 class="role-card-title">${escapeHtml(r.name)}</h3>
            <span class="role-emp-count-badge">${r.employeeCount} assigned</span>
          </div>
          <p class="role-card-desc">${escapeHtml(r.description || '')}</p>
        </div>
        <div>
          <div class="role-permissions-summary">${escapeHtml(r.permissionsSummary || 'Standard permissions')}</div>
        </div>
      </div>
    `).join('');
  }

  async function loadOrganizationHierarchyTree() {
    const container = document.getElementById('structure-tree-container');
    if (!container) return;
    try {
      const res = await fetch('/api/workspace/organization-hierarchy', { credentials: 'same-origin' });
      if (res.ok) {
        orgHierarchyData = await res.json();
        renderExpandableHierarchy(orgHierarchyData);
        return;
      }
    } catch (e) {
      console.warn('Could not load organization hierarchy:', e);
    }
    if (directoryData && directoryData.teamStructure) {
      renderStructure(directoryData.teamStructure);
    }
  }

  function renderHierarchyEmployeeChip(leaf) {
    if (!leaf) return '';
    const lvl = leaf.accessLevel || 1;
    const roleTag = leaf.placementRoleLabel ? ` · ${leaf.placementRoleLabel}` : '';
    return `
      <div class="dept-member-leaf hierarchy-emp-clickable" data-emp-id="${leaf.employeeId}" title="Inspect ${escapeHtml(leaf.fullName)}">
        <div class="leaf-avatar">${escapeHtml(leaf.initials || 'BR')}</div>
        <div class="leaf-main-info">
          <div class="leaf-name-row">
            <span class="leaf-name">${escapeHtml(leaf.fullName)}</span>
            <span class="level-badge level-badge--l${lvl}">L0${lvl}${escapeHtml(roleTag)}</span>
          </div>
          <span class="leaf-title">${escapeHtml(leaf.jobTitle || leaf.accessRoleName || '')}</span>
        </div>
      </div>
    `;
  }

  function renderExpandableHierarchy(tree) {
    const container = document.getElementById('structure-tree-container');
    if (!container || !tree) return;

    const ownerName = tree.owner ? tree.owner.fullName : 'Organization Owner';
    const ownerBadge = tree.owner
      ? `<span class="level-badge level-badge--l5">LEVEL 05 · ${escapeHtml(ownerName)}</span>`
      : '';

    const deptsHtml = (tree.departments || []).map(dept => {
      const headHtml = dept.departmentHead
        ? `<div class="hierarchy-head-bar">
             <span class="hierarchy-bar-label">Department Head</span>
             ${renderHierarchyEmployeeChip(dept.departmentHead)}
           </div>`
        : '';

      const teamsHtml = (dept.teams || []).map(team => `
        <details class="hierarchy-collapsible hierarchy-team-box" open>
          <summary class="hierarchy-team-summary">
            <div class="hierarchy-summary-left">
              <span class="hierarchy-chevron">▾</span>
              <strong>${escapeHtml(team.teamName)}</strong>
              ${team.teamLead ? `<span class="hierarchy-lead-tag">Lead: ${escapeHtml(team.teamLead.fullName)} (L0${team.teamLead.accessLevel || 2})</span>` : ''}
            </div>
            <span class="role-emp-count-badge">${team.memberCount} member${team.memberCount === 1 ? '' : 's'}</span>
          </summary>
          <div class="dept-node-members hierarchy-team-members">
            ${(team.members || []).map(renderHierarchyEmployeeChip).join('') || '<div class="hierarchy-empty-note">No active members in this team</div>'}
          </div>
        </details>
      `).join('');

      const directHtml = (dept.directMembers || []).length > 0
        ? `<div class="hierarchy-direct-members">
             <span class="hierarchy-bar-label">Department Members (No Team)</span>
             <div class="dept-node-members">${dept.directMembers.map(renderHierarchyEmployeeChip).join('')}</div>
           </div>`
        : '';

      return `
        <details class="hierarchy-collapsible dept-node-box" open>
          <summary class="dept-node-header hierarchy-dept-summary">
            <div class="hierarchy-summary-left">
              <span class="hierarchy-chevron">▾</span>
              <h4 class="dept-node-title">${escapeHtml(dept.departmentName)}</h4>
              ${dept.subtitle ? `<span class="hierarchy-sub-note">${escapeHtml(dept.subtitle)}</span>` : ''}
            </div>
            <span class="role-emp-count-badge">${dept.teamCount} team${dept.teamCount === 1 ? '' : 's'} · ${dept.memberCount} member${dept.memberCount === 1 ? '' : 's'}</span>
          </summary>
          <div class="hierarchy-dept-body">
            ${headHtml}
            <div class="hierarchy-teams-stack">${teamsHtml}</div>
            ${directHtml}
          </div>
        </details>
      `;
    }).join('');

    const adminsHtml = (tree.orgAdmins || []).length > 0
      ? `<details class="hierarchy-collapsible dept-node-box" open>
           <summary class="dept-node-header hierarchy-dept-summary">
             <div class="hierarchy-summary-left"><span class="hierarchy-chevron">▾</span><h4 class="dept-node-title">Organization Administration</h4></div>
             <span class="role-emp-count-badge">${tree.orgAdmins.length} admin${tree.orgAdmins.length === 1 ? '' : 's'}</span>
           </summary>
           <div class="hierarchy-dept-body"><div class="dept-node-members">${tree.orgAdmins.map(renderHierarchyEmployeeChip).join('')}</div></div>
         </details>`
      : '';

    const unassignedHtml = (tree.unassignedEmployees || []).length > 0
      ? `<details class="hierarchy-collapsible dept-node-box" open>
           <summary class="dept-node-header hierarchy-dept-summary">
             <div class="hierarchy-summary-left"><span class="hierarchy-chevron">▾</span><h4 class="dept-node-title">Unassigned Employees</h4></div>
             <span class="role-emp-count-badge">${tree.unassignedEmployees.length} unassigned</span>
           </summary>
           <div class="hierarchy-dept-body"><div class="dept-node-members">${tree.unassignedEmployees.map(renderHierarchyEmployeeChip).join('')}</div></div>
         </details>`
      : '';

    container.innerHTML = `
      <div class="org-root-node">
        <div>
          <div class="org-root-name">${escapeHtml(tree.organizationName)}</div>
          <p class="org-root-sub">${tree.visibleDepartmentCount} department(s) · ${tree.visibleTeamCount} team(s) · ${tree.visibleEmployeeCount} visible employees</p>
        </div>
        ${ownerBadge}
      </div>
      <div class="hierarchy-tree-stack">
        ${adminsHtml}
        ${deptsHtml}
        ${unassignedHtml}
      </div>
    `;

    container.querySelectorAll('.hierarchy-emp-clickable').forEach(el => {
      el.addEventListener('click', async () => {
        const empId = el.dataset.empId;
        if (!empId) return;
        activeEmployeeId = empId;
        document.getElementById('employees-layout-container')?.classList.remove('drawer-closed');
        await refreshActiveEmployee();
      });
    });
  }

  function openReportingManagerModal() {
    if (!activeEmployeeId || !directoryData) return;
    const emp = (directoryData.employees || []).find(e => String(e.id) === String(activeEmployeeId));
    if (!emp) return;
    const nameEl = document.getElementById('rm-modal-emp-name');
    const selectEl = document.getElementById('rm-modal-select');
    const reasonEl = document.getElementById('rm-modal-reason');
    if (nameEl) nameEl.textContent = `${emp.fullName} · ${emp.jobTitle || ''}`;
    if (reasonEl) reasonEl.value = '';
    if (selectEl) {
      const candidates = (directoryData.employees || []).filter(e =>
        String(e.id) !== String(emp.id) && String(e.status || 'ACTIVE').toUpperCase() === 'ACTIVE'
      );
      selectEl.innerHTML = '<option value="">No reporting manager (clear)</option>'
        + candidates.map(c => `<option value="${escapeHtml(c.id)}" ${String(c.id) === String(emp.reportingManagerId || '') ? 'selected' : ''}>${escapeHtml(c.fullName)} — L0${c.accessLevel || 1} ${escapeHtml(c.accessRoleName || '')}</option>`).join('');
    }
    document.getElementById('change-reporting-manager-modal')?.classList.add('open');
  }

  function closeReportingManagerModal() {
    document.getElementById('change-reporting-manager-modal')?.classList.remove('open');
  }

  async function saveReportingManagerChange() {
    if (!activeEmployeeId) return;
    const managerId = document.getElementById('rm-modal-select')?.value || null;
    const reason = document.getElementById('rm-modal-reason')?.value?.trim() || null;
    try {
      const headers = window.Api ? window.Api.csrfHeaders({ 'Content-Type': 'application/json' }) : { 'Content-Type': 'application/json' };
      const res = await fetch(`/api/employees/${activeEmployeeId}/reporting-manager`, {
        method: 'PUT',
        headers,
        credentials: 'same-origin',
        body: JSON.stringify({ reportingManagerId: managerId, reason })
      });
      if (!res.ok) {
        const err = await res.json().catch(() => ({}));
        throw new Error(err.message || 'Could not update reporting manager');
      }
      showToast('Reporting manager updated');
      closeReportingManagerModal();
      await loadDirectory('', activeEmployeeId);
    } catch (err) {
      showToast(err.message || 'Could not update reporting manager');
    }
  }

  function renderStructure(tree) {
    const container = document.getElementById('structure-tree-container');
    if (!container || !tree) return;

    const deptsHtml = (tree.children || []).map(dept => {
      const leaves = (dept.children || []).map(emp => `
        <div class="dept-member-leaf">
          <div class="leaf-avatar">${escapeHtml(emp.initials)}</div>
          <div>
            <span class="leaf-name">${escapeHtml(emp.name)}</span>
            <span class="leaf-title"> · ${escapeHtml(emp.title)}</span>
          </div>
        </div>
      `).join('');

      return `
        <div class="dept-node-box">
          <div class="dept-node-header">
            <h4 class="dept-node-title">${escapeHtml(dept.name)}</h4>
            <span class="role-emp-count-badge">${dept.count} members</span>
          </div>
          <div class="dept-node-members">
            ${leaves || '<div style="font-size:0.75rem; color:var(--emp-text-muted);">No members assigned</div>'}
          </div>
        </div>
      `;
    }).join('');

    container.innerHTML = `
      <div class="org-root-node">
        <div>
          <div class="org-root-name">${escapeHtml(tree.name)}</div>
          <p class="org-root-sub">${escapeHtml(tree.title)} · Total Workforce: ${tree.count} active employees</p>
        </div>
        <span class="emp-tab active" style="font-size:0.75rem;">Executive Board</span>
      </div>
      <div class="dept-nodes-grid">${deptsHtml}</div>
    `;
  }

  async function copyText(text, toastMsg) {
    try {
      if (navigator.clipboard && navigator.clipboard.writeText) {
        await navigator.clipboard.writeText(text);
      } else {
        const tmp = document.createElement('textarea');
        tmp.value = text;
        document.body.appendChild(tmp);
        tmp.select();
        document.execCommand('copy');
        tmp.remove();
      }
      showToast(toastMsg || 'Copied to clipboard');
    } catch (_) {
      showToast('Copy from the box manually');
    }
  }

  function showToast(msg) {
    const toast = document.getElementById('emp-toast');
    if (!toast) return;
    toast.textContent = msg;
    toast.classList.add('show');
    setTimeout(() => toast.classList.remove('show'), 3500);
  }

  function escapeHtml(str) { return window.BrickUtils ? window.BrickUtils.esc(str) : String(str ?? ''); }

  window.EmployeesApp = {
    showToast,
    loadDirectory
  };
})();
