/**
 * Brick — Calendar Page Logic (calendar.js)
 * Path: pages/calendar/calendar-page/calendar.js
 *
 * Implements full interactivity for the Brick-inspired neo-editorial calendar:
 * 1. Mounting Sidebar & Navbar fragments
 * 2. Multi-view calendar (Week, Day, Month, Agenda)
 * 3. Dynamic date navigation (Previous, Next, Today, dynamic period formatting)
 * 4. Realistic event positioning according to start time & duration (08:00 - 18:00)
 * 5. Event creation, editing, deletion with localStorage persistence
 * 6. Calendar sources toggle (Brick, Google Calendar, Microsoft 365)
 * 7. Live search event filter
 * 8. Next commitment, needs scheduling, and team availability matrix modals
 */

(function () {
  'use strict';

  // Constants & State
  const STORAGE_KEY = 'brick-calendar-events-v2';
  let currentUser = null;
  let currentView = 'week'; // 'week', 'day', 'month', 'agenda'
  let currentBaseDate = new Date();
  let activeCalendars = new Set(['brick', 'google', 'microsoft']);
  let searchQuery = '';
  let events = [];
  let selectedEvent = null;

  // Icon SVG Templates
  const ICONS = {
    team: `<svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2"><path d="M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M23 21v-2a4 4 0 0 0-3-3.87"/><path d="M16 3.13a4 4 0 0 1 0 7.75"/></svg>`,
    document: `<svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2"><path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><polyline points="14 2 14 8 20 8"/><line x1="16" y1="13" x2="8" y2="13"/><line x1="16" y1="17" x2="8" y2="17"/></svg>`,
    search: `<svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2"><circle cx="11" cy="11" r="8"/><line x1="21" y1="21" x2="16.65" y2="16.65"/></svg>`,
    box: `<svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2"><path d="M21 16V8a2 2 0 0 0-1-1.73l-7-4a2 2 0 0 0-2 0l-7 4A2 2 0 0 0 3 8v8a2 2 0 0 0 1 1.73l7 4a2 2 0 0 0 2 0l7-4A2 2 0 0 0 21 16z"/><polyline points="3.27 6.96 12 12.01 20.73 6.96"/><line x1="12" y1="22.08" x2="12" y2="12"/></svg>`,
    calendar: `<svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2"><rect x="3" y="4" width="18" height="18" rx="2" ry="2"/><line x1="16" y1="2" x2="16" y2="6"/><line x1="8" y1="2" x2="8" y2="6"/><line x1="3" y1="10" x2="21" y2="10"/></svg>`,
    monitor: `<svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2"><rect x="2" y="3" width="20" height="14" rx="2" ry="2"/><line x1="8" y1="21" x2="16" y2="21"/><line x1="12" y1="17" x2="12" y2="21"/></svg>`,
    flag: `<svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2"><path d="M4 15s1-1 4-1 5 2 8 2 4-1 4-1V3s-1 1-4 1-5-2-8-2-4 1-4 1z"/><line x1="4" y1="22" x2="4" y2="15"/></svg>`,
    check: `<svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2"><polyline points="9 11 12 14 22 4"/><path d="M21 12v7a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h11"/></svg>`
  };

  let pageData = null;
  let calendarIntegrations = [];
  let modalInviteOptionsCache = null;
  let modalAttendeeSelector = null;
  let modalMentionCtrl = null;

  const SOURCE_ICONS = {
    brick: '<span class="cal-source-icon icon-brick">BR</span>',
    google: '<span class="cal-source-icon icon-google"><svg width="15" height="15" viewBox="0 0 24 24"><path fill="#4285F4" d="M22.56 12.25c0-.78-.07-1.53-.2-2.25H12v4.26h5.92c-.26 1.37-1.04 2.53-2.21 3.31v2.77h3.57c2.08-1.92 3.28-4.74 3.28-8.09z"/><path fill="#34A853" d="M12 23c2.97 0 5.46-.98 7.28-2.66l-3.57-2.77c-.98.66-2.23 1.06-3.71 1.06-2.86 0-5.29-1.93-6.16-4.53H2.18v2.84C3.99 20.53 7.7 23 12 23z"/><path fill="#FBBC05" d="M5.84 14.09c-.22-.66-.35-1.36-.35-2.09s.13-1.43.35-2.09V7.06H2.18C1.43 8.55 1 10.22 1 12s.43 3.45 1.18 4.94l2.85-2.22.81-.63z"/><path fill="#EA4335" d="M12 5.38c1.62 0 3.06.56 4.21 1.64l3.15-3.15C17.45 2.09 14.97 1 12 1 7.7 1 3.99 3.47 2.18 7.06l3.66 2.84c.87-2.6 3.3-4.52 6.16-4.52z"/></svg></span>',
    microsoft: '<span class="cal-source-icon icon-microsoft"><svg width="15" height="15" viewBox="0 0 24 24"><path fill="#F25022" d="M1 1h10v10H1z"/><path fill="#7FBA00" d="M13 1h10v10H13z"/><path fill="#00A4EF" d="M1 13h10v10H1z"/><path fill="#FFB900" d="M13 13h10v10H13z"/></svg></span>'
  };

  /**
   * Helper: Load dynamic HTML fragment into mount
   */
  async function loadFragment(url, containerId) {
    const container = document.getElementById(containerId);
    if (!container) return;
    try {
      const res = await fetch(url + (url.includes('?') ? '&' : '?') + 't=' + Date.now());
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      container.innerHTML = await res.text();
    } catch (err) {
      console.error('Fragment load failed:', url, err);
    }
  }

  /**
   * Helper: Show toast notification
   */
  function showToast(message) {
    const container = document.getElementById('cal-toast-container');
    if (!container) return;
    const toast = document.createElement('div');
    toast.className = 'cal-toast';
    toast.innerHTML = `
      <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="#CBF931" stroke-width="2.5"><polyline points="20 6 9 17 4 12"/></svg>
      <span>${escapeHtml(message)}</span>
    `;
    container.appendChild(toast);
    setTimeout(() => {
      toast.style.opacity = '0';
      toast.style.transform = 'translateY(8px)';
      toast.style.transition = 'all 0.25s ease';
      setTimeout(() => toast.remove(), 250);
    }, 2800);
  }

  /**
   * Helper: Escape HTML string
   */
  function escapeHtml(str) { return window.BrickUtils ? window.BrickUtils.esc(str) : String(str ?? ''); }

  function findEventById(eventId) {
    if (eventId === undefined || eventId === null || eventId === '') return null;
    const target = String(eventId);
    return events.find(item => String(item.id) === target) || null;
  }

  /**
   * Helper: Normalize event data to ensure all drawer fields are present
   */
  function normalizeEvent(evt) {
    if (!evt) return evt;
    const project = evt.project || 'General';
    const idNum = String(evt.id || '001').replace(/\D/g, '') || '001';

    if (!evt.breadcrumb) {
      evt.breadcrumb = `${project.toUpperCase()} / EVENT ${idNum.padStart(3, '0')}`;
    }
    if (!evt.organizer) {
      evt.organizer = { name: (currentUser && currentUser.name) ? currentUser.name : 'Organizer', role: 'Team Member' };
    }
    if (!evt.rsvp) {
      evt.rsvp = 'Accepted';
    }
    if (!evt.meetingUrl) {
      evt.meetingUrl = (evt.location && evt.location.startsWith('http'))
        ? evt.location
        : 'https://meet.google.com/' + (evt.title || 'event').toLowerCase().replace(/[^a-z0-9]/g, '-');
    }
    if (!evt.attendeesList) {
      evt.attendeesList = [];
    }
    if (!evt.agenda) {
      evt.agenda = [];
    }
    if (!evt.notes) {
      evt.notes = evt.desc || '';
      evt.notesTimestamp = '';
    }
    if (!evt.followups) {
      evt.followups = [];
    }
    return evt;
  }

  /**
   * Determine if a scheduled meeting has already passed its end time without completion/cancellation.
   */
  function isMissedMeeting(evt, now = new Date()) {
    if (!evt || !evt.date) return false;
    const status = String(evt.status || '').toUpperCase();
    if (status === 'COMPLETED' || status === 'CANCELLED') return false;
    const cat = String(evt.category || 'meeting').toLowerCase();
    if (cat === 'holiday' || cat === 'deadline') return false;

    const [y, m, d] = String(evt.date).split('-').map(Number);
    if (!y || !m || !d) return false;

    let endMins = evt.endMinutes;
    if (endMins == null && evt.endTime) {
      const parts = String(evt.endTime).split(':');
      endMins = (parseInt(parts[0], 10) || 0) * 60 + (parseInt(parts[1], 10) || 0);
    }
    const endHours = Math.floor((endMins || 0) / 60);
    const endRemMins = (endMins || 0) % 60;
    const endDt = new Date(y, m - 1, d, endHours, endRemMins, 0, 0);
    return endDt.getTime() < now.getTime();
  }

  function getEventTheme(evt, now = new Date()) {
    return isMissedMeeting(evt, now) ? 'red' : (evt.colorTheme || 'blue');
  }

  function calCsrfHeaders(extra = {}) {
    return window.Api ? window.Api.csrfHeaders(extra) : { ...extra };
  }

  /**
   * Load stored events and sidebar metadata from unified backend endpoint /api/calendar/data
   */
  async function loadEvents() {
    try {
      const resp = await fetch('/api/calendar/data', { credentials: 'same-origin' });
      if (resp.ok) {
        pageData = await resp.json();
        if (pageData && Array.isArray(pageData.events)) {
          events = pageData.events.map(normalizeEvent);
          saveEvents();
          renderUpcomingCommitments(pageData.upcomingCommitments);
          renderNextCommitment(pageData.nextCommitment);
          renderNeedsScheduling(pageData.needsScheduling);
          renderTeamAvailability(pageData.teamAvailability);
          renderConnectedCalendars(pageData.calendars);
          switchView(currentView);
          return;
        }
      }
    } catch (err) {
      console.warn('Backend /api/calendar/data unreachable, falling back to cache', err);
    }

    try {
      const raw = localStorage.getItem(STORAGE_KEY);
      if (raw) {
        events = JSON.parse(raw).map(normalizeEvent);
      } else {
        events = [];
      }
    } catch (e) {
      console.warn('Failed to parse stored events', e);
      events = [];
    }
    renderUpcomingCommitments();
    switchView(currentView);
  }

  function renderNextCommitment(item) {
    const card = document.getElementById('card-next-commitment');
    if (!item) {
      if (card) card.style.display = 'none';
      return;
    }
    if (card) card.style.display = 'block';
    const titleEl = document.getElementById('next-commitment-title');
    const projEl = document.getElementById('next-commitment-project');
    const timeEl = document.getElementById('next-commitment-time');
    const btnMeeting = document.getElementById('btn-open-meeting');

    if (titleEl && item.title) {
      titleEl.textContent = item.title.endsWith('.') ? item.title : item.title + '.';
    }
    if (projEl && item.project) {
      projEl.textContent = item.project;
    }
    if (timeEl && item.timeText) {
      timeEl.textContent = item.timeText;
    }
    if (btnMeeting) {
      btnMeeting.onclick = () => {
        if (item.targetEventId) {
          const targetEvt = findEventById(item.targetEventId);
          if (targetEvt) {
            openEventDetails(targetEvt);
            return;
          }
        }
        if (item.meetingUrl) {
          window.open(item.meetingUrl, '_blank');
        } else {
          showToast('Opening scheduled meeting room...');
        }
      };
    }
  }

  function renderNeedsScheduling(items) {
    const card = document.getElementById('card-needs-scheduling');
    if (!items || items.length === 0) {
      if (card) card.style.display = 'none';
      return;
    }
    if (card) card.style.display = 'block';
    const item = items[0];
    const titleEl = document.getElementById('needs-scheduling-title');
    const descEl = document.getElementById('needs-scheduling-desc');
    const btn = document.getElementById('btn-needs-scheduling-action');

    if (titleEl && item.title) titleEl.textContent = item.title;
    if (descEl && item.description) descEl.textContent = item.description;
    if (btn && item.actionLabel) {
      const span = btn.querySelector('span:first-child');
      if (span) span.textContent = item.actionLabel;
    }
  }

  function renderTeamAvailability(members) {
    const card = document.querySelector('.team-availability-card');
    const isPersonal = String(document.documentElement.dataset.accountType || window.Auth?.getCurrentUser?.()?.accountType || '').toUpperCase() === 'PERSONAL';
    if (isPersonal) {
      if (card) card.style.display = 'none';
      return;
    }
    const row = document.getElementById('team-avatars-row');
    if (!row) return;
    if (!members || members.length === 0) {
      row.innerHTML = '<span style="font-size: 11px; opacity: 0.6;">No team availability data</span>';
      return;
    }
    row.innerHTML = members.map(m => `
      <div class="team-avatar ${m.avatarTheme || 'avatar-pk'}" title="${escapeHtml(m.name)}${!isPersonal && m.role ? ` (${escapeHtml(m.role)})` : ''} - ${escapeHtml(m.status || 'Available')}">${escapeHtml(m.initials)}</div>
    `).join('');
  }

  function findGoogleIntegration() {
    return (calendarIntegrations || []).find(i => i.provider === 'GOOGLE') || null;
  }

  function formatRelativeSyncTime(isoStr) {
    if (!isoStr) return 'Never';
    try {
      const diffSec = Math.max(0, Math.floor((Date.now() - new Date(isoStr).getTime()) / 1000));
      if (diffSec < 60) return 'Just now';
      if (diffSec < 3600) return `${Math.floor(diffSec / 60)} min ago`;
      if (diffSec < 86400) return `${Math.floor(diffSec / 3600)}h ago`;
      return new Date(isoStr).toLocaleDateString();
    } catch (_) {
      return 'Recently';
    }
  }

  async function loadIntegrations() {
    try {
      const resp = await fetch('/api/calendar/integrations', { credentials: 'same-origin' });
      if (resp.ok) {
        calendarIntegrations = await resp.json();
      } else {
        calendarIntegrations = [];
      }
    } catch (_) {
      calendarIntegrations = [];
    }
    renderConnectedCalendars(pageData ? pageData.calendars : []);
  }

  function renderConnectedCalendars(list) {
    const container = document.getElementById('calendar-sources-list');
    const syncSettingsBtn = document.getElementById('btn-open-sync-settings');
    if (!container) return;

    const googleInt = findGoogleIntegration();
    const isGoogleConnected = googleInt && googleInt.connectionStatus === 'CONNECTED';
    if (syncSettingsBtn) {
      syncSettingsBtn.style.display = isGoogleConnected ? 'inline-flex' : 'none';
    }

    const items = [];
    items.push({
      key: 'brick',
      name: 'BRICK Calendar',
      sub: 'Your projects, tasks and meetings',
      status: 'Active',
      icon: SOURCE_ICONS.brick
    });

    if (isGoogleConnected) {
      items.push({
        key: 'google',
        name: 'Google Calendar',
        sub: `${googleInt.accountEmail || 'Connected'} · Synced ${formatRelativeSyncTime(googleInt.lastSyncedAt)}`,
        status: 'Connected',
        icon: SOURCE_ICONS.google
      });
    } else if (Array.isArray(list)) {
      list.forEach(src => {
        const key = (src.code || src.sourceKey || src.name || '').toLowerCase();
        if (key && key !== 'brick' && src.active) {
          items.push({
            key,
            name: src.name,
            sub: src.accountEmail || 'Connected',
            status: 'Active',
            icon: SOURCE_ICONS[key] || `<span class="cal-source-icon icon-brick">${key.substring(0, 2).toUpperCase()}</span>`
          });
        }
      });
    }

    container.innerHTML = items.map(src => {
      const isChecked = activeCalendars.has(src.key);
      return `
        <label class="cal-source-item" title="Toggle ${escapeHtml(src.name)} visibility">
          <input type="checkbox" class="cal-checkbox" data-calendar="${src.key}" ${isChecked ? 'checked' : ''}>
          <span class="cal-custom-checkbox">
            <svg width="10" height="10" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="3.5"><polyline points="20 6 9 17 4 12"/></svg>
          </span>
          ${src.icon}
          <div class="cal-source-info" style="flex:1; min-width:0;">
            <div class="cal-source-name-row">
              <span class="cal-source-name">${escapeHtml(src.name)}</span>
              <span class="cal-source-pill">${escapeHtml(src.status)}</span>
            </div>
            <span class="cal-source-sub">${escapeHtml(src.sub)}</span>
          </div>
        </label>
      `;
    }).join('');

    container.querySelectorAll('.cal-checkbox').forEach(chk => {
      chk.addEventListener('change', () => {
        const cal = chk.getAttribute('data-calendar');
        if (chk.checked) activeCalendars.add(cal);
        else activeCalendars.delete(cal);
        switchView(currentView);
      });
    });
  }

  function saveEvents() {
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(events));
    } catch (e) {
      console.error('Failed to save events to localStorage', e);
    }
  }

  async function persistEventToBackend(evt, isUpdate) {
    try {
      const payload = {
        title: evt.title,
        date: evt.date,
        startTime: evt.startTime,
        endTime: evt.endTime,
        project: evt.project,
        sub: evt.sub,
        category: evt.category,
        colorTheme: evt.colorTheme,
        calendar: evt.calendar,
        icon: evt.icon,
        location: evt.location,
        attendees: evt.attendees,
        desc: evt.desc
      };
      const url = isUpdate ? `/api/calendar/events/${evt.id}` : '/api/calendar/events';
      const method = isUpdate ? 'PUT' : 'POST';
      const resp = await fetch(url, {
        method,
        credentials: 'same-origin',
        headers: calCsrfHeaders({ 'Content-Type': 'application/json' }),
        body: JSON.stringify(payload)
      });
      if (!resp.ok) {
        const errData = await resp.json().catch(() => ({}));
        throw new Error(errData.message || `Calendar save failed (${resp.status})`);
      }
      const saved = await resp.json();
      if (saved && saved.id) {
        evt.id = saved.id;
        if (saved.startMinutes !== undefined) evt.startMinutes = saved.startMinutes;
        if (saved.endMinutes !== undefined) evt.endMinutes = saved.endMinutes;
        if (saved.dayOfWeek !== undefined) evt.dayOfWeek = saved.dayOfWeek;
        normalizeEvent(evt);
        saveEvents();
        switchView(currentView);
      }
    } catch (err) {
      console.warn('Backend sync failed', err);
      showToast(err.message || 'Could not sync event with server');
    }
  }

  async function deleteEventFromBackend(id) {
    try {
      const resp = await fetch(`/api/calendar/events/${id}`, {
        method: 'DELETE',
        credentials: 'same-origin',
        headers: calCsrfHeaders()
      });
      if (!resp.ok) {
        const errData = await resp.json().catch(() => ({}));
        throw new Error(errData.message || `Delete failed (${resp.status})`);
      }
    } catch (err) {
      console.warn('Backend delete failed', err);
      showToast(err.message || 'Could not delete event on server');
    }
  }

  /**
   * Format helper: get Monday of the given date's week
   */
  function getMonday(date) {
    const d = new Date(date);
    const day = d.getDay();
    const diff = d.getDate() - day + (day === 0 ? -6 : 1); // adjust when day is sunday
    return new Date(d.setDate(diff));
  }

  /**
   * Format date as 'YYYY-MM-DD'
   */
  function formatDateKey(d) {
    const year = d.getFullYear();
    const month = String(d.getMonth() + 1).padStart(2, '0');
    const day = String(d.getDate()).padStart(2, '0');
    return `${year}-${month}-${day}`;
  }

  /**
   * Helper: Time formatting
   */
  const MONTH_NAMES = ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December'];
  const DAY_NAMES = ['MON', 'TUE', 'WED', 'THU', 'FRI', 'SAT', 'SUN'];

  /**
   * Update header date range and column day numbers
   */
  function updatePeriodDisplay() {
    const headingEl = document.getElementById('calendar-period-heading');
    if (!headingEl) return;

    if (currentView === 'week') {
      const mon = getMonday(currentBaseDate);
      const fri = new Date(mon);
      fri.setDate(mon.getDate() + 4);

      const monDay = mon.getDate();
      const friDay = fri.getDate();
      const monMonth = MONTH_NAMES[mon.getMonth()];
      const friMonth = MONTH_NAMES[fri.getMonth()];
      const monYear = mon.getFullYear();
      const friYear = fri.getFullYear();

      if (monMonth === friMonth && monYear === friYear) {
        headingEl.textContent = `${monDay} – ${friDay} ${monMonth} ${monYear}`;
      } else if (monYear === friYear) {
        headingEl.textContent = `${monDay} ${monMonth} – ${friDay} ${friMonth} ${monYear}`;
      } else {
        headingEl.textContent = `${monDay} ${monMonth} ${monYear} – ${friDay} ${friMonth} ${friYear}`;
      }

      // Update Column Headers
      const headersContainer = document.getElementById('cal-week-headers');
      if (headersContainer) {
        let html = '<div class="cal-time-header-cell"></div>';
        const todayKey = formatDateKey(new Date());

        for (let i = 0; i < 5; i++) {
          const colDate = new Date(mon);
          colDate.setDate(mon.getDate() + i);
          const colDateKey = formatDateKey(colDate);
          const isToday = (colDateKey === todayKey);

          html += `
            <div class="cal-day-header-cell ${isToday ? 'is-today' : ''}" data-day-index="${i}" data-date="${colDateKey}" style="cursor: pointer;" title="View ${DAY_NAMES[i]} details">
              <span class="cal-day-name">${DAY_NAMES[i]}</span>
              <span class="cal-day-num">${colDate.getDate()}</span>
              <div class="cal-current-indicator-bar"></div>
            </div>
          `;
        }
        headersContainer.innerHTML = html;

        // Clicking date header selects date and opens primary event in drawer
        headersContainer.querySelectorAll('.cal-day-header-cell').forEach(headerCell => {
          headerCell.addEventListener('click', () => {
            const dateKey = headerCell.getAttribute('data-date');
            const dayEvts = events.filter(e => e.date === dateKey);
            if (dayEvts.length > 0) {
              openEventDetails(dayEvts[0]);
            } else {
              showToast(`Selected date: ${dateKey}`);
            }
          });
        });
      }
    } else if (currentView === 'day') {
      const dayName = ['Sunday', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday'][currentBaseDate.getDay()];
      headingEl.textContent = `${dayName}, ${currentBaseDate.getDate()} ${MONTH_NAMES[currentBaseDate.getMonth()]} ${currentBaseDate.getFullYear()}`;
    } else if (currentView === 'month') {
      headingEl.textContent = `${MONTH_NAMES[currentBaseDate.getMonth()]} ${currentBaseDate.getFullYear()}`;
    } else if (currentView === 'agenda') {
      headingEl.textContent = `Upcoming Agenda — ${MONTH_NAMES[currentBaseDate.getMonth()]} ${currentBaseDate.getFullYear()}`;
    } else if (currentView === 'table') {
      headingEl.textContent = `Schedule Register — ${MONTH_NAMES[currentBaseDate.getMonth()]} ${currentBaseDate.getFullYear()}`;
    }
  }

  /**
   * Render Upcoming Commitments (4 cards above calendar)
   */
  function renderUpcomingCommitments(items) {
    const grid = document.getElementById('upcoming-commitments-grid');
    if (!grid) return;

    const list = items || (pageData && pageData.upcomingCommitments) || [];
    if (list.length === 0) {
      grid.innerHTML = '<div class="cal-commitments-empty" style="color: var(--dash-text-muted); padding: 0.5rem 0; font-size: 0.8125rem;">No upcoming commitments scheduled.</div>';
      return;
    }

    grid.innerHTML = list.map(item => {
      const iconSvg = ICONS[item.icon] || ICONS.flag;
      return `
        <div class="commitment-card theme-${item.theme || 'lime'}" data-target-id="${item.targetEventId || ''}">
          <div class="commitment-card-icon">${iconSvg}</div>
          <div class="commitment-card-content">
            <span class="commitment-date-eyebrow">${escapeHtml(item.dayText)}</span>
            <h4 class="commitment-title">${escapeHtml(item.title)}</h4>
            <span class="commitment-sub">${escapeHtml(item.sub)}</span>
          </div>
        </div>
      `;
    }).join('');

    // Attach click handlers
    grid.querySelectorAll('.commitment-card').forEach(card => {
      card.addEventListener('click', () => {
        const targetId = card.getAttribute('data-target-id');
        const targetEvt = targetId
          ? (findEventById(targetId) || events.find(e => String(e.id).includes(targetId)))
          : null;
        if (targetEvt) {
          openEventDetails(targetEvt);
        } else {
          const t = card.querySelector('.commitment-title');
          showToast(`Commitment: ${t ? t.textContent : ''}`);
        }
      });
    });
  }

  /**
   * Render Time Gutter (08:00 - 17:00 / 18:00)
   */
  function renderTimeGutter(containerId = 'cal-time-gutter') {
    const gutter = document.getElementById(containerId);
    if (!gutter) return;

    let html = '';
    for (let h = 8; h <= 17; h++) {
      const hourStr = String(h).padStart(2, '0') + ':00';
      html += `<div class="cal-time-slot-label">${hourStr}</div>`;
    }
    gutter.innerHTML = html;
  }

  /**
   * Filter events by active calendars and search query
   */
  function getFilteredEvents() {
    return events.filter(evt => {
      // 1. Calendar filter
      if (evt.calendar && !activeCalendars.has(evt.calendar.toLowerCase())) {
        return false;
      }
      // 2. Search query filter
      if (searchQuery) {
        const q = searchQuery.toLowerCase();
        const matchesTitle = evt.title && evt.title.toLowerCase().includes(q);
        const matchesProject = evt.project && evt.project.toLowerCase().includes(q);
        const matchesSub = evt.sub && evt.sub.toLowerCase().includes(q);
        const matchesDesc = evt.desc && evt.desc.toLowerCase().includes(q);
        return matchesTitle || matchesProject || matchesSub || matchesDesc;
      }
      return true;
    });
  }

  /**
   * Position the live neon glowing current-time indicator on active today's Week & Day grid
   */
  function updateLiveTimeIndicators() {
    const now = new Date();
    const nowMins = now.getHours() * 60 + now.getMinutes();
    const inRange = nowMins >= 480 && nowMins <= 1080; // 08:00 - 18:00
    const timeLabel = `${String(now.getHours()).padStart(2, '0')}:${String(now.getMinutes()).padStart(2, '0')}`;
    const topPx = ((nowMins - 480) / 60) * 64;
    const todayKey = formatDateKey(now);

    const weekIndicator = document.getElementById('cal-current-time-indicator');
    const weekBadge = document.getElementById('cal-current-time-badge');
    if (weekIndicator) {
      const hasTodayCol = !!document.querySelector(`#cal-days-container .cal-day-column[data-date="${todayKey}"]`);
      if (inRange && hasTodayCol) {
        weekIndicator.style.top = `${topPx}px`;
        weekIndicator.style.display = 'flex';
        if (weekBadge) weekBadge.textContent = timeLabel;
      } else {
        weekIndicator.style.display = 'none';
      }
    }

    const dayIndicator = document.getElementById('cal-day-time-indicator');
    const dayBadge = document.getElementById('cal-day-time-badge');
    if (dayIndicator) {
      const activeDayKey = formatDateKey(currentBaseDate);
      if (inRange && activeDayKey === todayKey) {
        dayIndicator.style.top = `${topPx}px`;
        dayIndicator.style.display = 'flex';
        if (dayBadge) dayBadge.textContent = timeLabel;
      } else {
        dayIndicator.style.display = 'none';
      }
    }
  }

  /**
   * Auto-scroll / pin the active Week or Day view viewport to the current time line
   */
  function scrollToCurrentTime() {
    const now = new Date();
    const nowMins = now.getHours() * 60 + now.getMinutes();
    const clampedMins = Math.min(1050, Math.max(480, nowMins));
    const topPx = ((clampedMins - 480) / 60) * 64;

    const paneId = currentView === 'day' ? 'pane-day' : (currentView === 'week' ? 'pane-week' : null);
    if (!paneId) return;
    const scroller = document.querySelector(`#${paneId} .cal-grid-scrollable`);
    if (!scroller) return;

    requestAnimationFrame(() => {
      const viewportH = scroller.clientHeight || 480;
      const headerOffset = currentView === 'week' ? 70 : 0;
      const targetScroll = Math.max(0, topPx + headerOffset - Math.round(viewportH * 0.45));
      scroller.scrollTop = targetScroll;
    });
  }

  /**
   * Render Main Week Grid View
   */
  function renderWeekView() {
    const daysContainer = document.getElementById('cal-days-container');
    if (!daysContainer) return;

    const mon = getMonday(currentBaseDate);
    const filtered = getFilteredEvents();

    const todayKey = formatDateKey(new Date());
    let html = '';
    for (let i = 0; i < 5; i++) {
      const colDate = new Date(mon);
      colDate.setDate(mon.getDate() + i);
      const colDateKey = formatDateKey(colDate);
      const isToday = (colDateKey === todayKey);

      // Gridlines for 10 hours (08:00 - 18:00)
      let gridlinesHtml = '';
      for (let h = 0; h < 10; h++) {
        const topPx = h * 64;
        const slotHour = String(8 + h).padStart(2, '0') + ':00';
        gridlinesHtml += `
          <div class="cal-hour-gridline" style="top: ${topPx}px;" data-day="${colDateKey}" data-time="${slotHour}" title="Click to add event at ${slotHour}"></div>
        `;
      }

      // Filter events occurring on this date
      const dayEvents = filtered.filter(evt => evt.date === colDateKey);

      // Event Cards inside this day column
      let eventsHtml = '';
      dayEvents.forEach(evt => {
        // Grid span calculation (08:00 = 480 mins, 18:00 = 1080 mins)
        const startMins = evt.startMinutes != null ? evt.startMinutes : (parseInt(evt.startTime.split(':')[0], 10) * 60 + parseInt(evt.startTime.split(':')[1], 10));
        const endMins = evt.endMinutes != null ? evt.endMinutes : (parseInt(evt.endTime.split(':')[0], 10) * 60 + parseInt(evt.endTime.split(':')[1], 10));

        const topPx = ((startMins - 480) / 60) * 64 + 2;
        const heightPx = Math.max(28, ((endMins - startMins) / 60) * 64 - 5);
        const isCompact = heightPx <= 38;

        const iconSvg = ICONS[evt.icon] || ICONS.team;
        const isMissed = isMissedMeeting(evt);
        const themeClass = getEventTheme(evt);
        const missedTagHtml = isMissed ? '<span class="event-missed-tag">Missed</span>' : '';

        eventsHtml += `
          <div class="cal-event-card theme-${themeClass} ${isMissed ? 'is-missed' : ''} ${isCompact ? 'is-compact' : ''}" 
               style="top: ${topPx}px; height: ${heightPx}px;"
               data-event-id="${evt.id}"
               tabindex="0"
               role="button"
               title="${escapeHtml(evt.title)} (${evt.startTime} - ${evt.endTime})${isMissed ? ' — Missed' : ''}"
               aria-label="${escapeHtml(evt.title)}, ${evt.startTime} to ${evt.endTime}${isMissed ? ', Missed meeting' : ''}">
            <div class="event-top-row">
              <span class="event-icon-badge">${iconSvg}</span>
              <span class="event-time-range">${evt.startTime} – ${evt.endTime}</span>
              ${missedTagHtml}
            </div>
            <span class="event-card-title">${escapeHtml(evt.title)}</span>
            ${evt.sub ? `<span class="event-card-sub">${escapeHtml(evt.sub)}</span>` : (evt.project ? `<span class="event-card-sub">${escapeHtml(evt.project)}</span>` : '')}
          </div>
        `;
      });

      html += `
        <div class="cal-day-column ${isToday ? 'is-today' : ''}" data-day-index="${i}" data-date="${colDateKey}">
          ${gridlinesHtml}
          ${eventsHtml}
        </div>
      `;
    }

    daysContainer.innerHTML = html;
    updateLiveTimeIndicators();

    // Attach Event Card Click & Keyboard Listeners
    daysContainer.querySelectorAll('.cal-event-card').forEach(card => {
      card.addEventListener('click', (e) => {
        e.stopPropagation();
        const eventId = card.getAttribute('data-event-id');
        const evt = findEventById(eventId);
        if (evt) openEventDetails(evt);
      });
      card.addEventListener('keydown', (e) => {
        if (e.key === 'Enter' || e.key === ' ') {
          e.preventDefault();
          e.stopPropagation();
          const eventId = card.getAttribute('data-event-id');
          const evt = findEventById(eventId);
          if (evt) openEventDetails(evt);
        }
      });
    });

    // Attach Empty Slot Click Listeners (Quick Add)
    daysContainer.querySelectorAll('.cal-hour-gridline').forEach(slot => {
      slot.addEventListener('click', (e) => {
        const date = slot.getAttribute('data-day');
        const time = slot.getAttribute('data-time');
        openCreateModal({ date, startTime: time });
      });
    });
  }

  /**
   * Render Day View Pane
   */
  function renderDayView() {
    renderTimeGutter('cal-day-time-gutter');
    const dayCol = document.getElementById('cal-single-day-col');
    const eyebrow = document.getElementById('day-view-eyebrow');
    const title = document.getElementById('day-view-date-title');
    if (!dayCol || !eyebrow || !title) return;

    const dayName = ['SUNDAY', 'MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY'][currentBaseDate.getDay()];
    eyebrow.textContent = dayName;
    title.textContent = `${currentBaseDate.getDate()} ${MONTH_NAMES[currentBaseDate.getMonth()]} ${currentBaseDate.getFullYear()}`;

    const dateKey = formatDateKey(currentBaseDate);
    const filtered = getFilteredEvents().filter(e => e.date === dateKey);

    let gridlinesHtml = '';
    for (let h = 0; h < 10; h++) {
      const topPx = h * 64;
      const slotHour = String(8 + h).padStart(2, '0') + ':00';
      gridlinesHtml += `
        <div class="cal-hour-gridline" style="top: ${topPx}px;" data-day="${dateKey}" data-time="${slotHour}"></div>
      `;
    }

    let eventsHtml = '';
    filtered.forEach(evt => {
      const startMins = evt.startMinutes != null ? evt.startMinutes : (parseInt(evt.startTime.split(':')[0], 10) * 60 + parseInt(evt.startTime.split(':')[1], 10));
      const endMins = evt.endMinutes != null ? evt.endMinutes : (parseInt(evt.endTime.split(':')[0], 10) * 60 + parseInt(evt.endTime.split(':')[1], 10));
      const topPx = ((startMins - 480) / 60) * 64 + 2;
      const heightPx = Math.max(28, ((endMins - startMins) / 60) * 64 - 5);
      const isCompact = heightPx <= 38;
      const iconSvg = ICONS[evt.icon] || ICONS.team;
      const isMissed = isMissedMeeting(evt);
      const themeClass = getEventTheme(evt);
      const missedTagHtml = isMissed ? '<span class="event-missed-tag">Missed</span>' : '';

      eventsHtml += `
        <div class="cal-event-card theme-${themeClass} ${isMissed ? 'is-missed' : ''} ${isCompact ? 'is-compact' : ''}" 
             style="top: ${topPx}px; height: ${heightPx}px; left: 12px; right: 12px;"
             data-event-id="${evt.id}"
             title="${escapeHtml(evt.title)} (${evt.startTime} - ${evt.endTime})${isMissed ? ' — Missed' : ''}">
          <div class="event-top-row">
            <span class="event-icon-badge">${iconSvg}</span>
            <span class="event-time-range">${evt.startTime} – ${evt.endTime}</span>
            ${missedTagHtml}
          </div>
          <span class="event-card-title">${escapeHtml(evt.title)}</span>
          ${evt.sub ? `<span class="event-card-sub">${escapeHtml(evt.sub)}</span>` : `<span class="event-card-sub">${escapeHtml(evt.project || '')}</span>`}
        </div>
      `;
    });

    dayCol.innerHTML = gridlinesHtml + eventsHtml;
    updateLiveTimeIndicators();

    dayCol.querySelectorAll('.cal-event-card').forEach(card => {
      card.addEventListener('click', (e) => {
        e.stopPropagation();
        const evt = findEventById(card.getAttribute('data-event-id'));
        if (evt) openEventDetails(evt);
      });
    });

    dayCol.querySelectorAll('.cal-hour-gridline').forEach(slot => {
      slot.addEventListener('click', () => {
        openCreateModal({ date: dateKey, startTime: slot.getAttribute('data-time') });
      });
    });
  }

  /**
   * Render Month View Pane
   */
  function renderMonthView() {
    const grid = document.getElementById('cal-month-body-grid');
    if (!grid) return;

    const year = currentBaseDate.getFullYear();
    const month = currentBaseDate.getMonth();
    const firstDay = new Date(year, month, 1);
    const startDayOffset = (firstDay.getDay() + 6) % 7; // Monday = 0
    const daysInMonth = new Date(year, month + 1, 0).getDate();

    const filtered = getFilteredEvents();
    let html = '';

    // Prev month padding
    const prevMonthDays = new Date(year, month, 0).getDate();
    for (let i = startDayOffset - 1; i >= 0; i--) {
      const dayNum = prevMonthDays - i;
      html += `
        <div class="month-cell is-other-month">
          <div class="month-cell-header"><span class="month-date-num">${dayNum}</span></div>
        </div>
      `;
    }

    // Current month days
    const todayKey = formatDateKey(new Date());
    for (let d = 1; d <= daysInMonth; d++) {
      const cellDate = new Date(year, month, d);
      const dateKey = formatDateKey(cellDate);
      const isToday = (dateKey === todayKey);
      const dayEvts = filtered.filter(e => e.date === dateKey);

      let pillsHtml = '';
      dayEvts.forEach(evt => {
        const isMissed = isMissedMeeting(evt);
        const themeClass = getEventTheme(evt);
        pillsHtml += `
          <div class="month-event-pill theme-${themeClass} ${isMissed ? 'is-missed' : ''}" data-event-id="${evt.id}" title="${escapeHtml(evt.title)} (${evt.startTime})${isMissed ? ' — Missed' : ''}">
            <span class="month-pill-time">${escapeHtml(evt.startTime)}</span>${escapeHtml(evt.title)}
          </div>
        `;
      });

      html += `
        <div class="month-cell ${isToday ? 'is-today' : ''}" data-date="${dateKey}">
          <div class="month-cell-header">
            <span class="month-date-num">${d}</span>
          </div>
          <div class="month-events-list">
            ${pillsHtml}
          </div>
        </div>
      `;
    }

    grid.innerHTML = html;

    grid.querySelectorAll('.month-event-pill').forEach(pill => {
      pill.addEventListener('click', (e) => {
        e.stopPropagation();
        const evt = findEventById(pill.getAttribute('data-event-id'));
        if (evt) openEventDetails(evt);
      });
    });

    grid.querySelectorAll('.month-cell:not(.is-other-month)').forEach(cell => {
      cell.addEventListener('click', () => {
        openCreateModal({ date: cell.getAttribute('data-date'), startTime: '10:00' });
      });
    });
  }

  /**
   * Render Agenda View Pane
   */
  function renderAgendaView() {
    const listContainer = document.getElementById('cal-agenda-list');
    if (!listContainer) return;

    const filtered = getFilteredEvents();
    if (filtered.length === 0) {
      listContainer.innerHTML = `<div style="text-align: center; padding: 3rem; color: #777;">No events scheduled for this period.</div>`;
      return;
    }

    // Sort by date then startTime
    const sorted = [...filtered].sort((a, b) => {
      if (a.date !== b.date) return a.date.localeCompare(b.date);
      return a.startTime.localeCompare(b.startTime);
    });

    // Group by date
    const groups = {};
    sorted.forEach(evt => {
      if (!groups[evt.date]) groups[evt.date] = [];
      groups[evt.date].push(evt);
    });

    let html = '';
    Object.keys(groups).forEach(dateKey => {
      const d = new Date(dateKey + 'T00:00:00');
      const dayName = ['Sunday', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday'][d.getDay()];
      const headerText = `${dayName}, ${d.getDate()} ${MONTH_NAMES[d.getMonth()]} ${d.getFullYear()}`;

      let eventsListHtml = '';
      groups[dateKey].forEach(evt => {
        const isMissed = isMissedMeeting(evt);
        const themeClass = getEventTheme(evt);
        eventsListHtml += `
          <div class="agenda-event-row theme-${themeClass} ${isMissed ? 'is-missed' : ''}" data-event-id="${evt.id}">
            <div class="agenda-left">
              <span class="agenda-time">${evt.startTime} – ${evt.endTime}</span>
              <div>
                <strong class="agenda-title">${escapeHtml(evt.title)}</strong>
                <span class="agenda-sub"> · ${escapeHtml(evt.project || evt.sub || 'General')}</span>
              </div>
            </div>
            <span class="agenda-badge ${isMissed ? 'is-missed' : ''}">${isMissed ? 'Missed' : escapeHtml(evt.category || 'Meeting')}</span>
          </div>
        `;
      });

      html += `
        <div class="agenda-day-group">
          <div class="agenda-day-header">${headerText}</div>
          <div class="agenda-events-container">${eventsListHtml}</div>
        </div>
      `;
    });

    listContainer.innerHTML = html;

    listContainer.querySelectorAll('.agenda-event-row').forEach(row => {
      row.addEventListener('click', () => {
        const evt = findEventById(row.getAttribute('data-event-id'));
        if (evt) openEventDetails(evt);
      });
    });
  }

  /**
   * 5. TABLE VIEW (Schedule Register)
   */
  function renderTableView() {
    const tbody = document.getElementById('cal-table-body');
    const emptyState = document.getElementById('cal-table-empty');
    const totalCountEl = document.getElementById('cal-table-total-count');
    if (!tbody) return;

    // Filter controls
    const catSelect = document.getElementById('cal-table-category-select');
    const srcSelect = document.getElementById('cal-table-source-select');
    const searchInput = document.getElementById('cal-table-search-input');

    const selectedCategory = catSelect ? catSelect.value : 'all';
    const selectedSource = srcSelect ? srcSelect.value : 'all';
    const tableSearch = searchInput ? searchInput.value.trim().toLowerCase() : '';

    // Filter events
    let filtered = events.filter(e => {
      // Calendar visibility from rail toggle
      if (!activeCalendars.has(e.calendar)) return false;

      // Table category filter
      if (selectedCategory !== 'all' && (e.category || '').toLowerCase() !== selectedCategory) {
        return false;
      }

      // Table source filter
      if (selectedSource !== 'all' && (e.calendar || '').toLowerCase() !== selectedSource) {
        return false;
      }

      // Table search filter
      if (tableSearch) {
        const titleMatch = (e.title || '').toLowerCase().includes(tableSearch);
        const projMatch = (e.project || '').toLowerCase().includes(tableSearch);
        const descMatch = (e.desc || '').toLowerCase().includes(tableSearch);
        const attendeesMatch = Array.isArray(e.attendees) && e.attendees.some(a => a.toLowerCase().includes(tableSearch));
        if (!titleMatch && !projMatch && !descMatch && !attendeesMatch) return false;
      }

      // Global navbar search filter if active
      if (searchQuery) {
        const q = searchQuery.toLowerCase();
        const m1 = (e.title || '').toLowerCase().includes(q);
        const m2 = (e.project || '').toLowerCase().includes(q);
        if (!m1 && !m2) return false;
      }

      return true;
    });

    // Sort by date, then startTime
    filtered.sort((a, b) => {
      if (a.date !== b.date) return a.date.localeCompare(b.date);
      return (a.startMinutes || 0) - (b.startMinutes || 0);
    });

    if (totalCountEl) {
      totalCountEl.textContent = filtered.length;
    }

    if (filtered.length === 0) {
      tbody.innerHTML = '';
      if (emptyState) emptyState.classList.remove('d-none');
      return;
    }

    if (emptyState) emptyState.classList.add('d-none');

    const rowsHtml = filtered.map(evt => {
      // Date formatting
      const dateParts = evt.date.split('-');
      const dateObj = new Date(parseInt(dateParts[0]), parseInt(dateParts[1]) - 1, parseInt(dateParts[2]));
      const dayName = ['SUN', 'MON', 'TUE', 'WED', 'THU', 'FRI', 'SAT'][dateObj.getDay()];
      const monthName = ['JAN', 'FEB', 'MAR', 'APR', 'MAY', 'JUN', 'JUL', 'AUG', 'SEP', 'OCT', 'NOV', 'DEC'][dateObj.getMonth()];
      const dayNum = dateObj.getDate();
      const formattedDate = `${dayName}, ${dayNum} ${monthName}`;

      // Project pill
      const projectHtml = evt.project ? `<span class="cal-table-project-pill">${escapeHtml(evt.project)}</span>` : '<span class="text-muted">—</span>';

      // Category pill
      const catClass = `cat-${escapeHtml((evt.category || 'meeting').toLowerCase())}`;
      const categoryHtml = `<span class="cal-table-cat-pill ${catClass}">${escapeHtml((evt.category || 'meeting').toUpperCase())}</span>`;

      // Source badge
      const srcName = evt.calendar === 'brick' ? 'Brick' : evt.calendar === 'google' ? 'Google' : 'Microsoft 365';
      const srcClass = `source-${escapeHtml((evt.calendar || 'brick').toLowerCase())}`;
      const sourceHtml = `<span class="cal-table-source-badge ${srcClass}"><span class="cal-table-source-dot"></span>${escapeHtml(srcName)}</span>`;

      // Attendees initials avatars
      let avatarsHtml = '';
      if (Array.isArray(evt.attendees) && evt.attendees.length > 0) {
        avatarsHtml = '<div class="cal-table-avatar-stack">';
        evt.attendees.slice(0, 3).forEach(name => {
          const initials = String(name || '').split(' ').map(n => n[0] || '').join('').substring(0, 2).toUpperCase();
          avatarsHtml += `<span class="cal-table-avatar" title="${escapeHtml(name)}">${escapeHtml(initials)}</span>`;
        });
        if (evt.attendees.length > 3) {
          avatarsHtml += `<span class="cal-table-avatar" title="More">+${evt.attendees.length - 3}</span>`;
        }
        avatarsHtml += '</div>';
      } else {
        avatarsHtml = '<span class="text-muted">—</span>';
      }

      // Icon template
      const iconKey = evt.icon && ICONS[evt.icon] ? evt.icon : 'calendar';
      const iconSvg = ICONS[iconKey] || ICONS.calendar;
      const isMissed = isMissedMeeting(evt);
      const missedTagHtml = isMissed ? '<span class="event-missed-tag">Missed</span>' : '';

      return `
        <tr class="cal-table-row ${isMissed ? 'is-missed' : ''}" data-event-id="${escapeHtml(evt.id)}">
          <td>
            <div class="cal-table-datetime-cell">
              <span class="cal-table-date-text">${formattedDate}</span>
              <span class="cal-table-time-text">${escapeHtml(evt.startTime)} – ${escapeHtml(evt.endTime)}</span>
            </div>
          </td>
          <td>
            <div class="cal-table-event-cell">
              <div class="cal-table-event-title-wrap">
                <span class="cal-table-event-icon">${iconSvg}</span>
                <span class="cal-table-event-title">${escapeHtml(evt.title)}</span>
                ${missedTagHtml}
              </div>
              ${evt.desc ? `<span class="cal-table-event-desc">${escapeHtml(evt.desc)}</span>` : ''}
            </div>
          </td>
          <td>${projectHtml}</td>
          <td>${categoryHtml}</td>
          <td>${avatarsHtml}</td>
          <td>${sourceHtml}</td>
          <td>
            <div class="cal-table-actions-cell" onclick="event.stopPropagation()">
              <button class="cal-table-action-btn btn-edit" data-action="edit" data-event-id="${escapeHtml(evt.id)}" title="Edit event">Edit</button>
              <button class="cal-table-action-btn btn-delete" data-action="delete" data-event-id="${escapeHtml(evt.id)}" title="Delete event">✕</button>
            </div>
          </td>
        </tr>
      `;
    }).join('');

    tbody.innerHTML = rowsHtml;

    // Row click listeners
    tbody.querySelectorAll('.cal-table-row').forEach(row => {
      row.addEventListener('click', (e) => {
        if (e.target.closest('.cal-table-actions-cell')) return;
        const evtId = row.getAttribute('data-event-id');
        const targetEvt = findEventById(evtId);
        if (targetEvt) openEventDetails(targetEvt);
      });
    });

    // Action button listeners
    tbody.querySelectorAll('.cal-table-action-btn').forEach(btn => {
      btn.addEventListener('click', (e) => {
        e.stopPropagation();
        const action = btn.getAttribute('data-action');
        const evtId = btn.getAttribute('data-event-id');
        const targetEvt = findEventById(evtId);
        if (!targetEvt) return;

        if (action === 'edit') {
          selectedEvent = targetEvt;
          openCreateModal({ isEdit: true });
        } else if (action === 'delete') {
          selectedEvent = targetEvt;
          deleteSelectedEvent();
        }
      });
    });
  }

  /**
   * Switch between Day, Week, Month, Agenda, Table
   */
  function switchView(viewName) {
    currentView = viewName;

    // Update buttons
    document.querySelectorAll('.segmented-view-group .view-btn').forEach(btn => {
      const isTarget = btn.getAttribute('data-view') === viewName;
      btn.classList.toggle('active', isTarget);
      btn.setAttribute('aria-selected', isTarget ? 'true' : 'false');
    });

    // Update panes
    document.querySelectorAll('.calendar-view-pane').forEach(pane => {
      pane.classList.remove('active');
    });
    const targetPane = document.getElementById(`pane-${viewName}`);
    if (targetPane) targetPane.classList.add('active');

    updatePeriodDisplay();

    // Render corresponding pane
    if (viewName === 'week') {
      renderWeekView();
      scrollToCurrentTime();
    } else if (viewName === 'day') {
      renderDayView();
      scrollToCurrentTime();
    } else if (viewName === 'month') renderMonthView();
    else if (viewName === 'agenda') renderAgendaView();
    else if (viewName === 'table') renderTableView();
  }

  /**
   * Navigation: Prev, Next, Today
   */
  function navigatePeriod(direction) {
    if (currentView === 'week') {
      currentBaseDate.setDate(currentBaseDate.getDate() + (direction * 7));
    } else if (currentView === 'day') {
      currentBaseDate.setDate(currentBaseDate.getDate() + direction);
    } else if (currentView === 'month' || currentView === 'agenda' || currentView === 'table') {
      currentBaseDate.setMonth(currentBaseDate.getMonth() + direction);
    }
    updatePeriodDisplay();
    switchView(currentView);
  }

  function goToday() {
    currentBaseDate = new Date();
    updatePeriodDisplay();
    switchView(currentView);
    scrollToCurrentTime();
  }

  /**
   * Helper functions for Event Details Side Drawer
   */
  function updateRsvpUi(status) {
    const rsvpLabel = document.getElementById('drawer-rsvp-label');
    const rsvpBtn = document.getElementById('drawer-rsvp-btn');
    if (!rsvpLabel || !rsvpBtn) return;

    rsvpLabel.textContent = status;
    rsvpBtn.className = 'rsvp-pill-btn';
    if (status === 'Tentative') {
      rsvpBtn.classList.add('tentative');
    } else if (status === 'Declined') {
      rsvpBtn.classList.add('declined');
    }
  }

  function renderAgendaItems(items = []) {
    const list = document.getElementById('drawer-agenda-list');
    if (!list) return;
    list.innerHTML = items.map((item, idx) => `
      <div class="agenda-item-row">
        <span class="agenda-num">${String(idx + 1).padStart(2, '0')}</span>
        <span class="agenda-text">${escapeHtml(item)}</span>
      </div>
    `).join('');
  }

  function renderFollowupItems(tasks = []) {
    const list = document.getElementById('drawer-followups-list');
    if (!list) return;
    list.innerHTML = tasks.map(t => `
      <div class="followup-task-row ${t.completed ? 'is-completed' : ''}" data-task-id="${t.id || ''}">
        <div class="followup-left">
          <span class="followup-dot-icon"></span>
          <span class="followup-title">${escapeHtml(t.title)}</span>
        </div>
        <div class="followup-right">
          <span class="followup-meta">${escapeHtml(t.assignee || 'Assigned')} · ${escapeHtml(t.due || 'Soon')}</span>
          <span class="followup-arrow">→</span>
        </div>
      </div>
    `).join('');

    // Attach task toggle listeners
    list.querySelectorAll('.followup-task-row').forEach(row => {
      row.addEventListener('click', () => {
        const taskId = row.getAttribute('data-task-id');
        if (selectedEvent && selectedEvent.followups) {
          const task = selectedEvent.followups.find(item => item.id === taskId);
          if (task) {
            task.completed = !task.completed;
            row.classList.toggle('is-completed', task.completed);
            saveEvents();
            showToast(task.completed ? `Completed: "${task.title}"` : `Reopened: "${task.title}"`);
          }
        }
      });
    });
  }

  /**
   * Event Details Side Drawer (Matching Brick reference screenshot)
   * For real server events (UUID ids), navigate to the meeting detail page.
   * For locally-created/temp events, fall back to the sidebar drawer.
   */
  function openEventDetails(evt) {
    if (!evt) return;
    evt = normalizeEvent(evt);
    selectedEvent = evt;

    // If the event belongs to a structured Meeting, open the full Meeting Detail workflow;
    // otherwise open the standard CalendarEvent meeting detail page.
    const UUID_REGEX = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
    if (evt.meetingId && UUID_REGEX.test(evt.meetingId)) {
      window.location.href = `/pages/calendar/meetings/meeting-details.html?meetingId=${encodeURIComponent(evt.meetingId)}`;
      return;
    }
    if (evt.id && UUID_REGEX.test(evt.id)) {
      window.location.href = `/pages/calendar/meeting-detail/meeting-detail.html?eventId=${encodeURIComponent(evt.id)}`;
      return;
    }

    const drawer = document.getElementById('event-details-drawer');
    const backdrop = document.getElementById('event-drawer-backdrop');
    if (!drawer) return;

    // A. Header
    const breadcrumbEl = document.getElementById('drawer-breadcrumb');
    if (breadcrumbEl) breadcrumbEl.textContent = evt.breadcrumb;

    const titleEl = document.getElementById('drawer-event-title');
    if (titleEl) {
      let t = evt.title || 'Event';
      if (!t.endsWith('.')) t += '.';
      titleEl.textContent = t;
    }

    const catBadge = document.getElementById('drawer-badge-category');
    if (catBadge) {
      const isMissed = isMissedMeeting(evt);
      catBadge.textContent = isMissed
        ? `${(evt.category || 'MEETING').toUpperCase()} · MISSED`
        : (evt.category || 'MEETING').toUpperCase();
      catBadge.className = 'drawer-badge-pill theme-' + (isMissed ? 'red' : (evt.colorTheme || 'lavender'));
    }

    const projEl = document.getElementById('drawer-project-name');
    if (projEl) projEl.textContent = evt.project || 'General';

    // B. Date & Time Split Card
    const d = new Date(evt.date + 'T00:00:00');
    const dayNumEl = document.getElementById('drawer-day-num');
    if (dayNumEl) dayNumEl.textContent = d.getDate();

    const daySubEl = document.getElementById('drawer-day-sub');
    if (daySubEl) {
      const dayNames = ['SUN', 'MON', 'TUE', 'WED', 'THU', 'FRI', 'SAT'];
      const monthNames = ['JAN', 'FEB', 'MAR', 'APR', 'MAY', 'JUN', 'JUL', 'AUG', 'SEP', 'OCT', 'NOV', 'DEC'];
      daySubEl.textContent = `${dayNames[d.getDay()]} / ${monthNames[d.getMonth()]}`;
    }

    const timeRangeEl = document.getElementById('drawer-time-range');
    if (timeRangeEl) timeRangeEl.textContent = `${evt.startTime} — ${evt.endTime}`;

    const fullDateEl = document.getElementById('drawer-full-date');
    if (fullDateEl) {
      fullDateEl.textContent = `${d.getDate()} ${MONTH_NAMES[d.getMonth()]} ${d.getFullYear()} · IST`;
    }

    // C. Organiser & RSVP
    const orgNameEl = document.getElementById('drawer-organizer-name');
    if (orgNameEl) orgNameEl.textContent = evt.organizer ? (evt.organizer.name || evt.organizer) : (currentUser ? currentUser.name : 'Organizer');

    updateRsvpUi(evt.rsvp || 'Accepted');

    // D. Attendees Card
    const countEl = document.getElementById('drawer-attendees-count');
    const count = evt.attendeesList ? evt.attendeesList.length : (evt.attendees ? evt.attendees.length : 4);
    if (countEl) countEl.textContent = `${String(count).padStart(2, '0')} INVITED`;

    const avatarsContainer = document.getElementById('drawer-attendees-avatars');
    if (avatarsContainer && evt.attendeesList) {
      avatarsContainer.innerHTML = evt.attendeesList.map(a => `
        <div class="attendee-avatar ${a.theme || 'avatar-pk'}" title="${escapeHtml(a.name)} (${escapeHtml(a.status || 'Accepted')})">${escapeHtml(a.initials)}</div>
      `).join('');
    }

    const meetingLinkEl = document.getElementById('drawer-meeting-link');
    if (meetingLinkEl) {
      const url = evt.meetingUrl || '';
      meetingLinkEl.textContent = url || 'No meeting link set';
      meetingLinkEl.href = url || '#';
    }

    // E. Agenda Card (Lavender)
    renderAgendaItems(evt.agenda);

    // F. Notes Card (Neutral)
    const notesTsEl = document.getElementById('drawer-notes-timestamp');
    if (notesTsEl) notesTsEl.textContent = evt.notesTimestamp || 'Saved 5 min ago';

    const notesTextEl = document.getElementById('drawer-notes-text');
    if (notesTextEl) notesTextEl.textContent = evt.notes;

    // G. Decisions Card (Sage)
    const decTitleEl = document.getElementById('drawer-decision-title');
    if (decTitleEl) decTitleEl.textContent = evt.decision ? evt.decision.title : 'Proceed with the revised homepage layout.';

    const decSubEl = document.getElementById('drawer-decision-sub');
    if (decSubEl) decSubEl.textContent = evt.decision ? evt.decision.status : 'Approved internally · Client confirmation pending';

    // H. Follow-up Work Card (Blue)
    renderFollowupItems(evt.followups);

    // Open Drawer & Backdrop
    drawer.classList.add('is-open');
    if (backdrop) backdrop.classList.add('show');
  }

  function closeEventDetails() {
    closeEventDrawer();
  }

  function closeEventDrawer() {
    const drawer = document.getElementById('event-details-drawer');
    const backdrop = document.getElementById('event-drawer-backdrop');
    if (drawer) drawer.classList.remove('is-open');
    if (backdrop) backdrop.classList.remove('show');
    const rsvpMenu = document.getElementById('drawer-rsvp-menu');
    if (rsvpMenu) rsvpMenu.classList.remove('show');
  }

  async function initModalPeopleSelector() {
    const descInput = document.getElementById('form-event-desc');
    const chipsEl = document.getElementById('form-event-desc-mentions');
    if (descInput && chipsEl && !modalMentionCtrl && window.EmployeeMention) {
      modalMentionCtrl = window.EmployeeMention.attach(descInput, chipsEl);
    } else if (modalMentionCtrl) {
      modalMentionCtrl.clear();
    }

    const host = document.getElementById('form-event-attendee-selector');
    if (!host || !window.AttendeeSelector) return;

    if (!modalInviteOptionsCache && window.MeetingApi) {
      host.innerHTML = '<div class="muted-hint" style="padding:8px 0;">Loading employees, teams, and departments...</div>';
      try {
        modalInviteOptionsCache = await window.MeetingApi.getInviteOptions();
      } catch (_) {
        modalInviteOptionsCache = { employees: [], teams: [], departments: [] };
      }
    }
    const opts = modalInviteOptionsCache || { employees: [], teams: [], departments: [] };
    modalAttendeeSelector = window.AttendeeSelector.create(host, opts.employees || [], {
      excludeUserId: currentUser && currentUser.id ? currentUser.id : null,
      teams: opts.teams || [],
      departments: opts.departments || []
    });
  }

  /**
   * Modals: Create / Edit Event
   */
  function openCreateModal(defaults = {}) {
    const modal = document.getElementById('event-create-modal');
    if (!modal) return;

    const idInput = document.getElementById('form-event-id');
    const titleInput = document.getElementById('form-event-title');
    const dateInput = document.getElementById('form-event-date');
    const startInput = document.getElementById('form-start-time');
    const endInput = document.getElementById('form-end-time');
    const projectSelect = document.getElementById('form-event-project');
    const categorySelect = document.getElementById('form-event-category');
    const calendarSelect = document.getElementById('form-event-calendar');
    const descInput = document.getElementById('form-event-desc');
    const modalTitle = document.getElementById('create-modal-title');

    if (defaults.isEdit && selectedEvent) {
      modalTitle.textContent = 'Edit Event';
      idInput.value = selectedEvent.id;
      titleInput.value = selectedEvent.title;
      dateInput.value = selectedEvent.date;
      startInput.value = selectedEvent.startTime;
      endInput.value = selectedEvent.endTime;
      projectSelect.value = selectedEvent.project || 'General Work';
      categorySelect.value = selectedEvent.category || 'meeting';
      calendarSelect.value = selectedEvent.calendar || 'brick';
      descInput.value = selectedEvent.desc || '';
    } else {
      modalTitle.textContent = 'Create New Event';
      idInput.value = '';
      titleInput.value = defaults.title || '';
      dateInput.value = defaults.date || formatDateKey(currentBaseDate);
      startInput.value = defaults.startTime || '10:00';
      endInput.value = defaults.endTime || '11:00';
      projectSelect.value = 'General Work';
      categorySelect.value = 'meeting';
      calendarSelect.value = 'brick';
      descInput.value = '';
    }

    const fullMeetingLink = document.getElementById('form-open-full-meeting-link');
    if (fullMeetingLink) {
      const targetDate = (defaults.date || formatDateKey(currentBaseDate));
      const targetStart = (defaults.startTime || '10:00');
      fullMeetingLink.href = `/pages/calendar/meetings/meeting-create.html?date=${encodeURIComponent(targetDate)}&startTime=${encodeURIComponent(targetStart)}`;
    }

    const attGroup = document.getElementById('form-event-attendees-group');
    if (attGroup) {
      attGroup.style.display = (defaults.isEdit && selectedEvent) ? 'none' : 'block';
    }
    if (!(defaults.isEdit && selectedEvent)) {
      initModalPeopleSelector();
    }

    modal.classList.add('show');
    titleInput.focus();
  }

  function closeCreateModal() {
    const modal = document.getElementById('event-create-modal');
    if (modal) modal.classList.remove('show');
  }

  async function saveEventForm(e) {
    e.preventDefault();
    const id = document.getElementById('form-event-id').value;
    const title = document.getElementById('form-event-title').value.trim();
    const date = document.getElementById('form-event-date').value;
    const startTime = document.getElementById('form-start-time').value;
    const endTime = document.getElementById('form-end-time').value;
    const project = document.getElementById('form-event-project').value;
    const category = document.getElementById('form-event-category').value;
    const calendar = document.getElementById('form-event-calendar').value;
    const desc = document.getElementById('form-event-desc').value.trim();

    if (!title || !date || !startTime || !endTime) {
      showToast('Please fill in title, date, start time, and end time.');
      return;
    }

    // Minutes calculation
    const startMins = parseInt(startTime.split(':')[0]) * 60 + parseInt(startTime.split(':')[1]);
    const endMins = parseInt(endTime.split(':')[0]) * 60 + parseInt(endTime.split(':')[1]);

    // Theme & Icon matching
    const categoryThemes = {
      meeting: { theme: 'lavender', icon: 'team' },
      focus: { theme: 'blue', icon: 'document' },
      task: { theme: 'cream', icon: 'check' },
      review: { theme: 'peach', icon: 'team' },
      milestone: { theme: 'lime', icon: 'box' }
    };
    const { theme, icon } = categoryThemes[category] || { theme: 'blue', icon: 'team' };

    const eventDate = new Date(date + 'T00:00:00');
    const dayOfWeek = (eventDate.getDay() + 6) % 7; // Monday = 0

    if (id) {
      // Edit existing
      const idx = events.findIndex(item => String(item.id) === String(id));
      if (idx !== -1) {
        events[idx] = {
          ...events[idx],
          title,
          date,
          dayOfWeek,
          startTime,
          endTime,
          startMinutes: startMins,
          endMinutes: endMins,
          project,
          sub: project,
          category,
          colorTheme: theme,
          calendar,
          icon,
          desc
        };
        await persistEventToBackend(events[idx], true);
        showToast(`Event "${title}" updated`);
      }
    } else {
      // Create new: if employees/teams/departments are selected (or it's a meeting with invitees),
      // use the full Meeting API so formal invitations, Inbox Needs Action cards, and mentions fire cleanly.
      const hasGroupOrPeopleSelection = modalAttendeeSelector && modalAttendeeSelector.hasAnySelection();
      if (hasGroupOrPeopleSelection && window.MeetingApi) {
        if (endTime <= startTime) {
          showToast('End time must be after start time.');
          return;
        }
        try {
          const requiredAttendeeIds = modalAttendeeSelector.getRequiredIds();
          const optionalAttendeeIds = modalAttendeeSelector.getOptionalIds();
          const requiredTeamIds = modalAttendeeSelector.getRequiredTeamIds();
          const optionalTeamIds = modalAttendeeSelector.getOptionalTeamIds();
          const requiredDepartmentIds = modalAttendeeSelector.getRequiredDepartmentIds();
          const optionalDepartmentIds = modalAttendeeSelector.getOptionalDepartmentIds();
          const hasReq = modalAttendeeSelector.hasRequiredSelection();

          const createdMeeting = await window.MeetingApi.createMeeting({
            title,
            description: desc,
            descriptionMentions: modalMentionCtrl ? modalMentionCtrl.getMentions() : [],
            meetingType: category === 'review' ? 'DESIGN_REVIEW' : (category === 'focus' ? 'PERSONAL' : 'TEAM_SYNC'),
            meetingDate: date,
            startTime,
            endTime,
            timezone: (Intl && Intl.DateTimeFormat ? Intl.DateTimeFormat().resolvedOptions().timeZone : 'Asia/Kolkata') || 'Asia/Kolkata',
            requiredAttendeeIds,
            optionalAttendeeIds,
            requiredTeamIds,
            optionalTeamIds,
            requiredDepartmentIds,
            optionalDepartmentIds,
            personal: !hasReq
          });
          showToast(`Meeting "${createdMeeting.title}" created & invitations sent!`);
          closeCreateModal();
          closeEventDetails();
          await loadEvents();
          return;
        } catch (err) {
          showToast(err.message || 'Could not create meeting with invitations.');
          return;
        }
      }

      // Create standalone calendar event (no attendees selected)
      const newEvt = {
        id: 'evt-custom-' + Date.now(),
        title,
        date,
        dayOfWeek,
        startTime,
        endTime,
        startMinutes: startMins,
        endMinutes: endMins,
        project,
        sub: project,
        category,
        colorTheme: theme,
        calendar,
        icon,
        location: '',
        attendees: (currentUser && currentUser.fullName) ? [currentUser.fullName] : [],
        desc
      };
      events.push(newEvt);
      await persistEventToBackend(newEvt, false);
      showToast(`Event "${title}" scheduled!`);
    }

    saveEvents();
    closeCreateModal();
    closeEventDetails();
    switchView(currentView);
  }

  function deleteSelectedEvent() {
    if (!selectedEvent) return;
    if (confirm(`Are you sure you want to delete "${selectedEvent.title}"?`)) {
      const targetId = selectedEvent.id;
      events = events.filter(e => String(e.id) !== String(targetId));
      deleteEventFromBackend(targetId);
      saveEvents();
      showToast(`Deleted "${selectedEvent.title}"`);
      closeEventDetails();
      switchView(currentView);
    }
  }

  /**
   * Modals: Team Availability Matrix
   */
  async function openTeamAvailabilityModal() {
    const isPersonal = String(document.documentElement.dataset.accountType || window.Auth?.getCurrentUser?.()?.accountType || '').toUpperCase() === 'PERSONAL';
    if (isPersonal) return;
    const modal = document.getElementById('team-avail-modal');
    if (!modal) return;

    try {
      const resp = await fetch('/api/calendar/availability', { credentials: 'include' });
      if (resp.ok) {
        const latest = await resp.json();
        if (Array.isArray(latest)) {
          teamAvailability = latest;
          renderTeamAvailability(latest);
        }
      }
    } catch (_) {}

    renderTeamMatrix();
    modal.classList.add('show');
  }

  function closeTeamAvailabilityModal() {
    const modal = document.getElementById('team-avail-modal');
    if (modal) modal.classList.remove('show');
  }

  function renderTeamMatrix() {
    const matrix = document.getElementById('team-schedule-matrix');
    const label = document.getElementById('avail-current-day-label');
    if (!matrix || !label) return;

    const d = new Date(currentBaseDate);
    const dayName = ['Sunday', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday'][d.getDay()];
    label.textContent = `${dayName}, ${d.getDate()} ${MONTH_NAMES[d.getMonth()]} ${d.getFullYear()}`;

    // Sample availability slots
    const slots = [
      { time: '09:00 - 10:00', pk: 'busy', ar: 'free', sk: 'free', mj: 'busy' },
      { time: '10:00 - 11:00', pk: 'free', ar: 'free', sk: 'free', mj: 'free', allFree: true },
      { time: '11:00 - 12:00', pk: 'busy', ar: 'busy', sk: 'free', mj: 'busy' },
      { time: '13:00 - 14:00', pk: 'free', ar: 'busy', sk: 'free', mj: 'free' },
      { time: '14:00 - 15:00', pk: 'free', ar: 'free', sk: 'free', mj: 'free', allFree: true },
      { time: '15:00 - 16:00', pk: 'free', ar: 'free', sk: 'free', mj: 'free', allFree: true },
      { time: '16:00 - 17:00', pk: 'busy', ar: 'free', sk: 'busy', mj: 'free' }
    ];

    matrix.innerHTML = `
      <div style="display: grid; grid-template-columns: 80px repeat(4, 1fr); padding: 0.2rem 0.6rem; font-size: 0.6875rem; font-weight: 800; color: #888;">
        <div>TIME</div>
        <div style="text-align: center;">PK</div>
        <div style="text-align: center;">AR</div>
        <div style="text-align: center;">SK</div>
        <div style="text-align: center;">MJ</div>
      </div>
      ${slots.map((s, idx) => `
        <div class="matrix-time-slot ${s.allFree ? 'all-free' : ''} ${idx === 1 ? 'selected' : ''}" data-slot-time="${s.time.split(' - ')[0]}">
          <span class="slot-time-text">${s.time}</span>
          <span class="slot-member-status ${s.pk}">${s.pk === 'free' ? 'Free' : 'Busy'}</span>
          <span class="slot-member-status ${s.ar}">${s.ar === 'free' ? 'Free' : 'Busy'}</span>
          <span class="slot-member-status ${s.sk}">${s.sk === 'free' ? 'Free' : 'Busy'}</span>
          <span class="slot-member-status ${s.mj}">${s.mj === 'free' ? 'Free' : 'Busy'}</span>
        </div>
      `).join('')}
    `;

    matrix.querySelectorAll('.matrix-time-slot').forEach(row => {
      row.addEventListener('click', () => {
        matrix.querySelectorAll('.matrix-time-slot').forEach(r => r.classList.remove('selected'));
        row.classList.add('selected');
      });
    });
  }

  /**
   * Modals: Connect Calendar & Manage Calendars / Sync Settings
   */
  let currentGoogleAppConfig = null;
  let googleQuickLinks = [];
  let activeGoogleQuickFilter = 'ALL';

  function escapeQuickHtml(str) {
    return String(str || '')
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  function buildClientGoogleCalendarUrl(evt) {
    if (!evt) return null;
    if (evt.googleCalendarUrl) return evt.googleCalendarUrl;
    const base = 'https://calendar.google.com/calendar/render?action=TEMPLATE';
    const params = new URLSearchParams();
    params.set('action', 'TEMPLATE');
    if (evt.title) params.set('text', evt.title);
    const cleanDate = (evt.date || '').replace(/-/g, '');
    if (cleanDate) {
      if (evt.allDay) {
        const d = new Date(`${evt.date}T00:00:00`);
        d.setDate(d.getDate() + 1);
        const endIso = d.toISOString().slice(0, 10).replace(/-/g, '');
        params.set('dates', `${cleanDate}/${endIso}`);
      } else {
        const st = ((evt.startTime || '09:00').replace(':', '') + '00').slice(0, 6);
        const et = ((evt.endTime || '10:00').replace(':', '') + '00').slice(0, 6);
        params.set('dates', `${cleanDate}T${st}/${cleanDate}T${et}`);
        try {
          const tz = Intl.DateTimeFormat().resolvedOptions().timeZone;
          if (tz) params.set('ctz', tz);
        } catch (_) {}
      }
    }
    const details = evt.desc || evt.notes || '';
    if (details) params.set('details', details);
    const loc = evt.location || evt.meetingUrl || '';
    if (loc) params.set('location', loc);
    return `${base.split('?')[0]}?${params.toString()}`;
  }

  async function loadGoogleQuickLinks() {
    const section = document.getElementById('gcal-quick-fill-section');
    const listEl = document.getElementById('gcal-quick-links-list');
    if (!listEl) return;
    if (section) section.style.display = 'flex';
    listEl.innerHTML = '<div class="gcal-quick-empty">Loading BRICK schedule items...</div>';

    let tz = '';
    try {
      tz = Intl.DateTimeFormat().resolvedOptions().timeZone || '';
    } catch (_) {}
    const qs = new URLSearchParams();
    if (tz) qs.set('tz', tz);
    qs.set('type', 'ALL');

    try {
      const resp = await fetch(`/api/calendar/google/quick-links?${qs.toString()}`, { credentials: 'same-origin' });
      if (resp.status === 401) {
        if (section) section.style.display = 'flex';
        googleQuickLinks = (Array.isArray(events) ? events : [])
          .filter(evt => !evt.externalEvent && evt.date)
          .map(evt => ({
            entityType: (evt.category || '').toLowerCase().includes('personal')
              ? 'PERSONAL_EVENT'
              : ((evt.category || '').toLowerCase().includes('team') ? 'TEAM_EVENT' : 'MEETING'),
            entityId: evt.id,
            title: evt.title || 'Scheduled Event',
            dateLabel: evt.date,
            timeLabel: evt.allDay ? 'All day' : `${evt.startTime || '09:00'} – ${evt.endTime || '10:00'}`,
            allDay: Boolean(evt.allDay),
            subtitle: evt.project || 'Calendar Event',
            googleCalendarUrl: buildClientGoogleCalendarUrl(evt)
          }))
          .filter(item => Boolean(item.googleCalendarUrl));
        renderGoogleQuickLinks();
        return;
      }
      if (!resp.ok) {
        throw new Error('Unable to load BRICK schedule links');
      }
      googleQuickLinks = await resp.json();
      renderGoogleQuickLinks();
    } catch (err) {
      listEl.innerHTML = `<div class="gcal-quick-empty">${escapeQuickHtml(err.message || 'Could not load schedule items.')}</div>`;
    }
  }

  function formatQuickEntityLabel(entityType) {
    switch ((entityType || '').toUpperCase()) {
      case 'PROJECT': return 'Project';
      case 'TASK': return 'Task';
      case 'MILESTONE': return 'Milestone';
      case 'LEAVE': return 'Leave';
      case 'TEAM_EVENT': return 'Team';
      case 'PERSONAL_EVENT': return 'Personal';
      case 'DEPARTMENT_EVENT': return 'Department';
      default: return 'Meeting';
    }
  }

  function renderGoogleQuickLinks() {
    const listEl = document.getElementById('gcal-quick-links-list');
    if (!listEl) return;

    const filtered = googleQuickLinks.filter(item => {
      if (activeGoogleQuickFilter === 'ALL') return true;
      const t = (item.entityType || '').toUpperCase();
      if (activeGoogleQuickFilter === 'MEETING') {
        return t === 'MEETING' || t === 'TEAM_EVENT' || t === 'PERSONAL_EVENT' || t === 'DEPARTMENT_EVENT';
      }
      return t === activeGoogleQuickFilter;
    });

    if (filtered.length === 0) {
      listEl.innerHTML = '<div class="gcal-quick-empty">No scheduled BRICK items found for this filter.</div>';
      return;
    }

    listEl.innerHTML = filtered.map(item => `
      <div class="gcal-quick-row">
        <div class="gcal-quick-main">
          <div class="gcal-quick-title-row">
            <span class="gcal-type-pill">${escapeQuickHtml(formatQuickEntityLabel(item.entityType))}</span>
            <span class="gcal-quick-title" title="${escapeQuickHtml(item.title)}">${escapeQuickHtml(item.title)}</span>
          </div>
          <span class="gcal-quick-meta">${escapeQuickHtml(item.dateLabel)} · ${escapeQuickHtml(item.timeLabel || 'All day')}${item.subtitle ? ` · ${escapeQuickHtml(item.subtitle)}` : ''}</span>
        </div>
        <a class="gcal-quick-open-link" href="${escapeQuickHtml(item.googleCalendarUrl)}" target="_blank" rel="noopener noreferrer">Open &amp; Fill in Google ↗</a>
      </div>
    `).join('');
  }

  async function openConnectCalendarModal() {
    const modal = document.getElementById('connect-calendar-modal');
    const alertEl = document.getElementById('gcal-connect-alert');
    const feedbackEl = document.getElementById('gcal-config-feedback');
    if (alertEl) {
      alertEl.style.display = 'none';
      alertEl.textContent = '';
    }
    if (feedbackEl) {
      feedbackEl.style.display = 'none';
      feedbackEl.textContent = '';
      feedbackEl.classList.remove('gcal-setup-feedback--error');
    }
    if (modal) modal.classList.add('show');
    await Promise.all([loadGoogleAppConfigStatus(), loadGoogleQuickLinks()]);
  }

  function closeConnectCalendarModal() {
    const modal = document.getElementById('connect-calendar-modal');
    if (modal) modal.classList.remove('show');
  }

  function renderInlineAuthAlert(alertEl) {
    if (!alertEl) return;
    const redirectTarget = encodeURIComponent(window.location.pathname + window.location.search);
    alertEl.innerHTML = `
      <div class="gcal-inline-auth-wrap">
        <div class="gcal-inline-auth-top">
          <span>Your BRICK session is not signed in or has expired. Sign in here to load workspace OAuth sync (or use the quick-fill list below right away):</span>
          <a href="/pages/login-register/login/login.html?redirect=${redirectTarget}" style="font-weight:700; text-decoration:underline; color:inherit;">Open Login Page →</a>
        </div>
        <form class="gcal-inline-auth-form" id="gcal-inline-login-form">
          <input type="email" id="gcal-inline-email" placeholder="Work email" required autocomplete="username">
          <input type="password" id="gcal-inline-password" placeholder="Password" required autocomplete="current-password">
          <button type="submit" class="btn-gcal-mini btn-gcal-mini--primary" id="btn-gcal-inline-signin">Sign in &amp; Continue</button>
        </form>
        <div class="gcal-inline-auth-error" id="gcal-inline-auth-error" style="display: none;"></div>
      </div>
    `;
    alertEl.style.display = 'block';

    const form = document.getElementById('gcal-inline-login-form');
    if (form) {
      form.addEventListener('submit', async (e) => {
        e.preventDefault();
        const email = document.getElementById('gcal-inline-email')?.value?.trim() || '';
        const password = document.getElementById('gcal-inline-password')?.value || '';
        const submitBtn = document.getElementById('btn-gcal-inline-signin');
        const errEl = document.getElementById('gcal-inline-auth-error');
        if (errEl) {
          errEl.style.display = 'none';
          errEl.textContent = '';
        }
        if (submitBtn) {
          submitBtn.disabled = true;
          submitBtn.textContent = 'Signing in...';
        }
        try {
          const loginResp = await fetch('/api/auth/login', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            credentials: 'same-origin',
            body: JSON.stringify({ email, password })
          });
          const payload = await loginResp.json().catch(() => ({}));
          if (!loginResp.ok) {
            throw new Error(payload.message || 'Invalid email or password.');
          }
          showToast('Signed in to BRICK');
          if (window.Navbar && typeof window.Navbar.init === 'function') {
            fetch('/api/auth/me', { credentials: 'same-origin' })
              .then(r => (r.ok ? r.json() : null))
              .then(u => {
                const prof = u?.data ?? u;
                if (prof && typeof window.Navbar.updateUserProfile === 'function') {
                  window.Navbar.updateUserProfile(prof);
                }
              })
              .catch(() => {});
          }
          alertEl.style.display = 'none';
          await Promise.all([loadGoogleAppConfigStatus(), loadGoogleQuickLinks()]);
        } catch (err) {
          if (errEl) {
            errEl.textContent = err.message || 'Sign in failed.';
            errEl.style.display = 'block';
          }
        } finally {
          if (submitBtn) {
            submitBtn.disabled = false;
            submitBtn.textContent = 'Sign in & Continue';
          }
        }
      });
    }
  }

  async function loadGoogleAppConfigStatus(preservePanelOpen = false) {
    const statusBar = document.getElementById('gcal-oauth-status-bar');
    const statusDot = document.getElementById('gcal-status-dot');
    const statusText = document.getElementById('gcal-status-text');
    const toggleBtn = document.getElementById('btn-toggle-gcal-config');
    const configPanel = document.getElementById('gcal-admin-config-panel');
    const actionsRow = document.getElementById('gcal-connect-actions-row');
    const alertEl = document.getElementById('gcal-connect-alert');
    const clearBtn = document.getElementById('btn-clear-gcal-config');

    if (statusBar) statusBar.style.display = 'flex';
    if (statusText) statusText.textContent = 'Checking Google OAuth configuration...';

    try {
      const resp = await fetch('/api/calendar/google/app-config', { credentials: 'same-origin' });
      if (resp.status === 401) {
        if (statusBar) statusBar.style.display = 'none';
        if (configPanel) configPanel.style.display = 'none';
        if (actionsRow) actionsRow.style.display = 'none';
        renderInlineAuthAlert(alertEl);
        return;
      }
      const cfg = await resp.json().catch(() => ({}));
      if (!resp.ok) {
        throw new Error(cfg.message || 'Unable to check Google OAuth status.');
      }
      currentGoogleAppConfig = cfg;

      const redirectInput = document.getElementById('gcal-config-redirect-uri');
      const clientIdInput = document.getElementById('gcal-config-client-id');
      const secretInput = document.getElementById('gcal-config-client-secret');

      if (redirectInput) {
        redirectInput.value = cfg.redirectUri || cfg.defaultRedirectUri || `${window.location.origin}/api/calendar/google/callback`;
      }
      if (clientIdInput && cfg.clientId) {
        clientIdInput.value = cfg.clientId;
      } else if (clientIdInput && !cfg.configured) {
        clientIdInput.value = '';
      }
      if (secretInput) {
        secretInput.value = '';
        secretInput.placeholder = cfg.hasClientSecret && cfg.maskedClientSecret
          ? `Leave blank to keep existing (${cfg.maskedClientSecret})`
          : 'GOCSPX-...';
      }

      if (clearBtn) {
        clearBtn.style.display = (cfg.canManage && cfg.source === 'ORGANIZATION_DB') ? 'inline-flex' : 'none';
      }

      if (cfg.configured) {
        if (statusDot) {
          statusDot.classList.remove('gcal-status-dot--missing');
          statusDot.classList.add('gcal-status-dot--ready');
        }
        if (statusText) {
          const sourceLabel = cfg.source === 'ORGANIZATION_DB' ? 'configured for workspace' : 'configured on server';
          statusText.textContent = `Google OAuth ready (${sourceLabel}).`;
        }
        if (toggleBtn) {
          toggleBtn.style.display = cfg.canManage ? 'inline' : 'none';
          const showPanel = preservePanelOpen && cfg.canManage;
          if (configPanel) configPanel.style.display = showPanel ? 'flex' : 'none';
          toggleBtn.textContent = showPanel ? 'Hide OAuth setup' : 'Edit OAuth credentials';
        }
        if (actionsRow) actionsRow.style.display = 'flex';
        if (alertEl) alertEl.style.display = 'none';
      } else {
        if (statusDot) {
          statusDot.classList.remove('gcal-status-dot--ready');
          statusDot.classList.add('gcal-status-dot--missing');
        }
        if (statusText) {
          statusText.textContent = 'Google OAuth app credentials required before connecting.';
        }
        if (cfg.canManage) {
          if (toggleBtn) {
            toggleBtn.style.display = 'inline';
            toggleBtn.textContent = 'Hide OAuth setup';
          }
          if (configPanel) configPanel.style.display = 'flex';
          if (actionsRow) actionsRow.style.display = 'none';
          if (alertEl) alertEl.style.display = 'none';
        } else {
          if (toggleBtn) toggleBtn.style.display = 'none';
          if (configPanel) configPanel.style.display = 'none';
          if (actionsRow) actionsRow.style.display = 'none';
          if (alertEl) {
            alertEl.textContent = 'Google OAuth credentials are not configured yet. Ask a Workspace Owner or Admin to configure them.';
            alertEl.style.display = 'block';
          }
        }
      }
    } catch (err) {
      if (statusBar) statusBar.style.display = 'none';
      if (alertEl) {
        alertEl.textContent = err.message || 'Unable to inspect Google OAuth configuration.';
        alertEl.style.display = 'block';
      }
    }
  }

  async function saveGoogleAppConfig(connectImmediately = false) {
    const clientId = document.getElementById('gcal-config-client-id')?.value?.trim() || '';
    const clientSecret = document.getElementById('gcal-config-client-secret')?.value?.trim() || '';
    const redirectUri = document.getElementById('gcal-config-redirect-uri')?.value?.trim() || '';
    const feedbackEl = document.getElementById('gcal-config-feedback');
    const saveBtn = document.getElementById('btn-save-gcal-config');
    const saveConnectBtn = document.getElementById('btn-save-and-connect-gcal');

    const showFeedback = (msg, isError = false) => {
      if (!feedbackEl) return;
      feedbackEl.textContent = msg;
      feedbackEl.style.display = 'block';
      feedbackEl.classList.toggle('gcal-setup-feedback--error', isError);
    };

    if (!clientId) {
      showFeedback('Please enter your Google OAuth Client ID.', true);
      return;
    }
    if (!clientSecret && !(currentGoogleAppConfig && currentGoogleAppConfig.source === 'ORGANIZATION_DB' && currentGoogleAppConfig.hasClientSecret)) {
      showFeedback('Please enter your Google OAuth Client Secret.', true);
      return;
    }

    if (saveBtn) saveBtn.disabled = true;
    if (saveConnectBtn) saveConnectBtn.disabled = true;
    try {
      const resp = await fetch('/api/calendar/google/app-config', {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        credentials: 'same-origin',
        body: JSON.stringify({
          clientId,
          clientSecret: clientSecret || null,
          redirectUri: redirectUri || null
        })
      });
      const data = await resp.json().catch(() => ({}));
      if (!resp.ok) {
        throw new Error(data.message || 'Failed to save Google OAuth credentials.');
      }
      currentGoogleAppConfig = data;
      showToast('Google OAuth credentials saved');
      if (connectImmediately) {
        await startGoogleOAuthFlow();
        return;
      }
      await loadGoogleAppConfigStatus(true);
      showFeedback('Credentials encrypted and saved for this workspace.', false);
    } catch (err) {
      showFeedback(err.message || 'Could not save Google OAuth credentials.', true);
    } finally {
      if (saveBtn) saveBtn.disabled = false;
      if (saveConnectBtn) saveConnectBtn.disabled = false;
    }
  }

  async function clearGoogleAppConfig() {
    const feedbackEl = document.getElementById('gcal-config-feedback');
    try {
      const resp = await fetch('/api/calendar/google/app-config', {
        method: 'DELETE',
        credentials: 'same-origin'
      });
      const data = await resp.json().catch(() => ({}));
      if (!resp.ok) {
        throw new Error(data.message || 'Failed to remove workspace Google OAuth credentials.');
      }
      currentGoogleAppConfig = data;
      showToast('Workspace Google OAuth credentials cleared');
      await loadGoogleAppConfigStatus(false);
    } catch (err) {
      if (feedbackEl) {
        feedbackEl.textContent = err.message || 'Failed to clear credentials.';
        feedbackEl.style.display = 'block';
        feedbackEl.classList.add('gcal-setup-feedback--error');
      }
    }
  }

  async function startGoogleOAuthFlow() {
    const btn = document.getElementById('btn-start-google-oauth');
    const alertEl = document.getElementById('gcal-connect-alert');
    const includeRead = document.getElementById('gcal-scope-read')?.checked !== false;
    const includeWrite = document.getElementById('gcal-scope-write')?.checked !== false;
    const includeDelete = document.getElementById('gcal-scope-delete')?.checked === true;

    if (alertEl) {
      alertEl.style.display = 'none';
      alertEl.textContent = '';
    }
    if (btn) {
      btn.disabled = true;
      btn.textContent = 'Connecting...';
    }
    try {
      const qs = new URLSearchParams({
        includeRead: String(includeRead),
        includeWrite: String(includeWrite),
        includeDelete: String(includeDelete),
        redirectAfterConnect: '/pages/calendar/calendar-page/calendar.html'
      });
      const resp = await fetch(`/api/calendar/google/connect?${qs.toString()}`, { credentials: 'same-origin' });
      const data = await resp.json().catch(() => ({}));
      if (resp.status === 401) {
        renderInlineAuthAlert(alertEl);
        return;
      }
      if (!resp.ok) {
        throw new Error(data.message || 'Unable to start Google Calendar authorization.');
      }
      if (data.configured && data.authorizationUrl) {
        window.location.href = data.authorizationUrl;
        return;
      }
      if (alertEl) {
        alertEl.textContent = data.message || 'Google Calendar OAuth credentials are not configured on this server.';
        alertEl.style.display = 'block';
      }
    } catch (err) {
      if (alertEl) {
        alertEl.textContent = err.message || 'Failed to initiate Google Calendar connection.';
        alertEl.style.display = 'block';
      }
    } finally {
      if (btn) {
        btn.disabled = false;
        btn.textContent = 'Connect Google Calendar →';
      }
    }
  }

  async function openManageCalendarsModal() {
    const modal = document.getElementById('manage-calendars-modal');
    if (modal) modal.classList.add('show');
    await loadIntegrations();
    await populateManageCalendarsModal();
  }

  function closeManageCalendarsModal() {
    const modal = document.getElementById('manage-calendars-modal');
    if (modal) modal.classList.remove('show');
  }

  async function populateManageCalendarsModal() {
    const googleInt = findGoogleIntegration();
    const isConnected = googleInt && googleInt.connectionStatus === 'CONNECTED';

    const emailEl = document.getElementById('manage-google-email');
    const pillEl = document.getElementById('manage-google-status-pill');
    const connectBtn = document.getElementById('btn-manage-connect-google');
    const syncBtn = document.getElementById('btn-gcal-sync-now');
    const disconnectBtn = document.getElementById('btn-gcal-disconnect');
    const settingsSection = document.getElementById('gcal-settings-section');

    if (emailEl) {
      emailEl.textContent = isConnected
        ? `${googleInt.accountEmail || 'Google Account'} · Connected`
        : (googleInt && googleInt.lastError ? googleInt.lastError : 'Not connected · Click + to connect');
    }
    if (pillEl) {
      pillEl.textContent = isConnected ? 'Connected' : 'Not connected';
      pillEl.classList.toggle('connected', Boolean(isConnected));
    }
    if (connectBtn) connectBtn.style.display = isConnected ? 'none' : 'inline-flex';
    if (syncBtn) syncBtn.style.display = isConnected ? 'inline-flex' : 'none';
    if (disconnectBtn) disconnectBtn.style.display = isConnected ? 'inline-flex' : 'none';
    if (settingsSection) settingsSection.style.display = isConnected ? 'flex' : 'none';

    if (!isConnected) return;

    const lastSyncedEl = document.getElementById('gcal-last-synced-label');
    if (lastSyncedEl) lastSyncedEl.textContent = `Last synced: ${formatRelativeSyncTime(googleInt.lastSyncedAt)}`;

    try {
      const statusResp = await fetch('/api/calendar/google/sync/status', { credentials: 'same-origin' });
      if (statusResp.ok) {
        const st = await statusResp.json();
        const mappedEl = document.getElementById('gcal-mapped-count-label');
        if (mappedEl) mappedEl.textContent = `${st.totalMappedEvents || 0} synced items`;
      }
    } catch (_) {}

    const calListEl = document.getElementById('gcal-calendars-list');
    const calendars = Array.isArray(googleInt.calendars) ? googleInt.calendars : [];
    if (calListEl) {
      calListEl.innerHTML = calendars.length === 0
        ? '<span style="font-size:0.75rem; color:var(--dash-text-muted);">No calendars retrieved yet.</span>'
        : calendars.map(c => `
          <div class="gcal-calendar-row" data-ext-cal-id="${escapeHtml(c.externalCalendarId)}">
            <label class="gcal-calendar-left">
              <input type="checkbox" class="gcal-cal-select" ${c.selected ? 'checked' : ''}>
              <span class="gcal-color-dot" style="background:${escapeHtml(c.colorHex || '#3B82F6')};"></span>
              <span><strong>${escapeHtml(c.calendarName)}</strong>${c.primary ? ' · Primary' : ''}</span>
            </label>
            <label style="font-size:0.72rem; display:inline-flex; align-items:center; gap:0.3rem; cursor:pointer;">
              <input type="radio" name="gcal-publish-target" value="${escapeHtml(c.externalCalendarId)}" ${c.publishTarget ? 'checked' : ''}>
              <span>Publish target</span>
            </label>
          </div>
        `).join('');
    }

    const s = googleInt.settings || {};
    const setChecked = (id, val) => {
      const el = document.getElementById(id);
      if (el) el.checked = Boolean(val);
    };
    const dirEl = document.getElementById('gcal-sync-direction');
    if (dirEl) dirEl.value = s.syncDirection || 'PUSH';
    setChecked('sync-opt-projects', s.syncProjects !== false);
    setChecked('sync-opt-tasks', s.syncTasks !== false);
    setChecked('sync-opt-milestones', s.syncMilestones !== false);
    setChecked('sync-opt-meetings', s.syncMeetings !== false);
    setChecked('sync-opt-personal', s.syncPersonalEvents === true);
    setChecked('sync-opt-leave', s.syncLeave === true);
    setChecked('sync-opt-team', s.syncTeamEvents !== false);
    setChecked('sync-opt-minimal', s.minimalDescriptions !== false);
    setChecked('sync-opt-deletions', s.syncDeletions === true);
    setChecked('sync-opt-auto', s.autoSyncEnabled !== false);
  }

  async function saveGoogleSettingsAndCalendars() {
    const saveBtn = document.getElementById('btn-save-gcal-settings');
    if (saveBtn) {
      saveBtn.disabled = true;
      saveBtn.textContent = 'Saving...';
    }
    try {
      const calRows = Array.from(document.querySelectorAll('#gcal-calendars-list .gcal-calendar-row'));
      if (calRows.length > 0) {
        const selectedTarget = document.querySelector('input[name="gcal-publish-target"]:checked')?.value || null;
        const calendars = calRows.map(row => ({
          externalCalendarId: row.getAttribute('data-ext-cal-id'),
          selected: row.querySelector('.gcal-cal-select')?.checked === true,
          visible: row.querySelector('.gcal-cal-select')?.checked === true,
          syncEnabled: row.querySelector('.gcal-cal-select')?.checked === true
        }));
        await fetch('/api/calendar/google/calendars/select', {
          method: 'POST',
          headers: calCsrfHeaders({ 'Content-Type': 'application/json' }),
          credentials: 'same-origin',
          body: JSON.stringify({ calendars, publishCalendarId: selectedTarget })
        });
      }

      const payload = {
        syncDirection: document.getElementById('gcal-sync-direction')?.value || 'PUSH',
        syncProjects: document.getElementById('sync-opt-projects')?.checked === true,
        syncTasks: document.getElementById('sync-opt-tasks')?.checked === true,
        syncMilestones: document.getElementById('sync-opt-milestones')?.checked === true,
        syncMeetings: document.getElementById('sync-opt-meetings')?.checked === true,
        syncPersonalEvents: document.getElementById('sync-opt-personal')?.checked === true,
        syncLeave: document.getElementById('sync-opt-leave')?.checked === true,
        syncTeamEvents: document.getElementById('sync-opt-team')?.checked === true,
        minimalDescriptions: document.getElementById('sync-opt-minimal')?.checked === true,
        syncDeletions: document.getElementById('sync-opt-deletions')?.checked === true,
        autoSyncEnabled: document.getElementById('sync-opt-auto')?.checked === true
      };
      const resp = await fetch('/api/calendar/google/settings', {
        method: 'PUT',
        headers: calCsrfHeaders({ 'Content-Type': 'application/json' }),
        credentials: 'same-origin',
        body: JSON.stringify(payload)
      });
      if (!resp.ok) throw new Error('Failed to save synchronization preferences');
      showToast('Google Calendar synchronization settings saved');
      await loadIntegrations();
    } catch (err) {
      showToast(err.message || 'Could not save sync settings');
    } finally {
      if (saveBtn) {
        saveBtn.disabled = false;
        saveBtn.textContent = 'Save synchronization settings';
      }
    }
  }

  async function triggerManualGoogleSync() {
    const btn = document.getElementById('btn-gcal-sync-now');
    if (btn) {
      btn.disabled = true;
      btn.textContent = 'Syncing...';
    }
    try {
      const resp = await fetch('/api/calendar/google/sync', {
        method: 'POST',
        headers: calCsrfHeaders(),
        credentials: 'same-origin'
      });
      const data = await resp.json().catch(() => ({}));
      if (!resp.ok) throw new Error(data.message || 'Sync failed');
      showToast(`Google sync complete: ${data.createdCount || 0} created, ${data.updatedCount || 0} updated, ${data.importedCount || 0} imported`);
      await Promise.all([loadEvents(), loadIntegrations()]);
      await populateManageCalendarsModal();
    } catch (err) {
      showToast(err.message || 'Google Calendar sync failed');
    } finally {
      if (btn) {
        btn.disabled = false;
        btn.textContent = 'Sync now';
      }
    }
  }

  async function disconnectGoogleAccount() {
    if (!confirm('Disconnect your Google Calendar account? Existing Google events will be preserved.')) return;
    try {
      const resp = await fetch('/api/calendar/google/disconnect', {
        method: 'DELETE',
        headers: calCsrfHeaders(),
        credentials: 'same-origin'
      });
      if (!resp.ok) throw new Error('Failed to disconnect');
      showToast('Google Calendar disconnected');
      await Promise.all([loadEvents(), loadIntegrations()]);
      await populateManageCalendarsModal();
    } catch (err) {
      showToast(err.message || 'Could not disconnect Google Calendar');
    }
  }

  /**
   * Wire up event listeners
   */
  function bindEvents() {
    // 1. View Switcher Tabs
    document.querySelectorAll('.segmented-view-group .view-btn').forEach(btn => {
      btn.addEventListener('click', (e) => {
        e.preventDefault();
        const view = btn.getAttribute('data-view');
        switchView(view);
      });
    });

    // 2. Navigation Actions
    const prevBtn = document.getElementById('cal-prev-btn');
    if (prevBtn) prevBtn.addEventListener('click', () => navigatePeriod(-1));

    const nextBtn = document.getElementById('cal-next-btn');
    if (nextBtn) nextBtn.addEventListener('click', () => navigatePeriod(1));

    const todayBtn = document.getElementById('cal-today-btn');
    if (todayBtn) todayBtn.addEventListener('click', goToday);

    // Calendar checkbox & next-commitment handlers are attached in renderConnectedCalendars / renderNextCommitment

    // 5. Needs Scheduling Card Action
    const findTimeBtn = document.getElementById('btn-needs-scheduling-action');
    if (findTimeBtn) {
      findTimeBtn.addEventListener('click', () => {
        const schedTitle = document.getElementById('needs-scheduling-title')?.textContent?.trim();
        openCreateModal({
          startTime: '14:00',
          endTime: '15:00',
          title: (schedTitle && schedTitle !== '-') ? schedTitle : ''
        });
      });
    }

    // 6. Team Availability Card Action
    const teamAvailBtn = document.getElementById('btn-team-avail-action');
    if (teamAvailBtn) teamAvailBtn.addEventListener('click', openTeamAvailabilityModal);

    const btnScheduleSlot = document.getElementById('btn-schedule-slot');
    if (btnScheduleSlot) {
      btnScheduleSlot.addEventListener('click', () => {
        closeTeamAvailabilityModal();
        const selectedSlot = document.querySelector('.matrix-time-slot.selected');
        const time = selectedSlot ? selectedSlot.getAttribute('data-slot-time') : '10:00';
        openCreateModal({
          date: formatDateKey(currentBaseDate),
          startTime: time,
          title: 'Team sync (Shared availability)'
        });
      });
    }

    // 7. Connect Calendar (+) & Manage Calendars Buttons
    const manageCalBtn = document.getElementById('btn-manage-calendars');
    if (manageCalBtn) manageCalBtn.addEventListener('click', openManageCalendarsModal);

    const openSyncSettingsBtn = document.getElementById('btn-open-sync-settings');
    if (openSyncSettingsBtn) openSyncSettingsBtn.addEventListener('click', openManageCalendarsModal);

    const addCalBtn = document.getElementById('btn-add-calendar');
    if (addCalBtn) addCalBtn.addEventListener('click', openConnectCalendarModal);

    document.getElementById('btn-close-connect-cal')?.addEventListener('click', closeConnectCalendarModal);
    document.getElementById('btn-close-connect-footer')?.addEventListener('click', closeConnectCalendarModal);
    document.getElementById('btn-start-google-oauth')?.addEventListener('click', startGoogleOAuthFlow);
    document.getElementById('btn-toggle-gcal-config')?.addEventListener('click', () => {
      const panel = document.getElementById('gcal-admin-config-panel');
      const btn = document.getElementById('btn-toggle-gcal-config');
      if (!panel) return;
      const opening = panel.style.display === 'none';
      panel.style.display = opening ? 'flex' : 'none';
      if (btn) btn.textContent = opening ? 'Hide OAuth setup' : 'Edit OAuth credentials';
    });
    document.getElementById('btn-copy-gcal-redirect')?.addEventListener('click', async () => {
      const val = document.getElementById('gcal-config-redirect-uri')?.value?.trim();
      if (!val) return;
      try {
        await navigator.clipboard.writeText(val);
        showToast('Redirect URI copied to clipboard');
      } catch (_) {
        const input = document.getElementById('gcal-config-redirect-uri');
        if (input) {
          input.select();
          document.execCommand('copy');
          showToast('Redirect URI copied');
        }
      }
    });
    document.getElementById('btn-toggle-gcal-secret')?.addEventListener('click', () => {
      const input = document.getElementById('gcal-config-client-secret');
      const btn = document.getElementById('btn-toggle-gcal-secret');
      if (!input || !btn) return;
      const reveal = input.type === 'password';
      input.type = reveal ? 'text' : 'password';
      btn.textContent = reveal ? 'Hide' : 'Show';
    });
    document.getElementById('btn-save-gcal-config')?.addEventListener('click', () => saveGoogleAppConfig(false));
    document.getElementById('btn-save-and-connect-gcal')?.addEventListener('click', () => saveGoogleAppConfig(true));
    document.getElementById('btn-clear-gcal-config')?.addEventListener('click', clearGoogleAppConfig);
    document.querySelectorAll('#gcal-quick-filter-row .gcal-filter-chip').forEach(chip => {
      chip.addEventListener('click', () => {
        document.querySelectorAll('#gcal-quick-filter-row .gcal-filter-chip').forEach(c => c.classList.remove('active'));
        chip.classList.add('active');
        activeGoogleQuickFilter = chip.dataset.type || 'ALL';
        renderGoogleQuickLinks();
      });
    });
    document.getElementById('btn-manage-connect-google')?.addEventListener('click', () => {
      closeManageCalendarsModal();
      openConnectCalendarModal();
    });
    document.getElementById('btn-save-gcal-settings')?.addEventListener('click', saveGoogleSettingsAndCalendars);
    document.getElementById('btn-gcal-sync-now')?.addEventListener('click', triggerManualGoogleSync);
    document.getElementById('btn-gcal-disconnect')?.addEventListener('click', disconnectGoogleAccount);

    // 8. Event Details Side Drawer Actions
    const drawerCloseBtn = document.getElementById('drawer-btn-close');
    if (drawerCloseBtn) drawerCloseBtn.addEventListener('click', closeEventDrawer);

    const drawerBackdrop = document.getElementById('event-drawer-backdrop');
    if (drawerBackdrop) drawerBackdrop.addEventListener('click', closeEventDrawer);

    // RSVP dropdown toggle & selection
    const drawerRsvpBtn = document.getElementById('drawer-rsvp-btn');
    const drawerRsvpMenu = document.getElementById('drawer-rsvp-menu');
    if (drawerRsvpBtn && drawerRsvpMenu) {
      drawerRsvpBtn.addEventListener('click', (e) => {
        e.stopPropagation();
        drawerRsvpMenu.classList.toggle('show');
      });

      drawerRsvpMenu.querySelectorAll('.rsvp-option').forEach(opt => {
        opt.addEventListener('click', (e) => {
          e.stopPropagation();
          const status = opt.getAttribute('data-status');
          if (selectedEvent) {
            selectedEvent.rsvp = status;
            updateRsvpUi(status);
            saveEvents();
            showToast(`Response updated to: ${status}`);
          }
          drawerRsvpMenu.classList.remove('show');
        });
      });

      document.addEventListener('click', (e) => {
        if (!e.target.closest('.rsvp-dropdown-wrapper')) {
          drawerRsvpMenu.classList.remove('show');
        }
      });
    }

    // Drawer button: Open Meeting Workspace
    const drawerWorkspaceBtn = document.getElementById('drawer-btn-workspace');
    if (drawerWorkspaceBtn) {
      drawerWorkspaceBtn.addEventListener('click', () => {
        const UUID_REGEX = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
        if (selectedEvent && selectedEvent.id && UUID_REGEX.test(selectedEvent.id)) {
          window.location.href = `/pages/calendar/meeting-detail/meeting-detail.html?eventId=${encodeURIComponent(selectedEvent.id)}`;
          return;
        }
        showToast(`Opening meeting workspace for ${selectedEvent ? selectedEvent.title : 'event'}`);
      });
    }

    // Drawer button: Join Meeting
    const drawerJoinBtn = document.getElementById('drawer-btn-join');
    if (drawerJoinBtn) {
      drawerJoinBtn.addEventListener('click', () => {
        const url = (selectedEvent && selectedEvent.meetingUrl) ? selectedEvent.meetingUrl : '';
        if (url) {
          window.open(url, '_blank');
          showToast(`Joining meeting: ${url}`);
        } else {
          showToast('No meeting URL configured for this event.');
        }
      });
    }

    // Drawer button: Copy Meeting Link
    const drawerCopyBtn = document.getElementById('drawer-btn-copy-link');
    if (drawerCopyBtn) {
      drawerCopyBtn.addEventListener('click', () => {
        const text = (selectedEvent && selectedEvent.meetingUrl) || '';
        if (!text) {
          showToast('No meeting link to copy.');
          return;
        }
        if (navigator.clipboard) {
          navigator.clipboard.writeText(text).then(() => {
            showToast('Meeting link copied to clipboard!');
          }).catch(() => {
            showToast('Meeting link copied!');
          });
        } else {
          showToast('Meeting link copied!');
        }
      });
    }

    // Drawer button: View Responses
    const drawerResponsesBtn = document.getElementById('drawer-btn-view-responses');
    if (drawerResponsesBtn) {
      drawerResponsesBtn.addEventListener('click', () => {
        showToast('All 4 invited team members have Accepted.');
      });
    }

    // Drawer button: Edit Agenda
    const drawerEditAgendaBtn = document.getElementById('drawer-btn-edit-agenda');
    if (drawerEditAgendaBtn) {
      drawerEditAgendaBtn.addEventListener('click', async () => {
        if (!selectedEvent) return;
        const newItem = prompt('Add agenda topic:');
        if (newItem && newItem.trim()) {
          if (!selectedEvent.agenda) selectedEvent.agenda = [];
          selectedEvent.agenda.push(newItem.trim());
          renderAgendaItems(selectedEvent.agenda);
          try {
            const resp = await fetch(`/api/calendar/events/${encodeURIComponent(selectedEvent.id)}/agenda`, {
              method: 'PATCH',
              credentials: 'include',
              headers: window.Api?.csrfHeaders ? window.Api.csrfHeaders({ 'Content-Type': 'application/json' }) : { 'Content-Type': 'application/json' },
              body: JSON.stringify({ agenda: JSON.stringify(selectedEvent.agenda) })
            });
            if (!resp.ok) throw new Error('Could not save agenda');
            showToast('Agenda updated');
          } catch (err) {
            showToast(err.message || 'Could not save agenda');
          }
        }
      });
    }

    // Drawer button: Continue Notes
    const drawerContinueNotesBtn = document.getElementById('drawer-btn-continue-notes');
    if (drawerContinueNotesBtn) {
      drawerContinueNotesBtn.addEventListener('click', async () => {
        if (!selectedEvent) return;
        const addNotes = prompt('Add meeting notes:');
        if (addNotes && addNotes.trim()) {
          selectedEvent.notes = (selectedEvent.notes ? selectedEvent.notes + ' ' : '') + addNotes.trim();
          selectedEvent.notesTimestamp = 'Saved just now';
          const notesTextEl = document.getElementById('drawer-notes-text');
          const notesTsEl = document.getElementById('drawer-notes-timestamp');
          if (notesTextEl) notesTextEl.textContent = selectedEvent.notes;
          if (notesTsEl) notesTsEl.textContent = selectedEvent.notesTimestamp;
          try {
            const resp = await fetch(`/api/calendar/events/${encodeURIComponent(selectedEvent.id)}/notes`, {
              method: 'PATCH',
              credentials: 'include',
              headers: window.Api?.csrfHeaders ? window.Api.csrfHeaders({ 'Content-Type': 'application/json' }) : { 'Content-Type': 'application/json' },
              body: JSON.stringify({ notes: selectedEvent.notes })
            });
            if (!resp.ok) throw new Error('Could not save notes');
            showToast('Notes saved');
          } catch (err) {
            showToast(err.message || 'Could not save notes');
          }
        }
      });
    }

    // Drawer button: Open Decision Record
    const drawerDecisionBtn = document.getElementById('drawer-btn-open-decision');
    if (drawerDecisionBtn) {
      drawerDecisionBtn.addEventListener('click', () => {
        showToast(`Decision record: ${selectedEvent?.decision?.title || 'Proceed with revised layout'}`);
      });
    }

    // Drawer button: Add Follow-up Task
    const drawerAddFollowupBtn = document.getElementById('drawer-btn-add-followup');
    if (drawerAddFollowupBtn) {
      drawerAddFollowupBtn.addEventListener('click', async () => {
        if (!selectedEvent) return;
        const title = prompt('Enter follow-up task title:');
        if (title && title.trim()) {
          if (!selectedEvent.followups) selectedEvent.followups = [];
          selectedEvent.followups.push({
            id: 'fu-' + Date.now(),
            title: title.trim(),
            assignee: (currentUser && currentUser.fullName) || 'Current User',
            due: 'No due date',
            completed: false
          });
          renderFollowupItems(selectedEvent.followups);
          try {
            const resp = await fetch(`/api/calendar/events/${encodeURIComponent(selectedEvent.id)}/followups`, {
              method: 'PATCH',
              credentials: 'include',
              headers: window.Api?.csrfHeaders ? window.Api.csrfHeaders({ 'Content-Type': 'application/json' }) : { 'Content-Type': 'application/json' },
              body: JSON.stringify({ followups: JSON.stringify(selectedEvent.followups) })
            });
            if (!resp.ok) throw new Error('Could not save follow-up');
            showToast(`Added task "${title.trim()}"`);
          } catch (err) {
            showToast(err.message || 'Could not save follow-up');
          }
        }
      });
    }

    // Drawer button: View All Follow-ups
    const drawerAllFollowupsBtn = document.getElementById('drawer-btn-view-all-followups');
    if (drawerAllFollowupsBtn) {
      drawerAllFollowupsBtn.addEventListener('click', () => {
        showToast('Viewing all follow-up tasks in Task Manager');
      });
    }

    // Drawer button: Open in Google Calendar (pre-filled)
    const drawerGcalBtn = document.getElementById('drawer-btn-google-calendar');
    if (drawerGcalBtn) {
      drawerGcalBtn.addEventListener('click', () => {
        if (!selectedEvent) return;
        const gcalUrl = buildClientGoogleCalendarUrl(selectedEvent);
        if (gcalUrl) {
          window.open(gcalUrl, '_blank', 'noopener,noreferrer');
        }
      });
    }

    // Drawer button: Edit Details Button (Bottom)
    const drawerEditBtn = document.getElementById('drawer-btn-edit');
    if (drawerEditBtn) {
      drawerEditBtn.addEventListener('click', () => {
        if (selectedEvent) {
          closeEventDrawer();
          openCreateModal({ isEdit: true });
        }
      });
    }

    // Drawer button: Delete Event Button (Bottom)
    const drawerDeleteBtn = document.getElementById('drawer-btn-delete');
    if (drawerDeleteBtn) {
      drawerDeleteBtn.addEventListener('click', () => {
        deleteSelectedEvent();
      });
    }

    // Drawer button: Popout Button (Header)
    const drawerPopoutBtn = document.getElementById('drawer-btn-popout');
    if (drawerPopoutBtn) {
      drawerPopoutBtn.addEventListener('click', () => {
        const UUID_REGEX = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
        if (selectedEvent && selectedEvent.id && UUID_REGEX.test(selectedEvent.id)) {
          window.location.href = `/pages/calendar/meeting-detail/meeting-detail.html?eventId=${encodeURIComponent(selectedEvent.id)}`;
          return;
        }
        showToast('Opened event in focused workspace');
      });
    }

    // Drawer button: More Options (Header)
    const drawerMoreBtn = document.getElementById('drawer-btn-more');
    if (drawerMoreBtn) {
      drawerMoreBtn.addEventListener('click', () => {
        showToast('Options: Duplicate event, Export .ics, Share event link');
      });
    }

    // 9. Modal Close Buttons
    const closeCreateBtn = document.getElementById('btn-close-create');
    if (closeCreateBtn) closeCreateBtn.addEventListener('click', closeCreateModal);

    const cancelCreateBtn = document.getElementById('btn-cancel-create');
    if (cancelCreateBtn) cancelCreateBtn.addEventListener('click', closeCreateModal);

    const closeTeamAvailBtn = document.getElementById('btn-close-team-avail');
    if (closeTeamAvailBtn) closeTeamAvailBtn.addEventListener('click', closeTeamAvailabilityModal);

    const closeAvailFooterBtn = document.getElementById('btn-close-avail-footer');
    if (closeAvailFooterBtn) closeAvailFooterBtn.addEventListener('click', closeTeamAvailabilityModal);

    const closeManageCalBtn = document.getElementById('btn-close-manage-cal');
    if (closeManageCalBtn) closeManageCalBtn.addEventListener('click', closeManageCalendarsModal);

    const closeManageFooterBtn = document.getElementById('btn-close-manage-footer');
    if (closeManageFooterBtn) closeManageFooterBtn.addEventListener('click', closeManageCalendarsModal);

    // 10. Modal Overlay Background Click to close
    document.querySelectorAll('.cal-modal-overlay').forEach(overlay => {
      overlay.addEventListener('click', (e) => {
        if (e.target === overlay) {
          overlay.classList.remove('show');
        }
      });
    });

    // 11. Event Form Submission & Deletion
    const createForm = document.getElementById('create-event-form');
    if (createForm) createForm.addEventListener('submit', saveEventForm);

    const editBtn = document.getElementById('btn-edit-event');
    if (editBtn) {
      editBtn.addEventListener('click', () => {
        if (selectedEvent) {
          closeEventDetails();
          openCreateModal({ isEdit: true });
        }
      });
    }

    const deleteBtn = document.getElementById('btn-delete-event');
    if (deleteBtn) deleteBtn.addEventListener('click', deleteSelectedEvent);

    // 12. Subscribe Feed Button
    const subscribeBtn = document.getElementById('btn-subscribe-feed');
    if (subscribeBtn) {
      subscribeBtn.addEventListener('click', () => {
        const input = document.getElementById('ics-feed-input');
        if (input && input.value) {
          showToast('Subscribed to calendar feed');
          input.value = '';
          closeManageCalendarsModal();
        }
      });
    }

    // 13. Connect to Topbar Search Input
    const globalSearch = document.getElementById('global-search-input');
    if (globalSearch) {
      globalSearch.addEventListener('input', (e) => {
        searchQuery = e.target.value.trim();
        switchView(currentView);
      });
    }

    // 13.5 Connect to Table View Filters & Search
    const tableSearch = document.getElementById('cal-table-search-input');
    if (tableSearch) {
      tableSearch.addEventListener('input', () => {
        if (currentView === 'table') renderTableView();
      });
    }

    const tableCatSelect = document.getElementById('cal-table-category-select');
    if (tableCatSelect) {
      tableCatSelect.addEventListener('change', () => {
        if (currentView === 'table') renderTableView();
      });
    }

    const tableSrcSelect = document.getElementById('cal-table-source-select');
    if (tableSrcSelect) {
      tableSrcSelect.addEventListener('change', () => {
        if (currentView === 'table') renderTableView();
      });
    }

    const tableNewBtn = document.getElementById('btn-table-new-event');
    if (tableNewBtn) {
      tableNewBtn.addEventListener('click', () => {
        openCreateModal();
      });
    }

    // 14. Connect to Topbar "+ Create" Button
    // We delegate on document in case navbar is loaded dynamically
    document.addEventListener('click', (e) => {
      const createBtn = e.target.closest('#topbar-create-btn, .topbar-btn-create');
      if (createBtn) {
        e.preventDefault();
        openCreateModal();
      }
    });

    // 15. Keyboard ESC to close drawer and modals
    document.addEventListener('keydown', (e) => {
      if (e.key === 'Escape') {
        closeEventDrawer();
        document.querySelectorAll('.cal-modal-overlay.show').forEach(m => m.classList.remove('show'));
      }
    });
  }

  /**
   * Main Initialization
   */
  async function init() {
    if (window.Auth && typeof window.Auth.requireAuth === 'function') {
      currentUser = await window.Auth.requireAuth().catch(() => null);
    } else if (window.Auth && typeof window.Auth.checkSession === 'function') {
      currentUser = await window.Auth.checkSession().catch(() => null);
    }
    if (!currentUser) {
      if (window.Api && typeof window.Api.redirectToLogin === 'function') {
        window.Api.redirectToLogin();
      }
      return;
    }

    // 1. Mount Modular Fragments
    await Promise.all([
      loadFragment('/fragments/sidebar/sidebar.html?v=23', 'sidebar-mount'),
      loadFragment('/fragments/navbar/navbar.html', 'navbar-mount')
    ]);

    // 2. Hydrate Fragment Controllers
    if (window.Sidebar && typeof window.Sidebar.init === 'function') {
      window.Sidebar.init(currentUser);
    }
    if (window.Navbar && typeof window.Navbar.init === 'function') {
      window.Navbar.init(currentUser);
    }

    // 3. Load & Render Events + Integrations
    await Promise.all([loadEvents(), loadIntegrations()]);
    renderUpcomingCommitments();
    renderTimeGutter('cal-time-gutter');
    updatePeriodDisplay();
    switchView('week');

    // Handle Google OAuth callback status query parameters
    const params = new URLSearchParams(window.location.search);
    const gcalStatus = params.get('gcal');
    if (gcalStatus === 'connected') {
      showToast('Google Calendar connected and synchronized!');
      openManageCalendarsModal();
      window.history.replaceState({}, document.title, window.location.pathname);
    } else if (gcalStatus === 'error') {
      showToast(`Google Calendar connection error: ${params.get('reason') || 'Authorization failed'}`);
      window.history.replaceState({}, document.title, window.location.pathname);
    }

    // 4. Bind DOM Actions
    bindEvents();
    updateLiveTimeIndicators();
    setInterval(updateLiveTimeIndicators, 60000);
  }

  // Boot on DOM ready
  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', init);
    window.loadCalendarData = loadEvents;
    window.addEventListener('brick:eventCreated', () => {
      loadEvents();
    });
  } else {
    init();
  }

})();
