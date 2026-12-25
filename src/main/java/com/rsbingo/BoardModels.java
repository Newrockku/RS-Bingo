package com.rsbingo;

import com.google.gson.TypeAdapter;
import com.google.gson.annotations.JsonAdapter;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * The shape of plugin_board.php's response. Field names match the JSON exactly, so
 * Gson maps it by name; the only annotations here are the ones tolerating a field
 * whose type changed on the server.
 *
 * Note what is NOT here: no scoring inputs, no snapshots, no submissions. The
 * server decides what is complete and how many points a team has; this plugin only
 * draws the answer. That keeps one scoring implementation instead of adding a
 * sixth in a language the rest of the project doesn't use.
 */
public class BoardModels
{
	public static class Board
	{
		public String eventId;
		public String name;
		public String format;
		public int cols;
		public int rows;
		public int numTiers;
		public String startDate;
		public String endDate;
		public List<TeamSummary> teams = new ArrayList<>();

		/**
		 * The board's named areas, in the order the server lists them — which is the
		 * order they first appear in the event's tile definitions, not board order.
		 *
		 * A region's colour is derived from its index here, so this ordering is what
		 * keeps the panel painting a region the same colour the website does. Working
		 * it out from {@link #board} instead would order by position and drift.
		 *
		 * Empty when the event has regions switched off.
		 */
		public List<String> regions = new ArrayList<>();

		public boolean hasRegions()
		{
			return regions != null && !regions.isEmpty();
		}

		/** Where a region sits in {@link #regions}, or -1 when it is not one. */
		public int regionIndex(String region)
		{
			if (region == null || region.isEmpty() || regions == null)
			{
				return -1;
			}
			return regions.indexOf(region);
		}

		/** The region on a 1-based board position, or "" for none. */
		public String regionAt(int pos)
		{
			for (BoardTile t : board)
			{
				if (t.pos == pos)
				{
					return t.region == null ? "" : t.region;
				}
			}
			return "";
		}

		/**
		 * The event's codeword, sent only once the site itself would show it. Stamped
		 * onto submission screenshots and used to authorise the submission, so the
		 * player never has to type it anywhere. Null while still withheld.
		 */
		public String codeword;

		/**
		 * What the organiser wrote under Description / Announcement in the event's
		 * settings, which the website shows over its board. Null when there is nothing,
		 * or from a server that predates it.
		 */
		public String announcement;

		/** Only present when a team was requested. */
		public String team;
		public List<BoardTile> board = new ArrayList<>();
		public boolean hiddenTiles;

		/**
		 * When withheld tiles become visible, ISO 8601. Null when the organiser set
		 * no release time, in which case they stay hidden until the setting changes.
		 */
		public String tilesReleaseAt;

		/** How the viewed team's total was arrived at. Null until a team is chosen. */
		public Points points;

		/**
		 * The viewed team's collection log: the items a Showdown event lists around
		 * its board, and which of them this team has. Null when there is none to show
		 * — no team chosen, not a Showdown event, no items, tiles still hidden, or a
		 * server that predates it.
		 */
		public Clog clog;

		public boolean hasClog()
		{
			return clog != null && clog.hasItems() && !hiddenTiles;
		}

		public boolean isShowdown()
		{
			return "Showdown".equals(format);
		}

		/**
		 * A board that mixes both kinds of tile. Its showdown tiles have no tier
		 * ladder: each one is complete or not and pays its own flat points, so the
		 * board is scored like a Blackout one — which is why {@link #isShowdown()}
		 * is deliberately false here. Only the per-tile presentation differs.
		 */
		public boolean isHybrid()
		{
			return "Hybrid".equals(format);
		}

		/**
		 * Whether the event is under way: started, and not yet finished.
		 *
		 * Read live rather than stored, so an event that ends while the client is open
		 * stops counting as running on the next board refresh without anything having
		 * to notice the moment it happened.
		 */
		public boolean isRunning()
		{
			return Text.withinEventWindow(startDate, endDate, java.time.Instant.now());
		}

		/** Submissions are only open while the event is running. */
		public boolean submissionsOpen()
		{
			return isRunning();
		}

		/**
		 * Tiles finished, as the website's "Completed" figure counts them: over every
		 * square on the board, empty ones included, so a 4x4 board reads "x/16".
		 */
		public int completedCount()
		{
			int n = 0;
			for (BoardTile t : board)
			{
				if (t.completeOn(this))
				{
					n++;
				}
			}
			return n;
		}

		/** Why submissions are shut, or null when they are open. */
		public String submissionsClosedReason()
		{
			final java.time.Instant now = java.time.Instant.now();
			if (Text.withinEventWindow(startDate, endDate, now))
			{
				return null;
			}
			// Outside the window is one of exactly two things, and the countdown line
			// above already tells them which; this names it in the submit box too.
			return Text.startsAfter(startDate, now)
				? "This event has not started yet."
				: "This event has ended.";
		}
	}

	/** plugin_events.php: the events a linked account belongs to. */
	public static class EventList
	{
		public String username;
		public List<EventSummary> events = new ArrayList<>();
	}

	public static class EventSummary
	{
		public String eventId;
		public String name;
		public String role;
		public String format;
		public String startDate;
		public String endDate;

		@Override
		public String toString()
		{
			// Name and code, which the dropdowns shorten (RsBingoPanel.showEventNames) and
			// the panel compares to see whether its list has changed.
			return (name == null || name.isEmpty() ? eventId : name) + "  (" + eventId + ")";
		}
	}

	/** plugin_themes.php: the site's colour themes. */
	public static class ThemeList
	{
		public String defaultKey;
		public List<Theme> themes = new ArrayList<>();
	}

	public static class Theme
	{
		public String key;
		public String label;
		/** CSS custom properties, e.g. "--accent" -> "#d8a830". */
		public java.util.Map<String, String> vars = new java.util.HashMap<>();

		@Override
		public String toString()
		{
			// The theme dropdown renders this directly.
			return label == null ? (key == null ? "" : key) : label;
		}
	}

	/**
	 * The itemised points for one team, as the website's points tooltip shows them.
	 * Computed by the server — sc_computeAllTeamPointsBreakdown() — which is also
	 * where the total on the standings comes from, so the two cannot disagree.
	 */
	public static class Points
	{
		public boolean isShowdown;
		public int tilePts;
		public int rowPts;
		public int colPts;
		public int diagPts;

		/**
		 * Every collection-log point: the per-slot bonus read off the hiscores, plus
		 * the items and finished groups below. Note the site's own tooltip uses this
		 * name for the slot bonus alone — the server folds the rest in, which is why
		 * {@link #clogSlotPts()} has to take them back out.
		 */
		public int clogPts;

		/** Collection-log items this team has, and the points they pay. */
		public int clogItemPts;
		public int clogItemsDone;
		/** How many items the event's log lists; 0 when it lists none. */
		public int clogItemsTotal;

		/** Finished log groups, and the bonus they pay. */
		public int clogSetPts;
		public int clogSetsDone;

		/** Completed line counts. Only meaningful off Showdown, where the site
		 *  labels the rows "Rows (x2)" rather than naming a flat bonus. */
		public int rows;
		public int cols;
		public int diags;

		public int total;

		/** Per-tile contributions, already sorted high to low by the server. */
		public List<PointsTile> tiles = new ArrayList<>();

		/** Whether the event has collection-log items, which splits the log's points. */
		public boolean hasClogItems()
		{
			return clogItemsTotal > 0;
		}

		/**
		 * The per-slot hiscores bonus on its own.
		 *
		 * The server sends {@link #clogPts} as the log's whole contribution, so on an
		 * event with log items that figure already contains them; printing it beside
		 * the item and set lines counted those points twice. With no items it is the
		 * slot bonus as it always was.
		 */
		public int clogSlotPts()
		{
			return hasClogItems() ? Math.max(0, clogPts - clogItemPts - clogSetPts) : clogPts;
		}

		/** True when any bonus applies; the site only prints a Total line then. */
		public boolean hasBonuses()
		{
			return rowPts != 0 || colPts != 0 || diagPts != 0 || clogPts != 0
				|| clogItemPts != 0 || clogSetPts != 0;
		}
	}

	/**
	 * One team's collection log, as plugin_board.php's pb_clog() sends it. The
	 * server has already decided what is obtained and what each part is worth;
	 * nothing here is counted again.
	 */
	public static class Clog
	{
		public int itemsDone;
		public int itemsTotal;
		public int setsDone;
		public int itemPts;
		public int setPts;
		public int total;

		/** In the organiser's order. Single items arrive as one-item {@code solo} groups. */
		public List<ClogGroup> groups = new ArrayList<>();

		public boolean hasItems()
		{
			for (ClogGroup g : groups)
			{
				if (g != null && !g.items.isEmpty())
				{
					return true;
				}
			}
			return false;
		}

		/** The groups drawn as their own card: everything that is not a single item. */
		public List<ClogGroup> sets()
		{
			final List<ClogGroup> out = new ArrayList<>();
			for (ClogGroup g : groups)
			{
				if (g != null && !g.solo && !g.items.isEmpty())
				{
					out.add(g);
				}
			}
			return out;
		}

		/**
		 * Single items, pooled. The site lists them in one "Other items" card at the
		 * end rather than a card each, which on this event would be sixty cards of one.
		 */
		public List<ClogItem> singles()
		{
			final List<ClogItem> out = new ArrayList<>();
			for (ClogGroup g : groups)
			{
				if (g != null && g.solo)
				{
					out.addAll(g.items);
				}
			}
			return out;
		}

		/** The group an item belongs to, or null when the log no longer lists it. */
		public ClogGroup groupOf(String itemId)
		{
			if (itemId == null)
			{
				return null;
			}
			for (ClogGroup g : groups)
			{
				if (g == null)
				{
					continue;
				}
				for (ClogItem it : g.items)
				{
					if (itemId.equals(it.id))
					{
						return g;
					}
				}
			}
			return null;
		}

		public ClogItem item(String itemId)
		{
			final ClogGroup g = groupOf(itemId);
			if (g == null)
			{
				return null;
			}
			for (ClogItem it : g.items)
			{
				if (itemId.equals(it.id))
				{
					return it;
				}
			}
			return null;
		}
	}

	public static class ClogGroup
	{
		public String id;
		/** The boss or raid; "" on a single item. */
		public String name;
		/** A single item belonging to no boss in particular: no card, no bonus. */
		public boolean solo;
		/** Paid once the team has every item here. Always 0 on a single item. */
		public int bonus;
		/**
		 * "top", "bottom", "left" or "right" when the organiser pinned the group to that
		 * side of the board; anything else (usually "auto", or absent) lets the pop-out's
		 * frame layout choose. Only the pop-out reads it.
		 */
		public String side;
		public int done;
		public boolean complete;
		public List<ClogItem> items = new ArrayList<>();

		/** What the site names the item's set in its modal. */
		public String displayName()
		{
			return solo || name == null || name.isEmpty() ? "Collection log" : name;
		}
	}

	public static class ClogItem
	{
		public String id;
		public String name;
		/** Same three shapes as a tile's art; see {@link TileImageCache#resolve}. Null when none. */
		public String img;
		public int pts;
		/** "obtained", "pending", or absent for an item nobody has sent yet. */
		public String status;
		/** Whoever's submission counts: the first approved, else the one awaiting review. */
		public String player;

		public boolean obtained()
		{
			return "obtained".equals(status);
		}

		/** Sent and awaiting review — the site's "?" state. */
		public boolean pending()
		{
			return "pending".equals(status);
		}

		/** Already obtained or awaiting review, so there is nothing to file again. */
		public boolean alreadySubmitted()
		{
			return obtained() || pending();
		}

		public String displayName()
		{
			return name == null ? "" : name;
		}

		/** "Obtained by X", "Submitted by X - awaiting review", or "Not obtained yet". */
		public String statusText()
		{
			final String who = player == null || player.trim().isEmpty() ? "" : (" by " + player.trim());
			if (obtained())
			{
				return "Obtained" + who;
			}
			if (pending())
			{
				return "Submitted" + who + " - awaiting review";
			}
			return "Not obtained yet";
		}

		/**
		 * Two letters standing in for an item with no picture, as the site draws it:
		 * the initials of the first two words, so a run of unfinished items still
		 * reads as distinct tiles.
		 */
		public String initials()
		{
			final StringBuilder out = new StringBuilder();
			for (String word : displayName().trim().split("\\s+"))
			{
				if (!word.isEmpty())
				{
					out.append(Character.toUpperCase(word.charAt(0)));
				}
				if (out.length() == 2)
				{
					break;
				}
			}
			return out.length() == 0 ? "?" : out.toString();
		}
	}

	public static class PointsTile
	{
		public String label;
		public int pts;
	}

	public static class TeamSummary
	{
		/**
		 * The event's own team number, 1-8, which names the organiser's team badge.
		 * 0 on an event that never set one.
		 */
		public int number;

		public String name;
		public int points;
		public List<String> players = new ArrayList<>();

		@Override
		public String toString()
		{
			// The team dropdown renders this directly.
			return name == null ? "" : name;
		}
	}

	public static class BoardTile
	{
		public int pos;
		public int id;
		public String title;
		public String description;
		public String img;
		public int points;
		public int goal;
		public boolean done;
		public boolean empty;
		public List<String> tags = new ArrayList<>();
		public List<TileItem> items = new ArrayList<>();
		public List<TileGroup> groups = new ArrayList<>();

		/**
		 * Which rules score this tile: "showdown" (accumulate a score toward a
		 * threshold) or "blackout" (collect the items listed). Sent per tile because a
		 * Hybrid board mixes both. Null from a server that predates it, where the
		 * board's format decides for every tile — see {@link #scoredByShowdownRules}.
		 */
		public String tileType;

		/** The named board area this tile belongs to; "" when it has none, and always
		 *  "" while the event has regions switched off. */
		public String region;

		/** Showdown only; absent on Hybrid, whose showdown tiles do not tier. */
		public Integer tier;
		public Integer maxTier;

		/**
		 * Showdown only: what the tiers this tile has reached have added to the team's
		 * points, read off the same breakdown the total is summed from. It is the
		 * figure in the top-right box of a tile on the website. Null from a server
		 * that predates it.
		 */
		public Integer earned;

		/**
		 * Showdown only, and only on tiles that actually have uimTags: the raw tile
		 * score and the points one tier costs. The server derives {@link #tier} from
		 * exactly these two, so the "x% to T3" line below cannot disagree with it.
		 */
		public Double score;
		public Integer tierThreshold;

		/**
		 * What each boss/skill/activity/item on this tile is worth — the site's
		 * "Point Rates" card. Present on every Showdown tile; it is small and static.
		 */
		public List<Rate> rates = new ArrayList<>();

		/**
		 * Who earned what, the site's "Player Progress" card. Only sent for the tile
		 * the panel asked about (`&tile=N`), because it is the bulk of the response —
		 * so this is empty on every other tile and null-safe to iterate.
		 */
		public List<PlayerProgress> players = new ArrayList<>();

		/**
		 * Set only on XP tiles, which are judged on snapshot XP rather than items —
		 * their checklist is always empty, so without this the panel had nothing to
		 * show for them.
		 */
		public XpProgress xp;

		/**
		 * Everything on this tile a player could submit, with the array indices
		 * submit_item.php expects. Empty when the tile takes no submissions, which is
		 * what hides the submit controls.
		 */
		public List<SubmitOption> submitItems = new ArrayList<>();

		public boolean hasTierProgress()
		{
			return score != null && tierThreshold != null && tierThreshold > 0;
		}

		/**
		 * Whether this tile is judged on an accumulated score rather than on a
		 * checklist of items — which decides what collected/required are counted in,
		 * and so whether they may be labelled "items".
		 *
		 * Asked of the tile and the board together: on a Showdown board every tile is
		 * scored this way and older servers send no tileType at all, while on a Hybrid
		 * board only the tiles authored as showdown tiles are.
		 */
		public boolean scoredByShowdownRules(Board board)
		{
			return (board != null && board.isShowdown()) || "showdown".equals(tileType);
		}

		/**
		 * Progress as the server counted it, with its unit — "3/4 items" for a tile
		 * that collects drops, "600/500 pts" for one that accumulates a score. Getting
		 * this wrong reads as a tile needing six hundred of something.
		 */
		public String progressTextWithUnit(Board board)
		{
			return progressText() + (scoredByShowdownRules(board) ? " pts" : " items");
		}

		/**
		 * Whether the website draws this tile as finished: lit gold, counted in
		 * "Completed".
		 *
		 * On a Showdown board a tile with a score is finished at its top tier, not when
		 * {@code done} says so: there {@code done} reports the item checklist, which
		 * moves independently of the tier. Everywhere else, including a Hybrid board's
		 * showdown tiles, the server's {@code done} is the answer.
		 */
		public boolean completeOn(Board board)
		{
			if (empty)
			{
				return false;
			}
			if (board != null && board.isShowdown() && hasTierProgress())
			{
				return tierMaxed();
			}
			return done;
		}

		/** True once every tier is banked — the site labels this "MAX". */
		public boolean tierMaxed()
		{
			return tier != null && maxTier != null && maxTier > 0 && tier >= maxTier;
		}

		/** Score at which the next tier lands. Meaningless once maxed. */
		public double nextTierAt()
		{
			if (!hasTierProgress())
			{
				return 0;
			}
			return ((tier == null ? 0 : tier) + 1) * (double) tierThreshold;
		}

		/** 0..100 toward the next tier. */
		public double pctToNextTier()
		{
			final double target = nextTierAt();
			if (target <= 0)
			{
				return 0;
			}
			return Math.max(0, Math.min(100, (score / target) * 100.0));
		}

		public String displayTitle()
		{
			if (empty)
			{
				return "";
			}
			return (title == null || title.isEmpty()) ? ("Tile " + pos) : title;
		}

		/**
		 * The counts the server judged completion on. Not derivable here: a group
		 * capped by "any 1" contributes once no matter how many options it lists, so
		 * summing the checklist gives a different — and wrong — answer. A Godsword
		 * tile needing 3 shards plus any 1 of 5 hilts is 1/4 done, not 1/8.
		 *
		 * Null when talking to a server that predates these fields; callers fall back
		 * to the checklist sums below.
		 */
		public Integer collected;
		public Integer required;

		public boolean hasCounts()
		{
			return collected != null && required != null && required > 0;
		}

		/** 0..100 for a non-Showdown tile, from the server's counts where available. */
		public double itemsPercent()
		{
			if (done)
			{
				return 100;
			}
			if (hasCounts())
			{
				return Math.max(0, Math.min(100, (collected * 100.0) / required));
			}
			final int needed = neededCount();
			return needed <= 0 ? 0 : Math.max(0, Math.min(100, (approvedCount() * 100.0) / needed));
		}

		/** "1/4" as the server counts it, else the checklist's own tally. */
		public String progressText()
		{
			return hasCounts()
				? (collected + "/" + required)
				: (approvedCount() + "/" + neededCount());
		}

		/** Approved / needed across the flat item list, for the grid's progress line. */
		public int approvedCount()
		{
			int n = 0;
			for (TileItem i : items)
			{
				if (i.approved)
				{
					n++;
				}
			}
			for (TileGroup g : groups)
			{
				for (TileGroupItem gi : g.items)
				{
					if (gi.approved)
					{
						n++;
					}
				}
			}
			return n;
		}

		public int neededCount()
		{
			// One entry per slot, so the slots are the count.
			int n = items.size();
			for (TileGroup g : groups)
			{
				n += g.items.size();
			}
			return n;
		}
	}

	/** An XP tile's team total against its goal, and who contributed. */
	public static class XpProgress
	{
		public String skill;
		public double collected;
		public double required;
		public List<XpPlayer> players = new ArrayList<>();

		/** 0..100 toward the goal. */
		public double percent()
		{
			if (required <= 0)
			{
				return 0;
			}
			return Math.max(0, Math.min(100, (collected / required) * 100.0));
		}
	}

	public static class XpPlayer
	{
		public String name;
		public double xp;
	}

	/** One submittable item, carrying the indices the submission endpoint wants. */
	public static class SubmitOption
	{
		public String label;
		public String type;
		public int index;
		public int groupIndex;
		public int itemIndex;
		public boolean approved;
		public boolean pending;

		/** Already approved or awaiting review, so there is nothing to file again. */
		public boolean alreadySubmitted()
		{
			return approved || pending;
		}

		@Override
		public String toString()
		{
			// The submit dropdown renders this directly.
			return label == null ? "" : label;
		}
	}

	/** One row of the point-rates table: "Boss: Nex" / "6000 pts/KC". */
	public static class Rate
	{
		public String label;
		public String rate;
	}

	public static class PlayerProgress
	{
		public String name;
		public double points;
		public List<ProgressLine> lines = new ArrayList<>();
	}

	/** One earning: "Nex", +163, "KC", 978000 points. */
	public static class ProgressLine
	{
		public String label;
		public double gain;
		public String unit;
		public double points;

		/** Items are counted ("x3"); everything else is a gain ("+163 KC"). */
		public String gainText()
		{
			if ("item".equals(unit))
			{
				return "x" + Text.compact(gain);
			}
			return "+" + Text.compact(gain) + (unit == null || unit.isEmpty() ? "" : " " + unit);
		}
	}

	/**
	 * One checklist slot. A tile wanting four of something sends four of these, as
	 * the website's modal lists them, so each can name whoever filled it.
	 */
	public static class TileItem
	{
		public String label;

		@JsonAdapter(LenientBoolean.class)
		public boolean approved;

		/** Submitted and awaiting review — the site's "?" state. */
		@JsonAdapter(LenientBoolean.class)
		public boolean pending;
		/** Who sent it. Empty when nobody has, or the submission recorded no player. */
		public String player;
	}

	/**
	 * Reads a boolean that may arrive as a number.
	 *
	 * These fields were counts before they were flags, and a site that has not been
	 * updated yet still sends "approved": 1. Gson refuses a number for a boolean and
	 * aborts the whole response, so without this a plugin update that reached players
	 * before the site did would take the board out entirely rather than showing a
	 * slightly wrong checklist.
	 */
	static class LenientBoolean extends TypeAdapter<Boolean>
	{
		@Override
		public Boolean read(JsonReader in) throws IOException
		{
			switch (in.peek())
			{
				case BOOLEAN:
					return in.nextBoolean();
				case NUMBER:
					return in.nextInt() > 0;
				case STRING:
					return Boolean.parseBoolean(in.nextString());
				case NULL:
					in.nextNull();
					return false;
				default:
					in.skipValue();
					return false;
			}
		}

		@Override
		public void write(JsonWriter out, Boolean value) throws IOException
		{
			out.value(value != null && value);
		}
	}

	public static class TileGroup
	{
		public String name;
		public String logic;
		public List<TileGroupItem> items = new ArrayList<>();
	}

	public static class TileGroupItem
	{
		public String label;
		public boolean approved;
		/** Submitted and awaiting review — the site's "?" state. */
		public boolean pending;
		/** Who sent it. Empty when nobody has, or the submission recorded no player. */
		public String player;
	}
}
