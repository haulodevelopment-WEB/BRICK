/**
 * Brick — Standalone Daily Update Create Controller
 * Path: /pages/projects/project-tabs/project-daily-updates/daily-update-create.js
 */
function populateField(id, val) {
  if (val) {
    const el = document.getElementById(id);
    if (el) el.value = val;
  }
}

async function loadTodayPageUpdate() {
  try {
    const res = await fetch('/api/daily-updates/today');
    if (!res.ok) return;

    const data = await res.json();
    if (!data) return;

    if (data.formattedDate) {
      const dateEl = document.getElementById('page-date-label');
      if (dateEl) dateEl.textContent = `${data.formattedDate} • Standup Record`;
    }
    populateField('page-work-completed', data.workCompleted);
    populateField('page-work-planned', data.workPlanned);
    populateField('page-blockers', data.blockers);
  } catch (e) {
    console.warn('Could not load today update:', e);
  }
}

async function autofillPageCompleted() {
  try {
    const res = await fetch('/api/daily-updates/suggestions');
    if (res.ok) {
      const data = await res.json();
      if (data.defaultCompletedText) {
        document.getElementById('page-work-completed').value = data.defaultCompletedText;
      }
    }
  } catch (e) {
    console.warn(e);
  }
}

async function autofillPagePlanned() {
  try {
    const res = await fetch('/api/daily-updates/suggestions');
    if (res.ok) {
      const data = await res.json();
      if (data.defaultPlannedText) {
        document.getElementById('page-work-planned').value = data.defaultPlannedText;
      }
    }
  } catch (e) {
    console.warn(e);
  }
}

async function submitPageUpdate(status = 'SUBMITTED') {
  const completed = document.getElementById('page-work-completed').value.trim();
  const planned = document.getElementById('page-work-planned').value.trim();
  const blockers = document.getElementById('page-blockers').value.trim();

  if (!completed) {
    alert('Please fill out what you worked on today.');
    return;
  }

  const payload = {
    workCompleted: completed,
    workPlanned: planned,
    blockers: blockers,
    status: status,
    moodTag: 'ON_TRACK'
  };

  try {
    await Api.post('/api/daily-updates', payload);
    window.location.href = '/pages/dashboard/dashboard.html';
  } catch (err) {
    console.error('Failed to save daily update:', err);
    alert(err.message || 'Failed to save update');
  }
}

function savePageDraft() {
  submitPageUpdate('DRAFT');
}

async function mountDailyUpdateFragments() {
  try {
    const [user, sidebarRes, navbarRes] = await Promise.all([
      window.Auth && typeof Auth.checkSession === 'function' ? Auth.checkSession() : Promise.resolve(null),
      fetch('/fragments/sidebar/sidebar.html?v=23'),
      fetch('/fragments/navbar/navbar.html')
    ]);
    if (sidebarRes.ok) {
      const sidebarMount = document.getElementById('sidebar-mount');
      if (sidebarMount) {
        sidebarMount.innerHTML = await sidebarRes.text();
        if (window.Sidebar && typeof Sidebar.init === 'function') Sidebar.init(user);
      }
    }
    if (navbarRes.ok) {
      const navbarMount = document.getElementById('navbar-mount');
      if (navbarMount) {
        navbarMount.innerHTML = await navbarRes.text();
        if (window.Navbar && typeof Navbar.init === 'function') Navbar.init(user);
      }
    }
  } catch (err) {
    console.warn('Could not mount shared fragments:', err);
  }
}

document.addEventListener('DOMContentLoaded', () => {
  mountDailyUpdateFragments();
  loadTodayPageUpdate();
});
