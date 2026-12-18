/**
 * Brick — Participant List, Organizer Response Dashboard & Reschedule Review
 */
window.ParticipantList = (function () {
  'use strict';

  function statusBadge(status) {
    const map = {
      ACCEPTED: { cls: 'badge-green', label: 'Accepted' },
      REJECTED: { cls: 'badge-red', label: 'Rejected' },
      TENTATIVE: { cls: 'badge-amber', label: 'Tentative' },
      PENDING: { cls: 'badge-slate', label: 'Pending' },
      RESCHEDULE_REQUESTED: { cls: 'badge-purple', label: 'Reschedule Proposed' },
      CANCELLED: { cls: 'badge-red', label: 'Cancelled' }
    };
    const info = map[status] || { cls: 'badge-slate', label: status || 'Pending' };
    return `<span class="status-pill ${info.cls}">${window.EmployeeMention.escapeHtml(info.label)}</span>`;
  }

  function render(containerEl, meeting, options = {}) {
    if (!containerEl || !meeting) return;
    const esc = window.EmployeeMention.escapeHtml;
    const renderAvatar = window.EmployeeMention.renderAvatar;
    const summary = meeting.responseSummary || {};
    const participants = summary.participants || meeting.participants || [];
    const reschedules = (meeting.rescheduleRequests || []).filter(r => r.status === 'PENDING');

    containerEl.innerHTML = `
      <div class="resp-dashboard-stats">
        <div class="resp-stat-card"><span>Total Invited</span><strong>${summary.totalInvited || 0}</strong></div>
        <div class="resp-stat-card green"><span>Accepted</span><strong>${summary.acceptedCount || 0}</strong></div>
        <div class="resp-stat-card slate"><span>Pending</span><strong>${summary.pendingCount || 0}</strong></div>
        <div class="resp-stat-card amber"><span>Tentative</span><strong>${summary.tentativeCount || 0}</strong></div>
        <div class="resp-stat-card red"><span>Rejected</span><strong>${summary.rejectedCount || 0}</strong></div>
      </div>

      ${meeting.canManageParticipants && meeting.status === 'SCHEDULED' ? `
        <div class="organizer-controls-bar">
          <button type="button" class="btn-brick-outline" id="btn-remind-pending">Remind Pending Attendees (${summary.pendingCount || 0})</button>
          <button type="button" class="btn-brick-lime" id="btn-toggle-add-attendees">+ Invite More Employees</button>
        </div>
        <div id="inline-add-attendees-box" class="inline-panel-box" style="display:none;">
          <div id="inline-add-selector"></div>
          <div class="inline-actions-right">
            <button type="button" class="btn-brick-ghost" id="btn-cancel-add-attendees">Cancel</button>
            <button type="button" class="btn-brick-lime" id="btn-confirm-add-attendees">Send Invitations</button>
          </div>
        </div>
      ` : ''}

      ${reschedules.length ? `
        <div class="reschedule-requests-section">
          <h4>Pending Reschedule Proposals</h4>
          ${reschedules.map(rr => `
            <div class="reschedule-card">
              <div class="reschedule-card-main">
                <strong>${esc(rr.requestedByName)}</strong> proposed
                <span class="proposed-slot">${esc(rr.proposedDate)} · ${esc(rr.proposedStartTime)}–${esc(rr.proposedEndTime)} (${esc(rr.proposedTimezone)})</span>
                <p>${esc(rr.reason)}</p>
              </div>
              ${meeting.canEdit ? `
                <div class="reschedule-card-actions">
                  <button type="button" class="btn-brick-lime btn-sm" data-approve-resched="${esc(rr.id)}">Confirm &amp; Reschedule</button>
                  <button type="button" class="btn-brick-ghost btn-sm" data-decline-resched="${esc(rr.id)}">Decline</button>
                </div>
              ` : ''}
            </div>
          `).join('')}
        </div>
      ` : ''}

      <div class="participants-table-list">
        ${participants.map(p => `
          <div class="participant-row">
            <div class="participant-left">
              ${renderAvatar(p, 'mp-avatar')}
              <div>
                <div class="participant-name-line">
                  <strong>${esc(p.fullName)}</strong>
                  <span class="role-badge role-${esc((p.participantRole || 'REQUIRED').toLowerCase())}">${esc(p.participantRole)}</span>
                </div>
                <div class="participant-sub">${esc(p.jobTitle || '')}${p.departmentName ? ' · ' + esc(p.departmentName) : ''} · ${esc(p.email || '')}</div>
                ${p.responseMessage ? `<div class="participant-note">Note: "${esc(p.responseMessage)}"</div>` : ''}
              </div>
            </div>
            <div class="participant-right">
              ${statusBadge(p.responseStatus)}
              ${meeting.canManageParticipants && p.participantRole !== 'ORGANIZER' && meeting.status === 'SCHEDULED' ? `
                <button type="button" class="btn-remove-part" data-remove-user="${esc(p.userId)}" title="Remove participant">&times;</button>
              ` : ''}
            </div>
          </div>
        `).join('')}
      </div>
    `;

    const remindBtn = containerEl.querySelector('#btn-remind-pending');
    if (remindBtn) {
      remindBtn.addEventListener('click', async () => {
        remindBtn.disabled = true;
        try {
          const res = await window.ParticipantApi.remindPending(meeting.id);
          if (options.onToast) options.onToast(`Reminder sent to ${res.remindedCount || 0} pending attendee(s).`);
          if (options.onRefresh) await options.onRefresh();
        } catch (err) {
          if (options.onToast) options.onToast(err.message || 'Failed to send reminders');
        } finally {
          remindBtn.disabled = false;
        }
      });
    }

    const addBox = containerEl.querySelector('#inline-add-attendees-box');
    const toggleAddBtn = containerEl.querySelector('#btn-toggle-add-attendees');
    let addSelector = null;
    if (toggleAddBtn && addBox) {
      toggleAddBtn.addEventListener('click', async () => {
        const show = addBox.style.display === 'none';
        addBox.style.display = show ? 'block' : 'none';
        if (show && !addSelector) {
          const existingIds = new Set(participants.map(p => String(p.userId)));
          const inviteOpts = await window.MeetingApi.getInviteOptions();
          const emps = (inviteOpts.employees || []).filter(e => !existingIds.has(String(e.userId)));
          addSelector = window.AttendeeSelector.create(containerEl.querySelector('#inline-add-selector'), emps, {
            teams: inviteOpts.teams || [],
            departments: inviteOpts.departments || []
          });
        }
      });
      containerEl.querySelector('#btn-cancel-add-attendees')?.addEventListener('click', () => {
        addBox.style.display = 'none';
      });
      containerEl.querySelector('#btn-confirm-add-attendees')?.addEventListener('click', async () => {
        if (!addSelector) return;
        const requiredUserIds = addSelector.getRequiredIds();
        const optionalUserIds = addSelector.getOptionalIds();
        const requiredTeamIds = addSelector.getRequiredTeamIds();
        const optionalTeamIds = addSelector.getOptionalTeamIds();
        const requiredDepartmentIds = addSelector.getRequiredDepartmentIds();
        const optionalDepartmentIds = addSelector.getOptionalDepartmentIds();
        if (!addSelector.hasAnySelection()) {
          if (options.onToast) options.onToast('Select at least one employee, team, or department to invite.');
          return;
        }
        try {
          await window.ParticipantApi.addParticipants(meeting.id, {
            requiredUserIds,
            optionalUserIds,
            requiredTeamIds,
            optionalTeamIds,
            requiredDepartmentIds,
            optionalDepartmentIds
          });
          if (options.onToast) options.onToast('Additional invitations sent.');
          if (options.onRefresh) await options.onRefresh();
        } catch (err) {
          if (options.onToast) options.onToast(err.message || 'Failed to add participants');
        }
      });
    }

    containerEl.querySelectorAll('[data-remove-user]').forEach(btn => {
      btn.addEventListener('click', async () => {
        const uid = btn.getAttribute('data-remove-user');
        try {
          await window.ParticipantApi.removeParticipant(meeting.id, uid, 'Removed by organizer');
          if (options.onToast) options.onToast('Participant removed.');
          if (options.onRefresh) await options.onRefresh();
        } catch (err) {
          if (options.onToast) options.onToast(err.message || 'Failed to remove participant');
        }
      });
    });

    containerEl.querySelectorAll('[data-approve-resched]').forEach(btn => {
      btn.addEventListener('click', async () => {
        const rrId = btn.getAttribute('data-approve-resched');
        try {
          await window.ParticipantApi.reviewRescheduleRequest(meeting.id, rrId, {
            decision: 'APPROVE',
            requireReconfirmation: true,
            reviewNote: 'Confirmed new schedule'
          });
          if (options.onToast) options.onToast('Meeting rescheduled and participants notified.');
          if (options.onRefresh) await options.onRefresh();
        } catch (err) {
          if (options.onToast) options.onToast(err.message || 'Failed to approve reschedule');
        }
      });
    });

    containerEl.querySelectorAll('[data-decline-resched]').forEach(btn => {
      btn.addEventListener('click', async () => {
        const rrId = btn.getAttribute('data-decline-resched');
        try {
          await window.ParticipantApi.reviewRescheduleRequest(meeting.id, rrId, {
            decision: 'DECLINE',
            reviewNote: 'Original meeting time retained'
          });
          if (options.onToast) options.onToast('Reschedule request declined.');
          if (options.onRefresh) await options.onRefresh();
        } catch (err) {
          if (options.onToast) options.onToast(err.message || 'Failed to decline reschedule');
        }
      });
    });
  }

  return { render, statusBadge };
})();
