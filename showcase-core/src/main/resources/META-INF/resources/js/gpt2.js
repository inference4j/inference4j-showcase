const textarea = document.getElementById('input-text');
const generateBtn = document.getElementById('generate-btn');
const spinner = document.getElementById('spinner');
const error = document.getElementById('error');
const modelSelect = document.getElementById('model-select');
const messages = document.getElementById('messages');

document.querySelectorAll('.example-btn').forEach(btn => {
  btn.addEventListener('click', () => {
    textarea.value = btn.dataset.text;
    textarea.focus();
  });
});

generateBtn.addEventListener('click', generate);
textarea.addEventListener('keydown', e => {
  if ((e.metaKey || e.ctrlKey) && e.key === 'Enter') generate();
});

async function generate() {
  const prompt = textarea.value.trim();
  if (!prompt) return;

  generateBtn.disabled = true;
  spinner.classList.add('visible');
  error.classList.remove('visible');

  // Add user message bubble
  const userBubble = document.createElement('div');
  userBubble.className = 'card message message-user';
  const selectedLabel = modelSelect.options[modelSelect.selectedIndex].text.split('—')[0].trim();
  userBubble.textContent = prompt + ' (' + selectedLabel + ')';
  messages.appendChild(userBubble);

  // Add assistant message bubble
  const assistantBubble = document.createElement('div');
  assistantBubble.className = 'card message message-assistant';
  const responseText = document.createElement('div');
  assistantBubble.appendChild(responseText);
  messages.appendChild(assistantBubble);

  // Auto-scroll
  assistantBubble.scrollIntoView({ behavior: 'smooth', block: 'end' });

  try {
    const res = await fetch('/api/nlp/gpt2', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ prompt, model: modelSelect.value })
    });

    if (!res.ok) throw new Error(`Server error (${res.status})`);

    await readSseEvents(res, {
      token: data => {
        responseText.textContent += typeof data === 'string' ? data : data.text;
        assistantBubble.scrollIntoView({ behavior: 'smooth', block: 'end' });
      },
      done: meta => {
        const metaEl = document.createElement('div');
        metaEl.className = 'generation-meta';
        const seconds = (meta.durationMillis / 1000).toFixed(1);
        const tokPerSec = (meta.tokenCount / (meta.durationMillis / 1000)).toFixed(1);
        metaEl.textContent = `${meta.tokenCount} tokens in ${seconds}s (${tokPerSec} tok/s)`;
        assistantBubble.appendChild(metaEl);
      },
      error: data => {
        const errorEl = document.getElementById('error');
        errorEl.textContent = typeof data === 'string' ? data : (data.message || String(data));
        errorEl.classList.add('visible');
      }
    });
  } catch (err) {
    error.textContent = err.message;
    error.classList.add('visible');
  } finally {
    generateBtn.disabled = false;
    spinner.classList.remove('visible');
    textarea.value = '';
    textarea.focus();
  }
}
