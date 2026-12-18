/**
 * Brick — Profile Permissions Helper (/pages/profile-page/services/profile-permissions.js)
 */
(function (global) {
  'use strict';

  global.ProfilePermissions = {
    canViewRoleTab(profile, tabKey) {
      const tabs = profile?.visibleTabs || [];
      if (Array.isArray(tabs) && tabs.length > 0) {
        return tabs.includes(tabKey);
      }
      return true;
    }
  };
})(window);
