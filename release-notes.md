Little Kanban 0.2.0-alpha2 — cards can move.

What works (built and run in CI; the emulator test adds a card, opens its sheet and presses "Next column"):
- Tap a card: a bottom sheet to edit the title and note, move it to the previous or next column, up or down one place, to any column ("Move to…"), or archive it. "Start focus" is there but disabled until the timer is built.
- Swipe a card sideways more than 30% of its width to move it one column (red tint going left, blue going right); a shorter swipe springs back. A vertical move scrolls and never changes anything.
- Drag the grip (⋮⋮ strip at the right of a card) up or down: one place per 56 px.
- Long-press a card (0.4 s) and drag it to any column; a dashed placeholder shows where it will land, and the board scrolls at the screen edges.
- Every change shows "Undo" for 4 seconds.
- Menu ⋮: rename columns, set a column's role, set a work-in-progress limit, reorder, add a column. The Do Now count shows "4 / 3" in amber when over its limit; the limit never blocks.
- A card entering an Active or Blocked column gets its started time, entering Done sets its done time, leaving Done clears it. Every change is also written to the card's history.
- Pinch to change density, dark and light theme (from alpha1).

What does not work yet: focus timer, splitting cards, families, statistics, export and backup.

Not tested on a real phone. The swipe, grip and long-press thresholds (30%, 56 px, 400 ms, 10 px) are first guesses and need trying with a thumb. The gesture logic is tested on a PC (node) and the database rules by unit tests; the touch handling on the page was only exercised with simulated touches in a desktop browser.
