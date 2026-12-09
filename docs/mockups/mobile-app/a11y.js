/* KinetiQ mockups — WCAG 2.2 AA corrections (loaded after app.js). */
(function () {
  'use strict';
  /* 2.4.1 Bypass Blocks: "Skip to content" link before the top bar. */
  (function () {
    var main = document.querySelector('main'); if (!main) return;
    if (!main.id) main.id = 'main';
    main.setAttribute('tabindex', '-1'); main.style.outline = 'none';
    var a = document.createElement('a'); a.href = '#' + main.id; a.className = 'kq-skip'; a.textContent = 'Skip to content';
    document.body.insertBefore(a, document.body.firstChild);
  })();
  var $ = function (s, r) { return (r || document).querySelector(s); };
  var $$ = function (s, r) { return Array.prototype.slice.call((r || document).querySelectorAll(s)); };

  /* 2.4.11 Focus Not Obscured: if Tab lands on something hidden under the sticky bar, scroll it into the clear. */
  var bar = $('body > div > header');
  document.addEventListener('focusin', function (e) {
    if (!bar || bar.contains(e.target)) return;
    var r = e.target.getBoundingClientRect(), b = bar.getBoundingClientRect().bottom + 12;
    if (r.top < b) window.scrollBy({ top: r.top - b, behavior: 'auto' });
    else if (r.bottom > window.innerHeight - 12) window.scrollBy({ top: r.bottom - window.innerHeight + 12, behavior: 'auto' });
  });


  /* 4.1.2 Name, Role, Value + 2.1.1 Keyboard: links with href="#" run actions, so they are exposed as buttons and work with Space too. */
  function asButtons(root) {
    $$('a[href="#"]', root).forEach(function (a) { a.setAttribute('role', 'button'); });
  }
  asButtons(document);
  new MutationObserver(function (m) { m.forEach(function (x) { x.addedNodes.forEach(function (n) { if (n.nodeType === 1) asButtons(n.parentNode || n); }); }); })
    .observe(document.body, { childList: true, subtree: true });
  document.addEventListener('keydown', function (e) {
    var a = e.target;
    if ((e.key === ' ' || e.key === 'Spacebar') && a.matches && a.matches('a[role="button"]')) { e.preventDefault(); a.click(); }
  });

  /* 1.4.1 Use of Color: add a text badge next to battery values shown in red. */
  function markLow(root) {
    $$('td', root).forEach(function (td) {
      if (/^\d+%$/.test(td.textContent.trim()) && parseInt(td.textContent, 10) <= 15 && !$('.kq-low', td)) {
        var s = document.createElement('span'); s.className = 'kq-low'; s.textContent = 'Low'; td.appendChild(s);
      }
    });
  }
  markLow(document);
  var tb = $('table tbody');
  if (tb) new MutationObserver(function () { markLow(tb); }).observe(tb, { childList: true, subtree: true });

  /* 4.1.2: row selection now uses aria-current (changed in app.js/app.css); aria-selected is only valid in grids/listboxes. */

  /* 3.3.1 Error Identification / 3.3.3 Error Suggestion: field-level errors on the bike registration form. */
  var reg = $('#register');
  if (reg) {
    var serial = $('#r-serial'), imei = $('#r-imei');
    var imeiMsg = imei.nextElementSibling && imei.nextElementSibling.tagName === 'SPAN' ? imei.nextElementSibling : null;
    function err(input, text) {
      var id = input.id + '-error', el = document.getElementById(id);
      if (!text) { input.removeAttribute('aria-invalid'); if (el) el.remove(); input.removeAttribute('aria-describedby'); return; }
      if (!el) { el = document.createElement('span'); el.id = id; el.className = 'kq-field-error'; input.after(el); }
      el.innerHTML = '<svg aria-hidden="true" width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5"><circle cx="12" cy="12" r="10"></circle><path d="M12 7v6M12 17h.01"></path></svg>';
      el.appendChild(document.createTextNode(text));
      input.setAttribute('aria-invalid', 'true'); input.setAttribute('aria-describedby', id);
    }
    function checkImei() {
      if (!imeiMsg) return;
      var v = imei.value.replace(/\D/g, '');
      imeiMsg.hidden = v.length < 12;  /* only claim "unit found" when there is an ID to check */
    }
    imei.addEventListener('input', function () { checkImei(); if (imei.value.trim()) err(imei); });
    serial.addEventListener('input', function () { if (serial.value.trim()) err(serial); });
    checkImei();
    var submit = $$('button', reg).filter(function (b) { return b.textContent.trim() === 'Register bike'; })[0];
    submit.addEventListener('click', function (e) {
      var bad = [];
      if (!serial.value.trim()) { err(serial, 'Enter the frame serial number, for example FR-26-C-0121.'); bad.push(serial); }
      if (!imei.value.trim()) { err(imei, 'Enter the telemetry unit MAC or IMEI (15 digits).'); bad.push(imei); }
      else if (imei.value.replace(/\D/g, '').length < 12 && !/:/.test(imei.value)) { err(imei, 'This IMEI is too short. It has 15 digits.'); bad.push(imei); }
      if (bad.length) { e.stopImmediatePropagation(); bad[0].focus(); }
    }, true);
    var cancel = $$('button', reg).filter(function (b) { return b.textContent.trim() === 'Cancel'; })[0];
    if (cancel) cancel.addEventListener('click', function () { err(serial); err(imei); setTimeout(checkImei, 0); });
  }

  /* Retire confirmation: explain why the button is disabled (3.3.2 Labels or Instructions). */
  var retire = $('#retire');
  if (retire) {
    var hint = document.createElement('span'); hint.id = 'retire-hint'; hint.className = 'kq-sr';
    hint.textContent = 'The Retire button stays disabled until the bike ID is typed exactly.';
    retire.appendChild(hint);
    $$('button', retire).forEach(function (b) { if (b.textContent.trim() === 'Retire bike') b.setAttribute('aria-describedby', 'retire-hint'); });
    var input = $('#confirmid'); if (input) input.setAttribute('aria-describedby', 'retire-hint');
  }
})();
