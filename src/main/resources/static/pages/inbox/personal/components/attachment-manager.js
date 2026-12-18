/**
 * Brick — Personal Attachment Manager (attachment-manager.js)
 */
window.PersonalAttachments = (function () {
  'use strict';

  function escapeHtml(str) { return window.BrickUtils ? window.BrickUtils.esc(str) : String(str ?? ''); }

  function formatBytes(bytes) {
    const n = Number(bytes || 0);
    if (n < 1024) return n + ' B';
    if (n < 1024 * 1024) return (n / 1024).toFixed(1) + ' KB';
    return (n / (1024 * 1024)).toFixed(1) + ' MB';
  }

  function renderAttachmentList(attachments) {
    if (!attachments || attachments.length === 0) return '';
    return `
      <div class="personal-attachments-grid">
        ${attachments.map(att => `
          <a class="personal-attachment-chip" href="${escapeHtml(att.downloadUrl)}" target="_blank" rel="noopener">
            <span class="personal-att-icon" aria-hidden="true">
              <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
                <path d="M21.44 11.05l-9.19 9.19a6 6 0 0 1-8.49-8.49l9.19-9.19a4 4 0 0 1 5.66 5.66l-9.2 9.19a2 2 0 0 1-2.83-2.83l8.49-8.48"></path>
              </svg>
            </span>
            <span class="personal-att-info">
              <span class="personal-att-name">${escapeHtml(att.fileName)}</span>
              <span class="personal-att-meta">${escapeHtml(formatBytes(att.fileSize))}</span>
            </span>
            <span class="personal-att-dl">&darr;</span>
          </a>
        `).join('')}
      </div>`;
  }

  function createStagedPicker(containerEl, buttonLabel = 'Attach files') {
    let stagedFiles = [];

    function render() {
      if (!containerEl) return;
      containerEl.innerHTML = `
        <div class="personal-staged-picker">
          <label class="personal-attach-trigger">
            <input type="file" class="personal-attach-file-input" multiple style="display:none;">
            <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
              <path d="M21.44 11.05l-9.19 9.19a6 6 0 0 1-8.49-8.49l9.19-9.19a4 4 0 0 1 5.66 5.66l-9.2 9.19a2 2 0 0 1-2.83-2.83l8.49-8.48"></path>
            </svg>
            <span>${escapeHtml(buttonLabel)}</span>
          </label>
          <div class="personal-staged-list">
            ${stagedFiles.map((f, idx) => `
              <span class="personal-staged-item">
                <span>${escapeHtml(f.name)} (${escapeHtml(formatBytes(f.size))})</span>
                <button type="button" class="personal-staged-remove" data-remove-idx="${idx}" aria-label="Remove attachment">&times;</button>
              </span>
            `).join('')}
          </div>
        </div>`;

      const input = containerEl.querySelector('.personal-attach-file-input');
      if (input) {
        input.addEventListener('change', () => {
          const picked = Array.from(input.files || []);
          stagedFiles = stagedFiles.concat(picked);
          render();
        });
      }
      containerEl.querySelectorAll('.personal-staged-remove').forEach(btn => {
        btn.addEventListener('click', () => {
          const idx = Number(btn.getAttribute('data-remove-idx'));
          stagedFiles = stagedFiles.filter((_, i) => i !== idx);
          render();
        });
      });
    }

    render();

    return {
      getFiles: () => stagedFiles.slice(),
      clear: () => {
        stagedFiles = [];
        render();
      }
    };
  }

  return {
    renderAttachmentList,
    createStagedPicker,
    formatBytes
  };
})();
