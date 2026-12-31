(() => {
  'use strict';

  const spinner = document.getElementById('spinner');
  const existingStatus = document.getElementById('status');
  let statusEl = null;
  let timingBar = null;
  let timer1 = null;
  let timer2 = null;
  let requestSeq = 0;

  if (spinner) {
    statusEl = document.createElement('span');
    statusEl.className = 'loading-status';
    statusEl.id = 'loading-status';
    statusEl.setAttribute('role', 'status');
    statusEl.setAttribute('aria-live', 'polite');
    spinner.insertAdjacentElement('afterend', statusEl);

    const actions = spinner.closest('.actions');
    if (actions) {
      timingBar = document.createElement('div');
      timingBar.className = 'timing-bar';
      timingBar.id = 'timing-bar';
      actions.insertAdjacentElement('afterend', timingBar);
    }

    const syncSpinnerState = () => {
      clearTimeout(timer1);
      clearTimeout(timer2);
      timer1 = null;
      timer2 = null;

      if (spinner.classList.contains('visible')) {
        if (timingBar) {
          timingBar.textContent = '';
          timingBar.classList.remove('visible');
        }
        statusEl.textContent = '';
        statusEl.classList.remove('visible');

        const showIfIdle = (text) => {
          if (!spinner.classList.contains('visible')) return;
          if (existingStatus && existingStatus.textContent.trim()) return;
          statusEl.textContent = text;
          statusEl.classList.add('visible');
        };

        timer1 = setTimeout(() => {
          showIfIdle('Working \u2014 if this is the first run, the model is loading into memory (cached afterward)\u2026');
        }, 1500);

        timer2 = setTimeout(() => {
          showIfIdle('Still working \u2014 cold model loads from storage can take several seconds\u2026');
        }, 8000);
      } else {
        statusEl.textContent = '';
        statusEl.classList.remove('visible');
      }
    };

    const observer = new MutationObserver(syncSpinnerState);
    observer.observe(spinner, { attributes: true, attributeFilter: ['class'] });
    syncSpinnerState();
  }

  function splitQuoted(input, sep) {
    const parts = [];
    let current = '';
    let inQuotes = false;
    let escaped = false;
    for (let i = 0; i < input.length; i++) {
      const ch = input[i];
      if (escaped) {
        current += ch;
        escaped = false;
      } else if (ch === '\\' && inQuotes) {
        current += ch;
        escaped = true;
      } else if (ch === '"') {
        current += ch;
        inQuotes = !inQuotes;
      } else if (ch === sep && !inQuotes) {
        if (current.trim()) parts.push(current.trim());
        current = '';
      } else {
        current += ch;
      }
    }
    if (current.trim()) parts.push(current.trim());
    return parts;
  }

  function parseServerTiming(header) {
    let loadMs = 0;
    let hasLoad = false;
    let inferMs = 0;
    let hasInfer = false;

    for (const entry of splitQuoted(header, ',')) {
      const parts = splitQuoted(entry, ';');
      const name = parts[0].trim();
      let dur = null;
      for (let i = 1; i < parts.length; i++) {
        const param = parts[i].trim();
        if (param.toLowerCase().startsWith('dur=')) {
          const val = parseFloat(param.slice(4).trim());
          if (Number.isFinite(val)) dur = val;
        }
      }
      if (dur === null) continue;
      if (name === 'model_load') {
        loadMs += dur;
        hasLoad = true;
      } else {
        inferMs += dur;
        hasInfer = true;
      }
    }
    return { loadMs, hasLoad, inferMs, hasInfer };
  }

  function fmt(ms) {
    if (ms < 10) return `${ms.toFixed(1)} ms`;
    if (ms < 1000) return `${Math.round(ms)} ms`;
    return `${(ms / 1000).toFixed(2)} s`;
  }

  function ensureTimingBar() {
    if (timingBar) return timingBar;
    const actions = spinner ? spinner.closest('.actions') : null;
    if (!actions) return null;
    timingBar = document.createElement('div');
    timingBar.className = 'timing-bar';
    timingBar.id = 'timing-bar';
    actions.insertAdjacentElement('afterend', timingBar);
    return timingBar;
  }

  function renderTiming(parsed) {
    const bar = ensureTimingBar();
    if (!bar) return;
    bar.textContent = '';

    if (parsed.hasLoad && parsed.hasInfer) {
      const cold = document.createElement('span');
      cold.className = 'timing-pill timing-cold';
      cold.textContent = `Model load: ${fmt(parsed.loadMs)}`;
      bar.appendChild(cold);

      const infer = document.createElement('span');
      infer.className = 'timing-pill timing-infer';
      infer.textContent = `Inference: ${fmt(parsed.inferMs)}`;
      bar.appendChild(infer);

      const hint = document.createElement('span');
      hint.className = 'timing-hint';
      hint.textContent = 'Cached now \u2014 run again for warm speed';
      bar.appendChild(hint);

      bar.classList.add('visible');
    } else if (!parsed.hasLoad && parsed.hasInfer) {
      const infer = document.createElement('span');
      infer.className = 'timing-pill timing-infer';
      infer.textContent = `Inference: ${fmt(parsed.inferMs)}`;
      bar.appendChild(infer);

      const hint = document.createElement('span');
      hint.className = 'timing-hint';
      hint.textContent = 'warm cache';
      bar.appendChild(hint);

      bar.classList.add('visible');
    } else {
      bar.classList.remove('visible');
    }
  }

  const origFetch = window.fetch.bind(window);
  window.fetch = async (input, init) => {
    let seq = null;
    try {
      const reqMethod = (init && init.method)
        || (input instanceof Request ? input.method : 'GET');
      const rawUrl = typeof input === 'string'
        ? input
        : (input instanceof URL ? input.href : input.url);
      const url = new URL(rawUrl, window.location.href);
      if (reqMethod.toUpperCase() === 'POST'
          && url.origin === window.location.origin
          && url.pathname.startsWith('/api/')) {
        seq = ++requestSeq;
      }
    } catch (_) {
      // Never interfere with the caller's request
    }

    const res = await origFetch(input, init);
    try {
      if (seq !== null && seq === requestSeq && res.ok) {
        const header = res.headers.get('Server-Timing');
        if (header) {
          renderTiming(parseServerTiming(header));
        }
      }
    } catch (_) {
      // Never interfere with the caller's response
    }
    return res;
  };
})();
