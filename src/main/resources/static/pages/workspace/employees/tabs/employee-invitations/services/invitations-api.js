(function () {
  'use strict';

  async function requestJson(url, options = {}) {
    const headers = window.Api
      ? window.Api.csrfHeaders({ 'Content-Type': 'application/json', ...(options.headers || {}) })
      : { 'Content-Type': 'application/json', ...(options.headers || {}) };
    const res = await fetch(url, { credentials: 'same-origin', ...options, headers });
    const text = await res.text();
    let data = null;
    try { data = text ? JSON.parse(text) : null; } catch (_) { data = text; }
    if (!res.ok) {
      const msg = (data && (data.message || data.error)) || `Request failed (${res.status})`;
      throw new Error(msg);
    }
    return data;
  }

  window.InvitationsApi = {
    list(params = {}) {
      const qs = new URLSearchParams();
      if (window.WorkspaceScopeFilter) {
        window.WorkspaceScopeFilter.appendParams(qs);
      }
      if (params.status) qs.set('status', params.status);
      if (params.search) qs.set('search', params.search);
      if (params.departmentId) qs.set('departmentId', params.departmentId);
      if (params.teamId) qs.set('teamId', params.teamId);
      qs.set('page', String(params.page ?? 0));
      qs.set('size', String(params.size ?? 20));
      return requestJson(`/api/employees/onboarding?${qs.toString()}`);
    },
    createEmployeeDirect(payload) {
      return requestJson('/api/employees', { method: 'POST', body: JSON.stringify(payload) });
    },
    bulkResend(ids) {
      return requestJson('/api/employee-invitations/bulk-resend', {
        method: 'POST',
        body: JSON.stringify({ invitationIds: ids })
      });
    },
    bulkRevoke(ids, reason) {
      return requestJson('/api/employee-invitations/bulk-revoke', {
        method: 'POST',
        body: JSON.stringify({ invitationIds: ids, reason: reason || null })
      });
    },
    loadReferenceData() {
      return Promise.all([
        requestJson('/api/departments').catch(() => []),
        requestJson('/api/teams').catch(() => []),
        requestJson('/api/org-roles').catch(() => ({ roles: [] })),
        requestJson('/api/employees').catch(() => ({ employees: [] }))
      ]);
    }
  };
})();
