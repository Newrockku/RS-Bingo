package com.rsbingo;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.JPanel;

/**
 * One collection-log item: a small tile with the item's picture, in one of the
 * three states the site draws.
 *
 * <ul>
 *   <li>not obtained — the picture greyed and darkened, as the in-game log shows an
 *       item you have not had yet</li>
 *   <li>awaiting review — a dashed accent border and a "?", because someone has
 *       already sent proof and a second copy would only be rejected</li>
 *   <li>obtained — full colour on the completed wash, with the completed border</li>
 * </ul>
 *
 * The website arranges these around the board, but at 225px that frame leaves each
 * item about 7px across; the site itself switches to a list under the board well
 * before that, and this is that list's cell.
 */
class ClogCell extends JPanel
{
	/** Six to a row keeps a cell near 30px, about an inventory sprite's own size. */
	static final int COLS = 6;
	static final int GAP = 3;

	private static final int RADIUS = 4;

	private final BoardModels.ClogItem item;
	private final boolean current;
	private boolean hover;
	/** Lettering in the site's type and proportions; see {@link #useSiteType()}. */
	private boolean siteType;

	/** Toned for the item's state once it arrives; until then the initials show. */
	private BufferedImage image;

	/**
	 * @param current outlined as the item being looked at, in the detail view's set
	 */
	ClogCell(BoardModels.ClogItem item, BoardModels.ClogGroup group, TileImageCache images,
			 RsBingoConfig config, String siteUrl, boolean current, Consumer<BoardModels.ClogItem> onClick)
	{
		this.item = item;
		this.current = current;

		setOpaque(false);
		setPreferredSize(new Dimension(30, 30));
		setToolTipText(tooltip(item, group));
		setCursor(new Cursor(Cursor.HAND_CURSOR));

		// "Show tile images" is the player saying not to fetch pictures, and that
		// applies to log items as much as to tiles. The initials stand in.
		final String url = config.showTileImages() ? TileImageCache.resolve(siteUrl, item.img) : null;
		if (url != null)
		{
			images.get(url, TileImageCache.ICON_DIM, img ->
			{
				this.image = toned(img, item);
				repaint();
			});
		}

		addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				onClick.accept(item);
			}

			@Override
			public void mouseEntered(MouseEvent e)
			{
				hover = true;
				repaint();
			}

			@Override
			public void mouseExited(MouseEvent e)
			{
				hover = false;
				repaint();
			}
		});
	}

	BoardModels.ClogItem item()
	{
		return item;
	}

	/**
	 * Letters an item with no picture, and marks one awaiting review, as game.html
	 * does in its frame: the site's sans-serif at its proportions, rather than the
	 * RuneScape font the side panel uses. For the pop-out, which is drawn to match
	 * the website.
	 */
	void useSiteType()
	{
		siteType = true;
	}

	@Override
	protected void paintComponent(Graphics graphics)
	{
		super.paintComponent(graphics);

		final Graphics2D g = (Graphics2D) graphics.create();
		try
		{
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

			final int w = getWidth();
			final int h = getHeight();

			// Colours come from Brand at paint time, so a theme change applies here
			// without the cell having to be rebuilt.
			g.setColor(Brand.BG_WELL);
			g.fillRoundRect(0, 0, w - 1, h - 1, RADIUS, RADIUS);

			if (item.obtained())
			{
				// The site's .is-obtained wash: the completed colour, 45% to 15% alpha
				// across the diagonal, under the picture.
				final Color c = Brand.COMPLETED;
				g.setPaint(new java.awt.GradientPaint(
					0, 0, new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.round(255 * 0.45f)),
					w, h, new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.round(255 * 0.15f))));
				g.fillRoundRect(0, 0, w - 1, h - 1, RADIUS, RADIUS);
			}

			if (image != null)
			{
				drawPicture(g, w, h);
			}
			else
			{
				drawInitials(g, w, h);
			}

			drawBorder(g, w, h);

			if (item.pending())
			{
				if (siteType)
				{
					drawSiteQuery(g, w, h);
				}
				else
				{
					drawQuery(g, w, h);
				}
			}
		}
		finally
		{
			g.dispose();
		}
	}

	/** Contained in 76% of the cell, as the site sizes it, so neighbours never touch. */
	private void drawPicture(Graphics2D g, int w, int h)
	{
		final double box = Math.min(w, h) * 0.76;
		final double scale = Math.min(box / image.getWidth(), box / image.getHeight());
		final int dw = Math.max(1, (int) Math.round(image.getWidth() * scale));
		final int dh = Math.max(1, (int) Math.round(image.getHeight() * scale));

		// Inventory sprites are pixel art a little smaller than the cell; smoothing
		// them up only blurs the edges. Large renders still want filtering going down.
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, scale > 1
			? RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR
			: RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		g.drawImage(image, (w - dw) / 2, (h - dh) / 2, dw, dh, null);
	}

	/**
	 * The "?" in the top corner. Placed by the glyph's own bounds: the RuneScape
	 * fonts' ascent includes room above the glyph, and a baseline set from it put the
	 * mark's top outside the cell.
	 */
	private static void drawQuery(Graphics2D g, int w, int h)
	{
		g.setFont(Brand.bold(Math.max(10f, h * 0.4f)));
		final java.awt.geom.Rectangle2D bounds = g.getFont()
			.createGlyphVector(g.getFontRenderContext(), "?").getVisualBounds();
		final int x = (int) Math.round(w - bounds.getMaxX() - 3);
		final int y = (int) Math.round(3 - bounds.getY());

		// Outlined: it sits on the picture, which can be any colour.
		g.setColor(Color.BLACK);
		for (int dx = -1; dx <= 1; dx++)
		{
			for (int dy = -1; dy <= 1; dy++)
			{
				if (dx != 0 || dy != 0)
				{
					g.drawString("?", x + dx, y + dy);
				}
			}
		}
		g.setColor(Brand.ACCENT);
		g.drawString("?", x, y);
	}

	/**
	 * The site's "?": plain accent, about a quarter of the frame cell, tucked into the
	 * top-right corner (3% down, 8% in).
	 */
	private static void drawSiteQuery(Graphics2D g, int w, int h)
	{
		// The frame cell is this item's box plus its 7% inset each side.
		final Font font = Brand.site(true, Math.min(w, h) / 0.86 * 0.24);
		g.setFont(font);
		final java.awt.geom.Rectangle2D bounds = font
			.createGlyphVector(g.getFontRenderContext(), "?").getVisualBounds();
		g.setColor(Brand.ACCENT);
		g.drawString("?", (float) (w - w * 0.08 - bounds.getMaxX()), (float) (h * 0.03 - bounds.getY()));
	}

	private void drawInitials(Graphics2D g, int w, int h)
	{
		final String text = item.initials();
		if (siteType)
		{
			// calc(var(--cell) * 0.3), the cell being this box plus its inset.
			final Font font = Brand.site(true, Math.min(w, h) / 0.86 * 0.3);
			g.setFont(font);
			g.setColor(item.obtained() ? Brand.COMPLETED : Brand.TEXT_DIM);
			final java.awt.geom.Rectangle2D cap = font
				.createGlyphVector(g.getFontRenderContext(), "H").getVisualBounds();
			final int tw = g.getFontMetrics().stringWidth(text);
			g.drawString(text, (w - tw) / 2f, (float) ((h + cap.getHeight()) / 2.0));
			return;
		}
		g.setFont(Brand.bold(Math.max(9f, Math.min(w, h) * 0.34f)));
		// .clog-cell.is-obtained .clog-cell-initials: the completed colour.
		g.setColor(item.obtained() ? Brand.COMPLETED : Brand.TEXT_DIM);
		final int tw = g.getFontMetrics().stringWidth(text);
		final int ascent = g.getFontMetrics().getAscent();
		g.drawString(text, (w - tw) / 2, (h + ascent) / 2 - 2);
	}

	private void drawBorder(Graphics2D g, int w, int h)
	{
		if (current || hover)
		{
			g.setColor(Brand.ACCENT);
			g.setStroke(new BasicStroke(current ? 2f : 1f));
			final int o = current ? 1 : 0;
			g.drawRoundRect(o, o, w - 1 - o * 2, h - 1 - o * 2, RADIUS, RADIUS);
			return;
		}
		if (item.pending())
		{
			g.setColor(Brand.ACCENT);
			g.setStroke(new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER,
				10f, new float[]{3f, 2f}, 0f));
			g.drawRoundRect(0, 0, w - 1, h - 1, RADIUS, RADIUS);
			return;
		}
		g.setColor(item.obtained() ? Brand.COMPLETED : Brand.BORDER);
		g.drawRoundRect(0, 0, w - 1, h - 1, RADIUS, RADIUS);
	}

	/**
	 * The picture as the site filters it for this state: fully greyed at half
	 * brightness and 60% opacity when not obtained, half greyed at 80% when awaiting
	 * review, untouched once obtained. Done once on arrival rather than every paint.
	 */
	static BufferedImage toned(BufferedImage src, BoardModels.ClogItem item)
	{
		if (item.obtained())
		{
			return src;
		}
		return item.pending() ? tone(src, 0.5f, 0.8f, 0.85f) : tone(src, 1f, 0.5f, 0.6f);
	}

	static BufferedImage tone(BufferedImage src, float grey, float brightness, float opacity)
	{
		final int w = src.getWidth();
		final int h = src.getHeight();
		final BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < h; y++)
		{
			for (int x = 0; x < w; x++)
			{
				final int argb = src.getRGB(x, y);
				final int a = (argb >>> 24) & 0xff;
				final int r = (argb >> 16) & 0xff;
				final int gr = (argb >> 8) & 0xff;
				final int b = argb & 0xff;
				final float lum = 0.299f * r + 0.587f * gr + 0.114f * b;
				out.setRGB(x, y,
					(Math.round(a * opacity) << 24)
						| (channel(r, lum, grey, brightness) << 16)
						| (channel(gr, lum, grey, brightness) << 8)
						| channel(b, lum, grey, brightness));
			}
		}
		return out;
	}

	private static int channel(int value, float lum, float grey, float brightness)
	{
		final float mixed = value + (lum - value) * grey;
		return Math.max(0, Math.min(255, Math.round(mixed * brightness)));
	}

	private static String tooltip(BoardModels.ClogItem item, BoardModels.ClogGroup group)
	{
		final StringBuilder tip = new StringBuilder("<html><b>")
			.append(Text.escape(item.displayName())).append("</b>");
		if (group != null && !group.solo && group.name != null && !group.name.isEmpty())
		{
			tip.append("<br>").append(Text.escape(group.name));
		}
		tip.append("<br>").append(Text.escape(item.statusText()));
		tip.append("<br>").append(item.pts).append(item.pts == 1 ? " pt" : " pts");
		return tip.append("</html>").toString();
	}

	/**
	 * A block of cells, {@link #COLS} to a row, kept square at whatever width it is
	 * given — the board grid's trick: GridLayout divides the width it gets, so only
	 * the height has to follow from it.
	 *
	 * With rows left at 0, GridLayout holds the column count fixed however few cells
	 * there are, so a set of two keeps cells the same size as a set of twenty.
	 */
	static JPanel grid(List<ClogCell> cells, int fallbackWidth)
	{
		final int rows = Math.max(1, (cells.size() + COLS - 1) / COLS);
		final JPanel grid = new JPanel(new GridLayout(0, COLS, GAP, GAP))
		{
			@Override
			public Dimension getPreferredSize()
			{
				final int w = getWidth() > 0 ? getWidth() : fallbackWidth;
				return new Dimension(w, heightFor(w));
			}

			@Override
			public Dimension getMaximumSize()
			{
				return new Dimension(Integer.MAX_VALUE, heightFor(getWidth() > 0 ? getWidth() : fallbackWidth));
			}

			private int heightFor(int width)
			{
				final int cell = Math.max(12, (width - (COLS - 1) * GAP) / COLS);
				return rows * cell + (rows - 1) * GAP;
			}
		};
		grid.setOpaque(false);
		grid.setAlignmentX(LEFT_ALIGNMENT);
		for (ClogCell c : cells)
		{
			grid.add(c);
		}
		return grid;
	}
}
