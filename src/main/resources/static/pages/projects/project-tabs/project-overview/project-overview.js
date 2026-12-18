/**
 * Brick — Project Overview Tab Component Controller (project-overview.js)
 * Path: pages/projects/project-tabs/project-overview/project-overview.js
 *
 * Responsibilities:
 * 1. Loads and binds the Project Overview Tab UI inside the parent Project Tab System
 * 2. Fetches live data from /api/projects/{id}/overview with full resilient fallback
 * 3. Populates 01 Specification, 02 Milestones (Timeline & Table view), 03 Work in Motion, 04 Project Knowledge
 * 4. Populates Right Column: Project Health, Decision Register, Project Team
 * 5. Supports full Milestones CRUD, Template Initialization, and View Switching
 */

(function (window) {
  'use strict';

  function escapeHtml(str) { return window.BrickUtils ? window.BrickUtils.esc(str) : String(str ?? ''); }

  function csrfHeaders(extra = {}) {
    return window.Api ? window.Api.csrfHeaders(extra) : { ...extra };
  }

  let currentProjectId = null;
  let currentOverviewData = null;
  let currentMilestones = [];
  let activeMilestoneView = 'timeline';
  let activeRootElement = null;

  const emptyOverviewData = {
    id: '',
    breadcrumb: 'PROJECTS',
    title: 'Project Overview',
    description: '',
    owner: 'Team',
    dueDate: '',
    projectType: 'General',
    health: 'Active',
    healthDotColor: 'green',
    status: 'Active',
    statusDotColor: 'green',
    specification: {
      title: 'Project specification',
      objectives: [],
      deliverables: [],
      successCriteria: [],
      projectContext: {}
    },
    milestonesSummary: '00/00 COMPLETED',
    milestonesCompleted: 0,
    milestonesTotal: 0,
    milestonesList: [],
    workInMotion: [],
    knowledgeDocuments: [],
    unresolvedBlockersCount: 0,
    healthHeading: 'No active blockers',
    healthDescription: 'All project milestones and tasks are on track.',
    pendingDecision: null,
    moreDecisionsCount: 0,
    teamMemberInitials: [],
    totalTeamMembers: 0
  };

  /**
   * Component API
   */
  const ProjectOverview = {
    /**
     * Mounts and renders Project Overview inside target container
     */
    async mount(container, projectId) {
      if (!container) return;
      currentProjectId = projectId;
      activeRootElement = container;

      // 1. Fetch template fragment if not already in container
      if (!container.querySelector('.overview-tab-root')) {
        try {
          const res = await fetch('/pages/projects/project-tabs/project-overview/project-overview.html?t=' + Date.now());
          if (res.ok) {
            container.innerHTML = await res.text();
          }
        } catch (err) {
          console.warn('Failed loading project-overview.html fragment, using in-memory structure:', err);
        }
      }

      // 2. Fetch live project overview data or fallback
      let data = emptyOverviewData;
      if (projectId) {
        try {
          const res = await fetch(`/api/projects/${encodeURIComponent(projectId)}/overview`);
          if (res.ok) {
            data = await res.json();
          }
        } catch (netErr) {
          console.warn(`Could not fetch /api/projects/${projectId}/overview, using baseline:`, netErr);
        }
      }

      // 3. Populate DOM elements
      this.populate(container, data);

      // 4. Bind event handlers
      this.bindEvents(container, data);
    },

    populate(root, data) {
      if (!root || !data) return;
      activeRootElement = root;
      currentOverviewData = data;

      const query = (sel) => root.querySelector(sel) || document.querySelector(sel);

      // --- 01. Specification Card ---
      this.renderSpecificationCard(root, data);

      // --- 02. Milestones Management ---
      currentMilestones = Array.isArray(data.milestonesList) ? [...data.milestonesList] : [];
      this.renderMilestonesUI(root);

      // --- 03. Work in Motion Cards ---
      const workGrid = root.querySelector('#work-cards-grid');
      if (workGrid && Array.isArray(data.workInMotion) && data.workInMotion.length > 0) {
        workGrid.innerHTML = data.workInMotion.map(card => {
          const avCls = 'avatar-' + (card.assigneeAvatar || 'ar').toLowerCase();
          const dotCls = 'dot-' + (card.dotColor || 'gray');
          const statusFilter = card.statusKey || card.statusFilter || card.statusLabel || card.status || '';
          const statusLabel = card.statusLabel || card.status || '';
          const sampleTask = card.exampleTask || card.sampleTaskTitle || '';
          return `
            <article class="work-card" data-status-filter="${escapeHtml(statusFilter)}" tabindex="0">
              <div class="work-card-top">
                <span class="work-dot ${dotCls}"></span>
                <span class="work-status-label">${escapeHtml(statusLabel)}</span>
              </div>
              <span class="work-count-huge">${escapeHtml(card.count)}</span>
              <p class="work-task-sample">${escapeHtml(sampleTask)}</p>
              <div class="work-card-bottom">
                <span class="work-avatar ${avCls}" title="${escapeHtml(card.assigneeName || '')}">${escapeHtml(card.assigneeAvatar || '')}</span>
                <span class="work-link-text">View all →</span>
              </div>
            </article>
          `;
        }).join('');
      }

      // --- 04. Knowledge Documents ---
      const docGrid = root.querySelector('#knowledge-cards-grid') || root.querySelector('#knowledge-docs-grid');
      if (docGrid && Array.isArray(data.knowledgeDocuments) && data.knowledgeDocuments.length > 0) {
        docGrid.innerHTML = data.knowledgeDocuments.map(doc => {
          const title = doc.name || doc.title || 'Document';
          const badge = doc.fileType || doc.typeBadge || 'DOC';
          const meta = doc.fileSize || doc.updatedTime || '';
          return `
            <article class="doc-card" data-doc-id="${escapeHtml(doc.id || '')}" tabindex="0">
              <div class="doc-top-row">
                <div class="doc-title-group">
                  <span class="doc-badge-type">${escapeHtml(badge)}</span>
                  <h4 class="doc-name">${escapeHtml(title)}</h4>
                </div>
                <button class="doc-arrow-btn" aria-label="Open document" title="Open document">
                  <svg viewBox="0 0 24 24" fill="none"><line x1="7" y1="17" x2="17" y2="7"></line><polyline points="7 7 17 7 17 17"></polyline></svg>
                </button>
              </div>
              ${doc.description ? `<p class="doc-description">${escapeHtml(doc.description)}</p>` : ''}
              <div class="doc-bottom-row">
                <span class="doc-time">${escapeHtml(meta)}</span>
              </div>
            </article>
          `;
        }).join('');
      }

      // --- Right Column: Health Status ---
      const hd = data.healthDetails || null;
      window.__currentProjectHealthDetails = hd;
      const healthScoreEl = query('#health-score-value');
      if (healthScoreEl) {
        healthScoreEl.textContent = hd
          ? (hd.healthStatus === 'INSUFFICIENT_DATA' ? '--' : String(hd.healthScore ?? 0).padStart(2, '0'))
          : '00';
      }
      const healthPill = query('#health-status-pill');
      if (healthPill) {
        const dotColor = hd?.healthDotColor || data.healthDotColor || 'green';
        healthPill.textContent = hd?.healthStatusLabel || data.health || 'On Track';
        healthPill.className = `health-status-pill status-${dotColor}`;
      }
      const healthCount = query('#health-blockers-count');
      if (healthCount) {
        const blockers = hd ? hd.openBlockersCount : (data.unresolvedBlockersCount || 0);
        healthCount.textContent = String(blockers || 0).padStart(2, '0');
      }
      const overdueEl = query('#health-overdue-count');
      if (overdueEl) {
        overdueEl.textContent = String(hd?.overdueTasksCount || 0).padStart(2, '0');
      }
      const taskPctEl = query('#health-task-pct');
      if (taskPctEl) {
        taskPctEl.textContent = `${Math.round(hd?.taskCompletionPct || 0)}%`;
      }
      const schedPctEl = query('#health-schedule-pct');
      if (schedPctEl) {
        const schedFactor = (hd?.factors || []).find(f => f.key === 'SCHEDULE');
        schedPctEl.textContent = schedFactor && schedFactor.applicable
          ? `${Math.round(hd?.schedulePerformancePct || 0)}%`
          : 'N/A';
      }
      const reasonsList = query('#health-reasons-list');
      if (reasonsList) {
        const reasons = (hd?.topReasons || []).slice(0, 3);
        if (reasons.length) {
          reasonsList.style.display = 'flex';
          reasonsList.innerHTML = reasons.map(r => `<li>${escapeHtml(r)}</li>`).join('');
        } else {
          reasonsList.style.display = 'none';
          reasonsList.innerHTML = '';
        }
      }
      const healthHead = query('#health-heading');
      if (healthHead) {
        healthHead.textContent = hd?.summaryHeading || data.healthHeading || (data.unresolvedBlockersCount > 0 ? `${data.unresolvedBlockersCount} Blockers` : 'Healthy');
      }
      const healthDesc = query('#health-description');
      if (healthDesc) {
        healthDesc.textContent = hd?.summaryDescription || data.healthDescription || 'No major schedule or delivery risks detected.';
      }
      const heroHealthVal = document.getElementById('meta-health-val');
      if (heroHealthVal && hd) {
        const dotEl = heroHealthVal.querySelector('.health-val-dot');
        if (dotEl) {
          dotEl.style.backgroundColor = hd.healthDotColor === 'red' ? '#ef4444' : (hd.healthDotColor === 'orange' ? '#f59e0b' : (hd.healthDotColor === 'gray' ? '#94a3b8' : '#22c55e'));
        }
        const txtSpan = heroHealthVal.querySelector('span:last-child');
        if (txtSpan) txtSpan.textContent = hd.healthStatusLabel || 'On Track';
      }

      // --- Right Column: Decision Register ---
      if (data.pendingDecision) {
        const decStatus = query('#decision-status-label') || query('#decision-status-badge');
        if (decStatus) decStatus.textContent = data.pendingDecision.statusLabel || data.pendingDecision.statusBadge || 'PENDING';

        const decTitle = query('#decision-title');
        if (decTitle) decTitle.textContent = data.pendingDecision.title || 'Decision';

        const decDesc = query('#decision-desc');
        if (decDesc) decDesc.textContent = data.pendingDecision.description || '';

        const decDue = query('#decision-due-str') || query('#decision-due');
        const rawDue = data.pendingDecision.dueDateLabel || data.pendingDecision.dueLabel || '';
        if (decDue) decDue.textContent = rawDue ? (rawDue.toLowerCase().startsWith('due') ? rawDue : `Due ${rawDue}`) : 'Due Soon';

        const moreLink = query('#decision-more-link');
        const moreDec = query('#more-decisions-count');
        if (moreDec) {
          moreDec.textContent = data.moreDecisionsCount ? `+${data.moreDecisionsCount} more decisions` : '';
        } else if (moreLink) {
          moreLink.style.display = data.moreDecisionsCount > 0 ? 'flex' : 'none';
        }
      }

      // --- Right Column: Project Team ---
      const teamAvatars = query('#team-avatars-row');
      if (teamAvatars && Array.isArray(data.teamMemberInitials)) {
        const existingAddBtn = teamAvatars.querySelector('#btn-add-team-member');
        const avatarsHtml = data.teamMemberInitials.map(m => {
          const initials = typeof m === 'string' ? m : (m?.initials || 'U');
          const name = typeof m === 'string' ? initials : (m?.name || initials);
          const cls = 'avatar-' + escapeHtml(initials.toLowerCase());
          return `<span class="team-avatar-circle ${cls}" title="${escapeHtml(name)}">${escapeHtml(initials)}</span>`;
        }).join('');
        teamAvatars.innerHTML = avatarsHtml;
        if (existingAddBtn) {
          teamAvatars.appendChild(existingAddBtn);
        } else {
          teamAvatars.insertAdjacentHTML('beforeend', '<button type="button" class="team-add-btn" id="btn-add-team-member" title="Add project member" aria-label="Add project member">+</button>');
        }
      }
      const teamCount = query('#team-count-footer') || query('#team-count-label');
      if (teamCount) {
        const totalMembers = data.totalTeamMembers ?? (Array.isArray(data.teamMemberInitials) ? data.teamMemberInitials.length : 0);
        teamCount.textContent = `${totalMembers} project ${totalMembers === 1 ? 'member' : 'members'}`;
      }
    },

    /**
     * Renders Milestones Section (Timeline vs Table vs Empty State)
     */
    renderMilestonesUI(root) {
      const query = (sel) => (root || activeRootElement || document).querySelector(sel);
      const ratioLabel = query('#milestones-ratio-label');
      const timelineView = query('#milestones-timeline-view');
      const tableView = query('#milestones-table-view');
      const emptyBox = query('#milestones-empty-container');
      const btnTimeline = query('#btn-milestones-view-timeline');
      const btnTable = query('#btn-milestones-view-table');
      const progressBar = query('#milestones-track-progress');

      const total = currentMilestones.length;
      const completed = currentMilestones.filter(m => (m.status || '').toUpperCase() === 'COMPLETED').length;

      if (ratioLabel) {
        ratioLabel.textContent = `${String(completed).padStart(2, '0')}/${String(total).padStart(2, '0')}`;
      }

      if (progressBar) {
        const pct = total > 0 ? Math.min(100, Math.round((completed / total) * 100)) : 0;
        progressBar.style.width = `${pct}%`;
      }

      if (total === 0) {
        if (timelineView) timelineView.style.display = 'none';
        if (tableView) tableView.style.display = 'none';
        if (emptyBox) emptyBox.style.display = 'flex';
        return;
      }

      if (emptyBox) emptyBox.style.display = 'none';

      if (activeMilestoneView === 'timeline') {
        if (timelineView) timelineView.style.display = 'block';
        if (tableView) tableView.style.display = 'none';
        if (btnTimeline) {
          btnTimeline.classList.add('is-active');
          btnTimeline.setAttribute('aria-selected', 'true');
        }
        if (btnTable) {
          btnTable.classList.remove('is-active');
          btnTable.setAttribute('aria-selected', 'false');
        }
        this.renderTimelineNodes(root, completed, total);
      } else {
        if (timelineView) timelineView.style.display = 'none';
        if (tableView) tableView.style.display = 'block';
        if (btnTimeline) {
          btnTimeline.classList.remove('is-active');
          btnTimeline.setAttribute('aria-selected', 'false');
        }
        if (btnTable) {
          btnTable.classList.add('is-active');
          btnTable.setAttribute('aria-selected', 'true');
        }
        this.renderTableRows(root);
      }
    },

    renderTimelineNodes(root, completed, total) {
      const query = (sel) => (root || activeRootElement || document).querySelector(sel);
      const trackContainer = query('#milestones-track-container');
      if (!trackContainer) return;

      const line = '<div class="milestones-track-line"></div>';
      const pct = total > 0 ? Math.min(100, Math.round((completed / total) * 100)) : 0;
      const progress = `<div class="milestones-track-line-progress" style="width: ${pct}%;"></div>`;

      const nodesHtml = currentMilestones.map((m, idx) => {
        const st = (m.status || 'UPCOMING').toUpperCase();
        let cls = 'milestone-node upcoming';
        let circleContent = escapeHtml(String(m.seqNum || idx + 1));
        let subtagHtml = m.statusLabel ? `<span class="node-subtag">${escapeHtml(m.statusLabel)}</span>` : '';

        if (st === 'COMPLETED') {
          cls = 'milestone-node completed';
          circleContent = '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5"><polyline points="20 6 9 17 4 12"></polyline></svg>';
        } else if (st === 'CURRENT') {
          cls = 'milestone-node current';
          circleContent = escapeHtml(String(m.seqNum || idx + 1));
        } else if (st === 'DELAYED') {
          cls = 'milestone-node delayed';
          circleContent = '!';
        }

        const seqDisplay = String(m.seqNum || idx + 1).padStart(2, '0');

        return `
          <div class="${cls}" data-milestone-id="${escapeHtml(m.id || '')}" title="${escapeHtml(m.name)} (${escapeHtml(st)})" onclick="window.ProjectOverview.openEditModal('${escapeHtml(m.id)}')">
            <div class="node-circle">${circleContent}</div>
            <div class="node-text-wrap">
              <span class="node-num">${seqDisplay}</span>
              <span class="node-label">${escapeHtml(m.name)}</span>
              ${subtagHtml}
            </div>
          </div>
        `;
      }).join('');

      trackContainer.innerHTML = line + progress + nodesHtml;
    },

    renderTableRows(root) {
      const query = (sel) => (root || activeRootElement || document).querySelector(sel);
      const tableBody = query('#milestones-table-body');
      if (!tableBody) return;

      tableBody.innerHTML = currentMilestones.map((m, idx) => {
        const seqDisplay = String(m.seqNum || idx + 1).padStart(2, '0');
        const st = (m.status || 'UPCOMING').toUpperCase();
        const statusClass = 'status-' + st.toLowerCase();
        const dueStr = m.dueDateFormatted || m.dueDate || '--';
        const tasksCount = m.tasksCount !== undefined && m.tasksCount !== null ? m.tasksCount : 0;

        return `
          <tr data-milestone-id="${escapeHtml(m.id)}">
            <td class="tbl-seq">${seqDisplay}</td>
            <td>
              <div class="tbl-title-block">
                <span class="tbl-title">${escapeHtml(m.name)}</span>
                ${m.description ? `<span class="tbl-desc">${escapeHtml(m.description)}</span>` : ''}
              </div>
            </td>
            <td>
              <select class="milestone-status-select ${statusClass}" onchange="window.ProjectOverview.handleStatusChange('${escapeHtml(m.id)}', this.value)">
                <option value="UPCOMING" ${st === 'UPCOMING' ? 'selected' : ''}>Upcoming</option>
                <option value="CURRENT" ${st === 'CURRENT' ? 'selected' : ''}>Current</option>
                <option value="COMPLETED" ${st === 'COMPLETED' ? 'selected' : ''}>Completed</option>
                <option value="DELAYED" ${st === 'DELAYED' ? 'selected' : ''}>Delayed</option>
              </select>
            </td>
            <td>${escapeHtml(dueStr)}</td>
            <td><span style="font-weight: 700;">${tasksCount}</span> tasks</td>
            <td>
              <div class="tbl-actions">
                <button class="btn-tbl-action" type="button" onclick="window.ProjectOverview.openEditModal('${escapeHtml(m.id)}')">Edit</button>
                <button class="btn-tbl-action btn-tbl-del" type="button" onclick="window.ProjectOverview.deleteMilestone('${escapeHtml(m.id)}')">Del</button>
              </div>
            </td>
          </tr>
        `;
      }).join('');
    },

    async handleStatusChange(milestoneId, newStatus) {
      if (!currentProjectId || !milestoneId) return;

      // Optimistic local state update
      const target = currentMilestones.find(m => m.id === milestoneId);
      if (target) {
        target.status = newStatus;
        if (newStatus === 'COMPLETED') {
          target.statusLabel = 'Completed';
        } else if (newStatus === 'CURRENT') {
          target.statusLabel = 'In Progress';
        } else {
          target.statusLabel = 'Upcoming';
        }
      }
      this.renderMilestonesUI();

      try {
        const res = await fetch(`/api/projects/${encodeURIComponent(currentProjectId)}/milestones/${encodeURIComponent(milestoneId)}`, {
          method: 'PATCH',
          credentials: 'same-origin',
          headers: csrfHeaders({ 'Content-Type': 'application/json' }),
          body: JSON.stringify({ status: newStatus })
        });
        if (!res.ok) {
          throw new Error('Failed to update status');
        }
        const updated = await res.json();
        if (target && updated) {
          Object.assign(target, updated);
        }
        this.renderMilestonesUI();
        if (window.showToast) window.showToast(`Updated milestone status to ${newStatus}`);
      } catch (err) {
        console.error('Status update failed:', err);
        alert('Could not update milestone status. Please try again.');
        this.refreshMilestonesData();
      }
    },

    async deleteMilestone(milestoneId) {
      if (!currentProjectId || !milestoneId) return;
      const target = currentMilestones.find(m => m.id === milestoneId);
      const name = target ? target.name : 'this milestone';

      if (!confirm(`Are you sure you want to delete "${name}"?`)) {
        return;
      }

      try {
        const res = await fetch(`/api/projects/${encodeURIComponent(currentProjectId)}/milestones/${encodeURIComponent(milestoneId)}`, {
          method: 'DELETE',
          credentials: 'same-origin',
          headers: csrfHeaders()
        });
        if (!res.ok) throw new Error('Delete failed');

        currentMilestones = currentMilestones.filter(m => m.id !== milestoneId);
        this.renderMilestonesUI();
        if (window.showToast) window.showToast(`Milestone removed`);
      } catch (err) {
        console.error('Delete milestone failed:', err);
        alert('Failed to delete milestone');
      }
    },

    async refreshMilestonesData() {
      if (!currentProjectId) return;
      try {
        const res = await fetch(`/api/projects/${encodeURIComponent(currentProjectId)}/milestones`);
        if (res.ok) {
          currentMilestones = await res.json();
          this.renderMilestonesUI();
        }
      } catch (err) {
        console.error('Failed to refresh milestones:', err);
      }
    },

    async initializeLifecycleTemplate() {
      if (!currentProjectId) return;
      try {
        const res = await fetch(`/api/projects/${encodeURIComponent(currentProjectId)}/milestones/initialize-template`, {
          method: 'POST',
          credentials: 'same-origin',
          headers: csrfHeaders()
        });
        if (!res.ok) throw new Error('Initialization failed');
        currentMilestones = await res.json();
        this.renderMilestonesUI();
        if (window.showToast) window.showToast('Initialized standard 9-stage lifecycle stages');
      } catch (err) {
        console.error('Failed to initialize lifecycle template:', err);
        alert('Could not initialize template stages. Please try again.');
      }
    },

    openAddModal() {
      const modal = document.querySelector('#milestone-modal');
      const titleEl = document.querySelector('#milestone-modal-title');
      const form = document.querySelector('#milestone-form');
      if (!modal || !form) return;

      form.reset();
      document.querySelector('#milestone-form-id').value = '';
      if (titleEl) titleEl.textContent = 'Add Milestone';

      const nextSeq = currentMilestones.length > 0 ? (currentMilestones[currentMilestones.length - 1].seqNum || currentMilestones.length) + 1 : 1;
      document.querySelector('#milestone-form-seq').value = nextSeq;
      document.querySelector('#milestone-form-status').value = 'UPCOMING';

      modal.style.display = 'flex';
    },

    openEditModal(milestoneId) {
      const modal = document.querySelector('#milestone-modal');
      const titleEl = document.querySelector('#milestone-modal-title');
      if (!modal) return;

      const m = currentMilestones.find(item => item.id === milestoneId);
      if (!m) return;

      document.querySelector('#milestone-form-id').value = m.id;
      document.querySelector('#milestone-form-name').value = m.name || '';
      document.querySelector('#milestone-form-seq').value = m.seqNum || 1;
      document.querySelector('#milestone-form-status').value = m.status || 'UPCOMING';
      document.querySelector('#milestone-form-due').value = m.dueDate || '';
      document.querySelector('#milestone-form-desc').value = m.description || '';

      if (titleEl) titleEl.textContent = `Edit Milestone: ${m.name}`;
      modal.style.display = 'flex';
    },

    closeModal() {
      const modal = document.querySelector('#milestone-modal');
      if (modal) modal.style.display = 'none';
    },

    renderSpecificationCard(root, data) {
      const scope = root || activeRootElement || document;
      const spec = (data && data.specification) ? data.specification : {};

      const specTitle = scope.querySelector('#spec-title') || document.querySelector('#spec-title');
      if (specTitle) {
        specTitle.textContent = spec.title || (data && data.title) || 'Project Specification';
      }

      const renderList = (selector, items) => {
        const el = scope.querySelector(selector) || document.querySelector(selector);
        if (!el) return;
        const list = Array.isArray(items) ? items : [];
        el.innerHTML = list.length > 0
          ? list.map(item => `<li>${escapeHtml(item)}</li>`).join('')
          : '<li style="color: var(--dash-text-muted); font-style: italic;">None specified</li>';
      };

      renderList('#spec-objectives-list', spec.objectives);
      renderList('#spec-deliverables-list', spec.deliverables);
      renderList('#spec-criteria-list', spec.successCriteria);

      const ctxBlock = scope.querySelector('#spec-context-block') || document.querySelector('#spec-context-block');
      if (ctxBlock && spec.projectContext) {
        const ctx = spec.projectContext;
        const orderedKeys = ['Type', 'Focus', 'Client'];
        const entries = orderedKeys
          .filter(k => Object.prototype.hasOwnProperty.call(ctx, k))
          .map(k => [k, ctx[k]]);
        Object.entries(ctx).forEach(([k, v]) => {
          if (!orderedKeys.includes(k)) entries.push([k, v]);
        });
        ctxBlock.innerHTML = entries.map(([k, v]) => `
          <div class="spec-context-row">
            <span class="spec-context-label">${escapeHtml(k)}:</span>
            <span class="spec-context-val">${escapeHtml(v || '--')}</span>
          </div>
        `).join('');
      }
    },

    openSpecEditModal() {
      const modal = document.querySelector('#spec-edit-modal');
      const errorEl = document.querySelector('#spec-form-error');
      if (!modal) return;

      if (errorEl) {
        errorEl.style.display = 'none';
        errorEl.textContent = '';
      }

      const spec = (currentOverviewData && currentOverviewData.specification) ? currentOverviewData.specification : {};
      const ctx = spec.projectContext || {};

      const titleInput = document.querySelector('#spec-form-title');
      const objInput = document.querySelector('#spec-form-objectives');
      const delInput = document.querySelector('#spec-form-deliverables');
      const critInput = document.querySelector('#spec-form-criteria');
      const typeInput = document.querySelector('#spec-form-type');
      const focusInput = document.querySelector('#spec-form-focus');
      const clientInput = document.querySelector('#spec-form-client');

      if (titleInput) titleInput.value = spec.title || document.querySelector('#spec-title')?.textContent?.trim() || '';
      if (objInput) objInput.value = Array.isArray(spec.objectives) ? spec.objectives.join('\n') : '';
      if (delInput) delInput.value = Array.isArray(spec.deliverables) ? spec.deliverables.join('\n') : '';
      if (critInput) critInput.value = Array.isArray(spec.successCriteria) ? spec.successCriteria.join('\n') : '';
      if (typeInput) typeInput.value = ctx.Type || (currentOverviewData && currentOverviewData.projectType) || '';
      if (focusInput) focusInput.value = ctx.Focus || '';
      if (clientInput) clientInput.value = ctx.Client || '';

      modal.style.display = 'flex';
      if (titleInput) titleInput.focus();
    },

    closeSpecEditModal() {
      const modal = document.querySelector('#spec-edit-modal');
      if (modal) modal.style.display = 'none';
    },

    parseLinesInput(raw) {
      if (!raw || typeof raw !== 'string') return [];
      return raw
        .split(/\r?\n/)
        .map(s => s.trim())
        .filter(Boolean);
    },

    async saveSpecification(e) {
      if (e) e.preventDefault();
      if (!currentProjectId) return;

      const errorEl = document.querySelector('#spec-form-error');
      const saveBtn = document.querySelector('#btn-save-spec');
      if (errorEl) {
        errorEl.style.display = 'none';
        errorEl.textContent = '';
      }

      const title = document.querySelector('#spec-form-title')?.value?.trim() || '';
      if (!title) {
        if (errorEl) {
          errorEl.textContent = 'Specification title is required.';
          errorEl.style.display = 'block';
        }
        return;
      }

      const payload = {
        title,
        objectives: this.parseLinesInput(document.querySelector('#spec-form-objectives')?.value || ''),
        deliverables: this.parseLinesInput(document.querySelector('#spec-form-deliverables')?.value || ''),
        successCriteria: this.parseLinesInput(document.querySelector('#spec-form-criteria')?.value || ''),
        projectType: document.querySelector('#spec-form-type')?.value?.trim() || '',
        focusArea: document.querySelector('#spec-form-focus')?.value?.trim() || '',
        clientName: document.querySelector('#spec-form-client')?.value?.trim() || ''
      };

      if (saveBtn) {
        saveBtn.disabled = true;
        saveBtn.textContent = 'Saving...';
      }

      try {
        const res = await fetch(`/api/projects/${encodeURIComponent(currentProjectId)}/specification`, {
          method: 'PUT',
          credentials: 'same-origin',
          headers: csrfHeaders({ 'Content-Type': 'application/json' }),
          body: JSON.stringify(payload)
        });
        if (!res.ok) {
          let errMsg = 'Could not update project specification.';
          try {
            const errJson = await res.json();
            if (errJson && errJson.message) errMsg = errJson.message;
          } catch (_) { /* ignore non-JSON body */ }
          throw new Error(errMsg);
        }

        const updatedSpec = await res.json();
        if (!currentOverviewData) currentOverviewData = {};
        currentOverviewData.specification = updatedSpec;
        if (updatedSpec && updatedSpec.projectContext && updatedSpec.projectContext.Type) {
          currentOverviewData.projectType = updatedSpec.projectContext.Type;
          const metaTypeEl = document.querySelector('#meta-type-val');
          if (metaTypeEl) metaTypeEl.textContent = updatedSpec.projectContext.Type;
        }

        this.renderSpecificationCard(activeRootElement || document, currentOverviewData);
        this.closeSpecEditModal();
        if (window.showToast) window.showToast('Project specification updated');
      } catch (err) {
        console.error('Failed to save specification:', err);
        if (errorEl) {
          errorEl.textContent = err.message || 'Could not update project specification.';
          errorEl.style.display = 'block';
        }
      } finally {
        if (saveBtn) {
          saveBtn.disabled = false;
          saveBtn.textContent = 'Save Specification';
        }
      }
    },

    async saveMilestone(e) {
      if (e) e.preventDefault();
      if (!currentProjectId) return;

      const id = document.querySelector('#milestone-form-id')?.value;
      const name = document.querySelector('#milestone-form-name')?.value?.trim();
      const seqVal = document.querySelector('#milestone-form-seq')?.value;
      const status = document.querySelector('#milestone-form-status')?.value;
      const dueDate = document.querySelector('#milestone-form-due')?.value;
      const desc = document.querySelector('#milestone-form-desc')?.value?.trim();

      if (!name) {
        alert('Milestone title is required');
        return;
      }

      const payload = {
        name: name,
        seqNum: seqVal ? parseInt(seqVal, 10) : null,
        status: status,
        dueDate: dueDate || null,
        description: desc || ''
      };

      try {
        let res;
        if (id) {
          res = await fetch(`/api/projects/${encodeURIComponent(currentProjectId)}/milestones/${encodeURIComponent(id)}`, {
            method: 'PATCH',
            credentials: 'same-origin',
            headers: csrfHeaders({ 'Content-Type': 'application/json' }),
            body: JSON.stringify(payload)
          });
        } else {
          res = await fetch(`/api/projects/${encodeURIComponent(currentProjectId)}/milestones`, {
            method: 'POST',
            credentials: 'same-origin',
            headers: csrfHeaders({ 'Content-Type': 'application/json' }),
            body: JSON.stringify(payload)
          });
        }

        if (!res.ok) throw new Error('Save failed');

        this.closeModal();
        await this.refreshMilestonesData();
        if (window.showToast) window.showToast(id ? 'Milestone updated' : 'Milestone created');
      } catch (err) {
        console.error('Failed to save milestone:', err);
        alert('Could not save milestone. Please check inputs.');
      }
    },

    bindEvents(root, data) {
      if (!root) return;

      const query = (sel) => root.querySelector(sel) || document.querySelector(sel);
      const queryAll = (sel) => root.querySelectorAll(sel);

      // --- View Switcher ---
      const btnTimeline = query('#btn-milestones-view-timeline');
      if (btnTimeline) {
        btnTimeline.onclick = () => {
          activeMilestoneView = 'timeline';
          this.renderMilestonesUI(root);
        };
      }

      const btnTable = query('#btn-milestones-view-table');
      if (btnTable) {
        btnTable.onclick = () => {
          activeMilestoneView = 'table';
          this.renderMilestonesUI(root);
        };
      }

      // --- Add Milestone Buttons ---
      const btnAdd = query('#btn-add-milestone');
      if (btnAdd) btnAdd.onclick = () => this.openAddModal();

      const btnEmptyAdd = query('#btn-empty-add-milestone');
      if (btnEmptyAdd) btnEmptyAdd.onclick = () => this.openAddModal();

      // --- Initialize Lifecycle Template ---
      const btnInit = query('#btn-init-lifecycle-template');
      if (btnInit) btnInit.onclick = () => this.initializeLifecycleTemplate();

      // --- Milestone Modal Close / Cancel ---
      const btnCloseModal = query('#btn-close-milestone-modal');
      if (btnCloseModal) btnCloseModal.onclick = () => this.closeModal();

      const btnCancelModal = query('#btn-cancel-milestone');
      if (btnCancelModal) btnCancelModal.onclick = () => this.closeModal();

      const milestoneForm = query('#milestone-form');
      if (milestoneForm) milestoneForm.onsubmit = (e) => this.saveMilestone(e);

      // Close modal on backdrop click
      const modalBackdrop = query('#milestone-modal');
      if (modalBackdrop) {
        modalBackdrop.onclick = (e) => {
          if (e.target === modalBackdrop) this.closeModal();
        };
      }

      // --- Specification Edit Modal Handlers ---
      const btnEditSpec = query('#btn-edit-spec');
      if (btnEditSpec) btnEditSpec.onclick = () => this.openSpecEditModal();

      const btnCloseSpecModal = query('#btn-close-spec-modal');
      if (btnCloseSpecModal) btnCloseSpecModal.onclick = () => this.closeSpecEditModal();

      const btnCancelSpecModal = query('#btn-cancel-spec-modal');
      if (btnCancelSpecModal) btnCancelSpecModal.onclick = () => this.closeSpecEditModal();

      const specForm = query('#spec-edit-form');
      if (specForm) specForm.onsubmit = (e) => this.saveSpecification(e);

      const specModalBackdrop = query('#spec-edit-modal');
      if (specModalBackdrop) {
        specModalBackdrop.onclick = (e) => {
          if (e.target === specModalBackdrop) this.closeSpecEditModal();
        };
      }

      // --- Work card filter click ---
      queryAll('.work-card').forEach(card => {
        card.addEventListener('click', (e) => {
          e.preventDefault();
          const filter = card.getAttribute('data-status-filter');
          if (window.ProjectTabController && typeof window.ProjectTabController.switchTab === 'function') {
            window.ProjectTabController.switchTab('tasks', { filter: filter });
          } else {
            alert(`Opening tasks with filter: ${filter}`);
          }
        });
      });

      // --- View all tasks action ---
      const viewTasksBtn = query('#action-view-all-tasks');
      if (viewTasksBtn) {
        viewTasksBtn.addEventListener('click', (e) => {
          e.preventDefault();
          if (window.ProjectTabController && typeof window.ProjectTabController.switchTab === 'function') {
            window.ProjectTabController.switchTab('tasks');
          } else {
            alert('Switching to Tasks tab');
          }
        });
      }

      // --- Document card click ---
      queryAll('.doc-card').forEach(doc => {
        doc.addEventListener('click', (e) => {
          e.preventDefault();
          const name = doc.querySelector('.doc-name')?.textContent || 'Document';
          alert(`Opening document: ${name}`);
        });
      });

      // --- View all documents ---
      const viewDocsBtn = query('#action-view-all-docs');
      if (viewDocsBtn) {
        viewDocsBtn.addEventListener('click', (e) => {
          e.preventDefault();
          if (window.ProjectTabController && typeof window.ProjectTabController.switchTab === 'function') {
            window.ProjectTabController.switchTab('documents');
          } else {
            alert('Switching to Documents tab');
          }
        });
      }

      // --- Review blockers button ---
      const reviewBlockersBtn = query('#btn-review-blockers');
      if (reviewBlockersBtn) {
        reviewBlockersBtn.addEventListener('click', (e) => {
          e.preventDefault();
          if (window.ProjectTabController && typeof window.ProjectTabController.switchTab === 'function') {
            window.ProjectTabController.switchTab('tasks', { filter: 'BLOCKED' });
          } else {
            openProjectHealthReportModal();
          }
        });
      }

      const viewReportBtn = query('#btn-view-health-report');
      if (viewReportBtn) {
        viewReportBtn.addEventListener('click', (e) => {
          e.preventDefault();
          openProjectHealthReportModal();
        });
      }

      const healthInfoBtn = query('#btn-health-info');
      if (healthInfoBtn) {
        healthInfoBtn.addEventListener('click', (e) => {
          e.preventDefault();
          openProjectHealthInfoModal();
        });
      }

      // --- Review decision button ---
      const reviewDecBtn = query('#btn-review-decision');
      if (reviewDecBtn) {
        reviewDecBtn.addEventListener('click', () => {
          alert('Reviewing Decision: Homepage design approval');
        });
      }

      // --- Add team member button ---
      const addTeamBtn = query('#btn-add-team-member');
      if (addTeamBtn) {
        addTeamBtn.addEventListener('click', () => {
          if (window.ProjectTabController && typeof window.ProjectTabController.switchTab === 'function') {
            window.ProjectTabController.switchTab('access');
          }
        });
      }
    }
  };

  function openProjectHealthInfoModal() {
    const existing = document.getElementById('brick-health-info-modal');
    if (existing) existing.remove();

    const backdrop = document.createElement('div');
    backdrop.id = 'brick-health-info-modal';
    backdrop.className = 'milestone-modal-backdrop';
    backdrop.innerHTML = `
      <div class="milestone-modal-dialog" style="max-width:680px;width:94%;max-height:88vh;overflow-y:auto;">
        <div class="milestone-modal-header">
          <div>
            <h3 style="margin:0;">How Project Health Works</h3>
            <p style="margin:0.2rem 0 0;font-size:0.78rem;color:#6b7280;">
              Weighted 0–100 score across delivery, schedule, blockers, milestones, and team activity.
            </p>
          </div>
          <button type="button" class="milestone-modal-close" id="btn-close-health-info">&times;</button>
        </div>
        <div style="padding:1rem 1.25rem;display:flex;flex-direction:column;gap:0.95rem;font-size:0.82rem;line-height:1.5;color:#1f2937;">
          <div style="background:#faf7f1;border:1px solid #eae5dc;border-radius:10px;padding:0.75rem 0.9rem;">
            <div style="font-size:0.72rem;font-weight:800;text-transform:uppercase;letter-spacing:0.06em;color:#6b7280;margin-bottom:0.25rem;">Master Formula</div>
            <div style="font-family:ui-monospace,SFMono-Regular,Menlo,monospace;font-size:0.82rem;font-weight:700;">
              H = 0.25·T + 0.25·D + 0.20·O + 0.15·B + 0.10·M + 0.05·A
            </div>
            <div style="font-size:0.75rem;color:#4b5563;margin-top:0.25rem;">
              If a factor does not apply (no deadline or no milestones), it is excluded and the remaining weights are rescaled to 100%. Projects with zero active tasks show <strong>INSUFFICIENT DATA</strong>.
            </div>
          </div>

          <div>
            <h4 style="margin:0 0 0.45rem;font-size:0.78rem;text-transform:uppercase;letter-spacing:0.05em;color:#374151;">6 Health Factors</h4>
            <div style="display:grid;gap:0.45rem;">
              <div style="padding:0.5rem 0.7rem;border:1px solid #eae5dc;border-radius:8px;">
                <strong>T · Task Completion (25%)</strong> — Effort-weighted completion across active tasks (uses <code>estimatedHours</code>, excluding cancelled tasks).
              </div>
              <div style="padding:0.5rem 0.7rem;border:1px solid #eae5dc;border-radius:8px;">
                <strong>D · Schedule Performance (25%)</strong> — Compares actual completion against expected timeline progress (<code>min(100, actual / expected × 100)</code>). Scores <code>0</code> if the deadline passed while incomplete.
              </div>
              <div style="padding:0.5rem 0.7rem;border:1px solid #eae5dc;border-radius:8px;">
                <strong>O · Overdue Tasks (20%)</strong> — Weights overdue tasks by priority (<code>LOW=1, MEDIUM=2, HIGH=3, URGENT=5</code>) plus a days-late penalty.
              </div>
              <div style="padding:0.5rem 0.7rem;border:1px solid #eae5dc;border-radius:8px;">
                <strong>B · Blockers (15%)</strong> — Penalizes open blockers by severity (<code>LOW=5, MEDIUM=15, HIGH=30, CRITICAL=50</code>) and the share of blocked tasks.
              </div>
              <div style="padding:0.5rem 0.7rem;border:1px solid #eae5dc;border-radius:8px;">
                <strong>M · Milestones (10%)</strong> — Completed and on-track milestones score <code>100</code>; overdue milestones lose points per day late, weighted higher for <code>CRITICAL</code> and <code>HIGH</code> milestones.
              </div>
              <div style="padding:0.5rem 0.7rem;border:1px solid #eae5dc;border-radius:8px;">
                <strong>A · Team Activity (5%)</strong> — Counts meaningful events in the last 7 days (task updates, daily updates, blockers, time entries) against expected team volume.
              </div>
            </div>
          </div>

          <div style="display:grid;grid-template-columns:repeat(auto-fit,minmax(240px,1fr));gap:0.75rem;">
            <div style="padding:0.65rem 0.8rem;border:1px solid #eae5dc;border-radius:8px;">
              <h4 style="margin:0 0 0.35rem;font-size:0.78rem;text-transform:uppercase;letter-spacing:0.05em;color:#374151;">Status Thresholds</h4>
              <ul style="margin:0;padding-left:1rem;font-size:0.78rem;">
                <li><strong>80–100</strong>: ON TRACK</li>
                <li><strong>60–79</strong>: AT RISK</li>
                <li><strong>0–59</strong>: CRITICAL</li>
              </ul>
            </div>
            <div style="padding:0.65rem 0.8rem;border:1px solid #eae5dc;border-radius:8px;">
              <h4 style="margin:0 0 0.35rem;font-size:0.78rem;text-transform:uppercase;letter-spacing:0.05em;color:#374151;">Mandatory Risk Overrides</h4>
              <ul style="margin:0;padding-left:1rem;font-size:0.78rem;">
                <li>Unresolved <strong>CRITICAL</strong> blocker &rarr; <strong>CRITICAL</strong></li>
                <li>Deadline passed while incomplete &rarr; <strong>CRITICAL</strong></li>
                <li><strong>URGENT</strong> task overdue &rarr; at least <strong>AT RISK</strong></li>
                <li><strong>CRITICAL</strong> milestone overdue &rarr; at least <strong>AT RISK</strong></li>
              </ul>
              <div style="font-size:0.72rem;color:#6b7280;margin-top:0.25rem;">Overrides lower the status badge without altering the numeric score.</div>
            </div>
          </div>
        </div>
        <div class="milestone-modal-footer">
          <button type="button" class="btn-milestone-save" id="btn-ok-health-info">Got it</button>
        </div>
      </div>`;
    document.body.appendChild(backdrop);

    const close = () => backdrop.remove();
    backdrop.addEventListener('click', (e) => { if (e.target === backdrop) close(); });
    document.getElementById('btn-close-health-info')?.addEventListener('click', close);
    document.getElementById('btn-ok-health-info')?.addEventListener('click', close);
  }

  async function openProjectHealthReportModal() {
    if (!currentProjectId) return;
    let hd = window.__currentProjectHealthDetails || null;
    try {
      const res = await fetch(`/api/projects/${encodeURIComponent(currentProjectId)}/health`, { credentials: 'same-origin' });
      if (res.ok) {
        hd = await res.json();
        window.__currentProjectHealthDetails = hd;
      }
    } catch (err) {
      console.warn('Could not refresh project health report:', err);
    }
    if (!hd) return;

    const existing = document.getElementById('brick-health-report-modal');
    if (existing) existing.remove();

    const factorsHtml = (hd.factors || []).length
      ? hd.factors.map(f => `
          <div class="health-factor-row">
            <div class="health-factor-head">
              <span>${escapeHtml(f.label)}</span>
              <span>${f.applicable ? `${Math.round(f.score)}/100 (${Math.round(f.effectiveWeight)}% wt)` : 'N/A (reweighted)'}</span>
            </div>
            <div class="health-factor-bar"><div class="health-factor-fill" style="width:${f.applicable ? Math.max(0, Math.min(100, f.score)) : 0}%;"></div></div>
            <div style="font-size:0.72rem;color:#6b7280;">${escapeHtml(f.summary || '')}</div>
          </div>`).join('')
      : '<p style="font-size:0.8rem;color:#6b7280;">Factor breakdown unavailable for current project state.</p>';

    const risksHtml = (hd.risks || []).length
      ? hd.risks.map(r => `
          <div style="padding:0.5rem 0.65rem;border:1px solid #eae5dc;border-radius:8px;margin-bottom:0.45rem;">
            <div style="display:flex;justify-content:space-between;font-size:0.76rem;font-weight:700;">
              <span>${escapeHtml(r.title)}</span>
              <span>${escapeHtml(r.severity)}</span>
            </div>
            <div style="font-size:0.72rem;color:#4b5563;margin-top:0.2rem;">${escapeHtml(r.description)}</div>
          </div>`).join('')
      : '<p style="font-size:0.78rem;color:#6b7280;">No active risks or blockers detected.</p>';

    const recsHtml = (hd.recommendations || []).length
      ? `<ul style="margin:0;padding-left:1.1rem;font-size:0.78rem;color:#374151;">${hd.recommendations.map(r => `<li style="margin-bottom:0.25rem;">${escapeHtml(r)}</li>`).join('')}</ul>`
      : '<p style="font-size:0.78rem;color:#6b7280;">No immediate recovery actions required.</p>';

    const historyHtml = (hd.history || []).length
      ? hd.history.slice(0, 8).map(h => `
          <div style="display:flex;justify-content:space-between;font-size:0.74rem;padding:0.3rem 0;border-bottom:1px solid #f3efe8;">
            <span>${h.previousScore != null ? `${h.previousScore} → ${h.newScore}` : `${h.newScore}/100`} · <strong>${escapeHtml(h.newStatus)}</strong></span>
            <span style="color:#6b7280;">${escapeHtml(h.reason || '')}</span>
          </div>`).join('')
      : '<p style="font-size:0.78rem;color:#6b7280;">No historical health changes recorded yet.</p>';

    const backdrop = document.createElement('div');
    backdrop.id = 'brick-health-report-modal';
    backdrop.className = 'milestone-modal-backdrop';
    backdrop.innerHTML = `
      <div class="milestone-modal-dialog" style="max-width:740px;width:94%;max-height:88vh;overflow-y:auto;">
        <div class="milestone-modal-header">
          <div>
            <h3 style="margin:0;">Project Health Report — ${escapeHtml(hd.projectName || 'Project')}</h3>
            <p style="margin:0.2rem 0 0;font-size:0.78rem;color:#6b7280;">
              Score: <strong>${hd.healthStatus === 'INSUFFICIENT_DATA' ? 'N/A' : hd.healthScore + '/100'}</strong> · Status: <strong>${escapeHtml(hd.healthStatusLabel)}</strong>
              ${hd.overrideApplied ? ` · Override: ${escapeHtml(hd.overrideReason)}` : ''}
            </p>
          </div>
          <button type="button" class="milestone-modal-close" id="btn-close-health-report">&times;</button>
        </div>
        <div style="padding:1rem 1.25rem;">
          ${hd.missingDataReason ? `<div style="padding:0.65rem 0.85rem;background:#fef3c7;border-radius:8px;font-size:0.78rem;margin-bottom:1rem;">${escapeHtml(hd.missingDataReason)}</div>` : ''}
          <div class="health-report-grid">
            <div class="health-report-kpi"><div class="health-report-kpi-val">${hd.completedTasksCount}/${hd.totalTasksCount}</div><div class="health-report-kpi-lbl">Tasks Completed</div></div>
            <div class="health-report-kpi"><div class="health-report-kpi-val">${hd.overdueTasksCount}</div><div class="health-report-kpi-lbl">Overdue Tasks</div></div>
            <div class="health-report-kpi"><div class="health-report-kpi-val">${hd.openBlockersCount}</div><div class="health-report-kpi-lbl">Open Blockers</div></div>
            <div class="health-report-kpi"><div class="health-report-kpi-val">${Math.round(hd.taskCompletionPct)}%</div><div class="health-report-kpi-lbl">Effort Progress</div></div>
          </div>
          <h4 style="margin:0.75rem 0 0.35rem;font-size:0.82rem;text-transform:uppercase;">Factor Breakdown</h4>
          ${factorsHtml}
          <h4 style="margin:1rem 0 0.45rem;font-size:0.82rem;text-transform:uppercase;">Detected Risks & Blockers</h4>
          ${risksHtml}
          <h4 style="margin:1rem 0 0.45rem;font-size:0.82rem;text-transform:uppercase;">Recommended Actions</h4>
          ${recsHtml}
          <h4 style="margin:1rem 0 0.45rem;font-size:0.82rem;text-transform:uppercase;">Health Trend History</h4>
          ${historyHtml}
        </div>
        <div class="milestone-modal-footer">
          <button type="button" class="btn-milestone-cancel" id="btn-cancel-health-report">Close</button>
          <button type="button" class="btn-milestone-save" id="btn-recalc-health-now">Recalculate Now</button>
        </div>
      </div>`;
    document.body.appendChild(backdrop);

    const close = () => backdrop.remove();
    backdrop.addEventListener('click', (e) => { if (e.target === backdrop) close(); });
    document.getElementById('btn-close-health-report')?.addEventListener('click', close);
    document.getElementById('btn-cancel-health-report')?.addEventListener('click', close);
    document.getElementById('btn-recalc-health-now')?.addEventListener('click', async () => {
      const btn = document.getElementById('btn-recalc-health-now');
      if (btn) btn.disabled = true;
      try {
        const res = await fetch(`/api/projects/${encodeURIComponent(currentProjectId)}/health/recalculate`, {
          method: 'POST',
          credentials: 'same-origin',
          headers: csrfHeaders({ 'Content-Type': 'application/json' }),
          body: JSON.stringify({ reason: 'Manual recalculation from Health Report' })
        });
        if (res.ok) {
          close();
          await ProjectOverview.mount(currentProjectId);
          await openProjectHealthReportModal();
        }
      } finally {
        if (btn) btn.disabled = false;
      }
    });
  }

  // Expose to window
  window.ProjectOverview = ProjectOverview;

})(window);
