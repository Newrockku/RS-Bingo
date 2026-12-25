package com.rsbingo;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import javax.swing.BorderFactory;
import javax.swing.JButton;

/** A small button in the full board's header. It can stand lit, for a choice that is in use. */
class HeaderButton extends JButton
{
	private static final int ARC = 6;

	private final Color text;
	private final Color fill;
	private boolean chosen;

	private HeaderButton(String label, Font font, Color text, Color fill, String tooltip, Runnable onClick)
	{
		super(label);
		this.text = text;
		this.fill = fill;
		setFont(font);
		setForeground(text);
		setToolTipText(tooltip);
		setFocusPainted(false);
		// The board keeps the keyboard, so the arrow keys go on scrolling it.
		setFocusable(false);
		setContentAreaFilled(false);
		setOpaque(false);
		setCursor(new Cursor(Cursor.HAND_CURSOR));
		setBorder(BorderFactory.createEmptyBorder(4, 9, 4, 9));
		addActionListener(e -> onClick.run());
	}

	/** One that sits on the window's own background. */
	static HeaderButton plain(String label, String tooltip, Runnable onClick)
	{
		return new HeaderButton(label, Brand.site(label.length() == 1, 11.5), Brand.TEXT_MAIN, Brand.BG_TILE, tooltip, onClick);
	}

	/** game.html's .overlay-link-btn: small dim capitals in a well, for the team band. */
	static HeaderButton capitals(String label, String tooltip, Runnable onClick)
	{
		return new HeaderButton(label.toUpperCase(), Brand.tracked(Brand.site(true, 9.6), 0.14f), Brand.TEXT_DIM,
			Brand.BG_WELL, tooltip, onClick);
	}

	void choose(boolean chosen)
	{
		this.chosen = chosen;
		setForeground(chosen ? Brand.TEXT_BRIGHT : text);
		repaint();
	}

	@Override
	protected void paintComponent(Graphics graphics)
	{
		final Graphics2D g = (Graphics2D) graphics.create();
		try
		{
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			final boolean over = getModel().isPressed() || getModel().isRollover();
			g.setColor(chosen ? Brand.blend(Brand.BG_TILE, Brand.ACCENT, 0.22f) : over ? Brand.BG_COMPLETED : fill);
			g.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, ARC, ARC);
			g.setColor(chosen || over ? Brand.ACCENT : Brand.BORDER);
			g.setStroke(new BasicStroke(1f));
			g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, ARC, ARC);
		}
		finally
		{
			g.dispose();
		}
		super.paintComponent(graphics);
	}
}
