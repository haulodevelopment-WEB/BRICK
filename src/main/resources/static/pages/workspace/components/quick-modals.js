/**
 * BRICK Workspace Overview — Interactive Management Modals
 * Handles Assign Department, Quick Invite Employee, Create Department, and Dynamic Create Team flows.
 */
window.WorkspaceComponents = window.WorkspaceComponents || {};

window.WorkspaceComponents.QuickModals = (() => {
  const esc = (s) => (window.OrgUI ? OrgUI.esc(s) : String(s ?? ''));
  let onRefreshCallback = null;
  let pendingCreateTeamAfterDept = false;

  async function refreshParent() {
    if (typeof onRefreshCallback === 'function') {
      await onRefreshCallback();
    }
  }

  // =========================================================================
  // 1. Assign Employee to Department Modal
  // =========================================================================
  async function openAssignDepartmentModal(preselectedEmpId = null, latestOverview = null) {
    const errEl = document.getElementById('ws-assign-error');
    if (errEl) errEl.classList.add('org-hidden');
    document.getElementById('ws-assign-form')?.reset();

    try {
      const opts = await OrgUI.apiFetch('/api/departments/options');
      const depts = opts.parentDepartments || [];
      const deptSel = document.getElementById('ws-assign-dept');
      const empSel = document.getElementById('ws-assign-emp');

      deptSel.innerHTML = depts.length
        ? depts.map(d => `<option value="${esc(d.id)}">${esc(d.name)} (${esc(d.code)})</option>`).join('')
        : '<option value="" disabled selected>No active departments — create one first</option>';

      // Prefer unassigned active employees at top, followed by all selectable employees
      const unassigned = (latestOverview && latestOverview.unassignedEmployees) || [];
      const unassignedIds = new Set(unassigned.map(u => u.employeeId));
      const allCandidates = (opts.employees || []).filter(e => !e.departmentId || unassignedIds.has(e.id) || preselectedEmpId === e.id);
      const listToShow = allCandidates.length ? allCandidates : (opts.employees || []);

      empSel.innerHTML = listToShow.length
        ? listToShow.map(e => `<option value="${esc(e.id)}">${esc(e.name)} · ${esc(e.departmentName || 'Unassigned')}</option>`).join('')
        : '<option value="" disabled selected>No eligible employees</option>';

      if (preselectedEmpId) {
        empSel.value = preselectedEmpId;
      }

      OrgUI.openModal('ws-assign-dept-modal');
    } catch (err) {
      OrgUI.showToast(err.message || 'Unable to load department options', true);
    }
  }

  // =========================================================================
  // 2. Quick Invite Employee Modal
  // =========================================================================
  async function openInviteModal() {
    const form = document.getElementById('ws-invite-form');
    const resultBox = document.getElementById('ws-invite-result-box');
    const errEl = document.getElementById('ws-invite-error');
    if (form) {
      form.reset();
      form.style.display = 'block';
    }
    if (resultBox) resultBox.style.display = 'none';
    if (errEl) errEl.classList.add('org-hidden');

    try {
      const [deptOpts, teamOpts] = await Promise.all([
        OrgUI.apiFetch('/api/departments/options').catch(() => ({ parentDepartments: [] })),
        OrgUI.apiFetch('/api/teams/options').catch(() => ({ teams: [], departments: [] }))
      ]);
      const depts = deptOpts.parentDepartments || teamOpts.departments || [];
      const deptSel = document.getElementById('ws-inv-dept');
      if (deptSel) {
        deptSel.innerHTML = '<option value="">None (Assign later)</option>'
          + depts.map(d => `<option value="${esc(d.id)}">${esc(d.name)}</option>`).join('');
      }
      OrgUI.openModal('ws-invite-emp-modal');
    } catch (err) {
      OrgUI.showToast(err.message || 'Unable to open invitation form', true);
    }
  }

  // =========================================================================
  // 3. Quick Create Department Modal
  // =========================================================================
  async function openCreateDepartmentModal(continueToTeam = false) {
    pendingCreateTeamAfterDept = Boolean(continueToTeam);
    const errEl = document.getElementById('ws-cdept-error');
    if (errEl) errEl.classList.add('org-hidden');
    document.getElementById('ws-cdept-form')?.reset();

    try {
      const opts = await OrgUI.apiFetch('/api/departments/options');
      const catSel = document.getElementById('ws-cdept-category');
      if (catSel) {
        catSel.innerHTML = '<option value="">General</option>'
          + (opts.categories || []).map(c => `<option value="${esc(c)}">${esc(c)}</option>`).join('');
      }
      const headSel = document.getElementById('ws-cdept-head');
      if (headSel) {
        headSel.innerHTML = '<option value="">Unassigned (optional)</option>'
          + (opts.employees || []).map(e => `<option value="${esc(e.id)}">${esc(e.name)} · ${esc(e.jobTitle || 'Employee')}</option>`).join('');
      }
      OrgUI.openModal('ws-create-dept-modal');
    } catch (err) {
      OrgUI.showToast(err.message || 'Unable to open department creation modal', true);
    }
  }

  // =========================================================================
  // 4. Dynamic Create Team Flow (requires active department + eligible lead)
  // =========================================================================
  async function loadTeamLeadCandidatesForDept(deptId) {
    const leadSel = document.getElementById('ws-cteam-lead');
    const hintEl = document.getElementById('ws-cteam-lead-hint');
    const submitBtn = document.getElementById('ws-cteam-submit');
    if (!leadSel) return;

    try {
      const opts = await OrgUI.apiFetch(`/api/teams/options?departmentId=${encodeURIComponent(deptId)}`);
      const emps = opts.departmentEmployees || [];
      if (!emps.length) {
        leadSel.innerHTML = '<option value="" disabled selected>No active employees in this department</option>';
        if (hintEl) {
          hintEl.textContent = 'Assign at least one active employee to this department before selecting a Team Lead and activating the team.';
          hintEl.classList.remove('org-hidden');
        }
        if (submitBtn) submitBtn.disabled = true;
      } else {
        leadSel.innerHTML = emps.map(e => `<option value="${esc(e.id)}">${esc(e.name)} · ${esc(e.jobTitle || 'Member')}</option>`).join('');
        if (hintEl) hintEl.classList.add('org-hidden');
        if (submitBtn) submitBtn.disabled = false;
      }
    } catch (err) {
      leadSel.innerHTML = '<option value="" disabled selected>Failed to load candidates</option>';
      if (submitBtn) submitBtn.disabled = true;
    }
  }

  async function openCreateTeamFlow(preferredDeptId = null) {
    const errEl = document.getElementById('ws-cteam-error');
    if (errEl) errEl.classList.add('org-hidden');
    document.getElementById('ws-cteam-form')?.reset();

    try {
      const opts = await OrgUI.apiFetch('/api/teams/options');
      const activeDepts = (opts.departments || []).filter(d => (d.status || 'ACTIVE').toUpperCase() === 'ACTIVE');

      if (!activeDepts.length) {
        // Dynamic guard: explain department is required first
        OrgUI.openModal('ws-no-dept-prompt-modal');
        return;
      }

      const deptSel = document.getElementById('ws-cteam-dept');
      deptSel.innerHTML = activeDepts.map(d => `<option value="${esc(d.id)}">${esc(d.name)} (${esc(d.code)})</option>`).join('');
      const selectedDept = preferredDeptId && activeDepts.some(d => d.id === preferredDeptId)
        ? preferredDeptId : activeDepts[0].id;
      deptSel.value = selectedDept;

      await loadTeamLeadCandidatesForDept(selectedDept);
      OrgUI.openModal('ws-create-team-modal');
    } catch (err) {
      OrgUI.showToast(err.message || 'Unable to load team creation options', true);
    }
  }

  // =========================================================================
  // Bind Modal Form Events Once
  // =========================================================================
  function bindEvents(onRefresh) {
    onRefreshCallback = onRefresh;

    // Assign Department form
    document.getElementById('ws-assign-form')?.addEventListener('submit', async (e) => {
      e.preventDefault();
      const errEl = document.getElementById('ws-assign-error');
      errEl.classList.add('org-hidden');
      const empId = document.getElementById('ws-assign-emp')?.value;
      const deptId = document.getElementById('ws-assign-dept')?.value;
      const role = document.getElementById('ws-assign-role')?.value || 'Member';
      if (!empId || !deptId) {
        errEl.textContent = 'Select both an employee and a target department.';
        errEl.classList.remove('org-hidden');
        return;
      }
      try {
        await OrgUI.apiFetch(`/api/departments/${deptId}/members`, {
          method: 'POST',
          body: {
            memberIds: [empId],
            departmentRole: role,
            confirmReassign: true,
            reason: 'Assigned from Workspace Overview'
          }
        });
        OrgUI.closeModal('ws-assign-dept-modal');
        OrgUI.showToast('Employee assigned to department');
        await refreshParent();
      } catch (err) {
        errEl.textContent = err.message || 'Failed to assign employee to department';
        errEl.classList.remove('org-hidden');
      }
    });

    // Quick Invite form
    document.getElementById('ws-invite-form')?.addEventListener('submit', async (e) => {
      e.preventDefault();
      const errEl = document.getElementById('ws-invite-error');
      errEl.classList.add('org-hidden');
      const email = document.getElementById('ws-inv-email')?.value.trim();
      if (!email || !email.includes('@')) {
        errEl.textContent = 'Valid employee email is required.';
        errEl.classList.remove('org-hidden');
        return;
      }
      const payload = {
        email,
        firstName: document.getElementById('ws-inv-first')?.value.trim() || null,
        lastName: document.getElementById('ws-inv-last')?.value.trim() || null,
        jobTitle: document.getElementById('ws-inv-title')?.value.trim() || null,
        orgRole: document.getElementById('ws-inv-role')?.value || 'MEMBER',
        departmentId: document.getElementById('ws-inv-dept')?.value || null,
        employmentType: 'Full-time'
      };
      try {
        const res = await OrgUI.apiFetch('/api/employees/invitations', {
          method: 'POST',
          body: payload
        });
        const inviteUrl = window.location.origin + (res.inviteUrl || `/accept-invitation?token=${res.token}`);
        document.getElementById('ws-invite-form').style.display = 'none';
        document.getElementById('ws-invite-url').value = inviteUrl;
        document.getElementById('ws-invite-result-box').style.display = 'block';
        OrgUI.showToast(`Invitation created for ${email}`);
        await refreshParent();
      } catch (err) {
        errEl.textContent = err.message || 'Failed to send employee invitation';
        errEl.classList.remove('org-hidden');
      }
    });

    document.getElementById('ws-btn-copy-invite-url')?.addEventListener('click', async () => {
      const val = document.getElementById('ws-invite-url')?.value || '';
      if (navigator.clipboard && val) {
        await navigator.clipboard.writeText(val);
        OrgUI.showToast('Invitation link copied');
      }
    });

    // Create Department form
    document.getElementById('ws-cdept-form')?.addEventListener('submit', async (e) => {
      e.preventDefault();
      const errEl = document.getElementById('ws-cdept-error');
      errEl.classList.add('org-hidden');
      const name = document.getElementById('ws-cdept-name')?.value.trim();
      const description = document.getElementById('ws-cdept-desc')?.value.trim();
      if (!name || !description) {
        errEl.textContent = 'Department name and description are required.';
        errEl.classList.remove('org-hidden');
        return;
      }
      try {
        const created = await OrgUI.apiFetch('/api/departments', {
          method: 'POST',
          body: {
            name,
            description,
            subtitle: description.substring(0, 120),
            category: document.getElementById('ws-cdept-category')?.value || null,
            departmentHeadId: document.getElementById('ws-cdept-head')?.value || null,
            visibility: document.getElementById('ws-cdept-visibility')?.value || 'ORGANIZATION_WIDE',
            icon: 'building'
          }
        });
        OrgUI.closeModal('ws-create-dept-modal');
        OrgUI.showToast('Department created');
        await refreshParent();
        if (pendingCreateTeamAfterDept && created && created.id) {
          pendingCreateTeamAfterDept = false;
          await openCreateTeamFlow(created.id);
        }
      } catch (err) {
        errEl.textContent = err.message || 'Failed to create department';
        errEl.classList.remove('org-hidden');
      }
    });

    // Dynamic Team creation dept change
    document.getElementById('ws-cteam-dept')?.addEventListener('change', (e) => {
      loadTeamLeadCandidatesForDept(e.target.value);
    });

    // Create Team form
    document.getElementById('ws-cteam-form')?.addEventListener('submit', async (e) => {
      e.preventDefault();
      const errEl = document.getElementById('ws-cteam-error');
      errEl.classList.add('org-hidden');
      const name = document.getElementById('ws-cteam-name')?.value.trim();
      const description = document.getElementById('ws-cteam-desc')?.value.trim();
      const deptId = document.getElementById('ws-cteam-dept')?.value;
      const leadId = document.getElementById('ws-cteam-lead')?.value;
      if (!name || !description || !deptId || !leadId) {
        errEl.textContent = 'Name, description, department, and eligible Team Lead are required.';
        errEl.classList.remove('org-hidden');
        return;
      }
      try {
        await OrgUI.apiFetch('/api/teams', {
          method: 'POST',
          body: {
            name,
            description,
            departmentId: deptId,
            category: document.getElementById('ws-cteam-category')?.value || 'Development',
            visibility: document.getElementById('ws-cteam-visibility')?.value || 'ORGANIZATION_WIDE',
            teamLeadId: leadId,
            icon: 'users',
            members: [{ employeeId: leadId, memberRole: 'Team Lead' }]
          }
        });
        OrgUI.closeModal('ws-create-team-modal');
        OrgUI.showToast('Team created');
        await refreshParent();
      } catch (err) {
        errEl.textContent = err.message || 'Failed to create team';
        errEl.classList.remove('org-hidden');
      }
    });

    // Prompt "No department yet" -> Create Department then return to Create Team
    document.getElementById('ws-btn-prompt-create-dept')?.addEventListener('click', () => {
      OrgUI.closeModal('ws-no-dept-prompt-modal');
      openCreateDepartmentModal(true);
    });

    // Modal close triggers
    [
      ['ws-btn-close-assign', 'ws-assign-dept-modal'],
      ['ws-btn-cancel-assign', 'ws-assign-dept-modal'],
      ['ws-btn-close-invite', 'ws-invite-emp-modal'],
      ['ws-btn-cancel-invite', 'ws-invite-emp-modal'],
      ['ws-btn-done-invite', 'ws-invite-emp-modal'],
      ['ws-btn-close-cdept', 'ws-create-dept-modal'],
      ['ws-btn-cancel-cdept', 'ws-create-dept-modal'],
      ['ws-btn-close-cteam', 'ws-create-team-modal'],
      ['ws-btn-cancel-cteam', 'ws-create-team-modal'],
      ['ws-btn-close-nodept', 'ws-no-dept-prompt-modal'],
      ['ws-btn-cancel-nodept', 'ws-no-dept-prompt-modal']
    ].forEach(([btnId, modalId]) => {
      document.getElementById(btnId)?.addEventListener('click', () => OrgUI.closeModal(modalId));
    });
  }

  function ensureDynamicModal(id) {
    let el = document.getElementById(id);
    if (!el) {
      el = document.createElement('div');
      el.id = id;
      el.className = 'org-modal-backdrop';
      el.setAttribute('role', 'dialog');
      el.setAttribute('aria-modal', 'true');
      document.body.appendChild(el);
    }
    return el;
  }

  function openContactLeaderModal(leader) {
    if (!leader) return;
    const modal = ensureDynamicModal('ws-contact-leader-modal');
    const recipientName = leader.fullName || 'Leader';
    const recipientEmail = leader.email || '';
    const canInbox = Boolean(leader.userId);
    modal.innerHTML = `
      <div class="org-modal-card org-modal-card--sm">
        <div class="org-modal-header">
          <div>
            <div class="org-modal-eyebrow">${esc((leader.roleLabel || 'LEADERSHIP').toUpperCase())} · ${esc(leader.unitName || '')}</div>
            <h2 class="org-modal-title">contact ${esc(recipientName.toLowerCase())}.</h2>
          </div>
          <button type="button" class="org-modal-close" id="ws-contact-close" aria-label="Close">&times;</button>
        </div>
        <form id="ws-contact-form">
          <div class="org-modal-body" style="display:flex;flex-direction:column;gap:0.8rem;">
            ${recipientEmail ? `<div style="font-size:0.8rem;color:var(--dash-text-muted);">Email: <a href="mailto:${esc(recipientEmail)}" style="color:inherit;text-decoration:underline;">${esc(recipientEmail)}</a></div>` : ''}
            <div class="org-error-banner org-hidden" id="ws-contact-error"></div>
            <div class="org-field">
              <label for="ws-contact-subject">Subject</label>
              <input id="ws-contact-subject" class="org-input" required maxlength="140" value="Quick sync — ${esc(leader.unitName || 'Workspace')}">
            </div>
            <div class="org-field">
              <label for="ws-contact-body">Message</label>
              <textarea id="ws-contact-body" class="org-input" rows="4" required placeholder="Write a message to ${esc(recipientName)}..."></textarea>
            </div>
          </div>
          <div class="org-modal-footer">
            <div class="org-modal-footer-actions">
              ${recipientEmail ? `<a href="mailto:${esc(recipientEmail)}" class="org-btn-secondary">Open Email App</a>` : ''}
              <button type="button" class="org-btn-secondary" id="ws-contact-cancel">Cancel</button>
              ${canInbox ? '<button type="submit" class="org-btn-primary" id="ws-contact-submit">Send Message</button>' : ''}
            </div>
          </div>
        </form>
      </div>
    `;
    modal.querySelector('#ws-contact-close').onclick = () => OrgUI.closeModal('ws-contact-leader-modal');
    modal.querySelector('#ws-contact-cancel').onclick = () => OrgUI.closeModal('ws-contact-leader-modal');
    modal.querySelector('#ws-contact-form').onsubmit = async (e) => {
      e.preventDefault();
      if (!canInbox) return;
      const errEl = modal.querySelector('#ws-contact-error');
      const submitBtn = modal.querySelector('#ws-contact-submit');
      errEl.classList.add('org-hidden');
      submitBtn.disabled = true;
      try {
        await OrgUI.apiFetch('/api/inbox/personal', {
          method: 'POST',
          body: JSON.stringify({
            recipientIds: [leader.userId],
            messageType: 'MESSAGE',
            subject: modal.querySelector('#ws-contact-subject').value.trim(),
            messageBody: modal.querySelector('#ws-contact-body').value.trim(),
            priority: 'NORMAL',
            relatedEntityType: leader.unitType || 'TEAM',
            relatedEntityId: leader.unitId || null
          })
        });
        OrgUI.closeModal('ws-contact-leader-modal');
        OrgUI.toast(`Message sent to ${recipientName} in Inbox`, 'success');
      } catch (err) {
        errEl.textContent = err.message || 'Unable to send message.';
        errEl.classList.remove('org-hidden');
      } finally {
        submitBtn.disabled = false;
      }
    };
    OrgUI.openModal('ws-contact-leader-modal');
  }

  function openScheduleMeetingModal(leader) {
    if (!leader) return;
    const modal = ensureDynamicModal('ws-meeting-leader-modal');
    const recipientName = leader.fullName || 'Leader';
    const attendeeValue = leader.email || recipientName;
    const todayIso = new Date().toISOString().slice(0, 10);
    modal.innerHTML = `
      <div class="org-modal-card org-modal-card--sm">
        <div class="org-modal-header">
          <div>
            <div class="org-modal-eyebrow">CALENDAR MEETING · ${esc((leader.roleLabel || 'LEAD').toUpperCase())}</div>
            <h2 class="org-modal-title">meet with ${esc(recipientName.toLowerCase())}.</h2>
          </div>
          <button type="button" class="org-modal-close" id="ws-meet-close" aria-label="Close">&times;</button>
        </div>
        <form id="ws-meet-form">
          <div class="org-modal-body" style="display:flex;flex-direction:column;gap:0.8rem;">
            <div class="org-error-banner org-hidden" id="ws-meet-error"></div>
            <div class="org-field">
              <label for="ws-meet-title">Meeting Title</label>
              <input id="ws-meet-title" class="org-input" required maxlength="150" value="1:1 Sync with ${esc(recipientName)}">
            </div>
            <div style="display:grid;grid-template-columns:1fr 1fr 1fr;gap:0.6rem;">
              <div class="org-field">
                <label for="ws-meet-date">Date</label>
                <input id="ws-meet-date" type="date" class="org-input" required value="${esc(todayIso)}">
              </div>
              <div class="org-field">
                <label for="ws-meet-start">Start</label>
                <input id="ws-meet-start" type="time" class="org-input" required value="10:00">
              </div>
              <div class="org-field">
                <label for="ws-meet-end">End</label>
                <input id="ws-meet-end" type="time" class="org-input" required value="10:30">
              </div>
            </div>
            <div class="org-field">
              <label for="ws-meet-location">Location / Meeting Link</label>
              <input id="ws-meet-location" class="org-input" placeholder="e.g. Google Meet / Room 2B">
            </div>
            <div class="org-field">
              <label for="ws-meet-desc">Agenda / Notes</label>
              <textarea id="ws-meet-desc" class="org-input" rows="3" placeholder="Topics to discuss with ${esc(recipientName)}..."></textarea>
            </div>
          </div>
          <div class="org-modal-footer">
            <div class="org-modal-footer-actions">
              <a href="/pages/calendar/calendar.html" class="org-btn-secondary">Open Calendar</a>
              <button type="button" class="org-btn-secondary" id="ws-meet-cancel">Cancel</button>
              <button type="submit" class="org-btn-primary" id="ws-meet-submit">Schedule Meeting</button>
            </div>
          </div>
        </form>
      </div>
    `;
    modal.querySelector('#ws-meet-close').onclick = () => OrgUI.closeModal('ws-meeting-leader-modal');
    modal.querySelector('#ws-meet-cancel').onclick = () => OrgUI.closeModal('ws-meeting-leader-modal');
    modal.querySelector('#ws-meet-form').onsubmit = async (e) => {
      e.preventDefault();
      const errEl = modal.querySelector('#ws-meet-error');
      const submitBtn = modal.querySelector('#ws-meet-submit');
      errEl.classList.add('org-hidden');
      submitBtn.disabled = true;
      try {
        await OrgUI.apiFetch('/api/calendar/events', {
          method: 'POST',
          body: JSON.stringify({
            title: modal.querySelector('#ws-meet-title').value.trim(),
            date: modal.querySelector('#ws-meet-date').value,
            startTime: modal.querySelector('#ws-meet-start').value,
            endTime: modal.querySelector('#ws-meet-end').value,
            project: leader.unitName || 'Workspace',
            category: 'MEETING',
            calendar: 'Work',
            location: modal.querySelector('#ws-meet-location').value.trim() || null,
            attendees: [attendeeValue],
            desc: modal.querySelector('#ws-meet-desc').value.trim() || null
          })
        });
        OrgUI.closeModal('ws-meeting-leader-modal');
        OrgUI.toast(`Calendar meeting scheduled with ${recipientName}`, 'success');
      } catch (err) {
        errEl.textContent = err.message || 'Unable to schedule meeting.';
        errEl.classList.remove('org-hidden');
      } finally {
        submitBtn.disabled = false;
      }
    };
    OrgUI.openModal('ws-meeting-leader-modal');
  }

  return {
    openAssignDepartmentModal,
    openInviteModal,
    openCreateDepartmentModal,
    openCreateTeamFlow,
    openContactLeaderModal,
    openScheduleMeetingModal,
    bindEvents
  };
})();
