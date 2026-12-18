(function () {
  'use strict';

  const esc = (s) => (window.BrickUtils ? window.BrickUtils.esc(s) : String(s ?? ''));

  function formatDate(iso) {
    if (!iso) return '—';
    const d = new Date(iso);
    if (Number.isNaN(d.getTime())) return '—';
    return d.toLocaleDateString('en-GB', { day: '2-digit', month: 'short', year: 'numeric' });
  }

  function onboardingBadge(status) {
    switch ((status || '').toUpperCase()) {
      case 'PASSWORD_PENDING':
        return { label: 'Password Pending', cls: 'inv-status--invited' };
      case 'PROFILE_PENDING':
        return { label: 'Profile Pending', cls: 'inv-status--pending_verification' };
      case 'COMPLETED':
        return { label: 'Completed', cls: 'inv-status--accepted' };
      default:
        return { label: status || 'Pending', cls: 'inv-status--invited' };
    }
  }

  window.InvitationTable = {
    render(mountEl, items) {
      if (!mountEl) return;
      if (!items || items.length === 0) {
        mountEl.innerHTML = `<div class="inv-empty-state"><strong>No employees found</strong><p style="margin:0.35rem 0 0;">Adjust your filters or click + Create Employee to add a new employee.</p></div>`;
        return;
      }

      mountEl.innerHTML = `
        <div class="inv-table-wrap">
          <table class="inv-table">
            <thead>
              <tr>
                <th>Employee / Email</th>
                <th>Job Title</th>
                <th>Department</th>
                <th>Team</th>
                <th>Role</th>
                <th>Joined On</th>
                <th>Onboarding</th>
                <th>Account Status</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>
              ${items.map(item => {
                const badge = onboardingBadge(item.onboardingStatus);
                return `
                  <tr>
                    <td>
                      <strong>${esc(item.fullName || item.email)}</strong>
                      <div style="font-size:0.76rem;color:#6B6B66;">${esc(item.email)}</div>
                    </td>
                    <td>${esc(item.jobTitle || '—')}</td>
                    <td>${esc(item.departmentName || 'Unassigned')}</td>
                    <td>${esc(item.teamName || '—')}</td>
                    <td>${esc(item.roleLabel || 'Employee')}</td>
                    <td>${formatDate(item.joiningDate)}</td>
                    <td><span class="inv-status-badge ${badge.cls}">${esc(badge.label)}</span></td>
                    <td>${esc(item.accountStatus || 'ACTIVE')}</td>
                    <td>
                      <a href="/workspace/employees/${encodeURIComponent(item.employeeId)}" class="inv-mini-btn" style="text-decoration:none;">View Profile</a>
                    </td>
                  </tr>
                `;
              }).join('')}
            </tbody>
          </table>
        </div>
      `;
    }
  };
})();
