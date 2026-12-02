const textarea = document.getElementById('input-text');
const modelSelect = document.getElementById('model-select');
const voiceSelect = document.getElementById('voice-select');
const speedInput = document.getElementById('speed-input');
const speedValue = document.getElementById('speed-value');
const speakBtn = document.getElementById('speak-btn');
const spinner = document.getElementById('spinner');
const error = document.getElementById('error');
const results = document.getElementById('results');
const timing = document.getElementById('timing');
const player = document.getElementById('player');
const download = document.getElementById('download');
const chunks = document.getElementById('chunks');

let voicesReady = false;
let speaking = false;

modelSelect.value = Speech.savedModel();

document.querySelectorAll('.example-btn').forEach(btn => {
  btn.addEventListener('click', () => {
    textarea.value = btn.dataset.text;
    updateSpeakState();
    textarea.focus();
  });
});

textarea.addEventListener('input', updateSpeakState);
textarea.addEventListener('keydown', e => {
  if ((e.metaKey || e.ctrlKey) && e.key === 'Enter') speak();
});

speedInput.addEventListener('input', () => {
  speedValue.textContent = `${Number(speedInput.value).toFixed(1)}×`;
});

modelSelect.addEventListener('change', () => {
  Speech.remember(modelSelect.value, null);
  loadVoices();
});
voiceSelect.addEventListener('change', () => Speech.remember(modelSelect.value, voiceSelect.value));
speakBtn.addEventListener('click', speak);

function updateSpeakState() {
  speakBtn.disabled = speaking || !voicesReady || !textarea.value.trim();
}

function showError(msg) {
  error.textContent = msg;
  error.classList.add('visible');
}

async function loadVoices() {
  voicesReady = false;
  updateSpeakState();
  error.classList.remove('visible');
  try {
    await Speech.fillVoices(voiceSelect, modelSelect.value);
    voicesReady = true;
  } catch (err) {
    voiceSelect.innerHTML = '';
    showError(err.message);
  }
  updateSpeakState();
}

async function speak() {
  const text = textarea.value.trim();
  if (!text || speakBtn.disabled) return;

  speaking = true;
  updateSpeakState();
  spinner.classList.add('visible');
  error.classList.remove('visible');
  Speech.remember(modelSelect.value, voiceSelect.value);

  results.classList.add('visible');
  chunks.innerHTML = '';
  timing.textContent = '';
  download.hidden = true;
  let firstAudio = null;

  try {
    const result = await Speech.speak({
      text,
      model: modelSelect.value,
      voice: voiceSelect.value,
      speed: Number(speedInput.value),
      player,
      onChunk: chunk => {
        if (firstAudio === null) firstAudio = chunk.elapsedMillis;
        addChunk(chunk);
        timing.textContent = `first audio after ${chunk.elapsedMillis} ms`;
      }
    });
    timing.textContent = [
      `${Speech.seconds(result.audioMillis)} of audio`,
      `synthesized in ${Speech.seconds(result.synthesisMillis)}`,
      `first audio after ${firstAudio} ms`
    ].join(' · ');
    download.href = result.url;
    download.download = `speech-${modelSelect.value}-${voiceSelect.value}.wav`;
    download.hidden = false;
  } catch (err) {
    if (err.name !== 'AbortError') showError(err.message);
  } finally {
    speaking = false;
    spinner.classList.remove('visible');
    updateSpeakState();
  }
}

function addChunk(chunk) {
  const row = document.createElement('div');
  row.className = 'ocr-line';
  const index = document.createElement('span');
  index.className = 'ocr-index';
  index.textContent = chunk.index + 1;
  const body = document.createElement('div');
  body.className = 'ocr-body';
  const text = document.createElement('div');
  text.className = 'ocr-text';
  text.textContent = chunk.text;
  const phonemes = document.createElement('div');
  phonemes.className = 'speech-phonemes';
  phonemes.textContent = chunk.phonemes;
  const meta = document.createElement('div');
  meta.className = 'ocr-meta text-muted';
  meta.textContent = `${Speech.seconds(chunk.audioMillis)} of audio · ready after ${chunk.elapsedMillis} ms`;
  body.append(text, phonemes, meta);
  row.append(index, body);
  chunks.appendChild(row);
}

loadVoices();
