/**
 * Brick — Personal Conversation Detail Component (conversation-detail.js)
 */
window.PersonalConversationDetail = (function () {
  'use strict';

  function escapeHtml(str) { return window.BrickUtils ? window.BrickUtils.esc(str) : String(str ?? ''); }

  function renderAvatar(name, avatarUrl, initials) {
    if (avatarUrl) {
      return `<img src="${escapeHtml(avatarUrl)}" alt="${escapeHtml(name)}" class="personal-detail-avatar-img">`;
    }
    return `<span class="personal-detail-avatar-initials">${escapeHtml(initials || 'BR')}</span>`;
  }

  function render(container, detail, handlers, draftState = {}) {
    if (!container) return;
    if (!detail || !detail.conversation) {
      container.innerHTML = `
        <div class="personal-detail-empty">
          <div class="personal-detail-empty-eyebrow">MESSAGE DETAILS</div>
          <h3>Select a personal conversation</h3>
          <p>Choose a message from the list or send a new message to collaborate directly with teammates.</p>
          <button type="button" class="personal-new-msg-btn" id="btn-detail-empty-compose">+ New Message</button>
        </div>`;
      container.querySelector('#btn-detail-empty-compose')?.addEventListener('click', handlers.onCompose);
      return;
    }

    const conv = detail.conversation;
    const messages = detail.messages || [];
    const requests = detail.requests || [];
    const participants = detail.participants || [];
    const allAttachments = detail.attachments || [];

    const senderParticipants = participants.filter(p => !p.isCurrentUser);
    const recipientsLabel = participants.map(p => p.isCurrentUser ? `${p.fullName} (You)` : p.fullName).join(', ');

    const relatedBanner = conv.relatedEntityTitle
      ? `<div class="personal-related-banner">
           <div>
             <span class="personal-related-banner-label">RELATED ${escapeHtml((conv.relatedEntityType || 'RECORD').toUpperCase())}</span>
             <strong class="personal-related-banner-title">${escapeHtml(conv.relatedEntityTitle)}</strong>
           </div>
           ${conv.relatedEntityUrl
             ? `<a href="${escapeHtml(conv.relatedEntityUrl)}" class="personal-related-open-btn">Open ${escapeHtml((conv.relatedEntityType || 'record').toLowerCase())} &rarr;</a>`
             : ''}
         </div>`
      : '';

    const requestsHtml = window.PersonalRequestDetails
      ? window.PersonalRequestDetails.renderRequests(requests)
      : '';

    const messagesHtml = messages.map(msg => {
      if (msg.messageType === 'SYSTEM_EVENT') {
        return `
          <div class="personal-msg-system-event">
            <span>${escapeHtml(msg.messageBody)}</span>
            <span class="personal-msg-time">${escapeHtml(msg.timeAgo || '')}</span>
          </div>`;
      }
      const attHtml = window.PersonalAttachments
        ? window.PersonalAttachments.renderAttachmentList(msg.attachments)
        : '';
      return `
        <div class="personal-msg-bubble ${msg.isSentByMe ? 'sent' : 'received'}">
          <div class="personal-msg-head">
            <div class="personal-msg-author">
              <div class="personal-msg-avatar">${renderAvatar(msg.senderName, msg.senderAvatarUrl, msg.senderInitials)}</div>
              <div>
                <div class="personal-msg-author-name">${escapeHtml(msg.senderName)}${msg.isSentByMe ? ' <span class="personal-you-tag">You</span>' : ''}</div>
                <div class="personal-msg-author-meta">${escapeHtml(msg.senderEmail || '')}</div>
              </div>
            </div>
            <span class="personal-msg-time">${escapeHtml(msg.timeAgo || '')}</span>
          </div>
          <div class="personal-msg-text">${escapeHtml(msg.messageBody).replace(/\n/g, '<br>')}</div>
          ${attHtml}
        </div>`;
    }).join('');

    const conversationAttachmentsHtml = allAttachments.length > 0
      ? `<div class="personal-all-attachments">
           <div class="personal-section-mini-title">ALL ATTACHMENTS (${allAttachments.length})</div>
           ${window.PersonalAttachments.renderAttachmentList(allAttachments)}
         </div>`
      : '';

    const headerCounterpart = senderParticipants[0] || participants[0] || {
      fullName: conv.senderName,
      initials: conv.senderInitials,
      avatarUrl: conv.senderAvatarUrl
    };

    const existingReplyDraft = draftState.conversationId === conv.id ? (draftState.replyText || '') : '';

    container.innerHTML = `
      <div class="personal-detail-shell">
        <header class="personal-detail-header">
          <div class="personal-detail-eyebrow-row">
            <span class="section-eyebrow">MESSAGE DETAILS</span>
            <div class="personal-detail-actions">
              <button type="button" class="personal-detail-action-btn" id="btn-personal-toggle-read">
                ${conv.unread ? 'Mark read' : 'Mark unread'}
              </button>
              <button type="button" class="personal-detail-action-btn" id="btn-personal-toggle-archive">
                ${conv.archived ? 'Restore' : 'Archive'}
              </button>
              <div class="personal-more-wrap">
                <button type="button" class="personal-detail-action-btn" id="btn-personal-detail-more" aria-label="More actions">&bull;&bull;&bull;</button>
                <div class="inbox-popover inbox-menu-popover personal-detail-popover" id="personal-detail-more-menu" style="display:none;">
                  <button type="button" class="inbox-menu-item" id="btn-personal-toggle-mute">
                    ${conv.muted ? 'Unmute conversation' : 'Mute conversation'}
                  </button>
                  <button type="button" class="inbox-menu-item" id="btn-personal-copy-link">Copy conversation link</button>
                  <button type="button" class="inbox-menu-item" id="btn-personal-refresh-conv">Refresh thread</button>
                </div>
              </div>
            </div>
          </div>

          <div class="personal-detail-title-row">
            <div class="personal-detail-sender-avatar">
              ${renderAvatar(headerCounterpart.fullName, headerCounterpart.avatarUrl, headerCounterpart.initials)}
            </div>
            <div>
              <h3 class="personal-detail-subject">${escapeHtml(conv.subject)}</h3>
              <div class="personal-detail-participants">
                <span><strong>Participants:</strong> ${escapeHtml(recipientsLabel)}</span>
                <span>&middot;</span>
                <span>${escapeHtml(conv.messageTypeLabel || 'Direct Message')}</span>
              </div>
            </div>
          </div>

          ${relatedBanner}
        </header>

        <div class="personal-detail-scroll">
          ${requestsHtml}
          ${conversationAttachmentsHtml}
          <div class="personal-section-mini-title">CONVERSATION HISTORY (${messages.length})</div>
          <div class="personal-thread-list" id="personal-thread-list">
            ${messagesHtml}
          </div>
        </div>

        <form class="personal-reply-box" id="personal-reply-form">
          <textarea id="personal-reply-input" class="personal-reply-textarea" rows="3"
                    placeholder="Write a reply to this conversation...">${escapeHtml(existingReplyDraft)}</textarea>
          <div class="personal-reply-footer">
            <div id="personal-reply-attach-mount"></div>
            <button type="submit" class="personal-reply-send-btn" id="btn-personal-reply-send">Reply &rarr;</button>
          </div>
        </form>
      </div>`;

    let replyPicker = null;
    if (window.PersonalAttachments) {
      replyPicker = window.PersonalAttachments.createStagedPicker(
        container.querySelector('#personal-reply-attach-mount'),
        'Attach files'
      );
    }

    if (window.PersonalRequestDetails) {
      window.PersonalRequestDetails.bindHandlers(container, handlers.onUpdateRequestStatus);
    }

    container.querySelector('#btn-personal-toggle-read')?.addEventListener('click', () => {
      handlers.onToggleRead(conv.id, !conv.unread);
    });
    container.querySelector('#btn-personal-toggle-archive')?.addEventListener('click', () => {
      handlers.onToggleArchive(conv.id, !conv.archived);
    });

    const moreBtn = container.querySelector('#btn-personal-detail-more');
    const moreMenu = container.querySelector('#personal-detail-more-menu');
    if (moreBtn && moreMenu) {
      moreBtn.addEventListener('click', (e) => {
        e.stopPropagation();
        moreMenu.style.display = moreMenu.style.display === 'flex' ? 'none' : 'flex';
      });
    }
    container.querySelector('#btn-personal-toggle-mute')?.addEventListener('click', () => {
      if (moreMenu) moreMenu.style.display = 'none';
      handlers.onToggleMute(conv.id, !conv.muted);
    });
    container.querySelector('#btn-personal-copy-link')?.addEventListener('click', () => {
      if (moreMenu) moreMenu.style.display = 'none';
      handlers.onCopyLink(conv.id);
    });
    container.querySelector('#btn-personal-refresh-conv')?.addEventListener('click', () => {
      if (moreMenu) moreMenu.style.display = 'none';
      handlers.onRefreshConversation(conv.id);
    });

    const replyInput = container.querySelector('#personal-reply-input');
    if (replyInput) {
      replyInput.addEventListener('input', () => {
        draftState.conversationId = conv.id;
        draftState.replyText = replyInput.value;
      });
    }

    container.querySelector('#personal-reply-form')?.addEventListener('submit', async (e) => {
      e.preventDefault();
      const body = replyInput ? replyInput.value.trim() : '';
      const files = replyPicker ? replyPicker.getFiles() : [];
      if (!body) return;
      draftState.replyText = '';
      await handlers.onSendReply(conv.id, body, files);
    });
  }

  return {
    render
  };
})();
