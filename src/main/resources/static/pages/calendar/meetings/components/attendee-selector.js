/**
 * Brick — Active Employee, Complete Team & Complete Department Attendee Selector
 */
window.AttendeeSelector = (function () {
  'use strict';

  function create(containerEl, initialEmployees, options = {}) {
    const esc = window.EmployeeMention.escapeHtml;
    const renderAvatar = window.EmployeeMention.renderAvatar;
    const excludeUserId = options.excludeUserId ? String(options.excludeUserId) : null;

    let employees = (initialEmployees || []).filter(e => !excludeUserId || String(e.userId) !== excludeUserId);
    let teams = Array.isArray(options.teams) ? options.teams.slice() : [];
    let departments = Array.isArray(options.departments) ? options.departments.slice() : [];

    const requiredSet = new Set((options.requiredIds || []).map(String));
    const optionalSet = new Set((options.optionalIds || []).map(String));
    optionalSet.forEach(id => { if (requiredSet.has(id)) optionalSet.delete(id); });

    const reqTeamSet = new Set((options.requiredTeamIds || []).map(String));
    const optTeamSet = new Set((options.optionalTeamIds || []).map(String));
    const reqDeptSet = new Set((options.requiredDepartmentIds || []).map(String));
    const optDeptSet = new Set((options.optionalDepartmentIds || []).map(String));

    let activeMode = 'EMPLOYEES'; // 'EMPLOYEES' | 'TEAMS' | 'DEPARTMENTS'
    let searchQuery = '';

    function countResolvedUnique(isRequired) {
      const ids = new Set(isRequired ? requiredSet : optionalSet);
      const tSet = isRequired ? reqTeamSet : optTeamSet;
      const dSet = isRequired ? reqDeptSet : optDeptSet;
      teams.forEach(t => {
        if (tSet.has(String(t.id))) {
          (t.memberUserIds || []).forEach(uid => {
            if (!excludeUserId || String(uid) !== excludeUserId) ids.add(String(uid));
          });
        }
      });
      departments.forEach(d => {
        if (dSet.has(String(d.id))) {
          (d.memberUserIds || []).forEach(uid => {
            if (!excludeUserId || String(uid) !== excludeUserId) ids.add(String(uid));
          });
        }
      });
      return ids.size;
    }

    function renderGroupBucketPills(isRequired) {
      const tSet = isRequired ? reqTeamSet : optTeamSet;
      const dSet = isRequired ? reqDeptSet : optDeptSet;
      const cls = isRequired ? 'req' : 'opt';
      const parts = [];

      teams.forEach(t => {
        if (tSet.has(String(t.id))) {
          parts.push(`<span class="att-selected-pill ${cls} group">
            <span>Team: ${esc(t.name)} (${t.memberCount || 0})</span>
            <button type="button" data-unselect-group="TEAM" data-gid="${esc(t.id)}">&times;</button>
          </span>`);
        }
      });
      departments.forEach(d => {
        if (dSet.has(String(d.id))) {
          parts.push(`<span class="att-selected-pill ${cls} group">
            <span>Dept: ${esc(d.name)} (${d.memberCount || 0})</span>
            <button type="button" data-unselect-group="DEPT" data-gid="${esc(d.id)}">&times;</button>
          </span>`);
        }
      });
      return parts;
    }

    function renderListRows() {
      const q = searchQuery.trim().toLowerCase();

      if (activeMode === 'TEAMS') {
        const filtered = teams.filter(t => !q || `${t.name || ''} ${t.code || ''} ${t.subtitle || ''}`.toLowerCase().includes(q));
        if (!filtered.length) return '<div class="empty-mini">No active teams found.</div>';
        return filtered.map(t => {
          const gid = String(t.id);
          const isReq = reqTeamSet.has(gid);
          const isOpt = optTeamSet.has(gid);
          return `
            <div class="att-emp-row ${isReq ? 'is-req' : isOpt ? 'is-opt' : ''}">
              <div class="att-emp-info">
                <span class="mp-avatar-sm">TM</span>
                <div>
                  <strong>${esc(t.name)}</strong>
                  <div class="att-emp-sub">Complete Team · ${t.memberCount || 0} active member(s)${t.subtitle ? ' · ' + esc(t.subtitle) : ''}</div>
                </div>
              </div>
              <div class="att-emp-actions">
                <button type="button" class="btn-role-toggle ${isReq ? 'active-req' : ''}" data-set-group-role="REQUIRED" data-group-kind="TEAM" data-gid="${esc(gid)}">Required Team</button>
                <button type="button" class="btn-role-toggle ${isOpt ? 'active-opt' : ''}" data-set-group-role="OPTIONAL" data-group-kind="TEAM" data-gid="${esc(gid)}">Optional Team</button>
              </div>
            </div>
          `;
        }).join('');
      }

      if (activeMode === 'DEPARTMENTS') {
        const filtered = departments.filter(d => !q || `${d.name || ''} ${d.code || ''} ${d.subtitle || ''}`.toLowerCase().includes(q));
        if (!filtered.length) return '<div class="empty-mini">No active departments found.</div>';
        return filtered.map(d => {
          const gid = String(d.id);
          const isReq = reqDeptSet.has(gid);
          const isOpt = optDeptSet.has(gid);
          return `
            <div class="att-emp-row ${isReq ? 'is-req' : isOpt ? 'is-opt' : ''}">
              <div class="att-emp-info">
                <span class="mp-avatar-sm">DP</span>
                <div>
                  <strong>${esc(d.name)}</strong>
                  <div class="att-emp-sub">Complete Department · ${d.memberCount || 0} active member(s)${d.subtitle ? ' · ' + esc(d.subtitle) : ''}</div>
                </div>
              </div>
              <div class="att-emp-actions">
                <button type="button" class="btn-role-toggle ${isReq ? 'active-req' : ''}" data-set-group-role="REQUIRED" data-group-kind="DEPT" data-gid="${esc(gid)}">Required Dept</button>
                <button type="button" class="btn-role-toggle ${isOpt ? 'active-opt' : ''}" data-set-group-role="OPTIONAL" data-group-kind="DEPT" data-gid="${esc(gid)}">Optional Dept</button>
              </div>
            </div>
          `;
        }).join('');
      }

      const filtered = employees.filter(e => {
        if (!q) return true;
        const hay = `${e.fullName || ''} ${e.email || ''} ${e.jobTitle || ''} ${e.departmentName || ''}`.toLowerCase();
        return hay.includes(q);
      });
      if (!filtered.length) return '<div class="empty-mini">No active employees match your search.</div>';

      return filtered.map(emp => {
        const uid = String(emp.userId);
        const isReq = requiredSet.has(uid);
        const isOpt = optionalSet.has(uid);
        return `
          <div class="att-emp-row ${isReq ? 'is-req' : isOpt ? 'is-opt' : ''}">
            <div class="att-emp-info">
              ${renderAvatar(emp, 'mp-avatar-sm')}
              <div>
                <strong>${esc(emp.fullName)}</strong>
                <div class="att-emp-sub">${esc(emp.jobTitle || '')}${emp.departmentName ? ' · ' + esc(emp.departmentName) : ''}</div>
              </div>
            </div>
            <div class="att-emp-actions">
              <button type="button" class="btn-role-toggle ${isReq ? 'active-req' : ''}" data-set-role="REQUIRED" data-uid="${esc(uid)}">Required</button>
              <button type="button" class="btn-role-toggle ${isOpt ? 'active-opt' : ''}" data-set-role="OPTIONAL" data-uid="${esc(uid)}">Optional</button>
            </div>
          </div>
        `;
      }).join('');
    }

    function render() {
      const reqBadges = renderGroupBucketPills(true).concat(
        Array.from(requiredSet).map(uid => {
          const emp = employees.find(e => String(e.userId) === uid);
          if (!emp) return '';
          return `<span class="att-selected-pill req">
            ${renderAvatar(emp, 'mp-avatar-xs')}
            <span>${esc(emp.fullName)}</span>
            <button type="button" data-unselect="${esc(uid)}">&times;</button>
          </span>`;
        }).filter(Boolean)
      ).join('');

      const optBadges = renderGroupBucketPills(false).concat(
        Array.from(optionalSet).map(uid => {
          const emp = employees.find(e => String(e.userId) === uid);
          if (!emp) return '';
          return `<span class="att-selected-pill opt">
            ${renderAvatar(emp, 'mp-avatar-xs')}
            <span>${esc(emp.fullName)}</span>
            <button type="button" data-unselect="${esc(uid)}">&times;</button>
          </span>`;
        }).filter(Boolean)
      ).join('');

      const searchPlaceholder = activeMode === 'TEAMS'
        ? 'Search teams by name or code...'
        : (activeMode === 'DEPARTMENTS'
          ? 'Search departments by name or code...'
          : 'Search active employees by name, role, or department...');

      containerEl.innerHTML = `
        <div class="att-selector-summary">
          <div class="att-bucket">
            <span class="att-bucket-title">Required (~${countResolvedUnique(true)} people)</span>
            <div class="att-pills-wrap">${reqBadges || '<span class="muted-hint">None selected yet</span>'}</div>
          </div>
          <div class="att-bucket">
            <span class="att-bucket-title">Optional (~${countResolvedUnique(false)} people)</span>
            <div class="att-pills-wrap">${optBadges || '<span class="muted-hint">None selected</span>'}</div>
          </div>
        </div>

        <div class="att-mode-tabs" role="tablist" aria-label="Invite target type">
          <button type="button" class="att-mode-tab ${activeMode === 'EMPLOYEES' ? 'active' : ''}" data-att-mode="EMPLOYEES">Employees (${employees.length})</button>
          <button type="button" class="att-mode-tab ${activeMode === 'TEAMS' ? 'active' : ''}" data-att-mode="TEAMS">Complete Teams (${teams.length})</button>
          <button type="button" class="att-mode-tab ${activeMode === 'DEPARTMENTS' ? 'active' : ''}" data-att-mode="DEPARTMENTS">Complete Departments (${departments.length})</button>
        </div>

        <div class="att-search-bar">
          <input type="text" class="brick-input" id="att-search-input" placeholder="${esc(searchPlaceholder)}" value="${esc(searchQuery)}">
        </div>
        <div class="att-employee-list">
          ${renderListRows()}
        </div>
      `;

      const searchEl = containerEl.querySelector('#att-search-input');
      if (searchEl) {
        searchEl.addEventListener('input', e => {
          searchQuery = e.target.value;
          const pos = e.target.selectionStart;
          render();
          const ref = containerEl.querySelector('#att-search-input');
          if (ref) { ref.focus(); ref.setSelectionRange(pos, pos); }
        });
      }

      containerEl.querySelectorAll('[data-att-mode]').forEach(btn => {
        btn.addEventListener('click', () => {
          activeMode = btn.getAttribute('data-att-mode');
          searchQuery = '';
          render();
        });
      });

      containerEl.querySelectorAll('[data-set-role]').forEach(btn => {
        btn.addEventListener('click', () => {
          const uid = btn.getAttribute('data-uid');
          const role = btn.getAttribute('data-set-role');
          if (role === 'REQUIRED') {
            if (requiredSet.has(uid)) { requiredSet.delete(uid); } else { requiredSet.add(uid); optionalSet.delete(uid); }
          } else {
            if (optionalSet.has(uid)) { optionalSet.delete(uid); } else { optionalSet.add(uid); requiredSet.delete(uid); }
          }
          render();
          if (options.onChange) options.onChange();
        });
      });

      containerEl.querySelectorAll('[data-set-group-role]').forEach(btn => {
        btn.addEventListener('click', () => {
          const gid = btn.getAttribute('data-gid');
          const kind = btn.getAttribute('data-group-kind');
          const role = btn.getAttribute('data-set-group-role');
          const reqTarget = kind === 'TEAM' ? reqTeamSet : reqDeptSet;
          const optTarget = kind === 'TEAM' ? optTeamSet : optDeptSet;
          if (role === 'REQUIRED') {
            if (reqTarget.has(gid)) { reqTarget.delete(gid); } else { reqTarget.add(gid); optTarget.delete(gid); }
          } else {
            if (optTarget.has(gid)) { optTarget.delete(gid); } else { optTarget.add(gid); reqTarget.delete(gid); }
          }
          render();
          if (options.onChange) options.onChange();
        });
      });

      containerEl.querySelectorAll('[data-unselect]').forEach(btn => {
        btn.addEventListener('click', () => {
          const uid = btn.getAttribute('data-unselect');
          requiredSet.delete(uid);
          optionalSet.delete(uid);
          render();
          if (options.onChange) options.onChange();
        });
      });

      containerEl.querySelectorAll('[data-unselect-group]').forEach(btn => {
        btn.addEventListener('click', () => {
          const gid = btn.getAttribute('data-gid');
          const kind = btn.getAttribute('data-unselect-group');
          if (kind === 'TEAM') { reqTeamSet.delete(gid); optTeamSet.delete(gid); }
          else { reqDeptSet.delete(gid); optDeptSet.delete(gid); }
          render();
          if (options.onChange) options.onChange();
        });
      });
    }

    render();
    return {
      setOptions(data) {
        if (data && Array.isArray(data.employees)) {
          employees = data.employees.filter(e => !excludeUserId || String(e.userId) !== excludeUserId);
        }
        if (data && Array.isArray(data.teams)) teams = data.teams.slice();
        if (data && Array.isArray(data.departments)) departments = data.departments.slice();
        render();
      },
      getRequiredIds: () => Array.from(requiredSet),
      getOptionalIds: () => Array.from(optionalSet),
      getRequiredTeamIds: () => Array.from(reqTeamSet),
      getOptionalTeamIds: () => Array.from(optTeamSet),
      getRequiredDepartmentIds: () => Array.from(reqDeptSet),
      getOptionalDepartmentIds: () => Array.from(optDeptSet),
      hasRequiredSelection: () => requiredSet.size > 0 || reqTeamSet.size > 0 || reqDeptSet.size > 0,
      hasAnySelection: () =>
        requiredSet.size > 0 || optionalSet.size > 0 || reqTeamSet.size > 0 || optTeamSet.size > 0 || reqDeptSet.size > 0 || optDeptSet.size > 0
    };
  }

  return { create };
})();
