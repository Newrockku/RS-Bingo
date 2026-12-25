# RS-Bingo

Follow your clan's [rs-bingo.com](https://rs-bingo.com) bingo event from inside
RuneLite: your team's board, what each tile needs, who has done what, and how your
team is placed — plus submitting drops without leaving the game.

## Getting started

1. Open **RS-Bingo** in the sidebar.
2. Open the settings (the wrench) and either:
   - paste the **Event code** your organiser gave you (something like `NSM930`), or
   - paste an **Account token** and pick your event from a list — see below.
3. The board loads, and refreshes itself every minute.

### Listing your own events

Rather than typing event codes, you can link your account once and have every event
you belong to appear in an **Event** dropdown at the top of the panel.

1. Sign in on rs-bingo.com and open your **Dashboard**.
2. In the **RuneLite plugin** panel, press **Show**, then **Copy**.
3. Paste it into *Settings → RS-Bingo → **Account token***.

That token only lists your events. It cannot change an event, submit anything, or
sign in as you. To invalidate it, press **Generate new** on the dashboard — the old
one stops working immediately, so remember to paste the new one.

## The panel

Across the top: your event, the team you're viewing, and the colour theme. Under them,
the event's name and countdown, your team's points and finished tiles, and **Open full
board**. Below:

**The board.** Each tile shows its artwork, a progress bar along the bottom, and in
the corner either what it's worth (`10p`) or — on Showdown events — the tier reached
(`T3`). A gold border means finished. Hover for a summary, click for the full view.

**Collection Log.** On Showdown events with a collection log, the items sit right
under the board, grouped by boss or raid, with each group's tally (`3/10`). Items
your team doesn't have yet are greyed out, like the in-game log. A dashed border and
a `?` mean someone has sent proof and it's waiting on a reviewer. Obtained items are
in full colour, and a finished group gets a gold border. Single items not tied to a
boss are listed together under **Other items**. Click the heading to fold the log
away when you want the standings.

(On the website the log wraps around the board. A sidebar is too narrow for that,
so it's listed underneath, the same way the site shows it on a phone.)

**Open full board.** Opens the board in a window of its own, at whatever size you
make it. Drag it to a second monitor or maximise it. Tiles look as they do on the
website: each item is an icon that lights up once it's approved, with a dashed edge
while it waits for review. Hover one to see its name. The collection log is laid out
around the board exactly as the website lays it out, and hovering an item outlines
its whole group. Click a tile or an item to open it in the column on the right. You
can submit from there too. The window shows the same team as the panel and updates
with it.

The board fills the window's width, as it does on the website, and you scroll down
for the rest. **Whole board** fits all of it in the window instead, and **−** and **+**
make it smaller or bigger. So do Ctrl with the mouse wheel, and Ctrl with +, - and 0.
The size you pick is remembered.

Over the board is the website's own header: your team and who is on it, its points and
completed tiles, the codeword, and a small numbered map. From there you can:

- **Switch event, team or theme** from the dropdowns. They are the panel's own, so
  changing one changes both. (**Event** needs a linked account, as in the panel.)
- **Read the organiser's announcement**, if there is one. Press **×** to close it. It
  comes back only if the organiser changes it.
- **Show the codeword** by clicking on it. It starts covered, so it isn't on show if you
  stream. You only need it for submitting on the website.
- **Click a square on the map** to go to that tile and open it.
- **Open the website** in your browser: **Board**, **Progress** and **Fun facts** at the
  top, **Tiles** for what you could do next, and **Overlay** for the stream overlay.
  Each opens on the event and team you're looking at.

**Standings.** Every team, ranked, with the one you're viewing highlighted.

**Team.** Who is on that team, with your own character first, marked **(you)**.

Under the event name you'll find the countdown — how long is left, or how long until
the event starts — and the event codeword once the organiser has released it.

## Reading a tile

Click any tile:

- **Point Rates** — what each boss, skill and item is actually worth, for example
  `Boss: Nex — 6000 pts/KC`. The quickest way to see what's worth chasing.
- **Player Progress** — each teammate's total on that tile, and where it came from.
- **Checklist** — what the tile needs, in three states:

  | Mark | Meaning |
  | --- | --- |
  | `✓` | approved |
  | `?` | submitted, waiting on a reviewer |
  | `○` | nobody has done this yet |

  Whoever submitted an item is named beside it.
- **XP tiles** show the team's total against the goal, and who contributed.

## Reading a collection-log item

Click any item in the log to see its picture, what it's worth, and who on your team
got it. Below that is the rest of its group with the current item outlined, and what
finishing the group pays (`Complete the set for +3 pts`). Click another item in the
group to move to it.

## Submitting a drop

Open the tile, pick the item in the **Submit** box, and press **Take screenshot &
submit**. Your game window is captured, stamped with the event name, your character
and the event codeword, and uploaded for review. The item turns to `?` immediately.

A collection-log item works the same way: open the item and press **Take screenshot
& submit**. There's nothing to pick, because the item is the submission.

Nothing counts until an organiser approves it.

The Submit box only appears when **all** of these hold:

- the character you're logged in as is on the team you're viewing
- the event has started and has not ended
- the tile isn't already complete (tiles only)
- the item isn't already approved or awaiting review

If you can't see it, one of those is the reason.

## Settings

| Setting | What it does |
| --- | --- |
| **Account token** | Optional. Lists your events in the panel. Comes from your dashboard. |
| **Event code** | Which event to show. Set for you if you use the Event dropdown. |
| **Refresh (seconds)** | How often the board updates. `0` turns it off. |
| **Show tile images** | Turn off to save bandwidth — a board's artwork can run to several MB the first time it loads. |

## What the plugin sends

- **Always:** the event code, to fetch the board. Nothing about your account.
- **If you link an account:** your token, to list your events.
- **Only when you press submit:** a screenshot of your game window, your character
  name, and the item you're claiming.
- **Only when you press a website link:** your browser opens that page on
  rs-bingo.com, with the event code and team in its address.

Screenshots are never taken or sent unless you press the submit button.

## Troubleshooting

**The Submit box isn't showing.** Check the conditions above. Most often the
character you're logged in as isn't on the team being viewed, or the event hasn't
started yet.

**My events aren't listed.** Make sure the Account token was pasted in full. If you
pressed *Generate new* on the dashboard, the previous token stopped working — copy
the new one.

**A tile shows a plain square instead of artwork.** The artwork failed to load — the
tile itself still works normally, and everything else on it is accurate.

**Nothing loads.** Check the event code is correct and the event still exists on the
site.

---

Not affiliated with Jagex. Licensed BSD 2-Clause — see [LICENSE](LICENSE).
Building the plugin: see [DEVELOPING.md](DEVELOPING.md).
