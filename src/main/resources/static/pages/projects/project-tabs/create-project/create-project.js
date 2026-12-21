/**
 * Brick — Standalone Create Project Controller (create-project.js)
 * Path: pages/projects/create-project/create-project.js
 * Eradicates raw-coded mock data; all options & persistence sourced via PostgreSQL APIs.
 */
(function (window) {
  'use strict';

  document.addEventListener('DOMContentLoaded', () => {
    initSharedFragments();
    loadProjectOptions();
    initDates();
    applyPersonalProjectFieldVisibility();
  });

  async function applyPersonalProjectFieldVisibility() {
    let accountType = String(document.documentElement.dataset.accountType || '').toUpperCase();
    if (!accountType && window.Auth && typeof window.Auth.checkSession === 'function') {
      const user = await window.Auth.checkSession();
      accountType = String(user?.accountType || '').toUpperCase();
    }
    const isPersonal = accountType === 'PERSONAL';
    const deptTeamRow = document.getElementById('create-project-dept-team-row');
    const visBanner = document.getElementById('visibility-preview-banner');
    if (deptTeamRow) deptTeamRow.style.display = isPersonal ? 'none' : '';
    if (visBanner) visBanner.style.display = isPersonal ? 'none' : '';
    if (isPersonal) {
      const deptSelect = document.getElementById('project-department');
      const teamSelect = document.getElementById('project-team');
      if (deptSelect) deptSelect.value = '';
      if (teamSelect) teamSelect.value = '';
    }
  }

  /**
   * Set default start date to today
   */
  let projectOptionsData = null;

  function initDates() {
    const startInput = document.getElementById('project-start');
    if (startInput && !startInput.value) {
      startInput.value = new Date().toISOString().split('T')[0];
    }
    const dueInput = document.getElementById('project-due');
    if (dueInput && !dueInput.value) {
      const target = new Date();
      target.setDate(target.getDate() + 30);
      dueInput.value = target.toISOString().split('T')[0];
    }
  }

  /**
   * Load shared sidebar and navbar fragments
   */
  async function initSharedFragments() {
    try {
      const [sidebarRes, navbarRes] = await Promise.all([
        fetch('/fragments/sidebar/sidebar.html?v=17'),
        fetch('/fragments/navbar/navbar.html')
      ]);

      if (sidebarRes.ok) {
        const sidebarHtml = await sidebarRes.text();
        const sidebarMount = document.getElementById('sidebar-mount');
        if (sidebarMount) {
          sidebarMount.innerHTML = sidebarHtml;
          if (window.Sidebar && typeof window.Sidebar.init === 'function') {
            window.Sidebar.init();
          }
        }
      }

      if (navbarRes.ok) {
        const navbarHtml = await navbarRes.text();
        const navbarMount = document.getElementById('navbar-mount');
        if (navbarMount) {
          navbarMount.innerHTML = navbarHtml;
          if (window.Navbar && typeof window.Navbar.init === 'function') {
            window.Navbar.init();
          }
        }
      }
    } catch (e) {
      console.warn('Could not load shared fragments:', e);
    }
  }

  /**
   * Fetch project options (departments, teams, leads, statuses) from database
   */
  async function loadProjectOptions() {
    try {
      const res = await fetch('/api/projects/options', { credentials: 'same-origin' });
      if (!res.ok) {
        console.warn('Could not load project options from database, status:', res.status);
        return;
      }
      projectOptionsData = await res.json();

      const deptSelect = document.getElementById('project-department');
      const teamSelect = document.getElementById('project-team');
      const ownerSelect = document.getElementById('project-owner');

      const depts = projectOptionsData.departments || [];
      if (deptSelect) {
        deptSelect.innerHTML = '<option value="">None (Optional)</option>';
        depts.forEach(d => {
          const opt = document.createElement('option');
          opt.value = d.id;
          opt.textContent = d.name;
          deptSelect.appendChild(opt);
        });
        deptSelect.addEventListener('change', () => populateTeamsForDept(deptSelect.value));
      }

      if (teamSelect) {
        teamSelect.addEventListener('change', () => populateLeadForTeam(teamSelect.value));
      }

      populateTeamsForDept(deptSelect ? deptSelect.value : '');
      applyPersonalProjectFieldVisibility();
    } catch (err) {
      console.warn('Error fetching project options:', err);
    }
  }

  function populateTeamsForDept(deptId) {
    const teamSelect = document.getElementById('project-team');
    if (!teamSelect || !projectOptionsData) return;
    const allTeams = projectOptionsData.teams || [];
    const teams = deptId ? allTeams.filter(t => String(t.departmentId || '') === String(deptId)) : allTeams;
    teamSelect.innerHTML = '<option value="">None (Optional)</option>';
    teams.forEach(t => {
      const opt = document.createElement('option');
      opt.value = t.id;
      opt.textContent = t.departmentName && !deptId ? `${t.name} (${t.departmentName})` : t.name;
      teamSelect.appendChild(opt);
    });
    populateLeadForTeam(teamSelect.value);
  }

  function populateLeadForTeam(teamId) {
    const ownerSelect = document.getElementById('project-owner');
    const deptSelect = document.getElementById('project-department');
    const visText = document.getElementById('visibility-preview-text');
    if (!ownerSelect || !projectOptionsData) return;

    const team = (projectOptionsData.teams || []).find(t => String(t.id) === String(teamId));
    if (team && team.departmentId && deptSelect && !deptSelect.value) {
      deptSelect.value = team.departmentId;
    }

    const candidates = (team && team.members && team.members.length)
      ? team.members.map(m => ({ id: m.userId || m.id, name: m.name, role: m.role }))
      : (projectOptionsData.owners || []);

    ownerSelect.innerHTML = '<option value="">Select Project Lead...</option>';
    candidates.forEach(u => {
      const opt = document.createElement('option');
      opt.value = u.id;
      opt.textContent = `${u.name}${u.role ? ` (${u.role})` : ''}`;
      ownerSelect.appendChild(opt);
    });
    if (team && team.headUserId) {
      ownerSelect.value = team.headUserId;
    } else if (candidates.length) {
      ownerSelect.value = candidates[0].id;
    }
    if (visText) {
      visText.textContent = team
        ? `Team-Restricted: Visible to ${team.name} members, ${team.name} Lead${team.departmentName ? `, ${team.departmentName} Head` : ''}, and authorized Admins/Owner.`
        : 'Visible only to the assigned team, Department Head, and authorized Admins/Owner.';
    }
  }

  /**
   * Form submit handler
   */
  window.submitStandaloneProject = async function () {
    const errorBanner = document.getElementById('form-error-banner');
    if (errorBanner) {
      errorBanner.style.display = 'none';
      errorBanner.textContent = '';
    }

    const nameInput = document.getElementById('project-name');
    const descInput = document.getElementById('project-desc');
    const deptSelect = document.getElementById('project-department');
    const teamSelect = document.getElementById('project-team');
    const ownerSelect = document.getElementById('project-owner');
    const typeSelect = document.getElementById('project-type');
    const statusSelect = document.getElementById('project-status');
    const prioritySelect = document.getElementById('project-priority');
    const healthSelect = document.getElementById('project-health');
    const startInput = document.getElementById('project-start');
    const dueInput = document.getElementById('project-due');
    const saveBtn = document.getElementById('btn-save-project');

    const name = nameInput ? nameInput.value.trim() : '';
    const desc = descInput ? descInput.value.trim() : '';
    const departmentId = deptSelect ? deptSelect.value : '';
    const teamId = teamSelect ? teamSelect.value : '';
    const teamLeadId = ownerSelect ? ownerSelect.value : '';
    const startDate = startInput ? startInput.value : '';
    const dueDate = dueInput ? dueInput.value : '';

    if (!name) { showError('Please provide a project name.'); nameInput?.focus(); return; }
    if (!desc) { showError('Please provide a project description.'); descInput?.focus(); return; }
    if (!teamLeadId) { showError('Please select a Project Lead / Employee.'); ownerSelect?.focus(); return; }
    if (!startDate || !dueDate) { showError('Start date and deadline are required.'); return; }
    if (dueDate < startDate) { showError('Deadline cannot be earlier than start date.'); dueInput?.focus(); return; }

    const payload = {
      name: name,
      description: desc,
      departmentId: departmentId || null,
      teamId: teamId || null,
      teamLeadId: teamLeadId,
      ownerId: teamLeadId,
      visibilityScope: 'TEAM_RESTRICTED',
      projectType: typeSelect ? typeSelect.value : 'General',
      status: 'ACTIVE',
      priority: prioritySelect ? prioritySelect.value : 'MEDIUM',
      health: healthSelect ? healthSelect.value : 'ON_TRACK',
      startDate: startDate,
      dueDate: dueDate
    };

    if (saveBtn) {
      saveBtn.disabled = true;
      saveBtn.innerHTML = '<span>Saving Project...</span>';
    }

    try {
      const headers = window.Api ? window.Api.csrfHeaders({ 'Content-Type': 'application/json' }) : { 'Content-Type': 'application/json' };
      const res = await fetch('/api/projects', {
        method: 'POST',
        credentials: 'same-origin',
        headers,
        body: JSON.stringify(payload)
      });

      if (!res.ok) {
        const errData = await res.json().catch(() => ({}));
        throw new Error(errData.message || `Server returned error ${res.status}`);
      }

      // Success -> Redirect to projects list
      window.location.href = '/pages/projects/projects.html?created=project';
    } catch (err) {
      showError(err.message || 'Failed to save project to database. Please try again.');
      if (saveBtn) {
        saveBtn.disabled = false;
        saveBtn.innerHTML = '<span>Create Project & Return</span><span class="btn-arrow">→</span>';
      }
    }
  };

  function showError(msg) {
    const errorBanner = document.getElementById('form-error-banner');
    if (errorBanner) {
      errorBanner.textContent = msg;
      errorBanner.style.display = 'block';
      errorBanner.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
    } else {
      alert(msg);
    }
  }

})(window);
