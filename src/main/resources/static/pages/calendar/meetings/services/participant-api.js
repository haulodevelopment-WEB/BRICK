/**
 * Brick — Meeting Participant & Response API Client
 */
window.ParticipantApi = (function () {
  'use strict';

  return {
    accept(meetingId, payload) {
      return window.Api.post(`/api/meetings/${encodeURIComponent(meetingId)}/accept`, payload || {});
    },
    reject(meetingId, payload) {
      return window.Api.post(`/api/meetings/${encodeURIComponent(meetingId)}/reject`, payload || {});
    },
    tentative(meetingId, payload) {
      return window.Api.post(`/api/meetings/${encodeURIComponent(meetingId)}/tentative`, payload || {});
    },
    getResponseSummary(meetingId) {
      return window.Api.get(`/api/meetings/${encodeURIComponent(meetingId)}/responses`);
    },
    remindPending(meetingId) {
      return window.Api.post(`/api/meetings/${encodeURIComponent(meetingId)}/remind-pending`, {});
    },
    addParticipants(meetingId, payload) {
      return window.Api.post(`/api/meetings/${encodeURIComponent(meetingId)}/participants`, payload);
    },
    removeParticipant(meetingId, userId, reason) {
      const q = reason ? `?reason=${encodeURIComponent(reason)}` : '';
      return window.Api.delete(`/api/meetings/${encodeURIComponent(meetingId)}/participants/${encodeURIComponent(userId)}${q}`);
    },
    createRescheduleRequest(meetingId, payload) {
      return window.Api.post(`/api/meetings/${encodeURIComponent(meetingId)}/reschedule-requests`, payload);
    },
    reviewRescheduleRequest(meetingId, rescheduleId, payload) {
      return window.Api.post(`/api/meetings/${encodeURIComponent(meetingId)}/reschedule-requests/${encodeURIComponent(rescheduleId)}/review`, payload);
    }
  };
})();
