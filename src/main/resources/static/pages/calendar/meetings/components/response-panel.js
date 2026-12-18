/**
 * Brick — Invitee Response Bar (Accept / Reject / Tentative / Reschedule / Comment)
 */
window.ResponsePanel = (function () {
  'use strict';

  function render(containerEl, meeting, options = {}) {
    if (!containerEl || !meeting) return;
    const esc = window.EmployeeMention.escapeHtml;
    const role = meeting.myParticipantRole;
    const status = meeting.myParticipantStatus;

    if (!role || role === 'ORGANIZER' || meeting.status !== 'SCHEDULED') {
      containerEl.innerHTML = '';
      return;
    }

    containerEl.innerHTML = `
      <div class="response-action-banner">
        <div class="response-banner-left">
          <span class="response-eyebrow">YOUR INVITATION RESPONSE (${esc(role)})</span>
          <div class="response-current-line">Current status: ${window.ParticipantList.statusBadge(status)}</div>
        </div>
        <div class="response-banner-buttons">
          <button type="button" class="btn-brick-lime ${status === 'ACCEPTED' ? 'is-chosen' : ''}" id="resp-btn-accept">Accept</button>
          <button type="button" class="btn-brick-outline ${status === 'TENTATIVE' ? 'is-chosen' : ''}" id="resp-btn-tentative">Tentative</button>
          <button type="button" class="btn-brick-danger-outline ${status === 'REJECTED' ? 'is-chosen' : ''}" id="resp-btn-reject-toggle">Reject</button>
          <button type="button" class="btn-brick-ghost" id="resp-btn-resched-toggle">Suggest New Time</button>
          <button type="button" class="btn-brick-ghost" id="resp-btn-comment-jump">Comment</button>
        </div>
      </div>

      <div id="resp-reject-form" class="inline-panel-box" style="display:none;">
        <label class="brick-label" for="resp-reject-reason">Optional rejection reason</label>
        <textarea id="resp-reject-reason" class="brick-textarea" rows="2" placeholder="Let the organizer know why you cannot attend..."></textarea>
        <label class="checkbox-inline"><input type="checkbox" id="resp-reject-notify" checked> Notify organizer</label>
        <div class="inline-actions-right">
          <button type="button" class="btn-brick-ghost" id="resp-reject-cancel">Cancel</button>
          <button type="button" class="btn-brick-danger" id="resp-reject-confirm">Confirm Rejection</button>
        </div>
      </div>

      <div id="resp-resched-form" class="inline-panel-box" style="display:none;">
        <div class="form-grid-3">
          <div><label class="brick-label" for="rr-date">Proposed Date *</label><input type="date" id="rr-date" class="brick-input" value="${esc(meeting.meetingDate)}"></div>
          <div><label class="brick-label" for="rr-start">Start Time *</label><input type="time" id="rr-start" class="brick-input" value="${esc(meeting.startTime)}"></div>
          <div><label class="brick-label" for="rr-end">End Time *</label><input type="time" id="rr-end" class="brick-input" value="${esc(meeting.endTime)}"></div>
        </div>
        <label class="brick-label" for="rr-reason">Reason *</label>
        <textarea id="rr-reason" class="brick-textarea" rows="2" placeholder="Why does this time work better?"></textarea>
        <div class="inline-actions-right">
          <button type="button" class="btn-brick-ghost" id="rr-cancel">Cancel</button>
          <button type="button" class="btn-brick-lime" id="rr-submit">Send Proposal</button>
        </div>
      </div>
    `;

    containerEl.querySelector('#resp-btn-accept')?.addEventListener('click', async () => {
      try {
        await window.ParticipantApi.accept(meeting.id, {});
        if (options.onToast) options.onToast('Meeting accepted.');
        if (options.onRefresh) await options.onRefresh();
      } catch (err) {
        if (options.onToast) options.onToast(err.message || 'Failed to accept');
      }
    });

    containerEl.querySelector('#resp-btn-tentative')?.addEventListener('click', async () => {
      try {
        await window.ParticipantApi.tentative(meeting.id, {});
        if (options.onToast) options.onToast('Marked tentative.');
        if (options.onRefresh) await options.onRefresh();
      } catch (err) {
        if (options.onToast) options.onToast(err.message || 'Failed to update response');
      }
    });

    const rejectForm = containerEl.querySelector('#resp-reject-form');
    const reschedForm = containerEl.querySelector('#resp-resched-form');

    containerEl.querySelector('#resp-btn-reject-toggle')?.addEventListener('click', () => {
      reschedForm.style.display = 'none';
      rejectForm.style.display = rejectForm.style.display === 'none' ? 'block' : 'none';
    });
    containerEl.querySelector('#resp-reject-cancel')?.addEventListener('click', () => { rejectForm.style.display = 'none'; });
    containerEl.querySelector('#resp-reject-confirm')?.addEventListener('click', async () => {
      try {
        await window.ParticipantApi.reject(meeting.id, {
          message: containerEl.querySelector('#resp-reject-reason').value.trim(),
          notifyOrganizer: containerEl.querySelector('#resp-reject-notify').checked
        });
        if (options.onToast) options.onToast('Response recorded (Rejected).');
        if (options.onRefresh) await options.onRefresh();
      } catch (err) {
        if (options.onToast) options.onToast(err.message || 'Failed to reject');
      }
    });

    containerEl.querySelector('#resp-btn-resched-toggle')?.addEventListener('click', () => {
      rejectForm.style.display = 'none';
      reschedForm.style.display = reschedForm.style.display === 'none' ? 'block' : 'none';
    });
    containerEl.querySelector('#rr-cancel')?.addEventListener('click', () => { reschedForm.style.display = 'none'; });
    containerEl.querySelector('#rr-submit')?.addEventListener('click', async () => {
      try {
        await window.ParticipantApi.createRescheduleRequest(meeting.id, {
          proposedDate: containerEl.querySelector('#rr-date').value,
          proposedStartTime: containerEl.querySelector('#rr-start').value,
          proposedEndTime: containerEl.querySelector('#rr-end').value,
          proposedTimezone: meeting.timezone,
          reason: containerEl.querySelector('#rr-reason').value.trim()
        });
        if (options.onToast) options.onToast('Reschedule proposal sent to organizer.');
        if (options.onRefresh) await options.onRefresh();
      } catch (err) {
        if (options.onToast) options.onToast(err.message || 'Failed to propose reschedule');
      }
    });

    containerEl.querySelector('#resp-btn-comment-jump')?.addEventListener('click', () => {
      if (options.onJumpToComments) options.onJumpToComments();
    });
  }

  return { render };
})();
