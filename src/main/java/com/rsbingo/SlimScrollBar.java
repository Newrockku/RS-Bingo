package com.rsbingo;

import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JScrollBar;
import javax.swing.plaf.ScrollBarUI;
import javax.swing.plaf.basic.BasicScrollBarUI;

/**
 * A thin scroll bar in the theme's colours, with no track and nothing drawn while there
 * is nothing to scroll.
 *
 * So the side panel's can always be there. One that comes and goes takes its width from the
 * content each time, which left the board and the lists out of line with what was above them.
 */
final class SlimScrollBar extends JScrollBar
{
	SlimScrollBar()
	{
		super(VERTICAL);
		setOpaque(false);
		setPreferredSize(new Dimension(Brand.SCROLLBAR, 0));
		setUnitIncrement(16);
	}

	/** Also what a change of look-and-feel calls, which would put the client's own back. */
	@Override
	public void updateUI()
	{
		setUI(look());
	}

	/** For a scroll bar that has to be somebody else's: the pop-out board's. One each. */
	static ScrollBarUI look()
	{
		return new Slim();
	}

	private static final class Slim extends BasicScrollBarUI
	{
		@Override
		protected void paintTrack(Graphics g, JComponent c, Rectangle track)
		{
		}

		@Override
		protected void paintThumb(Graphics graphics, JComponent c, Rectangle thumb)
		{
			if (thumb.isEmpty())
			{
				return;
			}
			final boolean upright = scrollbar.getOrientation() == VERTICAL;
			// Half the bar, so there is as much again to aim at.
			final int thick = (upright ? thumb.width : thumb.height) / 2;
			final Graphics2D g = (Graphics2D) graphics.create();
			try
			{
				g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
				g.setColor(Brand.blend(Brand.BG_TILE, Brand.ACCENT, isDragging || isThumbRollover() ? 0.75f : 0.4f));
				if (upright)
				{
					g.fillRoundRect(thumb.x + (thumb.width - thick) / 2, thumb.y, thick, thumb.height, thick, thick);
				}
				else
				{
					g.fillRoundRect(thumb.x, thumb.y + (thumb.height - thick) / 2, thumb.width, thick, thick, thick);
				}
			}
			finally
			{
				g.dispose();
			}
		}

		@Override
		protected Dimension getMinimumThumbSize()
		{
			return scrollbar.getOrientation() == VERTICAL
				? new Dimension(Brand.SCROLLBAR, 28)
				: new Dimension(28, Brand.SCROLLBAR);
		}

		@Override
		protected JButton createDecreaseButton(int orientation)
		{
			return none();
		}

		@Override
		protected JButton createIncreaseButton(int orientation)
		{
			return none();
		}

		private static JButton none()
		{
			final JButton b = new JButton();
			b.setPreferredSize(new Dimension(0, 0));
			b.setMinimumSize(new Dimension(0, 0));
			b.setMaximumSize(new Dimension(0, 0));
			return b;
		}
	}
}
