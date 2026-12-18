/**
 * Brick — Profile Shared State Helper (/pages/profile-page/services/profile-state.js)
 */
(function (global) {
  'use strict';

  const VALID_TABS = new Set([
    'overview', 'personal', 'professional', 'activity',
    'my-team', 'my-department', 'organization', 'hr-overview',
    'security', 'preferences'
  ]);

  global.ProfileState = {
    VALID_TABS,
    createInitialState() {
      return {
        profile: null,
        overview: null,
        personalOverview: null,
        overviewSubTab: 'personal',
        activeTab: 'overview',
        taskFilter: 'ALL',
        meetingFilter: 'ALL',
        activityRange: 'ALL'
      };
    }
  };
})(window);
