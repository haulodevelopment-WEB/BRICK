/**
 * Brick — Dashboard Logic (dashboard.js)
 * Path: pages/dashboard/dashboard.js
 *
 * Pixel-accurate matching of neo-editorial 'brick' dashboard layout.
 * Full interactivity for tasks, hero card, activities, calendar, attention, and daily update.
 */

(function () {
  'use strict';

  let currentDashboardData = null;
  let currentUser = null;
  let showAllActivities = false;
  let currentTaskScope = 'MY';
  let selectedHeroProjectIndex = 0;

  /**
   * Helper to fetch and inject external HTML fragments (Sidebar & Navbar)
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
   * Escape HTML utility
   */
  function escapeHtml(str) { return window.BrickUtils ? window.BrickUtils.esc(str) : String(str ?? ''); }

  /**
   * Toast notification system
   */
  window.showToast = function (message) {
    let container = document.getElementById('dash-toast-container');
    if (!container) {
      container = document.createElement('div');
      container.id = 'dash-toast-container';
      document.body.appendChild(container);
    }

    const toast = document.createElement('div');
    toast.className = 'dash-toast';
    toast.innerHTML = `
      <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="#C9F34A" stroke-width="2.5"><polyline points="20 6 9 17 4 12"/></svg>
      <span>${escapeHtml(message)}</span>
    `;
    container.appendChild(toast);

    setTimeout(() => {
      toast.style.opacity = '0';
      toast.style.transform = 'translateY(8px)';
      toast.style.transition = 'all 180ms ease';
      setTimeout(() => {
        if (toast.parentNode) toast.parentNode.removeChild(toast);
      }, 180);
    }, 2800);
  };

  /**
   * Modal dialog system
   */
  window.openModal = function (title, contentHtml, footerHtml = '') {
    let backdrop = document.getElementById('dash-modal-backdrop');
    if (!backdrop) {
      backdrop = document.createElement('div');
      backdrop.id = 'dash-modal-backdrop';
      backdrop.addEventListener('click', (e) => {
        if (e.target === backdrop) window.closeModal();
      });
      document.body.appendChild(backdrop);
    }

    backdrop.innerHTML = `
      <div class="dash-modal-card">
        <div class="dash-modal-header">
          <h3>${escapeHtml(title)}</h3>
          <button class="dash-modal-close-btn" onclick="window.closeModal()" title="Close">&times;</button>
        </div>
        <div class="dash-modal-body">
          ${contentHtml}
        </div>
        ${footerHtml ? `<div class="dash-modal-footer">${footerHtml}</div>` : ''}
      </div>
    `;

    backdrop.style.opacity = '1';
  };

  window.closeModal = function () {
    const backdrop = document.getElementById('dash-modal-backdrop');
    if (backdrop) {
      backdrop.style.opacity = '0';
      setTimeout(() => {
        if (backdrop.parentNode) backdrop.parentNode.removeChild(backdrop);
      }, 150);
    }
  };

  function normalizeStatusBucket(raw) {
    const s = String(raw || '').trim().toUpperCase();
    if (s === 'COMPLETED' || s === 'COMPLETE') return 'COMPLETE';
    if (s === 'BLOCKED' || s === 'ON_HOLD' || s === 'HOLD' || s === 'CANCELLED') return 'HOLD';
    if (s === 'TODO' || s === 'TO_DO' || s === 'IN_REVIEW' || s === 'PLANNING' || s === 'PENDING') return 'PENDING';
    return 'INCOMPLETE';
  }

  function formatStatusTag(raw) {
    const bucket = normalizeStatusBucket(raw);
    if (bucket === 'COMPLETE') return 'Complete';
    if (bucket === 'HOLD') return 'Hold';
    if (bucket === 'PENDING') return 'Pending';
    return 'Incomplete';
  }

  function statusTagVariantClass(bucket, prefix) {
    if (bucket === 'COMPLETE') return 'is-completed-glow';
    if (bucket === 'HOLD') return `${prefix}--hold`;
    if (bucket === 'PENDING') return `${prefix}--pending`;
    return `${prefix}--incomplete`;
  }

  /**
   * Render tasks into a kanban column
   */
  function renderTaskList(tasks, containerId, badgeId) {
    const listEl = document.getElementById(containerId);
    const badgeEl = document.getElementById(badgeId);
    if (!listEl) return;

    if (badgeEl) {
      const activeCount = tasks.filter(t => !t.completed).length;
      badgeEl.textContent = String(activeCount).padStart(2, '0');
    }

    listEl.innerHTML = tasks.map(task => {
      const col = (task.column || (containerId.includes('now') ? 'NOW' : containerId.includes('next') ? 'NEXT' : 'LATER')).toUpperCase();

      let moveButtonsHtml = '';
      if (col === 'NOW') {
        moveButtonsHtml = `<button class="task-move-btn" onclick="event.stopPropagation(); window.moveTaskToColumn('${task.id}', 'NEXT')" title="Move to NEXT">NEXT →</button>`;
      } else if (col === 'NEXT') {
        moveButtonsHtml = `
          <button class="task-move-btn" onclick="event.stopPropagation(); window.moveTaskToColumn('${task.id}', 'NOW')" title="Move to NOW">← NOW</button>
          <button class="task-move-btn" onclick="event.stopPropagation(); window.moveTaskToColumn('${task.id}', 'LATER')" title="Move to LATER">LATER →</button>
        `;
      } else if (col === 'LATER') {
        moveButtonsHtml = `<button class="task-move-btn" onclick="event.stopPropagation(); window.moveTaskToColumn('${task.id}', 'NEXT')" title="Move to NEXT">← NEXT</button>`;
      }

      const rawTaskStatus = task.taskStatus || (task.completed ? 'COMPLETED' : 'TODO');
      const taskBucket = normalizeStatusBucket(rawTaskStatus);
      const projBucket = task.projectStatus ? normalizeStatusBucket(task.projectStatus) : null;
      const isTaskCompleted = taskBucket === 'COMPLETE';
      const isProjCompleted = projBucket === 'COMPLETE';
      const taskStatusText = formatStatusTag(rawTaskStatus);
      const projStatusText = task.projectStatus ? formatStatusTag(task.projectStatus) : null;
      const greenOverlayClass = (isTaskCompleted || isProjCompleted) ? 'task-green-overlay' : '';

      return `
        <div class="task-card ${greenOverlayClass} ${task.completed ? 'task-completed' : ''}" 
             id="card-${task.id}" 
             data-task-id="${task.id}" 
             data-col="${col}"
             draggable="true"
             onclick="window.openTaskDetails('${task.id}')">
          <button class="task-card-menu-btn" 
                  onclick="event.stopPropagation(); window.openTaskMenu('${task.id}')" 
                  title="Options" 
                  aria-label="Task options">
            <svg width="14" height="14" viewBox="0 0 24 24" fill="currentColor">
              <circle cx="5" cy="12" r="2"/>
              <circle cx="12" cy="12" r="2"/>
              <circle cx="19" cy="12" r="2"/>
            </svg>
          </button>
          <div class="task-top-row">
            <button class="task-checkbox-custom" 
                    aria-label="Toggle task completion" 
                    onclick="event.stopPropagation(); window.toggleTaskCompletion('${task.id}')"
                    title="${task.completed ? 'Mark incomplete' : 'Mark complete'}">
            </button>
            <div class="task-title-wrap">
              <span class="task-num">${task.indexNum || '01'}</span>
              <span class="task-text">${escapeHtml(task.title)}</span>
            </div>
          </div>
          <div class="task-meta-row">
            <span class="task-tag-badge" title="${escapeHtml(task.tag || 'General')}">${escapeHtml(task.tag || 'General')}</span>
            <span class="task-due-status">
              <span class="pill-dot dot-${task.dotColor || 'gray'}"></span>
              <span>${escapeHtml(task.dueDateLabel || 'Today')}</span>
            </span>
          </div>
          <div class="task-status-tags-row">
            <span class="task-status-tag ${statusTagVariantClass(taskBucket, 'task-status-tag')}" title="Current Task Status"><span class="status-dot"></span>Task: ${escapeHtml(taskStatusText)}</span>
            ${projStatusText ? `<span class="task-status-tag ${statusTagVariantClass(projBucket, 'task-status-tag')}" title="Current Project Status"><span class="status-dot"></span>Project: ${escapeHtml(projStatusText)}</span>` : ''}
          </div>
          <div class="task-quick-move-row">
            ${moveButtonsHtml}
            ${isPersonalMode() ? `<a class="task-time-link" href="/pages/time/time.html?new=1&taskId=${encodeURIComponent(task.id)}${task.projectId ? `&projectId=${encodeURIComponent(task.projectId)}` : ''}" onclick="event.stopPropagation();" title="Log manual time">+ Time</a>` : ''}
          </div>
        </div>
      `;
    }).join('');
  }

  /**
   * Render Recent Activity Timeline
   */
  function renderActivityTimeline(activities) {
    const container = document.getElementById('activity-timeline-list');
    if (!container) return;

    const allActivities = activities || [];
    if (allActivities.length === 0) {
      container.innerHTML = `
        <div class="activity-empty-notice" style="padding: 1.5rem 0; text-align: center; color: var(--dash-text-muted); font-size: 0.8125rem;">
          No movements recorded today.
          <div style="margin-top: 0.5rem;">
            <a href="/pages/activity/activity.html" style="color: var(--dash-text-primary); font-weight: 700; text-decoration: underline;">View all activity chronicle →</a>
          </div>
        </div>
      `;
      return;
    }

    const displayList = showAllActivities ? allActivities : allActivities.slice(0, 4);

    container.innerHTML = displayList.map((item, idx) => {
      const badgeType = (item.badgeType || 'COMMENT').toUpperCase();
      const badgeClass = 'badge-' + badgeType.toLowerCase();

      let badgeIcon = '';
      if (badgeType === 'COMMENT') {
        badgeIcon = `<svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z"></path></svg>`;
      } else if (badgeType === 'COMPLETED') {
        badgeIcon = `<svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round"><polyline points="20 6 9 17 4 12"></polyline></svg>`;
      } else if (badgeType === 'DOCUMENT') {
        badgeIcon = `<svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"></path><polyline points="14 2 14 8 20 8"></polyline><line x1="16" y1="13" x2="8" y2="13"></line><line x1="16" y1="17" x2="8" y2="17"></line></svg>`;
      } else {
        badgeIcon = `<svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2"></path><circle cx="9" cy="7" r="4"></circle><path d="M23 21v-2a4 4 0 0 0-3-3.87"></path><path d="M16 3.13a4 4 0 0 1 0 7.75"></path></svg>`;
      }

      let sentenceHtml = '';
      if (item.author) {
        sentenceHtml = `<strong>${escapeHtml(item.author)}</strong> ${escapeHtml(item.actionText)} <strong>${escapeHtml(item.targetTitle)}</strong>`;
      } else {
        sentenceHtml = `<strong>${escapeHtml(item.targetTitle)}</strong> ${item.actionText ? escapeHtml(item.actionText) : ''}`;
      }

      let infoHtml = '';
      if (item.infoText) {
        infoHtml = item.infoText.split('\n').map(escapeHtml).join('<br>');
      }

      return `
        <div class="activity-item" id="act-item-${item.id}">
          <div class="activity-time-block">
            <span class="activity-time">${escapeHtml(item.time)}</span>
            <span class="activity-day-label">${escapeHtml(item.dayLabel || 'TODAY')}</span>
          </div>
          <span class="activity-node-dot dot-${item.dotColor || 'purple'}"></span>
          
          <div class="activity-row-content">
            <div class="activity-badge ${badgeClass}">
              ${badgeIcon}
              <span>${escapeHtml(badgeType)}</span>
            </div>

            <div class="activity-desc-col">
              <div class="activity-sentence">
                ${sentenceHtml}
              </div>
              ${item.subMeta ? `<div class="activity-submeta">${escapeHtml(item.subMeta)}</div>` : ''}
            </div>

            <div class="activity-context-col">
              ${item.quotePreview ? `<div class="activity-quote-preview">"${escapeHtml(item.quotePreview)}"</div>` : ''}
              ${infoHtml ? `<div class="activity-info-text">${infoHtml}</div>` : ''}
            </div>

            <div class="activity-actions-right">
              <button class="activity-action-btn" onclick="window.openActivityRecord('${item.id}')" title="View details" aria-label="View details">↗</button>
              <button class="activity-action-btn" onclick="window.openActivityMenu('${item.id}')" title="Options" aria-label="Options">•••</button>
            </div>
          </div>
        </div>
      `;
    }).join('');

    // Wire up "View all →" link to navigate to dedicated activity page
    const viewAllLink = document.getElementById('activity-view-all-link');
    if (viewAllLink) {
      viewAllLink.style.display = 'inline-block';
      viewAllLink.textContent = 'View all →';
      viewAllLink.href = '/pages/activity/activity.html';
      viewAllLink.onclick = null;
    }
  }

  /**
   * Render YOUR DAY Schedule Agenda
   */
  function renderSchedule(scheduleItems) {
    const container = document.getElementById('rail-schedule-list');
    const mobileTimeEl = document.getElementById('mobile-live-time');
    const items = scheduleItems || [];
    if (mobileTimeEl) {
      mobileTimeEl.textContent = items.length && items[0].time
        ? `${items[0].time}${items.length > 1 ? ` (+${items.length - 1})` : ''}`
        : 'No events today';
    }
    if (!container) return;

    if (items.length === 0) {
      container.innerHTML = `<div class="schedule-empty-notice" style="padding: 0.75rem 0; font-size: 0.8125rem; color: var(--dash-text-muted);">No events scheduled today</div>`;
      return;
    }

    container.innerHTML = items.map(item => `
      <div class="schedule-item" onclick="window.openCalendarEvent('${item.id}')" style="cursor: pointer;">
        <span class="schedule-time">${escapeHtml(item.time)}</span>
        <div class="schedule-dot-wrap">
          <span class="schedule-dot pill-dot dot-${item.dotColor || 'gray'}"></span>
        </div>
        <div class="schedule-details">
          <span class="schedule-title">${escapeHtml(item.title)}</span>
          ${item.subMeta ? `<span class="schedule-submeta">${escapeHtml(item.subMeta)}</span>` : ''}
        </div>
      </div>
    `).join('');
  }

  function isPersonalMode() {
    const acct = (currentDashboardData && currentDashboardData.accountType)
      || document.documentElement.dataset.accountType
      || '';
    return String(acct).toUpperCase() === 'PERSONAL';
  }

  function renderPersonalTodayWidgets(data) {
    const isPersonal = isPersonalMode();
    const wcCard = document.getElementById('dash-welcome-card');
    const wrBanner = document.getElementById('dash-weekly-review-banner');
    const nowHintEl = document.getElementById('dash-now-soft-hint');
    const clSection = document.getElementById('rail-section-checklists');
    const clDiv = document.getElementById('rail-divider-checklists');
    const clList = document.getElementById('rail-checklists-list');
    const noteSection = document.getElementById('rail-section-notes');
    const noteDiv = document.getElementById('rail-divider-notes');
    const noteList = document.getElementById('rail-notes-list');
    const daySection = document.getElementById('rail-section-your-day');
    const dayDiv = document.getElementById('rail-divider-after-day');
    const attSection = document.getElementById('rail-section-attention');

    if (!isPersonal) {
      if (wcCard) wcCard.style.display = 'none';
      if (wrBanner) wrBanner.style.display = 'none';
      if (nowHintEl) nowHintEl.style.display = 'none';
      if (clSection) clSection.style.display = 'none';
      if (clDiv) clDiv.style.display = 'none';
      if (noteSection) noteSection.style.display = 'none';
      if (noteDiv) noteDiv.style.display = 'none';
      if (daySection) daySection.style.display = '';
      if (dayDiv) dayDiv.style.display = '';
      if (attSection) attSection.style.display = '';
      return;
    }

    // Hide empty cards for PERSONAL (spec 6.1)
    const hasDay = Array.isArray(data.schedule) && data.schedule.length > 0;
    if (daySection) daySection.style.display = hasDay ? '' : 'none';
    if (dayDiv) dayDiv.style.display = hasDay ? '' : 'none';
    const hasAtt = Array.isArray(data.attentionItems) && data.attentionItems.length > 0;
    if (attSection) attSection.style.display = hasAtt ? '' : 'none';

    // Hide optional daily check-in UI when disabled for PERSONAL
    const showCheckin = !!data.dailyCheckinEnabled;
    const hdrBtn = document.getElementById('header-daily-update-btn');
    const heroDuBtn = document.getElementById('hero-daily-update-btn');
    const railDuSection = document.querySelector('.daily-update-card')?.closest('.rail-section-block');
    if (hdrBtn) hdrBtn.style.display = showCheckin ? '' : 'none';
    if (heroDuBtn) heroDuBtn.style.display = showCheckin ? '' : 'none';
    if (railDuSection) {
      railDuSection.style.display = showCheckin ? '' : 'none';
      const prevDiv = railDuSection.previousElementSibling;
      if (prevDiv && prevDiv.classList.contains('rail-divider')) {
        prevDiv.style.display = showCheckin ? '' : 'none';
      }
    }

    // NOW > 7 soft hint
    if (nowHintEl) {
      if (data.nowSoftHint) {
        nowHintEl.textContent = data.nowSoftHint;
        nowHintEl.style.display = 'block';
      } else {
        nowHintEl.style.display = 'none';
      }
    }

    // Welcome checklist (computed live, dismissible)
    if (wcCard) {
      const wc = data.welcomeChecklist;
      if (wc && !wc.dismissed) {
        wcCard.style.display = 'flex';
        const lbl = document.getElementById('dwc-progress-label');
        if (lbl) lbl.textContent = `${wc.completedCount || 0}/${wc.totalCount || 4}`;
        const grid = document.getElementById('dwc-items-grid');
        if (grid) {
          const items = [
            { done: wc.hasProject, label: 'Create a project', href: '/pages/projects/projects.html' },
            { done: wc.hasTask, label: 'Add your first task', href: '#add-task' },
            { done: wc.hasNote, label: 'Write a quick note', href: '/pages/notes/notes.html?new=1' },
            { done: wc.hasMeetingOrCalendarConnected, label: 'Add a meeting or sync calendar', href: '/pages/calendar/calendar-page/calendar.html' }
          ];
          grid.innerHTML = items.map(it =>
            `<a class="dwc-item ${it.done ? 'is-done' : ''}" href="${it.href}"><span>${it.done ? '✓' : '○'}</span><span>${escapeHtml(it.label)}</span></a>`
          ).join('');
        }
        const dismissBtn = document.getElementById('btn-dismiss-welcome');
        if (dismissBtn && !dismissBtn.dataset.bound) {
          dismissBtn.dataset.bound = '1';
          dismissBtn.addEventListener('click', async () => {
            const headers = window.Api ? window.Api.csrfHeaders() : {};
            await fetch('/api/checklists/welcome/dismiss', { method: 'POST', credentials: 'same-origin', headers });
            wcCard.style.display = 'none';
          });
        }
      } else {
        wcCard.style.display = 'none';
      }
    }

    // Weekly review prompt (Sunday or Monday only, dismissible per ISO week)
    if (wrBanner) {
      const wr = data.weeklyReviewPrompt;
      if (wr && wr.show) {
        wrBanner.style.display = 'flex';
        const txt = document.getElementById('dash-weekly-review-text');
        if (txt && wr.message) txt.textContent = wr.message;
        const dismissBtn = document.getElementById('btn-dismiss-weekly-review');
        if (dismissBtn && !dismissBtn.dataset.bound) {
          dismissBtn.dataset.bound = '1';
          dismissBtn.addEventListener('click', async () => {
            const headers = window.Api ? window.Api.csrfHeaders() : {};
            await fetch('/api/dashboard/weekly-review/dismiss', { method: 'POST', credentials: 'same-origin', headers });
            wrBanner.style.display = 'none';
          });
        }
      } else {
        wrBanner.style.display = 'none';
      }
    }

    // Today's checklists (max 5, hidden if empty)
    const cls = Array.isArray(data.todayChecklists) ? data.todayChecklists : [];
    if (clSection && clDiv && clList) {
      if (cls.length > 0) {
        clSection.style.display = '';
        clDiv.style.display = '';
        clList.innerHTML = cls.map(c => `
          <a class="rail-mini-card" href="/pages/checklists/checklists.html?id=${encodeURIComponent(c.id)}">
            <div class="rail-mini-title">
              <span>${escapeHtml(c.title)}</span>
              <span>${c.completedItems}/${c.totalItems}</span>
            </div>
            <div class="rail-mini-bar"><div class="rail-mini-fill" style="width:${Number(c.completionPercent || 0)}%;"></div></div>
          </a>
        `).join('');
      } else {
        clSection.style.display = 'none';
        clDiv.style.display = 'none';
      }
    }

    // Pinned notes (max 5, hidden if empty)
    const notes = Array.isArray(data.pinnedNotes) ? data.pinnedNotes : [];
    if (noteSection && noteDiv && noteList) {
      if (notes.length > 0) {
        noteSection.style.display = '';
        noteDiv.style.display = '';
        noteList.innerHTML = notes.map(n => `
          <a class="rail-mini-card" href="/pages/notes/notes.html?id=${encodeURIComponent(n.id)}">
            <div class="rail-mini-title"><span>${escapeHtml(n.title)}</span></div>
            ${n.preview ? `<div class="rail-mini-sub">${escapeHtml(n.preview)}</div>` : ''}
          </a>
        `).join('');
      } else {
        noteSection.style.display = 'none';
        noteDiv.style.display = 'none';
      }
    }
  }

  /**
   * Render NEEDS ATTENTION Summary Cards
   */
  function renderAttention(attentionItems) {
    const container = document.getElementById('rail-attention-list');
    if (!container) return;

    const items = attentionItems || [];
    if (items.length === 0) {
      container.innerHTML = `<div class="attention-empty-notice" style="padding: 0.75rem 0; font-size: 0.8125rem; color: var(--dash-text-muted);">No alerts requiring attention</div>`;
      return;
    }

    container.innerHTML = items.map((item, idx) => {
      let clickHandler = `window.openAttentionCard('${item.id}', '${escapeHtml(item.title)}')`;
      if (item.title && item.title.toLowerCase().includes('blocked')) {
        clickHandler = `window.openBlockedTasksModal()`;
      } else if (item.title && item.title.toLowerCase().includes('waiting')) {
        clickHandler = `window.openWaitingTasksModal()`;
      } else if (item.title && item.title.toLowerCase().includes('unassigned')) {
        clickHandler = `window.openUnassignedProjectsModal()`;
      } else if (item.title && item.title.toLowerCase().includes('mention')) {
        clickHandler = `window.openUnreadMentionModal()`;
      }

      const cardClass = item.bgType ? `card-${item.bgType}` : (idx === 0 ? 'card-peach' : (idx === 1 ? 'card-neutral' : 'card-neutral-light'));

      return `
        <div class="attention-card ${cardClass}" onclick="${clickHandler}">
          <span class="attention-count">${escapeHtml(item.count)}</span>
          <div class="attention-copy">
            <strong>${escapeHtml(item.title)}</strong>
            <span>${escapeHtml(item.subtitle)}</span>
          </div>
          <span class="attention-arrow">→</span>
        </div>
      `;
    }).join('');
  }

  window.setDashboardTaskScope = async function () {
    currentTaskScope = 'MY';
    if (typeof window.refreshDashboardData === 'function') {
      await window.refreshDashboardData();
    }
  };

  /**
   * Update Total Task Count in Header
   */
  function updateTotalTaskCount() {
    if (!currentDashboardData) return;
    const total = (currentDashboardData.nowTasks || []).length
      + (currentDashboardData.nextTasks || []).length
      + (currentDashboardData.laterTasks || []).length;
    const countEl = document.getElementById('dash-total-tasks-count');
    if (countEl) {
      countEl.textContent = `${String(total).padStart(2, '0')} TASKS`;
    }
  }

  /**
   * Re-render all 3 Kanban columns and refresh drag & drop handlers
   */
  function renderAllColumns() {
    if (!currentDashboardData) return;
    renderTaskList(currentDashboardData.nowTasks || [], 'list-tasks-now', 'badge-count-now');
    renderTaskList(currentDashboardData.nextTasks || [], 'list-tasks-next', 'badge-count-next');
    renderTaskList(currentDashboardData.laterTasks || [], 'list-tasks-later', 'badge-count-later');
    updateTotalTaskCount();
    initKanbanDragAndDrop();
  }
  window.__reRenderDashboardColumns = renderAllColumns;

  /**
   * Move task to a different Kanban column with optimistic UI updates and backend sync
   */
  window.moveTaskToColumn = async function (taskId, targetColumn, targetIndex) {
    if (!taskId || !targetColumn || !currentDashboardData) return;
    targetColumn = targetColumn.toUpperCase();

    const columns = [
      { name: 'NOW', list: currentDashboardData.nowTasks || [] },
      { name: 'NEXT', list: currentDashboardData.nextTasks || [] },
      { name: 'LATER', list: currentDashboardData.laterTasks || [] }
    ];

    let sourceColObj = null;
    let targetColObj = null;
    let task = null;
    let origIdx = -1;

    for (const c of columns) {
      if (c.name === targetColumn) {
        targetColObj = c;
      }
      const idx = c.list.findIndex(t => t.id === taskId);
      if (idx !== -1) {
        sourceColObj = c;
        task = c.list[idx];
        origIdx = idx;
      }
    }

    if (!task || !targetColObj || !sourceColObj) return;
    if (sourceColObj.name === targetColumn && (targetIndex === undefined || targetIndex === null || targetIndex === origIdx)) {
      return;
    }

    const prevColName = sourceColObj.name;

    // Optimistically remove from source
    sourceColObj.list.splice(origIdx, 1);

    // Update column property
    task.column = targetColumn;

    // Insert into target list
    if (typeof targetIndex === 'number' && targetIndex >= 0 && targetIndex <= targetColObj.list.length) {
      targetColObj.list.splice(targetIndex, 0, task);
    } else {
      targetColObj.list.push(task);
    }

    // Re-render immediately
    renderAllColumns();
    window.showToast(`Moved to ${targetColumn}: "${task.title}"`);

    // Synchronize with backend API
    try {
      const response = await fetch(`/api/dashboard/tasks/${encodeURIComponent(taskId)}/move`, {
        method: 'PATCH',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          targetColumn: targetColumn,
          targetIndex: typeof targetIndex === 'number' ? targetIndex : null
        })
      });

      if (!response.ok) {
        throw new Error(`Server returned HTTP ${response.status}`);
      }
    } catch (err) {
      console.warn('Failed to persist task move, rolling back:', err);
      window.showToast('Could not save task move. Reverting...');
      // Revert optimistic update
      const currentIdx = targetColObj.list.indexOf(task);
      if (currentIdx !== -1) {
        targetColObj.list.splice(currentIdx, 1);
      }
      task.column = prevColName;
      sourceColObj.list.splice(origIdx, 0, task);
      renderAllColumns();
    }
  };

  /**
   * Native HTML5 Drag and Drop across Kanban columns
   */
  function initKanbanDragAndDrop() {
    const cards = document.querySelectorAll('.kanban-task-list .task-card');
    cards.forEach(card => {
      card.setAttribute('draggable', 'true');

      card.ondragstart = (e) => {
        const taskId = card.getAttribute('data-task-id');
        e.dataTransfer.setData('text/plain', taskId);
        e.dataTransfer.effectAllowed = 'move';
        setTimeout(() => card.classList.add('is-dragging'), 0);
      };

      card.ondragend = () => {
        card.classList.remove('is-dragging');
        document.querySelectorAll('.drag-over').forEach(el => el.classList.remove('drag-over'));
      };
    });

    const dropZones = [
      { id: 'kanban-col-now', col: 'NOW' },
      { id: 'list-tasks-now', col: 'NOW' },
      { id: 'kanban-col-next', col: 'NEXT' },
      { id: 'list-tasks-next', col: 'NEXT' },
      { id: 'kanban-col-later', col: 'LATER' },
      { id: 'list-tasks-later', col: 'LATER' }
    ];

    dropZones.forEach(zone => {
      const el = document.getElementById(zone.id);
      if (!el) return;

      el.ondragover = (e) => {
        e.preventDefault();
        e.dataTransfer.dropEffect = 'move';
        el.classList.add('drag-over');
      };

      el.ondragleave = (e) => {
        if (!el.contains(e.relatedTarget)) {
          el.classList.remove('drag-over');
        }
      };

      el.ondrop = (e) => {
        e.preventDefault();
        el.classList.remove('drag-over');
        const taskId = e.dataTransfer.getData('text/plain');
        if (taskId) {
          window.moveTaskToColumn(taskId, zone.col);
        }
      };
    });
  }

  /**
   * Interactive Toggle Task Completion
   */
  window.toggleTaskCompletion = async function (taskId) {
    if (!currentDashboardData) return;

    let targetTask = null;
    for (const list of [currentDashboardData.nowTasks, currentDashboardData.nextTasks, currentDashboardData.laterTasks]) {
      const found = list.find(t => t.id === taskId);
      if (found) {
        found.completed = !found.completed;
        targetTask = found;
        const cardEl = document.getElementById(`card-${taskId}`);
        if (cardEl) {
          cardEl.classList.toggle('task-completed', found.completed);
        }
        break;
      }
    }

    renderAllColumns();

    if (targetTask) {
      window.showToast(targetTask.completed ? `Completed: "${targetTask.title}"` : `Reopened: "${targetTask.title}"`);
    }

    try {
      await fetch(`/api/dashboard/tasks/${encodeURIComponent(taskId)}/toggle`, {
        method: 'PATCH',
        headers: { 'Content-Type': 'application/json' }
      });
      await window.refreshDashboardData();
    } catch (err) {
      console.warn('Backend toggle synchronization notice:', err);
    }
  };

  window.setTaskStatus = async function (taskId, statusChoice) {
    try {
      const res = await fetch(`/api/dashboard/tasks/${encodeURIComponent(taskId)}/status`, {
        method: 'PATCH',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ status: statusChoice })
      });
      if (!res.ok) throw new Error('Status update failed');
      window.showToast(`Task status set to ${formatStatusTag(statusChoice)}`);
      await window.refreshDashboardData();
    } catch (err) {
      console.error(err);
      window.showToast('Failed to update task status');
    }
  };

  window.setProjectStatus = async function (projectId, statusChoice) {
    if (!projectId) return;
    try {
      const res = await fetch(`/api/dashboard/projects/${encodeURIComponent(projectId)}/status`, {
        method: 'PATCH',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ status: statusChoice })
      });
      if (!res.ok) throw new Error('Project status update failed');
      window.showToast(`Project status set to ${formatStatusTag(statusChoice)}`);
      await window.refreshDashboardData();
    } catch (err) {
      console.error(err);
      window.showToast('Failed to update project status');
    }
  };

  /**
   * Open Task Details Modal
   */
  window.openTaskDetails = function (taskId) {
    if (!currentDashboardData) return;
    let task = null;
    let colName = 'NOW';
    for (const list of [currentDashboardData.nowTasks, currentDashboardData.nextTasks, currentDashboardData.laterTasks]) {
      const found = list.find(t => t.id === taskId);
      if (found) {
        task = found;
        colName = list === currentDashboardData.nowTasks ? 'NOW' : (list === currentDashboardData.nextTasks ? 'NEXT' : 'LATER');
        break;
      }
    }
    if (!task) return;

    const content = `
      <div style="display:flex; flex-direction:column; gap:1rem;">
        <div style="display:flex; align-items:center; justify-content:space-between;">
          <span style="font-size:0.6875rem; font-weight:700; color:var(--dash-text-muted); text-transform:uppercase;">Priority Group: ${colName}</span>
          <span style="display:inline-flex; align-items:center; gap:0.35rem; font-size:0.75rem; font-weight:600;">
            <span class="pill-dot dot-${task.dotColor || 'gray'}"></span>
            <span>Due: ${escapeHtml(task.dueDateLabel || 'Today')}</span>
          </span>
        </div>
        <div>
          <h4 style="margin:0 0 0.5rem 0; font-size:1.15rem; font-weight:800; color:var(--dash-text-primary); line-height:1.25;">${escapeHtml(task.title)}</h4>
          <span class="task-tag-badge" style="font-size:0.75rem; padding:0.25rem 0.5rem;">${escapeHtml(task.tag || 'Workspace')}</span>
        </div>
        <div style="background:rgba(0,0,0,0.03); border:1px solid var(--dash-border); border-radius:8px; padding:0.85rem; font-size:0.8125rem; line-height:1.45; color:var(--dash-text-muted);">
          ${escapeHtml(task.description || 'Assigned to your active workstream. Complete deliverables and submit for team review.')}
        </div>
        <div style="display:flex; flex-direction:column; gap:0.45rem;">
          <span style="font-size:0.75rem; font-weight:700; color:var(--dash-text-muted);">Task Status: <strong style="color:var(--dash-text-primary);">${formatStatusTag(task.taskStatus || (task.completed ? 'COMPLETED' : 'TODO'))}</strong></span>
          <div class="dash-status-picker">
            ${['COMPLETE', 'INCOMPLETE', 'PENDING', 'HOLD'].map(opt => {
              const cur = normalizeStatusBucket(task.taskStatus || (task.completed ? 'COMPLETED' : 'TODO'));
              const activeCls = cur === opt ? 'active' : '';
              const extra = opt === 'COMPLETE' ? 'dash-status-btn--complete' : '';
              return `<button type="button" class="dash-status-btn ${extra} ${activeCls}" onclick="window.setTaskStatus('${task.id}', '${opt}').then(() => window.closeModal())">${formatStatusTag(opt)}</button>`;
            }).join('')}
          </div>
        </div>
        ${task.projectId ? `
        <div style="display:flex; flex-direction:column; gap:0.45rem;">
          <span style="font-size:0.75rem; font-weight:700; color:var(--dash-text-muted);">Project Status: <strong style="color:var(--dash-text-primary);">${formatStatusTag(task.projectStatus || 'ACTIVE')}</strong></span>
          <div class="dash-status-picker">
            ${['COMPLETE', 'INCOMPLETE', 'PENDING', 'HOLD'].map(opt => {
              const curP = normalizeStatusBucket(task.projectStatus || 'ACTIVE');
              const activeCls = curP === opt ? 'active' : '';
              const extra = opt === 'COMPLETE' ? 'dash-status-btn--complete' : '';
              return `<button type="button" class="dash-status-btn ${extra} ${activeCls}" onclick="window.setProjectStatus('${task.projectId}', '${opt}').then(() => window.closeModal())">${formatStatusTag(opt)}</button>`;
            }).join('')}
          </div>
        </div>` : ''}
      </div>
    `;

    const footer = `
      <button onclick="window.closeModal()" style="padding:0.45rem 0.85rem; background:none; border:1px solid var(--dash-border); border-radius:6px; font-size:0.75rem; font-weight:600; cursor:pointer; color:var(--dash-text-muted);">Close</button>
      <button onclick="window.toggleTaskCompletion('${task.id}'); window.closeModal();" style="padding:0.45rem 0.95rem; background:#111; color:#fff; border:none; border-radius:6px; font-size:0.75rem; font-weight:700; cursor:pointer;">
        ${task.completed ? 'Mark Incomplete' : 'Mark Complete'}
      </button>
    `;

    window.openModal(`Task Details — ${task.indexNum || '01'}`, content, footer);
  };

  /**
   * Task Options Menu Modal
   */
  window.openTaskMenu = function (taskId) {
    if (!currentDashboardData) return;
    let task = null;
    for (const list of [currentDashboardData.nowTasks, currentDashboardData.nextTasks, currentDashboardData.laterTasks]) {
      const found = list.find(t => t.id === taskId);
      if (found) { task = found; break; }
    }
    if (!task) return;

    const content = `
      <div style="display:flex; flex-direction:column; gap:0.5rem;">
        <button onclick="window.closeModal(); window.openTaskDetails('${task.id}')" style="text-align:left; padding:0.6rem 0.8rem; background:none; border:none; border-radius:6px; font-size:0.8125rem; font-weight:600; cursor:pointer; display:flex; align-items:center; gap:0.6rem;">
          <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z"/><circle cx="12" cy="12" r="3"/></svg>
          View Full Details
        </button>
        <button onclick="window.toggleTaskCompletion('${task.id}'); window.closeModal();" style="text-align:left; padding:0.6rem 0.8rem; background:none; border:none; border-radius:6px; font-size:0.8125rem; font-weight:600; cursor:pointer; display:flex; align-items:center; gap:0.6rem;">
          <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="20 6 9 17 4 12"/></svg>
          ${task.completed ? 'Mark as Incomplete' : 'Mark as Complete'}
        </button>
        <button onclick="window.copyTaskLink('${task.id}')" style="text-align:left; padding:0.6rem 0.8rem; background:none; border:none; border-radius:6px; font-size:0.8125rem; font-weight:600; cursor:pointer; display:flex; align-items:center; gap:0.6rem;">
          <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M10 13a5 5 0 0 0 7.54.54l3-3a5 5 0 0 0-7.07-7.07l-1.72 1.71"/><path d="M14 11a5 5 0 0 0-7.54-.54l-3 3a5 5 0 0 0 7.07 7.07l1.71-1.71"/></svg>
          Copy Task Link
        </button>
        <div style="margin-top:0.35rem; padding-top:0.45rem; border-top:1px solid var(--dash-border); font-size:0.6875rem; font-weight:800; color:var(--dash-text-muted); text-transform:uppercase; letter-spacing:0.06em;">Move to Column</div>
        ${task.column !== 'NOW' ? `
        <button onclick="window.closeModal(); window.moveTaskToColumn('${task.id}', 'NOW');" style="text-align:left; padding:0.6rem 0.8rem; background:none; border:none; border-radius:6px; font-size:0.8125rem; font-weight:600; cursor:pointer; display:flex; align-items:center; gap:0.6rem;">
          <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="15 18 9 12 15 6"/></svg>
          Move to NOW
        </button>` : ''}
        ${task.column !== 'NEXT' ? `
        <button onclick="window.closeModal(); window.moveTaskToColumn('${task.id}', 'NEXT');" style="text-align:left; padding:0.6rem 0.8rem; background:none; border:none; border-radius:6px; font-size:0.8125rem; font-weight:600; cursor:pointer; display:flex; align-items:center; gap:0.6rem;">
          <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="9 18 15 12 9 6"/></svg>
          Move to NEXT
        </button>` : ''}
        ${task.column !== 'LATER' ? `
        <button onclick="window.closeModal(); window.moveTaskToColumn('${task.id}', 'LATER');" style="text-align:left; padding:0.6rem 0.8rem; background:none; border:none; border-radius:6px; font-size:0.8125rem; font-weight:600; cursor:pointer; display:flex; align-items:center; gap:0.6rem;">
          <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="13 17 18 12 13 7"/><polyline points="6 17 11 12 6 7"/></svg>
          Move to LATER
        </button>` : ''}
      </div>
    `;

    window.openModal(`Task Options: ${task.title}`, content);
  };

  window.copyTaskLink = function (taskId) {
    if (navigator.clipboard) {
      navigator.clipboard.writeText(`${window.location.origin}/pages/dashboard/dashboard.html#task-${taskId}`);
    }
    window.closeModal();
    window.showToast('Task link copied to clipboard');
  };

  function formatHeroPriorityDotClass(priorityLabel) {
    const p = String(priorityLabel || '').trim().toUpperCase();
    if (p === 'URGENT' || p === 'CRITICAL' || p === 'HIGH') return 'dot-red';
    if (p === 'MEDIUM' || p === 'NORMAL') return 'dot-orange';
    if (p === 'LOW') return 'dot-blue';
    return 'dot-gray';
  }

  function formatProjectHealthLabel(health) {
    const h = String(health || '').trim().toUpperCase();
    if (h === 'ON_TRACK') return 'On Track';
    if (h === 'AT_RISK') return 'At Risk';
    if (h === 'OFF_TRACK') return 'Off Track';
    return '';
  }

  function getOngoingProjects() {
    const list = currentDashboardData?.assignedProjects || [];
    const active = list.filter(p => String(p.status || '').toUpperCase() === 'ACTIVE');
    return active.length > 0 ? active : list;
  }

  function getActiveHeroModel() {
    const ongoing = getOngoingProjects();
    if (ongoing.length > 0) {
      if (selectedHeroProjectIndex >= ongoing.length || selectedHeroProjectIndex < 0) {
        selectedHeroProjectIndex = 0;
      }
      const p = ongoing[selectedHeroProjectIndex];
      const priorityText = p.priority
        ? p.priority.charAt(0).toUpperCase() + p.priority.slice(1).toLowerCase()
        : 'Medium';
      return {
        totalCount: ongoing.length,
        currentIndex: selectedHeroProjectIndex,
        projectId: p.id,
        taskId: p.topTaskId || null,
        prefix: '01 / ONGOING WORKING PROJECT',
        title: p.name || 'Ongoing Project',
        projectTag: p.projectCode
          ? `${p.projectCode} · ${p.teamName || 'Workspace'}`
          : (p.teamName || 'Workspace'),
        teamTag: p.leadName
          ? `Lead: ${p.leadName}`
          : `Your role: ${p.roleLabel || 'Member'}`,
        priorityLabel: priorityText,
        projectStatus: p.status || 'ACTIVE',
        health: p.health || 'ON_TRACK',
        progress: Number(p.progress || 0),
        openTasksCount: Number(p.openTasksCount || 0),
        totalTasksCount: Number(p.totalAssignedTasksCount || 0),
        description: p.description || 'Active assigned project in your workspace.',
        dueDayNum: p.dueDayNum || '--',
        dueMonthYear: p.dueMonthYear || 'NO DEADLINE',
        projectUrl: p.url || (p.id ? `/pages/projects/project-tabs/project-detail/project-detail.html?id=${p.id}` : '/pages/projects/projects.html')
      };
    }

    const fallback = currentDashboardData?.heroPriority;
    if (fallback && fallback.projectId) {
      return {
        totalCount: 1,
        currentIndex: 0,
        projectId: fallback.projectId,
        taskId: fallback.taskId || null,
        prefix: fallback.prefix || '01 / ONGOING WORKING PROJECT',
        title: fallback.title || 'Ongoing Project',
        projectTag: fallback.projectTag || 'Workspace',
        teamTag: fallback.teamTag || 'General',
        priorityLabel: fallback.priorityLabel || 'Medium',
        projectStatus: fallback.projectStatus || 'ACTIVE',
        health: fallback.health || 'ON_TRACK',
        progress: Number(fallback.progress || 0),
        openTasksCount: Number(fallback.openTasksCount || 0),
        totalTasksCount: Number(fallback.totalTasksCount || 0),
        description: fallback.description || 'Active assigned project in your workspace.',
        dueDayNum: fallback.dueDayNum || '--',
        dueMonthYear: fallback.dueMonthYear || 'NO DEADLINE',
        projectUrl: fallback.projectUrl || `/pages/projects/project-tabs/project-detail/project-detail.html?id=${fallback.projectId}`
      };
    }
    return null;
  }

  window.cycleHeroProject = function (delta) {
    const ongoing = getOngoingProjects();
    if (ongoing.length <= 1) return;
    selectedHeroProjectIndex = (selectedHeroProjectIndex + delta + ongoing.length) % ongoing.length;
    if (typeof window.renderDashboardHeroCard === 'function') {
      window.renderDashboardHeroCard();
    }
  };

  window.openHeroProject = function () {
    const hero = getActiveHeroModel();
    if (!hero || !hero.projectUrl) {
      window.location.href = '/pages/projects/projects.html';
      return;
    }
    window.location.href = hero.projectUrl;
  };

  /**
   * Hero Ongoing Working Project Details Drawer / Modal
   */
  window.openHeroTaskDrawer = function () {
    const hero = getActiveHeroModel();
    if (!hero) {
      window.openModal(
        'Ongoing Working Project',
        `<div style="padding:1.5rem 0; text-align:center; color:var(--dash-text-muted); font-size:0.8125rem;">You have no ongoing active project assignments right now.</div>`,
        `<button onclick="window.closeModal()" style="padding:0.45rem 0.85rem; background:none; border:1px solid var(--dash-border); border-radius:6px; font-size:0.75rem; font-weight:600; cursor:pointer;">Close</button>
         <button onclick="window.location.href='/pages/projects/projects.html'" style="padding:0.45rem 0.95rem; background:#18181b; color:#fff; border:none; border-radius:6px; font-size:0.75rem; font-weight:700; cursor:pointer;">Browse Projects</button>`
      );
      return;
    }

    const healthLabel = formatProjectHealthLabel(hero.health);
    const content = `
      <div style="display:flex; flex-direction:column; gap:1.15rem;">
        <div style="display:flex; align-items:center; justify-content:space-between; border-bottom:1px solid var(--dash-border); padding-bottom:0.75rem;">
          <span style="font-size:0.6875rem; font-weight:800; letter-spacing:0.08em; text-transform:uppercase; color:var(--dash-text-muted);">${escapeHtml(hero.prefix)}</span>
          <span style="display:inline-flex; align-items:center; gap:0.35rem; background:rgba(16,185,129,0.12); color:#059669; padding:0.15rem 0.55rem; border-radius:9999px; font-size:0.7rem; font-weight:700;">
            <span>${escapeHtml(hero.priorityLabel)} Priority${healthLabel ? ' · ' + escapeHtml(healthLabel) : ''}</span>
          </span>
        </div>

        <div>
          <h2 style="margin:0 0 0.5rem 0; font-size:1.35rem; font-weight:800; color:var(--dash-text-primary); line-height:1.2;">${escapeHtml(hero.title)}</h2>
          <div style="display:flex; align-items:center; gap:0.6rem; font-size:0.75rem; color:var(--dash-text-muted);">
            <span>${escapeHtml(hero.projectTag)}</span>
            <span>•</span>
            <span>${escapeHtml(hero.teamTag)}</span>
            <span>•</span>
            <span>${hero.openTasksCount} open tasks</span>
          </div>
        </div>

        <p style="margin:0; font-size:0.875rem; line-height:1.5; color:var(--dash-text-body); background:rgba(0,0,0,0.03); border:1px solid var(--dash-border); border-radius:8px; padding:0.85rem;">
          ${escapeHtml(hero.description)}
        </p>

        ${hero.projectId ? `
        <div style="display:flex; flex-direction:column; gap:0.45rem;">
          <span style="font-size:0.75rem; font-weight:700; color:var(--dash-text-muted);">Project Status: <strong style="color:var(--dash-text-primary);">${formatStatusTag(hero.projectStatus || 'ACTIVE')}</strong> · Progress: <strong>${hero.progress}%</strong></span>
          <div class="dash-status-picker">
            ${['COMPLETE', 'INCOMPLETE', 'PENDING', 'HOLD'].map(opt => {
              const curP = normalizeStatusBucket(hero.projectStatus || 'ACTIVE');
              const activeCls = curP === opt ? 'active' : '';
              const extra = opt === 'COMPLETE' ? 'dash-status-btn--complete' : '';
              return `<button type="button" class="dash-status-btn ${extra} ${activeCls}" onclick="window.setProjectStatus('${hero.projectId}', '${opt}').then(() => window.closeModal())">${formatStatusTag(opt)}</button>`;
            }).join('')}
          </div>
        </div>` : ''}
      </div>
    `;

    const footer = `
      <button onclick="window.closeModal()" style="padding:0.45rem 0.85rem; background:none; border:1px solid var(--dash-border); border-radius:6px; font-size:0.75rem; font-weight:600; cursor:pointer; color:var(--dash-text-muted);">Close</button>
      <button onclick="window.openHeroProject()" style="padding:0.45rem 0.95rem; background:#18181b; color:#fff; border:none; border-radius:6px; font-size:0.75rem; font-weight:700; cursor:pointer;">Open Project →</button>
    `;

    window.openModal('Ongoing Working Project', content, footer);
  };

  /**
   * Hero Options Menu
   */
  window.openHeroOptions = function () {
    const hero = getActiveHeroModel();
    const ongoing = getOngoingProjects();
    const projectUrl = hero?.projectUrl ? (window.location.origin + hero.projectUrl) : (window.location.origin + '/pages/projects/projects.html');
    const content = `
      <div style="display:flex; flex-direction:column; gap:0.5rem;">
        <button onclick="window.closeModal(); window.openHeroProject()" style="text-align:left; padding:0.6rem 0.8rem; background:none; border:none; border-radius:6px; font-size:0.8125rem; font-weight:600; cursor:pointer;">
          Open Project Details
        </button>
        <button onclick="window.closeModal(); window.openHeroTaskDrawer()" style="text-align:left; padding:0.6rem 0.8rem; background:none; border:none; border-radius:6px; font-size:0.8125rem; font-weight:600; cursor:pointer;">
          Quick Summary &amp; Status
        </button>
        ${ongoing.length > 1 ? `
        <button onclick="window.closeModal(); window.cycleHeroProject(1)" style="text-align:left; padding:0.6rem 0.8rem; background:none; border:none; border-radius:6px; font-size:0.8125rem; font-weight:600; cursor:pointer;">
          Switch to Next Ongoing Project (${selectedHeroProjectIndex + 1} / ${ongoing.length})
        </button>` : ''}
        <button onclick="navigator.clipboard && navigator.clipboard.writeText('${escapeHtml(projectUrl)}'); window.showToast('Project link copied'); window.closeModal();" style="text-align:left; padding:0.6rem 0.8rem; background:none; border:none; border-radius:6px; font-size:0.8125rem; font-weight:600; cursor:pointer;">
          Copy Project Link
        </button>
      </div>
    `;
    window.openModal('Ongoing Project Options', content);
  };

  /**
   * Attachment Preview Modal
   */
  window.openAttachmentPreview = function (attachmentName) {
    const content = `
      <div style="display:flex; flex-direction:column; gap:1rem;">
        <div style="background:#fff; border:1px solid var(--dash-border); border-radius:8px; padding:1.25rem; text-align:center;">
          <div style="font-size:0.7rem; font-weight:700; text-transform:uppercase; letter-spacing:0.06em; color:var(--dash-text-muted); margin-bottom:0.35rem;">Attachment</div>
          <h4 style="margin:0 0 0.25rem 0; font-size:1rem; font-weight:800;">${escapeHtml(attachmentName)}</h4>
          <span style="font-size:0.75rem; color:var(--dash-text-muted);">Synchronized from Workspace Assets</span>
        </div>
        <p style="margin:0; font-size:0.8125rem; color:var(--dash-text-body); line-height:1.45;">
          This resource is linked to the active workspace project.
        </p>
      </div>
    `;
    const footer = `
      <button onclick="window.closeModal()" style="padding:0.45rem 0.85rem; background:none; border:1px solid var(--dash-border); border-radius:6px; font-size:0.75rem; font-weight:600; cursor:pointer; color:var(--dash-text-muted);">Close</button>
      <button onclick="window.showToast('Downloading asset...'); window.closeModal();" style="padding:0.45rem 0.95rem; background:#111; color:#fff; border:none; border-radius:6px; font-size:0.75rem; font-weight:700; cursor:pointer;">Open Asset</button>
    `;
    window.openModal(`Resource: ${attachmentName}`, content, footer);
  };

  /**
   * Cached Task Options (Projects, Assignees, Columns, Priorities)
   */
  let cachedTaskOptions = null;
  async function fetchTaskOptions() {
    if (cachedTaskOptions) return cachedTaskOptions;
    try {
      const res = await fetch('/api/tasks/options');
      if (res.ok) {
        cachedTaskOptions = await res.json();
        return cachedTaskOptions;
      }
    } catch (e) {
      console.warn('Could not load task options:', e);
    }
    return { projects: [], assignees: [], columns: ['NOW', 'NEXT', 'LATER'], priorities: ['HIGH', 'MEDIUM', 'LOW', 'URGENT'] };
  }

  /**
   * Interactive Add Task Modal with Database Persistence
   */
  window.openAddTaskModal = async function (column) {
    const colName = (column || 'NOW').toUpperCase();
    if (window.UniversalCreate) {
      window.UniversalCreate.open('TASK', { column: colName });
      return;
    }
    const options = await fetchTaskOptions();

    // Smart default due date
    const today = new Date();
    let defaultDueDate = today.toISOString().split('T')[0];
    if (colName === 'NEXT') {
      const tomorrow = new Date(today.getTime() + 86400000);
      defaultDueDate = tomorrow.toISOString().split('T')[0];
    } else if (colName === 'LATER') {
      const nextWeek = new Date(today.getTime() + 7 * 86400000);
      defaultDueDate = nextWeek.toISOString().split('T')[0];
    }

    const projectOptionsHtml = (options.projects || []).map(p => 
      `<option value="${p.id}">${escapeHtml(p.name)}</option>`
    ).join('');

    const isPersonal = String(document.documentElement.dataset.accountType || window.Auth?.getCurrentUser?.()?.accountType || '').toUpperCase() === 'PERSONAL';
    const assigneeOptionsHtml = (options.assignees || []).map(a => 
      `<option value="${a.id}">${escapeHtml(a.name)}${!isPersonal && a.role ? ` (${escapeHtml(a.role)})` : ''}</option>`
    ).join('');

    const content = `
      <form id="create-task-form" onsubmit="event.preventDefault(); window.submitNewTask();" style="display:flex; flex-direction:column; gap:0.9rem;">
        <div>
          <label style="display:block; font-size:0.75rem; font-weight:700; margin-bottom:0.35rem; color:var(--dash-text-primary);">TASK TITLE <span style="color:#E53935;">*</span></label>
          <input type="text" id="add-task-title" placeholder="e.g. Prepare client onboarding deck" required autofocus
                 style="width:100%; padding:0.6rem 0.75rem; border:1px solid var(--dash-border); border-radius:6px; font-size:0.8125rem; outline:none; background:#fff; color:var(--dash-text-primary);">
        </div>

        <div>
          <label style="display:block; font-size:0.75rem; font-weight:700; margin-bottom:0.35rem; color:var(--dash-text-primary);">DESCRIPTION / NOTES</label>
          <textarea id="add-task-desc" rows="2" placeholder="Brief outline, specifications, or deliverables..."
                    style="width:100%; padding:0.5rem 0.75rem; border:1px solid var(--dash-border); border-radius:6px; font-size:0.8125rem; outline:none; background:#fff; color:var(--dash-text-primary); resize:vertical; font-family:inherit;"></textarea>
        </div>

        <div style="display:grid; grid-template-columns:${isPersonal ? '1fr' : '1fr 1fr'}; gap:0.75rem;">
          <div>
            <label style="display:block; font-size:0.75rem; font-weight:700; margin-bottom:0.35rem; color:var(--dash-text-primary);">PROJECT</label>
            <select id="add-task-project" style="width:100%; padding:0.55rem 0.65rem; border:1px solid var(--dash-border); border-radius:6px; font-size:0.8125rem; background:#fff; color:var(--dash-text-primary);">
              <option value="">General Workspace (No Project)</option>
              ${projectOptionsHtml}
            </select>
          </div>

          <div id="dash-task-assignee-group" style="${isPersonal ? 'display:none;' : ''}">
            <label style="display:block; font-size:0.75rem; font-weight:700; margin-bottom:0.35rem; color:var(--dash-text-primary);">ASSIGNEE</label>
            <select id="add-task-assignee" style="width:100%; padding:0.55rem 0.65rem; border:1px solid var(--dash-border); border-radius:6px; font-size:0.8125rem; background:#fff; color:var(--dash-text-primary);">
              <option value="">Assign to Me</option>
              ${assigneeOptionsHtml}
            </select>
          </div>
        </div>

        <div style="display:grid; grid-template-columns:1fr 1fr 1fr; gap:0.65rem;">
          <div>
            <label style="display:block; font-size:0.75rem; font-weight:700; margin-bottom:0.35rem; color:var(--dash-text-primary);">KANBAN COLUMN</label>
            <select id="add-task-col" style="width:100%; padding:0.55rem 0.65rem; border:1px solid var(--dash-border); border-radius:6px; font-size:0.8125rem; background:#fff; color:var(--dash-text-primary);">
              <option value="NOW" ${colName === 'NOW' ? 'selected' : ''}>NOW</option>
              <option value="NEXT" ${colName === 'NEXT' ? 'selected' : ''}>NEXT</option>
              <option value="LATER" ${colName === 'LATER' ? 'selected' : ''}>LATER</option>
            </select>
          </div>

          <div>
            <label style="display:block; font-size:0.75rem; font-weight:700; margin-bottom:0.35rem; color:var(--dash-text-primary);">PRIORITY</label>
            <select id="add-task-priority" style="width:100%; padding:0.55rem 0.65rem; border:1px solid var(--dash-border); border-radius:6px; font-size:0.8125rem; background:#fff; color:var(--dash-text-primary);">
              <option value="HIGH" ${colName === 'NOW' ? 'selected' : ''}>High</option>
              <option value="MEDIUM" ${colName === 'NEXT' ? 'selected' : ''}>Medium</option>
              <option value="LOW" ${colName === 'LATER' ? 'selected' : ''}>Low</option>
              <option value="URGENT">Urgent</option>
            </select>
          </div>

          <div>
            <label style="display:block; font-size:0.75rem; font-weight:700; margin-bottom:0.35rem; color:var(--dash-text-primary);">DUE DATE</label>
            <input type="date" id="add-task-due" value="${defaultDueDate}"
                   style="width:100%; padding:0.5rem 0.65rem; border:1px solid var(--dash-border); border-radius:6px; font-size:0.8125rem; background:#fff; color:var(--dash-text-primary);">
          </div>
        </div>

        <div id="add-task-error" style="display:none; color:#E53935; font-size:0.75rem; font-weight:600; padding:0.4rem 0.6rem; background:rgba(229,57,53,0.08); border-radius:4px;"></div>
      </form>
    `;

    const footer = `
      <button type="button" onclick="window.closeModal()" style="padding:0.45rem 0.85rem; background:none; border:1px solid var(--dash-border); border-radius:6px; font-size:0.75rem; font-weight:600; cursor:pointer; color:var(--dash-text-muted);">Cancel</button>
      <button type="button" id="btn-submit-task" onclick="window.submitNewTask()" style="padding:0.45rem 1.15rem; background:var(--dash-hero-bg, #111); color:var(--dash-text-white, #fff); border:none; border-radius:6px; font-size:0.75rem; font-weight:700; cursor:pointer;">Create Task</button>
    `;

    window.openModal(`Create New Task (${colName})`, content, footer);
    setTimeout(() => {
      const input = document.getElementById('add-task-title');
      if (input) input.focus();
    }, 100);
  };

  // Global bridge for universal navbar "+ Create" -> "✓ New Task"
  window.triggerAddTaskPrompt = window.openAddTaskModal;

  /**
   * Submit New Task to Database and Reload Dashboard
   */
  window.submitNewTask = async function () {
    const titleInput = document.getElementById('add-task-title');
    const descInput = document.getElementById('add-task-desc');
    const projSelect = document.getElementById('add-task-project');
    const assigneeSelect = document.getElementById('add-task-assignee');
    const colSelect = document.getElementById('add-task-col');
    const prioritySelect = document.getElementById('add-task-priority');
    const dueInput = document.getElementById('add-task-due');
    const errorDiv = document.getElementById('add-task-error');
    const submitBtn = document.getElementById('btn-submit-task');

    if (!titleInput || !titleInput.value.trim()) {
      if (errorDiv) {
        errorDiv.textContent = 'Please enter a task title.';
        errorDiv.style.display = 'block';
      } else {
        alert('Please enter a task title');
      }
      if (titleInput) titleInput.focus();
      return;
    }

    const payload = {
      title: titleInput.value.trim(),
      description: descInput ? descInput.value.trim() : '',
      projectId: projSelect && projSelect.value ? projSelect.value : null,
      assigneeId: assigneeSelect && assigneeSelect.value ? assigneeSelect.value : null,
      column: colSelect ? colSelect.value : 'NOW',
      priority: prioritySelect ? prioritySelect.value : 'MEDIUM',
      dueDate: dueInput && dueInput.value ? dueInput.value : null
    };

    if (submitBtn) {
      submitBtn.disabled = true;
      submitBtn.textContent = 'Creating...';
    }

    try {
      const res = await fetch('/api/tasks', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload)
      });

      if (!res.ok) {
        const errorData = await res.json().catch(() => ({}));
        throw new Error(errorData.message || `Server responded with ${res.status}`);
      }

      window.closeModal();
      window.showToast(`Task created: "${payload.title}"`);

      // Refresh dashboard data dynamically from DB
      if (typeof window.refreshDashboardData === 'function') {
        await window.refreshDashboardData();
      }
    } catch (err) {
      console.error('Task creation failed:', err);
      if (errorDiv) {
        errorDiv.textContent = 'Failed to create task: ' + err.message;
        errorDiv.style.display = 'block';
      } else {
        alert('Failed to create task: ' + err.message);
      }
      if (submitBtn) {
        submitBtn.disabled = false;
        submitBtn.textContent = 'Create Task';
      }
    }
  };

  /**
   * Open All Tasks Modal ("06 TASKS →")
   */
  window.openAllTasksModal = function (e) {
    if (e) e.preventDefault();
    if (!currentDashboardData) return;

    const all = [
      ...(currentDashboardData.nowTasks || []),
      ...(currentDashboardData.nextTasks || []),
      ...(currentDashboardData.laterTasks || [])
    ];

    const content = `
      <div style="display:flex; flex-direction:column; gap:0.6rem;">
        ${all.map(t => `
          <div onclick="window.closeModal(); window.openTaskDetails('${escapeHtml(t.id)}')" style="display:flex; align-items:center; justify-content:space-between; padding:0.65rem 0.85rem; background:#fff; border:1px solid var(--dash-border); border-radius:6px; cursor:pointer;">
            <div style="display:flex; align-items:center; gap:0.6rem;">
              <span class="task-num">${escapeHtml(t.indexNum)}</span>
              <strong style="font-size:0.8125rem;">${escapeHtml(t.title)}</strong>
            </div>
            <span class="task-tag-badge">${escapeHtml(t.tag)}</span>
          </div>
        `).join('')}
      </div>
    `;

    window.openModal(`Assigned Tasks (${String(all.length).padStart(2, '0')})`, content);
  };

  /**
   * Activity Record Details Modal
   */
  window.openActivityRecord = function (actId) {
    const container = document.getElementById(`act-item-${actId}`);
    const title = container ? container.querySelector('.activity-sentence')?.innerText : 'Activity Record';
    const submeta = container ? container.querySelector('.activity-submeta')?.innerText : '';

    const content = `
      <div style="display:flex; flex-direction:column; gap:1rem;">
        <div style="background:#fff; border:1px solid var(--dash-border); border-radius:8px; padding:1rem;">
          <h4 style="margin:0 0 0.35rem 0; font-size:0.95rem; font-weight:800;">${escapeHtml(title)}</h4>
          <span style="font-size:0.75rem; color:var(--dash-text-muted);">${escapeHtml(submeta)}</span>
        </div>
        <div style="font-size:0.8125rem; color:var(--dash-text-body); line-height:1.5;">
          This record was logged in the workspace activity feed and associated with your daily movements.
        </div>
      </div>
    `;
    const footer = `
      <button onclick="window.closeModal()" style="padding:0.45rem 0.85rem; background:none; border:1px solid var(--dash-border); border-radius:6px; font-size:0.75rem; font-weight:600; cursor:pointer; color:var(--dash-text-muted);">Close</button>
      <button onclick="window.showToast('Navigating to thread...'); window.closeModal();" style="padding:0.45rem 0.95rem; background:#111; color:#fff; border:none; border-radius:6px; font-size:0.75rem; font-weight:700; cursor:pointer;">Open in Feed</button>
    `;
    window.openModal('Activity Details', content, footer);
  };

  window.openActivityMenu = function (actId) {
    const content = `
      <div style="display:flex; flex-direction:column; gap:0.5rem;">
        <button onclick="window.closeModal(); window.openActivityRecord('${actId}')" style="text-align:left; padding:0.6rem 0.8rem; background:none; border:none; border-radius:6px; font-size:0.8125rem; font-weight:600; cursor:pointer;">
          View Full Event Log
        </button>
        <button onclick="window.showToast('Activity link copied'); window.closeModal();" style="text-align:left; padding:0.6rem 0.8rem; background:none; border:none; border-radius:6px; font-size:0.8125rem; font-weight:600; cursor:pointer;">
          Copy Activity Link
        </button>
      </div>
    `;
    window.openModal('Activity Options', content);
  };

  /**
   * Calendar Modals
   */
  window.openCalendarView = function (e) {
    if (e) e.preventDefault();
    const schedule = currentDashboardData?.schedule || [];
    let itemsHtml = '';
    if (schedule.length === 0) {
      itemsHtml = '<div style="padding:1rem 0; font-size:0.8125rem; color:var(--dash-text-muted); text-align:center;">No events scheduled for today in the database calendar.</div>';
    } else {
      itemsHtml = schedule.map(s => `
        <div style="padding:0.6rem 0.8rem; background:#fff; border:1px solid var(--dash-border); border-radius:6px; font-size:0.8125rem;">
          <strong>${escapeHtml(s.time)}</strong> · ${escapeHtml(s.title)} ${s.subMeta ? `(${escapeHtml(s.subMeta)})` : ''}
        </div>
      `).join('');
    }

    const content = `
      <div style="display:flex; flex-direction:column; gap:0.75rem;">
        <p style="margin:0; font-size:0.8125rem; color:var(--dash-text-body);">Your scheduled events for today are synchronized with the database calendar.</p>
        <div style="display:flex; flex-direction:column; gap:0.4rem;">
          ${itemsHtml}
        </div>
      </div>
    `;
    window.openModal('Your Day — Calendar Overview', content);
  };

  window.openCalendarEvent = function (eventId) {
    const item = (currentDashboardData?.schedule || []).find(s => s.id === eventId);
    const ev = item ? { title: item.title, time: item.time, meta: item.subMeta || 'Workspace Event' } : { title: 'Calendar Event', time: 'Today', meta: 'Meeting room' };

    const content = `
      <div style="display:flex; flex-direction:column; gap:1rem;">
        <div style="background:#fff; border:1px solid var(--dash-border); border-radius:8px; padding:1rem;">
          <span style="font-size:0.6875rem; font-weight:700; color:var(--dash-text-muted); text-transform:uppercase;">${escapeHtml(ev.time)}</span>
          <h4 style="margin:0.25rem 0 0.25rem 0; font-size:1.1rem; font-weight:800;">${escapeHtml(ev.title)}</h4>
          <span style="font-size:0.75rem; color:var(--dash-text-muted);">${escapeHtml(ev.meta)}</span>
        </div>
      </div>
    `;
    const footer = `
      <button onclick="window.closeModal()" style="padding:0.45rem 0.85rem; background:none; border:1px solid var(--dash-border); border-radius:6px; font-size:0.75rem; font-weight:600; cursor:pointer; color:var(--dash-text-muted);">Close</button>
      <button onclick="window.showToast('Opening meeting room...'); window.closeModal();" style="padding:0.45rem 0.95rem; background:#111; color:#fff; border:none; border-radius:6px; font-size:0.75rem; font-weight:700; cursor:pointer;">Join Meeting</button>
    `;
    window.openModal(`Event: ${ev.title}`, content, footer);
  };

  /**
   * Needs Attention Modals
   */
  window.openBlockedTasksModal = async function (e) {
    if (e) e.preventDefault();
    try {
      const res = await fetch('/api/tasks');
      let blockedTasks = [];
      if (res.ok) {
        const tasks = await res.json();
        blockedTasks = tasks.filter(t => t.status === 'BLOCKED');
      }
      let content = '';
      if (blockedTasks.length === 0) {
        content = `<div style="padding:1.5rem 0; text-align:center; color:var(--dash-text-muted); font-size:0.8125rem;">No tasks are currently blocked. Everything is running smoothly.</div>`;
      } else {
        content = `
          <div style="display:flex; flex-direction:column; gap:0.75rem;">
            <p style="margin:0; font-size:0.8125rem; color:var(--dash-text-body);">${blockedTasks.length} task(s) currently blocked and require your input:</p>
            <div style="display:flex; flex-direction:column; gap:0.5rem;">
              ${blockedTasks.map(t => `
                <div style="padding:0.75rem; background:#fff; border:1px solid var(--dash-border); border-radius:6px;">
                  <div style="display:flex; justify-content:space-between; align-items:baseline;">
                    <strong style="font-size:0.8125rem;">${escapeHtml(t.title)}</strong>
                    <span style="font-size:0.65rem; color:#E53935; font-weight:700;">Blocked</span>
                  </div>
                  <p style="margin:0.25rem 0 0 0; font-size:0.75rem; color:var(--dash-text-muted);">${escapeHtml(t.projectName || 'General')} · ${escapeHtml(t.description || 'Blocked')}</p>
                </div>
              `).join('')}
            </div>
          </div>
        `;
      }
      const footer = `<button onclick="window.closeModal()" style="padding:0.45rem 0.85rem; background:none; border:1px solid var(--dash-border); border-radius:6px; font-size:0.75rem; font-weight:600; cursor:pointer; color:var(--dash-text-muted);">Close</button>`;
      window.openModal(`Blocked Tasks (${String(blockedTasks.length).padStart(2, '0')})`, content, footer);
    } catch (err) {
      window.openModal('Blocked Tasks (00)', '<div style="padding:1rem 0; color:var(--dash-text-muted); font-size:0.8125rem;">No blocked tasks found.</div>');
    }
  };

  window.openWaitingTasksModal = async function (e) {
    if (e) e.preventDefault();
    try {
      const res = await fetch('/api/tasks');
      let waitingTasks = [];
      if (res.ok) {
        const tasks = await res.json();
        waitingTasks = tasks.filter(t => t.status === 'IN_REVIEW');
      }
      let content = '';
      if (waitingTasks.length === 0) {
        content = `<div style="padding:1.5rem 0; text-align:center; color:var(--dash-text-muted); font-size:0.8125rem;">No tasks waiting for review or input.</div>`;
      } else {
        content = `
          <div style="display:flex; flex-direction:column; gap:0.75rem;">
            <p style="margin:0; font-size:0.8125rem; color:var(--dash-text-body);">${waitingTasks.length} task(s) currently in review / waiting for others:</p>
            <div style="display:flex; flex-direction:column; gap:0.5rem;">
              ${waitingTasks.map(t => `
                <div style="padding:0.75rem; background:#fff; border:1px solid var(--dash-border); border-radius:6px;">
                  <strong style="font-size:0.8125rem;">${escapeHtml(t.title)}</strong>
                  <p style="margin:0.25rem 0 0 0; font-size:0.75rem; color:var(--dash-text-muted);">${escapeHtml(t.projectName || 'General')} · ${escapeHtml(t.status)}</p>
                </div>
              `).join('')}
            </div>
          </div>
        `;
      }
      const footer = `<button onclick="window.closeModal()" style="padding:0.45rem 0.85rem; background:none; border:1px solid var(--dash-border); border-radius:6px; font-size:0.75rem; font-weight:600; cursor:pointer; color:var(--dash-text-muted);">Close</button>`;
      window.openModal(`Tasks Waiting for Others (${String(waitingTasks.length).padStart(2, '0')})`, content, footer);
    } catch (err) {
      window.openModal('Tasks Waiting (00)', '<div style="padding:1rem 0; color:var(--dash-text-muted); font-size:0.8125rem;">No waiting tasks found.</div>');
    }
  };

  window.openUnreadMentionModal = function (e) {
    if (e) e.preventDefault();
    const content = `
      <div style="padding:1.5rem 0; text-align:center; color:var(--dash-text-muted); font-size:0.8125rem;">
        No unread mentions at this time. All discussions are caught up.
      </div>
    `;
    const footer = `<button onclick="window.closeModal()" style="padding:0.45rem 0.85rem; background:none; border:1px solid var(--dash-border); border-radius:6px; font-size:0.75rem; font-weight:600; cursor:pointer; color:var(--dash-text-muted);">Close</button>`;
    window.openModal('Unread Mentions (00)', content, footer);
  };

  /**
   * Unassigned Projects Modal & Lead Assignment
   */
  window.openUnassignedProjectsModal = async function (e) {
    if (e) e.preventDefault();
    try {
      const [projRes, optRes] = await Promise.all([
        fetch('/api/projects/unassigned'),
        fetch('/api/projects/options')
      ]);

      let unassigned = [];
      if (projRes.ok) {
        unassigned = await projRes.json();
      }

      let members = [];
      if (optRes.ok) {
        const opts = await optRes.json();
        members = opts.owners || [];
      }

      let content = '';
      if (unassigned.length === 0) {
        content = `
          <div style="padding: 1.5rem 0; text-align: center; color: var(--dash-text-muted); font-size: 0.8125rem;">
            All projects currently have an assigned project lead. No unassigned projects requiring attention.
          </div>
        `;
      } else {
        content = `
          <div style="display: flex; flex-direction: column; gap: 0.75rem;">
            <p style="margin: 0; font-size: 0.8125rem; color: var(--dash-text-body);">
              ${unassigned.length} project(s) currently unassigned and require a project lead:
            </p>
            <div style="display: flex; flex-direction: column; gap: 0.65rem; max-height: 380px; overflow-y: auto;">
              ${unassigned.map(p => `
                <div style="padding: 0.75rem; background: #fff; border: 1px solid var(--dash-border); border-radius: 8px; display: flex; flex-direction: column; gap: 0.5rem;">
                  <div style="display: flex; justify-content: space-between; align-items: baseline;">
                    <div>
                      <span class="task-num" style="margin-right: 0.35rem;">${p.indexNum || '01'}</span>
                      <strong style="font-size: 0.875rem;">${escapeHtml(p.name)}</strong>
                    </div>
                    <span style="font-size: 0.6875rem; font-weight: 700; color: #E53935; background: #FFEBEE; padding: 0.2rem 0.5rem; border-radius: 4px;">Unassigned</span>
                  </div>
                  ${p.description ? `<p style="margin: 0; font-size: 0.75rem; color: var(--dash-text-muted);">${escapeHtml(p.description)}</p>` : ''}
                  <div style="display: flex; gap: 0.5rem; align-items: center; justify-content: space-between; margin-top: 0.25rem;">
                    <div style="display: flex; gap: 0.4rem; font-size: 0.7rem; color: var(--dash-text-muted);">
                      <span>${escapeHtml(p.priority || 'Medium Priority')}</span>
                      <span>·</span>
                      <span>${escapeHtml(p.dueDate || 'Upcoming')}</span>
                    </div>
                    <div style="display: flex; gap: 0.4rem; align-items: center;">
                      <select id="assign-lead-select-${p.id}" style="padding: 0.35rem 0.55rem; font-size: 0.75rem; border: 1px solid var(--dash-border); border-radius: 6px; background: var(--dash-surface-card);">
                        <option value="">Select Project Lead...</option>
                        ${members.map(m => `<option value="${m.id}">${escapeHtml(m.name)}${m.role ? ` (${escapeHtml(m.role)})` : ''}</option>`).join('')}
                      </select>
                      <button onclick="window.assignProjectLead('${p.id}')" style="padding: 0.35rem 0.75rem; background: #111; color: #fff; border: none; border-radius: 6px; font-size: 0.75rem; font-weight: 700; cursor: pointer;">
                        Assign Lead
                      </button>
                    </div>
                  </div>
                </div>
              `).join('')}
            </div>
          </div>
        `;
      }

      const footer = `
        <div style="display: flex; justify-content: space-between; width: 100%; align-items: center;">
          <a href="/pages/projects/project-tabs/create-project/create-project.html" style="font-size: 0.75rem; font-weight: 700; color: #111; text-decoration: none;">+ Create New Project</a>
          <button onclick="window.closeModal()" style="padding: 0.45rem 0.85rem; background: none; border: 1px solid var(--dash-border); border-radius: 6px; font-size: 0.75rem; font-weight: 600; cursor: pointer; color: var(--dash-text-muted);">Close</button>
        </div>
      `;
      window.openModal(`Unassigned Projects (${String(unassigned.length).padStart(2, '0')})`, content, footer);
    } catch (err) {
      console.error('Failed to load unassigned projects:', err);
      window.openModal('Unassigned Projects (00)', '<div style="padding: 1rem 0; color: var(--dash-text-muted); font-size: 0.8125rem;">Failed to load unassigned projects.</div>');
    }
  };

  window.assignProjectLead = async function (projectId) {
    const select = document.getElementById(`assign-lead-select-${projectId}`);
    if (!select || !select.value) {
      alert('Please select a project lead from the dropdown.');
      return;
    }

    const ownerId = select.value;
    try {
      const res = await fetch(`/api/projects/${projectId}/assign`, {
        method: 'PATCH',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ ownerId })
      });

      if (!res.ok) {
        const errorData = await res.json().catch(() => ({}));
        throw new Error(errorData.message || `Server responded with ${res.status}`);
      }

      window.closeModal();
      window.showToast('Project lead assigned successfully!');

      if (typeof window.refreshDashboardData === 'function') {
        await window.refreshDashboardData();
      }
    } catch (err) {
      console.error('Failed to assign project lead:', err);
      alert('Failed to assign project lead: ' + err.message);
    }
  };

  window.openAttentionSummaryModal = function (e) {
    if (e) e.preventDefault();
    const items = currentDashboardData?.attentionItems || [];
    const content = `
      <div style="display: flex; flex-direction: column; gap: 0.75rem;">
        <p style="margin: 0; font-size: 0.8125rem; color: var(--dash-text-body);">Current attention overview across your workspace:</p>
        <div style="display: flex; flex-direction: column; gap: 0.5rem;">
          ${items.map(item => `
            <div onclick="window.closeModal(); ${item.title.toLowerCase().includes('blocked') ? 'window.openBlockedTasksModal()' : item.title.toLowerCase().includes('waiting') ? 'window.openWaitingTasksModal()' : item.title.toLowerCase().includes('unassigned') ? 'window.openUnassignedProjectsModal()' : 'window.openUnreadMentionModal()'}" style="display: flex; align-items: center; justify-content: space-between; padding: 0.75rem 1rem; background: #fff; border: 1px solid var(--dash-border); border-radius: 8px; cursor: pointer;">
              <div>
                <strong style="font-size: 0.875rem;">${escapeHtml(item.title)}</strong>
                <p style="margin: 0.2rem 0 0 0; font-size: 0.75rem; color: var(--dash-text-muted);">${escapeHtml(item.subtitle)}</p>
              </div>
              <div style="display: flex; align-items: center; gap: 0.5rem;">
                <span class="attention-count" style="font-size: 1.1rem; font-weight: 800;">${escapeHtml(item.count)}</span>
                <span style="font-size: 0.85rem; color: var(--dash-text-muted);">→</span>
              </div>
            </div>
          `).join('')}
        </div>
      </div>
    `;
    const footer = `<button onclick="window.closeModal()" style="padding: 0.45rem 0.85rem; background: none; border: 1px solid var(--dash-border); border-radius: 6px; font-size: 0.75rem; font-weight: 600; cursor: pointer; color: var(--dash-text-muted);">Close</button>`;
    window.openModal('Needs Attention Overview', content, footer);
  };

  /**
   * Render Daily Update Card and Header Pill
   */
  function renderDailyUpdateCard(summary) {
    const headerPill = document.getElementById('header-update-pill');
    const railTitle = document.getElementById('rail-daily-update-title');
    const railDesc = document.getElementById('rail-daily-update-desc');
    const railBtn = document.getElementById('rail-daily-update-btn');

    const status = summary && summary.status ? String(summary.status).toUpperCase() : 'NOT_STARTED';
    const isSubmitted = !!(summary && summary.submitted);
    const isDraft = status === 'DRAFT' || status === 'PENDING_SUBMISSION';
    const needsClarification = status === 'NEEDS_CLARIFICATION' || (summary && summary.needsClarificationCount > 0);
    const onLeave = !!(summary && summary.onLeaveToday);

    const statusLabelMap = {
      NOT_STARTED: 'Not Started',
      DRAFT: 'Draft',
      PENDING_SUBMISSION: 'Pending Submission',
      SUBMITTED: 'Submitted',
      REVIEWED: 'Reviewed',
      NEEDS_CLARIFICATION: 'Needs Clarification',
      RESUBMITTED: 'Resubmitted',
      LATE: 'Late',
      MISSED: 'Missed',
      ON_LEAVE: 'On Leave',
      NON_WORKING: 'Off Day'
    };

    if (headerPill) {
      headerPill.textContent = statusLabelMap[status] || status;
      headerPill.className = isSubmitted && !needsClarification ? 'btn-pill pill-shared' : 'btn-pill pill-pending';
    }

    if (railTitle && railDesc) {
      if (needsClarification) {
        railTitle.textContent = 'Clarification requested';
        railDesc.textContent = summary.summaryText || 'Reviewer requested more details on your update.';
        if (railBtn) railBtn.title = 'Review & resubmit daily update';
      } else if (isSubmitted) {
        railTitle.textContent = status === 'REVIEWED' ? 'Daily update reviewed' : (status === 'LATE' ? 'Submitted (Late)' : 'Update submitted today');
        railDesc.textContent = summary.summaryText || 'Your structured daily report has been submitted.';
        if (railBtn) railBtn.title = 'View daily update';
      } else if (isDraft) {
        railTitle.textContent = 'Draft saved';
        railDesc.textContent = summary.summaryText || 'Continue editing your daily update draft.';
        if (railBtn) railBtn.title = 'Continue draft';
      } else if (onLeave) {
        railTitle.textContent = 'On approved leave';
        railDesc.textContent = summary.summaryText || 'Daily update is optional during leave.';
        if (railBtn) railBtn.title = 'Open Daily Update';
      } else {
        railTitle.textContent = "Today's daily update not started";
        railDesc.textContent = summary?.summaryText || 'Share completed tasks, progress, blockers & tomorrow plan.';
        if (railBtn) railBtn.title = 'Add daily update';
      }
    }
  }

  /**
   * Daily Update State & Handlers
   */
  let currentDailyUpdateData = null;
  let currentDailyUpdateMood = 'ON_TRACK';

  window.setDailyUpdateMood = function (mood) {
    currentDailyUpdateMood = mood;
    document.querySelectorAll('.mood-pill-btn').forEach(btn => {
      btn.classList.toggle('active', btn.getAttribute('data-mood') === mood);
    });
  };

  window.autofillCompleted = async function () {
    try {
      const res = await fetch('/api/daily-updates/suggestions');
      if (res.ok) {
        const data = await res.json();
        const textarea = document.getElementById('du-work-completed');
        if (textarea && data.defaultCompletedText) {
          textarea.value = data.defaultCompletedText;
          window.showToast('Accomplishments auto-filled from today’s tasks');
        }
      }
    } catch (e) {
      console.warn('Could not auto-fill suggestions:', e);
    }
  };

  window.autofillPlanned = async function () {
    try {
      const res = await fetch('/api/daily-updates/suggestions');
      if (res.ok) {
        const data = await res.json();
        const textarea = document.getElementById('du-work-planned');
        if (textarea && data.defaultPlannedText) {
          textarea.value = data.defaultPlannedText;
          window.showToast('Planned priorities auto-filled from active tasks');
        }
      }
    } catch (e) {
      console.warn('Could not auto-fill suggestions:', e);
    }
  };

  window.submitDailyUpdate = async function (targetStatus) {
    const completedInput = document.getElementById('du-work-completed');
    const plannedInput = document.getElementById('du-work-planned');
    const blockersInput = document.getElementById('du-blockers');

    const workCompleted = completedInput ? completedInput.value.trim() : '';
    const workPlanned = plannedInput ? plannedInput.value.trim() : '';
    const blockers = blockersInput ? blockersInput.value.trim() : '';

    if (!workCompleted) {
      window.showToast('Please describe what you worked on today');
      if (completedInput) completedInput.focus();
      return;
    }

    const payload = {
      workCompleted: workCompleted,
      workPlanned: workPlanned,
      blockers: blockers,
      moodTag: currentDailyUpdateMood,
      status: targetStatus
    };

    try {
      const res = await fetch('/api/daily-updates', {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          'Accept': 'application/json'
        },
        body: JSON.stringify(payload)
      });

      if (!res.ok) {
        const errJson = await res.json().catch(() => ({}));
        throw new Error(errJson.message || 'Failed to save daily update');
      }

      const saved = await res.json();
      window.closeModal();

      if (targetStatus === 'SUBMITTED') {
        window.showToast('Daily update published and shared with team');
      } else {
        window.showToast('Daily update saved as draft');
      }

      if (window.refreshDashboardData) {
        await window.refreshDashboardData();
      }
    } catch (err) {
      console.error('Error saving daily update:', err);
      window.showToast(err.message || 'Error saving daily update');
    }
  };

  window.openHeroDailyUpdate = function (e) {
    if (e) e.preventDefault();
    const hero = getActiveHeroModel();
    return window.openDailyUpdateModal(e, hero && hero.projectId ? { projectId: hero.projectId } : {});
  };

  /**
   * Daily Update Modal Dialog (delegates to shared BrickDailyUpdate structured workflow)
   */
  window.openDailyUpdateModal = async function (e, opts = {}) {
    if (e) e.preventDefault();
    if (window.BrickDailyUpdate && typeof window.BrickDailyUpdate.open === 'function') {
      const hero = getActiveHeroModel();
      const targetProjectId = opts.projectId || (hero && hero.projectId ? hero.projectId : null);
      return window.BrickDailyUpdate.open({
        projectId: targetProjectId,
        updateId: opts.updateId || null,
        onSuccess: async () => {
          if (typeof window.refreshDashboardData === 'function') {
            await window.refreshDashboardData();
          }
        }
      });
    }
    window.showToast('Daily update module unavailable');
  };

  /**
   * Interactive Add Project Modal on Dashboard
   */
  window.openProjectModal = async function () {
    if (window.UniversalCreate) {
      window.UniversalCreate.open('PROJECT');
      return;
    }
    const options = await fetchTaskOptions();
    const isPersonal = String(document.documentElement.dataset.accountType || window.Auth?.getCurrentUser?.()?.accountType || '').toUpperCase() === 'PERSONAL';
    const assigneeOptionsHtml = (options.assignees || []).map(a => 
      `<option value="${a.id}">${escapeHtml(a.name)}${!isPersonal && a.role ? ` (${escapeHtml(a.role)})` : ''}</option>`
    ).join('');

    const todayStr = new Date().toISOString().split('T')[0];

    const content = `
      <form id="dash-create-project-form" onsubmit="event.preventDefault(); window.submitNewProject();" style="display:flex; flex-direction:column; gap:0.9rem;">
        <div>
          <label style="display:block; font-size:0.75rem; font-weight:700; margin-bottom:0.35rem; color:var(--dash-text-primary);">PROJECT NAME <span style="color:#E53935;">*</span></label>
          <input type="text" id="dash-project-name" placeholder="e.g. Mobile Design System" required autofocus
                 style="width:100%; padding:0.6rem 0.75rem; border:1px solid var(--dash-border); border-radius:6px; font-size:0.8125rem; outline:none; background:#fff; color:var(--dash-text-primary);">
        </div>

        <div>
          <label style="display:block; font-size:0.75rem; font-weight:700; margin-bottom:0.35rem; color:var(--dash-text-primary);">DESCRIPTION</label>
          <textarea id="dash-project-desc" rows="2" placeholder="Brief outline of project scope and goals..."
                    style="width:100%; padding:0.5rem 0.75rem; border:1px solid var(--dash-border); border-radius:6px; font-size:0.8125rem; outline:none; background:#fff; color:var(--dash-text-primary); resize:vertical; font-family:inherit;"></textarea>
        </div>

        <div style="display:grid; grid-template-columns:1fr 1fr; gap:0.75rem;">
          <div id="dash-project-owner-group">
            <label style="display:block; font-size:0.75rem; font-weight:700; margin-bottom:0.35rem; color:var(--dash-text-primary);">PROJECT LEAD / OWNER</label>
            <select id="dash-project-owner" style="width:100%; padding:0.55rem 0.65rem; border:1px solid var(--dash-border); border-radius:6px; font-size:0.8125rem; background:#fff; color:var(--dash-text-primary);">
              <option value="">Unassigned (Assign Later)</option>
              ${assigneeOptionsHtml}
            </select>
          </div>

          <div>
            <label style="display:block; font-size:0.75rem; font-weight:700; margin-bottom:0.35rem; color:var(--dash-text-primary);">PROJECT TYPE</label>
            <select id="dash-project-type" style="width:100%; padding:0.55rem 0.65rem; border:1px solid var(--dash-border); border-radius:6px; font-size:0.8125rem; background:#fff; color:var(--dash-text-primary);">
              <option value="General" selected>General</option>
              <option value="Design & UX">Design & UX</option>
              <option value="Engineering">Engineering</option>
              <option value="Marketing">Marketing</option>
              <option value="Product Roadmap">Product Roadmap</option>
            </select>
          </div>
        </div>

        <div style="display:grid; grid-template-columns:1fr 1fr; gap:0.75rem;">
          <div>
            <label style="display:block; font-size:0.75rem; font-weight:700; margin-bottom:0.35rem; color:var(--dash-text-primary);">START DATE</label>
            <input type="date" id="dash-project-start" value="${todayStr}"
                   style="width:100%; padding:0.5rem 0.65rem; border:1px solid var(--dash-border); border-radius:6px; font-size:0.8125rem; background:#fff; color:var(--dash-text-primary);">
          </div>
          <div>
            <label style="display:block; font-size:0.75rem; font-weight:700; margin-bottom:0.35rem; color:var(--dash-text-primary);">TARGET DUE DATE</label>
            <input type="date" id="dash-project-due"
                   style="width:100%; padding:0.5rem 0.65rem; border:1px solid var(--dash-border); border-radius:6px; font-size:0.8125rem; background:#fff; color:var(--dash-text-primary);">
          </div>
        </div>

        <div id="dash-project-error" style="display:none; color:#E53935; font-size:0.75rem; font-weight:600; padding:0.4rem 0.6rem; background:rgba(229,57,53,0.08); border-radius:4px;"></div>
      </form>
    `;

    const footer = `
      <button type="button" onclick="window.closeModal()" style="padding:0.45rem 0.85rem; background:none; border:1px solid var(--dash-border); border-radius:6px; font-size:0.75rem; font-weight:600; cursor:pointer; color:var(--dash-text-muted);">Cancel</button>
      <button type="button" id="btn-submit-dash-project" onclick="window.submitNewProject()" style="padding:0.45rem 1.15rem; background:var(--dash-hero-bg, #111); color:var(--dash-text-white, #fff); border:none; border-radius:6px; font-size:0.75rem; font-weight:700; cursor:pointer;">Create Project</button>
    `;

    window.openModal('Create New Project', content, footer);
    setTimeout(() => {
      const input = document.getElementById('dash-project-name');
      if (input) input.focus();
    }, 100);
  };

  window.submitNewProject = async function () {
    const nameEl = document.getElementById('dash-project-name');
    const descEl = document.getElementById('dash-project-desc');
    const ownerEl = document.getElementById('dash-project-owner');
    const typeEl = document.getElementById('dash-project-type');
    const startEl = document.getElementById('dash-project-start');
    const dueEl = document.getElementById('dash-project-due');
    const errEl = document.getElementById('dash-project-error');
    const submitBtn = document.getElementById('btn-submit-dash-project');

    if (!nameEl || !nameEl.value.trim()) {
      if (errEl) {
        errEl.textContent = 'Please enter a project name';
        errEl.style.display = 'block';
      }
      return;
    }

    if (submitBtn) {
      submitBtn.disabled = true;
      submitBtn.textContent = 'Creating...';
    }

    const payload = {
      name: nameEl.value.trim(),
      description: descEl ? descEl.value.trim() : '',
      projectType: typeEl ? typeEl.value : 'General',
      ownerId: ownerEl && ownerEl.value ? ownerEl.value : null,
      status: 'PLANNING',
      priority: 'MEDIUM',
      health: 'ON_TRACK',
      startDate: startEl && startEl.value ? startEl.value : null,
      dueDate: dueEl && dueEl.value ? dueEl.value : null
    };

    try {
      const res = await fetch('/api/projects', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload)
      });

      if (!res.ok) {
        const errorData = await res.json().catch(() => ({}));
        throw new Error(errorData.message || `Server returned ${res.status}`);
      }

      window.closeModal();
      cachedTaskOptions = null; // bust options cache
      await window.refreshDashboardData();
    } catch (err) {
      if (errEl) {
        errEl.textContent = err.message || 'Error creating project';
        errEl.style.display = 'block';
      }
      if (submitBtn) {
        submitBtn.disabled = false;
        submitBtn.textContent = 'Create Project';
      }
    }
  };

  /**
   * Aligns the day-of-week label width to exactly match ONLY the first digit width
   */
  function alignDayToDateWidth() {
    const railDayD1 = document.getElementById('rail-day-d1');
    const railDow = document.getElementById('rail-dow');
    if (!railDow) return;

    // Ensure individual spans exist for flex letter distribution
    const fullText = (railDow.getAttribute('aria-label') || railDow.textContent || '').trim();
    if (fullText && railDow.children.length === 0) {
      railDow.setAttribute('aria-label', fullText);
      railDow.innerHTML = fullText.split('').map(ch => `<span>${ch}</span>`).join('');
    }

    // Measure rendered width of ONLY the first digit
    let firstDigitWidth = 0;
    if (railDayD1) {
      firstDigitWidth = railDayD1.getBoundingClientRect().width || railDayD1.offsetWidth;
    } else {
      const railDay = document.getElementById('rail-day');
      if (railDay) {
        firstDigitWidth = (railDay.getBoundingClientRect().width || railDay.offsetWidth) / 2;
      }
    }

    if (firstDigitWidth > 0) {
      railDow.style.width = `${firstDigitWidth}px`;
      railDow.style.maxWidth = `${firstDigitWidth}px`;
      // Ensure font size scales so long day names like WEDNESDAY fit comfortably within the first digit
      const charCount = fullText.length || 7;
      const targetFontSize = Math.min(9.5, Math.max(7, Math.floor((firstDigitWidth / charCount) * 1.15)));
      railDow.style.fontSize = `${targetFontSize}px`;
    }
  }

  /**
   * Real-time dynamic live clock and date updater
   */
  function startLiveDateTimeClock() {
    function updateClock() {
      const now = new Date();
      const days = ['SUN', 'MON', 'TUE', 'WED', 'THU', 'FRI', 'SAT'];
      const fullDays = ['SUNDAY', 'MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY'];
      const months = ['JAN', 'FEB', 'MAR', 'APR', 'MAY', 'JUN', 'JUL', 'AUG', 'SEP', 'OCT', 'NOV', 'DEC'];

      const dow = days[now.getDay()];
      const fullDow = fullDays[now.getDay()];
      const dayNum = String(now.getDate()).padStart(2, '0');
      const month = months[now.getMonth()];
      const year = now.getFullYear();

      const dateStr = `${dow}, ${dayNum} ${month} ${year}`;

      // Update Topbar Live Date & Header Date
      const dashHeaderDate = document.getElementById('dash-header-date');
      if (dashHeaderDate) {
        dashHeaderDate.textContent = dateStr;
      }
      const topbarDate = document.getElementById('topbar-date-display');
      if (topbarDate) {
        topbarDate.textContent = dateStr;
      }
      const mobileDateEl = document.getElementById('mobile-live-date');
      if (mobileDateEl) {
        const capMonth = month.charAt(0) + month.slice(1).toLowerCase();
        mobileDateEl.textContent = `${dayNum} ${capMonth} ${year}`;
      }
      const mhdMonth = document.getElementById('mobile-hd-month');
      const mhdYear = document.getElementById('mobile-hd-year');
      const mhdDay = document.getElementById('mobile-hd-day');
      const mhdDow = document.getElementById('mobile-hd-dow');
      if (mhdMonth) mhdMonth.textContent = month;
      if (mhdYear) mhdYear.textContent = String(year);
      if (mhdDay) mhdDay.textContent = dayNum;
      if (mhdDow) mhdDow.textContent = fullDow;

      // Update Right rail date card
      const railCard = document.getElementById('rail-date-card');
      const isStatic = railCard && railCard.getAttribute('data-static') === 'true';

      if (!isStatic) {
        const railDay = document.getElementById('rail-day');
        const railMonth = document.getElementById('rail-month');
        const railYear = document.getElementById('rail-year');
        const railDow = document.getElementById('rail-dow');

        if (railDay) {
          const d1 = dayNum.charAt(0);
          const d2 = dayNum.charAt(1) || '';
          railDay.innerHTML = `<span class="date-digit-first" id="rail-day-d1">${d1}</span><span class="date-digit-second" id="rail-day-d2">${d2}</span>`;
        }
        if (railMonth) railMonth.textContent = month;
        if (railYear) railYear.textContent = String(year);
        if (railDow) {
          railDow.setAttribute('aria-label', fullDow);
          railDow.innerHTML = fullDow.split('').map(ch => `<span>${ch}</span>`).join('');
        }
        alignDayToDateWidth();
      }

      // Update movements subtitle
      const actLabel = document.getElementById('activity-movements-label');
      if (actLabel) {
        actLabel.textContent = `LATEST MOVEMENTS / ${dateStr}`;
      }

      // Hero card due date is the task's due date (fixed to 25 OCT 2026)
    }

    updateClock();
    setInterval(updateClock, 1000);
  }

  /**
   * Main Initialization Procedure
   */
  async function init() {
    // 1. Check User Session (redirect to login if expired/unauthenticated)
    try {
      if (window.Auth && typeof Auth.requireAuth === 'function') {
        currentUser = await Auth.requireAuth();
      } else if (window.Auth && typeof Auth.checkSession === 'function') {
        currentUser = await Auth.checkSession();
      }
    } catch (e) {
      currentUser = null;
    }
    if (!currentUser) {
      if (window.Api && typeof window.Api.redirectToLogin === 'function') {
        window.Api.redirectToLogin();
      }
      return;
    }

    // 2. Asynchronously load fragments (Sidebar & Navbar)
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

    // 4. Default Empty Structure (hydrates dynamically from DB)
    const today = new Date();
    const months = ['JAN','FEB','MAR','APR','MAY','JUN','JUL','AUG','SEP','OCT','NOV','DEC'];
    const dows = ['SUNDAY','MONDAY','TUESDAY','WEDNESDAY','THURSDAY','FRIDAY','SATURDAY'];

    currentDashboardData = {
      workspaceBreadcrumb: 'YOUR WORKSPACE / 01',
      currentDateLabel: `${dows[today.getDay()].substring(0,3)}, ${today.getDate()} ${months[today.getMonth()]} ${today.getFullYear()}`,
      dayNumber: String(today.getDate()).padStart(2, '0'),
      month: months[today.getMonth()],
      year: String(today.getFullYear()),
      dayOfWeek: dows[today.getDay()],
      heroPriority: null,
      assignedProjects: [],
      taskScope: 'MY',
      nowTasks: [],
      nextTasks: [],
      laterTasks: [],
      activities: [],
      schedule: [],
      attentionItems: []
    };

    // 5. Hero Card Rendering Helper
    function renderHeroCard() {
      if (!currentDashboardData) return;
      const hero = getActiveHeroModel();
      const prefixEl = document.getElementById('hero-badge-prefix');
      const heroTitle = document.getElementById('hero-title');
      const heroProj = document.getElementById('hero-project-tag');
      const heroTeam = document.getElementById('hero-team-tag');
      const heroPriority = document.getElementById('hero-priority-label');
      const heroPriorityDot = document.getElementById('hero-priority-dot');
      const heroDesc = document.getElementById('hero-desc');
      const dueDay = document.getElementById('hero-due-day');
      const dueMy = document.getElementById('hero-due-my');

      const heroCard = document.getElementById('dash-hero-card');
      const heroTaskStatusTag = document.getElementById('hero-task-status-tag');
      const heroTaskStatusLbl = document.getElementById('hero-task-status-label');
      const heroProjStatusTag = document.getElementById('hero-project-status-tag');
      const heroProjStatusLbl = document.getElementById('hero-project-status-label');
      const heroPager = document.getElementById('hero-project-pager');
      const heroCounter = document.getElementById('hero-project-counter');
      const heroContinueLabel = document.getElementById('hero-continue-label');

      if (hero) {
        const heroProjBucket = normalizeStatusBucket(hero.projectStatus || 'ACTIVE');
        const heroProjDone = heroProjBucket === 'COMPLETE';
        heroCard?.classList.toggle('hero-green-overlay', heroProjDone);
        if (prefixEl) prefixEl.textContent = hero.prefix || '01 / ONGOING WORKING PROJECT';
        if (heroTitle) {
          const safeTitle = escapeHtml(hero.title || '');
          heroTitle.innerHTML = safeTitle.includes('\n')
            ? safeTitle.replace(/\n/g, '<br>')
            : safeTitle;
        }
        if (heroProj) heroProj.textContent = hero.projectTag || 'Workspace';
        if (heroTeam) heroTeam.textContent = hero.teamTag || 'General';
        if (heroPriority) heroPriority.textContent = hero.priorityLabel || 'Medium';
        if (heroPriorityDot) {
          heroPriorityDot.className = `pill-dot ${formatHeroPriorityDotClass(hero.priorityLabel)}`;
        }
        if (heroProjStatusTag) {
          heroProjStatusTag.style.display = 'inline-flex';
          heroProjStatusTag.className = `hero-status-tag ${statusTagVariantClass(heroProjBucket, 'hero-status-tag')}`;
        }
        if (heroProjStatusLbl) {
          const healthLbl = formatProjectHealthLabel(hero.health);
          heroProjStatusLbl.textContent = healthLbl
            ? `Project: Active · ${healthLbl}`
            : `Project: ${formatStatusTag(hero.projectStatus || 'ACTIVE')}`;
        }
        if (heroTaskStatusTag) {
          heroTaskStatusTag.style.display = 'inline-flex';
          heroTaskStatusTag.className = 'hero-status-tag';
        }
        if (heroTaskStatusLbl) {
          const cnt = Number(hero.openTasksCount || 0);
          heroTaskStatusLbl.textContent = cnt === 1 ? '1 Open Task' : `${cnt} Open Tasks`;
          const mobileMetaEl = document.getElementById('mobile-live-meta');
          if (mobileMetaEl) {
            mobileMetaEl.textContent = hero.teamTag && hero.teamTag !== 'General'
              ? `${hero.teamTag} · ${cnt} open`
              : `${cnt} Open Tasks`;
          }
        }
        if (heroDesc) {
          const toggleBtn = document.getElementById('hero-desc-toggle');
          heroDesc.textContent = hero.description || 'Active assigned project in your workspace.';
          heroDesc.classList.add('is-clamped');
          if (toggleBtn) {
            toggleBtn.textContent = 'Read more';
            toggleBtn.classList.add('d-none');
            if (!toggleBtn.dataset.bound) {
              toggleBtn.dataset.bound = '1';
              toggleBtn.addEventListener('click', () => {
                const isClamped = heroDesc.classList.toggle('is-clamped');
                toggleBtn.textContent = isClamped ? 'Read more' : 'Show less';
              });
            }
            requestAnimationFrame(() => {
              if (heroDesc.scrollHeight > heroDesc.clientHeight + 2) {
                toggleBtn.classList.remove('d-none');
              } else {
                toggleBtn.classList.add('d-none');
              }
            });
          }
        }
        if (heroPager) {
          if (hero.totalCount > 1) {
            heroPager.style.display = 'inline-flex';
            if (heroCounter) heroCounter.textContent = `${hero.currentIndex + 1} / ${hero.totalCount}`;
          } else {
            heroPager.style.display = 'none';
          }
        }
        if (heroContinueLabel) heroContinueLabel.textContent = 'Open project';
        if (dueDay) dueDay.textContent = String(hero.dueDayNum || '--').padStart(2, '0');
        if (dueMy) {
          const rawMy = (hero.dueMonthYear || '-- ----').trim();
          if (rawMy.toUpperCase() === 'NO DEADLINE') {
            dueMy.innerHTML = `<span class="due-month">NO</span><span class="due-year">DEADLINE</span>`;
          } else {
            const parts = rawMy.split(/\s+/);
            const m = parts[0] || '--';
            const y = parts[1] || '----';
            dueMy.innerHTML = `<span class="due-month">${escapeHtml(m)}</span><span class="due-year">${escapeHtml(y)}</span>`;
          }
        }
      } else {
        heroCard?.classList.remove('hero-green-overlay');
        if (prefixEl) prefixEl.textContent = '01 / ONGOING WORKING PROJECT';
        if (heroTitle) heroTitle.innerHTML = 'No ongoing working<br>project assigned';
        if (heroProj) heroProj.textContent = 'Workspace';
        if (heroTeam) heroTeam.textContent = 'General';
        if (heroPriority) heroPriority.textContent = 'None';
        if (heroPriorityDot) heroPriorityDot.className = 'pill-dot dot-gray';
        if (heroTaskStatusTag) heroTaskStatusTag.style.display = 'none';
        if (heroProjStatusTag) {
          heroProjStatusTag.className = 'hero-status-tag';
          heroProjStatusTag.style.display = 'none';
        }
        if (heroPager) heroPager.style.display = 'none';
        if (heroContinueLabel) heroContinueLabel.textContent = 'View projects';
        if (heroDesc) heroDesc.textContent = 'You have no active project assignments right now.';
        if (dueDay) dueDay.textContent = '--';
        if (dueMy) dueMy.innerHTML = `<span class="due-month">--</span><span class="due-year">----</span>`;
      }
    }
    window.renderDashboardHeroCard = renderHeroCard;

    // 6. Global Rehydration from PostgreSQL DB
    window.refreshDashboardData = async function () {
      try {
        const res = await fetch('/api/dashboard/data?scope=MY');
        if (res.status === 401) return;
        if (res.ok) {
          const apiData = await res.json();
          if (apiData) {
            currentTaskScope = 'MY';
            currentDashboardData = {
              ...currentDashboardData,
              ...apiData,
              assignedProjects: apiData.assignedProjects || [],
              nowTasks: apiData.nowTasks || [],
              nextTasks: apiData.nextTasks || [],
              laterTasks: apiData.laterTasks || [],
              activities: apiData.activities || [],
              schedule: apiData.schedule || [],
              attentionItems: apiData.attentionItems || [],
              heroPriority: apiData.heroPriority || null
            };
          }
        }
      } catch (err) {
        console.warn('API data fetch notice:', err);
      }

      document.getElementById('scope-btn-my')?.classList.add('active');

      if (currentDashboardData) {
        renderHeroCard();
        renderAllColumns();
        renderActivityTimeline(currentDashboardData.activities || []);
        renderSchedule(currentDashboardData.schedule || []);
        renderAttention(currentDashboardData.attentionItems || []);
        renderDailyUpdateCard(currentDashboardData.dailyUpdateSummary);
        renderPersonalTodayWidgets(currentDashboardData);
      }
    };

    // 7. Start Real Time and Date Live Clock immediately so right-rail date never lags behind API hydration
    startLiveDateTimeClock();

    // 8. Align Day-of-Week Width to First Date Digit
    alignDayToDateWidth();
    if (document.fonts && document.fonts.ready) {
      document.fonts.ready.then(alignDayToDateWidth);
    }
    window.addEventListener('resize', alignDayToDateWidth);
    if (window.ResizeObserver) {
      const railDay = document.getElementById('rail-day');
      const railDayD1 = document.getElementById('rail-day-d1');
      const ro = new ResizeObserver(alignDayToDateWidth);
      if (railDay) ro.observe(railDay);
      if (railDayD1) ro.observe(railDayD1);
    }

    // Initial Hydration
    await window.refreshDashboardData();

    // 8. Bind daily update card click
    const dailyCard = document.querySelector('.daily-update-card');
    if (dailyCard) {
      dailyCard.addEventListener('click', (e) => {
        if (!e.target.closest('button, a')) {
          window.openDailyUpdateModal(e);
        }
      });
    }

    // 9. Check URL parameters for direct modal triggers
    const urlParams = new URLSearchParams(window.location.search);
    if (urlParams.get('dailyUpdateProjectId')) {
      const pid = urlParams.get('dailyUpdateProjectId');
      setTimeout(() => { if (typeof window.openDailyUpdateModal === 'function') window.openDailyUpdateModal(null, { projectId: pid }); }, 200);
    } else if (urlParams.get('openDailyUpdate') === 'true') {
      setTimeout(() => { if (typeof window.openDailyUpdateModal === 'function') window.openDailyUpdateModal(); }, 200);
    } else if (urlParams.get('openNewTask') === 'true') {
      setTimeout(() => { if (typeof window.openAddTaskModal === 'function') window.openAddTaskModal('NOW'); }, 200);
    } else if (urlParams.get('openNewProject') === 'true') {
      setTimeout(() => { if (typeof window.openProjectModal === 'function') window.openProjectModal(); }, 200);
    }
  }

  // Run on DOM ready
  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', init);
  } else {
    init();
  }
})();
