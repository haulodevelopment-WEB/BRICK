/**
 * Brick — My Profile API Service (/pages/profile-page/services/profile-api.js)
 * All endpoints resolve strictly from the authenticated user's Spring Security session.
 */
(function (global) {
  'use strict';

  function getCsrfToken() {
    return window.Api && typeof window.Api.getCsrfToken === 'function' ? window.Api.getCsrfToken() : null;
  }

  async function requestWithBody(method, endpoint, bodyObj) {
    const headers = {
      'Accept': 'application/json',
      'Content-Type': 'application/json'
    };
    const token = getCsrfToken();
    if (token) headers['X-XSRF-TOKEN'] = token;

    const res = await fetch(endpoint, {
      method,
      headers,
      credentials: 'same-origin',
      body: bodyObj !== undefined ? JSON.stringify(bodyObj) : undefined
    });

    if (res.status === 401) {
      window.location.href = '/pages/login-register/login/login.html';
      throw new Error('Authentication required');
    }

    const json = await res.json().catch(() => ({}));
    if (!res.ok || json.success === false) {
      throw new Error(json.message || `Request failed (${res.status})`);
    }
    return ('data' in json) ? json.data : json;
  }

  async function uploadFile(endpoint, formData) {
    const buildHeaders = () => {
      const headers = { 'Accept': 'application/json' };
      const token = getCsrfToken();
      if (token) headers['X-XSRF-TOKEN'] = token;
      return headers;
    };

    let res = await fetch(endpoint, {
      method: 'POST',
      headers: buildHeaders(),
      credentials: 'same-origin',
      body: formData
    });

    if (res.status === 403) {
      await fetch('/api/auth/csrf', { credentials: 'same-origin' }).catch(() => {});
      res = await fetch(endpoint, {
        method: 'POST',
        headers: buildHeaders(),
        credentials: 'same-origin',
        body: formData
      });
    }

    if (res.status === 401) {
      window.location.href = '/pages/login-register/login/login.html';
      throw new Error('Authentication required');
    }

    const json = await res.json().catch(() => ({}));
    if (!res.ok || json.success === false) {
      throw new Error(json.message || `Upload failed (${res.status})`);
    }
    return ('data' in json) ? json.data : json;
  }

  function buildOverviewQuery(params = {}) {
    const q = new URLSearchParams();
    if (params.period) q.set('period', params.period);
    if (params.period === 'CUSTOM' && params.from) q.set('from', params.from);
    if (params.period === 'CUSTOM' && params.to) q.set('to', params.to);
    if (params.projectId) q.set('projectId', params.projectId);
    if (params.priority && params.priority !== 'ALL') q.set('priority', params.priority);
    if (params.status && params.status !== 'ALL') q.set('status', params.status);
    if (params.billable === true || params.billable === false) q.set('billable', String(params.billable));
    const s = q.toString();
    return s ? `?${s}` : '';
  }

  global.ProfileApi = {
    getProfile: () => Api.get('/api/me/profile'),
    updateProfile: (payload) => Api.put('/api/me/profile', payload),
    uploadAvatar: (fileOrBlob, fileName = 'avatar.png') => {
      const fd = new FormData();
      fd.append('file', fileOrBlob, fileName);
      return uploadFile('/api/me/profile/avatar', fd);
    },
    removeAvatar: () => Api.delete('/api/me/profile/avatar'),

    getOverview: () => Api.get('/api/me/overview'),
    getPersonalOverview: (params = {}) => Api.get(`/api/me/overview/personal${buildOverviewQuery(params)}`),
    getOverviewProjects: (params = {}) => Api.get(`/api/me/overview/projects${buildOverviewQuery(params)}`),
    getOverviewTasks: (params = {}) => Api.get(`/api/me/overview/tasks${buildOverviewQuery(params)}`),
    getOverviewTime: (params = {}) => Api.get(`/api/me/overview/time${buildOverviewQuery(params)}`),
    getOverviewTrends: (params = {}) => Api.get(`/api/me/overview/trends${buildOverviewQuery(params)}`),
    getCompletedProjects: (params = {}) => Api.get(`/api/me/overview/completed-projects${buildOverviewQuery(params)}`),
    getCompletedTasks: (params = {}) => Api.get(`/api/me/overview/completed-tasks${buildOverviewQuery(params)}`),
    getOverviewWorkload: (params = {}) => {
      const q = new URLSearchParams();
      if (params.projectId) q.set('projectId', params.projectId);
      if (params.priority && params.priority !== 'ALL') q.set('priority', params.priority);
      const s = q.toString();
      return Api.get(`/api/me/overview/workload${s ? `?${s}` : ''}`);
    },
    logTimeEntry: (payload) => Api.post('/api/me/overview/time-entries', payload),
    approveTimesheet: (id) => Api.post(`/api/me/overview/timesheets/${encodeURIComponent(id)}/approve`, {}),
    getProfessional: () => Api.get('/api/me/professional'),

    addSkill: (payload) => Api.post('/api/me/professional/skills', payload),
    deleteSkill: (id) => Api.delete(`/api/me/professional/skills/${encodeURIComponent(id)}`),
    addCertification: (payload) => Api.post('/api/me/professional/certifications', payload),
    deleteCertification: (id) => Api.delete(`/api/me/professional/certifications/${encodeURIComponent(id)}`),
    addEducation: (payload) => Api.post('/api/me/professional/education', payload),
    deleteEducation: (id) => Api.delete(`/api/me/professional/education/${encodeURIComponent(id)}`),
    addExperience: (payload) => Api.post('/api/me/professional/experience', payload),
    deleteExperience: (id) => Api.delete(`/api/me/professional/experience/${encodeURIComponent(id)}`),
    addLanguage: (payload) => Api.post('/api/me/professional/languages', payload),
    deleteLanguage: (id) => Api.delete(`/api/me/professional/languages/${encodeURIComponent(id)}`),

    getProjects: () => Api.get('/api/me/projects'),
    getTasks: (filter = 'ALL') => Api.get(`/api/me/tasks?filter=${encodeURIComponent(filter)}`),
    getMeetings: (filter = 'ALL') => Api.get(`/api/me/meetings?filter=${encodeURIComponent(filter)}`),
    getDocuments: () => Api.get('/api/me/documents'),
    getActivity: (dateRange = 'ALL', category = 'ALL') =>
      Api.get(`/api/me/activity?dateRange=${encodeURIComponent(dateRange)}&category=${encodeURIComponent(category)}`),

    getSecurityStatus: () => Api.get('/api/me/security/status'),
    changePassword: (payload) => Api.post('/api/me/security/change-password', payload),
    getSessions: () => Api.get('/api/me/security/sessions'),
    terminateSession: (id, currentPassword) =>
      requestWithBody('DELETE', `/api/me/security/sessions/${encodeURIComponent(id)}`, { currentPassword }),
    revokeOtherSessions: (currentPassword) =>
      Api.post('/api/me/security/sessions/revoke-others', { currentPassword }),
    toggleTwoFactor: (currentPassword, enabled) =>
      Api.put('/api/me/security/two-factor', { currentPassword, enabled }),
    updateRecovery: (payload) => Api.put('/api/me/security/recovery', payload),
    getLoginHistory: (limit = 40) => Api.get(`/api/me/security/login-history?limit=${limit}`),

    getLoginActivityMonthly: (month) =>
      Api.get(`/api/profile/me/login-activity${month ? `?month=${encodeURIComponent(month)}` : ''}`),
    getLoginActivityDay: (date) =>
      Api.get(`/api/profile/me/login-activity/days/${encodeURIComponent(date)}`),
    getLoginActivityLifetime: () => Api.get('/api/profile/me/login-activity/lifetime'),
    getLoginActivityRecent: (page = 0, size = 10) =>
      Api.get(`/api/profile/me/login-activity/recent?page=${Number(page)}&size=${Number(size)}`),
    getProfileSessions: () => Api.get('/api/profile/me/sessions'),
    revokeProfileSession: (id, currentPassword = null) =>
      requestWithBody('DELETE', `/api/profile/me/sessions/${encodeURIComponent(id)}`, currentPassword ? { currentPassword } : undefined),

    getPreferences: () => Api.get('/api/me/preferences'),
    updatePreferences: (payload) => Api.put('/api/me/preferences', payload),

    getPrivacy: () => Api.get('/api/profile/me/privacy'),
    updatePrivacy: (payload) => Api.put('/api/profile/me/privacy', payload),
    getTeamRoleContext: () => Api.get('/api/me/role-context/team'),
    getDepartmentRoleContext: () => Api.get('/api/me/role-context/department'),
    getOrganizationRoleContext: () => Api.get('/api/me/role-context/organization'),
    getHrRoleContext: () => Api.get('/api/me/role-context/hr')
  };

  const EYE_OPEN_SVG = '<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z"></path><circle cx="12" cy="12" r="3"></circle></svg>';
  const EYE_OFF_SVG = '<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M17.94 17.94A10.07 10.07 0 0 1 12 20c-7 0-11-8-11-8a18.45 18.45 0 0 1 5.06-5.94M9.9 4.24A9.12 9.12 0 0 1 12 4c7 0 11 8 11 8a18.5 18.5 0 0 1-2.16 3.19m-6.72-1.07a3 3 0 1 1-4.24-4.24"></path><line x1="1" y1="1" x2="23" y2="23"></line></svg>';

  global.ProfileUi = {
    passwordFieldHtml({ id, placeholder = '', autocomplete = 'current-password', minlength = null, required = true }) {
      const attrs = [
        `id="${escapeHtml(id)}"`,
        'type="password"',
        'class="profile-input"',
        `autocomplete="${escapeHtml(autocomplete)}"`,
        placeholder ? `placeholder="${escapeHtml(placeholder)}"` : '',
        minlength ? `minlength="${Number(minlength)}"` : '',
        required ? 'required' : ''
      ].filter(Boolean).join(' ');

      return `
        <div class="profile-password-wrap">
          <input ${attrs}>
          <button type="button" class="profile-pw-toggle" data-toggle-pw="${escapeHtml(id)}" aria-label="Show password" aria-pressed="false" title="Show password">
            ${EYE_OPEN_SVG}
          </button>
        </div>
      `;
    },
    bindPasswordToggles(root) {
      if (!root) return;
      root.querySelectorAll('[data-toggle-pw]').forEach((btn) => {
        btn.addEventListener('click', () => {
          const input = root.querySelector(`#${CSS.escape(btn.dataset.togglePw)}`);
          if (!input) return;
          const revealing = input.type === 'password';
          input.type = revealing ? 'text' : 'password';
          btn.setAttribute('aria-pressed', revealing ? 'true' : 'false');
          btn.setAttribute('aria-label', revealing ? 'Hide password' : 'Show password');
          btn.title = revealing ? 'Hide password' : 'Show password';
          btn.innerHTML = revealing ? EYE_OFF_SVG : EYE_OPEN_SVG;
        });
      });
    }
  };
})(window);
