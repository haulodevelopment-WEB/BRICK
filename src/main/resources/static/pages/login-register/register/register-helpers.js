(function (root, factory) {
  if (typeof module === 'object' && module.exports) {
    module.exports = factory();
  } else {
    root.BrickRegisterHelpers = factory();
  }
}(typeof self !== 'undefined' ? self : this, function () {
  'use strict';

  const DEFAULT_PASSWORD_RULES = {
    minLength: 8,
    maxLength: 128,
    disallowedPasswords: [
      'password', 'password123', '12345678', '123456789', 'qwerty123',
      'admin123', 'letmein', 'letmein123', 'welcome123', 'brick123',
      'passw0rd', 'iloveyou', 'changeme', 'default123'
    ]
  };

  function trimOrNull(val) {
    if (val === null || val === undefined) return null;
    const s = String(val).trim();
    return s.length > 0 ? s : null;
  }

  function normalizeDate(val) {
    const s = trimOrNull(val);
    if (!s) return null;
    if (/^\d{4}-\d{2}-\d{2}$/.test(s)) return s;
    const d = new Date(s);
    if (Number.isNaN(d.getTime())) return null;
    const y = d.getUTCFullYear();
    const m = String(d.getUTCMonth() + 1).padStart(2, '0');
    const day = String(d.getUTCDate()).padStart(2, '0');
    return `${y}-${m}-${day}`;
  }

  function isValidEmail(email) {
    const s = trimOrNull(email);
    if (!s) return false;
    return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(s);
  }

  function isValidUrl(url) {
    const s = trimOrNull(url);
    if (!s) return true;
    try {
      const parsed = new URL(s);
      return parsed.protocol === 'http:' || parsed.protocol === 'https:';
    } catch (_) {
      return false;
    }
  }

  function isValidYearEstablished(val, currentYear) {
    const s = trimOrNull(val);
    if (!s) return true;
    if (!/^\d{4}$/.test(s)) return false;
    const year = Number(s);
    const maxYear = Number(currentYear) || new Date().getFullYear();
    return Number.isInteger(year) && year >= 1800 && year <= maxYear;
  }

  function evaluatePasswordChecklist(password, rules) {
    const spec = rules || DEFAULT_PASSWORD_RULES;
    const minLen = Number(spec.minLength) || 8;
    const maxLen = Number(spec.maxLength) || 128;
    const disallowed = Array.isArray(spec.disallowedPasswords) ? spec.disallowedPasswords : DEFAULT_PASSWORD_RULES.disallowedPasswords;
    const pw = typeof password === 'string' ? password : '';
    const normalized = pw.trim().toLowerCase();

    const minOk = pw.length >= minLen;
    const maxOk = pw.length <= maxLen;
    const notDisallowed = pw.length > 0 && !disallowed.includes(normalized);

    return {
      valid: minOk && maxOk && notDisallowed,
      checks: [
        { id: 'minLength', ok: minOk, label: `At least ${minLen} characters` },
        { id: 'maxLength', ok: maxOk, label: `No more than ${maxLen} characters` },
        { id: 'notCommon', ok: notDisallowed, label: 'Not a common or compromised password' }
      ]
    };
  }

  const SERVER_KEY_MAP = {
    'account.fullName': ['user-full-name', 'err-full-name', 'step-credentials'],
    'fullName': ['user-full-name', 'err-full-name', 'step-credentials'],
    'account.email': ['user-email', 'err-email', 'step-credentials'],
    'email': ['user-email', 'err-email', 'step-credentials'],
    'account.password': ['user-password', 'err-password', 'step-credentials'],
    'password': ['user-password', 'err-password', 'step-credentials'],
    'account.confirmPassword': ['user-confirm-password', 'err-confirm-password', 'step-credentials'],
    'confirmPassword': ['user-confirm-password', 'err-confirm-password', 'step-credentials'],
    'account.jobTitle': ['user-job-title', 'err-job-title', 'step-credentials'],
    'jobTitle': ['user-job-title', 'err-job-title', 'step-credentials'],
    'account.phoneNumber': ['user-phone', 'err-phone', 'step-credentials'],
    'phoneNumber': ['user-phone', 'err-phone', 'step-credentials'],

    'workspace.name': ['ws-name', 'err-ws-name', 'step-workspace-setup'],
    'workspaceName': ['ws-name', 'err-ws-name', 'step-workspace-setup'],

    'company.name': ['org-name', 'err-org-name', 'step-org-details'],
    'organizationName': ['org-name', 'err-org-name', 'step-org-details'],
    'company.legalName': ['org-legal-name', 'err-org-legal-name', 'step-org-details'],
    'company.email': ['org-email', 'err-org-email', 'step-org-details'],
    'organizationEmail': ['org-email', 'err-org-email', 'step-org-details'],
    'company.industry': ['org-industry', 'err-org-industry', 'step-org-details'],
    'industry': ['org-industry', 'err-org-industry', 'step-org-details'],
    'company.yearEstablished': ['org-year-established', 'err-org-year', 'step-org-details'],

    'acceptTerms': ['accept-terms', 'err-terms', 'step-review'],
    'termsAccepted': ['accept-terms', 'err-terms', 'step-review'],
    'acceptPrivacy': ['accept-privacy', 'err-privacy', 'step-review'],
    'privacyAccepted': ['accept-privacy', 'err-privacy', 'step-review']
  };

  function mapServerErrors(errorsObj, steps) {
    if (!errorsObj || typeof errorsObj !== 'object') {
      return { mapped: [], earliestStepIndex: null };
    }
    const flowSteps = Array.isArray(steps) ? steps : [];
    const mapped = [];
    let earliestStepIndex = null;

    Object.entries(errorsObj).forEach(([rawKey, rawMsg]) => {
      const entry = SERVER_KEY_MAP[rawKey];
      if (!entry) return;
      const [fieldId, errId, stepId] = entry;
      const stepIndex = flowSteps.findIndex((s) => s.id === stepId);
      if (stepIndex !== -1 && (earliestStepIndex === null || stepIndex < earliestStepIndex)) {
        earliestStepIndex = stepIndex;
      }
      mapped.push({
        serverKey: rawKey,
        fieldId,
        errId,
        stepId,
        stepIndex,
        message: String(rawMsg || 'Invalid value.')
      });
    });

    return { mapped, earliestStepIndex };
  }

  function buildRegisterPayload(values, state) {
    const accountType = state.accountType === 'ORGANIZATION' ? 'ORGANIZATION' : 'PERSONAL';
    const tz = trimOrNull(values.timezone) || 'Asia/Kolkata';

    const payload = {
      accountType,
      account: {
        fullName: trimOrNull(values.fullName) || '',
        email: (trimOrNull(values.email) || '').toLowerCase(),
        password: values.password || '',
        confirmPassword: values.confirmPassword || '',
        jobTitle: trimOrNull(values.jobTitle),
        phoneNumber: trimOrNull(values.phoneNumber),
        profilePicture: state.profilePictureData || null
      },
      workspace: {
        name: accountType === 'ORGANIZATION' ? (trimOrNull(values.orgName) || '') : (trimOrNull(values.workspaceName) || ''),
        timezone: tz,
        icon: accountType === 'PERSONAL' ? trimOrNull(values.workspaceIcon) : null,
        color: accountType === 'PERSONAL' ? (trimOrNull(state.workspaceColor) || 'Purple') : 'Purple',
        description: accountType === 'PERSONAL' ? trimOrNull(values.workspaceDescription) : null
      },
      preferences: {
        theme: trimOrNull(values.theme) || 'LIGHT',
        dateFormat: trimOrNull(values.dateFormat) || 'YYYY-MM-DD',
        weekStartDay: trimOrNull(values.weekStartDay) || 'MONDAY',
        defaultView: trimOrNull(values.defaultView) || 'TODAY'
      },
      acceptTerms: Boolean(values.acceptTerms),
      acceptPrivacy: Boolean(values.acceptPrivacy),
      honeypot: values.honeypot || '',
      turnstileToken: trimOrNull(values.turnstileToken)
    };

    if (accountType === 'ORGANIZATION') {
      const yearRaw = trimOrNull(values.yearEstablished);
      payload.company = {
        name: trimOrNull(values.orgName) || '',
        legalName: trimOrNull(values.orgLegalName),
        industry: trimOrNull(values.orgIndustry),
        yearEstablished: yearRaw ? Number(yearRaw) : null,
        email: trimOrNull(values.orgEmail),
        contactNumber: trimOrNull(values.orgPhone),
        timezone: tz
      };
    }

    return payload;
  }

  function validateStepFields(stepId, values, context) {
    const errors = {};
    const rules = context?.passwordRules || DEFAULT_PASSWORD_RULES;
    const currentYear = context?.currentYear || new Date().getFullYear();

    if (stepId === 'step-account-type') {
      if (context?.accountType !== 'PERSONAL' && context?.accountType !== 'ORGANIZATION') {
        errors['accountType'] = { fieldId: 'card-type-personal', errId: null, message: 'Please choose Personal or Organization.' };
      }
    }

    if (stepId === 'step-org-details') {
      if ((trimOrNull(values.orgName) || '').length < 2) {
        errors['company.name'] = { fieldId: 'org-name', errId: 'err-org-name', message: 'Please enter your organization name (at least 2 characters).' };
      }
      if (!isValidEmail(values.orgEmail)) {
        errors['company.email'] = { fieldId: 'org-email', errId: 'err-org-email', message: 'Please enter a valid organization email.' };
      }
      if (!trimOrNull(values.orgIndustry)) {
        errors['company.industry'] = { fieldId: 'org-industry', errId: 'err-org-industry', message: 'Please select an industry.' };
      }
      if (!isValidYearEstablished(values.yearEstablished, currentYear)) {
        errors['company.yearEstablished'] = { fieldId: 'org-year-established', errId: 'err-org-year', message: `Year established must be between 1800 and ${currentYear}.` };
      }
    }

    if (stepId === 'step-credentials') {
      if ((trimOrNull(values.fullName) || '').length < 2) {
        errors['account.fullName'] = { fieldId: 'user-full-name', errId: 'err-full-name', message: 'Please enter your full name (at least 2 characters).' };
      }
      if (!isValidEmail(values.email)) {
        errors['account.email'] = { fieldId: 'user-email', errId: 'err-email', message: 'Please enter a valid email address.' };
      }
      const pwEval = evaluatePasswordChecklist(values.password || '', rules);
      if (!pwEval.valid) {
        const failed = pwEval.checks.find((c) => !c.ok);
        errors['account.password'] = { fieldId: 'user-password', errId: 'err-password', message: failed ? failed.label : 'Password does not meet policy requirements.' };
      }
      if (!values.password || values.password !== (values.confirmPassword || '')) {
        errors['account.confirmPassword'] = { fieldId: 'user-confirm-password', errId: 'err-confirm-password', message: 'Passwords do not match.' };
      }
    }

    if (stepId === 'step-workspace-setup') {
      if ((trimOrNull(values.workspaceName) || '').length < 2) {
        errors['workspace.name'] = { fieldId: 'ws-name', errId: 'err-ws-name', message: 'Please enter a workspace name (at least 2 characters).' };
      }
    }

    if (stepId === 'step-review') {
      if (!values.acceptTerms) {
        errors['acceptTerms'] = { fieldId: 'accept-terms', errId: 'err-terms', message: 'Please accept the Terms & Conditions.' };
      }
      if (!values.acceptPrivacy) {
        errors['acceptPrivacy'] = { fieldId: 'accept-privacy', errId: 'err-privacy', message: 'Please accept the Privacy Policy.' };
      }
    }

    return {
      ok: Object.keys(errors).length === 0,
      errors
    };
  }

  function parseStepHash(hashStr) {
    if (!hashStr) return null;
    const match = String(hashStr).match(/^#step-(\d+)$/);
    if (!match) return null;
    const num = Number(match[1]);
    return Number.isInteger(num) && num >= 1 ? num - 1 : null;
  }

  return {
    DEFAULT_PASSWORD_RULES,
    trimOrNull,
    normalizeDate,
    isValidEmail,
    isValidUrl,
    isValidYearEstablished,
    evaluatePasswordChecklist,
    mapServerErrors,
    buildRegisterPayload,
    validateStepFields,
    parseStepHash
  };
}));
