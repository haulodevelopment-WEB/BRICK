(function () {
  'use strict';

  function esc(val) {
    if (window.OrgUI && typeof window.OrgUI.esc === 'function') return window.OrgUI.esc(val);
    return String(val ?? '')
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;');
  }

  function formatDate(val) {
    if (!val) return '—';
    const d = new Date(val);
    if (Number.isNaN(d.getTime())) return String(val);
    return d.toLocaleDateString('en-GB', { day: '2-digit', month: 'short', year: 'numeric' });
  }

  function renderKvList(mountId, items) {
    const mount = document.getElementById(mountId);
    if (!mount) return;
    mount.innerHTML = items.map(item => `
      <div class="org-info-kv ${item.full ? 'org-info-kv--full' : ''}">
        <span class="org-info-kv-label">${esc(item.label)}</span>
        <span class="org-info-kv-val">${item.html ? item.html : esc(item.val || '—')}</span>
      </div>
    `).join('');
  }

  function renderOrganizationData(data) {
    const org = data?.organization || {};
    const addr = data?.address || null;

    const initials = (org.name || 'OR')
      .split(/\s+/)
      .filter(Boolean)
      .slice(0, 2)
      .map(w => w[0].toUpperCase())
      .join('') || 'OR';

    const setText = (id, text) => {
      const el = document.getElementById(id);
      if (el) el.textContent = text;
    };

    setText('org-identity-initials', initials);
    setText('org-identity-name', org.name || 'Organization');
    setText('org-identity-status', org.status || 'ACTIVE');

    const metaParts = [org.legalName, org.industry, org.companyType].filter(Boolean);
    setText('org-identity-meta', metaParts.length ? metaParts.join(' · ') : 'Organization Workspace');

    const websiteHtml = org.websiteUrl
      ? `<a href="${esc(org.websiteUrl)}" target="_blank" rel="noopener noreferrer" style="color:inherit;text-decoration:underline;">${esc(org.websiteUrl)}</a>`
      : null;

    renderKvList('org-company-details', [
      { label: 'Company Name', val: org.name },
      { label: 'Legal Name', val: org.legalName },
      { label: 'Company Type', val: org.companyType },
      { label: 'Industry', val: org.industry },
      { label: 'Company Size', val: org.companySize },
      { label: 'Year Established', val: org.yearEstablished ? String(org.yearEstablished) : '—' },
      { label: 'Website', val: org.websiteUrl, html: websiteHtml },
      { label: 'Timezone', val: org.timezone },
      { label: 'Status', val: org.status || 'ACTIVE' },
      { label: 'Created On', val: formatDate(org.createdAt) }
    ]);

    if (!addr) {
      renderKvList('org-address-details', [
        { label: 'Address Status', val: 'No registered address saved yet.', full: true }
      ]);
      return;
    }

    const fullAddress = [
      addr.registeredAddress,
      addr.addressLine2,
      addr.city,
      addr.state,
      addr.postalCode,
      addr.country
    ].filter(Boolean).join(', ');

    renderKvList('org-address-details', [
      { label: 'Full Address', val: fullAddress || '—', full: true },
      { label: 'Registered Street Address', val: addr.registeredAddress },
      { label: 'Address Line 2', val: addr.addressLine2 },
      { label: 'City', val: addr.city },
      { label: 'State / Province', val: addr.state },
      { label: 'Postal Code', val: addr.postalCode },
      { label: 'Country', val: addr.country },
      { label: 'Business Registration No.', val: addr.businessRegNumber },
      { label: 'Tax ID', val: addr.taxId }
    ]);
  }

  async function loadData() {
    const errEl = document.getElementById('org-data-error');
    if (errEl) errEl.classList.add('org-hidden');
    try {
      const data = await Api.get('/api/workspace/organization-directory');
      renderOrganizationData(data);
    } catch (err) {
      if (errEl) {
        errEl.textContent = err.message || 'Could not load organization data.';
        errEl.classList.remove('org-hidden');
      }
    }
  }

  async function mountFragments(user) {
    try {
      const [sbHtml, nbHtml] = await Promise.all([
        fetch('/fragments/sidebar/sidebar.html?v=17').then(r => (r.ok ? r.text() : '')),
        fetch('/fragments/navbar/navbar.html?v=17').then(r => (r.ok ? r.text() : ''))
      ]);
      const sbMount = document.getElementById('sidebar-mount');
      const nbMount = document.getElementById('navbar-mount');
      if (sbMount && sbHtml) sbMount.innerHTML = sbHtml;
      if (nbMount && nbHtml) nbMount.innerHTML = nbHtml;
      if (window.Sidebar && typeof window.Sidebar.init === 'function') window.Sidebar.init(user);
      if (window.Navbar && typeof window.Navbar.init === 'function') window.Navbar.init(user);
    } catch (e) {
      console.warn('Could not mount sidebar/navbar fragments:', e);
    }
  }

  document.addEventListener('DOMContentLoaded', async () => {
    let user = null;
    if (window.Auth && typeof window.Auth.requireAuth === 'function') {
      user = await window.Auth.requireAuth();
      if (!user) return;
    }
    await mountFragments(user);
    document.getElementById('btn-org-data-refresh')?.addEventListener('click', loadData);
    await loadData();
  });
})();
