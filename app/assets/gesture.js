// The card gesture state machine (PLAN.md section 4). Pure: no DOM, no timers. The page feeds it touch samples
// (time in ms, x, y in px) and acts on what it returns. Tested by `node tests/gesture.js`.
//
// states: candidate -> scroll | swipe-h | rank | drag | cancelled | done
// Every call returns {state, dx, dy, decision}. decision is null until the gesture is settled:
//   {type:'scroll'}                    hand the touch back to the browser; nothing is changed
//   {type:'tap'}                       finger lifted without moving: open the card sheet
//   {type:'move', dir:-1|1, long, fling} swipe committed: the page asks swipeTarget for the destination (a mutation)
//   {type:'spring'}                    swipe too short, or no column there: the card springs back
//   {type:'rank', steps:n}             grip drag released: n places down (n>0) or up (n<0) (a mutation)
//   {type:'drag'}                      long press recognised: the page starts the drag (the drop is a mutation)
//   {type:'drop'}                      the drag finger lifted: the page drops the card where the placeholder is
//   {type:'cancel'}                    a second finger, or the system cancelled: nothing is changed
// Every result also carries the preview: ok (a destination exists for this direction), armed (past the commit distance),
// long (past the long distance and a long destination exists), dir. The page shows the label and ticks when these rise.
// info.offer(dir, long) returns the destination (any truthy value; the long one must differ from the short one to count as long); without it a swipe moves to the neighbour column (info.col, info.cols).
// One gesture yields at most one mutation (move, rank or drop); `mutations` counts them.
(function (root) {
  var CFG = {
    slop: 10,          // px of travel before the direction is decided
    ratio: 1.2,        // |dx| must exceed ratio * |dy| for a horizontal swipe
    hold: 400,         // ms of holding still for a long press
    holdMove: 8,       // px of travel that still counts as holding still
    commit: 0.3,       // share of the card's width a swipe must cover
    long: 0.6,         // share of the width that arms the long swipe (where there is one)
    fling: 0.6,        // px/ms over the last flingWin ms: a fast flick commits
    flingWin: 80,      // ms of samples the fling speed is read from
    flingMin: 40,      // px a fling must have travelled
    step: 56,          // px of grip drag per place of rank
    grip: 48,          // width of the grip strip at the right of a card, px
    // edge pan while a card is dragged (edgeSpeed): distances are px from the screen edge the finger is approaching, speeds px per second
    edgeZone: 72,      // the finger must be this close to the edge for any pan
    edgeFast: 24,      // the last px before the edge: the fast stage
    edgeSlow: 180,     // slow stage speed (horizontal board)
    edgeMax: 650,      // fast stage speed (horizontal board)
    edgeRamp: 8,       // px over which the speed rises from slow to fast, so there is no jump
    edgeArm: 24,       // px the finger must have moved towards the edge since the drag began
    edgeDwell: 250     // ms the finger must have stayed in the zone before the pan starts
  };
  // The vertical card list uses the same rules with lower speeds: pass as the cfg of edgeSpeed.
  var VERT = {edgeSlow: 150, edgeMax: 500};

  // Speed in px per second of the pan towards an edge. dist = px from that edge (may be negative past it), armed = the finger has moved
  // edgeArm px towards the edge, dwellMs = time the finger has been in the zone. 0 unless armed, dwelt and inside the zone.
  function edgeSpeed(dist, armed, dwellMs, cfg) {
    var c = {};
    for (var k in CFG) c[k] = (cfg && cfg[k] != null) ? cfg[k] : CFG[k];
    if (!armed || dwellMs < c.edgeDwell || dist >= c.edgeZone) return 0;
    var slowTo = c.edgeFast + c.edgeRamp;                 // the slow stage ends here and the ramp begins
    if (dist >= slowTo) return c.edgeSlow;
    if (dist <= c.edgeFast) return c.edgeMax;
    return c.edgeMax - (c.edgeMax - c.edgeSlow) * (dist - c.edgeFast) / c.edgeRamp;
  }

  // The Doing screen has no rank grip: pass as info.cfg. HELD: a card there that has no place to be dragged to (another column's, or the only one), or a press on one of its buttons.
  var DOING = {hold: CFG.hold, grip: 0}, HELD = {hold: Infinity, grip: 0};

  // info: {width: card width px, grip: touch began in the grip strip, col: column index, cols: number of columns, cfg: overrides}
  function create(info) {
    info = info || {};
    var cfg = {};
    for (var k in CFG) cfg[k] = (info.cfg && info.cfg[k] != null) ? info.cfg[k] : CFG[k];
    var g = {pts: [], state: 'candidate', t0: 0, x0: 0, y0: 0, dx: 0, dy: 0, far: 0, mutations: 0, started: false};

    function out(decision) {
      if (decision && (decision.type === 'move' || decision.type === 'rank' || decision.type === 'drop')) g.mutations++;
      var p = preview();
      return {state: g.state, dx: g.dx, dy: g.dy, decision: decision || null, ok: p.ok, armed: p.armed, long: p.long, dir: p.dir};
    }
    // what the finger's distance means right now; only meaningful in swipe-h, and recomputed every sample so moving back disarms
    function offered(dir, lg) { return info.offer ? !!info.offer(dir, lg) : target(dir) >= 0; }
    function preview() {
      if (g.state !== 'swipe-h' && !(g.state === 'done' && g.swiped)) return {ok: false, armed: false, long: false, dir: 0};
      var dir = g.dx < 0 ? -1 : 1, d = Math.abs(g.dx), w = info.width || 1;
      var ok = offered(dir, false);
      // the long target is worked out on its own: a board with Waiting but no Later still has a long swipe to Waiting
      var lg = !!info.offer && dir < 0 && d >= cfg.long * w && !!info.offer(dir, true) && info.offer(dir, true) !== info.offer(dir, false);
      return {ok: ok || lg, armed: (ok && d >= cfg.commit * w) || lg, long: lg, dir: dir};
    }
    // speed over the samples of the last flingWin ms, px/ms signed like dx
    function speed() {
      var n = g.pts.length; if (n < 2) return 0;
      var last = g.pts[n - 1], i = n - 1;
      while (i > 0 && last[0] - g.pts[i - 1][0] <= cfg.flingWin) i--;
      var o = g.pts[i], dt = last[0] - o[0];
      return dt > 0 ? (last[1] - o[1]) / dt : 0;
    }
    function finished() { return g.state === 'done' || g.state === 'cancelled' || g.state === 'scroll'; }
    function target(dx) {
      var to = (info.col || 0) + (dx < 0 ? -1 : 1);
      return to >= 0 && to < (info.cols || 1) ? to : -1; // no move left of the first or right of the last column
    }
    // a long press is a finger held still for cfg.hold ms; checked on every sample and on the page's timer
    function holdCheck(t) {
      if (g.state === 'candidate' && g.started && t - g.t0 >= cfg.hold && g.far <= cfg.holdMove) {
        g.state = 'drag';
        return {type: 'drag'};
      }
      return null;
    }

    var self = {
      get mutations() { return g.mutations; },
      get state() { return g.state; },
      target: target,

      down: function (t, x, y) {
        g.t0 = t; g.x0 = x; g.y0 = y; g.dx = 0; g.dy = 0; g.far = 0; g.started = true; g.pts = [[t, x, y]];
        return out(null);
      },

      // timer tick from the page: only a long press can happen without a move
      tick: function (t) {
        var d = holdCheck(t);
        return out(d);
      },

      move: function (t, x, y) {
        if (finished()) return out(null);
        var d = holdCheck(t);
        g.dx = x - g.x0; g.dy = y - g.y0;
        if (g.state === 'swipe-h' || g.state === 'candidate') g.pts.push([t, x, y]);
        var dist = Math.sqrt(g.dx * g.dx + g.dy * g.dy);
        if (g.state === 'candidate') {
          if (dist > g.far) g.far = dist;
          if (dist <= cfg.slop) return out(d);
          var ax = Math.abs(g.dx), ay = Math.abs(g.dy);
          if (ax > cfg.ratio * ay) { g.state = 'swipe-h'; return out(null); }
          if (info.grip && cfg.grip > 0 && ay >= ax) { g.state = 'rank'; return out(null); }
          g.state = 'scroll';   // vertical, or diagonal under the ratio: the browser scrolls
          return out({type: 'scroll'});
        }
        return out(d);
      },

      up: function (t, x, y) {
        if (finished()) return out(null);
        var s0 = g.state;
        if (x != null && g.state === 'candidate') {   // the lift itself may be the first sample past the slop
          var early = self.move(t, x, y);
          if (early.decision && early.decision.type === 'scroll') return out(null);
        }
        if (x != null) { g.dx = x - g.x0; g.dy = y - g.y0; if (s0 === 'swipe-h' && g.pts[g.pts.length - 1][0] !== t) g.pts.push([t, x, y]); }
        var s = g.state;
        g.state = 'done';
        if (s === 'candidate') return out({type: 'tap'});
        if (s === 'swipe-h') {
          g.swiped = true;
          var p = preview(), v = speed();
          var fling = Math.abs(g.dx) >= cfg.flingMin && Math.abs(v) >= cfg.fling && (v < 0) === (g.dx < 0);
          if (p.ok && (p.armed || fling)) return out({type: 'move', dir: p.dir, long: p.long, fling: fling && !p.armed});
          return out({type: 'spring'});
        }
        if (s === 'rank') {
          var n = g.dy < 0 ? -Math.floor(-g.dy / cfg.step) : Math.floor(g.dy / cfg.step);
          return n === 0 ? out({type: 'spring'}) : out({type: 'rank', steps: n});
        }
        if (s === 'drag') return out({type: 'drop'});
        return out(null);
      },

      // a second finger, or the system cancelling the touch
      cancel: function () {
        if (finished()) return out(null);
        g.state = 'cancelled';
        return out({type: 'cancel'});
      }
    };
    return self;
  }

  // Card density on the board (the pinch size in percent): 90 or less shows only the family stripe and the title, 130 or more also
  // a second line: the first line of the note, or else the card's newest log line, or else its focus total. Pure, so it is tested here.
  var Dens = {
    mode: function (pct) { return pct <= 90 ? 's' : (pct >= 130 ? 'l' : 'm'); },
    sub: function (note, focusS, logLine) {
      var lines = String(note || '').split(/\r?\n/);
      for (var i = 0; i < lines.length; i++) { var t = lines[i].trim(); if (t) return t; }
      if (logLine && String(logLine).trim()) return String(logLine).trim();
      var m = Math.floor((focusS || 0) / 60);
      if (m < 1) return '';
      return (m < 60 ? m + ' min' : Math.floor(m / 60) + ' h ' + (m % 60) + ' min') + ' focused';
    }
  };

  // Where a swipe sends a card, by the ROLE of the column it is in (PLAN.md 10.2), never by name or place.
  // columns: [{id, role}] in board order. "The column for role R" is the first column with that role. dir -1 left, 1 right.
  // Only an active card has a long swipe (left = blocked); for every other role long is the same as a short one.
  // A custom column moves to its neighbour: pass idx, the card's own column index. Returns the column or null (nothing there).
  function swipeTarget(role, dir, long, columns, idx) {
    columns = columns || [];
    function forRole(r) { for (var i = 0; i < columns.length; i++) if (columns[i].role === r) return columns[i]; return null; }
    var to = null;
    if (role === 'backlog') to = dir > 0 ? forRole('active') : null;
    else if (role === 'active') to = dir > 0 ? forRole('done') : ((long && forRole('blocked')) || forRole('backlog'));
    else if (role === 'blocked') to = dir > 0 ? forRole('active') : forRole('backlog');
    else if (role === 'done') to = dir > 0 ? null : forRole('active');
    else to = idx != null && idx + dir >= 0 && idx + dir < columns.length ? columns[idx + dir] : null;
    return to || null;
  }

  var api = {create: create, CFG: CFG, VERT: VERT, edgeSpeed: edgeSpeed, DOING: DOING, HELD: HELD, Dens: Dens, swipeTarget: swipeTarget};
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  root.Gesture = api;
})(typeof window !== 'undefined' ? window : this);
