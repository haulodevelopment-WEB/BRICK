/**
 * Brick — Change Password Modal (/pages/profile-page/modals/change-password-modal.js)
 */
(function (global) {
  'use strict';

  function open(callbacks = {}) {
    const backdrop = document.getElementById('profile-modal-backdrop');
    const body = document.getElementById('profile-modal-body');
    const titleEl = document.getElementById('profile-modal-title');
    const eyebrowEl = document.getElementById('profile-modal-eyebrow');
    if (!backdrop || !body) return;

    eyebrowEl.textContent = 'ACCOUNT SECURITY';
    titleEl.textContent = 'Edit Password';

    body.innerHTML = `
      <form id="change-password-form" class="profile-list-stack">
        <div class="profile-field">
          <label class="profile-label" for="cp-current">Current Password *</label>
          ${ProfileUi.passwordFieldHtml({ id: 'cp-current', autocomplete: 'current-password', required: true })}
        </div>
        <div class="profile-field">
          <label class="profile-label" for="cp-new">New Password (min 8 characters) *</label>
          ${ProfileUi.passwordFieldHtml({ id: 'cp-new', autocomplete: 'new-password', minlength: 8, required: true })}
        </div>
        <div class="profile-field">
          <label class="profile-label" for="cp-confirm">Confirm New Password *</label>
          ${ProfileUi.passwordFieldHtml({ id: 'cp-confirm', autocomplete: 'new-password', minlength: 8, required: true })}
        </div>
        <div id="cp-error" style="display:none; color:#DC2626; font-size:0.8rem; font-weight:600;"></div>
        <div style="display:flex; justify-content:flex-end; gap:0.6rem; margin-top:0.5rem;">
          <button type="button" class="profile-btn-secondary" data-close-profile-modal>Cancel</button>
          <button type="submit" id="cp-submit-btn" class="profile-btn-primary">Update Password</button>
        </div>
      </form>
    `;

    backdrop.classList.add('open');
    ProfileUi.bindPasswordToggles(body);
    if (callbacks.initialCurrentPassword) {
      const cur = document.getElementById('cp-current');
      if (cur) cur.value = callbacks.initialCurrentPassword;
    }

    const errBox = document.getElementById('cp-error');
    document.getElementById('change-password-form').addEventListener('submit', async (e) => {
      e.preventDefault();
      if (errBox) errBox.style.display = 'none';
      const currentPassword = document.getElementById('cp-current').value;
      const newPassword = document.getElementById('cp-new').value;
      const confirmPassword = document.getElementById('cp-confirm').value;

      if (newPassword !== confirmPassword) {
        if (errBox) {
          errBox.textContent = 'New password and confirmation do not match.';
          errBox.style.display = 'block';
        }
        if (callbacks.onError) callbacks.onError('New password and confirmation do not match.');
        return;
      }

      const btn = document.getElementById('cp-submit-btn');
      btn.disabled = true;
      btn.textContent = 'Updating...';
      try {
        await ProfileApi.changePassword({ currentPassword, newPassword, confirmPassword });
        backdrop.classList.remove('open');
        if (callbacks.onSaved) callbacks.onSaved();
      } catch (err) {
        btn.disabled = false;
        btn.textContent = 'Update Password';
        if (errBox) {
          errBox.textContent = err.message || 'Could not update password.';
          errBox.style.display = 'block';
        }
        if (callbacks.onError) callbacks.onError(err.message);
      }
    });
  }

  global.ChangePasswordModal = { open };
})(window);
