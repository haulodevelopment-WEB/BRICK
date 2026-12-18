(function () {
  'use strict';

  function showToast(msg) {
    const el = document.getElementById('np-toast');
    if (!el) return;
    el.textContent = msg;
    el.style.display = 'block';
    setTimeout(() => { el.style.display = 'none'; }, 2800);
  }

  async function loadFragment(url, mountId) {
    try {
      const res = await fetch(url);
      if (!res.ok) return;
      const html = await res.text();
      const mount = document.getElementById(mountId);
      if (mount) mount.innerHTML = html;
    } catch (_) {}
  }

  async function init() {
    await Promise.all([
      loadFragment('/fragments/sidebar/sidebar.html?v=17', 'sidebar-mount'),
      loadFragment('/fragments/navbar/navbar.html', 'navbar-mount')
    ]);
    try {
      const res = await fetch('/api/auth/me');
      const user = res.ok ? await res.json() : null;
      if (window.Sidebar) Sidebar.init(user);
      if (window.Navbar) Navbar.init(user);
    } catch (_) {
      if (window.Sidebar) Sidebar.init(null);
      if (window.Navbar) Navbar.init(null);
    }

    const mount = document.getElementById('notification-preferences-mount');
    if (window.BrickNotificationPrefs && mount) {
      await window.BrickNotificationPrefs.mount(mount, {
        compact: false,
        onToast: showToast
      });
    }
  }

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', init);
  else init();
})();
