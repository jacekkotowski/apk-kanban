// A card note drawn from a small Markdown subset (PLAN.md section 13): # ## ### headings are sections that fold, "- " "* " "1. " lines
// are lists (one level), **bold**, `code`, fenced ``` blocks. Everything else stays as typed. Pure: no DOM here, so node tests it
// (tests/md.js); the page turns the blocks into nodes with textContent only, never innerHTML.
(function (root) {
  'use strict';
  var HEAD = /^ {0,3}(#{1,3})[ \t]+(.*?)(?:[ \t]+#+)?[ \t]*$/, FENCE = /^ {0,3}```/, BUL = /^ {0,3}[-*][ \t]+(.*)$/, NUM = /^ {0,3}(\d{1,9})[.)][ \t]+(.*)$/;

  // "a **b** `c`" -> [{t:'text',s:'a '},{t:'b',s:'b'},{t:'text',s:' '},{t:'code',s:'c'}]. A lone or unclosed mark is plain text.
  function inline(s) {
    var out = [], re = /`([^`]+)`|\*\*(\S(?:[^]*?\S)?)\*\*/g, at = 0, m;
    while ((m = re.exec(s)) !== null) {
      if (m.index > at) out.push({t: 'text', s: s.slice(at, m.index)});
      out.push(m[1] !== undefined ? {t: 'code', s: m[1]} : {t: 'b', s: m[2]});
      at = re.lastIndex;
    }
    if (at < s.length) out.push({t: 'text', s: s.slice(at)});
    return out;
  }

  function lines(text) {
    var ls = String(text || '').replace(/\r\n?/g, '\n').split('\n');
    while (ls.length && !ls[ls.length - 1].trim()) ls.pop();
    return ls;
  }

  // The note as blocks: {type:'p', lines:[inline]}, {type:'list', ordered, start, items:[inline]}, {type:'code', text},
  // {type:'sec', level, title:inline, body:[blocks]}. A section runs to the next heading of the same or a higher level (fewer #).
  // Returns {blocks, heads (true when there is a heading outside code), lines (the number of lines, trailing blank ones not counted)}.
  function parse(text) {
    var ls = lines(text), top = [], stack = [{level: 0, body: top}], cur = null, heads = false;
    function body() { return stack[stack.length - 1].body; }
    for (var i = 0; i < ls.length; i++) {
      var l = ls[i], m;
      if (FENCE.test(l)) {
        var code = [];
        for (i++; i < ls.length && !FENCE.test(ls[i]); i++) code.push(ls[i]);
        body().push({type: 'code', text: code.join('\n')}); cur = null; continue; // an unclosed fence runs to the end
      }
      if (!l.trim()) { cur = null; continue; }
      if ((m = HEAD.exec(l)) && m[2].trim()) { // a bare "#" stays text: a section needs a name
        var lv = m[1].length; heads = true; cur = null;
        while (stack[stack.length - 1].level >= lv) stack.pop();
        var sec = {type: 'sec', level: lv, title: inline(m[2]), body: []};
        body().push(sec); stack.push({level: lv, body: sec.body}); continue;
      }
      var bm = BUL.exec(l), nm = bm ? null : NUM.exec(l);
      if (bm || nm) {
        var ord = !!nm;
        if (!cur || cur.type !== 'list' || cur.ordered !== ord) { cur = {type: 'list', ordered: ord, start: ord ? +nm[1] : 1, items: []}; body().push(cur); }
        cur.items.push(inline(bm ? bm[1] : nm[2])); continue;
      }
      if (!cur || cur.type !== 'p') { cur = {type: 'p', lines: []}; body().push(cur); }
      cur.lines.push(inline(l)); // deeper indents stay: the page keeps white space
    }
    return {blocks: top, heads: heads, lines: ls.length};
  }

  // The whole note as one fold (PLAN.md 14.1): {first: its first line without marks (the fold's name), rest: the text after it}.
  // When the first line opens a code fence the fence stays whole in the rest, so the name is the first code line and nothing is lost.
  function split(text) {
    var ls = lines(text), i = 0;
    while (i < ls.length && !ls[i].trim()) i++;
    if (i === ls.length) return {first: '', rest: ''};
    if (FENCE.test(ls[i])) return {first: first(text), rest: ls.slice(i).join('\n')};
    return {first: plain(ls[i]), rest: ls.slice(i + 1).join('\n').replace(/^\s*\n/, '')};
  }

  // One line without its marks: "# Ideas" -> "Ideas", "- **eggs**" -> "eggs".
  function plain(line) {
    var s = String(line || ''), m;
    if ((m = HEAD.exec(s))) s = m[2]; else if ((m = BUL.exec(s))) s = m[1]; else if ((m = NUM.exec(s))) s = m[1] + '. ' + m[2];
    return inline(s).map(function (x) { return x.s; }).join('').trim();
  }

  // The note's first line that says something, without marks (the board card's second line at large density). Fence lines are skipped.
  function first(text) {
    var ls = lines(text);
    for (var i = 0; i < ls.length; i++) { if (FENCE.test(ls[i])) continue; var p = plain(ls[i]); if (p) return p; }
    return '';
  }

  var api = {parse: parse, inline: inline, split: split, plain: plain, first: first};
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  root.Md = api;
})(typeof window !== 'undefined' ? window : this);
