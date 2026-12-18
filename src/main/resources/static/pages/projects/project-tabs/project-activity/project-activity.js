/**
 * Brick — Project Activity Tab Controller (project-activity.js)
 * Path: pages/projects/project-tabs/project-activity/project-activity.js
 *
 * Drives the live Project Chronicle Activity Journal:
 * - Backend permission-filtered Important / All Activity / Mentions tabs
 * - Debounced search + combinable filters (Date range, Employee, Category, Activity Type, Importance, Related item, Status, Sort)
 * - Right rail: Per-user Since Your Last Visit cursor, Jump To calendar controls, live Filter counts, Notification preferences
 * - Immutable Activity Detail modal with old/new change diff, Task History, and Activity Comments
 * - PDF / CSV export respecting current filters & permissions
 */

(function (window) {
  'use strict';

  function escapeHtml(str) { return window.BrickUtils ? window.BrickUtils.esc(str) : String(str ?? ''); }

  function getCsrfHeaders(extra = {}) {
    return window.Api ? window.Api.csrfHeaders(extra) : { ...extra };
  }

  const State = {
    projectId: '',
    tab: 'ALL',           // 'IMPORTANT' | 'ALL' | 'MENTIONS'
    searchQuery: '',
    dateRange: 'ALL',     // 'ALL' | 'TODAY' | 'LAST_7_DAYS' | 'LAST_30_DAYS' | 'PREV_WEEK' | 'PREV_MONTH' | 'CUSTOM'
    from: '',
    to: '',
    actorUserId: '',
    category: '',
    activityType: '',
    importance: '',
    targetType: '',
    status: '',
    sort: 'LATEST',       // 'LATEST' | 'OLDEST'
    viewMode: 'cards',    // 'cards' | 'table'
    nextCursor: null,
    hasMore: false,
    data: null,
    filterOptions: null,
    events: [],
    dateGroups: [],
    archived: false,
    requestSeq: 0
  };

  let searchTimer = null;

  const ProjectActivity = {
    container: null,
    projectId: '',
    _eventsBound: false,

    async mount(container, projectId, options = {}) {
      if (!container) return;
      this.container = container;
      this.projectId = projectId || '';
      State.projectId = this.projectId;
      if (options.filter) State.category = options.filter;
      if (options.tab) State.tab = options.tab;

      if (!container.querySelector('.activity-workspace-split')) {
        document.querySelectorAll('body > #activity-filter-popover').forEach(el => el.remove());
        try {
          const res = await fetch(`/pages/projects/project-tabs/project-activity/project-activity.html?v=3&t=${Date.now()}`);
          if (res.ok) {
            container.innerHTML = await res.text();
          }
        } catch (err) {
          console.warn('Error loading project-activity.html fragment:', err);
        }
      }

      // Keep top-level #project-activity-rail when mounted inside project-detail.html
      const topActivityRail = document.getElementById('project-activity-rail');
      const railInContainer = container.querySelector('#activity-right-rail');
      if (topActivityRail && railInContainer) {
        railInContainer.remove();
      }

      this.bindEvents();
      await Promise.all([
        this.loadFilterOptions(),
        this.fetchFeed(false)
      ]);
    },

    async reload() {
      await Promise.all([
        this.loadFilterOptions(),
        this.fetchFeed(false)
      ]);
    },

    buildQueryParams(cursor = null) {
      const p = new URLSearchParams();
      p.set('tab', State.tab || 'ALL');
      p.set('sort', State.sort || 'LATEST');
      p.set('size', '30');
      if (State.searchQuery.trim()) p.set('q', State.searchQuery.trim());
      if (State.dateRange && State.dateRange !== 'ALL') p.set('dateRange', State.dateRange);
      if (State.from) p.set('from', State.from);
      if (State.to) p.set('to', State.to);
      if (State.actorUserId) p.set('actorUserId', State.actorUserId);
      if (State.category) p.set('category', State.category);
      if (State.activityType) p.set('activityType', State.activityType);
      if (State.importance) p.set('importance', State.importance);
      if (State.targetType) p.set('targetType', State.targetType);
      if (State.status) p.set('status', State.status);
      if (cursor) p.set('cursor', cursor);
      return p;
    },

    async loadFilterOptions() {
      if (!this.projectId) return;
      try {
        const res = await fetch(`/api/projects/${encodeURIComponent(this.projectId)}/activities/filters`, {
          credentials: 'same-origin'
        });
        if (!res.ok) return;
        State.filterOptions = await res.json();
        this.populateFilterDropdowns();
      } catch (_) {}
    },

    populateFilterDropdowns() {
      const opts = State.filterOptions;
      if (!opts) return;
      const empSelect = document.getElementById('filter-employee');
      if (empSelect) {
        const current = State.actorUserId;
        empSelect.innerHTML = '<option value="">All project members</option>' +
          (opts.employees || []).map(e =>
            `<option value="${escapeHtml(e.userId)}">${escapeHtml(e.fullName)}${e.department ? ' · ' + escapeHtml(e.department) : ''}</option>`
          ).join('');
        empSelect.value = current || '';
      }
      const typeSelect = document.getElementById('filter-activity-type');
      if (typeSelect) {
        const current = State.activityType;
        typeSelect.innerHTML = '<option value="">All types</option>' +
          (opts.activityTypes || []).map(t =>
            `<option value="${escapeHtml(t)}">${escapeHtml(t.replace(/_/g, ' '))}</option>`
          ).join('');
        typeSelect.value = current || '';
      }
    },

    async fetchFeed(append = false) {
      if (!this.projectId) return;
      const mySeq = ++State.requestSeq;
      const skeleton = document.getElementById('activity-skeleton-list');
      const timeline = document.getElementById('activity-timeline-container');
      const emptyState = document.getElementById('activity-empty-state');
      const retryBtn = document.getElementById('btn-retry-activity');

      if (!append) {
        if (skeleton) skeleton.style.display = 'flex';
        if (timeline) timeline.style.display = 'none';
        if (emptyState) emptyState.style.display = 'none';
      }
      if (retryBtn) retryBtn.style.display = 'none';

      try {
        const params = this.buildQueryParams(append ? State.nextCursor : null);
        const res = await fetch(`/api/projects/${encodeURIComponent(this.projectId)}/activities?${params.toString()}`, {
          credentials: 'same-origin'
        });
        if (mySeq !== State.requestSeq) return;

        if (res.status === 403) {
          if (skeleton) skeleton.style.display = 'none';
          this.renderAccessDenied();
          return;
        }
        if (!res.ok) {
          throw new Error(`HTTP ${res.status}`);
        }

        const payload = await res.json();
        State.data = payload;
        State.archived = Boolean(payload.header && payload.header.archived);
        State.nextCursor = payload.nextCursor || null;
        State.hasMore = Boolean(payload.hasMore);

        const isDailyUpdateEvent = (ev) => {
          const cat = String(ev?.category || ev?.categoryKey || ev?.eventType || '').toUpperCase();
          return cat.includes('DAILY_UPDATE');
        };
        const filteredActivities = (payload.activities || []).filter(ev => !isDailyUpdateEvent(ev));
        if (append) {
          State.events = State.events.concat(filteredActivities);
          State.dateGroups = this.regroupEvents(State.events);
        } else {
          State.events = filteredActivities;
          State.dateGroups = (payload.dateGroups || [])
            .map(g => ({ ...g, events: (g.events || []).filter(ev => !isDailyUpdateEvent(ev)) }))
            .filter(g => (g.events || []).length > 0);
        }

        if (skeleton) skeleton.style.display = 'none';
        if (window.updateProjectDetailHeader && payload.header) {
          window.updateProjectDetailHeader(payload.header);
        }
        const archivedBadge = document.getElementById('activity-archived-badge');
        if (archivedBadge) archivedBadge.style.display = State.archived ? 'inline-flex' : 'none';

        this.populateCountsAndRail(payload);
        this.renderTimeline();
      } catch (err) {
        if (mySeq !== State.requestSeq) return;
        if (skeleton) skeleton.style.display = 'none';
        this.renderErrorState('Unable to load project activity.', true);
      }
    },

    regroupEvents(events) {
      const groupsMap = new Map();
      for (const ev of events) {
        const key = ev.fullDate || 'unknown';
        if (!groupsMap.has(key)) {
          const dt = ev.createdAt ? new Date(ev.createdAt) : new Date();
          const dayNum = String(dt.getDate()).padStart(2, '0');
          const monYr = dt.toLocaleString('en-US', { month: 'short', year: 'numeric' }).toUpperCase();
          const wk = dt.toLocaleString('en-US', { weekday: 'short' }).toUpperCase();
          groupsMap.set(key, { dayNumber: dayNum, monthYear: monYr, weekday: wk, fullDate: key, events: [] });
        }
        groupsMap.get(key).events.push(ev);
      }
      return Array.from(groupsMap.values());
    },

    populateCountsAndRail(data) {
      const setTxt = (id, val) => {
        const el = document.getElementById(id);
        if (el) el.textContent = val != null ? val : 0;
      };
      setTxt('tab-count-important', data.importantCount || 0);
      setTxt('tab-count-all', data.allCount || 0);
      setTxt('tab-count-mentions', data.unreadMentionsCount > 0 ? `${data.unreadMentionsCount} new` : (data.mentionsCount || 0));

      const lastVisit = data.sinceLastVisit || { count: 0, title: 'All caught up', description: 'Since your previous visit to this project.' };
      setTxt('last-visit-count', String(lastVisit.count || 0).padStart(2, '0'));
      setTxt('last-visit-title', lastVisit.title || 'All caught up');
      setTxt('last-visit-desc', lastVisit.description || '');

      const fc = data.filterCounts || {};
      setTxt('count-deadlines', fc.deadlines || 0);
      setTxt('count-milestones', fc.milestones || 0);
      setTxt('count-decisions', fc.decisions || 0);
      setTxt('count-tasks', fc.tasks || 0);
      setTxt('count-documents', fc.documents || 0);
      setTxt('count-comments', fc.comments || 0);
      setTxt('count-files', fc.files || 0);
      setTxt('count-team', fc.team || 0);
      setTxt('count-mentions', fc.mentions || 0);

      // Highlight active right-rail filters and Jump-To controls
      document.querySelectorAll('.filter-item-row').forEach(row => {
        const cat = row.getAttribute('data-cat');
        row.classList.toggle('active', State.category === cat);
      });
      document.querySelectorAll('.jump-to-row').forEach(row => {
        const j = row.getAttribute('data-jump');
        const matched = (j === 'today' && State.dateRange === 'TODAY')
          || (j === 'week' && State.dateRange === 'PREV_WEEK')
          || (j === 'month' && State.dateRange === 'PREV_MONTH')
          || (j === 'choose' && State.dateRange === 'CUSTOM');
        row.classList.toggle('active', matched);
      });

      this.updateActiveFilterBanner();
    },

    updateActiveFilterBanner() {
      const parts = [];
      if (State.dateRange && State.dateRange !== 'ALL') parts.push(`Date: ${State.dateRange.replace(/_/g, ' ')}`);
      if (State.from || State.to) parts.push(`Range: ${State.from || '…'} → ${State.to || '…'}`);
      if (State.category) parts.push(`Category: ${State.category}`);
      if (State.actorUserId) parts.push('Filtered by member');
      if (State.importance) parts.push(`Importance: ${State.importance}`);
      if (State.targetType) parts.push(`Item: ${State.targetType}`);
      if (State.status) parts.push(`Status: ${State.status}`);
      if (State.activityType) parts.push(`Type: ${State.activityType}`);

      const banner = document.getElementById('active-filter-banner');
      const label = document.getElementById('filter-banner-label');
      const badge = document.getElementById('filter-active-badge');
      if (banner && label) {
        if (parts.length > 0) {
          banner.style.display = 'flex';
          label.textContent = parts.join(' · ');
        } else {
          banner.style.display = 'none';
        }
      }
      if (badge) {
        badge.style.display = parts.length > 0 ? 'inline-flex' : 'none';
        badge.textContent = String(parts.length);
      }
    },

    renderTimeline() {
      const container = document.getElementById('activity-timeline-container');
      const emptyState = document.getElementById('activity-empty-state');
      const loadMoreWrap = document.getElementById('activity-load-more-wrap');
      if (!container) return;

      document.querySelectorAll('.activity-pill-btn').forEach(pill => {
        const active = pill.getAttribute('data-pill') === State.tab;
        pill.classList.toggle('active', active);
        pill.setAttribute('aria-selected', active ? 'true' : 'false');
      });

      document.querySelectorAll('.pa-view-btn').forEach(btn => {
        const active = (btn.getAttribute('data-view') || 'cards') === State.viewMode;
        btn.classList.toggle('active', active);
        btn.setAttribute('aria-pressed', active ? 'true' : 'false');
      });

      if (!State.dateGroups || State.dateGroups.length === 0) {
        container.style.display = 'none';
        if (loadMoreWrap) loadMoreWrap.style.display = 'none';
        if (emptyState) {
          emptyState.style.display = 'flex';
          const tEl = document.getElementById('empty-state-title');
          const dEl = document.getElementById('empty-state-desc');
          if (State.searchQuery.trim()) {
            if (tEl) tEl.textContent = 'No activity matches your search';
            if (dEl) dEl.textContent = `No results found for "${State.searchQuery.trim()}". Try clearing filters.`;
          } else if (State.tab === 'IMPORTANT') {
            if (tEl) tEl.textContent = 'No important updates yet';
            if (dEl) dEl.textContent = 'Important milestones, deadline updates, decisions, and escalations appear here.';
          } else if (State.tab === 'MENTIONS') {
            if (tEl) tEl.textContent = "You haven't been mentioned in this project yet";
            if (dEl) dEl.textContent = 'When teammates @mention you in tasks, discussions, or documents, they appear here.';
          } else {
            if (tEl) tEl.textContent = 'No activity recorded';
            if (dEl) dEl.textContent = 'No activity events match the selected filters.';
          }
        }
        return;
      }

      if (emptyState) emptyState.style.display = 'none';
      container.style.display = 'flex';
      if (loadMoreWrap) loadMoreWrap.style.display = State.hasMore ? 'flex' : 'none';

      if (State.viewMode === 'table') {
        container.innerHTML = this.renderTableHtml(State.dateGroups);
        return;
      }

      container.innerHTML = this.renderCardsGridHtml(State.dateGroups);
    },

    renderCardsGridHtml(groups) {
      const cards = [];
      (groups || []).forEach(group => {
        const dateLabel = [group.dayNumber, group.monthYear].filter(Boolean).join(' ');
        (group.events || []).forEach(ev => {
          const badges = [];
          if (ev.isNewSinceLastVisit) badges.push('<span class="event-chip-badge event-chip-new">New</span>');
          if (ev.isImportant) badges.push('<span class="event-chip-badge event-chip-important">Important</span>');
          if (ev.isMention) badges.push(`<span class="event-chip-badge">${ev.mentionUnread ? 'Unread mention' : 'Mentioned you'}</span>`);
          if (ev.targetCode) badges.push(`<span class="event-chip-badge">${escapeHtml(ev.targetCode)}</span>`);
          if (ev.commentCount > 0) badges.push(`<span class="event-chip-badge">${ev.commentCount} comment${ev.commentCount === 1 ? '' : 's'}</span>`);

          const typeKey = String(ev.categoryKey || ev.category || 'activity').toLowerCase().replace(/[^a-z0-9]+/g, '_');

          cards.push(`
            <article class="pa-activity-card pa-card-type-${escapeHtml(typeKey)}" data-category="${escapeHtml(ev.categoryKey)}" data-type="${escapeHtml(typeKey)}" data-important="${ev.isImportant}" data-id="${escapeHtml(ev.id)}">
              <div class="pa-card-top">
                <div class="pa-card-meta">
                  <span class="timeline-dot dot-${escapeHtml(ev.dotColor || 'gray')}"></span>
                  <span class="event-time">${escapeHtml(dateLabel)}${ev.timeFormatted ? ` · ${escapeHtml(ev.timeFormatted)}` : ''}</span>
                  <span class="meta-separator">·</span>
                  <span class="event-category-tag">${escapeHtml(ev.category || 'ACTIVITY')}</span>
                </div>
                ${ev.canToggleImportance ? `
                  <button type="button" class="btn-event-secondary btn-toggle-importance ${ev.isImportant ? 'is-active' : ''}" data-event-id="${escapeHtml(ev.id)}" data-important="${ev.isImportant}" title="Toggle important">
                    ${ev.isImportant ? '★' : '☆'}
                  </button>` : ''}
              </div>

              <div class="pa-card-body">
                <h3 class="pa-card-title">${escapeHtml(ev.title || '')}</h3>
                ${ev.description ? `<p class="pa-card-desc">${escapeHtml(ev.description)}</p>` : ''}
                ${badges.length > 0 ? `<div class="event-badges-line">${badges.join('')}</div>` : ''}
              </div>

              <div class="pa-card-footer">
                <div class="event-author-row" style="margin-top:0;">
                  <span class="user-avatar-circle">${escapeHtml(ev.actorInitials || 'BR')}</span>
                  <span class="user-name-bold">${escapeHtml(ev.actorName || '')}</span>
                </div>
                <div class="event-action-col">
                  <button type="button" class="btn-event-secondary btn-open-history" data-event-id="${escapeHtml(ev.id)}">History</button>
                  ${ev.targetAvailable !== false ? `
                    <button type="button" class="btn-event-action" data-action="${escapeHtml(ev.actionType)}" data-target="${escapeHtml(ev.actionTargetId)}" data-event-id="${escapeHtml(ev.id)}">
                      <span>${escapeHtml((ev.actionLabel || 'View').replace(' ↗', ''))}</span>
                      <span class="action-arrow">↗</span>
                    </button>` : ''}
                </div>
              </div>
            </article>
          `);
        });
      });

      return `<div class="pa-cards-grid">${cards.join('')}</div>`;
    },

    renderTableHtml(groups) {
      const rows = [];
      (groups || []).forEach(group => {
        const dateLabel = [group.dayNumber, group.monthYear].filter(Boolean).join(' ');
        (group.events || []).forEach(ev => {
          const badges = [];
          if (ev.isNewSinceLastVisit) badges.push('<span class="event-chip-badge event-chip-new">New</span>');
          if (ev.isImportant) badges.push('<span class="event-chip-badge event-chip-important">Important</span>');
          if (ev.targetCode) badges.push(`<span class="event-chip-badge">${escapeHtml(ev.targetCode)}</span>`);
          if (ev.commentCount > 0) badges.push(`<span class="event-chip-badge">${ev.commentCount} comment${ev.commentCount === 1 ? '' : 's'}</span>`);

          rows.push(`
            <tr>
              <td class="pa-td-time">
                <div class="pa-td-date">${escapeHtml(dateLabel)}</div>
                <div class="pa-td-sub">${escapeHtml(ev.timeFormatted || '')}</div>
              </td>
              <td><span class="event-category-tag">${escapeHtml(ev.category || 'ACTIVITY')}</span></td>
              <td>
                <div class="pa-td-title">${escapeHtml(ev.title || '')}</div>
                <div class="pa-td-desc">${escapeHtml(ev.description || '')}</div>
                ${badges.length > 0 ? `<div class="event-badges-line">${badges.join('')}</div>` : ''}
              </td>
              <td>
                <div class="event-author-row" style="margin-top:0;">
                  <span class="user-avatar-circle">${escapeHtml(ev.actorInitials || 'BR')}</span>
                  <span class="user-name-bold">${escapeHtml(ev.actorName || '')}</span>
                </div>
              </td>
              <td>
                <div class="event-action-col">
                  ${ev.canToggleImportance ? `
                    <button type="button" class="btn-event-secondary btn-toggle-importance ${ev.isImportant ? 'is-active' : ''}" data-event-id="${escapeHtml(ev.id)}" data-important="${ev.isImportant}">
                      ${ev.isImportant ? '★ Important' : '☆ Mark important'}
                    </button>` : ''}
                  <button type="button" class="btn-event-secondary btn-open-history" data-event-id="${escapeHtml(ev.id)}">History</button>
                  ${ev.targetAvailable !== false ? `
                    <button type="button" class="btn-event-action" data-action="${escapeHtml(ev.actionType)}" data-target="${escapeHtml(ev.actionTargetId)}" data-event-id="${escapeHtml(ev.id)}">
                      <span>${escapeHtml((ev.actionLabel || 'View').replace(' ↗', ''))}</span>
                      <span class="action-arrow">↗</span>
                    </button>` : ''}
                </div>
              </td>
            </tr>
          `);
        });
      });

      return `
        <div class="pa-table-wrap">
          <table class="pa-activity-table">
            <thead>
              <tr>
                <th>Time &amp; Date</th>
                <th>Category</th>
                <th>Event &amp; Details</th>
                <th>Actor</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>${rows.join('')}</tbody>
          </table>
        </div>
      `;
    },

    renderEventRowHtml(ev) {
      let iconSvg = `<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="12" r="10"></circle><polyline points="12 6 12 12 16 14"></polyline></svg>`;
      if (ev.iconType === 'flag') {
        iconSvg = `<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M4 15s1-1 4-1 5 2 8 2 4-1 4-1V3s-1 1-4 1-5-2-8-2-4 1-4 1z"></path><line x1="4" y1="22" x2="4" y2="15"></line></svg>`;
      } else if (ev.iconType === 'comment') {
        iconSvg = `<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z"></path></svg>`;
      } else if (ev.iconType === 'document') {
        iconSvg = `<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"></path><polyline points="14 2 14 8 20 8"></polyline><line x1="16" y1="13" x2="8" y2="13"></line><line x1="16" y1="17" x2="8" y2="17"></line></svg>`;
      }

      let descHtml = `<p class="event-desc">${escapeHtml(ev.description || '')}</p>`;
      if (ev.statusFrom && ev.statusTo) {
        descHtml = `
          <p class="event-desc">${escapeHtml(ev.description || '')}</p>
          <div class="event-desc event-status-flow">
            <span>Changed</span>
            <span class="status-badge badge-todo">${escapeHtml(ev.statusFrom)}</span>
            <span class="status-arrow">→</span>
            <span class="status-badge badge-inprogress">${escapeHtml(ev.statusTo)}</span>
          </div>`;
      }

      const badges = [];
      if (ev.isNewSinceLastVisit) badges.push('<span class="event-chip-badge event-chip-new">New</span>');
      if (ev.isImportant) badges.push('<span class="event-chip-badge event-chip-important">Important</span>');
      if (ev.isMention) badges.push(`<span class="event-chip-badge">${ev.mentionUnread ? 'Unread mention' : 'Mentioned you'}</span>`);
      if (ev.targetCode) badges.push(`<span class="event-chip-badge">${escapeHtml(ev.targetCode)}</span>`);
      if (ev.targetAvailable === false) badges.push('<span class="event-chip-badge event-chip-unavailable">Item unavailable</span>');
      if (ev.commentCount > 0) badges.push(`<span class="event-chip-badge">${ev.commentCount} comment${ev.commentCount === 1 ? '' : 's'}</span>`);

      return `
        <div class="timeline-event-row" data-category="${escapeHtml(ev.categoryKey)}" data-important="${ev.isImportant}" data-id="${escapeHtml(ev.id)}">
          <div class="timeline-spine-col">
            <span class="timeline-dot dot-${escapeHtml(ev.dotColor || 'gray')}"></span>
            <div class="timeline-line"></div>
          </div>

          <div class="timeline-event-card">
            <div class="event-icon-box ${escapeHtml(ev.iconBgClass || 'icon-bg-blue')}" title="${escapeHtml(ev.category)}">
              ${iconSvg}
            </div>

            <div class="event-body-col">
              <div class="event-meta-top">
                <span class="event-time">${escapeHtml(ev.timeFormatted || '')}</span>
                <span class="meta-separator">·</span>
                <span class="event-category-tag">${escapeHtml(ev.category || 'ACTIVITY')}</span>
              </div>

              <h3 class="event-title">${escapeHtml(ev.title || '')}</h3>
              ${descHtml}
              ${badges.length > 0 ? `<div class="event-badges-line">${badges.join('')}</div>` : ''}

              <div class="event-author-row">
                <span class="user-avatar-circle">${escapeHtml(ev.actorInitials || 'BR')}</span>
                <span class="user-name-bold">${escapeHtml(ev.actorName || '')}</span>
                <span class="meta-separator">·</span>
                <span class="user-team-muted">${escapeHtml(ev.actorTeam || '')}</span>
              </div>
            </div>

            <div class="event-action-col">
              ${ev.canToggleImportance ? `
                <button type="button" class="btn-event-secondary btn-toggle-importance ${ev.isImportant ? 'is-active' : ''}" data-event-id="${escapeHtml(ev.id)}" data-important="${ev.isImportant}" title="Toggle important">
                  ${ev.isImportant ? '★ Important' : '☆ Mark important'}
                </button>` : ''}
              <button type="button" class="btn-event-secondary btn-open-history" data-event-id="${escapeHtml(ev.id)}" title="View full change history & comments">
                History
              </button>
              <button type="button" class="btn-event-secondary btn-copy-act-link" data-event-id="${escapeHtml(ev.id)}" title="Copy activity link">
                Copy
              </button>
              ${ev.targetAvailable !== false ? `
                <button type="button" class="btn-event-action" data-action="${escapeHtml(ev.actionType)}" data-target="${escapeHtml(ev.actionTargetId)}" data-event-id="${escapeHtml(ev.id)}">
                  <span>${escapeHtml((ev.actionLabel || 'View').replace(' ↗', ''))}</span>
                  <span class="action-arrow">↗</span>
                </button>` : ''}
            </div>
          </div>
        </div>`;
    },

    renderAccessDenied() {
      const container = document.getElementById('activity-timeline-container');
      const emptyState = document.getElementById('activity-empty-state');
      if (container) container.style.display = 'none';
      if (emptyState) {
        emptyState.style.display = 'flex';
        const tEl = document.getElementById('empty-state-title');
        const dEl = document.getElementById('empty-state-desc');
        if (tEl) tEl.textContent = 'Access denied';
        if (dEl) dEl.textContent = 'You do not have permission to view this project\'s activity journal.';
      }
    },

    renderErrorState(message, showRetry) {
      const container = document.getElementById('activity-timeline-container');
      const emptyState = document.getElementById('activity-empty-state');
      const retryBtn = document.getElementById('btn-retry-activity');
      if (container) container.style.display = 'none';
      if (emptyState) {
        emptyState.style.display = 'flex';
        const tEl = document.getElementById('empty-state-title');
        const dEl = document.getElementById('empty-state-desc');
        if (tEl) tEl.textContent = 'Could not load activity';
        if (dEl) dEl.textContent = message;
        if (retryBtn) retryBtn.style.display = showRetry ? 'inline-flex' : 'none';
      }
    },

    async openActivityDetailModal(activityId) {
      const modal = document.getElementById('activity-detail-modal');
      const body = document.getElementById('act-modal-body');
      const titleEl = document.getElementById('act-modal-title');
      const catEl = document.getElementById('act-modal-category');
      if (!modal || !body) return;

      body.innerHTML = '<p style="font-size:0.82rem;color:var(--dash-text-muted);">Loading activity history...</p>';
      modal.style.display = 'flex';

      try {
        const res = await fetch(`/api/projects/${encodeURIComponent(this.projectId)}/activities/${encodeURIComponent(activityId)}`, {
          credentials: 'same-origin'
        });
        if (!res.ok) throw new Error(`HTTP ${res.status}`);
        const detail = await res.json();
        const ev = detail.activity;

        if (catEl) catEl.textContent = `${ev.category || 'ACTIVITY'} · ${ev.dateFormatted || ''} ${ev.timeFormatted || ''}`;
        if (titleEl) titleEl.textContent = ev.title || 'Activity Detail';

        const diffRows = (detail.fieldChanges || []).length > 0
          ? `<table class="activity-diff-table">
               <thead><tr><th>Field</th><th>Previous</th><th>Updated</th></tr></thead>
               <tbody>
                 ${detail.fieldChanges.map(c => `<tr><td><strong>${escapeHtml(c.field)}</strong></td><td>${escapeHtml(c.previousValue)}</td><td>${escapeHtml(c.updatedValue)}</td></tr>`).join('')}
               </tbody>
             </table>`
          : '';

        const taskHist = detail.taskHistory
          ? `<div style="padding:0.75rem;border:1px solid var(--dash-border);border-radius:10px;background:var(--dash-bg-search);font-size:0.78rem;">
               <strong>Task History · ${escapeHtml(detail.taskHistory.title)}</strong>
               <div style="margin-top:0.35rem;color:var(--dash-text-muted);">
                 Assignee: ${escapeHtml(detail.taskHistory.currentAssignee)} · Status: ${escapeHtml(detail.taskHistory.status)} · Time tracked: ${Math.round((detail.taskHistory.trackedMinutes || 0) / 60 * 10) / 10}h
               </div>
               ${(detail.taskHistory.historyEntries || []).length > 0 ? `<ul style="margin:0.45rem 0 0 1.1rem;padding:0;">
                 ${detail.taskHistory.historyEntries.map(h => `<li>${escapeHtml(h.fromStatus || '—')} → <strong>${escapeHtml(h.toStatus)}</strong> (${escapeHtml(h.changedBy || 'System')})</li>`).join('')}
               </ul>` : ''}
             </div>`
          : '';

        const commentsList = (detail.comments || []).length > 0
          ? detail.comments.map(c => `
              <div class="activity-comment-item">
                <div style="display:flex;justify-content:space-between;margin-bottom:0.2rem;">
                  <strong>${escapeHtml(c.authorName)}</strong>
                  <span style="color:var(--dash-text-muted);font-size:0.7rem;">${escapeHtml(c.timeFormatted)}</span>
                </div>
                <div>${escapeHtml(c.body)}</div>
              </div>`).join('')
          : '<p style="margin:0;font-size:0.75rem;color:var(--dash-text-muted);">No comments on this activity yet.</p>';

        body.innerHTML = `
          <p style="margin:0;font-size:0.84rem;line-height:1.5;">${escapeHtml(ev.description || '')}</p>
          <div style="font-size:0.75rem;color:var(--dash-text-muted);">
            Actor: <strong>${escapeHtml(ev.actorName)}</strong> (${escapeHtml(ev.actorTeam)})
          </div>
          ${diffRows}
          ${taskHist}
          <div class="activity-comments-box">
            <strong style="font-size:0.78rem;">Discussion Replies</strong>
            <div id="act-modal-comments-list" style="display:flex;flex-direction:column;gap:0.45rem;">${commentsList}</div>
            ${detail.canComment ? `
              <form class="activity-comment-form" id="act-modal-comment-form">
                <input type="text" id="act-modal-comment-input" placeholder="Add a reply without altering audit history..." required>
                <button type="submit" class="btn-jump-apply">Reply</button>
              </form>` : ''}
          </div>
          <p style="margin:0;font-size:0.7rem;color:var(--dash-text-muted);font-style:italic;">${escapeHtml(detail.auditNotice || '')}</p>
        `;

        const commentForm = document.getElementById('act-modal-comment-form');
        if (commentForm) {
          commentForm.onsubmit = async (e) => {
            e.preventDefault();
            const inp = document.getElementById('act-modal-comment-input');
            const txt = inp ? inp.value.trim() : '';
            if (!txt) return;
            const postRes = await fetch(`/api/projects/${encodeURIComponent(this.projectId)}/activities/${encodeURIComponent(activityId)}/comments`, {
              method: 'POST',
              credentials: 'same-origin',
              headers: getCsrfHeaders({ 'Content-Type': 'application/json' }),
              body: JSON.stringify({ body: txt })
            });
            if (postRes.ok) {
              await this.openActivityDetailModal(activityId);
              this.fetchFeed(false);
            }
          };
        }
      } catch (err) {
        body.innerHTML = '<p style="font-size:0.82rem;color:#dc2626;">Could not load activity details.</p>';
      }
    },

    exportFeed(format = 'csv') {
      if (!this.projectId) return;
      const params = this.buildQueryParams(null);
      params.set('format', format);
      window.location.href = `/api/projects/${encodeURIComponent(this.projectId)}/activities/export?${params.toString()}`;
    },

    resetFilters() {
      State.searchQuery = '';
      State.dateRange = 'ALL';
      State.from = '';
      State.to = '';
      State.actorUserId = '';
      State.category = '';
      State.activityType = '';
      State.importance = '';
      State.targetType = '';
      State.status = '';

      const setVal = (id, v) => { const e = document.getElementById(id); if (e) e.value = v; };
      setVal('activity-search-input', '');
      setVal('filter-date-range', 'ALL');
      setVal('filter-employee', '');
      setVal('filter-target-type', '');
      setVal('filter-importance', '');
      setVal('filter-status', '');
      setVal('filter-activity-type', '');
      setVal('filter-custom-from', '');
      setVal('filter-custom-to', '');
      setVal('jump-date-from', '');
      setVal('jump-date-to', '');
      const clr = document.getElementById('activity-search-clear-btn');
      if (clr) clr.style.display = 'none';
      this.fetchFeed(false);
    },

    bindEvents() {
      const searchInput = document.getElementById('activity-search-input');
      const searchClearBtn = document.getElementById('activity-search-clear-btn');
      if (searchInput) {
        searchInput.oninput = (e) => {
          State.searchQuery = e.target.value;
          if (searchClearBtn) searchClearBtn.style.display = State.searchQuery ? 'block' : 'none';
          if (searchTimer) clearTimeout(searchTimer);
          searchTimer = setTimeout(() => this.fetchFeed(false), 300);
        };
      }
      if (searchClearBtn) {
        searchClearBtn.onclick = () => {
          if (searchInput) searchInput.value = '';
          State.searchQuery = '';
          searchClearBtn.style.display = 'none';
          this.fetchFeed(false);
        };
      }

      document.querySelectorAll('.activity-pill-btn').forEach(pill => {
        pill.onclick = (e) => {
          e.preventDefault();
          State.tab = pill.getAttribute('data-pill') || 'ALL';
          this.fetchFeed(false);
        };
      });

      const viewBtns = document.querySelectorAll('.pa-view-btn');
      viewBtns.forEach(btn => {
        btn.onclick = () => {
          const nextView = btn.getAttribute('data-view') || 'cards';
          if (State.viewMode === nextView) return;
          State.viewMode = nextView;
          viewBtns.forEach(b => b.classList.toggle('active', b === btn));
          this.renderTimeline();
        };
      });

      const sortBtn = document.getElementById('activity-sort-btn');
      const sortMenu = document.getElementById('activity-sort-menu');
      const sortLabel = document.getElementById('activity-sort-label');
      if (sortBtn && sortMenu) {
        sortBtn.onclick = (e) => {
          e.stopPropagation();
          sortMenu.style.display = sortMenu.style.display === 'flex' ? 'none' : 'flex';
        };
        sortMenu.querySelectorAll('.sort-option').forEach(opt => {
          opt.onclick = (e) => {
            e.stopPropagation();
            State.sort = opt.getAttribute('data-sort') || 'LATEST';
            if (sortLabel) sortLabel.textContent = opt.textContent;
            sortMenu.querySelectorAll('.sort-option').forEach(o => o.classList.remove('active'));
            opt.classList.add('active');
            sortMenu.style.display = 'none';
            this.fetchFeed(false);
          };
        });
      }

      const exportBtn = document.getElementById('btn-activity-export');
      const exportMenu = document.getElementById('activity-export-menu');
      if (exportBtn && exportMenu) {
        exportBtn.onclick = (e) => {
          e.stopPropagation();
          exportMenu.style.display = exportMenu.style.display === 'flex' ? 'none' : 'flex';
        };
      }
      const csvBtn = document.getElementById('btn-export-csv');
      if (csvBtn) csvBtn.onclick = () => { if (exportMenu) exportMenu.style.display = 'none'; this.exportFeed('csv'); };
      const pdfBtn = document.getElementById('btn-export-pdf');
      if (pdfBtn) pdfBtn.onclick = () => { if (exportMenu) exportMenu.style.display = 'none'; this.exportFeed('pdf'); };

      const filterToggleBtn = document.getElementById('btn-activity-filter-toggle');
      const filterPopover = document.getElementById('activity-filter-popover');
      const drSelect = document.getElementById('filter-date-range');
      const customDatesRow = document.getElementById('filter-pop-custom-dates');
      if (drSelect && customDatesRow) {
        drSelect.onchange = () => {
          customDatesRow.style.display = drSelect.value === 'CUSTOM' ? 'flex' : 'none';
          if (filterPopover && filterPopover.style.display === 'flex') {
            positionFilterPopover();
          }
        };
      }
      function positionFilterPopover() {
        if (!filterToggleBtn || !filterPopover) return;
        const btnRect = filterToggleBtn.getBoundingClientRect();
        const sidebar = document.getElementById('app-sidebar');
        const sidebarRight = (sidebar && window.innerWidth > 768) ? sidebar.getBoundingClientRect().right : 0;
        const popW = filterPopover.offsetWidth || Math.min(440, window.innerWidth - 32);
        const popH = filterPopover.offsetHeight || 340;
        const minLeft = sidebarRight + 16;
        const maxLeft = Math.max(minLeft, window.innerWidth - popW - 16);
        let left = Math.max(minLeft, Math.min(btnRect.left, maxLeft));
        let top = btnRect.bottom + 8;
        if (top + popH > window.innerHeight - 16 && (btnRect.top - popH - 8) >= 16) {
          top = btnRect.top - popH - 8;
        }
        filterPopover.style.left = `${Math.round(left)}px`;
        filterPopover.style.top = `${Math.round(Math.max(12, top))}px`;
      }
      if (filterToggleBtn && filterPopover) {
        if (filterPopover.parentElement !== document.body) {
          document.body.appendChild(filterPopover);
        }
        filterToggleBtn.onclick = (e) => {
          e.stopPropagation();
          const opening = filterPopover.style.display !== 'flex';
          filterPopover.style.display = opening ? 'flex' : 'none';
          if (opening) {
            positionFilterPopover();
          }
        };
        window.addEventListener('resize', () => {
          if (filterPopover.style.display === 'flex') positionFilterPopover();
        });
      }
      const closePopBtn = document.getElementById('btn-filter-pop-close');
      if (closePopBtn && filterPopover) closePopBtn.onclick = () => { filterPopover.style.display = 'none'; };

      const resetPopBtn = document.getElementById('btn-filter-pop-reset');
      if (resetPopBtn) resetPopBtn.onclick = () => { if (filterPopover) filterPopover.style.display = 'none'; this.resetFilters(); };

      const applyPopBtn = document.getElementById('btn-filter-pop-apply');
      if (applyPopBtn) {
        applyPopBtn.onclick = () => {
          State.dateRange = document.getElementById('filter-date-range')?.value || 'ALL';
          if (State.dateRange === 'CUSTOM') {
            State.from = document.getElementById('filter-custom-from')?.value || '';
            State.to = document.getElementById('filter-custom-to')?.value || '';
          } else {
            State.from = '';
            State.to = '';
          }
          State.actorUserId = document.getElementById('filter-employee')?.value || '';
          State.targetType = document.getElementById('filter-target-type')?.value || '';
          State.importance = document.getElementById('filter-importance')?.value || '';
          State.status = document.getElementById('filter-status')?.value || '';
          State.activityType = document.getElementById('filter-activity-type')?.value || '';
          if (filterPopover) filterPopover.style.display = 'none';
          this.fetchFeed(false);
        };
      }

      const bannerClearBtn = document.getElementById('filter-banner-clear-btn');
      if (bannerClearBtn) bannerClearBtn.onclick = () => this.resetFilters();
      const resetBtn = document.getElementById('btn-reset-filters');
      if (resetBtn) resetBtn.onclick = () => this.resetFilters();
      const retryBtn = document.getElementById('btn-retry-activity');
      if (retryBtn) retryBtn.onclick = () => this.fetchFeed(false);

      const loadMoreBtn = document.getElementById('btn-load-more-activity');
      if (loadMoreBtn) loadMoreBtn.onclick = () => this.fetchFeed(true);

      // Since Your Last Visit -> Review & update personal read cursor
      const reviewNewBtn = document.getElementById('btn-review-new-activity');
      if (reviewNewBtn) {
        reviewNewBtn.onclick = async () => {
          State.tab = 'ALL';
          await fetch(`/api/projects/${encodeURIComponent(this.projectId)}/activities/read-cursor`, {
            method: 'PUT',
            credentials: 'same-origin',
            headers: getCsrfHeaders({ 'Content-Type': 'application/json' }),
            body: JSON.stringify({
              lastViewedActivityId: State.events[0]?.id || null,
              markMentionsRead: true
            })
          }).catch(() => {});
          await this.fetchFeed(false);
          const firstGroup = document.querySelector('.timeline-date-group');
          if (firstGroup) firstGroup.scrollIntoView({ behavior: 'smooth' });
          this.showToast('Marked new project activity as reviewed for your account.');
        };
      }

      // Jump To date navigation (Right rail)
      const jumpDatePopover = document.getElementById('jump-date-popover');
      document.querySelectorAll('.jump-to-row').forEach(btn => {
        btn.onclick = () => {
          const jump = btn.getAttribute('data-jump');
          if (jump === 'today') {
            State.dateRange = State.dateRange === 'TODAY' ? 'ALL' : 'TODAY';
            State.from = '';
            State.to = '';
            this.fetchFeed(false);
          } else if (jump === 'week') {
            State.dateRange = State.dateRange === 'PREV_WEEK' ? 'ALL' : 'PREV_WEEK';
            State.from = '';
            State.to = '';
            this.fetchFeed(false);
          } else if (jump === 'month') {
            State.dateRange = State.dateRange === 'PREV_MONTH' ? 'ALL' : 'PREV_MONTH';
            State.from = '';
            State.to = '';
            this.fetchFeed(false);
          } else if (jump === 'choose' && jumpDatePopover) {
            jumpDatePopover.style.display = jumpDatePopover.style.display === 'flex' ? 'none' : 'flex';
          }
        };
      });

      const jumpApply = document.getElementById('btn-jump-date-apply');
      if (jumpApply) {
        jumpApply.onclick = () => {
          const fromV = document.getElementById('jump-date-from')?.value || '';
          const toV = document.getElementById('jump-date-to')?.value || fromV;
          State.dateRange = 'CUSTOM';
          State.from = fromV;
          State.to = toV;
          if (jumpDatePopover) jumpDatePopover.style.display = 'none';
          this.fetchFeed(false);
        };
      }
      const jumpClear = document.getElementById('btn-jump-date-clear');
      if (jumpClear) {
        jumpClear.onclick = () => {
          State.dateRange = 'ALL';
          State.from = '';
          State.to = '';
          if (jumpDatePopover) jumpDatePopover.style.display = 'none';
          this.fetchFeed(false);
        };
      }

      // Right-rail category filters
      document.querySelectorAll('.filter-item-row').forEach(row => {
        row.onclick = () => {
          const cat = row.getAttribute('data-cat');
          State.category = (State.category === cat) ? '' : cat;
          this.fetchFeed(false);
        };
      });

      const notifBtn = document.getElementById('btn-notification-prefs');
      if (notifBtn) {
        notifBtn.onclick = () => {
          window.location.href = '/pages/settings/notifications/notifications.html';
        };
      }

      const modalClose = document.getElementById('act-modal-close');
      const modal = document.getElementById('activity-detail-modal');
      if (modalClose && modal) modalClose.onclick = () => { modal.style.display = 'none'; };
      if (modal) modal.onclick = (e) => { if (e.target === modal) modal.style.display = 'none'; };

      // Timeline action delegation (important toggle, history modal, copy link, deep link)
      const timelineContainer = document.getElementById('activity-timeline-container');
      if (timelineContainer && !this._eventsBound) {
        timelineContainer.addEventListener('click', async (e) => {
          const impBtn = e.target.closest('.btn-toggle-importance');
          if (impBtn) {
            e.preventDefault();
            const eventId = impBtn.getAttribute('data-event-id');
            const cur = impBtn.getAttribute('data-important') === 'true';
            const r = await fetch(`/api/projects/${encodeURIComponent(this.projectId)}/activities/${encodeURIComponent(eventId)}/importance`, {
              method: 'PUT',
              credentials: 'same-origin',
              headers: getCsrfHeaders({ 'Content-Type': 'application/json' }),
              body: JSON.stringify({ important: !cur })
            });
            if (r.ok) {
              this.showToast(!cur ? 'Marked activity as important' : 'Removed important highlight');
              await this.fetchFeed(false);
            }
            return;
          }

          const histBtn = e.target.closest('.btn-open-history');
          if (histBtn) {
            e.preventDefault();
            await this.openActivityDetailModal(histBtn.getAttribute('data-event-id'));
            return;
          }

          const copyBtn = e.target.closest('.btn-copy-act-link');
          if (copyBtn) {
            e.preventDefault();
            const eventId = copyBtn.getAttribute('data-event-id');
            const url = `${window.location.origin}/pages/projects/project-tabs/project-detail/project-detail.html?id=${encodeURIComponent(this.projectId)}&tab=activity&activityId=${encodeURIComponent(eventId)}`;
            if (navigator.clipboard) navigator.clipboard.writeText(url).catch(() => {});
            this.showToast('Activity link copied');
            return;
          }

          const btn = e.target.closest('.btn-event-action');
          if (!btn) return;
          e.preventDefault();
          const actionType = btn.getAttribute('data-action');
          const targetId = btn.getAttribute('data-target');
          if (window.ProjectTabController && typeof window.ProjectTabController.switchTab === 'function') {
            if (actionType === 'task') {
              window.ProjectTabController.switchTab('tasks', { selectedTaskId: targetId, showDrawer: true });
            } else if (actionType === 'document' || actionType === 'comment' || actionType === 'file') {
              window.ProjectTabController.switchTab('documents', { selectedDocId: targetId });
            } else if (actionType === 'milestone' || actionType === 'decision' || actionType === 'overview') {
              window.ProjectTabController.switchTab('overview');
            }
          }
        });
        this._eventsBound = true;
      }

      if (!this._globalMenusBound) {
        document.addEventListener('click', (e) => {
          if (sortMenu && !sortMenu.contains(e.target) && e.target !== sortBtn) sortMenu.style.display = 'none';
          if (exportMenu && !exportMenu.contains(e.target) && e.target !== exportBtn) exportMenu.style.display = 'none';
          if (filterPopover && !filterPopover.contains(e.target) && !e.target.closest('#btn-activity-filter-toggle')) filterPopover.style.display = 'none';
        });
        this._globalMenusBound = true;
      }
    },

    showToast(message) {
      let toast = document.getElementById('project-activity-toast');
      if (!toast) {
        toast = document.createElement('div');
        toast.id = 'project-activity-toast';
        toast.style.cssText = 'position:fixed;bottom:24px;right:24px;background:#111;color:#fff;padding:0.65rem 1.15rem;border-radius:8px;font-size:0.8125rem;font-weight:600;box-shadow:0 6px 20px rgba(0,0,0,0.2);z-index:99999;transition:opacity 0.25s ease,transform 0.25s ease;opacity:0;transform:translateY(12px);pointer-events:none;';
        document.body.appendChild(toast);
      }
      toast.textContent = message;
      toast.style.opacity = '1';
      toast.style.transform = 'translateY(0)';
      if (this.toastTimeout) clearTimeout(this.toastTimeout);
      this.toastTimeout = setTimeout(() => {
        toast.style.opacity = '0';
        toast.style.transform = 'translateY(12px)';
      }, 2600);
    }
  };

  window.ProjectActivity = ProjectActivity;
})(window);
