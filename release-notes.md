Little Kanban 0.3.0-alpha1 — the first step of v0.3: a friendlier swipe. Everything else is as in 0.2.0-beta1.

**What changed in the swipe**
- A swipe now means something, by the role of the column the card is in. On a Doing card, swipe right to finish it; swipe left to put it back in Later; swipe a long way left (past 60 % of the card) to move it to Waiting. A Later or Waiting card swiped right goes to Doing. A Finished card swiped left is reopened in Doing. A card in a column you made yourself still moves to the next or previous column.
- A swipe does exactly what the matching button in the card does (same questions, same notes, same Undo). A card with open steps cannot be finished by swiping: finish its steps.
- A quick flick is enough: a short, fast swipe counts even if it is under 30 % of the card. A slow short drag still springs back, and you can change your mind: drag back and let go, and nothing happens.
- Slightly diagonal thumb swipes now count as swipes (the angle limit is gentler), so fewer swipes turn into scrolling.
- While you drag, a word shows behind the card: Finish ✓, Later, Wait ⏸, Doing or Reopen. It fades in with distance and turns bold when letting go would do it. The old red tint is gone.
- A short tick (haptic) each time the swipe becomes armed, and again at the long swipe. It follows the phone's own vibration setting.
- The card slides out before the move and the bar says what happened, with Undo. With "reduce motion" on, there is no sliding.
- The Doing screen has the same swipe on its cards. Tapping Start, Pause, Stop or the card itself works as before.
- "How it works" describes the new swipe.

**What to try on the phone**
- Does the swipe feel right: the 30 % distance, the flick speed, the 60 % long swipe, the angle? These numbers are all in one place (`gesture.js`) and are easy to change.
- Is the tick noticeable but not annoying? Is the word behind the card easy to read, in day and night mode?
- Does swiping a Doing card feel safe next to scrolling the Doing screen up and down?
- Does the board still scroll sideways from the headers, and does hold-and-drag still work?

**Not tested on a phone.** The swipe was measured on a PC with real touch events in a desktop browser (a flick, a slow drag, a thumb arc, a scroll, the long swipe, taps) and the card finishing and Undo with a fast swipe in an Android emulator. Not tested: how it feels under a real thumb, the haptic tick (the emulator may have no vibration motor), TalkBack, and the earlier 0.2 limits (file dialogs, alarms and notifications with the screen off, pinch).
