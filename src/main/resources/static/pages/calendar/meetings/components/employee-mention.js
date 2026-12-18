/**
 * Brick — Reusable @Mention Autocomplete & Renderer (employee-mention.js)
 */
window.EmployeeMention = (function () {
  'use strict';

  function escapeHtml(str) { return window.BrickUtils ? window.BrickUtils.esc(str) : String(str ?? ''); }

  function renderAvatar(person, cls = 'mp-avatar') {
    const initials = escapeHtml(person.initials || 'BR');
    if (person.avatarUrl && /^https?:|^\/|^data:image\//i.test(person.avatarUrl)) {
      return `<img class="${cls} ${cls}--img" src="${escapeHtml(person.avatarUrl)}" alt="${escapeHtml(person.fullName || '')}">`;
    }
    return `<span class="${cls}">${initials}</span>`;
  }

  function renderText(text, mentions) {
    let safe = escapeHtml(text || '').replace(/\n/g, '<br>');
    if (Array.isArray(mentions) && mentions.length > 0) {
      const seen = new Set();
      mentions.forEach(m => {
        if (!m || !m.fullName || seen.has(m.fullName)) return;
        seen.add(m.fullName);
        const token = '@' + escapeHtml(m.fullName);
        safe = safe.split(token).join(`<span class="mention-pill" data-user-id="${escapeHtml(m.userId || '')}">${token}</span>`);
      });
    }
    return safe;
  }

  function attach(inputEl, chipsEl) {
    if (!inputEl) return { getMentions: () => [], setMentions: () => {}, clear: () => {} };

    let trackedMentions = [];
    let debounceTimer = null;
    let dropdown = null;
    let activeTriggerIndex = -1;

    function closeDropdown() {
      if (dropdown && dropdown.parentNode) dropdown.parentNode.removeChild(dropdown);
      dropdown = null;
      activeTriggerIndex = -1;
    }

    function syncChips() {
      const text = inputEl.value || '';
      trackedMentions = trackedMentions.filter(m => m && text.includes('@' + m.fullName));
      if (!chipsEl) return;
      if (!trackedMentions.length) {
        chipsEl.innerHTML = '';
        chipsEl.style.display = 'none';
        return;
      }
      chipsEl.style.display = 'flex';
      chipsEl.innerHTML = `<span class="mention-chips-label">Mentioned (notifikasi only, separate from invite):</span>` +
        trackedMentions.map(m =>
          `<span class="mention-chip" data-uid="${escapeHtml(m.userId)}">
             ${renderAvatar(m, 'mp-avatar-xs')}
             <span>@${escapeHtml(m.fullName)}</span>
             <button type="button" class="mention-chip-remove" data-remove-uid="${escapeHtml(m.userId)}" title="Remove mention">&times;</button>
           </span>`
        ).join('');

      chipsEl.querySelectorAll('[data-remove-uid]').forEach(btn => {
        btn.addEventListener('click', () => {
          const uid = btn.getAttribute('data-remove-uid');
          const target = trackedMentions.find(x => String(x.userId) === uid);
          if (target) {
            inputEl.value = inputEl.value.split('@' + target.fullName).join('').replace(/\s{2,}/g, ' ').trim();
            trackedMentions = trackedMentions.filter(x => String(x.userId) !== uid);
            syncChips();
          }
        });
      });
    }

    function insertMention(emp) {
      const val = inputEl.value || '';
      const cursor = inputEl.selectionStart || val.length;
      const before = val.slice(0, activeTriggerIndex >= 0 ? activeTriggerIndex : cursor);
      const after = val.slice(cursor);
      const insertion = '@' + emp.fullName + ' ';
      inputEl.value = before + insertion + after;
      const nextPos = before.length + insertion.length;
      inputEl.focus();
      inputEl.setSelectionRange(nextPos, nextPos);

      if (!trackedMentions.some(m => String(m.userId) === String(emp.userId))) {
        trackedMentions.push({
          userId: emp.userId,
          fullName: emp.fullName,
          initials: emp.initials,
          avatarUrl: emp.avatarUrl,
          email: emp.email,
          startOffset: before.length,
          endOffset: before.length + insertion.length - 1
        });
      }
      closeDropdown();
      syncChips();
    }

    function showResults(items) {
      closeDropdown();
      if (!items || !items.length) return;
      dropdown = document.createElement('div');
      dropdown.className = 'mention-autocomplete-dropdown';
      items.forEach(emp => {
        const row = document.createElement('button');
        row.type = 'button';
        row.className = 'mention-option-row';
        row.innerHTML = `
          ${renderAvatar(emp, 'mp-avatar-sm')}
          <div class="mention-option-meta">
            <strong>${escapeHtml(emp.fullName)}</strong>
            <span>${escapeHtml(emp.jobTitle || emp.departmentName || emp.email || '')}</span>
          </div>
        `;
        row.addEventListener('mousedown', e => {
          e.preventDefault();
          insertMention(emp);
        });
        dropdown.appendChild(row);
      });

      const parent = inputEl.parentNode;
      if (parent) {
        if (getComputedStyle(parent).position === 'static') {
          parent.style.position = 'relative';
        }
        parent.appendChild(dropdown);
      }
    }

    inputEl.addEventListener('input', () => {
      syncChips();
      const val = inputEl.value || '';
      const cursor = inputEl.selectionStart || val.length;
      const upToCursor = val.slice(0, cursor);
      const match = upToCursor.match(/(?:^|\s)@([^\s@]{0,40})$/);
      if (!match) {
        closeDropdown();
        return;
      }
      activeTriggerIndex = upToCursor.lastIndexOf('@');
      const q = match[1] || '';
      clearTimeout(debounceTimer);
      debounceTimer = setTimeout(async () => {
        try {
          const list = await window.MeetingApi.searchMentions(q);
          showResults(list);
        } catch (_) {
          closeDropdown();
        }
      }, 150);
    });

    inputEl.addEventListener('blur', () => setTimeout(closeDropdown, 180));

    return {
      getMentions() {
        syncChips();
        return trackedMentions.slice();
      },
      setMentions(list) {
        trackedMentions = Array.isArray(list) ? list.slice() : [];
        syncChips();
      },
      clear() {
        trackedMentions = [];
        syncChips();
      }
    };
  }

  return { escapeHtml, renderAvatar, renderText, attach };
})();
