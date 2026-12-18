/**
 * Brick — Meeting Details Workspace Controller (meeting-details.js)
 */
(function () {
  'use strict';

  let currentUser = null;
  let meetingId = null;
  let currentMeeting = null;
  let currentComments = [];
  let activeTab = 'overview';
  let commentFilter = 'ALL'; // ALL | PUBLIC | PRIVATE

  async function loadFragment(url, targetId) {
    const el = document.getElementById(targetId);
    if (!el) return;
    try {
      const res = await fetch(url + '?t=' + Date.now());
      if (res.ok) el.innerHTML = await res.text();
    } catch (_) {}
  }

  function showToast(msg) {
    const toast = document.createElement('div');
    toast.className = 'brick-toast';
    toast.textContent = msg;
    document.body.appendChild(toast);
    setTimeout(() => toast.remove(), 2800);
  }

  function switchTab(tab) {
    activeTab = tab;
    document.querySelectorAll('.meeting-tab-btn').forEach(btn => {
      btn.classList.toggle('active', btn.getAttribute('data-tab') === tab);
    });
    document.querySelectorAll('.tab-panel').forEach(p => {
      p.style.display = p.id === `tab-${tab}` ? 'block' : 'none';
    });
    if (tab === 'activity' && currentMeeting) {
      loadActivityTab();
    }
  }

  function switchCommentFilter(filter) {
    commentFilter = filter;
    const pubEl = document.getElementById('comments-public-mount');
    const privEl = document.getElementById('comments-private-mount');
    document.getElementById('btn-csub-all').className = filter === 'ALL' ? 'btn-brick-lime btn-sm' : 'btn-brick-outline btn-sm';
    document.getElementById('btn-csub-public').className = filter === 'PUBLIC' ? 'btn-brick-lime btn-sm' : 'btn-brick-outline btn-sm';
    document.getElementById('btn-csub-private').className = filter === 'PRIVATE' ? 'btn-brick-lime btn-sm' : 'btn-brick-outline btn-sm';
    if (pubEl) pubEl.style.display = (filter === 'ALL' || filter === 'PUBLIC') ? 'block' : 'none';
    if (privEl) privEl.style.display = (filter === 'ALL' || filter === 'PRIVATE') ? 'block' : 'none';
  }

  async function loadActivityTab() {
    const el = document.getElementById('tab-activity');
    if (!el || !meetingId) return;
    const esc = window.EmployeeMention.escapeHtml;
    try {
      const [activity, history] = await Promise.all([
        window.MeetingApi.listActivity(meetingId),
        window.MeetingApi.listHistory(meetingId)
      ]);
      el.innerHTML = `
        <div class="meeting-create-grid">
          <section class="brick-card">
            <span class="card-eyebrow">MEETING ACTIVITY LOG</span>
            ${activity.length ? activity.map(a => `
              <div class="participant-row">
                <div>
                  <strong>${esc(a.description)}</strong>
                  <div class="participant-sub">${a.createdAt ? new Date(a.createdAt).toLocaleString() : ''}</div>
                </div>
                <span class="status-pill badge-slate">${esc(a.activityType)}</span>
              </div>
            `).join('') : '<div class="empty-mini">No activity logged yet.</div>'}
          </section>
          <section class="brick-card cream-tint">
            <span class="card-eyebrow">INVITATION &amp; RSVP AUDIT HISTORY</span>
            ${history.length ? history.map(h => `
              <div class="participant-row">
                <div>
                  <strong>${esc(h.targetUserName || h.actorName)}</strong>
                  <div class="participant-sub">${esc(h.previousStatus || 'NEW')} &rarr; <strong>${esc(h.newStatus)}</strong> by ${esc(h.actorName)}</div>
                  ${h.reason ? `<div class="participant-note">${esc(h.reason)}</div>` : ''}
                </div>
                <span class="comment-time">${h.createdAt ? new Date(h.createdAt).toLocaleString() : ''}</span>
              </div>
            `).join('') : '<div class="empty-mini">No invitation history entries.</div>'}
          </section>
        </div>
      `;
    } catch (err) {
      el.innerHTML = `<div class="form-error-banner">${esc(err.message || 'Unable to load activity')}</div>`;
    }
  }

  function renderOverviewTab() {
    const el = document.getElementById('tab-overview');
    if (!el || !currentMeeting) return;
    const esc = window.EmployeeMention.escapeHtml;
    const renderText = window.EmployeeMention.renderText;
    const m = currentMeeting;

    el.innerHTML = `
      <div class="meeting-create-grid">
        <div>
          <section class="brick-card">
            <span class="card-eyebrow">DESCRIPTION &amp; CONTEXT</span>
            <p class="comment-body-text">${m.description ? renderText(m.description, m.descriptionMentions) : '<span class="muted-hint">No description provided.</span>'}</p>
            ${m.agendaSummary ? `
              <hr style="margin:16px 0;border:none;border-top:1px solid #ece7dd;">
              <span class="card-eyebrow">AGENDA SUMMARY</span>
              <p class="comment-body-text">${renderText(m.agendaSummary, m.agendaMentions)}</p>
            ` : ''}
            ${m.decisionSummary ? `
              <hr style="margin:16px 0;border:none;border-top:1px solid #ece7dd;">
              <span class="card-eyebrow">RECORDED DECISION SUMMARY</span>
              <p class="comment-body-text">${esc(m.decisionSummary)}</p>
            ` : ''}
          </section>
        </div>

        <div>
          <section class="brick-card lavender-tint">
            <span class="card-eyebrow">MEETING METADATA</span>
            <div class="participant-row"><span>Organizer</span><strong>${esc(m.organizer ? m.organizer.fullName : '')}</strong></div>
            <div class="participant-row"><span>Date</span><strong>${esc(m.meetingDate)}</strong></div>
            <div class="participant-row"><span>Time</span><strong>${esc(m.startTime)} – ${esc(m.endTime)} (${esc(m.timezone)})</strong></div>
            <div class="participant-row"><span>Type</span><strong>${esc(m.meetingType)}</strong></div>
            ${m.location ? `<div class="participant-row"><span>Location</span><strong>${esc(m.location)}</strong></div>` : ''}
            ${m.meetingUrl ? `<div class="participant-row"><span>Meeting Link</span><a href="${esc(m.meetingUrl)}" target="_blank" rel="noopener">Join Link &rarr;</a></div>` : ''}
            ${m.relatedEntityTitle ? `<div class="participant-row"><span>Related To</span><strong>${esc(m.relatedEntityType)}: ${esc(m.relatedEntityTitle)}</strong></div>` : ''}
            <div class="participant-row"><span>Reminder</span><strong>${m.reminderMinutes > 0 ? m.reminderMinutes + ' min before' : 'Off'}</strong></div>
          </section>

          <section class="brick-card mint-tint">
            <span class="card-eyebrow">@MENTIONED EMPLOYEES</span>
            ${(m.mentions && m.mentions.length)
              ? `<div class="att-pills-wrap">${m.mentions.map(t => `<span class="mention-pill">@${esc(t.fullName)}</span>`).join('')}</div>`
              : '<span class="muted-hint">No employees @mentioned outside attendee roles.</span>'}
          </section>
        </div>
      </div>
    `;
  }

  function renderHeader() {
    const m = currentMeeting;
    const esc = window.EmployeeMention.escapeHtml;
    document.title = `brick — ${m.title.toLowerCase()}.`;
    document.getElementById('md-crumb').textContent = `CALENDAR / ${m.meetingType} / MEETING`;
    document.getElementById('md-title').textContent = m.title;

    const metaEl = document.getElementById('md-meta-pills');
    metaEl.innerHTML = `
      <span class="meta-pill ${m.status === 'CANCELLED' ? 'status-cancelled' : 'status-scheduled'}">${esc(m.status)}</span>
      <span class="meta-pill">${esc(m.meetingDate)} · ${esc(m.startTime)}–${esc(m.endTime)}</span>
      <span class="meta-pill">${esc(m.timezone)}</span>
      <span class="meta-pill">${(m.responseSummary && m.responseSummary.acceptedCount) || 0}/${(m.responseSummary && m.responseSummary.totalInvited) || 0} accepted</span>
    `;

    const actionsEl = document.getElementById('md-header-actions');
    actionsEl.innerHTML = `
      <a class="btn-brick-outline" href="/pages/calendar/calendar-page/calendar.html">&larr; Calendar</a>
      ${m.googleCalendarUrl ? `<a class="btn-brick-outline" href="${esc(m.googleCalendarUrl)}" target="_blank" rel="noopener">Open in Google Calendar &#8599;</a>` : ''}
      ${m.canEdit && m.status === 'SCHEDULED' ? `<button type="button" class="btn-brick-danger-outline" id="btn-cancel-meeting">Cancel Meeting</button>` : ''}
    `;

    actionsEl.querySelector('#btn-cancel-meeting')?.addEventListener('click', async () => {
      const reason = window.prompt('Optional cancellation reason for attendees:');
      if (reason === null) return;
      try {
        await window.MeetingApi.cancelMeeting(m.id, reason);
        showToast('Meeting cancelled and participants notified.');
        await reloadAll();
      } catch (err) {
        showToast(err.message || 'Failed to cancel meeting');
      }
    });
  }

  async function reloadAll() {
    try {
      const [meeting, comments] = await Promise.all([
        window.MeetingApi.getMeeting(meetingId),
        window.MeetingCommentApi.listComments(meetingId, 'ALL')
      ]);
      currentMeeting = meeting;
      currentComments = comments || [];

      renderHeader();
      renderOverviewTab();

      window.ResponsePanel.render(document.getElementById('md-response-panel'), currentMeeting, {
        onToast: showToast,
        onRefresh: reloadAll,
        onJumpToComments: () => {
          switchTab('comments');
          document.getElementById('pub-comment-input')?.focus();
        }
      });

      window.ParticipantList.render(document.getElementById('tab-participants'), currentMeeting, {
        onToast: showToast,
        onRefresh: reloadAll
      });

      window.AgendaManager.render(document.getElementById('tab-agenda'), currentMeeting, {
        onToast: showToast,
        onRefresh: reloadAll
      });

      window.PublicComments.render(document.getElementById('comments-public-mount'), currentMeeting, currentComments, {
        onToast: showToast,
        onRefresh: reloadAll
      });

      window.PrivateComments.render(document.getElementById('comments-private-mount'), currentMeeting, currentComments, {
        currentUserId: currentUser.id,
        onToast: showToast,
        onRefresh: reloadAll
      });

      window.MeetingAttachments.render(document.getElementById('tab-attachments'), currentMeeting, {
        onToast: showToast,
        onRefresh: reloadAll
      });

      if (activeTab === 'activity') {
        await loadActivityTab();
      }
    } catch (err) {
      document.getElementById('md-title').textContent = 'Access denied or meeting unavailable.';
      document.getElementById('tab-overview').innerHTML =
        `<div class="form-error-banner">${window.EmployeeMention.escapeHtml(err.message || 'Unable to load meeting')}</div>`;
    }
  }

  async function init() {
    await Promise.all([
      loadFragment('/fragments/sidebar/sidebar.html?v=17', 'sidebar-mount'),
      loadFragment('/fragments/navbar/navbar.html', 'navbar-mount')
    ]);
    if (window.Sidebar && typeof window.Sidebar.init === 'function') window.Sidebar.init();
    if (window.Navbar && typeof window.Navbar.init === 'function') window.Navbar.init();

    currentUser = (window.Auth && window.Auth.requireAuth)
      ? await window.Auth.requireAuth().catch(() => null)
      : ((window.Auth && window.Auth.checkSession) ? await window.Auth.checkSession().catch(() => null) : null);
    if (!currentUser) {
      if (window.Api && typeof window.Api.redirectToLogin === 'function') {
        window.Api.redirectToLogin();
      } else {
        window.location.href = '/pages/login-register/login/login.html';
      }
      return;
    }

    const params = new URLSearchParams(window.location.search);
    meetingId = params.get('meetingId');
    if (!meetingId && params.get('eventId')) {
      try {
        const evt = await window.Api.get(`/api/calendar/events/${encodeURIComponent(params.get('eventId'))}`);
        if (evt && evt.meetingId) meetingId = evt.meetingId;
      } catch (_) {}
    }

    if (!meetingId) {
      window.location.href = '/pages/calendar/calendar-page/calendar.html';
      return;
    }

    document.querySelectorAll('.meeting-tab-btn').forEach(btn => {
      btn.addEventListener('click', () => switchTab(btn.getAttribute('data-tab')));
    });

    document.getElementById('btn-csub-all')?.addEventListener('click', () => switchCommentFilter('ALL'));
    document.getElementById('btn-csub-public')?.addEventListener('click', () => switchCommentFilter('PUBLIC'));
    document.getElementById('btn-csub-private')?.addEventListener('click', () => switchCommentFilter('PRIVATE'));

    const initialTab = params.get('tab');
    if (initialTab) switchTab(initialTab);
    const initialCommentType = params.get('type');
    if (initialCommentType === 'PRIVATE' || initialCommentType === 'PUBLIC') {
      switchCommentFilter(initialCommentType);
    }

    await reloadAll();
  }

  document.addEventListener('DOMContentLoaded', init);
})();
