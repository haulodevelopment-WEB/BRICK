(function () {
  'use strict';

  window.InvitationSummary = {
    render(mountEl, summary) {
      if (!mountEl || !summary) return;
      mountEl.innerHTML = `
        <div class="inv-kpi-card inv-kpi-card--accent">
          <span class="inv-kpi-value">${summary.totalEmployees ?? 0}</span>
          <span class="inv-kpi-label">Total Employees</span>
        </div>
        <div class="inv-kpi-card">
          <span class="inv-kpi-value">${summary.passwordPending ?? 0}</span>
          <span class="inv-kpi-label">Password Pending</span>
        </div>
        <div class="inv-kpi-card">
          <span class="inv-kpi-value">${summary.profilePending ?? 0}</span>
          <span class="inv-kpi-label">Profile Pending</span>
        </div>
        <div class="inv-kpi-card">
          <span class="inv-kpi-value">${summary.completed ?? 0}</span>
          <span class="inv-kpi-label">Completed</span>
        </div>
      `;

      const setText = (id, val) => {
        const el = document.getElementById(id);
        if (el) el.textContent = String(val ?? 0);
      };
      setText('tab-count-all', summary.totalEmployees);
      setText('tab-count-pending', summary.passwordPending);
      setText('tab-count-accepted', summary.profilePending);
      setText('tab-count-expired', summary.completed);
    }
  };
})();
