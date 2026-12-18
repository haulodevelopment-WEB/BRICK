/**
 * BRICK Workspace Overview — Needs Attention Component
 */
window.WorkspaceComponents = window.WorkspaceComponents || {};

window.WorkspaceComponents.AttentionItems = (() => {
  const esc = (s) => (window.OrgUI ? OrgUI.esc(s) : String(s ?? ''));

  function severityMeta(severity) {
    switch ((severity || 'INFO').toUpperCase()) {
      case 'ACTION_REQUIRED':
        return { cls: 'ws-attn--danger', badgeCls: 'org-meta-badge--danger', label: 'Action Required' };
      case 'NEEDS_ATTENTION':
        return { cls: 'ws-attn--warn', badgeCls: 'org-meta-badge--warn', label: 'Needs Attention' };
      default:
        return { cls: 'ws-attn--info', badgeCls: '', label: 'Informational' };
    }
  }

  function render(overview, callbacks) {
    const section = document.getElementById('ws-section-attention');
    const listEl = document.getElementById('ws-attention-list');
    const countEl = document.getElementById('ws-attention-count');
    if (!section || !listEl) return;

    const perms = (overview && overview.permissions) || {};
    if (!perms.canViewAttentionItems) {
      section.style.display = 'none';
      return;
    }
    section.style.display = 'block';

    const items = (overview && overview.attentionItems) || [];
    if (countEl) {
      countEl.textContent = items.length ? `${items.length} check(s)` : 'All Clear';
    }

    if (!items.length) {
      listEl.innerHTML = `
        <div class="ws-all-clear-box">
          <strong>All clear.</strong> No broken organizational relationships, missing leads, or pending action checks detected.
        </div>
      `;
      return;
    }

    listEl.innerHTML = items.map(item => {
      const meta = severityMeta(item.severity);
      const isModalAction = item.actionType === 'MODAL_ASSIGN_DEPT' || item.actionType === 'MODAL_CREATE_TEAM';
      return `
        <div class="ws-attention-card ${meta.cls}">
          <div class="ws-attention-top">
            <span class="org-meta-badge ${meta.badgeCls}">${esc(meta.label)}</span>
            <strong class="ws-attention-num">${Number(item.count) || 0}</strong>
          </div>
          <h4 class="ws-attention-title">${esc(item.title)}</h4>
          <p class="ws-attention-desc">${esc(item.description)}</p>
          <div class="ws-attention-foot">
            ${isModalAction
              ? `<button type="button" class="org-btn-secondary org-btn-sm ws-attn-action-btn" data-action-type="${esc(item.actionType)}">${esc(item.actionLabel)}</button>`
              : `<a href="${esc(item.targetUrl || '/workspace')}" class="org-btn-secondary org-btn-sm">${esc(item.actionLabel)} &rarr;</a>`}
          </div>
        </div>
      `;
    }).join('');

    listEl.querySelectorAll('.ws-attn-action-btn').forEach(btn => {
      btn.addEventListener('click', () => {
        const type = btn.getAttribute('data-action-type');
        if (type === 'MODAL_ASSIGN_DEPT' && callbacks && callbacks.onAssignDepartment) {
          callbacks.onAssignDepartment(null);
        } else if (type === 'MODAL_CREATE_TEAM' && callbacks && callbacks.onCreateTeam) {
          callbacks.onCreateTeam();
        }
      });
    });
  }

  return { render };
})();
