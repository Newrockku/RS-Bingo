package com.rsbingo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Where every collection-log item sits around the board, as the website arranges it.
 *
 * A port of {@code BingoUtils.clogFrameLayout} and {@code clogPlanBand} in the site's
 * bingo-utils.js, kept step for step so the pop-out board places each item where
 * game.html does. Coordinates are in cells (one small log tile), with
 * {@link #cellsPerTile} of them to a board tile's width; they can be fractional,
 * because the gaps between groups are fractions of a cell.
 *
 * <p>The log is one band, the same depth on every side. Groups are blocks of
 * depth-deep lines dealt to whichever side would be least full, or to the side the
 * organiser pinned them to. Single items fill the cells a group leaves empty at its
 * outer edge, then lines of their own. The shallowest band that fits wins, then the
 * finest cell size; {@link #of} returns null when nothing fits.
 *
 * <p>If the site's version changes, ClogFrameLayoutTest's fixture is regenerated from
 * it and this has to follow.
 */
final class ClogFrameLayout
{
	private static final int TOP = 0;
	private static final int BOTTOM = 1;
	private static final int LEFT = 2;
	private static final int RIGHT = 3;
	/** The site's CLOG_SIDES order, which decides ties and the order sides are filled. */
	private static final String[] SIDES = {"top", "bottom", "left", "right"};

	/** Between groups, and between a group and the singles that follow it. */
	private static final double GAP = 0.4;
	/** Between the band and the board. */
	private static final double MOAT = 0.5;
	private static final double MIN_SET_OFF = 0.15;
	private static final int[] CELLS_PER_TILE = {4, 5, 6};
	private static final int MIN_DEPTH = 3;
	private static final int MAX_DEPTH = 6;

	/** The whole arrangement's size, in cells. */
	final double cols;
	final double rows;
	final int depth;
	final int cellsPerTile;
	/** Where the board goes, in cells. The board is square: {@code boardSize} each way. */
	final double boardX;
	final double boardY;
	final double boardSize;
	final List<Cell> cells;
	final List<Plate> plates;

	/** One item's place. */
	static final class Cell
	{
		final double x;
		final double y;
		final BoardModels.ClogGroup group;
		final BoardModels.ClogItem item;

		Cell(double x, double y, BoardModels.ClogGroup group, BoardModels.ClogItem item)
		{
			this.x = x;
			this.y = y;
			this.group = group;
			this.item = item;
		}
	}

	/**
	 * One cell's share of a group's backing. The edges are the sides facing out of the
	 * group, so the plates together trace the group's own shape, and a single tucked
	 * into its corner is visibly not one of it.
	 */
	static final class Plate
	{
		final double x;
		final double y;
		final BoardModels.ClogGroup group;
		final boolean top;
		final boolean right;
		final boolean bottom;
		final boolean left;

		Plate(double x, double y, BoardModels.ClogGroup group, boolean top, boolean right, boolean bottom, boolean left)
		{
			this.x = x;
			this.y = y;
			this.group = group;
			this.top = top;
			this.right = right;
			this.bottom = bottom;
			this.left = left;
		}
	}

	private ClogFrameLayout(double cols, double rows, int depth, int cellsPerTile,
							double boardX, double boardY, double boardSize, List<Cell> cells, List<Plate> plates)
	{
		this.cols = cols;
		this.rows = rows;
		this.depth = depth;
		this.cellsPerTile = cellsPerTile;
		this.boardX = boardX;
		this.boardY = boardY;
		this.boardSize = boardSize;
		this.cells = Collections.unmodifiableList(cells);
		this.plates = Collections.unmodifiableList(plates);
	}

	/** A single item and the solo group it came from. */
	private static final class Single
	{
		final BoardModels.ClogGroup group;
		final BoardModels.ClogItem item;

		Single(BoardModels.ClogGroup group, BoardModels.ClogItem item)
		{
			this.group = group;
			this.item = item;
		}
	}

	/** What clogPlanBand returns: the band's outer size and who sits on each side. */
	private static final class Plan
	{
		final double outer;
		final List<List<Integer>> members;
		final int[] spare;

		Plan(double outer, List<List<Integer>> members, int[] spare)
		{
			this.outer = outer;
			this.members = members;
			this.spare = spare;
		}
	}

	/**
	 * @param groups the log as the server sent it
	 * @param boardCols the board's width in tiles
	 * @return null when the log will not fit round the board at any band depth
	 */
	static ClogFrameLayout of(List<BoardModels.ClogGroup> groups, int boardCols)
	{
		// clogGroupsOf(): only items with an id and a name, only groups with an item.
		final List<BoardModels.ClogGroup> list = new ArrayList<>();
		for (BoardModels.ClogGroup g : groups == null ? Collections.<BoardModels.ClogGroup>emptyList() : groups)
		{
			if (g != null && !usable(g).isEmpty())
			{
				list.add(g);
			}
		}
		if (list.isEmpty())
		{
			return null;
		}

		final List<BoardModels.ClogGroup> blocks = new ArrayList<>();
		final List<Single> singles = new ArrayList<>();
		for (BoardModels.ClogGroup g : list)
		{
			if (g.solo)
			{
				for (BoardModels.ClogItem it : usable(g))
				{
					singles.add(new Single(g, it));
				}
			}
			else
			{
				blocks.add(g);
			}
		}

		final int cols = Math.max(1, boardCols);
		final double outward = singles.isEmpty() ? 0 : GAP;
		final double minAlong = Math.min(outward, MIN_SET_OFF);

		for (int cellsPerTile : CELLS_PER_TILE)
		{
			final int boardCells = cols * cellsPerTile;
			for (int depth = MIN_DEPTH; depth <= MAX_DEPTH; depth++)
			{
				final Plan plan = planBand(blocks, singles.size(), boardCells, depth, minAlong);
				if (plan != null)
				{
					return place(plan, blocks, singles, boardCells, depth, cellsPerTile, outward);
				}
			}
		}
		return null;
	}

	private static List<BoardModels.ClogItem> usable(BoardModels.ClogGroup g)
	{
		final List<BoardModels.ClogItem> out = new ArrayList<>();
		if (g.items != null)
		{
			for (BoardModels.ClogItem it : g.items)
			{
				if (it != null && it.id != null && !it.id.isEmpty() && it.name != null && !it.name.trim().isEmpty())
				{
					out.add(it);
				}
			}
		}
		return out;
	}

	private static int sideIndex(String side)
	{
		for (int i = 0; i < SIDES.length; i++)
		{
			if (SIDES[i].equals(side))
			{
				return i;
			}
		}
		return -1;
	}

	private static int lenOf(BoardModels.ClogGroup g, int depth)
	{
		return (usable(g).size() + depth - 1) / depth;
	}

	private static boolean notched(BoardModels.ClogGroup g, int depth)
	{
		return lenOf(g, depth) * depth > usable(g).size();
	}

	/** clogPlanBand: deal the groups, then the singles' own lines, to the sides. */
	private static Plan planBand(List<BoardModels.ClogGroup> groups, int singles, int boardCells,
								 int depth, double nudge)
	{
		final double outer = boardCells + 2 * (MOAT + depth);
		// Top and bottom run the full width, corners included; left and right fill the
		// height between them, a gap clear of each.
		final double sideCap = outer - 2 * (depth + GAP);
		final double[] cap = {outer, outer, sideCap, sideCap};
		final double[] used = new double[4];
		final List<List<Integer>> members = new ArrayList<>();
		for (int s = 0; s < 4; s++)
		{
			members.add(new ArrayList<>());
		}
		final int[] spare = new int[4];

		// Pinned groups first, so the free ones are balanced around them.
		for (int gi = 0; gi < groups.size(); gi++)
		{
			final int side = sideIndex(groups.get(gi).side);
			if (side < 0)
			{
				continue;
			}
			final double after = need(used, members, side, bodyOf(groups.get(gi), depth, nudge));
			if (after > cap[side])
			{
				return null;
			}
			used[side] = after;
			members.get(side).add(gi);
		}
		for (int gi = 0; gi < groups.size(); gi++)
		{
			if (sideIndex(groups.get(gi).side) >= 0)
			{
				continue;
			}
			final double body = bodyOf(groups.get(gi), depth, nudge);
			int best = -1;
			double bestFill = Double.POSITIVE_INFINITY;
			for (int side = 0; side < 4; side++)
			{
				final double after = need(used, members, side, body);
				if (after > cap[side])
				{
					continue;
				}
				if (after / cap[side] < bestFill - 1e-9)
				{
					best = side;
					bestFill = after / cap[side];
				}
			}
			if (best < 0)
			{
				return null;
			}
			used[best] = need(used, members, best, body);
			members.get(best).add(gi);
		}
		for (List<Integer> m : members)
		{
			Collections.sort(m);
		}

		// Singles beyond what the groups' empty cells hold get lines of their own, one
		// line at a time to the least full side. A side's first spare line also pays
		// the gap that parts it from that side's groups.
		int holes = 0;
		for (BoardModels.ClogGroup g : groups)
		{
			holes += lenOf(g, depth) * depth - usable(g).size();
		}
		int lines = (Math.max(0, singles - holes) + depth - 1) / depth;
		while (lines-- > 0)
		{
			int best = -1;
			double bestFill = Double.POSITIVE_INFINITY;
			for (int side = 0; side < 4; side++)
			{
				final double after = used[side] + spareGap(spare, members, side) + 1;
				if (after > cap[side])
				{
					continue;
				}
				if (after / cap[side] < bestFill - 1e-9)
				{
					best = side;
					bestFill = after / cap[side];
				}
			}
			if (best < 0)
			{
				return null;
			}
			used[best] += spareGap(spare, members, best) + 1;
			spare[best]++;
		}
		return new Plan(outer, members, spare);
	}

	private static double bodyOf(BoardModels.ClogGroup g, int depth, double nudge)
	{
		return lenOf(g, depth) + (notched(g, depth) ? nudge : 0);
	}

	private static double need(double[] used, List<List<Integer>> members, int side, double len)
	{
		return used[side] + (members.get(side).isEmpty() ? 0 : GAP) + len;
	}

	private static double spareGap(int[] spare, List<List<Integer>> members, int side)
	{
		return spare[side] == 0 && !members.get(side).isEmpty() ? GAP : 0;
	}

	/** A cell's place before cropping. */
	private static final class Spot
	{
		final double x;
		final double y;

		Spot(double x, double y)
		{
			this.x = x;
			this.y = y;
		}
	}

	private static Spot at(int side, double outer, int depth, double u, double v)
	{
		switch (side)
		{
			case TOP:
				return new Spot(u, depth - 1 - v);
			case BOTTOM:
				return new Spot(u, outer - depth + v);
			case LEFT:
				return new Spot(depth - 1 - v, u);
			case RIGHT:
			default:
				return new Spot(outer - depth + v, u);
		}
	}

	/** The placing half of clogFrameLayout, for the first plan that fitted. */
	private static ClogFrameLayout place(Plan plan, List<BoardModels.ClogGroup> blocks, List<Single> singles,
										 int boardCells, int depth, int cellsPerTile, double outward)
	{
		final double outer = plan.outer;

		final List<Cell> cells = new ArrayList<>();
		final List<Cell> groupCells = new ArrayList<>();
		final List<Spot> holes = new ArrayList<>();
		final List<Spot> spareSlots = new ArrayList<>();

		for (int side = 0; side < 4; side++)
		{
			final List<Integer> ids = plan.members.get(side);
			final int spare = plan.spare[side];
			if (ids.isEmpty() && spare == 0)
			{
				continue;
			}
			final boolean across = side == TOP || side == BOTTOM;
			final double span = across ? outer : outer - 2 * (depth + GAP);
			final double start = across ? 0 : depth + GAP;

			int notches = 0;
			double bare = 0;
			for (int k = 0; k < ids.size(); k++)
			{
				final BoardModels.ClogGroup g = blocks.get(ids.get(k));
				if (notched(g, depth))
				{
					notches++;
				}
				bare += lenOf(g, depth) + (k > 0 ? GAP : 0);
			}
			if (spare > 0)
			{
				bare += (ids.isEmpty() ? 0 : GAP) + spare;
			}

			// Spare length goes first to setting singles further off their groups...
			final double along = notches > 0 ? Math.min(outward, (span - bare) / notches) : 0;
			final double run = bare + notches * along;
			// ...then into the gaps, so a nearly full side runs flush to both corners
			// rather than stopping short of one; a sparse side is centred instead.
			final int breaks = ids.size() - 1 + (spare > 0 && !ids.isEmpty() ? 1 : 0);
			final double stretch = breaks > 0 ? Math.min((span - run) / breaks, GAP) : 0;
			double u0 = start + (span - run - stretch * breaks) / 2;

			for (int gi : ids)
			{
				final BoardModels.ClogGroup g = blocks.get(gi);
				final List<BoardModels.ClogItem> items = usable(g);
				final int n = items.size();
				final int len = lenOf(g, depth);
				final int per = n / len;
				final int extra = n % len;
				final List<Spot> slots = new ArrayList<>();
				for (int u = 0; u < len; u++)
				{
					final int k = per + (u < extra ? 1 : 0);
					for (int v = 0; v < depth; v++)
					{
						// Lines only get shorter along a group, so its empty cells form a
						// staircase at the far outer corner; shifting them all outward
						// and onward keeps every one clear of every group cell.
						if (v < k)
						{
							slots.add(at(side, outer, depth, u0 + u, v));
						}
						else
						{
							holes.add(at(side, outer, depth, u0 + u + along, v + outward));
						}
					}
				}
				// Reading order, as the site sorts them. A stable sort, like the JS one.
				slots.sort((a, b) -> a.y != b.y ? Double.compare(a.y, b.y) : Double.compare(a.x, b.x));
				for (int ii = 0; ii < slots.size(); ii++)
				{
					final Cell cell = new Cell(slots.get(ii).x, slots.get(ii).y, g, items.get(ii));
					cells.add(cell);
					groupCells.add(cell);
				}
				u0 += len + (notched(g, depth) ? along : 0) + GAP + stretch;
			}
			// After the last group u0 already includes the gap; with none, there is none.
			for (int u = 0; u < spare; u++)
			{
				for (int v = 0; v < depth; v++)
				{
					spareSlots.add(at(side, outer, depth, u0 + u, v));
				}
			}
		}

		// Singles fill the groups' empty corners first, then their own lines.
		final List<Spot> free = new ArrayList<>(holes);
		free.addAll(spareSlots);
		for (int i = 0; i < singles.size() && i < free.size(); i++)
		{
			final Single s = singles.get(i);
			cells.add(new Cell(free.get(i).x, free.get(i).y, s.group, s.item));
		}

		// Crop to what is used, keeping left and right equal so the board stays
		// centred. The band starts MOAT + depth cells in on both axes before this.
		final double b0 = MOAT + depth;
		double x0 = b0;
		double x1 = b0 + boardCells;
		double y0 = b0;
		double y1 = b0 + boardCells;
		for (Cell c : cells)
		{
			x0 = Math.min(x0, c.x);
			x1 = Math.max(x1, c.x + 1);
			y0 = Math.min(y0, c.y);
			y1 = Math.max(y1, c.y + 1);
		}
		final double wing = Math.max(b0 - x0, x1 - (b0 + boardCells));
		x0 = b0 - wing;
		x1 = b0 + boardCells + wing;

		// A plate per group cell, edged where the neighbour across is not the same
		// group. Inside a group cells sit exactly one apart; the key rounds away the
		// fractions that adding 0.4s leaves behind.
		final Map<Long, BoardModels.ClogGroup> owner = new java.util.HashMap<>();
		for (Cell c : groupCells)
		{
			owner.put(key(c.x, c.y), c.group);
		}
		final List<Plate> plates = new ArrayList<>();
		for (Cell c : groupCells)
		{
			plates.add(new Plate(c.x - x0, c.y - y0, c.group,
				owner.get(key(c.x, c.y - 1)) != c.group,
				owner.get(key(c.x + 1, c.y)) != c.group,
				owner.get(key(c.x, c.y + 1)) != c.group,
				owner.get(key(c.x - 1, c.y)) != c.group));
		}

		final List<Cell> shifted = new ArrayList<>(cells.size());
		for (Cell c : cells)
		{
			shifted.add(new Cell(c.x - x0, c.y - y0, c.group, c.item));
		}

		return new ClogFrameLayout(x1 - x0, y1 - y0, depth, cellsPerTile,
			b0 - x0, b0 - y0, boardCells, shifted, plates);
	}

	/** The site keys cells by their coordinates in hundredths; so does this. */
	private static long key(double x, double y)
	{
		return (Math.round(x * 100) << 32) ^ (Math.round(y * 100) & 0xffffffffL);
	}

	/** Each group's cells, for highlighting a whole group when one of its items is hovered. */
	Map<BoardModels.ClogGroup, List<Plate>> platesByGroup()
	{
		final Map<BoardModels.ClogGroup, List<Plate>> out = new IdentityHashMap<>();
		for (Plate p : plates)
		{
			out.computeIfAbsent(p.group, g -> new ArrayList<>()).add(p);
		}
		return out;
	}
}
