/**
 * Brick — Personal Conversation List Component (conversation-list.js)
 */
window.PersonalConversationList = (function () {
  'use strict';

  function escapeHtml(str) { return window.BrickUtils ? window.BrickUtils.esc(str) : String(str ?? ''); }

  function avatarMarkup(conv) {
    if (conv.senderAvatarUrl) {
      return `<img src="${escapeHtml(conv.senderAvatarUrl)}" alt="${escapeHtml(conv.senderName)}" class="personal-avatar-img">`;
    }
    return `<span class="personal-avatar-initials">${escapeHtml(conv.senderInitials || 'BR')}</span>`;
  }

  function render(container, state, handlers) {
    if (!container) return;
    const {
      conversations = [],
      counts = {},
      filter = 'ALL',
      relatedType = 'ALL',
      search = '',
      activeConversationId = null
    } = state;

    const primaryFilters = [
      { key: 'ALL', label: 'All', count: counts.all ?? 0 },
      { key: 'UNREAD', label: 'Unread', count: counts.unread ?? 0 },
      { key: 'REQUESTS', label: 'Requests', count: counts.requests ?? 0 },
      { key: 'SENT', label: 'Sent', count: counts.sent ?? 0 },
      { key: 'ARCHIVED', label: 'Archived', count: counts.archived ?? 0 }
    ];

    const secondaryFilters = [
      { key: 'ALL', label: 'All Types' },
      { key: 'DIRECT', label: 'Direct messages' },
      { key: 'PROJECT', label: 'Project-related' },
      { key: 'TASK', label: 'Task-related' },
      { key: 'EMPLOYEE', label: 'Employee-related' },
      { key: 'DEPARTMENT', label: 'Department-related' },
      { key: 'TEAM', label: 'Team-related' }
    ];

    const listHtml = conversations.length === 0
      ? `<div class="personal-empty-list">
           <p>No personal conversations match this view.</p>
           <button type="button" class="personal-empty-compose-btn" id="btn-personal-empty-compose">+ Start a conversation</button>
         </div>`
      : conversations.map(conv => {
          const isSelected = activeConversationId === conv.id;
          const reqBadge = conv.hasRequest
            ? `<span class="personal-type-chip personal-type-chip--request">Request · ${escapeHtml((conv.requestStatus || 'PENDING').replace(/_/g, ' '))}</span>`
            : `<span class="personal-type-chip">${escapeHtml(conv.messageTypeLabel || 'Direct Message')}</span>`;
          const relatedBadge = conv.relatedEntityTitle
            ? `<span class="personal-related-chip">${escapeHtml((conv.relatedEntityType || '') + ': ' + conv.relatedEntityTitle)}</span>`
            : '';
          const attBadge = conv.hasAttachments
            ? `<span class="personal-att-count" title="${conv.attachmentCount} attachment(s)">&#128206; ${conv.attachmentCount}</span>`
            : '';
          const unreadBadge = conv.unread
            ? `<span class="personal-unread-pill">Unread</span>`
            : '';
          const mutedTag = conv.muted ? `<span class="personal-muted-pill">Muted</span>` : '';

          return `
            <div class="personal-conv-card ${conv.unread ? 'unread' : ''} ${isSelected ? 'selected' : ''}"
                 data-conv-id="${escapeHtml(conv.id)}" role="button" tabindex="0">
              <div class="personal-conv-avatar">${avatarMarkup(conv)}</div>
              <div class="personal-conv-body">
                <div class="personal-conv-row-top">
                  <span class="personal-conv-sender">${escapeHtml(conv.senderName)}</span>
                  <span class="personal-conv-time">${escapeHtml(conv.timeAgo || '')}</span>
                </div>
                <div class="personal-conv-subject">${escapeHtml(conv.subject)}</div>
                <div class="personal-conv-preview">${escapeHtml(conv.preview || '')}</div>
                <div class="personal-conv-tags">
                  ${reqBadge}
                  ${relatedBadge}
                  ${attBadge}
                  ${unreadBadge}
                  ${mutedTag}
                </div>
              </div>
            </div>`;
        }).join('');

    container.innerHTML = `
      <div class="personal-list-header">
        <div>
          <span class="section-eyebrow">PERSONAL INBOX</span>
          <h2 class="personal-panel-title">Personal</h2>
          <p class="personal-panel-subtitle">Messages and requests sent directly to you.</p>
        </div>
        <button type="button" class="personal-new-msg-btn" id="btn-personal-new-msg">
          <span>+ New Message</span>
        </button>
      </div>

      <div class="personal-search-wrap">
        <input type="search" id="personal-search-input" class="personal-search-input"
               placeholder="Search people, subject, message or project..."
               value="${escapeHtml(search)}">
      </div>

      <div class="personal-primary-filters">
        ${primaryFilters.map(f => `
          <button type="button" class="personal-filter-btn ${filter === f.key ? 'active' : ''}"
                  data-personal-filter="${f.key}">
            <span>${escapeHtml(f.label)}</span>
            <span class="personal-filter-count">${f.count}</span>
          </button>
        `).join('')}
      </div>

      <div class="personal-secondary-filters">
        ${secondaryFilters.map(sf => `
          <button type="button" class="personal-subfilter-pill ${relatedType === sf.key ? 'active' : ''}"
                  data-personal-related="${sf.key}">
            ${escapeHtml(sf.label)}
          </button>
        `).join('')}
      </div>

      <div class="personal-list-eyebrow">MESSAGES</div>
      <div class="personal-conv-list">
        ${listHtml}
      </div>`;

    container.querySelector('#btn-personal-new-msg')?.addEventListener('click', handlers.onCompose);
    container.querySelector('#btn-personal-empty-compose')?.addEventListener('click', handlers.onCompose);

    const searchInput = container.querySelector('#personal-search-input');
    if (searchInput) {
      searchInput.addEventListener('input', () => handlers.onSearch(searchInput.value));
    }

    container.querySelectorAll('[data-personal-filter]').forEach(btn => {
      btn.addEventListener('click', () => handlers.onFilterChange(btn.getAttribute('data-personal-filter')));
    });

    container.querySelectorAll('[data-personal-related]').forEach(btn => {
      btn.addEventListener('click', () => handlers.onRelatedFilterChange(btn.getAttribute('data-personal-related')));
    });

    container.querySelectorAll('[data-conv-id]').forEach(card => {
      card.addEventListener('click', () => handlers.onSelectConversation(card.getAttribute('data-conv-id')));
    });
  }

  return {
    render
  };
})();
