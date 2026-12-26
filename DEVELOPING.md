# Developing the RS-Bingo plugin

Build instructions and the reasoning behind the parts that are easy to break.
Player-facing documentation lives in [README.md](README.md).

## Building

```sh
cd runelite-plugin
./gradlew build          # compile + jar + tests
./gradlew run            # launch RuneLite with the plugin side-loaded
```

The Gradle wrapper is checked in, so no Gradle install is needed; it fetches its
own on first run. The client itself comes from `https://repo.runelite.net`.

Any JDK 11 or newer works. The build sets `options.release = 11`, which pins both
the bytecode *and* the API surface to Java 11 — so building on a newer JDK cannot
quietly produce class files, or link against methods, that the client won't load.

`./gradlew run` starts a real client via `RsBingoPluginTest`, which is the normal
way to develop an external plugin.

## Previewing without a client

`./gradlew run` needs a full client and a login. To just *look* at the panel:

```sh
./gradlew preview -Pevent=NSM930
```

That draws the real panel — same components, same fonts, same live data — and
writes `board.png` and `tile.png` to `build/preview/`. It takes a few seconds and
never opens a window.

| Property | Default | Meaning |
| --- | --- | --- |
| `-Pevent=` | *(required)* | Event code to load. |
| `-Purl=` | `https://rs-bingo.com` | Site to read from, e.g. `http://localhost/bingotest`. |
| `-Pteam=` | top of the table | Team to show. |
| `-Ptile=` | `0` | Which tile to open for `tile.png`, by board order. `-1` for none. |
| `-Pclog=` | `-1` | Which collection-log item to open for `clog.png`, by list order. |
| `-Pheight=` | `1000` | Frame height. A collection log runs to thousands of pixels; only what fits is drawn. |
| `-Ppopout=` | *(none)* | Also render the pop-out window at this size, e.g. `1400x1000`, to `popout.png`. With `-Pclog`, that item is hovered and opened in it too (`popout_item.png`). |
| `-Pzoom=` | `100` | Size of the board in the pop-out: `whole`, or a percentage of the window's width. |
| `-Pplayer=` | *(none)* | Character to treat as logged in, so the submit controls show. |
| `-Pimages=` | `true` | `false` renders the no-artwork fallback. |
| `-Pout=` | `build/preview` | Where to write the PNGs. |

Two things it has to do that are easy to get wrong if you rewrite it: the frame is
undecorated (so the panel gets exactly the 242px the client gives it, not 242 plus
window borders), and layout is forced synchronously before each capture —
`revalidate()` only *queues* a layout pass, and nothing pumps that queue for a
window that is never shown, so the board would otherwise render blank.

## The site address is hardcoded

`RsBingoConfig.SITE_URL` is the only address the plugin ever contacts, and it is a
constant rather than a setting. The Plugin Hub requires that every address a plugin
talks to is either hardcoded or typed by the user, and a hidden setting is neither.

Two consequences worth keeping:

- **A URL in an API response is never fetched.** A tile's `img` may be an absolute
  link — an organiser can paste one and the website renders it — but
  `TileImageCache.resolve()` returns `null` for anything containing `://` or
  starting with `//`, and the cell keeps its colour fill. This is what the hub
  rejected the first submission for; `absoluteImageReferencesAreRefused()` pins it.
- **Links to the website are built here too.** The pop-out's buttons open pages in the
  player's browser. `SitePage` makes each address from `SITE_URL`, a page name written
  in the enum, and the event code and team as encoded parameters. Nothing in a response
  can send one elsewhere; `linksNeverLeaveTheSite()` pins it. For the same reason a web
  address in an announcement is shown as text and not made into a link.
- **The preview harness is the one caller that passes a different address.**
  `RsBingoPanel` takes the site URL as a constructor argument purely so
  `PanelPreview` can render against a local copy; the client always passes the
  constant, and `src/test` is not in the published jar.

## Configuring

RuneLite → Settings → **RS-Bingo**:

| Setting | Meaning |
| --- | --- |
| Account token | Optional. From the site's dashboard; lists your events in the panel and lets you change your preferences there. |
| Event code | The ID from the organiser, e.g. `NSM930`. Blank hides the board. |
| Refresh (seconds) | Board re-fetch interval. `0` disables it; anything under 15 is floored to 15. |
| Show tile images | Draw tile artwork. Off falls back to tier-graded colour fills. |

The event code lives here and only here. It used to be editable in the panel as
well, which meant two copies of one setting: the panel wrote its copy back over
whatever had been typed in this pane. With an account linked you rarely touch it —
the panel's **Event** dropdown sets it for you. The team you pick is remembered the
same way.

## How it talks to the site

Everything comes from rs-bingo.com. A board needs only an event code. The two that are
about an account need its token, and the last two file a submission.

```
plugin_board.php?eventId=NSM930                            -> event info + team list
plugin_board.php?eventId=NSM930&team=The%20Dark%20Knights  -> the above + that board
plugin_board.php?eventId=NSM930&team=...&tile=3            -> plus tile 3's player breakdown
plugin_themes.php                                          -> the site's colour themes
plugin_events.php   (X-Bingo-Token)                        -> the linked account's events
plugin_prefs.php    (X-Bingo-Token)                        -> its preferences; POST replaces them
submit_item.php     (source=plugin)                        -> file a submission
submit_item.php     (source=plugin, clogItemId=...)        -> file a collection-log item
```

The reply also carries `announcement`, what the organiser wrote under Description /
Announcement in the event's settings, or null. The website shows it to anyone who opens
the event, before the tiles are released too, so it is not withheld.

A team's board also carries a `clog` block on Showdown events with a collection
log, built by `pb_clog()` in plugin_board.php:

```json
"clog": {
  "itemsDone": 3, "itemsTotal": 259, "setsDone": 0,
  "itemPts": 5, "setPts": 0, "total": 5,
  "groups": [
    { "id": "cg_…", "name": "CoX", "solo": false, "bonus": 3, "side": "auto",
      "done": 3, "complete": false,
      "items": [ { "id": "ci_…", "name": "Kodai", "pts": 3,
                   "img": "events/ZJMJ67LZUD/images/Kodai_insignia.png",
                   "status": "obtained", "player": "Ironrockku" } ] }
  ]
}
```

A group's `side` is `top`, `bottom`, `left` or `right` when the organiser pinned
it there in the tile editor, and `auto` otherwise. Only the pop-out reads it; a
server that leaves it out gets every group placed automatically.

Item `status` is `obtained`, `pending`, or absent. It comes from
`sc_computeClogProgress()`, the same function the team's points come from. The
block is left out while tiles are hidden, because game.html withholds the log
along with them. `BoardParsingTest`'s sibling `ClogTest` pins this shape against a
real captured response.

**`points.clogPts` means two different things.** In game.html's tooltip it is
the hiscores per-slot bonus alone, and log items and sets are added beside it. In
the server's breakdown it is the log's *whole* contribution, slots plus items plus
sets. The plugin reads the server, so `Points.clogSlotPts()` takes items and sets
back out before printing "Log slots". Otherwise the item points would show twice.

## Linking an account (optional)

The panel can list the events you belong to instead of making you type codes, and
change your preferences (see below). Sign in on the site, open **/plugin_link.php**, and paste the token into *Settings → RS
Bingo → Account token*.

The token is deliberately **not** a session. It is a third signed type alongside
`event` and `user`, it names only the user id, and only `plugin_events.php` and
`plugin_prefs.php` accept it — `auth_sessionClaims()` stays cookie-only, so this cannot
become account access by being pasted somewhere else. Losing it reveals which events
you are in and lets someone read or change your preferences; it cannot change an event,
submit as you, or sign you in. Rotate
`events/auth_secret.json` to revoke every token at once.

Everything else works without it: an event code alone still views a board, and
submitting is authorised by roster membership, not by this.

### Preferences

**My preferences** shows once a token is set. `PrefsPanel` is the same editor as the site's
(`js/rec-prefs.js`) and the bot's `/bingo-preferences`: a level for each kind of content,
one for any boss or skill that is different, whether teammates see what you love and like,
and whether to suggest things you've never done. What there is to rate comes from the site,
so a boss added there needs no plugin change.

It is one object for as long as the plugin runs. The refresh timer and a theme change both
leave it up, and ratings not saved yet survive them, going back to the board and opening it
again. Changing the token drops them, since they belong to the last account.

Saving replaces the whole set, so what is sent is what was loaded with the changes made to
it, including anything the site no longer lists.

## Scoring

The response is already scored. The plugin does **no** scoring of its own, on
purpose: those rules already exist five times over in this project (`score_lib.php`,
`game.html`, `overview.html`, and both overlays) and have drifted apart before — a
Showdown tile tagged `XP` was once scored two different ways depending on which
page you looked at. A sixth copy, in a language nothing else here uses, is the
last place that bug should be able to hide. The server decides; the plugin draws.

That extends to the Showdown tier line and the per-player breakdown.
`sc_computeUimTileBreakdown()` in `score_lib.php` produces the itemised lines
*and* the tile's total, with the total summed from those very lines — so the
"Player Progress" card always adds up to the score the tier was derived from.
`sc_computeUimTileScore()` is a one-line wrapper over it, which is what keeps a
single implementation feeding both the site's points and the panel's display.

**Payload split.** Point rates are small and static, so every tile carries them.
The per-player breakdown is neither — it was 80% of the response — so only the
tile being looked at carries one. The panel asks by appending `&tile=N` to the
board fetch it was already making, so a refresh stays one request either way:

| Request | Size (NSM930, 16 tiles, 9 players) |
| --- | --- |
| Board, no tile open | ~13KB |
| Board with a tile open | ~15KB |
| Breakdowns for every tile (rejected) | ~40KB |
| Raw event file | ~616KB |

A collection log is the exception that stays in every team fetch: the panel lists
it under the board, so it is drawn on every refresh. On ZJMJ67LZUD (259 items) it
adds ~35KB, about 6KB gzipped, which the site already applies. Untouched items
carry no `status` or `player` fields, and on a log that size that is most of it.

## Notes on the UI

A RuneLite side panel is 242px wide (`PANEL_WIDTH`, 225, and 17 for a scroll bar this
panel does not use), so the tile "modal" is a full-panel
view swapped in over the grid with a back button, rather than a floating dialog.
It follows the website's modal section for section: artwork, title, tier and
points, a progress bar, then **Description**, **Point Rates** and **Player
Progress**.

**The board view** is the dropdowns, which stay put, over everything else, which
scrolls: `SummaryCard` (the event, the countdown, the team's figures and the button for
the full board), the board, the collection log, then the standings, the team and the
points, each in a card. Kept fixed, the top of the panel took half of a short client
window. It all shares one pair of edges, 8px in from either side. The right-hand 8px
belong to `SlimScrollBar`, which is always there and draws nothing until there is
something to scroll. One that came and went pushed the board out of line with what was
above it. `EvenGrid` takes the board to those edges by sharing out the pixels that
don't divide by its columns.

The line under the dropdowns is for loading and errors, and is gone otherwise. The
minute's refresh says nothing there, or the whole panel would nudge down and back.

**The client's own greys** show through wherever a stock Swing part is left as it comes.
`Brand.dropdown` colours a dropdown, its arrow and the list it opens; `SlimScrollBar.look`
does the same for a scroll bar, the pop-out's included. Use them for any new one.

Checklist items carry three states, as the site draws them: `✓` approved, `?`
submitted and awaiting review, `○` untouched. The middle one matters — without it
an item someone has already sent proof for is indistinguishable from one nobody
has attempted, and players re-submit. Pending submissions are indexed by
`sc_buildSubmissionMapByTeam()`, the same function that indexes approved ones, so
the two lookups cannot key items differently.

Point Rates is the one that matters for actually playing: every boss, skill,
activity and item on the tile with what one of each is worth (`Boss: Nex` /
`6000 pts/KC`). Showdown tiles show it instead of the bare tag list, which named
the same things without saying what any of them paid. Player Progress then shows
each teammate's total and the kills, XP and drops behind it. On Showdown tiles
these replace the plain item checklist, as they do on the site.

Board cells show the tile's artwork at full brightness with a progress bar along
the bottom, and in the corner either the tier (Showdown) or what the tile is worth
(`10p`). Progress is carried by the bar and the border rather than by dimming the
art, which only made tiles harder to tell apart at 50px. The tooltip repeats the
title, completion and item progress.

Three things are load-bearing and easy to undo by accident:

- **Both cards scroll.** `PluginPanel(false)` gives no scrolling of its own, and a
  7x7 board or a long checklist outruns the panel's height.
- **Scrolled content tracks the viewport width** (`VerticalContent`). Without it a
  panel keeps its widest child's preferred width, and with no horizontal scrollbar
  the overflow is silently cut off.
- **Wrapping text is a `JTextArea`, not an HTML `JLabel`.** Swing treats
  `width:Npx` as a hint, not a constraint; tag lists and descriptions rendered past
  the panel edge and lost words mid-token. Plain text also can't be tripped up by
  markup in an organiser's description.
- **Every `JTextArea` is told its width** (`setWrapped`, and the `label.setSize`
  in `valueRow`). A text area derives its wrapped height from its current width,
  and inside these layouts it is asked for that height before it has been given a
  width — so it answers "one line" and everything past the first wrap is clipped.
  This bites hardest the moment a scrollbar appears and takes another 8px.
- **Caret updates are disabled on them too.** `setText()` moves the caret, and a
  text area drags its scroll pane along to follow it — opening a tile landed you
  in the middle of Player Progress instead of at the tile's title.

A refresh landing while a tile is open updates that tile in place rather than
returning to the grid — at the default 60s interval, the alternative is being
thrown out of whatever you were reading. An open collection-log item works the same
way, keyed by item id.

### The collection log

On the website a Showdown event's collection log surrounds the board
(`BingoUtils.clogFrameLayout()`). The panel lists it **under** the board instead.
That frame needs its cells at 30px or more (`CLOG_MIN_CELL_PX`), and at 225px they
would be about 7px. The site makes the same call and switches to its
`.clog-stack` list on narrow screens. `drawClogStack()` is what the panel follows:
one card per group with its tally, then every single item pooled into one "Other
items" card.

- **Cells are six to a row** (`ClogCell.COLS`), which keeps them near 30px, about
  an inventory sprite's own size. Sprites are drawn nearest-neighbour when
  enlarged, so they stay pixel art. Large renders are smoothed going down.
- **The heading folds the list.** A 259-item log is about 3,300px tall and would
  otherwise push the standings out of reach. While folded, the cards are not built
  at all.
- **Item view** (`ClogItemPanel`) follows game.html's collection-log modal. It
  holds the item's id from the click until a board shows that item as submitted,
  so neither a mid-upload refresh nor the gap before the board catches up can offer
  the same item twice.

### The pop-out board

"Open full board" opens `BoardWindow`, a plain `JFrame`. It holds no board state
of its own. The panel hands it every board it draws (`showBoard`), so the two
always agree, and it submits through the panel's `Submitter`, which is what knows
whether you're on the team being viewed. It is disposed on plugin shutdown and when
the event code is cleared. Its size and position are remembered for the session
only.

The window is drawn to look like game.html's board, not like the panel. The panel
grid (`TileCell`) is built for 50px cells; the window has room for the site's own
tile, so it draws that instead.

- **`SiteTile`** is one tile, in the one frame game.html now gives every tile
  (`.uim-tile`): name bar across the top with the points box at its end, the body
  under it, and down the right a status box over a bar that fills from the bottom.
  Showdown tiles put the tier in the status box and stand the percentage and score
  on end in the bar. Item tiles show their count there, XP tiles their percentage.
  Sizes are the site's, as fractions of the tile's width (the site uses `cqw`
  units), so a tile looks the same at any window size. Hidden tiles get `Brand.lock`,
  the plugin's own drawing where the site has an outline, which at the side panel's size
  was a smudge. Region borders sit just inside the tile.
- **`TileFace`** is a port of the site's js/tile-face.js and css/tile-face.css: the
  strip of item slots under an item tile's art, or filling the tile when it has none.
  The same item wanted several times is one slot with a count, a set shares a tray,
  and "or" goes between sets that are alternatives, which it reads from the "OR "
  plugin_board.php puts on their headings. `TileFaceTest` checks where every slot
  lands against the site's own page, measured in a browser and saved in
  `tile_face_layouts.json`. If the site's tile changes, measure it again and update
  the port until the test passes.
- **Item icons** come from `images/items/<name>.png`, the site's own copies.
  `TileFace.iconPath()` has to name them exactly as `ii_slug()` in the site's
  item_icon_lib.php does. An item with no icon shows its name, or its initials where
  the slot is too small. Hovering a slot names the item and says where it stands.
- **The window uses a plain sans-serif font** (`Brand.site()`), standing in for
  the site's Inter. The RuneScape pixel fonts only come in a few sizes, and at
  the site's proportions they came out blurry and too small to read on the bars.
  The panel still uses the RuneScape fonts.
- **Earned points on Showdown tiles are the server's `earned`**, sent on each
  Showdown tile. plugin_board.php reads it off the row for that square in
  `points.tiles`, the breakdown the team's total is summed from, so the figures
  always add up to "Tile pts". Rows carry `pos` because their labels are tile
  titles, and two tiles can share a title. A tile without tags shows 0, as
  game.html shows it, and a server too old to send `earned` leaves the box blank.
  On every other board the box shows what the tile is worth from the start, finished
  or not, so `earned` is not sent there.
- **"Completed" counts what the site counts**: on a Showdown board a tile with
  tiers is done when it is maxed, otherwise when it is marked done
  (`BoardTile.completeOn()`). Completed tiles get the gold border
  (`--border-completed`).
- **The header** follows the site's. `WindowHeading` has the event's name, the website
  links and the size buttons. `TeamBand` is game.html's team band: the team and roster
  over the dropdowns, then the codeword, the figures, the Tiles and Overlay links and
  the `MiniMap`. Under it, when there is something to say, come the `AnnouncementBar`
  and the `HiddenNotice`. The first two are laid out by hand, because they change shape
  with the window's width. In a narrower one the map goes first, then the figures move
  under the team. `StackLayout` gives each its width before asking its height, which
  wrapped text needs.
- **The dropdowns are views of the panel's own lists** (`BoardWindow.Host`), not
  copies. A pick in the window changes the panel's selection, and the panel's listener
  acts on it, once. Those lists outlive the window, so `TeamBand.release()` has to let go
  of them on every theme change and when the window closes, or each old header would be
  kept alive.
- **A closed announcement** is remembered by a hash of its words, one per event, in the
  hidden `dismissedAnnouncements` setting (`Announcements`). Editing it brings it back,
  as on the site.
- **An item's count is the one place the tile departs from the site** (`paintCount()`).
  The site sizes it as a share of the tile, which on a small tile came to five
  pixels. Here it is at least 11px, or as much as its slot has room for, on a dark
  plate instead of a soft shadow.
- **`FramedBoard`** draws the board with the log around it. It positions its
  children by hand, tiles by `pos` and log cells on a fractional cell grid. One
  cell's pixel size comes from the window and the `BoardZoom` (below). Tile
  gaps follow the site's (`clamp(3px, 6.25% of a cell, 10px)`). Group backings
  ("plates") are painted under the items, one piece per cell, edged only where they
  face out of the group.
- **Hover zooms, as on the site**: a tile grows by 5%, a log item by 12%, and is
  brought to the front. That needs `isOptimizedDrawingEnabled()` to return false,
  or Swing paints overlapping children in the wrong order. A hovered log item gets
  the site's label above it (item, group, `done/total`) in place of a tooltip.
- **`ClogFrameLayout`** is a step-for-step port of `clogFrameLayout()` and
  `clogPlanBand()` from the site's bingo-utils.js. `ClogFrameLayoutTest` checks it
  against the site's own output, saved in `clog_frame_layouts.json`. If the site's
  layout changes, regenerate that fixture by running the new bingo-utils.js over
  the same logs, and update the port until the test passes again.
- **The size is `BoardZoom`**: the whole board in the window, or a percentage of the
  size that fills its width. 100% is the default because it is what the site does.
  Fitting everything into a wide monitor's height left tiles half the site's size
  with empty space either side. `FramedBoard` works out its own size from the scroll
  pane it sits in, always leaving out the scroll bar's width whether or not the bar
  shows. Otherwise, near the size where the board just fits, the bar would narrow
  the board, stop being needed, vanish, and widen it again.
- **`BoardScroller`** holds a point still while the size changes: the pointer for
  Ctrl and the wheel, the top of the view for everything else. It lays itself out at
  once rather than waiting for Swing, because the new scroll position is in terms of
  the new size. A refresh or a theme change keeps the place too. The choice is saved
  in the hidden `boardZoom` setting.
- **A tile opened in the window** gets its per-player breakdown the same way as in
  the panel. `loadTeam()` asks for the panel's open tile, or failing that the
  window's.

## How the Plugin Hub builds this

`runelite-plugin.properties` sets `build=standard`, which means **the hub ignores
this repo's `build.gradle` and compiles with its own**:

```groovy
compileOnly "net.runelite:client"
compileOnly 'org.projectlombok:lombok:1.18.30'
annotationProcessor 'org.projectlombok:lombok:1.18.30'
compileOnly 'org.jetbrains:annotations:23.0.0'
```

So anything `src/main` needs to compile must come from that list. The local
`build.gradle` matches it deliberately — its Lombok version included — and the
`run` and `preview` tasks are development conveniences the hub never sees.

Two traps worth knowing, both of which cost a run of the submission build:

- **`build` is mandatory.** Leaving it out fails the submission with `"build" must
  be set`, thrown by the packager before Gradle is involved. Nothing appears in the
  Gradle log, so it presents as a build failure containing no build error.
- **Dependency verification.** The hub copies its own
  `gradle/verification-metadata.xml` over the checkout and rejects any artifact
  with no SHA-256 entry. `net.runelite*` groups are trusted wholesale; everything
  else needs an entry, which is why the Lombok version is pinned to one they carry.

To reproduce the hub build locally, unpack
`https://github.com/runelite/plugin-hub-tooling/releases/download/v3/bundle.tar.zst`
and run its Gradle against a checkout **on JDK 11** — the bundled API recorder is a
javac plugin and dies on newer JDKs with an `IllegalAccessError` about
`com.sun.tools.javac.code`, which is an artifact of the JDK, not your code:

```
gradle --no-build-cache --init-script target_init.gradle   runelitePluginHubPackage runelitePluginHubManifest
```

## Tests

`./gradlew test` covers the display logic the plugin does own: tier progress and
the MAX case, item counting, image URL resolution, number formatting, and tooltip
escaping. `BoardParsingTest` parses a real captured `plugin_board.php` response
from `src/test/resources/board_sample.json` — Gson maps by field name with no
annotations, so a rename on the PHP side would otherwise fail silently at runtime
and simply draw an empty board.

## Tile images

A tile's stored `img` comes in three shapes and they are **not** interchangeable.
`TileImageCache.resolve()` mirrors `safeImgSrc()` in `game.html`:

| Stored value | Resolves to |
| --- | --- |
| `https://…` | itself |
| `events/<id>/images/x.png` | `<site>/events/<id>/images/x.png` (per-event upload) |
| `OFM055/x.png`, `default/x.png` | `<site>/images/OFM055/x.png` (shared gallery) |

Getting the third case wrong is not subtle — every gallery path 404s and most of a
board renders as blank fills. Segments are percent-encoded (gallery filenames
contain spaces), and `.`/`..` are stripped rather than resolved, so a path can
never climb out of `images/`.

**WebP tile art is converted by the site, not decoded here.** Java's `ImageIO`
ships no WebP reader — it has JPG, PNG, GIF, BMP, TIFF and WBMP — so a `.webp` tile
decodes to null and falls back to a plain cell while the site renders it fine.
Roughly one tile image in ten is WebP.

This was originally fixed with `com.twelvemonkeys.imageio:imageio-webp`, a pure-Java
reader. That broke the Plugin Hub build: the hub bundles the whole `runtimeClasspath`
into one jar and SHA-256 verifies every artifact against
`package/verification-template/build.gradle`, and an unlisted dependency fails
resolution. Getting one listed needs a manual maintainer review the hub warns is
significantly slower, and it asks submitters to avoid new dependencies outright.

So `resolve()` sends `.webp` through `plugin_img.php?src=<site-relative path>`, which
re-encodes to PNG and caches the result. **This plugin has no third-party
dependencies, and should not gain any** — check with:

```
./gradlew dependencies --configuration runtimeClasspath   # must print "No dependencies"
```

Two deliberate limits. Absolute `http(s)` art is left alone rather than proxied — the
converter serves files already on the site and must never fetch arbitrary hosts on
request. And if the site's PHP lacks WebP support it returns the original bytes, so
those tiles are blank exactly as they were before, rather than the board failing;
`plugin_img.php?probe=1` reports whether a given host can convert.

## A note on image weight

Tile art is served at full resolution — one tile on `NSM930` is 2.4MB, and the
16-tile board totals 6.6MB. The plugin decodes each image down to the size its
caller draws it at and caches it: 176px for tile art in the panel, 288px for the same
art in the pop-out (on boards up to 8 wide), 64px for collection-log icons. RuneLite's shared `OkHttpClient` has a disk cache, so this
is a one-off per player rather than per session. It is still worth serving
thumbnails from the site if boards get much larger.

The in-memory cache is bounded by **bytes** (`TileImageCache.MAX_BYTES`, 40MB),
not by entry count. It used to hold 120 entries, which suited a board of tile art
but not a 259-item log. That log evicted itself on every refresh and refetched most
of its pictures each minute. An 8x8 board at both sizes plus 500 icons now fits,
which `TileImageCacheTest` pins.
