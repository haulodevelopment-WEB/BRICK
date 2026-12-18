/**
 * Brick — Preferences Tab Component (/pages/profile-page/components/profile-preferences.js)
 * Reuses BrickNotificationPrefs component rather than duplicating notification preferences.
 */
(function (global) {
  'use strict';

  const TIMEZONES = [
    'Asia/Kolkata', 'UTC', 'America/New_York', 'America/Los_Angeles',
    'Europe/London', 'Europe/Berlin', 'Asia/Singapore', 'Australia/Sydney'
  ];

  function applyThemePreference(themeChoice) {
    let resolved = themeChoice;
    if (themeChoice === 'system') {
      resolved = window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light';
    }
    localStorage.setItem('brick-theme', resolved);
    document.documentElement.dataset.theme = resolved;
    document.body.classList.toggle('dark-theme', resolved === 'dark');
    window.dispatchEvent(new CustomEvent('brick:themechange', { detail: { theme: resolved } }));
  }

  function selectOpt(val, options) {
    return options.map(([v, lbl]) => `<option value="${v}" ${String(val || '').toUpperCase() === v ? 'selected' : ''}>${escapeHtml(lbl)}</option>`).join('');
  }

  function render(container, prefs, privacyArg, handlersArg) {
    if (!container) return;
    let privacy = privacyArg;
    let handlers = handlersArg || {};
    if (handlersArg === undefined && privacyArg && (privacyArg.onToast || privacyArg.onPrivacyUpdated)) {
      handlers = privacyArg;
      privacy = {};
    }
    const pv = privacy || {
      phoneVisibility: 'MANAGEMENT',
      bioVisibility: 'ORGANIZATION',
      emailVisibility: 'ORGANIZATION',
      dateOfBirthVisibility: 'PRIVATE',
      addressVisibility: 'PRIVATE',
      emergencyContactVisibility: 'HR_ONLY',
      performanceVisibility: 'MANAGEMENT',
      documentsVisibility: 'EXPLICIT'
    };
    const GENERAL_OPTS = [
      ['ORGANIZATION', 'Everyone in Workspace'],
      ['TEAM', 'Team Members & Management'],
      ['MANAGEMENT', 'Lead / Dept Head / Manager / Owner'],
      ['HR_ONLY', 'HR / Operations Only'],
      ['PRIVATE', 'Only Me (Private)']
    ];
    const PII_OPTS = [
      ['PRIVATE', 'Only Me (Private)'],
      ['HR_ONLY', 'Only Me & Authorized HR']
    ];
    const DOC_OPTS = [
      ['EXPLICIT', 'Shared per Document Scope'],
      ['HR_ONLY', 'HR / Operations Only'],
      ['PRIVATE', 'Only Me (Private)']
    ];
    const p = prefs || {
      theme: 'system', language: 'English', timezone: 'Asia/Kolkata',
      dateFormat: 'DD/MM/YYYY', timeFormat: '12h', firstDayOfWeek: 'Monday',
      calendarView: 'week', defaultCalendar: 'brick', desktopNotifications: true
    };

    container.innerHTML = `
      <section class="profile-card">
        <div class="profile-card-head">
          <div>
            <div class="profile-card-eyebrow">DISPLAY &amp; CALENDAR</div>
            <h2 class="profile-card-title">Personal Interface Preferences</h2>
          </div>
        </div>
        <form id="pref-display-form" class="profile-form-grid">
          <div class="profile-field">
            <label class="profile-label" for="pref-theme">Theme</label>
            <select id="pref-theme" class="profile-select">
              <option value="light" ${p.theme === 'light' ? 'selected' : ''}>Light</option>
              <option value="dark" ${p.theme === 'dark' ? 'selected' : ''}>Dark</option>
              <option value="system" ${p.theme === 'system' ? 'selected' : ''}>System</option>
            </select>
          </div>
          <div class="profile-field">
            <label class="profile-label" for="pref-language">Language</label>
            <select id="pref-language" class="profile-select">
              <option value="English" ${p.language === 'English' ? 'selected' : ''}>English</option>
              <option value="English (UK)" ${p.language === 'English (UK)' ? 'selected' : ''}>English (UK)</option>
              <option value="Hindi" ${p.language === 'Hindi' ? 'selected' : ''}>Hindi</option>
              <option value="German" ${p.language === 'German' ? 'selected' : ''}>German</option>
              <option value="French" ${p.language === 'French' ? 'selected' : ''}>French</option>
            </select>
          </div>
          <div class="profile-field">
            <label class="profile-label" for="pref-timezone">Timezone</label>
            <select id="pref-timezone" class="profile-select">
              ${TIMEZONES.map((tz) => `<option value="${escapeHtml(tz)}" ${p.timezone === tz ? 'selected' : ''}>${escapeHtml(tz)}</option>`).join('')}
            </select>
          </div>
          <div class="profile-field">
            <label class="profile-label" for="pref-date-format">Date Format</label>
            <select id="pref-date-format" class="profile-select">
              <option value="DD/MM/YYYY" ${p.dateFormat === 'DD/MM/YYYY' ? 'selected' : ''}>DD/MM/YYYY</option>
              <option value="MM/DD/YYYY" ${p.dateFormat === 'MM/DD/YYYY' ? 'selected' : ''}>MM/DD/YYYY</option>
              <option value="YYYY-MM-DD" ${p.dateFormat === 'YYYY-MM-DD' ? 'selected' : ''}>YYYY-MM-DD</option>
            </select>
          </div>
          <div class="profile-field">
            <label class="profile-label" for="pref-time-format">Time Format</label>
            <select id="pref-time-format" class="profile-select">
              <option value="12h" ${p.timeFormat === '12h' ? 'selected' : ''}>12-hour (AM/PM)</option>
              <option value="24h" ${p.timeFormat === '24h' ? 'selected' : ''}>24-hour</option>
            </select>
          </div>
          <div class="profile-field">
            <label class="profile-label" for="pref-week-start">First Day of Week</label>
            <select id="pref-week-start" class="profile-select">
              <option value="Monday" ${p.firstDayOfWeek === 'Monday' ? 'selected' : ''}>Monday</option>
              <option value="Sunday" ${p.firstDayOfWeek === 'Sunday' ? 'selected' : ''}>Sunday</option>
            </select>
          </div>
          <div class="profile-field">
            <label class="profile-label" for="pref-cal-view">Default Calendar View</label>
            <select id="pref-cal-view" class="profile-select">
              <option value="day" ${p.calendarView === 'day' ? 'selected' : ''}>Day</option>
              <option value="week" ${p.calendarView === 'week' ? 'selected' : ''}>Week</option>
              <option value="month" ${p.calendarView === 'month' ? 'selected' : ''}>Month</option>
              <option value="agenda" ${p.calendarView === 'agenda' ? 'selected' : ''}>Agenda</option>
            </select>
          </div>
          <div class="profile-field">
            <label class="profile-label" for="pref-default-cal">Default Calendar</label>
            <select id="pref-default-cal" class="profile-select">
              <option value="brick" ${p.defaultCalendar === 'brick' ? 'selected' : ''}>BRICK Calendar</option>
              <option value="google" ${p.defaultCalendar === 'google' ? 'selected' : ''}>Connected Google Calendar</option>
            </select>
          </div>
          <div class="profile-field profile-field--full">
            <label style="display:inline-flex; align-items:center; gap:0.5rem; cursor:pointer; font-size:0.86rem; font-weight:600;">
              <input id="pref-desktop-notif" type="checkbox" ${p.desktopNotifications !== false ? 'checked' : ''}>
              <span>Enable Desktop Browser Notifications (where browser permission is granted)</span>
            </label>
          </div>
          <div class="profile-field profile-field--full" style="flex-direction:row; justify-content:flex-end;">
            <button type="submit" id="pref-save-btn" class="profile-btn-primary">Save Display Preferences</button>
          </div>
        </form>
      </section>

      <section class="profile-card" id="pref-privacy-card">
        <div class="profile-card-head">
          <div>
            <div class="profile-card-eyebrow">FIELD-LEVEL PRIVACY &amp; SECURITY POLICY</div>
            <h2 class="profile-card-title">Profile Visibility &amp; Privacy</h2>
          </div>
        </div>
        <p class="profile-item-sub" style="margin-bottom:0.9rem;">
          Control who can see your configurable profile details. Mandatory privacy safeguards prevent wider sharing of Date of Birth, Home Address, and Emergency Contact.
        </p>
        <form id="pref-privacy-form" class="profile-form-grid">
          <div class="profile-field">
            <label class="profile-label" for="pv-phone">Phone Number Visibility</label>
            <select id="pv-phone" class="profile-select">${selectOpt(pv.phoneVisibility, GENERAL_OPTS)}</select>
          </div>
          <div class="profile-field">
            <label class="profile-label" for="pv-bio">Bio Visibility</label>
            <select id="pv-bio" class="profile-select">${selectOpt(pv.bioVisibility, GENERAL_OPTS)}</select>
          </div>
          <div class="profile-field">
            <label class="profile-label" for="pv-email">Work Email Visibility</label>
            <select id="pv-email" class="profile-select">${selectOpt(pv.emailVisibility, GENERAL_OPTS)}</select>
          </div>
          <div class="profile-field">
            <label class="profile-label" for="pv-performance">Work Summary &amp; Performance</label>
            <select id="pv-performance" class="profile-select">${selectOpt(pv.performanceVisibility, GENERAL_OPTS)}</select>
          </div>
          <div class="profile-field">
            <label class="profile-label" for="pv-documents">Shared Documents Visibility</label>
            <select id="pv-documents" class="profile-select">${selectOpt(pv.documentsVisibility, DOC_OPTS)}</select>
          </div>
          <div class="profile-field">
            <label class="profile-label" for="pv-dob">Date of Birth (Policy-Restricted)</label>
            <select id="pv-dob" class="profile-select">${selectOpt(pv.dateOfBirthVisibility, PII_OPTS)}</select>
          </div>
          <div class="profile-field">
            <label class="profile-label" for="pv-address">Home Address (Policy-Restricted)</label>
            <select id="pv-address" class="profile-select">${selectOpt(pv.addressVisibility, PII_OPTS)}</select>
          </div>
          <div class="profile-field">
            <label class="profile-label" for="pv-emergency">Emergency Contact (Policy-Restricted)</label>
            <select id="pv-emergency" class="profile-select">${selectOpt(pv.emergencyContactVisibility, PII_OPTS)}</select>
          </div>
          <div class="profile-field profile-field--full" style="flex-direction:row; justify-content:flex-end;">
            <button type="submit" id="pv-save-btn" class="profile-btn-primary">Save Privacy Settings</button>
          </div>
        </form>
      </section>

      <section class="profile-card">
        <div class="profile-card-head">
          <div>
            <div class="profile-card-eyebrow">INBOX, DND &amp; WORKING HOURS</div>
            <h2 class="profile-card-title">Notification Preferences</h2>
          </div>
        </div>
        <div id="profile-notification-prefs-mount"></div>
      </section>
    `;

    document.getElementById('pref-privacy-form')?.addEventListener('submit', async (e) => {
      e.preventDefault();
      const btn = document.getElementById('pv-save-btn');
      btn.disabled = true;
      btn.textContent = 'Saving...';
      const payload = {
        phoneVisibility: document.getElementById('pv-phone').value,
        bioVisibility: document.getElementById('pv-bio').value,
        emailVisibility: document.getElementById('pv-email').value,
        performanceVisibility: document.getElementById('pv-performance').value,
        documentsVisibility: document.getElementById('pv-documents').value,
        dateOfBirthVisibility: document.getElementById('pv-dob').value,
        addressVisibility: document.getElementById('pv-address').value,
        emergencyContactVisibility: document.getElementById('pv-emergency').value
      };
      try {
        const saved = await ProfileApi.updatePrivacy(payload);
        handlers.onPrivacyUpdated?.(saved);
        handlers.onToast?.('Privacy settings updated.');
      } catch (err) {
        handlers.onToast?.(err.message || 'Could not update privacy settings', true);
      } finally {
        btn.disabled = false;
        btn.textContent = 'Save Privacy Settings';
      }
    });

    document.getElementById('pref-display-form')?.addEventListener('submit', async (e) => {
      e.preventDefault();
      const btn = document.getElementById('pref-save-btn');
      btn.disabled = true;
      btn.textContent = 'Saving...';

      const payload = {
        theme: document.getElementById('pref-theme').value,
        language: document.getElementById('pref-language').value,
        timezone: document.getElementById('pref-timezone').value,
        dateFormat: document.getElementById('pref-date-format').value,
        timeFormat: document.getElementById('pref-time-format').value,
        firstDayOfWeek: document.getElementById('pref-week-start').value,
        calendarView: document.getElementById('pref-cal-view').value,
        defaultCalendar: document.getElementById('pref-default-cal').value,
        desktopNotifications: document.getElementById('pref-desktop-notif').checked
      };

      try {
        const updated = await ProfileApi.updatePreferences(payload);
        applyThemePreference(updated.theme);
        handlers.onToast?.('Display preferences saved.');
      } catch (err) {
        handlers.onToast?.(err.message || 'Could not save preferences', true);
      } finally {
        btn.disabled = false;
        btn.textContent = 'Save Display Preferences';
      }
    });

    const mountEl = document.getElementById('profile-notification-prefs-mount');
    if (mountEl && global.BrickNotificationPrefs) {
      global.BrickNotificationPrefs.mount(mountEl, {
        compact: false,
        fullPageUrl: '/pages/settings/notifications/notifications.html',
        onToast: (msg) => handlers.onToast?.(msg)
      });
    }
  }

  global.ProfilePreferences = { render };
})(window);
