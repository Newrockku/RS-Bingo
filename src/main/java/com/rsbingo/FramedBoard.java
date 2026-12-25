package com.rsbingo;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.Scrollable;
import javax.swing.SwingUtilities;

/**
 * The board at full size with the collection log arranged around it, as game.html
 * draws it: the pop-out window's main area.
 *
 * Everything scales together. {@link ClogFrameLayout} places the log in cells, and the
 * board takes the square the layout leaves for it; with no log, or one too big to
 * frame, the board is alone. One cell's size in pixels comes from the space and the
 * {@link BoardZoom}: whatever lets the whole arrangement fit, or whatever makes it as
 * wide as the space (or a share of that), with {@link BoardScroller} scrolling the rest.
 *
 * Tiles ({@link SiteTile}) and log items ({@link ClogCell}) are all children of this
 * one panel, placed by hand, so that one under the pointer can grow over its
 * neighbours the way the site's do on hover.
 */
class FramedBoard extends JPanel implements Scrollable
{
	/** Clear space around the whole arrangement. */
	static final int MARGIN = 14;
	/** Each log item is inset this share of its cell on every side, as the site's --pad. */
	private static final double CELL_PAD = 0.07;
	/** .grid-container's gap, reached once tiles are the size the site frames them at. */
	private static final int TILE_GAP = 10;
	/** The site's hover zoom: .tile:hover and .clog-cell:hover. */
	private static final double TILE_ZOOM = 1.05;
	private static final double CELL_ZOOM = 1.12;
	/** A group backing's outer corners: --radius-md. */
	private static final int PLATE_RADIUS = 3;
	/** One arrow press or a third of a wheel notch, in pixels. */
	private static final int SCROLL_STEP = 40;

	private final TileImageCache images;
	private final RsBingoConfig config;
	private final String siteUrl;
	private final Consumer<BoardModels.BoardTile> onTile;
	private final Consumer<BoardModels.ClogItem> onItem;

	private BoardModels.Board board;
	private ClogFrameLayout layout;
	private BoardZoom zoom = BoardZoom.WHOLE;
	private Map<BoardModels.ClogGroup, List<ClogFrameLayout.Plate>> platesByGroup = Collections.emptyMap();
	/** In board order. */
	private final List<SiteTile> tiles = new ArrayList<>();
	/** In the same order as {@code layout.cells}, so each knows its place. */
	private final List<ClogCell> logCells = new ArrayList<>();
	/** The group under the pointer, whose backing is outlined in the accent. */
	private BoardModels.ClogGroup hot;
	/** The log item under the pointer, named in a label above it. */
	private ClogFrameLayout.Cell hoverCell;

	/** What is grown under the pointer, by how much, and where it sits when it is not. */
	private JComponent zoomed;
	private double zoomScale;
	private Rectangle zoomBase;

	/** Gap between board tiles; see {@link #doLayout()}. */
	private int tileGap = TILE_GAP;
	/** The board's own area, tiles and gutters. Set by {@link #doLayout()}. */
	private Rectangle boardBounds = new Rectangle();
	/** One log cell in pixels, and where cell (0,0) sits. Set by {@link #doLayout()}. */
	private double unit;
	private double originX;
	private double originY;

	FramedBoard(TileImageCache images, RsBingoConfig config, String siteUrl,
				Consumer<BoardModels.BoardTile> onTile, Consumer<BoardModels.ClogItem> onItem)
	{
		this.images = images;
		this.config = config;
		this.siteUrl = siteUrl;
		this.onTile = onTile;
		this.onItem = onItem;

		// Positioned by hand in doLayout(): nothing in Swing places children on a
		// fractional cell grid.
		setLayout(null);
		setOpaque(true);
		setBackground(Brand.BG_BODY);
	}

	/**
	 * Children overlap while one is grown under the pointer, and the hover label is
	 * drawn over them; Swing's shortcut for panels whose children never overlap would
	 * paint those wrongly.
	 */
	@Override
	public boolean isOptimizedDrawingEnabled()
	{
		return false;
	}

	/** Redraw for this board. Called on every refresh, so it rebuilds rather than patches. */
	void show(BoardModels.Board board)
	{
		this.board = board;
		setBackground(Brand.BG_BODY);

		removeAll();
		tiles.clear();
		logCells.clear();
		hot = null;
		hoverCell = null;
		zoomed = null;
		zoomBase = null;

		for (BoardModels.BoardTile tile : board.board)
		{
			final SiteTile t = new SiteTile(tile, board, images, config, siteUrl, () -> onTile.accept(tile));
			if (t.zooms())
			{
				t.addMouseListener(zoomer(t, TILE_ZOOM, null));
			}
			tiles.add(t);
			add(t);
		}

		layout = board.hasClog() ? ClogFrameLayout.of(board.clog.groups, Math.max(1, board.cols)) : null;
		platesByGroup = layout == null ? Collections.emptyMap() : layout.platesByGroup();
		if (layout != null)
		{
			for (ClogFrameLayout.Cell cell : layout.cells)
			{
				final ClogCell c = new ClogCell(cell.item, cell.group, images, config, siteUrl, false, onItem);
				// The label above the item says what the tooltip would, without the wait.
				c.setToolTipText(null);
				c.useSiteType();
				c.addMouseListener(zoomer(c, CELL_ZOOM, cell));
				logCells.add(c);
				add(c);
			}
		}

		revalidate();
		repaint();
	}

	/** Whether the log is drawn round the board; false when there is none or it would not fit. */
	boolean framesLog()
	{
		return layout != null;
	}

	/** The board's tiles, in board order. */
	List<SiteTile> tiles()
	{
		return Collections.unmodifiableList(tiles);
	}

	/** Where a tile sits, as of the last layout and not grown under the pointer. Null when there is none. */
	Rectangle tileBounds(int pos)
	{
		for (SiteTile t : tiles)
		{
			if (t.tile().pos == pos)
			{
				return new Rectangle(t == zoomed ? zoomBase : t.getBounds());
			}
		}
		return null;
	}

	// ── Size ────────────────────────────────────────────────────────────────

	/** Draw at this size from the next layout on. */
	void setZoom(BoardZoom zoom)
	{
		this.zoom = zoom;
		revalidate();
		repaint();
	}

	/** How many cells across, or tiles when there is no log. Everything is measured in these. */
	private double unitsW()
	{
		return layout != null ? layout.cols : board == null ? 1 : Math.max(1, board.cols);
	}

	private double unitsH()
	{
		return layout != null ? layout.rows : board == null ? 1 : Math.max(1, board.rows);
	}

	/** One unit's pixels when the arrangement is as wide as the window. */
	private double unitAtFullWidth()
	{
		final JScrollPane pane = pane();
		if (pane == null)
		{
			return Math.max(1, getWidth() - MARGIN * 2) / unitsW();
		}
		// Room for the scroll bar is left out whether or not it shows. Otherwise its
		// coming would narrow the board, the shorter board would not need it, and its
		// going would widen the board again.
		return Math.max(1, pane.getWidth() - pane.getVerticalScrollBar().getPreferredSize().width - MARGIN * 2) / unitsW();
	}

	private double unitNow()
	{
		if (!zoom.whole())
		{
			return unitAtFullWidth() * zoom.share();
		}
		final JScrollPane pane = pane();
		final double w = pane == null ? getWidth() : pane.getWidth();
		final double h = pane == null ? getHeight() : pane.getHeight();
		return Math.min(Math.max(1, w - MARGIN * 2) / unitsW(), Math.max(1, h - MARGIN * 2) / unitsH());
	}

	/** The size on screen in percent of the window's width, whichever way it was chosen. */
	int showingPercent()
	{
		final int p = (int) Math.round(unitNow() / unitAtFullWidth() * 100);
		// The whole board needs no scroll bar, so in a tall window it is a hair wider.
		return zoom.whole() ? Math.min(100, p) : p;
	}

	private JScrollPane pane()
	{
		return (JScrollPane) SwingUtilities.getAncestorOfClass(JScrollPane.class, this);
	}

	@Override
	public Dimension getPreferredSize()
	{
		final double u = unitNow();
		return new Dimension((int) Math.round(unitsW() * u) + MARGIN * 2, (int) Math.round(unitsH() * u) + MARGIN * 2);
	}

	@Override
	public Dimension getPreferredScrollableViewportSize()
	{
		return getPreferredSize();
	}

	/** As wide as the window while it fits in it, so it sits in the middle. */
	@Override
	public boolean getScrollableTracksViewportWidth()
	{
		return zoom.whole() || getParent() == null || getPreferredSize().width <= getParent().getWidth();
	}

	@Override
	public boolean getScrollableTracksViewportHeight()
	{
		return zoom.whole() || getParent() == null || getPreferredSize().height <= getParent().getHeight();
	}

	@Override
	public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction)
	{
		return SCROLL_STEP;
	}

	/** A page, less a little of the last one to keep your place by. */
	@Override
	public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction)
	{
		return Math.max(SCROLL_STEP, (orientation == javax.swing.SwingConstants.VERTICAL ? visible.height : visible.width) - SCROLL_STEP);
	}

	/** Where a point falls on the arrangement as of the last layout: 0,0 its top left, 1,1 its bottom right. */
	Point2D shareAt(double x, double y)
	{
		return new Point2D.Double(
			unit <= 0 ? 0 : (x - originX) / (unitsW() * unit),
			unit <= 0 ? 0 : (y - originY) / (unitsH() * unit));
	}

	/** The other way round. */
	Point2D pointAt(Point2D share)
	{
		return new Point2D.Double(originX + share.getX() * unitsW() * unit, originY + share.getY() * unitsH() * unit);
	}

	/** Where the board itself sits, as of the last layout. */
	Rectangle boardBounds()
	{
		return new Rectangle(boardBounds);
	}

	/**
	 * Grows a child under the pointer and brings it to the front; for a log item, also
	 * lights its group and names it.
	 */
	private MouseAdapter zoomer(JComponent c, double scale, ClogFrameLayout.Cell cell)
	{
		return new MouseAdapter()
		{
			@Override
			public void mouseEntered(MouseEvent e)
			{
				if (cell != null)
				{
					hoverCell = cell;
					hot = cell.group.solo ? null : cell.group;
				}
				zoom(c, scale);
			}

			@Override
			public void mouseExited(MouseEvent e)
			{
				if (cell != null && hoverCell == cell)
				{
					hoverCell = null;
					hot = null;
				}
				unzoom(c);
			}
		};
	}

	private void zoom(JComponent c, double scale)
	{
		unzoom(zoomed);
		zoomed = c;
		zoomScale = scale;
		zoomBase = c.getBounds();
		setComponentZOrder(c, 0);
		c.setBounds(scaled(zoomBase, scale));
		repaint();
	}

	private void unzoom(JComponent c)
	{
		if (c != null && c == zoomed)
		{
			c.setBounds(zoomBase);
			zoomed = null;
			zoomBase = null;
		}
		repaint();
	}

	private static Rectangle scaled(Rectangle r, double scale)
	{
		final int w = (int) Math.round(r.width * scale);
		final int h = (int) Math.round(r.height * scale);
		return new Rectangle(r.x - (w - r.width) / 2, r.y - (h - r.height) / 2, w, h);
	}

	@Override
	public void doLayout()
	{
		if (board == null)
		{
			return;
		}

		final int cols = Math.max(1, board.cols);
		final int rows = Math.max(1, board.rows);

		// Everything in units of one log cell, or of one tile when there is no log.
		final double boardX = layout != null ? layout.boardX : 0;
		final double boardY = layout != null ? layout.boardY : 0;
		final double boardW = layout != null ? layout.boardSize : cols;
		final double boardH = layout != null ? layout.boardSize : rows;

		unit = unitNow();
		originX = (getWidth() - unitsW() * unit) / 2;
		originY = (getHeight() - unitsH() * unit) / 2;

		// The site's 10px at the size it frames tiles at (160px and up), shrinking
		// with them below that so a small window is not mostly gutter.
		final double bx = originX + boardX * unit;
		final double by = originY + boardY * unit;
		final double bw = boardW * unit;
		final double bh = boardH * unit;
		tileGap = (int) Math.round(Math.max(3, Math.min(TILE_GAP, bw / cols * 0.0625)));
		final double tileW = (bw - (cols - 1) * tileGap) / cols;
		final double tileH = (bh - (rows - 1) * tileGap) / rows;

		boardBounds = new Rectangle((int) Math.round(bx), (int) Math.round(by), (int) Math.round(bw), (int) Math.round(bh));
		for (int i = 0; i < tiles.size(); i++)
		{
			// By the square it is for; list order only if a position is out of range.
			final int pos = tiles.get(i).tile().pos;
			final int at = pos >= 1 && pos <= cols * rows ? pos - 1 : i;
			final int r = at / cols;
			final int c = at % cols;
			// From rounded edges rather than a rounded size, so every gutter is the same.
			final int x0 = (int) Math.round(bx + c * (tileW + tileGap));
			final int y0 = (int) Math.round(by + r * (tileH + tileGap));
			final int x1 = (int) Math.round(bx + c * (tileW + tileGap) + tileW);
			final int y1 = (int) Math.round(by + r * (tileH + tileGap) + tileH);
			tiles.get(i).setBounds(x0, y0, Math.max(1, x1 - x0), Math.max(1, y1 - y0));
		}

		if (layout != null)
		{
			final double inset = unit * CELL_PAD;
			for (int i = 0; i < logCells.size(); i++)
			{
				final ClogFrameLayout.Cell cell = layout.cells.get(i);
				final int x = (int) Math.round(originX + cell.x * unit + inset);
				final int y = (int) Math.round(originY + cell.y * unit + inset);
				final int size = (int) Math.round(unit - inset * 2);
				logCells.get(i).setBounds(x, y, Math.max(1, size), Math.max(1, size));
			}
		}

		// A re-layout (a resize, or a refresh) must not leave the grown child at its
		// old place or its old size.
		if (zoomed != null)
		{
			zoomBase = zoomed.getBounds();
			zoomed.setBounds(scaled(zoomBase, zoomScale));
		}
	}

	/**
	 * Each group's backing, a cell at a time, under its items. Edged only on the sides
	 * that face out of the group, and rounded only at its outer corners, so together
	 * the pieces trace the group's shape.
	 */
	@Override
	protected void paintComponent(Graphics graphics)
	{
		super.paintComponent(graphics);
		if (layout == null)
		{
			return;
		}

		final Graphics2D g = (Graphics2D) graphics.create();
		try
		{
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			// The site's colours are translucent over the page; mixed here, so a piece
			// can be filled twice (edge, then inside) without the two stacking up.
			final Color plain = Brand.blend(Brand.BG_BODY, Brand.BG_TILE, 0.8f);
			final Color done = Brand.blend(Brand.BG_BODY, Brand.BORDER_COMPLETED, 0.16f);

			for (Map.Entry<BoardModels.ClogGroup, List<ClogFrameLayout.Plate>> e : platesByGroup.entrySet())
			{
				final BoardModels.ClogGroup group = e.getKey();
				final Color fill = group.complete ? done : plain;
				final Color edge = group == hot ? Brand.ACCENT : group.complete ? Brand.BORDER_COMPLETED : Brand.BORDER;

				for (ClogFrameLayout.Plate p : e.getValue())
				{
					// From rounded edges rather than a rounded size, so neighbouring
					// pieces meet exactly and the backing has no seams.
					final int x0 = (int) Math.round(originX + p.x * unit);
					final int y0 = (int) Math.round(originY + p.y * unit);
					final int x1 = (int) Math.round(originX + (p.x + 1) * unit);
					final int y1 = (int) Math.round(originY + (p.y + 1) * unit);

					final boolean tl = p.top && p.left;
					final boolean tr = p.top && p.right;
					final boolean br = p.bottom && p.right;
					final boolean bl = p.bottom && p.left;

					g.setColor(edge);
					g.fill(piece(x0, y0, x1, y1, tl, tr, br, bl, PLATE_RADIUS));
					g.setColor(fill);
					g.fill(piece(x0 + (p.left ? 1 : 0), y0 + (p.top ? 1 : 0),
						x1 - (p.right ? 1 : 0), y1 - (p.bottom ? 1 : 0), tl, tr, br, bl, PLATE_RADIUS - 1));
				}
			}
		}
		finally
		{
			g.dispose();
		}
	}

	/** A rectangle with only the named corners rounded. */
	private static Shape piece(int x0, int y0, int x1, int y1, boolean tl, boolean tr, boolean br, boolean bl, int r)
	{
		final Path2D p = new Path2D.Float();
		p.moveTo(x0 + (tl ? r : 0), y0);
		p.lineTo(x1 - (tr ? r : 0), y0);
		if (tr)
		{
			p.quadTo(x1, y0, x1, y0 + r);
		}
		p.lineTo(x1, y1 - (br ? r : 0));
		if (br)
		{
			p.quadTo(x1, y1, x1 - r, y1);
		}
		p.lineTo(x0 + (bl ? r : 0), y1);
		if (bl)
		{
			p.quadTo(x0, y1, x0, y1 - r);
		}
		p.lineTo(x0, y0 + (tl ? r : 0));
		if (tl)
		{
			p.quadTo(x0, y0, x0 + r, y0);
		}
		p.closePath();
		return p;
	}

	@Override
	protected void paintChildren(Graphics g)
	{
		super.paintChildren(g);
		paintHoverLabel(g);
	}

	/**
	 * game.html's .clog-hover-label: the item's name above it, and under that its
	 * group with how much of the group the team has. One shared label rather than a
	 * tooltip, so it appears at once and sits where the eye already is.
	 */
	private void paintHoverLabel(Graphics graphics)
	{
		final ClogFrameLayout.Cell cell = hoverCell;
		if (cell == null || layout == null)
		{
			return;
		}

		final Graphics2D g = (Graphics2D) graphics.create();
		try
		{
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			// 0.75rem and 0.68rem, as the site sets them.
			final Font nameFont = Brand.site(false, 12);
			final Font subFont = Brand.site(false, 10.9);
			final Font countFont = subFont.deriveFont(Font.BOLD);
			final FontMetrics nm = g.getFontMetrics(nameFont);
			final FontMetrics sm = g.getFontMetrics(subFont);
			final FontMetrics cm = g.getFontMetrics(countFont);

			final String name = cell.item.displayName();
			final boolean grouped = !cell.group.solo;
			final String groupName = grouped ? cell.group.displayName() : "";
			final String count = grouped ? (cell.group.done + "/" + cell.group.items.size()) : "";
			final int countGap = 6;

			final int padX = 9;
			final int padY = 3;
			final int subW = grouped ? sm.stringWidth(groupName) + countGap + cm.stringWidth(count) : 0;
			final int w = Math.max(nm.stringWidth(name), subW) + padX * 2;
			final int h = nm.getHeight() + (grouped ? sm.getHeight() : 0) + padY * 2;

			final int cx = (int) Math.round(originX + (cell.x + 0.5) * unit);
			// Inside the part of the board that is scrolled into view.
			final Rectangle seen = getVisibleRect();
			int y = (int) Math.round(originY + cell.y * unit) - 6 - h;
			if (y < seen.y + 2)
			{
				// Nowhere to go above the item inside the window: below it instead.
				y = (int) Math.round(originY + (cell.y + 1) * unit) + 6;
			}
			final int x = Math.max(seen.x + 2, Math.min(seen.x + seen.width - w - 2, cx - w / 2));

			final RoundRectangle2D box = new RoundRectangle2D.Float(x, y, w, h, 4, 4);
			g.setColor(Brand.BG_TILE);
			g.fill(box);
			g.setColor(Brand.ACCENT);
			g.draw(new RoundRectangle2D.Float(x + 0.5f, y + 0.5f, w - 1, h - 1, 4, 4));

			g.setFont(nameFont);
			g.setColor(Brand.TEXT_BRIGHT);
			g.drawString(name, x + (w - nm.stringWidth(name)) / 2, y + padY + nm.getAscent());
			if (grouped)
			{
				final int sx = x + (w - subW) / 2;
				final int sy = y + padY + nm.getHeight() + sm.getAscent();
				g.setFont(subFont);
				g.setColor(Brand.TEXT_DIM);
				g.drawString(groupName, sx, sy);
				g.setColor(Brand.ACCENT);
				g.setFont(countFont);
				g.drawString(count, sx + sm.stringWidth(groupName) + countGap, sy);
			}
		}
		finally
		{
			g.dispose();
		}
	}
}
