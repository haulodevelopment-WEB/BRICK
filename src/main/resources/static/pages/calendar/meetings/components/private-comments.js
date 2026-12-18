/**
 * Brick — Private Meeting Comments Component
 * Strictly enforces explicit meeting participant recipient selection.
 */
window.PrivateComments = (function () {
  'use strict';

  function render(containerEl, meeting, comments, options = {}) {
    if (!containerEl || !meeting) return;
    const esc = window.EmployeeMention.escapeHtml;
    const renderAvatar = window.EmployeeMention.renderAvatar;
    const renderText = window.EmployeeMention.renderText;
    const privateList = (comments || []).filter(c => c.commentType === 'PRIVATE');
    const currentUserId = options.currentUserId ? String(options.currentUserId) : null;
    const eligibleRecipients = (meeting.participants || []).filter(p => !currentUserId || String(p.userId) !== currentUserId);

    function renderPrivateCard(c, isReply = false) {
      const visibleNames = [c.authorName].concat((c.recipients || []).map(r => r.fullName)).filter(Boolean);
      const canReply = !isReply && meeting.canCommentPrivate;
      const atts = Array.isArray(c.attachments) && c.attachments.length ? `
        <div class="comment-attachments">
          ${c.attachments.map(a => `<a class="att-chip private" href="${esc(a.downloadUrl)}" target="_blank" rel="noopener">&#128274; ${esc(a.originalFileName)}</a>`).join('')}
        </div>` : '';
      const repliesHtml = !isReply && Array.isArray(c.replies) && c.replies.length
        ? `<div class="comment-replies-list">${c.replies.map(r => renderPrivateCard(r, true)).join('')}</div>`
        : '';

      return `
        <div class="comment-card is-private ${isReply ? 'is-reply' : ''}" data-comment-id="${esc(c.id)}">
          <div class="comment-card-head">
            <div class="comment-author-meta">
              ${renderAvatar({ fullName: c.authorName, initials: c.authorInitials, avatarUrl: c.authorAvatarUrl }, 'mp-avatar-sm')}
              <div>
                <strong>${esc(c.authorName)}</strong>
                <span class="comment-time">${c.createdAt ? new Date(c.createdAt).toLocaleString() : ''}${c.editedAt ? ' · edited' : ''}</span>
              </div>
            </div>
            <div class="comment-head-actions">
              <span class="visibility-badge private">&#128274; Private</span>
              ${c.editable ? `<button type="button" class="btn-link-xs" data-priv-edit="${esc(c.id)}">Edit</button>` : ''}
              ${c.deletable ? `<button type="button" class="btn-link-xs danger" data-priv-del="${esc(c.id)}">Delete</button>` : ''}
            </div>
          </div>
          <div class="private-circle-bar">
            Visible only to: <strong>${visibleNames.map(esc).join(', ')}</strong>
          </div>
          <div class="comment-body-text" data-priv-body="${esc(c.id)}">${renderText(c.content, c.mentions)}</div>
          ${atts}
          <div class="comment-footer-actions">
            ${canReply ? `<button type="button" class="btn-link-xs" data-priv-reply-toggle="${esc(c.id)}">Private Reply</button>` : ''}
          </div>
          ${canReply ? `
            <div class="reply-composer" id="priv-reply-box-${esc(c.id)}" style="display:none;">
              <textarea class="brick-textarea" id="priv-reply-input-${esc(c.id)}" rows="2" placeholder="Reply privately to the same recipients..."></textarea>
              <div class="inline-actions-right">
                <button type="button" class="btn-brick-ghost btn-sm" data-priv-reply-cancel="${esc(c.id)}">Cancel</button>
                <button type="button" class="btn-brick-dark btn-sm" data-priv-reply-send="${esc(c.id)}">Send Private Reply</button>
              </div>
            </div>
          ` : ''}
          ${repliesHtml}
        </div>
      `;
    }

    containerEl.innerHTML = `
      <div class="comments-section-banner private">
        <span>&#128274; <strong>Private comments</strong> — Visible ONLY to you and explicitly selected recipients. Never shown to uninvited attendees, organizer (unless selected), activity feed, or Google Calendar.</span>
      </div>
      ${meeting.canCommentPrivate ? `
        <div class="comment-composer-box private">
          <div class="private-recipients-picker">
            <label class="brick-label">Select recipients (required active meeting participants) *</label>
            <div class="private-recip-grid">
              ${eligibleRecipients.length ? eligibleRecipients.map(p => `
                <label class="priv-recip-pill">
                  <input type="checkbox" class="priv-recip-checkbox" value="${esc(p.userId)}">
                  ${renderAvatar(p, 'mp-avatar-xs')}
                  <span>${esc(p.fullName)}</span>
                  <small>(${esc(p.participantRole)})</small>
                </label>
              `).join('') : '<span class="muted-hint">No other active meeting participants available.</span>'}
            </div>
          </div>
          <div class="textarea-wrap">
            <textarea id="priv-comment-input" class="brick-textarea" rows="3" placeholder="Write a private comment visible only to checked recipients..."></textarea>
          </div>
          <div class="mention-chips-row" id="priv-comment-mentions" style="display:none;"></div>
          <div class="composer-bottom-bar">
            <label class="attach-file-trigger">
              <input type="file" id="priv-comment-file" style="display:none;">
              <span>&#128274; Attach private file</span>
              <span id="priv-comment-file-name" class="muted-hint"></span>
            </label>
            <button type="button" class="btn-brick-dark" id="btn-post-priv-comment">Send Private Comment</button>
          </div>
        </div>
      ` : '<div class="disabled-notice">Private comments are disabled or require active participant access.</div>'}
      <div class="comments-thread-list">
        ${privateList.length ? privateList.map(c => renderPrivateCard(c, false)).join('') : '<div class="empty-mini">No private comments visible to you.</div>'}
      </div>
    `;

    const privInput = containerEl.querySelector('#priv-comment-input');
    const privChips = containerEl.querySelector('#priv-comment-mentions');
    const mentionCtrl = window.EmployeeMention.attach(privInput, privChips);

    const fileInput = containerEl.querySelector('#priv-comment-file');
    const fileNameEl = containerEl.querySelector('#priv-comment-file-name');
    if (fileInput && fileNameEl) {
      fileInput.addEventListener('change', () => {
        fileNameEl.textContent = fileInput.files && fileInput.files[0] ? fileInput.files[0].name : '';
      });
    }

    containerEl.querySelector('#btn-post-priv-comment')?.addEventListener('click', async () => {
      const recipientUserIds = Array.from(containerEl.querySelectorAll('.priv-recip-checkbox:checked')).map(cb => cb.value);
      if (!recipientUserIds.length) {
        if (options.onToast) options.onToast('Select at least one participant recipient for a private comment.');
        return;
      }
      const content = privInput.value.trim();
      if (!content) {
        if (options.onToast) options.onToast('Write a private message first.');
        return;
      }
      try {
        const created = await window.MeetingCommentApi.createComment(meeting.id, {
          commentType: 'PRIVATE',
          content,
          recipientUserIds,
          mentions: mentionCtrl.getMentions()
        });
        if (fileInput && fileInput.files && fileInput.files[0]) {
          await window.MeetingApi.uploadAttachment(meeting.id, fileInput.files[0], created.id);
        }
        if (options.onToast) options.onToast('Private comment sent.');
        if (options.onRefresh) await options.onRefresh();
      } catch (err) {
        if (options.onToast) options.onToast(err.message || 'Failed to send private comment');
      }
    });

    containerEl.querySelectorAll('[data-priv-reply-toggle]').forEach(btn => {
      btn.addEventListener('click', () => {
        const cid = btn.getAttribute('data-priv-reply-toggle');
        const box = containerEl.querySelector(`#priv-reply-box-${cid}`);
        if (box) box.style.display = box.style.display === 'none' ? 'block' : 'none';
      });
    });

    containerEl.querySelectorAll('[data-priv-reply-cancel]').forEach(btn => {
      btn.addEventListener('click', () => {
        const box = containerEl.querySelector(`#priv-reply-box-${btn.getAttribute('data-priv-reply-cancel')}`);
        if (box) box.style.display = 'none';
      });
    });

    containerEl.querySelectorAll('[data-priv-reply-send]').forEach(btn => {
      btn.addEventListener('click', async () => {
        const cid = btn.getAttribute('data-priv-reply-send');
        const txt = containerEl.querySelector(`#priv-reply-input-${cid}`).value.trim();
        if (!txt) return;
        try {
          await window.MeetingCommentApi.replyToComment(meeting.id, cid, { commentType: 'PRIVATE', content: txt });
          if (options.onToast) options.onToast('Private reply sent.');
          if (options.onRefresh) await options.onRefresh();
        } catch (err) {
          if (options.onToast) options.onToast(err.message || 'Failed to send private reply');
        }
      });
    });

    containerEl.querySelectorAll('[data-priv-edit]').forEach(btn => {
      btn.addEventListener('click', async () => {
        const cid = btn.getAttribute('data-priv-edit');
        const bodyEl = containerEl.querySelector(`[data-priv-body="${cid}"]`);
        const updated = window.prompt('Edit private comment:', bodyEl ? bodyEl.innerText.trim() : '');
        if (!updated || !updated.trim()) return;
        try {
          await window.MeetingCommentApi.updateComment(meeting.id, cid, { content: updated.trim() });
          if (options.onToast) options.onToast('Private comment updated.');
          if (options.onRefresh) await options.onRefresh();
        } catch (err) {
          if (options.onToast) options.onToast(err.message || 'Failed to update comment');
        }
      });
    });

    containerEl.querySelectorAll('[data-priv-del]').forEach(btn => {
      btn.addEventListener('click', async () => {
        const cid = btn.getAttribute('data-priv-del');
        if (!window.confirm('Delete this private comment?')) return;
        try {
          await window.MeetingCommentApi.deleteComment(meeting.id, cid);
          if (options.onToast) options.onToast('Private comment deleted.');
          if (options.onRefresh) await options.onRefresh();
        } catch (err) {
          if (options.onToast) options.onToast(err.message || 'Failed to delete comment');
        }
      });
    });
  }

  return { render };
})();
