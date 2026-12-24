(function () {
  'use strict';

  const SCOPE_LABELS = {
    PERSONAL: 'Personal (Own data)',
    ASSIGNED_TEAM: 'Assigned Team',
    DEPARTMENT: 'Department & Teams',
    ASSIGNED_PROJECTS: 'Assigned Projects',
    ORGANIZATION: 'Organization-wide'
  };

  let state = {
    filter: 'ALL',
    search: '',
    rolesData: null,
    catalogGroups: [],
    customTiers: [],
    currentDetail: null,
    detailTab: 'overview',
    wizardMode: 'create', // 'create' | 'edit' | 'duplicate'
    wizardStep: 1,
    wizardRoleId: null,
    scopeSearch: '',
    permSearch: '',
    expandedModules: new Set(['Projects', 'Tasks', 'Employees']),
    wizardForm: {
      name: '',
      description: '',
      accessScope: 'ASSIGNED_TEAM',
      accessLevel: 2,
      operationalTierType: 'PREDEFINED',
      customTierId: '',
      customTierName: '',
      customTierDescription: '',
      referenceLevel: 'L2',
      hierarchyPosition: 'Between Level 02 and Level 03',
      colorHex: '#6366F1',
      permissionCodes: new Set(),
      reason: ''
    },
    previewDiff: null,
    assignTargetUser: null,
    getEmployeesDirectory: () => [],
    onAssignedCallback: null,
    toastFn: null
  };

  function csrfHeaders() {
    const headers = window.Api ? window.Api.csrfHeaders({ 'Content-Type': 'application/json' }) : { 'Content-Type': 'application/json' };
    return headers;
  }

  function esc(str) { return window.BrickUtils ? window.BrickUtils.esc(str) : String(str ?? ''); }

  function toast(msg) {
    if (typeof state.toastFn === 'function') {
      state.toastFn(msg);
      return;
    }
    const el = document.getElementById('emp-toast');
    if (!el) return;
    el.textContent = msg;
    el.classList.add('show');
    clearTimeout(toast._t);
    toast._t = setTimeout(() => el.classList.remove('show'), 2800);
  }

  function formatDate(iso) {
    if (!iso) return '—';
    const d = new Date(iso);
    if (Number.isNaN(d.getTime())) return '—';
    return d.toLocaleDateString('en-GB', { day: '2-digit', month: 'short', year: 'numeric' });
  }

  async function apiJson(url, opts = {}) {
    const res = await fetch(url, {
      credentials: 'same-origin',
      ...opts,
      headers: {
        ...(opts.body ? csrfHeaders() : {}),
        ...(opts.headers || {})
      }
    });
    const text = await res.text();
    let json = null;
    try {
      json = text ? JSON.parse(text) : null;
    } catch (_) {}
    if (!res.ok) {
      throw new Error((json && (json.message || json.error)) || `Request failed (${res.status})`);
    }
    return json;
  }

  async function refresh() {
    try {
      const qs = new URLSearchParams();
      if (state.filter) qs.set('filter', state.filter);
      if (state.search) qs.set('search', state.search);

      const [rolesRes, catalogRes] = await Promise.all([
        apiJson(`/api/org-roles?${qs.toString()}`),
        state.catalogGroups.length ? Promise.resolve(state.catalogGroups) : apiJson('/api/permissions')
      ]);

      state.rolesData = rolesRes;
      if (Array.isArray(catalogRes)) {
        state.catalogGroups = catalogRes;
      }
      renderRolesTab();
    } catch (err) {
      console.error('Failed to load org roles:', err);
      const container = document.getElementById('roles-content-container');
      if (container) {
        container.innerHTML = `<div class="roles-empty-box"><p>${esc(err.message || 'Could not load roles.')}</p></div>`;
      }
    }
  }

  function renderRolesTab() {
    const data = state.rolesData;
    if (!data) return;

    const tabBadge = document.getElementById('roles-tab-count');
    if (tabBadge) tabBadge.textContent = data.allCount ?? 0;

    const subtitleMeta = document.getElementById('roles-default-count-pill');
    if (subtitleMeta) subtitleMeta.textContent = `${data.systemCount ?? 5} default roles · ${data.customCount ?? 0} custom`;

    const createBtn = document.getElementById('btn-create-role');
    if (createBtn) createBtn.style.display = data.canCreateRole ? '' : 'none';

    const countMap = {
      ALL: data.allCount ?? 0,
      SYSTEM: data.systemCount ?? 0,
      CUSTOM: data.customCount ?? 0,
      ARCHIVED: data.archivedCount ?? 0
    };
    document.querySelectorAll('.roles-filter-pill').forEach(btn => {
      const key = btn.dataset.filter || 'ALL';
      btn.classList.toggle('active', key === state.filter);
      const numEl = btn.querySelector('.roles-filter-count');
      if (numEl) numEl.textContent = countMap[key] ?? 0;
    });

    const container = document.getElementById('roles-content-container');
    if (!container) return;

    const roles = data.roles || [];
    const systemRoles = roles.filter(r => r.roleType === 'SYSTEM' && r.status !== 'ARCHIVED');
    const customRoles = roles.filter(r => r.roleType === 'CUSTOM' && r.status !== 'ARCHIVED');
    const archivedRoles = roles.filter(r => r.status === 'ARCHIVED');

    if (state.filter === 'ARCHIVED') {
      container.innerHTML = archivedRoles.length
        ? `<div class="roles-section-block">
             <div class="roles-section-head">
               <h3>Archived roles</h3>
               <span>Historical custom roles</span>
             </div>
             <div class="roles-cards-grid">${archivedRoles.map(renderRoleCard).join('')}</div>
           </div>`
        : `<div class="roles-empty-box">
             <h4>No archived roles</h4>
             <p>Archived custom roles appear here with full audit history preserved.</p>
           </div>`;
      bindCardEvents(container);
      return;
    }

    let html = '';

    if (state.filter === 'ALL' || state.filter === 'SYSTEM') {
      html += `
        <div class="roles-section-block">
          <div class="roles-section-head">
            <h3>Access levels</h3>
            <span>Default BRICK hierarchy</span>
          </div>
          ${systemRoles.length
            ? `<div class="roles-cards-grid">${systemRoles.map(renderRoleCard).join('')}</div>`
            : `<div class="roles-empty-box"><p>No matching system roles found.</p></div>`}
        </div>
      `;
    }

    if (state.filter === 'ALL' || state.filter === 'CUSTOM') {
      html += `
        <div class="roles-section-block">
          <div class="roles-section-head">
            <h3>Custom roles</h3>
            <span>Created by your organization</span>
          </div>
          ${customRoles.length
            ? `<div class="roles-cards-grid">${customRoles.map(renderRoleCard).join('')}</div>`
            : `<div class="roles-empty-box">
                 <h4>No custom roles yet</h4>
                 <p>Create specialized access for HR, Project Managers, Finance, Auditors, or cross-functional leads.</p>
                 ${data.canCreateRole
                   ? `<button type="button" class="add-member-btn" id="btn-empty-create-role"><span class="plus-sign">+</span><span>Create Role</span></button>`
                   : ''}
               </div>`}
        </div>
      `;
    }

    container.innerHTML = html;
    bindCardEvents(container);
  }

  function renderRoleCard(r) {
    const isCustomTier = r.operationalTierType === 'CUSTOM';
    const levelLabel = isCustomTier
      ? `CUSTOM${r.referenceLevel ? ` · ${r.referenceLevel}` : ''}`
      : (r.accessLevel ? `LEVEL 0${r.accessLevel}` : 'CUSTOM');
    const typeLabel = r.roleType === 'SYSTEM' ? 'System role' : 'Custom role';
    const typeCls = r.roleType === 'SYSTEM' ? 'role-type-pill--system' : 'role-type-pill--custom';
    const scopeLabel = SCOPE_LABELS[r.accessScope] || r.accessScope;
    const statusChip = r.status === 'ARCHIVED'
      ? '<span class="role-status-pill role-status-pill--archived">Archived</span>'
      : '<span class="role-status-pill role-status-pill--active">Active</span>';
    const customTierBadge = isCustomTier && r.customTierName
      ? `<div class="role-custom-tier-chip">${esc(r.customTierName)}${r.hierarchyPosition ? ` · ${esc(r.hierarchyPosition)}` : ''}</div>`
      : '';

    return `
      <div class="role-card" data-role-id="${esc(r.id)}">
        <div>
          <div class="role-card-top-meta">
            <span class="role-level-pill" style="border-left: 3px solid ${esc(r.colorHex || '#DDF247')};">${esc(levelLabel)}</span>
            <div class="role-card-pills">
              <span class="role-type-pill ${typeCls}">${esc(typeLabel)}</span>
              ${statusChip}
            </div>
          </div>
          <div class="role-card-header">
            <h3 class="role-card-title">${esc(r.name)}</h3>
            <span class="role-emp-count-badge">${r.assignedUserCount ?? 0} assigned</span>
          </div>
          <p class="role-card-desc">${esc(r.description)}</p>
          ${customTierBadge}
        </div>
        <div>
          <div class="role-permissions-summary">
            <span><strong>${r.permissionCount ?? 0}</strong> permissions</span>
            <span>·</span>
            <span>Scope: <strong>${esc(scopeLabel)}</strong></span>
            <span>·</span>
            <span>Updated ${formatDate(r.updatedAt)}</span>
          </div>
          <div class="role-card-actions">
            <button type="button" class="role-action-link" data-action="view" data-id="${esc(r.id)}">Inspect Role &rarr;</button>
            <div class="role-action-group">
              ${r.canEdit ? `<button type="button" class="role-mini-btn" data-action="edit" data-id="${esc(r.id)}">Edit</button>` : ''}
              ${r.canDuplicate ? `<button type="button" class="role-mini-btn" data-action="duplicate" data-id="${esc(r.id)}">Duplicate</button>` : ''}
              ${r.canArchive ? `<button type="button" class="role-mini-btn role-mini-btn--danger" data-action="archive" data-id="${esc(r.id)}">Archive</button>` : ''}
              ${r.canRestore ? `<button type="button" class="role-mini-btn" data-action="restore" data-id="${esc(r.id)}">Restore</button>` : ''}
            </div>
          </div>
        </div>
      </div>
    `;
  }

  function bindCardEvents(container) {
    container.querySelector('#btn-empty-create-role')?.addEventListener('click', () => openCreateWizard());

    container.querySelectorAll('.role-card').forEach(card => {
      card.addEventListener('click', (e) => {
        if (e.target.closest('button')) return;
        const id = card.dataset.roleId;
        if (id) openRoleDetailModal(id);
      });
    });

    container.querySelectorAll('[data-action]').forEach(btn => {
      btn.addEventListener('click', async (e) => {
        e.stopPropagation();
        const action = btn.dataset.action;
        const id = btn.dataset.id;
        if (!id) return;
        if (action === 'view') {
          openRoleDetailModal(id);
        } else if (action === 'edit') {
          await openEditWizard(id);
        } else if (action === 'duplicate') {
          await openDuplicateWizard(id);
        } else if (action === 'archive') {
          await handleArchiveRole(id);
        } else if (action === 'restore') {
          await handleRestoreRole(id);
        }
      });
    });
  }

  async function openRoleDetailModal(roleId) {
    const modal = document.getElementById('role-detail-modal');
    if (!modal) return;
    modal.classList.add('open');
    state.detailTab = 'overview';
    const body = document.getElementById('role-detail-body');
    if (body) body.innerHTML = '<div class="roles-empty-box"><p>Loading role configuration...</p></div>';

    try {
      const detail = await apiJson(`/api/org-roles/${roleId}`);
      state.currentDetail = detail;
      renderRoleDetailModal();
    } catch (err) {
      if (body) body.innerHTML = `<div class="roles-empty-box"><p>${esc(err.message)}</p></div>`;
    }
  }

  function renderRoleDetailModal() {
    const detail = state.currentDetail;
    if (!detail) return;
    const r = detail.role;

    const titleEl = document.getElementById('role-detail-title');
    const subtitleEl = document.getElementById('role-detail-subtitle');
    if (titleEl) titleEl.textContent = r.name;
    if (subtitleEl) {
      subtitleEl.textContent = `${r.roleType === 'SYSTEM' ? `Level 0${r.accessLevel} System Role` : 'Custom Role'} · ${SCOPE_LABELS[r.accessScope] || r.accessScope}`;
    }

    document.querySelectorAll('#role-detail-tabs .role-detail-tab').forEach(btn => {
      btn.classList.toggle('active', btn.dataset.tab === state.detailTab);
    });

    const body = document.getElementById('role-detail-body');
    if (!body) return;

    if (state.detailTab === 'overview') {
      const isCustomTier = r.operationalTierType === 'CUSTOM';
      const accessLevelDisplay = isCustomTier
        ? `Custom · ${esc(r.customTierName || 'Custom Level')}`
        : (r.accessLevel ? `Level 0${r.accessLevel}` : 'Custom');
      body.innerHTML = `
        <div class="role-detail-kv-grid">
          <div class="role-kv-card"><span class="kv-k">Role Name</span><strong class="kv-v">${esc(r.name)}</strong></div>
          <div class="role-kv-card"><span class="kv-k">Access Level</span><strong class="kv-v">${accessLevelDisplay}</strong></div>
          <div class="role-kv-card"><span class="kv-k">Role Type</span><strong class="kv-v">${esc(r.roleType)}</strong></div>
          <div class="role-kv-card"><span class="kv-k">Status</span><strong class="kv-v">${esc(r.status)}</strong></div>
          <div class="role-kv-card"><span class="kv-k">Default Scope</span><strong class="kv-v">${esc(SCOPE_LABELS[r.accessScope] || r.accessScope)}</strong></div>
          <div class="role-kv-card"><span class="kv-k">Assigned Employees</span><strong class="kv-v">${r.assignedUserCount ?? 0}</strong></div>
          <div class="role-kv-card"><span class="kv-k">Enabled Permissions</span><strong class="kv-v">${r.permissionCount ?? 0}</strong></div>
          <div class="role-kv-card"><span class="kv-k">Created / Updated By</span><strong class="kv-v">${esc(detail.createdByName || 'BRICK System')} · ${formatDate(r.updatedAt)}</strong></div>
        </div>
        ${isCustomTier ? `
          <div class="role-detail-desc-box" style="margin-top:0.75rem;">
            <span class="kv-k">Custom Operational Level (${esc(r.referenceLevel || 'L2')} Reference · ${esc(r.hierarchyPosition || 'Custom position')})</span>
            <p>${esc(r.customTierDescription || '')}</p>
          </div>
        ` : ''}
        <div class="role-detail-desc-box">
          <span class="kv-k">Responsibility Summary</span>
          <p>${esc(r.description)}</p>
        </div>
      `;
    } else if (state.detailTab === 'permissions') {
      body.innerHTML = (detail.permissionGroups || []).map(g => `
        <div class="perm-group-card">
          <div class="perm-group-head">
            <h4>${esc(g.moduleName)}</h4>
            <span class="perm-group-count">${g.enabledCount} / ${g.totalCount} enabled</span>
          </div>
          <div class="perm-group-list">
            ${(g.permissions || []).map(p => `
              <div class="perm-readonly-row ${p.enabled ? 'enabled' : ''}">
                <div>
                  <div class="perm-row-title">${esc(p.name)} <code class="perm-code">${esc(p.code)}</code></div>
                  <div class="perm-row-desc">${esc(p.description)}</div>
                </div>
                <div class="perm-row-right">
                  <span class="risk-badge risk-badge--${esc((p.riskLevel || 'LOW').toLowerCase())}">${esc(p.riskLevel)}</span>
                  <span class="perm-state-pill ${p.enabled ? 'on' : 'off'}">${p.enabled ? 'Enabled' : 'Disabled'}</span>
                </div>
              </div>
            `).join('')}
          </div>
        </div>
      `).join('');
    } else if (state.detailTab === 'people') {
      const users = detail.assignedUsers || [];
      const assignableEmployees = (state.getEmployeesDirectory() || []).filter(e => !!e.userId);
      body.innerHTML = `
        ${r.canAssignUsers && assignableEmployees.length ? `
          <div class="role-inline-assign-bar">
            <select id="detail-assign-user-select" class="emp-select">
              <option value="">Select employee to assign to ${esc(r.name)}...</option>
              ${assignableEmployees.map(e => `<option value="${esc(e.userId)}">${esc(e.fullName)} (${esc(e.email)})</option>`).join('')}
            </select>
            <button type="button" class="add-member-btn" id="btn-detail-assign-user">Assign Role</button>
          </div>
        ` : ''}
        ${users.length ? `
          <div class="role-assigned-users-list">
            ${users.map(u => `
              <div class="role-user-row">
                <div>
                  <strong>${esc(u.fullName)}</strong>
                  <div class="role-user-meta">${esc(u.jobTitle || '')} · ${esc(u.departmentName || 'Unassigned')} · ${esc(u.email)}</div>
                </div>
                <div class="role-user-right">
                  <span class="role-user-since">Assigned by ${esc(u.assignedByName)} · ${formatDate(u.assignedAt)}</span>
                </div>
              </div>
            `).join('')}
          </div>
        ` : '<div class="roles-empty-box"><p>No employees are currently assigned to this role.</p></div>'}
      `;
      body.querySelector('#btn-detail-assign-user')?.addEventListener('click', async () => {
        const select = body.querySelector('#detail-assign-user-select');
        const userId = select?.value;
        if (!userId) {
          toast('Select an employee first.');
          return;
        }
        try {
          await apiJson(`/api/users/${userId}/role`, {
            method: 'PUT',
            body: JSON.stringify({ roleId: r.id, reason: `Assigned via ${r.name} detail panel` })
          });
          toast('Employee role updated');
          await refresh();
          await openRoleDetailModal(r.id);
          if (typeof state.onAssignedCallback === 'function') state.onAssignedCallback();
        } catch (err) {
          toast(err.message);
        }
      });
    } else if (state.detailTab === 'scope') {
      const scopes = detail.scopeAssignments || [];
      body.innerHTML = `
        <div class="role-detail-desc-box">
          <span class="kv-k">Configured Access Boundary</span>
          <p>Effective access is always the intersection of enabled permissions and the employee's organizational resource scope (${esc(SCOPE_LABELS[r.accessScope] || r.accessScope)}).</p>
        </div>
        <div class="role-assigned-users-list">
          ${scopes.map(s => `
            <div class="role-user-row">
              <div>
                <strong>${esc(SCOPE_LABELS[s.scopeType] || s.scopeType)}</strong>
                <div class="role-user-meta">${esc(s.scopeResourceName || 'Organization scope')}</div>
              </div>
              <span class="role-status-pill role-status-pill--active">Enforced</span>
            </div>
          `).join('')}
        </div>
      `;
    } else if (state.detailTab === 'history') {
      const items = detail.history || [];
      body.innerHTML = items.length ? `
        <div class="role-history-list">
          ${items.map(h => `
            <div class="role-history-row">
              <div class="role-history-head">
                <span class="role-type-pill role-type-pill--system">${esc(h.actionType)}</span>
                <span>${esc(h.actorName || 'BRICK System')} · ${formatDate(h.createdAt)}</span>
              </div>
              ${h.previousSummary ? `<p class="history-sub"><strong>Before:</strong> ${esc(h.previousSummary)}</p>` : ''}
              ${h.newSummary ? `<p class="history-sub"><strong>After:</strong> ${esc(h.newSummary)}</p>` : ''}
              ${h.permissionsAdded ? `<p class="history-diff added"><strong>+ Added:</strong> ${esc(h.permissionsAdded)}</p>` : ''}
              ${h.permissionsRemoved ? `<p class="history-diff removed"><strong>- Removed:</strong> ${esc(h.permissionsRemoved)}</p>` : ''}
              ${h.reason ? `<p class="history-reason">Reason: ${esc(h.reason)}</p>` : ''}
            </div>
          `).join('')}
        </div>
      ` : '<div class="roles-empty-box"><p>No changes logged yet.</p></div>';
    } else if (state.detailTab === 'settings') {
      body.innerHTML = `
        <div class="role-settings-panel">
          <p class="role-settings-note">
            ${r.isProtected || r.roleType === 'SYSTEM'
              ? 'This is a protected BRICK system role. Its core capability template cannot be deleted or archived directly. Duplicate it to build a customized role.'
              : 'Custom roles can be edited with permission impact preview, duplicated, or archived once all active employees are reassigned.'}
          </p>
          <div class="role-settings-actions">
            ${r.canEdit ? `<button type="button" class="add-member-btn" id="detail-btn-edit">Edit Role &amp; Permissions</button>` : ''}
            ${r.canDuplicate ? `<button type="button" class="btn-emp-cancel" id="detail-btn-dup">Duplicate as Custom Role</button>` : ''}
            ${r.canArchive ? `<button type="button" class="role-mini-btn role-mini-btn--danger" id="detail-btn-arch">Archive Role</button>` : ''}
            ${r.canRestore ? `<button type="button" class="add-member-btn" id="detail-btn-rest">Restore Role</button>` : ''}
          </div>
        </div>
      `;
      body.querySelector('#detail-btn-edit')?.addEventListener('click', () => { closeModal('role-detail-modal'); openEditWizard(r.id); });
      body.querySelector('#detail-btn-dup')?.addEventListener('click', () => { closeModal('role-detail-modal'); openDuplicateWizard(r.id); });
      body.querySelector('#detail-btn-arch')?.addEventListener('click', async () => { await handleArchiveRole(r.id); closeModal('role-detail-modal'); });
      body.querySelector('#detail-btn-rest')?.addEventListener('click', async () => { await handleRestoreRole(r.id); closeModal('role-detail-modal'); });
    }
  }

  const RESERVED_ROLE_NAMES = new Set([
    'ORGANIZATION OWNER', 'ORG OWNER', 'ORGANIZATION ADMIN', 'ORGANIZATION ADMINISTRATOR',
    'ORG ADMIN', 'DEPARTMENT HEAD', 'TEAM LEAD', 'EMPLOYEE', 'BRICK PLATFORM ADMINISTRATOR'
  ]);
  const ACCENT_PRESETS = ['#2563EB', '#7C3AED', '#059669', '#EA580C', '#DC2626', '#6366F1'];

  const scopeResourcesCache = { loaded: false, departments: [], teams: [], projects: [] };

  async function ensureScopeResourcesLoaded() {
    if (scopeResourcesCache.loaded) return;
    try {
      const [depts, teams, projects] = await Promise.all([
        apiJson('/api/departments').catch(() => []),
        apiJson('/api/teams').catch(() => []),
        apiJson('/api/projects').catch(() => [])
      ]);
      scopeResourcesCache.departments = Array.isArray(depts) ? depts : (depts?.departments || depts?.content || []);
      scopeResourcesCache.teams = Array.isArray(teams) ? teams : (teams?.teams || teams?.content || []);
      scopeResourcesCache.projects = Array.isArray(projects) ? projects : (projects?.projects || projects?.content || []);
      scopeResourcesCache.loaded = true;
    } catch (_) {
      // Keep empty fallback
    }
  }

  async function ensureCustomTiersLoaded() {
    try {
      const tiers = await apiJson('/api/org-roles/custom-tiers');
      state.customTiers = Array.isArray(tiers) ? tiers : [];
    } catch (_) {
      state.customTiers = [];
    }
  }

  function openCreateWizard() {
    state.wizardMode = 'create';
    state.wizardRoleId = null;
    state.wizardStep = 1;
    state.previewDiff = null;
    state.wizardForm = {
      name: '',
      description: '',
      accessScope: 'ASSIGNED_TEAM',
      accessLevel: 2,
      operationalTierType: 'PREDEFINED',
      customTierId: '',
      customTierName: '',
      customTierDescription: '',
      referenceLevel: 'L2',
      hierarchyPosition: 'Between Level 02 and Level 03',
      colorHex: '#2563EB',
      iconName: 'sparkles',
      permissionCodes: new Set(['DASHBOARD_VIEW', 'TEAM_VIEW', 'PROJECT_VIEW', 'TASK_VIEW']),
      scopeResourceIds: new Set(),
      includeSubordinateTeams: true,
      crossAccessReason: '',
      reason: ''
    };
    Promise.all([ensureScopeResourcesLoaded(), ensureCustomTiersLoaded()]).then(() => {
      if (state.wizardStep === 1 || state.wizardStep === 2) renderWizardModal();
    });
    renderWizardModal();
    document.getElementById('role-wizard-modal')?.classList.add('open');
  }

  async function openEditWizard(roleId) {
    try {
      const [detail] = await Promise.all([apiJson(`/api/org-roles/${roleId}`), ensureScopeResourcesLoaded(), ensureCustomTiersLoaded()]);
      state.wizardMode = 'edit';
      state.wizardRoleId = roleId;
      state.wizardStep = 1;
      state.previewDiff = null;
      const isCustomTier = detail.role.operationalTierType === 'CUSTOM';
      state.wizardForm = {
        name: detail.role.name || '',
        description: detail.role.description || '',
        accessScope: detail.role.accessScope || 'PERSONAL',
        accessLevel: detail.role.accessLevel || 2,
        operationalTierType: isCustomTier ? 'CUSTOM' : 'PREDEFINED',
        customTierId: detail.role.customTierId || '',
        customTierName: detail.role.customTierName || '',
        customTierDescription: detail.role.customTierDescription || '',
        referenceLevel: detail.role.referenceLevel || 'L2',
        hierarchyPosition: detail.role.hierarchyPosition || 'Between Level 02 and Level 03',
        colorHex: detail.role.colorHex || '#2563EB',
        iconName: detail.role.iconName || 'sparkles',
        permissionCodes: new Set(detail.enabledPermissionCodes || []),
        scopeResourceIds: new Set((detail.scopeAssignments || []).map(s => String(s.scopeResourceId)).filter(Boolean)),
        includeSubordinateTeams: true,
        crossAccessReason: '',
        reason: ''
      };
      renderWizardModal();
      document.getElementById('role-wizard-modal')?.classList.add('open');
    } catch (err) {
      toast(err.message);
    }
  }

  async function openDuplicateWizard(roleId) {
    try {
      const [detail] = await Promise.all([apiJson(`/api/org-roles/${roleId}`), ensureScopeResourcesLoaded(), ensureCustomTiersLoaded()]);
      state.wizardMode = 'duplicate';
      state.wizardRoleId = roleId;
      state.wizardStep = 1;
      state.previewDiff = null;
      const isCustomTier = detail.role.operationalTierType === 'CUSTOM';
      state.wizardForm = {
        name: `${detail.role.name} (Custom)`,
        description: detail.role.description || '',
        accessScope: detail.role.accessScope || 'ASSIGNED_TEAM',
        accessLevel: Math.min(detail.role.accessLevel || 2, 3),
        operationalTierType: isCustomTier ? 'CUSTOM' : 'PREDEFINED',
        customTierId: isCustomTier ? (detail.role.customTierId || '') : '',
        customTierName: isCustomTier ? (detail.role.customTierName || '') : '',
        customTierDescription: isCustomTier ? (detail.role.customTierDescription || '') : '',
        referenceLevel: isCustomTier ? (detail.role.referenceLevel || 'L2') : 'L2',
        hierarchyPosition: isCustomTier ? (detail.role.hierarchyPosition || 'Between Level 02 and Level 03') : 'Between Level 02 and Level 03',
        colorHex: '#2563EB',
        iconName: detail.role.iconName || 'sparkles',
        permissionCodes: new Set((detail.enabledPermissionCodes || []).filter(c => c !== 'SECURITY_SESSION_MANAGE')),
        scopeResourceIds: new Set((detail.scopeAssignments || []).map(s => String(s.scopeResourceId)).filter(Boolean)),
        includeSubordinateTeams: true,
        crossAccessReason: '',
        reason: `Duplicated from ${detail.role.name}`
      };
      renderWizardModal();
      document.getElementById('role-wizard-modal')?.classList.add('open');
    } catch (err) {
      toast(err.message);
    }
  }

  function renderWizardModal() {
    const titleEl = document.getElementById('role-wizard-title');
    if (titleEl) {
      titleEl.textContent = state.wizardMode === 'edit'
        ? 'Edit Custom Role'
        : (state.wizardMode === 'duplicate' ? 'Duplicate Role as Custom' : 'Create Custom Role');
    }

    document.querySelectorAll('#role-wizard-steps .wizard-step-pill').forEach(p => {
      const stepNum = Number(p.dataset.step);
      p.classList.toggle('active', stepNum === state.wizardStep);
      p.classList.toggle('done', stepNum < state.wizardStep);
    });

    const body = document.getElementById('role-wizard-body');
    const prevBtn = document.getElementById('btn-wizard-prev');
    const nextBtn = document.getElementById('btn-wizard-next');
    const saveBtn = document.getElementById('btn-wizard-save');
    if (!body) return;

    if (prevBtn) prevBtn.style.display = state.wizardStep > 1 ? '' : 'none';
    if (nextBtn) nextBtn.style.display = state.wizardStep < 4 ? '' : 'none';
    if (saveBtn) {
      saveBtn.style.display = state.wizardStep === 4 ? '' : 'none';
      saveBtn.textContent = state.wizardMode === 'edit' ? 'Save Role Changes' : 'Create Role';
    }

    if (state.wizardStep === 1) {
      const nameVal = state.wizardForm.name || '';
      const descVal = state.wizardForm.description || '';
      const isCustomTier = state.wizardForm.operationalTierType === 'CUSTOM';
      const selectedTierVal = isCustomTier ? 'CUSTOM' : String(state.wizardForm.accessLevel || 2);
      const refLevelVal = state.wizardForm.referenceLevel || 'L2';
      const savedTiers = state.customTiers || [];
      const hierarchyPresets = [
        'Between Level 01 and Level 02',
        'Between Level 02 and Level 03',
        'Between Level 03 and Level 04',
        'Between Level 04 and Level 05',
        'Parallel to Level 02'
      ];
      body.innerHTML = `
        <div class="emp-field-group">
          <label class="emp-label" for="wiz-role-name">Role Name * <span class="wiz-field-hint">(2–60 chars, unique)</span></label>
          <input id="wiz-role-name" class="emp-input" type="text" placeholder="e.g. Project Coordinator, HR Executive" value="${esc(nameVal)}" maxlength="60" />
          <div class="wiz-field-err" id="wiz-name-err"></div>
        </div>
        <div class="emp-field-group" style="margin-top:0.85rem;">
          <label class="emp-label" for="wiz-role-desc">Description * <span class="wiz-field-hint" id="wiz-desc-count">${descVal.trim().length} / 500 chars (min 20)</span></label>
          <textarea id="wiz-role-desc" class="emp-textarea" rows="3" maxlength="500" placeholder="Explain what this role owns, coordinates, and can manage...">${esc(descVal)}</textarea>
          <div class="wiz-field-err" id="wiz-desc-err"></div>
        </div>
        <div class="emp-form-grid-2" style="margin-top:0.85rem;">
          <div class="emp-field-group">
            <label class="emp-label" for="wiz-role-level">Operational Access Tier</label>
            <select id="wiz-role-level" class="emp-select">
              <option value="1" ${selectedTierVal === '1' ? 'selected' : ''}>Level 01 · Individual Contributor</option>
              <option value="2" ${selectedTierVal === '2' ? 'selected' : ''}>Level 02 · Team / Project Coordinator</option>
              <option value="3" ${selectedTierVal === '3' ? 'selected' : ''}>Level 03 · Department Operations</option>
              <option value="4" ${selectedTierVal === '4' ? 'selected' : ''}>Level 04 · Delegated Org Admin</option>
              <option value="5" ${selectedTierVal === '5' ? 'selected' : ''}>Level 05 · Organization-Wide Operational</option>
              <option value="CUSTOM" ${selectedTierVal === 'CUSTOM' ? 'selected' : ''}>Custom · Define your own operational level (New)</option>
            </select>
          </div>
          <div class="emp-field-group">
            <label class="emp-label" for="wiz-role-color">Accent Color</label>
            <div class="wiz-color-row">
              ${ACCENT_PRESETS.map(c => `<button type="button" class="wiz-color-dot ${state.wizardForm.colorHex === c ? 'active' : ''}" data-color="${c}" style="background:${c};" title="${c}"></button>`).join('')}
              <input id="wiz-role-color" class="emp-input" type="color" value="${esc(state.wizardForm.colorHex)}" style="width:42px;height:32px;padding:2px;" />
            </div>
          </div>
        </div>
        <div id="wiz-custom-tier-section" class="wiz-custom-tier-panel" style="display:${isCustomTier ? 'block' : 'none'};">
          <div class="wiz-custom-tier-header">
            <div>
              <h4 class="wiz-custom-tier-title">Custom Operational Level <span class="wiz-new-badge">New</span></h4>
              <p class="wiz-custom-tier-sub">Define the operational classification for this role.</p>
            </div>
          </div>
          ${savedTiers.length ? `
            <div class="emp-field-group" style="margin-bottom:0.75rem;">
              <label class="emp-label" for="wiz-custom-tier-reuse">Reuse Saved Organization Level <span class="wiz-field-hint">(optional)</span></label>
              <select id="wiz-custom-tier-reuse" class="emp-select">
                <option value="">-- Define a new custom operational level --</option>
                ${savedTiers.map(t => `<option value="${esc(t.id)}" ${String(state.wizardForm.customTierId) === String(t.id) ? 'selected' : ''}>${esc(t.name)} (${esc(t.referenceLevel)} · ${esc(t.hierarchyPosition)})</option>`).join('')}
              </select>
            </div>
          ` : ''}
          <div class="emp-form-grid-2">
            <div class="emp-field-group">
              <label class="emp-label" for="wiz-custom-tier-name">Custom Level Name *</label>
              <input id="wiz-custom-tier-name" class="emp-input" type="text" maxlength="100" placeholder="e.g. Regional Project Coordinator" value="${esc(state.wizardForm.customTierName || '')}" />
              <div class="wiz-field-err" id="wiz-custom-tier-name-err"></div>
            </div>
            <div class="emp-field-group">
              <label class="emp-label" for="wiz-custom-tier-ref">Reference Level *</label>
              <select id="wiz-custom-tier-ref" class="emp-select">
                <option value="L1" ${refLevelVal === 'L1' ? 'selected' : ''}>Level 01 · Individual Contributor</option>
                <option value="L2" ${refLevelVal === 'L2' ? 'selected' : ''}>Level 02 · Team / Project Coordinator</option>
                <option value="L3" ${refLevelVal === 'L3' ? 'selected' : ''}>Level 03 · Department Operations</option>
                <option value="L4" ${refLevelVal === 'L4' ? 'selected' : ''}>Level 04 · Delegated Org Admin</option>
                <option value="L5" ${refLevelVal === 'L5' ? 'selected' : ''}>Level 05 · Organization-Wide Operational</option>
              </select>
              <span class="wiz-field-hint">Used as a reference for classification, not as an automatic permission grant.</span>
            </div>
          </div>
          <div class="emp-field-group" style="margin-top:0.75rem;">
            <label class="emp-label" for="wiz-custom-tier-desc">Description * <span class="wiz-field-hint" id="wiz-custom-tier-desc-count">${(state.wizardForm.customTierDescription || '').trim().length} / 500 chars (min 10)</span></label>
            <textarea id="wiz-custom-tier-desc" class="emp-textarea" rows="2" maxlength="500" placeholder="e.g. Coordinates projects across selected teams and monitors delivery progress.">${esc(state.wizardForm.customTierDescription || '')}</textarea>
            <div class="wiz-field-err" id="wiz-custom-tier-desc-err"></div>
          </div>
          <div class="emp-field-group" style="margin-top:0.75rem;">
            <label class="emp-label" for="wiz-custom-tier-pos">Custom Hierarchy Position *</label>
            <input id="wiz-custom-tier-pos" class="emp-input" type="text" maxlength="120" placeholder="e.g. Between Level 02 and Level 03" value="${esc(state.wizardForm.hierarchyPosition || '')}" />
            <div class="wiz-hierarchy-chips">
              ${hierarchyPresets.map(p => `<button type="button" class="wiz-hierarchy-chip" data-pos="${esc(p)}">${esc(p)}</button>`).join('')}
            </div>
            <div class="wiz-field-err" id="wiz-custom-tier-pos-err"></div>
          </div>
          <div class="wiz-custom-tier-preview" id="wiz-custom-tier-preview">
            <span class="wiz-preview-kicker">Preview</span>
            <p class="wiz-preview-name" id="wiz-preview-tier-name">${esc(state.wizardForm.customTierName || 'Regional Project Coordinator')}</p>
            <p class="wiz-preview-desc" id="wiz-preview-tier-desc">${esc(state.wizardForm.customTierDescription || 'Coordinates projects across selected teams and monitors delivery progress.')}</p>
            <div class="wiz-preview-meta">
              <span class="wiz-preview-pill" id="wiz-preview-tier-ref">Custom · Reference ${esc(refLevelVal.replace('L', 'L0'))}</span>
              <span class="wiz-preview-pos" id="wiz-preview-tier-pos">${esc(state.wizardForm.hierarchyPosition || 'Between Level 02 and Level 03')}</span>
            </div>
          </div>
        </div>
      `;

      const updateCustomPreview = () => {
        const tName = (document.getElementById('wiz-custom-tier-name')?.value || '').trim();
        const tDesc = (document.getElementById('wiz-custom-tier-desc')?.value || '').trim();
        const tRef = document.getElementById('wiz-custom-tier-ref')?.value || 'L2';
        const tPos = (document.getElementById('wiz-custom-tier-pos')?.value || '').trim();
        const pName = document.getElementById('wiz-preview-tier-name');
        const pDesc = document.getElementById('wiz-preview-tier-desc');
        const pRef = document.getElementById('wiz-preview-tier-ref');
        const pPos = document.getElementById('wiz-preview-tier-pos');
        if (pName) pName.textContent = tName || 'Regional Project Coordinator';
        if (pDesc) pDesc.textContent = tDesc || 'Coordinates projects across selected teams and monitors delivery progress.';
        if (pRef) pRef.textContent = `Custom · Reference ${tRef.replace('L', 'L0')}`;
        if (pPos) pPos.textContent = tPos || 'Between Level 02 and Level 03';
      };

      const validateStep1Live = () => {
        const n = (document.getElementById('wiz-role-name')?.value || '').trim();
        const d = (document.getElementById('wiz-role-desc')?.value || '').trim();
        const tierChoice = document.getElementById('wiz-role-level')?.value || '2';
        const customMode = tierChoice === 'CUSTOM';
        const nameErr = document.getElementById('wiz-name-err');
        const descErr = document.getElementById('wiz-desc-err');
        const countEl = document.getElementById('wiz-desc-count');
        if (countEl) countEl.textContent = `${d.length} / 500 chars (min 20)`;

        let nameMsg = '';
        if (n.length > 0 && n.length < 2) nameMsg = 'Minimum 2 characters.';
        else if (RESERVED_ROLE_NAMES.has(n.toUpperCase())) nameMsg = 'Reserved system role name.';
        else if (n.length >= 2 && (state.rolesData?.roles || []).some(r => r.id !== state.wizardRoleId && r.name.toLowerCase() === n.toLowerCase())) {
          nameMsg = 'A role with this name already exists.';
        }
        if (nameErr) nameErr.textContent = nameMsg;

        let descMsg = '';
        if (d.length > 0 && d.length < 20) descMsg = `Add ${20 - d.length} more character(s) (minimum 20).`;
        if (descErr) descErr.textContent = descMsg;

        let customValid = true;
        if (customMode) {
          const tn = (document.getElementById('wiz-custom-tier-name')?.value || '').trim();
          const td = (document.getElementById('wiz-custom-tier-desc')?.value || '').trim();
          const tp = (document.getElementById('wiz-custom-tier-pos')?.value || '').trim();
          const tnErr = document.getElementById('wiz-custom-tier-name-err');
          const tdErr = document.getElementById('wiz-custom-tier-desc-err');
          const tpErr = document.getElementById('wiz-custom-tier-pos-err');
          const tdCount = document.getElementById('wiz-custom-tier-desc-count');
          if (tdCount) tdCount.textContent = `${td.length} / 500 chars (min 10)`;
          if (tnErr) tnErr.textContent = tn.length > 0 && tn.length < 2 ? 'Minimum 2 characters.' : '';
          if (tdErr) tdErr.textContent = td.length > 0 && td.length < 10 ? `Add ${10 - td.length} more character(s) (minimum 10).` : '';
          if (tpErr) tpErr.textContent = tp.length > 0 && tp.length < 2 ? 'Minimum 2 characters.' : '';
          customValid = tn.length >= 2 && tn.length <= 100 && td.length >= 10 && td.length <= 500 && tp.length >= 2 && tp.length <= 120;
          updateCustomPreview();
        }

        const valid = n.length >= 2 && n.length <= 60 && !nameMsg && d.length >= 20 && d.length <= 500 && customValid;
        if (nextBtn) nextBtn.disabled = !valid;
      };

      document.getElementById('wiz-role-name')?.addEventListener('input', validateStep1Live);
      document.getElementById('wiz-role-desc')?.addEventListener('input', validateStep1Live);
      document.getElementById('wiz-role-level')?.addEventListener('change', (e) => {
        const val = e.target.value;
        const customPanel = document.getElementById('wiz-custom-tier-section');
        if (val === 'CUSTOM') {
          state.wizardForm.operationalTierType = 'CUSTOM';
          if (customPanel) customPanel.style.display = 'block';
        } else {
          state.wizardForm.operationalTierType = 'PREDEFINED';
          state.wizardForm.accessLevel = Number(val);
          if (customPanel) customPanel.style.display = 'none';
        }
        validateStep1Live();
      });
      document.getElementById('wiz-custom-tier-reuse')?.addEventListener('change', (e) => {
        const pickedId = e.target.value;
        state.wizardForm.customTierId = pickedId;
        const found = (state.customTiers || []).find(t => String(t.id) === String(pickedId));
        if (found) {
          const nEl = document.getElementById('wiz-custom-tier-name');
          const dEl = document.getElementById('wiz-custom-tier-desc');
          const rEl = document.getElementById('wiz-custom-tier-ref');
          const pEl = document.getElementById('wiz-custom-tier-pos');
          if (nEl) nEl.value = found.name || '';
          if (dEl) dEl.value = found.description || '';
          if (rEl) rEl.value = found.referenceLevel || 'L2';
          if (pEl) pEl.value = found.hierarchyPosition || '';
        }
        validateStep1Live();
      });
      document.getElementById('wiz-custom-tier-name')?.addEventListener('input', validateStep1Live);
      document.getElementById('wiz-custom-tier-desc')?.addEventListener('input', validateStep1Live);
      document.getElementById('wiz-custom-tier-ref')?.addEventListener('change', validateStep1Live);
      document.getElementById('wiz-custom-tier-pos')?.addEventListener('input', validateStep1Live);
      body.querySelectorAll('.wiz-hierarchy-chip').forEach(chip => {
        chip.addEventListener('click', () => {
          const pEl = document.getElementById('wiz-custom-tier-pos');
          if (pEl) pEl.value = chip.dataset.pos || '';
          validateStep1Live();
        });
      });
      body.querySelectorAll('.wiz-color-dot').forEach(dot => {
        dot.addEventListener('click', () => {
          state.wizardForm.colorHex = dot.dataset.color;
          const picker = document.getElementById('wiz-role-color');
          if (picker) picker.value = dot.dataset.color;
          body.querySelectorAll('.wiz-color-dot').forEach(x => x.classList.toggle('active', x === dot));
        });
      });
      validateStep1Live();
    } else if (state.wizardStep === 2) {
      if (nextBtn) nextBtn.disabled = false;
      const opts = [
        ['PERSONAL', 'Self / Personal only', 'User can access only their own work, profile, login history, and assigned tasks.'],
        ['ASSIGNED_TEAM', 'Team scope', 'User can exercise permissions across selected teams or their assigned teams.'],
        ['DEPARTMENT', 'Department scope', 'User can access records inside selected departments and optionally subordinate teams.'],
        ['ASSIGNED_PROJECTS', 'Project scope', 'Access is restricted strictly to explicitly selected projects and their tasks.'],
        ['ORGANIZATION', 'Organization-wide (High-impact)', 'Applies enabled permissions across the active business unit (subject to permission checks).']
      ];
      const scope = state.wizardForm.accessScope;
      let resourceItems = [];
      let resourceLabel = '';
      let resourceNoun = 'items';
      if (scope === 'DEPARTMENT') {
        resourceLabel = 'Configure Department Scope';
        resourceNoun = 'departments';
        resourceItems = scopeResourcesCache.departments.map(d => ({ id: String(d.id), label: d.name }));
      } else if (scope === 'ASSIGNED_TEAM') {
        resourceLabel = 'Configure Team Scope';
        resourceNoun = 'teams';
        resourceItems = scopeResourcesCache.teams.map(t => ({ id: String(t.id), label: `${t.name}${t.departmentName ? ` (${t.departmentName})` : ''}` }));
      } else if (scope === 'ASSIGNED_PROJECTS') {
        resourceLabel = 'Configure Project Scope';
        resourceNoun = 'projects';
        resourceItems = scopeResourcesCache.projects.map(p => ({ id: String(p.id), label: p.name }));
      }

      const scopeQuery = (state.scopeSearch || '').trim().toLowerCase();
      const filteredItems = scopeQuery
        ? resourceItems.filter(i => i.label.toLowerCase().includes(scopeQuery))
        : resourceItems;
      const selectedItems = resourceItems.filter(i => state.wizardForm.scopeResourceIds.has(i.id));

      body.innerHTML = `
        <p class="role-settings-note">Select the resource boundary for this role. Effective access is always the intersection of permissions and scope.</p>
        <div class="wizard-scope-list">
          ${opts.map(([val, title, desc]) => `
            <label class="wizard-scope-option ${scope === val ? 'selected' : ''}">
              <input type="radio" name="wiz-scope" value="${val}" ${scope === val ? 'checked' : ''} />
              <div>
                <strong>${esc(title)}</strong>
                <p>${esc(desc)}</p>
              </div>
            </label>
          `).join('')}
        </div>
        ${scope === 'ORGANIZATION' ? `
          <div class="wiz-security-warnings" style="margin-top:0.75rem;">
            <strong>Organization-Wide Scope Notice</strong>
            <ul><li>Organization-wide scope does not automatically grant access to confidential HR, payroll, financial, or security information.</li></ul>
          </div>
        ` : ''}
        ${(scope === 'DEPARTMENT' || scope === 'ASSIGNED_TEAM' || scope === 'ASSIGNED_PROJECTS') ? `
          <div class="wiz-scope-resources-box">
            <div class="wiz-scope-config-header">
              <div class="emp-label" style="margin:0;">${esc(resourceLabel)} <span class="wiz-field-hint">(leave empty to bind to user’s assigned ${esc(resourceNoun)})</span></div>
              ${resourceItems.length > 4 ? `<input id="wiz-scope-search" class="emp-input wiz-scope-search" type="search" placeholder="Filter ${esc(resourceNoun)}..." value="${esc(state.scopeSearch || '')}" />` : ''}
            </div>
            ${filteredItems.length > 0 ? `
              <div class="wiz-scope-chips">
                ${filteredItems.map(item => `
                  <label class="wiz-scope-chip">
                    <input type="checkbox" class="wiz-scope-res-cb" value="${esc(item.id)}" ${state.wizardForm.scopeResourceIds.has(item.id) ? 'checked' : ''} />
                    <span>${esc(item.label)}</span>
                  </label>
                `).join('')}
              </div>
            ` : `<p class="role-settings-note" style="margin:0.35rem 0 0;">No ${esc(resourceNoun)} found in this organization${scopeQuery ? ' matching your filter' : ''}.</p>`}
            ${(scope === 'ASSIGNED_TEAM' || scope === 'DEPARTMENT') ? `
              <div class="wiz-scope-toggles">
                ${scope === 'ASSIGNED_TEAM' ? `
                  <label class="wiz-scope-toggle-label">
                    <input type="checkbox" id="wiz-scope-auto-assigned" ${state.wizardForm.includeAssignedTeams !== false ? 'checked' : ''} />
                    <span>Automatically include teams assigned to this user</span>
                  </label>
                ` : ''}
                <label class="wiz-scope-toggle-label">
                  <input type="checkbox" id="wiz-scope-subordinate" ${state.wizardForm.includeSubordinateTeams !== false ? 'checked' : ''} />
                  <span>Include subordinate teams where applicable</span>
                </label>
              </div>
            ` : ''}
            <div class="wiz-selected-scope-bar">
              <span class="kv-k">Selected scope: <strong>${selectedItems.length}</strong> ${esc(resourceNoun)}</span>
              ${selectedItems.length > 0 ? `
                <div class="wiz-selected-scope-pills">
                  ${selectedItems.map(item => `<span class="wiz-selected-pill">${esc(item.label)} <button type="button" class="wiz-remove-scope-res" data-id="${esc(item.id)}" aria-label="Remove">&times;</button></span>`).join('')}
                </div>
              ` : `<p class="role-settings-note" style="margin:0.25rem 0 0;">No specific ${esc(resourceNoun)} pinned — will apply to the user’s assigned ${esc(resourceNoun)}.</p>`}
            </div>
          </div>
        ` : ''}
      `;
      body.querySelectorAll('input[name="wiz-scope"]').forEach(radio => {
        radio.addEventListener('change', () => {
          state.wizardForm.accessScope = radio.value;
          state.wizardForm.scopeResourceIds.clear();
          state.scopeSearch = '';
          renderWizardModal();
        });
      });
      document.getElementById('wiz-scope-search')?.addEventListener('input', (e) => {
        state.scopeSearch = e.target.value;
        renderWizardModal();
        const input = document.getElementById('wiz-scope-search');
        if (input) { input.focus(); input.setSelectionRange(input.value.length, input.value.length); }
      });
      document.getElementById('wiz-scope-auto-assigned')?.addEventListener('change', (e) => {
        state.wizardForm.includeAssignedTeams = e.target.checked;
      });
      document.getElementById('wiz-scope-subordinate')?.addEventListener('change', (e) => {
        state.wizardForm.includeSubordinateTeams = e.target.checked;
      });
      body.querySelectorAll('.wiz-scope-res-cb').forEach(cb => {
        cb.addEventListener('change', () => {
          if (cb.checked) state.wizardForm.scopeResourceIds.add(cb.value);
          else state.wizardForm.scopeResourceIds.delete(cb.value);
          renderWizardModal();
        });
      });
      body.querySelectorAll('.wiz-remove-scope-res').forEach(btn => {
        btn.addEventListener('click', () => {
          state.wizardForm.scopeResourceIds.delete(btn.dataset.id);
          renderWizardModal();
        });
      });
    } else if (state.wizardStep === 3) {
      if (nextBtn) nextBtn.disabled = false;
      const selected = state.wizardForm.permissionCodes;
      const sensitiveCount = (state.catalogGroups || [])
        .flatMap(g => g.permissions || [])
        .filter(p => selected.has(p.code) && (p.riskLevel === 'HIGH' || p.riskLevel === 'CRITICAL')).length;
      const permQuery = (state.permSearch || '').trim().toLowerCase();
      const filteredGroups = (state.catalogGroups || []).map(g => {
        const perms = permQuery
          ? (g.permissions || []).filter(p => p.name.toLowerCase().includes(permQuery) || p.code.toLowerCase().includes(permQuery) || (p.description || '').toLowerCase().includes(permQuery) || g.moduleName.toLowerCase().includes(permQuery))
          : (g.permissions || []);
        return { ...g, permissions: perms };
      }).filter(g => g.permissions.length > 0);
      const allExpanded = filteredGroups.length > 0 && filteredGroups.every(g => state.expandedModules.has(g.moduleName));

      body.innerHTML = `
        <div class="wizard-perm-summary-bar">
          <span><strong>${selected.size}</strong> permissions selected${sensitiveCount > 0 ? ` · <span style="color:#B45309;font-weight:700;">${sensitiveCount} sensitive</span>` : ''} · Scope: <strong>${esc(SCOPE_LABELS[state.wizardForm.accessScope] || state.wizardForm.accessScope)}</strong></span>
          <span class="hint">Dependencies (e.g. View before Edit/Assign) are enforced automatically.</span>
        </div>
        <div class="wiz-perm-toolbar">
          <input id="wiz-perm-search" class="emp-input wiz-scope-search" style="max-width:280px;" type="search" placeholder="Search modules or permissions..." value="${esc(state.permSearch || '')}" />
          <button type="button" class="role-mini-btn" id="wiz-toggle-expand-all">${allExpanded ? 'Collapse all modules' : 'Expand all modules'}</button>
        </div>
        <div class="wizard-perm-groups">
          ${filteredGroups.map(g => {
            const enabledInMod = g.permissions.filter(p => selected.has(p.code)).length;
            const nonSystemPerms = g.permissions.filter(p => !p.systemPermission);
            const allSafeEnabled = nonSystemPerms.length > 0 && nonSystemPerms.every(p => selected.has(p.code));
            const isExpanded = Boolean(permQuery) || state.expandedModules.has(g.moduleName);
            return `
              <div class="perm-group-card ${isExpanded ? '' : 'collapsed'}">
                <div class="perm-group-head">
                  <button type="button" class="perm-group-head-toggle" data-module="${esc(g.moduleName)}">
                    <span class="perm-group-chevron">&#9662;</span>
                    <h4 style="margin:0;">${esc(g.moduleName)}</h4>
                    <span class="perm-group-count-pill ${enabledInMod > 0 ? 'has-selected' : ''}">${enabledInMod} / ${g.permissions.length}</span>
                  </button>
                  <button type="button" class="role-mini-btn wiz-toggle-module" data-module="${esc(g.moduleName)}">
                    ${allSafeEnabled ? 'Clear module' : 'Select all'}
                  </button>
                </div>
                <div class="perm-group-list">
                  ${g.permissions.map(p => `
                    <label class="perm-check-row">
                      <input type="checkbox" class="wiz-perm-cb" value="${esc(p.code)}" data-dep="${esc(p.dependsOnCode || '')}" ${selected.has(p.code) ? 'checked' : ''} />
                      <div class="perm-check-info">
                        <div class="perm-row-title">${esc(p.name)} <code class="perm-code">${esc(p.code)}</code></div>
                        <div class="perm-row-desc">${esc(p.description)}${p.dependsOnCode ? ` · Requires ${esc(p.dependsOnCode)}` : ''}</div>
                      </div>
                      <span class="risk-badge risk-badge--${esc((p.riskLevel || 'LOW').toLowerCase())}">${esc(p.riskLevel)}</span>
                    </label>
                  `).join('')}
                </div>
              </div>
            `;
          }).join('')}
        </div>
      `;
      document.getElementById('wiz-perm-search')?.addEventListener('input', (e) => {
        state.permSearch = e.target.value;
        renderWizardModal();
        const input = document.getElementById('wiz-perm-search');
        if (input) { input.focus(); input.setSelectionRange(input.value.length, input.value.length); }
      });
      document.getElementById('wiz-toggle-expand-all')?.addEventListener('click', () => {
        if (allExpanded) state.expandedModules.clear();
        else filteredGroups.forEach(g => state.expandedModules.add(g.moduleName));
        renderWizardModal();
      });
      body.querySelectorAll('.perm-group-head-toggle').forEach(btn => {
        btn.addEventListener('click', () => {
          const mod = btn.dataset.module;
          if (state.expandedModules.has(mod)) state.expandedModules.delete(mod);
          else state.expandedModules.add(mod);
          renderWizardModal();
        });
      });
      body.querySelectorAll('.wiz-perm-cb').forEach(cb => {
        cb.addEventListener('change', () => {
          const code = cb.value;
          const dep = cb.dataset.dep;
          if (cb.checked) {
            state.wizardForm.permissionCodes.add(code);
            if (dep && !state.wizardForm.permissionCodes.has(dep)) {
              state.wizardForm.permissionCodes.add(dep);
              toast(`Auto-enabled dependency ${dep} required by ${code}`);
            }
          } else {
            state.wizardForm.permissionCodes.delete(code);
            // Cascade-disable permissions that depend on the unchecked permission
            const removedDeps = [];
            (state.catalogGroups || []).flatMap(g => g.permissions || []).forEach(p => {
              if (p.dependsOnCode === code && state.wizardForm.permissionCodes.has(p.code)) {
                state.wizardForm.permissionCodes.delete(p.code);
                removedDeps.push(p.code);
              }
            });
            if (removedDeps.length > 0) {
              toast(`Removed ${code} and dependent permissions: ${removedDeps.join(', ')}`);
            }
          }
          renderWizardModal();
        });
      });
      body.querySelectorAll('.wiz-toggle-module').forEach(btn => {
        btn.addEventListener('click', () => {
          const group = state.catalogGroups.find(g => g.moduleName === btn.dataset.module);
          if (!group) return;
          const nonSystem = group.permissions.filter(p => !p.systemPermission);
          const allOn = nonSystem.length > 0 && nonSystem.every(p => state.wizardForm.permissionCodes.has(p.code));
          group.permissions.forEach(p => {
            if (allOn) {
              state.wizardForm.permissionCodes.delete(p.code);
            } else if (!p.systemPermission) {
              state.wizardForm.permissionCodes.add(p.code);
              if (p.dependsOnCode) state.wizardForm.permissionCodes.add(p.dependsOnCode);
            }
          });
          if (!allOn && group.permissions.some(p => p.systemPermission)) {
            toast('Standard permissions selected; sensitive system permissions require explicit selection.');
          }
          renderWizardModal();
        });
      });
    } else if (state.wizardStep === 4) {
      if (nextBtn) nextBtn.disabled = false;
      const permsList = Array.from(state.wizardForm.permissionCodes);
      const diff = state.previewDiff;
      const warnings = [];
      if (state.wizardForm.accessScope === 'ORGANIZATION') warnings.push('This role has organization-wide visibility within its granted modules.');
      if (state.wizardForm.accessScope === 'DEPARTMENT') warnings.push('This role has department-wide visibility.');
      if (permsList.some(c => c.startsWith('EMPLOYEE_'))) warnings.push('This role has access to employee records.');
      if (permsList.some(c => c.includes('EXPORT'))) warnings.push('This role can export permitted reports.');
      if (permsList.some(c => c.includes('APPROVE') || c === 'ROLE_MANAGE')) warnings.push('This role includes sensitive approval or role-governance permissions.');

      const isCustomTier = state.wizardForm.operationalTierType === 'CUSTOM';
      if (isCustomTier) warnings.push('Custom operational tier is descriptive classification only; actual access is enforced by the configured scope and permissions.');
      const tierDisplay = isCustomTier
        ? `Custom · ${esc(state.wizardForm.customTierName)} (${esc(state.wizardForm.referenceLevel)} · ${esc(state.wizardForm.hierarchyPosition)})`
        : `Level 0${state.wizardForm.accessLevel}`;

      const moduleSummary = (state.catalogGroups || []).map(g => {
        const granted = (g.permissions || []).filter(p => state.wizardForm.permissionCodes.has(p.code)).map(p => p.name);
        return granted.length ? `<div class="wiz-review-mod-row"><strong>${esc(g.moduleName)}</strong><span>${esc(granted.join(', '))}</span></div>` : '';
      }).filter(Boolean).join('');

      body.innerHTML = `
        <div class="role-detail-kv-grid">
          <div class="role-kv-card"><span class="kv-k">Role Name</span><strong class="kv-v">${esc(state.wizardForm.name)}</strong></div>
          <div class="role-kv-card"><span class="kv-k">Access Scope</span><strong class="kv-v">${esc(SCOPE_LABELS[state.wizardForm.accessScope] || state.wizardForm.accessScope)}${state.wizardForm.scopeResourceIds.size ? ` (${state.wizardForm.scopeResourceIds.size} selected)` : ''}</strong></div>
          <div class="role-kv-card"><span class="kv-k">Operational Tier</span><strong class="kv-v">${tierDisplay}</strong></div>
          <div class="role-kv-card"><span class="kv-k">Permissions Enabled</span><strong class="kv-v">${permsList.length}</strong></div>
        </div>
        ${warnings.length ? `
          <div class="wiz-security-warnings">
            <strong>Security &amp; Scope Advisories</strong>
            <ul>${warnings.map(w => `<li>${esc(w)}</li>`).join('')}</ul>
          </div>
        ` : ''}
        ${moduleSummary ? `<div class="wiz-review-modules">${moduleSummary}</div>` : ''}
        ${diff ? `
          <div class="impact-preview-box">
            <h4>Change Impact Preview</h4>
            <p><strong>${diff.affectedUserCount}</strong> active employee(s) currently hold this role. Existing tasks, projects, and work history remain preserved.</p>
            ${diff.permissionsAdded?.length ? `<p class="history-diff added"><strong>+ Adding (${diff.permissionsAdded.length}):</strong> ${esc(diff.permissionsAdded.join(', '))}</p>` : ''}
            ${diff.permissionsRemoved?.length ? `<p class="history-diff removed"><strong>- Removing (${diff.permissionsRemoved.length}):</strong> ${esc(diff.permissionsRemoved.join(', '))}</p>` : ''}
          </div>
        ` : `<p class="role-settings-note" style="margin-top:0.65rem;">Impact: <strong>0</strong> existing users affected on creation. Role will be active for assignment.</p>`}
        <div class="emp-field-group" style="margin-top:0.85rem;">
          <label class="emp-label" for="wiz-role-reason">Audit Reason (Optional)</label>
          <input id="wiz-role-reason" class="emp-input" type="text" placeholder="e.g. Needed specialized permission set for sprint managers" value="${esc(state.wizardForm.reason)}" />
        </div>
      `;
    }
  }

  function syncStepInputs() {
    if (state.wizardStep === 1) {
      const name = document.getElementById('wiz-role-name')?.value?.trim() || '';
      const desc = document.getElementById('wiz-role-desc')?.value?.trim() || '';
      const lvlRaw = document.getElementById('wiz-role-level')?.value || '2';
      const col = document.getElementById('wiz-role-color')?.value || '#6366F1';
      state.wizardForm.name = name;
      state.wizardForm.description = desc;
      state.wizardForm.colorHex = col;
      if (lvlRaw === 'CUSTOM') {
        state.wizardForm.operationalTierType = 'CUSTOM';
        state.wizardForm.customTierId = document.getElementById('wiz-custom-tier-reuse')?.value || '';
        state.wizardForm.customTierName = document.getElementById('wiz-custom-tier-name')?.value?.trim() || '';
        state.wizardForm.customTierDescription = document.getElementById('wiz-custom-tier-desc')?.value?.trim() || '';
        state.wizardForm.referenceLevel = document.getElementById('wiz-custom-tier-ref')?.value || 'L2';
        state.wizardForm.hierarchyPosition = document.getElementById('wiz-custom-tier-pos')?.value?.trim() || '';
        if (!state.wizardForm.customTierName || state.wizardForm.customTierName.length < 2) {
          toast('Custom level name must be at least 2 characters.');
          return false;
        }
        if (!state.wizardForm.customTierDescription || state.wizardForm.customTierDescription.length < 10) {
          toast('Custom level description must be at least 10 characters.');
          return false;
        }
        if (!state.wizardForm.hierarchyPosition || state.wizardForm.hierarchyPosition.length < 2) {
          toast('Custom hierarchy position is required.');
          return false;
        }
      } else {
        state.wizardForm.operationalTierType = 'PREDEFINED';
        state.wizardForm.accessLevel = Number(lvlRaw);
      }
      if (!name || name.length < 2) {
        toast('Role name must be at least 2 characters.');
        return false;
      }
      if (!desc || desc.length < 20) {
        toast('Role description must be at least 20 characters.');
        return false;
      }
    } else if (state.wizardStep === 3) {
      if (state.wizardForm.permissionCodes.size === 0) {
        toast('Select at least one permission.');
        return false;
      }
    } else if (state.wizardStep === 4) {
      state.wizardForm.reason = document.getElementById('wiz-role-reason')?.value?.trim() || '';
    }
    return true;
  }

  async function saveWizard() {
    if (!syncStepInputs()) return;
    const isCustomTier = state.wizardForm.operationalTierType === 'CUSTOM';
    const payload = {
      name: state.wizardForm.name,
      description: state.wizardForm.description,
      accessScope: state.wizardForm.accessScope,
      operationalTierType: state.wizardForm.operationalTierType || 'PREDEFINED',
      accessLevel: isCustomTier ? null : state.wizardForm.accessLevel,
      customTierId: isCustomTier && state.wizardForm.customTierId ? state.wizardForm.customTierId : null,
      customTierName: isCustomTier ? state.wizardForm.customTierName : null,
      customTierDescription: isCustomTier ? state.wizardForm.customTierDescription : null,
      referenceLevel: isCustomTier ? state.wizardForm.referenceLevel : null,
      hierarchyPosition: isCustomTier ? state.wizardForm.hierarchyPosition : null,
      colorHex: state.wizardForm.colorHex,
      iconName: state.wizardForm.iconName || 'sparkles',
      permissionCodes: Array.from(state.wizardForm.permissionCodes),
      scopeResourceIds: Array.from(state.wizardForm.scopeResourceIds || []),
      reason: state.wizardForm.reason || null
    };
    try {
      if (state.wizardMode === 'edit' && state.wizardRoleId) {
        await apiJson(`/api/org-roles/${state.wizardRoleId}`, { method: 'PUT', body: JSON.stringify(payload) });
        toast('Custom role updated and audited');
      } else {
        await apiJson('/api/org-roles', { method: 'POST', body: JSON.stringify(payload) });
        toast('Custom role created');
      }
      closeModal('role-wizard-modal');
      await refresh();
    } catch (err) {
      toast(err.message);
    }
  }

  async function handleArchiveRole(roleId) {
    const reason = prompt('Optional audit reason for archiving this custom role:');
    if (reason === null) return;
    try {
      await apiJson(`/api/org-roles/${roleId}/archive`, {
        method: 'POST',
        body: JSON.stringify({ reason })
      });
      toast('Role archived');
      await refresh();
    } catch (err) {
      toast(err.message);
    }
  }

  async function handleRestoreRole(roleId) {
    try {
      await apiJson(`/api/org-roles/${roleId}/restore`, { method: 'POST', body: '{}' });
      toast('Role restored to Active');
      await refresh();
    } catch (err) {
      toast(err.message);
    }
  }

  async function openAssignRoleForUser(userObj) {
    if (!userObj || !userObj.userId) {
      toast('This employee account does not have an active user login yet.');
      return;
    }
    if (!state.rolesData) await refresh();
    state.assignTargetUser = userObj;
    const nameEl = document.getElementById('assign-role-user-name');
    const selectEl = document.getElementById('assign-role-select');
    const reasonEl = document.getElementById('assign-role-reason');
    if (nameEl) nameEl.textContent = `${userObj.fullName} (${userObj.email || ''})`;
    if (reasonEl) reasonEl.value = '';

    const roles = (state.rolesData?.roles || []).filter(r => r.status !== 'ARCHIVED' && r.canAssignUsers);
    if (selectEl) {
      selectEl.innerHTML = roles.map(r => `<option value="${esc(r.id)}">${esc(r.name)} (${r.roleType === 'SYSTEM' ? `L${r.accessLevel}` : 'Custom'})</option>`).join('');
    }
    document.getElementById('assign-user-role-modal')?.classList.add('open');
  }

  function closeModal(id) {
    document.getElementById(id)?.classList.remove('open');
  }

  function bindStaticEvents() {
    document.getElementById('btn-create-role')?.addEventListener('click', () => openCreateWizard());

    document.querySelectorAll('.roles-filter-pill').forEach(btn => {
      btn.addEventListener('click', () => {
        state.filter = btn.dataset.filter || 'ALL';
        refresh();
      });
    });

    const searchInput = document.getElementById('roles-search-input');
    if (searchInput) {
      let debounceT = null;
      searchInput.addEventListener('input', () => {
        clearTimeout(debounceT);
        debounceT = setTimeout(() => {
          state.search = searchInput.value.trim();
          refresh();
        }, 180);
      });
    }

    document.querySelectorAll('#role-detail-tabs .role-detail-tab').forEach(tab => {
      tab.addEventListener('click', () => {
        state.detailTab = tab.dataset.tab || 'overview';
        renderRoleDetailModal();
      });
    });

    document.getElementById('btn-close-role-detail')?.addEventListener('click', () => closeModal('role-detail-modal'));
    document.getElementById('btn-close-role-wizard')?.addEventListener('click', () => closeModal('role-wizard-modal'));
    document.getElementById('btn-cancel-role-wizard')?.addEventListener('click', () => closeModal('role-wizard-modal'));

    document.getElementById('btn-wizard-prev')?.addEventListener('click', () => {
      if (state.wizardStep > 1) {
        state.wizardStep--;
        renderWizardModal();
      }
    });

    document.getElementById('btn-wizard-next')?.addEventListener('click', async () => {
      if (!syncStepInputs()) return;
      if (state.wizardStep < 4) {
        state.wizardStep++;
        if (state.wizardStep === 4 && state.wizardMode === 'edit' && state.wizardRoleId) {
          try {
            state.previewDiff = await apiJson(`/api/org-roles/${state.wizardRoleId}/preview-edit`, {
              method: 'POST',
              body: JSON.stringify({
                name: state.wizardForm.name,
                description: state.wizardForm.description,
                accessScope: state.wizardForm.accessScope,
                accessLevel: state.wizardForm.accessLevel,
                permissionCodes: Array.from(state.wizardForm.permissionCodes)
              })
            });
          } catch (_) {
            state.previewDiff = null;
          }
        }
        renderWizardModal();
      }
    });

    document.getElementById('btn-wizard-save')?.addEventListener('click', saveWizard);

    document.getElementById('btn-close-assign-role-modal')?.addEventListener('click', () => closeModal('assign-user-role-modal'));
    document.getElementById('btn-cancel-assign-role')?.addEventListener('click', () => closeModal('assign-user-role-modal'));
    document.getElementById('btn-confirm-assign-role')?.addEventListener('click', async () => {
      const target = state.assignTargetUser;
      const roleId = document.getElementById('assign-role-select')?.value;
      const reason = document.getElementById('assign-role-reason')?.value?.trim() || null;
      if (!target || !roleId) return;
      try {
        await apiJson(`/api/users/${target.userId}/role`, {
          method: 'PUT',
          body: JSON.stringify({ roleId, reason })
        });
        toast(`Role assigned to ${target.fullName}`);
        closeModal('assign-user-role-modal');
        await refresh();
        if (typeof state.onAssignedCallback === 'function') state.onAssignedCallback();
      } catch (err) {
        toast(err.message);
      }
    });
  }

  function init(opts = {}) {
    if (opts.getEmployeesDirectory) state.getEmployeesDirectory = opts.getEmployeesDirectory;
    if (opts.onAssigned) state.onAssignedCallback = opts.onAssigned;
    if (opts.toastFn) state.toastFn = opts.toastFn;
    bindStaticEvents();
    refresh();
  }

  window.BrickRolesManager = {
    init,
    refresh,
    openCreateWizard,
    openAssignRoleForUser
  };

  async function initStandalonePage() {
    if (!document.getElementById('roles-page-shell')) return;
    let user = null;
    try {
      if (window.Auth && typeof Auth.requireAuth === 'function') {
        user = await Auth.requireAuth();
      } else if (window.Auth && typeof Auth.checkSession === 'function') {
        user = await Auth.checkSession();
      }
      if (!user) {
        if (window.Api && typeof window.Api.redirectToLogin === 'function') {
          window.Api.redirectToLogin();
        }
        return;
      }
      const [sbRes, nbRes] = await Promise.all([
        fetch('/fragments/sidebar/sidebar.html?v=23'),
        fetch('/fragments/navbar/navbar.html')
      ]);
      if (sbRes.ok) {
        const sb = document.getElementById('sidebar-mount');
        if (sb) {
          sb.innerHTML = await sbRes.text();
          if (window.Sidebar && typeof Sidebar.init === 'function') Sidebar.init(user);
        }
      }
      if (nbRes.ok) {
        const nb = document.getElementById('navbar-mount');
        if (nb) {
          nb.innerHTML = await nbRes.text();
          if (window.Navbar && typeof Navbar.init === 'function') Navbar.init(user);
        }
      }
    } catch (err) {
      console.warn('Could not mount standalone roles fragments:', err);
    }
    init();
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', initStandalonePage);
  } else {
    initStandalonePage();
  }
})();
