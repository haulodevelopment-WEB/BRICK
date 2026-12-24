/**
 * Brick — Personal Overview, Work Summary & Performance Trends (/pages/profile-page/components/personal-overview.js)
 * Renders all Personal Overview KPI cards, SVG charts, time breakdowns, completed work tables, and CSV export.
 */
(function (global) {
  'use strict';

  const PERIOD_OPTIONS = [
    { key: 'TODAY', label: 'Today' },
    { key: 'THIS_WEEK', label: 'This Week' },
    { key: 'THIS_MONTH', label: 'This Month' },
    { key: 'LAST_30_DAYS', label: 'Last 30 Days' },
    { key: 'LAST_90_DAYS', label: 'Last 90 Days' },
    { key: 'THIS_QUARTER', label: 'This Quarter' },
    { key: 'THIS_YEAR', label: 'This Year' },
    { key: 'LAST_YEAR', label: 'Last Year' },
    { key: 'CUSTOM', label: 'Custom Date Range' },
    { key: 'ALL_TIME', label: 'All Time' }
  ];

  function fmtMinutes(mins) {
    const total = Number(mins || 0);
    if (!Number.isFinite(total) || total <= 0) return '0h';
    const hrs = total / 60;
    if (total < 60) return `${total}m`;
    if (Math.abs(hrs - Math.round(hrs)) < 0.05) return `${Math.round(hrs)}h`;
    return `${(Math.round(hrs * 10) / 10).toFixed(1)}h`;
  }

  function fmtNum(val, suffix = '') {
    if (val === null || val === undefined || Number.isNaN(Number(val))) return 'Insufficient data';
    return `${Number(val)}${suffix}`;
  }

  function kpiValClass(val) {
    return (val === null || val === undefined || Number.isNaN(Number(val)))
      ? 'profile-kpi-num po-kpi-num--text'
      : 'profile-kpi-num';
  }

  let activeWorkloadType = 'ALL';
  let upcomingWorkloadExpanded = false;
  let activeTimeCategory = 'ALL';

  function sortIndicator(activeKey, activeDir, colKey) {
    if (activeKey !== colKey) return '↕';
    return activeDir === 'asc' ? '↑' : '↓';
  }

  function priorityPill(priority) {
    const p = String(priority || 'MEDIUM').toUpperCase();
    const cls = p === 'URGENT' || p === 'HIGH' ? 'po-pill--danger' : (p === 'MEDIUM' ? 'po-pill--warn' : '');
    return `<span class="po-pill ${cls}">${escapeHtml(p)}</span>`;
  }

  function metricBox(label, val, { tone = '', emptyText = 'No data', note = '' } = {}) {
    const isMissing = val === null || val === undefined || (typeof val === 'number' && Number.isNaN(val));
    return `
      <div class="po-stat-box ${tone ? `po-stat-box--${tone}` : ''}">
        <div class="po-stat-label">${escapeHtml(label)}</div>
        ${isMissing
          ? `<div class="po-stat-empty">${escapeHtml(emptyText)}</div>`
          : `<div class="po-stat-value">${escapeHtml(String(val))}</div>`}
        ${note ? `<div class="po-stat-note">${escapeHtml(note)}</div>` : ''}
      </div>
    `;
  }

  function renderTimeEntriesListHtml(entries, catFilter) {
    const filtered = (entries || []).filter((e) => catFilter === 'ALL' || String(e.activityCategory || 'OTHER').toUpperCase() === catFilter);
    if (!filtered.length) {
      return `
        <div class="po-empty-box">
          <span>No ${catFilter === 'ALL' ? '' : `${escapeHtml(catFilter.toLowerCase())} `}time entries recorded in this date range.</span>
          <button type="button" class="profile-btn-secondary po-btn-sm" data-open-log-time>+ Log Time</button>
        </div>
      `;
    }
    return `
      <div class="profile-list-stack po-scroll-list">
        ${filtered.slice(0, 25).map((e) => `
          <div class="profile-list-item">
            <div>
              <div class="profile-item-title">${escapeHtml(e.taskTitle || e.projectName || e.meetingTitle || e.activityCategory)}</div>
              <div class="profile-item-sub">${escapeHtml(fmtDate(e.entryDate))} · <span class="po-inline-cat">${escapeHtml(e.activityCategory || 'OTHER')}</span> · ${e.billable ? 'Billable' : 'Non-billable'}${e.description ? ` · ${escapeHtml(e.description)}` : ''}</div>
            </div>
            <div style="text-align:right;white-space:nowrap;">
              <strong>${escapeHtml(fmtMinutes(e.durationMinutes))}</strong><br>
              <span class="po-pill ${e.approvalStatus === 'APPROVED' ? 'po-pill--good' : 'po-pill--warn'}">${escapeHtml(e.approvalStatus)}</span>
            </div>
          </div>
        `).join('')}
      </div>
    `;
  }

  function hasActiveFilter(filterState = {}) {
    return (
      (filterState.period && filterState.period !== 'LAST_30_DAYS') ||
      Boolean(filterState.projectId) ||
      (filterState.priority && filterState.priority !== 'ALL') ||
      (filterState.status && filterState.status !== 'ALL') ||
      (filterState.billable !== null && filterState.billable !== undefined)
    );
  }

  function fmtEmptyMetric(val, suffix, emptyLabel, hint) {
    if (val !== null && val !== undefined && !Number.isNaN(Number(val))) {
      return `<div class="profile-kpi-num">${escapeHtml(`${Number(val)}${suffix}`)}</div>`;
    }
    return `<div class="po-kpi-empty-badge" title="${escapeHtml(hint)}">${escapeHtml(emptyLabel)}</div>`;
  }

  function urgencyBadge(dueDate) {
    if (!dueDate) return '';
    const due = new Date(`${dueDate}T00:00:00`);
    if (Number.isNaN(due.getTime())) return '';
    const now = new Date();
    const today = new Date(now.getFullYear(), now.getMonth(), now.getDate());
    const diffDays = Math.round((due.getTime() - today.getTime()) / 86400000);
    if (diffDays < 0) {
      return `<span class="po-pill po-pill--danger">Overdue ${Math.abs(diffDays)}d</span>`;
    }
    if (diffDays === 0) {
      return '<span class="po-pill po-pill--warn">Today</span>';
    }
    if (diffDays === 1) {
      return '<span class="po-pill po-pill--good">Tomorrow</span>';
    }
    if (diffDays <= 7) {
      return `<span class="po-pill po-pill--good">In ${diffDays}d</span>`;
    }
    return `<span class="po-pill">In ${diffDays}d</span>`;
  }

  function renderWorkloadListHtml(workloadItems, typeFilter) {
    const filtered = (workloadItems || []).filter((item) => typeFilter === 'ALL' || item.itemType === typeFilter);
    if (!filtered.length) {
      return '<p class="profile-item-sub" style="margin-top:0.5rem;">No upcoming commitments match this filter in the next 30 days.</p>';
    }
    const visible = upcomingWorkloadExpanded ? filtered : filtered.slice(0, 3);
    const remaining = filtered.length - 3;
    const toggleHtml = filtered.length > 3 ? `
      <div style="margin-top:0.75rem; display:flex; justify-content:flex-start;">
        <button type="button" class="po-chip-btn" id="po-workload-readmore-btn" data-workload-readmore="true">
          ${upcomingWorkloadExpanded ? 'Show less' : `Read more (${remaining} more)...`}
        </button>
      </div>
    ` : '';
    return `
      <div class="profile-list-stack">
        ${visible.map((item) => `
          <div class="profile-list-item">
            <div>
              <a href="${escapeHtml(item.url || '/pages/dashboard/dashboard.html')}" class="profile-item-title">${escapeHtml(item.title)}</a>
              <div class="profile-item-sub">${escapeHtml(item.subtitle || '')} · Due ${escapeHtml(fmtDate(item.dueDate))}</div>
            </div>
            <div class="po-workload-badges">
              ${urgencyBadge(item.dueDate)}
              <span class="profile-badge">${escapeHtml(item.itemType)}</span>
            </div>
          </div>
        `).join('')}
      </div>
      ${toggleHtml}
    `;
  }

  function fmtDate(d) {
    if (!d) return '—';
    const dt = new Date(`${d}T00:00:00`);
    if (Number.isNaN(dt.getTime())) return String(d);
    return dt.toLocaleDateString('en-GB', { day: '2-digit', month: 'short', year: 'numeric' });
  }

  function fmtTs(ts) {
    if (!ts) return '—';
    const d = new Date(ts);
    return Number.isNaN(d.getTime()) ? '' : d.toLocaleString('en-GB', { day: '2-digit', month: 'short', hour: '2-digit', minute: '2-digit' });
  }

  function deliveryBadge(status, delayDays) {
    if (status === 'ON_TIME') {
      return '<span class="po-pill po-pill--good">On Time</span>';
    }
    if (status === 'DELAYED') {
      return `<span class="po-pill po-pill--warn">Delayed +${Number(delayDays || 0)}d</span>`;
    }
    return '<span class="po-pill">No Deadline</span>';
  }

  function renderSvgBarChart(points, valueKey, { accent = false, suffix = '', unitDecimals = 0 } = {}) {
    if (!Array.isArray(points) || !points.length) {
      return '<p class="profile-item-sub">No data points for this period.</p>';
    }

    const numericVals = points.map((p) => (p[valueKey] === null || p[valueKey] === undefined ? 0 : Number(p[valueKey])));
    const maxVal = Math.max(...numericVals, 1);
    const width = Math.max(380, points.length * 64);
    const height = 165;
    const padTop = 26;
    const padBottom = 28;
    const chartH = height - padTop - padBottom;
    const colW = width / points.length;
    const barW = Math.min(34, Math.max(18, colW * 0.48));

    const bars = points.map((pt, idx) => {
      const raw = pt[valueKey];
      const hasVal = raw !== null && raw !== undefined;
      const val = hasVal ? Number(raw) : 0;
      const barH = hasVal && val > 0 ? Math.max(6, Math.round((val / maxVal) * chartH)) : 3;
      const x = Math.round(idx * colW + (colW - barW) / 2);
      const y = Math.round(padTop + chartH - barH);
      const displayVal = !hasVal ? 'N/A' : (unitDecimals > 0 ? val.toFixed(unitDecimals) : String(Math.round(val))) + suffix;
      const fill = !hasVal || val === 0 ? '#E4E4E7' : (accent ? '#DDF247' : '#09090B');
      const textFill = '#52525B';

      return `
        <g class="po-chart-col">
          <title>${escapeHtml(pt.label)} (${escapeHtml(pt.yearMonth || '')}): ${escapeHtml(displayVal)}</title>
          <text x="${x + barW / 2}" y="${Math.max(14, y - 7)}" text-anchor="middle" font-size="11" font-weight="700" fill="${textFill}">${escapeHtml(displayVal)}</text>
          <rect x="${x}" y="${y}" width="${barW}" height="${barH}" rx="6" fill="${fill}" />
          <text x="${x + barW / 2}" y="${height - 8}" text-anchor="middle" font-size="11" font-weight="600" fill="#71717A">${escapeHtml(pt.label)}</text>
        </g>
      `;
    }).join('');

    const hasNonZero = numericVals.some((v) => v > 0);
    return `
      <div class="po-chart-wrap">
        <svg viewBox="0 0 ${width} ${height}" class="po-svg-chart" role="img" aria-label="Trend bar chart">
          <line x1="8" y1="${padTop + chartH}" x2="${width - 8}" y2="${padTop + chartH}" stroke="#E4E4E7" stroke-width="1" />
          ${bars}
        </svg>
      </div>
      ${!hasNonZero ? '<p class="po-chart-hint">No completions recorded in these months yet — completed deliverables will chart here automatically.</p>' : ''}
    `;
  }

  function renderSvgLineChart(points, valueKey, { suffix = '%', yMaxFixed = 100 } = {}) {
    if (!Array.isArray(points) || !points.length) {
      return '<p class="profile-item-sub">No trend data points available.</p>';
    }

    const width = Math.max(380, points.length * 64);
    const height = 165;
    const padTop = 26;
    const padBottom = 28;
    const padX = 28;
    const chartH = height - padTop - padBottom;
    const usableW = width - padX * 2;
    const stepX = points.length > 1 ? usableW / (points.length - 1) : 0;

    const coords = points.map((pt, idx) => {
      const raw = pt[valueKey];
      const hasVal = raw !== null && raw !== undefined;
      const val = hasVal ? Number(raw) : null;
      const clamped = val === null ? 0 : Math.max(0, Math.min(yMaxFixed, val));
      const x = Math.round(padX + idx * stepX);
      const y = Math.round(padTop + chartH - (clamped / yMaxFixed) * chartH);
      return { x, y, hasVal, val, label: pt.label, yearMonth: pt.yearMonth };
    });

    const validCoords = coords.filter((c) => c.hasVal);
    const polyPoints = validCoords.map((c) => `${c.x},${c.y}`).join(' ');

    const dots = coords.map((c) => {
      const lbl = c.hasVal ? `${c.val.toFixed(1)}${suffix}` : 'N/A';
      return `
        <g>
          <title>${escapeHtml(c.label)} (${escapeHtml(c.yearMonth || '')}): ${escapeHtml(lbl)}</title>
          ${c.hasVal ? `<circle cx="${c.x}" cy="${c.y}" r="4.5" fill="#DDF247" stroke="#09090B" stroke-width="2" />` : ''}
          <text x="${c.x}" y="${c.hasVal ? Math.max(14, c.y - 10) : padTop + chartH - 8}" text-anchor="middle" font-size="10.5" font-weight="700" fill="${c.hasVal ? '#18181B' : '#A1A1AA'}">${escapeHtml(lbl)}</text>
          <text x="${c.x}" y="${height - 8}" text-anchor="middle" font-size="11" font-weight="600" fill="#71717A">${escapeHtml(c.label)}</text>
        </g>
      `;
    }).join('');

    const hasValidLine = validCoords.length > 0;
    return `
      <div class="po-chart-wrap">
        <svg viewBox="0 0 ${width} ${height}" class="po-svg-chart" role="img" aria-label="Trend line chart">
          <line x1="8" y1="${padTop}" x2="${width - 8}" y2="${padTop}" stroke="#F4F4F5" stroke-dasharray="3 3" />
          <line x1="8" y1="${padTop + chartH / 2}" x2="${width - 8}" y2="${padTop + chartH / 2}" stroke="#F4F4F5" stroke-dasharray="3 3" />
          <line x1="8" y1="${padTop + chartH}" x2="${width - 8}" y2="${padTop + chartH}" stroke="#E4E4E7" stroke-width="1" />
          ${validCoords.length >= 2 ? `<polyline fill="none" stroke="#09090B" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round" points="${polyPoints}" />` : ''}
          ${dots}
        </svg>
      </div>
      ${!hasValidLine ? '<p class="po-chart-hint">Complete tasks or projects with deadlines to plot monthly on-time delivery.</p>' : ''}
    `;
  }

  function renderFilterBar(personalData, filterState) {
    const projects = personalData?.filterOptions?.projects || [];
    const rp = personalData?.reportingPeriod || {};
    const isCustom = filterState.period === 'CUSTOM';

    return `
      <div class="po-filter-shell">
        <div class="po-filter-controls">
          <div class="po-filter-group">
            <label class="po-filter-label" for="po-period-select">Reporting Period</label>
            <select id="po-period-select" class="profile-select po-select-sm">
              ${PERIOD_OPTIONS.map((opt) => `<option value="${opt.key}" ${filterState.period === opt.key ? 'selected' : ''}>${escapeHtml(opt.label)}</option>`).join('')}
            </select>
          </div>

          ${isCustom ? `
            <div class="po-filter-group">
              <label class="po-filter-label" for="po-from-date">From</label>
              <input id="po-from-date" type="date" class="profile-input po-input-sm" value="${escapeHtml(filterState.from || rp.fromDate || '')}">
            </div>
            <div class="po-filter-group">
              <label class="po-filter-label" for="po-to-date">To</label>
              <input id="po-to-date" type="date" class="profile-input po-input-sm" value="${escapeHtml(filterState.to || rp.toDate || '')}">
            </div>
            <button type="button" class="profile-btn-primary po-btn-sm" id="po-apply-custom-btn">Apply</button>
          ` : ''}

          <div class="po-filter-group">
            <label class="po-filter-label" for="po-project-select">Project</label>
            <select id="po-project-select" class="profile-select po-select-sm">
              <option value="">All Projects</option>
              ${projects.map((p) => `<option value="${escapeHtml(p.id)}" ${filterState.projectId === p.id ? 'selected' : ''}>${escapeHtml(p.name)}</option>`).join('')}
            </select>
          </div>

          <div class="po-filter-group">
            <label class="po-filter-label" for="po-priority-select">Priority</label>
            <select id="po-priority-select" class="profile-select po-select-sm">
              <option value="ALL">All Priorities</option>
              ${['LOW', 'MEDIUM', 'HIGH', 'URGENT'].map((p) => `<option value="${p}" ${filterState.priority === p ? 'selected' : ''}>${p}</option>`).join('')}
            </select>
          </div>

          <div class="po-filter-group">
            <label class="po-filter-label" for="po-status-select">Task Status</label>
            <select id="po-status-select" class="profile-select po-select-sm">
              <option value="ALL">All Statuses</option>
              ${['TODO', 'IN_PROGRESS', 'IN_REVIEW', 'BLOCKED', 'COMPLETED', 'CANCELLED'].map((s) => `<option value="${s}" ${filterState.status === s ? 'selected' : ''}>${s.replace('_', ' ')}</option>`).join('')}
            </select>
          </div>

          <div class="po-filter-group">
            <label class="po-filter-label" for="po-billable-select">Billing</label>
            <select id="po-billable-select" class="profile-select po-select-sm">
              <option value="ALL" ${filterState.billable === null ? 'selected' : ''}>All Entries</option>
              <option value="true" ${filterState.billable === true ? 'selected' : ''}>Billable Only</option>
              <option value="false" ${filterState.billable === false ? 'selected' : ''}>Non-Billable Only</option>
            </select>
          </div>
        </div>

        <div class="po-filter-actions">
          ${hasActiveFilter(filterState) ? '<button type="button" class="profile-btn-secondary po-btn-sm" id="po-reset-filters-btn">Reset Filters</button>' : ''}
          <button type="button" class="profile-btn-primary po-btn-sm" id="po-log-time-btn">+ Log Time</button>
          <button type="button" class="profile-btn-secondary po-btn-sm" id="po-export-csv-btn">Export CSV</button>
        </div>
      </div>
    `;
  }

  function renderPersonalOverviewSubTab(personalData) {
    const rp = personalData?.reportingPeriod || {};
    const cards = personalData?.cards || {};
    const ps = personalData?.projectStats || {};
    const ts = personalData?.taskStats || {};
    const tm = personalData?.timeStats || {};
    const trends = personalData?.trends || {};
    const workload = personalData?.upcomingWorkload || {};

    const totalApproved = Number(tm.totalTrackedMinutes || 0);
    const categories = [
      { label: 'Project Work', mins: Number(tm.projectMinutes || 0), tone: 'dark' },
      { label: 'Task Work', mins: Number(tm.taskMinutes || 0), tone: 'lime' },
      { label: 'Meetings', mins: Number(tm.meetingMinutes || 0), tone: 'mid' },
      { label: 'Other Work', mins: Number(tm.otherMinutes || 0), tone: 'muted' }
    ];

    const dist = ts.statusDistribution || {};
    const distRows = [
      { label: 'Completed (Period)', count: Number(dist.completed || 0), tone: 'dark' },
      { label: 'In Progress', count: Number(dist.inProgress || 0), tone: 'lime' },
      { label: 'Overdue (Open)', count: Number(dist.overdue || 0), tone: 'danger' },
      { label: 'Pending (TODO)', count: Number(dist.pending || 0), tone: 'mid' },
      { label: 'Awaiting Review', count: Number(dist.awaitingReview || 0), tone: 'mid' },
      { label: 'Blocked', count: Number(dist.blocked || 0), tone: 'danger' }
    ];
    const maxDistCount = Math.max(...distRows.map((r) => r.count), 1);

    const recentProjects = (ps.completedProjects || []).slice(0, 5);
    const recentTasks = (ts.completedTasks || []).slice(0, 5);
    const workloadItems = workload.items || [];
    const activeProjectsCount = Number((personalData?.filterOptions?.projects || []).length);
    const openTasksCount = Number(dist.inProgress || 0) + Number(dist.pending || 0) + Number(dist.awaitingReview || 0) + Number(dist.blocked || 0);
    const upcoming7Count = Number(workload.tasksDueNext7Days || 0) + Number(workload.upcomingMeetingsNext7Days || 0);
    const totalAssigned = Number(ts.totalAssignedTasks || 0);
    const completedRatePct = totalAssigned > 0 ? Math.round((Number(dist.completed || 0) * 100) / totalAssigned) : 0;

    const workloadCounts = {
      ALL: workloadItems.length,
      TASK: workloadItems.filter((i) => i.itemType === 'TASK').length,
      MILESTONE: workloadItems.filter((i) => i.itemType === 'MILESTONE').length,
      MEETING: workloadItems.filter((i) => i.itemType === 'MEETING').length,
      PROJECT: workloadItems.filter((i) => i.itemType === 'PROJECT').length
    };

    return `
      <div class="po-hero-banner">
        <div>
          <div class="profile-card-eyebrow">MY STATISTICS</div>
          <h2 class="po-section-heading">Personal Overview</h2>
          <p class="profile-item-sub" style="margin:0.2rem 0 0;">A complete picture of your work, productivity and time spent in BRICK.</p>
          <div class="po-hero-pills">
            <span class="po-hero-pill"><strong>${activeProjectsCount}</strong> active projects</span>
            <span class="po-hero-pill"><strong>${openTasksCount}</strong> open tasks</span>
            <span class="po-hero-pill"><strong>${upcoming7Count}</strong> due &amp; meetings (7d)</span>
          </div>
        </div>
        <div class="po-period-chip">
          <strong>${escapeHtml(rp.label || 'Last 30 Days')}</strong>
          <span>${escapeHtml(fmtDate(rp.fromDate))} – ${escapeHtml(fmtDate(rp.toDate))} · ${escapeHtml(rp.timezone || 'Asia/Kolkata')}</span>
        </div>
      </div>

      <!-- 01 / Work summary -->
      <div class="po-section-tag">01 / WORK SUMMARY</div>
      <div class="po-kpi-grid-6">
        <div class="profile-kpi-card profile-kpi-card--accent">
          <div class="profile-kpi-label">Projects</div>
          <div class="profile-kpi-num">${Number(cards.projectsCompleted || 0)}</div>
          <div class="po-kpi-sub">${activeProjectsCount} assigned · Selected period</div>
        </div>
        <div class="profile-kpi-card">
          <div class="profile-kpi-label">Tasks</div>
          <div class="profile-kpi-num">${Number(cards.tasksCompleted || 0)}</div>
          <div class="po-kpi-sub">${Number(cards.tasksCompleted || 0)} done · ${openTasksCount} active</div>
        </div>
        <div class="profile-kpi-card">
          <div class="profile-kpi-label">Time tracking</div>
          <div class="profile-kpi-num">${escapeHtml(fmtMinutes(cards.totalTrackedMinutes))}</div>
          <div class="po-kpi-sub">${tm.pendingMinutes > 0 ? `+${escapeHtml(fmtMinutes(tm.pendingMinutes))} pending` : 'Approved work time'}</div>
        </div>
        <div class="profile-kpi-card">
          <div class="profile-kpi-label">Avg Project</div>
          ${fmtEmptyMetric(cards.averageProjectCompletionDays, 'd', 'No completions yet', 'Average elapsed calendar days from start date to project completion')}
          <div class="po-kpi-sub">Elapsed calendar days</div>
        </div>
        <div class="profile-kpi-card">
          <div class="profile-kpi-label">Avg Task</div>
          ${fmtEmptyMetric(cards.averageTaskCompletionHours, 'h', 'No completions yet', 'Average approved work hours tracked per completed task')}
          <div class="po-kpi-sub">Active tracked hours</div>
        </div>
        <div class="profile-kpi-card">
          <div class="profile-kpi-label">On time</div>
          ${fmtEmptyMetric(cards.onTimeCompletionRate, '%', 'No deadlines yet', 'Percentage of deadline projects and tasks completed on or before due date')}
          <div class="po-kpi-sub">${cards.deadlineItemsTotal > 0 ? `${cards.deadlineItemsOnTime}/${cards.deadlineItemsTotal} deadlines` : 'Complete deadline work'}</div>
        </div>
      </div>

      <!-- 02 & 03 / Project & Task Completion Trends -->
      <div class="profile-two-col">
        <section class="profile-card">
          <div class="po-section-tag" style="margin-top:0;">02 / PROJECT COMPLETION TRENDS</div>
          <div class="profile-card-head">
            <div>
              <h3 class="profile-card-title">Monthly Projects Completed</h3>
              <span class="profile-item-sub">Trailing monthly trajectory up to selected period</span>
            </div>
            <button type="button" class="profile-btn-secondary po-btn-sm" data-goto-subtab="trends">Full Trends ↗</button>
          </div>
          ${renderSvgBarChart(trends.monthlyCompletedProjects || [], 'count', { accent: false })}
        </section>

        <section class="profile-card">
          <div class="po-section-tag" style="margin-top:0;">03 / TASK COMPLETION TRENDS</div>
          <div class="profile-card-head">
            <div>
              <h3 class="profile-card-title">Monthly Tasks Completed</h3>
              <span class="profile-item-sub">Distinct completed tasks by completion timestamp</span>
            </div>
            <button type="button" class="profile-btn-secondary po-btn-sm" data-goto-subtab="trends">Full Trends ↗</button>
          </div>
          ${renderSvgBarChart(trends.monthlyCompletedTasks || [], 'count', { accent: true })}
        </section>
      </div>

      <!-- 04 / Time Distribution & Task Status Breakdown -->
      <div class="po-section-tag">04 / TIME DISTRIBUTION &amp; TASK BREAKDOWN</div>
      <div class="profile-two-col">
        <section class="profile-card">
          <div class="profile-card-head">
            <div>
              <div class="profile-card-eyebrow">APPROVED WORK HOURS</div>
              <h3 class="profile-card-title">Time Distribution</h3>
            </div>
            <div class="po-inline-pills">
              <span class="profile-badge">Billable: ${escapeHtml(fmtMinutes(tm.billableMinutes))}</span>
              <span class="profile-badge">Non-billable: ${escapeHtml(fmtMinutes(tm.nonBillableMinutes))}</span>
            </div>
          </div>
          <div class="po-bars-stack">
            ${categories.map((cat) => {
              const pct = totalApproved > 0 ? Math.round((cat.mins * 100) / totalApproved) : 0;
              return `
                <div class="po-bar-row">
                  <div class="po-bar-meta">
                    <span>${escapeHtml(cat.label)}</span>
                    <strong>${escapeHtml(fmtMinutes(cat.mins))} (${pct}%)</strong>
                  </div>
                  <div class="po-bar-track">
                    <div class="po-bar-fill po-bar-fill--${cat.tone}" style="width:${pct}%"></div>
                  </div>
                </div>
              `;
            }).join('')}
          </div>
          <div class="po-submeta-row">
            <span>Daily avg: <strong>${escapeHtml(fmtMinutes(tm.dailyAverageMinutes))}</strong></span>
            <span>Weekly avg: <strong>${escapeHtml(fmtMinutes(tm.weeklyAverageMinutes))}</strong></span>
            <span>Pending timesheets: <strong>${Number(tm.pendingTimesheetsCount || 0)} (${escapeHtml(fmtMinutes(tm.pendingMinutes))})</strong></span>
          </div>
          ${totalApproved === 0 && Number(tm.pendingMinutes || 0) === 0 ? `
            <div class="po-inline-cta">
              <span class="profile-item-sub">No work hours logged for this period yet.</span>
              <button type="button" class="profile-btn-primary po-btn-sm" data-open-log-time>+ Log Time</button>
            </div>
          ` : ''}
        </section>

        <section class="profile-card">
          <div class="profile-card-head">
            <div>
              <div class="profile-card-eyebrow">WORKLOAD SNAPSHOT</div>
              <h3 class="profile-card-title">Task Status Distribution</h3>
            </div>
            <div class="po-inline-pills">
              <span class="profile-badge">${completedRatePct}% done</span>
              <span class="profile-badge">${totalAssigned} total assigned</span>
            </div>
          </div>
          <div class="po-bars-stack">
            ${distRows.map((r) => {
              const w = Math.round((r.count * 100) / maxDistCount);
              return `
                <div class="po-bar-row">
                  <div class="po-bar-meta">
                    <span>${escapeHtml(r.label)}</span>
                    <strong>${r.count}</strong>
                  </div>
                  <div class="po-bar-track">
                    <div class="po-bar-fill po-bar-fill--${r.tone}" style="width:${w}%"></div>
                  </div>
                </div>
              `;
            }).join('')}
          </div>
          <div class="po-submeta-row">
            <span>Reopened: <strong>${Number(ts.reopenedTasks || 0)}</strong></span>
            <span>Cancelled: <strong>${Number(ts.cancelledTasks || 0)}</strong></span>
            <span>Completion cycles: <strong>${Number(ts.completionCyclesCount || 0)}</strong></span>
          </div>
        </section>
      </div>

      <!-- 05 & 06 / Recent Completed Projects & Recent Completed Tasks -->
      <div class="profile-two-col">
        <section class="profile-card">
          <div class="po-section-tag" style="margin-top:0;">05 / RECENT COMPLETED PROJECTS</div>
          <div class="profile-card-head">
            <h3 class="profile-card-title">Completed Projects (${Number((ps.completedProjects || []).length)})</h3>
            <button type="button" class="profile-btn-secondary po-btn-sm" data-goto-subtab="work">View All ↗</button>
          </div>
          ${recentProjects.length ? `
            <div class="profile-list-stack">
              ${recentProjects.map((p) => `
                <div class="profile-list-item">
                  <div>
                    <a href="/pages/projects/project-tabs/project-detail/project-detail.html?id=${encodeURIComponent(p.id)}" class="profile-item-title">${escapeHtml(p.name)}</a>
                    <div class="profile-item-sub">Completed: ${escapeHtml(fmtDate(p.completedOn))} · Duration: ${escapeHtml(fmtNum(p.durationDays, 'd'))} · My time: ${escapeHtml(fmtMinutes(p.trackedMinutes))}</div>
                  </div>
                  ${deliveryBadge(p.deliveryStatus, p.delayDays)}
                </div>
              `).join('')}
            </div>
          ` : '<p class="profile-item-sub">No projects completed in this reporting period.</p>'}
        </section>

        <section class="profile-card">
          <div class="po-section-tag" style="margin-top:0;">06 / RECENT COMPLETED TASKS</div>
          <div class="profile-card-head">
            <h3 class="profile-card-title">Completed Tasks (${Number((ts.completedTasks || []).length)})</h3>
            <button type="button" class="profile-btn-secondary po-btn-sm" data-goto-subtab="work">View All ↗</button>
          </div>
          ${recentTasks.length ? `
            <div class="profile-list-stack">
              ${recentTasks.map((t) => `
                <div class="profile-list-item">
                  <div>
                    <a href="/pages/tasks/tasks.html" class="profile-item-title">${escapeHtml(t.title)}</a>
                    <div class="profile-item-sub">${escapeHtml(t.projectName || 'General')} · Completed: ${escapeHtml(fmtDate(t.completedOn))} · Elapsed: ${escapeHtml(fmtNum(t.elapsedDays, 'd'))} · Tracked: ${escapeHtml(fmtMinutes(t.trackedMinutes))}</div>
                  </div>
                  ${deliveryBadge(t.deliveryStatus, t.delayDays)}
                </div>
              `).join('')}
            </div>
          ` : '<p class="profile-item-sub">No tasks completed in this reporting period.</p>'}
        </section>
      </div>

      <!-- 07 / Upcoming Workload -->
      <div class="po-section-tag">07 / UPCOMING WORKLOAD</div>
      <section class="profile-card">
        <div class="profile-card-head">
          <div>
            <h3 class="profile-card-title">Deadlines &amp; Scheduled Commitments</h3>
            <span class="profile-item-sub">Tasks due next 7d: <strong>${Number(workload.tasksDueNext7Days || 0)}</strong> · Next 30d: <strong>${Number(workload.tasksDueNext30Days || 0)}</strong> · Projects due (30d): <strong>${Number(workload.projectsDueNext30Days || 0)}</strong> · Milestones (30d): <strong>${Number(workload.milestonesDueNext30Days || 0)}</strong> · Meetings (7d): <strong>${Number(workload.upcomingMeetingsNext7Days || 0)}</strong></span>
          </div>
          ${workloadItems.length ? `
            <div class="po-chip-bar" role="group" aria-label="Filter upcoming commitments">
              ${[
                { key: 'ALL', label: 'All' },
                { key: 'TASK', label: 'Tasks' },
                { key: 'MILESTONE', label: 'Milestones' },
                { key: 'MEETING', label: 'Meetings' },
                { key: 'PROJECT', label: 'Projects' }
              ].filter((c) => c.key === 'ALL' || workloadCounts[c.key] > 0).map((c) => `
                <button type="button" class="po-chip-btn ${activeWorkloadType === c.key ? 'active' : ''}" data-workload-filter="${c.key}">
                  ${escapeHtml(c.label)} <span>${workloadCounts[c.key]}</span>
                </button>
              `).join('')}
            </div>
          ` : ''}
        </div>
        <div id="po-workload-body">
          ${workloadItems.length ? renderWorkloadListHtml(workloadItems, activeWorkloadType) : '<p class="profile-item-sub">No upcoming deadlines or scheduled commitments in the next 30 days.</p>'}
        </div>
      </section>
    `;
  }

  function renderStatGrid(items) {
    return `
      <div class="po-stat-grid">
        ${items.map((it) => `
          <div class="po-stat-box">
            <div class="po-stat-label">${escapeHtml(it.label)}</div>
            <div class="po-stat-value">${escapeHtml(String(it.value))}</div>
            ${it.note ? `<div class="po-stat-note">${escapeHtml(it.note)}</div>` : ''}
          </div>
        `).join('')}
      </div>
    `;
  }

  function filterAndSortRows(rows, search, sortKey, sortDir, page, pageSize) {
    const q = (search || '').trim().toLowerCase();
    const filtered = rows.filter((r) => !q || JSON.stringify(r).toLowerCase().includes(q));
    filtered.sort((a, b) => {
      const av = a[sortKey];
      const bv = b[sortKey];
      if (av === bv) return 0;
      if (av === null || av === undefined) return 1;
      if (bv === null || bv === undefined) return -1;
      const cmp = typeof av === 'number' && typeof bv === 'number'
        ? av - bv
        : String(av).localeCompare(String(bv));
      return sortDir === 'asc' ? cmp : -cmp;
    });
    const total = filtered.length;
    const totalPages = Math.max(1, Math.ceil(total / pageSize));
    const safePage = Math.min(Math.max(1, page), totalPages);
    const slice = filtered.slice((safePage - 1) * pageSize, safePage * pageSize);
    return { rows: slice, total, page: safePage, totalPages };
  }

  function renderWorkSummarySubTab(profile, legacyOverview, personalData, tableState) {
    const rp = personalData?.reportingPeriod || {};
    const ps = personalData?.projectStats || {};
    const ts = personalData?.taskStats || {};
    const tm = personalData?.timeStats || {};
    const legacyProjects = legacyOverview?.currentProjects || [];
    const legacyActivity = legacyOverview?.recentActivity || [];
    const isPersonal = String(document.documentElement.dataset.accountType || window.Auth?.getCurrentUser?.()?.accountType || '').toUpperCase() === 'PERSONAL';
    const effectiveRole = profile?.organizationRole || profile?.role;
    const isAdminOrOwner = !isPersonal && (effectiveRole === 'OWNER' || effectiveRole === 'ADMIN');

    const projPaged = filterAndSortRows(
      ps.completedProjects || [],
      tableState.projSearch,
      tableState.projSortKey,
      tableState.projSortDir,
      tableState.projPage,
      10
    );

    const taskPaged = filterAndSortRows(
      ts.completedTasks || [],
      tableState.taskSearch,
      tableState.taskSortKey,
      tableState.taskSortDir,
      tableState.taskPage,
      10
    );

    const timeEntries = tm.entries || [];
    const timesheets = tm.timesheets || [];
    const projCompRate = ps.completionRate !== null && ps.completionRate !== undefined ? Number(ps.completionRate) : null;
    const taskCompRate = ts.taskCompletionRate !== null && ts.taskCompletionRate !== undefined ? Number(ts.taskCompletionRate) : null;
    const projOnTime = ps.onTimeRate !== null && ps.onTimeRate !== undefined ? `${Number(ps.onTimeRate)}%` : null;
    const taskOnTime = ts.onTimeTaskRate !== null && ts.onTimeTaskRate !== undefined ? `${Number(ts.onTimeTaskRate)}%` : null;
    const blockedOrOverdueTasks = Number(ts.overdueTasks || 0) + Number(ts.blockedTasks || 0);

    const timeCats = {
      ALL: timeEntries.length,
      TASK: timeEntries.filter((e) => String(e.activityCategory || '').toUpperCase() === 'TASK').length,
      PROJECT: timeEntries.filter((e) => String(e.activityCategory || '').toUpperCase() === 'PROJECT').length,
      MEETING: timeEntries.filter((e) => String(e.activityCategory || '').toUpperCase() === 'MEETING').length,
      OTHER: timeEntries.filter((e) => String(e.activityCategory || '').toUpperCase() === 'OTHER').length
    };

    return `
      <div class="po-hero-banner">
        <div>
          <div class="profile-card-eyebrow">WORK ANALYTICS</div>
          <h2 class="po-section-heading">Work Summary</h2>
          <p class="profile-item-sub" style="margin:0.2rem 0 0;">Project &amp; task delivery performance, completed deliverables archive, and time logs.</p>
          <div class="po-hero-pills">
            <span class="po-hero-pill"><strong>${Number(ps.totalProjectsAssigned || 0)}</strong> projects (${Number(ps.projectsCompleted || 0)} done)</span>
            <span class="po-hero-pill"><strong>${Number(ts.totalAssignedTasks || 0)}</strong> tasks (${Number(ts.tasksCompleted || 0)} done)</span>
            <span class="po-hero-pill"><strong>${escapeHtml(fmtMinutes(tm.billableMinutes))}</strong> billable logged</span>
          </div>
        </div>
        <div class="po-period-chip">
          <strong>${escapeHtml(rp.label || 'Last 30 Days')}</strong>
          <span>${escapeHtml(fmtDate(rp.fromDate))} – ${escapeHtml(fmtDate(rp.toDate))} · ${escapeHtml(rp.timezone || 'Asia/Kolkata')}</span>
        </div>
      </div>

      <!-- 01 / Delivery Metrics -->
      <div class="po-section-tag">01 / DELIVERY PERFORMANCE</div>
      <div class="profile-two-col">
        <section class="profile-card">
          <div class="profile-card-head">
            <div>
              <div class="profile-card-eyebrow">PROJECT PERFORMANCE</div>
              <h3 class="profile-card-title">Project Delivery</h3>
            </div>
            <span class="po-pill ${projCompRate !== null && projCompRate >= 50 ? 'po-pill--good' : ''}">
              ${projCompRate !== null ? `${projCompRate}% completion` : 'No completions yet'}
            </span>
          </div>
          <div class="po-bar-row" style="margin-bottom:0.85rem;">
            <div class="po-bar-meta">
              <span>Period completion rate (excl. cancelled)</span>
              <strong>${projCompRate !== null ? `${projCompRate}%` : '0%'}</strong>
            </div>
            <div class="po-bar-track">
              <div class="po-bar-fill po-bar-fill--dark" style="width:${Math.max(0, Math.min(100, projCompRate || 0))}%"></div>
            </div>
          </div>
          <div class="po-stat-grid po-stat-grid--3">
            ${metricBox('Assigned', Number(ps.totalProjectsAssigned || 0))}
            ${metricBox('Completed', Number(ps.projectsCompleted || 0), { tone: Number(ps.projectsCompleted || 0) > 0 ? 'good' : '' })}
            ${metricBox('In Progress', Number(ps.projectsInProgress || 0))}
            ${metricBox('Overdue', Number(ps.projectsOverdue || 0), { tone: Number(ps.projectsOverdue || 0) > 0 ? 'danger' : '' })}
            ${metricBox('Milestones', Number(ps.milestonesCompleted || 0), { note: 'Completed' })}
            ${metricBox('On-Time Rate', projOnTime, { emptyText: 'No deadlines', tone: ps.onTimeRate >= 80 ? 'good' : '' })}
          </div>
          <div class="po-submeta-row">
            <span>On Hold: <strong>${Number(ps.projectsOnHold || 0)}</strong></span>
            <span>Delayed: <strong>${Number(ps.delayedProjects || 0)}</strong></span>
            <span>Cancelled: <strong>${Number(ps.projectsCancelled || 0)}</strong></span>
            <span>Avg Delay: <strong>${ps.averageDelayDays !== null && ps.averageDelayDays !== undefined ? `${Number(ps.averageDelayDays)}d` : '—'}</strong></span>
          </div>
        </section>

        <section class="profile-card">
          <div class="profile-card-head">
            <div>
              <div class="profile-card-eyebrow">TASK PERFORMANCE</div>
              <h3 class="profile-card-title">Task Execution</h3>
            </div>
            <span class="po-pill ${taskCompRate !== null && taskCompRate >= 50 ? 'po-pill--good' : ''}">
              ${taskCompRate !== null ? `${taskCompRate}% completion` : 'No completions yet'}
            </span>
          </div>
          <div class="po-bar-row" style="margin-bottom:0.85rem;">
            <div class="po-bar-meta">
              <span>Period completion rate (excl. cancelled)</span>
              <strong>${taskCompRate !== null ? `${taskCompRate}%` : '0%'}</strong>
            </div>
            <div class="po-bar-track">
              <div class="po-bar-fill po-bar-fill--lime" style="width:${Math.max(0, Math.min(100, taskCompRate || 0))}%"></div>
            </div>
          </div>
          <div class="po-stat-grid po-stat-grid--3">
            ${metricBox('Assigned', Number(ts.totalAssignedTasks || 0))}
            ${metricBox('Completed', Number(ts.tasksCompleted || 0), { tone: Number(ts.tasksCompleted || 0) > 0 ? 'good' : '' })}
            ${metricBox('In Progress', Number(ts.tasksInProgress || 0))}
            ${metricBox('Pending', Number(ts.pendingTasks || 0))}
            ${metricBox('Overdue / Blocked', blockedOrOverdueTasks, { tone: blockedOrOverdueTasks > 0 ? 'danger' : '', note: `${Number(ts.overdueTasks || 0)} overdue · ${Number(ts.blockedTasks || 0)} blocked` })}
            ${metricBox('On-Time Rate', taskOnTime, { emptyText: 'No deadlines', tone: ts.onTimeTaskRate >= 80 ? 'good' : '' })}
          </div>
          <div class="po-submeta-row">
            <span>Awaiting Review: <strong>${Number(ts.tasksAwaitingReview || 0)}</strong></span>
            <span>Reopened: <strong>${Number(ts.reopenedTasks || 0)}</strong></span>
            <span>Cancelled: <strong>${Number(ts.cancelledTasks || 0)}</strong></span>
            <span>Cycles: <strong>${Number(ts.completionCyclesCount || 0)}</strong></span>
          </div>
        </section>
      </div>

      <!-- 02 / Completed Archive Tables -->
      <div class="po-section-tag">02 / COMPLETED WORK ARCHIVE</div>
      <section class="profile-card">
        <div class="profile-card-head">
          <div>
            <div class="profile-card-eyebrow">TASK ARCHIVE</div>
            <h3 class="profile-card-title">Completed Tasks (${taskPaged.total})</h3>
          </div>
          <div class="po-table-tools">
            <span class="po-pill po-pill--good">On Time: ${Number(ts.onTimeTasks || 0)}</span>
            ${Number(ts.delayedTasks || 0) > 0 ? `<span class="po-pill po-pill--warn">Delayed: ${Number(ts.delayedTasks || 0)}</span>` : ''}
            <input id="po-task-search" class="profile-input po-input-sm" placeholder="Search completed tasks..." value="${escapeHtml(tableState.taskSearch)}">
          </div>
        </div>
        ${taskPaged.rows.length ? `
          <div class="profile-table-wrap">
            <table class="profile-table">
              <thead>
                <tr>
                  <th data-task-sort="title" class="po-sortable ${tableState.taskSortKey === 'title' ? 'is-sorted' : ''}">Task ${sortIndicator(tableState.taskSortKey, tableState.taskSortDir, 'title')}</th>
                  <th data-task-sort="projectName" class="po-sortable ${tableState.taskSortKey === 'projectName' ? 'is-sorted' : ''}">Project ${sortIndicator(tableState.taskSortKey, tableState.taskSortDir, 'projectName')}</th>
                  <th>Priority</th>
                  <th data-task-sort="completedOn" class="po-sortable ${tableState.taskSortKey === 'completedOn' ? 'is-sorted' : ''}">Completed ${sortIndicator(tableState.taskSortKey, tableState.taskSortDir, 'completedOn')}</th>
                  <th data-task-sort="elapsedDays" class="po-sortable ${tableState.taskSortKey === 'elapsedDays' ? 'is-sorted' : ''}">Elapsed ${sortIndicator(tableState.taskSortKey, tableState.taskSortDir, 'elapsedDays')}</th>
                  <th data-task-sort="trackedMinutes" class="po-sortable ${tableState.taskSortKey === 'trackedMinutes' ? 'is-sorted' : ''}">Tracked ${sortIndicator(tableState.taskSortKey, tableState.taskSortDir, 'trackedMinutes')}</th>
                  <th>Delivery</th>
                </tr>
              </thead>
              <tbody>
                ${taskPaged.rows.map((t) => `
                  <tr>
                    <td><a href="/pages/tasks/tasks.html" class="profile-item-title">${escapeHtml(t.title)}</a><div class="profile-item-sub">${escapeHtml(t.taskCode || 'Task')}</div></td>
                    <td>${escapeHtml(t.projectName || 'General')}</td>
                    <td>${priorityPill(t.priority)}</td>
                    <td>${escapeHtml(fmtDate(t.completedOn))}</td>
                    <td>${escapeHtml(fmtNum(t.elapsedDays, 'd'))}</td>
                    <td><strong>${escapeHtml(fmtMinutes(t.trackedMinutes))}</strong></td>
                    <td>${deliveryBadge(t.deliveryStatus, t.delayDays)}</td>
                  </tr>
                `).join('')}
              </tbody>
            </table>
          </div>
          <div class="po-pager">
            <span>Page ${taskPaged.page} of ${taskPaged.totalPages} (${taskPaged.total} total)</span>
            <div style="display:flex;gap:0.45rem;">
              <button type="button" class="profile-btn-secondary po-btn-sm" id="po-task-prev" ${taskPaged.page <= 1 ? 'disabled' : ''}>Prev</button>
              <button type="button" class="profile-btn-secondary po-btn-sm" id="po-task-next" ${taskPaged.page >= taskPaged.totalPages ? 'disabled' : ''}>Next</button>
            </div>
          </div>
        ` : `
          <div class="po-empty-box">
            <span>No matching completed tasks in this reporting period.</span>
            <a href="/pages/tasks/tasks.html" class="profile-btn-secondary po-btn-sm" style="text-decoration:none;">Open Tasks Board ↗</a>
          </div>
        `}
      </section>

      <section class="profile-card">
        <div class="profile-card-head">
          <div>
            <div class="profile-card-eyebrow">PROJECT ARCHIVE</div>
            <h3 class="profile-card-title">Completed Projects (${projPaged.total})</h3>
          </div>
          <div class="po-table-tools">
            <span class="po-pill po-pill--good">On Time: ${Number(ps.onTimeProjects || 0)}</span>
            ${Number(ps.delayedProjects || 0) > 0 ? `<span class="po-pill po-pill--warn">Delayed: ${Number(ps.delayedProjects || 0)}</span>` : ''}
            <input id="po-proj-search" class="profile-input po-input-sm" placeholder="Search completed projects..." value="${escapeHtml(tableState.projSearch)}">
          </div>
        </div>
        ${projPaged.rows.length ? `
          <div class="profile-table-wrap">
            <table class="profile-table">
              <thead>
                <tr>
                  <th data-proj-sort="name" class="po-sortable ${tableState.projSortKey === 'name' ? 'is-sorted' : ''}">Project ${sortIndicator(tableState.projSortKey, tableState.projSortDir, 'name')}</th>
                  <th data-proj-sort="completedOn" class="po-sortable ${tableState.projSortKey === 'completedOn' ? 'is-sorted' : ''}">Completed ${sortIndicator(tableState.projSortKey, tableState.projSortDir, 'completedOn')}</th>
                  <th>Due Date</th>
                  <th data-proj-sort="durationDays" class="po-sortable ${tableState.projSortKey === 'durationDays' ? 'is-sorted' : ''}">Duration ${sortIndicator(tableState.projSortKey, tableState.projSortDir, 'durationDays')}</th>
                  <th data-proj-sort="trackedMinutes" class="po-sortable ${tableState.projSortKey === 'trackedMinutes' ? 'is-sorted' : ''}">My Time ${sortIndicator(tableState.projSortKey, tableState.projSortDir, 'trackedMinutes')}</th>
                  <th>Delivery</th>
                </tr>
              </thead>
              <tbody>
                ${projPaged.rows.map((p) => `
                  <tr>
                    <td><a href="/pages/projects/project-tabs/project-detail/project-detail.html?id=${encodeURIComponent(p.id)}" class="profile-item-title">${escapeHtml(p.name)}</a><div class="profile-item-sub">${escapeHtml(p.projectCode || '')} · ${escapeHtml(p.teamName || 'General')}</div></td>
                    <td>${escapeHtml(fmtDate(p.completedOn))}</td>
                    <td>${escapeHtml(fmtDate(p.dueDate))}</td>
                    <td>${escapeHtml(fmtNum(p.durationDays, 'd'))}</td>
                    <td><strong>${escapeHtml(fmtMinutes(p.trackedMinutes))}</strong></td>
                    <td>${deliveryBadge(p.deliveryStatus, p.delayDays)}</td>
                  </tr>
                `).join('')}
              </tbody>
            </table>
          </div>
          <div class="po-pager">
            <span>Page ${projPaged.page} of ${projPaged.totalPages} (${projPaged.total} total)</span>
            <div style="display:flex;gap:0.45rem;">
              <button type="button" class="profile-btn-secondary po-btn-sm" id="po-proj-prev" ${projPaged.page <= 1 ? 'disabled' : ''}>Prev</button>
              <button type="button" class="profile-btn-secondary po-btn-sm" id="po-proj-next" ${projPaged.page >= projPaged.totalPages ? 'disabled' : ''}>Next</button>
            </div>
          </div>
        ` : `
          <div class="po-empty-box">
            <span>No projects completed in this reporting period yet (${Number(ps.projectsInProgress || 0)} currently in progress).</span>
            <a href="/pages/projects/projects.html" class="profile-btn-secondary po-btn-sm" style="text-decoration:none;">View Projects ↗</a>
          </div>
        `}
      </section>

      <!-- 03 / Timesheets & Recorded Time Entries -->
      <div class="po-section-tag">03 / TIMESHEETS &amp; WORK LOGS</div>
      <div class="profile-two-col">
        <section class="profile-card">
          <div class="profile-card-head">
            <div>
              <div class="profile-card-eyebrow">WEEKLY TIMESHEETS</div>
              <h3 class="profile-card-title">Timesheet Approvals (${timesheets.length})</h3>
            </div>
            <button type="button" class="profile-btn-primary po-btn-sm" data-open-log-time>+ Log Time</button>
          </div>
          ${timesheets.length ? `
            <div class="profile-list-stack">
              ${timesheets.map((tsItem) => {
                const billPct = tsItem.totalMinutes > 0 ? Math.round((tsItem.billableMinutes * 100) / tsItem.totalMinutes) : 0;
                return `
                  <div class="profile-list-item">
                    <div style="flex:1;min-width:0;">
                      <div class="profile-item-title">${escapeHtml(fmtDate(tsItem.periodStart))} – ${escapeHtml(fmtDate(tsItem.periodEnd))}</div>
                      <div class="profile-item-sub">Total: <strong>${escapeHtml(fmtMinutes(tsItem.totalMinutes))}</strong> · Billable: <strong>${escapeHtml(fmtMinutes(tsItem.billableMinutes))}</strong> (${billPct}%)</div>
                    </div>
                    <div style="display:flex;align-items:center;gap:0.5rem;">
                      <span class="po-pill ${tsItem.status === 'APPROVED' ? 'po-pill--good' : 'po-pill--warn'}">${escapeHtml(tsItem.status)}</span>
                      ${isAdminOrOwner && tsItem.status !== 'APPROVED' ? `<button type="button" class="profile-btn-primary po-btn-sm" data-approve-ts="${escapeHtml(tsItem.id)}">Approve</button>` : ''}
                    </div>
                  </div>
                `;
              }).join('')}
            </div>
          ` : '<div class="po-empty-box"><span>No timesheets submitted yet. Log work time to create one automatically.</span></div>'}
        </section>

        <section class="profile-card">
          <div class="profile-card-head">
            <div>
              <div class="profile-card-eyebrow">WORK LOGS</div>
              <h3 class="profile-card-title">Recorded Time Entries (${timeEntries.length})</h3>
              <span class="profile-item-sub">Approved: <strong>${escapeHtml(fmtMinutes(tm.totalTrackedMinutes))}</strong> · Billable: <strong>${escapeHtml(fmtMinutes(tm.billableMinutes))}</strong> · Non-billable: <strong>${escapeHtml(fmtMinutes(tm.nonBillableMinutes))}</strong></span>
            </div>
          </div>
          ${timeEntries.length ? `
            <div class="po-chip-bar" style="margin-bottom:0.75rem;" role="group" aria-label="Filter time entries by category">
              ${[
                { key: 'ALL', label: 'All' },
                { key: 'TASK', label: 'Task' },
                { key: 'PROJECT', label: 'Project' },
                { key: 'MEETING', label: 'Meeting' },
                { key: 'OTHER', label: 'Other' }
              ].filter((c) => c.key === 'ALL' || timeCats[c.key] > 0).map((c) => `
                <button type="button" class="po-chip-btn ${activeTimeCategory === c.key ? 'active' : ''}" data-time-cat="${c.key}">
                  ${escapeHtml(c.label)} <span>${timeCats[c.key]}</span>
                </button>
              `).join('')}
            </div>
          ` : ''}
          <div id="po-time-entries-body">
            ${renderTimeEntriesListHtml(timeEntries, activeTimeCategory)}
          </div>
        </section>
      </div>

      <!-- 04 / Active Projects & Recent Activity -->
      <div class="po-section-tag">04 / ACTIVE WORK &amp; RECENT ACTIVITY</div>
      <div class="profile-two-col">
        <section class="profile-card">
          <div class="profile-card-head">
            <div>
              <div class="profile-card-eyebrow">AUTHORIZED WORK</div>
              <h3 class="profile-card-title">Current Active Projects (${legacyProjects.length})</h3>
            </div>
            <button type="button" class="profile-btn-secondary po-btn-sm" id="ov-all-projects-btn">View All ↗</button>
          </div>
          ${legacyProjects.length ? `
            <div class="profile-list-stack">
              ${legacyProjects.slice(0, 3).map((p) => `
                <div class="profile-list-item">
                  <div>
                    <a href="/pages/projects/project-tabs/project-detail/project-detail.html?id=${encodeURIComponent(p.id)}" class="profile-item-title">${escapeHtml(p.name)}</a>
                    <div class="profile-item-sub">Owner: ${escapeHtml(p.ownerName)} · Team: ${escapeHtml(p.teamName)} · Due: ${escapeHtml(p.dueDate || '—')}</div>
                  </div>
                  <div style="text-align:right;">
                    <span class="profile-badge">${escapeHtml(p.status)}</span>
                    <div style="margin-top:0.35rem;">
                      <span class="profile-progress-track"><span class="profile-progress-fill" style="width:${Number(p.progress || 0)}%;"></span></span>
                      <span class="profile-item-sub" style="margin-left:0.3rem;">${Number(p.progress || 0)}%</span>
                    </div>
                  </div>
                </div>
              `).join('')}
            </div>
          ` : '<div class="po-empty-box"><span>You are not assigned to any active projects yet.</span></div>'}
        </section>

        <section class="profile-card">
          <div class="profile-card-head">
            <div>
              <div class="profile-card-eyebrow">RECENT ACTIVITY</div>
              <h3 class="profile-card-title">Activity Feed</h3>
            </div>
            <button type="button" class="profile-btn-secondary po-btn-sm" id="ov-all-activity-btn">Full Timeline ↗</button>
          </div>
          ${legacyActivity.length ? `
            <div class="profile-list-stack">
              ${legacyActivity.slice(0, 3).map((ev) => `
                <div class="profile-list-item">
                  <div>
                    <a href="${escapeHtml(ev.url || '/pages/activity/activity.html')}" class="profile-item-title">${escapeHtml(ev.title)}</a>
                    <div class="profile-item-sub">${escapeHtml(ev.description || ev.projectName || 'Workspace update')}</div>
                  </div>
                  <span class="profile-item-sub" style="white-space:nowrap;">${escapeHtml(fmtTs(ev.timestamp))}</span>
                </div>
              `).join('')}
            </div>
          ` : '<div class="po-empty-box"><span>No recent permitted activity recorded.</span></div>'}
        </section>
      </div>
    `;
  }

  function renderTrendsSubTab(personalData) {
    const trends = personalData?.trends || {};
    const ps = personalData?.projectStats || {};
    const ts = personalData?.taskStats || {};
    const tm = personalData?.timeStats || {};
    const rp = personalData?.reportingPeriod || {};

    const revRate = ts.reviewApprovalRate !== null && ts.reviewApprovalRate !== undefined ? `${Number(ts.reviewApprovalRate)}%` : null;
    const reworkRate = ts.reworkRate !== null && ts.reworkRate !== undefined ? `${Number(ts.reworkRate)}%` : null;
    const projDelay = ps.averageDelayDays !== null && ps.averageDelayDays !== undefined ? `${Number(ps.averageDelayDays)}d` : null;
    const taskDelay = ts.averageDelayDays !== null && ts.averageDelayDays !== undefined ? `${Number(ts.averageDelayDays)}d` : null;
    const mtgPart = trends.meetingParticipationRate !== null && trends.meetingParticipationRate !== undefined ? `${Number(trends.meetingParticipationRate)}%` : null;

    return `
      <div class="po-hero-banner">
        <div>
          <div class="profile-card-eyebrow">TRENDS &amp; QUALITY</div>
          <h2 class="po-section-heading">Performance Trends</h2>
          <p class="profile-item-sub" style="margin:0.2rem 0 0;">Trailing monthly cadence, approved hours trajectory, and quality benchmarks.</p>
          <div class="po-hero-pills">
            <span class="po-hero-pill"><strong>${escapeHtml(fmtMinutes(tm.totalTrackedMinutes))}</strong> tracked in period</span>
            <span class="po-hero-pill"><strong>${Number(ts.completionCyclesCount || 0)}</strong> completion cycles</span>
            <span class="po-hero-pill"><strong>${reworkRate || '0%'}</strong> rework rate</span>
          </div>
        </div>
        <div class="po-period-chip">
          <strong>${escapeHtml(rp.label || 'Last 30 Days')}</strong>
          <span>${escapeHtml(fmtDate(rp.fromDate))} – ${escapeHtml(fmtDate(rp.toDate))} · ${escapeHtml(rp.timezone || 'Asia/Kolkata')}</span>
        </div>
      </div>

      <div class="po-section-tag">01 / DELIVERY &amp; THROUGHPUT TRENDS</div>
      <div class="profile-two-col">
        <section class="profile-card">
          <div class="profile-card-head">
            <div>
              <div class="profile-card-eyebrow">DELIVERY CADENCE</div>
              <h3 class="profile-card-title">Monthly Completed Projects</h3>
            </div>
          </div>
          ${renderSvgBarChart(trends.monthlyCompletedProjects || [], 'count', { accent: false })}
        </section>

        <section class="profile-card">
          <div class="profile-card-head">
            <div>
              <div class="profile-card-eyebrow">THROUGHPUT</div>
              <h3 class="profile-card-title">Monthly Completed Tasks</h3>
            </div>
          </div>
          ${renderSvgBarChart(trends.monthlyCompletedTasks || [], 'count', { accent: true })}
        </section>
      </div>

      <div class="po-section-tag">02 / TIME &amp; RELIABILITY TRENDS</div>
      <div class="profile-two-col">
        <section class="profile-card">
          <div class="profile-card-head">
            <div>
              <div class="profile-card-eyebrow">TIME INVESTMENT</div>
              <h3 class="profile-card-title">Monthly Approved Tracked Hours</h3>
            </div>
          </div>
          ${renderSvgBarChart(trends.monthlyTrackedHours || [], 'value', { accent: false, suffix: 'h', unitDecimals: 1 })}
        </section>

        <section class="profile-card">
          <div class="profile-card-head">
            <div>
              <div class="profile-card-eyebrow">RELIABILITY</div>
              <h3 class="profile-card-title">Monthly On-Time Completion Rate %</h3>
            </div>
          </div>
          ${renderSvgLineChart(trends.monthlyOnTimeRates || [], 'value', { suffix: '%', yMaxFixed: 100 })}
        </section>
      </div>

      <div class="po-section-tag">03 / QUALITY &amp; PRODUCTIVITY INDICATORS</div>
      <section class="profile-card">
        <div class="profile-card-head">
          <div>
            <div class="profile-card-eyebrow">QUALITY &amp; PRODUCTIVITY INDICATORS</div>
            <h3 class="profile-card-title">Review, Rework &amp; Participation Metrics</h3>
          </div>
          <span class="profile-badge">${escapeHtml(rp.label || 'Last 30 Days')}</span>
        </div>
        <div class="po-stat-grid po-stat-grid--3">
          ${metricBox('Review Approval Rate', revRate, { emptyText: 'No reviews yet', tone: ts.reviewApprovalRate >= 80 ? 'good' : '', note: 'Task inbox approvals vs decisions' })}
          ${metricBox('Rework / Reopen Rate', reworkRate, { emptyText: 'No cycles yet', tone: Number(ts.reworkRate || 0) === 0 ? 'good' : 'danger', note: 'Reopened tasks ÷ completed cycles' })}
          ${metricBox('Completion Cycles', Number(ts.completionCyclesCount || 0), { tone: Number(ts.completionCyclesCount || 0) > 0 ? 'good' : '', note: 'Total transitions into COMPLETED' })}
          ${metricBox('Avg Project Delay', projDelay, { emptyText: Number(ps.delayedProjects || 0) === 0 ? 'On schedule' : 'No data', tone: Number(ps.delayedProjects || 0) === 0 ? 'good' : 'danger', note: `${Number(ps.delayedProjects || 0)} delayed projects` })}
          ${metricBox('Avg Task Delay', taskDelay, { emptyText: Number(ts.delayedTasks || 0) === 0 ? 'On schedule' : 'No data', tone: Number(ts.delayedTasks || 0) === 0 ? 'good' : 'danger', note: `${Number(ts.delayedTasks || 0)} delayed tasks` })}
          ${metricBox('Meeting Participation', mtgPart, { emptyText: 'No completed meetings', tone: trends.meetingParticipationRate >= 80 ? 'good' : '', note: `${Number(trends.attendedMeetings || 0)} of ${Number(trends.eligibleMeetings || 0)} completed meetings` })}
        </div>
      </section>

      <p class="profile-item-sub" style="text-align:right;margin-top:0.5rem;">
        Calculated exclusively from your permitted BRICK records in <strong>${escapeHtml(rp.timezone || 'Asia/Kolkata')}</strong>. Official totals include approved time entries only.
      </p>
    `;
  }

  function csvCell(val) {
    const s = val === null || val === undefined ? '' : String(val);
    return `"${s.replace(/"/g, '""')}"`;
  }

  function exportCsvReport(personalData) {
    if (!personalData) return;
    const rp = personalData.reportingPeriod || {};
    const cards = personalData.cards || {};
    const ps = personalData.projectStats || {};
    const ts = personalData.taskStats || {};
    const tm = personalData.timeStats || {};

    const lines = [
      ['BRICK Personal Overview Report', rp.label || '', `${rp.fromDate || ''} to ${rp.toDate || ''}`, rp.timezone || ''].map(csvCell).join(','),
      '',
      ['Metric', 'Value'].map(csvCell).join(','),
      ['Projects Completed', cards.projectsCompleted].map(csvCell).join(','),
      ['Tasks Completed', cards.tasksCompleted].map(csvCell).join(','),
      ['Total Approved Tracked Minutes', cards.totalTrackedMinutes].map(csvCell).join(','),
      ['Average Project Completion Days', fmtNum(cards.averageProjectCompletionDays)].map(csvCell).join(','),
      ['Average Task Completion Hours', fmtNum(cards.averageTaskCompletionHours)].map(csvCell).join(','),
      ['On-Time Completion Rate %', fmtNum(cards.onTimeCompletionRate)].map(csvCell).join(','),
      ['Project Completion Rate %', fmtNum(ps.completionRate)].map(csvCell).join(','),
      ['Task Completion Rate %', fmtNum(ts.taskCompletionRate)].map(csvCell).join(','),
      ['Rework / Reopen Rate %', fmtNum(ts.reworkRate)].map(csvCell).join(','),
      ['Billable Approved Minutes', tm.billableMinutes].map(csvCell).join(','),
      ['Pending Approval Minutes', tm.pendingMinutes].map(csvCell).join(','),
      '',
      ['Completed Projects', 'Project Code', 'Started', 'Completed', 'Due', 'Duration (d)', 'Tracked (mins)', 'Delivery'].map(csvCell).join(','),
      ...(ps.completedProjects || []).map((p) => [
        p.name, p.projectCode || '', p.startedOn || '', p.completedOn || '', p.dueDate || '',
        fmtNum(p.durationDays), p.trackedMinutes, p.deliveryStatus
      ].map(csvCell).join(',')),
      '',
      ['Completed Tasks', 'Task Code', 'Project', 'Priority', 'Completed', 'Due', 'Elapsed (d)', 'Tracked (mins)', 'Delivery'].map(csvCell).join(','),
      ...(ts.completedTasks || []).map((t) => [
        t.title, t.taskCode || '', t.projectName || '', t.priority || '', t.completedOn || '',
        t.dueDate || '', fmtNum(t.elapsedDays), t.trackedMinutes, t.deliveryStatus
      ].map(csvCell).join(','))
    ];

    const blob = new Blob([lines.join('\r\n')], { type: 'text/csv;charset=utf-8;' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `brick-personal-overview-${rp.periodKey || 'report'}.csv`;
    document.body.appendChild(a);
    a.click();
    a.remove();
    URL.revokeObjectURL(url);
  }

  function render(container, { profile, legacyOverview, personalData, subTab, filterState, tableState }, handlers = {}) {
    if (!container) return;

    const activeId = document.activeElement?.id;
    const selStart = activeId === 'po-proj-search' || activeId === 'po-task-search'
      ? document.activeElement.selectionStart
      : null;

    const totalAssignedNav = Number(personalData?.taskStats?.totalAssignedTasks || 0);
    container.innerHTML = `
      <div class="po-subnav-bar" role="tablist" aria-label="Overview Sections">
        <button type="button" class="po-subnav-btn ${subTab === 'personal' ? 'active' : ''}" data-po-subtab="personal">Personal Overview</button>
        <button type="button" class="po-subnav-btn ${subTab === 'work' ? 'active' : ''}" data-po-subtab="work">Work Summary <span class="po-subnav-count">${totalAssignedNav}</span></button>
        <button type="button" class="po-subnav-btn ${subTab === 'trends' ? 'active' : ''}" data-po-subtab="trends">Performance Trends</button>
      </div>

      ${renderFilterBar(personalData, filterState)}

      <div id="po-subpane-body">
        ${subTab === 'personal' ? renderPersonalOverviewSubTab(personalData) : ''}
        ${subTab === 'work' ? renderWorkSummarySubTab(profile, legacyOverview, personalData, tableState) : ''}
        ${subTab === 'trends' ? renderTrendsSubTab(personalData) : ''}
      </div>
    `;

    // Sub-tab switching
    container.querySelectorAll('[data-po-subtab]').forEach((btn) => {
      btn.addEventListener('click', () => handlers.onSubTabChange?.(btn.dataset.poSubtab));
    });
    container.querySelectorAll('[data-goto-subtab]').forEach((btn) => {
      btn.addEventListener('click', () => handlers.onSubTabChange?.(btn.dataset.gotoSubtab));
    });

    // Filters
    document.getElementById('po-period-select')?.addEventListener('change', (e) => {
      const nextPeriod = e.target.value;
      if (nextPeriod === 'CUSTOM') {
        handlers.onCustomDraftChange?.({ ...filterState, period: 'CUSTOM' });
      } else {
        handlers.onFilterChange?.({ ...filterState, period: nextPeriod, from: '', to: '' });
      }
    });
    document.getElementById('po-apply-custom-btn')?.addEventListener('click', () => {
      const from = document.getElementById('po-from-date')?.value || '';
      const to = document.getElementById('po-to-date')?.value || '';
      if (!from || !to) {
        handlers.onToast?.('Please select both From and To dates for a custom range.', true);
        return;
      }
      if (to < from) {
        handlers.onToast?.('To date cannot be earlier than From date.', true);
        return;
      }
      handlers.onFilterChange?.({ ...filterState, period: 'CUSTOM', from, to });
    });
    document.getElementById('po-project-select')?.addEventListener('change', (e) => {
      handlers.onFilterChange?.({ ...filterState, projectId: e.target.value || '' });
    });
    document.getElementById('po-priority-select')?.addEventListener('change', (e) => {
      handlers.onFilterChange?.({ ...filterState, priority: e.target.value || 'ALL' });
    });
    document.getElementById('po-status-select')?.addEventListener('change', (e) => {
      handlers.onFilterChange?.({ ...filterState, status: e.target.value || 'ALL' });
    });
    document.getElementById('po-billable-select')?.addEventListener('change', (e) => {
      const v = e.target.value;
      const billable = v === 'true' ? true : (v === 'false' ? false : null);
      handlers.onFilterChange?.({ ...filterState, billable });
    });
    document.getElementById('po-reset-filters-btn')?.addEventListener('click', () => {
      activeWorkloadType = 'ALL';
      upcomingWorkloadExpanded = false;
      handlers.onFilterChange?.({
        period: 'LAST_30_DAYS',
        from: '',
        to: '',
        projectId: '',
        priority: 'ALL',
        status: 'ALL',
        billable: null
      });
    });

    // Upcoming workload filter chips & Read more toggle
    container.querySelectorAll('[data-workload-filter]').forEach((btn) => {
      btn.addEventListener('click', () => {
        activeWorkloadType = btn.dataset.workloadFilter || 'ALL';
        upcomingWorkloadExpanded = false;
        container.querySelectorAll('[data-workload-filter]').forEach((b) => {
          b.classList.toggle('active', b === btn);
        });
        const body = document.getElementById('po-workload-body');
        if (body) {
          body.innerHTML = renderWorkloadListHtml(personalData?.upcomingWorkload?.items || [], activeWorkloadType);
        }
      });
    });

    document.getElementById('po-workload-body')?.addEventListener('click', (e) => {
      const btn = e.target.closest('[data-workload-readmore]');
      if (!btn) return;
      upcomingWorkloadExpanded = !upcomingWorkloadExpanded;
      const body = document.getElementById('po-workload-body');
      if (body) {
        body.innerHTML = renderWorkloadListHtml(personalData?.upcomingWorkload?.items || [], activeWorkloadType);
      }
    });

    // Actions: Log Time + Export CSV + Timesheet Approval
    document.getElementById('po-log-time-btn')?.addEventListener('click', () => handlers.onOpenLogTime?.());
    container.querySelectorAll('[data-open-log-time]').forEach((btn) => {
      btn.addEventListener('click', () => handlers.onOpenLogTime?.());
    });
    document.getElementById('po-export-csv-btn')?.addEventListener('click', () => exportCsvReport(personalData));
    container.querySelectorAll('[data-approve-ts]').forEach((btn) => {
      btn.addEventListener('click', () => handlers.onApproveTimesheet?.(btn.dataset.approveTs));
    });

    // Time entries category filter chips
    container.querySelectorAll('[data-time-cat]').forEach((btn) => {
      btn.addEventListener('click', () => {
        activeTimeCategory = btn.dataset.timeCat || 'ALL';
        container.querySelectorAll('[data-time-cat]').forEach((b) => {
          b.classList.toggle('active', b === btn);
        });
        const body = document.getElementById('po-time-entries-body');
        if (body) {
          body.innerHTML = renderTimeEntriesListHtml(personalData?.timeStats?.entries || [], activeTimeCategory);
          body.querySelectorAll('[data-open-log-time]').forEach((b) => {
            b.addEventListener('click', () => handlers.onOpenLogTime?.());
          });
        }
      });
    });

    // Work Summary table search/sort/pagination
    document.getElementById('po-proj-search')?.addEventListener('input', (e) => {
      handlers.onTableStateChange?.({ ...tableState, projSearch: e.target.value, projPage: 1 });
    });
    document.getElementById('po-task-search')?.addEventListener('input', (e) => {
      handlers.onTableStateChange?.({ ...tableState, taskSearch: e.target.value, taskPage: 1 });
    });
    container.querySelectorAll('[data-proj-sort]').forEach((th) => {
      th.addEventListener('click', () => {
        const key = th.dataset.projSort;
        const dir = tableState.projSortKey === key && tableState.projSortDir === 'desc' ? 'asc' : 'desc';
        handlers.onTableStateChange?.({ ...tableState, projSortKey: key, projSortDir: dir });
      });
    });
    container.querySelectorAll('[data-task-sort]').forEach((th) => {
      th.addEventListener('click', () => {
        const key = th.dataset.taskSort;
        const dir = tableState.taskSortKey === key && tableState.taskSortDir === 'desc' ? 'asc' : 'desc';
        handlers.onTableStateChange?.({ ...tableState, taskSortKey: key, taskSortDir: dir });
      });
    });
    document.getElementById('po-proj-prev')?.addEventListener('click', () => {
      handlers.onTableStateChange?.({ ...tableState, projPage: Math.max(1, tableState.projPage - 1) });
    });
    document.getElementById('po-proj-next')?.addEventListener('click', () => {
      handlers.onTableStateChange?.({ ...tableState, projPage: tableState.projPage + 1 });
    });
    document.getElementById('po-task-prev')?.addEventListener('click', () => {
      handlers.onTableStateChange?.({ ...tableState, taskPage: Math.max(1, tableState.taskPage - 1) });
    });
    document.getElementById('po-task-next')?.addEventListener('click', () => {
      handlers.onTableStateChange?.({ ...tableState, taskPage: tableState.taskPage + 1 });
    });

    // Legacy overview snapshot handlers
    document.getElementById('ov-edit-about-btn')?.addEventListener('click', () => handlers.onEditProfile?.());
    document.getElementById('ov-all-projects-btn')?.addEventListener('click', () => handlers.onSwitchTab?.('activity'));
    document.getElementById('ov-all-activity-btn')?.addEventListener('click', () => handlers.onSwitchTab?.('activity'));

    if (activeId && (activeId === 'po-proj-search' || activeId === 'po-task-search')) {
      const el = document.getElementById(activeId);
      if (el) {
        el.focus();
        if (selStart !== null && typeof el.setSelectionRange === 'function') {
          el.setSelectionRange(selStart, selStart);
        }
      }
    }
  }

  global.PersonalOverview = { render };
})(window);
