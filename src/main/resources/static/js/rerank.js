const EXAMPLES = {
  english: {
    query: "How do I keep my sourdough starter alive?",
    stride: false,
    documents: [
      "The Eiffel Tower was completed in 1889 for the World's Fair in Paris.",
      "Feed your sourdough starter once a day with equal weights of flour and water, and discard half of it before each feeding.",
      "Sourdough bread gets its tangy taste from lactic acid bacteria and wild yeast.",
      "If you won't bake for a while, keep the starter in the fridge and feed it once a week.",
      "A dough scraper is useful for shaping bread and cleaning the counter.",
      "Electric cars are cheaper to run than petrol cars in most European countries.",
      "A starter that smells of acetone is hungry: feed it more often and keep it somewhere warm.",
    ]
  },
  crosslingual: {
    query: "Wie lange muss man Eier kochen, damit sie hart werden?",
    stride: false,
    documents: [
      "Chickens start laying eggs when they are about five months old.",
      "For hard-boiled eggs, cook them in boiling water for 10 to 12 minutes, then cool them in cold water.",
      "Bread dough needs to rest for an hour so that it can rise.",
      "Soft-boiled eggs with a runny yolk take about six minutes.",
      "Store fresh eggs in the fridge and use them within three weeks.",
      "The Rhine is one of the longest rivers in Europe.",
    ]
  },
  chinese: {
    query: "怎样才能睡得更好？",
    stride: false,
    documents: [
      "上海是中国人口最多的城市之一。",
      "每天固定时间上床和起床，可以帮助身体建立规律的睡眠节奏。",
      "睡前一小时避免使用手机和电脑，屏幕的蓝光会影响入睡。",
      "绿茶含有咖啡因和抗氧化物质。",
      "长城全长超过两万公里。",
      "Keep your bedroom cool, dark and quiet to sleep better.",
    ]
  },
  long: {
    query: "How long is the battery warranty?",
    stride: true,
    documents: [
      "Lithium-ion batteries last longer if you avoid draining them completely and keep them away from heat.",
      "Our store is open Monday to Saturday from 9 am to 6 pm.",
      "Welcome to your new Aurora cordless vacuum cleaner. This guide walks you through unpacking, assembly, everyday use and care. In the box you will find the main unit, the motorized floor head, an extension wand, a crevice tool, a dusting brush, a wall mount with two screws and the charging adapter. Before first use, remove all packaging material and check that no parts are missing or damaged. Keep the packaging if you may need to transport the vacuum later. To assemble the vacuum, push the extension wand into the main unit until it clicks, then attach the floor head to the other end of the wand. To detach a part, press the release button and pull. Mount the wall bracket near a power outlet at a height that suits you. Use the two screws supplied and make sure the wall can carry the weight of the vacuum. The vacuum has three power modes. Eco mode is quiet and suited to hard floors and light dust. Normal mode is the everyday setting for rugs and mixed floors. Boost mode gives maximum suction for deep carpets and stubborn dirt and drains the charge faster. Switch modes with the button on top of the handle. The light ring shows the current mode: green for eco, blue for normal and purple for boost. For hard floors, lower the brush bar speed with the switch on the floor head to avoid scattering larger debris. On carpets, use the full brush bar speed. Use the crevice tool for corners, skirting boards and the gaps between sofa cushions. The dusting brush is gentle enough for shelves, lampshades and keyboards. Empty the dust bin after each use, or when the dirt reaches the MAX line. Hold the vacuum over a bin, press the bin release lever and the lid opens. Never run the vacuum without the bin in place. Wash the foam filter once a month under cold running water, without detergent. Squeeze it gently and let it dry for at least 24 hours before putting it back. A damp filter can damage the motor. Clean the brush bar regularly. Slide the end cap off, pull the brush bar out and cut away any hair wound around it with scissors. Wipe the floor head with a dry cloth. If suction drops, check the bin, the filter, the wand and the floor head for blockages. Remove anything stuck inside and try again. If the vacuum stops suddenly, the motor may have overheated: let it cool for thirty minutes. Store the vacuum indoors, away from direct sunlight and heaters. Do not use it outdoors, on wet surfaces or to pick up liquids, ashes, sharp objects or burning materials. Keep the vacuum out of reach of children and do not let pets play with it. Unplug the charger before cleaning it and never use a damaged charger or cable. Charging: place the vacuum on the wall mount or plug the adapter directly into the handle. A full charge takes about four hours, and the light ring pulses while charging and turns solid when the battery is full. Warranty: the motor and the main body are covered for two years from the date of purchase. The lithium-ion battery has its own warranty of 36 months, provided it was charged only with the original adapter. Keep your receipt as proof of purchase and contact customer service to make a claim.",
      "Phone batteries usually lose about 20 percent of their capacity after 500 charge cycles.",
    ]
  },
};

const queryInput = document.getElementById('query-input');
const documentsInput = document.getElementById('documents-input');
const documentCount = document.getElementById('document-count');
const minilmCheck = document.getElementById('model-minilm');
const bgeCheck = document.getElementById('model-bge');
const precisionSelect = document.getElementById('precision-select');
const strideToggle = document.getElementById('stride-toggle');
const rerankBtn = document.getElementById('rerank-btn');
const spinner = document.getElementById('spinner');
const error = document.getElementById('error');
const results = document.getElementById('results');
const summary = document.getElementById('summary');
const disagree = document.getElementById('disagree');
const columns = document.getElementById('columns');

function documents() {
  return documentsInput.value.split('\n').map(d => d.trim()).filter(Boolean);
}

function updateCount() {
  const n = documents().length;
  documentCount.textContent = n ? `— ${n} document${n === 1 ? '' : 's'}` : '';
}
documentsInput.addEventListener('input', updateCount);

document.querySelectorAll('.example-btn').forEach(btn => {
  btn.addEventListener('click', () => {
    const example = EXAMPLES[btn.dataset.example];
    queryInput.value = example.query;
    documentsInput.value = example.documents.join('\n');
    strideToggle.checked = example.stride;
    updateCount();
    queryInput.focus();
  });
});

rerankBtn.addEventListener('click', rerank);
queryInput.addEventListener('keydown', e => { if (e.key === 'Enter') rerank(); });
documentsInput.addEventListener('keydown', e => {
  if ((e.metaKey || e.ctrlKey) && e.key === 'Enter') rerank();
});

function showError(message) {
  error.textContent = message;
  error.classList.add('visible');
}

async function rerank() {
  const query = queryInput.value.trim();
  const docs = documents();
  const models = [minilmCheck.checked && 'minilm', bgeCheck.checked && 'bge'].filter(Boolean);
  if (!query || docs.length === 0) return showError('Enter a query and at least one document');
  if (docs.length > 50) return showError('Enter at most 50 documents');
  if (docs.some(d => d.length > 10000)) return showError('A document is longer than 10,000 characters');
  if (docs.join('').length > 30000) return showError('The documents are longer than 30,000 characters in all');
  if (models.length === 0) return showError('Pick at least one model');

  rerankBtn.disabled = true;
  spinner.classList.add('visible');
  error.classList.remove('visible');
  results.classList.remove('visible');

  try {
    const res = await fetch('/api/rerank', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ query, documents: docs, models, precision: precisionSelect.value, stride: strideToggle.checked })
    });
    if (!res.ok) {
      const body = await res.json().catch(() => null);
      throw new Error(body?.detail || body?.message || `Server error (${res.status})`);
    }
    render(await res.json(), docs.length);
  } catch (err) {
    showError(err.message);
  } finally {
    rerankBtn.disabled = false;
    spinner.classList.remove('visible');
  }
}

function formatScore(score) {
  return score >= 0.0001 || score === 0 ? score.toFixed(4) : score.toExponential(1);
}

function render(data, count) {
  summary.textContent = `— ${count} document${count === 1 ? '' : 's'}${data.stride ? ' · passages with stride 128' : ''}`;
  const tops = data.results.map(r => r.ranking[0].index);
  const disagrees = tops.length === 2 && tops[0] !== tops[1];
  disagree.hidden = !disagrees;
  if (disagrees) {
    disagree.textContent = `The models disagree on the top result: document ${tops[0] + 1} vs document ${tops[1] + 1}.`;
  }

  columns.innerHTML = '';
  columns.classList.toggle('single', data.results.length === 1);
  data.results.forEach(result => {
    const other = data.results.find(r => r !== result);
    const otherRank = new Map(other ? other.ranking.map(d => [d.index, d.rank]) : []);

    const pane = document.createElement('div');
    pane.className = 'rerank-pane';
    const head = document.createElement('div');
    head.className = 'rerank-pane-head';
    const name = document.createElement('span');
    name.className = 'comparison-label';
    name.textContent = result.name;
    const timing = document.createElement('span');
    timing.className = 'rerank-timing';
    timing.textContent = `${result.millis} ms · ${result.millisPerDocument} ms/doc`;
    head.append(name, timing);
    pane.appendChild(head);

    result.ranking.forEach(doc => {
      const row = document.createElement('div');
      row.className = 'rerank-row';
      if (doc.rank === 1 && disagrees) row.classList.add('disagree');

      const rank = document.createElement('span');
      rank.className = 'rerank-rank';
      rank.textContent = `#${doc.rank}`;

      const body = document.createElement('div');
      body.className = 'rerank-body';
      const text = document.createElement('div');
      text.className = 'rerank-text';
      text.textContent = doc.document;
      text.title = doc.document;

      const bar = document.createElement('div');
      bar.className = 'rerank-bar';
      const track = document.createElement('div');
      track.className = 'result-bar-track';
      const fill = document.createElement('div');
      fill.className = `result-bar-fill ${doc.rank === 1 ? 'positive' : 'neutral'}`;
      fill.style.width = '0%';
      track.appendChild(fill);
      const score = document.createElement('span');
      score.className = 'result-score';
      score.textContent = formatScore(doc.score);
      bar.append(track, score);

      const meta = document.createElement('div');
      meta.className = 'rerank-meta';
      const moved = doc.index + 1 - doc.rank;
      const move = document.createElement('span');
      move.className = moved > 0 ? 'rerank-up' : moved < 0 ? 'rerank-down' : '';
      move.textContent = moved > 0 ? `▲ ${moved}` : moved < 0 ? `▼ ${-moved}` : '=';
      meta.append(move, ` input #${doc.index + 1}`);
      if (otherRank.has(doc.index)) {
        meta.append(` · ${other.model === 'bge' ? 'bge' : 'MiniLM'} #${otherRank.get(doc.index)}`);
      }

      body.append(text, bar, meta);
      row.append(rank, body);
      pane.appendChild(row);
      requestAnimationFrame(() => { fill.style.width = `${(doc.score * 100).toFixed(1)}%`; });
    });
    columns.appendChild(pane);
  });
  results.classList.add('visible');
}
