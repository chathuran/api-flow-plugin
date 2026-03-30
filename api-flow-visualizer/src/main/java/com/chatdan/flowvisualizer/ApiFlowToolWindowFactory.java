package com.chatdan.flowvisualizer;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.wm.ToolWindow;
import com.intellij.openapi.wm.ToolWindowFactory;
import com.intellij.psi.PsiClass;
import com.intellij.ui.content.Content;
import com.intellij.ui.content.ContentFactory;
import com.intellij.ui.jcef.JBCefBrowser;
import org.jetbrains.annotations.NotNull;

import javax.swing.*;
import java.awt.*;
import java.util.List;
import java.util.Map;

public class ApiFlowToolWindowFactory implements ToolWindowFactory {

    @Override
    public void createToolWindowContent(@NotNull Project project, @NotNull ToolWindow toolWindow) {
        ApiFlowWindow myToolWindow = new ApiFlowWindow(project, toolWindow);
        ContentFactory contentFactory = ContentFactory.getInstance();
        Content content = contentFactory.createContent(myToolWindow.getContent(), "", false);
        toolWindow.getContentManager().addContent(content);
    }

    private static class ApiFlowWindow {
        private final JPanel myToolWindowContent;
        private final JBCefBrowser browser;
        private boolean browserReady = false;
        private String pendingJson = null;

        public ApiFlowWindow(Project project, ToolWindow toolWindow) {
            myToolWindowContent = new JPanel(new BorderLayout());

            // --- Button panel ---
            JPanel buttonPanel = new JPanel();
            JButton scanButton = new JButton("Scan Components");
            JButton flowButton = new JButton("Analyze Flow");
            buttonPanel.add(scanButton);
            buttonPanel.add(flowButton);

            // --- JCEF browser ---
            browser = new JBCefBrowser();
            browser.loadHTML(buildHtml());

            // Simpler: just wait for load via CefLoadHandlerAdapter
            browser.getJBCefClient().addLoadHandler(new org.cef.handler.CefLoadHandlerAdapter() {
                @Override
                public void onLoadEnd(org.cef.browser.CefBrowser b, org.cef.browser.CefFrame frame, int httpStatusCode) {
                    browserReady = true;
                    if (pendingJson != null) {
                        injectData(pendingJson);
                        pendingJson = null;
                    }
                }
            }, browser.getCefBrowser());

            // --- Scan button (unchanged logic, show simple alert) ---
            scanButton.addActionListener(e -> {
                ComponentScanner scanner = new ComponentScanner();
                Map<String, List<String>> components = scanner.scanComponents(project);
                StringBuilder sb = new StringBuilder();
                components.forEach((type, list) ->
                    sb.append(type).append(": ").append(list.size()).append(" found\\n"));
                String msg = sb.toString().replace("`", "\\`");
                browser.getCefBrowser().executeJavaScript(
                    "alert(`Detected Components:\\n" + msg + "`);", "", 0);
            });

            // --- Flow button ---
            flowButton.addActionListener(e -> {
                ComponentScanner scanner = new ComponentScanner();
                Map<String, List<PsiClass>> components = scanner.scanComponentClasses(project);
                FlowAnalyzer analyzer = new FlowAnalyzer(components);

                try {
                    String json = analyzer.analyzeFlowAsJson(project);
                    if (browserReady) injectData(json);
                    else pendingJson = json;
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(myToolWindowContent,
                        "Failed to serialize flow: " + ex.getMessage());
                }
            });

            myToolWindowContent.add(buttonPanel, BorderLayout.NORTH);
            myToolWindowContent.add(browser.getComponent(), BorderLayout.CENTER);
        }

        private void injectData(String json) {
            // Escape backticks and backslashes for safe JS template literal injection
            String escaped = json
                .replace("\\", "\\\\")
                .replace("`", "\\`")
                .replace("$", "\\$");
            browser.getCefBrowser().executeJavaScript(
                "if(typeof loadFlowData==='function'){loadFlowData(`" + escaped + "`);}", "", 0);
        }

        public JPanel getContent() {
            return myToolWindowContent;
        }

        private String buildHtml() {
            return """
<!DOCTYPE html>
<html>
<head>
<meta charset="UTF-8">
<style>
:root {
  --bg1:#ffffff; --bg2:#f5f5f5; --bg3:#ebebeb;
  --bg-info:#e6f1fb; --bg-warn:#faeeda; --bg-success:#eaf3de;
  --txt1:#1a1a1a; --txt2:#555; --txt3:#999;
  --txt-info:#185fa5; --txt-warn:#854f0b; --txt-success:#3b6d11;
  --brd1:rgba(0,0,0,0.10); --brd2:rgba(0,0,0,0.18);
  --brd-info:#85b7eb; --brd-success:#97c459; --brd-warn:#ef9f27;
  --r-md:8px; --r-lg:12px;
  --font:-apple-system,BlinkMacSystemFont,"Segoe UI",sans-serif;
}
@media(prefers-color-scheme:dark){
  :root{
    --bg1:#1e1e1e;--bg2:#2a2a2a;--bg3:#333;
    --bg-info:#0c2a42;--bg-warn:#3a2a0a;--bg-success:#1a2e10;
    --txt1:#e0e0e0;--txt2:#aaa;--txt3:#666;
    --txt-info:#7ab8f5;--txt-warn:#f0b429;--txt-success:#7dc95e;
    --brd1:rgba(255,255,255,0.10);--brd2:rgba(255,255,255,0.18);
  }
}
*{box-sizing:border-box;margin:0;padding:0}
body{font-family:var(--font);background:var(--bg1);color:var(--txt1);padding:12px;font-size:13px}

/* placeholder */
.placeholder{display:flex;align-items:center;justify-content:center;height:80vh;
  flex-direction:column;gap:12px;color:var(--txt3);text-align:center}
.placeholder svg{opacity:0.25}
.placeholder strong{color:var(--txt2)}

/* toolbar */
.toolbar{display:flex;gap:6px;flex-wrap:wrap;margin-bottom:12px}
.filter-btn{font-size:11px;padding:3px 11px;border-radius:20px;
  border:0.5px solid var(--brd2);background:transparent;
  color:var(--txt2);cursor:pointer;transition:all .15s}
.filter-btn.active{background:var(--bg-info);color:var(--txt-info);border-color:var(--brd-info)}

/* global bar */
.global-bar{display:flex;gap:6px;flex-wrap:wrap;margin-bottom:10px;
  padding:8px 10px;border-radius:var(--r-md);
  border:0.5px solid var(--brd1);background:var(--bg2);align-items:center}
.global-label{font-size:11px;color:var(--txt3)}
.global-chip{font-size:11px;padding:2px 8px;border-radius:10px;
  border:0.5px solid var(--brd2);color:var(--txt2);background:var(--bg1)}

/* sections */
.section{margin-bottom:10px}
.section-header{display:flex;align-items:center;gap:8px;padding:7px 10px;
  border-radius:var(--r-md);background:var(--bg2);
  border:0.5px solid var(--brd1);cursor:pointer;user-select:none}
.section-icon{font-size:13px}
.section-title{font-size:12px;font-weight:500;flex:1}
.section-count{font-size:10px;padding:1px 7px;border-radius:8px;
  background:var(--bg3);color:var(--txt2)}
.chevron{font-size:10px;color:var(--txt3);transition:transform .2s}
.chevron.open{transform:rotate(90deg)}
.section-body{display:none;padding-top:4px}
.section-body.open{display:block}

/* controller card */
.ctrl-card{margin:5px 0;border-radius:var(--r-lg);
  border:0.5px solid var(--brd1);background:var(--bg1);overflow:hidden}
.ctrl-header{display:flex;align-items:center;gap:8px;padding:9px 12px;
  cursor:pointer;border-bottom:0.5px solid var(--brd1);
  background:var(--bg2)}
.ctrl-badge{font-size:10px;font-weight:500;padding:2px 8px;border-radius:8px;
  background:var(--bg-info);color:var(--txt-info)}
.ctrl-name{font-size:12px;font-weight:500;flex:1}
.aspect-note{font-size:10px;color:var(--txt-warn)}

/* endpoint rows */
.ep-row{border-bottom:0.5px solid var(--brd1);cursor:pointer;transition:background .1s}
.ep-row:last-child{border-bottom:none}
.ep-row:hover{background:var(--bg2)}
.ep-header{display:flex;align-items:center;gap:7px;padding:8px 12px}
.http-badge{font-size:9px;font-weight:500;padding:2px 6px;border-radius:3px;
  min-width:42px;text-align:center}
.GET   {background:#eaf3de;color:#3b6d11}
.POST  {background:#e6f1fb;color:#185fa5}
.PUT   {background:#faeeda;color:#854f0b}
.DELETE{background:#fcebeb;color:#a32d2d}
.PATCH {background:#eeedfe;color:#534ab7}
.REQUEST,.QUERY,.MUTATION,.FIELD{background:var(--bg3);color:var(--txt2)}
.ep-name{font-size:12px;flex:1;color:var(--txt1)}
.ep-tags{display:flex;gap:4px}
.tag{font-size:9px;padding:1px 5px;border-radius:6px;
  border:0.5px solid var(--brd2);color:var(--txt2)}
.tag-upload{border-color:var(--brd-warn);color:var(--txt-warn)}
.tag-valid{border-color:var(--brd-success);color:var(--txt-success)}

/* flow detail panel */
.flow-panel{display:none;padding:12px;background:var(--bg2);
  border-top:0.5px solid var(--brd1)}
.flow-panel.open{display:block}

/* node chain diagram */
.node-chain{display:flex;align-items:center;flex-wrap:wrap;gap:4px;margin-bottom:10px}
.fnode{display:inline-flex;align-items:center;justify-content:center;
  padding:5px 10px;border-radius:7px;font-size:11px;font-weight:500;
  white-space:nowrap;border:0.5px solid transparent;max-width:160px;
  overflow:hidden;text-overflow:ellipsis}
.n-client    {background:#f1efe8;color:#444441;border-color:#b4b2a9}
.n-filter    {background:#eeedfe;color:#3c3489;border-color:#afa9ec}
.n-controller{background:#e6f1fb;color:#0c447c;border-color:#85b7eb}
.n-service   {background:#eaf3de;color:#27500a;border-color:#97c459}
.n-repository{background:#e1f5ee;color:#085041;border-color:#5dcaa5}
.n-db        {background:#f1efe8;color:#444441;border-color:#b4b2a9}
.n-async     {background:#faeeda;color:#633806;border-color:#ef9f27}
.n-event     {background:#fbeaf0;color:#72243e;border-color:#ed93b1}
.n-queue     {background:#faece7;color:#712b13;border-color:#f0997b}
.n-external  {background:#f1efe8;color:#5f5e5a;border-color:#b4b2a9}
.n-aspect    {background:#fcebeb;color:#791f1f;border-color:#f09595}
.n-exception {background:#fcebeb;color:#791f1f;border-color:#f09595}
.n-cache     {background:#e6f1fb;color:#0c447c;border-color:#85b7eb}

@media(prefers-color-scheme:dark){
  .n-client    {background:#2c2c2a;color:#d3d1c7;border-color:#5f5e5a}
  .n-filter    {background:#26215c;color:#cecbf6;border-color:#534ab7}
  .n-controller{background:#042c53;color:#b5d4f4;border-color:#185fa5}
  .n-service   {background:#173404;color:#c0dd97;border-color:#3b6d11}
  .n-repository{background:#04342c;color:#9fe1cb;border-color:#0f6e56}
  .n-db        {background:#2c2c2a;color:#d3d1c7;border-color:#5f5e5a}
  .n-async     {background:#412402;color:#fac775;border-color:#854f0b}
  .n-event     {background:#4b1528;color:#f4c0d1;border-color:#993556}
  .n-queue     {background:#4a1b0c;color:#f5c4b3;border-color:#993c1d}
  .n-external  {background:#2c2c2a;color:#b4b2a9;border-color:#5f5e5a}
  .n-aspect    {background:#501313;color:#f7c1c1;border-color:#a32d2d}
  .n-exception {background:#501313;color:#f7c1c1;border-color:#a32d2d}
  .n-cache     {background:#042c53;color:#b5d4f4;border-color:#185fa5}
}

.farrow{display:flex;align-items:center;gap:1px;color:var(--txt3);flex-shrink:0}
.farrow-line{width:16px;height:0.5px;background:var(--brd2)}
.farrow-head{font-size:9px}
.farrow-label{font-size:9px;color:var(--txt3);white-space:nowrap}

/* badges row */
.badge-row{display:flex;gap:5px;flex-wrap:wrap;margin-top:6px}
.badge{font-size:10px;padding:2px 8px;border-radius:10px;
  border:0.5px solid var(--brd1);color:var(--txt2)}
.tx-b    {border-color:#97c459;color:#27500a;background:#eaf3de}
.async-b {border-color:#ef9f27;color:#633806;background:#faeeda}
.event-b {border-color:#ed93b1;color:#72243e;background:#fbeaf0}
.valid-b {border-color:#85b7eb;color:#0c447c;background:#e6f1fb}
.aspect-b{border-color:#f09595;color:#791f1f;background:#fcebeb}

/* simple cards (jobs, events, exceptions) */
.simple-card{margin:5px 0;border-radius:var(--r-md);
  border:0.5px solid var(--brd1);background:var(--bg1);padding:10px 12px}
.card-title{font-size:12px;font-weight:500;margin-bottom:8px;color:var(--txt1)}
.listener-row,.handler-row{display:flex;align-items:center;gap:7px;
  padding:3px 0;font-size:11px;border-bottom:0.5px solid var(--brd1)}
.listener-row:last-child,.handler-row:last-child{border-bottom:none}
.pill{font-size:9px;font-weight:500;padding:2px 7px;border-radius:6px;white-space:nowrap}
.pill-listener{background:#e1f5ee;color:#085041;border:0.5px solid #5dcaa5}
.pill-handler {background:#fcebeb;color:#791f1f;border:0.5px solid #f09595}
.pill-sched   {background:#faeeda;color:#633806;border:0.5px solid #ef9f27}
.event-type{font-size:12px;font-weight:500;margin-bottom:6px;color:var(--txt-info)}

/* legend */
.legend{display:flex;gap:8px;flex-wrap:wrap;margin-bottom:12px;
  padding:7px 10px;border-radius:var(--r-md);
  border:0.5px solid var(--brd1);background:var(--bg2)}
.leg{display:flex;align-items:center;gap:4px;font-size:10px;color:var(--txt2)}
.leg-dot{width:10px;height:10px;border-radius:3px;flex-shrink:0}

.empty{color:var(--txt3);font-size:11px;font-style:italic;padding:8px 0}
</style>
</head>
<body>

<div id="placeholder" class="placeholder">
  <svg width="48" height="48" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1">
    <rect x="2" y="3" width="6" height="4" rx="1"/>
    <rect x="9" y="3" width="6" height="4" rx="1"/>
    <rect x="16" y="3" width="6" height="4" rx="1"/>
    <line x1="5" y1="7" x2="5" y2="11"/>
    <line x1="12" y1="7" x2="12" y2="9"/>
    <line x1="19" y1="7" x2="19" y2="11"/>
    <line x1="5" y1="11" x2="19" y2="11"/>
    <line x1="12" y1="9" x2="12" y2="11"/>
    <rect x="2" y="11" width="6" height="4" rx="1"/>
    <rect x="9" y="11" width="6" height="4" rx="1"/>
    <rect x="16" y="11" width="6" height="4" rx="1"/>
  </svg>
  <div>Click <strong>Analyze Flow</strong> to visualize your Spring API</div>
  <div style="font-size:11px">Detects controllers, services, repositories, events, async flows and more</div>
</div>

<div id="flow-ui" style="display:none">
  <div class="legend" id="legend">
    <span class="leg"><span class="leg-dot" style="background:#d3d1c7;border:0.5px solid #b4b2a9"></span>Client/DB</span>
    <span class="leg"><span class="leg-dot" style="background:#cecbf6;border:0.5px solid #afa9ec"></span>Filter</span>
    <span class="leg"><span class="leg-dot" style="background:#b5d4f4;border:0.5px solid #85b7eb"></span>Controller</span>
    <span class="leg"><span class="leg-dot" style="background:#c0dd97;border:0.5px solid #97c459"></span>Service</span>
    <span class="leg"><span class="leg-dot" style="background:#9fe1cb;border:0.5px solid #5dcaa5"></span>Repository</span>
    <span class="leg"><span class="leg-dot" style="background:#fac775;border:0.5px solid #ef9f27"></span>Async</span>
    <span class="leg"><span class="leg-dot" style="background:#f4c0d1;border:0.5px solid #ed93b1"></span>Event</span>
    <span class="leg"><span class="leg-dot" style="background:#f7c1c1;border:0.5px solid #f09595"></span>Error</span>
  </div>

  <div class="toolbar" id="toolbar"></div>
  <div id="sec-global" class="global-bar" style="display:none"></div>

  <div class="section" id="sec-rest" style="display:none">
    <div class="section-header" onclick="toggleSection('body-rest',this)">
      <span class="section-icon">⇄</span>
      <span class="section-title">REST API flows</span>
      <span class="section-count" id="count-rest">0</span>
      <span class="chevron open">›</span>
    </div>
    <div class="section-body open" id="body-rest"></div>
  </div>

  <div class="section" id="sec-graphql" style="display:none">
    <div class="section-header" onclick="toggleSection('body-graphql',this)">
      <span class="section-icon">◈</span>
      <span class="section-title">GraphQL flows</span>
      <span class="section-count" id="count-graphql">0</span>
      <span class="chevron open">›</span>
    </div>
    <div class="section-body open" id="body-graphql"></div>
  </div>

  <div class="section" id="sec-jobs" style="display:none">
    <div class="section-header" onclick="toggleSection('body-jobs',this)">
      <span class="section-icon">⏱</span>
      <span class="section-title">Scheduled jobs</span>
      <span class="section-count" id="count-jobs">0</span>
      <span class="chevron open">›</span>
    </div>
    <div class="section-body open" id="body-jobs"></div>
  </div>

  <div class="section" id="sec-events" style="display:none">
    <div class="section-header" onclick="toggleSection('body-events',this)">
      <span class="section-icon">⚡</span>
      <span class="section-title">Event listeners</span>
      <span class="section-count" id="count-events">0</span>
      <span class="chevron open">›</span>
    </div>
    <div class="section-body open" id="body-events"></div>
  </div>

  <div class="section" id="sec-exceptions" style="display:none">
    <div class="section-header" onclick="toggleSection('body-exceptions',this)">
      <span class="section-icon">⚠</span>
      <span class="section-title">Exception handlers</span>
      <span class="section-count" id="count-exceptions">0</span>
      <span class="chevron open">›</span>
    </div>
    <div class="section-body open" id="body-exceptions"></div>
  </div>
</div>

<script>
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
  return `<span class="fnode n-${n.type}" title="${n.label||''}">${n.label||n.type}</span>`;
}

function renderChain(visualNodes, badges) {
  if (!visualNodes || visualNodes.length === 0)
    return '<div class="empty">No flow detected</div>';
  const chain = visualNodes.map(nodeHtml).join('');
  const badgeHtml = (badges||[]).length > 0
    ? `<div class="badge-row">${badges.map(b=>`<span class="badge ${b.cls}">${b.label}</span>`).join('')}</div>`
    : '';
  return `<div class="node-chain">${chain}</div>${badgeHtml}`;
}

function renderController(ctrl) {
  const aspectNote = ctrl.aspectCount > 0
    ? `<span class="aspect-note">${ctrl.aspectCount} aspect(s)</span>` : '';
  const eps = (ctrl.endpoints||[]).map(ep => {
    const tags = [
      ep.fileUpload ? '<span class="tag tag-upload">📂 upload</span>' : '',
      ep.validated  ? '<span class="tag tag-valid">✓ @Valid</span>'   : '',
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
  const fields = (r.fields||[]).map(f =>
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
  const all = ['sec-global','sec-rest','sec-graphql','sec-jobs','sec-events','sec-exceptions'];
  const map = {
    all: all,
    rest:       ['sec-global','sec-rest'],
    graphql:    ['sec-global','sec-graphql'],
    jobs:       ['sec-jobs'],
    events:     ['sec-events'],
    exceptions: ['sec-exceptions'],
  };
  const show = map[key] || all;
  all.forEach(id => setVisible(id, show.includes(id)));
  document.querySelectorAll('.filter-btn').forEach(b =>
    b.classList.toggle('active', b.dataset.key === key));
}

window.loadFlowData = function(jsonStr) {
  const data = JSON.parse(jsonStr);

  document.getElementById('placeholder').style.display = 'none';
  document.getElementById('flow-ui').style.display = '';

  // Toolbar
  const keys   = ['all','rest','graphql','jobs','events','exceptions'];
  const labels  = ['All','REST API','GraphQL','Scheduled','Events','Exceptions'];
  document.getElementById('toolbar').innerHTML = keys.map((k,i) =>
    `<button class="filter-btn${k==='all'?' active':''}" data-key="${k}"
       onclick="filterSection('${k}')">${labels[i]}</button>`
  ).join('');

  // Globals
  const globals = data.globals || [];
  const globalBar = document.getElementById('sec-global');
  if (globals.length > 0) {
    globalBar.style.display = '';
    globalBar.innerHTML = '<span class="global-label">Global</span>' +
      globals.map(g =>
        `<span class="global-chip">${g.type==='Filter'?'🛡':'⚙'} ${g.name}</span>`
      ).join('');
  }

  // REST
  const controllers = data.controllers || [];
  if (controllers.length > 0) {
    setVisible('sec-rest', true);
    document.getElementById('count-rest').textContent =
      controllers.length + ' controller' + (controllers.length!==1?'s':'');
    document.getElementById('body-rest').innerHTML =
      controllers.map(renderController).join('');
  }

  // GraphQL
  const resolvers = data.graphqlResolvers || [];
  if (resolvers.length > 0) {
    setVisible('sec-graphql', true);
    document.getElementById('count-graphql').textContent =
      resolvers.length + ' resolver' + (resolvers.length!==1?'s':'');
    document.getElementById('body-graphql').innerHTML =
      resolvers.map(renderResolver).join('');
  }

  // Jobs
  const jobs = data.scheduledJobs || [];
  if (jobs.length > 0) {
    setVisible('sec-jobs', true);
    document.getElementById('count-jobs').textContent =
      jobs.length + ' job' + (jobs.length!==1?'s':'');
    document.getElementById('body-jobs').innerHTML =
      jobs.map(renderJob).join('');
  }

  // Events
  const events = data.eventListeners || {};
  const eventCount = Object.keys(events).length;
  if (eventCount > 0) {
    setVisible('sec-events', true);
    document.getElementById('count-events').textContent =
      eventCount + ' event' + (eventCount!==1?'s':'');
    document.getElementById('body-events').innerHTML =
      Object.entries(events).map(([t,l]) => renderEvent(t,l)).join('');
  }

  // Exceptions
  const handlers = data.exceptionHandlers || [];
  if (handlers.length > 0) {
    setVisible('sec-exceptions', true);
    document.getElementById('count-exceptions').textContent =
      handlers.length + ' handler' + (handlers.length!==1?'s':'');
    document.getElementById('body-exceptions').innerHTML =
      renderHandlers(handlers);
  }
};
</script>
</body>
</html>
""";
        }
    }
}