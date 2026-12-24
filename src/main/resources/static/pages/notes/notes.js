(function () {
  'use strict';

  const state = {
    view: 'active', // active | pinned | archived | trash
    notes: [],
    tags: [],
    projects: [],
    activeNote: null,
    dirty: false,
    saveTimer: null,
    conflictLatest: null
  };

  const DRAFT_PREFIX = 'brick-note-draft-';

  function esc(str) {
    return window.SafeMarkdown ? window.SafeMarkdown.escapeHtml(str) : String(str ?? '');
  }

  function csrfHeaders(extra = {}) {
    return window.Api ? window.Api.csrfHeaders(extra) : { ...extra };
  }

  function toast(msg) {
    const el = document.getElementById('notes-toast');
    if (!el) return;
    el.textContent = msg;
    el.style.display = 'block';
    clearTimeout(toast._t);
    toast._t = setTimeout(() => { el.style.display = 'none'; }, 2800);
  }

  function setSaveBadge(status) {
    const badge = document.getElementById('notes-save-badge');
    if (!badge) return;
    badge.className = 'notes-save-badge';
    if (status === 'saving') {
      badge.textContent = 'Saving...';
      badge.classList.add('is-saving');
      badge.onclick = null;
    } else if (status === 'failed') {
      badge.textContent = 'Failed — Retry';
      badge.classList.add('is-failed');
      badge.onclick = () => saveActiveNote(true);
    } else {
      badge.textContent = 'Saved';
      badge.onclick = null;
    }
  }

  function parseTags(raw) {
    return String(raw || '')
      .split(',')
      .map(t => t.trim().toLowerCase())
      .filter(Boolean)
      .filter((t, i, arr) => arr.indexOf(t) === i)
      .slice(0, 10);
  }

  function saveDraftLocally(noteId, payload) {
    try { localStorage.setItem(DRAFT_PREFIX + noteId, JSON.stringify(payload)); } catch (_) {}
  }

  function clearDraftLocally(noteId) {
    try { localStorage.removeItem(DRAFT_PREFIX + noteId); } catch (_) {}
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

  async function loadProjectsAndTags() {
    const [projRes, tagRes] = await Promise.all([
      apiJson('/api/projects'),
      apiJson('/api/notes/tags')
    ]);
    if (projRes.ok) {
      const list = Array.isArray(projRes.data) ? projRes.data : (projRes.data.data || []);
      state.projects = list;
      const sel = document.getElementById('note-project-select');
      if (sel) {
        const cur = sel.value;
        sel.innerHTML = '<option value="">No project</option>' +
          list.map(p => `<option value="${esc(p.id)}">${esc(p.name)}</option>`).join('');
        if (cur) sel.value = cur;
      }
    }
    if (tagRes.ok) {
      const tags = tagRes.data.data || [];
      state.tags = tags;
      const filterSel = document.getElementById('notes-tag-filter');
      if (filterSel) {
        const cur = filterSel.value;
        filterSel.innerHTML = '<option value="">All tags</option>' +
          tags.map(t => `<option value="${esc(t)}">#${esc(t)}</option>`).join('');
        if (cur) filterSel.value = cur;
      }
    }
  }

  async function loadNotes() {
    const q = document.getElementById('notes-search-input')?.value.trim() || '';
    const tag = document.getElementById('notes-tag-filter')?.value || '';
    const params = new URLSearchParams();
    if (q) params.set('q', q);
    if (tag) params.set('tag', tag);
    if (state.view === 'trash') params.set('trash', 'true');
    if (state.view === 'pinned') { params.set('pinned', 'true'); params.set('archived', 'false'); }
    if (state.view === 'archived') params.set('archived', 'true');
    if (state.view === 'active') params.set('archived', 'false');

    const res = await apiJson('/api/notes?' + params.toString());
    if (!res.ok) {
      toast(res.data.message || 'Failed to load notes');
      return;
    }
    state.notes = res.data.data || [];
    renderList();
  }

  function renderList() {
    const listEl = document.getElementById('notes-list');
    if (!listEl) return;
    if (!state.notes.length) {
      listEl.innerHTML = `<div style="padding:1.5rem 0.75rem;text-align:center;font-size:0.8rem;color:var(--dash-text-muted,#666);">${state.view === 'trash' ? 'Trash is empty. Deleted notes stay here for 30 days.' : 'No notes match this filter.'}</div>`;
      return;
    }
    listEl.innerHTML = state.notes.map(n => {
      const active = state.activeNote && state.activeNote.id === n.id;
      const colorCls = n.color ? ` note-list-item--${esc(n.color)}` : '';
      const snippet = (n.bodyMarkdown || '').replace(/\s+/g, ' ').trim().slice(0, 80) || 'Empty note';
      const tags = (n.tags || []).slice(0, 3).map(t => `<span class="note-tag-chip">#${esc(t)}</span>`).join('');
      return `
        <button type="button" class="note-list-item${colorCls}${active ? ' active' : ''}" data-note-id="${esc(n.id)}">
          <div class="note-item-title-row">
            <span class="note-item-title">${n.pinned ? '📌 ' : ''}${esc(n.title)}</span>
          </div>
          <div class="note-item-snippet">${esc(snippet)}</div>
          <div class="note-item-meta">
            ${n.projectName ? `<span>${esc(n.projectName)}</span>` : ''}
            ${tags}
          </div>
        </button>
      `;
    }).join('');

    listEl.querySelectorAll('[data-note-id]').forEach(btn => {
      btn.addEventListener('click', () => {
        const id = btn.getAttribute('data-note-id');
        const found = state.notes.find(n => n.id === id);
        if (found) selectNote(found);
      });
    });
  }

  function renderPreview() {
    const body = document.getElementById('note-body-input')?.value || '';
    const preview = document.getElementById('note-preview');
    if (preview && window.SafeMarkdown) {
      preview.innerHTML = window.SafeMarkdown.render(body);
    }
  }

  function selectNote(note) {
    state.activeNote = note;
    state.dirty = false;
    clearTimeout(state.saveTimer);
    document.getElementById('notes-empty-state').style.display = 'none';
    const shell = document.getElementById('notes-editor-shell');
    shell.style.display = 'flex';

    const titleEl = document.getElementById('note-title-input');
    const bodyEl = document.getElementById('note-body-input');
    const tagsEl = document.getElementById('note-tags-input');
    const projEl = document.getElementById('note-project-select');
    const colorEl = document.getElementById('note-color-select');
    const isTrash = Boolean(note.deletedAt);

    titleEl.value = note.title || '';
    bodyEl.value = note.bodyMarkdown || '';
    tagsEl.value = (note.tags || []).join(', ');
    projEl.value = note.projectId || '';
    colorEl.value = note.color || '';

    [titleEl, bodyEl, tagsEl, projEl, colorEl].forEach(el => { el.disabled = isTrash; });
    document.getElementById('btn-note-pin').style.display = isTrash ? 'none' : '';
    document.getElementById('btn-note-pin').textContent = note.pinned ? 'Unpin' : 'Pin';
    document.getElementById('btn-note-archive').style.display = isTrash ? 'none' : '';
    document.getElementById('btn-note-archive').textContent = note.archived ? 'Unarchive' : 'Archive';
    document.getElementById('btn-note-convert-task').style.display = isTrash ? 'none' : '';
    document.getElementById('btn-note-delete').style.display = isTrash ? 'none' : '';
    document.getElementById('btn-note-restore').style.display = isTrash ? '' : 'none';

    setSaveBadge('saved');
    renderPreview();
    renderList();

    // Check for unsaved local draft from previous failure
    if (!isTrash) {
      try {
        const draftRaw = localStorage.getItem(DRAFT_PREFIX + note.id);
        if (draftRaw) {
          const draft = JSON.parse(draftRaw);
          if (draft && typeof draft.bodyMarkdown === 'string') {
            bodyEl.value = draft.bodyMarkdown;
            if (draft.title) titleEl.value = draft.title;
            renderPreview();
            setSaveBadge('failed');
            toast('Recovered unsaved draft. Click Failed — Retry to save.');
          }
        }
      } catch (_) {}
    }
  }

  function scheduleAutosave() {
    if (!state.activeNote || state.activeNote.deletedAt) return;
    state.dirty = true;
    setSaveBadge('saving');
    clearTimeout(state.saveTimer);
    state.saveTimer = setTimeout(() => saveActiveNote(false), 800);
  }

  async function saveActiveNote(forceLatestVersion) {
    if (!state.activeNote || state.activeNote.deletedAt) return;
    const noteId = state.activeNote.id;
    const projectVal = document.getElementById('note-project-select').value;
    const payload = {
      title: document.getElementById('note-title-input').value,
      bodyMarkdown: document.getElementById('note-body-input').value,
      tags: parseTags(document.getElementById('note-tags-input').value),
      color: document.getElementById('note-color-select').value || '',
      projectId: projectVal || null,
      clearProject: !projectVal,
      expectedVersion: forceLatestVersion && state.conflictLatest ? state.conflictLatest.version : state.activeNote.version
    };

    const res = await apiJson(`/api/notes/${encodeURIComponent(noteId)}`, {
      method: 'PUT',
      body: JSON.stringify(payload)
    });

    if (res.status === 409 && res.data && res.data.latest) {
      state.conflictLatest = res.data.latest;
      document.getElementById('notes-conflict-modal').classList.add('open');
      setSaveBadge('failed');
      return;
    }

    if (!res.ok) {
      saveDraftLocally(noteId, payload);
      setSaveBadge('failed');
      toast(res.data.message || 'Save failed — draft kept locally');
      return;
    }

    clearDraftLocally(noteId);
    state.activeNote = res.data.data;
    state.conflictLatest = null;
    state.dirty = false;
    setSaveBadge('saved');
    await Promise.all([loadNotes(), loadProjectsAndTags()]);
  }

  async function createNote(projectIdOverride) {
    const res = await apiJson('/api/notes', {
      method: 'POST',
      body: JSON.stringify({
        title: '',
        bodyMarkdown: '',
        projectId: projectIdOverride || null
      })
    });
    if (!res.ok) {
      toast(res.data.message || 'Could not create note');
      return;
    }
    state.view = 'active';
    document.querySelectorAll('[data-notes-view]').forEach(b => b.classList.toggle('active', b.dataset.notesView === 'active'));
    await loadNotes();
    selectNote(res.data.data);
    document.getElementById('note-title-input')?.focus();
  }

  async function convertSelectedLineToTask() {
    if (!state.activeNote) return;
    const ta = document.getElementById('note-body-input');
    const start = ta.selectionStart || 0;
    const end = ta.selectionEnd || 0;
    let line = ta.value.slice(start, end).trim();
    if (!line) {
      const before = ta.value.lastIndexOf('\n', start - 1) + 1;
      const afterIdx = ta.value.indexOf('\n', start);
      line = ta.value.slice(before, afterIdx === -1 ? ta.value.length : afterIdx).trim();
    }
    if (!line) {
      toast('Select a line or place cursor on a line first.');
      return;
    }
    const res = await apiJson(`/api/notes/${encodeURIComponent(state.activeNote.id)}/convert-to-task`, {
      method: 'POST',
      body: JSON.stringify({
        line,
        projectId: state.activeNote.projectId || null
      })
    });
    if (!res.ok) {
      toast(res.data.message || 'Could not convert line to task');
      return;
    }
    toast('Task created from note line.');
  }

  function bindEvents() {
    document.getElementById('btn-new-note').addEventListener('click', () => createNote());
    document.getElementById('btn-empty-new-note').addEventListener('click', () => createNote());

    document.querySelectorAll('[data-notes-view]').forEach(btn => {
      btn.addEventListener('click', () => {
        state.view = btn.dataset.notesView;
        document.querySelectorAll('[data-notes-view]').forEach(b => b.classList.toggle('active', b === btn));
        loadNotes();
      });
    });

    let searchTimer = null;
    document.getElementById('notes-search-input').addEventListener('input', () => {
      clearTimeout(searchTimer);
      searchTimer = setTimeout(loadNotes, 250);
    });
    document.getElementById('notes-tag-filter').addEventListener('change', loadNotes);

    ['note-title-input', 'note-tags-input', 'note-project-select', 'note-color-select'].forEach(id => {
      document.getElementById(id).addEventListener('input', scheduleAutosave);
      document.getElementById(id).addEventListener('change', scheduleAutosave);
    });
    document.getElementById('note-body-input').addEventListener('input', () => {
      renderPreview();
      scheduleAutosave();
    });

    document.getElementById('btn-note-pin').addEventListener('click', async () => {
      if (!state.activeNote) return;
      const res = await apiJson(`/api/notes/${encodeURIComponent(state.activeNote.id)}`, {
        method: 'PUT',
        body: JSON.stringify({ pinned: !state.activeNote.pinned, expectedVersion: state.activeNote.version })
      });
      if (res.ok) { state.activeNote = res.data.data; selectNote(state.activeNote); await loadNotes(); }
    });

    document.getElementById('btn-note-archive').addEventListener('click', async () => {
      if (!state.activeNote) return;
      const res = await apiJson(`/api/notes/${encodeURIComponent(state.activeNote.id)}`, {
        method: 'PUT',
        body: JSON.stringify({ archived: !state.activeNote.archived, expectedVersion: state.activeNote.version })
      });
      if (res.ok) { state.activeNote = res.data.data; selectNote(state.activeNote); await loadNotes(); }
    });

    document.getElementById('btn-note-delete').addEventListener('click', async () => {
      if (!state.activeNote) return;
      const res = await apiJson(`/api/notes/${encodeURIComponent(state.activeNote.id)}`, { method: 'DELETE' });
      if (res.ok) {
        clearDraftLocally(state.activeNote.id);
        state.activeNote = null;
        state.dirty = false;
        document.getElementById('notes-editor-shell').style.display = 'none';
        document.getElementById('notes-empty-state').style.display = 'flex';
        toast('Moved to trash (purged after 30 days).');
        await loadNotes();
      }
    });

    document.getElementById('btn-note-restore').addEventListener('click', async () => {
      if (!state.activeNote) return;
      const res = await apiJson(`/api/notes/${encodeURIComponent(state.activeNote.id)}/restore`, { method: 'POST' });
      if (res.ok) {
        state.view = 'active';
        document.querySelectorAll('[data-notes-view]').forEach(b => b.classList.toggle('active', b.dataset.notesView === 'active'));
        await loadNotes();
        selectNote(res.data.data);
        toast('Note restored.');
      }
    });

    document.getElementById('btn-note-convert-task').addEventListener('click', convertSelectedLineToTask);

    document.getElementById('btn-conflict-load-latest').addEventListener('click', () => {
      document.getElementById('notes-conflict-modal').classList.remove('open');
      if (state.conflictLatest) {
        clearDraftLocally(state.conflictLatest.id);
        selectNote(state.conflictLatest);
        state.conflictLatest = null;
      }
    });
    document.getElementById('btn-conflict-overwrite').addEventListener('click', async () => {
      document.getElementById('notes-conflict-modal').classList.remove('open');
      await saveActiveNote(true);
    });

    window.addEventListener('beforeunload', (e) => {
      if (state.dirty) {
        e.preventDefault();
        e.returnValue = '';
      }
    });
  }

  async function init() {
    const user = await loadShell();
    if (!user) return;
    bindEvents();
    await Promise.all([loadProjectsAndTags(), loadNotes()]);

    const params = new URLSearchParams(window.location.search);
    const idParam = params.get('id');
    const newProjParam = params.get('newForProject');
    const newParam = params.get('new');
    if (newProjParam) {
      await createNote(newProjParam);
    } else if (newParam === '1') {
      await createNote();
    } else if (idParam) {
      const res = await apiJson(`/api/notes/${encodeURIComponent(idParam)}`);
      if (res.ok && res.data.data) {
        selectNote(res.data.data);
      }
    }
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', init);
  } else {
    init();
  }
})();
