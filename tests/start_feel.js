// One-tap Start, the length that is remembered, and the quiet "What did you do?" note after a focus (PLAN.md 11.2 and 11.4 item 3).
// Run in a session that has Playwright, not in CI:  node tests/start_feel.js   (ASSETS=/path/to/app/assets to try another copy of the page)
// It loads index.html with a stub Android bridge that remembers the prefs, the open session and its memo, and clicks like a person would.
var path = require('path');
var pw;
try { pw = require('playwright'); } catch (e) { console.log('start_feel: Playwright is not installed here, skipped (it runs in the cloud session, not in CI)'); process.exit(0); }
var ASSETS = process.env.ASSETS || path.join(__dirname, '..', 'app', 'assets');

var STUB = '(' + function () {
  var calls = [], prefs = {}, sess = [], open = null, last = null, sid = 0;
  window.__calls = calls;
  var card = {id: 21, title: 'Write report'};
  function ended(s) { return s.status === 'done' || s.status === 'stopped'; }
  function line(s) { return ended(s) ? '6 Dec 14:05 · 1 min' + (s.memo ? ' · ' + s.memo : '') : ''; }
  window.__finish = function () { // a countdown reaches its target while the page is open
    var s = sess[0]; s.status = 'done'; s.active = 600;
    last = {id: open.id, card: open.card, title: open.title, status: 'done', countdown: true, active: 600, ended: Date.now(), memo: ''};
    open = null;
  };
  window.Android = {
    version: function () { return 'test'; }, dark: function () { return false; }, density: function () { return 100; },
    board: function () {
      var n = sess.length, secs = 0; sess.forEach(function (s) { if (ended(s)) secs += s.active; });
      var c = {id: 21, title: card.title}; if (n) { c.sessN = n; c.sessS = secs; }
      return JSON.stringify({name: 'Test', columns: [{id: 1, name: 'Later', role: 'backlog', cards: []}, {id: 2, name: 'Doing', role: 'active', cards: [c]},
        {id: 3, name: 'Waiting', role: 'blocked', cards: []}, {id: 4, name: 'Finished', role: 'done', cards: []}], families: [], today: {finished: 0, focusSecs: 0, sessions: n}});
    },
    timerState: function () { return JSON.stringify({open: open, uncertain: [], last: last}); },
    startTimer: function (c, m, n) {
      calls.push(['startTimer', +c, m, n]);
      var id = ++sid;
      open = {id: id, card: +c, title: card.title, countdown: m === 'countdown', planned: n * 60, status: 'active', active: 0};
      sess.unshift({id: id, started: Date.now(), active: 0, status: 'active', memo: '', countdown: m === 'countdown'});
      return '' + id;
    },
    stopTimer: function () {
      calls.push(['stopTimer']);
      if (!open) return false;
      var s = sess[0]; s.status = 'stopped'; s.active = 90;
      last = {id: open.id, card: open.card, title: open.title, status: 'stopped', countdown: open.countdown, active: 90, ended: Date.now(), memo: ''};
      open = null; return true;
    },
    setMemo: function (id, t) { calls.push(['setMemo', +id, t]); sess.forEach(function (s) { if (s.id === +id) s.memo = t; }); if (last && last.id === +id) last.memo = t; return true; },
    cardSessions: function () { return JSON.stringify(sess.map(function (s) { return {id: s.id, started: s.started, active: s.active, status: s.status, planned: 1200, countdown: s.countdown, corrected: false, memo: s.memo, line: line(s)}; })); },
    focusLast: function () { return prefs.focus_last || '20'; },
    setFocusLast: function (v) { calls.push(['setFocusLast', v]); prefs.focus_last = v; return true; },
    memoAsked: function () { return prefs.memo_asked || '0'; },
    setMemoAsked: function (v) { prefs.memo_asked = v; return true; },
    startBreak: function () { calls.push(['startBreak']); return true; },
    freeState: function () { return '{"kind":"none"}'; },
    haptic: function () {}, undo: function () { return false; }
  };
}.toString() + ')();';

var rows = [], fails = 0;
function row(c, expected, got, ok) { rows.push([c, expected, got, ok ? 'ok' : 'FAIL']); if (!ok) fails++; }
function sleep(ms) { return new Promise(function (r) { setTimeout(r, ms); }); }
async function calls(page) { return page.evaluate(function () { return window.__calls.map(function (c) { return c.join(','); }); }); }
async function texts(page, sel) { return page.evaluate(function (s) { return Array.prototype.map.call(document.querySelectorAll(s), function (e) { return e.textContent; }); }, sel); }
async function tick(page) { await page.evaluate(function () { tick(); }); await sleep(150); }
async function noteText(page) { return page.evaluate(function () { var n = document.getElementById('wnote'); return n.hidden ? '' : n.textContent; }); }

(async function () {
  var browser = await pw.chromium.launch();
  var ctx = await browser.newContext({viewport: {width: 412, height: 915}, hasTouch: true, isMobile: true});
  var page = await ctx.newPage();
  await page.addInitScript(STUB);
  page.on('pageerror', function (e) { console.log('page error: ' + e.message); });
  await page.goto('file://' + path.join(ASSETS, 'index.html'));
  await sleep(200);

  var btn = await texts(page, '.dcard .sb.primary');
  row('Doing card: the Start label', 'Start 20 min', btn[0], btn[0] === 'Start 20 min');
  var aria = await page.evaluate(function () { return document.querySelector('.dcard .sb.primary').getAttribute('aria-label'); });
  row('Doing card: Start has a full name', 'Start focus 20 min on Write report', aria, aria === 'Start focus 20 min on Write report');
  var ol = await page.evaluate(function () { var b = document.querySelector('.dcard .sb.quiet'); var r = b.getBoundingClientRect(); return b.textContent + ' ' + Math.round(r.height); });
  row('Doing card: the Other length link is 48 px high', 'Other length 48', ol, /^Other length (4[89]|[5-9]\d)/.test(ol));

  // one tap: starts at once, no dialog
  await page.click('.dcard .sb.primary'); await sleep(200);
  var c = await calls(page), dlgShown = await page.evaluate(function () { return !document.getElementById('dlg').hidden || !!document.querySelector('.dcard .choices'); });
  row('one tap on "Start 20 min"', 'startTimer(21,countdown,20) and no dialog', c.join(' ') + (dlgShown ? ', a dialog or choice is open' : ', no dialog'), c[0] === 'startTimer,21,countdown,20' && !dlgShown);
  var run = await texts(page, '.dsess');
  row('while it runs the card says which session this is', 'Session 1 on this card', run[0], run[0] === 'Session 1 on this card');

  // stop: the quiet note, Skip leaves the plain line
  await page.click('.dcard >> text=Stop'); await tick(page);
  var nt = await noteText(page);
  row('after Stop the quiet note asks', 'What did you do? with Save and Skip, no Break (not a finished countdown)', nt, /What did you do\?/.test(nt) && /Save/.test(nt) && /Skip/.test(nt) && !/Break/.test(nt));
  var focusedIn = await page.evaluate(function () { return document.activeElement && document.activeElement.tagName; });
  row('the note does not take focus by itself', 'not an input', focusedIn, focusedIn !== 'INPUT');
  await page.click('#wnote .q'); await sleep(100);
  var inField = await page.evaluate(function () { return document.activeElement && document.activeElement.tagName === 'INPUT'; });
  row('touching the question puts the cursor in the field', 'the field has focus', inField ? 'the field has focus' : 'no focus', inField);
  await page.click('#wnote >> text=Skip'); await sleep(100);
  await page.click('.dmain'); await sleep(200);
  var lg = await texts(page, '#sSess .srow span');
  row('Skip leaves the plain log line', '6 Dec 14:05 · 1 min', lg[0], lg[0] === '6 Dec 14:05 · 1 min');
  await page.click('#sClose'); await sleep(100);
  var cnt = await texts(page, '.dcard .ses');
  row('the card says how many sessions it has had', '1 session · 1 min', cnt[0], cnt[0] === '1 session · 1 min');
  var lab = await page.evaluate(function () { return document.querySelector('.dmain').getAttribute('aria-label'); });
  row('the screen reader label has the count', 'contains "1 session"', lab, /1 session/.test(lab));
  var td = await texts(page, '.today');
  row('the today line counts sessions', 'Today: 1 session', td[0], td[0] === 'Today: 1 session');

  // Other length -> 50, starts and is remembered
  await page.click('.dcard .sb.quiet'); await sleep(150);
  var ch = await texts(page, '.dcard .choices .sb');
  row('Other length shows the four lengths', '10 min,20 min,50 min,Stopwatch', ch.join(','), ch.join(',') === '10 min,20 min,50 min,Stopwatch');
  await page.click('.dcard .choices >> text=50 min'); await sleep(200);
  c = await calls(page);
  row('choosing 50 starts it and saves the length', 'startTimer(21,countdown,50) then setFocusLast(50)', c.slice(-2).join(' '), c.slice(-2).join(' ') === 'startTimer,21,countdown,50 setFocusLast,50');
  await page.click('.dcard >> text=Stop'); await tick(page);
  var btn2 = await texts(page, '.dcard .sb.primary');
  row('the next Start says the length used last', 'Start 50 min', btn2[0], btn2[0] === 'Start 50 min');

  // Save writes the memo, which then shows in the Log
  nt = await noteText(page);
  await page.fill('#wnote input', 'drafted the intro');
  await page.click('#wnote >> text=Save'); await sleep(200);
  c = await calls(page);
  row('Save sends the memo of that session', 'setMemo(2, drafted the intro)', c[c.length - 1], c[c.length - 1] === 'setMemo,2,drafted the intro');
  await page.click('.dmain'); await sleep(200);
  lg = await texts(page, '#sSess .srow span');
  row('the Log shows the memo', '6 Dec 14:05 · 1 min · drafted the intro', lg[0], lg[0] === '6 Dec 14:05 · 1 min · drafted the intro');
  await page.click('#sClose'); await sleep(100);

  // stopwatch remembered
  await page.click('.dcard .sb.quiet'); await sleep(150);
  await page.click('.dcard .choices >> text=Stopwatch'); await sleep(200);
  await page.click('.dcard >> text=Stop'); await tick(page);
  await page.click('#wnote >> text=Skip'); await sleep(100);
  btn2 = await texts(page, '.dcard .sb.primary');
  row('after Stopwatch the Start label follows', 'Start stopwatch', btn2[0], btn2[0] === 'Start stopwatch');
  aria = await page.evaluate(function () { return document.querySelector('.dcard .sb.primary').getAttribute('aria-label'); });
  row('and its name', 'Start focus stopwatch on Write report', aria, aria === 'Start focus stopwatch on Write report');

  // a countdown that reaches its target offers the break in the same note
  await page.click('.dcard .sb.quiet'); await sleep(150);
  await page.click('.dcard .choices >> text=10 min'); await sleep(200);
  await page.evaluate(function () { window.__finish(); }); await tick(page);
  nt = await noteText(page);
  row('a finished countdown: the note says 10 min done and offers Break 5 min', '10 min done. What did you do? ... Break 5 min', nt, /^10 min done\. What did you do\?/.test(nt) && /Break 5 min/.test(nt));
  await page.click('#wnote >> text=Break 5 min'); await sleep(100);
  c = await calls(page);
  row('Break 5 min starts the break', 'startBreak', c[c.length - 1], c[c.length - 1] === 'startBreak');

  await browser.close();
  var w = rows.reduce(function (m, r) { return Math.max(m, r[0].length); }, 0);
  rows.forEach(function (r) { console.log('[start] ' + (r[0] + new Array(w + 1).join(' ')).slice(0, w) + '  ' + r[1] + '  ->  ' + r[2] + '  ' + r[3]); });
  console.log(rows.length + ' cases, ' + fails + ' not as expected');
  process.exit(fails ? 1 : 0);
})();
