(function () {
  'use strict';

  const state = {
    view: 'ACTIVE',
    search: '',
    recurrenceFilter: '',
    projectFilter: '',
    checklists: [],
    projects: [],
    templates: [],
    active: null,
    editingItemId: null,
    convertTarget: null,
    dragItemId: null,
    searchTimer: null
  };

  function esc(s) {
    return String(s ?? '')
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  function csrfHeaders(extra = {}) {
    return window.Api ? window.Api.csrfHeaders(extra) : { ...extra };
  }

  function toast(msg) {
    const el = document.getElementById('cl-toast');
    if (!el) return;
    el.textContent = msg;
    el.style.display = 'block';
    clearTimeout(toast._t);
    toast._t = setTimeout(() => { el.style.display = 'none'; }, 3000);
  }

  function firstErrorMessage(body, fallback) {
    if (body && body.errors && typeof body.errors === 'object') {
      const vals = Object.values(body.errors);
      if (vals.length && vals[0]) return String(vals[0]);
    }
    return (body && body.message) ? body.message : fallback;
  }

  async function apiJson(url, opts = {}) {
    const res = await fetch(url, {
      credentials: 'same-origin',
      ...opts,
      headers: {
        ...(opts.body ? csrfHeaders({ 'Content-Type': 'application/json' }) : csrfHeaders()),
        ...(opts.headers || {})
      }
    });
    const data = await res.json().catch(() => ({}));
    return { ok: res.ok, status: res.status, data };
  }

  function openModal(id, focusId) {
    const modal = document.getElementById(id);
    if (!modal) return;
    modal.classList.add('open');
    if (focusId) {
      setTimeout(() => {
        const target = document.getElementById(focusId);
        if (target) target.focus();
      }, 20);
    }
  }

  function closeModal(id) {
    const modal = document.getElementById(id);
    if (modal) modal.classList.remove('open');
  }

  function populateProjectSelect(selectId, blankLabel) {
    const sel = document.getElementById(selectId);
    if (!sel) return;
    const prev = sel.value;
    sel.innerHTML = `<option value="">${esc(blankLabel)}</option>` +
      state.projects.map(p => `<option value="${esc(p.id)}">${esc(p.name)}</option>`).join('');
    if (prev && state.projects.some(p => p.id === prev)) sel.value = prev;
  }

  async function loadShell() {
    const user = await (window.Auth?.requireAuth ? window.Auth.requireAuth() : Promise.resolve(null));
    if (!user) return null;
    const [sb, nb] = await Promise.all([
      fetch('/fragments/sidebar/sidebar.html?v=23').then(r => r.text()),
      fetch('/fragments/navbar/navbar.html?v=18').then(r => r.text())
    ]);
    document.getElementById('sidebar-mount').innerHTML = sb;
    document.getElementById('navbar-mount').innerHTML = nb;
    if (window.Sidebar) window.Sidebar.init(user);
    if (window.Navbar) window.Navbar.init(user);
    return user;
  }

  async function loadProjects() {
    const res = await apiJson('/api/projects');
    if (!res.ok) return;
    const list = Array.isArray(res.data) ? res.data : (res.data.data || []);
    state.projects = list;
    populateProjectSelect('cl-project-select', 'No project');
    populateProjectSelect('cl-filter-project', 'All projects');
    populateProjectSelect('cl-create-project', 'No project');
    populateProjectSelect('cl-convert-project', 'No project');
  }

  async function loadTemplates() {
    const res = await apiJson('/api/checklists/templates');
    if (!res.ok) return;
    state.templates = res.data.data || [];
    const grid = document.getElementById('cl-tpl-grid');
    if (!grid) return;
    grid.innerHTML = state.templates.map(t => `
      <button type="button" class="cl-tpl-card" data-tpl="${esc(t.code)}">
        <div style="font-weight:800;font-size:0.9rem;">${esc(t.title)}</div>
        <div style="font-size:0.75rem;color:var(--dash-text-muted,#666);margin:0.25rem 0;">${esc(t.description)}</div>
        <span class="cl-badge">${esc(t.defaultRecurrence)} · ${(t.items || []).length} items</span>
      </button>
    `).join('');
    grid.querySelectorAll('[data-tpl]').forEach(btn => {
      btn.addEventListener('click', () => {
        closeModal('cl-templates-modal');
        createChecklistFromPayload({ templateCode: btn.getAttribute('data-tpl') });
      });
    });
  }

  async function loadList() {
    const params = new URLSearchParams();
    if (state.view === 'TRASH') params.set('trash', 'true');
    else if (state.view === 'PINNED') {
      params.set('pinned', 'true');
      params.set('status', 'ACTIVE');
    } else {
      params.set('status', state.view);
    }
    if (state.search.trim()) params.set('q', state.search.trim());
    if (state.recurrenceFilter) params.set('recurrence', state.recurrenceFilter);
    if (state.projectFilter) params.set('projectId', state.projectFilter);

    const res = await apiJson('/api/checklists?' + params.toString());
    if (!res.ok) {
      toast(firstErrorMessage(res.data, 'Failed to load checklists'));
      return;
    }
    state.checklists = res.data.data || [];
    renderList();
  }

  function renderList() {
    const el = document.getElementById('cl-list');
    if (!el) return;
    const prevScroll = el.scrollTop;
    if (!state.checklists.length) {
      el.innerHTML = `<div style="padding:1.5rem 0.75rem;text-align:center;font-size:0.8rem;color:var(--dash-text-muted,#666);">${
        state.view === 'TRASH'
          ? 'Trash is empty. Deleted checklists purge after 30 days.'
          : 'No matching checklists.'
      }</div>`;
      return;
    }
    el.innerHTML = state.checklists.map(c => {
      const active = state.active && state.active.id === c.id;
      return `
        <button type="button" class="cl-list-item${active ? ' active' : ''}" data-cl-id="${esc(c.id)}">
          <div class="cl-item-title">
            <span>${c.pinned ? '📌 ' : ''}${esc(c.title)}</span>
            <span class="cl-badge">${esc(c.recurrence)}</span>
          </div>
          <div class="cl-item-meta-sub">
            ${c.completedItems}/${c.totalItems} done${c.projectName ? ' · ' + esc(c.projectName) : ''}
          </div>
          <div class="cl-progress-track"><div class="cl-progress-fill" style="width:${Number(c.completionPercent || 0)}%;"></div></div>
        </button>
      `;
    }).join('');
    el.querySelectorAll('[data-cl-id]').forEach(btn => {
      btn.addEventListener('click', () => {
        const found = state.checklists.find(x => x.id === btn.getAttribute('data-cl-id'));
        if (found) {
          state.editingItemId = null;
          selectChecklist(found);
        }
      });
    });
    el.scrollTop = prevScroll;
  }

  function selectChecklist(c, opts = {}) {
    state.active = c;
    document.getElementById('cl-empty').style.display = 'none';
    document.getElementById('cl-detail-shell').style.display = 'flex';
    const isTrash = Boolean(c.deletedAt);
    const isRecurring = c.recurrence && c.recurrence !== 'NONE';

    const titleEl = document.getElementById('cl-title-input');
    if (document.activeElement !== titleEl) titleEl.value = c.title || '';

    const descEl = document.getElementById('cl-desc-input');
    if (document.activeElement !== descEl) descEl.value = c.description || '';

    document.getElementById('cl-recurrence-select').value = c.recurrence || 'NONE';
    document.getElementById('cl-project-select').value = c.projectId || '';
    document.getElementById('btn-cl-pin').textContent = c.pinned ? 'Unpin' : 'Pin';
    document.getElementById('btn-cl-archive').textContent = c.status === 'ARCHIVED' ? 'Unarchive' : 'Archive';

    ['cl-title-input', 'cl-desc-input', 'cl-recurrence-select', 'cl-project-select'].forEach(id => {
      document.getElementById(id).disabled = isTrash;
    });
    ['btn-cl-pin', 'btn-cl-duplicate', 'btn-cl-reset', 'btn-cl-archive', 'btn-cl-delete', 'cl-add-item-form'].forEach(id => {
      document.getElementById(id).style.display = isTrash ? 'none' : '';
    });
    // History button visible ONLY for recurring lists
    document.getElementById('btn-cl-history').style.display = isRecurring ? '' : 'none';
    document.getElementById('btn-cl-restore').style.display = isTrash ? '' : 'none';

    document.getElementById('cl-detail-progress').style.width = `${Number(c.completionPercent || 0)}%`;
    document.getElementById('cl-progress-label').textContent = `${c.completedItems} / ${c.totalItems} completed (${c.completionPercent}%)`;
    document.getElementById('cl-complete-banner').style.display = (!isTrash && c.allComplete && c.status === 'ACTIVE') ? 'flex' : 'none';

    renderItems(c, isTrash, opts);
    renderList();
  }

  function isItemOverdue(item, userToday) {
    if (typeof item.overdue === 'boolean') return item.overdue;
    if (item.done || !item.dueDate) return false;
    const today = userToday || new Date().toISOString().slice(0, 10);
    return item.dueDate < today;
  }

  function renderItems(c, isTrash, opts = {}) {
    const wrap = document.getElementById('cl-items-list');
    const prevScroll = wrap.scrollTop;
    const focusedAdd = opts.keepAddFocus || document.activeElement?.id === 'cl-new-item-input';
    const items = c.items || [];

    if (!items.length) {
      wrap.innerHTML = '<div style="font-size:0.84rem;color:var(--dash-text-muted,#666);padding:1rem 0;">No items yet. Add one below.</div>';
    } else {
      wrap.innerHTML = items.map((it, idx) => {
        const overdue = isItemOverdue(it, c.userToday);
        const isEditing = !isTrash && state.editingItemId === it.id;
        return `
          <div class="cl-item-row${it.done ? ' is-done' : ''}${overdue ? ' is-overdue' : ''}"
               draggable="${!isTrash && !isEditing}" data-item-id="${esc(it.id)}" data-idx="${idx}" tabindex="0">
            <div class="cl-item-main">
              ${isTrash ? '' : '<span class="cl-drag-handle" aria-hidden="true" title="Drag or use Alt+Up/Down">&#8942;&#8942;</span>'}
              <input type="checkbox" ${it.done ? 'checked' : ''} ${isTrash ? 'disabled' : ''}
                     data-toggle-item="${esc(it.id)}" aria-label="Mark ${esc(it.text)} as ${it.done ? 'incomplete' : 'complete'}">
              ${isEditing
                ? `<input type="text" class="cl-item-edit-input" maxlength="300" data-edit-input="${esc(it.id)}" value="${esc(it.text)}" aria-label="Edit checklist item text">`
                : `<span class="cl-item-text" data-start-edit="${esc(it.id)}" title="${isTrash ? '' : 'Click or double-click to edit'}">${esc(it.text)}</span>`}
            </div>
            <div class="cl-item-actions">
              ${overdue ? '<span class="cl-badge cl-badge--overdue">Overdue</span>' : ''}
              ${isTrash
                ? (it.dueDate ? `<span class="cl-badge">${esc(it.dueDate)}</span>` : '')
                : `<input type="date" class="cl-due-input" data-due-item="${esc(it.id)}" value="${esc(it.dueDate || '')}" aria-label="Due date for ${esc(it.text)}">`}
              ${it.convertedTaskId
                ? '<span class="cl-badge cl-badge--task">Task created</span>'
                : (!isTrash ? `<button type="button" class="cl-btn cl-btn--lime" data-convert-item="${esc(it.id)}">To Task</button>` : '')}
              ${isTrash ? '' : `<button type="button" class="cl-btn cl-btn--danger cl-btn--icon" data-del-item="${esc(it.id)}" aria-label="Delete ${esc(it.text)}">&times;</button>`}
            </div>
          </div>
        `;
      }).join('');
    }

    // Inline editing handlers
    wrap.querySelectorAll('[data-start-edit]').forEach(span => {
      if (isTrash) return;
      const start = () => {
        state.editingItemId = span.dataset.startEdit;
        renderItems(c, isTrash);
        const inp = wrap.querySelector(`[data-edit-input="${CSS.escape(state.editingItemId)}"]`);
        if (inp) {
          inp.focus();
          inp.setSelectionRange(inp.value.length, inp.value.length);
        }
      };
      span.addEventListener('click', start);
      span.addEventListener('dblclick', start);
    });

    wrap.querySelectorAll('[data-edit-input]').forEach(inp => {
      const itemId = inp.dataset.editInput;
      let settled = false;
      const cancel = () => {
        if (settled) return;
        settled = true;
        state.editingItemId = null;
        renderItems(c, isTrash);
      };
      const save = async () => {
        if (settled) return;
        const nextText = inp.value.trim();
        const orig = (c.items || []).find(x => x.id === itemId);
        if (!nextText) {
          toast('Item text cannot be empty');
          inp.focus();
          return;
        }
        settled = true;
        if (orig && orig.text === nextText) {
          state.editingItemId = null;
          renderItems(c, isTrash);
          return;
        }
        const res = await apiJson(`/api/checklists/${c.id}/items/${itemId}`, {
          method: 'PUT',
          body: JSON.stringify({ text: nextText })
        });
        state.editingItemId = null;
        if (res.ok) {
          await refreshActive(c.id);
        } else {
          toast(firstErrorMessage(res.data, 'Could not update item'));
          renderItems(c, isTrash);
        }
      };
      inp.addEventListener('keydown', (e) => {
        if (e.key === 'Enter') {
          e.preventDefault();
          save();
        } else if (e.key === 'Escape') {
          e.preventDefault();
          cancel();
        }
      });
      inp.addEventListener('blur', () => {
        setTimeout(() => { if (!settled) save(); }, 80);
      });
    });

    // Tick/untick
    wrap.querySelectorAll('[data-toggle-item]').forEach(cb => {
      cb.addEventListener('change', async () => {
        const res = await apiJson(`/api/checklists/${c.id}/items/${cb.dataset.toggleItem}`, {
          method: 'PUT',
          body: JSON.stringify({ done: cb.checked })
        });
        if (res.ok) await refreshActive(c.id);
        else toast(firstErrorMessage(res.data, 'Could not update item'));
      });
    });

    // Due date change
    wrap.querySelectorAll('[data-due-item]').forEach(inp => {
      inp.addEventListener('change', async () => {
        const val = inp.value;
        const res = await apiJson(`/api/checklists/${c.id}/items/${inp.dataset.dueItem}`, {
          method: 'PUT',
          body: JSON.stringify(val ? { dueDate: val } : { clearDueDate: true })
        });
        if (res.ok) await refreshActive(c.id);
        else toast(firstErrorMessage(res.data, 'Could not update due date'));
      });
    });

    // Open Convert-to-Task dialog
    wrap.querySelectorAll('[data-convert-item]').forEach(btn => {
      btn.addEventListener('click', () => {
        const item = (c.items || []).find(x => x.id === btn.dataset.convertItem);
        if (!item) return;
        state.convertTarget = { checklistId: c.id, item };
        document.getElementById('cl-convert-item-text').textContent = item.text || '';
        document.getElementById('cl-convert-project').value = c.projectId || '';
        document.getElementById('cl-convert-due').value = item.dueDate || '';
        document.getElementById('cl-convert-priority').value = 'MEDIUM';
        const err = document.getElementById('cl-convert-error');
        err.style.display = 'none';
        err.textContent = '';
        openModal('cl-convert-modal', 'cl-convert-priority');
      });
    });

    // Delete item
    wrap.querySelectorAll('[data-del-item]').forEach(btn => {
      btn.addEventListener('click', async () => {
        const res = await apiJson(`/api/checklists/${c.id}/items/${btn.dataset.delItem}`, { method: 'DELETE' });
        if (res.ok) await refreshActive(c.id);
        else toast(firstErrorMessage(res.data, 'Could not delete item'));
      });
    });

    // Drag-and-drop & Alt+Arrow reordering
    if (!isTrash) {
      wrap.querySelectorAll('.cl-item-row').forEach(row => {
        row.addEventListener('dragstart', () => { state.dragItemId = row.dataset.itemId; });
        row.addEventListener('dragover', (e) => { e.preventDefault(); });
        row.addEventListener('drop', async (e) => {
          e.preventDefault();
          const targetId = row.dataset.itemId;
          if (!state.dragItemId || state.dragItemId === targetId) return;
          const ids = (c.items || []).map(x => x.id);
          const from = ids.indexOf(state.dragItemId);
          const to = ids.indexOf(targetId);
          if (from < 0 || to < 0) return;
          ids.splice(from, 1);
          ids.splice(to, 0, state.dragItemId);
          await saveOrder(c.id, ids);
        });
        row.addEventListener('keydown', async (e) => {
          if (e.target && (e.target.tagName === 'INPUT' || e.target.tagName === 'TEXTAREA')) return;
          if (!e.altKey || (e.key !== 'ArrowUp' && e.key !== 'ArrowDown')) return;
          e.preventDefault();
          const ids = (c.items || []).map(x => x.id);
          const idx = ids.indexOf(row.dataset.itemId);
          const swap = e.key === 'ArrowUp' ? idx - 1 : idx + 1;
          if (swap < 0 || swap >= ids.length) return;
          [ids[idx], ids[swap]] = [ids[swap], ids[idx]];
          await saveOrder(c.id, ids);
        });
      });
    }

    wrap.scrollTop = prevScroll;
    if (focusedAdd) {
      const addInput = document.getElementById('cl-new-item-input');
      if (addInput && !isTrash) addInput.focus();
    }
  }

  async function saveOrder(checklistId, itemIds) {
    const res = await apiJson(`/api/checklists/${checklistId}/items/reorder`, {
      method: 'PUT',
      body: JSON.stringify({ itemIds })
    });
    if (res.ok && res.data.data) {
      state.active = res.data.data;
      selectChecklist(state.active);
    } else {
      toast(firstErrorMessage(res.data, 'Could not reorder items'));
    }
  }

  async function refreshActive(id, opts = {}) {
    const res = await apiJson(`/api/checklists/${encodeURIComponent(id)}`);
    if (res.ok && res.data.data) {
      state.active = res.data.data;
      await loadList();
      selectChecklist(state.active, opts);
    }
  }

  function openCreateModal(presetProjectId) {
    document.getElementById('cl-create-title').value = '';
    document.getElementById('cl-create-desc').value = '';
    document.getElementById('cl-create-recurrence').value = 'NONE';
    document.getElementById('cl-create-project').value = presetProjectId || '';
    const err = document.getElementById('cl-create-error');
    err.style.display = 'none';
    err.textContent = '';
    openModal('cl-create-modal', 'cl-create-title');
  }

  async function createChecklistFromPayload(payload) {
    const res = await apiJson('/api/checklists', {
      method: 'POST',
      body: JSON.stringify(payload)
    });
    if (!res.ok) {
      toast(firstErrorMessage(res.data, 'Could not create checklist'));
      return res;
    }
    state.view = 'ACTIVE';
    document.querySelectorAll('[data-cl-view]').forEach(b => {
      const active = b.dataset.clView === 'ACTIVE';
      b.classList.toggle('active', active);
      b.setAttribute('aria-selected', String(active));
    });
    await loadList();
    selectChecklist(res.data.data, { keepAddFocus: true });
    return res;
  }

  function bindEvents() {
    document.getElementById('btn-new-checklist').addEventListener('click', () => openCreateModal());
    document.getElementById('btn-empty-new').addEventListener('click', () => openCreateModal());
    document.getElementById('btn-close-create').addEventListener('click', () => closeModal('cl-create-modal'));
    document.getElementById('btn-cancel-create').addEventListener('click', () => closeModal('cl-create-modal'));
    document.getElementById('btn-close-convert').addEventListener('click', () => closeModal('cl-convert-modal'));
    document.getElementById('btn-cancel-convert').addEventListener('click', () => closeModal('cl-convert-modal'));
    document.getElementById('btn-open-templates').addEventListener('click', () => openModal('cl-templates-modal'));
    document.getElementById('btn-empty-templates').addEventListener('click', () => openModal('cl-templates-modal'));
    document.getElementById('btn-close-templates').addEventListener('click', () => closeModal('cl-templates-modal'));
    document.getElementById('btn-close-history').addEventListener('click', () => closeModal('cl-history-modal'));

    // Close modals with Escape
    document.addEventListener('keydown', (e) => {
      if (e.key !== 'Escape') return;
      ['cl-create-modal', 'cl-convert-modal', 'cl-templates-modal', 'cl-history-modal'].forEach(closeModal);
    });

    // Create checklist form
    document.getElementById('cl-create-form').addEventListener('submit', async (e) => {
      e.preventDefault();
      const title = document.getElementById('cl-create-title').value.trim();
      const err = document.getElementById('cl-create-error');
      err.style.display = 'none';
      if (!title) {
        err.textContent = 'Checklist title is required.';
        err.style.display = 'block';
        document.getElementById('cl-create-title').focus();
        return;
      }
      const desc = document.getElementById('cl-create-desc').value;
      const rec = document.getElementById('cl-create-recurrence').value;
      const proj = document.getElementById('cl-create-project').value || null;
      const res = await createChecklistFromPayload({
        title,
        description: desc ? desc : null,
        recurrence: rec,
        projectId: proj
      });
      if (res.ok) {
        closeModal('cl-create-modal');
      } else {
        err.textContent = firstErrorMessage(res.data, 'Could not create checklist.');
        err.style.display = 'block';
      }
    });

    // Convert item to task form
    document.getElementById('cl-convert-form').addEventListener('submit', async (e) => {
      e.preventDefault();
      if (!state.convertTarget) return;
      const err = document.getElementById('cl-convert-error');
      err.style.display = 'none';
      const payload = {
        projectId: document.getElementById('cl-convert-project').value || null,
        dueDate: document.getElementById('cl-convert-due').value || null,
        priority: document.getElementById('cl-convert-priority').value || 'MEDIUM'
      };
      const res = await apiJson(
        `/api/checklists/${state.convertTarget.checklistId}/items/${state.convertTarget.item.id}/convert-to-task`,
        { method: 'POST', body: JSON.stringify(payload) }
      );
      if (res.ok) {
        const cid = state.convertTarget.checklistId;
        state.convertTarget = null;
        closeModal('cl-convert-modal');
        toast('Converted item to task.');
        await refreshActive(cid);
      } else {
        err.textContent = firstErrorMessage(res.data, 'Could not convert item to task.');
        err.style.display = 'block';
      }
    });

    // Status tabs
    document.querySelectorAll('[data-cl-view]').forEach(btn => {
      btn.addEventListener('click', () => {
        state.view = btn.dataset.clView;
        document.querySelectorAll('[data-cl-view]').forEach(b => {
          const active = b === btn;
          b.classList.toggle('active', active);
          b.setAttribute('aria-selected', String(active));
        });
        loadList();
      });
    });

    // Search + recurrence + project filters
    document.getElementById('cl-search-input').addEventListener('input', (e) => {
      state.search = e.target.value;
      clearTimeout(state.searchTimer);
      state.searchTimer = setTimeout(() => loadList(), 180);
    });
    document.getElementById('cl-filter-recurrence').addEventListener('change', (e) => {
      state.recurrenceFilter = e.target.value;
      loadList();
    });
    document.getElementById('cl-filter-project').addEventListener('change', (e) => {
      state.projectFilter = e.target.value;
      loadList();
    });

    // Add item (keeps focus in add input after Enter)
    document.getElementById('cl-add-item-form').addEventListener('submit', async (e) => {
      e.preventDefault();
      if (!state.active) return;
      const input = document.getElementById('cl-new-item-input');
      const text = input.value.trim();
      if (!text) return;
      const res = await apiJson(`/api/checklists/${state.active.id}/items`, {
        method: 'POST',
        body: JSON.stringify({ text })
      });
      if (res.ok) {
        input.value = '';
        await refreshActive(state.active.id, { keepAddFocus: true });
        input.focus();
      } else {
        toast(firstErrorMessage(res.data, 'Could not add item'));
        input.focus();
      }
    });

    const saveMeta = async (payload) => {
      if (!state.active) return;
      const res = await apiJson(`/api/checklists/${state.active.id}`, {
        method: 'PUT',
        body: JSON.stringify(payload)
      });
      if (res.ok && res.data.data) {
        state.active = res.data.data;
        await loadList();
        selectChecklist(state.active);
      } else {
        toast(firstErrorMessage(res.data, 'Update failed'));
      }
    };

    document.getElementById('cl-title-input').addEventListener('change', (e) => saveMeta({ title: e.target.value }));
    document.getElementById('cl-desc-input').addEventListener('change', (e) => saveMeta({ description: e.target.value }));
    document.getElementById('cl-recurrence-select').addEventListener('change', (e) => saveMeta({ recurrence: e.target.value }));
    document.getElementById('cl-project-select').addEventListener('change', (e) => saveMeta({
      projectId: e.target.value || null,
      clearProject: !e.target.value
    }));
    document.getElementById('btn-cl-pin').addEventListener('click', () => state.active && saveMeta({ pinned: !state.active.pinned }));
    document.getElementById('btn-cl-archive').addEventListener('click', () => state.active && saveMeta({
      status: state.active.status === 'ARCHIVED' ? 'ACTIVE' : 'ARCHIVED'
    }));
    document.getElementById('btn-banner-archive').addEventListener('click', () => state.active && saveMeta({ status: 'ARCHIVED' }));

    document.getElementById('btn-cl-duplicate').addEventListener('click', async () => {
      if (!state.active) return;
      const res = await apiJson(`/api/checklists/${state.active.id}/duplicate`, { method: 'POST' });
      if (res.ok) {
        await loadList();
        selectChecklist(res.data.data);
        toast('Checklist duplicated.');
      } else {
        toast(firstErrorMessage(res.data, 'Could not duplicate checklist'));
      }
    });

    document.getElementById('btn-cl-reset').addEventListener('click', async () => {
      if (!state.active) return;
      const res = await apiJson(`/api/checklists/${state.active.id}/reset`, { method: 'POST' });
      if (res.ok) {
        state.active = res.data.data;
        await loadList();
        selectChecklist(state.active);
        toast('Checklist reset.');
      } else {
        toast(firstErrorMessage(res.data, 'Could not reset checklist'));
      }
    });

    document.getElementById('btn-cl-history').addEventListener('click', async () => {
      if (!state.active) return;
      const res = await apiJson(`/api/checklists/${state.active.id}/history`);
      const list = (res.ok && res.data.data) ? res.data.data : [];
      document.getElementById('cl-history-list').innerHTML = list.length
        ? list.map(r => `<div class="cl-history-row"><span><strong>${esc(r.runDate)}</strong></span><span>${r.completedItems}/${r.totalItems} (${r.completionPercent}%)</span></div>`).join('')
        : '<div style="font-size:0.84rem;color:var(--dash-text-muted,#666);">No run history yet.</div>';
      openModal('cl-history-modal');
    });

    document.getElementById('btn-cl-delete').addEventListener('click', async () => {
      if (!state.active) return;
      const res = await apiJson(`/api/checklists/${state.active.id}`, { method: 'DELETE' });
      if (res.ok) {
        state.active = null;
        document.getElementById('cl-detail-shell').style.display = 'none';
        document.getElementById('cl-empty').style.display = 'flex';
        toast('Moved to trash (purged after 30 days).');
        await loadList();
      }
    });

    document.getElementById('btn-cl-restore').addEventListener('click', async () => {
      if (!state.active) return;
      const res = await apiJson(`/api/checklists/${state.active.id}/restore`, { method: 'POST' });
      if (res.ok) {
        state.view = 'ACTIVE';
        document.querySelectorAll('[data-cl-view]').forEach(b => {
          const active = b.dataset.clView === 'ACTIVE';
          b.classList.toggle('active', active);
          b.setAttribute('aria-selected', String(active));
        });
        await loadList();
        selectChecklist(res.data.data);
        toast('Checklist restored.');
      }
    });
  }

  async function init() {
    const user = await loadShell();
    if (!user) return;
    bindEvents();
    await Promise.all([loadProjects(), loadTemplates(), loadList()]);

    const params = new URLSearchParams(window.location.search);
    const idParam = params.get('id');
    const newProjParam = params.get('newForProject');
    if (newProjParam) openCreateModal(newProjParam);
    else if (params.get('new') === '1') openCreateModal();
    else if (idParam) {
      const res = await apiJson(`/api/checklists/${encodeURIComponent(idParam)}`);
      if (res.ok && res.data.data) selectChecklist(res.data.data);
    }
  }

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', init);
  else init();
})();
