/**
 * Brick — Meeting API Client
 */
window.MeetingApi = (function () {
  'use strict';

  function baseRequest(url, options) {
    if (window.Api && typeof window.Api.get === 'function') {
      const m = (options && options.method) || 'GET';
      const body = options && options.body;
      if (m === 'GET') return window.Api.get(url);
      if (m === 'POST') return window.Api.post(url, body);
      if (m === 'PUT') return window.Api.put(url, body);
      if (m === 'PATCH') return window.Api.patch(url, body);
      if (m === 'DELETE') return window.Api.delete(url);
    }
    throw new Error('Api client unavailable');
  }

  return {
    listMeetings(fromDate, toDate) {
      const params = new URLSearchParams();
      if (fromDate) params.set('fromDate', fromDate);
      if (toDate) params.set('toDate', toDate);
      const q = params.toString();
      return baseRequest('/api/meetings' + (q ? '?' + q : ''), { method: 'GET' });
    },
    getMeeting(meetingId) {
      return baseRequest(`/api/meetings/${encodeURIComponent(meetingId)}`, { method: 'GET' });
    },
    createMeeting(payload) {
      return baseRequest('/api/meetings', { method: 'POST', body: payload });
    },
    updateMeeting(meetingId, payload) {
      return baseRequest(`/api/meetings/${encodeURIComponent(meetingId)}`, { method: 'PUT', body: payload });
    },
    cancelMeeting(meetingId, reason) {
      return baseRequest(`/api/meetings/${encodeURIComponent(meetingId)}/cancel`, {
        method: 'POST',
        body: { reason: reason || '' }
      });
    },
    listActivity(meetingId) {
      return baseRequest(`/api/meetings/${encodeURIComponent(meetingId)}/activity`, { method: 'GET' });
    },
    listHistory(meetingId) {
      return baseRequest(`/api/meetings/${encodeURIComponent(meetingId)}/history`, { method: 'GET' });
    },
    addAgendaItem(meetingId, payload) {
      return baseRequest(`/api/meetings/${encodeURIComponent(meetingId)}/agenda`, { method: 'POST', body: payload });
    },
    updateAgendaItem(meetingId, agendaId, payload) {
      return baseRequest(`/api/meetings/${encodeURIComponent(meetingId)}/agenda/${encodeURIComponent(agendaId)}`, {
        method: 'PATCH',
        body: payload
      });
    },
    convertAgendaToTask(meetingId, agendaId, payload) {
      return baseRequest(`/api/meetings/${encodeURIComponent(meetingId)}/agenda/${encodeURIComponent(agendaId)}/convert-task`, {
        method: 'POST',
        body: payload || {}
      });
    },
    listAttachments(meetingId) {
      return baseRequest(`/api/meetings/${encodeURIComponent(meetingId)}/attachments`, { method: 'GET' });
    },
    async uploadAttachment(meetingId, file, commentId) {
      const fd = new FormData();
      fd.append('file', file);
      let url = `/api/meetings/${encodeURIComponent(meetingId)}/attachments`;
      if (commentId) url += `?commentId=${encodeURIComponent(commentId)}`;
      const headers = window.Api ? window.Api.csrfHeaders({}) : {};
      const res = await fetch(url, { method: 'POST', body: fd, headers, credentials: 'same-origin' });
      if (!res.ok) {
        const err = await res.json().catch(() => ({}));
        throw new Error(err.message || `Upload failed (${res.status})`);
      }
      const data = await res.json();
      return (data && typeof data === 'object' && 'data' in data) ? data.data : data;
    },
    searchMentions(query) {
      return baseRequest(`/api/employees/mention-search?q=${encodeURIComponent(query || '')}`, { method: 'GET' });
    },
    getInviteOptions() {
      return baseRequest('/api/meetings/invite-options', { method: 'GET' });
    }
  };
})();
