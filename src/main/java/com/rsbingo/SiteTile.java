package com.rsbingo;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.font.FontRenderContext;
import java.awt.geom.Arc2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.swing.JPanel;
import javax.swing.ToolTipManager;

/**
 * One board tile in the pop-out window, drawn the way game.html draws it, not as the
 * side panel's small art square ({@link TileCell}). The pop-out's tiles are a couple
 * of hundred pixels across, which is the size the site lays its tiles out for.
 *
 * <p>Every tile shares the site's one frame ({@code .uim-tile}): the name in a bar across
 * the top, the body under it, and down the right a column holding what the tile is worth,
 * a status box, and a bar that fills from the bottom. What fills the frame tells them
 * apart:
 * <ul>
 *   <li><b>Showdown</b>: the art, the tier reached, and the bar labelled with the
 *       percentage and the score. Every tile on a Showdown board, and on a Hybrid board
 *       the showdown tiles that are scored, which is game.html's
 *       {@code format === 'Showdown' || tile.uimScored}.</li>
 *   <li><b>Items</b>: the art over a strip of slots, one per item, faded until it is in.
 *       With no art the slots fill the tile. {@link TileFace} works out where they go.</li>
 *   <li><b>XP</b>: the art, or the skill's icon, over the team's total and the goal.</li>
 * </ul>
 *
 * <p>Sizes are in the site's own terms. Its tile is a CSS size container and nearly
 * everything inside is sized in {@code cqw}, a hundredth of the tile's width, so the
 * same proportions are used here and the tile looks the same at any size.
 *
 * <p>Nothing here is scored. The tier, the score, the counts and the threshold come from
 * the server; the bar's percentage is the same arithmetic game.html does on those
 * numbers to draw its bar.
 */
class SiteTile extends JPanel
{
	/** --radius-lg and --radius-sm, as the arc diameters Graphics2D takes. */
	private static final int ARC = 8;
	private static final int ARC_SM = 4;
	/** game.html's .tile.no-data: a square with nothing placed on it. */
	private static final float NO_DATA_OPACITY = 0.55f;
	/** The 25% black the site lays under a tile's name bar and points box. */
	private static final Color SHADE = new Color(0, 0, 0, 64);
	/** The same on a finished tile: rgba(4, 4, 4, 0.55). */
	private static final Color SHADE_DONE = new Color(4, 4, 4, 140);
	/** .tf-tray.is-set: 28% black behind the items of one set. */
	private static final Color TRAY = new Color(0, 0, 0, 71);
	/** Slots at least this big have room for a name when there is no icon, in cqw. */
	private static final double ROOMY_SLOT = 15;
	/** Kept bigger than a strip's icons: with no art a slot can be a third of the tile. */
	private static final int BODY_ICON_DIM = 128;
	/**
	 * Boards wider than this have tiles too small to need the bigger copy of their art,
	 * and enough of them that keeping it would push the rest out of the cache.
	 */
	private static final int LARGE_ART_COLS = 8;
	/** An item's count is at least this many pixels tall wherever it fits its slot. */
	private static final double COUNT_MIN_PX = 11;

	private final BoardModels.BoardTile tile;
	private final BoardModels.Board board;
	/** Scored by showdown rules; see the class comment. */
	private final boolean showdownLayout;
	/** Withheld by the organiser: a padlock, and nothing to open. */
	private final boolean locked;
	/** Lit gold, as the site draws a finished tile. */
	private final boolean complete;
	/** The figure in the top-right box; null when it cannot be known. */
	private final Integer earned;

	/** Set once the artwork arrives. */
	private BufferedImage image;

	/** The item slots, on a tile that is a checklist; null on every other. */
	private final TileFace face;
	/** Whether the tile has a picture, which is known before the picture arrives. */
	private final boolean hasArt;
	/** Each slot's icon, toned for its state, once it arrives. */
	private final Map<TileFace.Slot, BufferedImage> icons = new IdentityHashMap<>();
	/** Where the slots were last drawn, for their tooltips. */
	private final Map<TileFace.Slot, Rectangle2D> slotBounds = new IdentityHashMap<>();

	SiteTile(BoardModels.BoardTile tile, BoardModels.Board board, TileImageCache images,
			 RsBingoConfig config, String siteUrl, Runnable onClick)
	{
		this.tile = tile;
		this.board = board;
		this.locked = board.hiddenTiles && !tile.empty;
		this.showdownLayout = board.isShowdown() || (tile.scoredByShowdownRules(board) && tile.hasTierProgress());
		this.complete = !locked && tile.completeOn(board);
		this.earned = earnedFigure(tile, board);
		setOpaque(false);

		final String art = tile.empty || locked || !config.showTileImages()
			? null : TileImageCache.resolve(siteUrl, artPath(tile));
		this.hasArt = art != null;
		this.face = tile.empty || locked || showdownLayout || tile.xp != null ? null : new TileFace(tile);

		if (tile.empty)
		{
			return;
		}
		if (locked)
		{
			setToolTipText(lockedTooltip());
			return;
		}

		if (art != null)
		{
			images.get(art, board.cols <= LARGE_ART_COLS ? TileImageCache.LARGE_DIM : TileImageCache.MAX_DIM, img ->
			{
				this.image = img;
				repaint();
			});
		}
		if (face != null && showsSlots())
		{
			ToolTipManager.sharedInstance().registerComponent(this);
			if (config.showTileImages())
			{
				fetchIcons(images, siteUrl);
			}
		}

		setCursor(new Cursor(Cursor.HAND_CURSOR));
		addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				onClick.run();
			}
		});
	}

	/** The tile's own picture, or on an XP tile without one the skill's icon. */
	private static String artPath(BoardModels.BoardTile tile)
	{
		final boolean none = tile.img == null || tile.img.trim().isEmpty();
		if (none && tile.xp != null && tile.xp.skill != null && tile.xp.skill.matches("[a-z]+"))
		{
			return "skills/" + tile.xp.skill + ".png";
		}
		return tile.img;
	}

	private boolean showsSlots()
	{
		return !face.slots().isEmpty() && (!hasArt || face.worthDrawingUnderArt());
	}

	private void fetchIcons(TileImageCache images, String siteUrl)
	{
		for (TileFace.Slot slot : face.slots())
		{
			final String url = TileImageCache.resolve(siteUrl, TileFace.iconPath(slot.label));
			if (url != null)
			{
				images.get(url, hasArt ? TileImageCache.ICON_DIM : BODY_ICON_DIM, img ->
				{
					icons.put(slot, toned(img, slot));
					repaint();
				});
			}
		}
	}

	/** An icon as the site fades it: greyed until the item is in, or on its way in. */
	private static BufferedImage toned(BufferedImage src, TileFace.Slot slot)
	{
		if (slot.done())
		{
			return src;
		}
		if (slot.pending > 0)
		{
			return ClogCell.tone(src, 0f, 1f, 0.85f);
		}
		return slot.have > 0 ? ClogCell.tone(src, 0f, 1f, 0.9f) : ClogCell.tone(src, 0.55f, 1f, 0.62f);
	}

	BoardModels.BoardTile tile()
	{
		return tile;
	}

	/** Whether the tile grows under the pointer; the site holds empty and hidden ones still. */
	boolean zooms()
	{
		return !tile.empty && !locked;
	}

	/** Names the item under the pointer: a slot is only a picture. */
	@Override
	public String getToolTipText(MouseEvent e)
	{
		for (Map.Entry<TileFace.Slot, Rectangle2D> at : slotBounds.entrySet())
		{
			if (at.getValue().contains(e.getPoint()))
			{
				return "<html>" + Text.escape(at.getKey().tooltip()) + "</html>";
			}
		}
		return super.getToolTipText(e);
	}

	/**
	 * The top-right figure. Everywhere but a Showdown board a tile is worth one flat
	 * value, shown from the start whether or not it is finished. On a Showdown board it
	 * is what the tiers reached have paid, as the server reports it ({@code earned}), or
	 * blank from a server too old to say. A tile without tags reaches no tier there, so
	 * it shows 0, as on game.html.
	 */
	private static Integer earnedFigure(BoardModels.BoardTile tile, BoardModels.Board board)
	{
		if (!board.isShowdown())
		{
			return tile.points;
		}
		return tile.hasTierProgress() ? tile.earned : Integer.valueOf(0);
	}

	/** The figure in the top-right box, null for a blank box; for tests. */
	Integer earned()
	{
		return earned;
	}

	@Override
	protected void paintComponent(Graphics graphics)
	{
		final Graphics2D g = (Graphics2D) graphics.create();
		try
		{
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			// Text here is sized as a share of the tile, so letters rarely fall on whole
			// pixels; rounding each one to them spaced small names unevenly.
			g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
			if (tile.empty)
			{
				g.setComposite(AlphaComposite.SrcOver.derive(NO_DATA_OPACITY));
			}

			final int w = getWidth();
			final int h = getHeight();

			// The tile's own background. A finished one is the completed colour washed
			// diagonally over the page, 35% down to 12%, rather than a solid fill.
			g.setPaint(complete
				? diagonal(0, 0, w, h, Brand.BORDER_COMPLETED, 0.35f, 0.12f)
				: Brand.BG_TILE);
			g.fill(new RoundRectangle2D.Float(0, 0, w, h, ARC, ARC));

			// Contents are clipped to the rounded inside of the border, as the site's
			// overflow: hidden does.
			final Shape before = g.getClip();
			g.clip(new RoundRectangle2D.Float(1, 1, w - 2, h - 2, ARC - 2, ARC - 2));
			if (locked)
			{
				paintLocked(g, w, h);
			}
			else
			{
				paintTile(g, w, h);
			}
			paintRegion(g, w, h);
			g.setClip(before);

			g.setColor(complete ? Brand.BORDER_COMPLETED : Brand.BORDER);
			g.setStroke(new BasicStroke(1f));
			g.draw(new RoundRectangle2D.Float(0.5f, 0.5f, w - 1, h - 1, ARC, ARC));
		}
		finally
		{
			g.dispose();
		}
	}

	// ── The frame (.uim-tile) ───────────────────────────────────────────────

	private void paintTile(Graphics2D g, int w, int h)
	{
		final int x0 = 1;
		final int y0 = 1;
		final int iw = w - 2;
		final int ih = h - 2;
		final double cq = iw / 100.0;

		// The right-hand column is 16cqw wide, and the name bar is as tall as the
		// square box at its top, so the two read as one row.
		final int col = (int) Math.round(16 * cq);
		final int leftW = iw - col;
		final int rx = x0 + leftW;
		final int rowH = col;

		final Color rule = complete ? Brand.alpha(Brand.BORDER_COMPLETED, 0.5f) : Brand.BORDER;

		// ── top row: the name, and what the tile is worth ──
		g.setColor(complete ? SHADE_DONE : SHADE);
		g.fillRect(x0, y0, iw, rowH);
		g.setColor(rule);
		g.fillRect(x0, y0 + rowH - 1, iw, 1);
		paintName(g, x0, y0, leftW, rowH - 1, cq);

		if (!tile.empty && earned != null)
		{
			final Font ptsFont = bold(6.5 * cq);
			drawCentered(g, String.valueOf(earned), ptsFont, complete ? Brand.COMPLETED : Brand.ACCENT,
				rx, y0, col, rowH - 1);
		}

		// ── the body, under the name ──
		if (!tile.empty)
		{
			paintBody(g, x0, y0 + rowH, leftW, ih - rowH, cq);
		}

		// ── down the right: the status box, then the bar ──
		final int ty = y0 + rowH;
		final int colH = ih - rowH;

		if (complete)
		{
			// Near-solid, so a finished tile's column reads as the brightest on the board.
			g.setPaint(new GradientPaint(0, ty, Brand.alpha(Brand.BORDER_COMPLETED, 0.96f),
				0, ty + colH, Brand.alpha(Brand.BORDER_COMPLETED, 0.78f)));
			g.fillRect(rx, ty, col, colH);
		}

		// The status box: a square, tinted by how far along the tile is.
		if (complete)
		{
			g.setColor(Brand.BORDER_COMPLETED);
			g.fillRect(rx, ty, col, 2);
			g.fillRect(rx, ty, 2, col);
		}
		else
		{
			g.setPaint(tile.empty ? new Color(255, 255, 255, 15) : tint(rx, ty, col, col, statusShare()));
			g.fillRect(rx, ty, col, col);
			g.setColor(Brand.BORDER);
			g.fillRect(rx, ty, 1, col);
		}
		if (!tile.empty)
		{
			paintStatus(g, rx, ty, col, cq);
		}

		// The bar: fills from the bottom.
		final int wy = ty + col;
		final int wh = colH - col;
		if (wh <= 0)
		{
			return;
		}
		final int inX = rx + 1;
		final int inY = complete ? wy : wy + 1;
		final int inW = col - 1;
		final int inH = complete ? wh : wh - 1;
		if (complete)
		{
			g.setColor(Brand.alpha(Brand.BORDER_COMPLETED, 0.5f));
			g.fillRect(rx, wy, 1, wh);
		}
		else
		{
			g.setColor(Brand.BG_TILE);
			g.fillRect(rx, wy, col, wh);
			g.setColor(Brand.BORDER);
			g.fillRect(rx, wy, col, 1);
			g.fillRect(rx, wy, 1, wh);
		}
		if (tile.empty)
		{
			return;
		}

		final double pct = barPercent();
		if (!complete && pct > 0)
		{
			// Matched to the status box on a showdown tile; full strength on the others,
			// where the box's own tint already says how far along it is.
			final int fh = (int) Math.round(inH * pct / 100.0);
			g.setPaint(tint(inX, inY + inH - fh, inW, fh, showdownLayout ? statusShare() : 1));
			g.fillRect(inX, inY + inH - fh, inW, fh);
		}
		if (showdownLayout)
		{
			paintBarLabels(g, inX, inY, inW, inH, pct, cq);
		}
	}

	/** The name, on a second line when it needs one rather than losing its end. */
	private void paintName(Graphics2D g, int x, int y, int w, int h, double cq)
	{
		if (tile.empty)
		{
			final Font font = bold(6 * cq);
			final java.awt.Composite c = g.getComposite();
			g.setComposite(AlphaComposite.SrcOver.derive(NO_DATA_OPACITY * 0.35f));
			drawCentered(g, dash(font), font, Brand.TEXT_MAIN, x, y, w, h);
			g.setComposite(c);
			return;
		}
		final String name = tile.displayTitle();
		final double size = (name.length() > 20 ? 5.4 : 6) * cq;
		final Font font = bold(size);
		final int pad = (int) Math.round(w * 0.04);
		final List<String> lines = nameLines(name, font, g.getFontRenderContext(), w - pad * 2);
		final double lineH = size * 1.12;
		double ly = y + (h - lines.size() * lineH) / 2;
		for (String line : lines)
		{
			drawCentered(g, line, font, complete ? Brand.COMPLETED : Brand.TEXT_MAIN, x + pad, ly, w - pad * 2, lineH);
			ly += lineH;
		}
	}

	/**
	 * A name on one line if it fits, else on two as even as they can be, which is CSS's
	 * {@code text-wrap: balance}. What still does not fit ends in an ellipsis.
	 */
	static List<String> nameLines(String name, Font font, FontRenderContext frc, double max)
	{
		final List<String> lines = new ArrayList<>();
		final String[] words = name.trim().split("\\s+");
		if (width(name, font, frc) <= max || words.length == 1)
		{
			lines.add(ellipsize(name, font, frc, max));
			return lines;
		}
		int split = 1;
		double best = Double.POSITIVE_INFINITY;
		for (int i = 1; i < words.length; i++)
		{
			final double a = width(joined(words, 0, i), font, frc);
			final double b = width(joined(words, i, words.length), font, frc);
			// A first line that does not fit is worse than any second line that does not.
			final double wide = Math.max(a, b) + (a > max ? 1e6 : 0);
			if (wide < best)
			{
				best = wide;
				split = i;
			}
		}
		lines.add(ellipsize(joined(words, 0, split), font, frc, max));
		lines.add(ellipsize(joined(words, split, words.length), font, frc, max));
		return lines;
	}

	private static String joined(String[] words, int from, int to)
	{
		return String.join(" ", java.util.Arrays.copyOfRange(words, from, to));
	}

	// ── The status box ──────────────────────────────────────────────────────

	/**
	 * What the status box says: "2/3" on an item tile, a percentage on an XP tile, "T3"
	 * on a Showdown tile. A finished item or XP tile, and a reached Hybrid tile, get a
	 * tick instead, which is null here. A dash is nothing yet.
	 */
	String statusText()
	{
		if (showdownLayout)
		{
			final int tiers = tiersReached();
			if (tiers > 0 && !board.isShowdown())
			{
				return null;
			}
			return tiers > 0 ? "T" + tiers : dash(bold(12));
		}
		if (complete)
		{
			return null;
		}
		if (tile.xp != null)
		{
			final double pct = barPercent();
			return pct > 0 && pct < 1 ? "<1%" : (int) Math.floor(pct) + "%";
		}
		final int need = Math.max(1, tile.hasCounts() ? tile.required : tile.neededCount());
		final int have = tile.hasCounts() ? tile.collected : tile.approvedCount();
		return Math.min(have, need) + "/" + need;
	}

	private void paintStatus(Graphics2D g, int x, int y, int side, double cq)
	{
		final Color ink = complete ? Brand.BG_COMPLETED : Brand.TEXT_BRIGHT;
		final String text = statusText();
		if (text == null)
		{
			drawTick(g, x + side / 2.0, y + side / 2.0, (showdownLayout ? 6.5 : 5.6) * cq, ink);
			return;
		}
		// "10/12" is set smaller than "2/3" so it stays inside the box.
		final double size = showdownLayout ? 6.5 : text.length() > 4 ? 4.4 : 5.6;
		drawCentered(g, text, bold(size * cq), ink, x, y, side, side);
	}

	/** How strongly the status box is tinted, 0..1: tiers up the ladder, or progress. */
	private double statusShare()
	{
		if (!showdownLayout)
		{
			return barPercent() / 100;
		}
		// A one-rung ladder (Hybrid) is always at full strength, as it is on the site.
		final int rungs = rungs();
		return rungs <= 1 ? 1 : Math.min(1, tiersReached() / (double) rungs);
	}

	/** Tiers reached: the server's tier on a Showdown board, 1 or 0 on a Hybrid one. */
	private int tiersReached()
	{
		if (board.isShowdown())
		{
			return tile.hasTierProgress() && tile.tier != null ? tile.tier : 0;
		}
		return tile.done ? 1 : 0;
	}

	/** Rungs on the ladder: the event's on a Showdown board, a single one on Hybrid. */
	private int rungs()
	{
		if (board.isShowdown())
		{
			return tile.maxTier != null && tile.maxTier > 0 ? tile.maxTier : Math.max(1, board.numTiers);
		}
		return 1;
	}

	/**
	 * The site's accent tint ({@code _tierBg}, {@code fillBg}): laid diagonally at a
	 * strength that grows with the share, faint at nothing and strong when nearly there.
	 */
	private static GradientPaint tint(double x, double y, double w, double h, double share)
	{
		final double pct = Math.max(0, Math.min(1, share));
		return diagonal(x, y, w, h, Brand.ACCENT, (float) (0.08 + pct * 0.62), (float) (0.02 + pct * 0.38));
	}

	// ── The bar ─────────────────────────────────────────────────────────────

	/**
	 * How full the bar is, 0..100. On a showdown tile, how far through the current tier
	 * (game.html's barPct): full at the top tier, otherwise the score above the last tier
	 * reached over one tier's cost. Elsewhere the items in, or the XP, against the goal.
	 */
	double barPercent()
	{
		if (complete)
		{
			return 100;
		}
		if (!showdownLayout)
		{
			return tile.empty ? 0 : tile.xp != null ? tile.xp.percent() : tile.itemsPercent();
		}
		if (!tile.hasTierProgress())
		{
			return 0;
		}
		final double base = tiersReached() * (double) tile.tierThreshold;
		return Math.max(0, Math.min(100, (tile.score - base) / tile.tierThreshold * 100.0));
	}

	/** "285K / 1M": the score within this tier against one tier's cost. Null without one. */
	String scoreText()
	{
		if (!tile.hasTierProgress())
		{
			return null;
		}
		final double within = Math.max(0, tile.score - tiersReached() * (double) tile.tierThreshold);
		return shortNumber(within) + " / " + shortNumber(tile.tierThreshold);
	}

	/**
	 * Two labels standing on end in a showdown tile's bar, side by side: how far through
	 * this tier, and the score behind it. One colour throughout, whatever the fill has
	 * reached.
	 */
	private void paintBarLabels(Graphics2D g, int x, int y, int w, int h, double pct, double cq)
	{
		final Shape before = g.getClip();
		g.clipRect(x, y, w, h);
		final Color ink = complete ? Brand.BG_COMPLETED : Brand.TEXT_BRIGHT;
		final Font barFont = bold(4.5 * cq);
		final String pctText = String.format(Locale.ROOT, "%.1f%%", pct);
		final String scoreText = scoreText();
		final double colW = 5 * cq;
		final double colGap = 0.5 * cq;
		final int n = scoreText == null ? 1 : 2;
		final double startX = x + (w - (n * colW + (n - 1) * colGap)) / 2.0;
		final double midY = y + h / 2.0;
		drawStanding(g, pctText, barFont, ink, startX + colW / 2.0, midY);
		if (scoreText != null)
		{
			drawStanding(g, scoreText, barFont, ink, startX + colW + colGap + colW / 2.0, midY);
		}
		g.setClip(before);
	}

	// ── The body ────────────────────────────────────────────────────────────

	private void paintBody(Graphics2D g, int x, int y, int w, int h, double cq)
	{
		if (tile.xp != null && !showdownLayout)
		{
			// 4cqw under the two lines, and 0.6cqw between them.
			final double textH = (9.5 * 1.1 + 0.6 + 5 * 1.1 + 4) * cq;
			paintArt(g, x, y, w, h - textH, cq);
			paintXp(g, x, y + h - textH, w, cq);
			return;
		}
		if (face == null || (hasArt && !showsSlots()))
		{
			paintArt(g, x, y, w, h, cq);
			return;
		}

		final double sidePad = (w / cq - TileFace.FLOW_WIDTH) / 2 * cq;
		if (face.slots().isEmpty())
		{
			drawCentered(g, "No items listed", plain(5 * cq), Brand.TEXT_DIM, x, y, w, h);
			return;
		}
		final TileFace.Layout layout = face.layout(hasArt, orWidth(g, cq));
		if (hasArt)
		{
			// 3cqw of padding under the strip; the picture gets what is left above it.
			final double stripH = (layout.height + 3) * cq;
			paintArt(g, x, y, w, h - stripH, cq);
			paintSlots(g, layout, x + sidePad, y + h - stripH, cq);
		}
		else
		{
			paintSlots(g, layout, x + sidePad, y + (h - layout.height * cq) / 2, cq);
		}
	}

	private void paintArt(Graphics2D g, double x, double y, double w, double h, double cq)
	{
		if (image != null)
		{
			final double pad = w * 0.04;
			drawArt(g, image, x + pad, y + pad, w - pad * 2, Math.max(1, h - pad * 2), 38 * cq);
		}
	}

	/** The team's total, with "of 25M Fishing XP" under it. */
	private void paintXp(Graphics2D g, double x, double y, double w, double cq)
	{
		final double have = complete ? tile.xp.required : tile.xp.collected;
		final String total = have >= 1e7 ? TileFace.shortNumber(have) : Text.thousands((long) Math.floor(have));
		final String skill = tile.xp.skill == null || tile.xp.skill.isEmpty() ? ""
			: " " + Character.toUpperCase(tile.xp.skill.charAt(0)) + tile.xp.skill.substring(1);
		final double bigH = 9.5 * 1.1 * cq;
		drawCentered(g, total, bold(9.5 * cq), complete ? Brand.COMPLETED : Brand.TEXT_BRIGHT, x, y, w, bigH);
		drawCentered(g, "of " + TileFace.shortNumber(Math.max(1, tile.xp.required)) + skill + " XP", plain(5 * cq),
			Brand.alpha(complete ? Brand.COMPLETED : Brand.TEXT_MAIN, 0.8f), x, y + bigH + 0.6 * cq, w, 5 * 1.1 * cq);
	}

	// ── Item slots (.tf-slots) ──────────────────────────────────────────────

	private static double orWidth(Graphics2D g, double cq)
	{
		return width("OR", bold(4.2 * cq), g.getFontRenderContext()) / cq;
	}

	private void paintSlots(Graphics2D g, TileFace.Layout layout, double x, double y, double cq)
	{
		for (TileFace.PlacedTray t : layout.trays)
		{
			final RoundRectangle2D box = new RoundRectangle2D.Double(
				x + t.x * cq, y + t.y * cq, t.w * cq, t.h * cq, ARC_SM + 4, ARC_SM + 4);
			g.setColor(TRAY);
			g.fill(box);
			g.setColor(t.set.done() ? Brand.BORDER_COMPLETED : Brand.BORDER);
			g.setStroke(new BasicStroke(1f));
			g.draw(inset(box));
		}
		for (double[] or : layout.ors)
		{
			drawCentered(g, "OR", bold(4.2 * cq), Brand.TEXT_DIM, x + or[0] * cq - 50, y + or[1] * cq - 50, 100, 100);
		}
		slotBounds.clear();
		for (TileFace.PlacedSlot s : layout.slots)
		{
			paintSlot(g, s.slot, layout.slot, x + s.x * cq, y + s.y * cq, layout.slot * cq, cq);
		}
	}

	private void paintSlot(Graphics2D g, TileFace.Slot slot, double sizeCq, double x, double y, double side, double cq)
	{
		final RoundRectangle2D box = new RoundRectangle2D.Double(x, y, side, side, ARC_SM, ARC_SM);
		slotBounds.put(slot, box.getBounds2D());

		g.setPaint(slot.done()
			? diagonal(x, y, side, side, Brand.BORDER_COMPLETED, 0.42f, 0.14f)
			: Brand.BG_WELL);
		g.fill(box);

		final BufferedImage icon = icons.get(slot);
		if (icon != null)
		{
			drawContained(g, icon, x + side * 0.1, y + side * 0.1, side * 0.8, side * 0.8);
		}
		else if (sizeCq >= ROOMY_SLOT)
		{
			paintSlotName(g, slot, x, y, side, cq);
		}
		else
		{
			drawCentered(g, slot.initials(), bold(side * 0.34), slot.done() ? Brand.COMPLETED : Brand.TEXT_DIM,
				x, y, side, side);
		}

		if (!slot.done() && slot.pending > 0)
		{
			g.setColor(Brand.ACCENT);
			g.setStroke(new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, new float[]{3f, 3f}, 0f));
		}
		else
		{
			g.setColor(slot.done() ? Brand.BORDER_COMPLETED : Brand.BORDER);
			g.setStroke(new BasicStroke(1f));
		}
		g.draw(inset(box));

		if (slot.need > 1)
		{
			paintCount(g, slot.have + "/" + slot.need, x, y, side, cq);
		}
	}

	/** An item with no icon, where there is room to read it: up to four short lines. */
	private static void paintSlotName(Graphics2D g, TileFace.Slot slot, double x, double y, double side, double cq)
	{
		final Font font = plain(4.2 * cq);
		final FontMetrics fm = g.getFontMetrics(font);
		final double pad = 0.8 * cq;
		final List<String> lines = wrap(slot.label, fm, side - pad * 2);
		final int shown = Math.min(4, lines.size());
		final double lineH = 4.2 * cq * 1.12;
		double ly = y + (side - shown * lineH) / 2;
		for (int i = 0; i < shown; i++)
		{
			final String line = i == 3 && lines.size() > 4 ? lines.get(i) + "..." : lines.get(i);
			drawCentered(g, ellipsize(line, font, g.getFontRenderContext(), side - pad * 2), font,
				slot.done() ? Brand.COMPLETED : Brand.TEXT_MAIN, x + pad, ly, side - pad * 2, lineH);
			ly += lineH;
		}
	}

	/**
	 * "2/5" in a slot's bottom right corner.
	 *
	 * The site's size where that can be read. On a small tile it comes to five or six
	 * pixels, so there it takes as much of the slot as it needs instead. It sits on a
	 * dark plate rather than the site's soft shadow, which at these sizes is thicker
	 * than the figures and fills them in.
	 */
	private static void paintCount(Graphics2D g, String text, double x, double y, double side, double cq)
	{
		final Font font = bold(countSize(side, cq, width(text, bold(100), g.getFontRenderContext()) / 100));
		final double cap = capHeight(g, font);
		final double pad = Math.max(1.5, cap * 0.25);
		final double w = width(text, font, g.getFontRenderContext()) + pad * 2;
		final double h = cap + pad * 2;
		// Inside the slot's one pixel border.
		final double left = x + side - 1 - w;
		final double top = y + side - 1 - h;
		g.setColor(new Color(0, 0, 0, 205));
		g.fill(new RoundRectangle2D.Double(left, top, w, h, ARC_SM, ARC_SM));
		drawCentered(g, text, font, Brand.TEXT_BRIGHT, left, top, w, h);
	}

	/**
	 * The count's font size in pixels.
	 *
	 * @param emWidth how wide the text is, as a multiple of its font size
	 */
	static double countSize(double side, double cq, double emWidth)
	{
		final double site = Math.max(3.8 * cq, side * 0.24);
		// The padding above, at its narrowest, and the slot's border.
		final double fits = (side - 5) / emWidth;
		return Math.max(site, Math.min(COUNT_MIN_PX, fits));
	}

	/** The same box with a one pixel line's centre on its edge, as an inset shadow sits. */
	private static RoundRectangle2D inset(RoundRectangle2D b)
	{
		return new RoundRectangle2D.Double(b.getX() + 0.5, b.getY() + 0.5, b.getWidth() - 1, b.getHeight() - 1,
			b.getArcWidth(), b.getArcHeight());
	}

	// ── Hidden tiles ────────────────────────────────────────────────────────

	/** game.html's .tile-locked: a padlock over "HIDDEN", and nothing else. The lock is the plugin's own. */
	private void paintLocked(Graphics2D g, int w, int h)
	{
		final double pad = w * 0.05;
		final double cw = w - 2 - pad * 2;
		final double cq = cw / 100.0;
		final int lock = 2 * (int) Math.round(Math.max(19.2, Math.min(32, 4 * cq)) * 0.42);
		final int icon = Brand.lockHeight(lock);
		final double labelPx = Math.max(8.8, Math.min(12, 2.5 * cq));
		final Font font = plain(labelPx);
		final double labelH = labelPx * 1.2;
		final double total = icon + 6 + labelH;
		final int top = (int) Math.round((h - total) / 2);

		Brand.lock(g, (w - lock) / 2, top, lock);

		// Uppercase with a little tracking, drawn a letter at a time.
		final String label = "HIDDEN";
		final FontMetrics fm = g.getFontMetrics(font);
		final double track = labelPx * 0.08;
		double lw = 0;
		for (char c : label.toCharArray())
		{
			lw += fm.charWidth(c) + track;
		}
		lw -= track;
		double lx = (w - lw) / 2.0;
		for (char c : label.toCharArray())
		{
			drawLine(g, String.valueOf(c), font, Brand.TEXT_DIM, lx, top + icon + 6, labelH);
			lx += fm.charWidth(c) + track;
		}
	}

	private String lockedTooltip()
	{
		final StringBuilder tip = new StringBuilder("<html>Hidden until the organiser releases the board");
		final String when = Text.untilRelease(board.tilesReleaseAt, java.time.Instant.now());
		if (when != null)
		{
			tip.append("<br>Revealed in ").append(when);
		}
		return tip.append("</html>").toString();
	}

	// ── Regions ─────────────────────────────────────────────────────────────

	/**
	 * The region's outline, 3px inside the border on each side where the next square
	 * is in another region (or off the board), as game.html's .region-outline. Drawn
	 * on the tile rather than in the gutter, which is where the site puts it.
	 */
	private void paintRegion(Graphics2D g, int w, int h)
	{
		if (!board.hasRegions())
		{
			return;
		}
		final int idx = board.regionIndex(tile.region);
		if (idx < 0)
		{
			return;
		}
		final int cols = Math.max(1, board.cols);
		final int rows = Math.max(1, board.rows);
		final int row = (tile.pos - 1) / cols;
		final int col = (tile.pos - 1) % cols;
		final int edge = 3;

		g.setColor(Brand.regionColor(idx));
		if (!sameRegion(row - 1, col, rows, cols))
		{
			g.fillRect(1, 1, w - 2, edge);
		}
		if (!sameRegion(row + 1, col, rows, cols))
		{
			g.fillRect(1, h - 1 - edge, w - 2, edge);
		}
		if (!sameRegion(row, col - 1, rows, cols))
		{
			g.fillRect(1, 1, edge, h - 2);
		}
		if (!sameRegion(row, col + 1, rows, cols))
		{
			g.fillRect(w - 1 - edge, 1, edge, h - 2);
		}
	}

	private boolean sameRegion(int row, int col, int rows, int cols)
	{
		if (row < 0 || row >= rows || col < 0 || col >= cols)
		{
			return false;
		}
		return tile.region != null && !tile.region.isEmpty()
			&& tile.region.equals(board.regionAt(row * cols + col + 1));
	}

	// ── Drawing helpers ─────────────────────────────────────────────────────

	private static Font bold(double px)
	{
		return Brand.site(true, px);
	}

	private static Font plain(double px)
	{
		return Brand.site(false, px);
	}

	/**
	 * CSS's {@code linear-gradient(135deg, a, b)} over a box: top-left to
	 * bottom-right, with the corners exactly at the two ends whatever its shape.
	 */
	private static GradientPaint diagonal(double x, double y, double w, double h, Color c, float from, float to)
	{
		final double cx = x + w / 2.0;
		final double cy = y + h / 2.0;
		final double half = (w + h) / 4.0;
		return new GradientPaint((float) (cx - half), (float) (cy - half), Brand.alpha(c, from),
			(float) (cx + half), (float) (cy + half), Brand.alpha(c, to));
	}

	/** Text centred in a box, by its capitals so a row of labels shares a baseline. */
	private static void drawCentered(Graphics2D g, String text, Font font, Color colour,
									 double x, double y, double w, double h)
	{
		final double cap = capHeight(g, font);
		g.setFont(font);
		g.setColor(colour);
		g.drawString(text, (float) (x + (w - width(text, font, g.getFontRenderContext())) / 2.0), (float) (y + (h + cap) / 2.0));
	}

	/** Text starting at x, centred down a line of the given height. */
	private static void drawLine(Graphics2D g, String text, Font font, Color colour, double x, double y, double h)
	{
		final double cap = capHeight(g, font);
		g.setFont(font);
		g.setColor(colour);
		g.drawString(text, (float) x, (float) (y + (h + cap) / 2.0));
	}

	/** Text turned to read bottom to top, centred on a point. */
	private static void drawStanding(Graphics2D g, String text, Font font, Color colour, double cx, double cy)
	{
		final Graphics2D r = (Graphics2D) g.create();
		try
		{
			r.translate(cx, cy);
			r.rotate(-Math.PI / 2);
			drawCentered(r, text, font, colour, -1000, -50, 2000, 100);
		}
		finally
		{
			r.dispose();
		}
	}

	private static double width(String text, Font font, FontRenderContext frc)
	{
		return font.getStringBounds(text, frc).getWidth();
	}

	private static double capHeight(Graphics2D g, Font font)
	{
		return font.createGlyphVector(g.getFontRenderContext(), "H").getVisualBounds().getHeight();
	}

	/**
	 * The site's check mark: a short and a long stroke at 45 degrees, an em across,
	 * centred on a point. Drawn rather than typed, as the site draws its own from two
	 * borders, so it looks the same whatever font the system substitutes.
	 */
	private static void drawTick(Graphics2D g, double cx, double cy, double em, Color colour)
	{
		final Path2D tick = new Path2D.Double();
		tick.moveTo(cx - 0.32 * em, cy + 0.04 * em);
		tick.lineTo(cx - 0.11 * em, cy + 0.25 * em);
		tick.lineTo(cx + 0.32 * em, cy - 0.18 * em);
		final Graphics2D t = (Graphics2D) g.create();
		try
		{
			t.setColor(colour);
			t.setStroke(new BasicStroke((float) Math.max(1.2, em * 0.17), BasicStroke.CAP_SQUARE, BasicStroke.JOIN_MITER));
			t.draw(tick);
		}
		finally
		{
			t.dispose();
		}
	}

	/** An em dash where the font has one, else a hyphen. */
	private static String dash(Font font)
	{
		return font.canDisplay('—') ? "—" : "-";
	}

	/** Cut to fit, ending in an ellipsis, as text-overflow: ellipsis does. */
	private static String ellipsize(String text, Font font, FontRenderContext frc, double max)
	{
		if (text == null)
		{
			return "";
		}
		if (width(text, font, frc) <= max)
		{
			return text;
		}
		final String dots = font.canDisplay('…') ? "…" : "...";
		int end = text.length();
		while (end > 0 && width(text.substring(0, end).trim() + dots, font, frc) > max)
		{
			end--;
		}
		return end == 0 ? dots : text.substring(0, end).trim() + dots;
	}

	/** Words broken onto as many lines as they need; a word too long for a line is cut. */
	private static List<String> wrap(String text, FontMetrics fm, double max)
	{
		final List<String> lines = new ArrayList<>();
		final String[] words = (text == null ? "" : text.trim()).split("\\s+");
		StringBuilder line = new StringBuilder();
		for (String word : words)
		{
			final String candidate = line.length() == 0 ? word : line + " " + word;
			if (line.length() > 0 && fm.stringWidth(candidate) > max)
			{
				lines.add(line.toString());
				line = new StringBuilder(word);
			}
			else
			{
				line = new StringBuilder(candidate);
			}
		}
		lines.add(line.toString());
		return lines;
	}

	/**
	 * A tile's art: contained in the space, but never shown smaller than {@code min}
	 * across, which is how the site keeps a 32px inventory sprite from being a speck
	 * in the middle of the tile. Art already at the cache's full size is assumed to
	 * be a large render and simply fills the space.
	 */
	private static void drawArt(Graphics2D g, BufferedImage img, double x, double y, double w, double h, double min)
	{
		final int natural = Math.max(img.getWidth(), img.getHeight());
		final double box = natural >= TileImageCache.MAX_DIM
			? Math.min(w, h) * 10
			: Math.max(natural, min);
		final double scale = Math.min(Math.min(w, box) / img.getWidth(), Math.min(h, box) / img.getHeight());
		drawScaled(g, img, x, y, w, h, scale);
	}

	/** Scaled to fit the box either way, as object-fit: contain does. */
	private static void drawContained(Graphics2D g, BufferedImage img, double x, double y, double w, double h)
	{
		drawScaled(g, img, x, y, w, h, Math.min(w / img.getWidth(), h / img.getHeight()));
	}

	private static void drawScaled(Graphics2D g, BufferedImage img, double x, double y, double w, double h, double scale)
	{
		final int dw = Math.max(1, (int) Math.round(img.getWidth() * scale));
		final int dh = Math.max(1, (int) Math.round(img.getHeight() * scale));
		g.drawImage(img, (int) Math.round(x + (w - dw) / 2.0), (int) Math.round(y + (h - dh) / 2.0), dw, dh, null);
	}

	/**
	 * game.html's {@code _fmtN}: "1.5M", "285K", or the number itself under a
	 * thousand, to three decimals at most.
	 */
	static String shortNumber(double n)
	{
		if (n >= 1e6)
		{
			return String.format(Locale.ROOT, "%.1f", n / 1e6).replaceAll("\\.?0+$", "") + "M";
		}
		if (n >= 1e3)
		{
			return Math.round(n / 1e3) + "K";
		}
		final DecimalFormat f = new DecimalFormat("#,##0.###", DecimalFormatSymbols.getInstance(Locale.ROOT));
		f.setRoundingMode(RoundingMode.HALF_UP);
		return f.format(n);
	}
}
