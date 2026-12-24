/**
 * Brick — Sidebar Fragment Logic (sidebar.js)
 * Path: fragments/sidebar/sidebar.js
 */
const Sidebar = (() => {
  function getCsrfHeaders(extra = {}) {
    return window.Api ? window.Api.csrfHeaders(extra) : { ...extra };
  }

  function toggle() {
    const isCollapsed = document.body.classList.toggle('sidebar-collapsed');
    document.documentElement.classList.toggle('sidebar-collapsed', isCollapsed);
    localStorage.setItem('brick-sidebar-collapsed', isCollapsed ? 'true' : 'false');
    return isCollapsed;
  }

  // Restore persisted collapsed state immediately to avoid layout flicker
  if (localStorage.getItem('brick-sidebar-collapsed') === 'true') {
    document.body.classList.add('sidebar-collapsed');
    document.documentElement.classList.add('sidebar-collapsed');
  }

  // Resilient event delegation on document so dynamic fragment mounts always respond
  document.addEventListener('click', (e) => {
    // 1. Collapse / expand toggle button
    const collapseBtn = e.target.closest('#sidebar-collapse-btn');
    if (collapseBtn) {
      e.preventDefault();
      e.stopPropagation();
      toggle();
      return;
    }

    // 2. Mobile hamburger menu toggle
    const mobileToggle = e.target.closest('#mobile-sidebar-toggle');
    if (mobileToggle) {
      e.preventDefault();
      e.stopPropagation();
      document.body.classList.toggle('sidebar-mobile-open');
      return;
    }

    // 3. Close mobile sidebar when clicking backdrop / outside or navigating
    if (document.body.classList.contains('sidebar-mobile-open')) {
      const sidebar = document.getElementById('app-sidebar');
      if (sidebar && !sidebar.contains(e.target)) {
        document.body.classList.remove('sidebar-mobile-open');
      } else if (e.target.closest('.nav-item, .sub-nav-item, .org-item, .sidebar-footer-link, .sidebar-user-card')) {
        document.body.classList.remove('sidebar-mobile-open');
      }
    }
  });

  function computeUserInitials(name) {
    if (!name || !String(name).trim()) return 'BR';
    const parts = String(name).trim().split(/\s+/);
    if (parts.length === 1) {
      return parts[0].substring(0, Math.min(2, parts[0].length)).toUpperCase();
    }
    return (parts[0][0] + parts[parts.length - 1][0]).toUpperCase();
  }

  function resolveDisplayRole(userData) {
    if (!userData) return 'Employee';
    const rawLevel = String(userData.accessLevelName || '').replace(/^BRICK\s+/i, '').trim();
    const levelCode = String(userData.accessLevelCode || '').toUpperCase();
    const customTitle = String(userData.roleTitle || '').trim();

    if (userData.platformAdmin) return 'Platform Admin';
    if (levelCode === 'L5') return 'Business Owner';
    if (levelCode === 'L4') return 'Business Admin';
    if (levelCode === 'L3') return 'Department Head';
    if (levelCode === 'L2') return 'Team Lead';
    if (customTitle && !/^(member|user)$/i.test(customTitle)) return customTitle;
    if (rawLevel) return /^member$/i.test(rawLevel) ? 'Employee' : rawLevel;

    const rawRole = String(userData.organizationRole || userData.role || '').toUpperCase();
    switch (rawRole) {
      case 'OWNER': return 'Business Owner';
      case 'ADMIN': return 'Business Admin';
      case 'MANAGER': return 'Manager';
      case 'DEPARTMENT_HEAD': return 'Department Head';
      case 'TEAM_LEAD': return 'Team Lead';
      case 'MEMBER': return 'Employee';
      default: return userData.organizationRole || userData.role || 'Employee';
    }
  }

  function updateUserIdentity(userData) {
    if (!userData) return;
    const cardEl = document.getElementById('sidebar-user-card');
    const nameEl = document.getElementById('sidebar-user-name');
    const roleEl = document.getElementById('sidebar-user-role');
    const initialsEl = document.getElementById('sidebar-user-initials');
    const imgEl = document.getElementById('sidebar-user-avatar-img');

    const fullName = userData.fullName || userData.name || (userData.email ? userData.email.split('@')[0] : 'User');
    const accountType = String(userData.accountType || document.documentElement.dataset.accountType || 'ORGANIZATION').toUpperCase();
    const isPersonal = accountType === 'PERSONAL';
    const roleLabel = isPersonal ? '' : resolveDisplayRole(userData);
    const initials = userData.initials || computeUserInitials(fullName);

    if (nameEl) nameEl.textContent = fullName;
    if (roleEl) {
      roleEl.textContent = roleLabel;
      roleEl.style.display = isPersonal ? 'none' : '';
    }
    if (initialsEl) initialsEl.textContent = initials;

    if (imgEl && initialsEl) {
      if (userData.avatarUrl) {
        imgEl.onerror = () => {
          imgEl.style.display = 'none';
          initialsEl.style.display = 'inline';
        };
        imgEl.src = userData.avatarUrl;
        imgEl.style.display = 'block';
        initialsEl.style.display = 'none';
      } else {
        imgEl.style.display = 'none';
        initialsEl.style.display = 'inline';
      }
    }

    if (cardEl) {
      const tooltip = isPersonal
        ? fullName
        : (userData.jobTitle
            ? `${fullName} · ${roleLabel} (${userData.jobTitle})`
            : `${fullName} · ${roleLabel}`);
      cardEl.setAttribute('data-tooltip', tooltip);
      cardEl.setAttribute('title', tooltip);
    }

    const wsNameEl = document.getElementById('sidebar-workspace-name');
    if (wsNameEl && userData.activeOrganizationName) {
      wsNameEl.textContent = userData.activeOrganizationName;
    }

    document.documentElement.dataset.accountType = accountType;
    try { localStorage.setItem('brick-account-type', accountType); } catch (_) {}

    if (isPersonal) {
      const path = (window.location.pathname || '').toLowerCase();
      const isHiddenOrgPage = path.includes('/pages/workspace/')
        || path.startsWith('/workspace/')
        || path.includes('/pages/overview/insights/');
      if (isHiddenOrgPage) {
        renderPersonalBlockedState(path);
      }
    }

    const eyebrowEl = document.querySelector('.sidebar-workspace-select .workspace-eyebrow');
    if (eyebrowEl) {
      eyebrowEl.textContent = isPersonal ? 'PERSONAL WORKSPACE' : 'WORKSPACE';
      eyebrowEl.classList.toggle('workspace-eyebrow--personal', isPersonal);
    }

    const workspaceNav = document.getElementById('nav-workspace');
    if (workspaceNav) {
      workspaceNav.style.display = isPersonal ? 'none' : '';
    }
    const notesNav = document.getElementById('nav-notes');
    if (notesNav) {
      notesNav.style.display = isPersonal ? '' : 'none';
    }
    const checklistsNav = document.getElementById('nav-checklists');
    if (checklistsNav) {
      checklistsNav.style.display = isPersonal ? '' : 'none';
    }
    const timeNav = document.getElementById('nav-time');
    if (timeNav) {
      timeNav.style.display = isPersonal ? '' : 'none';
    }
    const myOverviewNav = document.getElementById('nav-my-overview');
    if (myOverviewNav) {
      myOverviewNav.style.display = isPersonal ? '' : 'none';
    }
    const insightsNav = document.getElementById('nav-insights');
    if (insightsNav) {
      insightsNav.style.display = isPersonal ? 'none' : '';
    }
    const mobilePeopleLink = document.querySelector('#mobile-bottom-nav a[href="/pages/workspace/workspace.html"]');
    if (mobilePeopleLink) {
      mobilePeopleLink.style.display = isPersonal ? 'none' : '';
    }

    let seq = 1;
    document.querySelectorAll('.sidebar-nav .nav-item').forEach((navItem) => {
      if (navItem.style.display === 'none') return;
      const numEl = navItem.querySelector('.nav-num');
      if (numEl) {
        numEl.textContent = String(seq).padStart(2, '0');
      }
      seq++;
    });
  }

  function renderPersonalBlockedState(path) {
    if (document.getElementById('personal-blocked-state')) return;
    const isInsights = path.includes('/pages/overview/insights/');
    const heading = isInsights
      ? 'Executive insights aren\u2019t available here.'
      : 'Workspace management isn\u2019t available for personal accounts.';
    const desc = isInsights
      ? 'Organization-wide executive insights are designed for multi-member organization workspaces.'
      : 'Employees, departments, teams, and roles are only available in organization workspaces.';

    const overlay = document.createElement('div');
    overlay.id = 'personal-blocked-state';
    overlay.setAttribute('role', 'alert');
    overlay.style.cssText = 'position:fixed;inset:0;z-index:9999;display:flex;align-items:center;justify-content:center;padding:2rem;background:var(--dash-bg, #f7f6f2);color:var(--dash-text-primary, #111);';
    overlay.innerHTML = `
      <div style="max-width:460px;width:100%;background:var(--dash-surface-card, #fff);border:1px solid var(--dash-border, #e5e5e0);border-radius:16px;padding:2rem;text-align:center;box-shadow:0 12px 32px rgba(0,0,0,0.06);">
        <div style="font-size:0.7rem;font-weight:800;letter-spacing:0.12em;text-transform:uppercase;color:var(--dash-text-muted, #666);margin-bottom:0.75rem;">PERSONAL WORKSPACE</div>
        <h1 style="font-size:1.35rem;font-weight:800;line-height:1.25;margin:0 0 0.65rem;">${escapeHtml(heading)}</h1>
        <p style="font-size:0.875rem;line-height:1.5;color:var(--dash-text-muted, #555);margin:0 0 1.5rem;">${escapeHtml(desc)}</p>
        <div style="display:flex;gap:0.75rem;justify-content:center;flex-wrap:wrap;">
          <a href="/pages/dashboard/dashboard.html" style="display:inline-flex;align-items:center;padding:0.65rem 1.2rem;border-radius:999px;background:#111;color:#fff;font-size:0.82rem;font-weight:700;text-decoration:none;">Back to Today</a>
          <a href="/pages/settings/settings.html" style="display:inline-flex;align-items:center;padding:0.65rem 1.2rem;border-radius:999px;border:1px solid var(--dash-border, #d4d4ce);color:var(--dash-text-primary, #111);font-size:0.82rem;font-weight:700;text-decoration:none;">Workspace Settings</a>
        </div>
      </div>
    `;
    document.body.appendChild(overlay);
  }

  function init(user) {
    const collapseBtn = document.getElementById('sidebar-collapse-btn');
    if (collapseBtn) {
      collapseBtn.onclick = (e) => {
        e.preventDefault();
        e.stopPropagation();
        toggle();
      };
    }

    const mobileToggle = document.getElementById('mobile-sidebar-toggle');
    if (mobileToggle) {
      mobileToggle.onclick = (e) => {
        e.preventDefault();
        e.stopPropagation();
        document.body.classList.toggle('sidebar-mobile-open');
      };
    }

    const brandLogo = document.querySelector('.sidebar-brand-logo');
    if (brandLogo) {
      brandLogo.onclick = (e) => {
        if (document.body.classList.contains('sidebar-collapsed')) {
          e.preventDefault();
          e.stopPropagation();
          toggle();
        }
      };
    }

    if (localStorage.getItem('brick-sidebar-collapsed') === 'true') {
      document.body.classList.add('sidebar-collapsed');
    }

    // Hydrate company branding
    if (window.CompanyData && typeof CompanyData.hydrate === 'function') {
      CompanyData.hydrate(document.getElementById('app-sidebar'));
    }

    // Set workspace & bottom employee identity from user, with /api/auth/me fallback
    if (user && (user.fullName || user.name || user.email)) {
      updateUserIdentity(user);
    }
    if (!user || (!user.accessLevelName && String(user.accountType || '').toUpperCase() !== 'PERSONAL')) {
      fetch('/api/auth/me', { credentials: 'same-origin' })
        .then(res => res.ok ? res.json() : null)
        .then(payload => {
          const profile = payload && (payload.data || payload);
          if (profile && (profile.fullName || profile.email)) {
            updateUserIdentity(profile);
          }
        })
        .catch(() => {});
    }

    // Workspace dropdown trigger & switcher
    const wsTrigger = document.getElementById('workspace-dropdown-trigger');
    const wsMenu = document.getElementById('workspace-switcher-menu');
    if (wsTrigger && wsMenu) {
      function getCookieVal(name) {
        const parts = (`; ${document.cookie}`).split(`; ${name}=`);
        if (parts.length === 2) return decodeURIComponent(parts.pop().split(';').shift());
        return '';
      }

      async function loadOrgSwitcherMenu() {
        wsMenu.innerHTML = '<div style="padding:0.45rem 0.6rem;font-size:0.74rem;color:var(--dash-text-muted);">Loading...</div>';
        try {
          const res = await fetch('/api/auth/organizations', { credentials: 'same-origin' });
          const payload = res.ok ? await res.json() : null;
          const orgs = (payload && (payload.data || payload)) || [];
          const rows = Array.isArray(orgs) ? orgs.map(org => {
            const isPersonal = String(org.accountType || '').toUpperCase() === 'PERSONAL';
            const badge = isPersonal ? '<span class="ws-switcher-badge">Personal</span>' : '';
            return `<button type="button" class="ws-switcher-item ${org.active ? 'active' : ''}" data-org-id="${escapeHtml(org.organizationId)}">
              <span style="overflow:hidden;text-overflow:ellipsis;white-space:nowrap;">${escapeHtml(org.name)}</span>
              ${badge}
            </button>`;
          }).join('') : '';

          wsMenu.innerHTML = `
            ${rows}
            <div class="ws-switcher-divider"></div>
            <a href="/pages/login-register/register/register.html?createOrg=1" class="ws-switcher-item ws-switcher-create">+ Create organization</a>
          `;

          wsMenu.querySelectorAll('button[data-org-id]').forEach(btn => {
            btn.addEventListener('click', async () => {
              const orgId = btn.dataset.orgId;
              if (!orgId || btn.classList.contains('active')) {
                wsMenu.hidden = true;
                wsTrigger.setAttribute('aria-expanded', 'false');
                return;
              }
              btn.disabled = true;
              const xsrf = getCookieVal('XSRF-TOKEN');
              const headers = { 'Content-Type': 'application/json' };
              if (xsrf) headers['X-XSRF-TOKEN'] = xsrf;
              const swRes = await fetch('/api/auth/switch-organization', {
                method: 'POST',
                credentials: 'same-origin',
                headers,
                body: JSON.stringify({ organizationId: orgId })
              });
              if (swRes.ok) {
                window.location.reload();
              } else {
                btn.disabled = false;
              }
            });
          });
        } catch (_) {
          wsMenu.innerHTML = '<a href="/pages/login-register/register/register.html?createOrg=1" class="ws-switcher-item ws-switcher-create">+ Create organization</a>';
        }
      }

      wsTrigger.addEventListener('click', (e) => {
        e.preventDefault();
        e.stopPropagation();
        const opening = wsMenu.hidden;
        wsMenu.hidden = !opening;
        wsTrigger.setAttribute('aria-expanded', opening ? 'true' : 'false');
        if (opening) loadOrgSwitcherMenu();
      });

      document.addEventListener('click', (e) => {
        if (!wsMenu.hidden && !wsMenu.contains(e.target) && !wsTrigger.contains(e.target)) {
          wsMenu.hidden = true;
          wsTrigger.setAttribute('aria-expanded', 'false');
        }
      });
    }

    // Close sidebar on mobile when navigating
    const navItems = document.querySelectorAll('.app-sidebar .nav-item');
    navItems.forEach(item => {
      item.addEventListener('click', () => {
        if (window.innerWidth <= 1024) {
          document.body.classList.remove('sidebar-mobile-open');
        }
      });
    });

    // Sync active nav item with current URL
    const currentPath = window.location.pathname || '';
    const todayNav = document.getElementById('nav-today');
    const projectsNav = document.getElementById('nav-projects');
    const notesNavEl = document.getElementById('nav-notes');
    const checklistsNavEl = document.getElementById('nav-checklists');
    const timeNavEl = document.getElementById('nav-time');
    const myOverviewNavEl = document.getElementById('nav-my-overview');
    const workspaceNav = document.getElementById('nav-workspace');
    const calendarNav = document.getElementById('nav-calendar');
    const overviewNav = document.getElementById('nav-overview');
    const insightsNav = document.getElementById('nav-insights');
    const inboxNav = document.getElementById('nav-inbox');
    const settingsNav = document.getElementById('nav-settings');

    // Remove active from all first
    [todayNav, projectsNav, notesNavEl, checklistsNavEl, timeNavEl, myOverviewNavEl, workspaceNav, calendarNav, overviewNav, insightsNav, inboxNav, settingsNav].forEach(el => {
      if (el) el.classList.remove('active');
    });

    if (currentPath.includes('/pages/settings/')) {
      if (settingsNav) settingsNav.classList.add('active');
    } else if (currentPath.includes('/pages/notes/')) {
      if (notesNavEl) notesNavEl.classList.add('active');
    } else if (currentPath.includes('/pages/checklists/')) {
      if (checklistsNavEl) checklistsNavEl.classList.add('active');
    } else if (currentPath.includes('/pages/time/')) {
      if (timeNavEl) timeNavEl.classList.add('active');
    } else if (currentPath.includes('/pages/my-overview/')) {
      if (myOverviewNavEl) myOverviewNavEl.classList.add('active');
    } else if (currentPath.includes('/pages/inbox/')) {
      if (inboxNav) inboxNav.classList.add('active');
    } else if (currentPath.includes('/pages/overview/insights/')) {
      if (insightsNav) insightsNav.classList.add('active');
    } else if (currentPath.includes('/pages/overview/')) {
      if (overviewNav) overviewNav.classList.add('active');
    }

    // Mobile fixed bottom navigation bar
    if (!document.getElementById('mobile-bottom-nav')) {
      const bottomNav = document.createElement('nav');
      bottomNav.id = 'mobile-bottom-nav';
      bottomNav.className = 'mobile-bottom-nav';
      bottomNav.setAttribute('aria-label', 'Mobile quick navigation');
      bottomNav.innerHTML = `
        <a href="/pages/dashboard/dashboard.html" class="mobile-bottom-nav-item ${currentPath.includes('/pages/dashboard/') ? 'active' : ''}">
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M3 9l9-7 9 7v11a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"/><polyline points="9 22 9 12 15 12 15 22"/></svg>
          <span>Today</span>
        </a>
        <a href="/pages/projects/projects.html" class="mobile-bottom-nav-item ${currentPath.includes('/pages/projects/') ? 'active' : ''}">
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M22 19a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h5l2 3h9a2 2 0 0 1 2 2z"/></svg>
          <span>Projects</span>
        </a>
        <a href="/pages/calendar/calendar.html" class="mobile-bottom-nav-item ${currentPath.includes('/pages/calendar/') ? 'active' : ''}">
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><rect x="3" y="4" width="18" height="18" rx="2"/><line x1="16" y1="2" x2="16" y2="6"/><line x1="8" y1="2" x2="8" y2="6"/><line x1="3" y1="10" x2="21" y2="10"/></svg>
          <span>Calendar</span>
        </a>
        <a href="/pages/workspace/workspace.html" class="mobile-bottom-nav-item ${(currentPath.includes('/pages/workspace/') || currentPath.includes('/workspace/')) ? 'active' : ''}">
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M23 21v-2a4 4 0 0 0-3-3.87"/><path d="M16 3.13a4 4 0 0 1 0 7.75"/></svg>
          <span>People</span>
        </a>
        <button type="button" class="mobile-bottom-nav-item" id="mobile-bottom-more-btn">
          <svg width="18" height="18" viewBox="0 0 24 24" fill="currentColor"><circle cx="5" cy="12" r="1.8"/><circle cx="12" cy="12" r="1.8"/><circle cx="19" cy="12" r="1.8"/></svg>
          <span>More</span>
        </button>
      `;
      document.body.appendChild(bottomNav);
      bottomNav.querySelector('#mobile-bottom-more-btn')?.addEventListener('click', (e) => {
        e.preventDefault();
        e.stopPropagation();
        document.body.classList.toggle('sidebar-mobile-open');
      });
    } else if (currentPath.includes('/pages/calendar/')) {
      if (calendarNav) calendarNav.classList.add('active');
    } else if (currentPath.includes('/pages/projects/') || currentPath.includes('/pages/project/')) {
      if (projectsNav) projectsNav.classList.add('active');
    } else if (currentPath.startsWith('/workspace') || currentPath.includes('/pages/workspace/')) {
      if (workspaceNav) workspaceNav.classList.add('active');
    } else if (currentPath.includes('/pages/dashboard/')) {
      if (todayNav) todayNav.classList.add('active');
    }

    const userCard = document.getElementById('sidebar-user-card');
    if (userCard) {
      const onProfile = currentPath.includes('/pages/profile-page/') || currentPath === '/profile';
      userCard.classList.toggle('active', onProfile);
    }

    const helpNav = document.getElementById('nav-help');
    if (helpNav) {
      helpNav.onclick = (e) => {
        e.preventDefault();
        if (window.SearchModal && typeof SearchModal.open === 'function') {
          SearchModal.open();
        } else if (typeof window.showToast === 'function') {
          window.showToast('Use Ctrl+K / Cmd+K for quick search & navigation.');
        } else {
          window.location.href = '/pages/settings/settings.html';
        }
      };
    }

    // Refresh inbox unread badge if present
    fetch('/api/inbox?tab=ALL')
      .then(res => res.ok ? res.json() : fetch('/api/notifications?tab=ALL').then(r => r.ok ? r.json() : null))
      .then(data => {
        if (!data || !data.counts) return;
        const badge = document.getElementById('sidebar-inbox-count');
        if (badge) {
          if (data.counts.unread > 0) {
            badge.textContent = data.counts.unread;
            badge.style.display = 'inline-block';
          } else {
            badge.style.display = 'none';
          }
        }
        const topbarBellCount = document.getElementById('topbar-bell-count');
        if (topbarBellCount) {
          const unread = Number(data.counts.unread || 0);
          if (unread > 0) {
            topbarBellCount.textContent = unread > 99 ? '99+' : unread;
            topbarBellCount.style.display = 'inline-flex';
          } else {
            topbarBellCount.textContent = '0';
            topbarBellCount.style.display = 'none';
          }
        }
      })
      .catch(() => {});

    // Pinned Projects (User-Scoped Ongoing Projects)
    loadPinnedProjects();

    const pinnedAddBtn = document.getElementById('pinned-add-btn');
    if (pinnedAddBtn) {
      pinnedAddBtn.onclick = (e) => {
        e.preventDefault();
        e.stopPropagation();
        togglePinPicker();
      };
    }

    const pinnedCloseBtn = document.getElementById('pinned-picker-close');
    if (pinnedCloseBtn) {
      pinnedCloseBtn.onclick = (e) => {
        e.preventDefault();
        e.stopPropagation();
        closePinPicker();
      };
    }
  }

  function escapeHtml(str) { return window.BrickUtils ? window.BrickUtils.esc(str) : String(str ?? ''); }

  async function loadPinnedProjects() {
    const list = document.getElementById('sidebar-pinned-list');
    if (!list) return;

    try {
      const res = await fetch('/api/projects/pinned');
      if (!res.ok) {
        list.innerHTML = '<div class="pinned-empty">No pinned projects</div>';
        return;
      }
      const pinned = await res.json();
      if (!Array.isArray(pinned) || pinned.length === 0) {
        list.innerHTML = '<div class="pinned-empty">No pinned projects</div>';
        return;
      }

      const currentPath = window.location.pathname + window.location.search;
      list.innerHTML = pinned.map(p => {
        const isActive = currentPath.includes(p.id);
        return `
          <div class="pinned-item ${isActive ? 'active' : ''}" data-project-id="${p.id}" data-tooltip="${escapeHtml(p.name)}">
            <a href="${p.url || ('/pages/projects/project-tabs/project-detail/project-detail.html?id=' + p.id)}" class="pinned-item-main" title="${escapeHtml(p.name)}">
              <svg class="pinned-icon" width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
                <path d="M22 19a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h5l2 3h9a2 2 0 0 1 2 2z"></path>
              </svg>
              <span class="pinned-label">${escapeHtml(p.name)}</span>
            </a>
            <button type="button" class="pinned-unpin-btn" data-project-id="${p.id}" title="Unpin project" aria-label="Unpin ${escapeHtml(p.name)}">&times;</button>
          </div>
        `;
      }).join('');

      // Attach unpin event listeners
      list.querySelectorAll('.pinned-unpin-btn').forEach(btn => {
        btn.onclick = async (e) => {
          e.preventDefault();
          e.stopPropagation();
          const projId = btn.getAttribute('data-project-id');
          if (!projId) return;
          try {
            const delRes = await fetch(`/api/projects/${projId}/pin`, {
              method: 'DELETE',
              credentials: 'same-origin',
              headers: getCsrfHeaders()
            });
            if (delRes.ok || delRes.status === 204) {
              loadPinnedProjects();
            }
          } catch (err) {
            console.error('Failed to unpin project', err);
          }
        };
      });
    } catch (err) {
      console.error('Error loading pinned projects', err);
      list.innerHTML = '<div class="pinned-empty">No pinned projects</div>';
    }
  }

  function closePinPicker() {
    const popover = document.getElementById('pinned-picker-popover');
    if (popover) {
      popover.style.display = 'none';
    }
  }

  async function togglePinPicker() {
    const popover = document.getElementById('pinned-picker-popover');
    if (!popover) return;

    if (popover.style.display === 'block') {
      closePinPicker();
      return;
    }

    const pickerList = document.getElementById('pinned-picker-list');
    if (pickerList) {
      pickerList.innerHTML = '<div class="pinned-picker-empty">Loading ongoing projects...</div>';
    }
    popover.style.display = 'block';

    try {
      const res = await fetch('/api/projects/ongoing-available');
      if (!res.ok) {
        if (pickerList) pickerList.innerHTML = '<div class="pinned-picker-empty">Failed to load projects</div>';
        return;
      }
      const projects = await res.json();
      if (!Array.isArray(projects) || projects.length === 0) {
        if (pickerList) pickerList.innerHTML = '<div class="pinned-picker-empty">No ongoing projects found</div>';
        return;
      }

      if (pickerList) {
        pickerList.innerHTML = projects.map(p => {
          const isPinned = !!(p.isPinned || p.pinned);
          return `
            <button type="button" class="pinned-picker-item ${isPinned ? 'already-pinned' : ''}" data-project-id="${p.id}" ${isPinned ? 'disabled' : ''}>
              <span class="pinned-picker-item-name">${escapeHtml(p.name)}</span>
              <span class="pinned-picker-badge">${isPinned ? 'Pinned' : escapeHtml(p.statusLabel || p.status)}</span>
            </button>
          `;
        }).join('');

        pickerList.querySelectorAll('.pinned-picker-item:not(.already-pinned)').forEach(btn => {
          btn.onclick = async (e) => {
            e.preventDefault();
            const projId = btn.getAttribute('data-project-id');
            if (!projId) return;
            try {
              const pinRes = await fetch(`/api/projects/${projId}/pin`, {
                method: 'POST',
                credentials: 'same-origin',
                headers: getCsrfHeaders()
              });
              if (pinRes.ok) {
                closePinPicker();
                loadPinnedProjects();
              }
            } catch (err) {
              console.error('Failed to pin project', err);
            }
          };
        });
      }
    } catch (err) {
      console.error('Error opening pin picker', err);
      if (pickerList) pickerList.innerHTML = '<div class="pinned-picker-empty">Error loading projects</div>';
    }
  }

  // Close picker when clicking outside
  document.addEventListener('click', (e) => {
    const popover = document.getElementById('pinned-picker-popover');
    if (popover && popover.style.display === 'block') {
      const pinnedSection = document.getElementById('sidebar-pinned-section');
      if (pinnedSection && !pinnedSection.contains(e.target)) {
        closePinPicker();
      }
    }
  });

  return { init, toggle, loadPinnedProjects, updateUserProfile: updateUserIdentity };
})();

window.Sidebar = Sidebar;
window.toggleSidebar = () => Sidebar.toggle();
