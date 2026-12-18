/**
 * Brick — Profile Utilities (/pages/profile-page/services/profile-utils.js)
 */
(function (global) {
  'use strict';

  function esc(str) {
    if (global.BrickUtils && typeof global.BrickUtils.esc === 'function') {
      return global.BrickUtils.esc(str);
    }
    return String(str ?? '')
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  function formatDate(iso) {
    if (!iso) return '—';
    const d = new Date(iso);
    return Number.isNaN(d.getTime()) ? String(iso) : d.toLocaleDateString();
  }

  let dropdownGlobalBound = false;

  function closeAllProfileDropdowns(exceptEl) {
    document.querySelectorAll('.ws-ui-dropdown.open').forEach((dd) => {
      if (dd !== exceptEl) {
        dd.classList.remove('open');
        const btn = dd.querySelector('.ws-ui-trigger');
        if (btn) btn.setAttribute('aria-expanded', 'false');
      }
    });
  }

  function syncProfileSelect(selectEl) {
    if (!selectEl || selectEl.multiple || selectEl._wsSyncing) return;
    if (selectEl._brickUiDropdown || selectEl.classList.contains('brick-select-native-hidden')) {
      if (selectEl._wsUiDropdown) {
        selectEl._wsUiDropdown.remove();
        selectEl._wsUiDropdown = null;
      }
      return;
    }
    selectEl._wsSyncing = true;
    try {
      let dd = selectEl._wsUiDropdown;
      if (!dd || !dd.isConnected) {
        dd = document.createElement('div');
        dd.className = 'ws-ui-dropdown profile-ui-dropdown';
        if (selectEl.classList.contains('po-select-sm')) {
          dd.classList.add('profile-ui-dropdown--sm');
        }
        selectEl.classList.add('org-select-native-hidden');
        selectEl.tabIndex = -1;
        selectEl.setAttribute('aria-hidden', 'true');
        selectEl.insertAdjacentElement('afterend', dd);
        selectEl._wsUiDropdown = dd;

        if (!selectEl._wsChangeBound) {
          selectEl._wsChangeBound = true;
          selectEl.addEventListener('change', () => syncProfileSelect(selectEl));
        }
      }

      const isHidden = selectEl.style.display === 'none' || selectEl.classList.contains('d-none');
      dd.style.display = isHidden ? 'none' : '';
      dd.classList.toggle('is-disabled', Boolean(selectEl.disabled));

      const opts = Array.from(selectEl.options || []);
      const selectedOpt = opts.find((o) => o.selected) || opts[0];
      const selectedVal = selectedOpt ? selectedOpt.value : '';
      const selectedLabel = selectedOpt ? selectedOpt.textContent : 'Select...';

      const optionsHtml = opts.map((o) => {
        const isSel = o.value === selectedVal;
        const isDis = o.disabled ? 'disabled' : '';
        return `
          <button type="button" class="ws-ui-option ${isSel ? 'is-selected' : ''}" role="option" aria-selected="${isSel ? 'true' : 'false'}" data-value="${esc(o.value)}" ${isDis}>
            <span>${esc(o.textContent)}</span>
            ${isSel ? '<span aria-hidden="true">&#10003;</span>' : ''}
          </button>
        `;
      }).join('');

      dd.innerHTML = `
        <button type="button" class="ws-ui-trigger" aria-haspopup="listbox" aria-expanded="false" ${selectEl.disabled ? 'disabled' : ''}>
          <span class="ws-ui-trigger-text">${esc(selectedLabel)}</span>
          <svg class="ws-ui-trigger-caret" width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.3" stroke-linecap="round" stroke-linejoin="round"><polyline points="6 9 12 15 18 9"></polyline></svg>
        </button>
        <div class="ws-ui-menu" role="listbox">${optionsHtml}</div>
      `;

      const trigger = dd.querySelector('.ws-ui-trigger');
      const menu = dd.querySelector('.ws-ui-menu');
      if (trigger && menu) {
        trigger.addEventListener('click', (e) => {
          e.stopPropagation();
          if (selectEl.disabled) return;
          const willOpen = !dd.classList.contains('open');
          closeAllProfileDropdowns(dd);
          if (willOpen) {
            menu.classList.remove('ws-ui-menu--right');
            dd.classList.add('open');
            trigger.setAttribute('aria-expanded', 'true');
            const rect = menu.getBoundingClientRect();
            if (rect.right > window.innerWidth - 10) {
              menu.classList.add('ws-ui-menu--right');
            }
          } else {
            dd.classList.remove('open');
            trigger.setAttribute('aria-expanded', 'false');
          }
        });
      }

      dd.querySelectorAll('.ws-ui-option').forEach((btn) => {
        btn.addEventListener('click', (e) => {
          e.stopPropagation();
          if (btn.disabled) return;
          const val = btn.getAttribute('data-value') ?? '';
          closeAllProfileDropdowns(null);
          if (selectEl.value !== val) {
            selectEl.value = val;
            selectEl.dispatchEvent(new Event('change', { bubbles: true }));
          } else {
            syncProfileSelect(selectEl);
          }
        });
      });
    } finally {
      selectEl._wsSyncing = false;
    }
  }

  function enhanceProfileSelects(root = document) {
    if (!dropdownGlobalBound) {
      dropdownGlobalBound = true;
      document.addEventListener('click', (e) => {
        if (!e.target.closest('.ws-ui-dropdown')) {
          closeAllProfileDropdowns(null);
        }
      });
      document.addEventListener('keydown', (e) => {
        if (e.key === 'Escape') closeAllProfileDropdowns(null);
      });
    }

    const targets = root && root.querySelectorAll
      ? root.querySelectorAll('select.profile-select, select.po-select-sm, select.org-select')
      : [];
    targets.forEach((sel) => syncProfileSelect(sel));
  }

  function initProfileSelectObserver() {
    const containers = [
      document.querySelector('.profile-content-wrapper'),
      document.getElementById('profile-modal-backdrop')
    ].filter(Boolean);

    containers.forEach((container) => {
      enhanceProfileSelects(container);
      let rafId = 0;
      const observer = new MutationObserver((mutations) => {
        const hasRelevant = mutations.some((m) =>
          Array.from(m.addedNodes || []).some((n) =>
            n.nodeType === 1 && !n.classList.contains('ws-ui-dropdown') &&
            (n.tagName === 'SELECT' || (n.querySelector && n.querySelector('select')))
          )
        );
        if (!hasRelevant) return;
        cancelAnimationFrame(rafId);
        rafId = requestAnimationFrame(() => enhanceProfileSelects(container));
      });
      observer.observe(container, { childList: true, subtree: true });
    });
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', initProfileSelectObserver);
  } else {
    initProfileSelectObserver();
  }

  global.ProfileUtils = { esc, formatDate, enhanceProfileSelects, syncProfileSelect };
})(window);
