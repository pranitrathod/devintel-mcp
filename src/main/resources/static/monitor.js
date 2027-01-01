let logSnapshot = null;
const failureFilter = select('#failuresOnly');
const downloadLog = select('#downloadLog');

function sourceLabel(source, synthetic) {
  if (!source) return 'Source location unavailable';
  const file = (source.file || 'Unknown file') + (source.line > 0 ? ':' + source.line : '');
  return (synthetic ? 'Source' : 'Local probe') + ' · ' + file + ' · ' + source.method + '()';
}

function showFailureLine(parent, source, synthetic) {
  const line = add(parent, 'div', null, 'failureLine');
  add(line, 'span', sourceLabel(source, synthetic));
  if (source?.code) add(line, 'code', source.code);
}

function visibleEvents() {
  return (logSnapshot?.history || []).filter((e) => !failureFilter.checked || e.level === 'ERROR');
}

function renderLog() {
  const events = select('#events');
  const rows = visibleEvents();
  events.replaceChildren();
  downloadLog.disabled = !rows.length;
  failureFilter.disabled = !logSnapshot;
  select('#eventCount').textContent = logSnapshot
    ? rows.length + ' of ' + logSnapshot.history.length + ' retained events'
    : '';
  if (!logSnapshot) return;
  if (!rows.length) add(events, 'p', 'No matching events in the retained history.');
  for (const event of rows) {
    const row = add(events, 'div');
    const stamp = add(row, 'time', new Date(event.time).toLocaleString());
    stamp.dateTime = stamp.title = event.time;
    add(row, 'b', event.level, event.level === 'ERROR' ? 'failed' : 'passed');
    const info = add(row, 'div', null, 'eventInfo');
    add(info, 'strong', event.service);
    add(info, 'code', event.message);
    if (event.level === 'ERROR') {
      showFailureLine(info, event.source, logSnapshot.demo);
      const details = add(info, 'details');
      add(
        details,
        'summary',
        logSnapshot.demo ? 'Root cause and suggested fix' : 'Observation and next step',
      );
      add(details, 'p', event.cause);
      add(details, 'p', event.fix);
    }
  }
}
failureFilter.onchange = renderLog;

// Export the displayed snapshot. A background poll must not change the selected rows mid-download.
downloadLog.onclick = () => {
  const rows = visibleEvents();
  if (!logSnapshot || !rows.length) return;
  const synthetic = logSnapshot.demo;
  const lines = [
    'DevIntel | ' + (synthetic ? 'Synthetic transactions' : 'HTTP health checks'),
    'Checked through ' + logSnapshot.checkedAt + ' | UTC | newest first | ' + rows.length + ' events',
    failureFilter.checked ? 'Failures only' : 'All retained state changes',
  ];
  if (!synthetic)
    lines.push(
      'Code locations identify the DevIntel probe. Remote source and stack traces are unavailable.',
    );
  for (const event of rows) {
    lines.push('', event.time + ' ' + event.level + ' ' + event.service + ' | ' + event.message);
    if (event.level === 'ERROR') {
      lines.push(sourceLabel(event.source, synthetic));
      if (event.source?.code) lines.push('  ' + event.source.code);
      lines.push(
        (synthetic ? 'Root cause: ' : 'Observation: ') + event.cause,
        (synthetic ? 'Suggested fix: ' : 'Next step: ') + event.fix,
      );
    }
  }
  const blob = new Blob([lines.join('\r\n') + '\r\n'], { type: 'text/plain;charset=utf-8' });
  const link = document.createElement('a');
  link.href = URL.createObjectURL(blob);
  link.download =
    'devintel-' +
    (failureFilter.checked ? 'failures' : 'events') +
    '-' +
    new Date().toISOString().replace(/[:.]/g, '-') +
    '.log';
  document.body.append(link);
  link.click();
  link.remove();
  setTimeout(() => URL.revokeObjectURL(link.href), 30000);
};

function serviceSummary(snapshot) {
  const panel = select('#serviceRows');
  panel.replaceChildren();
  const label = select('#monitorLabel');
  const summary = select('#checkSummary');
  const failures = snapshot?.checks.filter((check) => !check.up).length;
  const liveFailure = Boolean(failures && !snapshot.demo);
  select('#failureShortcut').hidden = !liveFailure;
  summary.classList.toggle('alert', liveFailure);
  select('#monitorLink').textContent = snapshot?.demo ? 'Explore sample incidents' : 'View incident log';
  if (snapshot?.demo) {
    summary.textContent = 'No endpoints';
    label.textContent = 'No health endpoints configured';
    add(
      panel,
      'p',
      'Importing code does not start a service. To monitor a running app, set MONITOR_ENDPOINTS before starting DevIntel.',
    );
    return;
  }
  if (!snapshot) {
    summary.textContent = 'Checks unavailable';
    label.textContent = 'Service checks unavailable';
    return;
  }
  summary.textContent = 'HTTP · ' + (failures ? failures + ' failed' : 'All passed');
  const time = new Date(snapshot.checkedAt).toLocaleTimeString();
  label.textContent = 'Shared HTTP checks · ' + time;
  for (const check of snapshot.checks) {
    const row = add(panel, 'div', null, check.up ? 'ok' : 'failed');
    add(row, 'b', check.service);
    add(row, 'span', check.up ? 'Passed' : 'Failed');
    add(row, 'small', check.observation);
  }
}
function renderMonitor(snapshot) {
  serviceSummary(snapshot);
  const synthetic = snapshot.demo === true;
  select('.monitorMode').textContent =
    (synthetic ? 'Synthetic transactions' : 'HTTP health checks') + ' · 15 s between rounds';
  select('#incidents>p').textContent = synthetic
    ? 'These sample incidents run inside DevIntel and are shared across accounts. They do not measure your imported project.'
    : 'These endpoints are configured at startup and shared across accounts. Each must return HTTP 2xx. A failed request alone cannot establish the internal cause.';
  select('#recover').hidden = !synthetic || !snapshot.faults;
  select('#reproduce').hidden = !synthetic || snapshot.faults;
  select('#investigate').disabled = false;
  select('#analysisHeading').textContent = synthetic
    ? 'Failure analysis'
    : 'Observations and next steps';
  const checks = select('#checks');
  const findings = select('#findings');
  const time = (value) =>
    new Date(value).toLocaleString(undefined, {
      month: 'short',
      day: 'numeric',
      hour: '2-digit',
      minute: '2-digit',
      second: '2-digit',
    });
  const failed = snapshot.checks.filter((check) => !check.up);
  select('#checkTime').textContent =
    failed.length +
    ' failed · ' +
    (snapshot.checks.length - failed.length) +
    ' passed · Checked ' +
    time(snapshot.checkedAt);
  checks.replaceChildren();
  findings.replaceChildren();
  for (const check of snapshot.checks) {
    const card = add(checks, 'div', null, check.up ? 'passed' : 'failed');
    add(card, 'small', check.up ? '●  PASSED' : '●  FAILED');
    add(card, 'strong', check.service);
    add(card, 'code', check.observation);
    if (!check.up) {
      const report = add(findings, 'div');
      add(report, 'b', check.service);
      showFailureLine(report, check.source, synthetic);
      add(report, 'p', check.cause);
      add(report, 'small', synthetic ? 'Suggested fix' : 'Next step');
      add(report, 'p', check.fix);
    }
  }
  if (!failed.length) add(findings, 'p', 'All checks passed. Earlier failures remain in the log.');
  const changed =
    logSnapshot?.demo !== snapshot.demo ||
    JSON.stringify(logSnapshot?.history) !== JSON.stringify(snapshot.history);
  logSnapshot = snapshot;
  if (changed) renderLog();
}
let refreshing = false;
async function refreshMonitor(action = '') {
  if (refreshing) return;
  refreshing = true;
  const buttons = [select('#recover'), select('#reproduce')];
  buttons.forEach((button) => (button.disabled = true));
  try {
    const snapshot = await request('incidents' + action, null, action ? 'POST' : 'GET');
    renderMonitor(snapshot);
  } catch (error) {
    select('.monitorMode').textContent = 'Monitoring unavailable';
    select('#incidents>p').textContent = '';
    select('#recover').hidden = select('#reproduce').hidden = true;
    select('#investigate').disabled = true;
    select('#checkTime').textContent = 'Status unavailable. ' + error.message;
    serviceSummary(null);
    logSnapshot = null;
    renderLog();
    for (const id of ['#checks', '#findings']) select(id).replaceChildren();
  } finally {
    buttons.forEach((button) => (button.disabled = false));
    refreshing = false;
  }
}
select('#recover').onclick = () => refreshMonitor('/recover');
select('#reproduce').onclick = () => refreshMonitor('/reproduce');
select('#investigate').onclick = () =>
  fillPrompt('Which services failed? Show the RCA and recommended fixes.');
refreshMonitor();
setInterval(() => {
  if (
    !document.hidden &&
    sessionIsActive() &&
    (!select('#incidents').hidden || (!ask.hidden && !logSnapshot?.demo))
  )
    refreshMonitor();
}, 15000);
