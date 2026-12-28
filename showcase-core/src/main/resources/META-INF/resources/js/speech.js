// Text to speech in the page: streams /api/audio/text-to-speech/stream and plays each chunk in an <audio> player as soon
// as it arrives, then swaps in the whole audio for replay and download. Used by the Text to Speech page and by the
// speak control under generated text (Speech.attachControl).
const Speech = (() => {
  const STORAGE_KEY = 'inference4j.speech';
  const WAV_HEADER = 44;
  const voiceLists = {};
  const active = new WeakMap(); // player -> { abort, urls }

  const MODELS = [
    { id: 'kitten', label: 'Kitten TTS 2 nano' },
    { id: 'kokoro', label: 'Kokoro 82M' }
  ];

  // The last model and voice picked on any page: { model, voices: { kitten: 'max', kokoro: 'bf_emma' } }
  function choice() {
    try {
      return JSON.parse(localStorage.getItem(STORAGE_KEY)) || {};
    } catch {
      return {};
    }
  }

  function remember(model, voice) {
    const saved = choice();
    const voices = { ...(saved.voices || {}) };
    if (voice) voices[model] = voice;
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify({ model, voices }));
    } catch {
      // storage unavailable: the choice is not remembered
    }
  }

  function savedModel() {
    const model = choice().model;
    return MODELS.some(m => m.id === model) ? model : MODELS[0].id;
  }

  // Loads the model on the server the first time, so this can take a while.
  function voices(model) {
    if (!voiceLists[model]) {
      voiceLists[model] = fetch(`/api/audio/text-to-speech/voices?model=${encodeURIComponent(model)}`)
        .then(async res => {
          if (!res.ok) throw new Error(await errorMessage(res));
          return res.json();
        })
        .catch(err => {
          delete voiceLists[model];
          throw err;
        });
    }
    return voiceLists[model];
  }

  // Fills a <select> with the model's voices, grouped by accent, and selects the remembered or default voice.
  async function fillVoices(select, model) {
    select.disabled = true;
    select.innerHTML = '<option>Loading voices…</option>';
    const list = await voices(model);
    select.innerHTML = '';
    const accents = [...new Set(list.voices.map(v => v.accent))];
    for (const accent of accents) {
      const parent = accents.length > 1 ? document.createElement('optgroup') : select;
      if (parent !== select) {
        parent.label = accent;
        select.appendChild(parent);
      }
      for (const voice of list.voices.filter(v => v.accent === accent)) {
        const option = document.createElement('option');
        option.value = voice.id;
        option.textContent = voice.description ? `${voice.name} — ${voice.description}` : voice.name;
        parent.appendChild(option);
      }
    }
    const saved = (choice().voices || {})[model];
    select.value = list.voices.some(v => v.id === saved) ? saved : list.defaultVoice;
    select.disabled = false;
  }

  function fillModels(select) {
    select.innerHTML = '';
    for (const model of MODELS) {
      const option = document.createElement('option');
      option.value = model.id;
      option.textContent = model.label;
      select.appendChild(option);
    }
    select.value = savedModel();
  }

  async function errorMessage(res) {
    try {
      const body = await res.json();
      if (body.message) return body.message;
    } catch {
      // not JSON
    }
    return `Server error (${res.status})`;
  }

  // Speaks text in player, playing chunks as they arrive. onChunk receives each chunk event
  // ({ index, text, phonemes, audioMillis, elapsedMillis }). Resolves with the done event plus the whole audio
  // as { blob, url }. A new call on the same player stops the previous one (which rejects with an AbortError).
  async function speak({ text, model, voice, speed, player, onChunk }) {
    stop(player);
    const controller = new AbortController();
    const state = { abort: () => controller.abort(), urls: [] };
    active.set(player, state);

    const queue = [];
    const pcm = [];
    let sampleRate = 24000;
    let idle = true;
    let finished = false;
    let wholeUrl = null;

    function playNext() {
      if (active.get(player) !== state) return;
      if (queue.length) {
        idle = false;
        player.src = queue.shift();
        player.play().catch(() => {});
        return;
      }
      idle = true;
      if (finished && wholeUrl) {
        // every chunk played: the player now holds the whole audio, for replay and seeking
        player.onended = null;
        player.src = wholeUrl;
      }
    }
    player.onended = playNext;
    player.hidden = false;

    const res = await fetch('/api/audio/text-to-speech/stream', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ text, model, voice, speed }),
      signal: controller.signal
    });
    if (!res.ok) throw new Error(await errorMessage(res));

    let summary = null;
    try {
      await readEvents(res, (event, data) => {
        if (event === 'chunk') {
          const chunk = JSON.parse(data);
          const bytes = base64ToBytes(chunk.wav);
          sampleRate = new DataView(bytes.buffer).getUint32(24, true);
          pcm.push(new Int16Array(bytes.buffer, WAV_HEADER, (bytes.length - WAV_HEADER) >> 1));
          const url = URL.createObjectURL(new Blob([bytes], { type: 'audio/wav' }));
          state.urls.push(url);
          queue.push(url);
          if (idle) playNext();
          delete chunk.wav;
          if (onChunk) onChunk(chunk);
        } else if (event === 'done') {
          summary = JSON.parse(data);
        } else if (event === 'error') {
          throw new Error(data || 'Speech synthesis failed');
        }
      });
    } catch (err) {
      controller.abort();
      throw err;
    }
    if (!summary) throw new Error('The speech stream ended early');

    const blob = joinWav(pcm, sampleRate, summary.pauseMillis);
    wholeUrl = URL.createObjectURL(blob);
    state.urls.push(wholeUrl);
    finished = true;
    if (idle) playNext();
    return { ...summary, blob, url: wholeUrl };
  }

  // Stops speech in player and frees its audio.
  function stop(player) {
    const previous = active.get(player);
    if (!previous) return;
    active.delete(player);
    previous.abort();
    player.onended = null;
    player.pause();
    player.removeAttribute('src');
    previous.urls.forEach(url => URL.revokeObjectURL(url));
  }

  // Calls onEvent(event, data) for each server-sent event of a fetch response.
  async function readEvents(res, onEvent) {
    const reader = res.body.getReader();
    const decoder = new TextDecoder();
    let buffer = '';
    let event = '';
    let data = [];
    const dispatch = () => {
      if (data.length) onEvent(event, data.join('\n'));
      event = '';
      data = [];
    };
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      buffer += decoder.decode(value, { stream: true });
      const lines = buffer.split('\n');
      buffer = lines.pop();
      for (const raw of lines) {
        const line = raw.endsWith('\r') ? raw.slice(0, -1) : raw;
        if (line === '') dispatch();
        else if (line.startsWith('event:')) event = line.substring(6).trim();
        else if (line.startsWith('data:')) data.push(line.substring(5));
      }
    }
    if (buffer.startsWith('data:')) data.push(buffer.substring(5));
    dispatch();
  }

  function base64ToBytes(base64) {
    const binary = atob(base64);
    const bytes = new Uint8Array(binary.length);
    for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
    return bytes;
  }

  // 16-bit mono WAV of the chunks with pauseMillis of silence between them, as a one-shot synthesis returns.
  function joinWav(chunks, sampleRate, pauseMillis) {
    const pause = Math.round(sampleRate * (pauseMillis || 0) / 1000);
    const samples = chunks.reduce((n, c) => n + c.length, 0) + pause * Math.max(0, chunks.length - 1);
    const buffer = new ArrayBuffer(WAV_HEADER + samples * 2);
    const view = new DataView(buffer);
    const ascii = (offset, s) => [...s].forEach((ch, i) => view.setUint8(offset + i, ch.charCodeAt(0)));
    ascii(0, 'RIFF');
    view.setUint32(4, 36 + samples * 2, true);
    ascii(8, 'WAVE');
    ascii(12, 'fmt ');
    view.setUint32(16, 16, true);
    view.setUint16(20, 1, true);
    view.setUint16(22, 1, true);
    view.setUint32(24, sampleRate, true);
    view.setUint32(28, sampleRate * 2, true);
    view.setUint16(32, 2, true);
    view.setUint16(34, 16, true);
    ascii(36, 'data');
    view.setUint32(40, samples * 2, true);
    const out = new Int16Array(buffer, WAV_HEADER, samples);
    let offset = 0;
    chunks.forEach((chunk, i) => {
      if (i > 0) offset += pause;
      out.set(chunk, offset);
      offset += chunk.length;
    });
    return new Blob([buffer], { type: 'audio/wav' });
  }

  function seconds(millis) {
    return `${(millis / 1000).toFixed(1)} s`;
  }

  // A compact model / voice / Speak control appended to container; speaks getText() in an inline player.
  function attachControl(container, getText) {
    const control = document.createElement('div');
    control.className = 'speak-control';
    const modelSelect = document.createElement('select');
    modelSelect.className = 'select';
    modelSelect.setAttribute('aria-label', 'Speech model');
    const voiceSelect = document.createElement('select');
    voiceSelect.className = 'select';
    voiceSelect.setAttribute('aria-label', 'Voice');
    const button = document.createElement('button');
    button.type = 'button';
    button.className = 'btn btn--small btn-secondary';
    button.textContent = 'Speak';
    const spinner = document.createElement('div');
    spinner.className = 'spinner';
    const status = document.createElement('span');
    status.className = 'text-muted speak-status';
    const player = document.createElement('audio');
    player.controls = true;
    player.hidden = true;
    const error = document.createElement('span');
    error.className = 'error-msg';
    control.append(modelSelect, voiceSelect, button, spinner, status, player, error);
    container.appendChild(control);

    const showError = message => {
      error.textContent = message;
      error.classList.add('visible');
    };

    async function loadVoices() {
      button.disabled = true;
      error.classList.remove('visible');
      try {
        await fillVoices(voiceSelect, modelSelect.value);
        button.disabled = false;
      } catch (err) {
        voiceSelect.innerHTML = '';
        showError(err.message);
      }
    }

    fillModels(modelSelect);
    modelSelect.addEventListener('change', () => {
      remember(modelSelect.value, null);
      loadVoices();
    });
    voiceSelect.addEventListener('change', () => remember(modelSelect.value, voiceSelect.value));
    button.addEventListener('click', async () => {
      const text = getText().trim();
      if (!text) return;
      remember(modelSelect.value, voiceSelect.value);
      button.disabled = true;
      spinner.classList.add('visible');
      error.classList.remove('visible');
      status.textContent = '';
      try {
        const result = await speak({
          text, model: modelSelect.value, voice: voiceSelect.value, player
        });
        status.textContent = `${seconds(result.audioMillis)} of audio in ${seconds(result.synthesisMillis)}`;
      } catch (err) {
        if (err.name !== 'AbortError') showError(err.message);
      } finally {
        button.disabled = false;
        spinner.classList.remove('visible');
      }
    });
    loadVoices();
    return control;
  }

  return { MODELS, savedModel, remember, fillModels, fillVoices, speak, stop, attachControl, seconds };
})();
