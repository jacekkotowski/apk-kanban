Little Kanban 0.2.0-alpha5 — big cards can be split into small steps, and a card that is stuck gets one quiet question.

Why: a card that is too big or stuck is where discouragement starts. This release helps with that without adding anything you must use: every new thing is behind More... or one short note at the bottom.

What changed (built in CI; the emulator test upgrades from alpha4 keeping a card, then splits a card into two steps and looks at the screen):
- Waiting note: when a card enters Waiting (swipe, panel, drag or Move to...), one small note at the bottom asks "Waiting on something?" with What is it? (one line, shown on the card as "Waiting: ..."), Split into smaller steps, Move elsewhere and Not now. It is not a dialog, it fades by itself and is not shown again for that card until it leaves Waiting and comes back.
- Split into steps: from the Waiting note or More... on a card. A short editor with the hint "One verb, one result you can see. About 10-30 minutes each." and three empty rows (add, remove, edit; pasting several lines fills the rows). Accept makes the filled rows into step cards at the top of Later, in your order. The original card stays where it is and becomes the parent.
- Copy prompt for Claude: a button in that editor copies a plain request to the clipboard. It contains only the card's title, first step and note (the editor says exactly which), asking for 3 to 7 small steps, one per line. Nothing is sent by the app; you paste it into Claude yourself and paste the answer back into the rows.
- Families: a card with steps and its steps form a family with one of 8 colours (blue, vermilion, green, purple, ochre, magenta, teal, slate), given in order. Each card of a family has a thick stripe in that colour and a round badge with the family's first letter, so the colour is never the only sign. Tap the badge to list the family's cards.
- Progress: a card with steps shows "2/5" counted from its steps that have no steps of their own. A card with steps is not counted as an action (not in "Finished today"). When the last step is finished, a quiet note asks "All steps finished - finish ... too?" (Finish / Not yet). Splitting a step is allowed and counts from the smallest steps; a card can never become its own step.
- Archiving a card with steps asks: archive the steps too, or keep them (they stay in their family without a parent).
- Doing screen: the "Today" line is hidden while it would only say 0 finished and 0 min. While a focus runs and its card is on the Doing screen, the header timer is hidden (the time shows once, in the card); on the board view the header timer stays.
- Database schema stays version 3 (the columns and tables for this were already there). Everything from alpha4 stays.

What does not work yet: statistics, export and backup. A split cannot be undone with the Undo bar (delete or archive the new steps instead).

Not tested on a real phone. Not tested: how the note and the split editor feel in use, typing on a real keyboard (the emulator types two steps), the Copy prompt button (clipboard), pasting a long answer from Claude, the colours of the family badge on a real screen in light and dark.
