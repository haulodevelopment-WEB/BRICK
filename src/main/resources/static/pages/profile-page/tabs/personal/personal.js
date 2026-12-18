/**
 * Brick — Personal Information Tab (/pages/profile-page/components/personal-information.js)
 */
(function (global) {
  'use strict';

  function render(container, profile, handlers = {}) {
    if (!container || !profile) return;
    const addr = profile.address || {};
    const ec = profile.emergencyContact;
    const namePolicyNote = profile.permissions?.canEditName
      ? 'As Owner/Admin, changes to First/Last Name sync with your organization employee record.'
      : 'First/Last Name and Work Email are organization-controlled. Contact an Admin to request legal name changes.';

    container.innerHTML = `
      <div class="profile-two-col">
        <section class="profile-card">
          <div class="profile-card-head">
            <div>
              <div class="profile-card-eyebrow">PERSONAL DETAILS</div>
              <h2 class="profile-card-title">Identity &amp; Contact</h2>
            </div>
            <button type="button" class="profile-btn-primary" id="pi-edit-btn">Edit Details</button>
          </div>
          <p class="profile-item-sub" style="margin:0 0 1rem;">${escapeHtml(namePolicyNote)}</p>
          <dl class="profile-dl">
            <dt>First name</dt><dd>${escapeHtml(profile.firstName || '—')}</dd>
            <dt>Middle name</dt><dd>${escapeHtml(profile.middleName || '—')}</dd>
            <dt>Last name</dt><dd>${escapeHtml(profile.lastName || '—')}</dd>
            <dt>Display name</dt><dd>${escapeHtml(profile.displayName || '—')}</dd>
            <dt>Date of birth</dt><dd>${escapeHtml(profile.dateOfBirth || '—')}</dd>
            <dt>Gender</dt><dd>${escapeHtml(profile.gender || '—')}</dd>
            <dt>Work email</dt><dd>${escapeHtml(profile.workEmail || '—')} <span class="profile-badge">Restricted</span></dd>
            <dt>Personal email</dt><dd>${escapeHtml(profile.personalEmail || '—')}</dd>
            <dt>Phone number</dt><dd>${escapeHtml(profile.phoneNumber || '—')}</dd>
            <dt>Alternate phone</dt><dd>${escapeHtml(profile.alternatePhone || '—')}</dd>
            <dt>About me</dt><dd>${escapeHtml(profile.bio || '—')}</dd>
          </dl>
        </section>

        <div>
          <section class="profile-card">
            <div class="profile-card-head">
              <div>
                <div class="profile-card-eyebrow">RESIDENTIAL ADDRESS</div>
                <h2 class="profile-card-title">Location &amp; Address</h2>
              </div>
              <button type="button" class="profile-btn-secondary" id="pi-edit-addr-btn">Update Address</button>
            </div>
            <dl class="profile-dl">
              <dt>Address</dt><dd>${escapeHtml(addr.streetAddress || '—')}</dd>
              <dt>City</dt><dd>${escapeHtml(addr.city || '—')}</dd>
              <dt>State</dt><dd>${escapeHtml(addr.state || '—')}</dd>
              <dt>Country</dt><dd>${escapeHtml(addr.country || '—')}</dd>
              <dt>Postal code</dt><dd>${escapeHtml(addr.postalCode || '—')}</dd>
            </dl>
          </section>

          <section class="profile-card">
            <div class="profile-card-head">
              <div>
                <div class="profile-card-eyebrow">RESTRICTED RECORD</div>
                <h2 class="profile-card-title">Emergency Contact</h2>
              </div>
              <button type="button" class="profile-btn-secondary" id="pi-edit-ec-btn">${ec ? 'Edit Contact' : 'Add Contact'}</button>
            </div>
            <p class="profile-item-sub" style="margin:0 0 0.85rem;">Emergency contact details are private and hidden from standard employee directories.</p>
            ${ec ? `
              <dl class="profile-dl">
                <dt>Contact name</dt><dd>${escapeHtml(ec.contactName)}</dd>
                <dt>Relationship</dt><dd>${escapeHtml(ec.relationship || '—')}</dd>
                <dt>Phone number</dt><dd>${escapeHtml(ec.phoneNumber)}</dd>
                <dt>Alternate phone</dt><dd>${escapeHtml(ec.alternatePhone || '—')}</dd>
              </dl>
            ` : '<p class="profile-item-sub">No emergency contact configured yet.</p>'}
          </section>
        </div>
      </div>
    `;

    document.getElementById('pi-edit-btn')?.addEventListener('click', () => handlers.onEditProfile?.());
    document.getElementById('pi-edit-addr-btn')?.addEventListener('click', () => handlers.onEditProfile?.());
    document.getElementById('pi-edit-ec-btn')?.addEventListener('click', () => handlers.onEditProfile?.());
  }

  global.PersonalInformation = { render };
})(window);
