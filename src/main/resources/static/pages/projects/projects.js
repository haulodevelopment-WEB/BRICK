/**
 * Brick — Projects Dashboard Controller (projects.js)
 * Path: pages/projects/projects.js
 *
 * Responsibilities:
 * 1. Asynchronously mounts modular Sidebar and Navbar fragments from /fragments/
 * 2. Fetches live project data from /api/projects/data with rich resilient fallback
 * 3. Renders Statistics Row, Featured Project in Focus, Filter Toolbar, and Project Cards Grid/List
 * 4. Renders Right Rail (Decisions Required, Project Attention, Upcoming Milestones)
 * 5. Handles interactive filtering, search, view switching (grid/list), and project creation
 */

(function () {
  'use strict';

  let currentProjectData = null;
  let currentUser = null;

  function isPersonalWorkspace() {
    const attr = String(document.documentElement.dataset.accountType || '').toUpperCase();
    if (attr === 'PERSONAL') return true;
    return String(currentUser?.accountType || '').toUpperCase() === 'PERSONAL';
  }
  let currentFilter = 'all';
  let currentDeptFilter = 'all';
  let currentTeamFilter = 'all';
  let searchQuery = '';
  let currentViewMode = 'grid'; // 'grid' | 'list'

  /**
   * Helper to fetch and inject external HTML fragments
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
      console.error(`Failed to load fragment from ${url}:`, err);
    }
  }

  function escapeHtml(str) { return window.BrickUtils ? window.BrickUtils.esc(str) : String(str ?? ''); }

  /**
   * Render dynamic date in header (e.g. THU, 29 OCT 2026)
   */
  function updateLiveDateHeader() {
    const dateEl = document.getElementById('projects-current-date');
    if (!dateEl) return;
    const now = new Date();
    const days = ['SUN', 'MON', 'TUE', 'WED', 'THU', 'FRI', 'SAT'];
    const months = ['JAN', 'FEB', 'MAR', 'APR', 'MAY', 'JUN', 'JUL', 'AUG', 'SEP', 'OCT', 'NOV', 'DEC'];
    const dayName = days[now.getDay()];
    const dayNum = String(now.getDate()).padStart(2, '0');
    const monthName = months[now.getMonth()];
    const year = now.getFullYear();
    dateEl.textContent = `${dayName}, ${dayNum} ${monthName} ${year}`;
  }

  /**
   * Render Project Statistics Row
   */
  function renderStats(data) {
    const totalEl = document.getElementById('stat-total-projects');
    const activeEl = document.getElementById('stat-active-projects');
    const atRiskEl = document.getElementById('stat-at-risk-projects');
    const dueSoonEl = document.getElementById('stat-due-soon-projects');

    if (totalEl) totalEl.textContent = String(data.totalProjects != null ? data.totalProjects : 0).padStart(2, '0');
    if (activeEl) activeEl.textContent = String(data.activeCount != null ? data.activeCount : 0).padStart(2, '0');
    if (atRiskEl) atRiskEl.textContent = String(data.atRiskCount != null ? data.atRiskCount : 0).padStart(2, '0');
    if (dueSoonEl) dueSoonEl.textContent = String(data.dueSoonCount != null ? data.dueSoonCount : 0).padStart(2, '0');
  }

  /**
   * Render Featured Project
   */
  function renderFeaturedCard(feat) {
    const card = document.getElementById('featured-project-card');
    if (!card) return;
    if (!feat) {
      const isPersonal = isPersonalWorkspace();
      const emptyDesc = isPersonal
        ? 'Create your first project to track milestones, tasks, and deliverables.'
        : 'Create your first project to track milestones, tasks, and team deliverables.';
      card.innerHTML = `
        <div class="featured-empty-state" style="padding: 32px; width: 100%;">
          <span class="featured-tag-id">01 / PROJECT IN FOCUS</span>
          <h2 class="featured-project-title" style="margin-top: 12px;">No active projects</h2>
          <p class="featured-project-desc" style="margin-top: 8px; color: var(--dash-text-muted);">${emptyDesc}</p>
          <button class="btn-create-project-primary" style="margin-top: 16px; padding: 10px 18px; border-radius: 8px; background: var(--dash-accent-lime); color: var(--dash-card-dark); font-weight: 600; cursor: pointer; border: none;" onclick="document.getElementById('btn-open-create-project')?.click()">+ Create Project</button>
        </div>
      `;
      return;
    }

    const pct = feat.milestonesTotal > 0 ? Math.round((feat.milestonesCompleted / feat.milestonesTotal) * 100) : 0;
    card.innerHTML = `
      <div class="featured-left-col">
        <div class="featured-top-row">
          <span class="featured-tag-id">01 / PROJECT IN FOCUS</span>
          <span class="status-pill pill-active">
            <span class="pill-dot dot-green"></span>
            <span>${escapeHtml(feat.status || 'ACTIVE')}</span>
          </span>
        </div>

        <h2 class="featured-project-title" id="featured-title">${escapeHtml(feat.name)}</h2>
        <div class="featured-desc-wrap">
          <p class="featured-project-desc is-clamped" id="featured-desc">${escapeHtml(feat.description || '')}</p>
          <button type="button" class="btn-featured-read-more" id="btn-featured-read-more" style="display: none;" aria-expanded="false">Read more</button>
        </div>

        <div class="featured-meta-row">
          ${(!isPersonalWorkspace() && feat.team) ? `
          <span class="featured-meta-item" id="featured-team-meta">
            <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
              <path d="M22 19a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h5l2 3h9a2 2 0 0 1 2 2z"></path>
            </svg>
            <span id="featured-team">${escapeHtml(feat.team)}</span>
          </span>` : ''}
          <span class="featured-meta-item">
            <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
              <rect x="3" y="4" width="18" height="18" rx="2" ry="2"></rect>
              <line x1="16" y1="2" x2="16" y2="6"></line>
              <line x1="8" y1="2" x2="8" y2="6"></line>
              <line x1="3" y1="10" x2="21" y2="10"></line>
            </svg>
            <span id="featured-due">${escapeHtml(feat.dueDate || 'Due soon')}</span>
          </span>
          <span class="featured-meta-item">
            <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="var(--dash-dot-red)" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
              <path d="M4 15s1-1 4-1 5 2 8 2 4-1 4-1V3s-1 1-4 1-5-2-8-2-4 1-4 1z"></path>
              <line x1="4" y1="22" x2="4" y2="15"></line>
            </svg>
            <span id="featured-priority">${escapeHtml(feat.priority || 'Medium Priority')}</span>
          </span>
        </div>
      </div>

      <div class="featured-right-col">
        <div class="featured-metrics-wrap">
          <div class="featured-milestones-box">
            <span class="feat-metric-label">MILESTONES</span>
            <span class="feat-metric-val" id="featured-milestone-ratio">${escapeHtml(feat.milestonesLabel || '0/0')}</span>
            <div class="feat-progress-track">
              <div class="feat-progress-fill" id="featured-progress-bar" style="width: ${pct}%;"></div>
            </div>
          </div>

          <div class="featured-blockers-box">
            <span class="feat-metric-label">BLOCKERS</span>
            <span class="feat-metric-val" id="featured-blockers-count">${String(feat.blockersCount || 0).padStart(2, '0')}</span>
          </div>
        </div>

        <button class="btn-open-project" id="btn-open-featured" onclick="window.location.href='/pages/projects/project-tabs/project-detail/project-detail.html?id=${escapeHtml(feat.id)}'">
          <span>Open project</span>
          <span class="arrow-glyph">→</span>
        </button>
      </div>
    `;

    const descEl = document.getElementById('featured-desc');
    const readMoreBtn = document.getElementById('btn-featured-read-more');
    if (descEl && readMoreBtn) {
      const checkOverflow = () => {
        if (!descEl.classList.contains('is-clamped')) return;
        if (descEl.scrollHeight > descEl.clientHeight + 2) {
          readMoreBtn.style.display = 'inline-flex';
        } else {
          readMoreBtn.style.display = 'none';
        }
      };
      requestAnimationFrame(checkOverflow);

      readMoreBtn.addEventListener('click', (e) => {
        e.stopPropagation();
        const expanded = !descEl.classList.contains('is-clamped');
        if (expanded) {
          descEl.classList.add('is-clamped');
          readMoreBtn.textContent = 'Read more';
          readMoreBtn.setAttribute('aria-expanded', 'false');
        } else {
          descEl.classList.remove('is-clamped');
          readMoreBtn.textContent = 'Read less';
          readMoreBtn.setAttribute('aria-expanded', 'true');
        }
      });
    }
  }

  /**
   * Render Right Rail: Decisions Required, Project Attention, Upcoming Milestones
   */
  function renderRightRail(decisions, attention, milestones) {
    // 1. Decisions Required
    const decisionsListEl = document.getElementById('decisions-items-list');
    const decisionsLargeNum = document.getElementById('decisions-large-num');
    const decList = decisions || [];
    if (decisionsLargeNum) {
      decisionsLargeNum.textContent = String(decList.length).padStart(2, '0');
    }
    if (decisionsListEl) {
      if (decList.length === 0) {
        decisionsListEl.innerHTML = '<div style="padding: 16px; font-size: 12px; color: var(--dash-text-muted); text-align: center;">No approvals awaiting action</div>';
      } else {
        decisionsListEl.innerHTML = decList.map((d, idx) => `
          <div class="decision-card-item ${idx === 0 ? 'card-primary-highlight' : ''}">
            <div class="decision-top-meta">
              <span class="decision-dot dot-${escapeHtml(d.indicatorColor || 'amber')}"></span>
              <span class="decision-project-tag">${escapeHtml(d.projectTag || d.project || 'PROJECT')}</span>
            </div>
            <h4 class="decision-title">${escapeHtml(d.title)}</h4>
            <span class="decision-sub">${escapeHtml(d.subTitle || d.sub || 'Pending review')}</span>
            <div class="decision-action-row">
              <span class="decision-due-date">
                <svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
                  <rect x="3" y="4" width="18" height="18" rx="2" ry="2"></rect>
                  <line x1="16" y1="2" x2="16" y2="6"></line>
                  <line x1="8" y1="2" x2="8" y2="6"></line>
                  <line x1="3" y1="10" x2="21" y2="10"></line>
                </svg>
                <span>${escapeHtml(d.dueDate || 'Due soon')}</span>
              </span>
              <button type="button" class="btn-review-decision" data-title="${escapeHtml(d.title || 'Decision')}" data-url="${escapeHtml(d.url || (d.projectId ? '/pages/projects/project-tabs/project-detail/project-detail.html?id=' + encodeURIComponent(d.projectId) : '/pages/inbox/needs-action/needs-action.html'))}">Review →</button>
            </div>
          </div>
        `).join('');
      }
    }

    // 2. Project Attention
    const attentionListEl = document.getElementById('attention-items-list');
    const attList = attention || [];
    if (attentionListEl) {
      if (attList.length === 0) {
        attentionListEl.innerHTML = '<div style="padding: 16px; font-size: 12px; color: var(--dash-text-muted); text-align: center;">All projects are currently on track. No active risks or blockers.</div>';
      } else {
        attentionListEl.innerHTML = attList.map((att, idx) => {
          const statusLabel = att.status || att.statusType || 'ATTENTION';
          const badgeCls = att.badgeClass || ('badge-' + statusLabel.toLowerCase());
          const dotCls = att.dotClass || ('dot-' + (att.statusDot || 'red'));
          return `
          <div class="attention-card-item">
            <div class="att-num-col">
              <span class="att-num">${escapeHtml(att.indexNum || String(idx + 1).padStart(2, '0'))}</span>
              <span class="att-num-line"></span>
            </div>
            <div class="att-body">
              <div class="att-top-row">
                <span class="att-status-badge ${escapeHtml(badgeCls)}">
                  <span class="att-badge-dot ${escapeHtml(dotCls)}"></span>
                  <span>${escapeHtml(statusLabel)}</span>
                </span>
                <span class="att-meta-label">${escapeHtml(att.metaLabel || '')}</span>
              </div>
              <div class="att-content-row">
                <div class="att-info-col">
                  <h4 class="att-project-name">${escapeHtml(att.projectName || 'Project')}</h4>
                  <p class="att-detail-text">${escapeHtml(att.detail || '')}</p>
                </div>
                <span class="att-arrow">→</span>
              </div>
            </div>
          </div>
        `; }).join('');
      }
    }

    // 3. Upcoming Milestones
    const milestonesListEl = document.getElementById('milestones-timeline-list');
    const msList = milestones || [];
    if (milestonesListEl) {
      if (msList.length === 0) {
        milestonesListEl.innerHTML = '<div style="padding: 16px; font-size: 12px; color: var(--dash-text-muted); text-align: center;">No upcoming milestones scheduled.</div>';
      } else {
        milestonesListEl.innerHTML = msList.map(ms => {
          const parts = (ms.dateDayMonth || '').trim().split(/\s+/);
          const dayStr = ms.day || parts[0] || '';
          const monthStr = ms.month || parts[1] || '';
          return `
          <div class="milestone-timeline-item">
            <div class="milestone-date-col">
              <span class="milestone-date-str">${escapeHtml(dayStr)}</span>
              <span class="milestone-month-str">${escapeHtml(monthStr)}</span>
            </div>
            <span class="milestone-node-dot dot-${escapeHtml(ms.dotColor || 'green')}"></span>
            <div class="milestone-content">
              <h5 class="milestone-item-title">${escapeHtml(ms.title)}</h5>
              <span class="milestone-item-sub">${escapeHtml(ms.subTitle || ms.project || '')}</span>
            </div>
            <span class="milestone-arrow">→</span>
          </div>
        `; }).join('');
      }
    }
  }

  /**
   * Update Filter Chips Count Badges
   */
  function updateFilterCounts(projects) {
    const list = projects || [];
    const counts = {
      all: list.length,
      active: 0,
      on_hold: 0,
      completed: 0,
      cancelled: 0
    };

    list.forEach(p => {
      const st = (p.status || 'ACTIVE').toLowerCase();
      if (counts.hasOwnProperty(st)) {
        counts[st]++;
      }
    });

    const setBadge = (id, val) => {
      const el = document.getElementById(id);
      if (el) el.textContent = val;
    };

    setBadge('count-all', counts.all);
    setBadge('count-active', counts.active);
    setBadge('count-on-hold', counts.on_hold);
    setBadge('count-completed', counts.completed);
    setBadge('count-cancelled', counts.cancelled);
  }

  /**
   * Render Filtered Project Cards Grid/List
   */
  function renderProjectsCollection() {
    const container = document.getElementById('projects-cards-container');
    const emptyState = document.getElementById('projects-empty-state');
    if (!container) return;

    const allProjects = (currentProjectData && currentProjectData.projects) ? currentProjectData.projects : [];

    // Filter by active chip
    let filtered = allProjects.filter(p => {
      if (currentFilter === 'all') return true;
      const st = (p.status || '').toLowerCase();
      return st === currentFilter;
    });

    const isPersonal = isPersonalWorkspace();
    if (!isPersonal && currentDeptFilter !== 'all') {
      filtered = filtered.filter(p => String(p.departmentId || '') === String(currentDeptFilter));
    }
    if (!isPersonal && currentTeamFilter !== 'all') {
      filtered = filtered.filter(p => String(p.teamId || '') === String(currentTeamFilter));
    }

    // Filter by search text
    if (searchQuery.trim()) {
      const q = searchQuery.toLowerCase().trim();
      filtered = filtered.filter(p => {
        const name = (p.name || '').toLowerCase();
        const desc = (p.description || '').toLowerCase();
        const team = isPersonal ? '' : (p.team || '').toLowerCase();
        return name.includes(q) || desc.includes(q) || (team && team.includes(q));
      });
    }

    if (filtered.length === 0) {
      container.innerHTML = '';
      container.classList.add('d-none');
      if (emptyState) emptyState.classList.remove('d-none');
      return;
    }

    container.classList.remove('d-none');
    if (emptyState) emptyState.classList.add('d-none');

    container.innerHTML = filtered.map(p => {
      const statCls = 'status-' + (p.status || 'ACTIVE').toLowerCase();
      const healthCls = 'health-' + (p.health || 'ON_TRACK').toLowerCase();
      const statDot = p.statusDotColor || 'green';
      const healthDot = p.healthDotColor || 'green';

      const avatarsHtml = (p.avatars || []).map(av => `
        <span class="avatar-circle" title="${isPersonal ? escapeHtml(av) : 'Team Member ' + escapeHtml(av)}">${escapeHtml(av)}</span>
      `).join('');

      const overflowHtml = p.avatarOverflow ? `
        <span class="avatar-circle avatar-overflow">${escapeHtml(p.avatarOverflow)}</span>
      ` : '';

      return `
        <article class="project-card" data-project-id="${p.id || ''}" tabindex="0">
          <div class="card-top-header">
            <div class="card-badges-left">
              <span class="card-project-num">${escapeHtml(p.indexNum || '02')}</span>
              <span class="card-status-pill ${statCls}">
                <span class="stat-dot dot-${statDot}"></span>
                <span>${escapeHtml(p.statusLabel || p.status || 'ACTIVE')}</span>
              </span>
              <span class="card-health-pill ${healthCls}">
                <span class="stat-dot dot-${healthDot}"></span>
                <span>${escapeHtml(p.healthLabel || 'ON TRACK')}</span>
              </span>
            </div>
            <button class="card-menu-btn" title="Options" aria-label="Card options">•••</button>
          </div>

          <div class="card-body-content">
            <h3 class="card-title">${escapeHtml(p.name)}</h3>
            <p class="card-desc">${escapeHtml(p.description || '')}</p>
            ${(!isPersonal && (p.team || p.departmentName)) ? `
            <div class="project-card-dept-team-row" style="display:flex;gap:0.35rem;flex-wrap:wrap;margin-top:0.45rem;">
              ${p.team ? `<span class="card-status-pill" style="background:#FAF8F5;border:1px solid #E5DFD3;color:#3F3B34;">${escapeHtml(p.team)}</span>` : ''}
              ${p.departmentName ? `<span class="card-status-pill" style="background:#FAF8F5;border:1px solid #E5DFD3;color:#5C574F;">${escapeHtml(p.departmentName)}</span>` : ''}
            </div>` : ''}
          </div>

          <div class="card-footer-meta">
            <div class="card-meta-indicators">
              <span class="card-milestones-meta">
                <svg width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
                  <line x1="8" y1="6" x2="21" y2="6"></line>
                  <line x1="8" y1="12" x2="21" y2="12"></line>
                  <line x1="8" y1="18" x2="21" y2="18"></line>
                  <line x1="3" y1="6" x2="3.01" y2="6"></line>
                  <line x1="3" y1="12" x2="3.01" y2="12"></line>
                  <line x1="3" y1="18" x2="3.01" y2="18"></line>
                </svg>
                <span>${escapeHtml(p.milestonesLabel || '3/5 milestones')}</span>
              </span>

              <span class="card-meta-divider" aria-hidden="true"></span>

              <span class="card-due-meta">
                <svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
                  <rect x="3" y="4" width="18" height="18" rx="2" ry="2"></rect>
                  <line x1="16" y1="2" x2="16" y2="6"></line>
                  <line x1="8" y1="2" x2="8" y2="6"></line>
                  <line x1="3" y1="10" x2="21" y2="10"></line>
                </svg>
                <span>${escapeHtml(p.dueDate || 'Due soon')}</span>
              </span>
            </div>

            <div class="card-avatar-wrap">
              <span class="card-meta-divider" aria-hidden="true"></span>
              <div class="card-avatar-stack">
                ${avatarsHtml}
                ${overflowHtml}
              </div>
            </div>
          </div>
        </article>
      `;
    }).join('');
  }

  /**
   * Wire Toolbar Filter Chips, Search, and View Toggles
   */
  function bindToolbarEvents() {
    // Filter chips
    const chipBtns = document.querySelectorAll('.filter-chip');
    chipBtns.forEach(btn => {
      btn.addEventListener('click', () => {
        chipBtns.forEach(b => b.classList.remove('active'));
        btn.classList.add('active');
        currentFilter = btn.getAttribute('data-filter') || 'all';
        renderProjectsCollection();
      });
    });

    // Search Toggle & Input
    const searchWrap = document.querySelector('.toolbar-search-wrap');
    const searchBtn = document.getElementById('btn-toggle-search');
    const searchInput = document.getElementById('projects-search-input');

    if (searchBtn && searchWrap && searchInput) {
      searchBtn.addEventListener('click', () => {
        searchWrap.classList.toggle('active');
        if (searchWrap.classList.contains('active')) {
          searchInput.focus();
        }
      });

      searchInput.addEventListener('input', (e) => {
        searchQuery = e.target.value;
        renderProjectsCollection();
      });
    }

    // Grid vs List View Toggles
    const btnGrid = document.getElementById('btn-view-grid');
    const btnList = document.getElementById('btn-view-list');
    const collectionArea = document.getElementById('projects-cards-container');

    if (btnGrid && btnList && collectionArea) {
      btnGrid.addEventListener('click', () => {
        btnGrid.classList.add('active');
        btnGrid.setAttribute('aria-checked', 'true');
        btnList.classList.remove('active');
        btnList.setAttribute('aria-checked', 'false');
        collectionArea.className = 'projects-collection-area view-mode-grid';
        currentViewMode = 'grid';
      });

      btnList.addEventListener('click', () => {
        btnList.classList.add('active');
        btnList.setAttribute('aria-checked', 'true');
        btnGrid.classList.remove('active');
        btnGrid.setAttribute('aria-checked', 'false');
        collectionArea.className = 'projects-collection-area view-mode-list';
        currentViewMode = 'list';
      });
    }

    // Clear filters button
    const clearBtn = document.getElementById('btn-clear-filters');
    if (clearBtn) {
      clearBtn.addEventListener('click', () => {
        currentFilter = 'all';
        currentDeptFilter = 'all';
        currentTeamFilter = 'all';
        searchQuery = '';
        if (searchInput) searchInput.value = '';
        if (searchWrap) searchWrap.classList.remove('active');
        const deptF = document.getElementById('filter-project-dept');
        const teamF = document.getElementById('filter-project-team');
        if (deptF) deptF.value = 'all';
        if (teamF) teamF.value = 'all';
        chipBtns.forEach(b => {
          if (b.getAttribute('data-filter') === 'all') b.classList.add('active');
          else b.classList.remove('active');
        });
        renderProjectsCollection();
      });
    }

    const deptFilterEl = document.getElementById('filter-project-dept');
    const teamFilterEl = document.getElementById('filter-project-team');
    if (deptFilterEl) {
      deptFilterEl.addEventListener('change', (e) => {
        currentDeptFilter = e.target.value || 'all';
        renderProjectsCollection();
      });
    }
    if (teamFilterEl) {
      teamFilterEl.addEventListener('change', (e) => {
        currentTeamFilter = e.target.value || 'all';
        renderProjectsCollection();
      });
    }

    // Filter popover trigger
    const filterBtn = document.getElementById('btn-open-filter-modal');
    if (filterBtn) {
      filterBtn.addEventListener('click', () => {
        const nextFilter = (currentFilter === 'all' ? 'active' : 'all');
        const targetBtn = document.querySelector(`.filter-chip[data-filter="${nextFilter}"]`);
        if (targetBtn) targetBtn.click();
      });
    }
  }

  let cachedOptions = null;

  async function loadProjectOptions() {
    try {
      const res = await Api.get('/api/projects/options');
      if (res) {
        cachedOptions = res;
        populateOwnerSelect(res.owners);
        populateModalDeptAndTeam(res);
      }
    } catch (err) {
      console.warn('Could not load project options:', err);
    }
  }

  function populateModalDeptAndTeam(options) {
    const deptSel = document.getElementById('select-project-dept');
    const teamSel = document.getElementById('select-project-team');
    if (!deptSel || !teamSel || !options) return;
    const depts = options.departments || [];
    const teams = options.teams || [];
    deptSel.innerHTML = '<option value="">None (Optional)</option>' +
      depts.map(d => `<option value="${escapeHtml(d.id)}">${escapeHtml(d.name)}</option>`).join('');
    const refreshTeams = () => {
      const did = deptSel.value;
      const list = did ? teams.filter(t => String(t.departmentId || '') === String(did)) : teams;
      teamSel.innerHTML = '<option value="">None (Optional)</option>' +
        list.map(t => `<option value="${escapeHtml(t.id)}">${escapeHtml(t.name)}</option>`).join('');
    };
    deptSel.onchange = refreshTeams;
    refreshTeams();
  }

  function populateOwnerSelect(owners) {
    const ownerSelect = document.getElementById('select-project-owner');
    if (!ownerSelect) return;
    const isPersonal = isPersonalWorkspace();
    ownerSelect.innerHTML = isPersonal ? '' : '<option value="">Unassigned (No Lead Assigned)</option>';
    if (owners && owners.length > 0) {
      owners.forEach(o => {
        const opt = document.createElement('option');
        opt.value = o.id;
        opt.textContent = isPersonal ? `${o.name}` : `${o.name} (${o.role || 'Member'})`;
        ownerSelect.appendChild(opt);
      });
    }
  }

  /**
   * Wire Project Creation Modal
   */
  function bindProjectModal() {
    const modal = document.getElementById('project-create-modal');
    const closeBtn = document.getElementById('btn-close-project-modal');
    const cancelBtn = document.getElementById('btn-cancel-project-modal');
    const form = document.getElementById('form-create-project');
    const newProjectBtn = document.getElementById('btn-open-create-project');

    const openModal = () => {
      if (window.UniversalCreate) {
        window.UniversalCreate.open('PROJECT');
        return;
      }
      if (modal) {
        modal.classList.remove('d-none');
        const isPersonal = isPersonalWorkspace();
        const deptTeamRow = document.getElementById('projects-modal-dept-team-row');
        const ownerGroup = document.getElementById('projects-modal-owner-group');
        if (deptTeamRow) deptTeamRow.style.display = isPersonal ? 'none' : '';
        if (ownerGroup) ownerGroup.style.display = isPersonal ? 'none' : '';
        if (isPersonal) {
          const deptEl = document.getElementById('select-project-dept');
          const teamEl = document.getElementById('select-project-team');
          const ownerEl = document.getElementById('select-project-owner');
          if (deptEl) deptEl.value = '';
          if (teamEl) teamEl.value = '';
          if (ownerEl) ownerEl.value = '';
        }
        loadProjectOptions();
        const nameInput = document.getElementById('input-project-name');
        if (nameInput) nameInput.focus();
      }
    };

    window.openProjectModal = openModal;

    if (newProjectBtn) {
      newProjectBtn.addEventListener('click', (e) => {
        e.preventDefault();
        openModal();
      });
    }

    const closeModal = () => {
      if (modal) modal.classList.add('d-none');
      if (form) form.reset();
    };

    if (closeBtn) closeBtn.addEventListener('click', closeModal);
    if (cancelBtn) cancelBtn.addEventListener('click', closeModal);

    if (modal) {
      modal.addEventListener('click', (e) => {
        if (e.target === modal) closeModal();
      });
    }

    // Listen to navbar "+ New Project" click if present in modular navbar fragment
    document.addEventListener('click', (e) => {
      const projAction = e.target.closest('#create-action-project');
      if (projAction) {
        e.preventDefault();
        openModal();
      }
    });

    if (form) {
      form.addEventListener('submit', async (e) => {
        e.preventDefault();
        const name = (document.getElementById('input-project-name') || {}).value || '';
        const desc = (document.getElementById('input-project-desc') || {}).value || '';
        const deptId = (document.getElementById('select-project-dept') || {}).value || null;
        const teamId = (document.getElementById('select-project-team') || {}).value || null;
        const ownerId = (document.getElementById('select-project-owner') || {}).value || null;
        const projectType = (document.getElementById('select-project-type') || {}).value || 'General';
        const status = (document.getElementById('select-project-status') || {}).value || 'ACTIVE';
        const priority = (document.getElementById('select-project-priority') || {}).value || 'MEDIUM';
        const health = (document.getElementById('select-project-health') || {}).value || 'ON_TRACK';
        const dueDate = (document.getElementById('input-project-due') || {}).value || null;

        if (!name.trim() || !desc.trim()) {
          alert('Project name and description are required.');
          return;
        }

        const submitBtn = document.getElementById('btn-submit-project');
        if (submitBtn) {
          submitBtn.disabled = true;
          submitBtn.textContent = 'Creating...';
        }

        try {
          const isPersonal = isPersonalWorkspace();
          const payload = {
            name: name.trim(),
            description: desc.trim(),
            departmentId: isPersonal ? null : (deptId || null),
            teamId: isPersonal ? null : (teamId || null),
            teamLeadId: isPersonal ? null : (ownerId || null),
            ownerId: isPersonal ? null : (ownerId || null),
            visibilityScope: 'TEAM_RESTRICTED',
            projectType,
            status,
            priority,
            health,
            dueDate: dueDate || null
          };

          await Api.post('/api/projects', payload);
          closeModal();
          await fetchAndRenderProjectData();
        } catch (err) {
          console.error('Failed to create project:', err);
          alert('Could not create project: ' + (err.message || 'Please check your inputs and try again.'));
        } finally {
          if (submitBtn) {
            submitBtn.disabled = false;
            submitBtn.textContent = 'Create Project';
          }
        }
      });
    }
  }

  window.loadProjects = fetchAndRenderProjectData;
  window.addEventListener('brick:projectCreated', () => {
    fetchAndRenderProjectData();
  });

  async function fetchAndRenderProjectData() {
    try {
      const res = await fetch('/api/projects/data');
      if (res.ok) {
        currentProjectData = await res.json();
      } else {
        throw new Error(`HTTP ${res.status}`);
      }
    } catch (err) {
      console.warn('Could not load from /api/projects/data:', err);
      currentProjectData = {
        workspaceBreadcrumb: 'YOUR WORKSPACE / 02',
        currentDateLabel: '',
        totalProjects: 0,
        activeCount: 0,
        atRiskCount: 0,
        dueSoonCount: 0,
        featuredProject: null,
        projects: [],
        decisions: [],
        projectAttention: [],
        upcomingMilestones: []
      };
    }

    if (currentProjectData) {
      populateScopeFilters(currentProjectData.projects || []);
      renderStats(currentProjectData);
      renderFeaturedCard(currentProjectData.featuredProject);
      updateFilterCounts(currentProjectData.projects);
      renderProjectsCollection();
      renderRightRail(currentProjectData.decisionsRequired || currentProjectData.decisions, currentProjectData.projectAttention, currentProjectData.upcomingMilestones);
    }
  }

  function populateScopeFilters(projects) {
    const deptFilterEl = document.getElementById('filter-project-dept');
    const teamFilterEl = document.getElementById('filter-project-team');
    const isPersonal = isPersonalWorkspace();
    if (isPersonal) {
      currentDeptFilter = 'all';
      currentTeamFilter = 'all';
      if (deptFilterEl) deptFilterEl.style.display = 'none';
      if (teamFilterEl) teamFilterEl.style.display = 'none';
      return;
    }
    if (deptFilterEl) {
      deptFilterEl.style.display = '';
      const seenDept = new Map();
      projects.forEach(p => { if (p.departmentId) seenDept.set(p.departmentId, p.departmentName || 'Department'); });
      deptFilterEl.innerHTML = '<option value="all">All Departments</option>' +
        Array.from(seenDept.entries()).map(([id, name]) => `<option value="${escapeHtml(id)}">${escapeHtml(name)}</option>`).join('');
      deptFilterEl.value = currentDeptFilter;
    }
    if (teamFilterEl) {
      teamFilterEl.style.display = '';
      const seenTeam = new Map();
      projects.forEach(p => { if (p.teamId) seenTeam.set(p.teamId, p.team || 'Team'); });
      teamFilterEl.innerHTML = '<option value="all">All Teams</option>' +
        Array.from(seenTeam.entries()).map(([id, name]) => `<option value="${escapeHtml(id)}">${escapeHtml(name)}</option>`).join('');
      teamFilterEl.value = currentTeamFilter;
    }
  }

  /**
   * Initialize Page & Mount Fragments
   */
  async function init() {
    // 1. Session verification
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
    }
    if (!currentUser) {
      if (window.Api && typeof window.Api.redirectToLogin === 'function') {
        window.Api.redirectToLogin();
      }
      return;
    }

    // 2. Mount Sidebar and Navbar fragments from /fragments/
    await Promise.all([
      loadFragment('/fragments/sidebar/sidebar.html?v=23', 'sidebar-mount'),
      loadFragment('/fragments/navbar/navbar.html', 'navbar-mount')
    ]);

    // 3. Initialize Fragment behaviors
    if (window.Sidebar && typeof Sidebar.init === 'function') {
      Sidebar.init(currentUser);
    }
    if (window.Navbar && typeof Navbar.init === 'function') {
      Navbar.init(currentUser);
    }

    // Ensure #nav-projects is highlighted with active class in sidebar
    const navProjects = document.getElementById('nav-projects');
    const navToday = document.getElementById('nav-today');
    if (navProjects) navProjects.classList.add('active');
    if (navToday) navToday.classList.remove('active');

    // 4. Start dynamic live date clock
    updateLiveDateHeader();
    setInterval(updateLiveDateHeader, 60000);

    // 5. Fetch & Populate Projects Dashboard Data from backend
    await fetchAndRenderProjectData();

    // 7. Bind Interactive Events
    bindToolbarEvents();
    bindProjectModal();

    // 8. Open featured project button
    const openFeaturedBtn = document.getElementById('btn-open-featured');
    if (openFeaturedBtn) {
      openFeaturedBtn.addEventListener('click', () => {
        const firstCard = document.querySelector('.project-card[data-project-id]');
        const targetId = openFeaturedBtn.getAttribute('data-project-id') || firstCard?.getAttribute('data-project-id');
        if (targetId) {
          window.location.href = `/pages/projects/project-tabs/project-detail/project-detail.html?id=${encodeURIComponent(targetId)}`;
        } else {
          window.location.href = '/pages/projects/project-tabs/create-project/create-project.html';
        }
      });
    }

    // Delegate project cards click
    const cardsContainer = document.getElementById('projects-cards-container');
    if (cardsContainer) {
      cardsContainer.addEventListener('click', (e) => {
        const card = e.target.closest('.project-card');
        const menuBtn = e.target.closest('.card-menu-btn');
        if (card && !menuBtn) {
          const pid = card.getAttribute('data-project-id');
          if (pid) {
            window.location.href = `/pages/projects/project-tabs/project-detail/project-detail.html?id=${encodeURIComponent(pid)}`;
          }
        }
      });
    }

    // 9. Review decision buttons (delegated so dynamically rendered cards work)
    document.addEventListener('click', (e) => {
      const btn = e.target.closest('.btn-review-decision');
      if (!btn) return;
      e.stopPropagation();
      const targetUrl = btn.getAttribute('data-url');
      if (targetUrl && targetUrl.startsWith('/') && !targetUrl.startsWith('//')) {
        window.location.href = targetUrl;
      }
    });
  }

  // Run on DOM ready
  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', init);
  } else {
    init();
  }
})();
