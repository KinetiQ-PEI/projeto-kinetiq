/* KinetiQ mockups — WCAG 2.2 AA corrections for the technician flow and the rider app (loaded after a11y.js).
   IDs refer to the audit matrix (A21–A30). */
(function () {
  'use strict';
  var $ = function (s, r) { return (r || document).querySelector(s); };
  var $$ = function (s, r) { return Array.prototype.slice.call((r || document).querySelectorAll(s)); };
  function onShow(el, fn) {
    new MutationObserver(function () { if (!el.hidden) fn(); }).observe(el, { attributes: true, attributeFilter: ['hidden'] });
  }
  function lost() { var a = document.activeElement; return !a || a === document.body || !!a.closest('[hidden]'); }
  function focusOn(el) { if (!el) return; if (!el.hasAttribute('tabindex')) el.setAttribute('tabindex', '-1'); el.focus(); }

  /* 2.4.11 Focus Not Obscured + 2.4.3 Focus Order, A21: the "End ride?" sheet is modal (aria-modal), but Tab left it and landed
     on buttons hidden behind the dark overlay. Everything outside the sheet is now inert while it is open. */
  var sheet = $('[data-sheet]');
  if (sheet) {
    new MutationObserver(function () {
      var open = !sheet.hidden;
      $$('[data-phone] > *, [data-mock], .kq-skip').forEach(function (el) { if (el !== sheet) el.inert = open; });
      /* app.js moves focus while the page is still inert, so finish the move here: back to End ride, or to the summary. */
      if (!open && lost()) { var ended = $('#ended-title'); focusOn(ended && !ended.closest('[hidden]') ? ended : $('[data-end]')); }
    }).observe(sheet, { attributes: true, attributeFilter: ['hidden'] });
  }

  /* 3.3.1 Error Identification / 3.3.3 Error Suggestion, A22: empty searches and an empty intervention only showed a toast.
     Field-level message (same .kq-field-error as the bike registration form), aria-invalid and focus on the field. */
  function err(input, text, after) {
    var id = input.id + '-error', el = document.getElementById(id);
    if (!text) { input.removeAttribute('aria-invalid'); input.removeAttribute('aria-describedby'); if (el) el.remove(); return; }
    if (!el) { el = document.createElement('span'); el.id = id; el.className = 'kq-field-error'; (after || input).after(el); }
    el.innerHTML = '<svg aria-hidden="true" width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5"><circle cx="12" cy="12" r="10"></circle><path d="M12 7v6M12 17h.01"></path></svg>';
    el.appendChild(document.createTextNode(text));
    if (input.tagName !== 'FIELDSET') input.setAttribute('aria-invalid', 'true');
    input.setAttribute('aria-describedby', id);
  }
  function requireField(formSel, inputSel, text) {
    var form = $(formSel), input = $(inputSel);
    if (!form || !input) return;
    form.addEventListener('submit', function (e) {
      if (input.value.trim()) { err(input); return; }
      e.preventDefault(); e.stopImmediatePropagation();
      err(input, text); input.focus();
    }, true);
    input.addEventListener('input', function () { if (input.value.trim()) err(input); });
  }
  requireField('#lookup', '#hsearch', 'Enter a serial number (FR-…) or a bike ID (MB-…), for example MB-2026-042.');
  requireField('#manual', '#bikecode', 'Enter the code printed under the QR, for example MB-2026-074.');
  var intervention = $('#intervention');
  if (intervention) {
    var group = $('[data-actions]').closest('fieldset'), boxes = $$('[data-actions] input');
    group.id = group.id || 'i-actions';
    intervention.addEventListener('submit', function (e) {
      if (boxes.some(function (b) { return b.checked; })) { err(group); return; }
      e.preventDefault(); e.stopImmediatePropagation();
      err(group, 'Tick at least one action. Choose Other and describe it in the notes if it is not listed.', $('[data-actions]'));
      boxes[0].focus();
    }, true);
    boxes.forEach(function (b) { b.addEventListener('change', function () { if (b.checked) err(group); }); });
  }

  /* 1.4.1 Use of Color, A23: a bike with a low battery in "Bike found" was shown only in red. Same "LOW" tag as the tables. */
  $$('[data-b="battery"]').forEach(function (el) {
    function mark() {
      if (parseInt(el.textContent, 10) <= 15 && !$('.kq-low', el)) { var s = document.createElement('span'); s.className = 'kq-low'; s.textContent = 'Low'; el.appendChild(s); }
    }
    mark();
    new MutationObserver(mark).observe(el, { childList: true });
  });

  /* 2.4.3 Focus Order, A25: when the content swaps (rider pairing views, Claim in the work order list), focus fell back to the
     top of the page. It now moves to the new content. */
  $$('[data-phone] [data-view]').forEach(function (view) {
    var target = { scan: $('main h2', view.closest('[data-phone]')), found: $('#found-title'), error: $('#err-title') }[view.getAttribute('data-view')];
    onShow(view, function () { if (lost()) focusOn(target); });
  });
  /* 4.1.3 Status Messages, A26: results shown by un-hiding a role=status/alert section were not reliably announced.
     Focus now carries the rider results, so those roles go; the bike history lookup uses a live region that always exists. */
  var found = $('#found-title'); if (found) found.removeAttribute('role');
  var errView = $('[data-view="error"]'); if (errView) errView.removeAttribute('role');
  var live = document.createElement('div');
  live.className = 'kq-sr'; live.setAttribute('role', 'status'); live.setAttribute('aria-live', 'polite');
  document.body.appendChild(live);
  function say(text) { live.textContent = ''; setTimeout(function () { live.textContent = text; }, 60); }
  var notFound = $('[data-notfound]');
  if (notFound) {
    notFound.removeAttribute('role');
    onShow(notFound, function () { say(notFound.innerText.replace(/\s+/g, ' ').trim()); });
    var result = $('[data-result]');
    $('#lookup').addEventListener('submit', function () {
      setTimeout(function () { if (!result.hidden) say('Showing the history of ' + $('[data-h="id"]').textContent + '.'); }, 0);
    });
  }

  /* 4.1.2 Name, Role, Value, A27: the inline confirmation in Log intervention had role="alertdialog" but is a panel on the page,
     not a dialog (same fix as Retire in A12). */
  var confirm = $('#confirm[role="alertdialog"]'); if (confirm) confirm.setAttribute('role', 'region');

  /* 2.4.4 Link Purpose / 2.4.6 Labels, A28: the table had seven actions named only "Claim" or "Open". The name now says which work order. */
  var tbody = $('section[aria-label="Work orders"] tbody');
  if (tbody) {
    var name = function () {
      $$('tr[data-wo]', tbody).forEach(function (tr) {
        var id = tr.getAttribute('data-wo');
        $$('[data-claim]', tr).forEach(function (b) { b.setAttribute('aria-label', 'Claim ' + id); });
        $$('td:last-child a', tr).forEach(function (a) { a.setAttribute('aria-label', 'Open ' + id); });
      });
    };
    name();
    new MutationObserver(name).observe(tbody, { childList: true, subtree: true });
    /* A25: after Claim, focus the new "Open" link in the same row. */
    tbody.addEventListener('click', function (e) {
      var btn = e.target.closest('[data-claim]'); if (!btn) return;
      var tr = btn.closest('tr');
      setTimeout(function () { focusOn($('td:last-child a', tr)); }, 0);
    }, true);
  }

  /* 1.3.1 Info and Relationships / 2.4.6 Headings, A30: rider screens had no level-1 heading (the h1 sits in the review panel,
     which is not part of the app) and the live ride had no heading at all. */
  var phone = $('[data-phone] main');
  if (phone) {
    $$('h2', phone).forEach(function (h) { h.setAttribute('role', 'heading'); h.setAttribute('aria-level', '1'); });
    $$('h3', phone).forEach(function (h) { h.setAttribute('role', 'heading'); h.setAttribute('aria-level', '2'); });
    var ride = $('[data-view="ride"]', phone);
    if (ride) { var h1 = document.createElement('h1'); h1.className = 'kq-sr'; h1.textContent = 'Live ride'; ride.insertBefore(h1, ride.firstChild); }
  }
})();
