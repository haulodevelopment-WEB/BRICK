/**
 * Brick — Edit Personal Profile Modal (/pages/profile-page/modals/edit-profile-modal.js)
 */
(function (global) {
  'use strict';

  const COUNTRIES = [
    '', 'United States', 'United Kingdom', 'India', 'Canada', 'Australia',
    'Germany', 'France', 'Singapore', 'Netherlands', 'United Arab Emirates'
  ];

  function open(profile, callbacks = {}) {
    const backdrop = document.getElementById('profile-modal-backdrop');
    const body = document.getElementById('profile-modal-body');
    const titleEl = document.getElementById('profile-modal-title');
    const eyebrowEl = document.getElementById('profile-modal-eyebrow');
    if (!backdrop || !body) return;

    const canEditName = Boolean(profile?.permissions?.canEditName);
    const addr = profile?.address || {};
    const ec = profile?.emergencyContact || {};

    eyebrowEl.textContent = 'PERSONAL INFORMATION';
    titleEl.textContent = 'Edit Personal Profile';

    body.innerHTML = `
      <form id="edit-profile-form" class="profile-form-grid">
        <div class="profile-field">
          <label class="profile-label" for="ep-first-name">First Name ${canEditName ? '*' : '(Admin managed)'}</label>
          <input id="ep-first-name" class="profile-input" value="${escapeHtml(profile.firstName || '')}" ${canEditName ? 'required' : 'readonly'}>
        </div>
        <div class="profile-field">
          <label class="profile-label" for="ep-last-name">Last Name ${canEditName ? '*' : '(Admin managed)'}</label>
          <input id="ep-last-name" class="profile-input" value="${escapeHtml(profile.lastName || '')}" ${canEditName ? 'required' : 'readonly'}>
        </div>
        <div class="profile-field">
          <label class="profile-label" for="ep-middle-name">Middle Name</label>
          <input id="ep-middle-name" class="profile-input" value="${escapeHtml(profile.middleName || '')}" ${canEditName ? '' : 'readonly'}>
        </div>
        <div class="profile-field">
          <label class="profile-label" for="ep-display-name">Display Name</label>
          <input id="ep-display-name" class="profile-input" value="${escapeHtml(profile.displayName || profile.fullName || '')}">
        </div>
        <div class="profile-field">
          <label class="profile-label" for="ep-work-email">Work Email (Restricted)</label>
          <input id="ep-work-email" class="profile-input" value="${escapeHtml(profile.workEmail || '')}" readonly>
        </div>
        <div class="profile-field">
          <label class="profile-label" for="ep-personal-email">Personal Email</label>
          <input id="ep-personal-email" type="email" class="profile-input" value="${escapeHtml(profile.personalEmail || '')}" placeholder="name@personal.com">
        </div>
        <div class="profile-field">
          <label class="profile-label" for="ep-phone">Phone Number${profile?.mustCompleteProfile ? ' *' : ''}</label>
          <input id="ep-phone" type="tel" class="profile-input" value="${escapeHtml(profile.phoneNumber || '')}" placeholder="+91 98765 43210">
        </div>
        <div class="profile-field">
          <label class="profile-label" for="ep-alt-phone">Alternate Phone</label>
          <input id="ep-alt-phone" type="tel" class="profile-input" value="${escapeHtml(profile.alternatePhone || '')}">
        </div>
        <div class="profile-field">
          <label class="profile-label" for="ep-dob">Date of Birth${profile?.mustCompleteProfile ? ' *' : ''}</label>
          <input id="ep-dob" type="date" class="profile-input" value="${escapeHtml(profile.dateOfBirth || '')}">
        </div>
        <div class="profile-field">
          <label class="profile-label" for="ep-gender">Gender</label>
          <select id="ep-gender" class="profile-select">
            <option value="Male" ${profile.gender === 'Male' ? 'selected' : ''}>Male</option>
            <option value="Female" ${profile.gender === 'Female' ? 'selected' : ''}>Female</option>
            <option value="Trans" ${profile.gender === 'Trans' ? 'selected' : ''}>Trans</option>
          </select>
        </div>
        <div class="profile-field profile-field--full">
          <label class="profile-label" for="ep-bio">About Me</label>
          <textarea id="ep-bio" class="profile-textarea" rows="3" placeholder="Tell teammates what you focus on...">${escapeHtml(profile.bio || '')}</textarea>
        </div>

        <div class="profile-field profile-field--full">
          <div class="profile-card-eyebrow" style="margin-top:0.4rem;">Address Details${profile?.mustCompleteProfile ? ' *' : ''}</div>
        </div>
        <div class="profile-field profile-field--full">
          <label class="profile-label" for="ep-street">Street Address</label>
          <input id="ep-street" class="profile-input" value="${escapeHtml(addr.streetAddress || '')}">
        </div>
        <div class="profile-field">
          <label class="profile-label" for="ep-city">City</label>
          <input id="ep-city" class="profile-input" value="${escapeHtml(addr.city || '')}">
        </div>
        <div class="profile-field">
          <label class="profile-label" for="ep-state">State / Region</label>
          <input id="ep-state" class="profile-input" value="${escapeHtml(addr.state || '')}">
        </div>
        <div class="profile-field">
          <label class="profile-label" for="ep-country">Country</label>
          <select id="ep-country" class="profile-select">
            ${COUNTRIES.map((c) => `<option value="${escapeHtml(c)}" ${addr.country === c ? 'selected' : ''}>${escapeHtml(c || 'Select country')}</option>`).join('')}
          </select>
        </div>
        <div class="profile-field">
          <label class="profile-label" for="ep-postal">Postal Code</label>
          <input id="ep-postal" class="profile-input" value="${escapeHtml(addr.postalCode || '')}">
        </div>

        <div class="profile-field profile-field--full">
          <div class="profile-card-eyebrow" style="margin-top:0.4rem;">Emergency Contact (Restricted Private Record)</div>
        </div>
        <div class="profile-field">
          <label class="profile-label" for="ep-ec-name">Contact Name${profile?.mustCompleteProfile ? ' *' : ''}</label>
          <input id="ep-ec-name" class="profile-input" value="${escapeHtml(ec.contactName || '')}">
        </div>
        <div class="profile-field">
          <label class="profile-label" for="ep-ec-rel">Relationship</label>
          <input id="ep-ec-rel" class="profile-input" value="${escapeHtml(ec.relationship || '')}" placeholder="Spouse, Parent, Sibling">
        </div>
        <div class="profile-field">
          <label class="profile-label" for="ep-ec-phone">Emergency Phone</label>
          <input id="ep-ec-phone" type="tel" class="profile-input" value="${escapeHtml(ec.phoneNumber || '')}">
        </div>
        <div class="profile-field">
          <label class="profile-label" for="ep-ec-alt">Emergency Alternate Phone</label>
          <input id="ep-ec-alt" type="tel" class="profile-input" value="${escapeHtml(ec.alternatePhone || '')}">
        </div>

        <div class="profile-field profile-field--full" style="flex-direction:row; justify-content:flex-end; gap:0.6rem; margin-top:0.5rem;">
          <button type="button" class="profile-btn-secondary" data-close-profile-modal>Cancel</button>
          <button type="submit" id="ep-save-btn" class="profile-btn-primary">Save Changes</button>
        </div>
      </form>
    `;

    backdrop.classList.add('open');

    const form = document.getElementById('edit-profile-form');
    form.addEventListener('submit', async (e) => {
      e.preventDefault();
      const saveBtn = document.getElementById('ep-save-btn');
      saveBtn.disabled = true;
      saveBtn.textContent = 'Saving...';

      const trimOrNull = (val) => {
        if (val === null || val === undefined) return null;
        const s = String(val).trim();
        return s.length > 0 ? s : null;
      };

      const ecName = trimOrNull(document.getElementById('ep-ec-name').value);
      const ecPhone = trimOrNull(document.getElementById('ep-ec-phone').value);
      const ecRel = trimOrNull(document.getElementById('ep-ec-rel').value);
      const ecAlt = trimOrNull(document.getElementById('ep-ec-alt').value);

      const addrStreet = trimOrNull(document.getElementById('ep-street').value);
      const addrCity = trimOrNull(document.getElementById('ep-city').value);
      const addrState = trimOrNull(document.getElementById('ep-state').value);
      const addrCountry = trimOrNull(document.getElementById('ep-country').value);
      const addrPostal = trimOrNull(document.getElementById('ep-postal').value);
      const hasAddress = Boolean(addrStreet || addrCity || addrState || addrCountry || addrPostal);

      const rawDob = trimOrNull(document.getElementById('ep-dob').value);
      const isoDob = (rawDob && /^\d{4}-\d{2}-\d{2}$/.test(rawDob)) ? rawDob : null;

      const payload = {
        displayName: trimOrNull(document.getElementById('ep-display-name').value),
        personalEmail: trimOrNull(document.getElementById('ep-personal-email').value),
        phoneNumber: trimOrNull(document.getElementById('ep-phone').value),
        alternatePhone: trimOrNull(document.getElementById('ep-alt-phone').value),
        dateOfBirth: isoDob,
        gender: trimOrNull(document.getElementById('ep-gender').value),
        bio: trimOrNull(document.getElementById('ep-bio').value),
        address: hasAddress ? {
          streetAddress: addrStreet,
          city: addrCity,
          state: addrState,
          country: addrCountry,
          postalCode: addrPostal
        } : null,
        emergencyContact: (ecName || ecPhone || ecRel || ecAlt)
          ? { contactName: ecName, relationship: ecRel, phoneNumber: ecPhone, alternatePhone: ecAlt, clear: false }
          : { clear: true }
      };

      if (canEditName) {
        payload.firstName = trimOrNull(document.getElementById('ep-first-name').value);
        payload.middleName = trimOrNull(document.getElementById('ep-middle-name').value);
        payload.lastName = trimOrNull(document.getElementById('ep-last-name').value);
      }

      try {
        const updated = await ProfileApi.updateProfile(payload);
        backdrop.classList.remove('open');
        if (callbacks.onSaved) callbacks.onSaved(updated);
      } catch (err) {
        saveBtn.disabled = false;
        saveBtn.textContent = 'Save Changes';
        const fieldErrs = err?.data?.errors || err?.errors;
        const firstFieldMsg = (fieldErrs && typeof fieldErrs === 'object' && !Array.isArray(fieldErrs))
          ? Object.values(fieldErrs)[0]
          : null;
        if (callbacks.onError) callbacks.onError(firstFieldMsg || err.message);
      }
    });
  }

  global.EditProfileModal = { open };
})(window);
