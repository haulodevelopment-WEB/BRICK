/**
 * Brick — Topbar / Navbar Fragment Logic (navbar.js)
 * Path: fragments/navbar/navbar.js
 */
const Navbar = (() => {
  let cachedWorkspaceName = 'Workspace';
  let customBreadcrumbOverride = null;
  let titleObserver = null;
  let _initialized = false;
  let _dateIntervalId = null;

  function escHtml(str) {
    return String(str ?? '')
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;');
  }

  function cleanDynamicText(el, fallback) {
    if (!el) return fallback;
    const raw = (el.textContent || '').replace(/\s+/g, ' ').trim();
    if (!raw || raw === '--' || /^loading/i.test(raw) || raw === 'project.' || raw === 'meeting.' || raw === 'team.') {
      return fallback;
    }
    return raw;
  }

  function observeElementForBreadcrumb(selector, fallback) {
    if (titleObserver) {
      titleObserver.disconnect();
      titleObserver = null;
    }
    const el = document.querySelector(selector);
    if (!el || typeof MutationObserver === 'undefined') return;
    titleObserver = new MutationObserver(() => {
      renderBreadcrumb();
    });
    titleObserver.observe(el, { childList: true, characterData: true, subtree: true });
    // Read immediately too in case page already rendered
    cleanDynamicText(el, fallback);
  }

  function resolveRouteBreadcrumbs() {
    if (Array.isArray(customBreadcrumbOverride) && customBreadcrumbOverride.length > 0) {
      return { crumbs: customBreadcrumbOverride, watch: null };
    }

    const path = (window.location.pathname || '/').toLowerCase();
    const params = new URLSearchParams(window.location.search || '');
    const hash = (window.location.hash || '').toLowerCase();
    const ws = cachedWorkspaceName || 'Workspace';

    const root = { label: ws, href: '/pages/dashboard/dashboard.html', isHome: true };
    const wsHub = { label: 'Workspace', href: '/pages/workspace/workspace.html' };
    const projectsCrumb = { label: 'Projects', href: '/pages/projects/projects.html' };
    const inboxCrumb = { label: 'Inbox', href: '/pages/inbox/inbox.html?tab=all' };
    const deptsCrumb = { label: 'Departments', href: '/workspace/departments' };
    const teamsCrumb = { label: 'Teams', href: '/workspace/teams' };
    const empsCrumb = { label: 'Employees', href: '/pages/workspace/employees/employees.html' };
    const overviewCrumb = { label: 'Overview', href: '/pages/overview/overview.html' };
    const calendarCrumb = { label: 'Calendar', href: '/pages/calendar/calendar-page/calendar.html' };
    const settingsCrumb = { label: 'Settings', href: '/pages/settings/settings.html' };

    if (path === '/' || path.includes('/pages/dashboard/')) {
      return { crumbs: [root, { label: 'Today' }] };
    }
    if (path.includes('/pages/projects/project-tabs/create-project') || path.includes('/pages/projects/create-project')) {
      return { crumbs: [root, projectsCrumb, { label: 'Create Project' }] };
    }
    if (path.includes('/pages/projects/project-tabs')) {
      const watch = ['#project-title-display', 'Project Details'];
      const label = cleanDynamicText(document.querySelector(watch[0]), watch[1]);
      return { crumbs: [root, projectsCrumb, { label }], watch };
    }
    if (path.includes('/pages/projects/')) {
      return { crumbs: [root, { label: 'Projects' }] };
    }
    if (path === '/workspace' || path === '/workspace/' || path.includes('/pages/workspace/workspace.html')) {
      return { crumbs: [root, { label: 'Workspace Overview' }] };
    }
    if (/^\/workspace\/departments\/[^/]+$/.test(path) || path.includes('/pages/workspace/departments/department-details')) {
      const watch = ['#dd-title', 'Department Details'];
      const label = cleanDynamicText(document.querySelector(watch[0]), watch[1]);
      return { crumbs: [root, wsHub, deptsCrumb, { label }], watch };
    }
    if (path.startsWith('/workspace/departments') || path.includes('/pages/workspace/departments/')) {
      return { crumbs: [root, wsHub, { label: 'Departments' }] };
    }
    if (/^\/workspace\/teams\/[^/]+$/.test(path) || path.includes('/pages/workspace/teams/team-details')) {
      const watch = ['#td-title', 'Team Details'];
      const label = cleanDynamicText(document.querySelector(watch[0]), watch[1]);
      return { crumbs: [root, wsHub, teamsCrumb, { label }], watch };
    }
    if (path.startsWith('/workspace/teams') || path.includes('/pages/workspace/teams/')) {
      return { crumbs: [root, wsHub, { label: 'Teams' }] };
    }
    if (/^\/workspace\/employees\/[^/]+$/.test(path) || path.includes('/pages/workspace/employees/employee-details')) {
      const watch = ['#ed-hero-name', 'Employee Profile'];
      const label = cleanDynamicText(document.querySelector(watch[0]), watch[1]);
      return { crumbs: [root, wsHub, empsCrumb, { label }], watch };
    }
    if (path.startsWith('/workspace/invitations') || path.includes('/pages/workspace/employees/tabs/employee-invitations')) {
      return { crumbs: [root, wsHub, { label: 'Employee Invitations' }] };
    }
    if (path.startsWith('/workspace/roles') || path.includes('/pages/workspace/roles-permissions')) {
      return { crumbs: [root, wsHub, { label: 'Roles & Permissions' }] };
    }
    if (path.startsWith('/workspace/employees') || path.includes('/pages/workspace/employees')) {
      if (hash === '#roles') {
        return { crumbs: [root, wsHub, empsCrumb, { label: 'Roles & Permissions' }] };
      }
      return { crumbs: [root, wsHub, { label: 'Employees' }] };
    }
    if (path.includes('/pages/workspace/team-libraries')) {
      return { crumbs: [root, wsHub, { label: 'Team Libraries' }] };
    }
    if (path.includes('/pages/calendar/meeting-detail')) {
      const watch = ['#md-title', 'Meeting Details'];
      const label = cleanDynamicText(document.querySelector(watch[0]), watch[1]);
      return { crumbs: [root, calendarCrumb, { label }], watch };
    }
    if (path.includes('/pages/calendar/')) {
      return { crumbs: [root, { label: 'Calendar' }] };
    }
    if (path.includes('/pages/overview/insights')) {
      return { crumbs: [root, overviewCrumb, { label: 'Insights' }] };
    }
    if (path.includes('/pages/overview/')) {
      return { crumbs: [root, { label: 'Overview' }] };
    }
    if (path.includes('/pages/inbox/needs-action')) {
      return { crumbs: [root, inboxCrumb, { label: 'Needs Action' }] };
    }
    if (path.includes('/pages/inbox/deadlines')) {
      return { crumbs: [root, inboxCrumb, { label: 'Deadlines & Reminders' }] };
    }
    if (path.includes('/pages/inbox/')) {
      const activeTabEl = document.querySelector('.inbox-tab.active');
      const tab = (params.get('tab') || activeTabEl?.dataset?.tab || 'ALL').toUpperCase();
      const tabLabels = {
        ALL: null,
        NEEDS_ACTION: 'Needs Action',
        UPDATES: 'Updates',
        PERSONAL: 'Personal',
        ARCHIVED: 'Archived'
      };
      const tabLabel = tabLabels[tab];
      if (tabLabel) {
        if (tab === 'PERSONAL' && params.get('conversationId')) {
          const convSubject = cleanDynamicText(document.querySelector('.personal-detail-subject'), null);
          if (convSubject) {
            return {
              crumbs: [root, inboxCrumb, { label: 'Personal', href: '/pages/inbox/inbox.html?tab=personal' }, { label: convSubject }],
              watch: ['.personal-detail-subject', 'Personal']
            };
          }
        }
        return { crumbs: [root, inboxCrumb, { label: tabLabel }] };
      }
      return { crumbs: [root, { label: 'Inbox' }] };
    }
    if (path.includes('/pages/activity/')) {
      return { crumbs: [root, overviewCrumb, { label: 'Activity & Audit Log' }] };
    }
    if (path.includes('/pages/discovery/')) {
      return { crumbs: [root, { label: 'Search & Discovery' }] };
    }
    if (path.includes('/pages/tasks/create')) {
      return { crumbs: [root, projectsCrumb, { label: 'Create Task' }] };
    }
    if (path.includes('/pages/projects/project-tabs/project-daily-updates/create') || path.includes('/pages/daily-update/create')) {
      return { crumbs: [root, { label: 'Today', href: '/pages/dashboard/dashboard.html' }, { label: 'Daily Update' }] };
    }
    if (path.includes('/pages/profile-page/') || path === '/profile' || path === '/my-profile') {
      const activeProfileTab = document.querySelector('.profile-tab-btn.active .profile-tab-label')?.textContent?.trim();
      const profileCrumb = { label: 'My Profile', href: '/pages/profile-page/profile.html' };
      if (activeProfileTab && activeProfileTab.toLowerCase() !== 'overview') {
        return { crumbs: [root, profileCrumb, { label: activeProfileTab }] };
      }
      return { crumbs: [root, { label: 'My Profile' }] };
    }
    if (path.includes('/pages/settings/notifications')) {
      return { crumbs: [root, settingsCrumb, { label: 'Notification Preferences' }] };
    }
    if (path.includes('/pages/settings/')) {
      const activeSettings = document.querySelector('.settings-nav-item.active .settings-nav-label')?.textContent?.trim();
      if (activeSettings && activeSettings.toLowerCase() !== 'general') {
        return { crumbs: [root, settingsCrumb, { label: activeSettings }] };
      }
      return { crumbs: [root, { label: 'Settings' }] };
    }

    const fallbackTitle = (document.title || 'Workspace')
      .replace(/^brick\s*[—–-]\s*/i, '')
      .replace(/\s*[—–-]\s*brick$/i, '')
      .replace(/\.$/, '')
      .trim() || 'Page';
    return { crumbs: [root, { label: fallbackTitle.replace(/\b\w/g, c => c.toUpperCase()) }] };
  }

  function renderBreadcrumb() {
    const bar = document.getElementById('brick-breadcrumb-bar');
    if (!bar) return;

    const { crumbs, watch } = resolveRouteBreadcrumbs();
    if (watch) {
      observeElementForBreadcrumb(watch[0], watch[1]);
    }

    const homeIcon = '<svg class="brick-crumb-home-icon" width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2"><path d="m3 9 9-7 9 7v11a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"></path><polyline points="9 22 9 12 15 12 15 22"></polyline></svg>';

    const trailHtml = crumbs.map((c, idx) => {
      const isLast = idx === crumbs.length - 1;
      const prefix = idx > 0 ? '<span class="brick-crumb-sep" aria-hidden="true">/</span>' : '';
      const iconHtml = c.isHome ? homeIcon : '';
      if (!isLast && c.href) {
        return `${prefix}<a class="brick-crumb-link" href="${escHtml(c.href)}">${iconHtml}<span>${escHtml(c.label)}</span></a>`;
      }
      return `${prefix}<span class="brick-crumb-current" aria-current="page">${iconHtml}${escHtml(c.label)}</span>`;
    }).join('');

    const parentCrumb = crumbs.length > 2 ? crumbs[crumbs.length - 2] : null;
    const backHtml = parentCrumb && parentCrumb.href
      ? `<a class="brick-crumb-back" href="${escHtml(parentCrumb.href)}">&larr; Back to ${escHtml(parentCrumb.label)}</a>`
      : '';

    bar.innerHTML = `<div class="brick-crumb-trail">${trailHtml}</div>${backHtml}`;
  }

  function setBreadcrumb(crumbs) {
    customBreadcrumbOverride = Array.isArray(crumbs) ? crumbs : null;
    renderBreadcrumb();
  }

  function setupBreadcrumbListeners() {
    renderBreadcrumb();
    window.addEventListener('popstate', renderBreadcrumb);
    window.addEventListener('hashchange', renderBreadcrumb);
    document.addEventListener('click', (e) => {
      if (e.target.closest('.inbox-tab, .settings-nav-item, .personal-conv-card, .profile-tab-btn')) {
        setTimeout(renderBreadcrumb, 60);
      }
    });
    window.addEventListener('brick:profile-updated', (e) => {
      if (e.detail) {
        updateUserProfile(e.detail);
      }
    });
  }

  function computeInitials(name) {
    if (!name?.trim()) return 'BR';
    const parts = name.trim().split(/\s+/);
    if (parts.length === 1) {
      return parts[0].substring(0, Math.min(2, parts[0].length)).toUpperCase();
    }
    return (parts[0][0] + parts[parts.length - 1][0]).toUpperCase();
  }

  function updateUserProfile(userData) {
    if (!userData) return;
    const avatarEl = document.getElementById('topbar-user-avatar');
    const avatarImgEl = document.getElementById('user-avatar-img');
    const initialsEl = document.getElementById('topbar-user-initials');
    const dropdownUserNameEl = document.getElementById('dropdown-user-name');
    const dropdownUserRoleEl = document.getElementById('dropdown-user-role');

    const name = userData.fullName || userData.name || (userData.email ? userData.email.split('@')[0] : 'User');
    const initials = userData.initials || computeInitials(name);
    if (initialsEl) {
      initialsEl.textContent = initials;
    } else if (avatarEl) {
      avatarEl.innerHTML = `<span class="user-avatar-initials" id="topbar-user-initials">${escHtml(initials)}</span>`;
    }

    if (avatarImgEl && avatarEl) {
      if (userData.avatarUrl) {
        avatarImgEl.onerror = () => {
          avatarImgEl.style.display = 'none';
          avatarEl.style.display = 'flex';
        };
        avatarImgEl.src = userData.avatarUrl;
        avatarImgEl.style.display = 'block';
        avatarEl.style.display = 'none';
      } else {
        avatarImgEl.style.display = 'none';
        avatarEl.style.display = 'flex';
      }
    }

    if (dropdownUserNameEl) dropdownUserNameEl.textContent = name;
    const accountType = String(userData.accountType || document.documentElement.dataset.accountType || 'ORGANIZATION').toUpperCase();
    const isPersonal = accountType === 'PERSONAL';
    const orgLabel = userData.organizationName || userData.activeOrganizationName || 'Brick';
    if (dropdownUserRoleEl) {
      if (isPersonal) {
        dropdownUserRoleEl.textContent = orgLabel;
      } else {
        const roleLabel = userData.organizationRole || userData.role || 'Member';
        dropdownUserRoleEl.textContent = `${roleLabel} · ${orgLabel}`;
      }
    }
    if (orgLabel && (userData.organizationName || userData.activeOrganizationName)) {
      cachedWorkspaceName = orgLabel;
      renderBreadcrumb();
    }
    if (window.Sidebar && typeof Sidebar.updateUserProfile === 'function') {
      Sidebar.updateUserProfile(userData);
    }
  }

  function renderBadgeCount(badge, count) {
    if (count > 0) {
      badge.textContent = count > 99 ? '99+' : count;
      badge.style.display = 'inline-flex';
      badge.setAttribute('aria-label', `${count} unread notifications`);
    } else {
      badge.textContent = '0';
      badge.style.display = 'none';
      badge.removeAttribute('aria-label');
    }
  }

  async function updateNotificationCount(countOverride) {
    const badge = document.getElementById('topbar-bell-count');
    if (!badge) return;

    if (countOverride != null) {
      renderBadgeCount(badge, Number(countOverride));
      return;
    }

    try {
      let res = await fetch('/api/inbox?tab=ALL');
      if (!res.ok) {
        res = await fetch('/api/notifications?tab=ALL');
      }
      if (!res.ok) return;
      const data = await res.json();
      if (!data?.counts) return;
      const unread = Number(data.counts.unread || 0);
      renderBadgeCount(badge, unread);
    } catch (_) {
      // Ignore background notification count fetch failures
    }
  }

  function injectModalAssets() {
    if (!document.getElementById('search-modal-css')) {
      const link = document.createElement('link');
      link.id = 'search-modal-css';
      link.rel = 'stylesheet';
      link.href = '/fragments/search/search-modal.css?v=1';
      document.head.appendChild(link);
    }
    if (!document.getElementById('search-modal-js')) {
      const script = document.createElement('script');
      script.id = 'search-modal-js';
      script.src = '/fragments/search/search-modal.js?v=1';
      document.body.appendChild(script);
    }
    if (!document.getElementById('universal-create-css')) {
      const link = document.createElement('link');
      link.id = 'universal-create-css';
      link.rel = 'stylesheet';
      link.href = '/fragments/create/universal-create.css?v=3';
      document.head.appendChild(link);
    }
    if (!document.getElementById('universal-create-js')) {
      const script = document.createElement('script');
      script.id = 'universal-create-js';
      script.src = '/fragments/create/universal-create.js?v=11';
      document.body.appendChild(script);
    }
  }

  function setupCreationBridges() {
    window.openAddTaskModal = function (col, ctx) {
      if (window.UniversalCreate) {
        const initialCtx = typeof col === 'object' ? col : { column: col, ...ctx };
        window.UniversalCreate.open('TASK', initialCtx);
      }
    };
    window.triggerAddTaskPrompt = window.openAddTaskModal;

    window.openProjectModal = function (ctx) {
      if (window.UniversalCreate) {
        window.UniversalCreate.open('PROJECT', ctx || {});
      }
    };
  }

  function setupSearchBox(searchInput) {
    const searchBox = document.getElementById('topbar-search-box');
    if (searchBox) {
      searchBox.addEventListener('click', () => {
        if (window.SearchModal !== undefined) {
          window.SearchModal.open();
        }
      });
      if (searchInput) {
        searchInput.setAttribute('readonly', 'readonly');
        searchInput.style.cursor = 'pointer';
        searchInput.style.caretColor = 'transparent';
      }
    }

    document.addEventListener('keydown', (e) => {
      if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === 'k') {
        e.preventDefault();
        if (window.SearchModal !== undefined) {
          window.SearchModal.open();
        } else if (searchInput) {
          searchInput.focus();
          searchInput.select();
        }
      }
    });
  }

  function setupCreateDropdown(createBtn, createMenu, userMenu) {
    if (!createBtn || !createMenu) return;

    createBtn.addEventListener('click', (e) => {
      if (e.target.closest('.create-chevron')) {
        e.stopPropagation();
        createMenu.classList.toggle('show');
        if (userMenu) userMenu.classList.remove('show');
        return;
      }
      e.preventDefault();
      e.stopPropagation();
      createMenu.classList.remove('show');
      if (window.UniversalCreate) {
        window.UniversalCreate.open('TASK');
      } else if (typeof window.openAddTaskModal === 'function') {
        window.openAddTaskModal('NOW');
      } else {
        createMenu.classList.toggle('show');
      }
    });

    document.addEventListener('click', (e) => {
      if (!createMenu.contains(e.target) && !createBtn.contains(e.target)) {
        createMenu.classList.remove('show');
      }
    });

    const taskAction = document.getElementById('create-action-task');
    if (taskAction) {
      taskAction.addEventListener('click', (e) => {
        e.preventDefault();
        createMenu.classList.remove('show');
        if (window.UniversalCreate) {
          window.UniversalCreate.open('TASK');
        } else if (typeof window.triggerAddTaskPrompt === 'function') {
          window.triggerAddTaskPrompt('NOW');
        } else if (typeof window.openAddTaskModal === 'function') {
          window.openAddTaskModal('NOW');
        } else {
          window.location.href = '/pages/tasks/create.html';
        }
      });
    }

    const projectAction = document.getElementById('create-action-project');
    if (projectAction) {
      projectAction.addEventListener('click', (e) => {
        e.preventDefault();
        createMenu.classList.remove('show');
        if (window.UniversalCreate) {
          window.UniversalCreate.open('PROJECT');
        } else if (typeof window.openProjectModal === 'function') {
          window.openProjectModal();
        } else {
          window.location.href = '/pages/projects/project-tabs/create-project/create-project.html';
        }
      });
    }

    const updateAction = document.getElementById('create-action-update');
    if (updateAction) {
      updateAction.addEventListener('click', (e) => {
        e.preventDefault();
        createMenu.classList.remove('show');
        if (typeof window.openDailyUpdateModal === 'function') {
          window.openDailyUpdateModal();
        } else {
          window.location.href = '/pages/dashboard/dashboard.html?openDailyUpdate=true';
        }
      });
    }
  }

  function applyTheme(theme) {
    document.documentElement.dataset.theme = theme;
    if (document.body) document.body.classList.toggle('dark-theme', theme === 'dark');
    localStorage.setItem('brick-theme', theme);

    const themeBtn = document.getElementById('topbar-theme-toggle');
    if (themeBtn) {
      const label = theme === 'dark' ? 'Switch to Light Theme' : 'Switch to Dark Theme';
      themeBtn.setAttribute('title', label);
      themeBtn.setAttribute('aria-label', label);
    }

    const dropdownLabel = document.getElementById('dropdown-theme-label');
    if (dropdownLabel) {
      dropdownLabel.textContent = theme === 'dark' ? '☀️ Switch to Light Theme' : '🌙 Switch to Dark Theme';
    }

    window.dispatchEvent(new CustomEvent('brick:themechange', { detail: { theme } }));
  }

  function toggleTheme() {
    const current = document.documentElement.dataset.theme || 'light';
    const isDark = (current === 'dark' || current === 'black-and-white' || current === 'bw');
    const next = isDark ? 'light' : 'dark';
    applyTheme(next);
    if (typeof window.showToast === 'function') {
      window.showToast(`Theme switched to ${next === 'dark' ? 'Dark' : 'Light'}`);
    }
  }

  function setupThemeControls(userMenu) {
    const themeToggleBtn = document.getElementById('topbar-theme-toggle');
    if (themeToggleBtn) {
      themeToggleBtn.addEventListener('click', (e) => {
        e.preventDefault();
        toggleTheme();
      });
    }

    const dropdownThemeBtn = document.getElementById('dropdown-theme-toggle');
    if (dropdownThemeBtn) {
      dropdownThemeBtn.addEventListener('click', (e) => {
        e.preventDefault();
        toggleTheme();
        if (userMenu) userMenu.classList.remove('show');
      });
    }

    applyTheme(localStorage.getItem('brick-theme') || 'light');
  }

  function updateNavbarDate() {
    const topbarDateEl = document.getElementById('topbar-date-display');
    if (!topbarDateEl) return;
    const now = new Date();
    const days = ['SUN', 'MON', 'TUE', 'WED', 'THU', 'FRI', 'SAT'];
    const months = ['JAN', 'FEB', 'MAR', 'APR', 'MAY', 'JUN', 'JUL', 'AUG', 'SEP', 'OCT', 'NOV', 'DEC'];
    const dow = days[now.getDay()];
    const dayNum = String(now.getDate()).padStart(2, '0');
    const month = months[now.getMonth()];
    const year = now.getFullYear();
    topbarDateEl.textContent = `${dow}, ${dayNum} ${month} ${year}`;
  }

  function init(user) {
    if (_initialized) {
      if (user) updateUserProfile(user);
      updateNotificationCount().catch(() => {});
      updateNavbarDate();
      renderBreadcrumb();
      return;
    }
    _initialized = true;

    const searchInput = document.getElementById('global-search-input');
    const kbdShortcut = document.getElementById('search-kbd-shortcut');

    if (searchInput && window.innerWidth <= 480) {
      searchInput.placeholder = 'Search...';
    }

    if (kbdShortcut) {
      const isMac = navigator.platform.toUpperCase().includes('MAC');
      kbdShortcut.textContent = isMac ? '⌘ K' : 'Ctrl K';
    }

    injectModalAssets();
    setupCreationBridges();
    setupSearchBox(searchInput);

    const notifBtn = document.getElementById('notification-btn');
    if (notifBtn) {
      notifBtn.addEventListener('click', (e) => {
        e.preventDefault();
        window.location.href = '/pages/inbox/inbox.html';
      });
    }

    if (user) {
      updateUserProfile(user);
    } else {
      fetch('/api/auth/me')
        .then(res => res.ok ? res.json() : null)
        .then(data => {
          const profile = data?.data ?? data;
          if (profile) updateUserProfile(profile);
        })
        .catch(() => {});
    }

    updateNotificationCount().catch(() => {});
    window.addEventListener('focus', () => {
      updateNotificationCount().catch(() => {});
    });
    window.addEventListener('brick:inbox-updated', (e) => {
      if (e?.detail?.counts) {
        updateNotificationCount(e.detail.counts.unread).catch(() => {});
      } else {
        updateNotificationCount().catch(() => {});
      }
    });
    window.addEventListener('brick:notifications-updated', () => {
      updateNotificationCount().catch(() => {});
    });

    const userBtn = document.getElementById('user-profile-btn');
    const userMenu = document.getElementById('user-dropdown-menu');
    const createBtn = document.getElementById('btn-create-pill');
    const createMenu = document.getElementById('create-menu');

    if (userBtn && userMenu) {
      userBtn.addEventListener('click', (e) => {
        e.stopPropagation();
        userMenu.classList.toggle('show');
        if (createMenu) createMenu.classList.remove('show');
      });

      document.addEventListener('click', (e) => {
        if (!userMenu.contains(e.target) && !userBtn.contains(e.target)) {
          userMenu.classList.remove('show');
        }
      });
    }

    setupCreateDropdown(createBtn, createMenu, userMenu);
    setupThemeControls(userMenu);
    setupBreadcrumbListeners();

    updateNavbarDate();
    if (_dateIntervalId) clearInterval(_dateIntervalId);
    _dateIntervalId = setInterval(updateNavbarDate, 30000);

    const logoutBtn = document.getElementById('topbar-logout-btn');
    if (logoutBtn) {
      logoutBtn.addEventListener('click', async (e) => {
        e.preventDefault();
        if (window.Auth && typeof Auth.logout === 'function') {
          await Auth.logout();
        } else {
          window.location.href = '/pages/login-register/login/login.html';
        }
      });
    }
  }

  return {
    init,
    updateUserProfile,
    updateNotificationCount,
    computeInitials,
    setBreadcrumb,
    refreshBreadcrumb: renderBreadcrumb
  };
})();

// Immediate theme initialization on script load
(function () {
  const t = localStorage.getItem('brick-theme') || 'light';
  document.documentElement.dataset.theme = t;
  if (document.body) document.body.classList.toggle('dark-theme', t === 'dark');
})();

window.Navbar = Navbar;
