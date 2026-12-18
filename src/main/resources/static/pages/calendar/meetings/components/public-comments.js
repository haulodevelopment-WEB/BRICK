/**
 * Brick — Public Meeting Comments Component (Visible to all meeting participants)
 */
window.PublicComments = (function () {
  'use strict';

  function render(containerEl, meeting, comments, options = {}) {
    if (!containerEl || !meeting) return;
    const esc = window.EmployeeMention.escapeHtml;
    const renderAvatar = window.EmployeeMention.renderAvatar;
    const renderText = window.EmployeeMention.renderText;
    const publicList = (comments || []).filter(c => c.commentType === 'PUBLIC');

    function renderCommentCard(c, isReply = false) {
      const canReply = !isReply && meeting.canCommentPublic;
      const atts = Array.isArray(c.attachments) && c.attachments.length ? `
        <div class="comment-attachments">
          ${c.attachments.map(a => `<a class="att-chip" href="${esc(a.downloadUrl)}" target="_blank" rel="noopener">&#128206; ${esc(a.originalFileName)}</a>`).join('')}
        </div>` : '';
      const repliesHtml = !isReply && Array.isArray(c.replies) && c.replies.length
        ? `<div class="comment-replies-list">${c.replies.map(r => renderCommentCard(r, true)).join('')}</div>`
        : '';

      return `
        <div class="comment-card ${isReply ? 'is-reply' : ''}" data-comment-id="${esc(c.id)}">
          <div class="comment-card-head">
            <div class="comment-author-meta">
              ${renderAvatar({ fullName: c.authorName, initials: c.authorInitials, avatarUrl: c.authorAvatarUrl }, 'mp-avatar-sm')}
              <div>
                <strong>${esc(c.authorName)}</strong>
                <span class="comment-time">${c.createdAt ? new Date(c.createdAt).toLocaleString() : ''}${c.editedAt ? ' · edited' : ''}</span>
              </div>
            </div>
            <div class="comment-head-actions">
              <span class="visibility-badge public">Public</span>
              ${c.editable ? `<button type="button" class="btn-link-xs" data-edit-comment="${esc(c.id)}">Edit</button>` : ''}
              ${c.deletable ? `<button type="button" class="btn-link-xs danger" data-del-comment="${esc(c.id)}">Delete</button>` : ''}
            </div>
          </div>
          <div class="comment-body-text" data-body-for="${esc(c.id)}">${renderText(c.content, c.mentions)}</div>
          ${atts}
          <div class="comment-footer-actions">
            ${canReply ? `<button type="button" class="btn-link-xs" data-toggle-reply="${esc(c.id)}">Reply</button>` : ''}
          </div>
          ${canReply ? `
            <div class="reply-composer" id="reply-box-${esc(c.id)}" style="display:none;">
              <textarea class="brick-textarea" id="reply-input-${esc(c.id)}" rows="2" placeholder="Write a public reply (type @ to mention)..."></textarea>
              <div class="mention-chips-row" id="reply-chips-${esc(c.id)}" style="display:none;"></div>
              <div class="inline-actions-right">
                <button type="button" class="btn-brick-ghost btn-sm" data-cancel-reply="${esc(c.id)}">Cancel</button>
                <button type="button" class="btn-brick-lime btn-sm" data-send-reply="${esc(c.id)}">Post Reply</button>
              </div>
            </div>
          ` : ''}
          ${repliesHtml}
        </div>
      `;
    }

    containerEl.innerHTML = `
      <div class="comments-section-banner public">
        <span>&#128172; <strong>Public comments</strong> — Visible to all meeting participants. Not synced to Google Calendar.</span>
      </div>
      ${meeting.canCommentPublic ? `
        <div class="comment-composer-box">
          <div class="textarea-wrap">
            <textarea id="pub-comment-input" class="brick-textarea" rows="3" placeholder="Add a public comment for everyone in the meeting... Type @ to mention an employee"></textarea>
          </div>
          <div class="mention-chips-row" id="pub-comment-mentions" style="display:none;"></div>
          <div class="composer-bottom-bar">
            <label class="attach-file-trigger">
              <input type="file" id="pub-comment-file" style="display:none;">
              <span>&#128206; Attach file</span>
              <span id="pub-comment-file-name" class="muted-hint"></span>
            </label>
            <button type="button" class="btn-brick-lime" id="btn-post-pub-comment">Post Public Comment</button>
          </div>
        </div>
      ` : '<div class="disabled-notice">Public comments are disabled for this meeting or require participant access.</div>'}
      <div class="comments-thread-list">
        ${publicList.length ? publicList.map(c => renderCommentCard(c, false)).join('') : '<div class="empty-mini">No public comments yet.</div>'}
      </div>
    `;

    const pubInput = containerEl.querySelector('#pub-comment-input');
    const pubChips = containerEl.querySelector('#pub-comment-mentions');
    const mentionCtrl = window.EmployeeMention.attach(pubInput, pubChips);

    const fileInput = containerEl.querySelector('#pub-comment-file');
    const fileNameEl = containerEl.querySelector('#pub-comment-file-name');
    if (fileInput && fileNameEl) {
      fileInput.addEventListener('change', () => {
        fileNameEl.textContent = fileInput.files && fileInput.files[0] ? fileInput.files[0].name : '';
      });
    }

    containerEl.querySelector('#btn-post-pub-comment')?.addEventListener('click', async () => {
      const content = pubInput.value.trim();
      if (!content) { if (options.onToast) options.onToast('Write a comment first.'); return; }
      try {
        const created = await window.MeetingCommentApi.createComment(meeting.id, {
          commentType: 'PUBLIC',
          content,
          mentions: mentionCtrl.getMentions()
        });
        if (fileInput && fileInput.files && fileInput.files[0]) {
          await window.MeetingApi.uploadAttachment(meeting.id, fileInput.files[0], created.id);
        }
        if (options.onToast) options.onToast('Public comment posted.');
        if (options.onRefresh) await options.onRefresh();
      } catch (err) {
        if (options.onToast) options.onToast(err.message || 'Failed to post comment');
      }
    });

    const replyControllers = {};
    containerEl.querySelectorAll('[data-toggle-reply]').forEach(btn => {
      btn.addEventListener('click', () => {
        const cid = btn.getAttribute('data-toggle-reply');
        const box = containerEl.querySelector(`#reply-box-${cid}`);
        if (!box) return;
        const show = box.style.display === 'none';
        box.style.display = show ? 'block' : 'none';
        if (show && !replyControllers[cid]) {
          replyControllers[cid] = window.EmployeeMention.attach(
            containerEl.querySelector(`#reply-input-${cid}`),
            containerEl.querySelector(`#reply-chips-${cid}`)
          );
        }
      });
    });

    containerEl.querySelectorAll('[data-cancel-reply]').forEach(btn => {
      btn.addEventListener('click', () => {
        const box = containerEl.querySelector(`#reply-box-${btn.getAttribute('data-cancel-reply')}`);
        if (box) box.style.display = 'none';
      });
    });

    containerEl.querySelectorAll('[data-send-reply]').forEach(btn => {
      btn.addEventListener('click', async () => {
        const cid = btn.getAttribute('data-send-reply');
        const txt = containerEl.querySelector(`#reply-input-${cid}`).value.trim();
        if (!txt) return;
        try {
          await window.MeetingCommentApi.replyToComment(meeting.id, cid, {
            commentType: 'PUBLIC',
            content: txt,
            mentions: replyControllers[cid] ? replyControllers[cid].getMentions() : []
          });
          if (options.onToast) options.onToast('Reply posted.');
          if (options.onRefresh) await options.onRefresh();
        } catch (err) {
          if (options.onToast) options.onToast(err.message || 'Failed to reply');
        }
      });
    });

    containerEl.querySelectorAll('[data-edit-comment]').forEach(btn => {
      btn.addEventListener('click', async () => {
        const cid = btn.getAttribute('data-edit-comment');
        const currentEl = containerEl.querySelector(`[data-body-for="${cid}"]`);
        const updated = window.prompt('Edit your public comment:', currentEl ? currentEl.innerText.trim() : '');
        if (!updated || !updated.trim()) return;
        try {
          await window.MeetingCommentApi.updateComment(meeting.id, cid, { content: updated.trim() });
          if (options.onToast) options.onToast('Comment updated.');
          if (options.onRefresh) await options.onRefresh();
        } catch (err) {
          if (options.onToast) options.onToast(err.message || 'Failed to edit comment');
        }
      });
    });

    containerEl.querySelectorAll('[data-del-comment]').forEach(btn => {
      btn.addEventListener('click', async () => {
        const cid = btn.getAttribute('data-del-comment');
        if (!window.confirm('Delete this comment?')) return;
        try {
          await window.MeetingCommentApi.deleteComment(meeting.id, cid);
          if (options.onToast) options.onToast('Comment deleted.');
          if (options.onRefresh) await options.onRefresh();
        } catch (err) {
          if (options.onToast) options.onToast(err.message || 'Failed to delete comment');
        }
      });
    });
  }

  return { render };
})();
