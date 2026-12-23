package com.rsbingo;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What goes inside an item tile: a slot per item, with the items of one set together in
 * a tray. A port of the site's js/tile-face.js and css/tile-face.css, which draw the same
 * tile for game.html and the Tile Editor. {@code TileFaceTest} checks the sizes against
 * the site's own output, saved in {@code tile_face_layouts.json}.
 *
 * <p>This is only the arithmetic; {@link SiteTile} paints what it comes up with. Every
 * length is in the site's {@code cqw}, a hundredth of the tile's inside width.
 */
final class TileFace
{
	/** The left column less its padding: what the slots have to wrap in. */
	static final double FLOW_WIDTH = 80;

	/** Room the slots have without a picture above them, as tile-face.js counts it. */
	private static final double BODY_W = 79;
	private static final double BODY_H = 78;
	private static final double SLOT_GAP = 0.9;
	/** Between trays: tighter under a picture than when the slots fill the tile. */
	private static final double STRIP_GAP = 1.6;
	private static final double TRAY_GAP = 2.4;
	/** A set's tray, both sides together. */
	private static final double SET_PAD = 2;
	private static final double OR_W = 7;
	/** One line of the "or", which only shows when it has a row to itself. */
	private static final double OR_H = 5.08;

	/** The same item wanted several times is one slot with a count. */
	static final class Slot
	{
		final String label;
		int need;
		int have;
		int pending;

		Slot(String label)
		{
			this.label = label == null ? "" : label;
		}

		boolean done()
		{
			return have >= need;
		}

		/** The slot's title on the site, which is how an icon says what it is. */
		String tooltip()
		{
			if (need > 1)
			{
				return label + ": " + have + " of " + need
					+ (!done() && pending > 0 ? ", " + pending + " awaiting review" : "");
			}
			return label + ": " + (done() ? "collected" : pending > 0 ? "awaiting review" : "not collected yet");
		}

		/** Up to two letters, for an item with no picture. */
		String initials()
		{
			final StringBuilder out = new StringBuilder();
			for (String word : label.trim().split("\\s+"))
			{
				if (!word.isEmpty() && out.length() < 2)
				{
					out.append(Character.toUpperCase(word.charAt(0)));
				}
			}
			return out.length() == 0 ? "?" : out.toString();
		}

		private void add(boolean approved, boolean waiting)
		{
			need++;
			if (approved)
			{
				have++;
			}
			else if (waiting)
			{
				pending++;
			}
		}
	}

	/** Items that belong together. */
	static final class SlotSet
	{
		final List<Slot> slots = new ArrayList<>();
		int target;

		boolean done()
		{
			int got = 0;
			for (Slot s : slots)
			{
				got += s.done() ? 1 : 0;
			}
			return got >= target;
		}
	}

	/** Items the tile wants whatever else happens. */
	final List<Slot> singles = new ArrayList<>();
	final List<SlotSet> sets = new ArrayList<>();
	/** One of the sets is enough, so "or" goes between them. */
	final boolean eitherSet;

	TileFace(BoardModels.BoardTile tile)
	{
		final Map<String, Slot> byLabel = new LinkedHashMap<>();
		for (BoardModels.TileItem item : tile.items)
		{
			byLabel.computeIfAbsent(normalise(item.label), k -> new Slot(item.label))
				.add(item.approved, item.pending);
		}
		singles.addAll(byLabel.values());

		boolean either = false;
		for (BoardModels.TileGroup group : tile.groups)
		{
			if (group.items.isEmpty())
			{
				continue;
			}
			final SlotSet set = new SlotSet();
			for (BoardModels.TileGroupItem item : group.items)
			{
				final Slot slot = new Slot(item.label);
				slot.add(item.approved, item.pending);
				set.slots.add(slot);
			}
			set.target = target(group.logic, set.slots.size());
			// plugin_board.php says which sets are alternatives in their headings, since
			// that is where the checklist reads it: "Red Set", then "OR Blue Set".
			either |= !sets.isEmpty() && group.name != null && group.name.startsWith("OR ");
			sets.add(set);
		}
		eitherSet = either;
	}

	/** Every slot, singles first. */
	List<Slot> slots()
	{
		final List<Slot> all = new ArrayList<>(singles);
		for (SlotSet set : sets)
		{
			all.addAll(set.slots);
		}
		return all;
	}

	/**
	 * Whether there is anything to draw under a picture. One item under a picture of it
	 * would only repeat the picture, until someone has sent it in.
	 */
	boolean worthDrawingUnderArt()
	{
		if (sets.isEmpty() && singles.size() == 1)
		{
			return singles.get(0).need > 1 || singles.get(0).pending > 0;
		}
		return !singles.isEmpty() || !sets.isEmpty();
	}

	private static String normalise(String label)
	{
		return label == null ? "" : label.replaceAll("\\s+", " ").trim().toLowerCase(Locale.ROOT);
	}

	/** How many of a set it takes: "any1" to "any4", else all of them. */
	private static int target(String logic, int size)
	{
		if (logic != null && logic.matches("any[1-4]"))
		{
			return Math.min(logic.charAt(3) - '0', size);
		}
		return size;
	}

	/**
	 * Where the site keeps an item's icon, relative to images/ as
	 * {@link TileImageCache#resolve} wants it. The file name is ii_slug() in the site's
	 * item_icon_lib.php, and has to stay the same as that.
	 */
	static String iconPath(String label)
	{
		String slug = (label == null ? "" : label).toLowerCase(Locale.ROOT)
			.replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
		if (slug.length() > 80)
		{
			slug = slug.substring(0, 80);
		}
		return slug.isEmpty() ? null : "items/" + slug + ".png";
	}

	/** tile-face.js's shortNum: "11.2M", "1.23M", "285K", or the number itself. */
	static String shortNumber(double n)
	{
		if (n >= 1e6)
		{
			return String.format(Locale.ROOT, n >= 1e7 ? "%.1f" : "%.2f", n / 1e6).replaceAll("\\.?0+$", "") + "M";
		}
		return n >= 1e4 ? (long) Math.floor(n / 1e3) + "K" : Text.thousands((long) Math.floor(n));
	}

	// ── Sizes ───────────────────────────────────────────────────────────────

	/** A slot's usual side. Under a picture the slots are a strip; without one they fill the tile. */
	private static double slotSize(int n, boolean art)
	{
		if (art)
		{
			return n <= 6 ? 12 : n <= 14 ? 10 : n <= 24 ? 7.4 : 5.1;
		}
		return n <= 2 ? 32 : n <= 4 ? 29 : n <= 6 ? 21 : n <= 9 ? 17 : n <= 12 ? 15.5 : n <= 20 ? 12.5 : 9.5;
	}

	/** Width and height of a tray of this many slots, wrapped to fit the body. */
	private static double[] bodyBox(int count, int across, double pad, double slot)
	{
		final int cols = Math.max(1, Math.min(Math.min(count, across),
			(int) Math.floor((BODY_W - pad + SLOT_GAP) / (slot + SLOT_GAP))));
		final int rows = (count + cols - 1) / cols;
		return new double[]{
			cols * (slot + SLOT_GAP) - SLOT_GAP + pad,
			rows * (slot + SLOT_GAP) - SLOT_GAP + pad};
	}

	private double bodyHeight(double slot, int across)
	{
		final List<Double> rows = new ArrayList<>();
		if (!singles.isEmpty())
		{
			rows.add(bodyBox(singles.size(), singles.size(), 0, slot)[1]);
		}
		double used = Double.POSITIVE_INFINITY;
		for (int i = 0; i < sets.size(); i++)
		{
			final double[] b = bodyBox(sets.get(i).slots.size(), across, SET_PAD, slot);
			final double w = b[0] + (eitherSet && i > 0 ? OR_W + TRAY_GAP : 0);
			if (used + TRAY_GAP + w <= BODY_W)
			{
				used += TRAY_GAP + w;
				rows.set(rows.size() - 1, Math.max(rows.get(rows.size() - 1), b[1]));
			}
			else
			{
				used = b[0];
				rows.add(b[1]);
			}
		}
		double sum = Math.max(0, rows.size() - 1) * TRAY_GAP;
		for (double h : rows)
		{
			sum += h;
		}
		return sum;
	}

	private double fitBody(int across)
	{
		double slot = slotSize(slots().size(), false);
		while (slot > 4 && bodyHeight(slot, across) > BODY_H)
		{
			slot -= 0.5;
		}
		return slot;
	}

	// ── Layout ──────────────────────────────────────────────────────────────

	/** A slot in its place; x and y are its top left corner. */
	static final class PlacedSlot
	{
		final Slot slot;
		final double x;
		final double y;

		PlacedSlot(Slot slot, double x, double y)
		{
			this.slot = slot;
			this.x = x;
			this.y = y;
		}
	}

	/** The box behind a set. */
	static final class PlacedTray
	{
		final SlotSet set;
		final double x;
		final double y;
		final double w;
		final double h;

		PlacedTray(SlotSet set, double x, double y, double w, double h)
		{
			this.set = set;
			this.x = x;
			this.y = y;
			this.w = w;
			this.h = h;
		}
	}

	/** Everything placed, from the top left of a {@link #FLOW_WIDTH} wide area. */
	static final class Layout
	{
		/** A slot's side. */
		double slot;
		/** Sets folded into two columns to keep their slots bigger. */
		boolean folded;
		double height;
		final List<PlacedSlot> slots = new ArrayList<>();
		final List<PlacedTray> trays = new ArrayList<>();
		/** Middles of the "or"s, as x, y. */
		final List<double[]> ors = new ArrayList<>();
	}

	/** One box in the flow: a tray, an "or", or the break after the singles. */
	private static final class Box
	{
		SlotSet set;
		List<Slot> slots;
		boolean isBreak;
		double w;
		double h;
		int cols;
	}

	/**
	 * Lays the slots out the way the browser does: trays side by side while they fit,
	 * each row centred, and each tray wrapping inside itself when it is too wide.
	 *
	 * @param art     whether a picture sits above the slots
	 * @param orWidth how wide "OR" comes out in the font it will be drawn in
	 */
	Layout layout(boolean art, double orWidth)
	{
		final Layout out = new Layout();
		if (art)
		{
			out.slot = slotSize(slots().size(), true);
		}
		else
		{
			final double line = fitBody(Integer.MAX_VALUE);
			final double two = fitBody(2);
			out.folded = two > line;
			out.slot = out.folded ? two : line;
		}

		final double gap = art ? STRIP_GAP : TRAY_GAP;
		final List<Box> boxes = new ArrayList<>();
		if (!singles.isEmpty())
		{
			boxes.add(tray(null, singles, out.slot, FLOW_WIDTH));
			if (!sets.isEmpty())
			{
				final Box brk = new Box();
				brk.isBreak = true;
				boxes.add(brk);
			}
		}
		for (int i = 0; i < sets.size(); i++)
		{
			if (i > 0 && eitherSet)
			{
				final Box or = new Box();
				or.w = orWidth;
				or.h = OR_H;
				boxes.add(or);
			}
			final double max = out.folded ? Math.min(FLOW_WIDTH, out.slot * 2 + 3) : FLOW_WIDTH;
			boxes.add(tray(sets.get(i), sets.get(i).slots, out.slot, max));
		}

		double y = 0;
		int i = 0;
		boolean first = true;
		while (i < boxes.size())
		{
			// Take what fits on this row. The break is a row of its own with no height,
			// so the singles stand two gaps clear of the sets.
			final List<Box> row = new ArrayList<>();
			double w = 0;
			double h = 0;
			while (i < boxes.size())
			{
				final Box b = boxes.get(i);
				if (!row.isEmpty() && (b.isBreak || w + gap + b.w > FLOW_WIDTH + 1e-6))
				{
					break;
				}
				w += (row.isEmpty() ? 0 : gap) + b.w;
				h = Math.max(h, b.h);
				row.add(b);
				i++;
				if (b.isBreak)
				{
					break;
				}
			}
			y += first ? 0 : gap;
			first = false;

			double x = (FLOW_WIDTH - w) / 2;
			for (Box b : row)
			{
				place(out, b, x, y + (h - b.h) / 2);
				x += b.w + gap;
			}
			y += h;
		}
		out.height = y;
		return out;
	}

	private static Box tray(SlotSet set, List<Slot> slots, double slot, double maxWidth)
	{
		final double pad = set == null ? 0 : SET_PAD;
		final Box b = new Box();
		b.set = set;
		b.slots = slots;
		b.w = Math.min(maxWidth, slots.size() * (slot + SLOT_GAP) - SLOT_GAP + pad);
		b.cols = Math.max(1, Math.min(slots.size(),
			(int) Math.floor((b.w - pad + SLOT_GAP + 1e-6) / (slot + SLOT_GAP))));
		final int rows = (slots.size() + b.cols - 1) / b.cols;
		b.h = rows * (slot + SLOT_GAP) - SLOT_GAP + pad;
		return b;
	}

	private static void place(Layout out, Box b, double x, double y)
	{
		if (b.isBreak)
		{
			return;
		}
		if (b.slots == null)
		{
			out.ors.add(new double[]{x + b.w / 2, y + b.h / 2});
			return;
		}
		if (b.set != null)
		{
			out.trays.add(new PlacedTray(b.set, x, y, b.w, b.h));
		}
		final double step = out.slot + SLOT_GAP;
		final double top = y + (b.set == null ? 0 : SET_PAD / 2);
		for (int i = 0; i < b.slots.size(); i++)
		{
			// A short last row is centred like the rest.
			final int rowStart = i / b.cols * b.cols;
			final int inRow = Math.min(b.cols, b.slots.size() - rowStart);
			final double left = x + (b.w - (inRow * step - SLOT_GAP)) / 2;
			out.slots.add(new PlacedSlot(b.slots.get(i), left + (i - rowStart) * step, top + i / b.cols * step));
		}
	}
}
