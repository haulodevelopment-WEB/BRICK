/**
 * Brick — Inbox & Notifications Controller (inbox.js)
 * Connects UI to InboxApi (/api/inbox/*) and BrickNotificationPrefs (/api/settings/notifications)
 */
(function () {
  'use strict';

  let currentTab = 'ALL';
  let currentFilter = 'ALL';
  let currentSearch = '';
  let currentCategory = 'ALL';
  let currentPriority = 'ALL';
  let currentSort = 'newest';
  let currentPage = 0;
  let currentSize = 25;
  let activeItemId = null;
  let activeConversationId = null;
  let currentData = null;
  let accumulatedToday = [];
  let accumulatedEarlier = [];
  let showAllRegisterUpdates = false;
  let registerViewMode = localStorage.getItem('brick-inbox-register-view') || 'cards';
  let pendingDecisionType = null;
  let searchDebounce = null;
  let sseSource = null;
  let fallbackTimer = null;

  async function loadFragment(url, mountId) {
    try {
      const res = await fetch(url);
      if (!res.ok) return;
      const html = await res.text();
      const mount = document.getElementById(mountId);
      if (mount) mount.innerHTML = html;
    } catch (_) {}
  }

  async function initPage() {
    await Promise.all([
      loadFragment('/fragments/sidebar/sidebar.html?v=17', 'sidebar-mount'),
      loadFragment('/fragments/navbar/navbar.html', 'navbar-mount')
    ]);
    await loadUserProfile();
    syncFromUrl();
    bindEvents();
    await switchTabView(currentTab, activeConversationId);
    startLiveUpdates();
  }

  function syncFromUrl() {
    const params = new URLSearchParams(window.location.search);
    if (params.get('tab')) currentTab = params.get('tab').toUpperCase();
    if (params.get('filter')) currentFilter = params.get('filter').toUpperCase();
    if (params.get('item')) activeItemId = params.get('item');
    if (params.get('conversationId')) activeConversationId = params.get('conversationId');
    document.querySelectorAll('.inbox-tab').forEach(t => {
      const match = t.dataset.tab === currentTab;
      t.classList.toggle('active', match);
      t.setAttribute('aria-selected', String(match));
    });
    document.querySelectorAll('.filter-pill').forEach(p => {
      p.classList.toggle('active', p.dataset.filter === currentFilter);
    });
  }

  function syncTabInUrl(tabName, conversationId) {
    try {
      const url = new URL(window.location.href);
      url.searchParams.set('tab', tabName.toLowerCase());
      if (tabName === 'PERSONAL' && conversationId) {
        url.searchParams.set('conversationId', conversationId);
      } else if (tabName !== 'PERSONAL') {
        url.searchParams.delete('conversationId');
      }
      window.history.replaceState({}, '', url.toString());
    } catch (_) {}
  }

  async function switchTabView(tabName, conversationId = null) {
    currentTab = tabName || 'ALL';
    document.querySelectorAll('.inbox-tab').forEach(t => {
      const match = t.dataset.tab === currentTab;
      t.classList.toggle('active', match);
      t.setAttribute('aria-selected', String(match));
    });

    const stdGrid = document.getElementById('inbox-grid-container');
    const personalSec = document.getElementById('inbox-personal-section');
    const isPersonal = currentTab === 'PERSONAL';

    if (stdGrid) stdGrid.style.display = isPersonal ? 'none' : 'grid';
    if (personalSec) personalSec.style.display = isPersonal ? 'block' : 'none';

    syncTabInUrl(currentTab, conversationId);

    if (isPersonal && window.PersonalInbox && personalSec) {
      await window.PersonalInbox.mount(personalSec, {
        conversationId: conversationId || activeConversationId,
        onCountsUpdated: renderCounts,
        onToast: showToast
      });
    } else {
      await loadNotifications(activeItemId, false);
    }
    if (window.Navbar && typeof window.Navbar.refreshBreadcrumb === 'function') {
      window.Navbar.refreshBreadcrumb();
    }
  }

  async function loadUserProfile() {
    try {
      const res = await fetch('/api/auth/me', { credentials: 'same-origin' });
      if (res.ok) {
        const raw = await res.json();
        const user = raw?.data ?? raw;
        if (window.Sidebar && typeof Sidebar.init === 'function') Sidebar.init(user);
        if (window.Navbar && typeof Navbar.init === 'function') Navbar.init(user);
      } else {
        if (window.Sidebar && typeof Sidebar.init === 'function') Sidebar.init(null);
        if (window.Navbar && typeof Navbar.init === 'function') Navbar.init(null);
      }
    } catch (_) {
      if (window.Sidebar && typeof Sidebar.init === 'function') Sidebar.init(null);
      if (window.Navbar && typeof Navbar.init === 'function') Navbar.init(null);
    }
  }

  function startLiveUpdates() {
    try {
      sseSource = InboxApi.subscribeStream(() => {
        refreshGently();
      });
    } catch (_) {}
    fallbackTimer = setInterval(() => {
      refreshGently();
    }, 30000);
    window.addEventListener('beforeunload', () => {
      if (sseSource) sseSource.close();
      if (fallbackTimer) clearInterval(fallbackTimer);
    });
  }

  async function refreshGently() {
    const anyModalOpen = Array.from(document.querySelectorAll('.inbox-modal-backdrop'))
      .some(m => m.style.display === 'flex');
    if (anyModalOpen) {
      try {
        const summary = await InboxApi.getSummary();
        renderCounts(summary);
      } catch (_) {}
      return;
    }
    if (currentTab === 'PERSONAL' && window.PersonalInbox?.isMounted()) {
      await window.PersonalInbox.reload(true);
      return;
    }
    await loadNotifications(activeItemId, false, { preservePagination: true });
  }

  function closePopovers() {
    ['inbox-filters-popover', 'inbox-more-popover', 'focus-context-menu'].forEach(id => {
      const el = document.getElementById(id);
      if (el) el.style.display = 'none';
    });
  }

  function openModal(id) {
    const el = document.getElementById(id);
    if (el) {
      el.style.display = 'flex';
      el.setAttribute('aria-hidden', 'false');
    }
  }

  function closeModal(id) {
    const el = document.getElementById(id);
    if (el) {
      el.style.display = 'none';
      el.setAttribute('aria-hidden', 'true');
    }
  }

  function bindEvents() {
    document.addEventListener('click', (e) => {
      if (!e.target.closest('.inbox-toolbar-actions') && !e.target.closest('.focus-card-header')) {
        closePopovers();
      }
    });

    document.querySelectorAll('[data-close-inbox-modal]').forEach(btn => {
      btn.addEventListener('click', () => closeModal(btn.getAttribute('data-close-inbox-modal')));
    });

    // Primary Tabs
    document.querySelectorAll('.inbox-tab').forEach(tab => {
      tab.addEventListener('click', () => {
        currentPage = 0;
        switchTabView(tab.dataset.tab, null);
      });
    });

    // Filter Pills
    document.querySelectorAll('.filter-pill').forEach(pill => {
      pill.addEventListener('click', () => {
        document.querySelectorAll('.filter-pill').forEach(p => p.classList.remove('active'));
        pill.classList.add('active');
        currentFilter = pill.dataset.filter;
        currentPage = 0;
        loadNotifications(null, false);
      });
    });

    // Header Search Toggle & Input
    const searchBtn = document.getElementById('btn-inbox-search');
    const searchBox = document.getElementById('inbox-search-box');
    const searchInput = document.getElementById('inbox-search-input');
    const clearSearchBtn = document.getElementById('btn-clear-search');
    if (searchBtn && searchBox && searchInput) {
      searchBtn.addEventListener('click', () => {
        const isVisible = searchBox.style.display === 'flex';
        searchBox.style.display = isVisible ? 'none' : 'flex';
        if (!isVisible) searchInput.focus();
      });
      searchInput.addEventListener('input', () => {
        clearTimeout(searchDebounce);
        searchDebounce = setTimeout(() => {
          currentSearch = searchInput.value.trim();
          currentPage = 0;
          loadNotifications(null, false);
        }, 260);
      });
    }
    if (clearSearchBtn && searchInput) {
      clearSearchBtn.addEventListener('click', () => {
        searchInput.value = '';
        currentSearch = '';
        currentPage = 0;
        loadNotifications(null, false);
      });
    }

    // Header Filters Popover
    const filtersBtn = document.getElementById('btn-inbox-filters');
    const filtersPopover = document.getElementById('inbox-filters-popover');
    if (filtersBtn && filtersPopover) {
      filtersBtn.addEventListener('click', (e) => {
        e.stopPropagation();
        const open = filtersPopover.style.display === 'flex';
        closePopovers();
        filtersPopover.style.display = open ? 'none' : 'flex';
      });
    }

    ['select-structured-category', 'select-priority-filter', 'select-sort-order'].forEach(selId => {
      const sel = document.getElementById(selId);
      if (!sel) return;
      sel.addEventListener('change', () => {
        currentCategory = document.getElementById('select-structured-category').value;
        currentPriority = document.getElementById('select-priority-filter').value;
        currentSort = document.getElementById('select-sort-order').value;
        currentPage = 0;
        loadNotifications(null, false);
      });
    });

    const resetFiltersBtn = document.getElementById('btn-reset-filters');
    if (resetFiltersBtn) resetFiltersBtn.addEventListener('click', resetAllFilters);

    // Header More Actions Popover
    const moreBtn = document.getElementById('btn-inbox-more');
    const morePopover = document.getElementById('inbox-more-popover');
    if (moreBtn && morePopover) {
      moreBtn.addEventListener('click', (e) => {
        e.stopPropagation();
        const open = morePopover.style.display === 'flex';
        closePopovers();
        morePopover.style.display = open ? 'none' : 'flex';
      });
    }

    const menuMarkAll = document.getElementById('menu-mark-all-read');
    if (menuMarkAll) menuMarkAll.addEventListener('click', () => { closePopovers(); handleMarkAllRead(); });

    const menuArchiveRead = document.getElementById('menu-archive-read');
    if (menuArchiveRead) menuArchiveRead.addEventListener('click', async () => {
      closePopovers();
      try {
        const res = await InboxApi.archiveAllRead();
        showToast(res.message || 'Read items archived');
        await loadNotifications(null, false);
      } catch (err) {
        showToast(err.message);
      }
    });

    const menuNeedsAction = document.getElementById('menu-open-needs-action');
    if (menuNeedsAction) menuNeedsAction.addEventListener('click', () => {
      window.location.href = '/pages/inbox/needs-action/needs-action.html';
    });

    const menuDeadlines = document.getElementById('menu-open-deadlines');
    if (menuDeadlines) menuDeadlines.addEventListener('click', () => {
      window.location.href = '/pages/inbox/deadlines/deadlines.html';
    });

    const menuPrefs = document.getElementById('menu-open-prefs');
    if (menuPrefs) menuPrefs.addEventListener('click', () => { closePopovers(); openPreferencesModal(); });

    const menuClear = document.getElementById('menu-clear-filters');
    if (menuClear) menuClear.addEventListener('click', () => { closePopovers(); resetAllFilters(); });

    const menuRefresh = document.getElementById('menu-refresh-inbox');
    if (menuRefresh) menuRefresh.addEventListener('click', () => { closePopovers(); loadNotifications(activeItemId, false); });

    // View All -> Needs Action dedicated page
    const viewAllBtn = document.getElementById('btn-view-all-attention');
    if (viewAllBtn) {
      viewAllBtn.addEventListener('click', () => {
        window.location.href = '/pages/inbox/needs-action/needs-action.html';
      });
    }

    // Mark All Read button
    const markAllBtn = document.getElementById('btn-mark-all-read');
    if (markAllBtn) markAllBtn.addEventListener('click', handleMarkAllRead);

    // Cards / Table View Toggle
    const syncViewToggleUI = () => {
      document.getElementById('btn-register-view-cards')?.classList.toggle('active', registerViewMode === 'cards');
      document.getElementById('btn-register-view-table')?.classList.toggle('active', registerViewMode === 'table');
    };
    syncViewToggleUI();
    document.getElementById('btn-register-view-cards')?.addEventListener('click', () => {
      registerViewMode = 'cards';
      localStorage.setItem('brick-inbox-register-view', 'cards');
      syncViewToggleUI();
      renderRegister(accumulatedToday, accumulatedEarlier);
    });
    document.getElementById('btn-register-view-table')?.addEventListener('click', () => {
      registerViewMode = 'table';
      localStorage.setItem('brick-inbox-register-view', 'table');
      syncViewToggleUI();
      renderRegister(accumulatedToday, accumulatedEarlier);
    });

    // Load More / Read More Toggle
    const loadMoreBtn = document.getElementById('btn-load-more');
    if (loadMoreBtn) {
      loadMoreBtn.addEventListener('click', () => {
        const totalLoaded = accumulatedToday.length + accumulatedEarlier.length;
        if (!showAllRegisterUpdates && totalLoaded > 4) {
          showAllRegisterUpdates = true;
          renderRegister(accumulatedToday, accumulatedEarlier);
        } else if (currentData && currentData.hasMore) {
          showAllRegisterUpdates = true;
          currentPage += 1;
          loadNotifications(activeItemId, true);
        } else if (showAllRegisterUpdates && totalLoaded > 4) {
          showAllRegisterUpdates = false;
          renderRegister(accumulatedToday, accumulatedEarlier);
        }
      });
    }

    // Action in Focus Context Menu
    const focusMoreBtn = document.getElementById('btn-focus-more');
    const focusMenu = document.getElementById('focus-context-menu');
    if (focusMoreBtn && focusMenu) {
      focusMoreBtn.addEventListener('click', (e) => {
        e.stopPropagation();
        if (!currentData?.activeItem) return;
        const open = focusMenu.style.display === 'flex';
        closePopovers();
        focusMenu.style.display = open ? 'none' : 'flex';
      });
    }

    document.getElementById('ctx-toggle-read')?.addEventListener('click', async () => {
      closePopovers();
      const item = currentData?.activeItem;
      if (!item) return;
      if (item.read) await InboxApi.markUnread(item.id);
      else await InboxApi.markRead(item.id);
      await loadNotifications(item.id, false);
    });

    document.getElementById('ctx-toggle-follow')?.addEventListener('click', async () => {
      closePopovers();
      const item = currentData?.activeItem;
      if (!item) return;
      const eType = item.entityType || (item.projectId ? 'PROJECT' : null);
      const eId = item.entityId || item.projectId;
      if (!eType || !eId) {
        showToast('No linked record available to follow.');
        return;
      }
      if (item.isFollowing) {
        await InboxApi.unfollowEntity(eType, eId);
        showToast('Unfollowed record');
      } else {
        await InboxApi.followEntity({ entityType: eType, entityId: eId, entityTitle: item.projectTitle || item.title });
        showToast('Following updates for this record');
      }
      await loadNotifications(item.id, false);
    });

    document.getElementById('ctx-snooze')?.addEventListener('click', () => {
      closePopovers();
      if (currentData?.activeItem) openModal('modal-inbox-snooze');
    });

    document.getElementById('ctx-mute-thread')?.addEventListener('click', () => {
      closePopovers();
      openMuteOrUnmuteFlow();
    });

    document.getElementById('ctx-toggle-archive')?.addEventListener('click', async () => {
      closePopovers();
      const item = currentData?.activeItem;
      if (!item) return;
      if (item.archived) await InboxApi.restore(item.id);
      else await InboxApi.archive(item.id);
      showToast(item.archived ? 'Notification restored' : 'Notification archived');
      await loadNotifications(null, false);
    });

    document.getElementById('ctx-open-record')?.addEventListener('click', () => {
      closePopovers();
      const url = currentData?.activeItem?.actionUrl;
      if (url && url !== '#') window.location.href = url;
      else showToast('No external record URL linked.');
    });

    document.getElementById('ctx-copy-link')?.addEventListener('click', async () => {
      closePopovers();
      const id = currentData?.activeItem?.id;
      if (!id) return;
      const link = `${window.location.origin}/pages/inbox/inbox.html?item=${id}`;
      try {
        await navigator.clipboard.writeText(link);
        showToast('Notification link copied');
      } catch (_) {
        showToast(link);
      }
    });

    // Focus Decision Buttons
    document.getElementById('btn-focus-approve')?.addEventListener('click', () => openDecisionModal('APPROVE'));
    document.getElementById('btn-focus-changes')?.addEventListener('click', () => openDecisionModal('REQUEST_CHANGES'));
    document.getElementById('btn-focus-reject')?.addEventListener('click', () => openDecisionModal('REJECT'));

    document.getElementById('btn-confirm-decision')?.addEventListener('click', submitDecision);

    const focusActionBtn = document.getElementById('btn-focus-action');
    if (focusActionBtn) {
      focusActionBtn.addEventListener('click', () => {
        const item = currentData?.activeItem;
        if (!item) return;
        if (item.actionUrl && item.actionUrl.includes('tab=personal')) {
          const url = new URL(item.actionUrl, window.location.origin);
          const convId = url.searchParams.get('conversationId') || item.threadId || item.entityId;
          activeConversationId = convId;
          switchTabView('PERSONAL', convId);
          return;
        }
        openDetailDrawer(item);
      });
    }

    // Notification Controls Card
    document.getElementById('btn-control-snooze')?.addEventListener('click', async () => {
      const item = currentData?.activeItem;
      if (!item) return;
      if (item.snoozed) {
        await InboxApi.unsnooze(item.id);
        showToast('Snooze cleared');
        await loadNotifications(null, false);
      } else {
        openModal('modal-inbox-snooze');
      }
    });

    document.querySelectorAll('[data-snooze-preset]').forEach(btn => {
      btn.addEventListener('click', async () => {
        const item = currentData?.activeItem;
        if (!item) return;
        try {
          await InboxApi.snooze(item.id, { preset: btn.getAttribute('data-snooze-preset') });
          closeModal('modal-inbox-snooze');
          showToast('Notification snoozed');
          await loadNotifications(null, false);
        } catch (err) {
          showToast(err.message);
        }
      });
    });

    document.getElementById('btn-snooze-custom-apply')?.addEventListener('click', async () => {
      const item = currentData?.activeItem;
      const val = document.getElementById('snooze-custom-input')?.value;
      if (!item || !val) {
        showToast('Please select a future date and time');
        return;
      }
      try {
        await InboxApi.snooze(item.id, { preset: 'CUSTOM', snoozedUntil: new Date(val).toISOString() });
        closeModal('modal-inbox-snooze');
        showToast('Notification snoozed');
        await loadNotifications(null, false);
      } catch (err) {
        showToast(err.message);
      }
    });

    document.getElementById('btn-control-mute')?.addEventListener('click', openMuteOrUnmuteFlow);
    document.getElementById('btn-confirm-mute-thread')?.addEventListener('click', confirmMuteThread);
    document.getElementById('btn-control-preferences')?.addEventListener('click', openPreferencesModal);

    // Drawer handlers
    document.getElementById('btn-close-drawer')?.addEventListener('click', closeDetailDrawer);
    document.getElementById('drawer-backdrop')?.addEventListener('click', closeDetailDrawer);
    document.addEventListener('keydown', (e) => {
      if (e.key === 'Escape') {
        closeDetailDrawer();
        closePopovers();
        ['modal-inbox-snooze', 'modal-inbox-mute', 'modal-inbox-decision', 'modal-inbox-prefs', 'modal-personal-compose'].forEach(closeModal);
      }
    });

    document.getElementById('btn-drawer-primary')?.addEventListener('click', async () => {
      if (!activeItemId) return;
      try {
        await InboxApi.executeItemAction(activeItemId, 'APPROVED', '');
        closeDetailDrawer();
        showToast('Action completed and moved to history');
        await loadNotifications(activeItemId, false);
      } catch (err) {
        showToast(err.message);
      }
    });

    document.getElementById('btn-drawer-read')?.addEventListener('click', async () => {
      if (!activeItemId) return;
      await InboxApi.markRead(activeItemId);
      closeDetailDrawer();
      await loadNotifications(activeItemId, false);
    });

    document.getElementById('btn-drawer-archive')?.addEventListener('click', async () => {
      if (!activeItemId) return;
      await InboxApi.archive(activeItemId);
      closeDetailDrawer();
      await loadNotifications(null, false);
    });
  }

  function resetAllFilters() {
    currentTab = 'ALL';
    currentFilter = 'ALL';
    currentSearch = '';
    currentCategory = 'ALL';
    currentPriority = 'ALL';
    currentSort = 'newest';
    currentPage = 0;
    const sInput = document.getElementById('inbox-search-input');
    if (sInput) sInput.value = '';
    const cSel = document.getElementById('select-structured-category');
    if (cSel) cSel.value = 'ALL';
    const pSel = document.getElementById('select-priority-filter');
    if (pSel) pSel.value = 'ALL';
    const soSel = document.getElementById('select-sort-order');
    if (soSel) soSel.value = 'newest';
    document.querySelectorAll('.inbox-tab').forEach(t => t.classList.toggle('active', t.dataset.tab === 'ALL'));
    document.querySelectorAll('.filter-pill').forEach(p => p.classList.toggle('active', p.dataset.filter === 'ALL'));
    switchTabView('ALL', null);
  }

  async function handleMarkAllRead() {
    const unreadInView = currentData?.counts?.unread || 0;
    if (unreadInView > 20 && !confirm(`Mark ${unreadInView} matching unread notifications as read?`)) {
      return;
    }
    try {
      const res = await InboxApi.markAllRead({
        tab: currentTab,
        filter: currentFilter,
        q: currentSearch,
        category: currentCategory,
        priority: currentPriority
      });
      showToast(res.message || 'Marked matching items as read');
      await loadNotifications(activeItemId, false);
    } catch (err) {
      showToast(err.message);
    }
  }

  async function openMuteOrUnmuteFlow() {
    const item = currentData?.activeItem;
    if (!item) return;
    const threadId = item.threadId || item.id;
    if (item.muted) {
      await InboxApi.unmuteThread(threadId);
      showToast('Thread unmuted');
      await loadNotifications(item.id, false);
    } else {
      document.getElementById('mute-modal-title').textContent = `Mute "${item.title}"?`;
      openModal('modal-inbox-mute');
    }
  }

  async function confirmMuteThread() {
    const item = currentData?.activeItem;
    if (!item) return;
    const threadId = item.threadId || item.id;
    try {
      await InboxApi.muteThread(threadId, {
        threadTitle: item.title,
        entityType: item.entityType,
        entityId: item.entityId
      });
      closeModal('modal-inbox-mute');
      showToast('Thread muted');
      await loadNotifications(item.id, false);
    } catch (err) {
      showToast(err.message);
    }
  }

  function openPreferencesModal() {
    openModal('modal-inbox-prefs');
    const mount = document.getElementById('inbox-prefs-mount');
    if (window.BrickNotificationPrefs && mount) {
      window.BrickNotificationPrefs.mount(mount, {
        compact: true,
        fullPageUrl: '/pages/settings/notifications/notifications.html',
        onToast: showToast,
        onSaved: () => loadNotifications(activeItemId, false)
      });
    }
  }

  function openDecisionModal(type) {
    pendingDecisionType = type;
    const item = currentData?.activeItem;
    if (!item) return;
    const titles = {
      APPROVE: 'Approve Request',
      REJECT: 'Reject Request (Reason Required)',
      REQUEST_CHANGES: 'Request Changes (Details Required)'
    };
    document.getElementById('decision-modal-title').textContent = titles[type] || 'Decision';
    const textarea = document.getElementById('decision-comment-input');
    if (textarea) textarea.value = '';
    openModal('modal-inbox-decision');
  }

  async function submitDecision() {
    const item = currentData?.activeItem;
    if (!item || !pendingDecisionType) return;
    const comment = document.getElementById('decision-comment-input')?.value?.trim() || '';
    if ((pendingDecisionType === 'REJECT' || pendingDecisionType === 'REQUEST_CHANGES') && !comment) {
      showToast('Please enter a comment or reason before submitting.');
      return;
    }
    try {
      if (item.action && item.action.id) {
        if (pendingDecisionType === 'APPROVE') await InboxApi.approveAction(item.action.id, comment);
        else if (pendingDecisionType === 'REJECT') await InboxApi.rejectAction(item.action.id, comment);
        else await InboxApi.requestChanges(item.action.id, comment);
      } else {
        await InboxApi.executeItemAction(item.id, pendingDecisionType, comment);
      }
      closeModal('modal-inbox-decision');
      showToast('Action completed and moved to Updates history');
      await loadNotifications(item.id, false);
    } catch (err) {
      showToast(err.message);
    }
  }

  async function loadNotifications(preserveActiveId, append, opts = {}) {
    const preservePagination = !!opts.preservePagination && !append;
    try {
      const data = await InboxApi.getInbox({
        tab: currentTab,
        filter: currentFilter,
        q: currentSearch,
        category: currentCategory,
        priority: currentPriority,
        sort: currentSort,
        page: preservePagination ? 0 : currentPage,
        size: preservePagination ? (currentPage + 1) * currentSize : currentSize,
        activeItemId: preserveActiveId || ''
      });
      currentData = data;
      renderCounts(data.counts);
      renderAttentionQueue(data.attentionQueue);

      if (append) {
        accumulatedToday = accumulatedToday.concat(data.updatesToday || []);
        accumulatedEarlier = accumulatedEarlier.concat(data.updatesEarlier || []);
      } else {
        if (!preservePagination) showAllRegisterUpdates = false;
        accumulatedToday = data.updatesToday || [];
        accumulatedEarlier = data.updatesEarlier || [];
      }
      renderRegister(accumulatedToday, accumulatedEarlier);

      if (data.activeItem) {
        activeItemId = data.activeItem.id;
        renderActionInFocus(data.activeItem);
      } else if (!append) {
        activeItemId = null;
        renderActionInFocus(null);
      }
    } catch (err) {
      console.error('Failed to load inbox:', err);
    }
  }

  async function selectItem(item) {
    activeItemId = item.id;
    document.querySelectorAll('.attention-item-card, .register-item-row')
      .forEach(el => el.classList.toggle('active-selected', el.dataset.id === item.id));
    try {
      const detail = await InboxApi.getNotificationDetail(item.id);
      if (currentData) currentData.activeItem = detail;
      renderActionInFocus(detail);
      if (!detail.read) {
        await InboxApi.markRead(detail.id);
        const summary = await InboxApi.getSummary();
        renderCounts(summary);
      }
    } catch (err) {
      renderActionInFocus(item);
      showToast(err.message);
    }
  }

  function renderCounts(counts) {
    if (!counts) return;
    const set = (id, val) => { const el = document.getElementById(id); if (el) el.textContent = val ?? 0; };
    set('inbox-total-count', counts.unread ?? counts.all ?? 0);
    set('badge-all', counts.all);
    set('badge-needs-action', counts.needsAction);
    set('badge-updates', counts.updates);
    set('badge-personal', counts.personal);
    set('badge-archived', counts.archived);
    set('pill-count-all', counts.all);
    set('pill-count-unread', counts.unread);
    set('pill-count-mentions', counts.mentions);
    set('pill-count-following', counts.following);
    set('pill-count-snoozed', counts.snoozed);

    const attentionSub = document.getElementById('attention-hero-subtitle');
    if (attentionSub) {
      const count = counts.needsAction || 0;
      attentionSub.textContent = count === 0
        ? 'No requests waiting for a response.'
        : (count === 1 ? 'One request is waiting for a response.' : `${count} requests are waiting for a response.`);
    }

    const sideBadge = document.getElementById('sidebar-inbox-count');
    if (sideBadge) {
      const unread = Number(counts.unread || 0);
      sideBadge.textContent = unread;
      sideBadge.style.display = unread > 0 ? 'inline-block' : 'none';
    }
    const topBell = document.getElementById('topbar-bell-count');
    if (topBell) {
      const unread = Number(counts.unread || 0);
      topBell.textContent = unread > 99 ? '99+' : unread;
      topBell.style.display = unread > 0 ? 'inline-flex' : 'none';
    }
  }

  function renderAttentionQueue(items) {
    const container = document.getElementById('attention-cards-container');
    const section = document.getElementById('attention-queue-section');
    if (!container || !section) return;

    if (!items || items.length === 0) {
      if (currentTab === 'NEEDS_ACTION' || currentTab === 'ALL') {
        section.style.display = 'flex';
        container.innerHTML = '<div style="padding: 16px; font-size: 13px; color: var(--dash-text-muted);">No actionable requests at this moment.</div>';
      } else {
        section.style.display = 'none';
      }
      return;
    }

    section.style.display = 'flex';
    container.innerHTML = items.map((item, index) => {
      const pastel = index === 0 ? 'attention-row-highlight-peach' : index === 1 ? 'attention-row-blue-icon' : 'attention-row-purple-icon';
      const selected = activeItemId === item.id ? 'active-selected' : '';
      return `
        <div class="attention-item-card ${pastel} ${selected}" data-id="${item.id}" role="button" tabindex="0">
          <div class="attention-card-left">
            <div class="attention-icon-box"><span style="font-size:11px;font-weight:900;">!</span></div>
            <div class="attention-card-text">
              <span class="attention-card-title">${escapeHtml(item.title)}</span>
              <span class="attention-card-subtitle">${escapeHtml((item.structuredCategory || 'TASKS') + ' · ' + (item.subtitle || item.dueDateStr || ''))}</span>
            </div>
          </div>
          <span class="attention-arrow">&rarr;</span>
        </div>`;
    }).join('');

    container.querySelectorAll('.attention-item-card').forEach(card => {
      card.addEventListener('click', () => {
        const item = items.find(i => i.id === card.dataset.id);
        if (item) selectItem(item);
      });
      card.addEventListener('dblclick', () => {
        const item = items.find(i => i.id === card.dataset.id);
        if (item) openDetailDrawer(item);
      });
    });
  }

  function renderRegister(todayItems, earlierItems) {
    const todayContainer = document.getElementById('timeline-items-today');
    const earlierContainer = document.getElementById('timeline-items-earlier');
    const groupToday = document.getElementById('group-today');
    const groupEarlier = document.getElementById('group-earlier');

    const allToday = todayItems || [];
    const allEarlier = earlierItems || [];
    const totalCount = allToday.length + allEarlier.length;

    const visibleToday = showAllRegisterUpdates ? allToday : allToday.slice(0, 4);
    const remainingBudget = showAllRegisterUpdates ? allEarlier.length : Math.max(0, 4 - visibleToday.length);
    const visibleEarlier = showAllRegisterUpdates ? allEarlier : allEarlier.slice(0, remainingBudget);

    const hasToday = visibleToday.length > 0;
    const hasEarlier = visibleEarlier.length > 0;
    let tableEl = document.getElementById('register-table-view');

    if (registerViewMode === 'table') {
      if (groupToday) groupToday.style.display = 'none';
      if (groupEarlier) groupEarlier.style.display = 'none';
      if (!tableEl) {
        tableEl = document.createElement('div');
        tableEl.id = 'register-table-view';
        tableEl.className = 'register-table-wrap';
        document.getElementById('register-timeline-container')?.appendChild(tableEl);
      }
      const combinedVisible = [
        ...visibleToday.map(i => ({ ...i, _groupLabel: 'Today' })),
        ...visibleEarlier.map(i => ({ ...i, _groupLabel: 'Earlier' }))
      ];
      if (combinedVisible.length > 0) {
        tableEl.style.display = 'block';
        tableEl.innerHTML = `
          <table class="register-table">
            <thead>
              <tr>
                <th>From</th>
                <th>Category</th>
                <th>Update</th>
                <th>Project / Source</th>
                <th>Time</th>
                <th>State</th>
                <th></th>
              </tr>
            </thead>
            <tbody>
              ${combinedVisible.map(renderRegisterTableRow).join('')}
            </tbody>
          </table>`;
      } else {
        tableEl.style.display = 'none';
        tableEl.innerHTML = '';
      }
    } else {
      if (tableEl) tableEl.style.display = 'none';
      if (groupToday) {
        groupToday.style.display = hasToday ? 'flex' : 'none';
        if (todayContainer) todayContainer.innerHTML = hasToday ? visibleToday.map((item, idx) => renderRegisterRow(item, idx)).join('') : '';
      }
      if (groupEarlier) {
        groupEarlier.style.display = hasEarlier ? 'flex' : 'none';
        if (earlierContainer) earlierContainer.innerHTML = hasEarlier ? visibleEarlier.map((item, idx) => renderRegisterRow(item, visibleToday.length + idx)).join('') : '';
      }
    }

    const loadMoreWrap = document.getElementById('inbox-load-more-wrap');
    const loadMoreBtn = document.getElementById('btn-load-more');
    if (loadMoreWrap && loadMoreBtn) {
      const hiddenCount = Math.max(0, totalCount - (visibleToday.length + visibleEarlier.length));
      if (!showAllRegisterUpdates && (hiddenCount > 0 || (currentData && currentData.hasMore))) {
        loadMoreWrap.style.display = 'block';
        loadMoreBtn.textContent = hiddenCount > 0 ? `Read more (${hiddenCount} more)` : 'Read more...';
      } else if (currentData && currentData.hasMore) {
        loadMoreWrap.style.display = 'block';
        loadMoreBtn.textContent = 'Load older notifications';
      } else if (showAllRegisterUpdates && totalCount > 4) {
        loadMoreWrap.style.display = 'block';
        loadMoreBtn.textContent = 'Show less';
      } else {
        loadMoreWrap.style.display = 'none';
      }
    }

    let emptyEl = document.getElementById('register-empty-msg');
    if (!hasToday && !hasEarlier) {
      if (!emptyEl) {
        emptyEl = document.createElement('div');
        emptyEl.id = 'register-empty-msg';
        emptyEl.style.cssText = 'padding: 24px 16px; font-size: 13px; color: var(--dash-text-muted); text-align: center;';
        emptyEl.textContent = 'No notifications match your current filters.';
        document.getElementById('register-timeline-container')?.appendChild(emptyEl);
      } else {
        emptyEl.style.display = 'block';
      }
    } else if (emptyEl) {
      emptyEl.style.display = 'none';
    }

    const allItems = [...(todayItems || []), ...(earlierItems || [])];
    document.querySelectorAll('[data-toggle-read-id]').forEach(btn => {
      btn.addEventListener('click', async (e) => {
        e.stopPropagation();
        const id = btn.dataset.toggleReadId;
        const item = allItems.find(i => i.id === id);
        if (!item) return;
        const nextRead = btn.dataset.readState !== 'read';
        try {
          if (nextRead) {
            await InboxApi.markRead(id);
          } else {
            await InboxApi.markUnread(id);
          }
          item.read = nextRead;
          if (currentData && currentData.activeItem && currentData.activeItem.id === id) {
            currentData.activeItem.read = nextRead;
            renderActionInFocus(currentData.activeItem);
          }
          const summary = await InboxApi.getSummary();
          renderCounts(summary);
          renderRegister(accumulatedToday, accumulatedEarlier);
          showToast(nextRead ? 'Marked as read' : 'Marked as unread');
        } catch (err) {
          showToast(err.message || 'Could not update read state');
        }
      });
    });

    document.querySelectorAll('.register-item-row').forEach(row => {
      row.addEventListener('click', () => {
        const item = allItems.find(i => i.id === row.dataset.id);
        if (item) selectItem(item);
      });
      row.addEventListener('dblclick', () => {
        const item = allItems.find(i => i.id === row.dataset.id);
        if (item) openDetailDrawer(item);
      });
    });
  }

  function renderRegisterTableRow(item) {
    const isSelected = activeItemId === item.id ? 'active-selected' : '';
    const isUnread = !item.read ? 'unread' : '';
    const initials = escapeHtml(item.requesterInitials || 'BR');
    const sourceText = item.projectTitle || item.subtitle || 'Workspace';
    return `
      <tr class="register-item-row ${isUnread} ${isSelected}" data-id="${item.id}" role="button" tabindex="0">
        <td>
          <div style="display:flex;align-items:center;gap:8px;white-space:nowrap;">
            <span class="register-avatar" style="width:28px;height:28px;font-size:11px;">${initials}</span>
            <span style="font-weight:700;">${escapeHtml(item.requesterName || item._groupLabel || 'System')}</span>
          </div>
        </td>
        <td><span class="reg-cat-tag">${escapeHtml(item.structuredCategory || 'SYSTEM')}</span></td>
        <td style="font-weight:600;">${escapeHtml(item.title)}</td>
        <td style="color:var(--dash-text-muted);">${escapeHtml(sourceText)}</td>
        <td style="white-space:nowrap;color:var(--dash-text-muted);">${escapeHtml(item.timeAgo || item._groupLabel || '')}</td>
        <td>${!item.read ? '<span class="unread-dot" title="Unread"></span>' : '<span style="font-size:11px;color:var(--dash-text-muted);">Read</span>'}</td>
        <td style="text-align:right;"><span class="register-arrow">&rarr;</span></td>
      </tr>`;
  }

  function renderRegisterRow(item, idx = 0) {
    const isSelected = activeItemId === item.id ? 'active-selected' : '';
    const isUnread = !item.read ? 'unread' : '';
    const numStr = String((idx || 0) + 1).padStart(2, '0');
    const initials = escapeHtml(item.requesterInitials || 'BR');
    const catLabel = escapeHtml(item.structuredCategory || 'SYSTEM');
    const statePill = !item.read
      ? `<span class="reg-card-pill"><span class="reg-card-pill-dot"></span><span>UNREAD</span></span>`
      : `<span class="reg-card-pill is-read"><span class="reg-card-pill-dot"></span><span>READ</span></span>`;
    const descText = item.description || item.quote || item.subtitle || 'Workspace update notification';
    const metaSource = item.projectTitle || item.subtitle || 'Workspace';
    const metaTime = item.timeAgo || '';

    return `
      <article class="register-item-row register-item-card ${isUnread} ${isSelected}" data-id="${item.id}" role="button" tabindex="0">
        <div>
          <div class="reg-card-top">
            <div class="reg-card-badges">
              <span class="reg-card-index">${numStr}</span>
              ${statePill}
              <span class="reg-card-cat">${catLabel}</span>
            </div>
            <span class="register-arrow" aria-hidden="true">•••</span>
          </div>
          <h3 class="reg-card-title" style="margin-top:10px;">${escapeHtml(item.title)}</h3>
          <p class="reg-card-desc" style="margin-top:6px;">${escapeHtml(descText)}</p>
        </div>
        <div class="reg-card-footer">
          <div class="reg-card-meta-left">
            <span class="reg-card-meta-item">${escapeHtml(metaSource)}</span>
            ${metaTime ? `<span>|</span><span class="reg-card-meta-item">${escapeHtml(metaTime)}</span>` : ''}
          </div>
          <div class="reg-card-footer-right">
            <button type="button" class="reg-card-read-btn ${item.read ? 'is-read' : ''}" data-toggle-read-id="${item.id}" data-read-state="${item.read ? 'read' : 'unread'}">${item.read ? '✓ Read' : 'Mark as read'}</button>
            <span class="register-avatar" style="width:26px;height:26px;font-size:10.5px;flex-shrink:0;">${initials}</span>
          </div>
        </div>
      </article>`;
  }

  function renderActionInFocus(item) {
    const setDisplay = (id, disp) => { const el = document.getElementById(id); if (el) el.style.display = disp; };
    const setText = (id, txt) => { const el = document.getElementById(id); if (el) el.textContent = txt ?? ''; };

    if (!item) {
      setText('focus-item-title', 'No item selected');
      setDisplay('focus-item-due', 'none');
      setDisplay('focus-badges-row', 'none');
      setText('focus-item-desc', 'Select any item from Attention Queue or Notification Register.');
      setDisplay('focus-meta-list', 'none');
      setDisplay('focus-history-block', 'none');
      setDisplay('focus-decision-buttons', 'none');
      setDisplay('btn-focus-action', 'none');
      return;
    }

    setDisplay('focus-badges-row', 'flex');
    setText('focus-category-pill', item.structuredCategory || 'SYSTEM');
    setText('focus-priority-pill', item.priority || 'NORMAL');
    const actionStatusPill = document.getElementById('focus-action-status-pill');
    if (actionStatusPill) {
      if (item.action && item.action.status) {
        actionStatusPill.textContent = item.action.status;
        actionStatusPill.style.display = 'inline-block';
      } else {
        actionStatusPill.style.display = 'none';
      }
    }

    setText('focus-item-title', item.title);
    const dueEl = document.getElementById('focus-item-due');
    if (dueEl) {
      dueEl.textContent = item.dueDateStr || '';
      dueEl.style.display = item.dueDateStr ? 'inline-block' : 'none';
    }
    setText('focus-item-desc', item.description || item.subtitle || '');
    setDisplay('focus-meta-list', 'flex');
    setText('focus-project-title', item.projectTitle || 'General Workspace');
    setText('focus-requester-avatar', item.requesterInitials || 'BR');
    setText('focus-requester-name', item.requesterName || 'Workspace Member');
    setText('focus-doc-title', item.supportingDocTitle || 'Linked Record');

    const projLink = document.getElementById('focus-project-link');
    const safeTargetUrl = (() => {
      const candidate = item.actionUrl;
      if (!candidate || typeof candidate !== 'string') return '#';
      const trimmed = candidate.trim();
      return (trimmed.startsWith('/') && !trimmed.startsWith('//')) ? trimmed : '#';
    })();
    if (projLink) projLink.href = safeTargetUrl;

    const docLink = document.getElementById('focus-doc-link');
    const docTargetUrl = (() => {
      const candidate = item.supportingDocUrl || item.actionUrl;
      if (!candidate || typeof candidate !== 'string') return '#';
      const trimmed = candidate.trim();
      return (trimmed.startsWith('/') && !trimmed.startsWith('//')) ? trimmed : '#';
    })();
    if (docLink) docLink.href = docTargetUrl;

    const ctxRead = document.getElementById('ctx-toggle-read');
    if (ctxRead) ctxRead.textContent = item.read ? 'Mark as unread' : 'Mark as read';
    const ctxFollow = document.getElementById('ctx-toggle-follow');
    if (ctxFollow) ctxFollow.textContent = item.isFollowing ? 'Unfollow updates' : 'Follow updates';
    const ctxArchive = document.getElementById('ctx-toggle-archive');
    if (ctxArchive) ctxArchive.textContent = item.archived ? 'Restore notification' : 'Archive notification';
    const ctxMute = document.getElementById('ctx-mute-thread');
    if (ctxMute) ctxMute.textContent = item.muted ? 'Unmute thread' : 'Mute thread';

    const controlMuteLabel = document.querySelector('#btn-control-mute .control-label');
    if (controlMuteLabel) controlMuteLabel.textContent = item.muted ? 'Unmute this thread' : 'Mute this thread';
    const controlSnoozeLabel = document.querySelector('#btn-control-snooze .control-label');
    if (controlSnoozeLabel) controlSnoozeLabel.textContent = item.snoozed ? 'Clear snooze' : 'Snooze';

    // Action History
    const historyBlock = document.getElementById('focus-history-block');
    const historyList = document.getElementById('focus-history-list');
    if (historyBlock && historyList && item.action && Array.isArray(item.action.history) && item.action.history.length > 0) {
      historyBlock.style.display = 'flex';
      historyList.innerHTML = item.action.history.map(h => `
        <div class="focus-history-entry">
          <strong>${escapeHtml(h.actorName)}</strong> · ${escapeHtml(h.actionName)}
          ${h.comment ? `<div style="margin-top:2px;">"${escapeHtml(h.comment)}"</div>` : ''}
          <div style="font-size:10.5px;opacity:.75;">${escapeHtml(h.timeAgo || '')}</div>
        </div>
      `).join('');
    } else if (historyBlock) {
      historyBlock.style.display = 'none';
    }

    // Show decision buttons only when pending and permitted
    const canAct = (item.action && item.action.canAct) || (item.inboxSection === 'NEEDS_ACTION' && !item.archived);
    setDisplay('focus-decision-buttons', canAct ? 'flex' : 'none');

    const actionBtn = document.getElementById('btn-focus-action');
    if (actionBtn) actionBtn.style.display = 'flex';
    setText('focus-btn-label', item.actionLabel || 'Inspect details');
  }

  function openDetailDrawer(item) {
    activeItemId = item.id;
    document.getElementById('drawer-item-title').textContent = item.title;
    document.getElementById('drawer-item-badge').textContent = item.structuredCategory || item.itemType || 'UPDATE';
    document.getElementById('drawer-project-name').textContent = item.projectTitle || 'General Workspace';
    document.getElementById('drawer-requester-name').textContent = item.requesterName || 'Colleague';
    document.getElementById('drawer-due-date').textContent = item.dueDateStr || 'No due date';
    document.getElementById('drawer-status').textContent = item.action?.status || (item.read ? 'Read' : 'Unread');
    document.getElementById('drawer-description').textContent = item.description || item.subtitle || '';
    document.getElementById('drawer-doc-name').textContent = item.supportingDocTitle || 'Linked Record';
    const drawerDocBtn = document.getElementById('btn-drawer-open-doc');
    if (drawerDocBtn) {
      const candidate = item.supportingDocUrl || item.actionUrl;
      const targetUrl = (candidate && typeof candidate === 'string' && candidate.trim().startsWith('/') && !candidate.trim().startsWith('//'))
        ? candidate.trim()
        : null;
      drawerDocBtn.onclick = () => {
        if (targetUrl) {
          window.location.href = targetUrl;
        } else {
          showToast('No linked document URL available');
        }
      };
    }
    const quoteSec = document.getElementById('drawer-quote-section');
    if (quoteSec) {
      if (item.quote) {
        document.getElementById('drawer-quote-text').textContent = item.quote;
        quoteSec.style.display = 'flex';
      } else {
        quoteSec.style.display = 'none';
      }
    }
    document.getElementById('inbox-detail-drawer')?.classList.add('active');
    document.getElementById('drawer-backdrop')?.classList.add('active');
  }

  function closeDetailDrawer() {
    document.getElementById('inbox-detail-drawer')?.classList.remove('active');
    document.getElementById('drawer-backdrop')?.classList.remove('active');
  }

  function showToast(msg) {
    let toast = document.getElementById('inbox-toast');
    if (!toast) {
      toast = document.createElement('div');
      toast.id = 'inbox-toast';
      toast.style.cssText = 'position:fixed;bottom:24px;right:24px;background:var(--dash-hero-bg);color:var(--dash-text-white);padding:12px 20px;border-radius:var(--radius-md);font-size:13px;font-weight:700;z-index:9999;box-shadow:var(--shadow-lg);transition:opacity .2s;pointer-events:none;';
      document.body.appendChild(toast);
    }
    toast.textContent = msg;
    toast.style.opacity = '1';
    setTimeout(() => { toast.style.opacity = '0'; }, 2800);
  }

  function escapeHtml(str) { return window.BrickUtils ? window.BrickUtils.esc(str) : String(str ?? ''); }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', initPage);
  } else {
    initPage();
  }
})();
