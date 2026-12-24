/**
 * Brick — My Profile Header Component (/pages/profile-page/components/profile-header.js)
 */
(function (global) {
  'use strict';

  function formatJoinedDate(val) {
    if (!val) return '—';
    const d = new Date(val);
    if (Number.isNaN(d.getTime())) return val;
    return d.toLocaleDateString('en-GB', { day: '2-digit', month: 'long', year: 'numeric' });
  }

  function render(container, profile, handlers = {}) {
    if (!container || !profile) return;

    const isPersonal = String(document.documentElement.dataset.accountType || window.Auth?.getCurrentUser?.()?.accountType || '').toUpperCase() === 'PERSONAL';

    const avatarHtml = profile.avatarUrl
      ? `<img src="${escapeHtml(profile.avatarUrl)}" alt="${escapeHtml(profile.fullName)}">`
      : `<span>${escapeHtml(profile.initials || 'BR')}</span>`;

    const deptTeamLine = isPersonal
      ? 'Personal Workspace'
      : ([profile.departmentName, profile.teamName]
          .filter((x) => x && x !== 'Unassigned')
          .join(' · ') || profile.departmentName || 'Workspace');

    const opLabel = profile.operationalRoleLabel || profile.organizationRole || 'Employee';
    const extraTeams = !isPersonal && Array.isArray(profile.teams) && profile.teams.length > 1
      ? `<div class="profile-hero-meta" style="margin-top:0.25rem;">
           <span>All teams: ${profile.teams.map((t) => `${escapeHtml(t.teamName)}${t.teamLead ? ' (Lead)' : ''}`).join(', ')}</span>
         </div>`
      : '';

    const statusUpper = String(profile.accountStatus || 'ACTIVE').toUpperCase();
    const statusWarnBanner = statusUpper === 'SUSPENDED'
      ? `<div class="profile-alert-banner profile-alert-banner--warn">
           <strong>Account Suspended:</strong> Your workspace account is currently suspended. Contact an Organization Owner or HR administrator to restore full access.
         </div>`
      : '';

    const isOnboarding = new URLSearchParams(window.location.search).get('onboarding') === '1';
    const incompleteBanner = profile.profileCompletionPercent < 100 && Array.isArray(profile.missingProfileFields) && profile.missingProfileFields.length
      ? `<div class="profile-alert-banner">
           <div>
             <strong>Complete your profile (${Number(profile.profileCompletionPercent)}%):</strong>
             Add ${escapeHtml(profile.missingProfileFields.join(', '))}.
           </div>
           <button type="button" class="profile-btn-secondary" id="hdr-complete-profile-btn" style="padding:0.35rem 0.8rem;font-size:0.78rem;">Complete Now</button>
         </div>`
      : (isOnboarding && !profile.mustCompleteProfile
          ? `<div class="profile-alert-banner" style="background:#f0fdf4;border-color:#bbf7d0;color:#166534;">
               <div>
                 <strong>Profile complete (100%)!</strong>
                 Your account setup is finished.
               </div>
               <a href="/pages/dashboard/dashboard.html" class="profile-btn-secondary" style="padding:0.35rem 0.8rem;font-size:0.78rem;text-decoration:none;">Continue to Dashboard &rarr;</a>
             </div>`
          : '');

    const ws = profile.workSummary || {};
    const onTimeText = ws.onTimeCompletionRate === null || ws.onTimeCompletionRate === undefined
      ? 'Insufficient data'
      : `${Number(ws.onTimeCompletionRate).toFixed(1)}%`;

    container.innerHTML = `
      ${statusWarnBanner}
      ${incompleteBanner}
      <div class="profile-hero-top">
        <div class="profile-hero-left">
          <button type="button" class="profile-avatar-btn" id="hdr-avatar-btn" title="Change profile picture">
            ${avatarHtml}
            <span class="profile-avatar-overlay">Change</span>
          </button>
          <div>
            <div class="profile-eyebrow-row">
              <span class="profile-eyebrow">${isPersonal ? 'PERSONAL WORKSPACE / MY PROFILE' : 'YOUR WORKSPACE / MY PROFILE'}</span>
              <span class="profile-status-pill"><span class="profile-status-dot"></span> ${escapeHtml(statusUpper)}</span>
              ${isPersonal ? '<span class="profile-badge profile-badge--lime">Personal</span>' : `
                <span class="profile-badge profile-badge--lime">${escapeHtml(opLabel)}</span>
                ${profile.organizationRole && opLabel.toUpperCase() !== String(profile.organizationRole).toUpperCase()
                  ? `<span class="profile-badge">${escapeHtml(profile.organizationRole)}</span>` : ''}
                <span class="profile-badge">Own profile</span>
              `}
            </div>
            <h1 class="profile-hero-name">${escapeHtml(profile.displayName || profile.fullName)}</h1>
            <p class="profile-hero-role">${escapeHtml(isPersonal ? (profile.jobTitle || 'Personal Account') : (profile.jobTitle || profile.roleTitle || 'Employee'))}</p>
            <div class="profile-hero-meta">
              <span>${escapeHtml(deptTeamLine)}</span>
              <span>·</span>
              <span>${escapeHtml(profile.workEmail || '')}</span>
              ${profile.phoneNumber ? `<span>·</span><span>${escapeHtml(profile.phoneNumber)}</span>` : ''}
            </div>
            ${extraTeams}
          </div>
        </div>

        <div class="profile-hero-actions">
          <button type="button" class="profile-btn-primary" id="hdr-edit-profile-btn">Edit profile</button>
          <button type="button" class="profile-btn-secondary" id="hdr-change-avatar-btn">Change picture</button>
          <button type="button" class="profile-btn-secondary" id="hdr-share-profile-btn">Share profile</button>
          <div class="profile-more-wrap">
            <button type="button" class="profile-btn-secondary" id="hdr-more-btn" aria-haspopup="true" aria-expanded="false">More ▾</button>
            <div class="profile-more-menu d-none" id="hdr-more-menu">
              ${isPersonal ? '' : `
                <button type="button" class="profile-more-item" id="hdr-copy-emp-id">Copy Employee ID</button>
              `}
              <a class="profile-more-item" href="/profile/share#history" style="text-decoration:none;">Shared Profiles &amp; Links ↗</a>
              ${isPersonal ? '' : `
                <a class="profile-more-item" href="${escapeHtml(profile.shareProfileUrl || '/pages/workspace/employees/employees.html')}" style="text-decoration:none;">View Public Org Profile ↗</a>
              `}
              <button type="button" class="profile-more-item" id="hdr-goto-security">Account Security</button>
            </div>
          </div>
        </div>
      </div>

      <div class="profile-hdr-work-strip">
        <div class="profile-hdr-stat">
          <div class="profile-hdr-stat-num">${Number(ws.totalProjects || 0)}</div>
          <div class="profile-hdr-stat-label">Projects (${Number(ws.activeProjects || 0)} active · ${Number(ws.completedProjects || 0)} done)</div>
        </div>
        <div class="profile-hdr-stat">
          <div class="profile-hdr-stat-num">${Number(ws.completedTasks || 0)} / ${Number(ws.totalTasks || 0)}</div>
          <div class="profile-hdr-stat-label">Tasks done (${Number(ws.overdueTasks || 0)} overdue)</div>
        </div>
        <div class="profile-hdr-stat">
          <div class="profile-hdr-stat-num">${escapeHtml(onTimeText)}</div>
          <div class="profile-hdr-stat-label">On-time delivery</div>
        </div>
        <div class="profile-hdr-stat">
          <div class="profile-hdr-stat-num">${escapeHtml(ws.averageTaskCompletionLabel || 'Insufficient data')}</div>
          <div class="profile-hdr-stat-label">Avg task completion · ${Number(ws.trackedHours || 0)}h tracked</div>
        </div>
      </div>

      <div class="profile-hero-strip">
        <div>
          <div class="profile-strip-label">About me</div>
          <div class="profile-strip-bio">${escapeHtml(profile.bio || 'No biography added yet. Click Edit profile to introduce yourself.')}</div>
        </div>
        ${isPersonal ? '' : `
          <div>
            <div class="profile-strip-label">Employee ID</div>
            <div class="profile-strip-value">${escapeHtml(profile.employeeCode || '—')}</div>
          </div>
          <div>
            <div class="profile-strip-label">Employment type</div>
            <div class="profile-strip-value">${escapeHtml(profile.employmentType || 'Full-time')}</div>
          </div>
          <div>
            <div class="profile-strip-label">Reporting manager</div>
            <div class="profile-strip-value">${escapeHtml(profile.reportingManagerName || 'Not Assigned')}</div>
          </div>
        `}
        <div>
          <div class="profile-strip-label">Joined on</div>
          <div class="profile-strip-value">${escapeHtml(formatJoinedDate(profile.joiningDate))}</div>
        </div>
      </div>
    `;

    document.getElementById('hdr-avatar-btn')?.addEventListener('click', () => handlers.onChangeAvatar?.());
    document.getElementById('hdr-change-avatar-btn')?.addEventListener('click', () => handlers.onChangeAvatar?.());
    document.getElementById('hdr-edit-profile-btn')?.addEventListener('click', () => handlers.onEditProfile?.());
    document.getElementById('hdr-complete-profile-btn')?.addEventListener('click', () => handlers.onEditProfile?.());
    document.getElementById('hdr-share-profile-btn')?.addEventListener('click', () => handlers.onShareProfile?.());

    const moreBtn = document.getElementById('hdr-more-btn');
    const moreMenu = document.getElementById('hdr-more-menu');
    moreBtn?.addEventListener('click', (e) => {
      e.stopPropagation();
      moreMenu?.classList.toggle('d-none');
    });
    document.addEventListener('click', () => moreMenu?.classList.add('d-none'));

    document.getElementById('hdr-copy-emp-id')?.addEventListener('click', () => {
      if (profile.employeeCode) {
        navigator.clipboard?.writeText(profile.employeeCode);
        handlers.onToast?.(`Copied Employee ID: ${profile.employeeCode}`);
      } else {
        handlers.onToast?.('Employee ID not assigned yet');
      }
    });
    document.getElementById('hdr-goto-security')?.addEventListener('click', () => {
      moreMenu?.classList.add('d-none');
      handlers.onSwitchTab?.('security');
    });
  }

  global.ProfileHeader = { render };
})(window);
