/**
 * Brick — Centralized Inbox API Client (inbox-api.js)
 */
window.InboxApi = (function () {
  'use strict';

  const BASE = '/api/inbox';

  async function requestJson(url, options = {}) {
    const method = (options.method || 'GET').toUpperCase();
    const extraHeaders = ['POST', 'PUT', 'PATCH', 'DELETE'].includes(method) && window.Api
      ? window.Api.csrfHeaders(options.headers || {})
      : { ...(options.headers || {}) };
    const res = await fetch(url, {
      credentials: 'same-origin',
      ...options,
      headers: {
        'Content-Type': 'application/json',
        ...extraHeaders
      }
    });
    if (res.status === 204) return null;
    const text = await res.text();
    let data = null;
    try {
      data = text ? JSON.parse(text) : null;
    } catch (_) {
      data = text;
    }
    if (!res.ok) {
      const msg = (data && data.message) ? data.message : `Request failed (HTTP ${res.status})`;
      const err = new Error(msg);
      err.status = res.status;
      throw err;
    }
    return data;
  }

  function buildUrl(path, params = {}) {
    const url = new URL(`${BASE}${path}`, window.location.origin);
    Object.entries(params).forEach(([k, v]) => {
      if (v !== undefined && v !== null && String(v).trim() !== '') {
        url.searchParams.set(k, v);
      }
    });
    return url.toString();
  }

  return {
    getInbox(params) {
      return requestJson(buildUrl('', params));
    },
    getSummary() {
      return requestJson(`${BASE}/summary`);
    },
    getDeadlines(params) {
      return requestJson(buildUrl('/deadlines', params));
    },
    getNotificationDetail(id) {
      return requestJson(`${BASE}/notifications/${encodeURIComponent(id)}`);
    },
    markRead(id) {
      return requestJson(`${BASE}/notifications/${encodeURIComponent(id)}/read`, { method: 'PATCH' });
    },
    markUnread(id) {
      return requestJson(`${BASE}/notifications/${encodeURIComponent(id)}/unread`, { method: 'PATCH' });
    },
    markAllRead(params) {
      return requestJson(buildUrl('/notifications/read-all', params), { method: 'PATCH' });
    },
    archive(id) {
      return requestJson(`${BASE}/notifications/${encodeURIComponent(id)}/archive`, { method: 'PATCH' });
    },
    restore(id) {
      return requestJson(`${BASE}/notifications/${encodeURIComponent(id)}/restore`, { method: 'PATCH' });
    },
    archiveAllRead() {
      return requestJson(`${BASE}/notifications/archive-read`, { method: 'POST' });
    },
    snooze(id, payload) {
      return requestJson(`${BASE}/notifications/${encodeURIComponent(id)}/snooze`, {
        method: 'POST',
        body: JSON.stringify(payload || {})
      });
    },
    unsnooze(id) {
      return requestJson(`${BASE}/notifications/${encodeURIComponent(id)}/snooze`, { method: 'DELETE' });
    },
    muteThread(threadId, payload) {
      return requestJson(`${BASE}/threads/${encodeURIComponent(threadId)}/mute`, {
        method: 'POST',
        body: JSON.stringify(payload || {})
      });
    },
    unmuteThread(threadId) {
      return requestJson(`${BASE}/threads/${encodeURIComponent(threadId)}/mute`, { method: 'DELETE' });
    },
    followEntity(payload) {
      return requestJson(`${BASE}/follows`, {
        method: 'POST',
        body: JSON.stringify(payload)
      });
    },
    unfollowEntity(entityType, entityId) {
      return requestJson(`${BASE}/follows/${encodeURIComponent(entityType)}/${encodeURIComponent(entityId)}`, {
        method: 'DELETE'
      });
    },
    listActions(params) {
      return requestJson(buildUrl('/actions', params));
    },
    getActionDetail(actionId) {
      return requestJson(`${BASE}/actions/${encodeURIComponent(actionId)}`);
    },
    approveAction(actionId, comment) {
      return requestJson(`${BASE}/actions/${encodeURIComponent(actionId)}/approve`, {
        method: 'POST',
        body: JSON.stringify({ comment: comment || '' })
      });
    },
    rejectAction(actionId, comment) {
      return requestJson(`${BASE}/actions/${encodeURIComponent(actionId)}/reject`, {
        method: 'POST',
        body: JSON.stringify({ comment: comment || '' })
      });
    },
    requestChanges(actionId, comment) {
      return requestJson(`${BASE}/actions/${encodeURIComponent(actionId)}/request-changes`, {
        method: 'POST',
        body: JSON.stringify({ comment: comment || '' })
      });
    },
    executeItemAction(itemId, action, comment) {
      return requestJson(`${BASE}/${encodeURIComponent(itemId)}/action`, {
        method: 'POST',
        body: JSON.stringify({ action, comment: comment || '' })
      });
    },
    subscribeStream(onEvent) {
      if (typeof EventSource === 'undefined') return null;
      const source = new EventSource(`${BASE}/stream`);
      ['inbox-item-created', 'inbox-updated', 'inbox-action-completed', 'inbox-snooze-restored', 'personal-message-received', 'personal-request-updated'].forEach(evt => {
        source.addEventListener(evt, (e) => {
          try {
            onEvent(evt, e.data ? JSON.parse(e.data) : {});
          } catch (_) {
            onEvent(evt, {});
          }
        });
      });
      return source;
    }
  };
})();
