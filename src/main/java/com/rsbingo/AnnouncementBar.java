package com.rsbingo;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.ScrollPaneConstants;

/**
 * The organiser's announcement, over the board: game.html's .event-desc-bar, with its
 * note icon and its cross.
 *
 * Shown as plain text. An address in one can be selected and copied but is not made into
 * a link, on the website or here.
 */
final class AnnouncementBar extends Brand.RoundedPanel
{
	private static final int PAD_X = 18;
	private static final int PAD_Y = 10;
	private static final int GAP = 10;
	private static final int ICON = 22;
	private static final int CLOSE = 26;
	/** About eight lines. The board is under this and does not move, so a longer one scrolls. */
	private static final int MAX_TEXT = 136;

	private final JTextArea text = Brand.wrapping(Brand.site(false, 13.6), Brand.TEXT_BRIGHT);
	/** Never shown: only asked how tall the words are at a given width. */
	private final JTextArea ruler = Brand.wrapping(text.getFont(), Brand.TEXT_BRIGHT);
	private final JScrollPane scroll;
	private final JComponent icon = new NoteIcon();
	private final JButton close = new CloseButton();

	AnnouncementBar(Runnable onClose)
	{
		super(Brand.BG_TILE, null);
		setLayout(null);

		// Selectable, for the sign-up sheet or voice channel organisers tend to put in one.
		text.setFocusable(true);
		scroll = new JScrollPane(text, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
			ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
		scroll.setBorder(BorderFactory.createEmptyBorder());
		scroll.setOpaque(false);
		scroll.getViewport().setOpaque(false);
		scroll.getVerticalScrollBar().setPreferredSize(new Dimension(8, 0));
		scroll.getVerticalScrollBar().setUnitIncrement(16);
		close.addActionListener(e -> onClose.run());

		add(icon);
		add(scroll);
		add(close);
		setVisible(false);
	}

	/** @param announcement the organiser's words, or null to take the bar away */
	void show(String announcement)
	{
		// A refresh mostly brings the same words, and setting them again would drop a
		// selection and scroll back to the top.
		if (announcement != null && !announcement.equals(text.getText()))
		{
			text.setText(announcement);
			ruler.setText(announcement);
			text.setCaretPosition(0);
			revalidate();
		}
		setVisible(announcement != null);
	}

	private int textWidth()
	{
		return Math.max(1, getWidth() - PAD_X * 2 - ICON - CLOSE - GAP * 2);
	}

	@Override
	public Dimension getPreferredSize()
	{
		ruler.setSize(textWidth(), Short.MAX_VALUE);
		final int words = Math.min(MAX_TEXT, ruler.getPreferredSize().height);
		return new Dimension(getWidth(), Math.max(ICON, words) + PAD_Y * 2);
	}

	@Override
	public void doLayout()
	{
		final int inner = getHeight() - PAD_Y * 2;
		icon.setBounds(PAD_X, PAD_Y, ICON, ICON);
		scroll.setBounds(PAD_X + ICON + GAP, PAD_Y, textWidth(), inner);
		close.setBounds(getWidth() - PAD_X - CLOSE + 6, (getHeight() - CLOSE) / 2, CLOSE, CLOSE);
	}

	/** The site's icon: a sheet with three lines cut out of it. */
	private static final class NoteIcon extends JComponent
	{
		@Override
		protected void paintComponent(Graphics graphics)
		{
			final Graphics2D g = (Graphics2D) graphics.create();
			try
			{
				g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
				g.scale(getWidth() / 24.0, getHeight() / 24.0);
				g.setColor(Brand.TEXT_MAIN);
				g.fill(new RoundRectangle2D.Double(3, 3, 18, 18, 4, 4));
				g.setColor(Brand.BG_TILE);
				g.fill(new Rectangle2D.Double(7, 7, 10, 2));
				g.fill(new Rectangle2D.Double(7, 11, 10, 2));
				g.fill(new Rectangle2D.Double(7, 15, 7, 2));
			}
			finally
			{
				g.dispose();
			}
		}
	}

	private static final class CloseButton extends JButton
	{
		CloseButton()
		{
			setToolTipText("Close. It comes back if the organiser changes it.");
			getAccessibleContext().setAccessibleName("Close the announcement");
			setFocusable(false);
			setContentAreaFilled(false);
			setBorderPainted(false);
			setOpaque(false);
			setCursor(new Cursor(Cursor.HAND_CURSOR));
		}

		@Override
		protected void paintComponent(Graphics graphics)
		{
			final Graphics2D g = (Graphics2D) graphics.create();
			try
			{
				g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
				final boolean over = getModel().isRollover();
				if (over)
				{
					g.setColor(Brand.alpha(Brand.ACCENT, 0.1f));
					g.fillRoundRect(0, 0, getWidth(), getHeight(), 6, 6);
				}
				final Color cross = over ? Brand.ACCENT : Brand.TEXT_DIM;
				g.setColor(cross);
				g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
				final int in = 9;
				g.drawLine(in, in, getWidth() - 1 - in, getHeight() - 1 - in);
				g.drawLine(getWidth() - 1 - in, in, in, getHeight() - 1 - in);
			}
			finally
			{
				g.dispose();
			}
		}
	}
}
