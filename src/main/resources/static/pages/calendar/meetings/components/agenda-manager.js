/**
 * Brick — Meeting Agenda, Decisions & Action-Item-to-Task Converter
 */
window.AgendaManager = (function () {
  'use strict';

  function render(containerEl, meeting, options = {}) {
    if (!containerEl || !meeting) return;
    const esc = window.EmployeeMention.escapeHtml;
    const items = meeting.agendaItems || [];

    containerEl.innerHTML = `
      <div class="agenda-header-row">
        <div>
          <h4>Discussion Topics &amp; Decisions</h4>
          <p class="muted-hint">Track agenda points, record decisions, and convert action items directly into BRICK tasks.</p>
        </div>
        ${meeting.canEdit ? `<button type="button" class="btn-brick-lime btn-sm" id="btn-toggle-agenda-add">+ Add Topic</button>` : ''}
      </div>

      ${meeting.canEdit ? `
        <div id="agenda-add-box" class="inline-panel-box" style="display:none;">
          <input type="text" id="agenda-new-title" class="brick-input" placeholder="Topic / Action item title *">
          <textarea id="agenda-new-decision" class="brick-textarea" rows="2" placeholder="Optional initial decision or notes..."></textarea>
          <div class="inline-actions-right">
            <button type="button" class="btn-brick-ghost btn-sm" id="agenda-add-cancel">Cancel</button>
            <button type="button" class="btn-brick-lime btn-sm" id="agenda-add-save">Add Agenda Item</button>
          </div>
        </div>
      ` : ''}

      <div class="agenda-items-list">
        ${items.length ? items.map(item => `
          <div class="agenda-item-card ${item.completed ? 'is-done' : ''}">
            <div class="agenda-item-main">
              <label class="agenda-check-label">
                <input type="checkbox" ${item.completed ? 'checked' : ''} ${meeting.canEdit ? '' : 'disabled'} data-toggle-agenda="${esc(item.id)}">
                <strong>${esc(item.title)}</strong>
              </label>
              ${item.description ? `<div class="agenda-item-desc">${esc(item.description)}</div>` : ''}
              ${item.decisionText ? `<div class="agenda-decision-pill">Decision: ${esc(item.decisionText)}</div>` : ''}
            </div>
            <div class="agenda-item-actions">
              ${item.linkedTaskId
                ? `<a class="task-converted-badge" href="/pages/tasks/create.html?taskId=${esc(item.linkedTaskId)}">&#10003; Task ${esc(item.linkedTaskCode || '')}</a>`
                : (meeting.canEdit ? `<button type="button" class="btn-brick-outline btn-sm" data-convert-task="${esc(item.id)}">Convert to Task →</button>` : '')
              }
            </div>
          </div>
        `).join('') : '<div class="empty-mini">No structured agenda topics added yet.</div>'}
      </div>
    `;

    const addBox = containerEl.querySelector('#agenda-add-box');
    containerEl.querySelector('#btn-toggle-agenda-add')?.addEventListener('click', () => {
      addBox.style.display = addBox.style.display === 'none' ? 'block' : 'none';
    });
    containerEl.querySelector('#agenda-add-cancel')?.addEventListener('click', () => {
      addBox.style.display = 'none';
    });
    containerEl.querySelector('#agenda-add-save')?.addEventListener('click', async () => {
      const title = containerEl.querySelector('#agenda-new-title').value.trim();
      const decisionText = containerEl.querySelector('#agenda-new-decision').value.trim();
      if (!title) { if (options.onToast) options.onToast('Topic title is required.'); return; }
      try {
        await window.MeetingApi.addAgendaItem(meeting.id, { title, decisionText });
        if (options.onToast) options.onToast('Agenda item added.');
        if (options.onRefresh) await options.onRefresh();
      } catch (err) {
        if (options.onToast) options.onToast(err.message || 'Failed to add agenda topic');
      }
    });

    containerEl.querySelectorAll('[data-toggle-agenda]').forEach(cb => {
      cb.addEventListener('change', async () => {
        const aid = cb.getAttribute('data-toggle-agenda');
        try {
          await window.MeetingApi.updateAgendaItem(meeting.id, aid, { completed: cb.checked });
          if (options.onRefresh) await options.onRefresh();
        } catch (err) {
          if (options.onToast) options.onToast(err.message || 'Failed to update agenda topic');
        }
      });
    });

    containerEl.querySelectorAll('[data-convert-task]').forEach(btn => {
      btn.addEventListener('click', async () => {
        const aid = btn.getAttribute('data-convert-task');
        btn.disabled = true;
        try {
          const updated = await window.MeetingApi.convertAgendaToTask(meeting.id, aid, {});
          if (options.onToast) options.onToast(`Converted to task ${updated.linkedTaskCode || ''}!`);
          if (options.onRefresh) await options.onRefresh();
        } catch (err) {
          if (options.onToast) options.onToast(err.message || 'Failed to convert to task');
        } finally {
          btn.disabled = false;
        }
      });
    });
  }

  return { render };
})();
