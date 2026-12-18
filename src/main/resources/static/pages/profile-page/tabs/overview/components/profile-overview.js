/**
 * Brick — Profile Overview Tab Component (/pages/profile-page/components/profile-overview.js)
 * Coordinates the 3 Overview sub-tabs (Personal Overview, Work Summary, Performance Trends).
 */
(function (global) {
  'use strict';

  function render(container, profile, legacyOverview, personalData, uiState, handlers = {}) {
    if (!container) return;

    if (global.PersonalOverview && personalData) {
      global.PersonalOverview.render(container, {
        profile,
        legacyOverview,
        personalData,
        subTab: uiState?.subTab || 'personal',
        filterState: uiState?.filterState || { period: 'LAST_30_DAYS', from: '', to: '', projectId: '', priority: 'ALL', status: 'ALL', billable: null },
        tableState: uiState?.tableState || { projSearch: '', projSortKey: 'completedOn', projSortDir: 'desc', projPage: 1, taskSearch: '', taskSortKey: 'completedOn', taskSortDir: 'desc', taskPage: 1 }
      }, handlers);
      return;
    }

    container.innerHTML = '<div class="profile-card"><div class="profile-item-sub">Loading personal overview metrics...</div></div>';
  }

  global.ProfileOverview = { render };
})(window);
