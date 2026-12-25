// Tests of the card gesture state machine. Run: node tests/gesture.js (exit code 1 when any check fails).
var G = require('../app/assets/gesture.js');
var fails = 0, runs = 0;
function eq(name, want, got) {
  runs++;
  if (JSON.stringify(want) !== JSON.stringify(got)) { fails++; console.log('FAIL ' + name + ': wanted ' + JSON.stringify(want) + ' got ' + JSON.stringify(got)); }
}
// plays a list of [time, x, y] samples (first = touch down, last = lift) and returns the final result and every decision
function play(info, pts, extra) {
  var g = G.create(info), all = [], r = null;
  r = g.down(pts[0][0], pts[0][1], pts[0][2]);
  for (var i = 1; i < pts.length - 1; i++) { r = g.move(pts[i][0], pts[i][1], pts[i][2]); if (r.decision) all.push(r.decision); }
  var last = pts[pts.length - 1];
  if (extra) extra(g, all);
  r = g.up(last[0], last[1], last[2]);
  if (r.decision) all.push(r.decision);
  return {g: g, r: r, all: all};
}
var CARD = {width: 300, grip: false, col: 1, cols: 4};
var GRIP = {width: 300, grip: true, col: 1, cols: 4};

var a = play(CARD, [[0, 100, 100], [50, 102, 140], [100, 103, 220], [150, 103, 300]]);
eq('a vertical move scrolls', 'scroll', a.all[0].type);
eq('a vertical move never mutates', 0, a.g.mutations);
eq('a vertical move that ends is not a swipe or tap', null, a.r.decision);

a = play(CARD, [[0, 100, 100], [50, 130, 102], [100, 200, 104], [150, 200, 104]]);
eq('a horizontal swipe past 30 percent of the card width moves exactly one column right', {type: 'move', dir: 1, long: false, fling: false}, a.r.decision);
eq('a swipe is one mutation', 1, a.g.mutations);

a = play(CARD, [[0, 250, 100], [50, 200, 101], [100, 150, 102], [150, 150, 102]]);
eq('a horizontal swipe left past 30 percent moves one column left', {type: 'move', dir: -1, long: false, fling: false}, a.r.decision);

a = play(CARD, [[0, 100, 100], [150, 130, 100], [300, 160, 100]]);
eq('a short horizontal swipe springs back', {type: 'spring'}, a.r.decision);
eq('a short swipe makes no mutation', 0, a.g.mutations);

a = play(CARD, [[0, 100, 100], [50, 200, 100], [100, 200, 100]]);
eq('a swipe of exactly 30 percent plus a little moves', 'move', a.r.decision.type);
a = play(CARD, [[0, 100, 100], [50, 189, 100], [100, 189, 100]]);
eq('a swipe of 89 px on a 300 px card springs back', 'spring', a.r.decision.type);

a = play(CARD, [[0, 100, 100], [50, 130, 125], [100, 160, 150]]);
eq('a diagonal move under the 1.2 ratio is a scroll', 'scroll', a.all[0].type);
eq('a diagonal move never mutates', 0, a.g.mutations);

a = play(CARD, [[0, 100, 100], [50, 133, 130], [100, 133, 130]]);
eq('a move just under 1.2 to 1 is still a scroll', 'scroll', a.all[0].type);

a = play(GRIP, [[0, 280, 100], [50, 281, 130], [100, 281, 170], [150, 281, 100 + 112]]);
eq('a grip drag of 112 px down changes the rank two steps', {type: 'rank', steps: 2}, a.r.decision);
eq('a grip drag is one mutation', 1, a.g.mutations);

a = play(GRIP, [[0, 280, 300], [50, 280, 250], [100, 280, 190]]);
eq('a grip drag of 110 px up changes the rank one step up', {type: 'rank', steps: -1}, a.r.decision);

a = play(GRIP, [[0, 280, 300], [50, 280, 310], [100, 280, 340]]);
eq('a grip drag under 56 px changes nothing', 'spring', a.r.decision.type);
eq('a short grip drag makes no mutation', 0, a.g.mutations);

a = play(CARD, [[0, 100, 100], [50, 102, 200], [100, 102, 300]]);
eq('a vertical drag outside the grip never changes the rank', 'scroll', a.all[0].type);

a = play(CARD, [[0, 100, 100], [450, 102, 101], [500, 102, 101]]);
eq('a long press of 400 ms without moving 8 px starts a drag', 'drag', a.all[0].type);
eq('lifting after a drag drops the card', 'drop', a.r.decision.type);
eq('a drag is one mutation', 1, a.g.mutations);

var g = G.create(CARD); g.down(0, 100, 100);
eq('the page timer starts a drag after 400 ms held still', 'drag', g.tick(401).decision.type);
g = G.create(CARD); g.down(0, 100, 100);
eq('the page timer does nothing before 400 ms', null, g.tick(300).decision);

a = play(CARD, [[0, 100, 100], [100, 110, 100], [450, 110, 100]]);
eq('a long press after moving more than 8 px is not a drag', false, a.all.some(function (d) { return d.type === 'drag'; }));

g = G.create(CARD); g.down(0, 100, 100); g.move(100, 100, 109); g.move(200, 100, 100);
eq('moving 9 px, then back, spoils the long press', null, g.tick(500).decision);

a = play(CARD, [[0, 100, 100], [100, 101, 101], [150, 101, 101]]);
eq('lifting the finger without moving is a tap', 'tap', a.r.decision.type);
eq('a tap is no mutation', 0, a.g.mutations);

g = G.create(CARD); g.down(0, 100, 100); g.move(50, 130, 100);
eq('a second finger cancels a swipe', 'cancel', g.cancel().decision.type);
eq('after a cancel the lift does nothing', null, g.up(100, 250, 100).decision);
eq('a cancelled gesture made no mutation', 0, g.mutations);

g = G.create(CARD); g.down(0, 100, 100); g.tick(401);
eq('a second finger cancels a drag', 'cancel', g.cancel().decision.type);
eq('a cancelled drag drops nothing', null, g.up(600, 100, 100).decision);

g = G.create(CARD); g.down(0, 100, 100); g.move(50, 102, 160);
eq('a second finger after the browser took the scroll changes nothing', null, g.cancel().decision);

g = G.create(CARD); g.down(0, 100, 100); g.move(50, 200, 101);
var first = g.up(100, 200, 101);
var again = g.up(120, 300, 101);
eq('one gesture yields one move', 'move', first.decision.type);
eq('a second lift yields nothing', null, again.decision);
eq('one gesture never counts more than one mutation', 1, g.mutations);

a = play({width: 300, grip: false, col: 0, cols: 4}, [[0, 250, 100], [50, 150, 101], [100, 100, 101]]);
eq('there is no move left of the first column', 'spring', a.r.decision.type);
eq('a blocked swipe is no mutation', 0, a.g.mutations);

a = play({width: 300, grip: false, col: 3, cols: 4}, [[0, 100, 100], [50, 200, 101], [100, 250, 101]]);
eq('there is no move right of the last column', 'spring', a.r.decision.type);

a = play({width: 300, grip: false, col: 0, cols: 1}, [[0, 100, 100], [50, 250, 101], [100, 250, 101]]);
eq('a board with one column cannot move a card sideways', 'spring', a.r.decision.type);

a = play({width: 200, grip: false, col: 1, cols: 4}, [[0, 100, 100], [50, 165, 100], [100, 165, 100]]);
eq('the 30 percent threshold follows the card width', 'move', a.r.decision.type);

a = play(CARD, [[0, 100, 100], [50, 160, 100], [100, 100, 100]]);
eq('a swipe that returns to the start springs back', 'spring', a.r.decision.type);

g = G.create(CARD);
eq('the target column of a swipe left is the one before', 0, g.target(-5));
eq('the target column of a swipe right is the next one', 2, g.target(5));

var D = G.Dens;
eq('at 70 percent the board is compact', 's', D.mode(70));
eq('at 90 percent the board is still compact', 's', D.mode(90));
eq('at 100 percent the board is in between', 'm', D.mode(100));
eq('at 120 percent the board is in between', 'm', D.mode(120));
eq('at 130 percent the board is large', 'l', D.mode(130));
eq('at 170 percent the board is large', 'l', D.mode(170));
eq('a large card shows the first line of its note', 'Call Anna', D.sub('Call Anna\nabout the offer', 1800));
eq('a large card skips empty lines at the top of its note', 'Call Anna', D.sub('\n  \n Call Anna ', 0));
eq('a large card without a note shows its focus total', '25 min focused', D.sub('', 1500));
eq('a focus total over an hour shows hours and minutes', '1 h 5 min focused', D.sub(null, 3900));
eq('a large card with no note shows its newest log line', '6 Dec 14:05 · 20 min · drafted the intro', D.sub('', 0, '6 Dec 14:05 · 20 min · drafted the intro'));
eq('a large card with a note shows the note, not the log line', 'Call Anna', D.sub('Call Anna', 0, '6 Dec 14:05 · 20 min'));
eq('a log line comes before the focus total', '6 Dec 14:05 · 20 min', D.sub('', 1500, '6 Dec 14:05 · 20 min'));
eq('an empty log line falls back to the focus total', '25 min focused', D.sub('', 1500, '  '));
eq('a large card with neither note nor focus shows nothing', '', D.sub('', 0));
eq('under a minute of focus shows nothing', '', D.sub(undefined, 50));

// ---- v0.3 phase A: swipe by meaning, fling, long swipe, disarm, ratio, Doing config (PLAN 10.4 item 2) ----
var COLS = [{id: 1, role: 'backlog'}, {id: 2, role: 'active'}, {id: 3, role: 'blocked'}, {id: 4, role: 'done'}];
function T(role, dir, lg, cols, idx) { var c = G.swipeTarget(role, dir, lg, cols || COLS, idx); return c ? c.role : null; }
eq('a Later card swiped right goes to Doing', 'active', T('backlog', 1, false));
eq('a Later card swiped left goes nowhere', null, T('backlog', -1, false));
eq('a Later card swiped long left goes nowhere', null, T('backlog', -1, true));
eq('a Doing card swiped right is finished', 'done', T('active', 1, false));
eq('a Doing card swiped left goes to Later', 'backlog', T('active', -1, false));
eq('a Doing card swiped long left goes to Waiting', 'blocked', T('active', -1, true));
eq('a Doing card swiped long right is still just finished', 'done', T('active', 1, true));
eq('a Waiting card swiped right goes back to Doing', 'active', T('blocked', 1, false));
eq('a Waiting card swiped left goes to Later', 'backlog', T('blocked', -1, false));
eq('a Waiting card swiped long left is the same as left', 'backlog', T('blocked', -1, true));
eq('a Finished card swiped right goes nowhere', null, T('done', 1, false));
eq('a Finished card swiped left is reopened in Doing', 'active', T('done', -1, false));
var CUST = [{id: 1, role: 'backlog'}, {id: 2, role: 'custom'}, {id: 3, role: 'active'}, {id: 4, role: 'custom'}, {id: 5, role: 'done'}];
eq('a custom card swiped right goes to the next column', 3, (G.swipeTarget('custom', 1, false, CUST, 1) || {}).id);
eq('a custom card swiped left goes to the previous column', 1, (G.swipeTarget('custom', -1, false, CUST, 1) || {}).id);
eq('a custom card in the last column cannot go right', null, G.swipeTarget('custom', 1, false, CUST, 4));
eq('a custom card in the first column cannot go left', null, G.swipeTarget('custom', -1, false, CUST, 0));
eq('a custom card long left is the same as left', 3, (G.swipeTarget('custom', -1, true, CUST, 3) || {}).id);
var NOWAIT = [{id: 1, role: 'backlog'}, {id: 2, role: 'active'}, {id: 4, role: 'done'}];
eq('with no Waiting column a Doing card long left still goes to Later', 'backlog', T('active', -1, true, NOWAIT));
eq('with no Finished column a Doing card cannot be swiped right', null, T('active', 1, false, [{id: 1, role: 'backlog'}, {id: 2, role: 'active'}]));
eq('with no Doing column a Later card cannot be swiped right', null, T('backlog', 1, false, [{id: 1, role: 'backlog'}, {id: 4, role: 'done'}]));
eq('the column for a role is the first one with that role', 7, (G.swipeTarget('active', -1, false, [{id: 7, role: 'backlog'}, {id: 8, role: 'backlog'}, {id: 9, role: 'active'}]) || {}).id);

// a card in Doing of a four column board, with the table behind it
function offer(role, idx) { return function (d, l) { return G.swipeTarget(role, d, l, COLS, idx); }; }
var DO = {width: 300, offer: offer('active', 1)};
a = play(DO, [[0, 100, 100], [10, 110, 100], [20, 120, 100], [30, 130, 100], [40, 140, 100], [50, 150, 100], [60, 160, 100], [70, 170, 100], [80, 180, 100]]);
eq('a fast flick of 80 px in 80 ms commits though it is under 30 percent', 'move', a.r.decision.type);
eq('a flick is marked as a fling', true, a.r.decision.fling);
a = play(DO, [[0, 100, 100], [100, 110, 100], [200, 130, 100], [300, 150, 100], [400, 160, 100], [500, 180, 100]]);
eq('a slow drag of 80 px over 500 ms under 30 percent springs back', 'spring', a.r.decision.type);
a = play(DO, [[0, 100, 100], [300, 120, 100], [500, 140, 100], [600, 150, 100], [650, 165, 100], [700, 175, 100]]);
eq('a short slow swipe that ends with only 75 px does not commit', 'spring', a.r.decision.type);
a = play(DO, [[0, 100, 100], [100, 120, 100], [200, 140, 100], [300, 160, 100], [350, 150, 100], [400, 140, 100]]);
eq('a short swipe whose last 80 ms goes back does not commit', 'spring', a.r.decision.type);
a = play(DO, [[0, 200, 100], [200, 215, 100], [330, 235, 100], [350, 205, 100], [400, 185, 100]]);
eq('a fling against the direction of dx does not commit', 'spring', a.r.decision.type);
a = play(DO, [[0, 100, 100], [10, 108, 100], [20, 115, 100], [30, 122, 100]]);
eq('a fast move of only 22 px is under the 40 px minimum and springs back', 'spring', a.r.decision.type);
a = play(DO, [[0, 250, 100], [10, 235, 100], [20, 220, 100], [30, 205, 100], [40, 190, 100], [50, 175, 100]]);
eq('a fling left of 75 px goes to Later', {type: 'move', dir: -1, long: false, fling: true}, a.r.decision);
eq('a fling is never the long swipe', false, a.r.decision.long);
a = play(DO, [[0, 280, 100], [10, 250, 100], [20, 220, 100], [30, 190, 100], [40, 160, 100], [50, 130, 100], [60, 100, 100], [70, 70, 100], [80, 40, 100]]);
eq('a fast swipe left over 60 percent of the width is the long swipe', true, a.r.decision.long);
a = play(DO, [[0, 280, 100], [200, 200, 100], [400, 150, 100], [600, 90, 100]]);
eq('a slow swipe left of 65 percent is the long swipe', true, a.r.decision.long);
a = play(DO, [[0, 280, 100], [200, 200, 100], [400, 150, 100], [600, 140, 100]]);
eq('a swipe left of 47 percent is the normal left swipe', {type: 'move', dir: -1, long: false, fling: false}, a.r.decision);
a = play({width: 300, offer: offer('backlog', 0)}, [[0, 280, 100], [200, 200, 100], [400, 150, 100], [600, 90, 100]]);
eq('a Later card swiped left springs back', 'spring', a.r.decision.type);
eq('a swipe with no destination is no mutation', 0, a.g.mutations);
var NOLATER = [{id: 2, role: 'active'}, {id: 3, role: 'blocked'}, {id: 4, role: 'done'}];
function offerIn(cols, role, idx) { return function (d, l) { return G.swipeTarget(role, d, l, cols, idx); }; }
eq('with no Later column a Doing card long left still goes to Waiting', 'blocked', (G.swipeTarget('active', -1, true, NOLATER, 0) || {}).role);
a = play({width: 300, offer: offerIn(NOLATER, 'active', 0)}, [[0, 280, 100], [200, 200, 100], [400, 150, 100], [600, 90, 100]]);
eq('with no Later column a long swipe left on a Doing card moves it as the long swipe', {type: 'move', dir: -1, long: true, fling: false}, a.r.decision);
a = play({width: 300, offer: offerIn(NOLATER, 'active', 0)}, [[0, 280, 100], [200, 200, 100], [400, 150, 100], [600, 140, 100]]);
eq('with no Later column a short swipe left on a Doing card springs back', 'spring', a.r.decision.type);
a = play({width: 300, offer: offerIn(NOLATER, 'active', 0)}, [[0, 250, 100], [10, 235, 100], [20, 220, 100], [30, 205, 100], [40, 190, 100], [50, 175, 100]]);
eq('with no Later column a short fling left on a Doing card springs back', 'spring', a.r.decision.type);

function feed(info, pts) { var g = G.create(info), r = g.down(pts[0][0], pts[0][1], pts[0][2]); for (var i = 1; i < pts.length; i++) r = g.move(pts[i][0], pts[i][1], pts[i][2]); return r; }
var r1 = feed(DO, [[0, 100, 100], [50, 125, 100], [100, 170, 100]]);
eq('at 70 px the swipe is not armed yet', false, r1.armed);
r1 = feed(DO, [[0, 100, 100], [50, 125, 100], [100, 195, 100]]);
eq('at 30 percent the swipe is armed', true, r1.armed);
r1 = feed(DO, [[0, 100, 100], [50, 125, 100], [100, 195, 100], [150, 150, 100]]);
eq('moving back below 30 percent disarms it', false, r1.armed);
r1 = feed(DO, [[0, 100, 100], [50, 125, 100], [100, 195, 100], [150, 150, 100], [200, 190, 100]]);
eq('moving forward again arms it again', true, r1.armed);
eq('a right swipe on a Doing card is not long', false, feed(DO, [[0, 20, 100], [50, 125, 100], [100, 280, 100]]).long);
r1 = feed(DO, [[0, 280, 100], [50, 200, 100], [100, 95, 100]]);
eq('past 60 percent to the left a Doing card is long armed', true, r1.long);
r1 = feed(DO, [[0, 280, 100], [50, 200, 100], [100, 95, 100], [150, 150, 100]]);
eq('moving back under 60 percent drops the long swipe but keeps the swipe armed', [false, true], [r1.long, r1.armed]);
r1 = feed({width: 300, offer: offer('blocked', 2)}, [[0, 280, 100], [50, 200, 100], [100, 95, 100]]);
eq('a Waiting card has no long swipe', [false, true], [r1.long, r1.armed]);
r1 = feed({width: 300, offer: offer('backlog', 0)}, [[0, 280, 100], [50, 200, 100], [100, 95, 100]]);
eq('a swipe with no destination reports nothing to arm', [false, false], [r1.ok, r1.armed]);
eq('the preview carries the direction', -1, feed(DO, [[0, 280, 100], [50, 200, 100]]).dir);

a = play(DO, [[0, 100, 100], [20, 112, 106], [40, 125, 112], [60, 150, 125], [80, 190, 150], [100, 190, 150]]);
eq('a thumb arc of 27 degrees is a swipe', 'move', a.r.decision.type);
a = play(DO, [[0, 100, 100], [20, 100, 125], [40, 103, 160], [60, 108, 200], [80, 112, 250], [100, 115, 300]]);
eq('a 200 px vertical scroll with 15 px drift is a scroll', 'scroll', a.all[0].type);
a = play(DO, [[0, 100, 100], [40, 125, 100], [80, 150, 140], [120, 195, 250], [160, 196, 250]]);
eq('once it is a swipe, vertical movement is ignored', 'move', a.r.decision.type);

var DG = {width: 300, grip: false, col: 1, cols: 4, cfg: G.DOING};
var HG = {width: 300, grip: false, col: 1, cols: 4, cfg: G.HELD};
g = G.create(DG); g.down(0, 100, 100);
eq('on the Doing screen holding still starts a drag', 'drag', g.tick(5000).decision.type);
g = G.create(HG); g.down(0, 100, 100);
eq('on a button or a card with no place to go holding still never starts one', null, g.tick(5000).decision);
a = play({width: 300, grip: true, col: 1, cols: 4, cfg: G.DOING}, [[0, 280, 100], [50, 281, 140], [100, 281, 200]]);
eq('on the Doing screen a vertical move from the right edge is a scroll, not a rank', 'scroll', a.all[0].type);
eq('the Doing config has no grip strip and drags after the same hold as the board', [0, G.CFG.hold], [G.DOING.grip, G.DOING.hold]);
eq('a card with no place to go is never dragged', Infinity, G.HELD.hold);
a = play(HG, [[0, 100, 100], [1000, 100, 101], [1100, 100, 101]]);
eq('there a tap with a long pause is still a tap', 'tap', a.r.decision.type);

// edge pan while dragging: two stages, armed by moving, after a dwell, time-based
var ES = G.edgeSpeed;
eq('the edge pan is 0 before the finger has moved towards the edge', 0, ES(10, false, 1000));
eq('the edge pan is 0 for a finger that starts in the zone and does not move', 0, ES(40, false, 5000));
eq('the edge pan is 0 during the dwell', 0, ES(40, true, 249));
eq('the edge pan is 0 outside the zone even when armed', 0, ES(G.CFG.edgeZone, true, 1000));
eq('the slow stage pans 180 px per second', 180, ES(60, true, 250));
eq('the slow stage is the same from the zone edge to the start of the ramp', [180, 180], [ES(71, true, 300), ES(G.CFG.edgeFast + G.CFG.edgeRamp, true, 300)]);
eq('the fast stage pans 650 px per second', 650, ES(10, true, 250));
eq('the fast stage starts 24 px from the edge', 650, ES(24, true, 250));
eq('a finger past the edge still pans at the fast speed', 650, ES(-20, true, 250));
var mono = true, prev = 1e9;
for (var dd = 80; dd >= -5; dd -= 0.5) { var sp = ES(dd, true, 400); if (sp < prev && prev !== 1e9) mono = false; prev = sp; }
eq('the edge pan never slows down as the finger gets closer to the edge', true, mono);
var mid = ES(28, true, 400);
eq('between the stages the speed is between 180 and 650', true, mid > 180 && mid < 650);
eq('the vertical list pans 150 px per second slow and 500 fast', [150, 500], [ES(50, true, 300, G.VERT), ES(5, true, 300, G.VERT)]);
function integrate(fps, dist) { var dt = 1000 / fps, px = 0; for (var t = 0; t < 1000 - 1e-6; t += dt) px += ES(dist, true, 500) * dt / 1000; return px; }
eq('the pan covers the same distance in one second at 60 and 120 frames per second (slow stage)', true, Math.abs(integrate(60, 50) - integrate(120, 50)) < 1);
eq('the pan covers the same distance in one second at 60 and 120 frames per second (fast stage)', true, Math.abs(integrate(60, 8) - integrate(120, 8)) < 1);
eq('one second in the slow stage is about 180 px', true, Math.abs(integrate(120, 50) - 180) < 1);

console.log(runs + ' gesture checks, ' + fails + ' failed');
process.exit(fails === 0 ? 0 : 1);
