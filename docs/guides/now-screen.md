# Now screen

One calm screen that answers a single question: **what am I supposed to be doing right now?**

It is made for the days when energy, motivation and concentration are all low. You open it, you see the block you are in, and you do that. There is nothing to choose and nothing to earn.

## Open it
- Tap the **Now** button at the bottom of Home.
- Or route to it from a widget or notification with `go = "now"`.

## What you see
- **Right now**: the name of the current block, in a full-screen colour.
- **Start to end, and minutes left.** A block that crosses midnight (sleep, 23:00 to 07:00) counts correctly.
- **Next**: the next block that starts later today, with its start time.
- **Low-energy mode** (switch at the bottom): adds one line, "Just start. Two minutes is enough. You are allowed to stop after that."
- With no blocks yet, a button takes you to **Not-free blocks** to add them. With a gap between blocks, it says nothing is scheduled and suggests rest or one small thing.

The screen refreshes itself every 15 seconds.

## Where the blocks come from
The Now screen reads the same **Not-free blocks** as the gate (name, start, end, days of the week, optional date). Nothing new to set up. It uses the same rules as the gate to decide which block is active today.

## Colours
The colour comes from the words in the block's name (English or Arabic):

| Name contains | Colour | Meaning |
|---|---|---|
| sleep, bed, نوم | indigo | Sleep |
| screen, شاشة | teal | Screen-free time |
| course, class, lecture, lesson, كورس, محاضرة | blue | Courses |
| study, homework, revise, مذاكرة, دراسة | green | Studying |
| activity, other, hobby, نشاط | purple | Another activity |
| phone, free, break, موبايل, فراغ, استراحة | orange | Free time for the phone |
| anything else | grey | Unsorted |

The first matching row wins, from the top. So name a block "Screen-free time" and it turns teal; "Free time (phone)" turns orange.

A future version may let you pick the kind from a list instead of using the name.

## Code
- `ui/NowScreen.kt`: the screen.
- `data/NowLogic.kt`: the pure logic (kind from name, minutes left, current block, next block). Covered by `NowLogicTest`.
- `ui/FocusApp.kt`: the `now` destination and the Home button.
