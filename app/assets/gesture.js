// The card gesture state machine (PLAN.md section 4). Pure: no DOM, no timers. The page feeds it touch samples
// (time in ms, x, y in px) and acts on what it returns. Tested by `node tests/gesture.js`.
//
// states: candidate -> scroll | swipe-h | rank | drag | cancelled | done
// Every call returns {state, dx, dy, decision}. decision is null until the gesture is settled:
//   {type:'scroll'}                    hand the touch back to the browser; nothing is changed
//   {type:'tap'}                       finger lifted without moving: open the card sheet
//   {type:'move', dir:-1|1}            swipe committed: the card goes one column left or right (a mutation)
//   {type:'spring'}                    swipe too short, or no column there: the card springs back
//   {type:'rank', steps:n}             grip drag released: n places down (n>0) or up (n<0) (a mutation)
//   {type:'drag'}                      long press recognised: the page starts the drag (the drop is a mutation)
//   {type:'drop'}                      the drag finger lifted: the page drops the card where the placeholder is
//   {type:'cancel'}                    a second finger, or the system cancelled: nothing is changed
// One gesture yields at most one mutation (move, rank or drop); `mutations` counts them.
(function (root) {
  var CFG = {
    slop: 10,          // px of travel before the direction is decided
    ratio: 1.5,        // |dx| must exceed ratio * |dy| for a horizontal swipe
    hold: 400,         // ms of holding still for a long press
    holdMove: 8,       // px of travel that still counts as holding still
    commit: 0.3,       // share of the card's width a swipe must cover
    step: 56,          // px of grip drag per place of rank
    grip: 48           // width of the grip strip at the right of a card, px
  };

  // info: {width: card width px, grip: touch began in the grip strip, col: column index, cols: number of columns, cfg: overrides}
  function create(info) {
    info = info || {};
    var cfg = {};
    for (var k in CFG) cfg[k] = (info.cfg && info.cfg[k] != null) ? info.cfg[k] : CFG[k];
    var g = {state: 'candidate', t0: 0, x0: 0, y0: 0, dx: 0, dy: 0, far: 0, mutations: 0, started: false};

    function out(decision) {
      if (decision && (decision.type === 'move' || decision.type === 'rank' || decision.type === 'drop')) g.mutations++;
      return {state: g.state, dx: g.dx, dy: g.dy, decision: decision || null};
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
        g.t0 = t; g.x0 = x; g.y0 = y; g.dx = 0; g.dy = 0; g.far = 0; g.started = true;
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
        var dist = Math.sqrt(g.dx * g.dx + g.dy * g.dy);
        if (g.state === 'candidate') {
          if (dist > g.far) g.far = dist;
          if (dist <= cfg.slop) return out(d);
          var ax = Math.abs(g.dx), ay = Math.abs(g.dy);
          if (ax > cfg.ratio * ay) { g.state = 'swipe-h'; return out(null); }
          if (info.grip && ay >= ax) { g.state = 'rank'; return out(null); }
          g.state = 'scroll';   // vertical, or diagonal under the ratio: the browser scrolls
          return out({type: 'scroll'});
        }
        return out(d);
      },

      up: function (t, x, y) {
        if (finished()) return out(null);
        if (x != null && g.state === 'candidate') {   // the lift itself may be the first sample past the slop
          var early = self.move(t, x, y);
          if (early.decision && early.decision.type === 'scroll') return out(null);
        }
        if (x != null) { g.dx = x - g.x0; g.dy = y - g.y0; }
        var s = g.state;
        g.state = 'done';
        if (s === 'candidate') return out({type: 'tap'});
        if (s === 'swipe-h') {
          var to = target(g.dx);
          if (to >= 0 && Math.abs(g.dx) >= cfg.commit * (info.width || 1)) return out({type: 'move', dir: g.dx < 0 ? -1 : 1});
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
  // a second line: the first line of the note, or else the card's focus total. Pure, so it is tested here.
  var Dens = {
    mode: function (pct) { return pct <= 90 ? 's' : (pct >= 130 ? 'l' : 'm'); },
    sub: function (note, focusS) {
      var lines = String(note || '').split(/\r?\n/);
      for (var i = 0; i < lines.length; i++) { var t = lines[i].trim(); if (t) return t; }
      var m = Math.floor((focusS || 0) / 60);
      if (m < 1) return '';
      return (m < 60 ? m + ' min' : Math.floor(m / 60) + ' h ' + (m % 60) + ' min') + ' focused';
    }
  };

  var api = {create: create, CFG: CFG, Dens: Dens};
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  root.Gesture = api;
})(typeof window !== 'undefined' ? window : this);
