(function () {
  'use strict';

  const H = window.BrickRegisterHelpers;
  const STORAGE_KEY = 'brick-register-draft-v1';

  const PERSISTED_FIELD_IDS = [
    'org-name', 'org-legal-name', 'org-email', 'org-phone',
    'org-industry', 'org-year-established',
    'user-full-name', 'user-email', 'user-job-title', 'user-phone',
    'ws-name', 'ws-icon-text', 'ws-desc',
    'pref-theme', 'pref-date-format', 'pref-week-start', 'pref-default-view'
  ];

  const ORG_ONLY_FIELD_IDS = [
    'org-name', 'org-legal-name', 'org-email', 'org-phone',
    'org-industry', 'org-year-established',
    'user-job-title', 'user-phone'
  ];

  const PERSONAL_ONLY_FIELD_IDS = [
    'pref-theme', 'pref-date-format', 'pref-week-start', 'pref-default-view'
  ];

  document.addEventListener('DOMContentLoaded', async () => {
    const themeBtn = document.getElementById('register-theme-btn');
    if (themeBtn) {
      themeBtn.addEventListener('click', () => {
        const next = document.documentElement.dataset.theme === 'dark' ? 'light' : 'dark';
        document.documentElement.dataset.theme = next;
        localStorage.setItem('brick-theme', next);
      });
    }

    const urlParams = new URLSearchParams(window.location.search);
    const isCreateOrgMode = urlParams.get('createOrg') === '1';
    let loggedInUser = null;
    if (typeof Auth !== 'undefined' && typeof Auth.checkSession === 'function') {
      loggedInUser = await Auth.checkSession();
    }
    if (loggedInUser && !isCreateOrgMode) {
      window.location.replace('/pages/dashboard/dashboard.html');
      return;
    }

    fetch('/api/auth/csrf', { credentials: 'same-origin' }).catch(() => {});

    const detectedTz = (Intl.DateTimeFormat().resolvedOptions().timeZone || 'Asia/Kolkata');
    const tzLabel = document.getElementById('detected-timezone-label');
    if (tzLabel) tzLabel.textContent = detectedTz;

    const state = {
      accountType: (loggedInUser && isCreateOrgMode) ? 'ORGANIZATION' : 'PERSONAL',
      typeChosen: Boolean(loggedInUser && isCreateOrgMode),
      createOrgForExistingUser: Boolean(loggedInUser && isCreateOrgMode),
      stepIndex: 0,
      maxReachedStep: 0,
      returnToReview: false,
      isSubmitting: false,
      workspaceColor: 'Purple',
      profilePictureData: null,
      passwordRules: H.DEFAULT_PASSWORD_RULES,
      turnstileEnabled: false,
      turnstileSiteKey: '',
      turnstileToken: null,
      turnstileWidgetId: null
    };

    const alertBox = document.getElementById('register-alert');
    const alertText = document.getElementById('register-alert-text');
    const stepperTrack = document.getElementById('stepper-track');
    const stepEyebrow = document.getElementById('step-eyebrow');
    const stepTitle = document.getElementById('step-title');
    const stepDesc = document.getElementById('step-desc');

    const btnCancel = document.getElementById('btn-cancel-link');
    const btnBack = document.getElementById('btn-back');
    const btnSkip = document.getElementById('btn-skip-step');
    const btnContinue = document.getElementById('btn-continue');
    const btnSubmit = document.getElementById('btn-submit');
    const btnSubmitText = document.getElementById('btn-submit-text');
    const btnSubmitSpinner = document.getElementById('btn-submit-spinner');
    const formNavBar = document.getElementById('form-nav-bar');

    const FLOWS = {
      PERSONAL: [
        { id: 'step-account-type', label: 'Account Type', eyebrow: 'STEP 1 OF 5', title: 'How would you like to use the platform?', desc: 'Select an account type to tailor your setup.' },
        { id: 'step-credentials', label: 'Account', eyebrow: 'STEP 2 OF 5', title: 'Personal Details & Credentials', desc: 'Create your private personal account.' },
        { id: 'step-workspace-setup', label: 'Workspace', eyebrow: 'STEP 3 OF 5', title: 'Personal Workspace Setup', desc: 'Configure your private personal workspace.' },
        { id: 'step-preferences', label: 'Preferences', eyebrow: 'STEP 4 OF 5', title: 'Preferences', desc: 'Customize your workspace defaults or skip.' },
        { id: 'step-review', label: 'Review', eyebrow: 'STEP 5 OF 5', title: 'Review & Create', desc: 'Confirm your details and create your personal workspace.' }
      ],
      ORGANIZATION: [
        { id: 'step-account-type', label: 'Account Type', eyebrow: 'STEP 1 OF 4', title: 'How would you like to use the platform?', desc: 'Select an account type to tailor your setup.' },
        { id: 'step-org-details', label: 'Company', eyebrow: 'STEP 2 OF 4', title: 'Organization Details', desc: 'Enter your company or team details.' },
        { id: 'step-credentials', label: 'Admin', eyebrow: 'STEP 3 OF 4', title: 'Organization Admin Details', desc: 'Set up the Organization Owner account.' },
        { id: 'step-review', label: 'Review', eyebrow: 'STEP 4 OF 4', title: 'Review & Create', desc: 'Confirm your details and launch your organization.' }
      ],
      EXISTING_USER_ORG: [
        { id: 'step-org-details', label: 'Company', eyebrow: 'STEP 1 OF 2', title: 'New Organization Details', desc: 'Enter details for your new organization.' },
        { id: 'step-review', label: 'Review', eyebrow: 'STEP 2 OF 2', title: 'Review & Create', desc: 'Confirm your details and create your organization.' },
        { id: 'step-org-next', label: 'Get Started', eyebrow: 'COMPLETE', title: 'Invite Team Members', desc: 'Your new organization workspace is active.' }
      ]
    };

    const activeFlowKey = () => (state.createOrgForExistingUser ? 'EXISTING_USER_ORG' : state.accountType);

    function showAlert(msg, type) {
      if (!alertBox || !alertText) return;
      alertBox.className = `alert alert-${type || 'danger'}`;
      alertText.textContent = msg;
      alertBox.classList.remove('d-none');
    }

    function hideAlert() {
      if (alertBox) alertBox.classList.add('d-none');
    }

    function clearStepErrors(stepEl) {
      if (!stepEl) return;
      stepEl.querySelectorAll('.field-error-msg').forEach((el) => el.classList.add('d-none'));
    }

    function getFormValues() {
      return {
        timezone: detectedTz,
        orgName: document.getElementById('org-name')?.value || '',
        orgLegalName: document.getElementById('org-legal-name')?.value || '',
        orgEmail: document.getElementById('org-email')?.value || '',
        orgPhone: document.getElementById('org-phone')?.value || '',
        orgIndustry: document.getElementById('org-industry')?.value || '',
        yearEstablished: document.getElementById('org-year-established')?.value || '',
        fullName: document.getElementById('user-full-name')?.value || '',
        email: document.getElementById('user-email')?.value || '',
        password: document.getElementById('user-password')?.value || '',
        confirmPassword: document.getElementById('user-confirm-password')?.value || '',
        jobTitle: document.getElementById('user-job-title')?.value || '',
        phoneNumber: document.getElementById('user-phone')?.value || '',
        workspaceName: document.getElementById('ws-name')?.value || '',
        workspaceIcon: document.getElementById('ws-icon-text')?.value || '',
        workspaceDescription: document.getElementById('ws-desc')?.value || '',
        theme: document.getElementById('pref-theme')?.value || 'LIGHT',
        dateFormat: document.getElementById('pref-date-format')?.value || 'YYYY-MM-DD',
        weekStartDay: document.getElementById('pref-week-start')?.value || 'MONDAY',
        defaultView: document.getElementById('pref-default-view')?.value || 'TODAY',
        acceptTerms: Boolean(document.getElementById('accept-terms')?.checked),
        acceptPrivacy: Boolean(document.getElementById('accept-privacy')?.checked),
        honeypot: document.getElementById('register-honeypot')?.value || '',
        turnstileToken: state.turnstileToken
      };
    }

    function saveDraftToSession() {
      if (state.createOrgForExistingUser) return;
      try {
        const fields = {};
        PERSISTED_FIELD_IDS.forEach((id) => {
          const el = document.getElementById(id);
          if (el) fields[id] = el.value;
        });
        const draft = {
          accountType: state.accountType,
          typeChosen: state.typeChosen,
          maxReachedStep: state.maxReachedStep,
          workspaceColor: state.workspaceColor,
          acceptTerms: Boolean(document.getElementById('accept-terms')?.checked),
          acceptPrivacy: Boolean(document.getElementById('accept-privacy')?.checked),
          fields
        };
        sessionStorage.setItem(STORAGE_KEY, JSON.stringify(draft));
      } catch (_) {}
    }

    function clearDraftStorage() {
      try {
        sessionStorage.removeItem(STORAGE_KEY);
      } catch (_) {}
    }

    function restoreDraftFromSession() {
      if (state.createOrgForExistingUser) return;
      try {
        const raw = sessionStorage.getItem(STORAGE_KEY);
        if (!raw) return;
        const draft = JSON.parse(raw);
        if (draft.accountType === 'ORGANIZATION' || draft.accountType === 'PERSONAL') {
          state.accountType = draft.accountType;
          state.typeChosen = Boolean(draft.typeChosen);
        }
        if (Number.isInteger(draft.maxReachedStep) && draft.maxReachedStep >= 0) {
          state.maxReachedStep = draft.maxReachedStep;
        }
        if (draft.workspaceColor) {
          state.workspaceColor = draft.workspaceColor;
        }
        if (draft.fields && typeof draft.fields === 'object') {
          PERSISTED_FIELD_IDS.forEach((id) => {
            if (id === 'user-password' || id === 'user-confirm-password') return;
            const el = document.getElementById(id);
            if (el && typeof draft.fields[id] === 'string') {
              el.value = draft.fields[id];
            }
          });
        }
        const termsEl = document.getElementById('accept-terms');
        const privEl = document.getElementById('accept-privacy');
        if (termsEl && typeof draft.acceptTerms === 'boolean') termsEl.checked = draft.acceptTerms;
        if (privEl && typeof draft.acceptPrivacy === 'boolean') privEl.checked = draft.acceptPrivacy;

        document.querySelectorAll('.account-type-card').forEach((card) => {
          card.classList.toggle('selected', card.dataset.accountType === state.accountType);
        });
        document.querySelectorAll('#ws-color-swatches .color-swatch').forEach((s) => {
          s.classList.toggle('selected', s.dataset.color === state.workspaceColor);
        });
      } catch (_) {}
    }

    function updateUrlHash(stepIdx, replace) {
      const targetHash = `#step-${stepIdx + 1}`;
      if (window.location.hash === targetHash) return;
      try {
        if (replace) {
          history.replaceState({ stepIndex: stepIdx }, '', targetHash);
        } else {
          history.pushState({ stepIndex: stepIdx }, '', targetHash);
        }
      } catch (_) {
        window.location.hash = targetHash;
      }
    }

    function syncStepFromHash() {
      const steps = FLOWS[activeFlowKey()];
      const parsed = H.parseStepHash(window.location.hash);
      if (parsed === null) {
        state.stepIndex = 0;
        updateUrlHash(0, true);
        return;
      }
      if (!state.typeChosen && parsed > 0) {
        state.stepIndex = 0;
        updateUrlHash(0, true);
        return;
      }
      const maxAllowed = Math.min(state.maxReachedStep, steps.length - 1);
      if (parsed > maxAllowed) {
        state.stepIndex = maxAllowed;
        updateUrlHash(maxAllowed, true);
        return;
      }
      state.stepIndex = Math.max(0, parsed);
    }

    function bindPasswordToggle(btnId, inputId) {
      const btn = document.getElementById(btnId);
      const input = document.getElementById(inputId);
      if (!btn || !input) return;
      btn.addEventListener('click', () => {
        const show = input.type === 'password';
        input.type = show ? 'text' : 'password';
        btn.setAttribute('aria-label', show ? 'Hide password' : 'Show password');
      });
    }
    bindPasswordToggle('toggle-user-pw', 'user-password');
    bindPasswordToggle('toggle-user-confirm-pw', 'user-confirm-password');

    function renderPasswordChecklist() {
      const list = document.getElementById('pw-checklist');
      const pw = document.getElementById('user-password')?.value || '';
      if (!list) return;
      const result = H.evaluatePasswordChecklist(pw, state.passwordRules);
      list.innerHTML = result.checks.map((c) => `
        <li class="pw-check-item ${c.ok ? 'is-valid' : ''}">
          <span class="pw-check-dot" aria-hidden="true"></span>
          <span>${c.label}</span>
        </li>
      `).join('');
    }
    document.getElementById('user-password')?.addEventListener('input', renderPasswordChecklist);

    // Debounced email availability check on blur
    let emailTimer = null;
    let emailAbort = null;
    const userEmailInput = document.getElementById('user-email');
    const emailHint = document.getElementById('email-availability-hint');
    userEmailInput?.addEventListener('blur', () => {
      if (emailTimer) clearTimeout(emailTimer);
      if (emailAbort) {
        emailAbort.abort();
        emailAbort = null;
      }
      const val = (userEmailInput.value || '').trim();
      if (!H.isValidEmail(val)) {
        if (emailHint) emailHint.classList.add('d-none');
        return;
      }
      emailTimer = setTimeout(async () => {
        emailAbort = new AbortController();
        try {
          if (emailHint) {
            emailHint.className = 'email-status-hint';
            emailHint.textContent = 'Checking availability...';
            emailHint.classList.remove('d-none');
          }
          const resp = await fetch(`/api/setup/email-available?email=${encodeURIComponent(val)}`, {
            credentials: 'same-origin',
            signal: emailAbort.signal
          });
          if (!resp.ok) {
            if (emailHint) emailHint.classList.add('d-none');
            return;
          }
          const json = await resp.json();
          const available = json?.data?.available;
          if (!emailHint) return;
          if (available === true) {
            emailHint.className = 'email-status-hint is-ok';
            emailHint.textContent = 'Email is available.';
          } else if (available === false) {
            emailHint.className = 'email-status-hint is-taken';
            emailHint.textContent = 'An account with this email already exists.';
          } else {
            emailHint.classList.add('d-none');
          }
        } catch (_) {
          if (emailHint) emailHint.classList.add('d-none');
        }
      }, 400);
    });

    function bindImageUpload(dropzoneId, inputId, idleId, previewWrapId, previewImgId, filenameId, removeBtnId, onSet) {
      const dz = document.getElementById(dropzoneId);
      const inp = document.getElementById(inputId);
      const idle = document.getElementById(idleId);
      const wrap = document.getElementById(previewWrapId);
      const img = document.getElementById(previewImgId);
      const fname = document.getElementById(filenameId);
      const rm = document.getElementById(removeBtnId);
      if (!dz || !inp) return;

      dz.addEventListener('click', (e) => {
        if (e.target === rm) return;
        inp.click();
      });
      inp.addEventListener('change', () => {
        const file = inp.files && inp.files[0];
        if (!file) return;
        if (file.size > 2 * 1024 * 1024) {
          showAlert('Image must be 2MB or smaller.', 'danger');
          inp.value = '';
          return;
        }
        const reader = new FileReader();
        reader.onload = () => {
          onSet(String(reader.result || ''));
          if (img) img.src = String(reader.result || '');
          if (fname) fname.textContent = file.name;
          idle?.classList.add('d-none');
          wrap?.classList.remove('d-none');
        };
        reader.readAsDataURL(file);
      });
      rm?.addEventListener('click', (e) => {
        e.stopPropagation();
        inp.value = '';
        onSet(null);
        wrap?.classList.add('d-none');
        idle?.classList.remove('d-none');
      });
    }

    bindImageUpload('avatar-dropzone', 'avatar-input', 'avatar-idle', 'avatar-preview-wrap', 'avatar-preview', 'avatar-filename', 'btn-remove-avatar', (v) => { state.profilePictureData = v; });

    function clearFieldsForOtherType(nextType) {
      const toClear = nextType === 'PERSONAL' ? ORG_ONLY_FIELD_IDS : PERSONAL_ONLY_FIELD_IDS;
      toClear.forEach((id) => {
        const el = document.getElementById(id);
        if (!el) return;
        if (el.tagName === 'SELECT') {
          el.selectedIndex = 0;
        } else {
          el.value = '';
        }
      });
      const wsName = document.getElementById('ws-name');
      if (wsName) wsName.value = '';
      state.maxReachedStep = 0;
      state.returnToReview = false;
    }

    document.querySelectorAll('.account-type-card').forEach((card) => {
      card.addEventListener('click', () => {
        const nextType = card.dataset.accountType === 'ORGANIZATION' ? 'ORGANIZATION' : 'PERSONAL';
        if (nextType !== state.accountType) {
          clearFieldsForOtherType(nextType);
        }
        state.accountType = nextType;
        state.typeChosen = true;
        document.querySelectorAll('.account-type-card').forEach((c) => c.classList.remove('selected'));
        card.classList.add('selected');
        saveDraftToSession();
        renderUI();
      });
    });

    document.querySelectorAll('#ws-color-swatches .color-swatch').forEach((swatch) => {
      swatch.addEventListener('click', () => {
        document.querySelectorAll('#ws-color-swatches .color-swatch').forEach((s) => s.classList.remove('selected'));
        swatch.classList.add('selected');
        state.workspaceColor = swatch.dataset.color || 'Purple';
        saveDraftToSession();
      });
    });

    function syncContextualLabels() {
      const isPersonal = state.accountType === 'PERSONAL';
      const credsTitle = document.getElementById('creds-card-title');
      const credsSub = document.getElementById('creds-card-sub');
      const lblName = document.getElementById('lbl-full-name');
      const lblEmail = document.getElementById('lbl-email');
      const lblAvatar = document.getElementById('lbl-avatar');
      const wsTitle = document.getElementById('ws-card-title');
      const autoWsType = document.getElementById('auto-ws-type');
      const wsColorField = document.getElementById('ws-color-field');
      const wsNameInput = document.getElementById('ws-name');
      const fullNameInput = document.getElementById('user-full-name');
      const orgNameInput = document.getElementById('org-name');

      if (isPersonal) {
        if (credsTitle) credsTitle.textContent = 'Personal Details & Credentials';
        if (credsSub) credsSub.textContent = 'Your personal account credentials.';
        if (lblName) lblName.innerHTML = 'Full Name <span class="required-asterisk">*</span>';
        if (lblEmail) lblEmail.innerHTML = 'Email Address <span class="required-asterisk">*</span>';
        if (lblAvatar) lblAvatar.innerHTML = 'Profile Picture <span class="optional-hint">(optional)</span>';
        if (wsTitle) wsTitle.textContent = 'Personal Workspace Setup';
        if (autoWsType) autoWsType.textContent = 'Personal';
        wsColorField?.classList.remove('d-none');
        if (wsNameInput && !wsNameInput.value.trim() && fullNameInput?.value.trim()) {
          const first = fullNameInput.value.trim().split(/\s+/)[0];
          wsNameInput.value = `${first}'s Workspace`;
        }
        document.querySelectorAll('.org-admin-extra').forEach((el) => el.classList.add('d-none'));
      } else {
        if (credsTitle) credsTitle.textContent = 'Organization Admin Details';
        if (credsSub) credsSub.textContent = 'Set up the Organization Owner account.';
        if (lblName) lblName.innerHTML = 'Admin Full Name <span class="required-asterisk">*</span>';
        if (lblEmail) lblEmail.innerHTML = 'Admin Email <span class="required-asterisk">*</span>';
        if (lblAvatar) lblAvatar.innerHTML = 'Admin Profile Picture <span class="optional-hint">(optional)</span>';
        if (wsTitle) wsTitle.textContent = 'Organization Workspace Setup';
        if (autoWsType) autoWsType.textContent = 'Organization';
        wsColorField?.classList.add('d-none');
        document.querySelectorAll('.org-admin-extra').forEach((el) => el.classList.remove('d-none'));
      }
    }

    function renderReviewSummary() {
      const grid = document.getElementById('review-summary-grid');
      if (!grid) return;
      const esc = (v) => String(v ?? '').replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
      const v = getFormValues();
      const sections = [];

      if (state.accountType === 'ORGANIZATION') {
        sections.push({
          title: 'Company Details',
          stepId: 'step-org-details',
          items: [
            ['Organization Name', H.trimOrNull(v.orgName) || '—'],
            ['Organization Email', H.trimOrNull(v.orgEmail) || '—'],
            ['Industry', H.trimOrNull(v.orgIndustry) || '—']
          ]
        });
      }

      if (!state.createOrgForExistingUser) {
        sections.push({
          title: state.accountType === 'PERSONAL' ? 'Account' : 'Admin Account',
          stepId: 'step-credentials',
          items: [
            ['Full Name', H.trimOrNull(v.fullName) || '—'],
            ['Email', H.trimOrNull(v.email) || '—']
          ]
        });
      }

      if (state.accountType === 'PERSONAL') {
        sections.push({
          title: 'Workspace',
          stepId: 'step-workspace-setup',
          items: [
            ['Workspace Name', H.trimOrNull(v.workspaceName) || '—'],
            ['Type', 'Personal (Private)'],
            ['Color', state.workspaceColor || 'Purple']
          ]
        });
      }

      grid.innerHTML = sections.map((sec) => `
        <div class="review-section-card">
          <div class="review-section-head">
            <span class="review-section-title">${esc(sec.title)}</span>
            <button type="button" class="review-edit-btn" data-edit-step="${esc(sec.stepId)}">Edit</button>
          </div>
          <div class="review-kv-grid">
            ${sec.items.map(([k, val]) => `
              <div>
                <div class="review-kv-label">${esc(k)}</div>
                <div class="review-kv-val">${esc(val)}</div>
              </div>
            `).join('')}
          </div>
        </div>
      `).join('');

      grid.querySelectorAll('.review-edit-btn').forEach((btn) => {
        btn.addEventListener('click', () => {
          const targetId = btn.dataset.editStep;
          const steps = FLOWS[activeFlowKey()];
          const idx = steps.findIndex((s) => s.id === targetId);
          if (idx !== -1) {
            state.returnToReview = true;
            state.stepIndex = idx;
            updateUrlHash(idx, false);
            renderUI(true);
          }
        });
      });
    }

    function focusFirstFieldInStep(stepEl) {
      if (!stepEl) return;
      const firstInput = stepEl.querySelector('input:not([type="hidden"]):not([disabled]), select:not([disabled])');
      if (firstInput) {
        setTimeout(() => firstInput.focus({ preventScroll: false }), 20);
      }
    }

    function renderUI(shouldFocus) {
      const steps = FLOWS[activeFlowKey()];
      if (state.stepIndex >= steps.length) {
        state.stepIndex = 0;
      }
      const currentStep = steps[state.stepIndex] || steps[0];
      const isPostComplete = currentStep.id === 'step-org-next';
      const isFormLastStep = currentStep.id === 'step-review';
      const isOptionalStep = currentStep.id === 'step-preferences';

      if (stepperTrack) {
        const visibleSteps = steps.filter((s) => s.id !== 'step-org-next');
        stepperTrack.innerHTML = visibleSteps.map((s, idx) => {
          const active = idx === state.stepIndex ? 'active' : '';
          const completed = idx < state.stepIndex ? 'completed' : '';
          const isDisabled = isPostComplete || idx > state.maxReachedStep;
          const conn = idx < visibleSteps.length - 1 ? `<div class="step-connector ${idx < state.stepIndex ? 'completed' : ''}"></div>` : '';
          return `
            <button type="button"
                    class="step-node ${active} ${completed}"
                    data-step-index="${idx}"
                    ${idx === state.stepIndex ? 'aria-current="step"' : ''}
                    ${isDisabled ? 'disabled' : ''}>
              <div class="step-circle"><span class="step-num">${idx + 1}</span></div>
              <span class="step-label">${s.label}</span>
            </button>${conn}`;
        }).join('');

        stepperTrack.querySelectorAll('.step-node[data-step-index]').forEach((node) => {
          node.addEventListener('click', () => {
            const targetIdx = Number(node.dataset.stepIndex);
            if (!Number.isInteger(targetIdx) || targetIdx === state.stepIndex || isPostComplete) return;
            if (targetIdx > state.maxReachedStep) return;
            if (targetIdx > state.stepIndex && !validateCurrentStep()) return;
            hideAlert();
            state.returnToReview = false;
            state.stepIndex = targetIdx;
            updateUrlHash(state.stepIndex, false);
            renderUI(true);
          });
        });
      }

      if (stepEyebrow) stepEyebrow.textContent = currentStep.eyebrow;
      if (stepTitle) stepTitle.textContent = currentStep.title;
      if (stepDesc) stepDesc.textContent = currentStep.desc;

      document.body.dataset.registerMode = state.accountType === 'PERSONAL' ? 'personal' : 'organization';
      const modePill = document.getElementById('step-mode-pill');
      if (modePill) {
        const showPill = state.stepIndex > 0;
        modePill.classList.toggle('d-none', !showPill);
        modePill.classList.toggle('step-mode-pill--personal', state.accountType === 'PERSONAL');
        modePill.classList.toggle('step-mode-pill--org', state.accountType !== 'PERSONAL');
        modePill.textContent = state.accountType === 'PERSONAL' ? 'Personal Account' : 'Organization Account';
      }

      document.querySelectorAll('.form-step-section').forEach((sec) => {
        const isActive = sec.id === currentStep.id;
        sec.classList.toggle('active', isActive);
        sec.hidden = !isActive;
      });
      const activeStepEl = document.getElementById(currentStep.id);

      syncContextualLabels();
      if (currentStep.id === 'step-credentials') {
        renderPasswordChecklist();
      }
      if (currentStep.id === 'step-review') {
        renderReviewSummary();
      }

      if (formNavBar) formNavBar.classList.toggle('d-none', isPostComplete);
      btnCancel?.classList.toggle('d-none', state.stepIndex > 0);
      btnBack?.classList.toggle('d-none', state.stepIndex === 0 || isPostComplete);
      btnSkip?.classList.toggle('d-none', !isOptionalStep);
      btnContinue?.classList.toggle('d-none', isFormLastStep || isPostComplete);
      btnSubmit?.classList.toggle('d-none', !isFormLastStep);

      if (shouldFocus) {
        focusFirstFieldInStep(activeStepEl);
      }
    }

    function validateCurrentStep() {
      hideAlert();
      const steps = FLOWS[activeFlowKey()];
      const currentId = steps[state.stepIndex].id;
      const stepEl = document.getElementById(currentId);
      clearStepErrors(stepEl);

      const res = H.validateStepFields(currentId, getFormValues(), {
        accountType: state.typeChosen ? state.accountType : null,
        passwordRules: state.passwordRules,
        createOrgForExistingUser: state.createOrgForExistingUser
      });

      if (!res.ok) {
        let firstFieldEl = null;
        Object.values(res.errors).forEach((errInfo) => {
          if (errInfo.errId) {
            const errEl = document.getElementById(errInfo.errId);
            if (errEl) {
              errEl.textContent = errInfo.message;
              errEl.classList.remove('d-none');
            }
          }
          if (!firstFieldEl && errInfo.fieldId) {
            firstFieldEl = document.getElementById(errInfo.fieldId);
          }
        });
        showAlert('Please correct the highlighted fields below.', 'danger');
        firstFieldEl?.focus();
      }
      return res.ok;
    }

    function advanceFromStep() {
      const steps = FLOWS[activeFlowKey()];
      const reviewIdx = steps.findIndex((s) => s.id === 'step-review');
      if (state.returnToReview && reviewIdx !== -1) {
        state.returnToReview = false;
        state.stepIndex = reviewIdx;
      } else {
        state.stepIndex = Math.min(state.stepIndex + 1, steps.length - 1);
      }
      state.maxReachedStep = Math.max(state.maxReachedStep, state.stepIndex);
      saveDraftToSession();
      updateUrlHash(state.stepIndex, false);
      renderUI(true);
    }

    btnContinue?.addEventListener('click', () => {
      state.typeChosen = true;
      if (!validateCurrentStep()) return;
      advanceFromStep();
    });

    btnBack?.addEventListener('click', () => {
      hideAlert();
      state.returnToReview = false;
      if (state.stepIndex > 0) {
        state.stepIndex--;
        updateUrlHash(state.stepIndex, false);
        renderUI(true);
      }
    });

    btnSkip?.addEventListener('click', () => {
      hideAlert();
      advanceFromStep();
    });

    // Save draft on input changes (never passwords)
    PERSISTED_FIELD_IDS.forEach((id) => {
      const el = document.getElementById(id);
      el?.addEventListener('input', saveDraftToSession);
      el?.addEventListener('change', saveDraftToSession);
    });
    document.getElementById('accept-terms')?.addEventListener('change', saveDraftToSession);
    document.getElementById('accept-privacy')?.addEventListener('change', saveDraftToSession);

    // Keyboard: Enter = Next (or Submit on review)
    document.getElementById('register-flow-form')?.addEventListener('keydown', (e) => {
      if (e.key !== 'Enter') return;
      const tag = (e.target?.tagName || '').toUpperCase();
      if (tag === 'TEXTAREA' || tag === 'BUTTON' || tag === 'A') return;
      e.preventDefault();
      const steps = FLOWS[activeFlowKey()];
      const currentId = steps[state.stepIndex]?.id;
      if (currentId === 'step-review') {
        btnSubmit?.click();
      } else {
        btnContinue?.click();
      }
    });

    window.addEventListener('hashchange', () => {
      syncStepFromHash();
      renderUI(false);
    });

    function applyServerFieldErrors(err) {
      const fieldErrors = err?.data?.errors || err?.errors;
      const steps = FLOWS[activeFlowKey()];
      const { mapped, earliestStepIndex } = H.mapServerErrors(fieldErrors, steps);
      let firstField = null;
      mapped.forEach((item) => {
        const errEl = document.getElementById(item.errId);
        if (errEl) {
          errEl.textContent = item.message;
          errEl.classList.remove('d-none');
        }
        if (!firstField && item.fieldId) {
          firstField = document.getElementById(item.fieldId);
        }
      });
      if (earliestStepIndex !== null && earliestStepIndex !== state.stepIndex) {
        state.stepIndex = earliestStepIndex;
        updateUrlHash(state.stepIndex, false);
        renderUI(false);
      }
      if (firstField) {
        setTimeout(() => firstField.focus(), 30);
      }
      return mapped.length > 0;
    }

    function setSubmitting(submitting) {
      state.isSubmitting = submitting;
      if (btnSubmit) btnSubmit.disabled = submitting;
      if (btnSubmitSpinner) btnSubmitSpinner.classList.toggle('d-none', !submitting);
      if (btnSubmitText) btnSubmitText.textContent = submitting ? 'Creating Workspace...' : 'Create Workspace';
    }

    function handleSubmissionError(err, fallbackMsg) {
      if (err?.status === 429) {
        showAlert('Too many attempts, please try again later.', 'danger');
        return;
      }
      if ((err?.status >= 500) || err?.status === 0) {
        showAlert('Something went wrong on our end. Please try again in a moment.', 'danger');
        return;
      }
      const hadMapped = applyServerFieldErrors(err);
      showAlert(err?.message || (hadMapped ? 'Please fix the highlighted errors.' : fallbackMsg), 'danger');
    }

    document.getElementById('register-flow-form')?.addEventListener('submit', async (e) => {
      e.preventDefault();
      if (state.isSubmitting) return;
      if (!validateCurrentStep()) return;

      setSubmitting(true);
      const wakeTimer = setTimeout(() => {
        showAlert('Waking the server, this can take a minute...', 'info');
      }, 10000);

      try {
        await fetch('/api/auth/csrf', { credentials: 'same-origin' }).catch(() => {});

        if (state.createOrgForExistingUser) {
          const v = getFormValues();
          const orgPayload = {
            accountType: 'ORGANIZATION',
            organizationName: H.trimOrNull(v.orgName),
            organizationEmail: H.trimOrNull(v.orgEmail),
            contactNumber: H.trimOrNull(v.orgPhone),
            industry: H.trimOrNull(v.orgIndustry),
            workspaceName: H.trimOrNull(v.orgName),
            workspaceColor: 'Purple',
            timeZone: detectedTz,
            termsAccepted: Boolean(v.acceptTerms),
            privacyAccepted: Boolean(v.acceptPrivacy)
          };
          await Api.post('/api/setup/organizations', orgPayload);
          state.stepIndex = FLOWS.EXISTING_USER_ORG.length - 1;
          renderUI(false);
          return;
        }

        const payload = H.buildRegisterPayload(getFormValues(), state);
        const result = await Api.post('/api/setup/register', payload);
        clearDraftStorage();
        window.location.href = (result && result.redirectUrl) ? result.redirectUrl : '/pages/dashboard/dashboard.html';
      } catch (err) {
        handleSubmissionError(err, 'Registration failed. Please check your details.');
        setSubmitting(false);
      } finally {
        clearTimeout(wakeTimer);
      }
    });

    // Load config + password rules non-blockingly
    Api.get('/api/setup/password-rules').then((rules) => {
      if (rules && rules.minLength) {
        state.passwordRules = rules;
        renderPasswordChecklist();
      }
    }).catch(() => {});

    Api.get('/api/setup/config').then((cfg) => {
      if (cfg && cfg.turnstileEnabled && cfg.turnstileSiteKey) {
        state.turnstileEnabled = true;
        state.turnstileSiteKey = cfg.turnstileSiteKey;
        const container = document.getElementById('turnstile-container');
        if (container) container.classList.remove('d-none');
        const script = document.createElement('script');
        script.src = 'https://challenges.cloudflare.com/turnstile/v0/api.js?render=explicit';
        script.async = true;
        script.defer = true;
        script.onload = () => {
          if (window.turnstile && container) {
            state.turnstileWidgetId = window.turnstile.render(container, {
              sitekey: state.turnstileSiteKey,
              callback: (token) => { state.turnstileToken = token; },
              'expired-callback': () => { state.turnstileToken = null; }
            });
          }
        };
        document.head.appendChild(script);
      }
    }).catch(() => {});

    restoreDraftFromSession();
    syncStepFromHash();
    renderUI(false);
  });
})();
