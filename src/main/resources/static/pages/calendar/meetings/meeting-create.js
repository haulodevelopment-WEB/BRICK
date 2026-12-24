/**
 * Brick — Create Meeting Page Controller (meeting-create.js)
 */
(function () {
  'use strict';

  async function loadFragment(url, targetId) {
    const el = document.getElementById(targetId);
    if (!el) return;
    try {
      const res = await fetch(url + '?t=' + Date.now());
      if (res.ok) el.innerHTML = await res.text();
    } catch (_) {}
  }

  function showError(msg) {
    const el = document.getElementById('meeting-create-error');
    if (!el) return;
    el.textContent = msg;
    el.style.display = 'block';
    window.scrollTo({ top: 0, behavior: 'smooth' });
  }

  function hideError() {
    const el = document.getElementById('meeting-create-error');
    if (el) el.style.display = 'none';
  }

  async function populateRelatedRecords(type) {
    const sel = document.getElementById('mc-related-id');
    if (!sel) return;
    if (!type) {
      sel.innerHTML = '<option value="">Choose related record</option>';
      sel.disabled = true;
      return;
    }
    sel.disabled = false;
    sel.innerHTML = '<option value="">Loading...</option>';
    try {
      let rows = [];
      const isPersonal = String(document.documentElement.dataset.accountType || '').toUpperCase() === 'PERSONAL';
      if (type === 'PROJECT') rows = await window.Api.get('/api/projects');
      else if (type === 'TASK') rows = await window.Api.get('/api/tasks');
      else if (!isPersonal && type === 'TEAM') rows = await window.Api.get('/api/teams');
      else if (!isPersonal && type === 'DEPARTMENT') rows = await window.Api.get('/api/departments');

      const list = Array.isArray(rows) ? rows : (rows && rows.items ? rows.items : []);
      sel.innerHTML = '<option value="">Choose related record</option>' +
        list.map(r => `<option value="${r.id}">${window.EmployeeMention.escapeHtml(r.name || r.title || r.id)}</option>`).join('');
    } catch (_) {
      sel.innerHTML = '<option value="">Unable to load records</option>';
    }
  }

  async function init() {
    await Promise.all([
      loadFragment('/fragments/sidebar/sidebar.html?v=23', 'sidebar-mount'),
      loadFragment('/fragments/navbar/navbar.html', 'navbar-mount')
    ]);
    if (window.Sidebar && typeof window.Sidebar.init === 'function') window.Sidebar.init();
    if (window.Navbar && typeof window.Navbar.init === 'function') window.Navbar.init();

    const user = (window.Auth && window.Auth.requireAuth)
      ? await window.Auth.requireAuth().catch(() => null)
      : ((window.Auth && window.Auth.checkSession) ? await window.Auth.checkSession().catch(() => null) : null);
    if (!user) {
      if (window.Api && typeof window.Api.redirectToLogin === 'function') {
        window.Api.redirectToLogin();
      } else {
        window.location.href = '/pages/login-register/login/login.html';
      }
      return;
    }

    const orgNameEl = document.getElementById('mc-organizer-name');
    if (orgNameEl) orgNameEl.textContent = user.fullName || user.email || 'You';

    // Pre-fill date / time from query string (?date=2026-12-10&startTime=14:00&endTime=15:00)
    const params = new URLSearchParams(window.location.search);
    const todayIso = new Date().toISOString().slice(0, 10);
    document.getElementById('mc-date').value = params.get('date') || todayIso;
    if (params.get('startTime')) document.getElementById('mc-start').value = params.get('startTime');
    if (params.get('endTime')) document.getElementById('mc-end').value = params.get('endTime');

    // @Mentions autocomplete on Description and Agenda
    const descMentions = window.EmployeeMention.attach(
      document.getElementById('mc-description'),
      document.getElementById('mc-desc-mentions')
    );
    const agendaMentions = window.EmployeeMention.attach(
      document.getElementById('mc-agenda'),
      document.getElementById('mc-agenda-mentions')
    );

    const isPersonal = String(user.accountType || document.documentElement.dataset.accountType || '').toUpperCase() === 'PERSONAL';
    if (isPersonal) {
      const relSel = document.getElementById('mc-related-type');
      if (relSel) {
        relSel.querySelector('option[value="TEAM"]')?.remove();
        relSel.querySelector('option[value="DEPARTMENT"]')?.remove();
      }
    }

    // Load active employees, teams, and departments for Required / Optional selection (ORGANIZATION only)
    let inviteOptions = { employees: [], teams: [], departments: [] };
    if (!isPersonal) {
      try {
        inviteOptions = await window.MeetingApi.getInviteOptions();
      } catch (_) {}
    }
    const attendeeSelector = window.AttendeeSelector.create(
      document.getElementById('mc-attendee-selector'),
      inviteOptions.employees || [],
      {
        excludeUserId: user.id,
        teams: inviteOptions.teams || [],
        departments: inviteOptions.departments || []
      }
    );

    // Related record switcher
    document.getElementById('mc-related-type')?.addEventListener('change', e => {
      populateRelatedRecords(e.target.value);
    });

    // Sync meetingType=PERSONAL checkbox cleanly
    const typeSel = document.getElementById('mc-type');
    const personalCb = document.getElementById('opt-personal');
    typeSel?.addEventListener('change', () => {
      if (typeSel.value === 'PERSONAL') personalCb.checked = true;
    });

    // Form submit
    document.getElementById('meeting-create-form')?.addEventListener('submit', async e => {
      e.preventDefault();
      hideError();

      const title = document.getElementById('mc-title').value.trim();
      const meetingDate = document.getElementById('mc-date').value;
      const startTime = document.getElementById('mc-start').value;
      const endTime = document.getElementById('mc-end').value;
      const timezone = document.getElementById('mc-timezone').value;
      const personal = personalCb.checked || typeSel.value === 'PERSONAL';
      const requiredAttendeeIds = attendeeSelector.getRequiredIds();
      const optionalAttendeeIds = attendeeSelector.getOptionalIds();
      const requiredTeamIds = attendeeSelector.getRequiredTeamIds();
      const optionalTeamIds = attendeeSelector.getOptionalTeamIds();
      const requiredDepartmentIds = attendeeSelector.getRequiredDepartmentIds();
      const optionalDepartmentIds = attendeeSelector.getOptionalDepartmentIds();

      if (!title) return showError('Meeting title is required.');
      if (!meetingDate || !startTime || !endTime) return showError('Date, start time, and end time are required.');
      if (endTime <= startTime) return showError('End time must be after start time.');
      if (!personal && !attendeeSelector.hasRequiredSelection()) {
        return showError('Select at least one required employee, team, or department, or mark as a personal event.');
      }

      const relType = document.getElementById('mc-related-type').value || null;
      const relId = document.getElementById('mc-related-id').value || null;

      const btn = document.getElementById('mc-submit-btn');
      btn.disabled = true;
      btn.textContent = 'Creating meeting...';

      try {
        const created = await window.MeetingApi.createMeeting({
          title,
          description: document.getElementById('mc-description').value.trim(),
          descriptionMentions: descMentions.getMentions(),
          agendaSummary: document.getElementById('mc-agenda').value.trim(),
          agendaMentions: agendaMentions.getMentions(),
          meetingType: typeSel.value,
          meetingDate,
          startTime,
          endTime,
          timezone,
          requiredAttendeeIds,
          optionalAttendeeIds,
          requiredTeamIds,
          optionalTeamIds,
          requiredDepartmentIds,
          optionalDepartmentIds,
          relatedEntityType: relType && relId ? relType : null,
          relatedEntityId: relType && relId ? relId : null,
          location: document.getElementById('mc-location').value.trim(),
          meetingUrl: document.getElementById('mc-url').value.trim(),
          requireAttendeeResponse: document.getElementById('opt-require-response').checked,
          allowPublicComments: document.getElementById('opt-public-comments').checked,
          allowPrivateComments: document.getElementById('opt-private-comments').checked,
          reminderMinutes: parseInt(document.getElementById('opt-reminder').value || '15', 10),
          personal
        });

        const files = document.getElementById('mc-attachments')?.files;
        if (files && files.length) {
          for (const file of files) {
            await window.MeetingApi.uploadAttachment(created.id, file);
          }
        }

        window.location.href = `/pages/calendar/meetings/meeting-details.html?meetingId=${encodeURIComponent(created.id)}`;
      } catch (err) {
        showError(err.message || 'Failed to create meeting.');
        btn.disabled = false;
        btn.textContent = 'Create meeting \u2192';
      }
    });
  }

  document.addEventListener('DOMContentLoaded', init);
})();
