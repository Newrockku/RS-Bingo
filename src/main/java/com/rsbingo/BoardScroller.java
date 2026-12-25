package com.rsbingo;

import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.Point2D;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.JViewport;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingUtilities;

/**
 * The window onto the pop-out's board: scrolls it when it is drawn bigger than the
 * space, and zooms it.
 *
 * {@link FramedBoard} works out its own size from this pane's; all that happens here is
 * keeping your place while that size changes, and Ctrl with the mouse wheel.
 */
final class BoardScroller extends JScrollPane
{
	/** Wider than the side panel's bars: this one runs the height of a monitor. */
	private static final int BAR = 12;

	private final FramedBoard framed;
	private final Consumer<BoardZoom> onZoom;

	/** @param onZoom told of every change of size, to show it and to remember it */
	BoardScroller(FramedBoard framed, BoardZoom zoom, Consumer<BoardZoom> onZoom)
	{
		super(framed, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
			ScrollPaneConstants.HORIZONTAL_SCROLLBAR_AS_NEEDED);
		this.framed = framed;
		this.onZoom = onZoom;
		framed.setZoom(zoom);

		setBorder(BorderFactory.createEmptyBorder());
		setBackground(Brand.BG_BODY);
		getViewport().setBackground(Brand.BG_BODY);
		getVerticalScrollBar().setPreferredSize(new Dimension(BAR, 0));
		// Level with the first row of tiles, not run into the header above.
		getVerticalScrollBar().setBorder(BorderFactory.createEmptyBorder(FramedBoard.MARGIN, 0, FramedBoard.MARGIN, 0));
		getHorizontalScrollBar().setPreferredSize(new Dimension(0, BAR));
	}

	/** The pane's own kind of bar, which scrolls by what the board asks for, drawn as the side panel's are. */
	@Override
	public JScrollBar createVerticalScrollBar()
	{
		return new Bar(JScrollBar.VERTICAL);
	}

	@Override
	public JScrollBar createHorizontalScrollBar()
	{
		return new Bar(JScrollBar.HORIZONTAL);
	}

	private final class Bar extends ScrollBar
	{
		Bar(int orientation)
		{
			super(orientation);
			setOpaque(false);
		}

		@Override
		public void updateUI()
		{
			setUI(SlimScrollBar.look());
		}
	}

	/** One size up or down from what is showing, holding the top of the view still. */
	void step(boolean bigger)
	{
		step(bigger, null);
	}

	private void step(boolean bigger, Point at)
	{
		final int showing = framed.showingPercent();
		zoom(bigger ? BoardZoom.bigger(showing) : BoardZoom.smaller(showing), at);
	}

	/** Draw at this size, holding the top of the view still. */
	void zoom(BoardZoom to)
	{
		zoom(to, null);
	}

	/**
	 * @param at the point of the viewport whose piece of board stays put. Null for the
	 *           middle of its top edge, so that rows read from the top stay at the top.
	 */
	private void zoom(BoardZoom to, Point at)
	{
		final JViewport view = getViewport();
		final Point hold = at != null ? at : new Point(view.getWidth() / 2, 0);
		final Point from = view.getViewPosition();
		final Point2D place = framed.shareAt(from.x + hold.x, from.y + hold.y);

		framed.setZoom(to);
		// Now rather than when Swing gets to it: the new position is in terms of the
		// board's new size.
		validate();

		final Point2D now = framed.pointAt(place);
		moveTo(new Point((int) Math.round(now.getX()) - hold.x, (int) Math.round(now.getY()) - hold.y));
		onZoom.accept(to);
	}

	/** Scrolls to a position, or as near as the board's edges allow. */
	void moveTo(Point p)
	{
		final JViewport view = getViewport();
		final Dimension all = view.getViewSize();
		final Dimension seen = view.getExtentSize();
		view.setViewPosition(new Point(
			Math.max(0, Math.min(p.x, all.width - seen.width)),
			Math.max(0, Math.min(p.y, all.height - seen.height))));
	}

	/** Brings a piece of the board into the middle of the view, unless all of it already shows. */
	void reveal(Rectangle piece)
	{
		final Rectangle seen = getViewport().getViewRect();
		if (piece != null && !seen.contains(piece))
		{
			moveTo(new Point(piece.x + (piece.width - seen.width) / 2, piece.y + (piece.height - seen.height) / 2));
		}
	}

	/** Ctrl with the wheel zooms about the pointer, as in a browser; alone it scrolls. */
	@Override
	protected void processMouseWheelEvent(MouseWheelEvent e)
	{
		if (!e.isControlDown() && !e.isMetaDown())
		{
			super.processMouseWheelEvent(e);
			return;
		}
		if (e.getWheelRotation() != 0)
		{
			step(e.getWheelRotation() < 0, SwingUtilities.convertPoint(this, e.getPoint(), getViewport()));
		}
		e.consume();
	}
}
