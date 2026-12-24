/**
 * Brick — Professional Information Tab (/pages/profile-page/components/professional-information.js)
 */
(function (global) {
  'use strict';

  function render(container, pro, handlers = {}) {
    if (!container || !pro) return;
    const isPersonal = String(document.documentElement.dataset.accountType || window.Auth?.getCurrentUser?.()?.accountType || '').toUpperCase() === 'PERSONAL';
    const h = pro.hierarchy || {};
    const teams = pro.teams || [];
    const skills = pro.skills || [];
    const certs = pro.certifications || [];
    const edu = pro.education || [];
    const exp = pro.workExperience || [];
    const langs = pro.languages || [];

    container.innerHTML = `
      ${isPersonal ? '' : `
      <div class="profile-two-col">
        <section class="profile-card">
          <div class="profile-card-head">
            <div>
              <div class="profile-card-eyebrow">ADMIN-CONTROLLED</div>
              <h2 class="profile-card-title">Employment Information</h2>
            </div>
            <span class="profile-badge">Read Only</span>
          </div>
          <dl class="profile-dl">
            <dt>Employee ID</dt><dd>${escapeHtml(pro.employeeCode || '—')}</dd>
            <dt>Job title</dt><dd>${escapeHtml(pro.jobTitle || '—')}</dd>
            <dt>Employment type</dt><dd>${escapeHtml(pro.employmentType || 'Full-time')}</dd>
            <dt>Organization</dt><dd>${escapeHtml(pro.organizationName || '—')} (${escapeHtml(pro.organizationRole || 'MEMBER')})</dd>
            <dt>Primary department</dt><dd>${escapeHtml(pro.departmentName || 'Unassigned')}</dd>
            <dt>Department head</dt><dd>${escapeHtml(pro.departmentHeadName || 'Unassigned')}</dd>
            <dt>Reporting manager</dt><dd>${escapeHtml(pro.reportingManagerName || 'Not Assigned')}</dd>
            <dt>Joining date</dt><dd>${escapeHtml(pro.joiningDate || '—')}</dd>
            <dt>Work location</dt><dd>${escapeHtml(pro.workLocation || '—')}</dd>
          </dl>
        </section>

        <section class="profile-card">
          <div class="profile-card-head">
            <div>
              <div class="profile-card-eyebrow">ORGANIZATIONAL POSITION</div>
              <h2 class="profile-card-title">Organization Hierarchy</h2>
            </div>
          </div>
          <div class="profile-hierarchy-chain">
            <div class="profile-hierarchy-node">
              <div><div class="profile-strip-label">Organization</div><strong>${escapeHtml(h.organizationName || pro.organizationName)}</strong></div>
              <span class="profile-badge">Workspace</span>
            </div>
            <div class="profile-hierarchy-node">
              <div><div class="profile-strip-label">Department</div><strong>${escapeHtml(h.departmentName || 'Unassigned')}</strong></div>
              <span class="profile-item-sub">Head: ${escapeHtml(h.departmentHeadName || 'Unassigned')}</span>
            </div>
            <div class="profile-hierarchy-node">
              <div><div class="profile-strip-label">Primary Team</div><strong>${escapeHtml(h.primaryTeamName || 'No Team Assigned')}</strong></div>
              <span class="profile-item-sub">Lead: ${escapeHtml(h.primaryTeamLeadName || '—')}</span>
            </div>
            <div class="profile-hierarchy-node is-self">
              <div><div class="profile-strip-label">Logged-in Employee</div><strong>${escapeHtml(h.employeeName || '—')}</strong></div>
              <span class="profile-badge profile-badge--lime">${escapeHtml(h.employeeJobTitle || 'Member')}</span>
            </div>
          </div>

          <div style="margin-top:1.15rem;">
            <div class="profile-strip-label" style="margin-bottom:0.5rem;">All Active Team Memberships (${teams.length})</div>
            ${teams.length ? `
              <div class="profile-list-stack">
                ${teams.map((t) => `
                  <div class="profile-list-item">
                    <div>
                      <a href="/workspace/teams/${encodeURIComponent(t.teamId)}" class="profile-item-title">${escapeHtml(t.teamName)}</a>
                      <div class="profile-item-sub">${escapeHtml(t.departmentName || '')} · Lead: ${escapeHtml(t.teamLeadName || '—')}${t.joinedDate ? ` · Joined ${escapeHtml(t.joinedDate)}` : ''}</div>
                    </div>
                    ${t.teamLead ? '<span class="profile-badge profile-badge--lime">Team Lead</span>' : '<span class="profile-badge">Member</span>'}
                  </div>
                `).join('')}
              </div>
            ` : '<p class="profile-item-sub">No active team memberships assigned.</p>'}
          </div>
        </section>
      </div>
      `}

      <!-- Employee-Editable Skills & Languages -->
      <div class="profile-two-col">
        <section class="profile-card">
          <div class="profile-card-head">
            <div><div class="profile-card-eyebrow">EMPLOYEE EDITABLE</div><h2 class="profile-card-title">Skills</h2></div>
          </div>
          <div class="profile-chips-wrap">
            ${skills.length ? skills.map((s) => `
              <span class="profile-skill-chip">
                <span>${escapeHtml(s.skillName)}</span>
                <span class="profile-item-sub">${escapeHtml(s.proficiencyLevel)}${s.yearsOfExperience != null ? ` · ${s.yearsOfExperience}y` : ''}</span>
                <button type="button" class="profile-chip-del" data-del-skill="${escapeHtml(s.id)}" title="Remove">×</button>
              </span>
            `).join('') : '<p class="profile-item-sub">No skills added yet.</p>'}
          </div>
          <form id="pro-add-skill-form" class="profile-inline-form">
            <input id="pro-skill-name" class="profile-input" placeholder="Skill name (e.g. Spring Boot)" style="flex:1; min-width:160px;" required>
            <select id="pro-skill-level" class="profile-select">
              <option value="BEGINNER">Beginner</option>
              <option value="INTERMEDIATE" selected>Intermediate</option>
              <option value="ADVANCED">Advanced</option>
              <option value="EXPERT">Expert</option>
            </select>
            <input id="pro-skill-years" type="number" min="0" max="60" class="profile-input" placeholder="Years" style="width:82px;">
            <button type="submit" class="profile-btn-primary">Add Skill</button>
          </form>
        </section>

        <section class="profile-card">
          <div class="profile-card-head">
            <div><div class="profile-card-eyebrow">EMPLOYEE EDITABLE</div><h2 class="profile-card-title">Languages</h2></div>
          </div>
          <div class="profile-chips-wrap">
            ${langs.length ? langs.map((l) => `
              <span class="profile-skill-chip">
                <span>${escapeHtml(l.languageName)}</span>
                <span class="profile-item-sub">${escapeHtml(l.proficiency)}</span>
                <button type="button" class="profile-chip-del" data-del-lang="${escapeHtml(l.id)}" title="Remove">×</button>
              </span>
            `).join('') : '<p class="profile-item-sub">No spoken languages added yet.</p>'}
          </div>
          <form id="pro-add-lang-form" class="profile-inline-form">
            <input id="pro-lang-name" class="profile-input" placeholder="Language (e.g. English)" style="flex:1; min-width:150px;" required>
            <select id="pro-lang-prof" class="profile-select">
              <option value="Native">Native</option>
              <option value="Fluent">Fluent</option>
              <option value="Conversational" selected>Conversational</option>
              <option value="Basic">Basic</option>
            </select>
            <button type="submit" class="profile-btn-primary">Add Language</button>
          </form>
        </section>
      </div>

      <!-- Certifications -->
      <section class="profile-card">
        <div class="profile-card-head">
          <div><div class="profile-card-eyebrow">SUBJECT TO VERIFICATION</div><h2 class="profile-card-title">Certifications</h2></div>
        </div>
        ${certs.length ? `
          <div class="profile-list-stack">
            ${certs.map((c) => `
              <div class="profile-list-item">
                <div>
                  <div class="profile-item-title">${escapeHtml(c.name)}</div>
                  <div class="profile-item-sub">${escapeHtml(c.issuingOrganization || 'Issuer unspecified')}${c.credentialId ? ` · ID: ${escapeHtml(c.credentialId)}` : ''}${c.issuedDate ? ` · Issued ${escapeHtml(c.issuedDate)}` : ''}</div>
                </div>
                <div style="display:flex; align-items:center; gap:0.5rem;">
                  <span class="profile-badge">${escapeHtml(c.verificationStatus)}</span>
                  <button type="button" class="profile-btn-danger" data-del-cert="${escapeHtml(c.id)}">Remove</button>
                </div>
              </div>
            `).join('')}
          </div>
        ` : '<p class="profile-item-sub">No certifications recorded.</p>'}
        <form id="pro-add-cert-form" class="profile-inline-form">
          <input id="pro-cert-name" class="profile-input" placeholder="Certification name *" style="flex:1; min-width:180px;" required>
          <input id="pro-cert-org" class="profile-input" placeholder="Issuing organization" style="min-width:160px;">
          <input id="pro-cert-id" class="profile-input" placeholder="Credential ID" style="width:140px;">
          <input id="pro-cert-date" type="date" class="profile-input" title="Issued date">
          <button type="submit" class="profile-btn-primary">Add Certification</button>
        </form>
      </section>

      <!-- Education & Prior Work Experience -->
      <div class="profile-two-col">
        <section class="profile-card">
          <div class="profile-card-head">
            <div><div class="profile-card-eyebrow">ACADEMIC BACKGROUND</div><h2 class="profile-card-title">Education</h2></div>
          </div>
          ${edu.length ? `
            <div class="profile-list-stack">
              ${edu.map((e) => `
                <div class="profile-list-item">
                  <div>
                    <div class="profile-item-title">${escapeHtml(e.institution)}</div>
                    <div class="profile-item-sub">${escapeHtml([e.degree, e.fieldOfStudy].filter(Boolean).join(' · ') || 'Program')}${(e.startYear || e.endYear) ? ` (${e.startYear || '?'}–${e.endYear || 'Present'})` : ''}</div>
                  </div>
                  <button type="button" class="profile-btn-danger" data-del-edu="${escapeHtml(e.id)}">Remove</button>
                </div>
              `).join('')}
            </div>
          ` : '<p class="profile-item-sub">No education entries added yet.</p>'}
          <form id="pro-add-edu-form" class="profile-inline-form">
            <input id="pro-edu-inst" class="profile-input" placeholder="Institution *" style="flex:1; min-width:170px;" required>
            <input id="pro-edu-degree" class="profile-input" placeholder="Degree (e.g. B.Tech)" style="width:140px;">
            <input id="pro-edu-field" class="profile-input" placeholder="Field of study" style="width:140px;">
            <input id="pro-edu-start" type="number" min="1950" max="2035" class="profile-input" placeholder="Start yr" style="width:92px;">
            <input id="pro-edu-end" type="number" min="1950" max="2035" class="profile-input" placeholder="End yr" style="width:92px;">
            <button type="submit" class="profile-btn-primary">Add Education</button>
          </form>
        </section>

        <section class="profile-card">
          <div class="profile-card-head">
            <div><div class="profile-card-eyebrow">CAREER HISTORY</div><h2 class="profile-card-title">Work Experience</h2></div>
          </div>
          ${exp.length ? `
            <div class="profile-list-stack">
              ${exp.map((w) => `
                <div class="profile-list-item">
                  <div>
                    <div class="profile-item-title">${escapeHtml(w.jobTitle)} · ${escapeHtml(w.companyName)}</div>
                    <div class="profile-item-sub">${escapeHtml(w.location || '')}${w.startDate ? ` · ${escapeHtml(w.startDate)} to ${w.current ? 'Present' : escapeHtml(w.endDate || '—')}` : ''}</div>
                  </div>
                  <button type="button" class="profile-btn-danger" data-del-exp="${escapeHtml(w.id)}">Remove</button>
                </div>
              `).join('')}
            </div>
          ` : '<p class="profile-item-sub">No prior work experience added yet.</p>'}
          <form id="pro-add-exp-form" class="profile-inline-form">
            <input id="pro-exp-company" class="profile-input" placeholder="Company *" style="flex:1; min-width:140px;" required>
            <input id="pro-exp-title" class="profile-input" placeholder="Job title *" style="flex:1; min-width:140px;" required>
            <input id="pro-exp-loc" class="profile-input" placeholder="Location" style="width:120px;">
            <input id="pro-exp-start" type="date" class="profile-input" title="Start date">
            <input id="pro-exp-end" type="date" class="profile-input" title="End date">
            <button type="submit" class="profile-btn-primary">Add Experience</button>
          </form>
        </section>
      </div>
    `;

    // Bind add/delete actions
    document.getElementById('pro-add-skill-form')?.addEventListener('submit', async (e) => {
      e.preventDefault();
      const yearsRaw = document.getElementById('pro-skill-years').value;
      await runMutation(() => ProfileApi.addSkill({
        skillName: document.getElementById('pro-skill-name').value.trim(),
        proficiencyLevel: document.getElementById('pro-skill-level').value,
        yearsOfExperience: yearsRaw ? Number(yearsRaw) : null
      }), 'Skill added', handlers);
    });
    container.querySelectorAll('[data-del-skill]').forEach((btn) => {
      btn.addEventListener('click', () => runMutation(() => ProfileApi.deleteSkill(btn.dataset.delSkill), 'Skill removed', handlers));
    });

    document.getElementById('pro-add-lang-form')?.addEventListener('submit', async (e) => {
      e.preventDefault();
      await runMutation(() => ProfileApi.addLanguage({
        languageName: document.getElementById('pro-lang-name').value.trim(),
        proficiency: document.getElementById('pro-lang-prof').value
      }), 'Language added', handlers);
    });
    container.querySelectorAll('[data-del-lang]').forEach((btn) => {
      btn.addEventListener('click', () => runMutation(() => ProfileApi.deleteLanguage(btn.dataset.delLang), 'Language removed', handlers));
    });

    document.getElementById('pro-add-cert-form')?.addEventListener('submit', async (e) => {
      e.preventDefault();
      await runMutation(() => ProfileApi.addCertification({
        name: document.getElementById('pro-cert-name').value.trim(),
        issuingOrganization: document.getElementById('pro-cert-org').value.trim() || null,
        credentialId: document.getElementById('pro-cert-id').value.trim() || null,
        issuedDate: document.getElementById('pro-cert-date').value || null
      }), 'Certification added', handlers);
    });
    container.querySelectorAll('[data-del-cert]').forEach((btn) => {
      btn.addEventListener('click', () => runMutation(() => ProfileApi.deleteCertification(btn.dataset.delCert), 'Certification removed', handlers));
    });

    document.getElementById('pro-add-edu-form')?.addEventListener('submit', async (e) => {
      e.preventDefault();
      const sy = document.getElementById('pro-edu-start').value;
      const ey = document.getElementById('pro-edu-end').value;
      await runMutation(() => ProfileApi.addEducation({
        institution: document.getElementById('pro-edu-inst').value.trim(),
        degree: document.getElementById('pro-edu-degree').value.trim() || null,
        fieldOfStudy: document.getElementById('pro-edu-field').value.trim() || null,
        startYear: sy ? Number(sy) : null,
        endYear: ey ? Number(ey) : null
      }), 'Education added', handlers);
    });
    container.querySelectorAll('[data-del-edu]').forEach((btn) => {
      btn.addEventListener('click', () => runMutation(() => ProfileApi.deleteEducation(btn.dataset.delEdu), 'Education removed', handlers));
    });

    document.getElementById('pro-add-exp-form')?.addEventListener('submit', async (e) => {
      e.preventDefault();
      await runMutation(() => ProfileApi.addWorkExperience({
        companyName: document.getElementById('pro-exp-company').value.trim(),
        jobTitle: document.getElementById('pro-exp-title').value.trim(),
        location: document.getElementById('pro-exp-loc').value.trim() || null,
        startDate: document.getElementById('pro-exp-start').value || null,
        endDate: document.getElementById('pro-exp-end').value || null,
        current: false
      }), 'Work experience added', handlers);
    });
    container.querySelectorAll('[data-del-exp]').forEach((btn) => {
      btn.addEventListener('click', () => runMutation(() => ProfileApi.deleteExperience(btn.dataset.delExp), 'Experience removed', handlers));
    });
  }

  async function runMutation(fn, successMsg, handlers) {
    try {
      await fn();
      handlers.onToast?.(successMsg);
      await handlers.onReloadProfessional?.();
    } catch (err) {
      handlers.onToast?.(err.message || 'Operation failed', true);
    }
  }

  global.ProfessionalInformation = { render };
})(window);
