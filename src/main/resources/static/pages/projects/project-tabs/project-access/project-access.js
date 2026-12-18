(function (window) {
  'use strict';

  const State = {
    projectId: null,
    summary: null,
    options: null,
    tasks: [],
    docs: [],
    templateHtml: null
  };

  async function ensureTemplateLoaded() {
    if (State.templateHtml) return State.templateHtml;
    const res = await fetch(`/pages/projects/project-tabs/project-access/project-access.html?t=${Date.now()}`, {
      credentials: 'same-origin'
    });
    if (!res.ok) throw new Error(`Template HTTP ${res.status}`);
    State.templateHtml = await res.text();
    return State.templateHtml;
  }

  function esc(str) { return window.BrickUtils ? window.BrickUtils.esc(str) : String(str ?? ''); }

  function csrfHeaders(extra = {}) {
    return window.Api ? window.Api.csrfHeaders(extra) : { ...extra };
  }

  async function mount(container, projectId) {
    if (!container || !projectId) return;
    State.projectId = projectId;
    container.innerHTML = '<div class="pacc-empty">Loading project access &amp; isolation settings...</div>';

    try {
      const [_, accRes, optRes] = await Promise.all([
        ensureTemplateLoaded(),
        fetch(`/api/projects/${encodeURIComponent(projectId)}/access`, { credentials: 'same-origin' }),
        fetch('/api/projects/options', { credentials: 'same-origin' }).catch(() => null)
      ]);

      if (accRes.status === 403) {
        container.innerHTML = '<div class="pacc-empty">You do not have full project access to view team isolation and grant controls.</div>';
        return;
      }
      if (!accRes.ok) {
        throw new Error(`HTTP ${accRes.status}`);
      }
      State.summary = await accRes.json();
      if (optRes && optRes.ok) {
        State.options = await optRes.json();
      }
      render(container);
    } catch (err) {
      console.error('[ProjectAccess] Failed to load:', err);
      container.innerHTML = `<div class="pacc-empty">Unable to load project access details (${esc(err.message)}).</div>`;
    }
  }

  function render(container) {
    const s = State.summary;
    if (!s) return;

    const assignedTeamsHtml = (s.assignedTeams || []).length
      ? s.assignedTeams.map(t => `
          <div class="pacc-item-row">
            <div class="pacc-item-main">
              <span class="pacc-item-name">${esc(t.teamName)}</span>
              <span class="pacc-item-sub">${esc(t.departmentName || 'Department')} · Lead: ${esc(t.teamLeadName || 'Unassigned')} · ${t.memberCount || 0} members</span>
            </div>
            <span class="pacc-badge ${t.primary ? 'pacc-badge--primary' : ''}">${t.primary ? 'Primary Team' : 'Assigned'}</span>
          </div>
        `).join('')
      : '<div class="pacc-empty">No assigned team recorded.</div>';

    const teamMembersHtml = (s.teamMembers || []).length
      ? s.teamMembers.map(m => `
          <div class="pacc-item-row">
            <div class="pacc-item-main">
              <span class="pacc-item-name">${esc(m.fullName)}</span>
              <span class="pacc-item-sub">${esc(m.email || '')} · ${esc(m.role || 'Member')} (${esc(m.sourceType || 'TEAM')})</span>
            </div>
            <span class="pacc-badge pacc-badge--primary">${esc(m.role || 'Member')}</span>
          </div>
        `).join('')
      : '<div class="pacc-empty">No active team members assigned yet.</div>';

    const membersHtml = (s.explicitMembers || []).length
      ? s.explicitMembers.map(m => `
          <div class="pacc-item-row">
            <div class="pacc-item-main">
              <span class="pacc-item-name">${esc(m.fullName)}</span>
              <span class="pacc-item-sub">${esc(m.email || '')} · ${esc(m.role)} (${esc(m.sourceType || 'EXPLICIT')})</span>
            </div>
            <div style="display:flex;align-items:center;gap:0.4rem;">
              <span class="pacc-badge">${esc(m.role)}</span>
              ${s.canManageAccess ? `<button type="button" class="pacc-btn-danger" data-remove-member="${esc(m.userId)}">Remove</button>` : ''}
            </div>
          </div>
        `).join('')
      : '<div class="pacc-empty">Access is controlled by assigned team membership. Add explicit members only when needed.</div>';

    const grantsHtml = (s.accessGrants || []).length
      ? s.accessGrants.map(g => {
        const isFull = g.accessScope === 'FULL_COLLABORATION';
        const taskCount = (g.grantedTaskIds || []).length;
        const docCount = (g.grantedDocumentIds || []).length;
        const scopeLabel = isFull ? 'Full Collaboration' : `Limited (${taskCount} tasks, ${docCount} docs)`;
        return `
            <div class="pacc-item-row">
              <div class="pacc-item-main">
                <span class="pacc-item-name">${esc(g.granteeName)}</span>
                <span class="pacc-item-sub">${esc(g.granteeType)} · Level: ${esc(g.permissionLevel)} · Granted by ${esc(g.grantedByName || 'Manager')}${g.reason ? ` · "${esc(g.reason)}"` : ''}</span>
              </div>
              <div style="display:flex;align-items:center;gap:0.45rem;flex-wrap:wrap;">
                <span class="pacc-badge ${isFull ? 'pacc-badge--full' : 'pacc-badge--limited'}">${esc(scopeLabel)}</span>
                ${s.canManageAccess ? `<button type="button" class="pacc-btn-danger" data-revoke-grant="${esc(g.id)}">Revoke</button>` : ''}
              </div>
            </div>
          `;
      }).join('')
      : '<div class="pacc-empty">No cross-team or external collaborator grants. Sibling teams in the same department remain isolated.</div>';

    container.innerHTML = State.templateHtml || '';

    const setText = (id, text) => {
      const el = container.querySelector('#' + id);
      if (el) el.textContent = text;
    };

    setText('pacc-policy-eyebrow', `DATA ISOLATION & ACCESS CONTROL · ${s.visibilityScope || 'TEAM_RESTRICTED'}`);
    setText('pacc-policy-title', `${s.primaryTeamName || 'Assigned Team'} · ${s.departmentName || 'Department'}`);
    const policySub = container.querySelector('#pacc-policy-sub');
    if (policySub) {
      policySub.innerHTML = `Default policy: <strong>${esc(s.accessPolicy || 'ASSIGNED_TEAM_AND_MANAGEMENT')}</strong>. Only active members of the assigned team, the ${esc(s.departmentName || 'department')} Head, authorized Admins/Owner, and explicit grants below can access this project.`;
    }

    const bannerActions = container.querySelector('#pacc-banner-actions');
    if (bannerActions) bannerActions.style.display = s.canManageAccess ? '' : 'none';

    const changeLeadBtn = container.querySelector('#pacc-btn-change-lead');
    if (changeLeadBtn) changeLeadBtn.style.display = s.canChangeLead ? '' : 'none';
    const transferSecBtn = container.querySelector('#pacc-btn-transfer-sec');
    if (transferSecBtn) transferSecBtn.style.display = s.canTransferTeam ? '' : 'none';

    setText('pacc-meta-dept', s.departmentName || 'Unassigned');
    setText('pacc-meta-team', s.primaryTeamName || 'Unassigned');
    setText('pacc-meta-lead', s.projectLeadName || 'Unassigned');
    setText('pacc-meta-owner', s.projectOwnerName || 'Unassigned');

    const leaders = Array.isArray(s.leadershipContacts) ? s.leadershipContacts : [];
    const leadershipHtml = leaders.length
      ? leaders.map((l, idx) => `
          <div class="pacc-item-row">
            <div class="pacc-item-main">
              <span class="pacc-item-name">${esc(l.fullName)}</span>
              <span class="pacc-item-sub">${esc(l.roleLabel)} · ${esc(l.unitName || '')}${l.email ? ` · ${esc(l.email)}` : ''}</span>
            </div>
            <div class="pacc-leader-actions">
              <span class="pacc-badge">${esc(l.roleLabel)}</span>
              <button type="button" class="pacc-btn-mini" data-pacc-contact-leader="${idx}">Contact</button>
              <button type="button" class="pacc-btn-mini-dark" data-pacc-meet-leader="${idx}">Schedule Meeting</button>
            </div>
          </div>
        `).join('')
      : '<div class="pacc-empty">No department or team leadership contacts assigned yet.</div>';

    const assignedTeamsList = container.querySelector('#pacc-assigned-teams-list');
    if (assignedTeamsList) assignedTeamsList.innerHTML = assignedTeamsHtml;
    const leadershipList = container.querySelector('#pacc-leadership-list');
    if (leadershipList) leadershipList.innerHTML = leadershipHtml;

    setText('pacc-meta-dept-sub', [s.departmentCode, s.departmentStatus].filter(Boolean).join(' · '));

    const teamMembersList = container.querySelector('#pacc-team-members-list');
    if (teamMembersList) teamMembersList.innerHTML = teamMembersHtml;

    const addMemberBtn = container.querySelector('#pacc-btn-add-member');
    if (addMemberBtn) addMemberBtn.style.display = (s.canManageMembers || s.canManageAccess) ? '' : 'none';
    const membersList = container.querySelector('#pacc-explicit-members-list');
    if (membersList) membersList.innerHTML = membersHtml;

    setText('pacc-grants-title', `Active Access Grants (${(s.accessGrants || []).length})`);
    const grantSecBtn = container.querySelector('#pacc-btn-grant-sec');
    if (grantSecBtn) grantSecBtn.style.display = s.canManageAccess ? '' : 'none';
    const grantsList = container.querySelector('#pacc-grants-list');
    if (grantsList) grantsList.innerHTML = grantsHtml;

    bindEvents(container);
  }

  function bindEvents(container) {
    const openGrant = () => openGrantModal(container);
    const openTransfer = () => openTransferModal(container);

    container.querySelector('#pacc-btn-grant')?.addEventListener('click', openGrant);
    container.querySelector('#pacc-btn-grant-sec')?.addEventListener('click', openGrant);
    container.querySelector('#pacc-btn-transfer')?.addEventListener('click', openTransfer);
    container.querySelector('#pacc-btn-change-lead')?.addEventListener('click', () => openChangeLeadModal(container));
    container.querySelector('#pacc-btn-transfer-sec')?.addEventListener('click', openTransfer);
    container.querySelector('#pacc-btn-add-member')?.addEventListener('click', () => openAddMemberModal(container));

    const leaders = Array.isArray(State.summary?.leadershipContacts) ? State.summary.leadershipContacts : [];
    container.querySelectorAll('[data-pacc-contact-leader]').forEach(btn => {
      btn.addEventListener('click', () => {
        const leader = leaders[Number(btn.getAttribute('data-pacc-contact-leader'))];
        if (leader) openContactLeaderModal(leader);
      });
    });
    container.querySelectorAll('[data-pacc-meet-leader]').forEach(btn => {
      btn.addEventListener('click', () => {
        const leader = leaders[Number(btn.getAttribute('data-pacc-meet-leader'))];
        if (leader) openScheduleMeetingModal(leader);
      });
    });

    container.querySelectorAll('[data-revoke-grant]').forEach(btn => {
      btn.addEventListener('click', async () => {
        const gid = btn.getAttribute('data-revoke-grant');
        if (!gid || !confirm('Revoke this cross-team access grant immediately?')) return;
        const res = await fetch(`/api/projects/${encodeURIComponent(State.projectId)}/access-grants/${encodeURIComponent(gid)}`, {
          method: 'DELETE',
          credentials: 'same-origin',
          headers: csrfHeaders()
        });
        if (res.ok) {
          await mount(container, State.projectId);
        } else {
          alert('Could not revoke access grant.');
        }
      });
    });

    container.querySelectorAll('[data-remove-member]').forEach(btn => {
      btn.addEventListener('click', async () => {
        const uid = btn.getAttribute('data-remove-member');
        if (!uid || !confirm('Remove this explicit project member?')) return;
        const res = await fetch(`/api/projects/${encodeURIComponent(State.projectId)}/members/${encodeURIComponent(uid)}`, {
          method: 'DELETE',
          credentials: 'same-origin',
          headers: csrfHeaders()
        });
        if (res.ok) {
          await mount(container, State.projectId);
        } else {
          alert('Could not remove member.');
        }
      });
    });
  }

  async function ensureTasksAndDocs() {
    const [tRes, dRes] = await Promise.all([
      fetch(`/api/projects/${encodeURIComponent(State.projectId)}/tasks`, { credentials: 'same-origin' }).catch(() => null),
      fetch(`/api/projects/${encodeURIComponent(State.projectId)}/documents`, { credentials: 'same-origin' }).catch(() => null)
    ]);
    if (tRes && tRes.ok) {
      const td = await tRes.json();
      const allTasks = [];
      (td.taskGroups || []).forEach(g => (g.tasks || []).forEach(t => allTasks.push(t)));
      // Also fetch raw task UUIDs via search or task list
      State.tasks = allTasks;
    }
    if (dRes && dRes.ok) {
      const dd = await dRes.json();
      State.docs = dd.library?.documents || [];
    }
  }

  async function openGrantModal(container) {
    await ensureTasksAndDocs();
    let modal = document.getElementById('pacc-grant-modal');
    if (!modal) {
      modal = document.createElement('div');
      modal.id = 'pacc-grant-modal';
      modal.className = 'pacc-modal-backdrop';
      document.body.appendChild(modal);
    }

    const teams = (State.options?.allActiveTeams || State.options?.teams || [])
      .filter(t => String(t.id) !== String(State.summary?.primaryTeamId));
    const users = State.options?.collaboratorUsers || State.options?.owners || [];
    const docs = State.docs || [];

    // Fetch raw tasks from /api/tasks/options? no, we can fetch /api/tasks or /api/dashboard/data
    let taskRows = [];
    try {
      const sRes = await fetch(`/api/search?q=&category=TASKS&projectId=${encodeURIComponent(State.projectId)}`, { credentials: 'same-origin' });
      if (sRes.ok) {
        const sData = await sRes.json();
        taskRows = sData.tasks || [];
      }
    } catch (_) { }

    modal.innerHTML = `
      <div class="pacc-modal-card" role="dialog" aria-label="Grant Project Access">
        <div class="pacc-modal-head">
          <div>
            <span class="pacc-card-tag">CROSS-TEAM COLLABORATION</span>
            <h3 class="pacc-card-title">Grant Project Access</h3>
          </div>
          <button type="button" class="pacc-btn-ghost" id="pacc-grant-close">&times;</button>
        </div>

        <form id="pacc-grant-form" style="display:flex;flex-direction:column;gap:0.85rem;">
          <div class="pacc-grid-two">
            <div class="pacc-field">
              <label for="pacc-grantee-type">Grantee Type</label>
              <select id="pacc-grantee-type" class="pacc-select">
                <option value="TEAM">Another Team</option>
                <option value="USER">Specific Employee</option>
              </select>
            </div>
            <div class="pacc-field">
              <label for="pacc-grantee-id">Select Team / Employee</label>
              <select id="pacc-grantee-id" class="pacc-select" required></select>
            </div>
          </div>

          <div class="pacc-grid-two">
            <div class="pacc-field">
              <label for="pacc-access-scope">Access Mode</label>
              <select id="pacc-access-scope" class="pacc-select">
                <option value="LIMITED_COLLABORATION">Limited (Selected Tasks / Docs Only)</option>
                <option value="FULL_COLLABORATION">Full Project Collaboration</option>
              </select>
            </div>
            <div class="pacc-field">
              <label for="pacc-perm-level">Permission Level</label>
              <select id="pacc-perm-level" class="pacc-select">
                <option value="CONTRIBUTOR">Contributor (Edit/Comment)</option>
                <option value="VIEWER">Viewer (Read Only)</option>
                <option value="MANAGER">Manager</option>
              </select>
            </div>
          </div>

          <div id="pacc-limited-fields" style="display:flex;flex-direction:column;gap:0.75rem;">
            <div class="pacc-field">
              <label>Allowed Tasks (${taskRows.length})</label>
              <div class="pacc-checklist" id="pacc-task-checklist">
                ${taskRows.length ? taskRows.map(t => `
                  <label class="pacc-check-row">
                    <input type="checkbox" name="pacc-task" value="${esc(t.id)}">
                    <span>${esc(t.taskCode || '')} · ${esc(t.title)}</span>
                  </label>
                `).join('') : '<span style="font-size:0.78rem;color:#777;">No project tasks available yet.</span>'}
              </div>
            </div>

            <div class="pacc-field">
              <label>Required Attachments / Documents (${docs.length})</label>
              <div class="pacc-checklist" id="pacc-doc-checklist">
                ${docs.length ? docs.map(d => `
                  <label class="pacc-check-row">
                    <input type="checkbox" name="pacc-doc" value="${esc(d.id)}">
                    <span>${esc(d.docNumber || '')} · ${esc(d.title)}</span>
                  </label>
                `).join('') : '<span style="font-size:0.78rem;color:#777;">No project documents uploaded yet.</span>'}
              </div>
            </div>
          </div>

          <div class="pacc-field">
            <label for="pacc-grant-reason">Reason / Audit Note</label>
            <textarea id="pacc-grant-reason" class="pacc-textarea" rows="2" placeholder="e.g. Frontend Team needs API integration task access"></textarea>
          </div>

          <div style="display:flex;justify-content:flex-end;gap:0.5rem;">
            <button type="button" class="pacc-btn-ghost" id="pacc-grant-cancel">Cancel</button>
            <button type="submit" class="pacc-btn-dark">Confirm Grant</button>
          </div>
        </form>
      </div>
    `;

    const typeSel = modal.querySelector('#pacc-grantee-type');
    const idSel = modal.querySelector('#pacc-grantee-id');
    const scopeSel = modal.querySelector('#pacc-access-scope');
    const limBox = modal.querySelector('#pacc-limited-fields');

    const syncGranteeOptions = () => {
      if (typeSel.value === 'TEAM') {
        idSel.innerHTML = teams.length
          ? teams.map(t => `<option value="${esc(t.id)}">${esc(t.name)}${t.departmentName ? ` (${esc(t.departmentName)})` : ''}</option>`).join('')
          : '<option value="">No other active teams available</option>';
      } else {
        idSel.innerHTML = users.length
          ? users.map(u => `<option value="${esc(u.id)}">${esc(u.name)} (${esc(u.email || '')})</option>`).join('')
          : '<option value="">No active employees available</option>';
      }
    };
    syncGranteeOptions();
    typeSel.addEventListener('change', syncGranteeOptions);
    scopeSel.addEventListener('change', () => {
      limBox.style.display = scopeSel.value === 'LIMITED_COLLABORATION' ? 'flex' : 'none';
    });

    const close = () => modal.classList.remove('open');
    modal.querySelector('#pacc-grant-close').onclick = close;
    modal.querySelector('#pacc-grant-cancel').onclick = close;

    modal.querySelector('#pacc-grant-form').onsubmit = async (e) => {
      e.preventDefault();
      const taskIds = Array.from(modal.querySelectorAll('input[name="pacc-task"]:checked')).map(i => i.value);
      const documentIds = Array.from(modal.querySelectorAll('input[name="pacc-doc"]:checked')).map(i => i.value);
      const res = await fetch(`/api/projects/${encodeURIComponent(State.projectId)}/access-grants`, {
        method: 'POST',
        credentials: 'same-origin',
        headers: csrfHeaders({ 'Content-Type': 'application/json' }),
        body: JSON.stringify({
          granteeType: typeSel.value,
          granteeId: idSel.value,
          accessScope: scopeSel.value,
          permissionLevel: modal.querySelector('#pacc-perm-level').value,
          taskIds,
          documentIds,
          canEditTasks: true,
          canCommentTasks: true,
          canViewAttachments: true,
          reason: modal.querySelector('#pacc-grant-reason').value
        })
      });
      if (!res.ok) {
        const err = await res.json().catch(() => ({}));
        alert(err.message || 'Could not grant access.');
        return;
      }
      close();
      await mount(container, State.projectId);
    };

    modal.classList.add('open');
  }

  async function openTransferModal(container) {
    let modal = document.getElementById('pacc-transfer-modal');
    if (!modal) {
      modal = document.createElement('div');
      modal.id = 'pacc-transfer-modal';
      modal.className = 'pacc-modal-backdrop';
      document.body.appendChild(modal);
    }

    const teams = (State.options?.allActiveTeams || State.options?.teams || [])
      .filter(t => String(t.id) !== String(State.summary?.primaryTeamId));

    modal.innerHTML = `
      <div class="pacc-modal-card" role="dialog" aria-label="Transfer Project Team">
        <div class="pacc-modal-head">
          <div>
            <span class="pacc-card-tag">PROJECT TEAM TRANSFER</span>
            <h3 class="pacc-card-title">Transfer Project to Another Team</h3>
          </div>
          <button type="button" class="pacc-btn-ghost" id="pacc-tr-close">&times;</button>
        </div>

        <form id="pacc-tr-form" style="display:flex;flex-direction:column;gap:0.85rem;">
          <div class="pacc-field">
            <label for="pacc-tr-team">Target Team</label>
            <select id="pacc-tr-team" class="pacc-select" required>
              <option value="" disabled selected>Select target team...</option>
              ${teams.map(t => `<option value="${esc(t.id)}">${esc(t.name)}${t.departmentName ? ` · ${esc(t.departmentName)}` : ''}</option>`).join('')}
            </select>
          </div>

          <div id="pacc-tr-preview" class="pacc-preview-box" style="display:none;"></div>

          <div class="pacc-field">
            <label for="pacc-tr-lead">New Project Lead</label>
            <select id="pacc-tr-lead" class="pacc-select">
              <option value="">Auto-select target Team Lead</option>
            </select>
          </div>

          <label class="pacc-check-row">
            <input type="checkbox" id="pacc-tr-preserve-grants">
            <span>Preserve existing explicit cross-team access grants</span>
          </label>

          <div class="pacc-field">
            <label for="pacc-tr-reason">Transfer Reason (Audit Log)</label>
            <textarea id="pacc-tr-reason" class="pacc-textarea" rows="2" placeholder="Explain team transfer reason..."></textarea>
          </div>

          <div style="display:flex;justify-content:flex-end;gap:0.5rem;">
            <button type="button" class="pacc-btn-ghost" id="pacc-tr-cancel">Cancel</button>
            <button type="submit" class="pacc-btn-dark">Confirm Transfer</button>
          </div>
        </form>
      </div>
    `;

    const close = () => modal.classList.remove('open');
    modal.querySelector('#pacc-tr-close').onclick = close;
    modal.querySelector('#pacc-tr-cancel').onclick = close;

    const teamSel = modal.querySelector('#pacc-tr-team');
    const previewEl = modal.querySelector('#pacc-tr-preview');
    const leadSel = modal.querySelector('#pacc-tr-lead');

    teamSel.addEventListener('change', async () => {
      if (!teamSel.value) return;
      previewEl.style.display = 'flex';
      previewEl.textContent = 'Calculating team transfer impact...';
      const res = await fetch(`/api/projects/${encodeURIComponent(State.projectId)}/team-transfer-preview?targetTeamId=${encodeURIComponent(teamSel.value)}`, {
        credentials: 'same-origin'
      });
      if (!res.ok) {
        previewEl.textContent = 'Unable to load transfer preview.';
        return;
      }
      const p = await res.json();
      const losing = (p.usersLosingAccess || []).map(u => u.fullName).join(', ') || 'None';
      const gaining = (p.usersGainingAccess || []).map(u => u.fullName).join(', ') || 'None';
      previewEl.innerHTML = `
        <div><strong>From:</strong> ${esc(p.currentTeamName || 'Current')} (${esc(p.currentDepartmentName || '-')}) &rarr; <strong>To:</strong> ${esc(p.targetTeamName)} (${esc(p.targetDepartmentName || '-')})</div>
        <div><strong>Losing default team access:</strong> ${esc(losing)}</div>
        <div><strong>Gaining default team access:</strong> ${esc(gaining)}</div>
        <div><strong>Open tasks:</strong> ${p.openTasksCount || 0} · <strong>Active grants:</strong> ${p.activeGrantsCount || 0}</div>
      `;
      leadSel.innerHTML = (p.targetTeamCandidates || []).length
        ? p.targetTeamCandidates.map(c => `<option value="${esc(c.userId)}" ${String(c.userId) === String(p.recommendedLeadUserId) ? 'selected' : ''}>${esc(c.fullName)} (${esc(c.role || 'Member')})</option>`).join('')
        : '<option value="">Auto-assign recommended lead</option>';
    });

    modal.querySelector('#pacc-tr-form').onsubmit = async (e) => {
      e.preventDefault();
      const targetTeam = teams.find(t => String(t.id) === String(teamSel.value));
      const res = await fetch(`/api/projects/${encodeURIComponent(State.projectId)}/team`, {
        method: 'PUT',
        credentials: 'same-origin',
        headers: csrfHeaders({ 'Content-Type': 'application/json' }),
        body: JSON.stringify({
          targetTeamId: teamSel.value,
          targetDepartmentId: targetTeam?.departmentId || null,
          newTeamLeadId: leadSel.value || null,
          preserveExistingAccessGrants: modal.querySelector('#pacc-tr-preserve-grants').checked,
          reason: modal.querySelector('#pacc-tr-reason').value
        })
      });
      if (!res.ok) {
        const err = await res.json().catch(() => ({}));
        alert(err.message || 'Transfer failed.');
        return;
      }
      close();
      await mount(container, State.projectId);
      if (window.ProjectActivity && typeof window.ProjectActivity.reload === 'function') {
        await window.ProjectActivity.reload();
      }
    };

    modal.classList.add('open');
  }

  async function loadAssignableUsers() {
    const fromOptions = State.options?.collaboratorUsers || State.options?.owners || [];
    if (Array.isArray(fromOptions) && fromOptions.length > 0) {
      return fromOptions;
    }
    try {
      const res = await fetch('/api/employees', { credentials: 'same-origin' });
      if (!res.ok) return [];
      const payload = await res.json();
      const list = Array.isArray(payload) ? payload : (payload?.items || payload?.content || []);
      return list
        .filter(e => e && (e.userId || e.id) && String(e.status || 'ACTIVE').toUpperCase() === 'ACTIVE')
        .map(e => ({
          id: e.userId || e.id,
          name: e.fullName || e.name || e.email || 'Employee',
          email: e.email || ''
        }));
    } catch (_) {
      return [];
    }
  }

  function ensureBackdropModal(id) {
    let modal = document.getElementById(id);
    if (!modal) {
      modal = document.createElement('div');
      modal.id = id;
      modal.className = 'pacc-modal-backdrop';
      document.body.appendChild(modal);
    }
    return modal;
  }

  async function openChangeLeadModal(container) {
    const modal = ensureBackdropModal('pacc-lead-modal');
    const users = await loadAssignableUsers();
    const currentLeadId = State.summary?.projectLeadId || '';
    modal.innerHTML = `
      <div class="pacc-modal-card" style="max-width:440px;">
        <div class="pacc-modal-head">
          <div>
            <span class="pacc-card-tag">PROJECT LEADERSHIP</span>
            <h3 class="pacc-card-title">Edit Project Team Lead</h3>
          </div>
          <button type="button" class="pacc-btn-ghost" id="pacc-lead-close">&times;</button>
        </div>
        <form id="pacc-lead-form" style="display:flex;flex-direction:column;gap:0.85rem;">
          <div class="pacc-field">
            <label for="pacc-lead-user">Team Lead</label>
            <select id="pacc-lead-user" class="pacc-select" required>
              ${users.map(u => `<option value="${esc(u.id)}" ${String(u.id) === String(currentLeadId) ? 'selected' : ''}>${esc(u.name)}${u.email ? ` (${esc(u.email)})` : ''}</option>`).join('')}
            </select>
          </div>
          <div style="display:flex;justify-content:flex-end;gap:0.5rem;">
            <button type="button" class="pacc-btn-ghost" id="pacc-lead-cancel">Cancel</button>
            <button type="submit" class="pacc-btn-dark">Save Team Lead</button>
          </div>
        </form>
      </div>
    `;
    const close = () => modal.classList.remove('open');
    modal.querySelector('#pacc-lead-close').onclick = close;
    modal.querySelector('#pacc-lead-cancel').onclick = close;
    modal.querySelector('#pacc-lead-form').onsubmit = async (e) => {
      e.preventDefault();
      const res = await fetch(`/api/projects/${encodeURIComponent(State.projectId)}/lead`, {
        method: 'PATCH',
        credentials: 'same-origin',
        headers: csrfHeaders({ 'Content-Type': 'application/json' }),
        body: JSON.stringify({
          teamLeadId: modal.querySelector('#pacc-lead-user').value
        })
      });
      if (res.ok) {
        close();
        await mount(container, State.projectId);
        if (typeof window.ProjectDetail?.reload === 'function') {
          window.ProjectDetail.reload();
        }
      } else {
        const err = await res.json().catch(() => ({}));
        alert(err.message || 'Could not update project Team Lead.');
      }
    };
    modal.classList.add('open');
  }

  async function openAddMemberModal(container) {
    const modal = ensureBackdropModal('pacc-member-modal');
    const users = await loadAssignableUsers();
    modal.innerHTML = `
      <div class="pacc-modal-card" style="max-width:440px;">
        <div class="pacc-modal-head">
          <div>
            <span class="pacc-card-tag">EXPLICIT PROJECT MEMBER</span>
            <h3 class="pacc-card-title">Add Project Member</h3>
          </div>
          <button type="button" class="pacc-btn-ghost" id="pacc-mem-close">&times;</button>
        </div>
        <form id="pacc-mem-form" style="display:flex;flex-direction:column;gap:0.85rem;">
          <div class="pacc-field">
            <label for="pacc-mem-user">Employee</label>
            <select id="pacc-mem-user" class="pacc-select" required>
              ${users.map(u => `<option value="${esc(u.id)}">${esc(u.name)} (${esc(u.email || '')})</option>`).join('')}
            </select>
          </div>
          <div class="pacc-field">
            <label for="pacc-mem-role">Project Role</label>
            <select id="pacc-mem-role" class="pacc-select">
              <option value="CONTRIBUTOR">Contributor</option>
              <option value="MANAGER">Manager</option>
              <option value="VIEWER">Viewer</option>
            </select>
          </div>
          <div style="display:flex;justify-content:flex-end;gap:0.5rem;">
            <button type="button" class="pacc-btn-ghost" id="pacc-mem-cancel">Cancel</button>
            <button type="submit" class="pacc-btn-dark">Add Member</button>
          </div>
        </form>
      </div>
    `;
    const close = () => modal.classList.remove('open');
    modal.querySelector('#pacc-mem-close').onclick = close;
    modal.querySelector('#pacc-mem-cancel').onclick = close;
    modal.querySelector('#pacc-mem-form').onsubmit = async (e) => {
      e.preventDefault();
      const res = await fetch(`/api/projects/${encodeURIComponent(State.projectId)}/members`, {
        method: 'POST',
        credentials: 'same-origin',
        headers: csrfHeaders({ 'Content-Type': 'application/json' }),
        body: JSON.stringify({
          userId: modal.querySelector('#pacc-mem-user').value,
          role: modal.querySelector('#pacc-mem-role').value
        })
      });
      if (res.ok) {
        close();
        await mount(container, State.projectId);
      } else {
        alert('Could not add member.');
      }
    };
    modal.classList.add('open');
  }

  function openContactLeaderModal(leader) {
    const modal = ensureBackdropModal('pacc-contact-leader-modal');
    const name = leader.fullName || 'Leader';
    const email = leader.email || '';
    const canInbox = Boolean(leader.userId);
    modal.innerHTML = `
      <div class="pacc-modal-card" style="max-width:460px;">
        <div class="pacc-modal-head">
          <div>
            <span class="pacc-card-tag">${esc((leader.roleLabel || 'LEADERSHIP').toUpperCase())} · ${esc(leader.unitName || '')}</span>
            <h3 class="pacc-card-title">Contact ${esc(name)}</h3>
          </div>
          <button type="button" class="pacc-btn-ghost" id="pacc-cl-close">&times;</button>
        </div>
        <form id="pacc-cl-form" style="display:flex;flex-direction:column;gap:0.85rem;">
          ${email ? `<div style="font-size:0.8rem;color:#6E685F;">Email: <a href="mailto:${esc(email)}" style="color:inherit;text-decoration:underline;">${esc(email)}</a></div>` : ''}
          <div class="pacc-field">
            <label for="pacc-cl-subject">Subject</label>
            <input id="pacc-cl-subject" class="pacc-input" required maxlength="140" value="${esc((State.summary?.projectName || 'Project') + ' — Sync')}">
          </div>
          <div class="pacc-field">
            <label for="pacc-cl-body">Message</label>
            <textarea id="pacc-cl-body" class="pacc-input" rows="4" required placeholder="Write a message to ${esc(name)}..."></textarea>
          </div>
          <div style="display:flex;justify-content:flex-end;gap:0.5rem;flex-wrap:wrap;">
            ${email ? `<a href="mailto:${esc(email)}" class="pacc-btn-ghost">Open Email App</a>` : ''}
            <button type="button" class="pacc-btn-ghost" id="pacc-cl-cancel">Cancel</button>
            ${canInbox ? '<button type="submit" class="pacc-btn-dark">Send Message</button>' : ''}
          </div>
        </form>
      </div>
    `;
    const close = () => modal.classList.remove('open');
    modal.querySelector('#pacc-cl-close').onclick = close;
    modal.querySelector('#pacc-cl-cancel').onclick = close;
    modal.querySelector('#pacc-cl-form').onsubmit = async (e) => {
      e.preventDefault();
      if (!canInbox) return;
      const res = await fetch('/api/inbox/personal', {
        method: 'POST',
        credentials: 'same-origin',
        headers: csrfHeaders({ 'Content-Type': 'application/json' }),
        body: JSON.stringify({
          recipientIds: [leader.userId],
          messageType: 'MESSAGE',
          subject: modal.querySelector('#pacc-cl-subject').value.trim(),
          messageBody: modal.querySelector('#pacc-cl-body').value.trim(),
          priority: 'NORMAL',
          relatedEntityType: 'PROJECT',
          relatedEntityId: State.projectId
        })
      });
      if (res.ok) {
        close();
        alert(`Message sent to ${name} in Inbox.`);
      } else {
        const err = await res.json().catch(() => ({}));
        alert(err.message || 'Could not send message.');
      }
    };
    modal.classList.add('open');
  }

  function openScheduleMeetingModal(leader) {
    const modal = ensureBackdropModal('pacc-meet-leader-modal');
    const name = leader.fullName || 'Leader';
    const attendee = leader.email || name;
    const todayIso = new Date().toISOString().slice(0, 10);
    modal.innerHTML = `
      <div class="pacc-modal-card" style="max-width:480px;">
        <div class="pacc-modal-head">
          <div>
            <span class="pacc-card-tag">CALENDAR MEETING · ${esc((leader.roleLabel || 'LEAD').toUpperCase())}</span>
            <h3 class="pacc-card-title">Schedule Meeting with ${esc(name)}</h3>
          </div>
          <button type="button" class="pacc-btn-ghost" id="pacc-ml-close">&times;</button>
        </div>
        <form id="pacc-ml-form" style="display:flex;flex-direction:column;gap:0.85rem;">
          <div class="pacc-field">
            <label for="pacc-ml-title">Meeting Title</label>
            <input id="pacc-ml-title" class="pacc-input" required maxlength="150" value="${esc((State.summary?.projectName || 'Project') + ' — Sync with ' + name)}">
          </div>
          <div style="display:grid;grid-template-columns:1fr 1fr 1fr;gap:0.55rem;">
            <div class="pacc-field">
              <label for="pacc-ml-date">Date</label>
              <input id="pacc-ml-date" type="date" class="pacc-input" required value="${esc(todayIso)}">
            </div>
            <div class="pacc-field">
              <label for="pacc-ml-start">Start</label>
              <input id="pacc-ml-start" type="time" class="pacc-input" required value="10:00">
            </div>
            <div class="pacc-field">
              <label for="pacc-ml-end">End</label>
              <input id="pacc-ml-end" type="time" class="pacc-input" required value="10:30">
            </div>
          </div>
          <div class="pacc-field">
            <label for="pacc-ml-loc">Location / Meeting Link</label>
            <input id="pacc-ml-loc" class="pacc-input" placeholder="e.g. Google Meet / Room 2B">
          </div>
          <div class="pacc-field">
            <label for="pacc-ml-desc">Agenda / Notes</label>
            <textarea id="pacc-ml-desc" class="pacc-input" rows="3" placeholder="Topics to discuss with ${esc(name)}..."></textarea>
          </div>
          <div style="display:flex;justify-content:flex-end;gap:0.5rem;flex-wrap:wrap;">
            <a href="/pages/calendar/calendar.html" class="pacc-btn-ghost">Open Calendar</a>
            <button type="button" class="pacc-btn-ghost" id="pacc-ml-cancel">Cancel</button>
            <button type="submit" class="pacc-btn-dark">Schedule Meeting</button>
          </div>
        </form>
      </div>
    `;
    const close = () => modal.classList.remove('open');
    modal.querySelector('#pacc-ml-close').onclick = close;
    modal.querySelector('#pacc-ml-cancel').onclick = close;
    modal.querySelector('#pacc-ml-form').onsubmit = async (e) => {
      e.preventDefault();
      const res = await fetch('/api/calendar/events', {
        method: 'POST',
        credentials: 'same-origin',
        headers: csrfHeaders({ 'Content-Type': 'application/json' }),
        body: JSON.stringify({
          title: modal.querySelector('#pacc-ml-title').value.trim(),
          date: modal.querySelector('#pacc-ml-date').value,
          startTime: modal.querySelector('#pacc-ml-start').value,
          endTime: modal.querySelector('#pacc-ml-end').value,
          project: State.summary?.projectName || 'Project',
          category: 'MEETING',
          calendar: 'Work',
          location: modal.querySelector('#pacc-ml-loc').value.trim() || null,
          attendees: [attendee],
          desc: modal.querySelector('#pacc-ml-desc').value.trim() || null
        })
      });
      if (res.ok) {
        close();
        alert(`Calendar meeting scheduled with ${name}.`);
      } else {
        const err = await res.json().catch(() => ({}));
        alert(err.message || 'Could not schedule meeting.');
      }
    };
    modal.classList.add('open');
  }

  window.ProjectAccess = { mount };
})(window);
