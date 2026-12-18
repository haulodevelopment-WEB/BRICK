/**
 * Brick — Project Documents Tab Controller (project-documents.js)
 * Path: pages/project/project-documents/project-documents.js
 *
 * Responsibilities:
 * 1. Mounts and renders the 3-region Documents workspace (Library, Viewer, Linked Task).
 * 2. Fetches live data from /api/projects/{id}/documents with resilient fallback.
 * 3. Document selection, real-time search filtering, and category pill filtering.
 * 4. Rich text inline toolbar formatting simulations and text highlights.
 * 5. Create Linked Task panel: editable description, assignee, due date, submission, and linking.
 * 6. Decision register cards with linked task badges navigating to Tasks tab.
 * 7. Next Steps checklist interactive completion toggles.
 */

(function (window) {
  'use strict';

  function escapeHtml(str) { return window.BrickUtils ? window.BrickUtils.esc(str) : String(str ?? ''); }

  // Baseline empty state data
  const emptyDocumentsData = {
    id: '',
    breadcrumb: 'PROJECTS',
    title: 'Project Documents',
    owner: 'Team',
    dueDate: '',
    status: 'Active',
    library: {
      title: 'PROJECT LIBRARY',
      categories: ['All', 'Notes', 'Plans', 'Design', 'Other'],
      activeCategory: 'All',
      documents: []
    },
    activeDocument: null,
    collaborators: [],
    linkedTasks: [],
    recordedDecisions: [],
    nextSteps: []
  };

  const State = {
    projectId: '',
    data: emptyDocumentsData,
    selectedDocId: null,
    activeCategory: 'All',
    searchQuery: '',
    isLibraryCollapsed: false,
    recordAsDecision: false
  };

  /**
   * Main ProjectDocuments Controller Object
   */
  const ProjectDocuments = {
    container: null,
    projectId: '',

    /**
     * Mounts the Project Documents component into target DOM container
     */
    async mount(container, projectId, options = {}) {
      if (!container) return;
      this.container = container;
      this.projectId = projectId || '';
      State.projectId = this.projectId;

      // 1. Load HTML fragment if not already injected
      if (!container.querySelector('#documents-workspace-split')) {
        try {
          const res = await fetch(`/pages/projects/project-tabs/project-documents/project-documents.html?v=${Date.now()}`, {
            credentials: 'same-origin'
          });
          if (res.ok) {
            container.innerHTML = await res.text();
          } else {
            container.innerHTML = '<div style="padding:1.25rem;color:#991B1B;background:#FEF2F2;border:1px solid #FECACA;border-radius:12px;">Unable to load project documents view. Please refresh the page.</div>';
            return;
          }
        } catch (err) {
          console.warn('Error loading project-documents.html fragment:', err);
          container.innerHTML = '<div style="padding:1.25rem;color:#991B1B;background:#FEF2F2;border:1px solid #FECACA;border-radius:12px;">Unable to load project documents view. Please refresh the page.</div>';
          return;
        }
      }

      // 2. Fetch live data from /api/projects/{id}/documents or fallback
      let data = emptyDocumentsData;
      if (this.projectId) {
        try {
          const res = await fetch(`/api/projects/${encodeURIComponent(this.projectId)}/documents`);
          if (res.ok) {
            const apiData = await res.json();
            if (apiData) {
              data = apiData;
            }
          }
        } catch (netErr) {
          console.warn(`Could not fetch /api/projects/${this.projectId}/documents:`, netErr);
        }
      }

      State.data = data;
      const editDeadlineBtn = document.getElementById('btn-edit-deadline-inline');
      const hasEditDeadline = Boolean(editDeadlineBtn && editDeadlineBtn.style.display !== 'none' && !editDeadlineBtn.hidden);
      const canCreate = data.canCreateDocument !== undefined
        ? Boolean(data.canCreateDocument)
        : (Boolean(options.canEdit) || hasEditDeadline);
      State.canEdit = canCreate;
      ['btn-add-doc-quick', 'btn-new-document-bottom', 'btn-add-doc-image', 'btn-add-doc-url'].forEach(btnId => {
        const el = document.getElementById(btnId);
        if (el) el.style.display = canCreate ? '' : 'none';
      });
      if (options.selectedDocId) {
        State.selectedDocId = options.selectedDocId;
      }

      // 3. Bind UI interactions and events
      this.bindLibraryEvents();
      this.bindToolbarEvents();
      this.bindLinkedTaskEvents();
      this.bindDecisionsEvents();
      this.bindNextStepsEvents();

      // 4. Initial Render
      this.renderLibrary();
      this.renderActiveDocument();
    },

    /**
     * Renders or filters document items in the library list
     */
    renderLibrary() {
      const listEl = document.getElementById('docs-library-list');
      if (!listEl) return;

      const docs = State.data.library?.documents || [];
      const q = State.searchQuery.toLowerCase().trim();
      const cat = State.activeCategory;

      const filtered = docs.filter(doc => {
        const matchesCat = (cat === 'All') || (doc.categoryKey === cat) || (doc.category === cat);
        const matchesQuery = !q ||
          doc.title.toLowerCase().includes(q) ||
          doc.category.toLowerCase().includes(q) ||
          doc.updatedAt.toLowerCase().includes(q);
        return matchesCat && matchesQuery;
      });

      if (filtered.length === 0) {
        listEl.innerHTML = `
          <div style="padding: 1.5rem 0.5rem; text-align: center; color: var(--dash-text-muted); font-size: 0.78125rem;">
            ${State.searchQuery ? `No documents found matching "${escapeHtml(State.searchQuery)}"` : 'No documents in this project library'}
          </div>
        `;
        return;
      }

      listEl.innerHTML = filtered.map(doc => {
        const isSel = doc.id === State.selectedDocId;
        return `
          <li class="doc-library-item ${isSel ? 'selected' : ''}" data-id="${escapeHtml(doc.id)}" data-cat="${escapeHtml(doc.categoryKey || 'Notes')}">
            <div class="doc-item-icon-wrap">
              <svg class="doc-item-svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
                <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"></path>
                <polyline points="14 2 14 8 20 8"></polyline>
                <line x1="16" y1="13" x2="8" y2="13"></line>
                <line x1="16" y1="17" x2="8" y2="17"></line>
              </svg>
            </div>
            <div class="doc-item-body">
              <span class="doc-item-name">${escapeHtml(doc.title)}</span>
              <span class="doc-item-details">${escapeHtml(doc.category)} <span class="meta-dot">·</span> ${escapeHtml(doc.updatedAt)}</span>
            </div>
            <button class="doc-item-more-btn" title="Options" aria-label="Options for ${escapeHtml(doc.title)}" onclick="event.stopPropagation();">•••</button>
          </li>
        `;
      }).join('');

      // Bind selection clicks
      listEl.querySelectorAll('.doc-library-item').forEach(item => {
        item.addEventListener('click', (e) => {
          e.preventDefault();
          const docId = item.getAttribute('data-id');
          if (docId) {
            this.selectDocument(docId);
          }
        });
      });
    },

    /**
     * Selects a document and renders it into the viewer
     */
    async selectDocument(docId) {
      State.selectedDocId = docId;

      const listEl = document.getElementById('docs-library-list');
      if (listEl) {
        listEl.querySelectorAll('.doc-library-item').forEach(el => {
          el.classList.toggle('selected', el.getAttribute('data-id') === docId);
        });
      }

      if (this.projectId && docId) {
        try {
          const res = await fetch(`/api/projects/${encodeURIComponent(this.projectId)}/documents/${encodeURIComponent(docId)}`, {
            credentials: 'same-origin'
          });
          if (res.ok) {
            const detail = await res.json();
            State.data.activeDocument = detail;
            this.renderActiveDocument(detail);
            return;
          }
        } catch (_) {}
      }

      const docs = State.data.library?.documents || [];
      const targetDoc = docs.find(d => d.id === docId);
      if (targetDoc) {
        this.renderActiveDocument(targetDoc);
      }
    },

    /**
     * Renders the active document inside the Document Viewer card
     */
    renderActiveDocument(doc) {
      const activeDoc = doc || State.data.activeDocument;

      const numEl = document.getElementById('doc-viewer-number');
      const titleEl = document.getElementById('doc-viewer-title');
      const metaCatEl = document.getElementById('doc-meta-category');
      const metaDateEl = document.getElementById('doc-meta-date');
      const metaTeamEl = document.getElementById('doc-meta-team');
      const savedTextEl = document.getElementById('doc-saved-text');
      const p1El = document.getElementById('doc-p1');
      const highlightEl = document.getElementById('doc-selected-highlight');
      const taskDescEl = document.getElementById('linked-task-description');

      if (!activeDoc) {
        if (numEl) numEl.textContent = 'DOCUMENT / —';
        if (titleEl) titleEl.textContent = 'No document selected';
        if (metaCatEl) metaCatEl.textContent = 'Library';
        if (metaDateEl) metaDateEl.textContent = '—';
        if (metaTeamEl) metaTeamEl.textContent = '—';
        if (savedTextEl) savedTextEl.textContent = '';
        if (p1El) p1El.textContent = 'Select or create a document from the project library to view project needs, related images, URLs, and comments.';
        if (highlightEl) highlightEl.textContent = '';
        if (taskDescEl) taskDescEl.value = '';
        this.exitInlineEditMode();
        const editBtn = document.getElementById('btn-edit-doc-inline');
        if (editBtn) {
          editBtn.style.display = State.canEdit ? '' : 'none';
          editBtn.onclick = () => document.getElementById('btn-new-document-bottom')?.click();
        }
        this.renderDocumentResources([]);
        this.renderDocumentComments([]);
        this.renderDocumentHistory([]);
        return;
      }

      if (numEl) numEl.textContent = activeDoc.docNumber || 'DOCUMENT / 001';
      if (titleEl) titleEl.textContent = activeDoc.title || 'Untitled Document';
      if (metaCatEl) metaCatEl.textContent = activeDoc.category || 'General';
      if (metaDateEl) metaDateEl.textContent = activeDoc.date || '';
      if (metaTeamEl) metaTeamEl.textContent = activeDoc.team || 'Team';
      if (savedTextEl) savedTextEl.textContent = activeDoc.savedStatus || '';

      const bodyText = activeDoc.discussionParagraph1 ?? activeDoc.p1 ?? activeDoc.content ?? '';
      if (p1El) p1El.textContent = bodyText || 'No description added yet.';
      if (highlightEl && activeDoc.highlighted) {
        highlightEl.textContent = activeDoc.highlighted;
      }

      // Prefill task description textarea if currently matching or user hasn't heavily customized it
      if (taskDescEl && activeDoc.highlighted) {
        taskDescEl.value = activeDoc.highlighted;
      }

      this.exitInlineEditMode();
      const editBtn = document.getElementById('btn-edit-doc-inline');
      const canEditDoc = activeDoc.canEditDocument !== undefined ? Boolean(activeDoc.canEditDocument) : Boolean(State.canEdit);
      activeDoc.canEditDocument = canEditDoc;
      if (editBtn) {
        editBtn.style.display = canEditDoc ? '' : 'none';
        editBtn.onclick = () => this.enterInlineEditMode(activeDoc);
      }

      this.renderDocumentResources(activeDoc.resources || []);
      this.renderDocumentComments(activeDoc.comments || []);
      this.renderDocumentHistory(activeDoc.history || []);
    },

    enterInlineEditMode(doc) {
      if (!doc || !doc.canEditDocument) return;
      const titleEl = document.getElementById('doc-viewer-title');
      const titleInput = document.getElementById('doc-edit-title-input');
      const catEl = document.getElementById('doc-meta-category');
      const catSel = document.getElementById('doc-edit-cat-select');
      const p1El = document.getElementById('doc-p1');
      const contentTa = document.getElementById('doc-edit-content-textarea');
      const actionsEl = document.getElementById('doc-inline-edit-actions');
      const editBtn = document.getElementById('btn-edit-doc-inline');
      const topSaveBtn = document.getElementById('btn-save-inline-top');
      const topCancelBtn = document.getElementById('btn-cancel-inline-top');

      if (editBtn) editBtn.style.display = 'none';
      if (topSaveBtn) {
        topSaveBtn.textContent = 'Save';
        topSaveBtn.style.display = '';
      }
      if (topCancelBtn) topCancelBtn.style.display = '';

      if (titleEl) titleEl.style.display = 'none';
      if (titleInput) {
        titleInput.value = doc.title || '';
        titleInput.style.display = '';
      }
      if (catEl) catEl.style.display = 'none';
      if (catSel) {
        catSel.value = doc.categoryKey || doc.category || 'Needs';
        catSel.style.display = '';
      }
      if (p1El) p1El.style.display = 'none';
      if (contentTa) {
        contentTa.value = doc.discussionParagraph1 ?? doc.p1 ?? doc.content ?? '';
        contentTa.style.display = '';
      }
      if (actionsEl) actionsEl.style.display = 'flex';

      const cancelBtn = document.getElementById('btn-cancel-inline-edit');
      const saveBtn = document.getElementById('btn-save-inline-edit');
      if (cancelBtn) cancelBtn.onclick = () => this.exitInlineEditMode();
      if (topCancelBtn) topCancelBtn.onclick = () => this.exitInlineEditMode();
      if (topSaveBtn && saveBtn) topSaveBtn.onclick = () => saveBtn.click();
      if (saveBtn) {
        saveBtn.onclick = async () => {
          const docId = State.selectedDocId || doc.id;
          if (!docId) return;
          const nextTitle = titleInput ? titleInput.value.trim() : doc.title;
          const nextCat = catSel ? catSel.value : doc.category;
          const nextContent = contentTa ? contentTa.value : '';
          if (!nextTitle) {
            alert('Document title cannot be empty.');
            return;
          }
          saveBtn.disabled = true;
          try {
            const res = await fetch(`/api/projects/${encodeURIComponent(this.projectId)}/documents/${encodeURIComponent(docId)}`, {
              method: 'PUT',
              credentials: 'same-origin',
              headers: window.Api?.csrfHeaders ? window.Api.csrfHeaders({ 'Content-Type': 'application/json' }) : { 'Content-Type': 'application/json' },
              body: JSON.stringify({
                title: nextTitle,
                category: nextCat,
                content: nextContent
              })
            });
            if (!res.ok) {
              const err = await res.json().catch(() => ({}));
              throw new Error(err.message || 'Could not update document');
            }
            const updatedItem = await res.json();
            const libDocs = State.data.library?.documents || [];
            const idx = libDocs.findIndex(d => d.id === docId);
            if (idx >= 0) {
              libDocs[idx] = { ...libDocs[idx], ...updatedItem };
              this.renderLibrary();
            }
            this.exitInlineEditMode();
            await this.selectDocument(docId);
            this.showToast('Document updated and edit history recorded.');
          } catch (err) {
            alert(err.message || 'Could not update document');
          } finally {
            saveBtn.disabled = false;
          }
        };
      }
    },

    exitInlineEditMode() {
      const titleEl = document.getElementById('doc-viewer-title');
      const titleInput = document.getElementById('doc-edit-title-input');
      const catEl = document.getElementById('doc-meta-category');
      const catSel = document.getElementById('doc-edit-cat-select');
      const p1El = document.getElementById('doc-p1');
      const contentTa = document.getElementById('doc-edit-content-textarea');
      const actionsEl = document.getElementById('doc-inline-edit-actions');
      const editBtn = document.getElementById('btn-edit-doc-inline');
      const topSaveBtn = document.getElementById('btn-save-inline-top');
      const topCancelBtn = document.getElementById('btn-cancel-inline-top');
      if (titleEl) titleEl.style.display = '';
      if (titleInput) titleInput.style.display = 'none';
      if (catEl) catEl.style.display = '';
      if (catSel) catSel.style.display = 'none';
      if (p1El) p1El.style.display = '';
      if (contentTa) contentTa.style.display = 'none';
      if (actionsEl) actionsEl.style.display = 'none';
      if (topSaveBtn) topSaveBtn.style.display = 'none';
      if (topCancelBtn) topCancelBtn.style.display = 'none';
      if (editBtn && (State.canEdit || State.data?.activeDocument?.canEditDocument)) {
        editBtn.style.display = '';
      }
    },

    renderDocumentHistory(history) {
      const listEl = document.getElementById('doc-history-list');
      const panel = document.getElementById('doc-history-panel');
      const btn = document.getElementById('btn-version-history');
      const closeBtn = document.getElementById('btn-close-history');

      if (btn && panel) {
        btn.onclick = () => {
          panel.style.display = panel.style.display === 'none' ? '' : 'none';
        };
      }
      if (closeBtn && panel) {
        closeBtn.onclick = () => { panel.style.display = 'none'; };
      }
      if (!listEl) return;

      if (!history || !history.length) {
        listEl.innerHTML = '<div style="font-size:0.78rem;color:#6E685F;">No edit history recorded yet.</div>';
        return;
      }
      listEl.innerHTML = history.map(h => `
        <div class="doc-history-item">
          <div class="doc-history-meta">
            <span><strong>${escapeHtml(h.editorName)}</strong> · ${escapeHtml(h.action)} (${escapeHtml(h.changedFields || '')})</span>
            <span>${escapeHtml(h.editedAt ? new Date(h.editedAt).toLocaleString() : '')}</span>
          </div>
          <div class="doc-history-diff">
            ${h.previousTitle && h.newTitle && h.previousTitle !== h.newTitle ? `<div>Title: "${escapeHtml(h.previousTitle)}" &rarr; "${escapeHtml(h.newTitle)}"</div>` : ''}
            ${h.previousCategory && h.newCategory && h.previousCategory !== h.newCategory ? `<div>Category: ${escapeHtml(h.previousCategory)} &rarr; ${escapeHtml(h.newCategory)}</div>` : ''}
            ${h.previousContent !== h.newContent && h.action === 'EDITED' ? `<div>Content updated</div>` : ''}
            ${h.action === 'CREATED' ? `<div>Initial version created: "${escapeHtml(h.newTitle || '')}"</div>` : ''}
          </div>
        </div>
      `).join('');
    },

    renderDocumentResources(resources) {
      const imgEl = document.getElementById('doc-images-gallery');
      const urlEl = document.getElementById('doc-urls-list');
      const images = (resources || []).filter(r => r.resourceType === 'IMAGE');
      const urls = (resources || []).filter(r => r.resourceType === 'URL');

      if (imgEl) {
        imgEl.innerHTML = images.length
          ? images.map(img => `
              <div class="doc-image-card">
                <a href="${escapeHtml(img.url)}" target="_blank" rel="noopener noreferrer">
                  <img src="${escapeHtml(img.url)}" alt="${escapeHtml(img.label)}" class="doc-image-thumb">
                </a>
                <div class="doc-image-meta">
                  <span class="doc-image-label" title="${escapeHtml(img.label)}">${escapeHtml(img.label)}</span>
                  ${img.canDelete ? `<button type="button" class="doc-mini-action-btn" data-del-res="${escapeHtml(img.id)}">Remove</button>` : ''}
                </div>
              </div>
            `).join('')
          : '<p style="margin:0; font-size:0.8rem; color:var(--dash-text-muted);">No images attached yet.</p>';
      }

      if (urlEl) {
        urlEl.innerHTML = urls.length
          ? urls.map(u => `
              <div class="doc-url-row">
                <div>
                  <a href="${escapeHtml(u.url)}" target="_blank" rel="noopener noreferrer" class="doc-url-link">${escapeHtml(u.label)}</a>
                  <div style="font-size:0.72rem;color:#6E685F;">${escapeHtml(u.url)} · Added by ${escapeHtml(u.addedByName || 'Member')}</div>
                </div>
                ${u.canDelete ? `<button type="button" class="doc-mini-action-btn" data-del-res="${escapeHtml(u.id)}">Remove</button>` : ''}
              </div>
            `).join('')
          : '<p style="margin:0; font-size:0.8rem; color:var(--dash-text-muted);">No reference URLs attached yet.</p>';
      }

      document.querySelectorAll('[data-del-res]').forEach(btn => {
        btn.onclick = async () => {
          const docId = State.selectedDocId || State.data.activeDocument?.id;
          const resId = btn.getAttribute('data-del-res');
          if (!docId || !resId) return;
          const headers = window.Api?.csrfHeaders ? window.Api.csrfHeaders() : {};
          const res = await fetch(`/api/projects/${encodeURIComponent(this.projectId)}/documents/${encodeURIComponent(docId)}/resources/${encodeURIComponent(resId)}`, {
            method: 'DELETE',
            credentials: 'same-origin',
            headers
          });
          if (res.ok) {
            this.selectDocument(docId);
            this.showToast('Resource removed.');
          }
        };
      });
    },

    renderDocumentComments(comments) {
      const listEl = document.getElementById('doc-comments-list');
      if (!listEl) return;
      if (!comments || !comments.length) {
        listEl.innerHTML = '<p style="margin:0; font-size:0.8rem; color:var(--dash-text-muted);">No comments yet.</p>';
        return;
      }
      listEl.innerHTML = comments.map(c => `
        <div class="doc-comment-item ${c.parentCommentId ? 'doc-comment-item--reply' : ''}">
          <div class="doc-comment-head">
            <span><span class="doc-comment-author">${escapeHtml(c.authorName)}</span> · ${escapeHtml(c.createdAt ? new Date(c.createdAt).toLocaleString() : '')}</span>
            <div style="display:flex;gap:0.35rem;">
              <button type="button" class="doc-mini-action-btn" data-reply-comment="${escapeHtml(c.id)}" data-reply-author="${escapeHtml(c.authorName)}">Reply</button>
              ${c.canDelete ? `<button type="button" class="doc-mini-action-btn" data-del-comment="${escapeHtml(c.id)}">Delete</button>` : ''}
            </div>
          </div>
          <p class="doc-comment-body">${escapeHtml(c.body)}</p>
        </div>
      `).join('');

      listEl.querySelectorAll('[data-reply-comment]').forEach(btn => {
        btn.onclick = () => {
          State.replyParentId = btn.getAttribute('data-reply-comment');
          const ind = document.getElementById('doc-reply-indicator');
          if (ind) {
            ind.style.display = '';
            ind.innerHTML = `Replying to ${escapeHtml(btn.getAttribute('data-reply-author') || 'comment')} <button type="button" class="doc-mini-action-btn" id="btn-cancel-reply" style="margin-left:0.35rem;">Cancel</button>`;
            ind.querySelector('#btn-cancel-reply').onclick = () => {
              State.replyParentId = null;
              ind.style.display = 'none';
            };
          }
          document.getElementById('doc-comment-input')?.focus();
        };
      });

      listEl.querySelectorAll('[data-del-comment]').forEach(btn => {
        btn.onclick = async () => {
          const docId = State.selectedDocId || State.data.activeDocument?.id;
          const commentId = btn.getAttribute('data-del-comment');
          if (!docId || !commentId) return;
          const headers = window.Api?.csrfHeaders ? window.Api.csrfHeaders() : {};
          const res = await fetch(`/api/projects/${encodeURIComponent(this.projectId)}/documents/${encodeURIComponent(docId)}/comments/${encodeURIComponent(commentId)}`, {
            method: 'DELETE',
            credentials: 'same-origin',
            headers
          });
          if (res.ok) {
            this.selectDocument(docId);
            this.showToast('Comment deleted.');
          }
        };
      });
    },

    /**
     * Binds Library Search, Collapse, Categories, and Quick Add
     */
    bindLibraryEvents() {
      // 1. Search Input Filter
      const searchInput = document.getElementById('docs-search-input');
      if (searchInput) {
        searchInput.addEventListener('input', (e) => {
          State.searchQuery = e.target.value;
          this.renderLibrary();
        });
      }

      // 2. Quick Add & Bottom New Document Button
      const quickAddBtn = document.getElementById('btn-add-doc-quick');
      const bottomNewDocBtn = document.getElementById('btn-new-document-bottom');

      const ensureDocModal = (id) => {
        let m = document.getElementById(id);
        if (!m) {
          m = document.createElement('div');
          m.id = id;
          m.className = 'doc-modal-backdrop';
          document.body.appendChild(m);
        }
        return m;
      };

      const handleNewDoc = () => {
        const numEl = document.getElementById('doc-viewer-number');
        const titleEl = document.getElementById('doc-viewer-title');
        const titleInput = document.getElementById('doc-edit-title-input');
        const catEl = document.getElementById('doc-meta-category');
        const catSel = document.getElementById('doc-edit-cat-select');
        const p1El = document.getElementById('doc-p1');
        const contentTa = document.getElementById('doc-edit-content-textarea');
        const actionsEl = document.getElementById('doc-inline-edit-actions');
        const editBtn = document.getElementById('btn-edit-doc-inline');
        const topSaveBtn = document.getElementById('btn-save-inline-top');
        const topCancelBtn = document.getElementById('btn-cancel-inline-top');

        if (numEl) numEl.textContent = 'DOCUMENT / NEW';
        if (editBtn) editBtn.style.display = 'none';
        if (topSaveBtn) {
          topSaveBtn.textContent = 'Save';
          topSaveBtn.style.display = '';
        }
        if (topCancelBtn) topCancelBtn.style.display = '';
        if (titleEl) titleEl.style.display = 'none';
        if (titleInput) {
          titleInput.value = '';
          titleInput.placeholder = 'Enter project need or document title...';
          titleInput.style.display = '';
          titleInput.focus();
        }
        if (catEl) catEl.style.display = 'none';
        if (catSel) {
          catSel.value = 'Needs';
          catSel.style.display = '';
        }
        if (p1El) p1El.style.display = 'none';
        if (contentTa) {
          contentTa.value = '';
          contentTa.placeholder = 'Describe the project need, acceptance criteria, or notes...';
          contentTa.style.display = '';
        }
        if (actionsEl) actionsEl.style.display = 'flex';

        const cancelBtn = document.getElementById('btn-cancel-inline-edit');
        const saveBtn = document.getElementById('btn-save-inline-edit');
        if (saveBtn) saveBtn.textContent = 'Create Document';

        if (cancelBtn) {
          cancelBtn.onclick = () => {
            if (saveBtn) saveBtn.textContent = 'Save Changes';
            this.exitInlineEditMode();
            this.renderActiveDocument(State.data.activeDocument || null);
          };
        }
        if (topCancelBtn && cancelBtn) topCancelBtn.onclick = () => cancelBtn.click();
        if (topSaveBtn && saveBtn) topSaveBtn.onclick = () => saveBtn.click();

        if (saveBtn) {
          saveBtn.onclick = async () => {
            const title = titleInput ? titleInput.value.trim() : '';
            const category = catSel ? catSel.value : 'Needs';
            const content = contentTa ? contentTa.value.trim() : '';
            if (!title) {
              alert('Document title is required.');
              titleInput?.focus();
              return;
            }
            saveBtn.disabled = true;
            try {
              const res = await fetch('/api/projects/documents', {
                method: 'POST',
                credentials: 'same-origin',
                headers: window.Api?.csrfHeaders ? window.Api.csrfHeaders({ 'Content-Type': 'application/json' }) : { 'Content-Type': 'application/json' },
                body: JSON.stringify({
                  projectId: this.projectId,
                  title,
                  category,
                  content
                })
              });
              if (!res.ok) {
                const err = await res.json().catch(() => ({}));
                throw new Error(err.message || 'Could not create document');
              }
              const created = await res.json();
              if (!State.data.library) State.data.library = { documents: [] };
              State.data.library.documents.unshift(created);
              if (saveBtn) saveBtn.textContent = 'Save Changes';
              this.exitInlineEditMode();
              this.renderLibrary();
              await this.selectDocument(created.id);
              this.showToast('Document created and saved.');
            } catch (err) {
              alert(err.message || 'Could not create document');
            } finally {
              saveBtn.disabled = false;
            }
          };
        }
      };

      const addImageBtn = document.getElementById('btn-add-doc-image');
      if (addImageBtn) {
        addImageBtn.onclick = () => {
          const docId = State.selectedDocId || State.data.activeDocument?.id;
          if (!docId) return this.showToast('Select or create a document first.');
          const modal = ensureDocModal('doc-img-modal');
          modal.innerHTML = `
            <div class="doc-modal-card">
              <div class="doc-section-header-row" style="margin-bottom:0.85rem;">
                <strong style="font-size:1rem;">Add Related Image</strong>
                <button type="button" class="doc-mini-action-btn" id="doc-im-close">&times;</button>
              </div>
              <form id="doc-im-form" style="display:flex;flex-direction:column;gap:0.75rem;">
                <label style="font-size:0.78rem;font-weight:600;">Label
                  <input id="doc-im-label" class="doc-comment-textarea" maxlength="160" placeholder="e.g. Wireframe Screenshot">
                </label>
                <label style="font-size:0.78rem;font-weight:600;">Upload Image File (PNG/JPG/WEBP/GIF, max 5MB)
                  <input id="doc-im-file" type="file" accept="image/png,image/jpeg,image/webp,image/gif" class="doc-comment-textarea">
                </label>
                <label style="font-size:0.78rem;font-weight:600;">Or Image URL (https://...)
                  <input id="doc-im-url" class="doc-comment-textarea" placeholder="https://...">
                </label>
                <div style="display:flex;justify-content:flex-end;gap:0.45rem;">
                  <button type="button" class="doc-mini-action-btn" id="doc-im-cancel">Cancel</button>
                  <button type="submit" class="doc-mini-action-btn doc-mini-action-btn--dark">Attach Image</button>
                </div>
              </form>
            </div>
          `;
          const close = () => modal.classList.remove('open');
          modal.querySelector('#doc-im-close').onclick = close;
          modal.querySelector('#doc-im-cancel').onclick = close;
          modal.querySelector('#doc-im-form').onsubmit = async (e) => {
            e.preventDefault();
            const file = modal.querySelector('#doc-im-file').files?.[0];
            const url = modal.querySelector('#doc-im-url').value.trim();
            const label = modal.querySelector('#doc-im-label').value.trim();
            let res;
            if (file) {
              const fd = new FormData();
              fd.append('file', file);
              if (label) fd.append('label', label);
              const headers = window.Api?.csrfHeaders ? window.Api.csrfHeaders() : {};
              res = await fetch(`/api/projects/${encodeURIComponent(this.projectId)}/documents/${encodeURIComponent(docId)}/resources/upload`, {
                method: 'POST', credentials: 'same-origin', headers, body: fd
              });
            } else {
              res = await fetch(`/api/projects/${encodeURIComponent(this.projectId)}/documents/${encodeURIComponent(docId)}/resources`, {
                method: 'POST',
                credentials: 'same-origin',
                headers: window.Api?.csrfHeaders ? window.Api.csrfHeaders({ 'Content-Type': 'application/json' }) : { 'Content-Type': 'application/json' },
                body: JSON.stringify({ resourceType: 'IMAGE', label: label || 'Image', url })
              });
            }
            if (res.ok) {
              close();
              this.selectDocument(docId);
              this.showToast('Image attached.');
            } else {
              const err = await res.json().catch(() => ({}));
              alert(err.message || 'Could not attach image.');
            }
          };
          modal.classList.add('open');
        };
      }

      const addUrlBtn = document.getElementById('btn-add-doc-url');
      if (addUrlBtn) {
        addUrlBtn.onclick = () => {
          const docId = State.selectedDocId || State.data.activeDocument?.id;
          if (!docId) return this.showToast('Select or create a document first.');
          const modal = ensureDocModal('doc-url-modal');
          modal.innerHTML = `
            <div class="doc-modal-card">
              <div class="doc-section-header-row" style="margin-bottom:0.85rem;">
                <strong style="font-size:1rem;">Add Reference URL</strong>
                <button type="button" class="doc-mini-action-btn" id="doc-um-close">&times;</button>
              </div>
              <form id="doc-um-form" style="display:flex;flex-direction:column;gap:0.75rem;">
                <label style="font-size:0.78rem;font-weight:600;">Label *
                  <input id="doc-um-label" class="doc-comment-textarea" required maxlength="160" placeholder="e.g. Figma Design Spec">
                </label>
                <label style="font-size:0.78rem;font-weight:600;">URL (https://...) *
                  <input id="doc-um-url" class="doc-comment-textarea" required placeholder="https://...">
                </label>
                <div style="display:flex;justify-content:flex-end;gap:0.45rem;">
                  <button type="button" class="doc-mini-action-btn" id="doc-um-cancel">Cancel</button>
                  <button type="submit" class="doc-mini-action-btn doc-mini-action-btn--dark">Add URL</button>
                </div>
              </form>
            </div>
          `;
          const close = () => modal.classList.remove('open');
          modal.querySelector('#doc-um-close').onclick = close;
          modal.querySelector('#doc-um-cancel').onclick = close;
          modal.querySelector('#doc-um-form').onsubmit = async (e) => {
            e.preventDefault();
            const res = await fetch(`/api/projects/${encodeURIComponent(this.projectId)}/documents/${encodeURIComponent(docId)}/resources`, {
              method: 'POST',
              credentials: 'same-origin',
              headers: window.Api?.csrfHeaders ? window.Api.csrfHeaders({ 'Content-Type': 'application/json' }) : { 'Content-Type': 'application/json' },
              body: JSON.stringify({
                resourceType: 'URL',
                label: modal.querySelector('#doc-um-label').value.trim(),
                url: modal.querySelector('#doc-um-url').value.trim()
              })
            });
            if (res.ok) {
              close();
              this.selectDocument(docId);
              this.showToast('Reference URL added.');
            } else {
              const err = await res.json().catch(() => ({}));
              alert(err.message || 'Could not add URL.');
            }
          };
          modal.classList.add('open');
        };
      }

      const commentForm = document.getElementById('doc-comment-form');
      if (commentForm) {
        commentForm.onsubmit = async (e) => {
          e.preventDefault();
          const docId = State.selectedDocId || State.data.activeDocument?.id;
          if (!docId) return this.showToast('Select or create a document first.');
          const input = document.getElementById('doc-comment-input');
          const body = input?.value.trim();
          if (!body) return;
          const res = await fetch(`/api/projects/${encodeURIComponent(this.projectId)}/documents/${encodeURIComponent(docId)}/comments`, {
            method: 'POST',
            credentials: 'same-origin',
            headers: window.Api?.csrfHeaders ? window.Api.csrfHeaders({ 'Content-Type': 'application/json' }) : { 'Content-Type': 'application/json' },
            body: JSON.stringify({
              parentCommentId: State.replyParentId || null,
              body
            })
          });
          if (res.ok) {
            if (input) input.value = '';
            State.replyParentId = null;
            const ind = document.getElementById('doc-reply-indicator');
            if (ind) ind.style.display = 'none';
            this.selectDocument(docId);
            this.showToast('Comment posted.');
          } else {
            const err = await res.json().catch(() => ({}));
            alert(err.message || 'Could not post comment.');
          }
        };
      }

      if (quickAddBtn) quickAddBtn.onclick = handleNewDoc;
      if (bottomNewDocBtn) bottomNewDocBtn.onclick = handleNewDoc;

      // 3. Category Filter Pills
      const catPills = document.querySelectorAll('.doc-cat-pill');
      catPills.forEach(pill => {
        pill.addEventListener('click', () => {
          catPills.forEach(p => {
            p.classList.remove('active');
            p.setAttribute('aria-selected', 'false');
          });
          pill.classList.add('active');
          pill.setAttribute('aria-selected', 'true');
          State.activeCategory = pill.getAttribute('data-category') || 'All';
          this.renderLibrary();
        });
      });

      // 4. Collapse Library Panel
      const collapseBtn = document.getElementById('btn-library-collapse');
      const splitWorkspace = document.getElementById('documents-workspace-split');
      if (collapseBtn && splitWorkspace) {
        collapseBtn.addEventListener('click', () => {
          State.isLibraryCollapsed = !State.isLibraryCollapsed;
          splitWorkspace.classList.toggle('library-collapsed', State.isLibraryCollapsed);
          collapseBtn.textContent = State.isLibraryCollapsed ? '»' : '«';
          collapseBtn.title = State.isLibraryCollapsed ? 'Expand Library' : 'Collapse Library';
        });
      }

      // 5. Share Button & Version History
      const shareBtn = document.getElementById('btn-share-doc');
      if (shareBtn) {
        shareBtn.addEventListener('click', () => {
          if (navigator.clipboard) {
            navigator.clipboard.writeText(window.location.href);
            this.showToast('Document link copied to clipboard!');
          } else {
            this.showToast('Share link: ' + window.location.href);
          }
        });
      }

      const addCollabBtn = document.getElementById('btn-add-collaborator');
      if (addCollabBtn) {
        addCollabBtn.title = 'New document';
        addCollabBtn.setAttribute('aria-label', 'New document');
        addCollabBtn.onclick = () => {
          if (State.canEdit) {
            document.getElementById('btn-new-document-bottom')?.click();
          }
        };
      }
    },

    /**
     * Binds Inline Formatting Toolbar Actions - Only visible when text is selected
     */
    bindToolbarEvents() {
      const toolbar = document.getElementById('doc-inline-toolbar');
      const textCol = document.querySelector('.doc-discussion-text-col');
      const highlightSpan = document.getElementById('doc-selected-highlight');
      const taskDescEl = document.getElementById('linked-task-description');

      if (!toolbar) return;

      // Prevent mousedown on toolbar from losing text selection
      toolbar.addEventListener('mousedown', (e) => {
        e.preventDefault();
      });

      // Function to check and update toolbar positioning based on active text selection
      const updateSelectionToolbar = () => {
        const selection = window.getSelection();
        if (!selection || selection.isCollapsed || !selection.rangeCount) {
          toolbar.classList.remove('visible');
          if (highlightSpan) highlightSpan.classList.remove('is-selected');
          return;
        }

        const selectedText = selection.toString().trim();
        if (!selectedText) {
          toolbar.classList.remove('visible');
          if (highlightSpan) highlightSpan.classList.remove('is-selected');
          return;
        }

        const range = selection.getRangeAt(0);
        if (!textCol || (!textCol.contains(range.commonAncestorContainer) && !textCol.contains(range.startContainer))) {
          toolbar.classList.remove('visible');
          if (highlightSpan) highlightSpan.classList.remove('is-selected');
          return;
        }

        const rangeRect = range.getBoundingClientRect();
        const colRect = textCol.getBoundingClientRect();

        // Calculate position relative to .doc-discussion-text-col
        const topOffset = rangeRect.bottom - colRect.top + 8;
        const toolbarWidth = toolbar.offsetWidth || 230;
        const centerPos = (rangeRect.left + rangeRect.right) / 2 - colRect.left - (toolbarWidth / 2);
        const leftOffset = Math.max(8, Math.min(colRect.width - toolbarWidth - 8, centerPos));

        toolbar.style.top = `${topOffset}px`;
        toolbar.style.left = `${leftOffset}px`;
        toolbar.classList.add('visible');

        // Add soft glow highlight to the sentence when selected
        if (highlightSpan && (highlightSpan.contains(range.commonAncestorContainer) || highlightSpan.contains(range.startContainer) || (range.intersectsNode && range.intersectsNode(highlightSpan)))) {
          highlightSpan.classList.add('is-selected');
        } else if (highlightSpan) {
          highlightSpan.classList.remove('is-selected');
        }

        // Prefill task description textarea with the selected text
        if (taskDescEl) {
          taskDescEl.value = selectedText;
        }
      };

      // Listen for selection changes inside textCol and document
      document.addEventListener('selectionchange', () => {
        requestAnimationFrame(updateSelectionToolbar);
      });

      if (textCol) {
        textCol.addEventListener('mouseup', updateSelectionToolbar);
        textCol.addEventListener('keyup', updateSelectionToolbar);
      }

      // Clicking on the sentence selects it and displays the glowing highlight & toolbar
      if (highlightSpan) {
        highlightSpan.addEventListener('click', (e) => {
          e.stopPropagation();
          const selection = window.getSelection();
          const range = document.createRange();
          range.selectNodeContents(highlightSpan);
          selection.removeAllRanges();
          selection.addRange(range);
          highlightSpan.classList.add('is-selected');
          updateSelectionToolbar();
        });
      }

      // Hide toolbar and remove glow when clicking outside
      document.addEventListener('mousedown', (e) => {
        if (!toolbar.contains(e.target) && (!textCol || !textCol.contains(e.target))) {
          toolbar.classList.remove('visible');
          if (highlightSpan) highlightSpan.classList.remove('is-selected');
        }
      });

      // Toolbar Buttons Actions
      const boldBtn = document.getElementById('toolbar-bold');
      if (boldBtn) {
        boldBtn.addEventListener('click', () => {
          document.execCommand('bold', false, null);
          const isBold = document.queryCommandState('bold');
          boldBtn.style.backgroundColor = isBold ? '#EEE2CF' : 'transparent';
        });
      }

      const italicBtn = document.getElementById('toolbar-italic');
      if (italicBtn) {
        italicBtn.addEventListener('click', () => {
          document.execCommand('italic', false, null);
          const isItalic = document.queryCommandState('italic');
          italicBtn.style.backgroundColor = isItalic ? '#EEE2CF' : 'transparent';
        });
      }

      const linkBtn = document.getElementById('toolbar-link');
      if (linkBtn) {
        linkBtn.addEventListener('click', () => {
          const url = prompt('Enter link URL (e.g. https://brick.app):', 'https://brick.app');
          if (url) {
            document.execCommand('createLink', false, url);
            this.showToast(`Hyperlink attached: ${url}`);
          }
        });
      }

      const commentBtn = document.getElementById('toolbar-comment');
      if (commentBtn) {
        commentBtn.addEventListener('click', () => {
          const comment = prompt('Add comment on selection:', 'Let us simplify the mobile menu in Figma first.');
          if (comment) {
            this.showToast(`Comment added: "${comment}"`);
          }
        });
      }

      const bulletBtn = document.getElementById('toolbar-bullet-list');
      if (bulletBtn) {
        bulletBtn.addEventListener('click', () => {
          document.execCommand('insertUnorderedList', false, null);
          this.showToast('Converted selection to bulleted list.');
        });
      }

      const numBtn = document.getElementById('toolbar-number-list');
      if (numBtn) {
        numBtn.addEventListener('click', () => {
          document.execCommand('insertOrderedList', false, null);
          this.showToast('Converted selection to numbered list.');
        });
      }
    },

    /**
     * Binds Create Linked Task Panel and submission
     */
    bindLinkedTaskEvents() {
      // 1. Assignee Selector
      const assigneeBtn = document.getElementById('linked-assignee-select');
      const assigneeName = document.getElementById('linked-assignee-name');
      const currentUserName = (window.Auth && window.Auth.currentUser && window.Auth.currentUser.fullName) || 'Current User';
      const currentUserInit = currentUserName.split(/\s+/).map(w => w[0]).join('').slice(0, 2).toUpperCase() || 'ME';
      const assignees = [
        { name: 'Unassigned', initials: '--', color: '' },
        { name: currentUserName, initials: currentUserInit, color: 'avatar-pk' }
      ];
      let currentAssigneeIdx = 0;

      if (assigneeBtn) {
        assigneeBtn.addEventListener('click', () => {
          currentAssigneeIdx = (currentAssigneeIdx + 1) % assignees.length;
          const a = assignees[currentAssigneeIdx];
          if (assigneeName) assigneeName.textContent = a.name;
          const avatarPill = assigneeBtn.querySelector('.linked-avatar-pill');
          if (avatarPill) {
            avatarPill.textContent = a.initials;
            avatarPill.className = `linked-avatar-pill ${a.color}`;
          }
        });
      }

      // 2. Due Date Selector
      const dueDateBtn = document.getElementById('linked-duedate-select');
      const dueDateStr = document.getElementById('linked-due-date-str');
      const dates = ['28 Oct 2026', '30 Oct 2026', '05 Nov 2026', '15 Nov 2026'];
      let currentDateIdx = 0;

      if (dueDateBtn) {
        dueDateBtn.addEventListener('click', () => {
          currentDateIdx = (currentDateIdx + 1) % dates.length;
          if (dueDateStr) dueDateStr.textContent = dates[currentDateIdx];
        });
      }

      // 3. Create Task Primary Button
      const submitBtn = document.getElementById('btn-submit-create-task');
      const descInput = document.getElementById('linked-task-description');

      if (submitBtn) {
        submitBtn.addEventListener('click', async (e) => {
          e.preventDefault();
          const desc = descInput ? descInput.value.trim() : '';
          if (!desc) {
            alert('Please enter a task description.');
            return;
          }

          submitBtn.disabled = true;
          const originalText = submitBtn.innerHTML;
          submitBtn.innerHTML = '<span>Creating task...</span>';

          try {
            const taskRes = await fetch('/api/tasks', {
              method: 'POST',
              credentials: 'same-origin',
              headers: window.Api?.csrfHeaders ? window.Api.csrfHeaders({ 'Content-Type': 'application/json' }) : { 'Content-Type': 'application/json' },
              body: JSON.stringify({
                projectId: this.projectId,
                title: desc,
                column: 'NOW',
                priority: 'MEDIUM'
              })
            });
            if (!taskRes.ok) {
              const err = await taskRes.json().catch(() => ({}));
              throw new Error(err.message || 'Could not create task');
            }
            const createdTask = await taskRes.json();
            this.showToast(`Task "${createdTask.title || desc}" created and linked!`);

            if (State.recordAsDecision && this.projectId) {
              const decRes = await fetch(`/api/projects/${encodeURIComponent(this.projectId)}/decisions`, {
                method: 'POST',
                credentials: 'same-origin',
                headers: window.Api?.csrfHeaders ? window.Api.csrfHeaders({ 'Content-Type': 'application/json' }) : { 'Content-Type': 'application/json' },
                body: JSON.stringify({ title: desc })
              });
              if (decRes.ok) {
                const dec = await decRes.json();
                this.addDecision({
                  id: dec.decisionCode || dec.id,
                  title: dec.title,
                  status: dec.status || 'PENDING',
                  metadata: `Pending review · ${dec.deciderName || 'Team'}`,
                  linkedTaskId: createdTask.id
                });
              }
            }
            if (descInput) descInput.value = '';
          } catch (err) {
            this.showToast(err.message || 'Could not create task');
          } finally {
            submitBtn.disabled = false;
            submitBtn.innerHTML = originalText;
          }
        });
      }

      // 4. Secondary Action: Also record as decision
      const recordDecisionBtn = document.getElementById('btn-action-record-decision');
      if (recordDecisionBtn) {
        recordDecisionBtn.addEventListener('click', () => {
          State.recordAsDecision = !State.recordAsDecision;
          recordDecisionBtn.style.color = State.recordAsDecision ? '#111111' : '#666666';
          recordDecisionBtn.style.fontWeight = State.recordAsDecision ? '700' : '600';
          this.showToast(State.recordAsDecision ? 'Will also record this as a decision.' : 'Decision recording unlinked.');
        });
      }

      // 5. Secondary Action: Link to existing task
      const linkExistingBtn = document.getElementById('btn-action-link-existing');
      if (linkExistingBtn) {
        linkExistingBtn.addEventListener('click', () => {
          const taskId = prompt('Enter existing Task ID to link:');
          if (taskId && taskId.trim()) {
            this.showToast(`Linked to existing task: ${taskId.trim().toUpperCase()}`);
          }
        });
      }
    },

    /**
     * Binds Decisions items, clicks, and navigation to Tasks tab
     */
    bindDecisionsEvents() {
      // 1. Linked Task Badge navigation -> Switches to Tasks tab directly!
      const linkedPill = document.querySelector('.decision-linked-task-pill');
      if (linkedPill) {
        linkedPill.style.cursor = 'pointer';
        linkedPill.addEventListener('click', (e) => {
          e.stopPropagation();
          const linkedTaskId = linkedPill.getAttribute('data-task-id');
          if (window.ProjectTabController && typeof window.ProjectTabController.switchTab === 'function') {
            window.ProjectTabController.switchTab('tasks', { selectedTaskId: linkedTaskId, showDrawer: true });
          }
        });
      }

      // 2. Decision Record button
      const recordBtn = document.getElementById('btn-record-decision-link');
      if (recordBtn) {
        recordBtn.addEventListener('click', async () => {
          const decTitle = prompt('Enter decision summary:');
          if (decTitle && decTitle.trim() && this.projectId) {
            try {
              const res = await fetch(`/api/projects/${encodeURIComponent(this.projectId)}/decisions`, {
                method: 'POST',
                credentials: 'same-origin',
                headers: window.Api?.csrfHeaders ? window.Api.csrfHeaders({ 'Content-Type': 'application/json' }) : { 'Content-Type': 'application/json' },
                body: JSON.stringify({ title: decTitle.trim() })
              });
              if (!res.ok) {
                const err = await res.json().catch(() => ({}));
                throw new Error(err.message || 'Could not record decision');
              }
              const dec = await res.json();
              this.addDecision({
                id: dec.decisionCode || dec.id,
                title: dec.title,
                status: dec.status || 'PENDING',
                metadata: `Pending review · ${dec.deciderName || 'Team'}`,
                linkedTaskId: null
              });
              this.showToast('Decision recorded successfully!');
            } catch (err) {
              this.showToast(err.message || 'Could not record decision');
            }
          }
        });
      }
    },

    /**
     * Adds a decision card to the decisions stack dynamically
     */
    addDecision(dec) {
      const stack = document.getElementById('doc-decisions-stack');
      if (!stack) return;

      const isApproved = dec.status === 'APPROVED';
      const card = document.createElement('div');
      card.className = `doc-decision-card ${isApproved ? 'card-approved' : 'card-amber'}`;
      card.dataset.decisionId = dec.id;

      card.innerHTML = `
        <div class="decision-icon-circle ${isApproved ? 'green' : 'amber'}">
          ${isApproved ?
            `<svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.6" stroke-linecap="round" stroke-linejoin="round"><polyline points="20 6 9 17 4 12"></polyline></svg>` :
            `<svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.6" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="10"></circle><polyline points="12 6 12 12 16 14"></polyline></svg>`
          }
        </div>
        <div class="decision-content-main">
          <h4 class="decision-item-heading">${escapeHtml(dec.title)}</h4>
          <span class="decision-item-submeta">${escapeHtml(dec.metadata)}</span>
        </div>
        <div class="decision-actions-right">
          ${dec.linkedTaskId ? `
            <span class="decision-linked-task-pill" style="cursor: pointer;" title="Linked Task: ${escapeHtml(dec.linkedTaskId)}">
              <svg width="11" height="11" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"></path>
                <polyline points="14 2 14 8 20 8"></polyline>
              </svg>
              <span>${escapeHtml(dec.linkedTaskId)}</span>
            </span>
          ` : ''}
          <button class="decision-nav-arrow-btn" title="View decision" aria-label="View decision">
            <span>→</span>
          </button>
          <button class="decision-more-btn" title="Options" aria-label="Options">•••</button>
        </div>
      `;

      stack.appendChild(card);
    },

    /**
     * Binds Next Steps checkbox toggles
     */
    bindNextStepsEvents() {
      const checkboxes = document.querySelectorAll('.next-step-input');
      checkboxes.forEach(chk => {
        chk.addEventListener('change', () => {
          const label = chk.closest('.next-step-item-label');
          const stepText = label ? label.querySelector('.next-step-item-text')?.textContent : '';
          if (chk.checked) {
            this.showToast(`Completed next step: "${stepText}"`);
          }
        });
      });
    },

    /**
     * Lightweight Toast Notification Helper
     */
    showToast(message) {
      let toast = document.getElementById('project-documents-toast');
      if (!toast) {
        toast = document.createElement('div');
        toast.id = 'project-documents-toast';
        toast.style.position = 'fixed';
        toast.style.bottom = '24px';
        toast.style.right = '24px';
        toast.style.backgroundColor = '#111111';
        toast.style.color = '#FFFFFF';
        toast.style.padding = '0.65rem 1.15rem';
        toast.style.borderRadius = '8px';
        toast.style.fontSize = '0.8125rem';
        toast.style.fontWeight = '600';
        toast.style.boxShadow = '0 6px 20px rgba(0, 0, 0, 0.2)';
        toast.style.zIndex = '99999';
        toast.style.transition = 'opacity 0.25s ease, transform 0.25s ease';
        toast.style.opacity = '0';
        toast.style.transform = 'translateY(12px)';
        toast.style.pointerEvents = 'none';
        document.body.appendChild(toast);
      }

      toast.textContent = message;
      toast.style.opacity = '1';
      toast.style.transform = 'translateY(0)';

      if (this.toastTimeout) clearTimeout(this.toastTimeout);
      this.toastTimeout = setTimeout(() => {
        toast.style.opacity = '0';
        toast.style.transform = 'translateY(12px)';
      }, 2600);
    }
  };

  // Expose to window for tab controller
  window.ProjectDocuments = ProjectDocuments;

})(window);
