
const testDiv = document.getElementById('test-div');
if (testDiv) testDiv.innerText = 'JS loaded!';

function toggleSection(bodyId, header) {
  const body = document.getElementById(bodyId);
  const chevron = header.querySelector('.chevron');
  const isOpen = body.classList.toggle('open');
  if (chevron) chevron.classList.toggle('open', isOpen);
}
function toggleCard(header) {
  const body = header.nextElementSibling;
  const chevron = header.querySelector('.chevron');
  const hidden = body.style.display === 'none';
  body.style.display = hidden ? '' : 'none';
  if (chevron) chevron.classList.toggle('open', hidden);
}
function toggleFlow(el) {
  const panel = el.querySelector('.flow-panel');
  if (panel) panel.classList.toggle('open');
}

function nodeHtml(n) {
  if (n.type === 'arr') {
    const lbl = n.label ? `<span class="farrow-label">${n.label}</span>` : '';
    return `<span class="farrow"><span class="farrow-line"></span>${lbl}<span class="farrow-head">›</span></span>`;
  }
  return `<span class="fnode n-${n.type}" title="${n.label || ''}">${n.label || n.type}</span>`;
}

function renderChain(visualNodes, badges) {
  if (!visualNodes || visualNodes.length === 0)
    return '<div class="empty">No flow detected</div>';
  const chain = visualNodes.map(nodeHtml).join('');
  const badgeHtml = (badges || []).length > 0
    ? `<div class="badge-row">${badges.map(b => `<span class="badge ${b.cls}">${b.label}</span>`).join('')}</div>`
    : '';
  return `<div class="node-chain">${chain}</div>${badgeHtml}`;
}

function renderController(ctrl) {
  const aspectNote = ctrl.aspectCount > 0
    ? `<span class="aspect-note">${ctrl.aspectCount} aspect(s)</span>` : '';
  const eps = (ctrl.endpoints || []).map(ep => {
    const tags = [
      ep.fileUpload ? '<span class="tag tag-upload">📂 upload</span>' : '',
      ep.validated ? '<span class="tag tag-valid">✓ @Valid</span>' : '',
    ].filter(Boolean).join('');
    return `<div class="ep-row" onclick="toggleFlow(this)">
          <div class="ep-header">
            <span class="http-badge ${ep.httpMethod}">${ep.httpMethod}</span>
            <span class="ep-name">${ep.name}</span>
            <div class="ep-tags">${tags}</div>
          </div>
          <div class="flow-panel">${renderChain(ep.visualNodes, ep.badges)}</div>
        </div>`;
  }).join('');
  return `<div class="ctrl-card">
        <div class="ctrl-header" onclick="toggleCard(this)">
          <span class="ctrl-badge">Controller</span>
          <span class="ctrl-name">${ctrl.name}</span>
          ${aspectNote}
          <span class="chevron open">›</span>
        </div>
        <div>${eps}</div>
      </div>`;
}

function renderResolver(r) {
  const fields = (r.fields || []).map(f =>
    `<div class="ep-row" onclick="toggleFlow(this)">
           <div class="ep-header">
             <span class="http-badge FIELD">FIELD</span>
             <span class="ep-name">${f.name}</span>
           </div>
           <div class="flow-panel">${renderChain(f.visualNodes, f.badges)}</div>
         </div>`
  ).join('');
  return `<div class="ctrl-card">
        <div class="ctrl-header" onclick="toggleCard(this)">
          <span class="ctrl-badge" style="background:var(--bg-warn);color:var(--txt-warn)">Resolver</span>
          <span class="ctrl-name">${r.name}</span>
          <span class="chevron open">›</span>
        </div>
        <div>${fields}</div>
      </div>`;
}

function renderJob(job) {
  return `<div class="simple-card">
        <div class="card-title">
          <span class="pill pill-sched">@Scheduled</span>
          &nbsp;${job.name}
        </div>
        ${renderChain(job.visualNodes, job.badges)}
      </div>`;
}

function renderEvent(type, listeners) {
  const short = type.includes('.') ? type.split('.').pop() : type;
  const rows = listeners.map(l =>
    `<div class="listener-row">
           <span class="pill pill-listener">@EventListener</span>
           <span style="font-size:11px;color:var(--txt1)">${l}</span>
         </div>`
  ).join('');
  return `<div class="simple-card">
        <div class="event-type">⚡ ${short}</div>
        <div style="font-size:10px;color:var(--txt3);margin-bottom:6px">${type}</div>
        ${rows}
      </div>`;
}

function renderHandlers(handlers) {
  return `<div class="simple-card">` +
    handlers.map(h =>
      `<div class="handler-row">
             <span class="pill pill-handler">@ExceptionHandler</span>
             <span style="font-size:11px;color:var(--txt1)">${h.method}</span>
             <span style="font-size:10px;color:var(--txt3)">${h.advice}</span>
           </div>`
    ).join('') + '</div>';
}

function setVisible(id, show) {
  document.getElementById(id).style.display = show ? '' : 'none';
}

function filterSection(key) {
  const all = ['sec-global', 'sec-rest', 'sec-graphql', 'sec-jobs', 'sec-events', 'sec-exceptions'];
  const map = {
    all: all,
    rest: ['sec-global', 'sec-rest'],
    graphql: ['sec-global', 'sec-graphql'],
    jobs: ['sec-jobs'],
    events: ['sec-events'],
    exceptions: ['sec-exceptions'],
  };
  const show = map[key] || all;
  all.forEach(id => setVisible(id, show.includes(id)));
  document.querySelectorAll('.filter-btn').forEach(b =>
    b.classList.toggle('active', b.dataset.key === key));
}

function showLoading(show) {
    document.getElementById('placeholder').style.display = show ? 'none' : '';
    document.getElementById('loading').style.display   = show ? ''     : 'none';
    document.getElementById('flow-ui').style.display   = 'none';
}

window.loadFlowData = function (jsonStr) {
//  // Hide spinner, show content
//  document.getElementById('loading').style.display = 'none';

  const data = JSON.parse(jsonStr);

  document.getElementById('placeholder').style.display = 'none';
  document.getElementById('flow-ui').style.display = '';

  // Toolbar
  const keys = ['all', 'rest', 'graphql', 'jobs', 'events', 'exceptions'];
  const labels = ['All', 'REST API', 'GraphQL', 'Scheduled', 'Events', 'Exceptions'];
  document.getElementById('toolbar').innerHTML = keys.map((k, i) =>
    `<button class="filter-btn${k === 'all' ? ' active' : ''}" data-key="${k}"
           onclick="filterSection('${k}')">${labels[i]}</button>`
  ).join('');

  // Globals
  const globals = data.globals || [];
  const globalBar = document.getElementById('sec-global');
  if (globals.length > 0) {
    globalBar.style.display = '';
    globalBar.innerHTML = '<span class="global-label">Global</span>' +
      globals.map(g =>
        `<span class="global-chip">${g.type === 'Filter' ? '🛡' : '⚙'} ${g.name}</span>`
      ).join('');
  }

  // REST
  const controllers = data.controllers || [];
  if (controllers.length > 0) {
    setVisible('sec-rest', true);
    document.getElementById('count-rest').textContent =
      controllers.length + ' controller' + (controllers.length !== 1 ? 's' : '');
    document.getElementById('body-rest').innerHTML =
      controllers.map(renderController).join('');
  }

  // GraphQL
  const resolvers = data.graphqlResolvers || [];
  if (resolvers.length > 0) {
    setVisible('sec-graphql', true);
    document.getElementById('count-graphql').textContent =
      resolvers.length + ' resolver' + (resolvers.length !== 1 ? 's' : '');
    document.getElementById('body-graphql').innerHTML =
      resolvers.map(renderResolver).join('');
  }

  // Jobs
  const jobs = data.scheduledJobs || [];
  if (jobs.length > 0) {
    setVisible('sec-jobs', true);
    document.getElementById('count-jobs').textContent =
      jobs.length + ' job' + (jobs.length !== 1 ? 's' : '');
    document.getElementById('body-jobs').innerHTML =
      jobs.map(renderJob).join('');
  }

  // Events
  const events = data.eventListeners || {};
  const eventCount = Object.keys(events).length;
  if (eventCount > 0) {
    setVisible('sec-events', true);
    document.getElementById('count-events').textContent =
      eventCount + ' event' + (eventCount !== 1 ? 's' : '');
    document.getElementById('body-events').innerHTML =
      Object.entries(events).map(([t, l]) => renderEvent(t, l)).join('');
  }

  // Exceptions
  const handlers = data.exceptionHandlers || [];
  if (handlers.length > 0) {
    setVisible('sec-exceptions', true);
    document.getElementById('count-exceptions').textContent =
      handlers.length + ' handler' + (handlers.length !== 1 ? 's' : '');
    document.getElementById('body-exceptions').innerHTML =
      renderHandlers(handlers);
  }
};
