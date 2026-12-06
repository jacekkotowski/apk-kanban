Little Kanban 0.3.0-beta3: the board pans more slowly, after Jacek's test of beta2 ("a bit too fast"). Everything else is as in 0.3.0-beta2. Your board is kept when you install over 0.3.0-beta2.

**Calmer panning**
- Dragging a card to the edge pans the board about a quarter slower: the slow stage is about 180 px per second (was 240), so one column takes about 2 seconds; the last strip at the edge is about 650 px per second (was 900). Scrolling a column's list while dragging is slower too.
- Panning the board with a finger between columns now stops at every column: one flick moves one column, never two or three.
- Fixed in beta2's last change: holding a card at the edge and then moving it no longer starts the pan at once; it waits about a quarter of a second.

**What to try on the phone**
- Is the drag pan now easy to control, or too slow? Is one column per flick right?

**Not tested on a phone.** The speeds were measured with real touch events in a desktop browser and the app ran in an Android emulator. The feel under a real thumb and the flick between columns on a phone are not tested.
