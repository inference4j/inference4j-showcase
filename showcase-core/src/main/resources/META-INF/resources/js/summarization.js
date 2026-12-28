const textarea = document.getElementById('input-text');
const summarizeBtn = document.getElementById('summarize-btn');
const spinner = document.getElementById('spinner');
const error = document.getElementById('error');
const modelSelect = document.getElementById('model-select');
const resultCard = document.getElementById('result-card');
const resultOutput = document.getElementById('result-output');

document.querySelectorAll('.example-btn').forEach(btn => {
  btn.addEventListener('click', () => {
    textarea.value = btn.dataset.text;
    textarea.focus();
  });
});

summarizeBtn.addEventListener('click', summarize);
textarea.addEventListener('keydown', e => {
  if ((e.metaKey || e.ctrlKey) && e.key === 'Enter') summarize();
});

async function summarize() {
  const text = textarea.value.trim();
  if (!text) return;

  summarizeBtn.disabled = true;
  spinner.classList.add('visible');
  error.classList.remove('visible');

  // Show result card and clear previous output
  resultOutput.textContent = '';
  resultCard.style.display = '';

  // Remove any previous meta element
  const oldMeta = resultCard.querySelector('.generation-meta');
  if (oldMeta) oldMeta.remove();

  try {
    const res = await fetch('/api/nlp/summarization', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ text, model: modelSelect.value })
    });

    if (!res.ok) throw new Error(`Server error (${res.status})`);

    await readSseEvents(res, {
      token: data => {
        resultOutput.textContent += typeof data === 'string' ? data : data.text;
        resultCard.scrollIntoView({ behavior: 'smooth', block: 'end' });
      },
      done: meta => {
        const metaEl = document.createElement('div');
        metaEl.className = 'generation-meta';
        const seconds = (meta.durationMillis / 1000).toFixed(1);
        const tokPerSec = (meta.tokenCount / (meta.durationMillis / 1000)).toFixed(1);
        metaEl.textContent = `${meta.tokenCount} tokens in ${seconds}s (${tokPerSec} tok/s)`;
        resultCard.appendChild(metaEl);
      },
      error: data => {
        error.textContent = typeof data === 'string' ? data : (data.message || String(data));
        error.classList.add('visible');
      }
    });
  } catch (err) {
    error.textContent = err.message;
    error.classList.add('visible');
  } finally {
    summarizeBtn.disabled = false;
    spinner.classList.remove('visible');
  }
}
