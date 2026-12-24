(function () {
  'use strict';

  const state = {
    tab: window.location.hash === '#history' ? 'history' : 'select',
    includeDocument: true,
    includeCard: true,
    previewData: null,
    docFields: [],
    cardFields: [],
    docTitle: '',
    docTheme: 'EXECUTIVE_LIGHT',
    pageFormat: 'A4',
    cardTemplate: 'BRICK_LIME',
    linkAccessType: 'ANYONE_WITH_LINK',
    expiryPreset: '7_DAYS',
    customExpiryAt: '',
    password: '',
    allowDownload: true,
    profileMode: 'SNAPSHOT',
    recipientEmailsText: '',
    generatedDoc: null,
    generatedCard: null,
    createdBundle: null,
    links: [],
    history: []
  };

  function csrfHeaders() {
    const h = window.Api ? window.Api.csrfHeaders({ 'Content-Type': 'application/json' }) : { 'Content-Type': 'application/json' };
    return h;
  }

  function esc(str) { return window.BrickUtils ? window.BrickUtils.esc(str) : String(str ?? ''); }

  function toast(msg, err) {
    const el = document.getElementById('profile-toast');
    if (!el) return;
    el.textContent = msg;
    el.className = 'profile-toast' + (err ? ' is-error' : '');
    clearTimeout(toast._t);
    toast._t = setTimeout(() => el.classList.add('d-none'), 3200);
  }

  function fmtDate(iso) {
    if (!iso) return '—';
    const d = new Date(iso);
    if (Number.isNaN(d.getTime())) return '—';
    return d.toLocaleDateString('en-GB', { day: '2-digit', month: 'short', year: 'numeric' });
  }

  async function apiJson(url, opts = {}) {
    const res = await fetch(url, {
      credentials: 'same-origin',
      ...opts,
      headers: {
        ...(opts.body ? csrfHeaders() : {}),
        ...(opts.headers || {})
      }
    });
    if (res.status === 401) {
      window.location.href = '/pages/login-register/login/login.html';
      return null;
    }
    const json = await res.json().catch(() => ({}));
    if (!res.ok || json.success === false) {
      throw new Error(json.message || `Request failed (${res.status})`);
    }
    return 'data' in json ? json.data : json;
  }

  async function initShell() {
    let user = null;
    try {
      if (window.Auth?.requireAuth) user = await Auth.requireAuth();
      else if (window.Auth?.checkSession) user = await Auth.checkSession();
    } catch (_) {}
    if (!user) {
      if (window.Api && typeof window.Api.redirectToLogin === 'function') {
        window.Api.redirectToLogin();
      }
      return;
    }
    try {
      const sb = document.getElementById('sidebar-mount');
      if (sb) {
        const r = await fetch('/fragments/sidebar/sidebar.html?v=23');
        if (r.ok) { sb.innerHTML = await r.text(); window.Sidebar?.init(user); }
      }
      const nb = document.getElementById('navbar-mount');
      if (nb) {
        const r = await fetch('/fragments/navbar/navbar.html?v=15');
        if (r.ok) { nb.innerHTML = await r.text(); window.Navbar?.init(user); }
      }
    } catch (_) {}
  }

  async function loadInitialData() {
    const data = await apiJson('/api/profile/me/share-preview');
    if (!data) return;
    state.previewData = data;
    state.docFields = [...(data.selectedDocumentFields || [])];
    state.cardFields = [...(data.selectedCardFields || [])];
    state.docTheme = data.preferences?.defaultDocTheme || 'EXECUTIVE_LIGHT';
    state.cardTemplate = data.preferences?.defaultCardTheme || 'BRICK_LIME';
    state.pageFormat = data.preferences?.defaultPageFormat || 'A4';
    state.allowDownload = data.preferences?.defaultAllowDownload !== false;
    state.profileMode = data.preferences?.defaultProfileMode || 'SNAPSHOT';
    state.docTitle = `${data.sourceProfile?.fullName || 'Member'} - Professional Profile`;
    await refreshLinksAndHistory();
    render();
  }

  async function refreshPreview() {
    const updated = await apiJson('/api/profile/me/share-preview', {
      method: 'POST',
      body: JSON.stringify({
        documentFields: state.docFields,
        cardFields: state.cardFields
      })
    });
    if (updated) {
      state.previewData = updated;
      render();
    }
  }

  async function refreshLinksAndHistory() {
    const [links, history] = await Promise.all([
      apiJson('/api/profile/me/share-links'),
      apiJson('/api/profile/me/share-history')
    ]);
    state.links = links || [];
    state.history = history || [];
  }

  function switchTab(next) {
    state.tab = next;
    document.querySelectorAll('[data-sp-tab]').forEach(btn => {
      btn.classList.toggle('active', btn.dataset.spTab === next);
    });
    render();
  }

  function render() {
    document.querySelectorAll('[data-sp-tab]').forEach(btn => {
      btn.classList.toggle('active', btn.dataset.spTab === state.tab);
    });
    const mount = document.getElementById('sp-mount');
    if (!mount || !state.previewData) return;

    if (state.tab === 'select') {
      renderSelectTab(mount);
    } else if (state.tab === 'customize') {
      renderCustomizeTab(mount);
    } else if (state.tab === 'share') {
      renderShareTab(mount);
    } else {
      renderHistoryTab(mount);
    }
  }

  function renderSelectTab(mount) {
    const canContinue = state.includeDocument || state.includeCard;
    mount.innerHTML = `
      <div class="sp-choice-grid">
        <div class="sp-choice-card ${state.includeDocument ? 'selected' : ''}" id="card-select-doc">
          <div>
            <div class="sp-choice-head">
              <h2 class="profile-card-title">Detailed Profile Document</h2>
              <span class="sp-format-pill">PDF · A4</span>
            </div>
            <p class="profile-item-sub" style="margin-top:0.5rem;">A formal multi-section profile introduction with your approved employment details, skills, achievements, and work summary.</p>
          </div>
          <div style="display:flex;align-items:center;justify-content:space-between;">
            <label style="font-size:0.82rem;font-weight:700;cursor:pointer;">
              <input type="checkbox" id="chk-include-doc" ${state.includeDocument ? 'checked' : ''} /> Include Document PDF
            </label>
            <button type="button" class="profile-btn-secondary" id="btn-quick-doc">Download PDF</button>
          </div>
        </div>

        <div class="sp-choice-card ${state.includeCard ? 'selected' : ''}" id="card-select-card">
          <div>
            <div class="sp-choice-head">
              <h2 class="profile-card-title">Digital Profile Card</h2>
              <span class="sp-format-pill">PNG · PDF · QR</span>
            </div>
            <p class="profile-item-sub" style="margin-top:0.5rem;">A compact visual business card with your photo/initials, designation, organization, approved contacts, and scannable QR code.</p>
          </div>
          <div style="display:flex;align-items:center;justify-content:space-between;">
            <label style="font-size:0.82rem;font-weight:700;cursor:pointer;">
              <input type="checkbox" id="chk-include-card" ${state.includeCard ? 'checked' : ''} /> Include Digital Card
            </label>
            <button type="button" class="profile-btn-secondary" id="btn-quick-card">Download PNG</button>
          </div>
        </div>
      </div>

      <div class="sp-actions-row" style="margin-top:1.25rem;justify-content:flex-end;">
        <button type="button" class="profile-btn-primary" id="btn-continue-customize" ${canContinue ? '' : 'disabled'}>
          Continue to customize &rarr;
        </button>
      </div>
    `;

    mount.querySelector('#chk-include-doc')?.addEventListener('change', (e) => {
      state.includeDocument = e.target.checked;
      render();
    });
    mount.querySelector('#chk-include-card')?.addEventListener('change', (e) => {
      state.includeCard = e.target.checked;
      render();
    });
    mount.querySelector('#btn-continue-customize')?.addEventListener('click', () => switchTab('customize'));
    mount.querySelector('#btn-quick-doc')?.addEventListener('click', downloadDocumentNow);
    mount.querySelector('#btn-quick-card')?.addEventListener('click', () => downloadCardNow('png'));
  }

  function renderCustomizeTab(mount) {
    const p = state.previewData;
    const docOpts = p.documentFieldOptions || [];
    const cardOpts = p.cardFieldOptions || [];

    mount.innerHTML = `
      <div class="sp-workspace-grid">
        <div class="sp-panel">
          ${state.includeDocument ? `
            <div class="sp-fields-section">
              <h3>Detailed Document Fields</h3>
              <div class="sp-label" style="margin-top:0.4rem;">Document Title</div>
              <input id="sp-doc-title-input" class="sp-input" value="${esc(state.docTitle)}" style="margin-bottom:0.5rem;" />
              <div class="sp-form-grid" style="margin-bottom:0.65rem;">
                <div>
                  <span class="sp-label">Theme</span>
                  <select id="sp-doc-theme-select" class="sp-select">
                    <option value="EXECUTIVE_LIGHT" ${state.docTheme === 'EXECUTIVE_LIGHT' ? 'selected' : ''}>Executive Light</option>
                    <option value="SLATE_DARK" ${state.docTheme === 'SLATE_DARK' ? 'selected' : ''}>Slate Dark</option>
                    <option value="BRICK_LIME" ${state.docTheme === 'BRICK_LIME' ? 'selected' : ''}>Brick Lime</option>
                  </select>
                </div>
                <div>
                  <span class="sp-label">Page Size</span>
                  <select id="sp-doc-page-select" class="sp-select">
                    <option value="A4" ${state.pageFormat === 'A4' ? 'selected' : ''}>A4</option>
                    <option value="LETTER" ${state.pageFormat === 'LETTER' ? 'selected' : ''}>Letter</option>
                  </select>
                </div>
              </div>
              ${docOpts.map(o => `
                <label class="sp-field-row">
                  <span>
                    <input type="checkbox" class="sp-doc-field-cb" value="${esc(o.key)}" ${state.docFields.includes(o.key) ? 'checked' : ''} ${o.mandatory ? 'disabled' : ''} />
                    ${esc(o.label)}
                  </span>
                  ${o.available ? '' : '<span class="profile-item-sub">empty</span>'}
                </label>
              `).join('')}
            </div>
          ` : ''}

          ${state.includeCard ? `
            <div class="sp-fields-section">
              <h3>Digital Profile Card Fields</h3>
              <div style="margin-bottom:0.65rem;">
                <span class="sp-label">Card Design Template</span>
                <select id="sp-card-tpl-select" class="sp-select">
                  <option value="BRICK_LIME" ${state.cardTemplate === 'BRICK_LIME' ? 'selected' : ''}>Brick Lime</option>
                  <option value="MIDNIGHT_SLATE" ${state.cardTemplate === 'MIDNIGHT_SLATE' ? 'selected' : ''}>Midnight Slate</option>
                  <option value="MINIMAL_STONE" ${state.cardTemplate === 'MINIMAL_STONE' ? 'selected' : ''}>Minimal Stone</option>
                  <option value="CLASSIC_LIGHT" ${state.cardTemplate === 'CLASSIC_LIGHT' ? 'selected' : ''}>Classic White</option>
                </select>
              </div>
              ${cardOpts.map(o => `
                <label class="sp-field-row">
                  <span>
                    <input type="checkbox" class="sp-card-field-cb" value="${esc(o.key)}" ${state.cardFields.includes(o.key) ? 'checked' : ''} ${o.mandatory ? 'disabled' : ''} />
                    ${esc(o.label)}
                  </span>
                </label>
              `).join('')}
            </div>
          ` : ''}

          <div class="sp-actions-row">
            <button type="button" class="profile-btn-secondary" id="btn-save-share-prefs">Save Default Preferences</button>
            <button type="button" class="profile-btn-primary" id="btn-goto-share-step">Next: Share / Download &rarr;</button>
          </div>
        </div>

        <div class="sp-preview-stack">
          ${state.includeCard ? renderCardPreviewHtml(p.cardPreview) : ''}
          ${state.includeDocument ? renderDocumentPreviewHtml(p.documentPreview) : ''}
        </div>
      </div>
    `;

    mount.querySelector('#sp-doc-title-input')?.addEventListener('input', (e) => { state.docTitle = e.target.value; });
    mount.querySelector('#sp-doc-theme-select')?.addEventListener('change', (e) => { state.docTheme = e.target.value; render(); });
    mount.querySelector('#sp-doc-page-select')?.addEventListener('change', (e) => { state.pageFormat = e.target.value; });
    mount.querySelector('#sp-card-tpl-select')?.addEventListener('change', (e) => { state.cardTemplate = e.target.value; render(); });

    mount.querySelectorAll('.sp-doc-field-cb').forEach(cb => {
      cb.addEventListener('change', () => {
        if (cb.checked) state.docFields.push(cb.value);
        else state.docFields = state.docFields.filter(x => x !== cb.value);
        refreshPreview();
      });
    });
    mount.querySelectorAll('.sp-card-field-cb').forEach(cb => {
      cb.addEventListener('change', () => {
        if (cb.checked) state.cardFields.push(cb.value);
        else state.cardFields = state.cardFields.filter(x => x !== cb.value);
        refreshPreview();
      });
    });

    mount.querySelector('#btn-save-share-prefs')?.addEventListener('click', savePreferences);
    mount.querySelector('#btn-goto-share-step')?.addEventListener('click', () => switchTab('share'));
  }

  function isPersonalShareMode() {
    return String(document.documentElement.dataset.accountType || window.Auth?.getCurrentUser?.()?.accountType || '').toUpperCase() === 'PERSONAL';
  }

  function renderCardPreviewHtml(card) {
    if (!card) return '';
    const isPersonal = isPersonalShareMode();
    const sub = (isPersonal ? [card.jobTitle, card.organizationName] : [card.jobTitle, card.departmentName, card.organizationName]).filter(Boolean).join(' · ');
    const avatarHtml = card.avatarUrl
      ? `<img src="${esc(card.avatarUrl)}" alt="${esc(card.fullName)}" />`
      : esc(card.initials || 'BR');

    return `
      <div class="sp-panel">
        <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:0.85rem;">
          <h3 style="margin:0;font-size:0.95rem;font-weight:800;">Digital Profile Card Preview</h3>
          <div style="display:flex;gap:0.45rem;">
            <button type="button" class="profile-btn-secondary" id="btn-prev-card-png">Download PNG</button>
            <button type="button" class="profile-btn-secondary" id="btn-prev-card-pdf">Download PDF</button>
          </div>
        </div>
        <div class="sp-card-canvas sp-card-canvas--${esc(state.cardTemplate)}">
          <div>
            <div class="sp-card-brand"><span class="sp-card-wordmark">brick.</span><span>Verified in BRICK</span></div>
            <div class="sp-card-id-row">
              <div class="sp-avatar-badge">${avatarHtml}</div>
              <div>
                <h4 class="sp-card-name">${esc(card.fullName)}</h4>
                <div class="sp-card-role">${esc(sub)}</div>
              </div>
            </div>
            <div class="sp-card-contacts">
              ${card.experienceLabel ? `<span><strong>Experience:</strong> ${esc(card.experienceLabel)}</span>` : ''}
              ${card.workEmail ? `<span>${esc(card.workEmail)}</span>` : ''}
              ${card.phoneNumber ? `<span>${esc(card.phoneNumber)}</span>` : ''}
              ${card.workLocation ? `<span>${esc(card.workLocation)}</span>` : ''}
              ${card.websiteOrLinkedIn ? `<span>${esc(card.websiteOrLinkedIn)}</span>` : ''}
              ${Array.isArray(card.skills) && card.skills.length ? `<span><strong>Skills:</strong> ${card.skills.slice(0, 5).map(esc).join(', ')}</span>` : ''}
              ${card.professionalSummary ? `<span style="margin-top:0.25rem;opacity:0.82;">${esc(card.professionalSummary)}</span>` : ''}
            </div>
          </div>
          ${state.cardFields.includes('QR_CODE') ? `
            <div class="sp-card-qr-box">
              <div style="width:82px;height:82px;display:flex;align-items:center;justify-content:center;font-size:0.7rem;font-weight:800;">QR READY</div>
              <div class="sp-card-qr-caption">Scan to view</div>
            </div>
          ` : ''}
        </div>
      </div>
    `;
  }

  function renderDocumentPreviewHtml(doc) {
    if (!doc) return '';
    const isPersonal = isPersonalShareMode();
    return `
      <div class="sp-panel">
        <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:0.85rem;">
          <h3 style="margin:0;font-size:0.95rem;font-weight:800;">Detailed Profile Document Preview (${esc(state.pageFormat)})</h3>
          <button type="button" class="profile-btn-secondary" id="btn-prev-doc-pdf">Download PDF</button>
        </div>
        <div class="sp-doc-sheet">
          <div class="sp-doc-banner sp-doc-banner--${esc(state.docTheme)}">
            <h2 style="margin:0;font-size:1.3rem;">${esc(doc.fullName)}</h2>
            <div style="font-size:0.86rem;opacity:0.9;margin-top:0.2rem;">
              ${esc((isPersonal ? [doc.jobTitle, doc.organizationName] : [doc.jobTitle, doc.departmentName, doc.organizationName]).filter(Boolean).join(' · '))}
            </div>
          </div>
          <div class="sp-doc-body">
            ${doc.professionalSummary ? `<div class="sp-doc-sec"><h4>01. Professional Introduction</h4><p>${esc(doc.professionalSummary)}</p></div>` : ''}
            ${(doc.workEmail || doc.phoneNumber || doc.workLocation || doc.organizationName) ? `
              <div class="sp-doc-sec">
                <h4>02. Contact Information</h4>
                <ul>
                  ${doc.workEmail ? `<li>Email: ${esc(doc.workEmail)}</li>` : ''}
                  ${doc.phoneNumber ? `<li>Phone: ${esc(doc.phoneNumber)}</li>` : ''}
                  ${doc.organizationName ? `<li>${isPersonal ? 'Workspace' : 'Organization'}: ${esc(doc.organizationName)}</li>` : ''}
                  ${doc.workLocation ? `<li>Location: ${esc(doc.workLocation)}</li>` : ''}
                </ul>
              </div>
            ` : ''}
            ${!isPersonal && (doc.employmentType || doc.joiningDate || doc.departmentName) ? `
              <div class="sp-doc-sec">
                <h4>03. Employment Information</h4>
                <ul>
                  ${doc.jobTitle ? `<li>Designation: ${esc(doc.jobTitle)}</li>` : ''}
                  ${doc.departmentName ? `<li>Department: ${esc(doc.departmentName)}</li>` : ''}
                  ${doc.employmentType ? `<li>Type: ${esc(doc.employmentType)}</li>` : ''}
                  ${doc.joiningDate ? `<li>Joined: ${esc(doc.joiningDate)}</li>` : ''}
                </ul>
              </div>
            ` : ''}
            ${!isPersonal && (doc.accessRoleName || doc.reportingManagerName) ? `
              <div class="sp-doc-sec">
                <h4>04. Organizational Position</h4>
                <ul>
                  ${doc.accessRoleName ? `<li>Access role: ${esc(doc.accessRoleName)}</li>` : ''}
                  ${doc.reportingManagerName ? `<li>Reporting manager: ${esc(doc.reportingManagerName)}</li>` : ''}
                </ul>
              </div>
            ` : ''}
            ${(doc.skills?.length || doc.certifications?.length) ? `
              <div class="sp-doc-sec">
                <h4>05. Skills &amp; Expertise</h4>
                <ul>${(doc.skills || []).map(s => `<li>${esc(s)}</li>`).join('')}${(doc.certifications || []).map(c => `<li>${esc(c)}</li>`).join('')}</ul>
              </div>
            ` : ''}
            ${(doc.totalProjects != null || doc.completedTasks != null) ? `
              <div class="sp-doc-sec">
                <h4>06. Work Summary</h4>
                <ul>
                  ${doc.totalProjects != null ? `<li>Projects: ${doc.totalProjects}</li>` : ''}
                  ${doc.completedTasks != null ? `<li>Tasks completed: ${doc.completedTasks}</li>` : ''}
                  ${doc.onTimeDeliveryPercent != null ? `<li>On-time delivery: ${doc.onTimeDeliveryPercent}%</li>` : ''}
                  ${doc.avgTaskCompletionTime ? `<li>Avg completion: ${esc(doc.avgTaskCompletionTime)}</li>` : ''}
                </ul>
              </div>
            ` : ''}
          </div>
        </div>
      </div>
    `;
  }

  function renderShareTab(mount) {
    const bundle = state.createdBundle;
    mount.innerHTML = `
      <div class="sp-choice-grid">
        <div class="sp-panel">
          <h3 style="margin-top:0;">Method A — Download Snapshot Files</h3>
          <p class="profile-item-sub">Generates snapshot outputs directly to your device without exposing an external web link.</p>
          <div class="sp-actions-row">
            ${state.includeDocument ? `<button type="button" class="profile-btn-primary" id="btn-dl-doc-pdf">Download Profile Document PDF</button>` : ''}
            ${state.includeCard ? `<button type="button" class="profile-btn-secondary" id="btn-dl-card-png">Download Profile Card PNG</button>` : ''}
            ${state.includeCard ? `<button type="button" class="profile-btn-secondary" id="btn-dl-card-pdf">Download Profile Card PDF</button>` : ''}
          </div>

          <hr style="border:none;border-top:1px solid var(--dash-border);margin:1.35rem 0;" />

          <h3 style="margin-top:0;">Method C — Share by Email</h3>
          <div style="margin-bottom:0.6rem;">
            <label class="sp-label" for="sp-email-to">Recipient Email *</label>
            <input id="sp-email-to" class="sp-input" type="email" placeholder="client@example.com" />
          </div>
          <div style="margin-bottom:0.75rem;">
            <label class="sp-label" for="sp-email-msg">Message (Optional)</label>
            <textarea id="sp-email-msg" class="sp-textarea" rows="2" placeholder="Sharing my BRICK professional profile with you."></textarea>
          </div>
          <button type="button" class="profile-btn-secondary" id="btn-send-share-email">Send Profile via Email</button>
        </div>

        <div class="sp-panel">
          <h3 style="margin-top:0;">Method B — Create Secure Share Link</h3>
          <div class="sp-form-grid">
            <div>
              <label class="sp-label" for="sp-link-expiry">Link Expiry</label>
              <select id="sp-link-expiry" class="sp-select">
                <option value="1_DAY" ${state.expiryPreset === '1_DAY' ? 'selected' : ''}>1 day</option>
                <option value="7_DAYS" ${state.expiryPreset === '7_DAYS' ? 'selected' : ''}>7 days</option>
                <option value="30_DAYS" ${state.expiryPreset === '30_DAYS' ? 'selected' : ''}>30 days</option>
              </select>
            </div>
            <div>
              <label class="sp-label" for="sp-link-access">Access Control</label>
              <select id="sp-link-access" class="sp-select">
                <option value="ANYONE_WITH_LINK" ${state.linkAccessType === 'ANYONE_WITH_LINK' ? 'selected' : ''}>Anyone with link</option>
                <option value="SPECIFIC_RECIPIENTS" ${state.linkAccessType === 'SPECIFIC_RECIPIENTS' ? 'selected' : ''}>Specific recipients</option>
              </select>
            </div>
            <div>
              <label class="sp-label" for="sp-link-mode">Profile Mode</label>
              <select id="sp-link-mode" class="sp-select">
                <option value="SNAPSHOT" ${state.profileMode === 'SNAPSHOT' ? 'selected' : ''}>Snapshot (Default)</option>
                <option value="LIVE" ${state.profileMode === 'LIVE' ? 'selected' : ''}>Live Approved Updates</option>
              </select>
            </div>
            <div>
              <label class="sp-label" for="sp-link-pw">Optional Password Protection</label>
              <input id="sp-link-pw" class="sp-input" type="password" placeholder="Leave blank for open link" value="${esc(state.password)}" />
            </div>
          </div>
          ${state.linkAccessType === 'SPECIFIC_RECIPIENTS' ? `
            <div style="margin-top:0.75rem;">
              <label class="sp-label" for="sp-link-recipients">Authorized Recipient Emails (comma-separated)</label>
              <input id="sp-link-recipients" class="sp-input" type="text" placeholder="partner@acme.com, lead@client.io" value="${esc(state.recipientEmailsText)}" />
            </div>
          ` : ''}
          <label style="display:flex;align-items:center;gap:0.45rem;font-size:0.82rem;font-weight:700;margin-top:0.85rem;cursor:pointer;">
            <input type="checkbox" id="sp-link-allow-dl" ${state.allowDownload ? 'checked' : ''} /> Allow recipient to download PDF / Card
          </label>
          <div class="sp-actions-row">
            <button type="button" class="profile-btn-primary" id="btn-create-share-link">Generate Secure Link</button>
          </div>

          ${bundle?.shareLink ? `
            <div class="sp-link-result-box">
              <div style="font-size:0.74rem;font-weight:800;color:var(--dash-text-muted);">SECURE SHARE LINK READY</div>
              <div style="display:flex;gap:0.5rem;margin-top:0.45rem;align-items:center;">
                <input class="sp-input" id="sp-created-url" value="${esc(bundle.shareLink.shareUrl)}" readonly />
                <button type="button" class="profile-btn-secondary" id="btn-copy-created-link">Copy</button>
                <a class="profile-btn-secondary" href="${esc(bundle.shareLink.shareUrl)}" target="_blank" rel="noopener" style="text-decoration:none;">Open ↗</a>
              </div>
              ${bundle.shareLink.qrSvg ? `<div style="margin-top:0.75rem;">${bundle.shareLink.qrSvg}</div>` : ''}
            </div>
          ` : ''}
        </div>
      </div>
    `;

    mount.querySelector('#btn-dl-doc-pdf')?.addEventListener('click', downloadDocumentNow);
    mount.querySelector('#btn-dl-card-png')?.addEventListener('click', () => downloadCardNow('png'));
    mount.querySelector('#btn-dl-card-pdf')?.addEventListener('click', () => downloadCardNow('pdf'));
    mount.querySelector('#sp-link-expiry')?.addEventListener('change', (e) => { state.expiryPreset = e.target.value; });
    mount.querySelector('#sp-link-access')?.addEventListener('change', (e) => { state.linkAccessType = e.target.value; render(); });
    mount.querySelector('#sp-link-mode')?.addEventListener('change', (e) => { state.profileMode = e.target.value; });
    mount.querySelector('#sp-link-pw')?.addEventListener('input', (e) => { state.password = e.target.value; });
    mount.querySelector('#sp-link-recipients')?.addEventListener('input', (e) => { state.recipientEmailsText = e.target.value; });
    mount.querySelector('#sp-link-allow-dl')?.addEventListener('change', (e) => { state.allowDownload = e.target.checked; });
    mount.querySelector('#btn-create-share-link')?.addEventListener('click', createSecureLinkNow);
    mount.querySelector('#btn-send-share-email')?.addEventListener('click', sendEmailShareNow);
    mount.querySelector('#btn-copy-created-link')?.addEventListener('click', () => {
      const u = document.getElementById('sp-created-url')?.value;
      if (u && navigator.clipboard) navigator.clipboard.writeText(u);
      toast('Share link copied to clipboard.');
    });
  }

  function renderHistoryTab(mount) {
    mount.innerHTML = `
      <div class="sp-panel" style="margin-bottom:1.25rem;">
        <h3 style="margin-top:0;">Active &amp; Past Share Links (${state.links.length})</h3>
        ${state.links.length ? `
          <div class="profile-table-wrap">
            <table class="profile-table">
              <thead>
                <tr>
                  <th>Token</th>
                  <th>Mode / Access</th>
                  <th>Expires</th>
                  <th>Opens / Downloads</th>
                  <th>Status</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                ${state.links.map(l => `
                  <tr>
                    <td><code>${esc(l.shareTokenPreview || 'brk_...')}</code></td>
                    <td>${esc(l.profileMode)} · ${esc(l.accessType)}</td>
                    <td>${fmtDate(l.expiryAt)}</td>
                    <td>${l.openCount} opens · ${l.downloadCount} downloads</td>
                    <td><span class="profile-badge">${esc(l.status)}</span></td>
                    <td>
                      ${l.status === 'ACTIVE' ? `
                        <button type="button" class="profile-btn-secondary btn-extend-link" data-id="${esc(l.id)}">+7d</button>
                        <button type="button" class="profile-btn-secondary btn-revoke-link" data-id="${esc(l.id)}">Revoke</button>
                      ` : '—'}
                    </td>
                  </tr>
                `).join('')}
              </tbody>
            </table>
          </div>
        ` : '<p class="profile-item-sub">No secure share links created yet.</p>'}
      </div>

      <div class="sp-panel">
        <h3 style="margin-top:0;">Share History &amp; Audit Trail</h3>
        ${state.history.length ? `
          <div class="profile-table-wrap">
            <table class="profile-table">
              <thead>
                <tr>
                  <th>Shared Item</th>
                  <th>Method</th>
                  <th>Recipient</th>
                  <th>Shared On</th>
                  <th>Status</th>
                </tr>
              </thead>
              <tbody>
                ${state.history.map(h => `
                  <tr>
                    <td><strong>${esc(h.sharedItemType)}</strong><div class="profile-item-sub">${esc(h.details || '')}</div></td>
                    <td>${esc(h.shareMethod)}</td>
                    <td>${esc(h.recipientSummary || '—')}</td>
                    <td>${fmtDate(h.createdAt)}</td>
                    <td><span class="profile-badge">${esc(h.status)}</span></td>
                  </tr>
                `).join('')}
              </tbody>
            </table>
          </div>
        ` : '<p class="profile-item-sub">No share history recorded yet.</p>'}
      </div>
    `;

    mount.querySelectorAll('.btn-revoke-link').forEach(btn => {
      btn.addEventListener('click', async () => {
        try {
          await apiJson(`/api/profile/me/share-links/${btn.dataset.id}/revoke`, { method: 'PATCH', body: '{}' });
          toast('Share link revoked.');
          await refreshLinksAndHistory();
          render();
        } catch (err) { toast(err.message, true); }
      });
    });

    mount.querySelectorAll('.btn-extend-link').forEach(btn => {
      btn.addEventListener('click', async () => {
        try {
          await apiJson(`/api/profile/me/share-links/${btn.dataset.id}/extend`, {
            method: 'PATCH',
            body: JSON.stringify({ extendDays: 7 })
          });
          toast('Link extended by 7 days.');
          await refreshLinksAndHistory();
          render();
        } catch (err) { toast(err.message, true); }
      });
    });
  }

  async function savePreferences() {
    try {
      await apiJson('/api/profile/me/share-preferences', {
        method: 'PUT',
        body: JSON.stringify({
          defaultDocFields: state.docFields,
          defaultCardFields: state.cardFields,
          defaultDocTheme: state.docTheme,
          defaultCardTheme: state.cardTemplate,
          defaultPageFormat: state.pageFormat,
          defaultAllowDownload: state.allowDownload,
          defaultProfileMode: state.profileMode
        })
      });
      toast('Default sharing preferences saved.');
    } catch (err) { toast(err.message, true); }
  }

  async function downloadDocumentNow() {
    try {
      const doc = await apiJson('/api/profile/me/share-document', {
        method: 'POST',
        body: JSON.stringify({
          documentTitle: state.docTitle,
          theme: state.docTheme,
          pageFormat: state.pageFormat,
          selectedFields: state.docFields,
          includeOrgBranding: true
        })
      });
      if (doc?.downloadUrl) {
        window.location.href = doc.downloadUrl;
        toast('Detailed Profile Document PDF generated.');
        await refreshLinksAndHistory();
      }
    } catch (err) { toast(err.message, true); }
  }

  async function downloadCardNow(fmt) {
    try {
      const card = await apiJson('/api/profile/me/share-card', {
        method: 'POST',
        body: JSON.stringify({
          designTemplate: state.cardTemplate,
          selectedFields: state.cardFields,
          includeBrickBranding: true
        })
      });
      const url = fmt === 'pdf' ? card?.pdfDownloadUrl : card?.pngDownloadUrl;
      if (url) {
        window.location.href = url;
        toast(`Digital Profile Card (${fmt.toUpperCase()}) generated.`);
        await refreshLinksAndHistory();
      }
    } catch (err) { toast(err.message, true); }
  }

  async function createSecureLinkNow() {
    try {
      const recips = state.recipientEmailsText.split(',').map(s => s.trim()).filter(Boolean);
      const bundle = await apiJson('/api/profile/me/share', {
        method: 'POST',
        body: JSON.stringify({
          includeDocument: state.includeDocument,
          includeCard: state.includeCard,
          documentTitle: state.docTitle,
          documentTheme: state.docTheme,
          pageFormat: state.pageFormat,
          cardTemplate: state.cardTemplate,
          documentFields: state.docFields,
          cardFields: state.cardFields,
          accessType: state.linkAccessType,
          recipientEmails: recips,
          expiryPreset: state.expiryPreset,
          password: state.password || null,
          allowDownload: state.allowDownload,
          profileMode: state.profileMode
        })
      });
      state.createdBundle = bundle;
      toast('Secure share link created.');
      await refreshLinksAndHistory();
      render();
    } catch (err) { toast(err.message, true); }
  }

  async function sendEmailShareNow() {
    const email = document.getElementById('sp-email-to')?.value?.trim();
    const msg = document.getElementById('sp-email-msg')?.value?.trim();
    if (!email) {
      toast('Enter recipient email address.', true);
      return;
    }
    try {
      const res = await apiJson('/api/profile/me/share-email', {
        method: 'POST',
        body: JSON.stringify({
          recipientEmail: email,
          message: msg,
          includeDocument: state.includeDocument,
          includeCard: state.includeCard,
          documentFields: state.docFields,
          cardFields: state.cardFields,
          documentTheme: state.docTheme,
          cardTemplate: state.cardTemplate,
          allowDownload: state.allowDownload
        })
      });
      toast(`Shared with ${res.recipientEmail}`);
      await refreshLinksAndHistory();
    } catch (err) { toast(err.message, true); }
  }

  document.addEventListener('DOMContentLoaded', async () => {
    document.querySelectorAll('[data-sp-tab]').forEach(btn => {
      btn.addEventListener('click', () => switchTab(btn.dataset.spTab));
    });
    document.addEventListener('click', (e) => {
      if (e.target.id === 'btn-prev-card-png') downloadCardNow('png');
      if (e.target.id === 'btn-prev-card-pdf') downloadCardNow('pdf');
      if (e.target.id === 'btn-prev-doc-pdf') downloadDocumentNow();
    });
    await initShell();
    await loadInitialData();
  });
})();
