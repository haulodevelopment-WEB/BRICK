/**
 * Brick — Project Details & Tab Host Controller (project.js)
 * Path: pages/project/project.js
 *
 * Responsibilities:
 * 1. Mounts modular Sidebar and Navbar fragments from /fragments/
 * 2. Reads project ID and route parameters from URL (?id=... & tab=...)
 * 3. Manages Project Tab System (Overview, Tasks, Documents, Activity)
 * 4. Mounts the Project Overview component from project-overview/
 * 5. Handles responsive layout, status dropdowns, and tab state transitions
 */

(function (window) {
  'use strict';

  let currentProjectId = 'featured-01';
  let currentActiveTab = 'overview';
  let currentUser = null;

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

  /**
   * Parse Query String parameters
   */
  function getUrlParam(name) {
    const params = new URLSearchParams(window.location.search);
    return params.get(name);
  }

  /**
   * Tab Navigation System
   */
  const ProjectTabController = {
    tabs: ['overview', 'tasks', 'documents', 'activity', 'daily-updates', 'access'],

    init(initialTab) {
      this.bindTabButtons();
      const tabToActivate = this.tabs.includes(initialTab) ? initialTab : 'overview';
      this.switchTab(tabToActivate, {}, false);
    },

    bindTabButtons() {
      const buttons = document.querySelectorAll('.project-tab-btn');
      buttons.forEach(btn => {
        btn.addEventListener('click', (e) => {
          e.preventDefault();
          const targetTab = btn.getAttribute('data-tab');
          if (targetTab) {
            this.switchTab(targetTab);
          }
        });
      });
    },

    switchTab(tabName, options = {}, updateHistory = true) {
      if (!this.tabs.includes(tabName)) tabName = 'overview';
      currentActiveTab = tabName;

      // Update Tab Button States
      document.querySelectorAll('.project-tab-btn').forEach(btn => {
        const isTarget = btn.getAttribute('data-tab') === tabName;
        btn.classList.toggle('active', isTarget);
        if (isTarget) {
          btn.setAttribute('aria-current', 'page');
        } else {
          btn.removeAttribute('aria-current');
        }
      });

      // Update Tab Pane Visibility
      document.querySelectorAll('.tab-view-pane').forEach(pane => {
        pane.classList.remove('active');
      });

      const activePane = document.getElementById(`pane-${tabName}`);
      if (activePane) {
        activePane.classList.add('active');
      }

      // Toggle right rail and tasks-mode layout for overview tab vs sub-tabs
      const rightRail = document.getElementById('project-right-rail');
      const drawerRail = document.getElementById('project-tasks-drawer-rail');
      const activityRail = document.getElementById('project-activity-rail');
      const contentSplit = document.querySelector('.project-content-split');
      const contentContainer = document.querySelector('.project-content-container');
      const titleDisplay = document.getElementById('project-title-display');

      if (rightRail) {
        rightRail.style.display = (tabName === 'overview') ? 'flex' : 'none';
      }
      if (drawerRail) {
        drawerRail.style.display = (tabName === 'tasks') ? 'flex' : 'none';
      }
      if (activityRail) {
        activityRail.style.display = (tabName === 'activity') ? 'flex' : 'none';
      }
      if (contentSplit) {
        contentSplit.classList.toggle('full-width', tabName === 'documents' || tabName === 'daily-updates' || tabName === 'access');
      }
      if (contentContainer) {
        contentContainer.classList.toggle('tab-tasks-mode', tabName === 'tasks');
        contentContainer.classList.toggle('tab-documents-mode', tabName === 'documents');
        contentContainer.classList.toggle('tab-activity-mode', tabName === 'activity');
        contentContainer.classList.toggle('tab-daily-updates-mode', tabName === 'daily-updates');
        contentContainer.classList.toggle('tab-access-mode', tabName === 'access');
        if (tabName !== 'tasks') {
          contentContainer.classList.remove('drawer-active');
        }
      }
      if (titleDisplay) {
        const safeEsc = s => String(s ?? '').replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
        const baseTitle = titleDisplay.dataset.projectTitle || titleDisplay.textContent.replace(/Active$/i, '').trim() || 'project.';
        titleDisplay.dataset.projectTitle = baseTitle;
        const statusText = titleDisplay.dataset.projectStatus || 'Active';
        if (tabName === 'documents' || tabName === 'activity' || tabName === 'tasks' || tabName === 'daily-updates' || tabName === 'access') {
          titleDisplay.innerHTML = `${safeEsc(baseTitle)} <span class="title-inline-status"><span class="project-status-dot"></span><span class="title-status-text">${safeEsc(statusText)}</span></span>`;
        } else {
          titleDisplay.textContent = baseTitle;
        }
      }

      // Update URL without full refresh
      if (updateHistory) {
        const url = new URL(window.location.href);
        url.searchParams.set('tab', tabName);
        window.history.replaceState({}, '', url.toString());
      }

      // Render Active Tab Content
      if (tabName === 'overview') {
        const mount = document.getElementById('project-overview-mount');
        if (mount && window.ProjectOverview) {
          window.ProjectOverview.mount(mount, currentProjectId);
        }
      } else if (tabName === 'tasks') {
        const mount = document.getElementById('project-tasks-mount');
        if (mount && window.ProjectTasks) {
          window.ProjectTasks.mount(mount, currentProjectId, options);
        } else {
          this.renderTasksTab(options);
        }
      } else if (tabName === 'documents') {
        const mount = document.getElementById('project-documents-mount');
        if (mount && window.ProjectDocuments) {
          window.ProjectDocuments.mount(mount, currentProjectId, options);
        } else {
          this.renderDocumentsTab(options);
        }
      } else if (tabName === 'activity') {
        const mount = document.getElementById('project-activity-mount');
        if (mount && window.ProjectActivity) {
          window.ProjectActivity.mount(mount, currentProjectId, options);
        } else {
          this.renderActivityTab(options);
        }
      } else if (tabName === 'daily-updates') {
        const mount = document.getElementById('project-daily-updates-mount');
        if (mount && window.ProjectDailyUpdates) {
          window.ProjectDailyUpdates.mount(mount, currentProjectId, options);
        }
      } else if (tabName === 'access') {
        const mount = document.getElementById('project-access-mount');
        if (mount && window.ProjectAccess) {
          window.ProjectAccess.mount(mount, currentProjectId, options);
        }
      }
    },

    renderTasksTab(options) {
      const mount = document.getElementById('project-tasks-mount');
      if (!mount) return;
      mount.innerHTML = '<p style="padding:1rem 0; font-size:0.8125rem; color:#666;">No tasks in this project yet.</p>';
    },

    renderDocumentsTab() {
      const mount = document.getElementById('project-documents-mount');
      if (!mount) return;
      mount.innerHTML = '<p style="padding:1rem 0; font-size:0.8125rem; color:#666;">No documents in this project yet.</p>';
    },

    renderActivityTab(options = {}) {
      const mount = document.getElementById('project-activity-mount');
      if (!mount) return;
      if (window.ProjectActivity) {
        window.ProjectActivity.mount(mount, currentProjectId, options);
        return;
      }
      mount.innerHTML = '<p style="padding:1rem 0; font-size:0.8125rem; color:#666;">No activity recorded for this project yet.</p>';
    }
  };

  // Expose TabController to window for cross-component coordination
  window.ProjectTabController = ProjectTabController;

  const PROJECT_STATUS_LABELS = {
    ACTIVE: 'Active',
    ON_HOLD: 'On Hold',
    COMPLETED: 'Complete',
    CANCELLED: 'Cancelled'
  };

  function getAllowedStatusTransitions(currentStatus) {
    const cur = String(currentStatus || 'ACTIVE').toUpperCase();
    if (cur === 'ACTIVE') {
      return [
        { value: 'ON_HOLD', label: 'On Hold', reasonRequired: true },
        { value: 'COMPLETED', label: 'Complete', reasonRequired: false },
        { value: 'CANCELLED', label: 'Cancelled', reasonRequired: true }
      ];
    }
    if (cur === 'ON_HOLD') {
      return [
        { value: 'ACTIVE', label: 'Resume → Active', reasonRequired: false },
        { value: 'COMPLETED', label: 'Complete', reasonRequired: false },
        { value: 'CANCELLED', label: 'Cancelled', reasonRequired: true }
      ];
    }
    if (cur === 'COMPLETED' || cur === 'CANCELLED') {
      return [
        { value: 'ACTIVE', label: 'Reopen → Active', reasonRequired: true }
      ];
    }
    return [];
  }

  function openStatusChangeModal(currentStatus, projectName) {
    const cur = String(currentStatus || 'ACTIVE').toUpperCase();
    const transitions = getAllowedStatusTransitions(cur);
    if (!transitions.length) return;

    const existing = document.getElementById('brick-project-status-modal');
    if (existing) existing.remove();

    const escHtml = s => String(s ?? '').replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
    const backdrop = document.createElement('div');
    backdrop.id = 'brick-project-status-modal';
    backdrop.style.cssText = 'position:fixed;inset:0;z-index:10050;background:rgba(17,17,17,0.45);backdrop-filter:blur(4px);display:flex;align-items:center;justify-content:center;padding:1rem;';

    const optionsHtml = transitions.map(t => `<option value="${t.value}">${escHtml(t.label)}</option>`).join('');
    backdrop.innerHTML = `
      <div role="dialog" aria-modal="true" style="width:100%;max-width:460px;background:#faf9f6;border:1px solid #e6e4de;border-radius:16px;box-shadow:0 24px 48px rgba(0,0,0,0.18);overflow:hidden;font-family:inherit;">
        <div style="padding:1.25rem 1.4rem 0.9rem;border-bottom:1px solid #eceae3;display:flex;justify-content:space-between;align-items:flex-start;gap:1rem;">
          <div>
            <div style="font-size:0.68rem;font-weight:700;letter-spacing:0.08em;text-transform:uppercase;color:#73716b;margin-bottom:0.2rem;">PROJECT: ${escHtml(projectName || 'Project')}</div>
            <h3 style="margin:0;font-size:1.1rem;font-weight:800;color:#141414;">Change Project Status</h3>
          </div>
          <button type="button" id="ps-modal-close" style="background:none;border:none;font-size:1.25rem;color:#73716b;cursor:pointer;">&times;</button>
        </div>
        <div style="padding:1.1rem 1.4rem;display:flex;flex-direction:column;gap:0.9rem;">
          <div style="display:flex;justify-content:space-between;align-items:center;padding:0.6rem 0.8rem;background:#f4f2ec;border-radius:10px;font-size:0.82rem;">
            <span style="color:#5c5a54;font-weight:600;">Current status</span>
            <strong style="color:#141414;">${escHtml(PROJECT_STATUS_LABELS[cur] || cur)}</strong>
          </div>
          <div>
            <label for="ps-next-status" style="display:block;font-size:0.75rem;font-weight:700;color:#3c3b37;margin-bottom:0.35rem;">New status</label>
            <select id="ps-next-status" style="width:100%;padding:0.6rem 0.75rem;border:1px solid #d6d3cb;border-radius:10px;background:#ffffff;font-family:inherit;font-size:0.875rem;">${optionsHtml}</select>
          </div>
          <div>
            <label for="ps-reason-input" id="ps-reason-label" style="display:block;font-size:0.75rem;font-weight:700;color:#3c3b37;margin-bottom:0.35rem;">Reason for change</label>
            <textarea id="ps-reason-input" rows="3" placeholder="Provide context for this status transition..." style="width:100%;box-sizing:border-box;padding:0.65rem 0.8rem;border:1px solid #d6d3cb;border-radius:10px;background:#ffffff;font-family:inherit;font-size:0.875rem;resize:vertical;"></textarea>
            <div id="ps-modal-error" style="display:none;margin-top:0.35rem;font-size:0.78rem;color:#b91c1c;font-weight:600;"></div>
          </div>
        </div>
        <div style="padding:0.9rem 1.4rem 1.2rem;display:flex;justify-content:flex-end;gap:0.6rem;border-top:1px solid #eceae3;background:#f4f2ec;">
          <button type="button" id="ps-modal-cancel" style="padding:0.55rem 1rem;border:1px solid #d6d3cb;border-radius:999px;background:#ffffff;color:#141414;font-size:0.82rem;font-weight:600;cursor:pointer;">Cancel</button>
          <button type="button" id="ps-modal-confirm" style="padding:0.55rem 1.15rem;border:none;border-radius:999px;background:#141414;color:#ffffff;font-size:0.82rem;font-weight:600;cursor:pointer;">Confirm Change</button>
        </div>
      </div>
    `;
    document.body.appendChild(backdrop);

    const selectEl = backdrop.querySelector('#ps-next-status');
    const reasonLabel = backdrop.querySelector('#ps-reason-label');
    const reasonInput = backdrop.querySelector('#ps-reason-input');
    const errEl = backdrop.querySelector('#ps-modal-error');
    const confirmBtn = backdrop.querySelector('#ps-modal-confirm');

    const syncRequirement = () => {
      const chosen = transitions.find(t => t.value === selectEl.value) || transitions[0];
      reasonLabel.innerHTML = chosen.reasonRequired
        ? 'Reason for change <span style="color:#b91c1c;">*</span>'
        : 'Completion note <span style="color:#73716b;font-weight:400;">(optional)</span>';
    };
    syncRequirement();
    selectEl.addEventListener('change', syncRequirement);

    const close = () => backdrop.remove();
    backdrop.addEventListener('click', (e) => { if (e.target === backdrop) close(); });
    backdrop.querySelector('#ps-modal-close').addEventListener('click', close);
    backdrop.querySelector('#ps-modal-cancel').addEventListener('click', close);

    confirmBtn.addEventListener('click', async () => {
      const nextStatus = selectEl.value;
      const chosen = transitions.find(t => t.value === nextStatus);
      const reason = (reasonInput.value || '').trim();
      if (chosen?.reasonRequired && !reason) {
        errEl.textContent = 'A reason is required for this status change.';
        errEl.style.display = 'block';
        reasonInput.focus();
        return;
      }
      confirmBtn.disabled = true;
      confirmBtn.textContent = 'Updating...';
      try {
        const res = await fetch(`/api/projects/${encodeURIComponent(currentProjectId)}/status`, {
          method: 'PATCH',
          credentials: 'same-origin',
          headers: window.Api?.csrfHeaders ? window.Api.csrfHeaders({ 'Content-Type': 'application/json' }) : { 'Content-Type': 'application/json' },
          body: JSON.stringify({ status: nextStatus, reason })
        });
        if (!res.ok) {
          const err = await res.json().catch(() => ({}));
          throw new Error(err.message || 'Could not update project status');
        }
        const updated = await res.json();
        const persistedStatus = updated.status || nextStatus;
        const displayLabel = updated.statusLabel || PROJECT_STATUS_LABELS[persistedStatus] || persistedStatus;
        const label = document.getElementById('project-status-label');
        if (label) label.textContent = displayLabel;
        const titleDisplay = document.getElementById('project-title-display');
        if (titleDisplay) {
          titleDisplay.dataset.projectStatus = persistedStatus;
          const statusTextEl = titleDisplay.querySelector('.title-status-text');
          if (statusTextEl) statusTextEl.textContent = displayLabel;
        }
        close();
      } catch (err) {
        errEl.textContent = err.message || 'Could not update project status';
        errEl.style.display = 'block';
        confirmBtn.disabled = false;
        confirmBtn.textContent = 'Confirm Change';
      }
    });
  }

  /**
   * Bind Header Status and Options Events
   */
  function bindHeaderEvents() {
    const statusBtn = document.getElementById('project-status-btn');
    if (statusBtn) {
      statusBtn.addEventListener('click', () => {
        if (!currentProjectId) return;
        const titleDisplay = document.getElementById('project-title-display');
        const label = document.getElementById('project-status-label');
        const currentRaw = (titleDisplay?.dataset.projectStatus || label?.textContent || 'ACTIVE').trim().toUpperCase().replace(/\s+/g, '_');
        const normalized = currentRaw === 'COMPLETE' ? 'COMPLETED' : currentRaw;
        openStatusChangeModal(normalized, titleDisplay?.dataset.projectTitle || 'Project');
      });
    }

    const moreBtn = document.getElementById('btn-project-more');
    if (moreBtn) {
      moreBtn.addEventListener('click', () => {
        if (window.ProjectActivity && typeof window.ProjectActivity.exportFeed === 'function') {
          window.ProjectActivity.exportFeed('pdf');
        } else {
          window.location.href = `/pages/projects/projects.html`;
        }
      });
    }

    const editDeadlineBtn = document.getElementById('btn-edit-deadline-inline');
    if (editDeadlineBtn) {
      editDeadlineBtn.addEventListener('click', () => openDeadlineEditModal());
    }
  }

  let _latestProjectHeader = null;

  window.updateProjectDetailHeader = function (hdr) {
    if (!hdr) return;
    _latestProjectHeader = hdr;

    const titleDisplay = document.getElementById('project-title-display');
    if (titleDisplay && hdr.projectName) {
      titleDisplay.dataset.projectTitle = hdr.projectName;
      titleDisplay.dataset.projectStatus = hdr.projectStatus || 'ACTIVE';
      if (currentActiveTab === 'documents' || currentActiveTab === 'activity' || currentActiveTab === 'tasks' || currentActiveTab === 'daily-updates' || currentActiveTab === 'access') {
        const esc = s => String(s ?? '').replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
        titleDisplay.innerHTML = `${esc(hdr.projectName)} <span class="title-inline-status"><span class="project-status-dot"></span><span class="title-status-text">${esc(hdr.projectStatus || 'ACTIVE')}</span></span>`;
      } else {
        titleDisplay.textContent = hdr.projectName;
      }
      document.title = `brick — ${hdr.projectName.toLowerCase()}.`;
    }

    const breadcrumb = document.getElementById('project-breadcrumb');
    if (breadcrumb && hdr.projectName) {
      breadcrumb.textContent = `PROJECTS / ${hdr.projectName.toUpperCase()}`;
    }

    const statusLabel = document.getElementById('project-status-label');
    if (statusLabel && hdr.projectStatus) statusLabel.textContent = hdr.projectStatus;

    const ownerEl = document.getElementById('meta-owner-val');
    if (ownerEl) {
      ownerEl.textContent = hdr.projectLeadName || 'Unassigned';
    }

    const dueEl = document.getElementById('meta-due-val');
    if (dueEl) {
      let dueTxt = hdr.dueDateFormatted || 'No deadline';
      if (hdr.daysRemaining != null) {
        if (hdr.daysRemaining < 0) dueTxt += ` (${Math.abs(hdr.daysRemaining)}d overdue)`;
        else if (hdr.daysRemaining === 0) dueTxt += ' (Due today)';
        else dueTxt += ` (${hdr.daysRemaining}d left)`;
      }
      dueEl.textContent = dueTxt;
    }

    const typeEl = document.getElementById('meta-type-val');
    if (typeEl) {
      typeEl.textContent = `${hdr.departmentName || 'General'} · ${hdr.teamName || 'Cross-functional'}`;
    }

    const healthEl = document.getElementById('meta-health-val');
    if (healthEl) {
      const h = String(hdr.health || 'ON_TRACK').replace(/_/g, ' ');
      healthEl.innerHTML = `<span class="health-val-dot"></span><span>${hdr.progress ?? 0}% · ${h}</span>`;
    }

    const inlineWrap = document.getElementById('project-meta-inline');
    if (inlineWrap) {
      inlineWrap.style.display = 'flex';
      const setTxt = (id, v) => { const e = document.getElementById(id); if (e) e.textContent = v; };
      setTxt('meta-inline-dept', hdr.departmentName || 'General');
      setTxt('meta-inline-team', hdr.teamName || 'Assigned Team');
      setTxt('meta-inline-deadline', `Deadline: ${hdr.dueDateFormatted || 'Unscheduled'}`);
      setTxt('meta-inline-progress', `${hdr.progress ?? 0}% tasks completed`);
      const editBtn = document.getElementById('btn-edit-deadline-inline');
      if (editBtn) {
        editBtn.style.display = (hdr.canEditDeadline && !hdr.archived) ? 'inline-flex' : 'none';
      }
    }
  };

  async function openDeadlineEditModal() {
    if (!currentProjectId) return;
    let modal = document.getElementById('brick-deadline-modal');
    if (!modal) {
      modal = document.createElement('div');
      modal.id = 'brick-deadline-modal';
      modal.className = 'activity-detail-modal-backdrop';
      modal.innerHTML = `
        <div class="activity-detail-modal-card" role="dialog" aria-label="Update Project Deadline" style="max-width:440px;">
          <div class="activity-modal-head">
            <div>
              <span class="activity-section-tag">PROJECT DEADLINE</span>
              <h3 class="activity-modal-title">Update approved deadline</h3>
            </div>
            <button type="button" class="activity-modal-close" id="dl-modal-close" aria-label="Close">&times;</button>
          </div>
          <form id="dl-modal-form" class="activity-modal-body" style="display:flex;flex-direction:column;gap:0.85rem;">
            <label style="display:flex;flex-direction:column;gap:0.35rem;font-size:0.78rem;font-weight:700;">
              <span>New Deadline</span>
              <input type="date" id="dl-modal-date" required style="padding:0.5rem 0.65rem;border:1px solid var(--dash-border);border-radius:8px;font-family:inherit;">
            </label>
            <label style="display:flex;flex-direction:column;gap:0.35rem;font-size:0.78rem;font-weight:700;">
              <span>Reason for change (recorded in Activity Journal)</span>
              <textarea id="dl-modal-reason" rows="3" placeholder="e.g. Security audit sign-off extended by 2 days" style="padding:0.5rem 0.65rem;border:1px solid var(--dash-border);border-radius:8px;font-family:inherit;"></textarea>
            </label>
            <div style="display:flex;justify-content:flex-end;gap:0.5rem;padding-top:0.25rem;">
              <button type="button" class="btn-reset-filters" id="dl-modal-cancel">Cancel</button>
              <button type="submit" class="btn-jump-apply" id="dl-modal-save">Save Deadline</button>
            </div>
          </form>
        </div>`;
      document.body.appendChild(modal);
    }
    const dateInput = document.getElementById('dl-modal-date');
    const reasonInput = document.getElementById('dl-modal-reason');
    if (dateInput && _latestProjectHeader?.dueDate) {
      dateInput.value = _latestProjectHeader.dueDate;
    }
    if (reasonInput) reasonInput.value = '';
    modal.style.display = 'flex';

    const closeModal = () => { modal.style.display = 'none'; };
    document.getElementById('dl-modal-close').onclick = closeModal;
    document.getElementById('dl-modal-cancel').onclick = closeModal;

    document.getElementById('dl-modal-form').onsubmit = async (e) => {
      e.preventDefault();
      const headers = window.Api ? window.Api.csrfHeaders({ 'Content-Type': 'application/json' }) : { 'Content-Type': 'application/json' };

      const res = await fetch(`/api/projects/${encodeURIComponent(currentProjectId)}/deadline`, {
        method: 'PATCH',
        credentials: 'same-origin',
        headers,
        body: JSON.stringify({ dueDate: dateInput.value, reason: reasonInput.value })
      });
      if (res.ok) {
        closeModal();
        if (window.ProjectActivity && typeof window.ProjectActivity.reload === 'function') {
          await window.ProjectActivity.reload();
        }
      }
    };
  }

  /**
   * Initialize Project Page
   */
  async function init() {
    // 1. Session verification
    if (typeof Auth !== 'undefined' && typeof Auth.checkSession === 'function') {
      try {
        currentUser = await Auth.checkSession();
      } catch (err) {
        console.warn('Session check skipped:', err);
      }
    }

    // 2. Read route parameters & hydrate project metadata
    currentProjectId = getUrlParam('id') || '';
    const initialTab = getUrlParam('tab') || 'overview';

    let effectiveInitialTab = initialTab;
    if (currentProjectId) {
      try {
        const sumRes = await fetch(`/api/projects/${encodeURIComponent(currentProjectId)}`, { credentials: 'same-origin' });
        if (sumRes.status === 403) {
          const paneArea = document.getElementById('project-tab-content-area');
          if (paneArea) {
            paneArea.innerHTML = '<div style="padding:2rem;margin:1rem 0;border-radius:16px;background:#fff;border:1px solid #eae5dc;text-align:center;"><h3>Access Denied</h3><p style="color:#666;">This project belongs to another team and is restricted by BRICK project isolation policy.</p><a href="/pages/projects/projects.html" style="display:inline-block;margin-top:0.5rem;font-weight:700;">Back to your projects &rarr;</a></div>';
          }
          return;
        }
        if (sumRes.ok) {
          const sum = await sumRes.json();
          const titleDisplay = document.getElementById('project-title-display');
          if (titleDisplay && sum?.projectName) {
            titleDisplay.dataset.projectTitle = sum.projectName;
            titleDisplay.dataset.projectStatus = sum.status || 'ACTIVE';
          }
          const isPersonalAcct = String(currentUser?.accountType || document.documentElement.dataset.accountType || '').toUpperCase() === 'PERSONAL';
          if (isPersonalAcct) {
            const accessBtn = document.getElementById('tab-btn-access');
            if (accessBtn) accessBtn.style.display = 'none';
            if (effectiveInitialTab === 'access') {
              effectiveInitialTab = 'overview';
              const paneArea = document.getElementById('project-tab-content-area');
              if (paneArea) {
                const blocked = document.createElement('div');
                blocked.setAttribute('role', 'alert');
                blocked.style.cssText = 'padding:1.25rem 1.5rem;margin-bottom:1rem;border-radius:14px;background:var(--dash-surface-card,#fff);border:1px solid var(--dash-border,#e5e5e0);';
                blocked.innerHTML = '<strong>Personal workspace:</strong> Access &amp; Teams is only available in organization workspaces.';
                paneArea.prepend(blocked);
              }
            }
          }
          if (sum.callerAccessMode === 'LIMITED_TASK_ONLY') {
            ['tab-btn-overview', 'tab-btn-activity', 'tab-btn-daily-updates', 'tab-btn-access'].forEach(tid => {
              const btn = document.getElementById(tid);
              if (btn) btn.style.display = 'none';
            });
            if (effectiveInitialTab !== 'tasks' && effectiveInitialTab !== 'documents') {
              effectiveInitialTab = 'tasks';
            }
          }
        }
        const actRes = await fetch(`/api/projects/${encodeURIComponent(currentProjectId)}/activities?limit=1`, { credentials: 'same-origin' });
        if (actRes.ok) {
          const payload = await actRes.json();
          if (payload?.header) {
            window.updateProjectDetailHeader(payload.header);
          }
        }
      } catch (err) {
        console.warn('Could not load project header metadata:', err);
      }
    }

    // 3. Mount Sidebar and Navbar fragments from /fragments/
    await Promise.all([
      loadFragment('/fragments/sidebar/sidebar.html?v=23', 'sidebar-mount'),
      loadFragment('/fragments/navbar/navbar.html', 'navbar-mount')
    ]);

    // 4. Initialize Fragment behaviors
    if (window.Sidebar && typeof Sidebar.init === 'function') {
      Sidebar.init(currentUser);
    }
    if (window.Navbar && typeof Navbar.init === 'function') {
      Navbar.init(currentUser);
    }

    // Direct fallback for sidebar collapse button
    const collapseBtn = document.getElementById('sidebar-collapse-btn');
    if (collapseBtn && window.Sidebar && typeof window.Sidebar.toggle === 'function') {
      collapseBtn.onclick = (e) => {
        e.preventDefault();
        e.stopPropagation();
        window.Sidebar.toggle();
      };
    }

    // Highlight #nav-projects in sidebar
    const navProjects = document.getElementById('nav-projects');
    const navToday = document.getElementById('nav-today');
    if (navProjects) navProjects.classList.add('active');
    if (navToday) navToday.classList.remove('active');

    // 5. Initialize Tabs and Mount Overview Component
    ProjectTabController.init(effectiveInitialTab);
    bindHeaderEvents();
    initFollowControl();
    loadProjectLinkedNotes();
    loadProjectLinkedChecklists();
  }

  async function loadProjectLinkedNotes() {
    const card = document.getElementById('project-linked-notes-card');
    const list = document.getElementById('project-linked-notes-list');
    const addBtn = document.getElementById('btn-add-project-note');
    if (!card || !list || !currentProjectId || !/^[0-9a-f-]{36}$/i.test(currentProjectId)) return;
    if (addBtn) {
      addBtn.href = `/pages/notes/notes.html?newForProject=${encodeURIComponent(currentProjectId)}`;
    }
    const isPersonal = String(currentUser?.accountType || document.documentElement.dataset.accountType || '').toUpperCase() === 'PERSONAL';
    try {
      const res = await fetch(`/api/notes?projectId=${encodeURIComponent(currentProjectId)}&archived=false`, { credentials: 'same-origin' });
      if (!res.ok) return;
      const json = await res.json();
      const notes = json.data || [];
      if (!isPersonal && notes.length === 0) {
        card.style.display = 'none';
        return;
      }
      card.style.display = 'block';
      if (!notes.length) {
        list.innerHTML = '<div style="font-size:0.82rem;color:var(--dash-text-muted,#666);">No linked notes yet.</div>';
        return;
      }
      const esc = (s) => String(s ?? '').replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
      list.innerHTML = notes.map(n => `
        <a href="/pages/notes/notes.html?id=${encodeURIComponent(n.id)}" style="display:flex;justify-content:space-between;align-items:center;padding:0.55rem 0.75rem;border:1px solid var(--dash-border,#ece9e0);border-radius:10px;text-decoration:none;color:var(--dash-text-primary,#111);">
          <span style="font-weight:700;font-size:0.85rem;">${n.pinned ? '&#128204; ' : ''}${esc(n.title)}</span>
          <span style="font-size:0.72rem;color:var(--dash-text-muted,#666);">${(n.tags || []).slice(0, 2).map(t => '#' + esc(t)).join(' ')}</span>
        </a>
      `).join('');
    } catch (_) {}
  }

  async function loadProjectLinkedChecklists() {
    const card = document.getElementById('project-linked-checklists-card');
    const list = document.getElementById('project-linked-checklists-list');
    const addBtn = document.getElementById('btn-add-project-checklist');
    if (!card || !list || !currentProjectId || !/^[0-9a-f-]{36}$/i.test(currentProjectId)) return;
    if (addBtn) {
      addBtn.href = `/pages/checklists/checklists.html?newForProject=${encodeURIComponent(currentProjectId)}`;
    }
    const isPersonal = String(currentUser?.accountType || document.documentElement.dataset.accountType || '').toUpperCase() === 'PERSONAL';
    try {
      const res = await fetch(`/api/checklists?projectId=${encodeURIComponent(currentProjectId)}&status=ACTIVE`, { credentials: 'same-origin' });
      if (!res.ok) return;
      const json = await res.json();
      const items = json.data || [];
      if (!isPersonal && items.length === 0) {
        card.style.display = 'none';
        return;
      }
      card.style.display = 'block';
      if (!items.length) {
        list.innerHTML = '<div style="font-size:0.82rem;color:var(--dash-text-muted,#666);">No linked checklists yet.</div>';
        return;
      }
      const esc = (s) => String(s ?? '').replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
      list.innerHTML = items.map(c => `
        <a href="/pages/checklists/checklists.html?id=${encodeURIComponent(c.id)}" style="display:flex;justify-content:space-between;align-items:center;padding:0.55rem 0.75rem;border:1px solid var(--dash-border,#ece9e0);border-radius:10px;text-decoration:none;color:var(--dash-text-primary,#111);">
          <span style="font-weight:700;font-size:0.85rem;">${esc(c.title)}</span>
          <span style="font-size:0.72rem;color:var(--dash-text-muted,#666);">${c.completedItems}/${c.totalItems} · ${esc(c.recurrence)}</span>
        </a>
      `).join('');
    } catch (_) {}
  }

  async function initFollowControl() {
    const btn = document.getElementById('btn-project-follow');
    const label = document.getElementById('project-follow-label');
    if (!btn || !label || !currentProjectId || !/^[0-9a-f-]{36}$/i.test(currentProjectId)) return;
    let isFollowing = false;
    try {
      const res = await fetch(`/api/inbox/follows/PROJECT/${currentProjectId}`);
      if (!res.ok) return;
      const data = await res.json();
      isFollowing = Boolean(data.following);
      label.textContent = isFollowing ? 'Following ✓' : 'Follow';
      btn.style.display = 'inline-flex';
      const csrfHeaders = (extra = {}) => {
        return window.Api ? window.Api.csrfHeaders(extra) : { ...extra };
      };
      btn.addEventListener('click', async () => {
        if (isFollowing) {
          const del = await fetch(`/api/inbox/follows/PROJECT/${currentProjectId}`, {
            method: 'DELETE',
            credentials: 'same-origin',
            headers: csrfHeaders()
          });
          if (del.ok) {
            isFollowing = false;
            label.textContent = 'Follow';
          }
        } else {
          const title = document.getElementById('project-title-display')?.textContent?.trim() || 'Project';
          const post = await fetch('/api/inbox/follows', {
            method: 'POST',
            credentials: 'same-origin',
            headers: csrfHeaders({ 'Content-Type': 'application/json' }),
            body: JSON.stringify({ entityType: 'PROJECT', entityId: currentProjectId, entityTitle: title })
          });
          if (post.ok) {
            isFollowing = true;
            label.textContent = 'Following ✓';
          }
        }
      });
    } catch (_) {}
  }

  // Run on DOM ready
  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', init);
  } else {
    init();
  }

})(window);
