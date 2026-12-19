Little Kanban 0.5.0-beta1 (pre-release): notes you can paste into and fold. Everything from 0.4.0-beta1 is unchanged, the widget included; install over it and your board is kept.

**New: notes in Markdown**
- **Paste or type** plain text or Markdown into a card's note, as before (or Share text from another app: it becomes a card in Later with the text as its note).
- **The note now shows formatted** in the card panel:
  - A line starting with `#`, `##` or `###` is a section with that name. **Sections start folded**; tap the name to open or close it.
  - Lines starting with `- `, `* ` or `1. ` are lists; `**bold**` is bold; `` `code` `` and blocks between ``` lines are shown in a typewriter font, exactly as typed.
  - Everything else stays exactly as you typed it.
- **A long note without headings** shows its first 5 lines and **Show all (N lines)**.
- **To edit:** tap the text of the note, or **Edit note**. The field grows with the text. Leaving the field saves and shows the note formatted again.
- At the large card size (pinch out), a board card shows the note's first line without the marks ("# Ideas" shows "Ideas").
- Nothing else changed: no new permission, no change to your data, backups and exports are the same.

**Please try on the phone**
1. Share a long Markdown text from another app (for example a note or an email) to Little Kanban; open the card in Later and fold and unfold its sections.
2. Tap the note, add a line with the keyboard open, then tap the title field: is the note saved and formatted again? Does the keyboard cover anything you need?
3. A large font size and dark mode: is the note readable, and are the section names easy to tap?
4. With TalkBack: does a section name read as collapsed or expanded?

**Not tested.** On a phone: all of the above. Automatically: the note's Markdown rules (43 checks on a PC), the panel in a desktop browser at 390 px in light and dark, and in an Android emulator a note typed with a heading that shows folded and opens with a tap. The 0.4.0-beta1 widget is still untested on a phone, as are TalkBack and the end-of-focus notification after a reboot.

Please report problems in Issues on GitHub, with phone model and Android version.
