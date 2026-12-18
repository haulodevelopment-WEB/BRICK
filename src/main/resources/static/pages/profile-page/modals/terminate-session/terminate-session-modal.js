/**
 * Brick — Re-Auth & Session/Security Confirmation Modal (/pages/profile-page/modals/terminate-session-modal.js)
 */
(function (global) {
  'use strict';

  function open({ title, subtitle, confirmLabel = 'Confirm', danger = true, onConfirm, onError }) {
    const backdrop = document.getElementById('profile-modal-backdrop');
    const body = document.getElementById('profile-modal-body');
    const titleEl = document.getElementById('profile-modal-title');
    const eyebrowEl = document.getElementById('profile-modal-eyebrow');
    if (!backdrop || !body) return;

    eyebrowEl.textContent = 'RE-AUTHENTICATION REQUIRED';
    titleEl.textContent = title || 'Confirm Security Action';

    body.innerHTML = `
      <form id="reauth-security-form" class="profile-list-stack">
        <p class="profile-item-sub" style="margin:0; font-size:0.86rem;">${escapeHtml(subtitle || 'Enter your current password to confirm.')}</p>
        <div class="profile-field">
          <label class="profile-label" for="reauth-password">Current Password *</label>
          ${ProfileUi.passwordFieldHtml({ id: 'reauth-password', autocomplete: 'current-password', required: true })}
        </div>
        <div style="display:flex; justify-content:flex-end; gap:0.6rem; margin-top:0.5rem;">
          <button type="button" class="profile-btn-secondary" data-close-profile-modal>Cancel</button>
          <button type="submit" id="reauth-submit-btn" class="${danger ? 'profile-btn-danger' : 'profile-btn-primary'}">${escapeHtml(confirmLabel)}</button>
        </div>
      </form>
    `;

    backdrop.classList.add('open');
    ProfileUi.bindPasswordToggles(body);

    document.getElementById('reauth-security-form').addEventListener('submit', async (e) => {
      e.preventDefault();
      const pw = document.getElementById('reauth-password').value;
      const btn = document.getElementById('reauth-submit-btn');
      btn.disabled = true;
      try {
        await onConfirm(pw);
        backdrop.classList.remove('open');
      } catch (err) {
        btn.disabled = false;
        if (onError) onError(err.message);
      }
    });
  }

  global.TerminateSessionModal = { open };
})(window);
