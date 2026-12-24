/**
 * Brick — My Profile Controller (/pages/profile-page/profile.js)
 * Coordinates authenticated profile loading, lazy tab fetching, modals, and navbar avatar sync.
 */
(function () {
  'use strict';

  const VALID_TABS = new Set([
    'overview', 'personal', 'professional', 'activity',
    'my-team', 'my-department', 'organization', 'hr-overview',
    'security', 'preferences'
  ]);

  const state = {
    profile: null,
    overview: null,
    personalOverview: null,
    overviewSubTab: 'personal',
    overviewFilter: {
      period: 'LAST_30_DAYS',
      from: '',
      to: '',
      projectId: '',
      priority: 'ALL',
      status: 'ALL',
      billable: null
    },
    overviewTableState: {
      projSearch: '',
      projSortKey: 'completedOn',
      projSortDir: 'desc',
      projPage: 1,
      taskSearch: '',
      taskSortKey: 'completedOn',
      taskSortDir: 'desc',
      taskPage: 1
    },
    professional: null,
    projects: null,
    tasks: null,
    meetings: null,
    documents: null,
    activity: null,
    loginActivityMounted: false,
    security: null,
    preferences: null,
    privacy: null,
    roleTeam: null,
    roleDept: null,
    roleOrg: null,
    roleHr: null,
    activeTab: 'overview',
    taskFilter: 'ALL',
    meetingFilter: 'ALL',
    activityRange: 'ALL',
    toastTimer: null
  };

  function showToast(msg, isError = false) {
    const el = document.getElementById('profile-toast');
    if (!el) return;
    el.textContent = msg;
    el.className = `profile-toast${isError ? ' is-error' : ''}`;
    clearTimeout(state.toastTimer);
    state.toastTimer = setTimeout(() => el.classList.add('d-none'), 3200);
  }

  function setupModalClose() {
    const backdrop = document.getElementById('profile-modal-backdrop');
    if (!backdrop) return;
    backdrop.addEventListener('click', (e) => {
      if (e.target === backdrop || e.target.closest('[data-close-profile-modal]')) {
        backdrop.classList.remove('open');
      }
    });
  }

  function resolveInitialTab() {
    const params = new URLSearchParams(window.location.search || '');
    const fromQuery = params.get('tab');
    const fromHash = (window.location.hash || '').replace('#', '');
    let candidate = (fromQuery || fromHash || 'overview').toLowerCase();
    if (candidate === 'login-activity') candidate = 'activity';
    return VALID_TABS.has(candidate) ? candidate : 'overview';
  }

  function broadcastProfileUpdate(profile) {
    window.dispatchEvent(new CustomEvent('brick:profile-updated', { detail: profile }));
  }

  function overviewUiState() {
    return {
      subTab: state.overviewSubTab,
      filterState: state.overviewFilter,
      tableState: state.overviewTableState
    };
  }

  function renderOverviewSection() {
    const mount = document.getElementById('tab-overview');
    if (!mount || !state.profile) return;
    ProfileOverview.render(mount, state.profile, state.overview, state.personalOverview, overviewUiState(), {
      onEditProfile: openEditProfileModal,
      onSwitchTab: switchTab,
      onToast: showToast,
      onSubTabChange: (subTab) => {
        state.overviewSubTab = subTab || 'personal';
        renderOverviewSection();
      },
      onCustomDraftChange: (draftFilter) => {
        state.overviewFilter = draftFilter;
        renderOverviewSection();
      },
      onFilterChange: async (nextFilter) => {
        state.overviewFilter = nextFilter;
        state.overviewTableState.projPage = 1;
        state.overviewTableState.taskPage = 1;
        try {
          state.personalOverview = await ProfileApi.getPersonalOverview(state.overviewFilter);
          renderOverviewSection();
        } catch (err) {
          showToast(err.message || 'Failed to apply overview filters.', true);
        }
      },
      onTableStateChange: (nextTableState) => {
        state.overviewTableState = nextTableState;
        renderOverviewSection();
      },
      onOpenLogTime: openLogTimeModal,
      onApproveTimesheet: approveTimesheetById
    });
  }

  function openLogTimeModal() {
    LogTimeModal.open(state.personalOverview?.filterOptions || {}, {
      onSaved: async () => {
        showToast('Time entry logged (Pending approval).');
        await loadOverviewTab();
      },
      onError: (msg) => showToast(msg || 'Could not log time entry.', true)
    });
  }

  async function approveTimesheetById(timesheetId) {
    try {
      await ProfileApi.approveTimesheet(timesheetId);
      showToast('Timesheet approved and added to official totals.');
      await loadOverviewTab();
    } catch (err) {
      showToast(err.message || 'Failed to approve timesheet.', true);
    }
  }

  function isPersonalWorkspace() {
    return String(document.documentElement.dataset.accountType || window.Auth?.getCurrentUser?.()?.accountType || '').toUpperCase() === 'PERSONAL';
  }

  function configureRoleTabs(tabs) {
    const isPersonal = isPersonalWorkspace();
    const t = tabs || {};
    const teamBtn = document.querySelector('[data-profile-tab="my-team"]');
    const teamLabel = document.getElementById('tab-label-my-team');
    if (teamBtn) {
      teamBtn.classList.toggle('d-none', isPersonal || !t.showMyTeamTab);
      if (teamLabel) teamLabel.textContent = t.myTeamTabLabel || 'My Team';
    }
    document.querySelector('[data-profile-tab="my-department"]')?.classList.toggle('d-none', isPersonal || !t.showMyDepartmentTab);
    document.querySelector('[data-profile-tab="organization"]')?.classList.toggle('d-none', isPersonal || !t.showOrganizationPerformanceTab);
    document.querySelector('[data-profile-tab="hr-overview"]')?.classList.toggle('d-none', isPersonal || !t.showHrTab);
  }

  function isTabAllowed(key) {
    const isPersonal = isPersonalWorkspace();
    const t = state.profile?.tabs || {};
    if (key === 'my-team') return !isPersonal && Boolean(t.showMyTeamTab);
    if (key === 'my-department') return !isPersonal && Boolean(t.showMyDepartmentTab);
    if (key === 'organization') return !isPersonal && Boolean(t.showOrganizationPerformanceTab);
    if (key === 'hr-overview') return !isPersonal && Boolean(t.showHrTab);
    return VALID_TABS.has(key);
  }

  function renderHeaderAndIdentityTabs() {
    const handlers = {
      onEditProfile: openEditProfileModal,
      onChangeAvatar: openChangeAvatarModal,
      onShareProfile: handleShareProfile,
      onSwitchTab: switchTab,
      onToast: showToast
    };

    configureRoleTabs(state.profile?.tabs);
    ProfileHeader.render(document.getElementById('profile-header-mount'), state.profile, handlers);
    PersonalInformation.render(document.getElementById('tab-personal'), state.profile, handlers);
    if (state.overview || state.personalOverview) {
      renderOverviewSection();
    }
  }

  function openEditProfileModal() {
    EditProfileModal.open(state.profile, {
      onSaved: (updated) => {
        state.profile = updated;
        broadcastProfileUpdate(updated);
        renderHeaderAndIdentityTabs();
        showToast('Personal profile updated.');
      },
      onError: (msg) => showToast(msg || 'Failed to update profile.', true)
    });
  }

  function openChangeAvatarModal() {
    ChangeAvatarModal.open(state.profile, {
      onSaved: (updated) => {
        state.profile = updated;
        broadcastProfileUpdate(updated);
        renderHeaderAndIdentityTabs();
        showToast('Profile picture updated.');
      },
      onError: (msg) => showToast(msg || 'Failed to update profile picture.', true)
    });
  }

  function handleShareProfile() {
    window.location.href = '/profile/share';
  }

  async function loadOverviewTab() {
    const [legacyOverview, personalOverview] = await Promise.all([
      ProfileApi.getOverview(),
      ProfileApi.getPersonalOverview(state.overviewFilter)
    ]);
    state.overview = legacyOverview;
    state.personalOverview = personalOverview;
    renderOverviewSection();
  }

  async function loadProfessionalTab() {
    state.professional = await ProfileApi.getProfessional();
    ProfessionalInformation.render(document.getElementById('tab-professional'), state.professional, {
      onToast: showToast,
      onReloadProfessional: loadProfessionalTab
    });
  }

  async function handleTaskFilterChange(filterKey) {
    state.taskFilter = filterKey;
    state.tasks = await ProfileApi.getTasks(filterKey);
    ProfileTasks.render(document.getElementById('activity-tasks-mount'), state.tasks, state.taskFilter, handleTaskFilterChange);
  }

  async function handleMeetingFilterChange(filterKey) {
    state.meetingFilter = filterKey;
    state.meetings = await ProfileApi.getMeetings(filterKey);
    ProfileMeetings.render(document.getElementById('activity-meetings-mount'), state.meetings, state.meetingFilter, handleMeetingFilterChange);
  }

  async function handleActivityRangeChange(rangeKey) {
    state.activityRange = rangeKey;
    state.activity = await ProfileApi.getActivity(rangeKey, 'ALL');
    ActivityTimeline.renderTimeline(document.getElementById('activity-timeline-mount'), state.activity, state.activityRange, handleActivityRangeChange);
  }

  async function loadActivityTab() {
    const loginPromise = LoginActivity.mount(document.getElementById('activity-login-mount'), {
      onToast: showToast
    });
    const [projects, tasks, meetings, documents, activity] = await Promise.all([
      ProfileApi.getProjects(),
      ProfileApi.getTasks(state.taskFilter),
      ProfileApi.getMeetings(state.meetingFilter),
      ProfileApi.getDocuments(),
      ProfileApi.getActivity(state.activityRange, 'ALL'),
      loginPromise
    ]);
    state.projects = projects;
    state.tasks = tasks;
    state.meetings = meetings;
    state.documents = documents;
    state.activity = activity;

    ProfileProjects.render(document.getElementById('activity-projects-mount'), state.projects);
    ProfileTasks.render(document.getElementById('activity-tasks-mount'), state.tasks, state.taskFilter, handleTaskFilterChange);
    ProfileMeetings.render(document.getElementById('activity-meetings-mount'), state.meetings, state.meetingFilter, handleMeetingFilterChange);
    ActivityTimeline.renderDocuments(document.getElementById('activity-documents-mount'), state.documents);
    loadProfileDailyUpdatesCard();
    ActivityTimeline.renderTimeline(document.getElementById('activity-timeline-mount'), state.activity, state.activityRange, handleActivityRangeChange);
  }

  async function loadProfileDailyUpdatesCard() {
    const mount = document.getElementById('activity-daily-updates-mount');
    if (!mount) return;
    try {
      const res = await fetch('/api/daily-updates/my/history');
      if (!res.ok) return;
      const data = await res.json();
      const s = data.stats || {};
      const updates = (data.updates || []).slice(0, 5);
      mount.innerHTML = `
        <div class="profile-card-head">
          <div>
            <div class="profile-card-eyebrow">DAILY EXECUTION COMPLIANCE</div>
            <h2 class="profile-card-title">Daily Updates &amp; Compliance</h2>
          </div>
          ${window.BrickDailyUpdate ? `<button type="button" class="profile-btn-primary" onclick="window.BrickDailyUpdate.open({ onSuccess: () => loadProfileDailyUpdatesCard() })">+ Add daily update</button>` : ''}
        </div>
        <div class="profile-kpi-strip" style="margin-bottom:0.85rem;">
          <div class="profile-kpi"><span class="profile-kpi-label">Submitted</span><strong class="profile-kpi-val">${s.totalSubmitted || 0}</strong></div>
          <div class="profile-kpi"><span class="profile-kpi-label">On Time / Late</span><strong class="profile-kpi-val">${s.onTimeSubmissions || 0} / ${s.lateSubmissions || 0}</strong></div>
          <div class="profile-kpi"><span class="profile-kpi-label">Missed Working Days</span><strong class="profile-kpi-val">${s.missedUpdates || 0}</strong></div>
          <div class="profile-kpi"><span class="profile-kpi-label">Blockers Resolved</span><strong class="profile-kpi-val">${s.blockersResolved || 0} / ${s.blockersReported || 0}</strong></div>
        </div>
        ${updates.length ? `
          <div class="profile-list-stack">
            ${updates.map(u => `
              <div class="profile-list-item">
                <div>
                  <div class="profile-item-title">${escapeHtml(u.projectName || 'Workspace')} · ${escapeHtml(u.formattedDate || u.updateDate)}</div>
                  <div class="profile-item-sub">${escapeHtml(u.completedSummary || u.workCompleted || 'No completed summary')}</div>
                </div>
                <div style="display:flex; align-items:center; gap:0.5rem;">
                  <span class="profile-badge">${escapeHtml(u.status)}</span>
                  ${u.canEdit && window.BrickDailyUpdate ? `<button type="button" class="profile-btn-secondary" onclick="window.BrickDailyUpdate.open({ projectId: '${escapeHtml(u.projectId || '')}', updateId: '${escapeHtml(u.id)}', onSuccess: () => loadProfileDailyUpdatesCard() })">${u.canResubmit ? 'Resubmit' : 'Edit'}</button>` : ''}
                </div>
              </div>
            `).join('')}
          </div>
        ` : '<p class="profile-item-sub">No daily updates submitted yet.</p>'}
      `;
    } catch (_) {}
  }

  async function loadSecurityTab() {
    const [status, sessions, history] = await Promise.all([
      ProfileApi.getSecurityStatus(),
      ProfileApi.getSessions(),
      ProfileApi.getLoginHistory(40)
    ]);
    state.security = { status, sessions, history };
    ProfileSecurity.render(document.getElementById('tab-security'), state.security, {
      onToast: showToast,
      onReloadSecurity: loadSecurityTab
    });
  }

  async function loadTeamRoleTab() {
    state.roleTeam = await ProfileApi.getTeamRoleContext();
    RoleProfileSections.renderTeam(document.getElementById('tab-my-team'), state.roleTeam);
  }

  async function loadDepartmentRoleTab() {
    state.roleDept = await ProfileApi.getDepartmentRoleContext();
    RoleProfileSections.renderDepartment(document.getElementById('tab-my-department'), state.roleDept);
  }

  async function loadOrganizationRoleTab() {
    state.roleOrg = await ProfileApi.getOrganizationRoleContext();
    RoleProfileSections.renderOrganization(document.getElementById('tab-organization'), state.roleOrg);
  }

  async function loadHrRoleTab() {
    state.roleHr = await ProfileApi.getHrRoleContext();
    RoleProfileSections.renderHr(document.getElementById('tab-hr-overview'), state.roleHr);
  }

  async function loadPreferencesTab() {
    const [prefs, privacy] = await Promise.all([
      ProfileApi.getPreferences(),
      ProfileApi.getPrivacy()
    ]);
    state.preferences = prefs;
    state.privacy = privacy;
    ProfilePreferences.render(document.getElementById('tab-preferences'), state.preferences, state.privacy, {
      onToast: showToast,
      onPrivacyUpdated: (saved) => {
        state.privacy = saved;
        if (state.profile) state.profile.privacy = saved;
      }
    });
  }

  async function switchTab(tabKey) {
    const key = VALID_TABS.has(tabKey) ? tabKey : 'overview';
    const isRoleViewTab = key === 'my-team' || key === 'my-department' || key === 'organization' || key === 'hr-overview';
    if (isPersonalWorkspace() && isRoleViewTab) {
      document.querySelectorAll('.profile-tab-btn').forEach((btn) => {
        btn.classList.remove('active');
        btn.setAttribute('aria-selected', 'false');
      });
      document.querySelectorAll('.profile-tab-pane').forEach((pane) => pane.classList.remove('active'));
      const blockedPane = document.getElementById(`tab-${key}`);
      if (blockedPane) {
        blockedPane.innerHTML = `
          <section class="profile-card" role="alert" style="text-align:center;padding:2.5rem 2rem;">
            <div class="profile-card-eyebrow" style="margin-bottom:0.4rem;">PERSONAL WORKSPACE</div>
            <h2 class="profile-card-title" style="margin-bottom:0.5rem;">This view isn\u2019t available for personal accounts.</h2>
            <p class="profile-item-sub" style="margin:0 0 1.25rem;">Team, department, organization, and HR views are only available in organization workspaces.</p>
            <button type="button" class="profile-btn-primary" id="btn-back-to-profile-overview">Back to Overview</button>
          </section>
        `;
        blockedPane.classList.add('active');
        document.getElementById('btn-back-to-profile-overview')?.addEventListener('click', () => switchTab('overview'));
      }
      return;
    }

    let resolvedKey = key;
    if (state.profile && !isTabAllowed(resolvedKey)) {
      resolvedKey = 'overview';
    }
    state.activeTab = resolvedKey;

    document.querySelectorAll('.profile-tab-btn').forEach((btn) => {
      const active = btn.dataset.profileTab === resolvedKey;
      btn.classList.toggle('active', active);
      btn.setAttribute('aria-selected', active ? 'true' : 'false');
    });
    document.querySelectorAll('.profile-tab-pane').forEach((pane) => {
      pane.classList.toggle('active', pane.id === `tab-${resolvedKey}`);
    });

    if (window.location.hash !== `#${resolvedKey}`) {
      history.replaceState(null, '', `#${resolvedKey}`);
    }
    if (window.Navbar && typeof window.Navbar.refreshBreadcrumb === 'function') {
      window.Navbar.refreshBreadcrumb();
    }

    try {
      if (resolvedKey === 'overview' && !state.overview) await loadOverviewTab();
      if (resolvedKey === 'professional' && !state.professional) await loadProfessionalTab();
      if (resolvedKey === 'activity' && !state.projects) await loadActivityTab();
      if (resolvedKey === 'my-team' && !state.roleTeam) await loadTeamRoleTab();
      if (resolvedKey === 'my-department' && !state.roleDept) await loadDepartmentRoleTab();
      if (resolvedKey === 'organization' && !state.roleOrg) await loadOrganizationRoleTab();
      if (resolvedKey === 'hr-overview' && !state.roleHr) await loadHrRoleTab();
      if (resolvedKey === 'security' && !state.security) await loadSecurityTab();
      if (resolvedKey === 'preferences' && !state.preferences) await loadPreferencesTab();
    } catch (err) {
      showToast(err.message || `Failed to load ${resolvedKey} tab.`, true);
    }
  }

  async function mountShell() {
    const user = await Auth.requireAuth();
    if (!user) return null;

    const [sidebarHtml, navbarHtml] = await Promise.all([
      fetch('/fragments/sidebar/sidebar.html?v=23').then((r) => r.text()),
      fetch('/fragments/navbar/navbar.html?v=16').then((r) => r.text())
    ]);
    document.getElementById('sidebar-mount').innerHTML = sidebarHtml;
    document.getElementById('navbar-mount').innerHTML = navbarHtml;

    if (window.Sidebar) await window.Sidebar.init(user);
    if (window.Navbar) await window.Navbar.init(user);
    return user;
  }

  async function init() {
    setupModalClose();
    const user = await mountShell();
    if (!user) return;
    if (user.accountType) {
      document.documentElement.dataset.accountType = String(user.accountType).toUpperCase();
    }

    document.querySelectorAll('.profile-tab-btn').forEach((btn) => {
      btn.addEventListener('click', () => switchTab(btn.dataset.profileTab));
    });

    try {
      const [profile, overview, personalOverview, professional] = await Promise.all([
        ProfileApi.getProfile(),
        ProfileApi.getOverview(),
        ProfileApi.getPersonalOverview(state.overviewFilter),
        ProfileApi.getProfessional()
      ]);
      state.profile = profile;
      state.overview = overview;
      state.personalOverview = personalOverview;
      state.professional = professional;

      broadcastProfileUpdate(profile);
      renderHeaderAndIdentityTabs();
      ProfessionalInformation.render(document.getElementById('tab-professional'), state.professional, {
        onToast: showToast,
        onReloadProfessional: loadProfessionalTab
      });

      const initialTab = resolveInitialTab();
      await switchTab(initialTab);
    } catch (err) {
      const mount = document.getElementById('profile-header-mount');
      if (mount) {
        mount.innerHTML = `
          <div class="profile-card" style="margin:0;border:none;padding:0;background:transparent;">
            <div class="profile-card-eyebrow">${err?.status === 403 ? 'ACCESS RESTRICTED' : 'PROFILE UNAVAILABLE'}</div>
            <h1 class="profile-hero-name" style="margin-top:0.25rem;">${err?.status === 403 ? 'Access Denied' : 'Unable to Load Profile'}</h1>
            <p class="profile-item-sub" style="margin:0.5rem 0 1rem;">${escapeHtml(err.message || 'Your profile could not be loaded.')}</p>
            <a href="/pages/dashboard/dashboard.html" class="profile-btn-secondary" style="text-decoration:none;">Return to Dashboard</a>
          </div>
        `;
      }
      showToast(err.message || 'Could not load your profile.', true);
    }
  }

  document.addEventListener('DOMContentLoaded', init);
})();
