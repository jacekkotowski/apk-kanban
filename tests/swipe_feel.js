// Measures how the card swipe feels with real touch events (PLAN.md 10.4 item 1). Run in a session that has Playwright, not in CI:
//   node tests/swipe_feel.js            (ASSETS=/path/to/app/assets to try another copy of the page)
// It loads index.html with a stub Android bridge (a fixed board), sends touchStart/touchMove/touchEnd through the DevTools protocol
// with real waits between samples, and prints one row per case: what the NEW behaviour should be, and what happened.
// The exit code is 1 when an expectation is not met.
var path = require('path');
var pw;
try { pw = require('playwright'); } catch (e) { console.log('swipe_feel: Playwright is not installed here, skipped (it runs in the cloud session, not in CI)'); process.exit(0); }
var ASSETS = process.env.ASSETS || path.join(__dirname, '..', 'app', 'assets');

var STUB = '(' + function () {
  var cols = [
    {id: 1, name: 'Later', role: 'backlog', cards: [{id: 11, title: 'Buy milk'}, {id: 12, title: 'Call Anna'}]},
    {id: 2, name: 'Doing', role: 'active', cards: [
      {id: 21, title: 'Write report', next: 'Open the document'},
      {id: 22, title: 'Plan trip', next: 'List places', prog: [0, 2], nextLeaf: {id: 221, title: 'Book flights'}}]},
    {id: 3, name: 'Waiting', role: 'blocked', cards: [{id: 31, title: 'Reply from Sam', waiting: 'Sam'}]},
    {id: 4, name: 'Finished', role: 'done', cards: [{id: 41, title: 'Pay the bill'}]}];
  var calls = [];
  window.__calls = calls;
  window.Android = {
    version: function () { return 'test'; }, dark: function () { return false; }, density: function () { return 100; },
    board: function () { return JSON.stringify({name: 'Test', columns: cols, families: [], today: {finished: 0, focusSecs: 0}}); },
    timerState: function () { return '{}'; },
    startTimer: function (c, m, n) { calls.push(['startTimer', +c, m, n]); return '1'; },
    moveCard: function (c, col, i) {
      calls.push(['moveCard', +c, +col]);
      var card = null;
      cols.forEach(function (k) { k.cards = k.cards.filter(function (x) { if (String(x.id) === String(c)) { card = x; return false; } return true; }); });
      cols.forEach(function (k) { if (String(k.id) === String(col) && card) { if (i < 0 || i > k.cards.length) k.cards.push(card); else k.cards.splice(i, 0, card); } });
      return !!card;
    },
    undo: function () { calls.push(['undo']); return false; },
    setImpediment: function (c, w) { calls.push(['setImpediment', +c, w]); return true; },
    splitCard: function (c, j) { calls.push(['splitCard', +c, j]); return JSON.parse(j).length; },
    haptic: function () { calls.push(['haptic']); }
  };
}.toString() + ')();';

function sleep(ms) { return new Promise(function (r) { setTimeout(r, ms); }); }

// steps: [{to:[x,y], ms}] linear segments sampled every 8 ms, {hold: ms}, {read: key}; the finger lifts after the last step.
// Every event carries the time the finger was at that point, so a busy computer (late samples) does not make the finger slower than asked for.
async function touch(cdp, start, steps, reads) {
  var x = start[0], y = start[1], pend = [], at = Date.now();   // moves are sent without waiting for each answer (a reply takes about two frames), so the samples keep their real spacing
  await cdp.send('Input.dispatchTouchEvent', {type: 'touchStart', touchPoints: [{x: x, y: y}], timestamp: at / 1000});
  var first = true;
  for (var s = 0; s < steps.length; s++) {
    var st = steps[s];
    if (st.read) { reads[st.read] = await st.fn(); continue; }
    if (st.hold) { await sleep(st.hold); at = Date.now(); first = false; continue; }
    var t0 = first ? at : Math.max(at, Date.now()), ms = st.ms, fx = x, fy = y, tx = st.to[0], ty = st.to[1], f = 0;
    first = false;
    while (f < 1) {
      f = Math.min(1, (Date.now() - t0) / ms);
      var e = st.curve ? st.curve(f) : [f, f];
      pend.push(cdp.send('Input.dispatchTouchEvent', {type: 'touchMove', touchPoints: [{x: fx + (tx - fx) * e[0], y: fy + (ty - fy) * e[1]}], timestamp: (t0 + f * ms) / 1000}));
      if (f < 1) await sleep(8);
    }
    at = t0 + ms; x = tx; y = ty;
  }
  pend.push(cdp.send('Input.dispatchTouchEvent', {type: 'touchEnd', touchPoints: [], timestamp: Math.min(at + 4, Date.now()) / 1000}));
  await Promise.all(pend);
}

var COL_OF = {11: 1, 21: 2, 22: 2, 31: 3, 41: 4};
async function open(browser, ctxName, opts, id) {
  var ctx = await browser.newContext({viewport: {width: 412, height: 915}, hasTouch: true, isMobile: true, reducedMotion: opts && opts.reduced ? 'reduce' : 'no-preference'});
  var page = await ctx.newPage();
  await page.addInitScript(STUB);
  page.on('pageerror', function (e) { console.log('page error: ' + e.message); });
  await page.goto('file://' + path.join(ASSETS, 'index.html'));
  if (ctxName === 'board') await page.evaluate(function (c) { showBoard(c); }, COL_OF[id] || 2);
  if (process.env.DEBUG) await page.evaluate(function () {   // DEBUG=1 prints the touch samples the page received
    window.__ev = [];
    ['touchstart', 'touchmove', 'touchend'].forEach(function (t) { document.addEventListener(t, function (e) { var q = e.touches[0] || e.changedTouches[0]; window.__ev.push(t.slice(5) + ' ' + Math.round(e.timeStamp) + 'ms x' + Math.round(q.clientX)); }, {capture: true, passive: true}); });
  });
  await sleep(200);
  var cdp = await ctx.newCDPSession(page);
  return {ctx: ctx, page: page, cdp: cdp};
}
var TITLES = {11: 'Buy milk', 21: 'Write report', 22: 'Plan trip', 31: 'Reply from Sam', 41: 'Pay the bill'};
// the card is found by its title, so the 0.2 page (no data-id on Doing cards) can be measured too; sub = a selector inside the card
function cardSel(ctxName, id, sub) { return {cls: ctxName === 'board' ? '.card' : '.dcard', title: TITLES[id], sub: sub || ''}; }
async function rect(page, q) {
  return page.evaluate(function (q) {
    var all = document.querySelectorAll(q.cls), e = null;
    for (var i = 0; i < all.length; i++) if (all[i].textContent.indexOf(q.title) >= 0) e = all[i];
    if (e && q.sub) e = e.querySelector(q.sub);
    if (!e) return null; var r = e.getBoundingClientRect(); return {l: r.left, t: r.top, w: r.width, h: r.height};
  }, q);
}
async function state(page) {
  return page.evaluate(function () {
    var calls = window.__calls, l = document.querySelector('.swlab');
    return {moves: calls.filter(function (c) { return c[0] === 'moveCard'; }).map(function (c) { return c[1] + '>' + c[2]; }),
      haptics: calls.filter(function (c) { return c[0] === 'haptic'; }).length,
      choices: !!document.querySelector('.dcard .choices'),
      label: l ? l.textContent : null, bold: l ? l.classList.contains('armed') : false, op: l ? +parseFloat(getComputedStyle(l).opacity).toFixed(2) : 0,
      bar: document.getElementById('swtext').textContent};
  });
}
function readLabel(page) { return function () { return state(page); }; }

var rows = [], fails = 0;
function row(c, expected, got, ok) { rows.push([c, expected, got, ok ? 'ok' : 'FAIL']); if (!ok) fails++; }
function lab(s) { return s.label ? '"' + s.label + '"' + (s.bold ? ' bold' : '') + ' op ' + s.op : 'no label'; }

// A case: where (board|doing), which card, how to move, what should be true afterwards.
async function run(browser, ctxName, id, build, check, opts) {
  var o = await open(browser, ctxName, opts, id), reads = {};
  var r = await rect(o.page, cardSel(ctxName, id));
  if (!r) { await o.ctx.close(); return {err: 'card not found'}; }
  var plan = build(r, o.page);
  await touch(o.cdp, plan.start, plan.steps, reads);
  await sleep(plan.settle || 450);
  var st = await state(o.page);
  if (process.env.DEBUG) console.log(JSON.stringify(await o.page.evaluate(function () { return window.__ev; })));
  await o.ctx.close();
  return {st: st, reads: reads, r: r};
}
function mv(st) { return st.moves.length ? st.moves.join(',') : 'none'; }
function linear(a, b, ms) { return {to: b, ms: ms}; }

(async function () {
  var browser = await pw.chromium.launch();
  var places = ['board', 'doing'];
  for (var pi = 0; pi < places.length; pi++) {
    var P = places[pi];
    var tag = '[' + P + '] ';
    var res;

    // (a) fast flick right of 60 px in 80 ms on a Doing card: finishes it (21 goes to column 4)
    res = await run(browser, P, 21, function (r) { return {start: [r.l + 40, r.t + r.h / 2], steps: [{to: [r.l + 100, r.t + r.h / 2], ms: 80}]}; });
    row(tag + '(a) fast flick right 60 px in 80 ms, Doing card', 'moves to Finished (21>4)', mv(res.st), mv(res.st) === '21>4');

    // (b) slow drag right of 60 px over 600 ms: nothing
    res = await run(browser, P, 21, function (r) { return {start: [r.l + 40, r.t + r.h / 2], steps: [{to: [r.l + 100, r.t + r.h / 2], ms: 600}]}; });
    row(tag + '(b) slow drag right 60 px over 600 ms', 'no move', mv(res.st), mv(res.st) === 'none');

    // (c) thumb arc: 140 px right while rising 70 px, steeper at first
    res = await run(browser, P, 21, function (r) {
      return {start: [r.l + 40, r.t + r.h - 8], steps: [{to: [r.l + 180, r.t + r.h - 78], ms: 300, curve: function (f) { return [f, 1 - Math.pow(1 - f, 1.5)]; }}]};
    });
    row(tag + '(c) thumb arc 140 px right, rising 70 px', 'moves to Finished (21>4)', mv(res.st), mv(res.st) === '21>4');

    // (d) vertical scroll 200 px with 15 px drift: no move, no label
    res = await run(browser, P, 21, function (r) { return {start: [r.l + 120, r.t + r.h / 2], steps: [{to: [r.l + 135, r.t + r.h / 2 + 200], ms: 300}]}; });
    row(tag + '(d) vertical scroll 200 px, 15 px drift', 'no move', mv(res.st), mv(res.st) === 'none');

    // (e) long swipe left at 65 % and released at 45 %, with the label read at 45 % and at 65 %
    res = await run(browser, P, 21, function (r, page) {
      var sx = r.l + r.w - 60, y = r.t + r.h / 2;
      return {start: [sx, y], steps: [{to: [sx - 0.45 * r.w, y], ms: 500}, {hold: 120}, {read: 'p45', fn: readLabel(page)},
        {to: [sx - 0.65 * r.w, y], ms: 300}, {hold: 120}, {read: 'p65', fn: readLabel(page)}]};
    });
    row(tag + '(e) long swipe left, released at 65 %', 'moves to Waiting (21>3)', mv(res.st), mv(res.st) === '21>3');
    row(tag + '(e) label at 45 % and at 65 %', '"Later" op 1, then "Wait ⏸" bold', lab(res.reads.p45) + ' / ' + lab(res.reads.p65),
      res.reads.p45.label === 'Later' && res.reads.p45.op >= 0.99 && res.reads.p65.label === 'Wait ⏸' && res.reads.p65.bold);
    row(tag + '(e) haptic ticks on the way to 65 %', '2 (armed, then long)', '' + res.st.haptics, res.st.haptics === 2);
    res = await run(browser, P, 21, function (r) {
      var sx = r.l + r.w - 60, y = r.t + r.h / 2;
      return {start: [sx, y], steps: [{to: [sx - 0.45 * r.w, y], ms: 500}, {hold: 100}]};
    });
    row(tag + '(e) same swipe left released at 45 %', 'moves to Later (21>1), 1 tick', mv(res.st) + ', ' + res.st.haptics + ' tick(s)', mv(res.st) === '21>1' && res.st.haptics === 1);

    // label and ticks on the way right: armed once, moving back disarms, forward ticks again
    res = await run(browser, P, 21, function (r, page) {
      var sx = r.l + 30, y = r.t + r.h / 2;
      return {start: [sx, y], steps: [{to: [sx + 0.15 * r.w, y], ms: 300}, {hold: 80}, {read: 'p15', fn: readLabel(page)},
        {to: [sx + 0.4 * r.w, y], ms: 300}, {hold: 80}, {read: 'p40', fn: readLabel(page)},
        {to: [sx + 0.1 * r.w, y], ms: 300}, {to: [sx + 0.45 * r.w, y], ms: 300}, {to: [sx + 0.1 * r.w, y], ms: 300}, {hold: 80}]};
    });
    row(tag + '(k) label going right at 15 % and 40 %', 'faint "Finish ✓", then bold "Finish ✓"', lab(res.reads.p15) + ' / ' + lab(res.reads.p40),
      res.reads.p15.label === 'Finish ✓' && !res.reads.p15.bold && res.reads.p15.op > 0 && res.reads.p15.op < 1 && res.reads.p40.label === 'Finish ✓' && res.reads.p40.bold);
    row(tag + '(k) ticks: armed, back, armed again, back; then release at 10 %', '2 ticks, no move', res.st.haptics + ' tick(s), ' + mv(res.st), res.st.haptics === 2 && mv(res.st) === 'none');

    // (h) right swipe on a Doing parent with an open step: nothing offered
    res = await run(browser, P, 22, function (r, page) {
      var sx = r.l + 30, y = r.t + r.h / 2;
      return {start: [sx, y], steps: [{to: [sx + 0.5 * r.w, y], ms: 500}, {hold: 100}, {read: 'mid', fn: readLabel(page)}]};
    });
    row(tag + '(h) right swipe on a parent with open steps', 'no move, no label', mv(res.st) + ', ' + lab(res.reads.mid), mv(res.st) === 'none' && !res.reads.mid.label);
  }

  // (f) swipe left on a Later card (board only): nothing
  var res = await run(browser, 'board', 11, function (r, page) {
    var sx = r.l + r.w - 60, y = r.t + r.h / 2;
    return {start: [sx, y], steps: [{to: [sx - 0.5 * r.w, y], ms: 500}, {hold: 100}, {read: 'mid', fn: readLabel(page)}]};
  });
  row('[board] (f) swipe left on a Later card', 'no move, no label', mv(res.st) + ', ' + lab(res.reads.mid), mv(res.st) === 'none' && !res.reads.mid.label);
  // Later card right, Finished card left, Waiting card right
  res = await run(browser, 'board', 11, function (r) { var y = r.t + r.h / 2; return {start: [r.l + 30, y], steps: [{to: [r.l + 30 + 0.45 * r.w, y], ms: 400}]}; });
  row('[board] Later card swiped right 45 %', 'moves to Doing (11>2)', mv(res.st), mv(res.st) === '11>2');
  res = await run(browser, 'board', 41, function (r) { var y = r.t + r.h / 2; return {start: [r.l + r.w - 60, y], steps: [{to: [r.l + r.w - 60 - 0.45 * r.w, y], ms: 400}]}; });
  row('[board] Finished card swiped left 45 %', 'reopens in Doing (41>2)', mv(res.st), mv(res.st) === '41>2');
  res = await run(browser, 'board', 31, function (r) { var y = r.t + r.h / 2; return {start: [r.l + 30, y], steps: [{to: [r.l + 30 + 0.45 * r.w, y], ms: 400}]}; });
  row('[board] Waiting card swiped right 45 %', 'moves to Doing (31>2)', mv(res.st), mv(res.st) === '31>2');

  // (g) a tap on the Start button of a Doing card starts a 20 minute focus at once (PLAN.md 11.2): no time choices, nothing moves
  var o = await open(browser, 'doing'), reads = {};
  var br = await rect(o.page, cardSel('doing', 21, '.sb.primary'));
  if (br) await touch(o.cdp, [br.l + br.w / 2, br.t + br.h / 2], [{hold: 60}], reads);
  await sleep(300);
  var st = await state(o.page);
  var started = await o.page.evaluate(function () { return window.__calls.filter(function (c) { return c[0] === 'startTimer'; }).map(function (c) { return c.slice(1).join(','); }).join(';') || 'none'; });
  await o.ctx.close();
  row('[doing] (g) tap on the Start button of a Doing card', 'startTimer(21,countdown,20), no choices, no move', started + ', ' + (st.choices ? 'choices open' : 'no choices') + ', ' + mv(st), started === '21,countdown,20' && !st.choices && mv(st) === 'none');

  // (i) with reduced motion the move happens at once (no 120 ms fly-out); without it the card flies out first
  var o2 = await open(browser, 'doing', {reduced: true}), r2 = {};
  var cr = await rect(o2.page, cardSel('doing', 21));
  var t0 = 0;
  await touch(o2.cdp, [cr.l + 30, cr.t + cr.h / 2], [{to: [cr.l + 30 + 0.5 * cr.w, cr.t + cr.h / 2], ms: 300}], r2);
  await sleep(40);
  st = await state(o2.page); await o2.ctx.close();
  row('[doing] (i) reduced motion: move within 40 ms of the lift', 'moved already (21>4)', mv(st), mv(st) === '21>4');
  var o3 = await open(browser, 'doing'), r3 = {};
  cr = await rect(o3.page, cardSel('doing', 21));
  await touch(o3.cdp, [cr.l + 30, cr.t + cr.h / 2], [{to: [cr.l + 30 + 0.5 * cr.w, cr.t + cr.h / 2], ms: 300}], r3);
  var early = await state(o3.page); await sleep(350);
  st = await state(o3.page); await o3.ctx.close();
  row('[doing] (i2) normal motion: not moved at the lift, moved after the fly-out', 'none, then 21>4, bar "Finished"', mv(early) + ', then ' + mv(st) + ', bar "' + st.bar + '"', mv(early) === 'none' && mv(st) === '21>4' && st.bar === 'Finished');

  // (j) a move into Waiting asks "What is it waiting on?" with Split into steps; the button saves the typed reason and opens the split editor
  var o4 = await open(browser, 'doing'), r4 = {};
  var c4 = await rect(o4.page, cardSel('doing', 21));
  await touch(o4.cdp, [c4.l + c4.w - 60, c4.t + c4.h / 2], [{to: [c4.l + c4.w - 60 - 0.65 * c4.w, c4.t + c4.h / 2], ms: 400}], r4);
  await sleep(450);
  var wn = await o4.page.evaluate(function () {
    var n = document.getElementById('wnote'), bs = Array.prototype.map.call(n.querySelectorAll('button'), function (b) { return b.textContent; });
    var split = Array.prototype.filter.call(n.querySelectorAll('button'), function (b) { return b.textContent === 'Split into steps'; })[0];
    var r = split ? split.getBoundingClientRect() : null;
    return {shown: !n.hidden, q: n.querySelector('.q') ? n.querySelector('.q').textContent : '', text: n.textContent, bs: bs, h: r ? r.height : 0};
  });
  row('[doing] (j) Waiting note after a move into Waiting', 'question, hint, Save / Split into steps / Not now, buttons 48 px', wn.q + ' | ' + wn.bs.join(' / ') + ' | ' + Math.round(wn.h) + ' px',
    wn.shown && wn.q === 'What is it waiting on?' && wn.text.indexOf('Or split off a step you can do now.') >= 0 && wn.bs.join('/') === 'Save/Split into steps/Not now' && wn.h >= 48);
  await o4.page.fill('#wnoteIn', 'the vendor');
  await o4.page.click('#wnote button:text-is("Split into steps")');
  await sleep(200);
  var sp4 = await o4.page.evaluate(function () {
    return {open: !document.getElementById('splitsheet').hidden, imp: window.__calls.filter(function (c) { return c[0] === 'setImpediment'; }).map(function (c) { return c[1] + ':' + c[2]; }).join(','),
      note: document.getElementById('wnote').hidden};
  });
  row('[doing] (j2) Split into steps in the Waiting note', 'reason saved, split editor open, note gone', sp4.imp + ', editor ' + (sp4.open ? 'open' : 'closed') + ', note ' + (sp4.note ? 'gone' : 'still there'), sp4.imp === '21:the vendor' && sp4.open && sp4.note);
  await o4.ctx.close();

  // (m) the edge pan of a drag (PLAN.md 11.2): a long press near the right edge, then hold: no pan; move 30 px towards the edge:
  // the pan starts after about 250 ms at about 180 px/s; deep in the last 24 px about 650 px/s; a tick when the drop place enters the next column
  // The board is scrolled to its first column, so the Doing card starts at the right edge of the screen: a long press on it begins INSIDE the pan zone.
  // path: [[x, ms], ...] linear moves after the hold; the finger then stays where it is for watchMs while board.scrollLeft is sampled every 25 ms.
  async function drag(path, watchMs) {
    var o = await open(browser, 'board', {}, 21);
    await o.page.evaluate(function () { var b = document.getElementById('board'); b.style.scrollBehavior = 'auto'; b.scrollLeft = 0; });
    await sleep(150);
    var c = await rect(o.page, cardSel('board', 21));
    var startX = Math.round(c.l + 20), y = c.t + c.h / 2, samples = [], idle = [], x = startX;
    var sl = function () { return o.page.evaluate(function () { return document.getElementById('board').scrollLeft; }); };
    await o.cdp.send('Input.dispatchTouchEvent', {type: 'touchStart', touchPoints: [{x: startX, y: y}]});
    await sleep(480);                                   // the long press is recognised after 400 ms
    var s0 = await sl(), tH = Date.now();
    while (Date.now() - tH < 500) { idle.push((await sl()) - s0); await sleep(40); }
    for (var i = 0; i < path.length; i++) {
      var pend = [], t0 = Date.now(), f = 0, fx = x;
      while (f < 1) { f = Math.min(1, (Date.now() - t0) / path[i][1]); pend.push(o.cdp.send('Input.dispatchTouchEvent', {type: 'touchMove', touchPoints: [{x: fx + (path[i][0] - fx) * f, y: y}]})); if (f < 1) await sleep(8); }
      await Promise.all(pend); x = path[i][0];
    }
    var tm = Date.now();
    while (Date.now() - tm < watchMs) { samples.push([Date.now() - tm, (await sl()) - s0]); await sleep(25); }
    var hap = await o.page.evaluate(function () { return window.__calls.filter(function (c) { return c[0] === 'haptic'; }).length; });
    await o.cdp.send('Input.dispatchTouchEvent', {type: 'touchEnd', touchPoints: []});
    await sleep(100);
    await o.ctx.close();
    return {startX: startX, idle: Math.max.apply(null, idle.map(Math.abs)), samples: samples, hap: hap};
  }
  function startOf(sm) { for (var i = 0; i < sm.length; i++) if (sm[i][1] >= 3) return sm[i][0]; return -1; }
  function slope(sm, a, b) {
    var pa = null, pb = null;
    sm.forEach(function (x) { if (x[0] >= a && pa === null) pa = x; if (x[0] <= b) pb = x; });
    return pa && pb && pb[0] > pa[0] ? (pb[1] - pa[1]) / (pb[0] - pa[0]) * 1000 : 0;
  }
  // (m) starts inside the zone (about 30 px from the edge) and holds: no pan. Then it leaves the zone and comes back into the slow stage.
  var dr = await drag([[300, 40], [358, 40]], 1100);
  var st0 = startOf(dr.samples), v1 = slope(dr.samples, 500, 1000);
  row('[board] (m) drag: long press inside the edge zone, then hold', 'no pan for 500 ms', 'moved at most ' + dr.idle.toFixed(1) + ' px (finger at ' + dr.startX + ' of 412)', dr.idle < 1);
  row('[board] (m2) drag: out of the zone and back into the slow stage', 'pan starts after about 250 ms (150 to 450)', st0 + ' ms after the finger stopped', st0 >= 150 && st0 <= 450);
  row('[board] (m3) drag: speed in the slow stage', 'about 180 px/s (140 to 220)', Math.round(v1) + ' px/s', v1 >= 140 && v1 <= 220);
  // (m4) a finger that starts in the zone and moves 30 px further in is armed, and being in the last 24 px it pans fast
  dr = await drag([[dr.startX + 30, 60]], 1000);
  var v2 = slope(dr.samples, 450, 800), st2 = startOf(dr.samples);
  row('[board] (m6) drag: held 500 ms in the zone, then armed by moving 30 px in', 'the pan still waits about 250 ms after arming (120 to 450)', st2 + ' ms after the finger stopped', st2 >= 120 && st2 <= 450);
  row('[board] (m4) drag: 30 px further in, deep in the last 24 px', 'about 650 px/s (540 to 760)', Math.round(v2) + ' px/s', v2 >= 540 && v2 <= 760);
  row('[board] (m5) drag: the drop place enters the next column', 'a tick (haptic) at least once', dr.hap + ' tick(s)', dr.hap >= 1);
  var snap = await (async function () { var o = await open(browser, 'board', {}, 21); var v = await o.page.evaluate(function () { return getComputedStyle(document.querySelector('#board > *')).scrollSnapStop; }); await o.ctx.close(); return v; })();
  row('[board] (n) a finger pan between columns stops at each column', 'scroll-snap-stop: always on every column', snap, snap === 'always');
  console.log('measured pan: slow stage starts ' + st0 + ' ms after the finger stopped, ' + Math.round(v1) + ' px/s; fast stage ' + Math.round(v2) + ' px/s');

  await browser.close();
  var w = [0, 1, 2, 3].map(function (i) { return Math.max.apply(null, rows.map(function (r) { return String(r[i]).length; })); });
  function pad(s, n) { s = String(s); while (s.length < n) s += ' '; return s; }
  console.log(pad('case', w[0]) + '  ' + pad('expected', w[1]) + '  ' + pad('what happened', w[2]) + '  result');
  rows.forEach(function (r) { console.log(pad(r[0], w[0]) + '  ' + pad(r[1], w[1]) + '  ' + pad(r[2], w[2]) + '  ' + r[3]); });
  console.log(rows.length + ' cases, ' + fails + ' not as expected');
  process.exit(fails ? 1 : 0);
})().catch(function (e) { console.log(e); process.exit(2); });
