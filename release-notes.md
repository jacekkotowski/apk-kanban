Little Kanban 0.5.0-beta2 (pre-release): calmer and friendlier, after the first try of beta1. Install over 0.5.0-beta1 and your board is kept.

**Less on the screen**
- **Doing:** one blue button, the first card's **Start 20 min**, now 48 px high instead of 64. The second and third cards have a small **Start** at the right of their text and no "Other length" of their own (it is in their card panel). The "#1 #2 #3" labels are gone; the order shows it (a screen reader still says it). Cards have less padding, so three fit with room to spare.
- **Card panel:** Start, Finish and More are smaller, and "Start 20 min" stays on one line. More... no longer has "Previous column" and "Next column": **Move to...**, **Later** and **Wait** do the same.

**Notes fold as one**
- A note longer than one line now folds as a whole: you see a small triangle and its first line. Tap the triangle (or the line) to open it, and again to close it. Its own `#` sections still fold inside.
- **Edit** sits at the right of the note. "Show all" is gone; the fold does its job.

**Pasting a long text makes a title and a note**
- Paste a long text into an empty **Add something**, **Add a card** or **Add to Later** field: its beginning becomes the title and the rest goes into the note ("The rest goes into the note" shows for a moment).
- The title is the first line; a first line longer than 80 characters is cut at a space and ends with "…", and the note keeps the whole line. Sharing text from another app now follows the same rule (it used to keep up to 200 characters in the title).

**Please try on the phone**
1. Is the Doing screen calmer? Are the small Start buttons easy to hit?
2. Open a card with a long note: fold and unfold it with the triangle; tap Edit.
3. Copy a paragraph from another app and paste it into Add something: is the title the right beginning, and is the whole text in the note?

**Not tested on a phone.** Automatically: the rule for title and note (on a PC), the screens in a desktop browser at 390 px in light and dark, and in an Android emulator a note that folds and opens. Pasting on the phone's keyboard, TalkBack and the widget (0.4.0-beta1) are untested on a phone.

Please report problems in Issues on GitHub, with phone model and Android version.
