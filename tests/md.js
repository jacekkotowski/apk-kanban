// Tests of the note's Markdown subset (PLAN.md 13.3). Run: node tests/md.js (exit code 1 when any check fails).
var M = require('../app/assets/md.js');
var fails = 0, runs = 0;
function eq(name, want, got) {
  runs++;
  if (JSON.stringify(want) !== JSON.stringify(got)) { fails++; console.log('FAIL ' + name + ': wanted ' + JSON.stringify(want) + ' got ' + JSON.stringify(got)); }
}
function T(s) { return {t: 'text', s: s}; }
function types(bs) { return bs.map(function (b) { return b.type; }); }

var r = M.parse('intro line\n# Shopping\n- eggs\n## Later\nmilk\n# Work\ncall Ann');
eq('text before the first heading is open, at the top', ['p', 'sec', 'sec'], types(r.blocks));
eq('a heading starts a section with its name', [T('Shopping')], r.blocks[1].title);
eq('a section holds what follows it, a deeper heading nested inside', ['list', 'sec'], types(r.blocks[1].body));
eq('a section ends at the next heading of the same level', [T('Work')], r.blocks[2].title);
eq('a deeper section ends at a higher heading', ['p'], types(r.blocks[1].body[1].body));
eq('the parse says the note has headings', true, r.heads);
eq('the parse counts the lines', 7, r.lines);

var r2 = M.parse('### Deep\na\n# Top\nb');
eq('a higher heading after a deeper one is not nested in it', ['sec', 'sec'], types(r2.blocks));
eq('a section keeps its level', [3, 1], r2.blocks.map(function (b) { return b.level; }));

var l = M.parse('- one\n* two\n- three').blocks;
eq('lines with - and * make one list', 1, l.length);
eq('the list has every item', [[T('one')], [T('two')], [T('three')]], l[0].items);
var o = M.parse('3. c\n4) d').blocks;
eq('numbered lines make an ordered list that starts at the first number', [true, 3, 2], [o[0].ordered, o[0].start, o[0].items.length]);
eq('a numbered line after a bulleted one starts a new list', ['list', 'list'], types(M.parse('- a\n1. b').blocks));
eq('a blank line ends a list', ['list', 'list'], types(M.parse('- a\n\n- b').blocks));
eq('a deeper indent stays plain text with its spaces', [[T('    - deep')]], M.parse('    - deep').blocks[0].lines);

eq('bold and code are found', [T('a '), {t: 'b', s: 'big'}, T(' and '), {t: 'code', s: 'x = 1'}], M.inline('a **big** and `x = 1`'));
eq('a lone star is plain text', [T('2 * 3 = 6')], M.inline('2 * 3 = 6'));
eq('an unclosed bold mark is plain text', [T('**not closed')], M.inline('**not closed'));
eq('bold inside code stays code', [{t: 'code', s: '**x**'}], M.inline('`**x**`'));

var f = M.parse('before\n```\n# not a heading\n- not a list\n```\nafter').blocks;
eq('a fenced block keeps its lines and its marks', ['p', 'code', 'p'], types(f));
eq('the fenced text is kept as typed', '# not a heading\n- not a list', f[1].text);
eq('a heading inside a fence does not count as a heading', false, M.parse('```\n# x\n```').heads);
eq('an unclosed fence runs to the end', [{type: 'code', text: 'a\nb'}], M.parse('```\na\nb').blocks);

eq('html comes out as text', [[T('<b>hi</b> <script>alert(1)</script>')]], M.parse('<b>hi</b> <script>alert(1)</script>').blocks[0].lines);
eq('a single line break is kept as a new line in the paragraph', 2, M.parse('one\ntwo').blocks[0].lines.length);
eq('a blank line starts a new paragraph', ['p', 'p'], types(M.parse('one\n\ntwo').blocks));
eq('a hash without a space is text, not a heading', ['p'], types(M.parse('#tag').blocks));
eq('a bare hash is text, not a section without a name', ['p'], types(M.parse('# ').blocks));
eq('a hash at the end of a word stays in the heading', [T('Learn C#')], M.parse('# Learn C#').blocks[0].title);
eq('closing hashes after a space are dropped', [T('Title')], M.parse('## Title ##').blocks[0].title);
eq('four hashes are text', ['p'], types(M.parse('#### four').blocks));
eq('windows line ends are read as line ends', 2, M.parse('a\r\nb').blocks[0].lines.length);

var long = 'l1\nl2\nl3\nl4\nl5\nl6\nl7\n\n';
eq('a note without headings reports its line count, trailing blank lines not counted', [false, 7], [M.parse(long).heads, M.parse(long).lines]);
eq('split gives the first line without marks and the rest', {first: 'Shopping', rest: '- eggs\nmilk'}, M.split('\n## Shopping\n- eggs\nmilk'));
eq('a note of one line has no rest', {first: 'Buy stamps', rest: ''}, M.split('Buy stamps\n\n'));
eq('a blank line after the first line is not kept at the start of the rest', {first: 'Title', rest: 'body'}, M.split('Title\n\nbody'));
eq('a note whose first line opens a fence keeps the fence in the rest', {first: 'x = 1', rest: '```\nx = 1\n```'}, M.split('```\nx = 1\n```'));
eq('an empty note splits into nothing', {first: '', rest: ''}, M.split(''));
eq('an empty note gives no blocks', {blocks: [], heads: false, lines: 0}, M.parse(''));
eq('a note of blank lines gives no blocks', 0, M.parse('\n  \n').blocks.length);

eq('plain removes the heading mark', 'Ideas', M.plain('# Ideas'));
eq('plain removes a list mark and bold', 'eggs', M.plain('- **eggs**'));
eq('plain keeps the number of a numbered line', '2. call', M.plain('2. call'));
eq('first skips blank lines and removes marks', 'Shopping', M.first('\n\n## Shopping\n- eggs'));
eq('first skips the fence line and gives the code', 'x = 1', M.first('```\nx = 1\n```'));
eq('first of an empty note is empty', '', M.first(''));
eq('first of plain text is its first line', 'Buy stamps', M.first('Buy stamps\nat the post office'));

console.log('md: ' + runs + ' checks, ' + fails + ' failed');
if (fails) process.exit(1);
