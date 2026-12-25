package com.rsbingo;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.function.Consumer;
import javax.swing.JComponent;

/**
 * The website's numbered map of the board, from the end of its team band: a square per
 * tile, lit when it is finished. Clicking one goes to that tile, which on a board bigger
 * than the window saves scrolling for it.
 */
final class MiniMap extends JComponent
{
	private static final int CELL = 10;
	private static final int GAP = 2;
	/** The wrapper's border and padding. */
	private static final int EDGE = 5;

	private BoardModels.Board board;
	/** The square under the pointer, 0 for none. */
	private int over;

	MiniMap(Consumer<BoardModels.BoardTile> onPick)
	{
		final MouseAdapter mouse = new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				final BoardModels.BoardTile tile = tileAt(e.getX(), e.getY());
				if (tile != null)
				{
					onPick.accept(tile);
				}
			}

			@Override
			public void mouseMoved(MouseEvent e)
			{
				final BoardModels.BoardTile tile = tileAt(e.getX(), e.getY());
				hover(tile == null ? 0 : tile.pos);
			}

			@Override
			public void mouseExited(MouseEvent e)
			{
				hover(0);
			}
		};
		addMouseListener(mouse);
		addMouseMotionListener(mouse);
		// Registers it for tooltips; each square supplies its own.
		setToolTipText("");
	}

	private void hover(int pos)
	{
		if (pos != over)
		{
			over = pos;
			setCursor(pos == 0 ? Cursor.getDefaultCursor() : new Cursor(Cursor.HAND_CURSOR));
			repaint();
		}
	}

	void show(BoardModels.Board board)
	{
		this.board = board;
		revalidate();
		repaint();
	}

	private int cols()
	{
		return board == null ? 1 : Math.max(1, board.cols);
	}

	private int rows()
	{
		return board == null ? 1 : Math.max(1, board.rows);
	}

	@Override
	public Dimension getPreferredSize()
	{
		return new Dimension(cols() * (CELL + GAP) - GAP + EDGE * 2, rows() * (CELL + GAP) - GAP + EDGE * 2);
	}

	/** The square for a tile's position, numbered from 1 along each row. */
	Rectangle square(int pos)
	{
		return new Rectangle(EDGE + (pos - 1) % cols() * (CELL + GAP), EDGE + (pos - 1) / cols() * (CELL + GAP), CELL, CELL);
	}

	/** The tile whose square, or the gap after it, is here. Null off the map and where the board is empty. */
	BoardModels.BoardTile tileAt(int x, int y)
	{
		if (board == null || x < EDGE || y < EDGE)
		{
			return null;
		}
		final int col = (x - EDGE) / (CELL + GAP);
		final int row = (y - EDGE) / (CELL + GAP);
		if (col >= cols() || row >= rows())
		{
			return null;
		}
		final int pos = row * cols() + col + 1;
		for (BoardModels.BoardTile t : board.board)
		{
			if (t.pos == pos)
			{
				return t.empty ? null : t;
			}
		}
		return null;
	}

	@Override
	public String getToolTipText(MouseEvent e)
	{
		final BoardModels.BoardTile tile = tileAt(e.getX(), e.getY());
		if (tile == null)
		{
			return null;
		}
		return board.hiddenTiles ? "Tile " + tile.pos : tile.pos + ". " + tile.displayTitle();
	}

	@Override
	protected void paintComponent(Graphics graphics)
	{
		final Graphics2D g = (Graphics2D) graphics.create();
		try
		{
			g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			g.setColor(Brand.BG_WELL);
			g.fillRect(0, 0, getWidth(), getHeight());
			g.setColor(over > 0 ? Brand.ACCENT : Brand.BORDER);
			g.drawRect(0, 0, getWidth() - 1, getHeight() - 1);
			if (board == null)
			{
				return;
			}
			for (BoardModels.BoardTile tile : board.board)
			{
				paintSquare(g, tile);
			}
		}
		finally
		{
			g.dispose();
		}
	}

	/** One square, coloured as game.html colours its .mini-tile. */
	private void paintSquare(Graphics2D g, BoardModels.BoardTile tile)
	{
		final Rectangle r = square(tile.pos);
		// Only a Showdown board labels by tier; a Hybrid one keeps its numbers.
		final boolean tiered = board.isShowdown() && tile.hasTierProgress();
		final int tier = tiered && tile.tier != null ? tile.tier : 0;

		g.setColor(Brand.BG_BODY);
		g.fill(r);
		Color ink = new Color(255, 255, 255, tiered ? 89 : 51);
		if (tile.completeOn(board))
		{
			fill(g, r, Brand.BORDER_COMPLETED, tiered ? 0.96f : 0.85f, tiered ? 0.78f : 0.40f);
			ink = Brand.BG_COMPLETED;
		}
		else if (tier > 0)
		{
			final float share = Math.min(1f, tier / (float) Math.max(1, tile.maxTier == null ? board.numTiers : tile.maxTier));
			fill(g, r, Brand.ACCENT, 0.08f + share * 0.62f, 0.02f + share * 0.38f);
			ink = Brand.TEXT_BRIGHT;
		}
		if (tile.pos == over)
		{
			g.setColor(Brand.ACCENT);
			g.drawRect(r.x - 1, r.y - 1, r.width + 1, r.height + 1);
			ink = tile.completeOn(board) ? ink : Brand.TEXT_BRIGHT;
		}

		final String label = !tiered ? String.valueOf(tile.pos) : tier > 0 ? "T" + tier : "\u2014";
		g.setFont(Brand.site(false, 7));
		g.setColor(ink);
		final FontMetrics fm = g.getFontMetrics();
		g.drawString(label, r.x + (r.width - fm.stringWidth(label)) / 2f, r.y + (r.height + fm.getAscent() - fm.getDescent()) / 2f);
	}

	private static void fill(Graphics2D g, Rectangle r, Color c, float from, float to)
	{
		g.setPaint(new GradientPaint(r.x, r.y, Brand.alpha(c, from), r.x + r.width, r.y + r.height, Brand.alpha(c, to)));
		g.fill(r);
	}
}
