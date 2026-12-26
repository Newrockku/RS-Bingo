package com.rsbingo;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.JComponent;
import net.runelite.client.ui.FontManager;

/**
 * The site's row of level buttons: Love, Like, Neutral, Dislike, Never, with one lit or
 * none. Drawn as one control, because five real buttons have no room for their own padding
 * at this width.
 */
class LevelBar extends JComponent
{
	private static final int HEIGHT = 20;
	private static final int ARC = 6;
	private static final String NEVER = "never";

	private final List<String> levels;
	private final Consumer<String> onPick;
	private String level;
	private int over = -1;

	/** @param level the one lit, or null for none */
	LevelBar(List<String> levels, String level, Consumer<String> onPick)
	{
		this.levels = levels;
		this.level = level;
		this.onPick = onPick;
		setFont(FontManager.getRunescapeSmallFont());
		setPreferredSize(new Dimension(10, HEIGHT));
		setCursor(new Cursor(Cursor.HAND_CURSOR));

		final MouseAdapter mouse = new MouseAdapter()
		{
			// Pressed, not clicked: a click that slides a pixel is dropped by Swing.
			@Override
			public void mousePressed(MouseEvent e)
			{
				final int i = indexAt(e.getX());
				if (i >= 0 && !levels.get(i).equals(LevelBar.this.level))
				{
					set(levels.get(i));
					onPick.accept(levels.get(i));
				}
			}

			@Override
			public void mouseMoved(MouseEvent e)
			{
				hover(indexAt(e.getX()));
			}

			@Override
			public void mouseExited(MouseEvent e)
			{
				hover(-1);
			}
		};
		addMouseListener(mouse);
		addMouseMotionListener(mouse);
	}

	void set(String level)
	{
		this.level = level;
		repaint();
	}

	String level()
	{
		return level;
	}

	private void hover(int i)
	{
		if (i != over)
		{
			over = i;
			repaint();
		}
	}

	static String word(String level)
	{
		return level.isEmpty() ? "" : Character.toUpperCase(level.charAt(0)) + level.substring(1);
	}

	/** Where each button starts, and where the last one ends: as wide as its word, plus an equal share of what is left. */
	int[] edges()
	{
		final FontMetrics fm = getFontMetrics(getFont());
		int words = 0;
		for (String l : levels)
		{
			words += fm.stringWidth(word(l));
		}
		final double spare = levels.isEmpty() ? 0 : (getWidth() - words) / (double) levels.size();
		final int[] edges = new int[levels.size() + 1];
		double x = 0;
		for (int i = 0; i < levels.size(); i++)
		{
			x += fm.stringWidth(word(levels.get(i))) + spare;
			edges[i + 1] = (int) Math.round(x);
		}
		return edges;
	}

	private int indexAt(int x)
	{
		final int[] edges = edges();
		for (int i = 0; i < levels.size(); i++)
		{
			if (x >= edges[i] && x < edges[i + 1])
			{
				return i;
			}
		}
		return -1;
	}

	@Override
	protected void paintComponent(Graphics graphics)
	{
		final Graphics2D g = (Graphics2D) graphics.create();
		try
		{
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			final int w = getWidth() - 1;
			final int h = getHeight() - 1;
			g.setColor(Brand.BG_TILE);
			g.fillRoundRect(0, 0, w, h, ARC, ARC);

			final int[] edges = edges();
			final java.awt.Shape all = g.getClip();
			for (int i = 0; i < levels.size(); i++)
			{
				if (levels.get(i).equals(level))
				{
					// The whole rounded box, clipped to this button, so the end ones keep their corners.
					g.clipRect(edges[i], 0, edges[i + 1] - edges[i], getHeight());
					g.setColor(NEVER.equals(level) ? Brand.DANGER : Brand.ACCENT);
					g.fillRoundRect(0, 0, w, h, ARC, ARC);
					g.setClip(all);
				}
			}
			g.setColor(Brand.BORDER);
			for (int i = 1; i < levels.size(); i++)
			{
				g.drawLine(edges[i], 1, edges[i], h - 1);
			}
			g.drawRoundRect(0, 0, w, h, ARC, ARC);

			// The RuneScape fonts are pixel fonts: smoothing only blurs them.
			g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
			g.setFont(getFont());
			final FontMetrics fm = g.getFontMetrics();
			for (int i = 0; i < levels.size(); i++)
			{
				final String word = word(levels.get(i));
				final boolean lit = levels.get(i).equals(level);
				g.setColor(lit ? readable(NEVER.equals(level) ? Brand.DANGER : Brand.ACCENT) : i == over ? Brand.TEXT_BRIGHT : Brand.TEXT_DIM);
				g.drawString(word, edges[i] + (edges[i + 1] - edges[i] - fm.stringWidth(word) + 1) / 2,
					(getHeight() - fm.getHeight()) / 2 + fm.getAscent());
			}
		}
		finally
		{
			g.dispose();
		}
	}

	/** The page's own background on the lit button, as the site does, unless that is a light theme's. */
	private static Color readable(Color on)
	{
		return Math.abs(brightness(on) - brightness(Brand.BG_BODY)) > 90 ? Brand.BG_BODY
			: brightness(on) > 128 ? Color.BLACK : Color.WHITE;
	}

	private static double brightness(Color c)
	{
		return c.getRed() * 0.299 + c.getGreen() * 0.587 + c.getBlue() * 0.114;
	}
}
