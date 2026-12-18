(function () {
  'use strict';

  document.addEventListener('DOMContentLoaded', () => {
    const themeBtn = document.getElementById('register-theme-btn');
    if (themeBtn) {
      themeBtn.addEventListener('click', () => {
        const next = document.documentElement.dataset.theme === 'dark' ? 'light' : 'dark';
        document.documentElement.dataset.theme = next;
        localStorage.setItem('brick-theme', next);
      });
    }

    const form = document.getElementById('register-form');
    const orgNameEl = document.getElementById('org-name');
    const workspaceNameEl = document.getElementById('workspace-name');
    const industryEl = document.getElementById('industry');
    const teamSizeEl = document.getElementById('team-size');
    const intendedUsageEl = document.getElementById('intended-usage');
    const fullNameEl = document.getElementById('full-name');
    const emailEl = document.getElementById('email');
    const passwordEl = document.getElementById('password');
    const confirmPasswordEl = document.getElementById('confirm-password');
    const acceptTermsEl = document.getElementById('accept-terms');
    const acceptPrivacyEl = document.getElementById('accept-privacy');

    const alertBox = document.getElementById('register-alert');
    const alertText = document.getElementById('register-alert-text');
    const submitBtn = document.getElementById('btn-submit-register');
    const submitText = document.getElementById('btn-submit-text');

    function showAlert(msg, type) {
      if (!alertBox || !alertText) return;
      alertBox.className = `alert alert-${type || 'danger'}`;
      alertText.textContent = msg;
      alertBox.classList.remove('d-none');
    }

    function hideAlert() {
      if (alertBox) alertBox.classList.add('d-none');
    }

    function setFieldError(id, show, message) {
      const el = document.getElementById(id);
      if (!el) return;
      if (message) el.textContent = message;
      el.classList.toggle('d-none', !show);
    }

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

    bindPasswordToggle('toggle-password-btn', passwordEl);
    bindPasswordToggle('toggle-confirm-password-btn', confirmPasswordEl);

    const urlParams = new URLSearchParams(window.location.search);
    const prefillEmail = urlParams.get('email');
    if (prefillEmail && emailEl) {
      emailEl.value = decodeURIComponent(prefillEmail);
    }

    function validate() {
      hideAlert();
      let valid = true;

      const orgName = orgNameEl?.value.trim() || '';
      const wsName = workspaceNameEl?.value.trim() || '';
      const industry = industryEl?.value.trim() || '';
      const teamSize = teamSizeEl?.value.trim() || '';
      const intendedUsage = intendedUsageEl?.value.trim() || '';
      const fullName = fullNameEl?.value.trim() || '';
      const email = emailEl?.value.trim() || '';
      const password = passwordEl?.value || '';
      const confirmPassword = confirmPasswordEl?.value || '';
      const termsAccepted = Boolean(acceptTermsEl?.checked);
      const privacyAccepted = Boolean(acceptPrivacyEl?.checked);

      setFieldError('error-org-name', orgName.length < 2);
      if (orgName.length < 2) valid = false;

      setFieldError('error-workspace-name', wsName.length < 2);
      if (wsName.length < 2) valid = false;

      setFieldError('error-industry', !industry);
      if (!industry) valid = false;

      setFieldError('error-team-size', !teamSize);
      if (!teamSize) valid = false;

      setFieldError('error-intended-usage', !intendedUsage);
      if (!intendedUsage) valid = false;

      setFieldError('error-full-name', fullName.length < 2);
      if (fullName.length < 2) valid = false;

      const emailValid = /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email);
      setFieldError('error-email', !emailValid);
      if (!emailValid) valid = false;

      setFieldError('error-password', password.length < 8);
      if (password.length < 8) valid = false;

      const passwordsMatch = password.length > 0 && password === confirmPassword;
      setFieldError('error-confirm-password', !passwordsMatch);
      if (!passwordsMatch) valid = false;

      setFieldError('error-terms', !termsAccepted);
      if (!termsAccepted) valid = false;

      setFieldError('error-privacy', !privacyAccepted);
      if (!privacyAccepted) valid = false;

      return valid;
    }

    if (form) {
      form.addEventListener('submit', async (e) => {
        e.preventDefault();
        if (!validate()) {
          showAlert('Please complete all required fields and accept the policies.', 'danger');
          return;
        }

        if (submitBtn) submitBtn.disabled = true;
        if (submitText) submitText.textContent = 'Creating Workspace...';

        try {
          const payload = {
            organizationName: orgNameEl.value.trim(),
            workspaceName: workspaceNameEl.value.trim(),
            industry: industryEl.value.trim(),
            teamSize: teamSizeEl.value.trim(),
            intendedUsage: intendedUsageEl.value.trim(),
            fullName: fullNameEl.value.trim(),
            email: emailEl.value.trim(),
            password: passwordEl.value,
            confirmPassword: confirmPasswordEl.value,
            termsAccepted: Boolean(acceptTermsEl.checked),
            privacyAccepted: Boolean(acceptPrivacyEl.checked)
          };

          await Api.post('/api/setup/register-company', payload);
          showAlert('Workspace created! Redirecting to sign in...', 'success');
          const encodedEmail = encodeURIComponent(payload.email);
          setTimeout(() => {
            window.location.href = `/pages/login-register/login/login.html?email=${encodedEmail}`;
          }, 700);
        } catch (err) {
          showAlert(err.message || 'Unable to complete registration. Please try again.', 'danger');
          if (submitBtn) submitBtn.disabled = false;
          if (submitText) submitText.textContent = 'Create Workspace';
        }
      });
    }
  });
})();
