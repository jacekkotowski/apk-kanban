Little Kanban 0.4.0-beta1 (pre-release): a home-screen widget. Everything from 0.3.0 is unchanged; install over it and your board is kept.

**New: the widget, "Your next thing and its Start"**
- **Add it:** press and hold an empty spot on the home screen, choose Widgets, find Little Kanban, drag it out. It is about 4 by 1 cells and can be resized. It follows light and dark mode and the phone's font size.
- **What it shows:**
  - Nothing in Doing: "Pick one thing to do"; a tap opens the app.
  - A card at the top of Doing: "#1 · its title" and its first step ("Next: ..."), with **Start 20 min** (the length you used last; shorter if your calendar shows less free time and that switch is on). One tap starts the focus, as in the app.
  - A card with steps: "Next step: ...". **Start** opens the app at Doing, where its own Start moves the step into Doing.
  - A focus running: the card, a clock (time left, or time so far for a stopwatch), "Session 2 on this card" and **Stop**. Stop logs the time; the app asks "What did you do?" the next time you open it.
  - A focus paused (in the app): the clock stands still, "Paused" and **Resume**.
  - If a focus runs on another card, the widget shows that one, so it can never start a second.
- Tapping the title opens the app. No lists, no counts, no red.
- **The clock costs no battery:** Android draws it itself; the app does not wake up each second. The widget is redrawn only when something changes.
- Start from the widget before the app has ever asked to show notifications starts the focus without a notification; the log is the same. The app asks the next time you open it.

**Please try on the phone**
1. Add the widget. Start from it. Lock the phone and look at the clock; wait for the end of the focus (or stop it) and check the notification.
2. Stop from the widget, then open the app and answer "What did you do?".
3. Pause in the app and Resume from the widget.
4. Switch the phone to dark mode, then to a large font size. Is the widget readable, and does the button stay easy to hit?
5. Move another card to the top of Doing while the widget is on screen: does it follow?

**Not tested.** Placing the widget and tapping its buttons needs a phone launcher and was not tested automatically, and not on a phone at all yet. The automatic tests cover the rules for what it shows (on a PC), and that the app starts and survives the system's widget update in an emulator. Everything else about 0.3.0 still applies: TalkBack and the end-of-focus notification after a reboot are untested.

Please report problems in Issues on GitHub, with phone model and Android version.
