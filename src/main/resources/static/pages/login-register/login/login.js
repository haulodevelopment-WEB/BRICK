/**
 * Brick â€” Auth & Company Registration Controller (login.js)
 * Dual-Mode: Neo-Editorial Login & 4-Step Company Registration Flow
 */

// --- Top-Level Constants & Helpers (S7721, S8786) ---
const regStepMeta = {
  1: {
    eyebrow: 'STEP 1 OF 4',
    title: 'Company Details',
    desc: 'Letâ€™s start with some basic information about your company.'
  },
  2: {
    eyebrow: 'STEP 2 OF 4',
    title: 'Address & Legal',
    desc: 'Add your companyâ€™s registered address and relevant business details.'
  },
  3: {
    eyebrow: 'STEP 3 OF 4',
    title: 'Set up your administrator account',
    desc: 'Choose the person who will manage this company workspace.'
  },
  4: {
    eyebrow: 'STEP 4 OF 4',
    title: 'Review your company',
    desc: 'Check your information before creating your workspace.'
  }
};

function setText(el, val) {
  if (el) el.textContent = val || 'â€”';
}

function isValidEmail(email) {
  if (!email || typeof email !== 'string') return false;
  const trimmed = email.trim();
  const at = trimmed.indexOf('@');
  const dot = trimmed.lastIndexOf('.');
  return at > 0 && dot > at + 1 && dot < trimmed.length - 1 && !trimmed.includes(' ');
}

function showAlert(msg, type = 'danger') {
  const alertBox = document.getElementById('login-alert');
  const alertText = document.getElementById('login-alert-text');
  if (!alertBox || !alertText) return;
  alertBox.className = `alert alert-${type}`;
  alertText.textContent = msg;
  alertBox.classList.remove('d-none');
  alertBox.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
}

function showError(errorId, msg) {
  const el = document.getElementById(errorId);
  if (el) {
    el.textContent = msg;
    el.classList.remove('d-none');
  }
}

function clearFieldError(errorId) {
  const el = document.getElementById(errorId);
  if (el) {
    el.classList.add('d-none');
    el.textContent = '';
  }
}

function clearErrors() {
  const alertBox = document.getElementById('login-alert');
  alertBox?.classList.add('d-none');
  document.querySelectorAll('.field-error-msg, .form-error').forEach((el) => {
    el.classList.add('d-none');
    el.textContent = '';
  });
}

function setupSocialSsoButtons() {
  ['btn-auth-google', 'btn-auth-microsoft', 'btn-auth-apple'].forEach((id) => {
    const btn = document.getElementById(id);
    if (btn) {
      btn.addEventListener('click', (e) => {
        e.preventDefault();
        const providerName = id.replace('btn-auth-', '');
        const capitalized = providerName.charAt(0).toUpperCase() + providerName.slice(1);
        showAlert(`${capitalized} Single Sign-On (SSO) is managed by your workspace administrator. Please sign in with your email and password.`, 'info');
      });
    }
  });
}

function setupThemeToggle(themeBtn) {
  if (!themeBtn) return;
  themeBtn.addEventListener('click', () => {
    const current = document.documentElement.dataset.theme || 'light';
    const isDark = (current === 'dark' || current === 'black-and-white' || current === 'bw');
    const next = isDark ? 'light' : 'black-and-white';
    document.documentElement.dataset.theme = next;
    localStorage.setItem('brick-theme', next);
  });
}

document.addEventListener('DOMContentLoaded', async () => {
  // 1. If already authenticated, redirect immediately to dashboard (unless onboarding password change is required)
  let existingSessionUser = null;
  if (typeof Auth !== 'undefined' && typeof Auth.redirectIfAuthenticated === 'function') {
    existingSessionUser = await Auth.redirectIfAuthenticated();
  }

  // --- Layout Containers ---
  const splitContainer = document.getElementById('auth-split-container');
  const leftSigninContent = document.getElementById('left-signin-content');
  const leftRegisterContent = document.getElementById('left-register-content');
  const previewHeading = document.getElementById('preview-stage-heading');
  const previewDesc = document.getElementById('preview-stage-desc');
  const previewStats = document.getElementById('preview-stats-row');

  // --- Top Switch Bar ---
  const topSwitchPrompt = document.getElementById('top-switch-prompt');
  const topSwitchBtn = document.getElementById('top-switch-btn');
  const loginThemeBtn = document.getElementById('login-theme-btn');

  // --- Sign-In Elements ---
  const signinWrapper = document.getElementById('signin-view-wrapper');
  const loginForm = document.getElementById('login-form');
  const emailInput = document.getElementById('email');
  const passwordInput = document.getElementById('password');
  const togglePasswordBtn = document.getElementById('toggle-password-btn');
  const eyeIcon = document.getElementById('eye-icon');
  const submitBtn = document.getElementById('submit-btn');
  const btnText = document.getElementById('btn-text');
  const forgotPasswordLink = document.getElementById('forgot-password-link');


  const loginSearch = new URLSearchParams(window.location.search || '');
  if (window.location.hash === '#register' || loginSearch.get('mode') === 'register' || loginSearch.get('setup') === 'true' || loginSearch.get('register') === 'true') {
    window.location.replace('/pages/login-register/register/register.html');
    return;
  }

  if (topSwitchBtn) {
    topSwitchBtn.addEventListener('click', (e) => {
      e.preventDefault();
      window.location.href = '/pages/login-register/register/register.html';
    });
  }


  // --- Sign-In Form Elements & Submission ---
  let loginPasswordVisible = false;
  if (togglePasswordBtn && passwordInput) {
    togglePasswordBtn.addEventListener('click', () => {
      loginPasswordVisible = !loginPasswordVisible;
      passwordInput.type = loginPasswordVisible ? 'text' : 'password';
      if (eyeIcon) {
        eyeIcon.innerHTML = loginPasswordVisible
          ? `<path d="M17.94 17.94A10.07 10.07 0 0 1 12 20c-7 0-11-8-11-8a18.45 18.45 0 0 1 5.06-5.94M9.9 4.24A9.12 9.12 0 0 1 12 4c7 0 11 8 11 8a18.5 18.5 0 0 1-2.16 3.19m-6.72-1.07a3 3 0 1 1-4.24-4.24"></path><line x1="1" y1="1" x2="23" y2="23"></line>`
          : `<path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z"></path><circle cx="12" cy="12" r="3"></circle>`;
      }
    });
  }

  if (loginForm) {
    loginForm.addEventListener('submit', async (e) => {
      e.preventDefault();
      clearErrors();

      const email = emailInput ? emailInput.value.trim() : '';
      const password = passwordInput ? passwordInput.value : '';

      if (!email) {
        showError('email-error', 'Please enter your work email.');
        return;
      }
      if (!isValidEmail(email)) {
        showError('email-error', 'Please enter a valid email address.');
        return;
      }
      if (!password) {
        showError('password-error', 'Please enter your password.');
        return;
      }

      setLoginLoading(true);

      try {
        const authRes = await Auth.login(email, password);
        const loggedUser = (authRes && authRes.user) ? authRes.user : authRes;
        if (loggedUser && loggedUser.mustChangePassword) {
          setLoginLoading(false);
          showFirstLoginPasswordStep();
          return;
        }
        const targetUrl = (typeof Auth.getRedirectUrl === 'function'
          ? Auth.getRedirectUrl()
          : (typeof Company === 'function' ? Company('url') : '/pages/dashboard/dashboard.html'));
        window.location.href = targetUrl;
      } catch (err) {
        setLoginLoading(false);
        showAlert(err.message || 'Invalid email or password.', 'danger');
      }
    });
  }

  if (forgotPasswordLink) {
    forgotPasswordLink.addEventListener('click', (e) => {
      e.preventDefault();
      showAlert('To reset your password, contact your workspace administrator or support.', 'info');
    });
  }

  // --- Social SSO, Legal Link Isolation & Theme Toggle ---
  document.querySelectorAll('.inline-legal-link').forEach((link) => {
    link.addEventListener('click', (e) => e.stopPropagation());
  });
  setupSocialSsoButtons();
  setupThemeToggle(loginThemeBtn);

  const firstLoginForm = document.getElementById('first-login-password-form');
  const firstLoginNewPw = document.getElementById('first-login-new-password');
  const firstLoginConfirmPw = document.getElementById('first-login-confirm-password');
  const firstLoginSubmitBtn = document.getElementById('first-login-submit-btn');
  const firstLoginBtnText = document.getElementById('first-login-btn-text');

  function bindPasswordToggle(btnId, inputEl) {
    const btn = document.getElementById(btnId);
    if (!btn || !inputEl) return;
    btn.addEventListener('click', () => {
      const show = inputEl.type === 'password';
      inputEl.type = show ? 'text' : 'password';
      btn.setAttribute('aria-label', show ? 'Hide password' : 'Show password');
      btn.style.color = show ? 'var(--dash-text-primary, #171717)' : '';
    });
  }
  bindPasswordToggle('toggle-first-login-new-pw', firstLoginNewPw);
  bindPasswordToggle('toggle-first-login-confirm-pw', firstLoginConfirmPw);

  function showFirstLoginPasswordStep() {
    if (loginForm) loginForm.classList.add('d-none');
    if (firstLoginForm) firstLoginForm.classList.remove('d-none');
    showAlert('Welcome! Please set a new permanent password before continuing to your workspace.', 'info');
    if (firstLoginNewPw) firstLoginNewPw.focus();
  }

  if (firstLoginForm) {
    firstLoginForm.addEventListener('submit', async (e) => {
      e.preventDefault();
      clearFieldError('first-login-error');
      const newPassword = firstLoginNewPw ? firstLoginNewPw.value : '';
      const confirmPassword = firstLoginConfirmPw ? firstLoginConfirmPw.value : '';

      if (!newPassword) {
        showError('first-login-error', 'Please enter your new password.');
        return;
      }
      if (newPassword !== confirmPassword) {
        showError('first-login-error', 'Passwords do not match.');
        return;
      }

      if (firstLoginSubmitBtn) firstLoginSubmitBtn.disabled = true;
      if (firstLoginBtnText) firstLoginBtnText.textContent = 'Updating Password...';

      try {
        await Api.post('/api/auth/first-login-password', {
          newPassword,
          confirmPassword
        });
        const targetUrl = (typeof Auth.getRedirectUrl === 'function'
          ? Auth.getRedirectUrl()
          : (typeof Company === 'function' ? Company('url') : '/pages/dashboard/dashboard.html'));
        window.location.href = targetUrl;
      } catch (err) {
        showError('first-login-error', err.message || 'Unable to update password.');
        if (firstLoginSubmitBtn) firstLoginSubmitBtn.disabled = false;
        if (firstLoginBtnText) firstLoginBtnText.textContent = 'Update Password & Continue';
      }
    });
  }

  // --- URL Parameters Handling ---
  const urlParams = new URLSearchParams(window.location.search);
  if (existingSessionUser && existingSessionUser.mustChangePassword) {
    showFirstLoginPasswordStep();
  } else if (urlParams.get('onboarding') === 'password') {
    Auth.checkSession().then((sessionUser) => {
      if (sessionUser && sessionUser.mustChangePassword) {
        showFirstLoginPasswordStep();
      }
    });
  }
  if (urlParams.get('logout') === 'true') {
    showAlert('You have been signed out safely.', 'success');
  }

  const prefillEmail = urlParams.get('email');
  if (prefillEmail && emailInput) {
    emailInput.value = decodeURIComponent(prefillEmail);
  }

  // --- Helper Functions ---
  function setLoginLoading(isLoading) {
    if (!submitBtn) return;
    submitBtn.disabled = isLoading;
    if (btnText) btnText.textContent = isLoading ? 'Signing in...' : 'Log in';
    submitBtn.classList.toggle('btn-loading', isLoading);
  }
});
