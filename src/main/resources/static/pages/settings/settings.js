/**
 * Brick — Workspace Settings Controller (settings.js)
 * Path: pages/settings/settings.js
 *
 * Responsibilities:
 * 1. Mounts sidebar and navbar fragments & marks "#nav-settings" as active in lavender
 * 2. Fetches live workspace settings from `/api/settings/data`
 * 3. Binds organisation details, dropdown selectors, and edit modal
 * 4. Binds people & access list, invite modal, role changes, and removals
 * 5. Binds roles & access 2x2 grid and module permissions matrix modal
 * 6. Binds connected services with live toggle via `/api/settings/integrations/{code}/toggle`
 * 7. Binds security & activity policies with modal and live toggle
 * 8. Implements smooth secondary navigation switching
 */

(function () {
  'use strict';

  let currentUser = null;
  let settingsData = null;
  let hierarchyData = null;
  let accessLevelsData = [];
  let selectedMemberId = null;
  let selectedPolicyKey = null;
  let selectedRoleId = null;
  let selectedRoleCategory = 'ORGANIZATION';
  let selectedHierarchyRoleCode = 'role-admin';

  function escHtml(str) {
    return String(str ?? '')
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  function csrfHeaders(extra = {}) {
    return window.Api ? window.Api.csrfHeaders(extra) : { ...extra };
  }

  /* ── Fragment Loader ────────────────────────────────────────────────────── */
  async function loadFragment(url, mountId) {
    try {
      const res = await fetch(url);
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      const html = await res.text();
      const mount = document.getElementById(mountId);
      if (mount) mount.innerHTML = html;
    } catch (err) {
      console.error(`Failed to load fragment ${url}:`, err);
    }
  }

  /* ── Toast Utility ──────────────────────────────────────────────────────── */
  function showToast(message) {
    const toast = document.getElementById('toast-notification');
    const msg = document.getElementById('toast-message');
    if (!toast || !msg) return;
    msg.textContent = message;
    toast.style.display = 'block';
    setTimeout(() => {
      toast.style.display = 'none';
    }, 2800);
  }

  /* ── Modal Helpers ──────────────────────────────────────────────────────── */
  function openModal(modalId) {
    const modal = document.getElementById(modalId);
    if (modal) {
      modal.style.display = 'flex';
      modal.setAttribute('aria-hidden', 'false');
    }
  }

  function closeModal(modalId) {
    const modal = document.getElementById(modalId);
    if (modal) {
      modal.style.display = 'none';
      modal.setAttribute('aria-hidden', 'true');
    }
  }

  /* ── Fetch & Hydrate Settings ───────────────────────────────────────────── */
  async function loadDepartmentOptions() {
    const select = document.getElementById('select-member-dept');
    if (!select) return;
    const prev = select.value;
    try {
      const res = await fetch('/api/departments');
      if (!res.ok) return;
      const depts = await res.json();
      const esc = (s) => String(s ?? '').replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
      const opts = ['<option value="">Unassigned / Select department</option>'];
      if (Array.isArray(depts)) {
        depts.forEach(d => {
          if (d && d.name) {
            opts.push(`<option value="${esc(d.name)}">${esc(d.name)}</option>`);
          }
        });
      }
      select.innerHTML = opts.join('');
      if (prev) select.value = prev;
    } catch (err) {
      console.warn('Could not load department options:', err);
    }
  }

  function isPersonalWorkspace() {
    const raw = String(currentUser?.accountType || document.documentElement.dataset.accountType || 'ORGANIZATION').toUpperCase();
    return raw === 'PERSONAL';
  }

  function applyPersonalSettingsLayout() {
    const personal = isPersonalWorkspace();
    const subtitle = document.querySelector('.settings-subtitle');
    if (subtitle) {
      subtitle.textContent = personal
        ? 'Personal workspace preferences, timezone, and working hours.'
        : 'Organisation configuration and management.';
    }
    const label01 = document.querySelector('#section-general .settings-card-label');
    if (label01) {
      label01.textContent = personal ? '01 / WORKSPACE IDENTITY' : '01 / ORGANISATION IDENTITY';
    }
    const orgUrlLink = document.getElementById('org-url-display');
    if (orgUrlLink) orgUrlLink.style.display = personal ? 'none' : '';
    const langGroup = document.getElementById('select-language')?.closest('.org-selector-group');
    if (langGroup) langGroup.style.display = personal ? 'none' : '';
    const weekGroup = document.getElementById('select-week-starts')?.closest('.org-selector-group');
    if (weekGroup) weekGroup.style.display = personal ? 'none' : '';
    const whRow = document.getElementById('personal-working-hours-row');
    if (whRow) whRow.style.display = personal ? '' : 'none';
    const p4bCard = document.getElementById('personal-phase4b-card');
    if (p4bCard) p4bCard.style.display = personal ? '' : 'none';
    const convCard = document.getElementById('personal-convert-card');
    if (convCard) convCard.style.display = personal ? '' : 'none';
    const duPolicy = document.getElementById('section-daily-update-policy');
    if (duPolicy) duPolicy.style.display = personal ? 'none' : '';

    ['people', 'roles'].forEach((sec) => {
      const btn = document.querySelector(`.settings-nav-item[data-section="${sec}"]`);
      if (btn) btn.style.display = personal ? 'none' : '';
    });

    ['edit-org-type-group', 'edit-org-url-group', 'edit-org-initials-group'].forEach((id) => {
      const el = document.getElementById(id);
      if (el) el.style.display = personal ? 'none' : '';
    });
  }

  async function savePersonalWorkspaceSettings(partial) {
    try {
      const res = await fetch('/api/me/workspace-settings', {
        method: 'PUT',
        credentials: 'same-origin',
        headers: csrfHeaders({ 'Content-Type': 'application/json' }),
        body: JSON.stringify(partial)
      });
      const json = await res.json().catch(() => ({}));
      if (!res.ok) {
        throw new Error(json.message || `HTTP ${res.status}`);
      }
      const data = json.data || json;
      if (settingsData && settingsData.organization) {
        settingsData.organization.name = data.workspaceName || settingsData.organization.name;
        settingsData.organization.timezone = data.timezone || settingsData.organization.timezone;
        settingsData.organization.workingHoursStart = data.workingHoursStart;
        settingsData.organization.workingHoursEnd = data.workingHoursEnd;
      }
      renderOrgIdentity(settingsData.organization);
      const wsNameEl = document.getElementById('sidebar-workspace-name');
      if (wsNameEl && data.workspaceName) wsNameEl.textContent = data.workspaceName;
      showToast('Workspace settings saved.');
      return true;
    } catch (err) {
      showToast(err.message || 'Could not save workspace settings.');
      return false;
    }
  }

  async function loadSettingsData() {
    applyPersonalSettingsLayout();
    const personal = isPersonalWorkspace();
    try {
      if (personal) {
        const [dataRes, personalWsRes] = await Promise.all([
          fetch('/api/settings/data', { credentials: 'same-origin' }),
          fetch('/api/me/workspace-settings', { credentials: 'same-origin' })
        ]);
        if (!dataRes.ok) throw new Error(`HTTP ${dataRes.status}`);
        settingsData = await dataRes.json();
        if (personalWsRes.ok) {
          const pJson = await personalWsRes.json();
          const pData = pJson.data || pJson;
          if (settingsData.organization) {
            settingsData.organization.name = pData.workspaceName || settingsData.organization.name;
            settingsData.organization.type = 'Personal workspace';
            settingsData.organization.timezone = pData.timezone || settingsData.organization.timezone;
            settingsData.organization.workingHoursStart = pData.workingHoursStart || '09:00';
            settingsData.organization.workingHoursEnd = pData.workingHoursEnd || '18:00';
          }
          const chkEl = document.getElementById('toggle-daily-checkin');
          const remEl = document.getElementById('input-checkin-reminder-time');
          const nudgeEl = document.getElementById('input-review-nudge-days');
          const notifEl = document.getElementById('toggle-desktop-notifications');
          if (chkEl) chkEl.checked = !!pData.dailyCheckinEnabled;
          if (remEl && pData.dailyCheckinReminderTime) remEl.value = pData.dailyCheckinReminderTime;
          if (nudgeEl && pData.reviewNudgeDays != null) nudgeEl.value = String(pData.reviewNudgeDays);
          if (notifEl) notifEl.checked = pData.desktopNotifications !== false;
          const savePrefsBtn = document.getElementById('btn-save-personal-prefs');
          if (savePrefsBtn && !savePrefsBtn.dataset.bound) {
            savePrefsBtn.dataset.bound = '1';
            savePrefsBtn.addEventListener('click', () => {
              const days = Math.max(1, Math.min(14, parseInt(nudgeEl?.value || '3', 10) || 3));
              savePersonalWorkspaceSettings({
                dailyCheckinEnabled: !!chkEl?.checked,
                dailyCheckinReminderTime: remEl?.value || '17:00',
                reviewNudgeDays: days,
                desktopNotifications: !!notifEl?.checked
              });
            });
          }
        }
        renderAllSettings();
        return;
      }

      const [res, hierarchyRes, accessLevelsRes] = await Promise.all([
        fetch('/api/settings/data', { credentials: 'same-origin' }),
        fetch('/api/settings/hierarchy-roles', { credentials: 'same-origin' }).catch(() => null),
        fetch('/api/access-levels', { credentials: 'same-origin' }).catch(() => null)
      ]);
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      settingsData = await res.json();
      if (hierarchyRes && hierarchyRes.ok) {
        hierarchyData = await hierarchyRes.json();
      }
      if (accessLevelsRes && accessLevelsRes.ok) {
        accessLevelsData = await accessLevelsRes.json();
      }
      renderAllSettings();
      await loadDepartmentOptions();
    } catch (err) {
      console.error('Failed to load settings data from database:', err);
      showToast('Failed to load settings from server. Please retry.');
    }
  }

  /* ── Render Master ──────────────────────────────────────────────────────── */
  function renderAllSettings() {
    if (!settingsData) return;
    renderOrgIdentity(settingsData.organization);
    if (!isPersonalWorkspace()) {
      renderMembers(settingsData.members);
      renderRoles(settingsData.roles);
      renderHierarchyWorkbench();
    }
    renderIntegrations(settingsData.integrations);
    renderSecurityPolicies(settingsData.securityPolicies);
  }

  /* ── 1. Organisation Identity ───────────────────────────────────────────── */
  function renderOrgIdentity(org) {
    if (!org) return;
    const badge = document.getElementById('org-avatar-badge');
    const name = document.getElementById('org-name-display');
    const type = document.getElementById('org-type-display');
    const urlText = document.getElementById('org-url-text');
    const urlDisplay = document.getElementById('org-url-display');

    if (badge) badge.textContent = org.logoInitials || 'WS';
    if (name) name.textContent = org.name || 'Workspace';
    if (type) type.textContent = org.type || 'Organisation workspace';
    if (urlText) urlText.textContent = org.url || 'workspace.brick.app';
    if (urlDisplay && org.url) {
      urlDisplay.href = org.url.startsWith('http') ? org.url : `https://${org.url}`;
    }

    // Dropdown selectors
    const tzSelect = document.getElementById('select-timezone');
    const langSelect = document.getElementById('select-language');
    const weekSelect = document.getElementById('select-week-starts');

    if (tzSelect && org.timezone) tzSelect.value = org.timezone;
    if (langSelect && org.language) langSelect.value = org.language;
    if (weekSelect && org.weekStartsOn) weekSelect.value = org.weekStartsOn;

    const whStart = document.getElementById('input-working-hours-start');
    const whEnd = document.getElementById('input-working-hours-end');
    if (whStart && org.workingHoursStart) whStart.value = org.workingHoursStart;
    if (whEnd && org.workingHoursEnd) whEnd.value = org.workingHoursEnd;
  }

  /* ── 2. People & Access ─────────────────────────────────────────────────── */
  function renderMembers(members) {
    const container = document.getElementById('members-list-container');
    if (!container) return;
    container.innerHTML = '';

    if (!members || members.length === 0) {
      container.innerHTML = '<div style="color: var(--dash-text-muted); font-size: 0.8125rem;">No members registered yet.</div>';
      return;
    }

    members.forEach(m => {
      const row = document.createElement('div');
      row.className = 'member-row';

      const themeClass = m.theme ? `avatar-theme-${escHtml(m.theme)}` : 'avatar-theme-default';
      const isAdmin = m.role && m.role.toLowerCase().includes('admin');
      const badgeClass = isAdmin ? 'member-role-badge--admin' : 'member-role-badge--member';

      row.innerHTML = `
        <div class="member-profile-info">
          <div class="member-avatar ${themeClass}">${escHtml(m.initials || 'PK')}</div>
          <span class="member-name">${escHtml(m.fullName)}</span>
        </div>
        <div class="member-actions-meta">
          <span class="member-role-badge ${badgeClass}">${escHtml(m.role || 'Member')}</span>
          <button type="button" class="btn-member-more" data-member-id="${escHtml(m.id)}" data-member-name="${escHtml(m.fullName)}" aria-label="Member actions">•••</button>
        </div>
      `;
      container.appendChild(row);
    });
  }

  /* ── 3. Roles & Permissions ─────────────────────────────────────────────── */
  function renderRoles(roles) {
    const container = document.getElementById('roles-grid-container');
    if (!container) return;
    container.innerHTML = '';

    if (!roles || roles.length === 0) return;

    const iconMap = {
      shield: `<svg class="role-tile-icon" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"></path></svg>`,
      users: `<svg class="role-tile-icon" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2"></path><circle cx="9" cy="7" r="4"></circle><path d="M23 21v-2a4 4 0 0 0-3-3.87"></path><path d="M16 3.13a4 4 0 0 1 0 7.75"></path></svg>`,
      user: `<svg class="role-tile-icon" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M20 21v-2a4 4 0 0 0-4-4H8a4 4 0 0 0-4 4v2"></path><circle cx="12" cy="7" r="4"></circle></svg>`,
      'user-check': `<svg class="role-tile-icon" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M16 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2"></path><circle cx="8.5" cy="7" r="4"></circle><polyline points="17 11 19 13 23 9"></polyline></svg>`
    };

    roles.forEach(r => {
      const tile = document.createElement('div');
      tile.className = 'role-tile';
      tile.setAttribute('role', 'button');
      tile.setAttribute('tabindex', '0');
      tile.dataset.roleId = r.id;

      const iconSvg = iconMap[r.icon] || iconMap.shield;

      tile.innerHTML = `
        <div>
          <div class="role-tile-header">
            <div class="role-tile-title-group">
              ${iconSvg}
              <span class="role-tile-name">${escHtml(r.name)}.</span>
            </div>
            <span class="role-tile-arrow">&#8594;</span>
          </div>
          <p class="role-tile-desc">${escHtml(r.description || '')}</p>
        </div>
      `;

      tile.addEventListener('click', () => openRolePermissionsModal(r));
      container.appendChild(tile);
    });
  }

  /* ── 4. Connected Services (Integrations) ────────────────────────────────── */
  function renderIntegrations(integrations) {
    const container = document.getElementById('integrations-list-container');
    if (!container) return;
    container.innerHTML = '';

    if (!integrations || integrations.length === 0) return;

    integrations.forEach(item => {
      const row = document.createElement('div');
      row.className = 'integration-item';
      row.dataset.code = item.code;

      const badgeClass = item.code === 'google' ? 'icon-badge-google' : item.code === 'microsoft' ? 'icon-badge-microsoft' : 'icon-badge-figma';
      const statusClass = item.connected ? 'status-pill--connected' : 'status-pill--available';
      const statusIcon = item.connected ? '✓' : '○';

      row.innerHTML = `
        <div class="integration-info-group">
          <div class="integration-icon-badge ${badgeClass}">${escHtml(item.iconLetter || 'I')}</div>
          <div>
            <div class="integration-name">${escHtml(item.name)}</div>
            <div class="integration-desc">${escHtml(item.description)}</div>
          </div>
        </div>
        <div class="integration-status-wrap">
          <button type="button" class="status-pill ${statusClass}" data-toggle-code="${escHtml(item.code)}">
            ${statusIcon} ${escHtml(item.statusText || (item.connected ? 'Connected' : 'Available'))}
          </button>
          <span class="item-arrow">&#8250;</span>
        </div>
      `;

      const toggleBtn = row.querySelector('[data-toggle-code]');
      if (toggleBtn) {
        toggleBtn.addEventListener('click', (e) => {
          e.stopPropagation();
          toggleIntegration(item.code);
        });
      }

      row.addEventListener('click', () => {
        toggleIntegration(item.code);
      });

      container.appendChild(row);
    });
  }

  async function toggleIntegration(code) {
    try {
      const res = await fetch(`/api/settings/integrations/${encodeURIComponent(code)}/toggle`, {
        method: 'POST',
        credentials: 'same-origin',
        headers: csrfHeaders()
      });
      if (!res.ok) {
        const err = await res.json().catch(() => ({}));
        throw new Error(err.message || `HTTP ${res.status}`);
      }
      const updated = await res.json();
      showToast(`${updated.name} is now ${updated.connected ? 'connected' : 'disconnected'}.`);
      await loadSettingsData();
    } catch (err) {
      console.error('Failed to toggle integration:', err);
      showToast(err.message || 'Could not update integration status.');
    }
  }

  /* ── 5. Security Policies ───────────────────────────────────────────────── */
  function renderSecurityPolicies(policies) {
    const container = document.getElementById('security-list-container');
    if (!container) return;
    container.innerHTML = '';

    if (!policies || policies.length === 0) return;

    const iconMap = {
      access: `<svg class="security-icon" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><rect x="3" y="11" width="18" height="11" rx="2" ry="2"></rect><path d="M7 11V7a5 5 0 0 1 10 0v4"></path></svg>`,
      auth: `<svg class="security-icon" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="m21 2-2 2m-6 6 7 7-3 3-7-7"></path><circle cx="7.5" cy="15.5" r="5.5"></circle></svg>`,
      audit: `<svg class="security-icon" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="12" r="10"></circle><polyline points="12 6 12 12 16 14"></polyline><path d="M3.05 11a9 9 0 0 1 .5-2m1.9-3.2A9 9 0 0 1 11 3.05"></path></svg>`,
      data: `<svg class="security-icon" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><ellipse cx="12" cy="5" rx="9" ry="3"></ellipse><path d="M21 12c0 1.66-4 3-9 3s-9-1.34-9-3"></path><path d="M3 5v14c0 1.66 4 3 9 3s9-1.34 9-3V5"></path></svg>`
    };

    policies.forEach(p => {
      const row = document.createElement('div');
      row.className = 'security-row';
      row.dataset.key = p.policyKey;

      const iconSvg = iconMap[p.policyKey] || iconMap.access;

      row.innerHTML = `
        <div class="security-info-group">
          ${iconSvg}
          <div>
            <div class="security-title">${escHtml(p.title)}</div>
            <div class="security-desc">${escHtml(p.description)}</div>
          </div>
        </div>
        <span class="item-arrow">&#8250;</span>
      `;

      row.addEventListener('click', () => openSecurityPolicyModal(p));
      container.appendChild(row);
    });
  }

  /* ── Role Permissions Modal Matrix ──────────────────────────────────────── */
  function openRolePermissionsModal(role) {
    selectedRoleId = role.id;
    const title = document.getElementById('role-modal-title');
    const desc = document.getElementById('role-modal-desc');
    const matrix = document.getElementById('permissions-matrix-container');

    if (title) title.textContent = `${role.name} Permissions`;
    if (desc) desc.textContent = role.description;

    if (matrix) {
      const modules = (hierarchyData && Array.isArray(hierarchyData.modules) && hierarchyData.modules.length)
        ? hierarchyData.modules
        : ['Settings', 'Projects', 'Team', 'Departments', 'Documents'];
      let html = `
        <table class="matrix-table">
          <thead>
            <tr>
              <th>Module</th>
              <th>View</th>
              <th>Create</th>
              <th>Edit</th>
              <th>Delete</th>
            </tr>
          </thead>
          <tbody>
      `;

      modules.forEach(mod => {
        const perms = (role.modulePermissions && role.modulePermissions[mod]) || { view: false, create: false, edit: false, delete: false };
        html += `
          <tr>
            <td><strong>${escHtml(mod)}</strong></td>
            <td><input type="checkbox" class="matrix-checkbox" data-module="${escHtml(mod)}" data-action="view" ${perms.view ? 'checked' : ''}></td>
            <td><input type="checkbox" class="matrix-checkbox" data-module="${escHtml(mod)}" data-action="create" ${perms.create ? 'checked' : ''}></td>
            <td><input type="checkbox" class="matrix-checkbox" data-module="${escHtml(mod)}" data-action="edit" ${perms.edit ? 'checked' : ''}></td>
            <td><input type="checkbox" class="matrix-checkbox" data-module="${escHtml(mod)}" data-action="delete" ${perms.delete ? 'checked' : ''}></td>
          </tr>
        `;
      });

      html += '</tbody></table>';
      matrix.innerHTML = html;
    }

    openModal('modal-role-permissions');
  }

  /* ── 3B. Hierarchy RBAC Workbench Rendering ─────────────────────────────── */
  function renderHierarchyWorkbench() {
    if (!hierarchyData) return;

    const authorityPill = document.getElementById('rbac-current-authority-pill');
    if (authorityPill) {
      authorityPill.textContent = `Role: ${hierarchyData.currentUserRole || 'MEMBER'}`;
    }
    const transferBtn = document.getElementById('btn-open-transfer-ownership');
    if (transferBtn) {
      transferBtn.style.display = hierarchyData.canTransferOwnership ? '' : 'none';
    }

    renderAccessLevelsStrip();
    renderHierarchyRoleCards();
    renderHierarchyMatrix();
    populateRbacDropdowns();
    renderManagerScopesTable();
    renderOverridesTable();
    renderRoleAuditTable();
  }

  function renderAccessLevelsStrip() {
    const strip = document.getElementById('access-levels-strip');
    if (!strip) return;
    if (!Array.isArray(accessLevelsData) || accessLevelsData.length === 0) {
      strip.innerHTML = '<span class="rbac-empty-text">L1–L5 hierarchy definitions loaded from workspace policy.</span>';
      return;
    }
    strip.innerHTML = accessLevelsData.map(al => `
      <div class="access-level-chip" title="${escHtml(al.description || '')}">
        <span class="access-level-code">${escHtml(al.code)}</span>
        <div class="access-level-meta">
          <strong>${escHtml(al.name)}</strong>
          <span>${escHtml(al.scopeType)}</span>
        </div>
      </div>
    `).join('');
  }

  function renderHierarchyRoleCards() {
    const grid = document.getElementById('hierarchy-roles-grid');
    if (!grid || !hierarchyData) return;

    const roles = (hierarchyData.roles || []).filter(r => r.roleCategory === selectedRoleCategory);
    if (roles.length === 0) {
      grid.innerHTML = '<div class="rbac-empty-text">No roles configured in this category.</div>';
      return;
    }

    if (!roles.some(r => r.roleCode === selectedHierarchyRoleCode)) {
      selectedHierarchyRoleCode = roles[0].roleCode;
    }

    grid.innerHTML = roles.map(r => {
      const selectedClass = r.roleCode === selectedHierarchyRoleCode ? 'is-selected' : '';
      return `
        <div class="role-tile ${selectedClass}" role="button" tabindex="0" data-hierarchy-role="${escHtml(r.roleCode)}">
          <div>
            <div class="role-tile-header">
              <div class="role-tile-title-group">
                <span class="role-tile-name">${escHtml(r.roleName)}.</span>
              </div>
              <span class="role-tile-arrow">&#8594;</span>
            </div>
            <p class="role-tile-desc">${escHtml(r.description || '')}</p>
          </div>
          <div class="role-tile-meta">
            <span>${escHtml(String(r.memberCount ?? 0))} active</span>
            <span>${r.editable ? 'Configurable' : 'Locked'}</span>
          </div>
        </div>
      `;
    }).join('');

    grid.querySelectorAll('[data-hierarchy-role]').forEach(card => {
      card.addEventListener('click', () => {
        selectedHierarchyRoleCode = card.getAttribute('data-hierarchy-role');
        renderHierarchyRoleCards();
        renderHierarchyMatrix();
      });
    });
  }

  function renderHierarchyMatrix() {
    if (!hierarchyData) return;
    const role = (hierarchyData.roles || []).find(r => r.roleCode === selectedHierarchyRoleCode)
      || (hierarchyData.roles || [])[0];
    if (!role) return;

    const titleEl = document.getElementById('matrix-role-title');
    const descEl = document.getElementById('matrix-role-desc');
    const lockBadge = document.getElementById('matrix-lock-badge');
    const saveBtn = document.getElementById('btn-save-hierarchy-matrix');
    const container = document.getElementById('hierarchy-matrix-container');

    if (titleEl) titleEl.textContent = `${role.roleName} (${role.roleCategory})`;
    if (descEl) descEl.textContent = role.description || '';
    if (lockBadge) lockBadge.style.display = role.editable ? 'none' : '';
    if (saveBtn) saveBtn.style.display = role.editable ? '' : 'none';
    if (!container) return;

    const modules = hierarchyData.modules || [];
    const disabledAttr = role.editable ? '' : 'disabled';
    const rowsHtml = modules.map(mod => {
      const p = (role.modulePermissions && role.modulePermissions[mod]) || {};
      return `
        <tr>
          <td><strong>${escHtml(mod)}</strong></td>
          <td><input type="checkbox" class="hierarchy-matrix-cb" data-module="${escHtml(mod)}" data-action="view" ${p.view ? 'checked' : ''} ${disabledAttr}></td>
          <td><input type="checkbox" class="hierarchy-matrix-cb" data-module="${escHtml(mod)}" data-action="create" ${p.create ? 'checked' : ''} ${disabledAttr}></td>
          <td><input type="checkbox" class="hierarchy-matrix-cb" data-module="${escHtml(mod)}" data-action="edit" ${p.edit ? 'checked' : ''} ${disabledAttr}></td>
          <td><input type="checkbox" class="hierarchy-matrix-cb" data-module="${escHtml(mod)}" data-action="delete" ${p.delete ? 'checked' : ''} ${disabledAttr}></td>
        </tr>
      `;
    }).join('');

    container.innerHTML = `
      <table class="rbac-matrix-table">
        <thead>
          <tr>
            <th>Module</th>
            <th>View</th>
            <th>Create</th>
            <th>Edit</th>
            <th>Delete</th>
          </tr>
        </thead>
        <tbody>${rowsHtml}</tbody>
      </table>
    `;
  }

  function populateRbacDropdowns() {
    if (!hierarchyData) return;
    const members = hierarchyData.members || [];

    const mgrSelect = document.getElementById('scope-manager-select');
    if (mgrSelect) {
      const prev = mgrSelect.value;
      const managers = members.filter(m => String(m.orgRole || '').toUpperCase() === 'MANAGER');
      mgrSelect.innerHTML = managers.length
        ? '<option value="">Select Manager...</option>' + managers.map(m => `<option value="${escHtml(m.userId)}">${escHtml(m.fullName)} (${escHtml(m.email)})</option>`).join('')
        : '<option value="">No users with MANAGER role yet</option>';
      if (prev) mgrSelect.value = prev;
    }

    syncManagerScopeTargets();

    const ovUser = document.getElementById('override-user-select');
    if (ovUser) {
      const prev = ovUser.value;
      ovUser.innerHTML = '<option value="">Select active user...</option>'
        + members.filter(m => String(m.orgRole || '').toUpperCase() !== 'OWNER')
            .map(m => `<option value="${escHtml(m.userId)}">${escHtml(m.fullName)} (${escHtml(m.orgRole)})</option>`).join('');
      if (prev) ovUser.value = prev;
    }

    const ovMod = document.getElementById('override-module-select');
    if (ovMod) {
      const prev = ovMod.value;
      ovMod.innerHTML = (hierarchyData.modules || []).map(mod => `<option value="${escHtml(mod)}">${escHtml(mod)}</option>`).join('');
      if (prev) ovMod.value = prev;
    }

    const transferSelect = document.getElementById('transfer-target-user');
    if (transferSelect) {
      transferSelect.innerHTML = '<option value="">Select active member...</option>'
        + members.filter(m => String(m.orgRole || '').toUpperCase() !== 'OWNER')
            .map(m => `<option value="${escHtml(m.userId)}">${escHtml(m.fullName)} — ${escHtml(m.email)} (${escHtml(m.orgRole)})</option>`).join('');
    }

    const accessUser = document.getElementById('access-user-select');
    if (accessUser) {
      const prev = accessUser.value;
      accessUser.innerHTML = '<option value="">Select active user...</option>'
        + members.map(m => `<option value="${escHtml(m.userId)}">${escHtml(m.fullName)} (${escHtml(m.orgRole)})</option>`).join('');
      if (prev) accessUser.value = prev;
    }

    const accessDept = document.getElementById('access-dept-select');
    if (accessDept) {
      const prev = accessDept.value;
      const depts = hierarchyData.departments || [];
      accessDept.innerHTML = '<option value="">Select department...</option>'
        + depts.map(d => `<option value="${escHtml(d.id)}">${escHtml(d.name)}</option>`).join('');
      if (prev) accessDept.value = prev;
    }

    const accessTeam = document.getElementById('access-team-select');
    if (accessTeam) {
      const prev = accessTeam.value;
      const teams = hierarchyData.teams || [];
      accessTeam.innerHTML = '<option value="">Select team...</option>'
        + teams.map(t => `<option value="${escHtml(t.id)}">${escHtml(t.name)}${t.subtitle ? ' (' + escHtml(t.subtitle) + ')' : ''}</option>`).join('');
      if (prev) accessTeam.value = prev;
    }

    syncAccessAssignmentFields();
    syncOverrideScopeTargets();
  }

  function syncAccessAssignmentFields() {
    const levelSel = document.getElementById('access-level-select');
    const deptGroup = document.getElementById('access-dept-group');
    const teamGroup = document.getElementById('access-team-group');
    if (!levelSel) return;
    const val = levelSel.value;
    if (deptGroup) deptGroup.style.display = val === 'L3' ? '' : 'none';
    if (teamGroup) teamGroup.style.display = val === 'L2' ? '' : 'none';
  }

  function syncOverrideScopeTargets() {
    const scopeSel = document.getElementById('override-scope-type-select');
    const targetGroup = document.getElementById('override-scope-target-group');
    const targetSel = document.getElementById('override-scope-target-select');
    if (!scopeSel || !targetSel || !hierarchyData) return;

    const st = scopeSel.value;
    if (st === 'BUSINESS_UNIT' || st === 'PERSONAL') {
      if (targetGroup) targetGroup.style.display = 'none';
      targetSel.innerHTML = '<option value="">Not required</option>';
      targetSel.required = false;
      return;
    }
    if (targetGroup) targetGroup.style.display = '';
    targetSel.required = true;
    const items = st === 'DEPARTMENT' ? (hierarchyData.departments || [])
      : st === 'TEAM' ? (hierarchyData.teams || [])
      : (hierarchyData.projects || []);
    targetSel.innerHTML = items.length
      ? '<option value="">Select target...</option>' + items.map(it => `<option value="${escHtml(it.id)}">${escHtml(it.name)}${it.subtitle ? ' (' + escHtml(it.subtitle) + ')' : ''}</option>`).join('')
      : `<option value="">No active ${st.toLowerCase()}s found</option>`;
  }

  function syncManagerScopeTargets() {
    const typeSelect = document.getElementById('scope-type-select');
    const targetGroup = document.getElementById('scope-target-group');
    const targetSelect = document.getElementById('scope-target-select');
    if (!typeSelect || !targetSelect || !hierarchyData) return;

    const st = typeSelect.value;
    if (st === 'ORGANIZATION') {
      if (targetGroup) targetGroup.style.display = 'none';
      targetSelect.innerHTML = '<option value="">Entire Organization</option>';
      targetSelect.required = false;
      return;
    }

    if (targetGroup) targetGroup.style.display = '';
    targetSelect.required = true;
    const items = st === 'DEPARTMENT' ? (hierarchyData.departments || [])
      : st === 'TEAM' ? (hierarchyData.teams || [])
      : (hierarchyData.projects || []);
    targetSelect.innerHTML = items.length
      ? '<option value="">Select target...</option>' + items.map(it => `<option value="${escHtml(it.id)}">${escHtml(it.name)}${it.subtitle ? ' (' + escHtml(it.subtitle) + ')' : ''}</option>`).join('')
      : `<option value="">No active ${st.toLowerCase()}s found</option>`;
  }

  function renderManagerScopesTable() {
    const tbody = document.getElementById('manager-scopes-tbody');
    if (!tbody || !hierarchyData) return;
    const scopes = hierarchyData.managerScopes || [];
    if (scopes.length === 0) {
      tbody.innerHTML = '<tr><td colspan="5" class="rbac-empty-text">No explicit manager scope assignments yet.</td></tr>';
      return;
    }
    tbody.innerHTML = scopes.map(s => {
      const caps = [
        s.canManageWork ? 'Work' : null,
        s.canApproveRequests ? 'Approve' : null,
        s.canViewAttendance ? 'Private HR' : null
      ].filter(Boolean).join(', ') || 'View';
      return `
        <tr>
          <td><strong>${escHtml(s.managerName)}</strong><br><span style="color:var(--dash-text-muted);">${escHtml(s.managerEmail)}</span></td>
          <td><span class="rbac-pill">${escHtml(s.scopeType)}</span></td>
          <td>${escHtml(s.targetName)}</td>
          <td>${escHtml(caps)}</td>
          <td><button type="button" class="btn-danger-outline btn-revoke-scope" data-scope-id="${escHtml(s.id)}">Revoke</button></td>
        </tr>
      `;
    }).join('');

    tbody.querySelectorAll('.btn-revoke-scope').forEach(btn => {
      btn.addEventListener('click', async () => {
        const scopeId = btn.getAttribute('data-scope-id');
        if (!scopeId) return;
        const res = await fetch(`/api/settings/manager-scopes/${encodeURIComponent(scopeId)}`, {
          method: 'DELETE',
          credentials: 'same-origin',
          headers: csrfHeaders()
        });
        if (res.ok) {
          showToast('Manager scope revoked.');
          await loadSettingsData();
        } else {
          const err = await res.json().catch(() => ({}));
          showToast(err.message || 'Could not revoke manager scope.');
        }
      });
    });
  }

  function renderOverridesTable() {
    const tbody = document.getElementById('overrides-tbody');
    if (!tbody || !hierarchyData) return;
    const overrides = hierarchyData.overrides || [];
    if (overrides.length === 0) {
      tbody.innerHTML = '<tr><td colspan="8" class="rbac-empty-text">No custom user overrides configured.</td></tr>';
      return;
    }
    tbody.innerHTML = overrides.map(o => {
      const pillCls = o.effect === 'REVOKE' ? 'rbac-pill--revoke' : 'rbac-pill--grant';
      const scopeLabel = `${o.scopeType || 'BUSINESS_UNIT'}${o.scopeTargetName ? ' · ' + o.scopeTargetName : ''}`;
      const expText = o.expiresAt ? new Date(o.expiresAt).toLocaleDateString() : 'Never';
      return `
        <tr>
          <td><strong>${escHtml(o.userName)}</strong><br><span style="color:var(--dash-text-muted);">${escHtml(o.userEmail)}</span></td>
          <td>${escHtml(o.moduleName)}</td>
          <td>${escHtml(o.actionName)}</td>
          <td><span class="rbac-pill">${escHtml(scopeLabel)}</span></td>
          <td><span class="rbac-pill ${pillCls}">${escHtml(o.effect)}</span></td>
          <td>${escHtml(expText)}</td>
          <td>${escHtml(o.reason || '—')}</td>
          <td><button type="button" class="btn-danger-outline btn-revoke-override" data-override-id="${escHtml(o.id)}">Revoke</button></td>
        </tr>
      `;
    }).join('');

    tbody.querySelectorAll('.btn-revoke-override').forEach(btn => {
      btn.addEventListener('click', async () => {
        const id = btn.getAttribute('data-override-id');
        if (!id) return;
        const res = await fetch(`/api/settings/overrides/${encodeURIComponent(id)}`, {
          method: 'DELETE',
          credentials: 'same-origin',
          headers: csrfHeaders()
        });
        if (res.ok) {
          showToast('User permission override revoked.');
          await loadSettingsData();
        } else {
          const err = await res.json().catch(() => ({}));
          showToast(err.message || 'Could not revoke override.');
        }
      });
    });
  }

  function renderRoleAuditTable() {
    const tbody = document.getElementById('role-audit-tbody');
    if (!tbody || !hierarchyData) return;
    const logs = hierarchyData.auditLogs || [];
    if (logs.length === 0) {
      tbody.innerHTML = '<tr><td colspan="4" class="rbac-empty-text">No role or permission audit events yet.</td></tr>';
      return;
    }
    tbody.innerHTML = logs.map(a => {
      const ts = a.createdAt ? new Date(a.createdAt).toLocaleString() : '—';
      return `
        <tr>
          <td><strong>${escHtml(a.actorName || a.actorEmail || 'System')}</strong><br><span style="color:var(--dash-text-muted);">${escHtml(a.actorRole || '')}</span></td>
          <td><span class="rbac-pill">${escHtml(a.action)}</span></td>
          <td>${escHtml(a.reason || a.afterState || 'Updated')}</td>
          <td style="white-space:nowrap;">${escHtml(ts)}</td>
        </tr>
      `;
    }).join('');
  }

  /* ── Security Policy Modal ──────────────────────────────────────────────── */
  function openSecurityPolicyModal(policy) {
    selectedPolicyKey = policy.policyKey;
    const title = document.getElementById('policy-modal-title');
    const desc = document.getElementById('policy-modal-desc');
    const toggle = document.getElementById('policy-active-toggle');
    const code = document.getElementById('policy-meta-code');

    if (title) title.textContent = policy.title;
    if (desc) desc.textContent = policy.description;
    if (toggle) toggle.checked = !!policy.enabled;
    if (code) {
      try {
        const parsed = JSON.parse(policy.configJson || '{}');
        code.textContent = JSON.stringify(parsed, null, 2);
      } catch (e) {
        code.textContent = policy.configJson || '{}';
      }
    }

    openModal('modal-security-policy');
  }

  async function toggleSecurityPolicySave() {
    if (!selectedPolicyKey) return;
    try {
      const res = await fetch(`/api/settings/security/${encodeURIComponent(selectedPolicyKey)}/toggle`, {
        method: 'POST',
        credentials: 'same-origin',
        headers: csrfHeaders()
      });
      if (!res.ok) {
        const err = await res.json().catch(() => ({}));
        throw new Error(err.message || `HTTP ${res.status}`);
      }
      const updated = await res.json();
      closeModal('modal-security-policy');
      showToast(`${updated.title} updated successfully.`);
      await loadSettingsData();
    } catch (err) {
      console.error('Failed to toggle policy:', err);
      closeModal('modal-security-policy');
      showToast(err.message || 'Could not update security policy.');
    }
  }

  /* ── Dropdown Selectors Auto-Save ───────────────────────────────────────── */
  async function persistOrganizationField(field, value) {
    if (!settingsData || !settingsData.organization) return;
    const payload = {
      name: settingsData.organization.name,
      type: settingsData.organization.type,
      url: settingsData.organization.url,
      logoInitials: settingsData.organization.logoInitials,
      timezone: settingsData.organization.timezone,
      language: settingsData.organization.language,
      weekStartsOn: settingsData.organization.weekStartsOn
    };
    payload[field] = value;

    try {
      const res = await fetch('/api/settings/organization', {
        method: 'PUT',
        credentials: 'same-origin',
        headers: csrfHeaders({ 'Content-Type': 'application/json' }),
        body: JSON.stringify(payload)
      });
      if (!res.ok) {
        const err = await res.json().catch(() => ({}));
        throw new Error(err.message || `HTTP ${res.status}`);
      }
      settingsData.organization = await res.json();
      renderOrgIdentity(settingsData.organization);
      showToast('Settings saved automatically.');
    } catch (err) {
      console.warn('Auto-save failed:', err);
      showToast(err.message || 'Could not save settings.');
    }
  }

  async function loadDailyUpdatePolicyCard() {
    const mount = document.getElementById('settings-daily-update-policy-mount');
    if (!mount) return;
    try {
      const res = await fetch('/api/daily-updates/policies');
      if (!res.ok) throw new Error('Could not load policy');
      const p = await res.json();
      const ro = p.canEditPolicy ? '' : 'disabled';
      mount.innerHTML = `
        <form id="form-du-policy" style="display:flex; flex-direction:column; gap:0.85rem;">
          <div style="display:grid; grid-template-columns:repeat(auto-fit, minmax(170px, 1fr)); gap:0.75rem;">
            <div>
              <label class="form-label" for="du-pol-days">Working Days</label>
              <input id="du-pol-days" class="form-input" ${ro} value="${escHtml(p.workingDays || 'MON,TUE,WED,THU,FRI')}">
            </div>
            <div>
              <label class="form-label" for="du-pol-rem">Reminder Time</label>
              <input id="du-pol-rem" class="form-input" ${ro} value="${escHtml(p.reminderTime || '16:30')}">
            </div>
            <div>
              <label class="form-label" for="du-pol-dead">Submission Deadline</label>
              <input id="du-pol-dead" class="form-input" ${ro} value="${escHtml(p.submissionDeadlineTime || '17:30')}">
            </div>
            <div>
              <label class="form-label" for="du-pol-late">Late Threshold</label>
              <input id="du-pol-late" class="form-input" ${ro} value="${escHtml(p.lateThresholdTime || '17:31')}">
            </div>
          </div>
          <div style="display:flex; flex-wrap:wrap; gap:1rem; font-size:0.8125rem;">
            <label><input type="checkbox" id="du-pol-edit" ${p.allowEditAfterSubmit ? 'checked' : ''} ${ro}> Allow revisions after submit</label>
            <label><input type="checkbox" id="du-pol-plan" ${p.requireTomorrowPlan ? 'checked' : ''} ${ro}> Require tomorrow's plan</label>
            <label><input type="checkbox" id="du-pol-work" ${p.requireCompletedOrProgress ? 'checked' : ''} ${ro}> Require completed or in-progress work</label>
          </div>
          ${p.canEditPolicy ? `
            <div>
              <button type="submit" class="btn-save-primary" style="padding:0.5rem 1.1rem; background:#111; color:#fff; border:none; border-radius:8px; font-weight:700; cursor:pointer;">Save Reporting Policy</button>
            </div>` : `<div style="font-size:0.75rem; color:var(--dash-text-muted);">Only Organization Owners and Admins can modify reporting policies.</div>`}
        </form>
      `;
      const form = document.getElementById('form-du-policy');
      if (form && p.canEditPolicy) {
        form.addEventListener('submit', async (ev) => {
          ev.preventDefault();
          const payload = {
            workingDays: document.getElementById('du-pol-days').value,
            reminderTime: document.getElementById('du-pol-rem').value,
            submissionDeadlineTime: document.getElementById('du-pol-dead').value,
            lateThresholdTime: document.getElementById('du-pol-late').value,
            escalationTime: p.escalationTime || '10:00',
            reportingFrequency: p.reportingFrequency || 'DAILY',
            allowEditAfterSubmit: document.getElementById('du-pol-edit').checked,
            requireApproval: !!p.requireApproval,
            requireTomorrowPlan: document.getElementById('du-pol-plan').checked,
            requireCompletedOrProgress: document.getElementById('du-pol-work').checked
          };
          const saveRes = await fetch('/api/daily-updates/policies', {
            method: 'PUT',
            headers: window.Api?.csrfHeaders ? window.Api.csrfHeaders({ 'Content-Type': 'application/json' }) : { 'Content-Type': 'application/json' },
            body: JSON.stringify(payload)
          });
          if (saveRes.ok) {
            showToast('Daily Update reporting policy saved.');
          } else {
            const err = await saveRes.json().catch(() => ({}));
            showToast(err.message || 'Could not save policy.');
          }
        });
      }
    } catch (_) {
      mount.textContent = 'Could not load Daily Update reporting policy.';
    }
  }

  /* ── Tab Switching Helper ─────────────────────────────────────────────────── */
  function switchTab(sectionKey) {
    const validTabs = ['general', 'people', 'roles', 'integrations', 'security', 'notifications'];
    const personal = isPersonalWorkspace();
    let tab = validTabs.includes(sectionKey) ? sectionKey : 'general';
    const isBlockedPersonalTab = personal && (tab === 'people' || tab === 'roles');

    // 1. Update secondary nav buttons
    const navItems = document.querySelectorAll('.settings-nav-item');
    navItems.forEach(b => {
      if (b.dataset.section === tab && !isBlockedPersonalTab) {
        b.classList.add('active');
      } else {
        b.classList.remove('active');
      }
    });

    // 2. Hide all tab panes, show active pane
    const panes = document.querySelectorAll('.settings-tab-pane');
    panes.forEach(p => {
      p.classList.remove('active');
      p.style.display = 'none';
    });

    if (isBlockedPersonalTab) {
      const blockedPane = document.getElementById(`tab-pane-${tab}`);
      if (blockedPane) {
        blockedPane.innerHTML = `
          <section class="settings-card" role="alert" style="text-align:center;padding:2.5rem 2rem;">
            <div class="settings-card-label" style="margin-bottom:0.5rem;">PERSONAL WORKSPACE</div>
            <h3 class="card-heading" style="margin-bottom:0.5rem;">This section isn\u2019t available for personal accounts.</h3>
            <p style="font-size:0.875rem;color:var(--dash-text-muted);margin:0 0 1.25rem;">People, roles, and access controls are only available in organization workspaces.</p>
            <button type="button" class="btn-submit-lime" id="btn-back-to-general-settings">Back to General Settings</button>
          </section>
        `;
        blockedPane.style.display = 'block';
        blockedPane.classList.add('active');
        document.getElementById('btn-back-to-general-settings')?.addEventListener('click', () => switchTab('general'));
      }
      return;
    }

    const activePane = document.getElementById(`tab-pane-${tab}`);
    if (activePane) {
      activePane.style.display = 'block';
      activePane.classList.add('active');
    }

    if (tab === 'notifications' && window.BrickNotificationPrefs) {
      const notifMount = document.getElementById('settings-notifications-mount');
      if (notifMount) {
        window.BrickNotificationPrefs.mount(notifMount, {
          compact: false,
          onToast: showToast
        });
      }
    }
    if (tab === 'notifications' && !personal) {
      loadDailyUpdatePolicyCard();
    }

    // 3. Update URL hash
    try {
      history.replaceState(null, '', `#${tab}`);
    } catch (e) {}
  }

  /* ── Event Bindings ─────────────────────────────────────────────────────── */
  function bindEvents() {
    // 1. Secondary Settings Nav Buttons (Tab Switching)
    const navItems = document.querySelectorAll('.settings-nav-item');
    navItems.forEach(btn => {
      btn.addEventListener('click', (e) => {
        e.preventDefault();
        const sectionKey = btn.dataset.section;
        switchTab(sectionKey);
      });
    });

    // Hashchange listener for direct link navigation
    window.addEventListener('hashchange', () => {
      const h = window.location.hash ? window.location.hash.substring(1) : 'general';
      switchTab(h);
    });

    // 2. Organization / Personal Workspace Selectors Change Handlers
    const tzSelect = document.getElementById('select-timezone');
    if (tzSelect) {
      tzSelect.addEventListener('change', (e) => {
        if (isPersonalWorkspace()) {
          savePersonalWorkspaceSettings({ timezone: e.target.value });
        } else {
          persistOrganizationField('timezone', e.target.value);
        }
      });
    }

    const whStartInput = document.getElementById('input-working-hours-start');
    const whEndInput = document.getElementById('input-working-hours-end');
    const saveWorkingHours = () => {
      if (!isPersonalWorkspace() || !whStartInput || !whEndInput) return;
      savePersonalWorkspaceSettings({
        workingHoursStart: whStartInput.value,
        workingHoursEnd: whEndInput.value
      });
    };
    if (whStartInput) whStartInput.addEventListener('change', saveWorkingHours);
    if (whEndInput) whEndInput.addEventListener('change', saveWorkingHours);

    const langSelect = document.getElementById('select-language');
    if (langSelect) langSelect.addEventListener('change', (e) => persistOrganizationField('language', e.target.value));

    const weekSelect = document.getElementById('select-week-starts');
    if (weekSelect) weekSelect.addEventListener('change', (e) => persistOrganizationField('weekStartsOn', e.target.value));

    // 3. Edit Org Details Modal
    const btnEditOrg = document.getElementById('btn-edit-org');
    if (btnEditOrg) {
      btnEditOrg.addEventListener('click', () => {
        if (settingsData && settingsData.organization) {
          document.getElementById('input-org-name').value = settingsData.organization.name || '';
          document.getElementById('input-org-type').value = settingsData.organization.type || '';
          document.getElementById('input-org-url').value = settingsData.organization.url || '';
          document.getElementById('input-org-initials').value = settingsData.organization.logoInitials || '';
        }
        openModal('modal-edit-org');
      });
    }

    const formEditOrg = document.getElementById('form-edit-org');
    if (formEditOrg) {
      formEditOrg.addEventListener('submit', async (e) => {
        e.preventDefault();
        if (isPersonalWorkspace()) {
          const ok = await savePersonalWorkspaceSettings({
            workspaceName: document.getElementById('input-org-name').value.trim()
          });
          if (ok) closeModal('modal-edit-org');
          return;
        }
        const payload = {
          name: document.getElementById('input-org-name').value.trim(),
          type: document.getElementById('input-org-type').value.trim(),
          url: document.getElementById('input-org-url').value.trim(),
          logoInitials: document.getElementById('input-org-initials').value.trim().toUpperCase()
        };

        try {
          const res = await fetch('/api/settings/organization', {
            method: 'PUT',
            credentials: 'same-origin',
            headers: csrfHeaders({ 'Content-Type': 'application/json' }),
            body: JSON.stringify(payload)
          });
          if (!res.ok) {
            const err = await res.json().catch(() => ({}));
            throw new Error(err.message || `HTTP ${res.status}`);
          }
          settingsData.organization = await res.json();
          renderOrgIdentity(settingsData.organization);
          closeModal('modal-edit-org');
          showToast('Organisation details updated.');
        } catch (err) {
          console.error('Failed to update org:', err);
          showToast(err.message || 'Could not update organisation details.');
        }
      });
    }

    // 4. Direct Employee Creation redirect
    const btnOpenInvite = document.getElementById('btn-open-invite');
    if (btnOpenInvite) {
      btnOpenInvite.addEventListener('click', () => {
        window.location.href = '/pages/workspace/employees/employees.html';
      });
    }

    // 5. Global Modal Close Buttons (data-close-modal)
    document.addEventListener('click', (e) => {
      const closeBtn = e.target.closest('[data-close-modal]');
      if (closeBtn) {
        const modalId = closeBtn.getAttribute('data-close-modal');
        closeModal(modalId);
      }

      // Close modals on backdrop click
      if (e.target.classList.contains('modal-backdrop')) {
        e.target.style.display = 'none';
        e.target.setAttribute('aria-hidden', 'true');
      }
    });

    // 6. Security Policy Save button
    const btnSavePolicy = document.getElementById('btn-toggle-policy-save');
    if (btnSavePolicy) {
      btnSavePolicy.addEventListener('click', toggleSecurityPolicySave);
    }

    // 7. Role Permissions Save button
    const btnSaveRole = document.getElementById('btn-save-role-permissions');
    if (btnSaveRole) {
      btnSaveRole.addEventListener('click', async () => {
        if (!selectedRoleId) {
          closeModal('modal-role-permissions');
          return;
        }
        const modulePermissions = {};
        const checkboxes = document.querySelectorAll('#permissions-matrix-container .matrix-checkbox');
        checkboxes.forEach(cb => {
          const mod = cb.getAttribute('data-module');
          const action = cb.getAttribute('data-action');
          if (mod && action) {
            if (!modulePermissions[mod]) modulePermissions[mod] = {};
            modulePermissions[mod][action] = cb.checked;
          }
        });

        try {
          const res = await fetch(`/api/settings/roles/${selectedRoleId}/permissions`, {
            method: 'PUT',
            credentials: 'same-origin',
            headers: csrfHeaders({ 'Content-Type': 'application/json' }),
            body: JSON.stringify({ modulePermissions })
          });
          if (res.ok) {
            const updatedRole = await res.json();
            if (settingsData && settingsData.roles) {
              const idx = settingsData.roles.findIndex(r => r.id === selectedRoleId);
              if (idx >= 0) settingsData.roles[idx] = updatedRole;
            }
            showToast('Role permissions saved to database.');
          } else {
            showToast('Failed to save role permissions.');
          }
        } catch (e) {
          console.error(e);
          showToast('Network error while saving permissions.');
        }
        closeModal('modal-role-permissions');
      });
    }

    // 8. Org More Menu Dropdown
    const btnOrgMore = document.getElementById('btn-org-more');
    const orgMoreMenu = document.getElementById('org-more-menu');
    if (btnOrgMore && orgMoreMenu) {
      btnOrgMore.addEventListener('click', (e) => {
        e.stopPropagation();
        orgMoreMenu.style.display = orgMoreMenu.style.display === 'none' ? 'block' : 'none';
      });

      document.getElementById('btn-copy-url').addEventListener('click', () => {
        const url = settingsData && settingsData.organization ? settingsData.organization.url : 'workspace.brick.app';
        navigator.clipboard.writeText(url);
        orgMoreMenu.style.display = 'none';
        showToast('Workspace URL copied to clipboard.');
      });

      document.getElementById('btn-export-data').addEventListener('click', () => {
        orgMoreMenu.style.display = 'none';
        const dataStr = "data:text/json;charset=utf-8," + encodeURIComponent(JSON.stringify(settingsData, null, 2));
        const downloadAnchor = document.createElement('a');
        downloadAnchor.setAttribute("href", dataStr);
        downloadAnchor.setAttribute("download", "workspace_settings.json");
        document.body.appendChild(downloadAnchor);
        downloadAnchor.click();
        downloadAnchor.remove();
        showToast('Settings exported as JSON.');
      });
    }

    // 9. Member Action Menu Popover
    const memberActionMenu = document.getElementById('member-action-menu');
    document.addEventListener('click', (e) => {
      const moreBtn = e.target.closest('.btn-member-more');
      if (moreBtn) {
        e.stopPropagation();
        selectedMemberId = moreBtn.dataset.memberId;
        const rect = moreBtn.getBoundingClientRect();
        memberActionMenu.style.top = `${rect.bottom + window.scrollY + 4}px`;
        memberActionMenu.style.left = `${rect.right + window.scrollX - 160}px`;
        memberActionMenu.style.display = 'block';
        return;
      }

      // Close menus when clicking outside
      if (memberActionMenu) memberActionMenu.style.display = 'none';
      if (orgMoreMenu) orgMoreMenu.style.display = 'none';
    });

    document.getElementById('btn-action-view-profile').addEventListener('click', () => {
      if (memberActionMenu) memberActionMenu.style.display = 'none';
      window.location.href = '/pages/workspace/workspace.html';
    });

    document.getElementById('btn-action-change-role').addEventListener('click', async () => {
      if (memberActionMenu) memberActionMenu.style.display = 'none';
      if (!selectedMemberId) return;

      const newRole = prompt('Enter new role (Owner, Organisation Admin, Manager, Member):', 'Member');
      if (newRole && newRole.trim()) {
        try {
          const res = await fetch(`/api/settings/members/${selectedMemberId}/role`, {
            method: 'PUT',
            credentials: 'same-origin',
            headers: csrfHeaders({ 'Content-Type': 'application/json' }),
            body: JSON.stringify({ role: newRole.trim() })
          });
          if (!res.ok) {
            const err = await res.json().catch(() => ({}));
            throw new Error(err.message || `HTTP ${res.status}`);
          }
          showToast('Member role updated.');
          await loadSettingsData();
        } catch (err) {
          console.error('Failed to update member role:', err);
          showToast(err.message || 'Could not update member role.');
        }
      }
    });

    // 10. Hierarchy RBAC Workbench Listeners
    document.querySelectorAll('.rbac-subtab-btn').forEach(btn => {
      btn.addEventListener('click', () => {
        selectedRoleCategory = btn.getAttribute('data-role-category') || 'ORGANIZATION';
        document.querySelectorAll('.rbac-subtab-btn').forEach(b => b.classList.toggle('active', b === btn));
        renderHierarchyRoleCards();
        renderHierarchyMatrix();
      });
    });

    document.getElementById('btn-save-hierarchy-matrix')?.addEventListener('click', async () => {
      if (!selectedHierarchyRoleCode) return;
      const modulePermissions = {};
      document.querySelectorAll('#hierarchy-matrix-container .hierarchy-matrix-cb').forEach(cb => {
        const mod = cb.getAttribute('data-module');
        const action = cb.getAttribute('data-action');
        if (mod && action) {
          if (!modulePermissions[mod]) modulePermissions[mod] = {};
          modulePermissions[mod][action] = cb.checked;
        }
      });
      try {
        const res = await fetch(`/api/settings/hierarchy-roles/${encodeURIComponent(selectedHierarchyRoleCode)}/permissions`, {
          method: 'PUT',
          credentials: 'same-origin',
          headers: csrfHeaders({ 'Content-Type': 'application/json' }),
          body: JSON.stringify({ modulePermissions })
        });
        if (!res.ok) {
          const err = await res.json().catch(() => ({}));
          throw new Error(err.message || `HTTP ${res.status}`);
        }
        showToast('Role permission matrix saved.');
        await loadSettingsData();
      } catch (err) {
        showToast(err.message || 'Failed to save permission matrix.');
      }
    });

    document.getElementById('scope-type-select')?.addEventListener('change', syncManagerScopeTargets);

    document.getElementById('form-assign-manager-scope')?.addEventListener('submit', async (e) => {
      e.preventDefault();
      const userId = document.getElementById('scope-manager-select')?.value;
      const scopeType = document.getElementById('scope-type-select')?.value;
      const targetId = scopeType === 'ORGANIZATION' ? null : (document.getElementById('scope-target-select')?.value || null);
      if (!userId) {
        showToast('Select a Manager user first.');
        return;
      }
      if (scopeType !== 'ORGANIZATION' && !targetId) {
        showToast('Select a target department, team, or project.');
        return;
      }
      try {
        const res = await fetch('/api/settings/manager-scopes', {
          method: 'POST',
          credentials: 'same-origin',
          headers: csrfHeaders({ 'Content-Type': 'application/json' }),
          body: JSON.stringify({
            userId,
            scopeType,
            targetId,
            canManageWork: !!document.getElementById('scope-flag-work')?.checked,
            canApproveRequests: !!document.getElementById('scope-flag-approve')?.checked,
            canViewAttendance: !!document.getElementById('scope-flag-attendance')?.checked
          })
        });
        if (!res.ok) {
          const err = await res.json().catch(() => ({}));
          throw new Error(err.message || `HTTP ${res.status}`);
        }
        showToast('Manager scope assigned.');
        await loadSettingsData();
      } catch (err) {
        showToast(err.message || 'Failed to assign manager scope.');
      }
    });

    document.getElementById('access-level-select')?.addEventListener('change', syncAccessAssignmentFields);
    document.getElementById('override-scope-type-select')?.addEventListener('change', syncOverrideScopeTargets);

    document.getElementById('access-user-select')?.addEventListener('change', async (e) => {
      const userId = e.target.value;
      const pill = document.getElementById('access-current-user-pill');
      if (!userId) {
        if (pill) pill.style.display = 'none';
        return;
      }
      try {
        const res = await fetch(`/api/users/${encodeURIComponent(userId)}/access`, { credentials: 'same-origin' });
        if (res.ok) {
          const summary = await res.json();
          const levelSel = document.getElementById('access-level-select');
          if (levelSel && summary.accessLevelCode) {
            levelSel.value = summary.accessLevelCode;
            syncAccessAssignmentFields();
          }
          if (pill) {
            pill.textContent = `Current: ${summary.accessLevelCode} · ${summary.accessLevelName}`;
            pill.style.display = '';
          }
        }
      } catch (err) { /* ignore preview errors */ }
    });

    document.getElementById('form-assign-user-access')?.addEventListener('submit', async (e) => {
      e.preventDefault();
      const userId = document.getElementById('access-user-select')?.value;
      const accessLevelCode = document.getElementById('access-level-select')?.value;
      const departmentId = document.getElementById('access-dept-select')?.value || null;
      const teamId = document.getElementById('access-team-select')?.value || null;
      const reason = document.getElementById('access-reason-input')?.value.trim() || null;
      if (!userId) {
        showToast('Select a user first.');
        return;
      }
      try {
        const res = await fetch(`/api/users/${encodeURIComponent(userId)}/access`, {
          method: 'PUT',
          credentials: 'same-origin',
          headers: csrfHeaders({ 'Content-Type': 'application/json' }),
          body: JSON.stringify({ accessLevelCode, departmentId, teamId, reason })
        });
        if (!res.ok) {
          const err = await res.json().catch(() => ({}));
          throw new Error(err.message || `HTTP ${res.status}`);
        }
        const updated = await res.json();
        showToast(`Access updated to ${updated.accessLevelCode} (${updated.accessLevelName}).`);
        await loadSettingsData();
      } catch (err) {
        showToast(err.message || 'Could not update user access level.');
      }
    });

    document.getElementById('form-add-override')?.addEventListener('submit', async (e) => {
      e.preventDefault();
      const userId = document.getElementById('override-user-select')?.value;
      const moduleName = document.getElementById('override-module-select')?.value;
      const actionName = document.getElementById('override-action-select')?.value;
      const effect = document.getElementById('override-effect-select')?.value;
      const scopeType = document.getElementById('override-scope-type-select')?.value || 'BUSINESS_UNIT';
      const scopeId = document.getElementById('override-scope-target-select')?.value || null;
      const rawExpiry = document.getElementById('override-expiry-input')?.value || '';
      const expiresAt = rawExpiry ? new Date(rawExpiry).toISOString() : null;
      const reason = document.getElementById('override-reason-input')?.value.trim() || null;
      if (!userId) {
        showToast('Select a user for permission override.');
        return;
      }
      try {
        const res = await fetch('/api/settings/overrides', {
          method: 'POST',
          credentials: 'same-origin',
          headers: csrfHeaders({ 'Content-Type': 'application/json' }),
          body: JSON.stringify({ userId, moduleName, actionName, effect, scopeType, scopeId, expiresAt, reason })
        });
        if (!res.ok) {
          const err = await res.json().catch(() => ({}));
          throw new Error(err.message || `HTTP ${res.status}`);
        }
        document.getElementById('form-add-override').reset();
        syncOverrideScopeTargets();
        showToast('User permission override applied.');
        await loadSettingsData();
      } catch (err) {
        showToast(err.message || 'Failed to save override.');
      }
    });

    document.getElementById('btn-open-transfer-ownership')?.addEventListener('click', () => {
      document.getElementById('form-transfer-ownership')?.reset();
      openModal('modal-transfer-ownership');
    });

    document.getElementById('form-transfer-ownership')?.addEventListener('submit', async (e) => {
      e.preventDefault();
      const targetUserId = document.getElementById('transfer-target-user')?.value;
      const reason = document.getElementById('transfer-reason')?.value.trim() || null;
      const currentPassword = document.getElementById('transfer-password')?.value || '';
      const confirmationText = document.getElementById('transfer-confirm-text')?.value.trim() || '';
      try {
        const res = await fetch('/api/settings/organization/transfer-ownership', {
          method: 'POST',
          credentials: 'same-origin',
          headers: csrfHeaders({ 'Content-Type': 'application/json' }),
          body: JSON.stringify({ targetUserId, reason, currentPassword, confirmationText })
        });
        if (!res.ok) {
          const err = await res.json().catch(() => ({}));
          throw new Error(err.message || `HTTP ${res.status}`);
        }
        closeModal('modal-transfer-ownership');
        showToast('Organization ownership transferred.');
        await loadSettingsData();
      } catch (err) {
        showToast(err.message || 'Could not transfer ownership.');
      }
    });

    document.getElementById('btn-action-remove-member').addEventListener('click', async () => {
      if (memberActionMenu) memberActionMenu.style.display = 'none';
      if (!selectedMemberId) return;

      if (confirm('Are you sure you want to remove this member from the workspace?')) {
        try {
          const res = await fetch(`/api/settings/members/${selectedMemberId}`, {
            method: 'DELETE',
            credentials: 'same-origin',
            headers: csrfHeaders()
          });
          if (!res.ok) {
            const err = await res.json().catch(() => ({}));
            throw new Error(err.message || `HTTP ${res.status}`);
          }
          showToast('Member removed from workspace.');
          await loadSettingsData();
        } catch (err) {
          console.error('Failed to remove member:', err);
          showToast(err.message || 'Could not remove member.');
        }
      }
    });
  }

  /* ── Initialisation ─────────────────────────────────────────────────────── */
  async function init() {
    try {
      if (window.Auth && typeof Auth.requireAuth === 'function') {
        currentUser = await Auth.requireAuth();
      } else if (window.Auth && typeof Auth.checkSession === 'function') {
        currentUser = await Auth.checkSession();
      } else if (window.Auth && typeof Auth.getCurrentUser === 'function') {
        currentUser = await Auth.getCurrentUser();
      }
    } catch (e) { currentUser = null; }
    if (!currentUser) {
      if (window.Api && typeof window.Api.redirectToLogin === 'function') {
        window.Api.redirectToLogin();
      }
      return;
    }

    // Mount fragments
    await Promise.all([
      loadFragment('/fragments/sidebar/sidebar.html?v=23', 'sidebar-mount'),
      loadFragment('/fragments/navbar/navbar.html', 'navbar-mount')
    ]);

    // Init fragments
    if (window.Sidebar && typeof Sidebar.init === 'function') Sidebar.init(currentUser);
    if (window.Navbar && typeof Navbar.init === 'function') Navbar.init(currentUser);

    // Explicitly ensure Settings in sidebar is active & highlighted in lavender
    const navSettings = document.getElementById('nav-settings');
    if (navSettings) {
      navSettings.classList.add('active');
    }

    // Load data and bind events
    await loadSettingsData();
    bindEvents();
    bindConvertWizard();

    // Check URL query param (?tab=...) or hash (#...) for initial tab
    const urlParams = new URLSearchParams(window.location.search);
    const queryTab = urlParams.get('tab');
    const hashTab = window.location.hash ? window.location.hash.substring(1) : null;
    const initialTab = queryTab || hashTab || 'general';
    switchTab(initialTab);
  }

  function bindConvertWizard() {
    const openBtn = document.getElementById('btn-open-convert-modal');
    const step1 = document.getElementById('conv-step-1');
    const step2 = document.getElementById('conv-step-2');
    const eyebrow = document.getElementById('conv-step-eyebrow');
    const nextBtn = document.getElementById('btn-conv-next');
    const backBtn = document.getElementById('btn-conv-back');
    const form = document.getElementById('form-convert-org');
    const err1 = document.getElementById('conv-error-1');
    const err2 = document.getElementById('conv-error-2');

    function showErr(el, msg) {
      if (!el) return;
      el.textContent = msg || '';
      el.style.display = msg ? 'block' : 'none';
    }

    function setStep(num) {
      if (step1) step1.style.display = num === 1 ? '' : 'none';
      if (step2) step2.style.display = num === 2 ? '' : 'none';
      if (eyebrow) eyebrow.textContent = num === 1
        ? 'STEP 1 OF 2 — COMPANY DETAILS'
        : 'STEP 2 OF 2 — ADDRESS, LEGAL & CONFIRMATION';
    }

    if (openBtn && !openBtn.dataset.bound) {
      openBtn.dataset.bound = '1';
      openBtn.addEventListener('click', () => {
        showErr(err1, '');
        showErr(err2, '');
        setStep(1);
        const nameInput = document.getElementById('conv-company-name');
        if (nameInput && !nameInput.value && settingsData?.organization?.name) {
          nameInput.value = settingsData.organization.name;
        }
        const tzInput = document.getElementById('conv-timezone');
        if (tzInput && !tzInput.value && settingsData?.organization?.timezone) {
          tzInput.value = settingsData.organization.timezone;
        }
        openModal('modal-convert-org');
      });
    }

    if (nextBtn && !nextBtn.dataset.bound) {
      nextBtn.dataset.bound = '1';
      nextBtn.addEventListener('click', () => {
        const companyName = (document.getElementById('conv-company-name')?.value || '').trim();
        if (!companyName) {
          showErr(err1, 'Company name is required.');
          return;
        }
        showErr(err1, '');
        setStep(2);
      });
    }

    if (backBtn && !backBtn.dataset.bound) {
      backBtn.dataset.bound = '1';
      backBtn.addEventListener('click', () => setStep(1));
    }

    if (form && !form.dataset.bound) {
      form.dataset.bound = '1';
      form.addEventListener('submit', async (ev) => {
        ev.preventDefault();
        showErr(err2, '');

        const confirmPerm = !!document.getElementById('conv-confirm-permanent')?.checked;
        if (!confirmPerm) {
          showErr(err2, 'Please confirm that converting to an organization is permanent.');
          return;
        }

        const yearRaw = (document.getElementById('conv-year')?.value || '').trim();
        const payload = {
          company: {
            name: (document.getElementById('conv-company-name')?.value || '').trim(),
            legalName: (document.getElementById('conv-legal-name')?.value || '').trim() || null,
            industry: (document.getElementById('conv-industry')?.value || '').trim() || null,
            yearEstablished: yearRaw ? parseInt(yearRaw, 10) : null,
            email: (document.getElementById('conv-org-email')?.value || '').trim() || null,
            contactNumber: (document.getElementById('conv-contact')?.value || '').trim() || null,
            timezone: (document.getElementById('conv-timezone')?.value || '').trim() || null
          },
          address: {
            street: (document.getElementById('conv-street')?.value || '').trim() || null,
            line2: (document.getElementById('conv-line2')?.value || '').trim() || null,
            city: (document.getElementById('conv-city')?.value || '').trim() || null,
            state: (document.getElementById('conv-state')?.value || '').trim() || null,
            postalCode: (document.getElementById('conv-postal')?.value || '').trim() || null,
            businessRegNo: (document.getElementById('conv-reg-no')?.value || '').trim() || null,
            taxId: (document.getElementById('conv-tax-id')?.value || '').trim() || null
          },
          jobTitle: (document.getElementById('conv-job-title')?.value || '').trim() || null,
          confirmPermanent: true,
          acceptTerms: !!document.getElementById('conv-accept-terms')?.checked
        };

        const submitBtn = document.getElementById('btn-conv-submit');
        if (submitBtn) submitBtn.disabled = true;
        try {
          const res = await fetch('/api/organization/convert', {
            method: 'POST',
            credentials: 'same-origin',
            headers: csrfHeaders({ 'Content-Type': 'application/json' }),
            body: JSON.stringify(payload)
          });
          const body = await res.json().catch(() => ({}));
          if (!res.ok) {
            const firstFieldErr = body.errors ? Object.values(body.errors)[0] : null;
            showErr(err2, firstFieldErr || body.message || 'Conversion failed. Your workspace remains Personal.');
            if (body.errors && Object.keys(body.errors).some(k => k.startsWith('company.'))) {
              showErr(err1, firstFieldErr || body.message);
              setStep(1);
            }
            return;
          }

          closeModal('modal-convert-org');
          // Refresh /api/auth/me without re-login
          const meRes = await fetch('/api/auth/me', { credentials: 'same-origin' });
          const meJson = meRes.ok ? await meRes.json() : null;
          const profile = (meJson && (meJson.data || meJson)) || body.data || currentUser;
          currentUser = profile;
          document.documentElement.dataset.accountType = 'ORGANIZATION';
          try { localStorage.setItem('brick-account-type', 'ORGANIZATION'); } catch (_) {}
          if (window.Sidebar && typeof Sidebar.init === 'function') Sidebar.init(profile);
          if (window.Navbar && typeof Navbar.init === 'function') Navbar.init(profile);
          await loadSettingsData();
          const nextSteps = document.getElementById('org-converted-next-steps');
          if (nextSteps) nextSteps.style.display = '';
          showToast('Workspace converted to organization!');
        } catch (err) {
          showErr(err2, err.message || 'Network error during conversion.');
        } finally {
          if (submitBtn) submitBtn.disabled = false;
        }
      });
    }
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', init);
  } else {
    init();
  }

})();
