/* Interactions for the KinetiQ dashboard mockups: filters, search, buttons and theme. */
(function () {
  'use strict';

  var $ = function (sel, root) { return (root || document).querySelector(sel); };
  var $$ = function (sel, root) { return Array.prototype.slice.call((root || document).querySelectorAll(sel)); };
  var norm = function (s) { return (s || '').toLowerCase().replace(/\s+/g, ' ').trim(); };
  var params = new URLSearchParams(location.search);

  function store(key, value) {
    try {
      if (value === undefined) return localStorage.getItem(key);
      localStorage.setItem(key, value);
    } catch (e) { return null; }
  }

  /* ---------- Toast ---------- */
  /* a11y: the live region exists before the first message (4.1.3), and messages stay 6 s, pausing on hover/focus (2.2.1). */
  var toastEl, toastTimer, toastHold = false;
  function ensureToast() {
    if (toastEl) return;
    toastEl = document.createElement('div');
    toastEl.className = 'kq-toast';
    toastEl.setAttribute('role', 'status');
    toastEl.setAttribute('aria-live', 'polite');
    toastEl.addEventListener('mouseenter', function () { toastHold = true; clearTimeout(toastTimer); });
    toastEl.addEventListener('mouseleave', function () { toastHold = false; hideLater(); });
    document.body.appendChild(toastEl);
  }
  function hideLater() { clearTimeout(toastTimer); toastTimer = setTimeout(function () { if (!toastHold) toastEl.classList.remove('is-visible'); }, 6000); }
  if (document.body) ensureToast(); else document.addEventListener('DOMContentLoaded', ensureToast);
  function toast(msg) {
    ensureToast();
    toastEl.textContent = msg;
    toastEl.classList.add('is-visible');
    hideLater();
  }

  /* ---------- Pill toggle groups ---------- */
  var PILL_ON = { borderColor: '#101828', background: '#101828', color: '#FFFFFF' };
  var PILL_OFF = { borderColor: '#D0D5DD', background: '#FFFFFF', color: '#101828' };
  function paintPill(btn, on, styles) {
    var s = styles ? (on ? styles.on : styles.off) : (on ? PILL_ON : PILL_OFF);
    btn.setAttribute('aria-pressed', on ? 'true' : 'false');
    if (s.borderColor) btn.style.borderColor = s.borderColor;
    btn.style.background = s.background;
    btn.style.color = s.color;
  }
  function exclusiveGroup(buttons, onChange, styles) {
    buttons.forEach(function (btn, i) {
      btn.addEventListener('click', function () {
        buttons.forEach(function (b) { paintPill(b, b === btn, styles); });
        onChange(i, btn);
      });
    });
  }

  function emptyRow(tbody, cols, text) {
    var tr = document.createElement('tr');
    tr.hidden = true;
    tr.setAttribute('data-empty', '');
    tr.innerHTML = '<td colspan="' + cols + '" style="padding: 28px 12px; text-align: center; color: #667085">' + text + '</td>';
    tbody.appendChild(tr);
    return tr;
  }

  function todayLabel() {
    return new Date().toLocaleDateString('en-GB', { day: '2-digit', month: 'short', year: 'numeric' });
  }

  /* ---------- Theme ---------- */
  function applyTheme(theme) {
    document.documentElement.setAttribute('data-theme', theme);
    var btn = $('button[aria-label^="Switch to"]');
    if (btn) btn.setAttribute('aria-label', theme === 'dark' ? 'Switch to light theme' : 'Switch to dark theme');
  }
  applyTheme(store('kq-theme') || 'light');
  var themeBtn = $('button[aria-label^="Switch to"]');
  if (themeBtn) {
    themeBtn.addEventListener('click', function () {
      var next = document.documentElement.getAttribute('data-theme') === 'dark' ? 'light' : 'dark';
      applyTheme(next);
      store('kq-theme', next);
    });
  }

  /* Placeholder links (href="#") should not jump to the top of the page. */
  document.addEventListener('click', function (e) {
    var a = e.target.closest('a[href="#"]');
    if (a && !a.hasAttribute('data-handled')) {
      e.preventDefault();
      toast('"' + a.textContent.trim() + '" is not part of this mockup yet');
    }
  });

  /* Maintenance technician data (tech-*.html), defined before the page init below runs. */
  var ME = 'Tiago Ferreira';
  var TECH_SEV = { CRITICAL: ['#FEF3F2', '#B42318'], WARNING: ['#FFFBEB', '#B45309'], INFO: ['#F0F3F8', '#344054'] };
  var TONE = { bad: '#B42318', warn: '#B45309', ok: '#15803D' };
  var TONE_ICON = { bad: '⚠ ', warn: '⚠ ', ok: '✓ ' };
  var TECH_ORDERS = {
    'T-0193': { sev: 'CRITICAL', title: 'Battery draining 3× faster than model average', bike: 'MB-2026-042', serial: 'FR-24-C-0042 · IMEI 35 209 611 470 118', model: 'City rev. C', zone: 'Library Hub', odo: '2 418 km', service: '21 Jul 2026',
      source: 'ML anomaly', detected: 'Anomaly detection (ML)', rule: 'Battery health model v3 · score 0.94', opened: 'Today 14:02 · 2 min ago', time: '14:02', metric: 'Battery drain −33% in 30 min · model average −11%', tech: '', chart: true },
    'T-0187': { sev: 'CRITICAL', title: 'Motor controller fault', bike: 'MB-2026-061', serial: 'FR-23-B-0061 · IMEI 35 209 611 482 731', model: 'City rev. B', zone: 'Sports Hall', odo: '6 954 km', service: '15 Oct 2026',
      source: 'ML anomaly', detected: 'Anomaly detection (ML)', rule: 'Drive-train model v2 · score 0.88', opened: '29 Oct 2026 09:40 · 5 d ago', time: '29 Oct', metric: 'Error E-214 (overcurrent) six times in 24 h', tech: ME, waiting: true,
      tiles: [['Battery', '0%', 'Disconnected for safety', ''], ['Controller temperature', '31 °C', 'Normal', 'ok'], ['Error E-214', '6×', 'In the last 24 h before shutdown', 'bad'], ['Motor current', '—', 'Controller switched off', '']] },
    'T-0192': { sev: 'WARNING', title: 'Left the authorized perimeter', bike: 'MB-2026-088', serial: 'FR-25-C-0088 · IMEI 35 209 611 455 902', model: 'City rev. C', zone: 'North Campus', odo: '1 610 km', service: '09 Sep 2026',
      source: 'Rule · geofence', detected: 'Geofence rule', rule: 'North Campus perimeter · 0 m tolerance', opened: 'Today 13:55 · 9 min ago', time: '13:55', metric: '140 m outside North Campus · no rider in session', tech: '',
      tiles: [['Outside perimeter', '140 m', 'For 9 min', 'warn'], ['Speed', '0 km/h', 'Not moving', ''], ['Battery', '57%', 'Normal', 'ok'], ['Lock', 'Locked', 'Since 13:41', 'ok']] },
    'T-0191': { sev: 'WARNING', title: 'Battery at 12%', bike: 'MB-2026-017', serial: 'FR-25-C-0017 · IMEI 35 209 611 431 664', model: 'City rev. C', zone: 'Station Hub', odo: '1 980 km', service: '02 Sep 2026',
      source: 'Rule · threshold', detected: 'Threshold rule', rule: 'Battery below 15%', opened: 'Today 13:58 · 6 min ago', time: '13:58', metric: 'Battery 12% · threshold 15% · not charging', tech: '',
      tiles: [['Battery', '12%', 'Below 15% threshold', 'bad'], ['Charging', 'No', 'Dock not detected', 'warn'], ['Pack voltage', '31.2 V', 'Cell spread 0.04 V', ''], ['Last trip', '38 min ago', '4.2 km', '']] },
    'T-0189': { sev: 'WARNING', title: 'Brake pad wear above average', bike: 'MB-2026-055', serial: 'FR-24-A-0055 · IMEI 35 209 611 498 017', model: 'Cargo rev. A', zone: 'Station Hub', odo: '3 702 km', service: '18 Oct 2026',
      source: 'ML anomaly', detected: 'Anomaly detection (ML)', rule: 'Brake wear model v1 · score 0.81', opened: '01 Nov 2026 11:20 · 2 d ago', time: '01 Nov', metric: 'Pad wear 78% at 3 702 km · model average 52%', tech: 'Inês Rocha',
      tiles: [['Front pad wear', '78%', 'Model average 52%', 'bad'], ['Rear pad wear', '61%', 'Model average 49%', 'warn'], ['Braking distance', '6.8 m', 'At 20 km/h · limit 6 m', 'warn'], ['Brake sensor', 'OK', 'Within range', 'ok']] },
    'T-0186': { sev: 'WARNING', title: 'Low tyre pressure', bike: 'MB-2026-031', serial: 'FR-25-C-0031 · IMEI 35 209 611 440 285', model: 'City rev. C', zone: 'Library Hub', odo: '2 870 km', service: '30 Aug 2026',
      source: 'Rule · threshold', detected: 'Threshold rule', rule: 'Tyre pressure below 3.0 bar', opened: '02 Nov 2026 16:05 · 1 d ago', time: '02 Nov', metric: 'Rear tyre 2.1 bar · minimum 3.0 bar', tech: ME,
      tiles: [['Rear tyre', '2.1 bar', 'Minimum 3.0 bar', 'bad'], ['Front tyre', '3.4 bar', 'Normal', 'ok'], ['Battery', '74%', 'Normal', 'ok'], ['Speed', '0 km/h', 'Parked at hub', '']] },
    'T-0190': { sev: 'INFO', title: 'Rear brake squeaks when braking', bike: 'MB-2026-103', serial: 'FR-26-C-0103 · IMEI 35 209 611 507 330', model: 'City rev. C', zone: 'Sports Hall', odo: '640 km', service: '—',
      source: 'Rider report', detected: 'Rider report (app)', rule: 'Reported at the end of a trip', opened: 'Today 13:04 · 1 h ago', time: '13:04', metric: 'Rider: “Rear brake squeaks loudly going downhill”', tech: '',
      tiles: [['Brake sensor', 'OK', 'Within range', 'ok'], ['Battery', '66%', 'Normal', 'ok'], ['Last trip', '1 h ago', '3.1 km', ''], ['Reports', '1', 'First report for this bike', '']] }
  };
  var TECH_BIKES = {
    'MB-2026-042': {
      serial: 'FR-24-C-0042', state: 'In maintenance', meta: 'Serial FR-24-C-0042 · City rev. C · Library Hub · in service since 12 Feb 2026', wo: 'T-0193'
    },
    'MB-2026-061': {
      serial: 'FR-23-B-0061', state: 'In maintenance', meta: 'Serial FR-23-B-0061 · City rev. B · Sports Hall · in service since 04 Sep 2024', wo: 'T-0187',
      kpis: [['Total distance', '6 954 km', 'fleet average 2 650 km', 'bad'], ['Operating hours', '1 140 h', 'motor running', ''], ['Battery charge cycles', '612', '3rd pack · rated 800', 'warn'], ['Error codes', '5', '1 active', 'bad'], ['Past repairs', '4', 'last on 15 Oct 2026', '']],
      wearLegend: 'MB-2026-061 · 74%', wearNote: '⚠ Third battery pack; capacity below 80% after 612 cycles',
      errors: [['E-214', 'Motor controller overcurrent', '6', '29 Oct 2026', true], ['E-107', 'Cell voltage imbalance', '3', '02 Jun 2026', false], ['E-031', 'Brake sensor out of range', '2', '11 Jan 2026', false], ['W-012', 'GPS fix lost for over 5 min', '11', '20 Oct 2026', false], ['W-020', 'Firmware update failed', '1', '11 Jan 2026', false]],
      repairs: [['15 Oct 2026', 'T-0178', 'Controller connector reseated', '—', 'Tiago Ferreira', 'Available'], ['02 Jun 2026', 'T-0098', 'Battery pack replaced (2nd time)', 'Battery pack BP-48V-14Ah', 'Inês Rocha', 'Available'], ['11 Jan 2026', 'T-0031', 'Brake pads replaced · firmware 2.4.1', 'Brake pads BP-4', 'Tiago Ferreira', 'Available'], ['19 Jul 2025', 'T-0007', 'Battery pack replaced', 'Battery pack BP-48V-14Ah', 'Inês Rocha', 'Available']]
    }
  };

  /* Rider app data (rider-*.html). Range assumes 0.62 km per % at Eco assist; CO₂ uses 0.12 kg per km; a tree absorbs about 21 kg a year. */
  var RIDER_BIKES = {
    'MB-2026-074': { state: 'Available', model: 'City rev. C', hub: 'Library Hub', battery: 92 },
    'MB-2026-017': { state: 'Available', model: 'City rev. C', hub: 'Station Hub', battery: 12 },
    'MB-2026-023': { state: 'In use', model: 'City rev. C', hub: 'North Campus' },
    'MB-2026-088': { state: 'In use', model: 'City rev. C', hub: 'North Campus' },
    'MB-2026-061': { state: 'In maintenance', model: 'City rev. B', hub: 'Sports Hall' },
    'MB-2026-055': { state: 'In maintenance', model: 'Cargo rev. A', hub: 'Station Hub' },
    'MB-2026-004': { state: 'Retired', model: 'City rev. A', hub: '—' }
  };
  var RIDER_PERIODS = [
    { co2: '14.2', label: 'saved this month', delta: '▲ 3.1 kg vs. October', trees: 0.7, km: '118 km', trips: '23' },
    { co2: '86.4', label: 'saved in 2026', delta: '▲ 18.0 kg vs. 2025', trees: 4.1, km: '720 km', trips: '141' },
    { co2: '112.8', label: 'saved since you joined', delta: 'Riding with KinetiQ since March 2025', trees: 5.4, km: '940 km', trips: '186' }
  ];

  var page = (location.pathname.split('/').pop() || 'index.html').replace('.html', '') || 'index';
  var init = {
    index: initOverview,
    bikes: initBikes,
    'live-map': initLiveMap,
    maintenance: initMaintenance,
    reports: initReports,
    'users-modules': initUsers,
    'tech-work-orders': initTechOrders,
    'tech-work-order': initTechOrder,
    'tech-bike-history': initTechHistory,
    'tech-intervention': initTechIntervention,
    'rider-pair': initRiderPair,
    'rider-ride': initRiderRide,
    'rider-impact': initRiderImpact
  }[page];
  if (/^tech-/.test(page)) initLive();
  if (init) init();

  /* =====================================================================
     Overview
     ===================================================================== */
  function initOverview() {
    var zone = $('#zone'), shift = $('#shift');
    var zoneRows = $$('table tbody tr');
    var alertsWrap = $('section h2 + a[href="maintenance.html"]');
    alertsWrap = alertsWrap && alertsWrap.parentElement.nextElementSibling;
    var alerts = alertsWrap ? $$(':scope > div', alertsWrap) : [];
    var noAlerts = document.createElement('p');
    noAlerts.hidden = true;
    noAlerts.style.cssText = 'margin: 0; padding: 12px 0; color: #667085';
    noAlerts.textContent = 'No open alerts in this zone.';
    if (alertsWrap) alertsWrap.appendChild(noAlerts);

    zone.addEventListener('change', function () {
      var z = zone.selectedIndex === 0 ? '' : zone.value;
      zoneRows.forEach(function (tr) { tr.hidden = z && tr.cells[0].textContent.trim() !== z; });
      var shown = 0;
      alerts.forEach(function (al) {
        al.hidden = z && al.textContent.indexOf(z) === -1;
        al.style.borderBottom = '';
        if (!al.hidden) shown++;
      });
      var visible = alerts.filter(function (al) { return !al.hidden; });
      visible.forEach(function (al, i) { al.style.borderBottom = i < visible.length - 1 ? '1px solid #E4E7EC' : '0'; });
      noAlerts.hidden = shown > 0;
    });

    var chart = $('[aria-label^="Bikes in use per hour"]');
    if (chart) {
      var bars = $$(':scope > div:first-child > div', chart);
      var labels = $$(':scope > div:last-child > span', chart);
      var caption = chart.closest('div[style*="border-top"]').querySelector('h3 + span');
      var captions = ['Mon 19 Oct · peak 28 at 09:00', 'Mon 19 Oct · morning peak 28 at 09:00', 'Mon 19 Oct · afternoon peak 27 at 18:00'];
      shift.addEventListener('change', function () {
        var s = shift.selectedIndex; // 0 all, 1 morning (06–12), 2 afternoon (13–20)
        bars.forEach(function (bar, i) {
          var inShift = s === 0 || (s === 1 ? i <= 6 : i >= 7);
          bar.style.opacity = inShift ? '1' : '0.25';
          if (labels[i]) labels[i].style.opacity = inShift ? '1' : '0.4';
        });
        if (caption) caption.textContent = captions[s];
      });
    }
  }

  /* =====================================================================
     Bikes
     ===================================================================== */
  function initBikes() {
    var tbody = $('section[aria-label="Bike list"] tbody');
    var search = $('#bsearch'), stateSel = $('#bstate'), hubSel = $('#bhub');
    var footerCount = $('section[aria-label="Bike list"] > div:last-child > span');
    var registryText = $('main > header p');
    var total = 120;
    var empty = emptyRow(tbody, 8, 'No bikes match these filters.');

    var STATE_STYLE = {
      'Available': { bg: '#F0FDF4', fg: '#15803D', next: 'Allowed next: In use (trip starts) or In maintenance. Retired is final.' },
      'In use': { bg: '#EFF4FF', fg: '#2563EB', next: 'Allowed next: Available (trip ends) or In maintenance.' },
      'In maintenance': { bg: '#FFFBEB', fg: '#B45309', next: 'Allowed next: Available (repair done) or Retired. Retired is final.' },
      'Retired': { bg: '#F0F3F8', fg: '#475467', next: 'Retired is final. The bike stays in the registry with its full history.' }
    };

    function rows() { return $$('tr', tbody).filter(function (tr) { return !tr.hasAttribute('data-empty'); }); }
    function cell(tr, i) { return tr.cells[i].textContent.trim(); }

    function applyFilters() {
      var q = norm(search.value).replace(/\s/g, '');
      var st = stateSel.selectedIndex === 0 ? '' : stateSel.value;
      var hub = hubSel.selectedIndex === 0 ? '' : hubSel.value;
      var shown = 0;
      rows().forEach(function (tr) {
        var hay = (norm(tr.textContent) + ' ' + (tr.getAttribute('data-serial') || '')).toLowerCase().replace(/\s/g, '');
        var ok = (!q || hay.indexOf(q) !== -1) && (!st || cell(tr, 3) === st) && (!hub || cell(tr, 2) === hub);
        tr.hidden = !ok;
        if (ok) shown++;
      });
      empty.hidden = shown > 0;
      var filtering = search.value || st || hub;
      footerCount.textContent = filtering ? shown + ' matching on this page · ' + total + ' in the registry' : 'Showing ' + shown + ' of ' + total;
    }
    [search, stateSel, hubSel].forEach(function (el) { el.addEventListener('input', applyFilters); el.addEventListener('change', applyFilters); });

    /* Detail panel */
    var panel = $('section[aria-label^="Bike MB-"]');
    var idEl = $('div > div > span:first-child', panel);
    var serialEl = idEl.nextElementSibling;
    var badge = $(':scope > div:first-child > span', panel);
    var lifecycle = $$('h2 + div > span:not([aria-hidden])', panel);
    var nextText = $('h2 + div + p', panel);
    var stats = $$(':scope > div:nth-child(3) span:last-child', panel);
    var history = $$('h2', panel).filter(function (h) { return h.textContent === 'Service history'; })[0].nextElementSibling;
    var originalHistory = history.innerHTML;
    var poolBtn = $$('a', panel).filter(function (a) { return a.textContent.trim() === 'Assign to pool'; })[0];
    var retireLink = $('a[href="#retire"]', panel);
    var dialog = $('#retire');
    var dialogTitle = $('#retire-title');
    var confirmInput = $('#confirmid');
    var dialogBtns = $$('button', dialog);
    var cancelRetire = dialogBtns[0], doRetire = dialogBtns[1];
    var current;

    function select(tr) {
      rows().forEach(function (r) { r.removeAttribute('aria-current'); if (r.style.background) r.style.background = ''; });
      tr.setAttribute('aria-current', 'true');
      current = tr;
      var id = cell(tr, 0), state = cell(tr, 3), st = STATE_STYLE[state];
      var num = id.slice(-3);
      var rev = (cell(tr, 1).match(/rev\. (\w)/) || [, 'C'])[1];
      panel.setAttribute('aria-label', 'Bike ' + id);
      idEl.textContent = id;
      serialEl.textContent = 'Serial ' + (tr.getAttribute('data-serial') || 'FR-23-' + rev + '-0' + num) + ' · IMEI 35 209 611 ' + (400 + +num) + ' ' + (700 + +num);
      badge.textContent = state;
      badge.style.background = st.bg;
      badge.style.color = st.fg;
      lifecycle.forEach(function (chip) {
        var name = chip.textContent.replace(' · now', '').trim();
        var isNow = name === state;
        chip.textContent = isNow ? name + ' · now' : name;
        chip.style.border = isNow ? '2px solid ' + st.fg : (name === 'Retired' ? '1px dashed #667085' : '1px solid #D0D5DD');
        chip.style.background = isNow ? st.bg : '';
        chip.style.color = isNow ? st.fg : (name === 'Retired' ? '#101828' : '#667085');
      });
      nextText.textContent = st.next;
      var km = parseInt(cell(tr, 5).replace(/\D/g, ''), 10) || 0;
      stats[0].textContent = cell(tr, 5);
      stats[1].textContent = num === '061' ? '612' : String(Math.round(km / 11));
      stats[2].textContent = (num === '061' ? 1140 : Math.round(km / 6)).toLocaleString('fr-FR').replace(/ /g, ' ') + ' h';
      history.innerHTML = num === '061' ? originalHistory :
        '<div style="display: flex; gap: 12px"><span style="flex: none; width: 82px; color: #667085; font-variant-numeric: tabular-nums">' + cell(tr, 6) + '</span><span>' +
        (tr.hasAttribute('data-new') ? 'Registered · telemetry unit verified' : 'Routine service · brakes, tyres and firmware checked') + '</span></div>';
      dialogTitle.textContent = 'Retire ' + id + '?';
      var retired = state === 'Retired';
      retireLink.style.opacity = retired ? '0.45' : '';
      retireLink.style.pointerEvents = retired ? 'none' : '';
      retireLink.setAttribute('aria-disabled', retired ? 'true' : 'false');
      poolBtn.style.opacity = retired ? '0.45' : '';
      poolBtn.style.pointerEvents = retired ? 'none' : '';
      dialog.hidden = retired;
      poolPicker.hidden = true;
      resetConfirm();
    }

    function wireRow(tr) {
      tr.setAttribute('data-selectable', '');
      tr.tabIndex = 0;
      tr.addEventListener('click', function () { select(tr); });
      tr.addEventListener('keydown', function (e) { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); select(tr); } });
    }
    rows().forEach(wireRow);
    current = $('tr[aria-current="true"]', tbody);
    current.setAttribute('data-serial', 'FR-23-B-0061');

    /* Assign to pool */
    var poolPicker = document.createElement('select');
    poolPicker.hidden = true;
    poolPicker.setAttribute('aria-label', 'Corporate pool');
    poolPicker.style.cssText = 'font: inherit; padding: 9px 12px; border: 1px solid #D0D5DD; border-radius: 9999px; background: #FFFFFF; color: #101828; width: 100%';
    ['Choose a pool…', 'Shared pool', 'Engineering', 'Research', 'Logistics'].forEach(function (p, i) {
      var o = document.createElement('option'); o.textContent = p; if (i === 0) o.disabled = true; poolPicker.appendChild(o);
    });
    poolBtn.parentElement.after(poolPicker);
    poolBtn.setAttribute('data-handled', '');
    poolBtn.addEventListener('click', function (e) {
      e.preventDefault();
      poolPicker.selectedIndex = 0;
      poolPicker.hidden = !poolPicker.hidden;
      if (!poolPicker.hidden) poolPicker.focus();
    });
    poolPicker.addEventListener('change', function () {
      current.cells[7].textContent = poolPicker.value;
      poolPicker.hidden = true;
      applyFilters();
      toast(cell(current, 0) + ' assigned to ' + poolPicker.value);
    });

    /* Retire flow */
    function setRetireEnabled(on) {
      doRetire.disabled = !on;
      doRetire.style.background = on ? '#B42318' : '#F4C7C2';
      doRetire.style.color = on ? '#FFFFFF' : '#7A271A';
      doRetire.style.cursor = on ? 'pointer' : 'not-allowed';
    }
    function resetConfirm() { confirmInput.value = ''; setRetireEnabled(false); }
    function checkConfirm() { setRetireEnabled(confirmInput.value.trim().toUpperCase() === cell(current, 0)); }
    confirmInput.addEventListener('input', checkConfirm);
    checkConfirm();
    retireLink.addEventListener('click', function () { setTimeout(function () { confirmInput.focus(); }, 300); });
    cancelRetire.addEventListener('click', function () { resetConfirm(); panel.scrollIntoView({ behavior: 'smooth', block: 'nearest' }); });
    doRetire.addEventListener('click', function () {
      if (doRetire.disabled) return;
      var id = cell(current, 0);
      var b = $('span', current.cells[3]);
      b.textContent = 'Retired'; b.style.background = '#F0F3F8'; b.style.color = '#475467';
      current.cells[2].textContent = '—';
      current.cells[4].textContent = '—'; current.cells[4].style.color = ''; current.cells[4].style.fontWeight = '';
      current.cells[7].textContent = '—';
      current.style.color = '#667085';
      select(current);
      applyFilters();
      toast(id + ' retired · history kept');
    });

    /* Register a new bike */
    var reg = $('#register');
    var fields = ['#r-serial', '#r-imei', '#r-rev', '#r-odo', '#r-hub', '#r-pool'].map(function (s) { return $(s); });
    var defaults = fields.map(function (f) { return f.value; });
    var regBtns = $$(':scope > div:last-child > button', reg);
    var nextNum = 121;
    regBtns[0].addEventListener('click', function () {
      fields.forEach(function (f, i) { f.value = defaults[i]; });
      toast('Form reset');
    });
    regBtns[1].addEventListener('click', function () {
      var serial = fields[0].value.trim(), imei = fields[1].value.trim();
      if (!serial || !imei) { toast('Fill in the frame serial and telemetry unit'); (serial ? fields[1] : fields[0]).focus(); return; }
      var odo = Math.max(0, parseInt(fields[3].value, 10) || 0);
      var id = 'MB-2026-' + String(nextNum++).padStart(3, '0');
      var tr = document.createElement('tr');
      tr.style.borderTop = '1px solid #E4E7EC';
      tr.setAttribute('data-new', '');
      tr.setAttribute('data-serial', serial);
      tr.innerHTML =
        '<td style="padding: 13px 16px; font-family: \'Space Grotesk\', sans-serif; font-weight: 500; font-size: 14px">' + id + '</td>' +
        '<td style="padding: 13px 12px"></td><td style="padding: 13px 12px"></td>' +
        '<td style="padding: 13px 12px"><span style="padding: 3px 10px; border-radius: 999px; background: #F0FDF4; color: #15803D; font-size: 13px; font-weight: 700">Available</span></td>' +
        '<td style="padding: 13px 12px; text-align: right">100%</td>' +
        '<td style="padding: 13px 12px; text-align: right">' + odo.toLocaleString('fr-FR').replace(/ /g, ' ') + ' km</td>' +
        '<td style="padding: 13px 12px">' + todayLabel() + '</td><td style="padding: 13px 16px 13px 12px"></td>';
      tr.cells[1].textContent = fields[2].value;
      tr.cells[2].textContent = fields[4].value;
      tr.cells[7].textContent = fields[5].value;
      tbody.insertBefore(tr, tbody.firstChild);
      wireRow(tr);
      total++;
      registryText.textContent = 'Register, assign and retire bikes · ' + total + ' in the registry';
      fields.forEach(function (f, i) { f.value = defaults[i]; });
      fields[0].value = 'FR-26-C-0' + nextNum;
      search.value = ''; stateSel.selectedIndex = 0; hubSel.selectedIndex = 0;
      applyFilters();
      select(tr);
      panel.scrollIntoView({ behavior: 'smooth', block: 'start' });
      toast(id + ' registered as Available');
    });

    /* Pagination: this mockup only has page 1 */
    var pager = $$('section[aria-label="Bike list"] > div:last-child a');
    pager.forEach(function (a) { a.setAttribute('data-handled', ''); });
    pager[0].setAttribute('aria-disabled', 'true');
    pager[0].style.opacity = '0.45';
    pager[0].style.cursor = 'not-allowed';
    pager[0].addEventListener('click', function (e) { e.preventDefault(); });
    pager[1].addEventListener('click', function (e) { e.preventDefault(); toast('Only page 1 is included in this mockup'); });

    applyFilters();
    var want = params.get('bike');
    if (want) {
      var match = rows().filter(function (tr) { return cell(tr, 0) === want; })[0];
      if (match) { select(match); match.scrollIntoView({ block: 'center' }); }
      else { search.value = want; applyFilters(); toast(want + ' is not on this page of the registry'); }
    }
  }

  /* =====================================================================
     Live map
     ===================================================================== */
  function initLiveMap() {
    var map = $('[aria-label^="Map of the campus"]');
    map.setAttribute('role', 'group');
    var zoomBox = $('[aria-label="Zoom in"]').parentElement;
    var inner = document.createElement('div');
    inner.style.cssText = 'position: absolute; inset: 0; transform-origin: 50% 50%; transition: transform .25s ease';
    $$(':scope > *', map).forEach(function (el) { if (el !== zoomBox) inner.appendChild(el); });
    map.insertBefore(inner, zoomBox);

    /* Turn the static callout into a movable tooltip plus a regular marker. */
    var callout = $$(':scope > div', inner).filter(function (d) { return d.style.transform.indexOf('-100%') !== -1; })[0];
    var tip = callout.firstElementChild;
    var m042 = document.createElement('span');
    m042.style.cssText = 'position: absolute; left: 59%; top: 24.5%; width: 14px; height: 14px; border-radius: 50%; background: #2563EB; border: 2px solid #FFFFFF; box-shadow: 0 0 0 3px #B42318';
    inner.appendChild(m042);
    tip.style.position = 'absolute';
    tip.style.transform = 'translate(-50%, calc(-100% - 12px))';
    tip.style.pointerEvents = 'none';
    tip.style.zIndex = '3';
    inner.appendChild(tip);
    callout.remove();

    var IDS = ['012', '029', '033', '023', '036', '064', '045', '050', '074', '066', '031', '077', '017', '081', '092', '055', '097', '103', '110', '068', '115', '088', '042'];
    var KNOWN = {
      '017': { battery: 12, odo: 1980 }, '023': { battery: 64, odo: 2105 }, '042': { battery: 38, odo: 2418 },
      '055': { battery: 81, odo: 3702, model: 'Cargo · rev. A' }, '074': { battery: 92, odo: 1233 }, '088': { battery: 57, odo: 1610 }
    };
    var ALERTS = {
      '042': { level: 'Critical · ML anomaly', text: 'Battery draining 3× faster than the model average. Ticket #T-0193 created.', ticket: 'T-0193' },
      '088': { level: 'Warning · Unauthorized zone', text: 'Left the authorized perimeter of North Campus. Ticket #T-0192 created.', ticket: 'T-0192' },
      '017': { level: 'Warning · Low battery', text: 'Battery at 12%. Ticket #T-0191 created.', ticket: 'T-0191' },
      '103': { level: 'Info · Connection lost', text: 'No signal for 4 minutes. Ticket #T-0190 created.', ticket: 'T-0190' }
    };
    var TICKETS = { '055': 'T-0189', '031': 'T-0186' };
    var STATE = {
      '#22A05A': { name: 'Available', bg: '#F0FDF4', fg: '#15803D' },
      '#2563EB': { name: 'In use', bg: '#EFF4FF', fg: '#2563EB' },
      '#E39B2E': { name: 'In maintenance', bg: '#FFFBEB', fg: '#B45309' }
    };

    function zoneOf(left, top) {
      if (top < 48) return left < 45 ? 'North Campus' : 'Library Hub';
      return left < 50 ? 'Sports Hall' : 'Station Hub';
    }

    var bikes = $$(':scope > span', inner).filter(function (s) {
      return s.style.width === '14px' || s.style.width === '13px';
    }).map(function (el, i) {
      var rgb = el.style.backgroundColor;
      var color = Object.keys(STATE).filter(function (c) {
        return rgb === 'rgb(' + [1, 3, 5].map(function (i) { return parseInt(c.substr(i, 2), 16); }).join(', ') + ')';
      })[0];
      var num = IDS[i];
      var left = parseFloat(el.style.left), top = parseFloat(el.style.top);
      var k = KNOWN[num] || {};
      var n = parseInt(num, 10);
      var state = STATE[color];
      var bike = {
        el: el, id: 'MB-2026-' + num, num: num, state: state, zone: zoneOf(left, top),
        battery: k.battery != null ? k.battery : (n * 37) % 70 + 25,
        speed: state.name === 'In use' ? (num === '042' ? 17 : 11 + (n * 7) % 12) : 0,
        odo: k.odo || 900 + (n * 53) % 4200,
        model: k.model || 'City · rev. C',
        alert: ALERTS[num], ticket: (ALERTS[num] || {}).ticket || TICKETS[num]
      };
      if (bike.alert) el.style.boxShadow = '0 0 0 3px #B42318';
      if (state.name === 'In maintenance') el.classList.add('is-diamond');
      el.style.transform = '';
      el.setAttribute('data-marker', '');
      el.setAttribute('role', 'button');
      el.tabIndex = 0;
      el.setAttribute('aria-label', bike.id + ', ' + state.name + ', ' + bike.zone);
      el.title = bike.id;
      el.addEventListener('click', function () { select(bike); });
      el.addEventListener('keydown', function (e) { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); select(bike); } });
      return bike;
    });

    /* Side panel */
    var aside = $('aside[aria-label="Selected bike"]');
    var head = $(':scope > div:first-child', aside);
    var idEl = $('div > span:first-child', head), subEl = idEl.nextElementSibling;
    var badge = $(':scope > span', head);
    var alertBox = head.nextElementSibling;
    var alertTitle = $('strong', alertBox), alertText = $('strong + span', alertBox);
    var vals = $$(':scope > div:nth-child(3) > div > span:last-child', aside);
    var spark = $('svg[role="img"]', aside);
    var sparkRange = $('div > span:last-child', spark.parentElement);
    var packet = spark.parentElement.nextElementSibling;
    var links = $$(':scope > div:last-child > a', aside);
    var current;

    function fmtKm(n) { return n.toLocaleString('fr-FR').replace(/ /g, ' ') + ' km'; }

    function select(bike) {
      bikes.forEach(function (b) { b.el.classList.toggle('is-selected', b === bike); });
      current = bike;
      tip.innerHTML = '<span style="font-family: \'Space Grotesk\', sans-serif; font-weight: 500">' + bike.id + '</span> · ' + bike.battery + '% · ' + bike.speed + ' km/h';
      tip.style.left = 'calc(' + bike.el.style.left + ' + 9px)';
      tip.style.top = bike.el.style.top;
      tip.hidden = bike.el.hidden;
      idEl.textContent = bike.id;
      subEl.textContent = 'mariaBike ' + bike.model + ' · ' + bike.zone;
      badge.textContent = bike.state.name;
      badge.style.background = bike.state.bg;
      badge.style.color = bike.state.fg;
      alertBox.hidden = !bike.alert;
      if (bike.alert) {
        var critical = bike.alert.level.indexOf('Critical') === 0;
        alertBox.style.background = critical ? '#FEF3F2' : bike.alert.level.indexOf('Info') === 0 ? '#F0F3F8' : '#FFFBEB';
        alertBox.style.color = critical ? '#B42318' : bike.alert.level.indexOf('Info') === 0 ? '#344054' : '#B45309';
        alertText.style.color = 'inherit';
        alertTitle.textContent = bike.alert.level;
        alertText.textContent = bike.alert.text;
      }
      var n = parseInt(bike.num, 10);
      vals[0].textContent = bike.battery + '%';
      vals[1].textContent = bike.speed + ' km/h';
      vals[2].textContent = (33 + bike.battery * 0.09).toFixed(1) + ' V';
      vals[3].textContent = (bike.speed ? 38 + (n % 12) : 24 + (n % 5)) + ' °C';
      vals[4].textContent = '−' + (bike.num === '103' ? 109 : 62 + (n % 20)) + ' dBm';
      vals[5].textContent = fmtKm(bike.odo);
      var start = bike.num === '042' ? 71 : Math.min(100, bike.battery + (bike.speed ? 6 : 0));
      var pts = [], y = function (v) { return (68 - v * 0.82).toFixed(1); };
      for (var i = 0; i <= 8; i++) {
        var v = start + (bike.battery - start) * (i / 8);
        pts.push((i === 8 ? 296 : i * 37) + ' ' + y(v));
      }
      var line = 'M' + pts.join(' L');
      var stroke = bike.num === '042' ? '#B42318' : '#2563EB';
      var paths = $$('path', spark), dot = $('circle', spark);
      paths[0].setAttribute('d', line + ' L296 70 L0 70 Z');
      paths[0].setAttribute('fill', stroke);
      paths[1].setAttribute('d', line);
      paths[1].setAttribute('stroke', stroke);
      dot.setAttribute('cy', y(bike.battery));
      dot.setAttribute('fill', stroke);
      spark.setAttribute('aria-label', 'Battery went from ' + start + '% to ' + bike.battery + '% in the last 30 minutes');
      sparkRange.textContent = start + '% → ' + bike.battery + '%';
      packet.innerHTML = (bike.num === '103' ? 'Last packet 4 min ago' : 'Last packet 1 s ago') + ' · device <span style="font-family: \'Space Grotesk\', sans-serif; font-weight: 500">esp32-' + (0x7f00 + n * 29).toString(16).slice(-4) + '</span>';
      links[0].href = 'bikes.html?bike=' + bike.id;
      links[1].hidden = !bike.ticket;
      if (bike.ticket) links[1].href = 'maintenance.html?ticket=' + bike.ticket;
      if (!listView.hidden) renderList();
    }

    /* Filters */
    var stateBtns = $$('[aria-label="Filter by state"] button');
    var search = $('#search'), zoneSel = $('#mapzone');
    var stateFilter = '';
    exclusiveGroup(stateBtns, function (i) {
      stateFilter = ['', 'Available', 'In use', 'In maintenance'][i];
      applyFilters();
    });

    function visibleBikes() { return bikes.filter(function (b) { return !b.el.hidden; }); }
    function applyFilters() {
      var q = norm(search.value).replace(/\s/g, '');
      var z = zoneSel.selectedIndex === 0 ? '' : zoneSel.value;
      bikes.forEach(function (b) {
        b.el.hidden = (stateFilter && b.state.name !== stateFilter) || (z && b.zone !== z) || (q && b.id.toLowerCase().indexOf(q) === -1);
      });
      tip.hidden = !current || current.el.hidden;
      var vis = visibleBikes();
      if (q && vis.length === 1 && vis[0] !== current) select(vis[0]);
      if (!listView.hidden) renderList();
    }
    search.addEventListener('input', applyFilters);
    search.addEventListener('keydown', function (e) {
      if (e.key !== 'Enter') return;
      var vis = visibleBikes();
      if (vis.length) select(vis[0]); else toast('No bike matches "' + search.value + '"');
    });
    zoneSel.addEventListener('change', applyFilters);

    /* Map / list view */
    var mapCol = map.parentElement;
    var legend = map.nextElementSibling;
    var listView = document.createElement('div');
    listView.hidden = true;
    listView.style.cssText = 'background: #FFFFFF; border: 1px solid #E4E7EC; border-radius: 16px; box-shadow: 0 1px 2px rgba(16, 24, 40, 0.05); overflow: auto; max-height: 640px';
    mapCol.appendChild(listView);
    function renderList() {
      var th = 'padding: 12px; font-weight: 600';
      var html = '<table style="width: 100%; min-width: 520px; border-collapse: collapse; font-variant-numeric: tabular-nums"><thead><tr style="text-align: left; font-size: 12px; letter-spacing: 0.06em; text-transform: uppercase; color: #667085; background: #F0F3F8; position: sticky; top: 0">' +
        '<th style="' + th + '; padding-left: 16px">Bike</th><th style="' + th + '">State</th><th style="' + th + '">Zone</th><th style="' + th + '; text-align: right">Battery</th><th style="' + th + '; text-align: right; padding-right: 16px">Speed</th></tr></thead><tbody>';
      var vis = visibleBikes().slice().sort(function (a, b) { return a.id < b.id ? -1 : 1; });
      vis.forEach(function (b) {
        html += '<tr data-selectable data-id="' + b.id + '" tabindex="0"' + (b === current ? ' aria-current="true"' : '') + ' style="border-top: 1px solid #E4E7EC">' +
          '<td style="padding: 12px 12px 12px 16px; font-family: \'Space Grotesk\', sans-serif; font-weight: 500">' + b.id + (b.alert ? ' <span title="Open alert" style="display: inline-block; width: 8px; height: 8px; border-radius: 50%; background: #B42318; margin-left: 4px"></span>' : '') + '</td>' +
          '<td style="padding: 12px"><span style="padding: 3px 10px; border-radius: 999px; background: ' + b.state.bg + '; color: ' + b.state.fg + '; font-size: 13px; font-weight: 700">' + b.state.name + '</span></td>' +
          '<td style="padding: 12px">' + b.zone + '</td>' +
          '<td style="padding: 12px; text-align: right' + (b.battery < 20 ? '; color: #B42318; font-weight: 700' : '') + '">' + b.battery + '%</td>' +
          '<td style="padding: 12px 16px 12px 12px; text-align: right">' + b.speed + ' km/h</td></tr>';
      });
      if (!vis.length) html += '<tr><td colspan="5" style="padding: 28px 12px; text-align: center; color: #667085">No bikes match these filters.</td></tr>';
      listView.innerHTML = html + '</tbody></table>';
    }
    listView.addEventListener('click', function (e) {
      var tr = e.target.closest('tr[data-id]');
      if (tr) select(bikes.filter(function (b) { return b.id === tr.getAttribute('data-id'); })[0]);
    });
    listView.addEventListener('keydown', function (e) {
      if (e.key === 'Enter' && e.target.matches('tr[data-id]')) e.target.click();
    });
    var SEG = { on: { background: '#EFF4FF', color: '#2563EB' }, off: { background: '#FFFFFF', color: '#101828' } };
    exclusiveGroup($$('[aria-label="View"] button'), function (i) {
      var list = i === 1;
      map.hidden = list; legend.hidden = list; listView.hidden = !list;
      if (list) renderList();
    }, SEG);

    /* Zoom */
    var zoom = 1;
    function setZoom(z) {
      zoom = Math.min(2.5, Math.max(1, z));
      inner.style.transform = 'scale(' + zoom + ')';
    }
    $('[aria-label="Zoom in"]').addEventListener('click', function () { setZoom(zoom + 0.25); });
    $('[aria-label="Zoom out"]').addEventListener('click', function () { setZoom(zoom - 0.25); });

    var want = params.get('bike');
    var initial = bikes.filter(function (b) { return b.id === want; })[0] || bikes.filter(function (b) { return b.num === '042'; })[0];
    select(initial);
  }

  /* =====================================================================
     Maintenance
     ===================================================================== */
  function initMaintenance() {
    var board = $('article[aria-label^="Ticket"]').parentElement.parentElement;
    var columns = $$(':scope > div', board);
    var COL = ['Open', 'Claimed', 'Resolved'];
    var countEls = columns.map(function (c) { return $(':scope > div:first-child > span:last-child', c); });
    var originalCounts = countEls.map(function (el) { return +el.textContent; });
    var added = [0, 0, 0];
    var emptyEls = columns.map(function (c) {
      var p = document.createElement('p');
      p.hidden = true;
      p.style.cssText = 'margin: 0; padding: 16px 4px; text-align: center; font-size: 14px; color: #667085';
      p.textContent = 'No tickets match this filter.';
      c.appendChild(p);
      return p;
    });

    function tickets() { return $$('article[aria-label^="Ticket"]', board); }
    function info(card) {
      var spans = $$(':scope > span', card);
      return {
        id: card.getAttribute('aria-label').replace('Ticket ', ''),
        severity: $('div span', card).textContent.trim(),
        title: spans[0].textContent.trim(),
        bike: $('span', spans[1]).textContent.trim(),
        zone: spans[1].textContent.split('·')[1].trim(),
        age: spans[1].textContent.split('·')[2].trim(),
        source: $(':scope > div:nth-of-type(2) span', card).textContent.trim(),
        tech: (function () { var t = $(':scope > div:last-child', card); return t && t.querySelector('span') && t.querySelector('span').style.borderRadius === '50%' ? t.textContent.replace(/^[A-Z]{2}/, '').trim() : ''; })(),
        waiting: card.textContent.indexOf('Waiting for part') !== -1,
        column: columns.indexOf(card.parentElement)
      };
    }

    /* Filters */
    var filterBtns = $$('[aria-label="Filter tickets"] button');
    var sourceBtns = filterBtns.slice(0, 4), critBtn = filterBtns[4];
    var source = '', onlyCritical = false;
    var SOURCE_MATCH = ['', 'ML anomaly', 'Rule', 'Rider report'];
    exclusiveGroup(sourceBtns, function (i) { source = SOURCE_MATCH[i]; applyFilters(); });
    critBtn.addEventListener('click', function () {
      onlyCritical = !onlyCritical;
      paintPill(critBtn, onlyCritical);
      applyFilters();
    });
    function applyFilters() {
      var filtering = source || onlyCritical;
      tickets().forEach(function (card) {
        var t = info(card);
        card.hidden = (source && t.source.indexOf(source) !== 0) || (onlyCritical && t.severity !== 'CRITICAL');
      });
      columns.forEach(function (c, i) {
        var vis = $$('article', c).filter(function (a) { return !a.hidden; }).length;
        countEls[i].textContent = filtering ? vis : originalCounts[i] + added[i];
        emptyEls[i].hidden = vis > 0;
      });
    }

    /* Detail panel */
    var aside = $('aside[aria-label^="Ticket"]');
    var idEl = $(':scope > div:first-child span', aside);
    var titleEl = $(':scope > div:first-child h2', aside);
    var sevEl = $(':scope > div:first-child > span', aside);
    var facts = $$(':scope > div:nth-child(2) > div > span:last-child', aside);
    var chartBlock = $('svg[role="img"]', aside).parentElement;
    var historyList = $('ol', aside);
    var actionBtn = $(':scope > div:last-child > button', aside);
    var mapLink = $(':scope > div:last-child > a', aside);
    var SEV = { CRITICAL: ['#FEF3F2', '#B42318'], WARNING: ['#FFFBEB', '#B45309'], INFO: ['#F0F3F8', '#344054'] };
    var DETECTED = { 'ML anomaly': 'Anomaly detection (ML)', 'Rule · geofence': 'Geofence rule', 'Rule · threshold': 'Threshold rule', 'Rider report': 'Rider report (app)' };
    var STATE_BADGE = { 'In maintenance': ['#FFFBEB', '#B45309'], 'Available': ['#F0FDF4', '#15803D'], 'Retired': ['#F0F3F8', '#475467'], 'In use': ['#EFF4FF', '#2563EB'] };
    var current;

    function histItem(title, sub, done, last) {
      return '<li style="display: flex; gap: 12px"><div style="display: flex; flex-direction: column; align-items: center"><span style="width: 12px; height: 12px; border-radius: 50%; background: ' + (done ? '#2563EB' : '#D0D5DD') + '; margin-top: 4px"></span>' +
        (last ? '' : '<span style="flex: 1; width: 2px; background: #E4E7EC; margin: 4px 0"></span>') +
        '</div><div style="display: flex; flex-direction: column; padding-bottom: 14px"><span style="font-weight: 600; font-size: 14px">' + title + '</span><span style="font-size: 13px; color: #667085">' + sub + '</span></div></li>';
    }

    function select(card) {
      tickets().forEach(function (a) {
        var on = a === card;
        if (on) a.setAttribute('aria-current', 'true'); else a.removeAttribute('aria-current');
        a.style.border = on ? '2px solid #2563EB' : '1px solid #E4E7EC';
        a.style.boxShadow = on ? '0 0 0 3px rgba(37, 99, 235, 0.12)' : '0 1px 2px rgba(16, 24, 40, 0.05)';
      });
      current = card;
      var t = info(card);
      aside.setAttribute('aria-label', 'Ticket ' + t.id);
      idEl.textContent = 'Ticket ' + t.id;
      titleEl.textContent = t.title;
      sevEl.textContent = t.severity;
      sevEl.style.background = SEV[t.severity][0];
      sevEl.style.color = SEV[t.severity][1];
      facts[0].textContent = t.bike;
      var bikeState = t.column < 2 ? 'In maintenance' : (/Retired/.test(t.title) ? 'Retired' : 'Available');
      facts[1].textContent = bikeState;
      facts[1].style.background = STATE_BADGE[bikeState][0];
      facts[1].style.color = STATE_BADGE[bikeState][1];
      facts[2].textContent = DETECTED[t.source] || t.source;
      facts[3].textContent = t.zone;
      chartBlock.hidden = t.id !== 'T-0193';

      var opened = t.source === 'Rider report' ? 'reported by a rider in the app' : (t.source === 'ML anomaly' ? 'anomaly module' : 'alert rule') + ', severity ' + t.severity.toLowerCase();
      var h = histItem('Ticket opened', t.age + ' ago · ' + opened, true);
      h += histItem('Bike set to In maintenance', 'removed from bookings', true);
      if (t.column === 0) {
        h += histItem('Technicians notified', 'Workshop team · 5 people', true);
        h += histItem('Waiting for a technician', '— · claim to start the repair', false, true);
      } else {
        h += histItem('Claimed by ' + t.tech, 'repair started', true);
        if (t.column === 1) h += histItem(t.waiting ? 'Waiting for part' : 'Repair in progress', '— · mark as resolved when done', false, true);
        else h += histItem('Resolved', t.title.split('→')[1] ? 'bike ' + t.title.split('→')[1].trim().replace(/^back to /i, 'back to ') : 'closed', true, true);
      }
      historyList.innerHTML = h;

      actionBtn.disabled = t.column === 2;
      actionBtn.textContent = ['Assign technician', 'Mark as resolved', 'Resolved'][t.column];
      actionBtn.style.background = t.column === 2 ? '#E4E7EC' : '#2563EB';
      actionBtn.style.color = t.column === 2 ? '#667085' : '#FFFFFF';
      actionBtn.style.cursor = t.column === 2 ? 'default' : 'pointer';
      actionBtn.style.boxShadow = t.column === 2 ? 'none' : '';
      techPicker.hidden = true;
      mapLink.href = 'live-map.html?bike=' + t.bike;
    }

    tickets().forEach(function (card) {
      card.setAttribute('data-ticket', '');
      card.tabIndex = 0;
      card.addEventListener('click', function () { select(card); });
      card.addEventListener('keydown', function (e) { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); select(card); } });
    });

    /* Assign technician / resolve */
    var techPicker = document.createElement('select');
    techPicker.hidden = true;
    techPicker.setAttribute('aria-label', 'Technician');
    techPicker.style.cssText = 'font: inherit; padding: 9px 12px; border: 1px solid #D0D5DD; border-radius: 9999px; background: #FFFFFF; color: #101828; width: 100%';
    ['Choose a technician…', 'Tiago Ferreira', 'Inês Rocha'].forEach(function (p, i) {
      var o = document.createElement('option'); o.textContent = p; if (i === 0) o.disabled = true; techPicker.appendChild(o);
    });
    actionBtn.parentElement.after(techPicker);

    function moveTo(card, col) {
      var from = columns.indexOf(card.parentElement);
      added[from]--; added[col]++;
      var firstCard = $('article', columns[col]);
      columns[col].insertBefore(card, firstCard || emptyEls[col]);
    }
    actionBtn.addEventListener('click', function () {
      var t = info(current);
      if (t.column === 0) {
        techPicker.selectedIndex = 0;
        techPicker.hidden = !techPicker.hidden;
        if (!techPicker.hidden) techPicker.focus();
      } else if (t.column === 1) {
        moveTo(current, 2);
        var wait = $$(':scope > span', current).filter(function (s) { return s.textContent === 'Waiting for part'; })[0];
        if (wait) wait.remove();
        applyFilters(); select(current);
        toast(t.id + ' resolved · ' + t.bike + ' back to Available');
      }
    });
    techPicker.addEventListener('change', function () {
      var name = techPicker.value, initials = name.split(' ').map(function (w) { return w[0]; }).join('');
      var who = document.createElement('div');
      who.style.cssText = 'display: flex; align-items: center; gap: 8px; font-size: 13px; color: #344054';
      who.innerHTML = '<span style="width: 22px; height: 22px; border-radius: 50%; background: #EFF4FF; color: #2563EB; display: flex; align-items: center; justify-content: center; font-size: 11px; font-weight: 700">' + initials + '</span>' + name;
      current.appendChild(who);
      moveTo(current, 1);
      applyFilters(); select(current);
      toast(info(current).id + ' assigned to ' + name);
    });

    var want = params.get('ticket');
    var initial = tickets().filter(function (a) { return a.getAttribute('aria-label') === 'Ticket ' + want; })[0] || $('article[aria-current="true"]', board);
    select(initial);
    if (want && initial) initial.scrollIntoView({ block: 'center' });
  }

  /* =====================================================================
     Reports
     ===================================================================== */
  function initReports() {
    var period = $('#rrange'), hub = $('#rhub'), dep = $('#rdep');
    var kpis = $$('section[aria-label="Key indicators"] > div');
    var kpiVal = function (i) { return $('span:nth-child(2)', kpis[i]); };
    var kpiSub = function (i) { return $('span:nth-child(3)', kpis[i]); };
    var base = { trips: 3482, km: 14920, co2: 1.9, util: 31, turn: 22 };
    var PERIOD = [1, 29 / 30, 3];
    var PERIOD_LABEL = ['last 30 days', 'this month', 'last quarter'];
    var HUB = { 'North Campus': 0.3, 'Library Hub': 0.28, 'Station Hub': 0.24, 'Sports Hall': 0.18 };
    var depRows = $$('h2').filter(function (h) { return h.textContent === 'CO₂ avoided by department'; })[0].parentElement.nextElementSibling.children;
    depRows = Array.prototype.slice.call(depRows);
    var depBase = depRows.map(function (r) { return parseInt($('div span:last-child', r).textContent, 10); });
    var depTotal = depBase.reduce(function (a, b) { return a + b; }, 0);
    var co2Caption = $$('h2').filter(function (h) { return h.textContent === 'CO₂ avoided by department'; })[0].nextElementSibling;
    var heatCaption = $$('h2').filter(function (h) { return h.textContent === 'When bikes are used'; })[0].nextElementSibling;
    var fmt = function (n) { return Math.round(n).toLocaleString('fr-FR').replace(/ /g, ' '); };

    function update() {
      if (period.value === 'Custom…') { toast('Custom ranges are not part of this mockup'); period.selectedIndex = 0; }
      var p = period.selectedIndex, f = PERIOD[p];
      var h = hub.selectedIndex === 0 ? 1 : HUB[hub.value];
      var d = dep.selectedIndex === 0 ? 1 : depBase[dep.selectedIndex - 1] / depTotal;
      var k = f * h * d;
      kpiVal(0).textContent = fmt(base.trips * k);
      kpiSub(0).textContent = ['▲ 8% vs. previous 30 days', '▲ 5% vs. September', '▲ 12% vs. previous quarter'][p];
      kpiVal(1).textContent = fmt(base.km * k) + ' km';
      var co2 = base.co2 * k;
      kpiVal(2).textContent = co2 >= 1 ? co2.toFixed(1) + ' t' : fmt(co2 * 1000) + ' kg';
      kpiSub(2).textContent = '≈ ' + Math.max(1, Math.round(86 * k)) + ' trees for a year';
      kpiVal(3).textContent = Math.round(base.util * (h === 1 ? 1 : 0.85 + h)) + '%';
      kpiVal(4).textContent = Math.round(base.turn * (h === 1 ? 1 : 1.1 - h)) + ' min';

      var maxVal = 0;
      var vals = depBase.map(function (v) { var x = v * f * h; maxVal = Math.max(maxVal, x); return x; });
      depRows.forEach(function (r, i) {
        var on = dep.selectedIndex === 0 || dep.selectedIndex - 1 === i;
        $('div span:last-child', r).textContent = fmt(vals[i]) + ' kg';
        $(':scope > div:last-child > div', r).style.width = Math.round(vals[i] / maxVal * 100) + '%';
        r.style.opacity = on ? '1' : '0.35';
      });
      var totalCo2 = base.co2 * f * h;
      co2Caption.textContent = (totalCo2 >= 1 ? totalCo2.toFixed(1) + ' t' : fmt(totalCo2 * 1000) + ' kg') + ' in total vs. the same trips by car' + (hub.selectedIndex ? ' · ' + hub.value : '');
      heatCaption.textContent = 'Trips started per hour · ' + PERIOD_LABEL[p] + (hub.selectedIndex ? ' · ' + hub.value : '') + ' · peaks on weekdays at 08:00–09:00 and 17:00–18:00';
    }
    [period, hub, dep].forEach(function (s) { s.addEventListener('change', update); });

    var buttons = $$('main button');
    var csvBtn = buttons.filter(function (b) { return b.textContent.trim() === 'Export CSV'; })[0];
    var pdfBtn = buttons.filter(function (b) { return b.textContent.indexOf('ESG') !== -1; })[0];
    csvBtn.addEventListener('click', function () {
      var q = function (s) { return '"' + String(s).replace(/"/g, '""') + '"'; };
      var lines = [['Filter', 'Value'].map(q).join(','), ['Period', period.value].map(q).join(','), ['Hub', hub.value].map(q).join(','), ['Department', dep.value].map(q).join(','), ''];
      lines.push(['Indicator', 'Value'].map(q).join(','));
      kpis.forEach(function (k) { lines.push([$('span', k).textContent, $('span:nth-child(2)', k).textContent].map(q).join(',')); });
      lines.push('', ['Department', 'CO2 avoided'].map(q).join(','));
      depRows.forEach(function (r) { lines.push([$('div span', r).textContent, $('div span:last-child', r).textContent].map(q).join(',')); });
      lines.push('');
      $$('table tr').forEach(function (tr) { lines.push($$('th,td', tr).map(function (c) { return q(c.textContent.trim()); }).join(',')); });
      var blob = new Blob(['﻿' + lines.join('\n')], { type: 'text/csv;charset=utf-8' });
      var a = document.createElement('a');
      a.href = URL.createObjectURL(blob);
      a.download = 'kinetiq-report-' + new Date().toISOString().slice(0, 10) + '.csv';
      document.body.appendChild(a); a.click(); a.remove();
      setTimeout(function () { URL.revokeObjectURL(a.href); }, 1000);
      toast('CSV exported');
    });
    pdfBtn.addEventListener('click', function () { window.print(); });
  }

  /* =====================================================================
     Users & modules
     ===================================================================== */
  function initUsers() {
    var tbody = $('section[aria-labelledby="users-title"] tbody');
    var search = $('#usearch');
    var roleBtns = $$('[aria-label="Filter by role"] button');
    var ROLES = ['', 'Fleet Operator', 'Maintenance Technician', 'Fleet Analyst', 'Rider'];
    var role = '';
    var empty = emptyRow(tbody, 6, 'No users match this search.');
    function rows() { return $$('tr', tbody).filter(function (tr) { return !tr.hasAttribute('data-empty'); }); }

    function applyFilters() {
      var q = norm(search.value);
      var shown = 0;
      rows().forEach(function (tr) {
        var ok = (!q || norm(tr.cells[0].textContent).indexOf(q) !== -1) && (!role || tr.cells[1].textContent.trim() === role);
        tr.hidden = !ok;
        if (ok) shown++;
      });
      empty.hidden = shown > 0;
    }
    search.addEventListener('input', applyFilters);
    exclusiveGroup(roleBtns, function (i) { role = ROLES[i]; applyFilters(); });

    tbody.addEventListener('click', function (e) {
      var a = e.target.closest('a');
      if (!a) return;
      e.preventDefault();
      var tr = a.closest('tr');
      var name = $('span', tr.cells[0]).textContent, email = $('span:last-child', tr.cells[0]).textContent;
      if (a.textContent.trim() === 'Resend') toast('Invite resent to ' + email);
      else toast('Editing ' + name + ' is not part of this mockup');
    });
    $$('a', tbody).forEach(function (a) { a.setAttribute('data-handled', ''); });

    var inviteBtn = $$('button').filter(function (b) { return b.textContent.trim() === 'Invite user'; })[0];
    inviteBtn.addEventListener('click', function () {
      var email = window.prompt('Email address of the person to invite:', '');
      if (email === null) return;
      email = email.trim();
      if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) { toast('That does not look like an email address'); return; }
      var exists = rows().some(function (tr) { return norm($('span:last-child', tr.cells[0]).textContent) === norm(email); });
      if (exists) { toast(email + ' is already a user'); return; }
      var name = email.split('@')[0].split(/[._-]+/).map(function (w) { return w.charAt(0).toUpperCase() + w.slice(1); }).join(' ');
      var tr = document.createElement('tr');
      tr.style.borderTop = '1px solid #E4E7EC';
      tr.innerHTML = '<td style="padding: 12px 12px 12px 0"><div style="display: flex; flex-direction: column"><span style="font-weight: 600"></span><span style="font-size: 13px; color: #667085"></span></div></td>' +
        '<td style="padding: 12px"><span style="padding: 3px 10px; border-radius: 9999px; background: #F0F3F8; color: #475467; font-size: 13px; font-weight: 700">Rider</span></td>' +
        '<td style="padding: 12px">—</td><td style="padding: 12px"><span style="color: #B45309; font-weight: 600">Invite pending</span></td><td style="padding: 12px">—</td>' +
        '<td style="padding: 12px 0 12px 12px; text-align: right"><a href="#" data-handled style="font-weight: 600; font-size: 14px">Resend</a></td>';
      $('span', tr.cells[0]).textContent = name;
      $('span:last-child', tr.cells[0]).textContent = email;
      tbody.insertBefore(tr, empty);
      applyFilters();
      toast('Invite sent to ' + email);
    });

    $$('input[role="switch"]').forEach(function (sw) {
      var status = $('strong', sw.closest('div').parentElement.querySelector(':scope > span'));
      var label = $('label[for="' + sw.id + '"]').textContent;
      var paint = function () {
        sw.style.background = sw.checked
          ? 'radial-gradient(circle at 33px 13px, #FFFFFF 9px, transparent 10px), #2563EB'
          : 'radial-gradient(circle at 13px 13px, #FFFFFF 9px, transparent 10px), #8E99AB';
        if (status) status.textContent = sw.checked ? 'On' : 'Off';
      };
      sw.addEventListener('change', function () {
        paint();
        toast(label + ' switched ' + (sw.checked ? 'on' : 'off'));
      });
    });
  }

  /* =====================================================================
     Maintenance technician (tech-*.html)
     ===================================================================== */
  /* Claims and resolutions live for the browser tab, so the flow can be replayed in a new tab. */
  function techState(key, add) {
    var list;
    try { list = JSON.parse(sessionStorage.getItem('kq-tech-' + key) || '[]'); } catch (e) { list = []; }
    if (add && list.indexOf(add) === -1) {
      list.push(add);
      try { sessionStorage.setItem('kq-tech-' + key, JSON.stringify(list)); } catch (e) { /* demo only */ }
    }
    return list;
  }

  function techTech(id) {
    var o = TECH_ORDERS[id];
    return o && !o.tech && techState('claims').indexOf(id) !== -1 ? ME : (o ? o.tech : '');
  }

  /* RNF04: ?live=stale or ?live=offline shows the degraded states; both resume on their own. */
  function initLive() {
    var pill = $('[data-live]'), mode = params.get('live');
    if (!pill || (mode !== 'stale' && mode !== 'offline')) return;
    var live = pill.innerHTML, liveCss = pill.style.cssText;
    var packets = $$('[data-f="packet"]'), packetText = packets.map(function (p) { return p.textContent; });
    if (mode === 'stale') {
      pill.style.background = '#FFFBEB'; pill.style.color = '#B45309';
      pill.innerHTML = '⚠ Data out of date · last update 2 min ago';
      packets.forEach(function (p) { p.textContent = '⚠ Last packet 2 min ago'; p.style.color = '#B45309'; p.style.fontWeight = '600'; });
    } else {
      pill.style.background = '#FEF3F2'; pill.style.color = '#B42318';
      pill.innerHTML = '✕ No connection · showing data from 14:02 · reconnecting…';
      packets.forEach(function (p) { p.textContent = '✕ No connection since 14:02'; p.style.color = '#B42318'; p.style.fontWeight = '600'; });
    }
    setTimeout(function () {
      pill.style.cssText = liveCss; pill.innerHTML = live;
      packets.forEach(function (p, i) { p.textContent = packetText[i]; p.style.color = ''; p.style.fontWeight = ''; });
      toast('Connection restored · live data resumed');
    }, 10000);
  }

  function initTechOrders() {
    var tbody = $('section[aria-label="Work orders"] tbody');
    var rows = $$('tr[data-wo]', tbody);
    var empty = emptyRow(tbody, 8, 'No work orders match these filters.');
    var search = $('#wsearch'), sevSel = $('#wsev'), srcSel = $('#wsrc');
    var assign = 0;
    var SRC = ['', 'ML anomaly', 'Rule', 'Rider report'];

    function openBtn(id) {
      return '<a href="tech-work-order.html?wo=' + id + '" style="display: inline-block; padding: 7px 14px; border-radius: 9999px; border: 1px solid #D0D5DD; color: #101828; text-decoration: none; font-weight: 600; font-size: 14px">Open</a>';
    }
    function markMine(tr) {
      tr.cells[6].style.color = '';
      tr.cells[6].innerHTML = '<div style="display: flex; align-items: center; gap: 8px; font-size: 13px; color: #344054"><span style="width: 22px; height: 22px; border-radius: 50%; background: #EFF4FF; color: #2563EB; display: flex; align-items: center; justify-content: center; font-size: 11px; font-weight: 700">TF</span>You</div>';
      tr.cells[7].innerHTML = openBtn(tr.getAttribute('data-wo'));
    }
    function owner(tr) { return techTech(tr.getAttribute('data-wo')); }

    function applyFilters() {
      var q = norm(search.value), sev = sevSel.selectedIndex ? sevSel.value : '', src = SRC[srcSel.selectedIndex];
      var shown = 0;
      rows.forEach(function (tr) {
        var o = TECH_ORDERS[tr.getAttribute('data-wo')], who = owner(tr);
        var hide = techState('resolved').indexOf(tr.getAttribute('data-wo')) !== -1 ||
          (assign === 1 && who) || (assign === 2 && who !== ME) ||
          (sev && o.sev !== sev) || (src && o.source.indexOf(src) !== 0) ||
          (q && norm(tr.getAttribute('data-wo') + ' ' + o.bike).indexOf(q) === -1);
        tr.hidden = hide;
        if (!hide) shown++;
      });
      empty.hidden = shown > 0;
    }

    rows.forEach(function (tr) {
      var id = tr.getAttribute('data-wo');
      if (!TECH_ORDERS[id].tech && owner(tr) === ME) markMine(tr);
      tr.addEventListener('click', function (e) {
        if (e.target.closest('a, button')) return;
        location.href = 'tech-work-order.html?wo=' + id;
      });
    });
    tbody.addEventListener('click', function (e) {
      var btn = e.target.closest('[data-claim]');
      if (!btn) return;
      var tr = btn.closest('tr'), id = tr.getAttribute('data-wo');
      techState('claims', id);
      markMine(tr);
      applyFilters();
      toast(id + ' claimed · assigned to you');
    });

    exclusiveGroup($$('[aria-label="Filter by assignment"] button'), function (i) { assign = i; applyFilters(); });
    search.addEventListener('input', applyFilters);
    sevSel.addEventListener('change', applyFilters);
    srcSel.addEventListener('change', applyFilters);
    applyFilters();
  }

  function techHist(title, sub, done, last) {
    return '<li style="display: flex; gap: 12px"><div style="display: flex; flex-direction: column; align-items: center"><span style="width: 12px; height: 12px; border-radius: 50%; background: ' + (done ? '#2563EB' : '#D0D5DD') + '; margin-top: 4px"></span>' +
      (last ? '' : '<span style="flex: 1; width: 2px; background: #E4E7EC; margin: 4px 0"></span>') +
      '</div><div style="display: flex; flex-direction: column; padding-bottom: 14px"><span style="font-weight: 600; font-size: 14px">' + title + '</span><span style="font-size: 13px; color: #667085">' + sub + '</span></div></li>';
  }

  function initTechOrder() {
    var id = TECH_ORDERS[params.get('wo')] ? params.get('wo') : 'T-0193';
    var o = TECH_ORDERS[id];
    var set = function (key, text) { $$('[data-f="' + key + '"]').forEach(function (el) { el.textContent = text; }); };
    document.title = id + ' · Work order · KinetiQ';
    ['id', 'title', 'bike', 'serial', 'detected', 'rule', 'opened', 'zone', 'metric', 'model', 'odo', 'service'].forEach(function (k) {
      set(k, k === 'id' ? id : (k === 'serial' ? 'Serial ' + o.serial : o[k]));
    });
    var sev = $('[data-f="sev"]');
    sev.textContent = o.sev; sev.style.background = TECH_SEV[o.sev][0]; sev.style.color = TECH_SEV[o.sev][1];
    $('[data-f="historylink"]').href = 'tech-bike-history.html?bike=' + o.bike;
    $('[data-chart]').hidden = !o.chart;
    if (o.tiles) {
      $('[data-f="tiles"]').innerHTML = o.tiles.map(function (t) {
        return '<div style="display: flex; flex-direction: column; gap: 4px; padding: 14px 16px; border: 1px solid #E4E7EC; border-radius: 16px"><span style="font-size: 13px; font-weight: 600; color: #667085">' + t[0] + '</span><span style="font-family: \'Space Grotesk\', sans-serif; font-weight: 700; font-size: 22px">' + t[1] + '</span>' +
          '<span style="font-size: 13px; color: ' + (TONE[t[3]] || '#667085') + (t[3] ? '; font-weight: 600' : '') + '">' + (TONE_ICON[t[3]] || '') + t[2] + '</span></div>';
      }).join('');
    }

    var claimBtn = $('[data-claim]'), logLink = $('[data-log]'), note = $('[data-f="claimnote"]'), list = $('section[aria-label="Work order history"] ol');
    logLink.href = 'tech-intervention.html?wo=' + id;
    function render() {
      var who = techTech(id);
      var opened = o.source === 'Rider report' ? 'reported by a rider in the app' : (o.source === 'ML anomaly' ? 'anomaly module' : 'alert rule') + ', severity ' + o.sev.toLowerCase();
      var h = techHist('Ticket opened', o.time + ' · ' + opened, true) + techHist('Bike set to In maintenance', o.time + ' · removed from bookings', true);
      if (!who) {
        h += techHist('Technicians notified', o.time + ' · Workshop team · 5 people', true) + techHist('Waiting for a technician', '— · claim to start the repair', false, true);
      } else {
        h += techHist('Claimed by ' + (who === ME ? 'you' : who), who === ME && !o.tech ? 'just now' : 'repair started', true);
        h += techHist(o.waiting ? 'Waiting for part' : 'Repair in progress', '— · log the intervention when done', false, true);
      }
      list.innerHTML = h;
      claimBtn.hidden = !!who;
      logLink.hidden = who !== ME;
      note.textContent = !who ? 'Claiming assigns this work order to you. The bike stays In maintenance until you log the intervention.'
        : (who === ME ? 'Assigned to you. Log the intervention when the repair is done.' : 'Claimed by ' + who + '. Only the assigned technician can log the intervention.');
    }
    claimBtn.addEventListener('click', function () {
      techState('claims', id);
      render();
      logLink.focus();
      toast(id + ' claimed · assigned to you');
    });
    if (techState('resolved').indexOf(id) !== -1) {
      render();
      claimBtn.hidden = true; logLink.hidden = true;
      note.textContent = 'Resolved · the bike is back to Available.';
      return;
    }
    render();
  }

  function initTechHistory() {
    var form = $('#lookup'), input = $('#hsearch'), result = $('[data-result]'), notFound = $('[data-notfound]');
    var scanBtn = $('[data-scan]'), scanner = $('#scanner'), scanTimer;
    var h = function (k) { return $('[data-h="' + k + '"]'); };
    var BADGE = { 'In maintenance': ['#FFFBEB', '#B45309'], 'Available': ['#F0FDF4', '#15803D'], 'In use': ['#EFF4FF', '#2563EB'], 'Retired': ['#F0F3F8', '#475467'] };
    var original = {};
    ['kpis', 'errors', 'repairs', 'wearlegend', 'wearnote'].forEach(function (k) { original[k] = h(k).innerHTML; });
    var wearPath = $('path[stroke="#B42318"]', h('wear')), wearD = wearPath.getAttribute('d');

    function badge(state) { return '<span style="padding: 3px 10px; border-radius: 999px; background: ' + BADGE[state][0] + '; color: ' + BADGE[state][1] + '; font-size: 13px; font-weight: 700">' + state + '</span>'; }
    function td(text, first, last, mono) {
      return '<td style="padding: ' + (first ? '13px 16px' : (last ? '13px 16px 13px 12px' : '13px 12px')) + (mono ? "; font-family: 'Space Grotesk', sans-serif; font-weight: 500; font-size: 14px" : '') + '">' + text + '</td>';
    }

    function show(id) {
      var b = TECH_BIKES[id];
      h('id').textContent = id;
      h('meta').textContent = b.meta;
      var st = h('state'); st.textContent = b.state; st.style.background = BADGE[b.state][0]; st.style.color = BADGE[b.state][1];
      h('wo').textContent = 'Open work order ' + b.wo;
      h('wo').href = 'tech-work-order.html?wo=' + b.wo;
      if (!b.kpis) {
        ['kpis', 'errors', 'repairs', 'wearlegend', 'wearnote'].forEach(function (k) { h(k).innerHTML = original[k]; });
        wearPath.setAttribute('d', wearD);
      } else {
        h('kpis').innerHTML = b.kpis.map(function (k) {
          return '<div style="background: #FFFFFF; border: 1px solid #E4E7EC; border-radius: 16px; box-shadow: 0 1px 2px rgba(16, 24, 40, 0.05); padding: 18px 20px; display: flex; flex-direction: column; gap: 6px"><span style="font-size: 13px; font-weight: 600; color: #667085">' + k[0] + '</span><span style="font-family: \'Space Grotesk\', sans-serif; letter-spacing: -0.02em; font-weight: 700; font-size: 32px; line-height: 1; font-variant-numeric: tabular-nums">' + k[1] + '</span>' +
            '<span style="font-size: 13px; color: ' + (TONE[k[3]] || '#667085') + (k[3] ? '; font-weight: 600' : '') + '">' + k[2] + '</span></div>';
        }).join('');
        h('errors').innerHTML = b.errors.map(function (e) {
          var status = e[4] ? '<span style="padding: 3px 10px; border-radius: 999px; background: #FEF3F2; color: #B42318; font-size: 13px; font-weight: 700; white-space: nowrap">● Active</span>' : '<span style="padding: 3px 10px; border-radius: 999px; background: #F0F3F8; color: #475467; font-size: 13px; font-weight: 700; white-space: nowrap">✓ Cleared</span>';
          return '<tr style="border-top: 1px solid #E4E7EC">' + td(e[0], true, false, true) + td(e[1]) + td(e[2]).replace('13px 12px"', '13px 12px; text-align: right"') + td(e[3]).replace('13px 12px"', '13px 12px; white-space: nowrap"') + td(status, false, true) + '</tr>';
        }).join('');
        h('repairs').innerHTML = b.repairs.map(function (r) {
          return '<tr style="border-top: 1px solid #E4E7EC">' + td(r[0], true).replace('13px 16px"', '13px 16px; white-space: nowrap"') + td(r[1], false, false, true) + td(r[2]) + td(r[3]) + td(r[4]) + td(badge(r[5]), false, true) + '</tr>';
        }).join('');
        h('wearlegend').textContent = b.wearLegend;
        h('wearnote').textContent = b.wearNote;
        wearPath.setAttribute('d', 'M0 8 L50 16 L100 26 L150 38 L200 52 L250 66 L296 82');
      }
      h('wear').setAttribute('aria-label', 'Battery capacity of ' + h('wearlegend').textContent.replace(' · ', ' is at ').replace('%', ' percent') + '; model average shown as a dashed line');
      notFound.hidden = true;
      result.hidden = false;
    }

    function lookup(q) {
      var key = norm(q).toUpperCase();
      var id = Object.keys(TECH_BIKES).filter(function (k) { return k === key || TECH_BIKES[k].serial === key; })[0];
      if (!id) {
        $('[data-q]', notFound).textContent = q.trim();
        notFound.hidden = false;
        result.hidden = true;
        return;
      }
      input.value = id;
      show(id);
      try { history.replaceState(null, '', '?bike=' + id); } catch (e) { /* file:// pages */ }
    }

    form.addEventListener('submit', function (e) {
      e.preventDefault();
      if (!input.value.trim()) { toast('Type a serial number or bike ID'); input.focus(); return; }
      lookup(input.value);
    });
    function closeScanner() {
      clearTimeout(scanTimer);
      scanner.hidden = true;
      scanBtn.setAttribute('aria-expanded', 'false');
    }
    scanBtn.addEventListener('click', function () {
      if (!scanner.hidden) { closeScanner(); return; }
      scanner.hidden = false;
      scanBtn.setAttribute('aria-expanded', 'true');
      scanTimer = setTimeout(function () {
        closeScanner();
        lookup('MB-2026-061');
        toast('QR code read · MB-2026-061');
      }, 1800);
    });
    $('[data-scan-cancel]').addEventListener('click', function () { closeScanner(); scanBtn.focus(); });

    lookup(params.get('bike') || 'MB-2026-042');
  }

  function initTechIntervention() {
    var id = TECH_ORDERS[params.get('wo')] ? params.get('wo') : 'T-0193';
    var o = TECH_ORDERS[id];
    var form = $('#intervention'), notes = $('#i-notes'), help = $('#i-notes-help'), helpText = help.textContent;
    var saveBtn = $('[data-save]'), next = $('[data-next]'), dialog = $('#confirm'), done = $('[data-done]');
    var opts = $$('[data-opt]');

    document.title = 'Log intervention · ' + id + ' · KinetiQ';
    $$('[data-i="wo"]').forEach(function (el) { el.textContent = id; });
    $$('[data-i="bike"]').forEach(function (el) { el.textContent = o.bike; });
    $$('[data-i="back"]').forEach(function (el) { el.href = 'tech-work-order.html?wo=' + id; });
    $('[data-i="meta"]').textContent = o.model + ' · ' + o.zone;
    $('[data-i="historylink"]').href = 'tech-bike-history.html?bike=' + o.bike;
    $('#confirm-title').textContent = 'Set ' + o.bike + ' to Available?';
    $('#confirm-text').textContent = 'The bike goes back to the booking pool and the live map, and work order ' + id + ' is closed. The repair record can\'t be edited after it is saved.';
    if (id !== 'T-0193') {
      $$('[data-actions] input').forEach(function (c) { c.checked = false; });
      $('#i-parts').value = '';
      notes.value = '';
      $$('fieldset')[1].querySelector('label').hidden = true;
    }

    function choice() { return $('input[name="next"]:checked').value; }
    function paintChoice() {
      var available = choice() === 'Available';
      opts.forEach(function (l) {
        var on = $('input', l).checked;
        l.style.border = on ? '2px solid #2563EB' : '1px solid #D0D5DD';
      });
      next.textContent = available ? 'Available' : 'In maintenance · keep';
      saveBtn.textContent = available ? 'Save and set Available' : 'Save progress';
      dialog.hidden = true;
    }
    opts.forEach(function (l) { $('input', l).addEventListener('change', paintChoice); });

    function notesError(on) {
      notes.style.borderColor = on ? '#B42318' : '';
      notes.setAttribute('aria-invalid', on ? 'true' : 'false');
      help.textContent = on ? '⚠ Add intervention notes before saving.' : helpText;
      help.style.color = on ? '#B42318' : '';
      help.style.fontWeight = on ? '600' : '';
    }
    notes.addEventListener('input', function () { if (notes.value.trim()) notesError(false); });

    function actions() { return $$('[data-actions] input:checked').map(function (c) { return c.value; }); }
    function finish(available) {
      form.hidden = true;
      var title = $('[data-done-title]');
      if (available) {
        techState('resolved', id);
        title.textContent = '✓ ' + o.bike + ' is Available';
        $('[data-done-text]').textContent = 'Repair record added to the lifecycle log · work order ' + id + ' resolved · the bike is bookable again.';
      } else {
        title.textContent = '✓ Progress saved to ' + id;
        $('[data-done-text]').textContent = o.bike + ' stays In maintenance. Your notes are in the lifecycle log.';
      }
      done.hidden = false;
      title.focus();
      toast(available ? o.bike + ' set to Available' : 'Progress saved · ' + o.bike + ' stays In maintenance');
    }

    form.addEventListener('submit', function (e) {
      e.preventDefault();
      if (!actions().length) { toast('Tick what you did, or choose Other'); $('[data-actions] input').focus(); return; }
      if (!notes.value.trim()) { notesError(true); notes.focus(); return; }
      if (choice() !== 'Available') { finish(false); return; }
      var time = $('#i-time').value, parts = $('#i-parts').value.trim();
      $('[data-summary]', dialog).innerHTML = '';
      [actions().join(', '), parts ? 'Parts: ' + parts : 'No parts used', time ? 'Time spent: ' + time + ' h' : ''].forEach(function (t) {
        if (!t) return;
        var li = document.createElement('li'); li.textContent = t; $('[data-summary]', dialog).appendChild(li);
      });
      $('[data-warn]', dialog).hidden = $('[data-testride]').checked;
      dialog.hidden = false;
      dialog.scrollIntoView({ block: 'center', behavior: 'smooth' });
      $('#confirm-title').focus();
    });
    $('[data-cancel]', dialog).addEventListener('click', function () { dialog.hidden = true; saveBtn.focus(); });
    $('[data-confirm]', dialog).addEventListener('click', function () { finish(true); });
  }

  /* =====================================================================
     Rider app (rider-*.html)
     ===================================================================== */
  var RIDER_BADGE = { 'Available': ['#F0FDF4', '#15803D'], 'In use': ['#EFF4FF', '#2563EB'], 'In maintenance': ['#FFFBEB', '#B45309'], 'Retired': ['#F0F3F8', '#475467'] };
  function riderRange(battery) { return Math.round(battery * 0.62); }

  function initRiderPair() {
    var views = {};
    $$('[data-view]').forEach(function (v) { views[v.getAttribute('data-view')] = v; });
    var controls = $$('[aria-label="Preview state"] button');
    var manual = $('#manual'), toggle = $('[data-manual-toggle]'), codeInput = $('#bikecode'), status = $('[data-scan-status]');
    var CONTROL_CODE = ['', 'MB-2026-074', 'MB-2026-999', 'MB-2026-023', 'MB-2026-061'];
    var autoScan;

    function syncControls(i) { controls.forEach(function (b, j) { paintPill(b, j === i); }); }
    function show(view) {
      Object.keys(views).forEach(function (k) { views[k].hidden = k !== view; });
      clearTimeout(autoScan);
    }
    function openManual(on) {
      manual.hidden = !on;
      toggle.setAttribute('aria-expanded', on ? 'true' : 'false');
      if (on) codeInput.focus();
    }
    function scan() {
      show('scan');
      status.textContent = 'Looking for a QR code…';
      syncControls(0);
    }
    function result(code) {
      var b = RIDER_BIKES[code];
      if (b && b.state === 'Available') {
        $('[data-b="id"]').textContent = code;
        $('[data-b="meta"]').textContent = b.model + ' · ' + b.hub;
        $('[data-b="battery"]').textContent = b.battery + '%';
        $('[data-b="range"]').textContent = riderRange(b.battery) + ' km';
        $('[data-b="battery"]').style.color = b.battery < 20 ? '#B42318' : '';
        $('[data-start]').href = 'rider-ride.html?bike=' + code;
        show('found');
        syncControls(1);
        return;
      }
      var title = $('#err-title'), text = $('[data-e="text"]'), bikeRow = $('[data-e="bike"]');
      bikeRow.hidden = !b;
      if (!b) {
        title.textContent = '✕ Code not recognised';
        text.textContent = '“' + code + '” isn\'t a KinetiQ bike. Check the code printed under the QR and try again.';
      } else {
        var st = $('[data-e="state"]');
        $('[data-e="id"]').textContent = code;
        st.textContent = b.state; st.style.background = RIDER_BADGE[b.state][0]; st.style.color = RIDER_BADGE[b.state][1];
        title.textContent = b.state === 'In maintenance' ? '✕ Bike in maintenance' : '✕ Bike unavailable';
        text.textContent = {
          'In use': 'Another rider is using this bike. Pick another one at the hub.',
          'In maintenance': 'This bike is being repaired and can\'t be ridden. Pick another bike nearby.',
          'Retired': 'This bike is no longer in the fleet. Pick another bike nearby.'
        }[b.state];
      }
      show('error');
      syncControls(b ? (b.state === 'In use' ? 3 : 4) : 2);
    }

    controls.forEach(function (btn, i) {
      btn.addEventListener('click', function () { if (i === 0) scan(); else result(CONTROL_CODE[i]); });
    });
    toggle.addEventListener('click', function () { openManual(manual.hidden); });
    manual.addEventListener('submit', function (e) {
      e.preventDefault();
      var code = codeInput.value.trim().toUpperCase();
      if (!code) { toast('Type the code printed under the QR'); codeInput.focus(); return; }
      result(code);
    });
    $$('[data-rescan]').forEach(function (b) { b.addEventListener('click', function () { openManual(false); scan(); }); });
    $('[data-retype]').addEventListener('click', function () { scan(); openManual(true); });

    /* The camera "finds" a bike a few seconds after the screen opens. */
    autoScan = setTimeout(function () {
      if (!manual.hidden) return;
      result('MB-2026-074');
      toast('QR code read · MB-2026-074');
    }, 3000);
  }

  function initRiderRide() {
    var code = RIDER_BIKES[params.get('bike')] ? params.get('bike') : 'MB-2026-074';
    var r = function (k) { return $$('[data-r="' + k + '"]'); };
    var chip = $('[data-live-chip]'), banner = $('[data-conn]'), sheet = $('[data-sheet]'), endBtn = $('[data-end]');
    var connBtns = $$('[aria-label="Connection"] button'), batBtns = $$('[aria-label="Battery"] button');
    var bike = RIDER_BIKES[code];
    var s = { speed: 18, dist: 2.6, start: Date.now() - 12 * 60000, battery: bike.battery < 20 ? bike.battery : 87, conn: 'live' };
    var CONN = {
      live: { bg: '#F0FDF4', fg: '#15803D', chip: 'Live' },
      stale: { bg: '#FFFBEB', fg: '#B45309', chip: '⚠ Out of date', banner: '⚠ Data out of date · last update 40 s ago. Showing the last known values.' },
      offline: { bg: '#FEF3F2', fg: '#B42318', chip: '✕ Offline', banner: '✕ No connection. Your ride continues and the data syncs when you are back online.' }
    };
    var resume, tick;

    r('bike').forEach(function (el) { el.textContent = code; });
    $('[data-r="endednote"]').textContent = code + ' is locked and back at ' + bike.hub + '.';

    function mins() { return Math.floor((Date.now() - s.start) / 60000); }
    function render() {
      var c = CONN[s.conn], low = s.battery < 20, live = s.conn === 'live';
      r('speed')[0].textContent = Math.round(s.speed);
      r('battery')[0].textContent = s.battery + '%';
      r('range')[0].firstChild.textContent = riderRange(s.battery);
      r('time').forEach(function (el) { el.textContent = mins() + ' min'; });
      r('dist').forEach(function (el) { el.textContent = s.dist.toFixed(1) + ' km'; });
      var bar = r('bar')[0];
      bar.style.width = s.battery + '%';
      bar.style.background = low ? '#B42318' : '#22A05A';
      var note = r('batnote')[0];
      note.textContent = low ? '⚠ Low battery · end soon' : 'Enough for this trip';
      note.style.color = low ? '#B42318' : '';
      note.style.fontWeight = low ? '700' : '';
      [r('speed')[0], r('battery')[0], r('range')[0]].forEach(function (el) { el.style.color = live ? (el === r('battery')[0] && low ? '#B42318' : '') : '#667085'; });
      chip.style.background = c.bg; chip.style.color = c.fg;
      chip.innerHTML = (live ? '<span style="width: 8px; height: 8px; border-radius: 50%; background: #22A05A"></span>' : '') + c.chip;
      banner.hidden = live;
      if (!live) { banner.textContent = c.banner; banner.style.background = c.bg; banner.style.color = c.fg; }
    }

    function setConn(conn) {
      s.conn = conn;
      clearTimeout(resume);
      connBtns.forEach(function (b, i) { paintPill(b, ['live', 'stale', 'offline'][i] === conn); });
      if (conn !== 'live') {
        resume = setTimeout(function () { setConn('live'); toast('Connection restored · live data resumed'); }, 10000);
      }
      render();
    }
    connBtns.forEach(function (b, i) { b.addEventListener('click', function () { setConn(['live', 'stale', 'offline'][i]); }); });
    exclusiveGroup(batBtns, function (i) { s.battery = i ? 14 : 87; render(); });
    if (s.battery < 20) batBtns.forEach(function (b, i) { paintPill(b, i === 1); });

    tick = setInterval(function () {
      if (s.conn !== 'live') return;
      s.speed = Math.max(12, Math.min(25, s.speed + (Math.random() * 4 - 2)));
      s.dist += s.speed * 1.5 / 3600;
      render();
    }, 1500);

    function closeSheet() { sheet.hidden = true; endBtn.focus(); }
    endBtn.addEventListener('click', function () {
      render();
      sheet.hidden = false;
      $('#end-title').focus();
    });
    $('[data-end-cancel]').addEventListener('click', closeSheet);
    sheet.addEventListener('keydown', function (e) { if (e.key === 'Escape') closeSheet(); });
    $('[data-end-confirm]').addEventListener('click', function () {
      clearInterval(tick); clearTimeout(resume);
      sheet.hidden = true;
      $('[data-view="ride"]').hidden = true;
      $('[data-view="ended"]').hidden = false;
      chip.hidden = true;
      $('[data-r="enddist"]').textContent = s.dist.toFixed(1) + ' km';
      $('[data-r="endtime"]').textContent = mins() + ' min';
      $('[data-r="endco2"]').textContent = (s.dist * 0.12).toFixed(1) + ' kg';
      $('#ended-title').focus();
      toast('Ride ended · ' + code + ' locked');
    });
    render();
  }

  function initRiderImpact() {
    var p = function (k) { return $('[data-p="' + k + '"]'); };
    function tree(fill) {
      var paint = fill === 'full' ? 'fill="#15803D"' : (fill === 'part' ? 'fill="#15803D" fill-opacity="0.35"' : 'fill="none" stroke="#98A2B3" stroke-width="1.5"');
      return '<svg aria-hidden="true" width="40" height="40" viewBox="0 0 24 24"><path d="M12 2 5 12h4l-3 5h12l-3-5h4Z" ' + paint + ' stroke-linejoin="round"></path><path d="M12 17v5" stroke="' + (fill === 'none' ? '#98A2B3' : '#15803D') + '" stroke-width="2" stroke-linecap="round"></path></svg>';
    }
    function render(i) {
      var d = RIDER_PERIODS[i];
      p('co2').textContent = d.co2;
      p('label').textContent = d.label;
      p('delta').textContent = d.delta;
      p('delta').style.color = d.delta.charAt(0) === '▲' ? '#15803D' : '#667085';
      p('treecount').textContent = d.trees;
      p('car').textContent = d.km;
      p('dist').textContent = d.km;
      p('trips').textContent = d.trips;
      var html = '';
      for (var t = 0; t < 6; t++) html += tree(t + 1 <= d.trees ? 'full' : (t < d.trees ? 'part' : 'none'));
      p('trees').innerHTML = html;
      p('trees').setAttribute('aria-label', 'About ' + d.trees + ' trees');
    }
    exclusiveGroup($$('[aria-label="Period"] button'), render);
    render(0);
  }
})();
