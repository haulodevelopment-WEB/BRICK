/**
 * BRICK Workspace Overview — Organizational Hierarchy Component
 * Searchable expandable tree: Organization -> Departments -> Teams -> Team Members
 */
window.WorkspaceComponents = window.WorkspaceComponents || {};

window.WorkspaceComponents.OrganizationHierarchy = (() => {
  const esc = (s) => (window.OrgUI ? OrgUI.esc(s) : String(s ?? ''));

  let state = {
    structure: null,
    expandedDepts: new Set(),
    expandedTeams: new Set(),
    search: ''
  };

  function renderTree() {
    const container = document.getElementById('ws-hierarchy-tree');
    const metaEl = document.getElementById('ws-hierarchy-meta');
    if (!container) return;

    const data = state.structure;
    if (!data) {
      container.innerHTML = '<div class="ws-empty-inline">Unable to load organizational hierarchy.</div>';
      return;
    }

    if (metaEl) {
      metaEl.textContent = `${data.totalDepartments} departments · ${data.totalTeams} teams · ${data.distinctEmployeesInTree} distinct team employees (${data.totalTeamMembershipsInTree} team memberships)`;
    }

    if (!data.departments || data.departments.length === 0) {
      container.innerHTML = '<div class="ws-empty-inline">No departments or teams match the current hierarchy view.</div>';
      return;
    }

    const headerNode = `
      <div class="ws-tree-root">
        <div class="ws-tree-root-badge">ORGANIZATION</div>
        <div class="ws-tree-root-name">${esc(data.organizationName)}</div>
        <div class="ws-tree-root-sub">Owner / Admin Administration · ${esc(data.ownerName || 'Workspace Owner')}</div>
      </div>
    `;

    const deptNodes = data.departments.map(dept => {
      const deptOpen = state.expandedDepts.has(dept.id) || Boolean(state.search);
      const teamsHtml = (dept.teams || []).map(team => {
        const teamOpen = state.expandedTeams.has(team.id) || Boolean(state.search);
        const membersHtml = (team.members || []).length
          ? team.members.map(m => `
              <a href="${esc(m.detailUrl)}" class="ws-tree-member-row">
                <span class="org-dir-table-avatar">${esc(m.initials || 'EM')}</span>
                <span class="ws-tree-member-info">
                  <strong>${esc(m.fullName)}</strong>
                  <span>${esc(m.jobTitle || 'Member')} · ${esc(m.memberRole || 'Member')}</span>
                </span>
                ${m.multiTeamCount > 1 ? `<span class="org-meta-badge org-meta-badge--warn">In ${m.multiTeamCount} teams</span>` : ''}
              </a>
            `).join('')
          : '<div class="ws-empty-inline" style="margin:0.35rem 0;">No active team members</div>';

        const hasLead = Boolean(team.teamLeadName && team.teamLeadName !== 'Unassigned');
        const leadActionsHtml = hasLead
          ? `<span class="ws-tree-leader-actions">
               <button type="button" class="ws-tree-action-btn" data-leader-contact="team:${esc(team.id)}">Contact</button>
               <button type="button" class="ws-tree-action-btn ws-tree-action-btn--primary" data-leader-meet="team:${esc(team.id)}">Schedule Meeting</button>
             </span>`
          : '';

        return `
          <div class="ws-tree-team-node">
            <div class="ws-tree-node-row">
              <button type="button" class="ws-tree-toggle" data-team-toggle="${esc(team.id)}" aria-expanded="${teamOpen}">
                ${teamOpen ? '▾' : '▸'}
              </button>
              <div class="ws-tree-node-main">
                <a href="${esc(team.detailUrl)}" class="ws-tree-node-title">${esc(team.name)}</a>
                <span class="org-meta-badge">${esc(team.code)}</span>
                <span class="ws-tree-node-meta">Lead: ${esc(team.teamLeadName)} · ${team.memberCount} members · ${team.projectCount} projects</span>
                ${leadActionsHtml}
              </div>
            </div>
            <div class="ws-tree-children ${teamOpen ? '' : 'org-hidden'}">
              ${membersHtml}
            </div>
          </div>
        `;
      }).join('');

      const hasHead = Boolean(dept.headName && dept.headName !== 'Not assigned');
      const headActionsHtml = hasHead
        ? `<span class="ws-tree-leader-actions">
             <button type="button" class="ws-tree-action-btn" data-leader-contact="dept:${esc(dept.id)}">Contact</button>
             <button type="button" class="ws-tree-action-btn ws-tree-action-btn--primary" data-leader-meet="dept:${esc(dept.id)}">Schedule Meeting</button>
           </span>`
        : '';

      return `
        <div class="ws-tree-dept-node">
          <div class="ws-tree-node-row ws-tree-node-row--dept">
            <button type="button" class="ws-tree-toggle" data-dept-toggle="${esc(dept.id)}" aria-expanded="${deptOpen}">
              ${deptOpen ? '▾' : '▸'}
            </button>
            <div class="ws-tree-node-main">
              <a href="${esc(dept.detailUrl)}" class="ws-tree-node-title">${esc(dept.name)}</a>
              <span class="org-meta-badge">${esc(dept.code)}</span>
              <span class="ws-tree-node-meta">Head: ${esc(dept.headName)} · ${dept.employeeCount} employees · ${(dept.teams || []).length} teams</span>
              ${headActionsHtml}
            </div>
          </div>
          <div class="ws-tree-children ${deptOpen ? '' : 'org-hidden'}">
            ${teamsHtml || '<div class="ws-empty-inline" style="margin:0.4rem 0;">No teams in this department yet</div>'}
          </div>
        </div>
      `;
    }).join('');

    container.innerHTML = headerNode + `<div class="ws-tree-branch-list">${deptNodes}</div>`;

    container.querySelectorAll('[data-dept-toggle]').forEach(btn => {
      btn.addEventListener('click', () => {
        const id = btn.getAttribute('data-dept-toggle');
        if (state.expandedDepts.has(id)) state.expandedDepts.delete(id);
        else state.expandedDepts.add(id);
        renderTree();
      });
    });

    container.querySelectorAll('[data-team-toggle]').forEach(btn => {
      btn.addEventListener('click', () => {
        const id = btn.getAttribute('data-team-toggle');
        if (state.expandedTeams.has(id)) state.expandedTeams.delete(id);
        else state.expandedTeams.add(id);
        renderTree();
      });
    });

    const resolveLeaderFromKey = (key) => {
      const [kind, id] = String(key || '').split(':');
      for (const d of (data.departments || [])) {
        if (kind === 'dept' && String(d.id) === id) {
          return {
            roleLabel: 'Department Head',
            unitType: 'DEPARTMENT',
            unitId: d.id,
            unitName: d.name,
            employeeId: d.headEmployeeId,
            userId: d.headUserId,
            fullName: d.headName,
            email: d.headEmail
          };
        }
        if (kind === 'team') {
          const t = (d.teams || []).find(tm => String(tm.id) === id);
          if (t) {
            return {
              roleLabel: 'Team Lead',
              unitType: 'TEAM',
              unitId: t.id,
              unitName: t.name,
              employeeId: t.teamLeadId,
              userId: t.teamLeadUserId,
              fullName: t.teamLeadName,
              email: t.teamLeadEmail
            };
          }
        }
      }
      return null;
    };

    container.querySelectorAll('[data-leader-contact]').forEach(btn => {
      btn.addEventListener('click', (e) => {
        e.preventDefault();
        e.stopPropagation();
        const leader = resolveLeaderFromKey(btn.getAttribute('data-leader-contact'));
        if (leader && window.WorkspaceComponents?.QuickModals?.openContactLeaderModal) {
          window.WorkspaceComponents.QuickModals.openContactLeaderModal(leader);
        }
      });
    });

    container.querySelectorAll('[data-leader-meet]').forEach(btn => {
      btn.addEventListener('click', (e) => {
        e.preventDefault();
        e.stopPropagation();
        const leader = resolveLeaderFromKey(btn.getAttribute('data-leader-meet'));
        if (leader && window.WorkspaceComponents?.QuickModals?.openScheduleMeetingModal) {
          window.WorkspaceComponents.QuickModals.openScheduleMeetingModal(leader);
        }
      });
    });
  }

  async function load(organizationId, search) {
    state.search = search || '';
    const params = new URLSearchParams();
    if (organizationId) params.set('organizationId', organizationId);
    if (state.search) params.set('search', state.search);
    const qs = params.toString();
    const data = await OrgUI.apiFetch('/api/workspace/structure' + (qs ? '?' + qs : ''));
    state.structure = data;
    if (state.expandedDepts.size === 0 && data && data.departments && data.departments.length) {
      state.expandedDepts.add(data.departments[0].id);
    }
    renderTree();
  }

  function expandAll() {
    if (!state.structure || !state.structure.departments) return;
    state.structure.departments.forEach(d => {
      state.expandedDepts.add(d.id);
      (d.teams || []).forEach(t => state.expandedTeams.add(t.id));
    });
    renderTree();
  }

  function collapseAll() {
    state.expandedDepts.clear();
    state.expandedTeams.clear();
    renderTree();
  }

  return { load, expandAll, collapseAll };
})();
