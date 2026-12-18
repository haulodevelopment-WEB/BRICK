/**
 * Brick — Change Avatar Modal with Preview, Zoom & Reposition Crop (/pages/profile-page/modals/change-avatar-modal.js)
 */
(function (global) {
  'use strict';

  const ALLOWED_TYPES = new Set(['image/jpeg', 'image/jpg', 'image/pjpeg', 'image/png', 'image/webp']);
  const ALLOWED_EXT_RE = /\.(jpe?g|png|webp)$/i;
  const MAX_BYTES = 5 * 1024 * 1024;

  function isSupportedImageFile(file) {
    if (!file) return false;
    const type = String(file.type || '').toLowerCase();
    if (type && ALLOWED_TYPES.has(type)) return true;
    return ALLOWED_EXT_RE.test(String(file.name || ''));
  }

  function open(profile, callbacks = {}) {
    const backdrop = document.getElementById('profile-modal-backdrop');
    const body = document.getElementById('profile-modal-body');
    const titleEl = document.getElementById('profile-modal-title');
    const eyebrowEl = document.getElementById('profile-modal-eyebrow');
    if (!backdrop || !body) return;

    eyebrowEl.textContent = 'PROFILE PICTURE';
    titleEl.textContent = 'Update Profile Photo';

    body.innerHTML = `
      <div class="profile-list-stack">
        <div id="avatar-modal-error" class="profile-alert-banner profile-alert-banner--warn d-none" role="alert"></div>
        <div class="profile-field">
          <label class="profile-label" for="avatar-file-input">Choose Image (JPG, PNG, WebP · Max 5MB)</label>
          <input id="avatar-file-input" type="file" accept="image/jpeg,image/png,image/webp,.jpg,.jpeg,.png,.webp" class="profile-input">
        </div>

        <div class="avatar-crop-stage">
          <canvas id="avatar-crop-canvas" width="240" height="240"></canvas>
          <div style="width:100%; max-width:280px; display:flex; align-items:center; gap:0.65rem;">
            <span class="profile-strip-label" style="margin:0;">Zoom</span>
            <input id="avatar-zoom-range" type="range" min="1" max="2.6" step="0.05" value="1.1" style="flex:1;" disabled>
          </div>
          <span class="profile-item-sub">Drag inside the circle to reposition your photo.</span>
        </div>

        <div style="display:flex; justify-content:space-between; align-items:center; gap:0.6rem; flex-wrap:wrap; margin-top:0.5rem;">
          ${profile?.avatarUrl ? '<button type="button" id="avatar-remove-btn" class="profile-btn-danger">Remove Photo</button>' : '<span></span>'}
          <div style="display:flex; gap:0.55rem;">
            <button type="button" class="profile-btn-secondary" data-close-profile-modal>Cancel</button>
            <button type="button" id="avatar-save-btn" class="profile-btn-primary" disabled>Save Photo</button>
          </div>
        </div>
      </div>
    `;

    backdrop.classList.add('open');

    const canvas = document.getElementById('avatar-crop-canvas');
    const ctx = canvas.getContext('2d');
    const zoomEl = document.getElementById('avatar-zoom-range');
    const saveBtn = document.getElementById('avatar-save-btn');
    const fileInput = document.getElementById('avatar-file-input');
    const errorEl = document.getElementById('avatar-modal-error');

    let loadedImg = null;
    let selectedFile = null;
    let selectedName = 'avatar.png';
    let offsetX = 0;
    let offsetY = 0;
    let zoom = 1.1;
    let dragging = false;
    let lastX = 0;
    let lastY = 0;

    function showModalError(msg) {
      if (errorEl) {
        errorEl.textContent = msg || 'Failed to update profile picture.';
        errorEl.classList.remove('d-none');
      }
      if (callbacks.onError) callbacks.onError(msg);
    }

    function clearModalError() {
      if (errorEl) {
        errorEl.textContent = '';
        errorEl.classList.add('d-none');
      }
    }

    function drawPreview() {
      ctx.clearRect(0, 0, canvas.width, canvas.height);
      if (!loadedImg) {
        ctx.fillStyle = '#27272A';
        ctx.fillRect(0, 0, canvas.width, canvas.height);
        ctx.fillStyle = '#D4F443';
        ctx.font = 'bold 42px Montserrat, sans-serif';
        ctx.textAlign = 'center';
        ctx.textBaseline = 'middle';
        ctx.fillText(profile?.initials || 'BR', canvas.width / 2, canvas.height / 2);
        return;
      }

      const minSide = Math.min(loadedImg.width, loadedImg.height);
      const baseScale = canvas.width / minSide;
      const scale = baseScale * zoom;
      const drawW = loadedImg.width * scale;
      const drawH = loadedImg.height * scale;
      const cx = (canvas.width - drawW) / 2 + offsetX;
      const cy = (canvas.height - drawH) / 2 + offsetY;
      ctx.drawImage(loadedImg, cx, cy, drawW, drawH);
    }

    if (profile?.avatarUrl) {
      const existing = new Image();
      existing.crossOrigin = 'anonymous';
      existing.onload = () => {
        loadedImg = existing;
        zoomEl.disabled = false;
        drawPreview();
      };
      existing.onerror = () => {
        drawPreview();
      };
      existing.src = profile.avatarUrl;
    } else {
      drawPreview();
    }

    fileInput.addEventListener('change', () => {
      clearModalError();
      const f = fileInput.files?.[0];
      if (!f) return;
      if (!isSupportedImageFile(f)) {
        showModalError('Only JPG, PNG, and WebP images are supported.');
        fileInput.value = '';
        return;
      }
      if (f.size > MAX_BYTES) {
        showModalError('Image must be 5MB or smaller.');
        fileInput.value = '';
        return;
      }
      selectedFile = f;
      selectedName = (f.name || 'avatar').replace(/\.[^.]+$/, '') + '.png';
      const reader = new FileReader();
      reader.onerror = () => {
        showModalError('Could not read the selected image file.');
        fileInput.value = '';
      };
      reader.onload = () => {
        const img = new Image();
        img.onerror = () => {
          showModalError('Selected file could not be decoded as an image. Please choose a valid JPG, PNG, or WebP.');
          fileInput.value = '';
        };
        img.onload = () => {
          loadedImg = img;
          offsetX = 0;
          offsetY = 0;
          zoom = 1.1;
          zoomEl.value = '1.1';
          zoomEl.disabled = false;
          saveBtn.disabled = false;
          drawPreview();
        };
        img.src = reader.result;
      };
      reader.readAsDataURL(f);
    });

    zoomEl.addEventListener('input', () => {
      zoom = parseFloat(zoomEl.value) || 1;
      if (loadedImg) saveBtn.disabled = false;
      drawPreview();
    });

    canvas.addEventListener('pointerdown', (e) => {
      if (!loadedImg) return;
      dragging = true;
      lastX = e.clientX;
      lastY = e.clientY;
      canvas.setPointerCapture?.(e.pointerId);
    });
    canvas.addEventListener('pointermove', (e) => {
      if (!dragging) return;
      offsetX += (e.clientX - lastX);
      offsetY += (e.clientY - lastY);
      lastX = e.clientX;
      lastY = e.clientY;
      saveBtn.disabled = false;
      drawPreview();
    });
    const stopDrag = () => { dragging = false; };
    canvas.addEventListener('pointerup', stopDrag);
    canvas.addEventListener('pointercancel', stopDrag);

    async function uploadBlobOrFallback(blob) {
      const payloadBlob = blob || selectedFile;
      if (!payloadBlob) {
        throw new Error('Could not prepare image for upload. Please select the image again.');
      }
      const uploadName = blob ? selectedName : (selectedFile?.name || selectedName);
      const updated = await ProfileApi.uploadAvatar(payloadBlob, uploadName);
      backdrop.classList.remove('open');
      if (callbacks.onSaved) callbacks.onSaved(updated);
    }

    saveBtn.addEventListener('click', async () => {
      if (!loadedImg && !selectedFile) return;
      clearModalError();
      saveBtn.disabled = true;
      saveBtn.textContent = 'Uploading...';

      try {
        const exportCanvas = document.createElement('canvas');
        exportCanvas.width = 512;
        exportCanvas.height = 512;
        const exCtx = exportCanvas.getContext('2d');
        const minSide = Math.min(loadedImg.width, loadedImg.height);
        const scale = (exportCanvas.width / minSide) * zoom;
        const drawW = loadedImg.width * scale;
        const drawH = loadedImg.height * scale;
        const ratio = exportCanvas.width / canvas.width;
        const cx = (exportCanvas.width - drawW) / 2 + offsetX * ratio;
        const cy = (exportCanvas.height - drawH) / 2 + offsetY * ratio;
        exCtx.drawImage(loadedImg, cx, cy, drawW, drawH);

        exportCanvas.toBlob(async (blob) => {
          try {
            await uploadBlobOrFallback(blob);
          } catch (err) {
            saveBtn.disabled = false;
            saveBtn.textContent = 'Save Photo';
            showModalError(err.message || 'Failed to upload profile photo.');
          }
        }, 'image/png', 0.92);
      } catch (err) {
        // Fallback to direct file upload if canvas export fails (e.g. tainted canvas)
        try {
          await uploadBlobOrFallback(null);
        } catch (uploadErr) {
          saveBtn.disabled = false;
          saveBtn.textContent = 'Save Photo';
          showModalError(uploadErr.message || err.message || 'Failed to upload profile photo.');
        }
      }
    });

    const removeBtn = document.getElementById('avatar-remove-btn');
    if (removeBtn) {
      removeBtn.addEventListener('click', async () => {
        clearModalError();
        removeBtn.disabled = true;
        removeBtn.textContent = 'Removing...';
        try {
          const updated = await ProfileApi.removeAvatar();
          backdrop.classList.remove('open');
          if (callbacks.onSaved) callbacks.onSaved(updated);
        } catch (err) {
          removeBtn.disabled = false;
          removeBtn.textContent = 'Remove Photo';
          showModalError(err.message || 'Failed to remove profile photo.');
        }
      });
    }
  }

  global.ChangeAvatarModal = { open };
})(window);
