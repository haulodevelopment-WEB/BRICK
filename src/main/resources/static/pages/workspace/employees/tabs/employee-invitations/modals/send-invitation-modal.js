(function () {
  'use strict';

  const esc = (s) => (window.BrickUtils ? window.BrickUtils.esc(s) : String(s ?? ''));

  window.SendInvitationModal = {
    open({ modalRoot, refs, prefillEmail = '', onSuccess, onToast }) {
      const activeRoles = (refs?.roles || []).filter(r => r.status === 'ACTIVE' && r.canAssignUsers !== false);
      const defaultRole = activeRoles.find(r => r.code === 'EMPLOYEE') || activeRoles[0];

      const form = {
        fullName: '',
        email: prefillEmail || '',
        password: '',
        jobTitle: '',
        employmentType: 'Full-time',
        orgRoleId: defaultRole ? String(defaultRole.id) : '',
        departmentId: '',
        teamId: '',
        reportingManagerName: ''
      };

      const close = () => { modalRoot.innerHTML = ''; };

      const renderCreatedSuccess = (created, email, password) => {
        const creds = `Email: ${email} | Temporary Password: ${password}`;
        modalRoot.innerHTML = `
          <div class="inv-modal-backdrop" id="inv-send-backdrop">
            <div class="inv-modal-card" role="dialog" aria-modal="true" aria-labelledby="inv-send-title">
              <div class="inv-modal-header">
                <div>
                  <h2 class="inv-modal-title" id="inv-send-title">Employee Created</h2>
                  <p style="margin:0.2rem 0 0;font-size:0.82rem;color:#6B6B66;">${esc(created?.fullName || form.fullName)} can now sign in. On first login they must update their password and complete their profile.</p>
                </div>
                <button type="button" class="inv-modal-close" id="ce-close" aria-label="Close">&times;</button>
              </div>
              <div class="inv-field-group" style="margin-top:0.75rem;">
                <label for="ce-creds-output">Sign-In Credentials</label>
                <div style="display:flex;gap:0.5rem;">
                  <input id="ce-creds-output" class="inv-input" type="text" readonly value="${esc(creds)}" style="flex:1;" />
                  <button type="button" class="inv-btn-secondary" id="ce-copy-creds">Copy</button>
                </div>
              </div>
              <div class="inv-modal-footer">
                <div></div>
                <div style="display:flex;gap:0.5rem;">
                  <button type="button" class="inv-btn-secondary" id="ce-create-another">Create Another</button>
                  <button type="button" class="inv-btn-primary" id="ce-done">Done</button>
                </div>
              </div>
            </div>
          </div>
        `;
        document.getElementById('ce-close')?.addEventListener('click', close);
        document.getElementById('ce-done')?.addEventListener('click', close);
        document.getElementById('ce-create-another')?.addEventListener('click', () => {
          form.fullName = '';
          form.email = '';
          form.password = '';
          form.jobTitle = '';
          render();
        });
        document.getElementById('ce-copy-creds')?.addEventListener('click', async () => {
          try {
            await navigator.clipboard.writeText(creds);
            onToast('Credentials copied to clipboard');
          } catch (_) {
            onToast('Copy failed — please copy manually');
          }
        });
      };

      const render = () => {
        const depts = refs?.departments || [];
        const allTeams = refs?.teams || [];
        const filteredTeams = form.departmentId
          ? allTeams.filter(t => String(t.departmentId || t.department?.id || '') === form.departmentId)
          : allTeams;
        const managers = (refs?.employees || []).filter(e => e.status === 'ACTIVE');

        modalRoot.innerHTML = `
          <div class="inv-modal-backdrop" id="inv-send-backdrop">
            <div class="inv-modal-card" role="dialog" aria-modal="true" aria-labelledby="inv-send-title">
              <div class="inv-modal-header">
                <div>
                  <h2 class="inv-modal-title" id="inv-send-title">Create Employee</h2>
                  <p style="margin:0.2rem 0 0;font-size:0.82rem;color:#6B6B66;">Create an employee account with a temporary password. They will update their password and complete their profile on first login.</p>
                </div>
                <button type="button" class="inv-modal-close" id="ce-close" aria-label="Close">&times;</button>
              </div>
              <div id="ce-error-banner" style="display:none;margin-bottom:0.85rem;padding:0.65rem 0.85rem;border-radius:10px;background:#fef2f2;border:1px solid #fecaca;color:#b91c1c;font-size:0.82rem;font-weight:600;"></div>
              <form id="ce-form" novalidate>
                <div class="inv-form-grid-2">
                  <div class="inv-field-group">
                    <label for="ce-fullname">Full Name *</label>
                    <input id="ce-fullname" class="inv-input" type="text" placeholder="e.g. Elena Rostova" value="${esc(form.fullName)}" required />
                  </div>
                  <div class="inv-field-group">
                    <label for="ce-email">Work Email / Username *</label>
                    <input id="ce-email" class="inv-input" type="email" placeholder="e.g. elena.r@company.com" value="${esc(form.email)}" required />
                  </div>
                </div>
                <div class="inv-field-group" style="margin-top:0.85rem;">
                  <label for="ce-password">Temporary Password *</label>
                  <input id="ce-password" class="inv-input" type="password" placeholder="Min 8 chars, upper, lower, digit &amp; symbol" autocomplete="new-password" value="${esc(form.password)}" required />
                </div>
                <div class="inv-form-grid-2" style="margin-top:0.85rem;">
                  <div class="inv-field-group">
                    <label for="ce-jobtitle">Job Title *</label>
                    <input id="ce-jobtitle" class="inv-input" type="text" placeholder="e.g. Software Engineer" value="${esc(form.jobTitle)}" required />
                  </div>
                  <div class="inv-field-group">
                    <label for="ce-emptype">Employment Type</label>
                    <select id="ce-emptype" class="inv-select">
                      ${['Full-time', 'Part-time', 'Contract', 'Intern'].map(t => `<option value="${t}" ${form.employmentType === t ? 'selected' : ''}>${t}</option>`).join('')}
                    </select>
                  </div>
                </div>
                <div class="inv-form-grid-2" style="margin-top:0.85rem;">
                  <div class="inv-field-group">
                    <label for="ce-roleid">Organization Role *</label>
                    <select id="ce-roleid" class="inv-select">
                      ${activeRoles.length
                        ? activeRoles.map(r => `<option value="${esc(r.id)}" ${form.orgRoleId === String(r.id) ? 'selected' : ''}>${esc(r.name)}</option>`).join('')
                        : '<option value="">Employee</option>'}
                    </select>
                  </div>
                  <div class="inv-field-group">
                    <label for="ce-deptid">Primary Department (Optional)</label>
                    <select id="ce-deptid" class="inv-select">
                      <option value="">Unassigned — assign later</option>
                      ${depts.map(d => `<option value="${esc(d.id)}" ${form.departmentId === String(d.id) ? 'selected' : ''}>${esc(d.name)}</option>`).join('')}
                    </select>
                  </div>
                </div>
                <div class="inv-form-grid-2" style="margin-top:0.85rem;">
                  <div class="inv-field-group">
                    <label for="ce-teamid">Initial Team (Optional)</label>
                    <select id="ce-teamid" class="inv-select">
                      <option value="">No initial team</option>
                      ${filteredTeams.map(t => `<option value="${esc(t.id)}" ${form.teamId === String(t.id) ? 'selected' : ''}>${esc(t.name)}</option>`).join('')}
                    </select>
                  </div>
                  <div class="inv-field-group">
                    <label for="ce-manager">Reporting Manager (Optional)</label>
                    <select id="ce-manager" class="inv-select">
                      <option value="">Not assigned</option>
                      ${managers.map(m => `<option value="${esc(m.fullName)}" ${form.reportingManagerName === m.fullName ? 'selected' : ''}>${esc(m.fullName)}${m.jobTitle ? ` · ${esc(m.jobTitle)}` : ''}</option>`).join('')}
                    </select>
                  </div>
                </div>
                <div class="inv-modal-footer">
                  <div>
                    <button type="button" class="inv-btn-secondary" id="ce-cancel">Cancel</button>
                  </div>
                  <div style="display:flex;gap:0.5rem;">
                    <button type="submit" class="inv-btn-primary" id="ce-submit">Create Employee</button>
                  </div>
                </div>
              </form>
            </div>
          </div>
        `;

        document.getElementById('ce-close')?.addEventListener('click', close);
        document.getElementById('ce-cancel')?.addEventListener('click', close);

        const showErr = (msg) => {
          const el = document.getElementById('ce-error-banner');
          if (!el) return;
          el.textContent = msg;
          el.style.display = 'block';
        };

        document.getElementById('ce-deptid')?.addEventListener('change', (e) => {
          form.fullName = document.getElementById('ce-fullname')?.value || '';
          form.email = document.getElementById('ce-email')?.value || '';
          form.password = document.getElementById('ce-password')?.value || '';
          form.jobTitle = document.getElementById('ce-jobtitle')?.value || '';
          form.employmentType = document.getElementById('ce-emptype')?.value || 'Full-time';
          form.orgRoleId = document.getElementById('ce-roleid')?.value || '';
          form.departmentId = e.target.value || '';
          form.teamId = '';
          form.reportingManagerName = document.getElementById('ce-manager')?.value || '';
          render();
        });

        document.getElementById('ce-form')?.addEventListener('submit', async (e) => {
          e.preventDefault();
          const fullName = (document.getElementById('ce-fullname')?.value || '').trim();
          const email = (document.getElementById('ce-email')?.value || '').trim().toLowerCase();
          const password = document.getElementById('ce-password')?.value || '';
          const jobTitle = (document.getElementById('ce-jobtitle')?.value || '').trim();
          const employmentType = document.getElementById('ce-emptype')?.value || 'Full-time';
          const orgRoleId = document.getElementById('ce-roleid')?.value || null;
          const departmentId = document.getElementById('ce-deptid')?.value || null;
          const teamId = document.getElementById('ce-teamid')?.value || null;
          const reportingManagerName = document.getElementById('ce-manager')?.value || null;

          if (!fullName) { showErr('Full name is required.'); return; }
          if (!email || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) { showErr('Please enter a valid work email.'); return; }
          if (!password) { showErr('Temporary password is required.'); return; }
          if (!jobTitle) { showErr('Job title is required.'); return; }

          const submitBtn = document.getElementById('ce-submit');
          if (submitBtn) { submitBtn.disabled = true; submitBtn.textContent = 'Creating...'; }

          try {
            const created = await window.InvitationsApi.createEmployeeDirect({
              fullName,
              email,
              password,
              jobTitle,
              employmentType,
              orgRoleId: orgRoleId || null,
              departmentId: departmentId || null,
              teamId: teamId || null,
              reportingManagerName: reportingManagerName || null
            });
            onToast(`Employee created: ${email}`);
            if (typeof onSuccess === 'function') onSuccess();
            renderCreatedSuccess(created, email, password);
          } catch (err) {
            showErr(err.message || 'Failed to create employee.');
            if (submitBtn) { submitBtn.disabled = false; submitBtn.textContent = 'Create Employee'; }
          }
        });
      };

      render();
    }
  };
})();
