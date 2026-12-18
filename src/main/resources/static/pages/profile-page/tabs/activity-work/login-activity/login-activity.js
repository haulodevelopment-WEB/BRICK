/**
 * Brick — Personal Login Activity Tracker (/pages/profile-page/tabs/activity-work/login-activity/login-activity.js)
 * Monthly GitHub-style authentication heatmap, historical month navigation, daily session inspection,
 * lifetime retained summary, recent paginated login history, and active session revocation.
 */
(function (global) {
  'use strict';

  const WEEKDAYS = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'];
  const MONTH_NAMES = [
    'January', 'February', 'March', 'April', 'May', 'June',
    'July', 'August', 'September', 'October', 'November', 'December'
  ];

  const laState = {
    mountedContainer: null,
    handlers: {},
    selectedMonth: null,
    monthlyData: null,
    monthlyLoading: false,
    monthlyError: null,
    selectedDate: null,
    dailyData: null,
    dailyLoading: false,
    dailyError: null,
    lifetimeData: null,
    lifetimeExpanded: false,
    recentPageData: null,
    recentPage: 0,
    sessions: null,
    monthReqSeq: 0,
    dayReqSeq: 0
  };

  function formatMonthLabel(ym) {
    if (!ym || !/^\d{4}-\d{2}$/.test(ym)) return ym || '—';
    const [y, m] = ym.split('-').map(Number);
    return `${MONTH_NAMES[(m - 1) % 12]} ${y}`;
  }

  function shiftMonth(ym, delta) {
    if (!ym || !/^\d{4}-\d{2}$/.test(ym)) return ym;
    const [y, m] = ym.split('-').map(Number);
    const d = new Date(Date.UTC(y, m - 1 + delta, 1));
    const ny = d.getUTCFullYear();
    const nm = String(d.getUTCMonth() + 1).padStart(2, '0');
    return `${ny}-${nm}`;
  }

  function buildMonthDropdownOptions(earliestYm, currentYm, selectedYm) {
    if (!currentYm) return [];
    const minYm = earliestYm && earliestYm <= currentYm ? earliestYm : shiftMonth(currentYm, -12);
    const list = [];
    let cursor = currentYm;
    let guard = 0;
    while (cursor >= minYm && guard < 120) {
      list.push(cursor);
      cursor = shiftMonth(cursor, -1);
      guard++;
    }
    if (selectedYm && !list.includes(selectedYm)) {
      list.push(selectedYm);
      list.sort((a, b) => b.localeCompare(a));
    }
    return list;
  }

  function formatInstantLocal(ts) {
    if (!ts) return '—';
    const d = new Date(ts);
    if (Number.isNaN(d.getTime())) return String(ts);
    return d.toLocaleString('en-GB', {
      day: '2-digit', month: 'short', year: 'numeric',
      hour: '2-digit', minute: '2-digit'
    });
  }

  function renderSummaryStrip(monthly) {
    const s = monthly?.summary || {};
    const hasLogins = Number(s.totalLogins || 0) > 0;
    const firstLastText = hasLogins && s.firstLoginFormatted && s.lastLoginFormatted
      ? `${s.firstLoginFormatted} – ${s.lastLoginFormatted}`
      : null;

    return `
      <div class="po-kpi-grid-6" style="margin-bottom:0.25rem;">
        <div class="profile-kpi-card profile-kpi-card--accent">
          <div class="profile-kpi-label">Active Days</div>
          <div class="profile-kpi-num">${Number(s.activeDays || 0)}</div>
          <div class="po-kpi-sub">Elapsed inactive: ${Number(s.inactiveDays || 0)}d</div>
        </div>
        <div class="profile-kpi-card">
          <div class="profile-kpi-label">Total Logins</div>
          <div class="profile-kpi-num">${Number(s.totalLogins || 0)}</div>
          <div class="po-kpi-sub">Successful sign-ins</div>
        </div>
        <div class="profile-kpi-card">
          <div class="profile-kpi-label">Current Streak</div>
          <div class="profile-kpi-num">${Number(s.currentStreak || 0)}d</div>
          <div class="po-kpi-sub">Ending today</div>
        </div>
        <div class="profile-kpi-card">
          <div class="profile-kpi-label">Longest Streak</div>
          <div class="profile-kpi-num">${Number(s.longestStreak || 0)}d</div>
          <div class="po-kpi-sub">Selected month</div>
        </div>
        <div class="profile-kpi-card">
          <div class="profile-kpi-label">Avg / Active Day</div>
          <div class="profile-kpi-num">${Number(s.averageLoginsPerActiveDay || 0).toFixed(hasLogins ? 2 : 0)}</div>
          <div class="po-kpi-sub">Logins per active day</div>
        </div>
        <div class="profile-kpi-card">
          <div class="profile-kpi-label">First / Last</div>
          ${firstLastText
            ? `<div class="profile-kpi-num" style="font-size:0.9rem;line-height:1.25;font-family:inherit;white-space:normal;">${escapeHtml(s.firstLoginFormatted)}<br>${escapeHtml(s.lastLoginFormatted)}</div>`
            : '<div class="po-kpi-empty-badge">No logins yet</div>'}
          <div class="po-kpi-sub">Monthly span</div>
        </div>
      </div>
    `;
  }

  function renderHeatmapCard(monthly) {
    if (laState.monthlyLoading) {
      return `
        <section class="profile-card">
          <div class="profile-card-head">
            <div>
              <div class="profile-card-eyebrow">MONTHLY CALENDAR</div>
              <h3 class="profile-card-title">${escapeHtml(formatMonthLabel(laState.selectedMonth))}</h3>
            </div>
          </div>
          <div class="la-skeleton" aria-label="Loading monthly login heatmap"></div>
        </section>
      `;
    }

    if (laState.monthlyError) {
      return `
        <section class="profile-card">
          <div class="la-state-banner la-state-banner--error">
            <span>${escapeHtml(laState.monthlyError)}</span>
            <button type="button" class="profile-btn-secondary po-btn-sm" id="la-retry-month-btn">Retry</button>
          </div>
        </section>
      `;
    }

    const days = monthly?.days || [];
    const firstDow = days.length ? Number(days[0].dayOfWeek || 1) : 1;
    const leadingSpacers = Array.from({ length: Math.max(0, firstDow - 1) })
      .map(() => '<div class="la-day-spacer" aria-hidden="true"></div>')
      .join('');

    const tzToday = new Date().toLocaleDateString('en-CA', { timeZone: monthly?.timezone || 'Asia/Kolkata' });

    const cellsHtml = days.map((d) => {
      const isSelected = laState.selectedDate === d.date;
      const isDisabled = d.future || d.beforeTracking || d.retentionExpired;
      const stateCls = isDisabled
        ? (d.future ? 'la-day--future' : 'la-day--unavailable')
        : `la-day--lvl-${Number(d.intensity || 0)}`;
      const todayCls = d.date === tzToday ? 'la-day--today' : '';
      const selCls = isSelected ? 'la-day--selected' : '';

      let titleText = `${d.date}: ${d.loginCount} successful login(s)`;
      if (d.future) titleText = `${d.date}: Future date`;
      else if (d.beforeTracking) titleText = `${d.date}: Before tracking started`;
      else if (d.retentionExpired) titleText = `${d.date}: Outside retention window`;

      return `
        <button type="button"
          class="la-day-cell ${stateCls} ${todayCls} ${selCls}"
          data-la-day="${escapeHtml(d.date)}"
          title="${escapeHtml(titleText)}"
          aria-label="${escapeHtml(titleText)}"
          ${isDisabled ? 'disabled' : ''}>
          <span>${Number(d.dayOfMonth)}</span>
          ${!isDisabled && d.loginCount > 0 ? `<span class="la-day-count">${Number(d.loginCount)}</span>` : ''}
        </button>
      `;
    }).join('');

    const statusBanner = !monthly?.historyAvailable || monthly?.historyStatus === 'NO_LOGINS'
      ? `
        <div class="la-state-banner" style="margin-bottom:0.85rem;">
          <span>${escapeHtml(monthly?.statusMessage || 'No login records in this period.')}</span>
        </div>
      `
      : '';

    return `
      <section class="profile-card">
        <div class="profile-card-head">
          <div>
            <div class="profile-card-eyebrow">MONTHLY AUTHENTICATION HEATMAP</div>
            <h3 class="profile-card-title">${escapeHtml(formatMonthLabel(monthly?.month))}</h3>
          </div>
          <span class="profile-badge">${Number(monthly?.summary?.totalLogins || 0)} successful logins</span>
        </div>
        ${statusBanner}
        <div class="la-weekdays">
          ${WEEKDAYS.map((w) => `<div class="la-weekday-lbl">${w}</div>`).join('')}
        </div>
        <div class="la-calendar-grid">
          ${leadingSpacers}
          ${cellsHtml}
        </div>
        <div class="la-legend-row">
          <span>Authentication frequency only (not attendance or work hours).</span>
          <div class="la-legend-scale" aria-label="Heatmap intensity legend">
            <span>Less</span>
            <span class="la-legend-swatch la-day--lvl-0" title="0 logins"></span>
            <span class="la-legend-swatch la-day--lvl-1" title="1 login"></span>
            <span class="la-legend-swatch la-day--lvl-2" title="2 logins"></span>
            <span class="la-legend-swatch la-day--lvl-3" title="3-4 logins"></span>
            <span class="la-legend-swatch la-day--lvl-4" title="5+ logins"></span>
            <span>More</span>
          </div>
        </div>
      </section>
    `;
  }

  function renderDailyDetailsPanel() {
    if (!laState.selectedDate) {
      return `
        <section class="profile-card">
          <div class="profile-card-head">
            <div>
              <div class="profile-card-eyebrow">DAY INSPECTION</div>
              <h3 class="profile-card-title">Selected Date Details</h3>
            </div>
          </div>
          <div class="la-state-banner">
            <span>Select any past or today square on the monthly calendar to view login timestamps, devices, and browsers.</span>
          </div>
        </section>
      `;
    }

    if (laState.dailyLoading) {
      return `
        <section class="profile-card">
          <div class="profile-card-head">
            <div>
              <div class="profile-card-eyebrow">DAY INSPECTION</div>
              <h3 class="profile-card-title">${escapeHtml(laState.selectedDate)}</h3>
            </div>
            <button type="button" class="profile-btn-secondary po-btn-sm" id="la-close-day-btn">Clear</button>
          </div>
          <div class="la-skeleton" style="height:150px;"></div>
        </section>
      `;
    }

    if (laState.dailyError) {
      return `
        <section class="profile-card">
          <div class="la-state-banner la-state-banner--error">
            <span>${escapeHtml(laState.dailyError)}</span>
            <button type="button" class="profile-btn-secondary po-btn-sm" id="la-retry-day-btn">Retry</button>
          </div>
        </section>
      `;
    }

    const d = laState.dailyData || {};
    const sessions = d.sessions || [];
    return `
      <section class="profile-card">
        <div class="profile-card-head">
          <div>
            <div class="profile-card-eyebrow">DAY INSPECTION</div>
            <h3 class="profile-card-title">${escapeHtml(d.formattedDate || laState.selectedDate)}</h3>
            <span class="profile-item-sub">${Number(d.totalLogins || 0)} successful login${Number(d.totalLogins || 0) === 1 ? '' : 's'}</span>
          </div>
          <button type="button" class="profile-btn-secondary po-btn-sm" id="la-close-day-btn">Close</button>
        </div>
        ${sessions.length ? `
          <div class="la-day-times">
            <div class="po-stat-box">
              <div class="po-stat-label">First Login</div>
              <div class="po-stat-value" style="font-size:1.05rem;">${escapeHtml(d.firstLoginFormatted || '—')}</div>
            </div>
            <div class="po-stat-box">
              <div class="po-stat-label">Last Login</div>
              <div class="po-stat-value" style="font-size:1.05rem;">${escapeHtml(d.lastLoginFormatted || '—')}</div>
            </div>
          </div>
          <div class="profile-card-eyebrow" style="margin:0.65rem 0 0.45rem;">LOGIN SESSIONS</div>
          <div class="profile-list-stack">
            ${sessions.map((s) => `
              <div class="profile-list-item">
                <div>
                  <div class="profile-item-title">${escapeHtml(s.browser || 'Browser')} · ${escapeHtml(s.operatingSystem || 'OS')}</div>
                  <div class="profile-item-sub">${escapeHtml(s.timeFormatted || '')} · ${escapeHtml(s.authenticationMethod || 'PASSWORD')} · ${escapeHtml(s.deviceType || 'Desktop')} · ${escapeHtml(s.locationEstimate || 'Local')}</div>
                </div>
                <div style="text-align:right;white-space:nowrap;">
                  <span class="po-pill po-pill--good">${escapeHtml(s.status || 'Successful')}</span>
                  ${s.sessionActive ? '<div class="profile-item-sub" style="margin-top:0.2rem;">Active session</div>' : ''}
                </div>
              </div>
            `).join('')}
          </div>
        ` : `
          <div class="la-state-banner">
            <span>${escapeHtml(d.message || 'No successful login recorded on this date.')}</span>
          </div>
        `}
      </section>
    `;
  }

  function renderLifetimeSection() {
    const lf = laState.lifetimeData;
    const expanded = laState.lifetimeExpanded;
    return `
      <section class="profile-card">
        <button type="button" class="la-collapse-toggle" id="la-toggle-lifetime-btn" aria-expanded="${expanded ? 'true' : 'false'}">
          <div>
            <div class="profile-card-eyebrow">ALL-TIME / RETAINED HISTORY</div>
            <h3 class="profile-card-title">Lifetime Login Statistics</h3>
          </div>
          <span class="profile-btn-secondary po-btn-sm">${expanded ? 'Hide Details ▲' : 'Show Lifetime Stats ▼'}</span>
        </button>
        ${expanded ? (lf ? `
          <div style="margin-top:1rem;">
            <div class="po-stat-grid po-stat-grid--3">
              <div class="po-stat-box">
                <div class="po-stat-label">Total Logins</div>
                <div class="po-stat-value">${Number(lf.totalSuccessfulLogins || 0)}</div>
                <div class="po-stat-note">Retained successful sign-ins</div>
              </div>
              <div class="po-stat-box">
                <div class="po-stat-label">Total Active Days</div>
                <div class="po-stat-value">${Number(lf.totalActiveDays || 0)}</div>
                <div class="po-stat-note">Distinct calendar days</div>
              </div>
              <div class="po-stat-box">
                <div class="po-stat-label">Longest Streak</div>
                <div class="po-stat-value">${Number(lf.longestConsecutiveStreak || 0)}d</div>
                <div class="po-stat-note">Consecutive days</div>
              </div>
              <div class="po-stat-box">
                <div class="po-stat-label">Most Active Month</div>
                <div class="po-stat-value" style="font-size:1.1rem;">${escapeHtml(lf.mostActiveMonth ? formatMonthLabel(lf.mostActiveMonth) : '—')}</div>
                <div class="po-stat-note">${lf.mostActiveMonth ? `${Number(lf.mostActiveMonthLogins || 0)} logins` : 'No logins yet'}</div>
              </div>
              <div class="po-stat-box">
                <div class="po-stat-label">First Recorded</div>
                <div class="po-stat-value" style="font-size:0.95rem;font-family:inherit;">${escapeHtml(formatInstantLocal(lf.firstRecordedLoginAt))}</div>
                <div class="po-stat-note">Tracking started: ${escapeHtml(formatInstantLocal(lf.trackingStartedAt))}</div>
              </div>
              <div class="po-stat-box">
                <div class="po-stat-label">Most Recent</div>
                <div class="po-stat-value" style="font-size:0.95rem;font-family:inherit;">${escapeHtml(formatInstantLocal(lf.mostRecentLoginAt))}</div>
                <div class="po-stat-note">Retention: ${Number(lf.retentionDays || 365)} days</div>
              </div>
            </div>
            <p class="profile-item-sub" style="margin-top:0.75rem;">${escapeHtml(lf.retentionNote || '')}</p>
          </div>
        ` : '<div class="la-skeleton" style="height:100px;margin-top:0.85rem;"></div>') : ''}
      </section>
    `;
  }

  function renderRecentAndSessions() {
    const recent = laState.recentPageData || { items: [], page: 0, totalPages: 0, totalElements: 0 };
    const items = recent.items || [];
    const sessList = laState.sessions || [];

    return `
      <div class="profile-two-col">
        <section class="profile-card">
          <div class="profile-card-head">
            <div>
              <div class="profile-card-eyebrow">AUTHENTICATION LOG</div>
              <h3 class="profile-card-title">Recent Login History (${Number(recent.totalElements || 0)})</h3>
            </div>
          </div>
          ${items.length ? `
            <div class="profile-table-wrap">
              <table class="profile-table">
                <thead>
                  <tr>
                    <th>Date</th>
                    <th>Time</th>
                    <th>Device</th>
                    <th>Method</th>
                    <th>Status</th>
                  </tr>
                </thead>
                <tbody>
                  ${items.map((r) => `
                    <tr>
                      <td>${escapeHtml(r.dateFormatted)}</td>
                      <td>${escapeHtml(r.timeFormatted)}</td>
                      <td>${escapeHtml(r.deviceSummary)}</td>
                      <td><span class="profile-badge">${escapeHtml(r.authenticationMethod)}</span></td>
                      <td><span class="po-pill po-pill--good">${escapeHtml(r.status)}</span></td>
                    </tr>
                  `).join('')}
                </tbody>
              </table>
            </div>
            <div class="po-pager">
              <span>Page ${Number(recent.page || 0) + 1} of ${Math.max(1, Number(recent.totalPages || 1))}</span>
              <div style="display:flex;gap:0.45rem;">
                <button type="button" class="profile-btn-secondary po-btn-sm" id="la-recent-prev" ${Number(recent.page || 0) <= 0 ? 'disabled' : ''}>Prev</button>
                <button type="button" class="profile-btn-secondary po-btn-sm" id="la-recent-next" ${Number(recent.page || 0) + 1 >= Number(recent.totalPages || 1) ? 'disabled' : ''}>Next</button>
              </div>
            </div>
          ` : '<div class="la-state-banner"><span>No successful sign-ins recorded yet.</span></div>'}
        </section>

        <section class="profile-card">
          <div class="profile-card-head">
            <div>
              <div class="profile-card-eyebrow">DEVICE SESSIONS</div>
              <h3 class="profile-card-title">Active Sessions (${sessList.length})</h3>
            </div>
          </div>
          ${sessList.length ? `
            <div class="profile-list-stack">
              ${sessList.map((s) => `
                <div class="profile-list-item">
                  <div>
                    <div class="profile-item-title">
                      ${escapeHtml(s.deviceName || 'Device')} · ${escapeHtml(s.browser || 'Browser')}
                      ${s.currentSession ? '<span class="profile-badge profile-badge--lime" style="margin-left:0.4rem;">Current</span>' : ''}
                    </div>
                    <div class="profile-item-sub">OS: ${escapeHtml(s.osName || '—')} · ${escapeHtml(s.locationEstimate || 'Local')} · Active: ${escapeHtml(formatInstantLocal(s.lastActiveAt))}</div>
                  </div>
                  ${s.currentSession
                    ? '<span class="profile-badge">Active Now</span>'
                    : `<button type="button" class="profile-btn-danger" data-la-revoke-session="${escapeHtml(s.id)}">Revoke</button>`}
                </div>
              `).join('')}
            </div>
          ` : '<div class="la-state-banner"><span>No active sessions found.</span></div>'}
        </section>
      </div>
    `;
  }

  function render() {
    const container = laState.mountedContainer;
    if (!container) return;

    const monthly = laState.monthlyData;
    const currentYm = monthly?.currentMonth || laState.selectedMonth || '';
    const earliestYm = monthly?.earliestAvailableMonth || shiftMonth(currentYm, -12);
    const selectedYm = laState.selectedMonth || currentYm;
    const isCurrentMonth = !currentYm || selectedYm >= currentYm;
    const monthOpts = buildMonthDropdownOptions(earliestYm, currentYm, selectedYm);

    container.innerHTML = `
      <div class="la-shell">
        <div class="la-header-bar">
          <div>
            <div class="profile-card-eyebrow">AUTHENTICATION HISTORY</div>
            <h2 class="po-section-heading">Login Activity</h2>
            <p class="profile-item-sub" style="margin:0.2rem 0 0;">A monthly calendar of your genuine successful sign-ins to BRICK.</p>
          </div>
          <div class="la-nav-controls">
            <span class="la-tz-pill">Timezone: <strong>${escapeHtml(monthly?.timezone || 'Asia/Kolkata')}</strong></span>
            <button type="button" class="la-nav-btn" id="la-prev-month-btn" title="Previous month" aria-label="Previous month" ${laState.monthlyLoading ? 'disabled' : ''}>‹</button>
            <select id="la-month-select" class="la-month-select" aria-label="Select month" ${laState.monthlyLoading ? 'disabled' : ''}>
              ${monthOpts.map((ym) => `<option value="${escapeHtml(ym)}" ${ym === selectedYm ? 'selected' : ''}>${escapeHtml(formatMonthLabel(ym))}</option>`).join('')}
            </select>
            <button type="button" class="la-nav-btn" id="la-next-month-btn" title="Next month" aria-label="Next month" ${laState.monthlyLoading || isCurrentMonth ? 'disabled' : ''}>›</button>
          </div>
        </div>

        ${renderSummaryStrip(monthly)}

        <div class="la-heatmap-split">
          ${renderHeatmapCard(monthly)}
          ${renderDailyDetailsPanel()}
        </div>

        ${renderLifetimeSection()}
        ${renderRecentAndSessions()}
      </div>
    `;

    bindEvents(container);
  }

  function bindEvents(container) {
    document.getElementById('la-prev-month-btn')?.addEventListener('click', () => {
      if (!laState.selectedMonth) return;
      loadMonth(shiftMonth(laState.selectedMonth, -1));
    });
    document.getElementById('la-next-month-btn')?.addEventListener('click', () => {
      if (!laState.selectedMonth) return;
      const next = shiftMonth(laState.selectedMonth, 1);
      if (laState.monthlyData?.currentMonth && next > laState.monthlyData.currentMonth) return;
      loadMonth(next);
    });
    document.getElementById('la-month-select')?.addEventListener('change', (e) => {
      if (e.target.value) loadMonth(e.target.value);
    });
    document.getElementById('la-retry-month-btn')?.addEventListener('click', () => {
      loadMonth(laState.selectedMonth);
    });
    document.getElementById('la-retry-day-btn')?.addEventListener('click', () => {
      if (laState.selectedDate) loadDayDetails(laState.selectedDate);
    });
    document.getElementById('la-close-day-btn')?.addEventListener('click', () => {
      laState.selectedDate = null;
      laState.dailyData = null;
      laState.dailyError = null;
      render();
    });

    container.querySelectorAll('[data-la-day]').forEach((btn) => {
      btn.addEventListener('click', () => {
        if (btn.disabled) return;
        loadDayDetails(btn.dataset.laDay);
      });
    });

    document.getElementById('la-toggle-lifetime-btn')?.addEventListener('click', async () => {
      laState.lifetimeExpanded = !laState.lifetimeExpanded;
      render();
      if (laState.lifetimeExpanded && !laState.lifetimeData) {
        try {
          laState.lifetimeData = await ProfileApi.getLoginActivityLifetime();
          render();
        } catch (err) {
          laState.handlers.onToast?.(err.message || 'Failed to load lifetime summary.', true);
        }
      }
    });

    document.getElementById('la-recent-prev')?.addEventListener('click', () => {
      if (laState.recentPage > 0) loadRecentPage(laState.recentPage - 1);
    });
    document.getElementById('la-recent-next')?.addEventListener('click', () => {
      const totalPages = laState.recentPageData?.totalPages || 1;
      if (laState.recentPage + 1 < totalPages) loadRecentPage(laState.recentPage + 1);
    });

    container.querySelectorAll('[data-la-revoke-session]').forEach((btn) => {
      btn.addEventListener('click', async () => {
        const sid = btn.dataset.laRevokeSession;
        btn.disabled = true;
        btn.textContent = 'Revoking...';
        try {
          await ProfileApi.revokeProfileSession(sid);
          laState.sessions = await ProfileApi.getProfileSessions();
          laState.handlers.onToast?.('Session revoked successfully.');
          render();
        } catch (err) {
          btn.disabled = false;
          btn.textContent = 'Revoke';
          laState.handlers.onToast?.(err.message || 'Could not revoke session.', true);
        }
      });
    });
  }

  async function loadMonth(monthStr) {
    const reqId = ++laState.monthReqSeq;
    if (monthStr) laState.selectedMonth = monthStr;
    laState.selectedDate = null;
    laState.dailyData = null;
    laState.dailyError = null;
    laState.monthlyLoading = true;
    laState.monthlyError = null;
    render();

    try {
      const data = await ProfileApi.getLoginActivityMonthly(monthStr || undefined);
      if (reqId !== laState.monthReqSeq) return; // Ignore stale response on rapid clicks
      laState.monthlyData = data;
      laState.selectedMonth = data.month;
      laState.monthlyLoading = false;
      render();
    } catch (err) {
      if (reqId !== laState.monthReqSeq) return;
      laState.monthlyLoading = false;
      laState.monthlyError = err.message || 'Could not load login activity.';
      render();
    }
  }

  async function loadDayDetails(dateStr) {
    const reqId = ++laState.dayReqSeq;
    laState.selectedDate = dateStr;
    laState.dailyLoading = true;
    laState.dailyError = null;
    render();

    try {
      const data = await ProfileApi.getLoginActivityDay(dateStr);
      if (reqId !== laState.dayReqSeq) return;
      laState.dailyData = data;
      laState.dailyLoading = false;
      render();
    } catch (err) {
      if (reqId !== laState.dayReqSeq) return;
      laState.dailyLoading = false;
      laState.dailyError = err.message || 'Could not load login details for this day.';
      render();
    }
  }

  async function loadRecentPage(page) {
    laState.recentPage = page;
    try {
      laState.recentPageData = await ProfileApi.getLoginActivityRecent(page, 10);
      render();
    } catch (err) {
      laState.handlers.onToast?.(err.message || 'Failed to load recent login history.', true);
    }
  }

  async function mount(container, handlers = {}) {
    if (!container) return;
    laState.mountedContainer = container;
    laState.handlers = handlers;

    const reqId = ++laState.monthReqSeq;
    laState.monthlyLoading = true;
    laState.monthlyError = null;
    render();

    try {
      const [monthly, recent, sessions] = await Promise.all([
        ProfileApi.getLoginActivityMonthly(laState.selectedMonth || undefined),
        ProfileApi.getLoginActivityRecent(0, 10),
        ProfileApi.getProfileSessions()
      ]);
      if (reqId !== laState.monthReqSeq) return;
      laState.monthlyData = monthly;
      laState.selectedMonth = monthly.month;
      laState.recentPageData = recent;
      laState.recentPage = 0;
      laState.sessions = sessions;
      laState.monthlyLoading = false;
      render();
    } catch (err) {
      if (reqId !== laState.monthReqSeq) return;
      laState.monthlyLoading = false;
      laState.monthlyError = err.message || 'Could not load login activity.';
      render();
    }
  }

  global.LoginActivity = { mount };
})(window);
