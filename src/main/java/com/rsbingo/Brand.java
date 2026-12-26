package com.rsbingo;

import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JTextArea;
import javax.swing.text.DefaultCaret;
import javax.swing.JPanel;
import net.runelite.client.ui.FontManager;

/**
 * The site's look, in Swing.
 *
 * Colours are the "Obsidian Gold" theme from js/themes.js — the project's default
 * and the one every screenshot is taken in — rather than anything invented here.
 * The names map one-to-one onto the CSS custom properties so the two can be
 * compared: {@code --bg-well} is {@link #BG_WELL}, {@code --accent} is
 * {@link #ACCENT}, and so on.
 *
 * The visual grammar is the same as the modal's: gold uppercase section labels
 * above near-black rounded "wells" that hold the content.
 */
final class Brand
{
	// The live palette. Not final: the panel can be switched to any of the site's
	// themes at runtime. These starting values are Obsidian Gold, the site's default,
	// and are what the panel falls back to if the theme endpoint can't be reached —
	// so a missing server means "looks as shipped", never "loses its styling".
	/** --bg-tile: the panel itself. */
	static Color BG_TILE = new Color(0x141410);
	/** --bg-well: recessed boxes inside it. */
	static Color BG_WELL = new Color(0x040404);
	/** --bg-completed-well: the same box on a finished tile. */
	static Color BG_COMPLETED_WELL = new Color(0x1A1408);

	/**
	 * The background the site gives a finished tile — a lifted, accent-tinted
	 * version of the plain tile colour, not merely a lighter grey. Board cells
	 * blend towards it as a Showdown tile climbs its tiers.
	 */
	static Color BG_COMPLETED = new Color(0x282010);
	/** --border-main */
	static Color BORDER = new Color(0x2A2820);
	/** --accent */
	static Color ACCENT = new Color(0xD8A830);
	/** --text-main */
	static Color TEXT_MAIN = new Color(0xC09828);
	/** --text-bright */
	static Color TEXT_BRIGHT = new Color(0xF0D888);
	/** --text-dim */
	static Color TEXT_DIM = new Color(0x706858);
	/** --text-completed */
	static Color COMPLETED = new Color(0xD8A830);
	/** --bg-body: the page behind everything, which the pop-out board sits on. */
	static Color BG_BODY = new Color(0x080808);
	/**
	 * --border-completed: what the site edges and washes a finished tile with. The
	 * same gold as {@link #COMPLETED} in the default theme, but not in every theme.
	 */
	static Color BORDER_COMPLETED = new Color(0xD8A830);
	/** --danger: a Never, among the levels in the preferences. */
	static Color DANGER = new Color(0xFF4444);

	/**
	 * Repaints the palette from one of the site's themes.
	 *
	 * Keys are the CSS custom properties as js/themes.js writes them, so the mapping
	 * below is the whole translation layer between the website's styling and this
	 * panel's. Anything absent keeps its current value rather than defaulting to
	 * black, which is what a partial theme would otherwise produce.
	 */
	static void applyPalette(java.util.Map<String, String> vars)
	{
		if (vars == null || vars.isEmpty())
		{
			return;
		}

		BG_TILE = parse(vars.get("--bg-tile"), BG_TILE);
		BG_WELL = parse(vars.get("--bg-well"), BG_WELL);
		BG_COMPLETED_WELL = parse(vars.get("--bg-completed-well"), BG_COMPLETED_WELL);
		BG_COMPLETED = parse(vars.get("--bg-completed"), BG_COMPLETED);
		BORDER = parse(vars.get("--border-main"), BORDER);
		ACCENT = parse(vars.get("--accent"), ACCENT);
		TEXT_MAIN = parse(vars.get("--text-main"), TEXT_MAIN);
		TEXT_BRIGHT = parse(vars.get("--text-bright"), TEXT_BRIGHT);
		TEXT_DIM = parse(vars.get("--text-dim"), TEXT_DIM);
		COMPLETED = parse(vars.get("--text-completed"), COMPLETED);
		BG_BODY = parse(vars.get("--bg-body"), BG_BODY);
		BORDER_COMPLETED = parse(vars.get("--border-completed"), BORDER_COMPLETED);
		DANGER = parse(vars.get("--danger"), DANGER);
	}

	/** The colour at this opacity, 0..1: CSS's {@code color-mix(in srgb, c N%, transparent)}. */
	static Color alpha(Color c, float opacity)
	{
		return new Color(c.getRed(), c.getGreen(), c.getBlue(),
			Math.round(255 * Math.max(0f, Math.min(1f, opacity))));
	}

	/**
	 * A region's colour: the theme accent's own hue, rotated by the golden angle once
	 * per region, at a fixed saturation and lightness.
	 *
	 * Deliberately the same formula the website uses —
	 * {@code hsl(calc(var(--accent-h) + index * 137.508) 70% 60%)} — so a region is
	 * the same colour in the panel as on the board a player is looking at beside it.
	 * The golden angle is what keeps the colours apart at any number of regions;
	 * stepping by a round number like 90 would land the fifth region back on the first.
	 *
	 * @param index the region's position in {@link BoardModels.Board#regions}
	 */
	/** What themes.js falls back to for a colour with no hue: the default gold. */
	private static final double ACCENT_HUE_FALLBACK = 42;

	static Color regionColor(int index)
	{
		if (index < 0)
		{
			return TEXT_DIM;
		}
		final float[] hsb = Color.RGBtoHSB(ACCENT.getRed(), ACCENT.getGreen(), ACCENT.getBlue(), null);
		// Hue is the same angle in HSB and HSL, so it carries over; saturation and
		// lightness do not, which is why the conversion below is HSL and not
		// Color.getHSBColor(). Using HSB there gives visibly different colours.
		//
		// Rounded to a whole degree because themes.js publishes --accent-h that way,
		// and the website's colours are computed from that rounded value. Carrying the
		// extra precision here put the panel a shade off the board it sits beside.
		//
		// A greyscale accent has no hue to rotate away from, and the two sides have to
		// agree on what to do about that. themes.js substitutes the default gold;
		// RGBtoHSB reports 0, which is red. Two of the thirty themes ship a greyscale
		// accent (#ffffff and #cccccc), and on those the panel drew a red-based set of
		// regions against the site's gold-based one.
		final double base = (hsb[1] == 0f) ? ACCENT_HUE_FALLBACK : Math.round(hsb[0] * 360.0);
		final double hue = (base + index * 137.508) % 360.0;
		return hsl(hue, 0.70, 0.60);
	}

	/** CSS hsl() -> Color. Java ships HSB (HSV) only, and the two are not the same. */
	private static Color hsl(double hDegrees, double s, double l)
	{
		final double h = ((hDegrees % 360) + 360) % 360;
		final double c = (1 - Math.abs(2 * l - 1)) * s;
		final double x = c * (1 - Math.abs(((h / 60.0) % 2) - 1));
		final double m = l - c / 2;

		double r = 0, g = 0, b = 0;
		if (h < 60)       { r = c; g = x; }
		else if (h < 120) { r = x; g = c; }
		else if (h < 180) { g = c; b = x; }
		else if (h < 240) { g = x; b = c; }
		else if (h < 300) { r = x; b = c; }
		else              { r = c; b = x; }

		return new Color(
			(int) Math.round((r + m) * 255),
			(int) Math.round((g + m) * 255),
			(int) Math.round((b + m) * 255));
	}

	/** "#d8a830" -> Color, keeping the old value on anything unparseable. */
	private static Color parse(String hex, Color fallback)
	{
		if (hex == null)
		{
			return fallback;
		}
		final String v = hex.trim().replace("#", "");
		if (v.length() != 6)
		{
			return fallback;
		}
		try
		{
			return new Color(Integer.parseInt(v, 16));
		}
		catch (NumberFormatException e)
		{
			return fallback;
		}
	}

	private static final int RADIUS = 6;

	/** RuneLite's fixed side-panel width. */
	static final int PANEL_WIDTH = 225;
	/** Inner insets used by the cards, per side. */
	static final int PAD = 4;
	/** The vertical scrollbar, which is always there so text never reflows, and the margin opposite it. */
	static final int SCROLLBAR = 8;

	/** Full width for a standalone block: the panel less its margins and the card's own insets. */
	static final int CONTENT_WIDTH = PANEL_WIDTH - (SCROLLBAR * 2) - (PAD * 2);

	/** The same less a row's own padding. */
	static final int ROW_WIDTH = CONTENT_WIDTH - (PAD * 2);
	static final int ROW_GAP = 4;

	/**
	 * Below this, a row's name and value stop sharing a line and stack instead.
	 * Roughly a dozen characters of the small font — narrower than this and the name
	 * wraps into an unreadable column.
	 */
	static final int MIN_LABEL_WIDTH = 60;

	private Brand()
	{
	}

	/**
	 * A label that wraps: read-only, transparent, no border — styled to look like a
	 * JLabel but able to break across lines.
	 *
	 * A JTextArea rather than an HTML JLabel because Swing treats {@code width:Npx}
	 * as a hint, not a constraint, and long text rendered past the panel and lost its
	 * right edge mid-word. Plain text also can't be tripped up by markup in an
	 * organiser's tile description.
	 */
	static JTextArea wrapping(Font font, Color foreground)
	{
		final JTextArea ta = new JTextArea();
		ta.setLineWrap(true);
		ta.setWrapStyleWord(true);
		ta.setEditable(false);
		ta.setFocusable(false);
		ta.setOpaque(false);
		ta.setBorder(null);
		ta.setFont(font);
		ta.setForeground(foreground);
		ta.setAlignmentX(Component.LEFT_ALIGNMENT);

		// Without this, setText() moves the caret and the text area drags the
		// enclosing scroll pane down to follow it.
		if (ta.getCaret() instanceof DefaultCaret)
		{
			((DefaultCaret) ta.getCaret()).setUpdatePolicy(DefaultCaret.NEVER_UPDATE);
		}
		return ta;
	}

	/**
	 * Sets a wrapping block's text and tells it the width it will be laid out at.
	 * Without the width it reports the height of a single line and everything past
	 * the first wrap is clipped — the more so once a scrollbar takes another 8px.
	 */
	static void setWrapped(JTextArea area, String text)
	{
		area.setText(text);
		area.setSize(CONTENT_WIDTH, Short.MAX_VALUE);
	}

	/**
	 * A label/value row. The value keeps its natural width on the right and the label
	 * takes what's left and wraps into it — at this width "Boss: Corrupted Gauntlet"
	 * and "12000 pts/KC" do not fit on one line, and the alternative is one of them
	 * being clipped.
	 */
	static JPanel valueRow(String left, String right, Color leftColor, Color rightColor, Color background)
	{
		final JPanel row = new JPanel(new java.awt.BorderLayout(ROW_GAP, 0))
		{
			@Override
			public Dimension getMaximumSize()
			{
				// Height follows the wrapped label; without this BoxLayout stretches
				// the row to soak up leftover vertical space.
				return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
			}
		};
		row.setBackground(background);
		row.setOpaque(background != null);
		row.setBorder(BorderFactory.createEmptyBorder(2, PAD, 2, PAD));
		row.setAlignmentX(Component.LEFT_ALIGNMENT);

		final JTextArea label = wrapping(FontManager.getRunescapeSmallFont(), leftColor);
		label.setText(left);

		final JLabel value = new JLabel(right);
		value.setFont(FontManager.getRunescapeSmallFont());
		value.setForeground(rightColor);
		value.setVerticalAlignment(javax.swing.SwingConstants.TOP);

		// Some values are longer than the whole panel — a raid tile's purple rate is
		// "125000 pts/item <=5 / 62500 pts/item >5". Side by side, BorderLayout gives
		// EAST its full preferred width and leaves the label nothing, so the label
		// wrapped to one character per line and neither half could be read. Past that
		// point the two stack instead: name on its own line, rate wrapped beneath it.
		final int labelWidth = ROW_WIDTH - value.getPreferredSize().width - ROW_GAP;
		if (labelWidth < MIN_LABEL_WIDTH)
		{
			row.setLayout(new BoxLayout(row, BoxLayout.Y_AXIS));

			// Sized to ROW_WIDTH rather than through setWrapped(), which assumes the
			// full content width; these sit inside a row that is already padded.
			label.setSize(ROW_WIDTH, Short.MAX_VALUE);

			final JTextArea wrappedValue = wrapping(FontManager.getRunescapeSmallFont(), rightColor);
			wrappedValue.setText(right);
			wrappedValue.setSize(ROW_WIDTH, Short.MAX_VALUE);

			row.add(label);
			row.add(wrappedValue);
			return row;
		}

		// A JTextArea works out its wrapped height from its current width, and inside
		// a BorderLayout it is asked for that height before it has been given one — so
		// it answers "one line" and the rest of the label is cut off. Tell it the
		// width it is going to get.
		label.setSize(labelWidth, Short.MAX_VALUE);

		row.add(label, java.awt.BorderLayout.CENTER);
		row.add(value, java.awt.BorderLayout.EAST);
		return row;
	}

	/** A vertical stack of rows. Transparent, so a well behind it shows through. */
	static JPanel section()
	{
		final JPanel p = new JPanel();
		p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
		p.setOpaque(false);
		p.setAlignmentX(Component.LEFT_ALIGNMENT);
		return p;
	}

	/** A gold uppercase section label, as the modal sets them. */
	static JLabel sectionLabel(String text)
	{
		final JLabel l = new JLabel(text.toUpperCase());
		l.setFont(FontManager.getRunescapeSmallFont());
		l.setForeground(ACCENT);
		l.setBorder(BorderFactory.createEmptyBorder(10, PAD - 2, 4, PAD - 2));
		l.setAlignmentX(Component.LEFT_ALIGNMENT);
		return l;
	}

	/** A recessed rounded box. Stacks its children vertically. */
	static JPanel well()
	{
		final RoundedPanel p = new RoundedPanel(BG_WELL, BORDER);
		p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
		p.setBorder(BorderFactory.createEmptyBorder(6, PAD + 2, 6, PAD + 2));
		p.setAlignmentX(Component.LEFT_ALIGNMENT);
		return p;
	}

	/**
	 * A button drawn the way {@link #well()} draws a panel: same corner radius, same
	 * fill, so a control and a section read as parts of one surface rather than a
	 * rounded box with a square button sitting on it.
	 *
	 * Swing will not round a JButton for us. The look-and-feel is told to fill
	 * nothing ({@code setContentAreaFilled(false)}) and the component is not opaque,
	 * so the only thing painting a background is the rounded rectangle below;
	 * {@code super.paintComponent} then draws the label over it.
	 *
	 * Colours are read at paint time, not captured here, so a theme change applies
	 * without rebuilding the button.
	 */
	static JButton button(String text, Color foreground)
	{
		final JButton b = new JButton(text)
		{
			@Override
			protected void paintComponent(Graphics graphics)
			{
				final Graphics2D g = (Graphics2D) graphics.create();
				try
				{
					g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

					// Pressed lifts to the tile colour: without it nothing on screen
					// acknowledges the click until the panel has already changed.
					g.setColor(getModel().isPressed() ? BG_TILE : BG_WELL);
					g.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, RADIUS, RADIUS);

					// A disabled button keeps the shape but drops out of the accent,
					// so "nothing left to submit" doesn't look like something to press.
					g.setColor(isEnabled() ? ACCENT : BORDER);
					g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, RADIUS, RADIUS);
				}
				finally
				{
					g.dispose();
				}
				super.paintComponent(graphics);
			}
		};

		b.setFocusPainted(false);
		b.setContentAreaFilled(false);
		b.setOpaque(false);
		b.setForeground(foreground);
		b.setBorder(BorderFactory.createEmptyBorder(7, 8, 7, 8));
		return b;
	}

	/** A small gold-outlined pill, for the points count and tag chips. */
	static JPanel badge(String text, Color foreground)
	{
		final RoundedPanel p = new RoundedPanel(null, foreground.darker());
		p.setLayout(new BoxLayout(p, BoxLayout.X_AXIS));
		p.setBorder(BorderFactory.createEmptyBorder(1, 5, 1, 5));

		final JLabel l = new JLabel(text);
		l.setFont(FontManager.getRunescapeSmallFont());
		l.setForeground(foreground);
		p.add(l);

		// Pills must not stretch to the panel width when stacked vertically.
		p.setMaximumSize(new Dimension(Integer.MAX_VALUE, 18));
		p.setAlignmentX(Component.LEFT_ALIGNMENT);
		return p;
	}

	/** Mix two colours. {@code amount} 0 gives {@code from}, 1 gives {@code to}. */
	static Color blend(Color from, Color to, float amount)
	{
		final float p = Math.max(0f, Math.min(1f, amount));
		return new Color(
			(int) (from.getRed() + (to.getRed() - from.getRed()) * p),
			(int) (from.getGreen() + (to.getGreen() - from.getGreen()) * p),
			(int) (from.getBlue() + (to.getBlue() - from.getBlue()) * p));
	}

	static Font bold(float size)
	{
		return FontManager.getRunescapeBoldFont().deriveFont(size);
	}

	/**
	 * The website's own type, for the pop-out board, which is drawn at the site's
	 * proportions: a plain sans-serif standing in for its Inter.
	 *
	 * The RuneScape fonts are pixel fonts. They are crisp at the sizes RuneLite uses
	 * them at, but the site sizes text as a share of the tile, which lands between
	 * those sizes, and there they render small and soft; the bar labels on a tile
	 * became unreadable.
	 */
	static Font site(boolean bold, double size)
	{
		return new Font(Font.SANS_SERIF, bold ? Font.BOLD : Font.PLAIN, 1).deriveFont((float) Math.max(1, size));
	}

	/** Letter-spaced, as the site's uppercase headings and captions are. */
	static Font tracked(Font font, float tracking)
	{
		return font.deriveFont(java.util.Collections.singletonMap(java.awt.font.TextAttribute.TRACKING, tracking));
	}

	/**
	 * The padlock on a tile that is still hidden, in the theme's accent: a body lit from
	 * above with a keyhole through it, under a round shackle. Muted, since a hidden board is
	 * forty-nine of them.
	 */
	static void lock(Graphics2D g, int x, int y, int width)
	{
		lock(g, x, y, width, blend(BG_WELL, ACCENT, 0.78f), blend(BG_WELL, ACCENT, 0.42f));
	}

	/**
	 * Every edge is on a whole pixel. The side panel's are fourteen pixels wide, and half a
	 * pixel out at that size is a grey smear down one side.
	 *
	 * @param width the body's, which is the widest part. Even, so there is a middle.
	 */
	static void lock(Graphics2D graphics, int x, int y, int width, Color top, Color bottom)
	{
		final int shackle = 2 * Math.round(width * 0.36f);
		final int rise = lockRise(width);
		final int body = lockHeight(width) - rise;
		final double thick = width < 10 ? 1.5 : Math.max(2, Math.round(width * 0.14f));
		final double middle = x + width / 2.0;

		final Graphics2D g = (Graphics2D) graphics.create();
		try
		{
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

			final double r = (shackle - thick) / 2;
			final java.awt.geom.Path2D hoop = new java.awt.geom.Path2D.Double();
			hoop.moveTo(middle - r, y + rise);
			hoop.append(new java.awt.geom.Arc2D.Double(middle - r, y + thick / 2, r * 2, r * 2, 180, -180, java.awt.geom.Arc2D.OPEN), true);
			hoop.lineTo(middle + r, y + rise);
			g.setColor(blend(top, bottom, 0.35f));
			g.setStroke(new java.awt.BasicStroke((float) thick, java.awt.BasicStroke.CAP_BUTT, java.awt.BasicStroke.JOIN_ROUND));
			g.draw(hoop);

			final int hole = 2 * Math.max(1, Math.round(width * 0.11f));
			final int slot = 2 * Math.max(1, Math.round(width * 0.05f));
			final int holeY = y + rise + Math.round(body * 0.22f);
			final java.awt.geom.Area shape = new java.awt.geom.Area(
				new java.awt.geom.RoundRectangle2D.Double(x, y + rise, width, body, width * 0.36, width * 0.36));
			shape.subtract(new java.awt.geom.Area(new java.awt.geom.Ellipse2D.Double(middle - hole / 2.0, holeY, hole, hole)));
			shape.subtract(new java.awt.geom.Area(new java.awt.geom.Rectangle2D.Double(
				middle - slot / 2.0, holeY + hole / 2.0, slot, Math.round(body * 0.42f))));
			g.setPaint(new java.awt.GradientPaint(0, y + rise, top, 0, y + rise + body, bottom));
			g.fill(shape);
		}
		finally
		{
			g.dispose();
		}
	}

	/** How far the shackle stands above the body. */
	private static int lockRise(int width)
	{
		return Math.round(width * 0.36f) + Math.max(1, Math.round(width * 0.08f));
	}

	/** Shackle and all, for a lock this wide. */
	static int lockHeight(int width)
	{
		return lockRise(width) + Math.round(width * 0.74f);
	}

	/** The same lock in one colour, to go in a line of text. */
	static javax.swing.Icon lockIcon(int width, Color ink)
	{
		return new javax.swing.Icon()
		{
			@Override
			public void paintIcon(Component c, Graphics graphics, int x, int y)
			{
				lock((Graphics2D) graphics, x, y, width, ink, ink);
			}

			@Override
			public int getIconWidth()
			{
				return width;
			}

			@Override
			public int getIconHeight()
			{
				return lockHeight(width);
			}
		};
	}

	/**
	 * Puts a dropdown in the theme's colours: the box, its arrow, and the list it opens.
	 * Left alone, all but the box keep the client's greys. Call it again after a change of
	 * theme.
	 */
	static void dropdown(JComboBox<?> box)
	{
		box.setBackground(BG_WELL);
		box.setForeground(TEXT_BRIGHT);

		// The client's look-and-feel is FlatLaf, which reads these off the component. Any
		// other would pass them by.
		final java.util.Map<String, Object> style = new java.util.HashMap<>();
		style.put("buttonBackground", BG_WELL);
		style.put("buttonArrowColor", ACCENT);
		style.put("buttonHoverArrowColor", TEXT_BRIGHT);
		style.put("buttonPressedArrowColor", TEXT_BRIGHT);
		style.put("popupBackground", BG_WELL);
		box.putClientProperty("FlatLaf.style", style);

		final javax.accessibility.Accessible popup = box.getUI().getAccessibleChild(box, 0);
		if (popup instanceof javax.swing.plaf.basic.ComboPopup)
		{
			final javax.swing.JList<?> list = ((javax.swing.plaf.basic.ComboPopup) popup).getList();
			list.setBackground(BG_WELL);
			list.setForeground(TEXT_MAIN);
			list.setSelectionBackground(blend(BG_WELL, ACCENT, 0.28f));
			list.setSelectionForeground(TEXT_BRIGHT);
		}
		if (popup instanceof javax.swing.JComponent)
		{
			((javax.swing.JComponent) popup).setBorder(BorderFactory.createLineBorder(blend(BORDER, ACCENT, 0.3f)));
		}
	}

	/**
	 * Centres a component across the full panel width.
	 *
	 * Setting {@code CENTER_ALIGNMENT} on one child of a BoxLayout whose siblings are
	 * left-aligned does not do this — the layout reconciles the mixed alignments and
	 * the component ends up somewhere arbitrary. A full-width wrapper that centres
	 * its own child is unambiguous.
	 */
	static JPanel centered(Component inner)
	{
		final JPanel p = new JPanel(new java.awt.GridBagLayout())
		{
			@Override
			public Dimension getMaximumSize()
			{
				return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
			}
		};
		p.setOpaque(false);
		p.setAlignmentX(Component.LEFT_ALIGNMENT);
		p.add(inner);
		return p;
	}

	/**
	 * A panel with rounded corners.
	 *
	 * Swing has no rounded background, so the fill and border are painted here and
	 * the component is left non-opaque — otherwise the square default background
	 * paints over the corners.
	 */
	static class RoundedPanel extends JPanel
	{
		private final Color fill;
		private final Color line;

		RoundedPanel(Color fill, Color line)
		{
			this.fill = fill;
			this.line = line;
			setOpaque(false);
		}

		@Override
		protected void paintComponent(Graphics graphics)
		{
			final Graphics2D g = (Graphics2D) graphics.create();
			try
			{
				g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
				if (fill != null)
				{
					g.setColor(fill);
					g.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, RADIUS, RADIUS);
				}
				if (line != null)
				{
					g.setColor(line);
					g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, RADIUS, RADIUS);
				}
			}
			finally
			{
				g.dispose();
			}
			super.paintComponent(graphics);
		}
	}

	/**
	 * The modal's progress bar: a dark rounded track with a gold gradient fill.
	 * Swing's JProgressBar can't be talked into rounded ends or a gradient without
	 * a custom UI delegate, which is more code than simply drawing it.
	 */
	static class ProgressBar extends JPanel
	{
		private double percent;
		private boolean complete;

		ProgressBar()
		{
			setOpaque(false);
			setPreferredSize(new Dimension(10, 8));
			setMaximumSize(new Dimension(Integer.MAX_VALUE, 8));
			setAlignmentX(Component.LEFT_ALIGNMENT);
		}

		void setProgress(double pct, boolean isComplete)
		{
			this.percent = Math.max(0, Math.min(100, pct));
			this.complete = isComplete;
			repaint();
		}

		@Override
		protected void paintComponent(Graphics graphics)
		{
			final Graphics2D g = (Graphics2D) graphics.create();
			try
			{
				g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
				final int w = getWidth();
				final int h = getHeight();

				g.setColor(BG_WELL);
				g.fillRect(0, 0, w - 1, h - 1);
				g.setColor(BORDER);
				g.drawRect(0, 0, w - 1, h - 1);

				final int fillWidth = (int) Math.round((w - 2) * (percent / 100.0));
				if (fillWidth <= 0)
				{
					return;
				}

				// Darker gold to bright gold, left to right — the same sweep the site
				// uses, which reads as progress even at eight pixels tall.
				//
				// Square ends, so the fill's width is exactly the percentage. Rounded
				// caps had to be padded to at least the bar's height or they collapsed
				// into a lens shape, which overstated small values.
				g.setPaint(new GradientPaint(
					0, 0, complete ? COMPLETED.darker() : TEXT_MAIN.darker(),
					fillWidth, 0, complete ? TEXT_BRIGHT : ACCENT));
				g.fillRect(1, 1, fillWidth, h - 3);
			}
			finally
			{
				g.dispose();
			}
		}
	}
}
