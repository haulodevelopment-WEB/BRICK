/**
 * Brick — Authentication Helper (auth.js)
 * Manages user session checks, route protection, and login/logout actions.
 */

const Auth = (() => {
  let currentUser = null;

  // Apply last-known account type immediately before async session check to prevent role flash
  try {
    const cachedType = localStorage.getItem('brick-account-type');
    if (cachedType === 'PERSONAL' || cachedType === 'ORGANIZATION') {
      document.documentElement.dataset.accountType = cachedType;
    }
  } catch (_) {}

  function syncAccountType(user) {
    if (!user || !user.accountType) return;
    const acct = String(user.accountType).toUpperCase();
    document.documentElement.dataset.accountType = acct;
    try { localStorage.setItem('brick-account-type', acct); } catch (_) {}
  }

  async function checkSession() {
    try {
      const user = await Api.get('/api/auth/me');
      currentUser = user;
      syncAccountType(user);
      return user;
    } catch (err) {
      currentUser = null;
      return null;
    }
  }

  async function login(email, password) {
    const authResponse = await Api.post('/api/auth/login', { email, password });
    currentUser = authResponse ? authResponse.user : null;
    syncAccountType(currentUser);
    return authResponse;
  }

  async function logout() {
    try {
      await Api.post('/api/auth/logout');
    } catch (e) {
      console.warn('Logout network error, clearing local state anyway');
    } finally {
      currentUser = null;
      try { localStorage.removeItem('brick-account-type'); } catch (_) {}
      delete document.documentElement.dataset.accountType;
      window.location.href = '/pages/login-register/login/login.html?logout=true';
    }
  }

  let visibilityGuardAttached = false;
  let lastVisibilityCheckAt = 0;

  function redirectToLogin() {
    if (window.Api && typeof window.Api.redirectToLogin === 'function') {
      window.Api.redirectToLogin();
      return;
    }
    const loginBase = (typeof Company === 'function' ? Company('loginUrl') : '/pages/login-register/login/login.html');
    const target = (window.location.pathname || '') + (window.location.search || '');
    const sep = loginBase.includes('?') ? '&' : '?';
    window.location.href = target && target !== '/' ? `${loginBase}${sep}redirect=${encodeURIComponent(target)}` : loginBase;
  }

  function attachVisibilityGuard() {
    if (visibilityGuardAttached) return;
    visibilityGuardAttached = true;
    document.addEventListener('visibilitychange', async () => {
      if (document.visibilityState !== 'visible') return;
      const now = Date.now();
      if (now - lastVisibilityCheckAt < 30000) return;
      lastVisibilityCheckAt = now;
      const user = await checkSession();
      if (!user) {
        redirectToLogin();
      } else {
        enforceOnboarding(user);
      }
    });
  }

  function enforceOnboarding(user) {
    if (!user) return false;
    const path = (window.location.pathname || '').toLowerCase();
    if (user.mustChangePassword) {
      if (!path.includes('/pages/login-register/login/login.html') && path !== '/login') {
        window.location.href = '/pages/login-register/login/login.html?onboarding=password';
        return true;
      }
      return false;
    }
    return false;
  }

  /**
   * Guards protected pages: checks if user is logged in.
   * If not, redirects to login page.
   */
  async function requireAuth() {
    lastVisibilityCheckAt = Date.now();
    const user = await checkSession();
    if (!user) {
      redirectToLogin();
      return null;
    }
    if (enforceOnboarding(user)) {
      return null;
    }
    attachVisibilityGuard();
    return user;
  }

  function getRedirectUrl() {
    const params = new URLSearchParams(window.location.search || '');
    const redirect = params.get('redirect');
    if (redirect && redirect.startsWith('/') && !redirect.startsWith('//')) {
      return redirect;
    }
    return (typeof Company === 'function' ? Company('url') : '/pages/dashboard/dashboard.html');
  }

  /**
   * Used on login page: if already logged in, honor ?redirect= or redirect straight to dashboard.
   */
  async function redirectIfAuthenticated() {
    const user = await checkSession();
    if (user) {
      if (user.mustChangePassword) {
        return user;
      }
      window.location.href = getRedirectUrl();
      return user;
    }
    return null;
  }

  return {
    getCurrentUser: () => currentUser,
    checkSession,
    login,
    logout,
    requireAuth,
    redirectIfAuthenticated,
    getRedirectUrl
  };
})();

window.Auth = Auth;
