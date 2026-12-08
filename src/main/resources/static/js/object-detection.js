const dropZone = document.getElementById('drop-zone');
const fileInput = document.getElementById('image-input');
const browseBtn = document.getElementById('browse-btn');
const clearBtn = document.getElementById('clear-btn');
const uploadPreview = document.getElementById('upload-preview');
const detectBtn = document.getElementById('detect-btn');
const spinner = document.getElementById('spinner');
const error = document.getElementById('error');
const results = document.getElementById('results');
const originalImg = document.getElementById('original-img');
const annotatedImg = document.getElementById('annotated-img');
const detectionsTable = document.getElementById('detections-table');
const modelSelect = document.getElementById('model-select');
const deviceSelect = document.getElementById('device-select');
const licenseHint = document.getElementById('license-hint');
const timing = document.getElementById('timing');

let models = [];
loadAccelerators(deviceSelect).then(updateLicenseHint);
loadModels();

async function loadModels() {
  try {
    models = await (await fetch('/api/vision/object-detection/models')).json();
    modelSelect.innerHTML = '';
    // One group per license, so the AGPL-3.0 models stand apart from the Apache-2.0 ones
    const groups = new Map();
    for (const m of models) {
      if (!groups.has(m.license)) {
        const group = document.createElement('optgroup');
        group.label = m.license;
        groups.set(m.license, group);
        modelSelect.appendChild(group);
      }
      const option = document.createElement('option');
      option.value = m.id;
      option.textContent = `${m.label} — ${m.size}`;
      groups.get(m.license).appendChild(option);
    }
  } catch {
    // keep the default option
  }
  updateLicenseHint();
}

function updateLicenseHint() {
  const m = models.find(x => x.id === modelSelect.value);
  if (!m) {
    licenseHint.textContent = '';
    return;
  }
  // Models whose export CoreML cannot run stay on the CPU
  for (const option of deviceSelect.options) {
    option.disabled = option.value !== 'cpu' && !m.coreMlSupported;
  }
  if (deviceSelect.selectedOptions[0]?.disabled) deviceSelect.value = 'cpu';

  const license = m.license === 'Apache-2.0'
    ? 'Apache-2.0: free to use in proprietary software.'
    : 'AGPL-3.0: software that uses it, including over a network, must be released under the AGPL, '
      + 'unless you buy a commercial license from Ultralytics.';
  const device = m.coreMlSupported ? '' : ' This model runs on the CPU only: CoreML cannot run this export.';
  licenseHint.textContent = license + device;
}

modelSelect.addEventListener('change', updateLicenseHint);

const MAX_SIZE = 4 * 1024 * 1024;
let selectedFile = null;

browseBtn.addEventListener('click', () => fileInput.click());

fileInput.addEventListener('change', () => {
  if (fileInput.files.length) selectFile(fileInput.files[0]);
});

dropZone.addEventListener('dragover', e => {
  e.preventDefault();
  dropZone.classList.add('drag-over');
});

dropZone.addEventListener('dragleave', () => {
  dropZone.classList.remove('drag-over');
});

dropZone.addEventListener('drop', e => {
  e.preventDefault();
  dropZone.classList.remove('drag-over');
  const file = e.dataTransfer.files[0];
  if (file && file.type.startsWith('image/')) selectFile(file);
});

clearBtn.addEventListener('click', e => {
  e.stopPropagation();
  clearSelection();
});

function selectFile(file) {
  if (file.size > MAX_SIZE) {
    showError('Image exceeds 4 MB limit');
    return;
  }
  selectedFile = file;
  uploadPreview.src = URL.createObjectURL(file);
  uploadPreview.hidden = false;
  clearBtn.hidden = false;
  dropZone.querySelector('.drop-zone-text').hidden = true;
  detectBtn.disabled = false;
  error.classList.remove('visible');
  results.classList.remove('visible');
}

function clearSelection() {
  selectedFile = null;
  fileInput.value = '';
  uploadPreview.hidden = true;
  uploadPreview.src = '';
  clearBtn.hidden = true;
  dropZone.querySelector('.drop-zone-text').hidden = false;
  detectBtn.disabled = true;
  results.classList.remove('visible');
}

function showError(msg) {
  error.textContent = msg;
  error.classList.add('visible');
}

detectBtn.addEventListener('click', detect);

async function detect() {
  if (!selectedFile) return;

  detectBtn.disabled = true;
  spinner.classList.add('visible');
  error.classList.remove('visible');
  results.classList.remove('visible');

  try {
    const form = new FormData();
    form.append('image', selectedFile);
    form.append('model', modelSelect.value);
    form.append('device', deviceSelect.value);

    const res = await fetch('/api/vision/object-detection', {
      method: 'POST',
      body: form
    });

    if (!res.ok) throw new Error(`Server error (${res.status})`);

    const data = await res.json();
    originalImg.src = URL.createObjectURL(selectedFile);
    annotatedImg.src = `data:image/png;base64,${data.image}`;
    renderTable(data.detections);
    const count = `${data.detections.length} object${data.detections.length === 1 ? '' : 's'}`;
    timing.textContent = `${data.model} · ${timingText(data.device, data.millis, count)}`;
    results.classList.add('visible');
  } catch (err) {
    showError(err.message);
  } finally {
    detectBtn.disabled = false;
    spinner.classList.remove('visible');
  }
}

function renderTable(detections) {
  detectionsTable.innerHTML = '';

  if (detections.length === 0) {
    detectionsTable.innerHTML = '<p class="text-muted" style="padding:0.5rem 0">No objects detected.</p>';
    return;
  }

  detections
    .sort((a, b) => b.confidence - a.confidence)
    .forEach(({ label, confidence, color }) => {
      const pct = (confidence * 100).toFixed(1);
      const row = document.createElement('div');
      row.className = 'detection-row';
      row.innerHTML = `
        <span class="detection-swatch" style="background:${color}"></span>
        <span class="detection-label">${label}</span>
        <div class="result-bar-track">
          <div class="result-bar-fill" style="width:0%;background:${color}"></div>
        </div>
        <span class="result-score">${pct}%</span>
      `;
      detectionsTable.appendChild(row);

      requestAnimationFrame(() => {
        row.querySelector('.result-bar-fill').style.width = `${pct}%`;
      });
    });
}
