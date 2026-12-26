# RS-Bingo

Play your clan's [rs-bingo.com](https://rs-bingo.com) bingo without leaving RuneLite. See your
team's board, find out what each tile needs, check the standings, and send in your drops with one
click.

![The full board window: the event's header across the top, the tiles below it, and an open tile on the right](docs/full-board.png)

**In this guide:**
[Getting started](#getting-started) ·
[The side panel](#the-side-panel) ·
[The full board](#the-full-board) ·
[Reading a tile](#reading-a-tile) ·
[Submitting a drop](#submitting-a-drop) ·
[Collection log](#collection-log) ·
[Team marks in game](#team-marks-in-game) ·
[Themes](#themes) ·
[Settings](#settings) ·
[Privacy](#privacy) ·
[Troubleshooting](#troubleshooting)

## Getting started

1. In RuneLite, open the **Plugin Hub**, search for **RS-Bingo** and install it.
2. Open the plugin's settings and type in the **Event code** your organiser gave you. It looks
   something like `NSM930`.
3. Click the <img src="src/main/resources/panel_icon.png" width="16" alt="RS-Bingo"> **RS-Bingo**
   icon in the sidebar. Your board loads, and then updates itself every minute.

That's all you need. You don't have to sign in to anything, not even to submit drops.

### Optional: pick your events from a list

If you play in more than one event, you can link your rs-bingo.com account. Your events then show
up in an **Event** dropdown, so you don't have to type codes.

1. Sign in on [rs-bingo.com](https://rs-bingo.com) and open your **Dashboard**.
2. Under **RuneLite plugin**, press **Copy**.
3. Paste it into the plugin's **Account token** setting.

The token can list your events, and see or change your preferences. It can't change an event, submit
anything or sign in as you. If you ever want to cancel it, press **Generate new** on the dashboard
and paste in the new one.

### Optional: say what you like to do

With your account linked, press **My preferences** to say what you love, like, dislike or won't do.
Rate a whole kind of content, or open it and rate single bosses and skills. They sort the tiles
suggested to you on rs-bingo.com and by the Discord bot, and it's the same set you can change in
either of those. You also choose whether teammates see what you love and like, so you can find each
other for group content. They never see what you dislike or won't do.

## The side panel

<table>
<tr>
<td width="300" valign="top"><img src="docs/side-panel.png" width="280" alt="The side panel, with its six parts numbered"></td>
<td valign="top">

**1. Event, team and theme.** Look at any team, not just your own. The Event dropdown appears once
you link your account.

**2. The event at a glance.** The time left (or the time until it starts), the team's points and
finished tiles, and the codeword once your organiser has released it. **Open full board** opens the
big version in its own window.

**3. The board.** Each tile shows its picture, what it's worth and a progress bar along the bottom.
Finished tiles are lit up. Hover over a tile for a summary, or click it for everything. On Showdown
events the corner shows the tier your team has reached, such as `T3`.

**4. Standings.** Every team in order, with the one you're looking at highlighted.

**5. Team.** Everyone on that team. Your own character comes first.

**6. Points.** Where the team's points came from: tiles, finished rows, columns and diagonals, and
then each finished tile.

If your organiser hasn't released the tiles yet, they show a padlock until then.

</td>
</tr>
</table>

## The full board

Press **Open full board** for a window you can resize, maximise or drag to a second monitor. Tiles
look the way they do on the website: each item is a small icon that lights up once it's approved,
with a dashed edge while it waits for review. Click a tile to open it on the right.

![The top of the full board window, with its parts numbered](docs/header.png)

1. **Website links.** Open the event's Board, Progress or Fun facts page in your browser.
2. **Size.** **Fill width** makes the tiles as big as the window allows, and you scroll for the
   rest. **Whole board** fits everything on screen. **−** and **+** go smaller or bigger. You can
   also use Ctrl with the mouse wheel, or Ctrl with `+`, `-` and `0`. Your choice is remembered.
3. **Event, team and theme.** The same dropdowns as the side panel. Change one and both follow.
4. **Codeword.** Hidden until you click it, so it won't show on a stream. You only need it when you
   submit a drop on the website.
5. **Points and finished tiles** for the team you're looking at.
6. **More website links.** **Tiles** suggests what you could work on next, and **Overlay** opens the
   stream overlay.
7. **Mini-map.** Finished tiles are filled in. Click a square to jump to that tile.
8. **Announcement** from your organiser. Close it with **×** and it stays closed until they change
   it.

## Reading a tile

Click any tile, in the side panel or on the full board. What you see depends on the kind of tile.

<table>
<tr>
<td width="50%" align="center"><b>Boss, skill and raid tiles</b></td>
<td width="50%" align="center"><b>Item tiles</b></td>
</tr>
<tr>
<td align="center" valign="top"><img src="docs/tile-progress.png" width="242" alt="A tile filled by boss kills and XP, showing point rates and each player's progress"></td>
<td align="center" valign="top"><img src="docs/tile-items.png" width="242" alt="A tile that needs three items, showing the checklist and the submit box"></td>
</tr>
<tr>
<td valign="top">

These fill up by themselves as your team gets kills and XP. Some also have bonus drops, which you
submit like any other drop.

**Point Rates** shows what each kill, drop or bit of XP is worth, so you can see what's best to go
for.

**Player Progress** shows who has added what.

</td>
<td valign="top">

These need drops that someone submits. The **Checklist** shows where each one stands:

`✓` Approved<br>
`?` Submitted, waiting for review<br>
`○` Still needed

The name beside an item is whoever submitted it.

</td>
</tr>
</table>

**XP goal tiles** show your team's total against the goal, and how much each player has added.

## Submitting a drop

1. Open the tile and choose the item in the **Submit** box.
2. Press **Take screenshot & submit**.

That's it. The plugin takes a picture of your game, stamps it with the event, your character's name
and the codeword, and sends it for review. The item changes to `?` right away and counts once it's
approved.

> **Tip:** take it while the drop is still on screen or in your chat box. The picture shows
> everything in the game window, so close any private messages you don't want a reviewer to see.

The Submit box shows when the character you're logged in as is on the team you're looking at and the
tile isn't finished yet. If the event hasn't started, or is already over, the box says so.

## Collection log

Some Showdown events have a collection log as well as tiles. In the side panel it sits under the
board, and on the full board it goes around the edge, like on the website.

![The full board with a collection log around the tiles, and one item open on the right](docs/collection-log.png)

- **Greyed out:** your team still needs it.
- **Dashed edge with a `?`:** submitted, waiting for review.
- **Full colour:** your team has it.

Items are grouped by boss or raid, and finishing a group can pay bonus points. Hover over an item to
see its name and group. Click it to see what it's worth, who got it and what else is in the group,
or to submit it if your team still needs it.

## Team marks in game

While the event is running, everyone taking part gets a small mark in their team's colour. You'll
see it next to their name in chat, in drop broadcasts, and above their head when they're near you.

<img src="docs/team-marks.png" width="256" alt="The marks for teams 1 to 8: blue, crimson, amber, green, orange, purple, maroon and lavender">

Only you see these, and you can turn each kind off in the settings.

## Themes

Pick any of the website's colour themes from the **Theme** dropdown. The side panel and the full
board change together.

![The side panel in the Jade, Sakura, Ocean Depths and Bloodlust themes](docs/themes.png)

## Settings

| Setting | What it does |
| --- | --- |
| **Event code** | The event to show. Filled in for you when you use the Event dropdown. |
| **Account token** | Optional. Lists your events in the Event dropdown, and adds **My preferences**. |
| **Refresh (seconds)** | How often the board updates. The fastest is every 15 seconds, and `0` turns it off. |
| **Show tile images** | Turn this off to use less data. |
| **Team icons in chat** | Team marks beside names in chat. |
| **Team icons on drops** | Team marks in drop and loot broadcasts. |
| **Team marks above players** | Team marks above players near you, with their name if nothing else is showing it. |

## Privacy

The plugin only talks to rs-bingo.com.

- **To show the board**, it sends the event code and which team and tile you're looking at.
- **If you link your account**, it sends your token to get your list of events, and to get your
  preferences when you open them. They're only changed when you press **Save preferences**.
- **When you press submit**, it sends a picture of your game window, your character's name, your team
  and the item. It never takes or sends a picture at any other time.
- **When you click a website link**, your browser opens that page.

Your chat is never sent anywhere. Team marks are added on your own computer.

## Troubleshooting

**There's no Submit box.** Check that you're logged in to the game, that your character is on the
team you're looking at, and that the tile isn't already finished.

**"No event with that code."** Check the event code with your organiser.

**My events aren't in the list.** Copy the account token from your dashboard and paste it in again.
Tokens run out after a while, and pressing **Generate new** stops the old one from working.

**A tile has no picture.** Check that **Show tile images** is on. If it is, that picture couldn't be
loaded. The tile still works.

**"Secure connection failed."** This is usually antivirus web scanning, a VPN, or a wrong clock on
your computer.
