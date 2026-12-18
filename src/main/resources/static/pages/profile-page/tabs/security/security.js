/**
 * Brick — Security Tab Component (/pages/profile-page/components/profile-security.js)
 */
(function (global) {
  'use strict';

  function formatTs(ts) {
    if (!ts) return 'Never / Initial setup';
    const d = new Date(ts);
    return Number.isNaN(d.getTime()) ? ts : d.toLocaleString('en-GB', { day: '2-digit', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit' });
  }

  function render(container, { status, sessions, history }, handlers = {}) {
    if (!container) return;
    const sec = status || { twoFactorEnabled: false, activeSessionCount: 0 };
    const sessList = sessions || [];
    const histList = history || [];

    container.innerHTML = `
      <div class="profile-two-col">
        <section class="profile-card">
          <div class="profile-card-head">
            <div>
              <div class="profile-card-eyebrow">AUTHENTICATION</div>
              <h2 class="profile-card-title">Password &amp; Two-Factor Protection</h2>
            </div>
            <button type="button" class="profile-btn-primary" id="sec-change-pw-btn">Edit Password</button>
          </div>
          <dl class="profile-dl">
            <dt>Password</dt>
            <dd style="display:flex;align-items:center;gap:0.6rem;flex-wrap:wrap;">
              <span style="letter-spacing:0.12em;">••••••••••</span>
              <button type="button" class="profile-btn-secondary" id="sec-inline-edit-pw-btn" style="padding:0.28rem 0.7rem;">Edit Password</button>
            </dd>
            <dt>Last password change</dt><dd>${escapeHtml(formatTs(sec.lastPasswordChangedAt))}</dd>
            <dt>Two-factor status</dt>
            <dd>
              <span class="profile-badge ${sec.twoFactorEnabled ? 'profile-badge--success' : ''}">${sec.twoFactorEnabled ? 'Enabled' : 'Disabled'}</span>
              <button type="button" class="profile-btn-secondary" id="sec-toggle-2fa-btn" style="margin-left:0.6rem; padding:0.3rem 0.7rem;">
                ${sec.twoFactorEnabled ? 'Disable 2FA' : 'Enable 2FA'}
              </button>
            </dd>
          </dl>
          <form id="sec-edit-pw-panel" class="profile-inline-form" style="display:none; flex-direction:column; align-items:stretch; gap:0.75rem; margin-top:1rem;">
            <div style="display:flex; justify-content:space-between; align-items:center;">
              <span class="profile-label" style="font-size:0.84rem;">Edit Password</span>
              <button type="button" class="profile-btn-secondary" id="sec-ep-close-btn" style="padding:0.22rem 0.6rem; font-size:0.76rem;">Close</button>
            </div>
            <div class="profile-field">
              <label class="profile-label" for="sec-ep-current">Current Password *</label>
              ${ProfileUi.passwordFieldHtml({ id: 'sec-ep-current', placeholder: 'Enter current password', autocomplete: 'current-password', required: true })}
            </div>
            <div class="profile-form-grid">
              <div class="profile-field">
                <label class="profile-label" for="sec-ep-new">New Password (min 8 characters) *</label>
                ${ProfileUi.passwordFieldHtml({ id: 'sec-ep-new', placeholder: 'At least 8 characters', autocomplete: 'new-password', minlength: 8, required: true })}
              </div>
              <div class="profile-field">
                <label class="profile-label" for="sec-ep-confirm">Confirm New Password *</label>
                ${ProfileUi.passwordFieldHtml({ id: 'sec-ep-confirm', placeholder: 'Re-enter new password', autocomplete: 'new-password', minlength: 8, required: true })}
              </div>
            </div>
            <div id="sec-ep-error" style="display:none; color:#DC2626; font-size:0.8rem; font-weight:600;"></div>
            <div style="display:flex; justify-content:flex-end; gap:0.55rem;">
              <button type="button" class="profile-btn-secondary" id="sec-ep-cancel-btn">Cancel</button>
              <button type="submit" class="profile-btn-primary" id="sec-ep-submit-btn">Save New Password</button>
            </div>
          </form>
          <p class="profile-item-sub" style="margin-top:0.85rem;">Sensitive security actions (password change, session revocation, 2FA, and recovery updates) require re-authentication.</p>
        </section>

        <section class="profile-card">
          <div class="profile-card-head">
            <div>
              <div class="profile-card-eyebrow">ACCOUNT RECOVERY</div>
              <h2 class="profile-card-title">Recovery Contact</h2>
            </div>
          </div>
          <form id="sec-recovery-form" class="profile-list-stack">
            <div class="profile-form-grid">
              <div class="profile-field">
                <label class="profile-label" for="sec-rec-email">Recovery Email</label>
                <input id="sec-rec-email" type="email" class="profile-input" value="${escapeHtml(sec.recoveryEmail || '')}" placeholder="backup@email.com">
              </div>
              <div class="profile-field">
                <label class="profile-label" for="sec-rec-phone">Recovery Phone</label>
                <input id="sec-rec-phone" type="tel" class="profile-input" value="${escapeHtml(sec.recoveryPhone || '')}" placeholder="+91 98765 43210">
              </div>
              <div class="profile-field profile-field--full">
                <label class="profile-label" for="sec-rec-password">Current Password (Required to save recovery settings)</label>
                <div style="display:flex; gap:0.55rem; flex-wrap:wrap; align-items:center;">
                  ${ProfileUi.passwordFieldHtml({ id: 'sec-rec-password', placeholder: 'Enter current password', autocomplete: 'current-password', required: true })}
                  <button type="submit" class="profile-btn-primary">Save Recovery</button>
                  <button type="button" class="profile-btn-secondary" id="sec-rec-edit-pw-btn">Edit Password</button>
                </div>
              </div>
            </div>
          </form>
        </section>
      </div>

      <section class="profile-card">
        <div class="profile-card-head">
          <div>
            <div class="profile-card-eyebrow">ACTIVE SESSIONS</div>
            <h2 class="profile-card-title">Signed-In Devices (${sessList.length})</h2>
          </div>
          ${sessList.length > 1 ? '<button type="button" class="profile-btn-danger" id="sec-revoke-others-btn">Sign Out of Other Devices</button>' : ''}
        </div>
        ${sessList.length ? `
          <div class="profile-list-stack">
            ${sessList.map((s) => `
              <div class="profile-list-item">
                <div>
                  <div class="profile-item-title">
                    ${escapeHtml(s.deviceName || 'Device')} · ${escapeHtml(s.browser || 'Browser')}
                    ${s.currentSession ? '<span class="profile-badge profile-badge--lime" style="margin-left:0.45rem;">Current Session</span>' : ''}
                  </div>
                  <div class="profile-item-sub">OS: ${escapeHtml(s.osName || '—')} · IP: ${escapeHtml(s.ipAddress || '—')} · ${escapeHtml(s.locationEstimate || '—')} · Last active: ${escapeHtml(formatTs(s.lastActiveAt))}</div>
                </div>
                ${s.currentSession
                  ? '<span class="profile-badge">Active Now</span>'
                  : `<button type="button" class="profile-btn-danger" data-terminate-session="${escapeHtml(s.id)}" data-device-label="${escapeHtml(s.deviceName || 'this device')}">Terminate</button>`}
              </div>
            `).join('')}
          </div>
        ` : '<p class="profile-item-sub">No active sessions recorded.</p>'}
      </section>

      <section class="profile-card">
        <div class="profile-card-head">
          <div>
            <div class="profile-card-eyebrow">AUDIT TRAIL</div>
            <h2 class="profile-card-title">Login &amp; Security History</h2>
          </div>
        </div>
        ${histList.length ? `
          <div class="profile-table-wrap">
            <table class="profile-table">
              <thead>
                <tr>
                  <th>Event</th>
                  <th>Device &amp; Browser</th>
                  <th>IP / Location</th>
                  <th>Details</th>
                  <th>Timestamp</th>
                </tr>
              </thead>
              <tbody>
                ${histList.map((h) => `
                  <tr>
                    <td><span class="profile-badge ${h.eventType === 'LOGIN_FAILED' ? 'profile-badge--danger' : h.eventType === 'NEW_DEVICE_LOGIN' ? 'profile-badge--warn' : ''}">${escapeHtml(h.eventType.replaceAll('_', ' '))}</span></td>
                    <td>${escapeHtml(h.browser || '—')} · ${escapeHtml(h.osName || '—')}</td>
                    <td>${escapeHtml(h.ipAddress || '—')} (${escapeHtml(h.locationEstimate || '—')})</td>
                    <td>${escapeHtml(h.details || '—')}</td>
                    <td>${escapeHtml(formatTs(h.createdAt))}</td>
                  </tr>
                `).join('')}
              </tbody>
            </table>
          </div>
        ` : '<p class="profile-item-sub">No login or security history recorded yet.</p>'}
      </section>
    `;

    ProfileUi.bindPasswordToggles(container);

    const editPanel = document.getElementById('sec-edit-pw-panel');
    const epErr = document.getElementById('sec-ep-error');
    const openInlineEditPassword = (prefillCurrent = '') => {
      if (!editPanel) return;
      editPanel.style.display = 'flex';
      if (epErr) epErr.style.display = 'none';
      const curInput = document.getElementById('sec-ep-current');
      const newInput = document.getElementById('sec-ep-new');
      if (prefillCurrent && curInput && !curInput.value) {
        curInput.value = prefillCurrent;
      }
      editPanel.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
      if (curInput?.value && newInput) {
        newInput.focus();
      } else {
        curInput?.focus();
      }
    };
    const closeInlineEditPassword = () => {
      if (!editPanel) return;
      editPanel.style.display = 'none';
      if (epErr) epErr.style.display = 'none';
      editPanel.reset();
    };

    document.getElementById('sec-change-pw-btn')?.addEventListener('click', () => {
      openInlineEditPassword(document.getElementById('sec-rec-password')?.value || '');
    });
    document.getElementById('sec-inline-edit-pw-btn')?.addEventListener('click', () => {
      openInlineEditPassword(document.getElementById('sec-rec-password')?.value || '');
    });
    document.getElementById('sec-rec-edit-pw-btn')?.addEventListener('click', () => {
      openInlineEditPassword(document.getElementById('sec-rec-password')?.value || '');
    });
    document.getElementById('sec-ep-cancel-btn')?.addEventListener('click', closeInlineEditPassword);
    document.getElementById('sec-ep-close-btn')?.addEventListener('click', closeInlineEditPassword);

    editPanel?.addEventListener('submit', async (e) => {
      e.preventDefault();
      if (epErr) epErr.style.display = 'none';
      const currentPassword = document.getElementById('sec-ep-current')?.value || '';
      const newPassword = document.getElementById('sec-ep-new')?.value || '';
      const confirmPassword = document.getElementById('sec-ep-confirm')?.value || '';

      if (newPassword !== confirmPassword) {
        if (epErr) {
          epErr.textContent = 'New password and confirmation do not match.';
          epErr.style.display = 'block';
        }
        handlers.onToast?.('New password and confirmation do not match.', true);
        return;
      }

      const btn = document.getElementById('sec-ep-submit-btn');
      btn.disabled = true;
      btn.textContent = 'Saving...';
      try {
        await ProfileApi.changePassword({ currentPassword, newPassword, confirmPassword });
        closeInlineEditPassword();
        handlers.onToast?.('Password updated successfully.');
        await handlers.onReloadSecurity?.();
      } catch (err) {
        const msg = err.message || 'Could not update password.';
        if (epErr) {
          epErr.textContent = msg;
          epErr.style.display = 'block';
        }
        handlers.onToast?.(msg, true);
      } finally {
        btn.disabled = false;
        btn.textContent = 'Save New Password';
      }
    });

    document.getElementById('sec-toggle-2fa-btn')?.addEventListener('click', () => {
      const nextState = !sec.twoFactorEnabled;
      TerminateSessionModal.open({
        title: nextState ? 'Enable Two-Factor Protection' : 'Disable Two-Factor Protection',
        subtitle: `Confirm your password to ${nextState ? 'enable' : 'disable'} two-factor protection on your account.`,
        confirmLabel: nextState ? 'Enable 2FA' : 'Disable 2FA',
        danger: !nextState,
        onConfirm: async (pw) => {
          await ProfileApi.toggleTwoFactor(pw, nextState);
          handlers.onToast?.(`Two-factor protection ${nextState ? 'enabled' : 'disabled'}.`);
          await handlers.onReloadSecurity?.();
        },
        onError: (msg) => handlers.onToast?.(msg, true)
      });
    });

    document.getElementById('sec-recovery-form')?.addEventListener('submit', async (e) => {
      e.preventDefault();
      try {
        await ProfileApi.updateRecovery({
          currentPassword: document.getElementById('sec-rec-password').value,
          recoveryEmail: document.getElementById('sec-rec-email').value.trim() || null,
          recoveryPhone: document.getElementById('sec-rec-phone').value.trim() || null
        });
        document.getElementById('sec-rec-password').value = '';
        handlers.onToast?.('Recovery contact saved.');
        await handlers.onReloadSecurity?.();
      } catch (err) {
        handlers.onToast?.(err.message || 'Could not update recovery settings', true);
      }
    });

    container.querySelectorAll('[data-terminate-session]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const sid = btn.dataset.terminateSession;
        const label = btn.dataset.deviceLabel;
        TerminateSessionModal.open({
          title: 'Terminate Session',
          subtitle: `Confirm your password to end the active session on ${label}.`,
          confirmLabel: 'Terminate Session',
          danger: true,
          onConfirm: async (pw) => {
            await ProfileApi.terminateSession(sid, pw);
            handlers.onToast?.('Session terminated.');
            await handlers.onReloadSecurity?.();
          },
          onError: (msg) => handlers.onToast?.(msg, true)
        });
      });
    });

    document.getElementById('sec-revoke-others-btn')?.addEventListener('click', () => {
      TerminateSessionModal.open({
        title: 'Sign Out of Other Devices',
        subtitle: 'Confirm your password to terminate all other active sessions across your devices.',
        confirmLabel: 'Sign Out Others',
        danger: true,
        onConfirm: async (pw) => {
          const res = await ProfileApi.revokeOtherSessions(pw);
          handlers.onToast?.(`Terminated ${res?.revokedCount ?? 0} other session(s).`);
          await handlers.onReloadSecurity?.();
        },
        onError: (msg) => handlers.onToast?.(msg, true)
      });
    });
  }

  global.ProfileSecurity = { render };
})(window);
