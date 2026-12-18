/**
 * Brick — Meeting Attachments Panel (Meeting-level & Visible Comment Attachments)
 */
window.MeetingAttachments = (function () {
  'use strict';

  function formatBytes(bytes) {
    if (!bytes) return '0 B';
    if (bytes < 1024) return bytes + ' B';
    if (bytes < 1024 * 1024) return (bytes / 1024).toFixed(1) + ' KB';
    return (bytes / (1024 * 1024)).toFixed(1) + ' MB';
  }

  function render(containerEl, meeting, options = {}) {
    if (!containerEl || !meeting) return;
    const esc = window.EmployeeMention.escapeHtml;
    const atts = meeting.attachments || [];

    containerEl.innerHTML = `
      <div class="agenda-header-row">
        <div>
          <h4>Meeting Documents &amp; Files</h4>
          <p class="muted-hint">Files shared with the meeting (or attached to private comments you have access to).</p>
        </div>
        <label class="btn-brick-lime btn-sm attach-upload-label">
          <input type="file" id="meeting-level-upload" style="display:none;">
          <span>+ Upload Attachment</span>
        </label>
      </div>
      <div class="attachments-list">
        ${atts.length ? atts.map(a => `
          <div class="attachment-row">
            <div class="att-info">
              <strong>${a.visibility === 'PRIVATE' ? '&#128274; ' : '&#128206; '}${esc(a.originalFileName)}</strong>
              <span class="att-meta">${formatBytes(a.fileSize)} · Uploaded by ${esc(a.uploadedByName)} · ${a.createdAt ? new Date(a.createdAt).toLocaleString() : ''}</span>
            </div>
            <div class="att-actions">
              <span class="visibility-badge ${a.visibility === 'PRIVATE' ? 'private' : 'public'}">${esc(a.visibility)}</span>
              <a class="btn-brick-outline btn-sm" href="${esc(a.downloadUrl)}" target="_blank" rel="noopener">Download</a>
            </div>
          </div>
        `).join('') : '<div class="empty-mini">No attachments uploaded yet.</div>'}
      </div>
    `;

    const uploadEl = containerEl.querySelector('#meeting-level-upload');
    if (uploadEl) {
      uploadEl.addEventListener('change', async () => {
        if (!uploadEl.files || !uploadEl.files[0]) return;
        try {
          await window.MeetingApi.uploadAttachment(meeting.id, uploadEl.files[0]);
          if (options.onToast) options.onToast('Attachment uploaded.');
          if (options.onRefresh) await options.onRefresh();
        } catch (err) {
          if (options.onToast) options.onToast(err.message || 'Upload failed');
        }
      });
    }
  }

  return { render };
})();
