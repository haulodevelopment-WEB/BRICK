/**
 * Brick — Personal Inbox API Client (personal-api.js)
 */
window.PersonalApi = (function () {
  'use strict';

  const BASE = '/api/inbox/personal';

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
    listConversations(params) {
      return requestJson(buildUrl('', params));
    },
    getConversation(conversationId) {
      return requestJson(`${BASE}/${encodeURIComponent(conversationId)}`);
    },
    createConversation(payload) {
      const isReq = payload && (payload.messageType === 'REQUEST' || payload.messageType === 'PERSONAL_REQUEST');
      return requestJson(isReq ? `${BASE}/requests` : BASE, {
        method: 'POST',
        body: JSON.stringify(payload)
      });
    },
    sendReply(conversationId, payload) {
      return requestJson(`${BASE}/${encodeURIComponent(conversationId)}/messages`, {
        method: 'POST',
        body: JSON.stringify(payload)
      });
    },
    markRead(conversationId) {
      return requestJson(`${BASE}/${encodeURIComponent(conversationId)}/read`, {
        method: 'PATCH',
        body: JSON.stringify({ read: true })
      });
    },
    markUnread(conversationId) {
      return requestJson(`${BASE}/${encodeURIComponent(conversationId)}/unread`, {
        method: 'PATCH'
      });
    },
    archive(conversationId, archived = true) {
      return requestJson(`${BASE}/${encodeURIComponent(conversationId)}/archive`, {
        method: 'PATCH',
        body: JSON.stringify({ archived })
      });
    },
    mute(conversationId, muted = true) {
      return requestJson(`${BASE}/${encodeURIComponent(conversationId)}/mute`, {
        method: 'PATCH',
        body: JSON.stringify({ muted })
      });
    },
    listRequests(params) {
      return requestJson(buildUrl('/requests', params));
    },
    updateRequestStatus(requestId, status, comment) {
      return requestJson(`${BASE}/requests/${encodeURIComponent(requestId)}`, {
        method: 'PATCH',
        body: JSON.stringify({ status, comment: comment || '' })
      });
    },
    getComposeOptions(params) {
      return requestJson(buildUrl('/compose-options', params));
    },
    async uploadAttachments(conversationId, messageId, files) {
      const list = Array.from(files || []).filter(Boolean);
      if (list.length === 0) return [];
      const formData = new FormData();
      if (messageId) formData.append('messageId', messageId);
      list.forEach(f => formData.append('files', f));
      const uploadHeaders = window.Api ? window.Api.csrfHeaders({}) : {};
      const res = await fetch(`${BASE}/${encodeURIComponent(conversationId)}/attachments`, {
        method: 'POST',
        credentials: 'same-origin',
        headers: uploadHeaders,
        body: formData
      });
      const text = await res.text();
      let data = null;
      try {
        data = text ? JSON.parse(text) : null;
      } catch (_) {
        data = text;
      }
      if (!res.ok) {
        const msg = (data && data.message) ? data.message : `Upload failed (HTTP ${res.status})`;
        throw new Error(msg);
      }
      return data || [];
    }
  };
})();
