// The one card on the screen: start, running, the end of a focus, a break; the card panel, To-do, Back, and how readable it all is (PLAN.md 18).
// Run in a session that has Playwright, not in CI:  node tests/start_feel.js   (ASSETS=/path/to/app/assets to try another copy of the page)
// It loads index.html with a stub Android bridge that moves cards and runs sessions as Java does, and clicks like a person would, once on a
// 390 by 844 screen (light) and once on a 320 by 640 one (dark, the size of the CI emulator).
var path = require('path');
var pw;
try { pw = require('playwright'); } catch (e) { console.log('start_feel: Playwright is not installed here, skipped (it runs in the cloud session, not in CI)'); process.exit(0); }
var ASSETS = process.env.ASSETS || path.join(__dirname, '..', 'app', 'assets');

var STUB = '(' + function () {
  var calls = window.__calls = [], prefs = {}, sess = [], open = null, last = null, sid = 0, nid = 100, brk = 0, snap = null;
  var cols = [{id: 1, name: 'Later', role: 'backlog', cards: [{id: 11, title: 'Call the dentist', note: ''}]},
    {id: 2, name: 'Doing', role: 'active', cards: [{id: 21, title: 'Write report', note: '', next: 'Open the draft and read the last page of it once more'}, {id: 22, title: 'Plan the trip', note: ''}]},
    {id: 3, name: 'Waiting', role: 'blocked', cards: [{id: 31, title: 'Reply from Sam', note: '', waiting: 'Sam', due: 'x', dueIn: -2, dueText: 'was due Tue 22 Dec'}]},
    {id: 4, name: 'Finished', role: 'done', cards: []}];
  function ended(s) { return s.status === 'done' || s.status === 'stopped'; }
  function close(status) {
    var s = sess[0]; s.status = status; s.active = open.active;
    last = {id: open.id, card: open.card, title: open.title, status: status, countdown: open.countdown, active: open.active, ended: Date.now(), memo: ''};
    open = null;
  }
  function add(ci, t, n) { var k = {id: ++nid, title: t, note: n || ''}; cols[ci].cards.unshift(k); return '' + nid; }
  window.__run = function (secs) { open.active = secs; if (open.countdown && secs >= open.planned) close('done'); }; // time passes
  window.Android = {
    version: function () { return 'test'; }, dark: function () { return window.innerWidth < 380; }, density: function () { return 100; },
    board: function () {
      var today = {finished: cols[3].cards.length, focusSecs: 0, sessions: sess.length};
      sess.forEach(function (s) { if (ended(s)) today.focusSecs += s.active; });
      cols.forEach(function (c) { c.cards.forEach(function (k) {
        delete k.sessN; delete k.sessS;
        sess.forEach(function (s) { if (s.card === +k.id) { k.sessN = (k.sessN || 0) + 1; k.sessS = (k.sessS || 0) + (ended(s) ? s.active : 0); } });
      }); });
      return JSON.stringify({name: 'Test', columns: cols, families: [], today: today});
    },
    timerState: function () { return JSON.stringify({open: open, uncertain: [], last: last}); },
    startTimer: function (c, m, n) {
      calls.push(['start', +c, m, n]);
      if (open) return '0';
      var t = ''; cols.forEach(function (q) { q.cards.forEach(function (k) { if (+k.id === +c) t = k.title; }); });
      open = {id: ++sid, card: +c, title: t, countdown: m === 'countdown', planned: n * 60, status: 'active', active: 0};
      sess.unshift({id: sid, card: +c, active: 0, status: 'active', memo: ''}); brk = 0;
      return '' + sid;
    },
    pauseTimer: function () { open.status = 'paused'; return true; }, resumeTimer: function () { open.status = 'active'; return true; },
    stopTimer: function () { calls.push(['stop']); if (!open) return false; close('stopped'); return true; },
    moveCard: function (id, col, i) {
      var k = null; snap = JSON.stringify(cols);
      cols.forEach(function (c) { c.cards = c.cards.filter(function (x) { if (+x.id === +id) { k = x; return false; } return true; }); });
      cols.forEach(function (c) { if (+c.id === +col) { if (i < 0) c.cards.push(k); else c.cards.splice(i, 0, k); } });
      return true;
    },
    shiftCard: function (id, n) {
      snap = JSON.stringify(cols);
      return cols.some(function (c) { return c.cards.some(function (k, i) { if (+k.id !== +id || !c.cards[i + n]) return false; c.cards.splice(i, 1); c.cards.splice(i + n, 0, k); return true; }); });
    },
    undo: function () { if (!snap) return false; cols = JSON.parse(snap); snap = null; return true; },
    editCard: function (id, t, n, x) { calls.push(['edit', +id, t, n, x]); return true; },
    capture: function (t) { return t; }, // the first line, then the rest, as Capture.java gives it
    addToLater: function (t, n) { calls.push(['later', t, n]); return add(0, t, n); }, addCard: function (c, t) { return add(c - 1, t); },
    setDue: function (id, d) { calls.push(['due', +id, d]); return true; }, dueFrom: function () { return ''; }, dueLabel: function () { return 'by Fri 1 Jan'; },
    setMemo: function (id, t) { calls.push(['memo', +id, t]); sess.forEach(function (s) { if (s.id === +id) s.memo = t; }); if (last && last.id === +id) last.memo = t; return true; },
    cardSessions: function (id) {
      return JSON.stringify(sess.filter(function (s) { return s.card === +id; }).map(function (s) {
        return {id: s.id, started: Date.now(), active: s.active, status: s.status, memo: s.memo, line: ended(s) ? 'Thu 24 Dec, 14:05 · ' + Math.floor(s.active / 60) + ' min' + (s.memo ? ' · ' + s.memo : '') : ''};
      }));
    },
    memoAsked: function () { return prefs.memo || '0'; }, setMemoAsked: function (v) { prefs.memo = v; return true; },
    startBreak: function () { calls.push(['break']); brk = Date.now() + 3e5; }, endBreak: function () { brk = 0; }, breakLeft: function () { return Math.max(0, Math.floor((brk - Date.now()) / 1000)); },
    freeState: function () { return '{"kind":"none"}'; }, haptic: function () {}
  };
}.toString() + ')();';

// Every text on the screen now that is smaller than 16 px or has less than 7:1 contrast, and every button lower than 48 px.
var READ = function () {
  function rgb(s) { var c = document.createElement('canvas'); c.width = c.height = 1; var x = c.getContext('2d', {willReadFrequently: true}); x.fillStyle = s; x.fillRect(0, 0, 1, 1); return x.getImageData(0, 0, 1, 1).data; }
  function lum(d) { var a = [0, 1, 2].map(function (i) { var v = d[i] / 255; return v <= .03928 ? v / 12.92 : Math.pow((v + .055) / 1.055, 2.4); }); return .2126 * a[0] + .7152 * a[1] + .0722 * a[2]; }
  function behind(e) { for (; e; e = e.parentElement) { var d = rgb(getComputedStyle(e).backgroundColor); if (d[3] > 250) return d; } return [255, 255, 255]; }
  function shown(e) { var r = e.getBoundingClientRect(); if (r.width < 2 || r.height < 2 || r.top >= innerHeight || r.bottom <= 0) return false; var t = document.elementFromPoint(r.left + r.width / 2, Math.min(innerHeight - 1, Math.max(0, r.top + r.height / 2))); return !!t && (e.contains(t) || t.contains(e)); }
  var bad = [], w = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT), n;
  while ((n = w.nextNode())) {
    var e = n.parentElement, t = n.nodeValue.trim(); if (!t || /SCRIPT|STYLE/.test(e.tagName) || e.id === 'live' || !shown(e) || (e.disabled || e.closest('[aria-hidden=true]'))) continue;
    var s = getComputedStyle(e), a = lum(rgb(s.color)), b = lum(behind(e)), c = (Math.max(a, b) + .05) / (Math.min(a, b) + .05);
    if (parseFloat(s.fontSize) < 16 || c < 7) bad.push(t.slice(0, 20) + ' ' + s.fontSize + ' ' + c.toFixed(1) + ':1');
  }
  Array.prototype.forEach.call(document.querySelectorAll('button,summary,label.dpick'), function (x) { if (shown(x) && x.getBoundingClientRect().height < 48) bad.push(x.textContent.slice(0, 20) + ' ' + Math.round(x.getBoundingClientRect().height) + ' px high'); });
  return bad.join('; ');
};

var rows = [], fails = 0;
function sleep(ms) { return new Promise(function (r) { setTimeout(r, ms); }); }

async function run(browser, w, h) {
  var tag = '[' + w + ']', ctx = await browser.newContext({viewport: {width: w, height: h}, hasTouch: true, isMobile: true}), page = await ctx.newPage(), errs = [];
  page.setDefaultTimeout(4000);
  function is(name, got, want) { var ok = want instanceof RegExp ? want.test(got) : got === want; rows.push([tag + ' ' + name, ok ? 'ok' : 'FAIL: ' + JSON.stringify(got) + ', expected ' + want]); if (!ok) fails++; }
  var last = function () { return page.evaluate(function () { return window.__calls[window.__calls.length - 1].join(','); }); };
  var all = function (sel) { return page.evaluate(function (s) { return Array.prototype.map.call(document.querySelectorAll(s), function (e) { return e.textContent; }).join('|'); }, sel); };
  var pass = async function (secs) { await page.evaluate(function (s) { window.__run(s); tick(); }, secs); await sleep(80); };
  var back = function () { return page.evaluate(function () { return backKey(); }); };
  var readable = async function (what) { is(what + ': every text is 16 px or more at 7:1 or more, every button 48 px or more', await page.evaluate(READ), ''); };
  var inside = async function (what) { is(what + ': nothing runs off the side, and all of it is on the screen', await page.evaluate(function () { var d = document.getElementById('doing'), c = d.querySelector('.onecard'); return (d.scrollWidth > d.clientWidth ? 'wide ' : '') + (c.scrollWidth > c.clientWidth ? 'card wide ' : '') + (d.scrollHeight > d.clientHeight + 1 ? 'scrolls ' + (d.scrollHeight - d.clientHeight) : ''); }), ''); };
  await page.addInitScript(STUB);
  page.on('pageerror', function (e) { errs.push(e.message); });
  await page.goto('file://' + path.join(ASSETS, 'index.html')); await sleep(150);

  // Doing
  is('Doing has one blue button, Start 20 min, on the first card', await all('#doing .sb.primary'), 'Start 20 min');
  is('and its name says on what', await page.evaluate(function () { return document.querySelector('#doing .sb.primary').getAttribute('aria-label'); }), 'Start focus 20 min on Write report');
  is('a late card that waits shows its date and why it has no Start', await page.evaluate(function () { var c = document.querySelectorAll('#doing .dcard')[1]; var l = c.querySelector('.dl'); return l.textContent + '|' + c.querySelectorAll('.sb').length + '|' + (l.scrollWidth > l.clientWidth || l.scrollHeight > l.clientHeight + 1 ? 'cut off' : 'all of it'); }), 'Was due Tue 22 Dec · waiting on Sam|0|all of it');
  is('the links show only what has cards: no "Finished today 0" in the morning', await all('.foot button'), 'Later 1|Waiting 1');
  await readable('Doing');

  // one tap: only this card
  await page.click('#doing .sb.primary'); await sleep(80);
  is('one tap starts 20 minutes, no question', (await last()) + ' ' + await page.evaluate(function () { return document.getElementById('dlg').hidden; }), 'start,21,countdown,20 true');
  is('a running focus shows its card, its first step, the time and three buttons, nothing else', (await all('#doing .t')) + '|' + (await all('#doing .nx')) + '|' + (await all('#dtime')) + '|' + (await all('#doing .sb')), 'Write report|→ Open the draft and read the last page of it once more|20:00|Pause|Stop|Finish ✓');
  is('the time is the largest thing on the screen', await page.evaluate(function () { return parseFloat(getComputedStyle(document.getElementById('dtime')).fontSize) >= 56; }), true);
  is('it says which session this is, and the title says Focus', (await all('.dsub')) + '|' + (await all('#title')), 'left · session 1|Focus');
  await readable('a running focus'); await inside('a running focus');
  await page.click('#doing >> text=Pause'); await sleep(50);
  is('paused: Resume is the blue button', (await all('#doing .sb.primary')) + '|' + (await all('.dsub')), 'Resume|paused · session 1');
  await page.click('#doing >> text=Resume'); await sleep(50);

  // a thought during a focus
  await page.click('#add'); await sleep(100);
  is('To-do during a focus says that the focus keeps running and offers no second Start', (await all('#dlg label.ask')) + '|' + /Start 20 min now/.test(await all('#dlg button')), 'What is there to do? The focus keeps running.|false');
  await page.fill('#dlg_t', 'Buy stamps'); await page.click('#dlg >> text=Close'); await page.click('#add'); await sleep(80);
  is('closed without Save, the words are still there', await page.evaluate(function () { return document.getElementById('dlg_t').value; }), 'Buy stamps');
  await page.keyboard.press('Enter'); await sleep(80);
  is('the thought goes to Later and says where it came from', await last(), 'later,Buy stamps,Noted during a focus on Write report');
  is('and the focus still runs', await all('#title'), 'Focus');

  // a slip, then a real one
  await pass(40); await page.click('#doing >> text=Stop'); await sleep(80);
  is('a focus of less than a minute asks nothing', (await all('#title')) + '|' + (await all('#doing .sb.primary')), 'Doing|Start 20 min');
  await page.click('#doing .sb.primary'); await pass(600); await page.click('#doing >> text=Stop'); await sleep(80);
  is('a focus that was stopped says what was done, never that something is missing', (await all('.dtime')) + '|' + (await all('#doing .sb')), '10 min done|20 min more|Break 5 min|Finish ✓|Back to Doing');
  is('What did you do? does not open the keyboard by itself', await page.evaluate(function () { return document.activeElement.tagName !== 'INPUT'; }), true);
  await readable('the end of a focus'); await inside('the end of a focus');
  await page.fill('#endWords', 'drafted the intro'); await page.click('#doing >> text=Back to Doing'); await sleep(80);
  is('the words are kept whichever button is tapped', await last(), 'memo,2,drafted the intro');
  await page.reload(); await sleep(100);

  // the end of 20 minutes, one more, the break
  await page.click('#doing .sb.primary'); await sleep(50); await pass(1200);
  is('at the end of 20 minutes the same card says so', await all('.dtime'), '20 min done');
  await sleep(100); is('and a screen reader hears it', await all('#live'), '20 min done');
  await page.click('#doing >> text=20 min more'); await sleep(80);
  is('20 min more starts the same card again', (await last()) + '|' + (await all('#title')), 'start,21,countdown,20|Focus');
  await pass(1200); await page.click('#doing >> text=Break 5 min'); await sleep(80);
  is('the break has its own clock and one blue button', (await all('#title')) + '|' + (await all('#dtime')) + '|' + (await all('#doing .sb')), /^Break\|0[45]:\d\d\|Start 20 min\|End the break$/);
  await readable('a break'); await inside('a break');
  await page.click('#doing >> text=End the break'); await sleep(80);
  is('ending the break brings the list back', await all('#title'), 'Doing');

  // the card
  await page.click('#doing .dmain'); await sleep(100);
  is('the card shows its whole first step', await page.evaluate(function () { var a = document.getElementById('sStep'); return a.scrollHeight <= a.clientHeight + 1 && a.scrollWidth <= a.clientWidth; }), true);
  is('the log is one folded line', await page.evaluate(function () { var l = document.getElementById('sLog'); return l.open + ' ' + l.querySelector('summary').textContent; }), 'false Log · 2 sessions · 40 min');
  await readable('the card');
  await page.fill('#sTitle', 'Write the\nreport'); await page.click('#sClose'); await sleep(80);
  is('a title stays one line of text', await page.evaluate(function () { return window.__calls.filter(function (c) { return c[0] === 'edit'; }).pop()[2]; }), 'Write the report');
  await page.click('#doing .dmain'); await sleep(80); await page.click('#sMore'); await sleep(80);
  is('More has the other lengths', await page.evaluate(function () { return Array.prototype.filter.call(document.querySelectorAll('#sFocusBox button'), function (b) { return !b.hidden; }).map(function (b) { return b.textContent; }).join('|'); }), '10 min|50 min|Stopwatch');
  await page.click('#sF50'); await sleep(80);
  is('50 minutes is for this one focus', (await last()) + '|' + (await all('#dtime')), 'start,21,countdown,50|50:00');
  await pass(90);

  // finish from the focus, undo
  await page.click('#doing >> text=Finish'); await sleep(100);
  is('Finish stops the focus and finishes the card without a question', (await last()) + '|' + (await all('#doing .d1 .t')) + '|' + (await all('#swtext')) + '|' + await page.evaluate(function () { return document.getElementById('dlg').hidden; }), 'stop|Plan the trip|Finished|true');
  is('and now there is something finished today', await all('.foot button'), /Finished today 1$/);
  await page.click('#swundo'); await sleep(80);
  is('Undo brings the card back', await all('#doing .d1 .t'), 'Write report');

  // the order (PLAN.md 20): ↓ on the first card, and a held card dragged
  var order=function(){return all('#doing .dcard[data-ci="1"] .t')};
  is('↓ beside Start names the card that comes first', await page.getAttribute('#doing .d1 .down', 'aria-label'), 'Move down: Plan the trip comes first');
  await page.click('#doing .d1 .down'); await sleep(80);
  is('↓ puts the first card second, with Undo', (await order()) + '|' + (await all('#swtext')), 'Plan the trip|Write report|Moved down');
  await page.click('#swundo'); await sleep(80);
  is('Undo puts it back first', await order(), 'Write report|Plan the trip');
  var cdp = await ctx.newCDPSession(page);
  var drag = async function (sel, to, wait) { // a finger on the title of a card, held, then moved to the middle of another one and a little past it
    var a = await page.locator(sel).boundingBox(), b = await page.locator(to).boundingBox(), x = a.x + 40, y = a.y + 14, y2 = b.y + b.height / 2 + (b.y > a.y ? 14 : -14);
    var ev = function (t, yy) { return cdp.send('Input.dispatchTouchEvent', {type: t, touchPoints: t === 'touchEnd' ? [] : [{x: x, y: yy}]}); };
    await ev('touchStart', y); await sleep(wait);
    for (var i = 1; i <= 10; i++) { await ev('touchMove', y + (y2 - y) * i / 10); await sleep(16); }
    var mid = await page.evaluate(function (yy) { // a dashed place, and the card itself under the finger
      var c = document.querySelector('.dragclone'), r = c && c.getBoundingClientRect();
      return document.querySelectorAll('#doing .ph').length + (r ? r.top <= yy && r.bottom >= yy ? ' under the finger' : ' lost' : '');
    }, y2);
    await ev('touchEnd'); await sleep(150);
    return mid;
  };
  var ph = await drag('#doing .d1 .t', '#doing .dcard.slim[data-ci="1"]', 500);
  is('the first card held and dragged under the second becomes the second', ph + '|' + (await order()) + '|' + (await page.evaluate(function () { return document.getElementById('sheet').hidden && !document.querySelector('.dragclone,.ph'); })), '1 under the finger|Plan the trip|Write report|true');
  ph = await drag('#doing .dcard.slim[data-ci="1"] .t', '#doing .d1', 500);
  is('and dragged up it is the first again', ph + '|' + (await order()), '1 under the finger|Write report|Plan the trip');
  ph = await drag('#doing .d1 .t', '#doing .dcard.slim[data-ci="1"]', 60);
  is('without the hold nothing moves: that is scrolling', ph + '|' + (await order()), '0|Write report|Plan the trip');
  var held = page.locator('#doing .dcard[data-ci="2"] .t');
  if (await held.count()) { ph = await drag('#doing .dcard[data-ci="2"] .t', '#doing .d1', 500); is('a card of Waiting on this screen is not dragged', ph + '|' + (await order()), '0|Write report|Plan the trip'); }

  var calls = function () { return page.evaluate(function () { return window.__moved || 0; }); };
  await page.evaluate(function () { var m = Android.moveCard; Android.moveCard = function (a, b, c) { window.__moved = (window.__moved || 0) + 1; return m(a, b, c); }; });
  var press = async function (sel) { var a = await page.locator(sel).boundingBox(), p = [{x: a.x + 40, y: a.y + a.height / 2}]; await cdp.send('Input.dispatchTouchEvent', {type: 'touchStart', touchPoints: p}); await sleep(600); await cdp.send('Input.dispatchTouchEvent', {type: 'touchEnd', touchPoints: []}); await sleep(120); };
  await press('#doing .d1 .t');
  is('a card lifted and put back where it was changes nothing', (await calls()) + '|' + (await order()) + '|' + await page.evaluate(function () { return document.querySelectorAll('.dragclone,.ph').length; }), '0|Write report|Plan the trip|0');
  await press('#doing .d1 .go');
  is('a slow press on Start is never a drag', (await calls()) + '|' + (await page.evaluate(function () { return document.querySelectorAll('.dragclone,.ph').length; })), '0|0');
  if (await page.evaluate(function () { return !!TS.open; })) { await page.evaluate(function () { Android.stopTimer(); tick(); render(); }); await sleep(80); }

  // sharing (PLAN.md 21): the card's words, and one recording as a file
  await page.evaluate(function () {
    Android.voiceNotes = function (id) { return id === 21 ? JSON.stringify([{id: 7, ms: 18400, created: new Date(2026, 11, 25, 14, 5).getTime()}, {id: 8, ms: 125000, created: new Date(2026, 11, 25, 15, 5).getTime()}]) : '[]'; };
    Android.shareCard = function (t, n) { window.__calls.push(['share', t, n]); };
    Android.voiceShare = function (id, t, n) { window.__calls.push(['voiceShare', id, t, n]); };
    openSheet(21);
  }); await sleep(80);
  await page.evaluate(function () { document.getElementById('sNote').value = 'a note'; });
  await page.click('#sShare');
  is('Share on a card sends its title and note as they stand', await last(), 'share,Write report,a note');
  await page.evaluate(function () { document.getElementById('sNote').value = ''; });
  await readable('a card with recordings');
  is('the share buttons are round and 48 px', await page.evaluate(function () { return [].map.call(document.querySelectorAll('#sheet .share'), function (b) { var r = b.getBoundingClientRect(); return r.width + 'x' + r.height + ' ' + getComputedStyle(b).borderRadius + (r.right <= innerWidth ? '' : ' off the side'); }).join(', '); }), '48x48 50%, 48x48 50%, 48x48 50%');
  if (process.env.SHOT) await page.screenshot({path: process.env.SHOT + w + '.png'});
  await page.click('#sVoice .share >> nth=0'); await sleep(50);
  is('Share beside a recording sends that one, once, while it is made', (await last()) + '|' + await page.evaluate(function () { return document.querySelectorAll('#sVoice .share:disabled').length; }), 'voiceShare,7,Write report,Voice note 25 Dec 14:05|2');
  await page.evaluate(function () { onVoice({t: 'sent', ok: true}); });
  is('and then the buttons work again', await page.evaluate(function () { return document.querySelectorAll('#sVoice .share:disabled').length; }), 0);
  await page.evaluate(function () { closeSheet(); }); await sleep(60);

  // a long note (PLAN.md 22): from Say it it goes on in its own window; while one runs, Say it opens that window; words it adds are never lost
  await page.evaluate(function () {
    window.__long = false; Android.voiceStart = function (c) { window.__calls.push(['voiceStart', c]); };
    Android.voiceCancel = function () { window.__calls.push(['voiceCancel']); }; Android.voiceLong = function () { window.__long = true; window.__calls.push(['voiceLong']); };
    Android.voiceShowLong = function () { if (window.__long) window.__calls.push(['voiceShowLong']); return window.__long; };
    listen(0);
  }); await sleep(80);
  await readable('Say it with Long note');
  if (process.env.SHOT) await page.screenshot({path: process.env.SHOT + 'long' + w + '.png'});
  await page.click('#dlg button[aria-label^="Long note"]'); await sleep(50);
  is('Long note in Say it hands the recording over and does not cancel it', (await last()) + '|' + await page.evaluate(function () { return dlgOpen; }), 'voiceLong|false');
  await page.evaluate(function () { listen(0); }); await sleep(50);
  is('Say it while a long note runs opens its window', (await last()) + '|' + await page.evaluate(function () { return dlgOpen; }), 'voiceShowLong|false');
  is('words a long note adds while its card is open and edited stay', await page.evaluate(function () {
    var board = Android.board, edit = Android.editCard, got = null, extra = '';
    Android.board = function () { var b = JSON.parse(board()); b.columns.forEach(function (c) { c.cards.forEach(function (k) { if (k.id === 21) k.note = 'mine' + extra; }); }); return JSON.stringify(b); };
    Android.editCard = function (id, t, n) { got = n; return true; };
    render(); openSheet(21); extra = '\n\n## 14:05\n\nHello all.';
    $('sNote').value = 'mine, changed'; saveText();
    var a = got; got = null; S.note = 'mine'; $('sNote').value = 'mine'; saveText();
    var r = JSON.stringify([a, got, $('sNote').value]);
    Android.board = board; Android.editCard = edit; window.__long = false; S = null; $('sheet').hidden = true; $('scrim').hidden = true; render(); return r;
  }), JSON.stringify(['mine, changed\n\n## 14:05\n\nHello all.', null, 'mine\n\n## 14:05\n\nHello all.']));

  // a pasted text: its first line is the title, the rest the note, and Close keeps both for the next time
  await page.click('#add'); await sleep(80);
  await page.evaluate(function () { var d = new DataTransfer(); d.setData('text/plain', 'Plan the party\nask Ewa\nbuy a cake'); document.getElementById('dlg_t').dispatchEvent(new ClipboardEvent('paste', {clipboardData: d, bubbles: true, cancelable: true})); });
  await page.click('#dlg >> text=Close'); await page.click('#add'); await sleep(80); await page.keyboard.press('Enter'); await sleep(80);
  is('a pasted text is kept whole after Close', await last(), 'later,Plan the party,ask Ewa\nbuy a cake');

  // the words of a focus belong to it, also when the next focus was started and ended from the widget
  await page.click('#doing .sb.primary'); await pass(300); await page.click('#doing >> text=Stop'); await sleep(80);
  var first = await page.evaluate(function () { return TS.last.id; });
  await page.fill('#endWords', 'words of the first');
  await page.evaluate(function () { Android.startTimer(22, 'countdown', 20); window.__run(1200); tick(); }); await sleep(80);
  is('words typed for one focus never go to the next one', await page.evaluate(function () { return document.getElementById('endWords').value; }) + '|' + await last(), '|memo,' + first + ',words of the first');
  await page.click('#doing >> text=Back to Doing'); await sleep(80);
  is('and the next focus keeps an empty log line', await last(), 'memo,' + first + ',words of the first');

  // Save and clear (PLAN.md 25)
  await page.evaluate(function () {
    var board = Android.board, n = 0, left = 5;
    Android.board = function () { var b = JSON.parse(board()); b.columns[3].cards = []; for (var i = 0; i < left; i++) b.columns[3].cards.push({id: 900 + i, title: 'Finished thing ' + i, note: ''}); return JSON.stringify(b); };
    Android.toClear = function () { return JSON.stringify(window.__can || {week: 3, all: 5}); };
    Android.clearFinished = function (all) { window.__calls.push(['clear', all]); if (window.__full) return 0; n = all ? 5 : 3; left -= n; return n; };
    showBoard(4);
  }); await sleep(80);
  is('the foot of Finished has Save & clear in place of a field', await page.evaluate(function () { var c = document.querySelector('.col[data-col="4"]'); return c.querySelectorAll('input').length + '|' + c.querySelector('.add').textContent; }), '0|Save & clear…');
  await readable('the board');
  is('rows are 48 px or more and every title starts at the same place', await page.evaluate(function () { var x = {}, low = 0; [].forEach.call(document.querySelectorAll('.col[data-col="4"] .card'), function (c) { x[Math.round(c.querySelector('.t').getBoundingClientRect().left)] = 1; if (c.getBoundingClientRect().height < 48) low++; }); return Object.keys(x).length + '|' + low; }), '1|0');
  await page.click('.clear'); await sleep(60);
  is('it asks which, and the older ones are the blue button', (await all('#dlg button')) + '|' + (await all('#dlg .primary')), 'Older than a week · 3 cards|All · 5 cards|Cancel|Older than a week · 3 cards');
  await readable('Save and clear');
  await page.evaluate(function () { window.__full = true; }); await page.click('#dlg .primary'); await sleep(60);
  is('a file that could not be saved clears nothing and says so', (await all('#swtext')) + '|' + await page.evaluate(function () { return document.querySelectorAll('.col[data-col="4"] .card').length; }), 'The file could not be saved, so nothing was cleared|5');
  await page.evaluate(function () { window.__full = false; }); await page.click('.clear'); await page.click('#dlg .primary'); await sleep(60);
  is('three are saved and cleared, two stay, Undo is there', (await last()) + '|' + (await all('#swtext')) + '|' + await page.evaluate(function () { return document.querySelectorAll('.col[data-col="4"] .card').length + '|' + document.getElementById('swundo').style.display; }), 'clear,false|3 saved and cleared|2|');
  await page.evaluate(function () { window.__can = {week: 0, all: 2}; }); await page.click('.clear'); await sleep(60);
  is('with nothing older than a week there is one choice', await all('#dlg button'), 'All · 2 cards|Cancel');
  await page.click('#dlg .primary'); await sleep(60);
  is('an empty Finished has no button', await page.evaluate(function () { return document.querySelectorAll('.clear').length; }), 0);
  await page.evaluate(function () { V = 'doing'; render(); }); await sleep(60);

  // Back
  await page.click('#view'); await page.evaluate(function () { openSheet(22); }); await sleep(80); await page.evaluate(function () { openAdd(); }); await sleep(80);
  var seq = []; for (var i = 0; i < 4; i++) { seq.push(await back()); await sleep(60); seq.push(await page.evaluate(function () { return document.getElementById('dlg').hidden ? document.getElementById('sheet').hidden ? V : 'card' : 'question'; })); }
  is('Back closes the question, then the card, then the board, and then leaves the app', seq.join(' '), 'true card true board true doing false doing');
  is('no error on the page', errs.join('; '), '');
  await ctx.close();
}

(async function () {
  var browser = await pw.chromium.launch();
  await Promise.all([run(browser, 390, 844), run(browser, 320, 640)]);
  await browser.close();
  rows.sort(function (a, b) { return a[0].slice(0, 5) < b[0].slice(0, 5) ? -1 : a[0].slice(0, 5) > b[0].slice(0, 5) ? 1 : 0; });
  rows.forEach(function (r) { console.log(r[0] + '  ' + r[1]); });
  console.log(rows.length + ' cases, ' + fails + ' not as expected');
  process.exit(fails ? 1 : 0);
})().catch(function (e) { rows.forEach(function (r) { console.log(r[0] + '  ' + r[1]); }); console.log('stopped: ' + e.message); process.exit(1); });
