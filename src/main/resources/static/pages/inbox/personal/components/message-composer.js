/**
 * Brick — Personal Message Composer Modal Component (message-composer.js)
 */
window.PersonalMessageComposer = (function () {
  'use strict';

  function escapeHtml(str) { return window.BrickUtils ? window.BrickUtils.esc(str) : String(str ?? ''); }

  let modalEl = null;
  let allEmployees = [];
  let selectedRecipients = [];
  let relatedRecords = [];
  let stagedPicker = null;
  let onCreatedCallback = null;
  let onToastCallback = null;

  function ensureModalDom() {
    if (modalEl) return modalEl;
    modalEl = document.createElement('div');
    modalEl.id = 'modal-personal-compose';
    modalEl.className = 'inbox-modal-backdrop';
    modalEl.style.display = 'none';
    modalEl.setAttribute('aria-hidden', 'true');
    modalEl.innerHTML = `
      <div class="inbox-modal-card personal-compose-card">
        <div class="inbox-modal-head">
          <div>
            <div class="section-eyebrow">PERSONAL COMMUNICATION</div>
            <h3 class="inbox-modal-title">New message</h3>
          </div>
          <button type="button" class="inbox-modal-close" id="btn-close-compose-modal" aria-label="Close">&times;</button>
        </div>

        <form id="personal-compose-form" class="personal-compose-form">
          <div class="inbox-modal-field">
            <label for="compose-recipient-search">To *</label>
            <div id="compose-selected-recipients" class="compose-chips-row"></div>
            <div class="compose-autocomplete-wrap">
              <input type="text" id="compose-recipient-search" class="inbox-modal-input"
                     placeholder="Search active organization employees by name or email..." autocomplete="off">
              <div id="compose-recipient-dropdown" class="compose-dropdown" style="display:none;"></div>
            </div>
          </div>

          <div class="compose-two-col">
            <div class="inbox-modal-field">
              <label for="compose-message-type">Message type *</label>
              <select id="compose-message-type" class="inbox-popover-select">
                <option value="MESSAGE">Personal message</option>
                <option value="REQUEST">Personal request (requires response)</option>
              </select>
            </div>

            <div class="inbox-modal-field">
              <label for="compose-priority">Priority</label>
              <select id="compose-priority" class="inbox-popover-select">
                <option value="NORMAL">Normal</option>
                <option value="HIGH">High</option>
                <option value="URGENT">Urgent</option>
              </select>
            </div>
          </div>

          <div id="compose-request-deadline-row" class="compose-request-row" style="display:none;">
            <label class="compose-checkbox-label">
              <input type="checkbox" id="compose-requires-due">
              <span>Request requires a deadline</span>
            </label>
            <div class="inbox-modal-field" style="margin-bottom:0;margin-top:8px;">
              <label for="compose-due-at">Due date <span id="compose-due-required-star" style="display:none;">*</span></label>
              <input type="datetime-local" id="compose-due-at" class="inbox-modal-input">
            </div>
          </div>

          <div class="inbox-modal-field">
            <label for="compose-subject">Subject *</label>
            <input type="text" id="compose-subject" class="inbox-modal-input" maxlength="255"
                   placeholder="Enter message subject" required>
          </div>

          <div class="compose-two-col">
            <div class="inbox-modal-field">
              <label for="compose-related-type">Related to</label>
              <select id="compose-related-type" class="inbox-popover-select">
                <option value="NONE">None (Direct message)</option>
                <option value="PROJECT">Project</option>
                <option value="TASK">Task</option>
                <option value="TEAM">Team</option>
                <option value="DEPARTMENT">Department</option>
                <option value="EMPLOYEE">Employee</option>
              </select>
            </div>

            <div class="inbox-modal-field">
              <label for="compose-related-record">Related record</label>
              <select id="compose-related-record" class="inbox-popover-select" disabled>
                <option value="">No record linked</option>
              </select>
            </div>
          </div>

          <div class="inbox-modal-field">
            <label for="compose-message-body">Message *</label>
            <textarea id="compose-message-body" class="inbox-modal-textarea" rows="4"
                      placeholder="Write your message..." required></textarea>
          </div>

          <div class="inbox-modal-field">
            <label>Attachments</label>
            <div id="compose-attach-mount"></div>
          </div>

          <div class="inbox-modal-actions">
            <button type="button" class="inbox-modal-secondary-btn" id="btn-cancel-compose">Cancel</button>
            <button type="submit" class="inbox-modal-primary-btn" id="btn-submit-compose">Send message</button>
          </div>
        </form>
      </div>`;
    document.body.appendChild(modalEl);
    bindModalEvents();
    return modalEl;
  }

  function bindModalEvents() {
    modalEl.querySelector('#btn-close-compose-modal')?.addEventListener('click', close);
    modalEl.querySelector('#btn-cancel-compose')?.addEventListener('click', close);
    modalEl.addEventListener('click', (e) => {
      if (e.target === modalEl) close();
    });

    const empInput = modalEl.querySelector('#compose-recipient-search');
    const empDrop = modalEl.querySelector('#compose-recipient-dropdown');
    if (empInput && empDrop) {
      empInput.addEventListener('focus', () => renderRecipientDropdown(empInput.value));
      empInput.addEventListener('input', () => renderRecipientDropdown(empInput.value));
      document.addEventListener('click', (e) => {
        if (!e.target.closest('.compose-autocomplete-wrap')) {
          empDrop.style.display = 'none';
        }
      });
    }

    const msgTypeSel = modalEl.querySelector('#compose-message-type');
    const reqRow = modalEl.querySelector('#compose-request-deadline-row');
    const submitBtn = modalEl.querySelector('#btn-submit-compose');
    msgTypeSel?.addEventListener('change', () => {
      const isReq = msgTypeSel.value === 'REQUEST';
      if (reqRow) reqRow.style.display = isReq ? 'block' : 'none';
      if (submitBtn) submitBtn.textContent = isReq ? 'Send request' : 'Send message';
    });

    const reqDueChk = modalEl.querySelector('#compose-requires-due');
    const dueStar = modalEl.querySelector('#compose-due-required-star');
    reqDueChk?.addEventListener('change', () => {
      if (dueStar) dueStar.style.display = reqDueChk.checked ? 'inline' : 'none';
    });

    const relTypeSel = modalEl.querySelector('#compose-related-type');
    const relRecSel = modalEl.querySelector('#compose-related-record');
    relTypeSel?.addEventListener('change', async () => {
      const t = relTypeSel.value;
      if (!t || t === 'NONE') {
        relatedRecords = [];
        relRecSel.innerHTML = '<option value="">No record linked</option>';
        relRecSel.disabled = true;
        return;
      }
      relRecSel.disabled = false;
      relRecSel.innerHTML = '<option value="">Loading...</option>';
      try {
        const opts = await PersonalApi.getComposeOptions({ relatedType: t });
        relatedRecords = opts.relatedRecords || [];
        relRecSel.innerHTML = `<option value="">Select ${t.toLowerCase()}...</option>` +
          relatedRecords.map(r => `<option value="${escapeHtml(r.entityId)}">${escapeHtml(r.title)}${r.subtitle ? ' (' + escapeHtml(r.subtitle) + ')' : ''}</option>`).join('');
      } catch (err) {
        relRecSel.innerHTML = '<option value="">Failed to load records</option>';
      }
    });

    modalEl.querySelector('#personal-compose-form')?.addEventListener('submit', handleSubmit);
  }

  function renderSelectedChips() {
    const row = modalEl?.querySelector('#compose-selected-recipients');
    if (!row) return;
    row.innerHTML = selectedRecipients.map(emp => `
      <span class="compose-recipient-chip">
        <span>${escapeHtml(emp.fullName)}</span>
        <button type="button" data-remove-recipient="${escapeHtml(emp.userId)}">&times;</button>
      </span>
    `).join('');
    row.querySelectorAll('[data-remove-recipient]').forEach(btn => {
      btn.addEventListener('click', () => {
        const uid = btn.getAttribute('data-remove-recipient');
        selectedRecipients = selectedRecipients.filter(r => r.userId !== uid);
        renderSelectedChips();
        renderRecipientDropdown(modalEl.querySelector('#compose-recipient-search')?.value || '');
      });
    });
  }

  function renderRecipientDropdown(query) {
    const drop = modalEl?.querySelector('#compose-recipient-dropdown');
    if (!drop) return;
    const needle = String(query || '').trim().toLowerCase();
    const chosenIds = new Set(selectedRecipients.map(r => r.userId));
    const matches = allEmployees
      .filter(e => !chosenIds.has(e.userId))
      .filter(e => !needle
        || (e.fullName || '').toLowerCase().includes(needle)
        || (e.email || '').toLowerCase().includes(needle)
        || (e.departmentName || '').toLowerCase().includes(needle));

    if (matches.length === 0) {
      drop.innerHTML = '<div class="compose-drop-empty">No matching active employees found</div>';
    } else {
      drop.innerHTML = matches.slice(0, 12).map(e => `
        <button type="button" class="compose-drop-item" data-pick-user="${escapeHtml(e.userId)}">
          <span class="compose-drop-name">${escapeHtml(e.fullName)}</span>
          <span class="compose-drop-meta">${escapeHtml(e.email)}${e.jobTitle ? ' · ' + escapeHtml(e.jobTitle) : ''}</span>
        </button>
      `).join('');
      drop.querySelectorAll('[data-pick-user]').forEach(btn => {
        btn.addEventListener('click', () => {
          const uid = btn.getAttribute('data-pick-user');
          const picked = allEmployees.find(x => x.userId === uid);
          if (picked && !selectedRecipients.some(r => r.userId === uid)) {
            selectedRecipients.push(picked);
            renderSelectedChips();
          }
          const searchEl = modalEl.querySelector('#compose-recipient-search');
          if (searchEl) searchEl.value = '';
          drop.style.display = 'none';
        });
      });
    }
    drop.style.display = 'flex';
  }

  async function handleSubmit(e) {
    e.preventDefault();
    if (selectedRecipients.length === 0) {
      notify('Please select at least one recipient employee.');
      return;
    }
    const msgType = modalEl.querySelector('#compose-message-type').value;
    const priority = modalEl.querySelector('#compose-priority').value;
    const subject = modalEl.querySelector('#compose-subject').value.trim();
    const messageBody = modalEl.querySelector('#compose-message-body').value.trim();
    const relatedType = modalEl.querySelector('#compose-related-type').value;
    const relatedId = modalEl.querySelector('#compose-related-record').value;
    const requiresDue = modalEl.querySelector('#compose-requires-due')?.checked || false;
    const dueRaw = modalEl.querySelector('#compose-due-at')?.value || '';

    if (msgType === 'REQUEST' && requiresDue && !dueRaw) {
      notify('Please choose a due date for this request.');
      return;
    }

    const submitBtn = modalEl.querySelector('#btn-submit-compose');
    if (submitBtn) submitBtn.disabled = true;

    try {
      const payload = {
        recipientIds: selectedRecipients.map(r => r.userId),
        messageType: msgType,
        priority,
        subject,
        messageBody,
        requiresDueDate: msgType === 'REQUEST' && requiresDue,
        dueAt: (msgType === 'REQUEST' && dueRaw) ? new Date(dueRaw).toISOString() : null,
        relatedEntityType: relatedType && relatedType !== 'NONE' && relatedId ? relatedType : null,
        relatedEntityId: relatedType && relatedType !== 'NONE' && relatedId ? relatedId : null
      };

      const createdDetail = await PersonalApi.createConversation(payload);
      const files = stagedPicker ? stagedPicker.getFiles() : [];
      if (files.length > 0 && createdDetail?.conversation?.id) {
        const firstMsgId = createdDetail.messages?.[0]?.id || null;
        await PersonalApi.uploadAttachments(createdDetail.conversation.id, firstMsgId, files);
      }

      close();
      notify(msgType === 'REQUEST' ? 'Personal request sent' : 'Personal message sent');
      if (typeof onCreatedCallback === 'function') {
        onCreatedCallback(createdDetail);
      }
    } catch (err) {
      notify(err.message || 'Could not send personal message');
    } finally {
      if (submitBtn) submitBtn.disabled = false;
    }
  }

  function notify(msg) {
    if (typeof onToastCallback === 'function') onToastCallback(msg);
  }

  async function open({ onCreated, onToast } = {}) {
    onCreatedCallback = onCreated;
    onToastCallback = onToast;
    ensureModalDom();

    selectedRecipients = [];
    relatedRecords = [];
    renderSelectedChips();
    modalEl.querySelector('#personal-compose-form')?.reset();
    modalEl.querySelector('#compose-request-deadline-row').style.display = 'none';
    modalEl.querySelector('#compose-due-required-star').style.display = 'none';
    modalEl.querySelector('#btn-submit-compose').textContent = 'Send message';
    const relRec = modalEl.querySelector('#compose-related-record');
    if (relRec) {
      relRec.innerHTML = '<option value="">No record linked</option>';
      relRec.disabled = true;
    }
    if (window.PersonalAttachments) {
      stagedPicker = window.PersonalAttachments.createStagedPicker(
        modalEl.querySelector('#compose-attach-mount'),
        'Attach files'
      );
    }

    modalEl.style.display = 'flex';
    modalEl.setAttribute('aria-hidden', 'false');

    try {
      const opts = await PersonalApi.getComposeOptions({});
      allEmployees = opts.employees || [];
    } catch (err) {
      allEmployees = [];
      notify(err.message || 'Could not load employees list');
    }
  }

  function close() {
    if (!modalEl) return;
    modalEl.style.display = 'none';
    modalEl.setAttribute('aria-hidden', 'true');
  }

  return {
    open,
    close
  };
})();
