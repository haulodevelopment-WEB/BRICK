(function () {
  'use strict';

  const PAGE_SIZE = 25;
  let allActions = [];
  let currentPage = 0;
  let selectedId = null;

  async function loadFragment(url, mountId) {
    try {
      const res = await fetch(url);
      if (!res.ok) return;
      const html = await res.text();
      const mount = document.getElementById(mountId);
      if (mount) mount.innerHTML = html;
    } catch (_) {}
  }

  async function init() {
    await Promise.all([
      loadFragment('/fragments/sidebar/sidebar.html?v=17', 'sidebar-mount'),
      loadFragment('/fragments/navbar/navbar.html', 'navbar-mount')
    ]);
    try {
      const res = await fetch('/api/auth/me', { credentials: 'same-origin' });
      const raw = res.ok ? await res.json() : null;
      const user = raw?.data ?? raw;
      if (window.Sidebar) Sidebar.init(user);
      if (window.Navbar) Navbar.init(user);
    } catch (_) {
      if (window.Sidebar) Sidebar.init(null);
      if (window.Navbar) Navbar.init(null);
    }

    ['na-search', 'na-status', 'na-type', 'na-sort'].forEach(id => {
      const el = document.getElementById(id);
      if (!el) return;
      el.addEventListener(id === 'na-search' ? 'input' : 'change', () => {
        currentPage = 0;
        loadActions();
      });
    });

    document.getElementById('na-prev-btn')?.addEventListener('click', () => {
      if (currentPage > 0) {
        currentPage -= 1;
        renderList();
      }
    });
    document.getElementById('na-next-btn')?.addEventListener('click', () => {
      if ((currentPage + 1) * PAGE_SIZE < allActions.length) {
        currentPage += 1;
        renderList();
      }
    });

    await loadActions();
  }

  async function loadActions() {
    const q = document.getElementById('na-search')?.value?.trim() || '';
    const status = document.getElementById('na-status')?.value || 'PENDING';
    const actionType = document.getElementById('na-type')?.value || 'ALL';
    const sort = document.getElementById('na-sort')?.value || 'due';

    try {
      allActions = await InboxApi.listActions({ status, actionType, q, sort }) || [];
      renderList();
      if (allActions.length > 0) {
        const stillExists = allActions.find(a => a.id === selectedId);
        selectAction((stillExists || allActions[0]).id);
      } else {
        selectedId = null;
        document.getElementById('na-detail-panel').innerHTML =
          '<div class="na-empty">No actions match the selected filters.</div>';
      }
    } catch (err) {
      document.getElementById('na-list-container').innerHTML =
        `<div class="na-empty">${esc(err.message)}</div>`;
    }
  }

  function renderList() {
    const container = document.getElementById('na-list-container');
    const pagWrap = document.getElementById('na-pagination');
    if (!allActions.length) {
      container.innerHTML = '<div class="na-card"><div class="na-empty" style="width:100%">All caught up — zero actions match this filter.</div></div>';
      if (pagWrap) pagWrap.style.display = 'none';
      return;
    }

    const totalPages = Math.ceil(allActions.length / PAGE_SIZE);
    const slice = allActions.slice(currentPage * PAGE_SIZE, (currentPage + 1) * PAGE_SIZE);
    container.innerHTML = slice.map(a => `
      <div class="na-card ${a.id === selectedId ? 'active' : ''}" data-action-id="${a.id}">
        <div>
          <div class="na-card-title">${esc(a.title)}</div>
          <div class="na-card-meta">${esc(a.actionType)} · Requested by ${esc(a.requestedByName)} · ${esc(a.timeAgo || '')}</div>
        </div>
        <span class="na-status-pill">${esc(a.status)}</span>
      </div>
    `).join('');

    container.querySelectorAll('[data-action-id]').forEach(el => {
      el.addEventListener('click', () => selectAction(el.getAttribute('data-action-id')));
    });

    if (pagWrap) {
      pagWrap.style.display = totalPages > 1 ? 'flex' : 'none';
      document.getElementById('na-page-info').textContent = `Page ${currentPage + 1} of ${totalPages}`;
    }
  }

  async function selectAction(id) {
    selectedId = id;
    document.querySelectorAll('[data-action-id]').forEach(el => {
      el.classList.toggle('active', el.getAttribute('data-action-id') === id);
    });
    const panel = document.getElementById('na-detail-panel');
    try {
      const a = await InboxApi.getActionDetail(id);
      const historyHtml = (a.history || []).map(h => `
        <div class="na-history-row">
          <strong>${esc(h.actorName)}</strong> · ${esc(h.actionName)}
          ${h.comment ? `<div>"${esc(h.comment)}"</div>` : ''}
          <div style="font-size:10.5px;">${esc(h.timeAgo || '')}</div>
        </div>
      `).join('');

      panel.innerHTML = `
        <div style="display:flex;justify-content:space-between;align-items:center;gap:8px;margin-bottom:8px;">
          <span class="na-status-pill">${esc(a.actionType)}</span>
          <span class="na-status-pill">${esc(a.status)}</span>
        </div>
        <h2 style="margin:0 0 8px;font-size:20px;font-weight:900;">${esc(a.title)}</h2>
        <p style="font-size:13px;color:var(--dash-text-muted);margin:0 0 12px;">${esc(a.description || 'No additional description provided.')}</p>
        <div style="font-size:12px;color:var(--dash-text-muted);">
          <div><strong>Requested by:</strong> ${esc(a.requestedByName)}</div>
          <div><strong>Assigned to:</strong> ${esc(a.assignedToName)}</div>
          ${a.dueAt ? `<div><strong>Due:</strong> ${new Date(a.dueAt).toLocaleString()}</div>` : ''}
        </div>
        ${a.canAct ? `
          <textarea id="na-decision-comment" class="na-comment" rows="3" placeholder="Optional approval note, or required reason for Reject / Request Changes..."></textarea>
          <div class="na-detail-actions">
            <button type="button" class="na-btn na-btn-approve" id="na-btn-approve">Approve</button>
            <button type="button" class="na-btn" id="na-btn-changes">Request Changes</button>
            <button type="button" class="na-btn na-btn-reject" id="na-btn-reject">Reject</button>
          </div>
        ` : `<div style="margin-top:14px;font-size:12.5px;font-weight:700;">Resolved (${esc(a.status)})</div>`}
        <div class="na-history">
          <div style="font-size:11px;font-weight:800;letter-spacing:.08em;color:var(--dash-text-muted);">ACTION HISTORY</div>
          ${historyHtml || '<div class="na-empty">No transitions yet.</div>'}
        </div>
      `;

      document.getElementById('na-btn-approve')?.addEventListener('click', () => handleDecision('approve'));
      document.getElementById('na-btn-changes')?.addEventListener('click', () => handleDecision('changes'));
      document.getElementById('na-btn-reject')?.addEventListener('click', () => handleDecision('reject'));
    } catch (err) {
      panel.innerHTML = `<div class="na-empty">${esc(err.message)}</div>`;
    }
  }

  async function handleDecision(kind) {
    if (!selectedId) return;
    const comment = document.getElementById('na-decision-comment')?.value?.trim() || '';
    if ((kind === 'changes' || kind === 'reject') && !comment) {
      alert('Please provide a comment or reason.');
      return;
    }
    try {
      if (kind === 'approve') await InboxApi.approveAction(selectedId, comment);
      else if (kind === 'changes') await InboxApi.requestChanges(selectedId, comment);
      else await InboxApi.rejectAction(selectedId, comment);
      await loadActions();
    } catch (err) {
      alert(err.message);
    }
  }

  function esc(s) { return window.BrickUtils ? window.BrickUtils.esc(s) : String(s ?? ''); }

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', init);
  else init();
})();
