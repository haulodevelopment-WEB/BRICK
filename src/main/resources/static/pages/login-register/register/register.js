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

    const detectedTz = (Intl.DateTimeFormat().resolvedOptions().timeZone || 'Asia/Kolkata');
    const tzLabel = document.getElementById('detected-timezone-label');
    if (tzLabel) tzLabel.textContent = detectedTz;

    const state = {
      accountType: 'PERSONAL',
      stepIndex: 0,
      workspaceColor: 'Purple',
      profilePictureData: null,
      organizationLogoData: null
    };

    const alertBox = document.getElementById('register-alert');
    const alertText = document.getElementById('register-alert-text');
    const stepperTrack = document.getElementById('stepper-track');
    const stepEyebrow = document.getElementById('step-eyebrow');
    const stepTitle = document.getElementById('step-title');
    const stepDesc = document.getElementById('step-desc');

    const btnCancel = document.getElementById('btn-cancel-link');
    const btnBack = document.getElementById('btn-back');
    const btnContinue = document.getElementById('btn-continue');
    const btnSubmit = document.getElementById('btn-submit');
    const btnSubmitText = document.getElementById('btn-submit-text');
    const formNavBar = document.getElementById('form-nav-bar');

    const FLOWS = {
      PERSONAL: [
        { id: 'step-account-type', label: 'Account Type', eyebrow: 'STEP 1 OF 3', title: 'How would you like to use the platform?', desc: 'Select an account type to tailor your setup.' },
        { id: 'step-credentials', label: 'Personal Details', eyebrow: 'STEP 2 OF 3', title: 'Personal Details & Credentials', desc: 'Create your private personal account.' },
        { id: 'step-workspace-setup', label: 'Workspace Setup', eyebrow: 'STEP 3 OF 3', title: 'Personal Workspace Setup', desc: 'Configure your private personal workspace.' }
      ],
      ORGANIZATION: [
        { id: 'step-account-type', label: 'Account Type', eyebrow: 'STEP 1 OF 4', title: 'How would you like to use the platform?', desc: 'Select an account type to tailor your setup.' },
        { id: 'step-org-details', label: 'Organization', eyebrow: 'STEP 2 OF 4', title: 'Organization Details', desc: 'Enter your company or team details.' },
        { id: 'step-credentials', label: 'Admin Details', eyebrow: 'STEP 3 OF 4', title: 'Organization Admin Details', desc: 'Set up the Organization Owner account.' },
        { id: 'step-workspace-setup', label: 'Workspace Setup', eyebrow: 'STEP 4 OF 4', title: 'Organization Workspace Setup', desc: 'Configure your organization workspace.' },
        { id: 'step-org-next', label: 'Get Started', eyebrow: 'COMPLETE', title: 'Invite Team Members', desc: 'Your organization workspace is ready.' }
      ]
    };

    function showAlert(msg, type) {
      if (!alertBox || !alertText) return;
      alertBox.className = `alert alert-${type || 'danger'}`;
      alertText.textContent = msg;
      alertBox.classList.remove('d-none');
    }

    function hideAlert() {
      if (alertBox) alertBox.classList.add('d-none');
    }

    function setErr(id, show) {
      const el = document.getElementById(id);
      if (el) el.classList.toggle('d-none', !show);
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
    bindImageUpload('org-logo-dropzone', 'org-logo-input', 'org-logo-idle', 'org-logo-preview-wrap', 'org-logo-preview', 'org-logo-filename', 'btn-remove-org-logo', (v) => { state.organizationLogoData = v; });

    document.querySelectorAll('.account-type-card').forEach((card) => {
      card.addEventListener('click', () => {
        document.querySelectorAll('.account-type-card').forEach(c => c.classList.remove('selected'));
        card.classList.add('selected');
        state.accountType = card.dataset.accountType === 'ORGANIZATION' ? 'ORGANIZATION' : 'PERSONAL';
        renderUI();
      });
    });

    document.querySelectorAll('#ws-color-swatches .color-swatch').forEach((swatch) => {
      swatch.addEventListener('click', () => {
        document.querySelectorAll('#ws-color-swatches .color-swatch').forEach(s => s.classList.remove('selected'));
        swatch.classList.add('selected');
        state.workspaceColor = swatch.dataset.color || 'Purple';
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
      } else {
        if (credsTitle) credsTitle.textContent = 'Organization Admin Details';
        if (credsSub) credsSub.textContent = 'Set up the Organization Owner account.';
        if (lblName) lblName.innerHTML = 'Admin Full Name <span class="required-asterisk">*</span>';
        if (lblEmail) lblEmail.innerHTML = 'Admin Email <span class="required-asterisk">*</span>';
        if (lblAvatar) lblAvatar.innerHTML = 'Admin Profile Picture <span class="optional-hint">(optional)</span>';
        if (wsTitle) wsTitle.textContent = 'Organization Workspace Setup';
        if (autoWsType) autoWsType.textContent = 'Organization';
        wsColorField?.classList.add('d-none');
        if (wsNameInput && !wsNameInput.value.trim() && orgNameInput?.value.trim()) {
          wsNameInput.value = `${orgNameInput.value.trim()} Workspace`;
        }
      }
    }

    function renderUI() {
      const steps = FLOWS[state.accountType];
      const currentStep = steps[state.stepIndex] || steps[0];
      const isPostComplete = currentStep.id === 'step-org-next';
      const isFormLastStep = currentStep.id === 'step-workspace-setup';

      if (stepperTrack) {
        const visibleSteps = steps.filter(s => s.id !== 'step-org-next');
        stepperTrack.innerHTML = visibleSteps.map((s, idx) => {
          const active = idx === state.stepIndex ? 'active' : '';
          const completed = idx < state.stepIndex ? 'completed' : '';
          const conn = idx < visibleSteps.length - 1 ? `<div class="step-connector ${idx < state.stepIndex ? 'completed' : ''}"></div>` : '';
          return `
            <div class="step-node ${active} ${completed}">
              <div class="step-circle"><span class="step-num">${idx + 1}</span></div>
              <span class="step-label">${s.label}</span>
            </div>${conn}`;
        }).join('');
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

      document.querySelectorAll('.form-step-section').forEach(sec => sec.classList.remove('active'));
      document.getElementById(currentStep.id)?.classList.add('active');

      syncContextualLabels();

      if (formNavBar) formNavBar.classList.toggle('d-none', isPostComplete);
      btnCancel?.classList.toggle('d-none', state.stepIndex > 0);
      btnBack?.classList.toggle('d-none', state.stepIndex === 0 || isPostComplete);
      btnContinue?.classList.toggle('d-none', isFormLastStep || isPostComplete);
      btnSubmit?.classList.toggle('d-none', !isFormLastStep);
    }

    function validateCurrentStep() {
      hideAlert();
      const steps = FLOWS[state.accountType];
      const currentId = steps[state.stepIndex].id;
      let ok = true;

      if (currentId === 'step-org-details') {
        const orgName = document.getElementById('org-name')?.value.trim() || '';
        const orgEmail = document.getElementById('org-email')?.value.trim() || '';
        const orgType = document.getElementById('org-type')?.value || '';
        const orgIndustry = document.getElementById('org-industry')?.value || '';
        const orgSize = document.getElementById('org-size')?.value || '';

        setErr('err-org-name', orgName.length < 2);
        if (orgName.length < 2) ok = false;
        const emailOk = /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(orgEmail);
        setErr('err-org-email', !emailOk);
        if (!emailOk) ok = false;
        setErr('err-org-type', !orgType);
        if (!orgType) ok = false;
        setErr('err-org-industry', !orgIndustry);
        if (!orgIndustry) ok = false;
        setErr('err-org-size', !orgSize);
        if (!orgSize) ok = false;
      }

      if (currentId === 'step-credentials') {
        const fullName = document.getElementById('user-full-name')?.value.trim() || '';
        const email = document.getElementById('user-email')?.value.trim() || '';
        const pw = document.getElementById('user-password')?.value || '';
        const cpw = document.getElementById('user-confirm-password')?.value || '';

        setErr('err-full-name', fullName.length < 2);
        if (fullName.length < 2) ok = false;
        const emailOk = /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email);
        setErr('err-email', !emailOk);
        if (!emailOk) ok = false;
        setErr('err-password', pw.length < 8);
        if (pw.length < 8) ok = false;
        setErr('err-confirm-password', !pw || pw !== cpw);
        if (!pw || pw !== cpw) ok = false;
      }

      if (currentId === 'step-workspace-setup') {
        const wsName = document.getElementById('ws-name')?.value.trim() || '';
        const terms = Boolean(document.getElementById('accept-terms')?.checked);
        const privacy = Boolean(document.getElementById('accept-privacy')?.checked);

        setErr('err-ws-name', wsName.length < 2);
        if (wsName.length < 2) ok = false;
        setErr('err-terms', !terms);
        if (!terms) ok = false;
        setErr('err-privacy', !privacy);
        if (!privacy) ok = false;
      }

      if (!ok) {
        showAlert('Please fill in all required fields correctly.', 'danger');
      }
      return ok;
    }

    btnContinue?.addEventListener('click', () => {
      if (!validateCurrentStep()) return;
      state.stepIndex++;
      renderUI();
    });

    btnBack?.addEventListener('click', () => {
      hideAlert();
      if (state.stepIndex > 0) {
        state.stepIndex--;
        renderUI();
      }
    });

    document.getElementById('register-flow-form')?.addEventListener('submit', async (e) => {
      e.preventDefault();
      if (!validateCurrentStep()) return;

      if (btnSubmit) btnSubmit.disabled = true;
      if (btnSubmitText) btnSubmitText.textContent = 'Creating Workspace...';

      const email = document.getElementById('user-email').value.trim();
      const password = document.getElementById('user-password').value;

      const payload = {
        accountType: state.accountType,
        fullName: document.getElementById('user-full-name').value.trim(),
        email,
        password,
        confirmPassword: document.getElementById('user-confirm-password').value,
        profilePicture: state.profilePictureData,
        timeZone: detectedTz,
        workspaceName: document.getElementById('ws-name').value.trim(),
        workspaceIcon: document.getElementById('ws-icon-text')?.value.trim() || null,
        workspaceColor: state.accountType === 'PERSONAL' ? state.workspaceColor : 'Purple',
        workspaceDescription: document.getElementById('ws-desc')?.value.trim() || null,
        termsAccepted: Boolean(document.getElementById('accept-terms').checked),
        privacyAccepted: Boolean(document.getElementById('accept-privacy').checked)
      };

      if (state.accountType === 'ORGANIZATION') {
        payload.organizationName = document.getElementById('org-name').value.trim();
        payload.organizationLogo = state.organizationLogoData;
        payload.organizationEmail = document.getElementById('org-email').value.trim();
        payload.contactNumber = document.getElementById('org-phone')?.value.trim() || null;
        payload.organizationType = document.getElementById('org-type').value;
        payload.industry = document.getElementById('org-industry').value;
        payload.organizationSize = document.getElementById('org-size').value;
      }

      try {
        await Api.post('/api/setup/register-company', payload);
        try {
          await Auth.login(email, password);
        } catch (_) {
          window.location.href = `/pages/login-register/login/login.html?email=${encodeURIComponent(email)}`;
          return;
        }

        if (state.accountType === 'ORGANIZATION') {
          state.stepIndex = FLOWS.ORGANIZATION.length - 1;
          renderUI();
        } else {
          window.location.href = '/pages/dashboard/dashboard.html';
        }
      } catch (err) {
        showAlert(err.message || 'Registration failed. Please check your details.', 'danger');
        if (btnSubmit) btnSubmit.disabled = false;
        if (btnSubmitText) btnSubmitText.textContent = 'Create Workspace';
      }
    });

    renderUI();
  });
})();
