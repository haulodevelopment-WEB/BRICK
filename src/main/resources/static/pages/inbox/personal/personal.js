/**
 * Brick — Personal Tab Orchestrator (personal.js)
 * Renders two-column Personal workspace inside inbox.html (alongside main left sidebar = 3 columns total).
 */
window.PersonalInbox = (function () {
  'use strict';

  const state = {
    mountEl: null,
    filter: 'ALL',
    relatedType: 'ALL',
    search: '',
    activeConversationId: null,
    conversations: [],
    activeDetail: null,
    counts: {},
    draftState: { conversationId: null, replyText: '' },
    onCountsUpdated: null,
    onToast: null
  };

  let searchDebounce = null;
  let initialized = false;

  function notify(msg) {
    if (typeof state.onToast === 'function') state.onToast(msg);
  }

  function ensureShell() {
    if (!state.mountEl) return;
    if (!state.mountEl.querySelector('.personal-workspace-grid')) {
      state.mountEl.innerHTML = `
        <div class="personal-workspace-grid">
          <section class="personal-list-column" id="personal-list-col" aria-label="Personal Messages List"></section>
          <section class="personal-detail-column" id="personal-detail-col" aria-label="Personal Message Details"></section>
        </div>`;
    }
  }

  async function mount(mountEl, options = {}) {
    state.mountEl = mountEl;
    if (options.onCountsUpdated) state.onCountsUpdated = options.onCountsUpdated;
    if (options.onToast) state.onToast = options.onToast;
    if (options.conversationId) state.activeConversationId = options.conversationId;
    if (options.filter) state.filter = options.filter.toUpperCase();

    ensureShell();
    await reload(false);
    initialized = true;
  }

  async function reload(preserveSelection = true) {
    if (!state.mountEl) return;
    ensureShell();

    // Preserve unsent draft text if user is typing during background SSE/polling update
    const currentInput = state.mountEl.querySelector('#personal-reply-input');
    if (currentInput && state.activeConversationId) {
      state.draftState.conversationId = state.activeConversationId;
      state.draftState.replyText = currentInput.value;
    }

    try {
      const res = await PersonalApi.listConversations({
        filter: state.filter,
        relatedType: state.relatedType,
        q: state.search,
        activeConversationId: preserveSelection ? (state.activeConversationId || '') : ''
      });

      state.conversations = res.conversations || [];
      state.counts = res.counts || {};
      state.activeDetail = res.activeConversation || null;
      if (state.activeDetail?.conversation?.id) {
        state.activeConversationId = state.activeDetail.conversation.id;
      } else if (!preserveSelection) {
        state.activeConversationId = null;
      }

      if (typeof state.onCountsUpdated === 'function' && res.inboxCounts) {
        state.onCountsUpdated(res.inboxCounts);
      }

      renderList();
      renderDetail();
    } catch (err) {
      console.error('Failed to load Personal Inbox:', err);
      notify(err.message || 'Could not load personal conversations');
    }
  }

  async function selectConversation(conversationId, markAsRead = true) {
    if (!conversationId) return;
    state.activeConversationId = conversationId;
    syncUrlParam(conversationId);
    try {
      const detail = await PersonalApi.getConversation(conversationId);
      state.activeDetail = detail;
      if (markAsRead && detail?.conversation?.unread) {
        await PersonalApi.markRead(conversationId);
        await reload(true);
        return;
      }
      renderList();
      renderDetail();
    } catch (err) {
      notify(err.message || 'Failed to open conversation');
    }
  }

  function renderList() {
    const listCol = state.mountEl?.querySelector('#personal-list-col');
    if (!listCol || !window.PersonalConversationList) return;
    window.PersonalConversationList.render(listCol, state, {
      onCompose: openComposer,
      onSearch: (val) => {
        state.search = val.trim();
        clearTimeout(searchDebounce);
        searchDebounce = setTimeout(() => reload(false), 240);
      },
      onFilterChange: (nextFilter) => {
        state.filter = nextFilter;
        reload(false);
      },
      onRelatedFilterChange: (nextRel) => {
        state.relatedType = nextRel;
        reload(false);
      },
      onSelectConversation: (convId) => selectConversation(convId, true)
    });
  }

  function renderDetail() {
    const detailCol = state.mountEl?.querySelector('#personal-detail-col');
    if (!detailCol || !window.PersonalConversationDetail) return;
    window.PersonalConversationDetail.render(detailCol, state.activeDetail, {
      onCompose: openComposer,
      onToggleRead: async (convId, markRead) => {
        try {
          if (markRead) await PersonalApi.markRead(convId);
          else await PersonalApi.markUnread(convId);
          notify(markRead ? 'Marked as read' : 'Marked as unread');
          await reload(true);
        } catch (err) {
          notify(err.message);
        }
      },
      onToggleArchive: async (convId, archive) => {
        try {
          await PersonalApi.archive(convId, archive);
          notify(archive ? 'Conversation archived' : 'Conversation restored');
          await reload(false);
        } catch (err) {
          notify(err.message);
        }
      },
      onToggleMute: async (convId, mute) => {
        try {
          await PersonalApi.mute(convId, mute);
          notify(mute ? 'Conversation muted' : 'Conversation unmuted');
          await reload(true);
        } catch (err) {
          notify(err.message);
        }
      },
      onCopyLink: async (convId) => {
        const link = `${window.location.origin}/pages/inbox/inbox.html?tab=personal&conversationId=${convId}`;
        try {
          await navigator.clipboard.writeText(link);
          notify('Conversation link copied');
        } catch (_) {
          notify(link);
        }
      },
      onRefreshConversation: (convId) => selectConversation(convId, false),
      onSendReply: async (convId, messageBody, files) => {
        try {
          const msg = await PersonalApi.sendReply(convId, { messageBody });
          if (files && files.length > 0 && msg?.id) {
            await PersonalApi.uploadAttachments(convId, msg.id, files);
          }
          notify('Reply sent');
          await reload(true);
        } catch (err) {
          notify(err.message || 'Could not send reply');
        }
      },
      onUpdateRequestStatus: async (requestId, targetStatus, comment) => {
        try {
          await PersonalApi.updateRequestStatus(requestId, targetStatus, comment);
          notify(`Request updated to ${targetStatus.replace(/_/g, ' ').toLowerCase()}`);
          await reload(true);
        } catch (err) {
          notify(err.message || 'Failed to update request status');
        }
      }
    }, state.draftState);
  }

  function openComposer() {
    if (!window.PersonalMessageComposer) return;
    window.PersonalMessageComposer.open({
      onToast: notify,
      onCreated: async (createdDetail) => {
        const newId = createdDetail?.conversation?.id || null;
        if (newId) {
          state.activeConversationId = newId;
          state.filter = createdDetail?.requests?.length > 0 ? 'REQUESTS' : 'SENT';
        }
        await reload(true);
      }
    });
  }

  function syncUrlParam(conversationId) {
    try {
      const url = new URL(window.location.href);
      url.searchParams.set('tab', 'personal');
      if (conversationId) url.searchParams.set('conversationId', conversationId);
      else url.searchParams.delete('conversationId');
      window.history.replaceState({}, '', url.toString());
      if (window.Navbar && typeof window.Navbar.refreshBreadcrumb === 'function') {
        window.Navbar.refreshBreadcrumb();
      }
    } catch (_) {}
  }

  function isMounted() {
    return initialized && Boolean(state.mountEl);
  }

  return {
    mount,
    reload,
    selectConversation,
    openComposer,
    isMounted
  };
})();
