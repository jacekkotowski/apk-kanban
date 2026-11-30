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
eq('a horizontal swipe past 30 percent of the card width moves exactly one column right', {type: 'move', dir: 1}, a.r.decision);
eq('a swipe is one mutation', 1, a.g.mutations);

a = play(CARD, [[0, 250, 100], [50, 200, 101], [100, 150, 102], [150, 150, 102]]);
eq('a horizontal swipe left past 30 percent moves one column left', {type: 'move', dir: -1}, a.r.decision);

a = play(CARD, [[0, 100, 100], [50, 130, 100], [100, 160, 100]]);
eq('a short horizontal swipe springs back', {type: 'spring'}, a.r.decision);
eq('a short swipe makes no mutation', 0, a.g.mutations);

a = play(CARD, [[0, 100, 100], [50, 200, 100], [100, 200, 100]]);
eq('a swipe of exactly 30 percent plus a little moves', 'move', a.r.decision.type);
a = play(CARD, [[0, 100, 100], [50, 189, 100], [100, 189, 100]]);
eq('a swipe of 89 px on a 300 px card springs back', 'spring', a.r.decision.type);

a = play(CARD, [[0, 100, 100], [50, 130, 125], [100, 160, 150]]);
eq('a diagonal move under the 1.5 ratio is a scroll', 'scroll', a.all[0].type);
eq('a diagonal move never mutates', 0, a.g.mutations);

a = play(CARD, [[0, 100, 100], [50, 145, 130], [100, 145, 130]]);
eq('a move at about 1.5 to 1 but under it is still a scroll', 'scroll', a.all[0].type);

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
eq('a large card with neither note nor focus shows nothing', '', D.sub('', 0));
eq('under a minute of focus shows nothing', '', D.sub(undefined, 50));

console.log(runs + ' gesture checks, ' + fails + ' failed');
process.exit(fails === 0 ? 0 : 1);
