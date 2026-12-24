/**
 * Brick — Overview Page Controller (overview.js)
 * Path: pages/overview/overview.js
 *
 * Implements complete interactive logic for Brick Executive Overview Dashboard:
 * 1. Mounting Sidebar & Navbar fragments
 * 2. Real-time data hydration via /api/projects/data with rich fallback defaults
 * 3. Dynamic Date Range & Team filtering affecting KPIs, projects, and attention banners
 * 4. Interactive project rows linking to project details
 * 5. Interactive Decision Desk & Review approval workflow
 * 6. Interactive Delivery Dependencies inspector
 * 7. Executive insights drawer and automated organisation summary export
 */

(function () {
  'use strict';

  // State Management
  let currentUser = null;
  let activeData = null;
  let selectedDateRange = 'LAST_30_DAYS';
  let selectedTeam = 'all';
  let overviewAbortController = null;
  let overviewLoadFailed = false;

  // Baseline Empty Model
  const DEFAULT_EMPTY_DATA = {
    organizationName: '',
    kpis: {
      activeProjects: 0,
      pendingDecisions: 0,
      blockedHandoffs: 0,
      upcomingMilestones: 0
    },
    pulse: {
      heading: 'No active delivery alerts.',
      subtext: 'Create your first project to start tracking milestones and dependencies.'
    },
    projects: [],
    decisions: [],
    dependencies: [],
    upcomingDelivery: [],
    acrossOrg: []
  };

  /**
   * Helper to load external HTML fragments (Sidebar & Navbar)
   */
  async function loadFragment(url, containerId) {
    const container = document.getElementById(containerId);
    if (!container) return;
    try {
      const cacheBustUrl = url + (url.includes('?') ? '&' : '?') + 't=' + Date.now();
      const res = await fetch(cacheBustUrl);
      if (!res.ok) throw new Error(`HTTP ${res.status} fetching ${url}`);
      const html = await res.text();
      container.innerHTML = html;
    } catch (err) {
      console.warn(`Could not load fragment from ${url}, continuing with static fallback:`, err);
    }
  }

  /**
   * Escape HTML utility
   */
  function escapeHtml(str) { return window.BrickUtils ? window.BrickUtils.esc(str) : String(str ?? ''); }

  /**
   * Toast notification system
   */
  function showToast(message) {
    const container = document.getElementById('overview-toast-container');
    if (!container) return;

    const toast = document.createElement('div');
    toast.className = 'overview-toast';
    toast.innerHTML = `
      <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="#CBF931" stroke-width="2.5"><polyline points="20 6 9 17 4 12"/></svg>
      <span>${escapeHtml(message)}</span>
    `;
    container.appendChild(toast);

    setTimeout(() => {
      toast.style.opacity = '0';
      toast.style.transform = 'translateY(8px)';
      toast.style.transition = 'all 180ms ease';
      setTimeout(() => {
        if (toast.parentNode) toast.parentNode.removeChild(toast);
      }, 200);
    }, 3200);
  }

  /**
   * Fetch current user and live backend projects
   */
  async function fetchInitialData() {
    activeData = JSON.parse(JSON.stringify(DEFAULT_EMPTY_DATA));

    // 1. Try to load authenticated user
    try {
      if (window.Auth && typeof window.Auth.getCurrentUser === 'function') {
        currentUser = await window.Auth.getCurrentUser();
      } else {
        const userRes = await fetch('/api/auth/me');
        if (userRes.ok) {
          currentUser = await userRes.json();
        }
      }
    } catch (e) {
      console.warn('Auth check error:', e);
    }

    await fetchOverviewData();
  }

  async function fetchOverviewData() {
    if (overviewAbortController) {
      overviewAbortController.abort();
    }
    overviewAbortController = new AbortController();
    overviewLoadFailed = false;

    const params = new URLSearchParams();
    if (selectedDateRange) params.set('range', selectedDateRange);
    if (selectedTeam && selectedTeam !== 'all') params.set('teamId', selectedTeam);

    try {
      const ovRes = await fetch(`/api/overview/data?${params.toString()}`, {
        signal: overviewAbortController.signal,
        credentials: 'same-origin'
      });
      if (!ovRes.ok) {
        throw new Error(`HTTP ${ovRes.status}`);
      }
      const data = await ovRes.json();
      if (data) {
        activeData = data;
      }
    } catch (err) {
      if (err && err.name === 'AbortError') return;
      console.warn('Backend /api/overview/data fetch error:', err);
      overviewLoadFailed = true;
    }

    const orgCrumb = document.getElementById('org-name-crumb');
    if (orgCrumb) {
      const orgName = (activeData && activeData.organizationName) || (currentUser && currentUser.activeOrganizationName);
      orgCrumb.textContent = orgName ? orgName.toUpperCase() : 'WORKSPACE';
    }

    populateTeamFilterMenu();
    renderDashboard();
  }

  function populateTeamFilterMenu() {
    const wrap = document.getElementById('team-dropdown-wrap');
    const isPersonal = String(document.documentElement.dataset.accountType || currentUser?.accountType || '').toUpperCase() === 'PERSONAL';
    if (isPersonal) {
      selectedTeam = 'all';
      if (wrap) wrap.style.display = 'none';
      return;
    }
    if (wrap) wrap.style.display = '';
    const menu = document.getElementById('team-filter-menu');
    if (!menu) return;
    const teams = (activeData && activeData.filters && activeData.filters.availableTeams) || [];
    const optionsHtml = [
      `<button type="button" class="filter-option ${selectedTeam === 'all' ? 'selected' : ''}" data-team="all" role="menuitem">All teams</button>`,
      ...teams.map(t => `<button type="button" class="filter-option ${selectedTeam === t.id ? 'selected' : ''}" data-team="${escapeHtml(t.id)}" role="menuitem">${escapeHtml(t.name)}</button>`)
    ].join('');
    menu.innerHTML = optionsHtml;

    menu.querySelectorAll('.filter-option').forEach(opt => {
      opt.addEventListener('click', () => {
        selectedTeam = opt.getAttribute('data-team') || 'all';
        const label = document.getElementById('team-filter-label');
        if (label) label.textContent = opt.textContent;
        document.getElementById('team-dropdown-wrap')?.classList.remove('open');
        showToast(`Showing data for: ${opt.textContent}`);
        fetchOverviewData();
      });
    });
  }

  /**
   * Render all dashboard components with current filter state
   */
  function renderDashboard() {
    renderKPIs();
    renderDeliveryLandscape();
    renderDecisionDesk();
    renderDeliveryDependencies();
    renderRightRail();
  }

  /**
   * Calculate and render KPI Cards
   */
  function renderKPIs() {
    const formatMetric = (n) => overviewLoadFailed ? '--' : String(n ?? 0).padStart(2, '0');
    const kpis = activeData.kpis || {};

    const elActive = document.getElementById('metric-active-projects');
    const elDecisions = document.getElementById('metric-pending-decisions');
    const elHandoffs = document.getElementById('metric-blocked-handoffs');
    const elMilestones = document.getElementById('metric-upcoming-milestones');

    if (elActive) elActive.textContent = formatMetric(kpis.activeProjects);
    if (elDecisions) elDecisions.textContent = formatMetric(kpis.pendingDecisions);
    if (elHandoffs) elHandoffs.textContent = formatMetric(kpis.blockedHandoffs);
    if (elMilestones) elMilestones.textContent = formatMetric(kpis.upcomingMilestones);

    const ctxProjects = document.getElementById('metric-context-projects');
    if (ctxProjects) {
      const labels = {
        TODAY: 'today',
        LAST_7_DAYS: 'across last 7 days',
        LAST_30_DAYS: 'across last 30 days',
        LAST_90_DAYS: 'across last 90 days',
        THIS_MONTH: 'this month',
        LAST_MONTH: 'last month',
        THIS_QUARTER: 'this quarter',
        YTD: 'year to date'
      };
      ctxProjects.textContent = labels[selectedDateRange] || 'across last 30 days';
    }

    const pulseHeading = document.getElementById('pulse-banner-heading');
    const pulseSubtext = document.getElementById('pulse-banner-subtext');
    if (pulseHeading && pulseSubtext) {
      if (overviewLoadFailed) {
        pulseHeading.textContent = 'Unable to load workspace overview right now.';
        pulseSubtext.textContent = 'Please check your connection and try refreshing the page.';
      } else if (activeData.pulse) {
        pulseHeading.textContent = activeData.pulse.heading || 'All handoffs are clear. Delivery cadence is optimal.';
        pulseSubtext.textContent = activeData.pulse.subtext || '';
      }
    }
  }

  /**
   * Render 02 / DELIVERY LANDSCAPE project rows
   */
  function renderDeliveryLandscape() {
    const listEl = document.getElementById('project-rows-list');
    if (!listEl) return;

    const projects = (activeData.projects || []);
    if (projects.length === 0) {
      listEl.innerHTML = `
        <div style="padding: 24px; text-align: center; color: var(--ov-text-muted); font-size: 13px;">
          No active projects in the selected scope.
        </div>
      `;
      return;
    }

    listEl.innerHTML = projects.map(proj => {
      const statusClass = `status-${proj.statusKey}`;
      return `
        <a href="/pages/projects/project-tabs/project-detail/project-detail.html?id=${escapeHtml(proj.id)}" class="project-row-item" data-id="${escapeHtml(proj.id)}">
          <div class="project-status-col">
            <span class="status-pill ${statusClass}">
              <span class="status-dot"></span>
              <span>${escapeHtml(proj.statusLabel)}</span>
            </span>
          </div>

          <div class="project-meta-col">
            <span class="project-meta-title">${escapeHtml(proj.name)}</span>
            <span class="project-meta-team">${escapeHtml(proj.team)}</span>
          </div>

          <div class="project-activity-col">
            <span class="project-activity-lbl">${escapeHtml(proj.activityType)}</span>
            <span class="project-activity-val">${escapeHtml(proj.activityText)}</span>
          </div>

          <div class="project-chevron-arrow">
            <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2">
              <polyline points="9 18 15 12 9 6"></polyline>
            </svg>
          </div>
        </a>
      `;
    }).join('');
  }

  /**
   * Render 03 / DECISION DESK items
   */
  function renderDecisionDesk() {
    const listEl = document.getElementById('decision-items-list');
    if (!listEl) return;

    const items = (activeData.decisions || []);

    if (items.length === 0) {
      listEl.innerHTML = `
        <div style="padding: 12px; font-size: 12px; color: var(--ov-text-secondary);">
          No pending decisions awaiting direction.
        </div>
      `;
      return;
    }

    listEl.innerHTML = items.map(dec => {
      const isCube = dec.iconType === 'cube';
      const iconClass = isCube ? 'desk-icon-peach' : 'desk-icon-blue';
      const iconSvg = isCube ? `
        <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8">
          <path d="M21 16V8a2 2 0 0 0-1-1.73l-7-4a2 2 0 0 0-2 0l-7 4A2 2 0 0 0 3 8v8a2 2 0 0 0 1 1.73l7 4a2 2 0 0 0 2 0l7-4A2 2 0 0 0 21 16z"></path>
          <polyline points="3.27 6.96 12 12.01 20.73 6.96"></polyline>
          <line x1="12" y1="22.08" x2="12" y2="12"></line>
        </svg>
      ` : `
        <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8">
          <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"></path>
          <polyline points="14 2 14 8 20 8"></polyline>
          <line x1="16" y1="13" x2="8" y2="13"></line>
          <line x1="16" y1="17" x2="8" y2="17"></line>
        </svg>
      `;

      return `
        <div class="desk-item-row" data-decision-id="${escapeHtml(dec.id)}" role="button" tabindex="0">
          <div class="desk-item-left">
            <div class="desk-item-icon-wrap ${iconClass}">
              ${iconSvg}
            </div>
            <div class="desk-item-info">
              <span class="desk-item-title">${escapeHtml(dec.title)}</span>
              <span class="desk-item-sub">${escapeHtml(dec.meta)}</span>
            </div>
          </div>
          <svg class="desk-item-chevron" width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2">
            <polyline points="9 18 15 12 9 6"></polyline>
          </svg>
        </div>
      `;
    }).join('');

    // Attach click listeners to rows
    listEl.querySelectorAll('.desk-item-row').forEach(row => {
      row.addEventListener('click', () => {
        const id = row.getAttribute('data-decision-id');
        openDecisionModal(id);
      });
    });
  }

  /**
   * Render 04 / DELIVERY DEPENDENCIES items
   */
  function renderDeliveryDependencies() {
    const listEl = document.getElementById('dependency-items-list');
    if (!listEl) return;

    let items = activeData.dependencies || [];

    if (items.length === 0) {
      listEl.innerHTML = `
        <div style="padding: 12px; font-size: 12px; color: var(--ov-text-secondary);">
          No blocked cross-team handoffs.
        </div>
      `;
      return;
    }

    listEl.innerHTML = items.map(dep => {
      return `
        <div class="desk-item-row" data-dependency-id="${escapeHtml(dep.id)}" role="button" tabindex="0">
          <div class="desk-item-left">
            <div class="desk-item-icon-wrap desk-icon-blue">
              <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
                <path d="M10 13a5 5 0 0 0 7.54.54l3-3a5 5 0 0 0-7.07-7.07l-1.72 1.71"></path>
                <path d="M14 11a5 5 0 0 0-7.54-.54l-3 3a5 5 0 0 0 7.07 7.07l1.71-1.71"></path>
              </svg>
            </div>
            <div class="desk-item-info">
              <span class="desk-item-title">${escapeHtml(dep.title)}</span>
              <span class="desk-item-sub">${escapeHtml(dep.details || dep.team || dep.meta || '')}</span>
            </div>
          </div>
          <svg class="desk-item-chevron" width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2">
            <polyline points="9 18 15 12 9 6"></polyline>
          </svg>
        </div>
      `;
    }).join('');

    // Attach click listeners to dependency rows
    listEl.querySelectorAll('.desk-item-row').forEach(row => {
      row.addEventListener('click', () => {
        const id = row.getAttribute('data-dependency-id');
        openDependencyModal(id);
      });
    });
  }

  /**
   * Render Right Rail: Upcoming Delivery & Across the Organisation
   */
  function renderRightRail() {
    // 0. Executive Attention Card
    const attentionCard = document.getElementById('exec-attention-card');
    if (attentionCard) {
      const att = activeData.executiveAttention;
      if (att && att.items && att.items.length > 0) {
        const topItem = att.items[0];
        attentionCard.innerHTML = `
          <div class="exec-attention-top">
            <span class="exec-eyebrow">EXECUTIVE ATTENTION · ${escapeHtml(att.status || 'ATTENTION')}</span>
            <div class="exec-cube-icon" aria-hidden="true">
              <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8">
                <path d="M21 16V8a2 2 0 0 0-1-1.73l-7-4a2 2 0 0 0-2 0l-7 4A2 2 0 0 0 3 8v8a2 2 0 0 0 1 1.73l7 4a2 2 0 0 0 2 0l7-4A2 2 0 0 0 21 16z"></path>
                <polyline points="3.27 6.96 12 12.01 20.73 6.96"></polyline>
                <line x1="12" y1="22.08" x2="12" y2="12"></line>
              </svg>
            </div>
          </div>
          <h3 class="exec-attention-title">${escapeHtml(att.headline || topItem.title)}</h3>
          <div class="exec-attention-project">${escapeHtml(topItem.category)} · ${escapeHtml(topItem.meta || '')}</div>
          <p class="exec-attention-desc">${escapeHtml(att.subtext || '')}</p>
          <div class="exec-divider"></div>
          <button class="exec-action-link" type="button" onclick="window.location.href='${escapeHtml(topItem.link || '/pages/projects/projects.html')}'">
            <span>Inspect attention item</span>
            <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><line x1="5" y1="12" x2="19" y2="12"></line><polyline points="12 5 19 12 12 19"></polyline></svg>
          </button>
        `;
      } else {
        attentionCard.innerHTML = `
          <div class="exec-attention-top">
            <span class="exec-eyebrow">EXECUTIVE ATTENTION / 01</span>
          </div>
          <h3 class="exec-attention-title">${escapeHtml((att && att.headline) || 'No pending reviews')}</h3>
          <p class="exec-attention-desc" style="margin-top: 8px;">${escapeHtml((att && att.subtext) || 'All decisions and milestones are currently on track.')}</p>
        `;
      }
    }

    // 1. Upcoming Delivery List
    const deliveryListEl = document.getElementById('upcoming-delivery-list');
    if (deliveryListEl) {
      if (!activeData.upcomingDelivery || activeData.upcomingDelivery.length === 0) {
        deliveryListEl.innerHTML = `
          <div style="padding: 16px; font-size: 12px; color: var(--ov-text-secondary); text-align: center;">
            No upcoming delivery items scheduled.
          </div>
        `;
      } else {
        deliveryListEl.innerHTML = activeData.upcomingDelivery.map(item => `
          <div class="exec-rail-item" role="button" tabindex="0" onclick="window.location.href='${escapeHtml(item.link || '/pages/calendar/calendar-page/calendar.html')}'">
            <div class="exec-item-icon-box ${item.overdue ? 'desk-icon-peach' : 'desk-icon-blue'}">
              <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M4 15s1-1 4-1 5 2 8 2 4-1 4-1V3s-1 1-4 1-5-2-8-2-4 1-4 1z"></path><line x1="4" y1="22" x2="4" y2="15"></line></svg>
            </div>
            <div class="exec-item-details">
              <span class="exec-item-title">${escapeHtml(item.title)}</span>
              <span class="exec-item-desc">${escapeHtml(item.projectName)} · ${item.overdue ? 'Overdue' : 'Due'} ${escapeHtml(item.dueDate)}</span>
            </div>
          </div>
        `).join('');
      }
    }

    // 2. Across the Organisation List
    const acrossOrgEl = document.getElementById('across-org-list');
    if (acrossOrgEl) {
      const highlights = activeData.organizationHighlights || activeData.acrossOrg || [];
      if (highlights.length === 0) {
        acrossOrgEl.innerHTML = `
          <div style="padding: 16px; font-size: 12px; color: var(--ov-text-secondary); text-align: center;">
            No organization highlights recorded.
          </div>
        `;
      } else {
        acrossOrgEl.innerHTML = highlights.map(item => `
          <div class="exec-rail-item" role="button" tabindex="0" onclick="window.location.href='${escapeHtml(item.link || '/pages/activity/activity.html')}'">
            <div class="exec-item-icon-box desk-icon-blue">
              <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z"></path></svg>
            </div>
            <div class="exec-item-details">
              <span class="exec-item-title">${escapeHtml(item.department || item.title || 'Organisation')}</span>
              <span class="exec-item-desc">${escapeHtml(item.text || item.desc || '')}${item.timestamp ? ` · ${escapeHtml(item.timestamp)}` : ''}</span>
            </div>
          </div>
        `).join('');
      }
    }
  }

  /**
   * Modal Controller: Open Decision Review Modal
   */
  let activeDecisionId = null;

  function openDecisionModal(decisionId) {
    if (!activeData.decisions || activeData.decisions.length === 0) {
      showToast('No pending decisions.');
      return;
    }
    const dec = activeData.decisions.find(d => d.id === decisionId) || activeData.decisions[0];
    activeDecisionId = dec.id;

    const titleEl = document.getElementById('modal-review-title');
    const projectEl = document.getElementById('modal-review-project');
    const ownerEl = document.getElementById('modal-review-owner');
    const deadlineEl = document.getElementById('modal-review-deadline');
    const statusEl = document.getElementById('modal-review-status');

    if (titleEl) titleEl.textContent = dec.title || 'Pending Decision';
    if (projectEl) projectEl.textContent = dec.project || 'Workspace';
    if (ownerEl) ownerEl.textContent = dec.owner || 'Decision Owner';
    if (deadlineEl) deadlineEl.textContent = dec.deadline || dec.meta || 'Scheduled';
    if (statusEl) statusEl.textContent = dec.statusBadge || dec.status || 'Pending';

    const modal = document.getElementById('modal-review-backdrop');
    if (!modal) return;
    modal.classList.add('open');
  }

  function closeReviewModal() {
    const modal = document.getElementById('modal-review-backdrop');
    if (modal) modal.classList.remove('open');
  }

  /**
   * Modal Controller: Open Generic Detail Modal for Dependencies
   */
  function openDependencyModal(depId) {
    if (!activeData.dependencies || activeData.dependencies.length === 0) {
      showToast('No active dependencies.');
      return;
    }
    const dep = activeData.dependencies.find(d => d.id === depId) || activeData.dependencies[0];
    if (!dep) return;

    const modal = document.getElementById('modal-detail-backdrop');
    const eyebrow = document.getElementById('modal-detail-eyebrow');
    const content = document.getElementById('modal-detail-content');
    if (!modal || !content) return;

    eyebrow.textContent = 'DELIVERY DEPENDENCY · 04';
    content.innerHTML = `
      <h2 class="modal-heading-large">${escapeHtml(dep.title)}</h2>
      <p class="modal-lead-text">Cross-functional handoff status between teams for ${escapeHtml(dep.tag || dep.project || 'Workspace')}.</p>

      <div class="modal-review-meta-box">
        <div class="meta-item">
          <span class="meta-lbl">Project</span>
          <span class="meta-val">${escapeHtml(dep.tag || dep.project || 'Workspace')}</span>
        </div>
        <div class="meta-item">
          <span class="meta-lbl">Handoff Route</span>
          <span class="meta-val">${escapeHtml(dep.details || dep.team || dep.meta || '—')}</span>
        </div>
        <div class="meta-item">
          <span class="meta-lbl">Handoff Health</span>
          <span class="meta-val status-pill-warning">${escapeHtml(dep.status)}</span>
        </div>
      </div>

      <div style="font-size: 13px; color: var(--ov-text-secondary); line-height: 1.5; padding: 4px 0;">
        Both source and receiving team leads have been notified. Resolving this item will unblock downstream milestones.
      </div>
    `;

    modal.classList.add('open');
  }

  function closeDetailModal() {
    const modal = document.getElementById('modal-detail-backdrop');
    if (modal) modal.classList.remove('open');
  }

  /**
   * Insights Modal Controller
   */
  function openInsightsModal() {
    window.location.href = '/pages/overview/insights/insights.html';
  }

  function closeInsightsModal() {
    const modal = document.getElementById('modal-insights-backdrop');
    if (modal) modal.classList.remove('open');
  }

  /**
   * Export Organisation Summary report
   */
  function exportOrganisationSummary() {
    const params = new URLSearchParams();
    if (selectedDateRange) params.set('range', selectedDateRange);
    if (selectedTeam && selectedTeam !== 'all') params.set('teamId', selectedTeam);

    const link = document.createElement('a');
    link.setAttribute('href', `/api/overview/export?${params.toString()}`);
    link.setAttribute('download', `Brick_Executive_Organisation_Summary_${new Date().toISOString().slice(0, 10)}.csv`);
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);

    showToast('Organisation summary report downloaded successfully.');
  }

  /**
   * Set up all interactive event listeners
   */
  function setupEventListeners() {
    // 1. Date Range Filter Dropdown Toggle
    const dateBtn = document.getElementById('date-filter-btn');
    const dateWrap = document.getElementById('date-dropdown-wrap');
    if (dateBtn && dateWrap) {
      dateBtn.addEventListener('click', (e) => {
        e.stopPropagation();
        const isOpen = dateWrap.classList.toggle('open');
        dateBtn.setAttribute('aria-expanded', isOpen ? 'true' : 'false');
        // Close other dropdowns
        document.getElementById('team-dropdown-wrap')?.classList.remove('open');
      });

      dateWrap.querySelectorAll('.filter-option').forEach(opt => {
        opt.addEventListener('click', () => {
          selectedDateRange = opt.getAttribute('data-range') || 'LAST_30_DAYS';
          document.getElementById('date-filter-label').textContent = opt.textContent;
          dateWrap.querySelectorAll('.filter-option').forEach(o => o.classList.remove('selected'));
          opt.classList.add('selected');
          dateWrap.classList.remove('open');
          showToast(`Filtered overview: ${opt.textContent}`);
          fetchOverviewData();
        });
      });
    }

    // 2. Team Filter Dropdown Toggle
    const teamBtn = document.getElementById('team-filter-btn');
    const teamWrap = document.getElementById('team-dropdown-wrap');
    if (teamBtn && teamWrap) {
      teamBtn.addEventListener('click', (e) => {
        e.stopPropagation();
        const isOpen = teamWrap.classList.toggle('open');
        teamBtn.setAttribute('aria-expanded', isOpen ? 'true' : 'false');
        // Close other dropdowns
        document.getElementById('date-dropdown-wrap')?.classList.remove('open');
      });

      teamWrap.querySelectorAll('.filter-option').forEach(opt => {
        opt.addEventListener('click', () => {
          selectedTeam = opt.getAttribute('data-team');
          document.getElementById('team-filter-label').textContent = opt.textContent;
          teamWrap.querySelectorAll('.filter-option').forEach(o => o.classList.remove('selected'));
          opt.classList.add('selected');
          teamWrap.classList.remove('open');
          showToast(`Showing data for: ${opt.textContent}`);
          renderDashboard();
        });
      });
    }

    // Close dropdowns when clicking outside
    document.addEventListener('click', () => {
      dateWrap?.classList.remove('open');
      teamWrap?.classList.remove('open');
    });

    // 3. Organisation Pulse Hero Banner click
    const pulseAction = document.getElementById('pulse-action-btn');
    if (pulseAction) {
      pulseAction.addEventListener('click', () => {
        const depSec = document.getElementById('delivery-dependencies-section');
        if (depSec) {
          depSec.scrollIntoView({ behavior: 'smooth', block: 'center' });
          depSec.style.outline = '2px solid var(--ov-accent-lime)';
          setTimeout(() => { depSec.style.outline = 'none'; }, 1600);
        }
      });
    }

    // 4. KPI Cards Clicks
    document.getElementById('kpi-card-projects')?.addEventListener('click', () => {
      window.location.href = '/pages/projects/projects.html';
    });

    document.getElementById('kpi-card-decisions')?.addEventListener('click', () => {
      const decSec = document.getElementById('decision-desk-section');
      if (decSec) decSec.scrollIntoView({ behavior: 'smooth', block: 'center' });
    });

    document.getElementById('kpi-card-handoffs')?.addEventListener('click', () => {
      const depSec = document.getElementById('delivery-dependencies-section');
      if (depSec) depSec.scrollIntoView({ behavior: 'smooth', block: 'center' });
    });

    document.getElementById('kpi-card-milestones')?.addEventListener('click', () => {
      window.location.href = '/pages/calendar/calendar-page/calendar.html';
    });

    // 5. Decision & Dependency action buttons
    const handleOpenDecision = () => {
      const firstId = activeData.decisions && activeData.decisions[0] ? activeData.decisions[0].id : null;
      openDecisionModal(firstId);
    };
    const handleOpenDependency = () => {
      const firstId = activeData.dependencies && activeData.dependencies[0] ? activeData.dependencies[0].id : null;
      openDependencyModal(firstId);
    };

    document.getElementById('btn-quick-decisions')?.addEventListener('click', handleOpenDecision);
    document.getElementById('link-view-all-decisions')?.addEventListener('click', handleOpenDecision);

    document.getElementById('btn-quick-dependencies')?.addEventListener('click', handleOpenDependency);
    document.getElementById('link-view-all-dependencies')?.addEventListener('click', handleOpenDependency);

    // 6. Right Rail Executive Attention Action
    document.getElementById('btn-review-brand-identity')?.addEventListener('click', handleOpenDecision);

    // 7. Modals close actions
    document.getElementById('btn-close-review-modal')?.addEventListener('click', closeReviewModal);
    document.getElementById('btn-close-detail-modal')?.addEventListener('click', closeDetailModal);
    document.getElementById('btn-close-detail-action')?.addEventListener('click', closeDetailModal);
    document.getElementById('btn-close-insights-modal')?.addEventListener('click', closeInsightsModal);
    document.getElementById('btn-close-insights-footer')?.addEventListener('click', closeInsightsModal);

    // Modal background click to close
    document.querySelectorAll('.overview-modal-backdrop').forEach(bd => {
      bd.addEventListener('click', (e) => {
        if (e.target === bd) {
          bd.classList.remove('open');
        }
      });
    });

    // 8. Decision approval button inside modal
    document.getElementById('btn-approve-decision')?.addEventListener('click', async () => {
      if (!activeDecisionId) {
        closeReviewModal();
        return;
      }
      try {
        const headers = window.Api ? window.Api.csrfHeaders({ 'Content-Type': 'application/json' }) : { 'Content-Type': 'application/json' };
        const res = await fetch(`/api/overview/decisions/${encodeURIComponent(activeDecisionId)}/action`, {
          method: 'POST',
          headers,
          credentials: 'same-origin',
          body: JSON.stringify({ action: 'APPROVE' })
        });
        if (!res.ok) throw new Error(`HTTP ${res.status}`);
        closeReviewModal();
        showToast('Decision approved.');
        activeDecisionId = null;
        await fetchOverviewData();
      } catch (err) {
        showToast('Could not approve decision.');
      }
    });

    document.getElementById('btn-request-changes')?.addEventListener('click', async () => {
      if (!activeDecisionId) {
        closeReviewModal();
        return;
      }
      try {
        const headers = window.Api ? window.Api.csrfHeaders({ 'Content-Type': 'application/json' }) : { 'Content-Type': 'application/json' };
        const res = await fetch(`/api/overview/decisions/${encodeURIComponent(activeDecisionId)}/action`, {
          method: 'POST',
          headers,
          credentials: 'same-origin',
          body: JSON.stringify({ action: 'REQUEST_CLARIFICATION' })
        });
        if (!res.ok) throw new Error(`HTTP ${res.status}`);
        closeReviewModal();
        showToast('Clarification requested.');
        activeDecisionId = null;
        await fetchOverviewData();
      } catch (err) {
        showToast('Could not submit clarification request.');
      }
    });

    // 9. Reporting & Insights triggers
    document.getElementById('btn-open-insights-modal')?.addEventListener('click', openInsightsModal);
    document.getElementById('btn-view-all-reports-rail')?.addEventListener('click', openInsightsModal);
    document.getElementById('btn-export-summary')?.addEventListener('click', exportOrganisationSummary);
    document.getElementById('btn-export-insights-pdf')?.addEventListener('click', () => {
      closeInsightsModal();
      exportOrganisationSummary();
    });

    // 10. Rail milestones trigger
    document.getElementById('btn-view-all-milestones-rail')?.addEventListener('click', () => {
      window.location.href = '/pages/calendar/calendar-page/calendar.html';
    });

    document.getElementById('btn-view-all-activity-rail')?.addEventListener('click', () => {
      showToast('Organisation activity log is fully synced.');
    });
  }

  /**
   * Main Initialization
   */
  async function init() {
    // 1. Session verification & load user data
    if (typeof Auth !== 'undefined' && typeof Auth.requireAuth === 'function') {
      try {
        currentUser = await Auth.requireAuth();
      } catch (err) {
        currentUser = null;
      }
    } else if (typeof Auth !== 'undefined' && typeof Auth.checkSession === 'function') {
      try {
        currentUser = await Auth.checkSession();
      } catch (err) {
        console.warn('Session check skipped:', err);
      }
    } else if (window.Auth && typeof window.Auth.getCurrentUser === 'function') {
      try {
        currentUser = await window.Auth.getCurrentUser();
      } catch (err) {}
    } else {
      try {
        const userRes = await fetch('/api/auth/me');
        if (userRes.ok) currentUser = await userRes.json();
      } catch (err) {}
    }
    if (!currentUser) {
      if (window.Api && typeof window.Api.redirectToLogin === 'function') {
        window.Api.redirectToLogin();
      }
      return;
    }

    // 2. Mount standard fragments
    await Promise.all([
      loadFragment('/fragments/sidebar/sidebar.html?v=23', 'sidebar-mount'),
      loadFragment('/fragments/navbar/navbar.html', 'navbar-mount')
    ]);

    // 3. Initialize standard Fragment scripts
    if (window.Sidebar && typeof window.Sidebar.init === 'function') {
      window.Sidebar.init(currentUser);
    }
    if (window.Navbar && typeof window.Navbar.init === 'function') {
      window.Navbar.init(currentUser);
    }

    // Ensure 06 Overview is actively highlighted in sidebar
    const overviewNav = document.getElementById('nav-overview');
    if (overviewNav) {
      document.querySelectorAll('.app-sidebar .nav-item').forEach(el => el.classList.remove('active'));
      overviewNav.classList.add('active');
    }

    // 4. Setup event listeners
    setupEventListeners();

    // 5. Fetch initial data and render
    await fetchInitialData();
  }

  // Auto-run when DOM is ready
  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', init);
  } else {
    init();
  }
})();
