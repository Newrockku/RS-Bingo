package com.rsbingo;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ComboBoxModel;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;

/**
 * game.html's team band, at the top of the full board: the team and its players over a
 * rule, the dropdowns under it, then the codeword, the figures, the links and the
 * numbered map.
 *
 * Laid out by hand, because it changes shape with its width as the site's does. With room
 * it is one row; in a narrower window the map goes first, then the figures drop under the
 * team.
 */
final class TeamBand extends Brand.RoundedPanel
{
	private static final int PAD_X = 20;
	private static final int PAD_Y = 10;
	private static final int GAP = 18;
	/** The team's side is not squeezed below this; something else gives way first. */
	private static final int TEAM_MIN = 400;
	private static final int RULE_ABOVE = 7;
	private static final int RULE_BELOW = 7;
	private static final int PICKER_GAP = 10;
	/** Between the team and the figures when they are one above the other. */
	private static final int LINE_GAP = 10;

	private final JLabel teamName = new JLabel(" ");
	private final JLabel roster = new JLabel(" ");
	private final Picker<BoardModels.EventSummary> event;
	private final Picker<BoardModels.TeamSummary> team;
	private final Picker<BoardModels.Theme> theme;
	private final JPanel stats = new JPanel();
	private final CodewordBox codeword;
	private final JPanel codewordStat;
	private final JLabel points = statValue();
	private final JLabel completed = statValue();
	private final JLabel log = statValue();
	private final JPanel logStat;
	private final JPanel tilesStat;
	private final MiniMap map;

	/** The rule under the team's name, as of the last layout. */
	private int ruleY;
	private int ruleWidth;

	/**
	 * @param onOpen     a page of the website was asked for
	 * @param onMapTile  a square on the map was clicked
	 * @param afterPick  a dropdown has closed, so the keyboard can go back to the board
	 */
	TeamBand(BoardWindow.Host host, Consumer<SitePage> onOpen, Consumer<BoardModels.BoardTile> onMapTile, Runnable afterPick)
	{
		super(Brand.BG_TILE, null);
		setLayout(null);

		teamName.setFont(Brand.site(true, 17.6));
		teamName.setForeground(Brand.TEXT_BRIGHT);
		roster.setFont(Brand.site(false, 12.8));
		roster.setForeground(Brand.TEXT_DIM);

		// The side panel's own lists, not copies: picking here picks there, and its
		// listeners do the work either way.
		event = new Picker<>("Event", host.events(), afterPick);
		team = new Picker<>("Team", host.teams(), afterPick);
		theme = new Picker<>("Theme", host.themes(), afterPick);
		RsBingoPanel.showEventNames(event.box);

		codeword = new CodewordBox();
		codewordStat = stat("Codeword", codeword);
		logStat = stat("Coll. Log", log);
		tilesStat = stat("For you", link(SitePage.TILES_FOR_YOU, onOpen));
		stats.setLayout(new BoxLayout(stats, BoxLayout.X_AXIS));
		stats.setOpaque(false);
		for (JPanel s : new JPanel[]{codewordStat, stat("Points", points), stat("Completed", completed), logStat,
			tilesStat, stat("Stream", link(SitePage.OVERLAY, onOpen))})
		{
			// The gap travels with the figure, so one that is hidden leaves no hole.
			s.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 7));
			// Hung from the top, so the captions are on one line whatever is under them.
			s.setAlignmentY(Component.TOP_ALIGNMENT);
			stats.add(s);
		}
		map = new MiniMap(onMapTile);

		for (JComponent c : new JComponent[]{teamName, roster, event, team, theme, stats, map})
		{
			add(c);
		}
		showPickers();
	}

	private static HeaderButton link(SitePage page, Consumer<SitePage> onOpen)
	{
		return HeaderButton.capitals(page.label, page.tooltip, () -> onOpen.accept(page));
	}

	/**
	 * Filled in as game.html fills its own: the team and its players, then Points,
	 * Completed (over every square, as the site counts) and, on an event with a
	 * collection log, how much of it the team has.
	 */
	void show(BoardModels.Board board)
	{
		BoardModels.TeamSummary shown = null;
		for (BoardModels.TeamSummary t : board.teams)
		{
			if (t.name != null && t.name.equals(board.team))
			{
				shown = t;
				break;
			}
		}
		teamName.setText(board.team == null || board.team.isEmpty() ? " " : board.team);
		final String players = shown == null || shown.players.isEmpty() ? null : String.join(", ", shown.players);
		roster.setText(players == null ? " " : players);
		roster.setToolTipText(players == null ? null : "<html><div style='width:320px'>" + Text.escape(players) + "</div></html>");
		points.setText(Text.thousands(shown == null ? 0 : shown.points));
		completed.setText(board.completedCount() + "/" + board.board.size());
		logStat.setVisible(board.hasClog());
		if (board.hasClog())
		{
			log.setText(board.clog.itemsDone + "/" + board.clog.itemsTotal);
		}

		// Nothing to show and nothing coming: an event that has started without sending
		// one does not use a codeword.
		final boolean coming = Text.startsAfter(board.startDate, java.time.Instant.now());
		codeword.show(board.codeword);
		codewordStat.setVisible(codeword.has() || coming);
		// The website has no list to give while the tiles are hidden, or on Roguelite.
		tilesStat.setVisible(!board.hiddenTiles && !"Roguelite".equals(board.format));

		map.show(board);
		showPickers();
		revalidate();
		repaint();
	}

	/** A dropdown with nothing in it is left out, as in the side panel. */
	private void showPickers()
	{
		event.setVisible(event.box.getItemCount() > 0);
		team.setVisible(team.box.getItemCount() > 0);
		theme.setVisible(theme.box.getItemCount() > 0);
	}

	boolean codewordShown()
	{
		return codeword.shown;
	}

	void setCodewordShown(boolean shown)
	{
		codeword.shown = shown;
		codeword.refresh();
	}

	/**
	 * Lets go of the side panel's lists. They outlive this band, which is rebuilt with
	 * every theme and thrown away with the window, and would otherwise keep it alive.
	 */
	void release()
	{
		event.box.setModel(new DefaultComboBoxModel<>());
		team.box.setModel(new DefaultComboBoxModel<>());
		theme.box.setModel(new DefaultComboBoxModel<>());
	}

	// ── Layout ──────────────────────────────────────────────────────────────

	@Override
	public Dimension getPreferredSize()
	{
		return new Dimension(getWidth(), arrange(false));
	}

	@Override
	public void doLayout()
	{
		arrange(true);
	}

	/** @return the height it takes at the current width */
	private int arrange(boolean place)
	{
		final int inner = Math.max(0, getWidth() - PAD_X * 2);
		final Dimension s = stats.getPreferredSize();
		final Dimension m = map.getPreferredSize();
		final boolean oneRow = inner - s.width - GAP >= TEAM_MIN;
		final boolean withMap = inner - s.width - m.width - GAP * 2 >= TEAM_MIN;

		final Dimension name = teamName.getPreferredSize();
		final int pickers = team.getPreferredSize().height;
		final int teamHeight = name.height + RULE_ABOVE + 1 + RULE_BELOW + pickers;
		final int height = oneRow
			? Math.max(Math.max(teamHeight, s.height), withMap ? m.height : 0)
			: teamHeight + LINE_GAP + s.height;
		if (!place)
		{
			return height + PAD_Y * 2;
		}

		final int teamWidth = !oneRow ? inner : inner - s.width - GAP - (withMap ? m.width + GAP : 0);
		final int top = PAD_Y + (oneRow ? (height - teamHeight) / 2 : 0);
		layoutTeam(PAD_X, top, teamWidth, name, pickers);

		if (oneRow)
		{
			stats.setBounds(PAD_X + teamWidth + GAP, PAD_Y + (height - s.height) / 2, s.width, s.height);
		}
		else
		{
			// Back by the first figure's own gap, so it lines up with the team above it.
			stats.setBounds(PAD_X - 8, PAD_Y + teamHeight + LINE_GAP, Math.min(s.width, inner + 8), s.height);
		}
		map.setBounds(withMap ? PAD_X + inner - m.width : 0, PAD_Y + (height - m.height) / 2,
			withMap ? m.width : 0, withMap ? m.height : 0);
		return height + PAD_Y * 2;
	}

	private void layoutTeam(int x, int y, int width, Dimension name, int pickerHeight)
	{
		// The name whole if it can be, the players in what is left and cut short with an
		// ellipsis, as the site's #team-roster is. On one baseline.
		final Dimension players = roster.getPreferredSize();
		final int nameWidth = Math.min(name.width, width);
		teamName.setBounds(x, y, nameWidth, name.height);
		final int drop = teamName.getBaseline(nameWidth, name.height) - roster.getBaseline(Math.max(1, players.width), players.height);
		roster.setBounds(x + nameWidth + 10, y + drop, Math.max(0, width - nameWidth - 10), players.height);

		ruleY = y + name.height + RULE_ABOVE;
		ruleWidth = width;

		final int py = ruleY + 1 + RULE_BELOW;
		final Picker<?>[] all = {event, team, theme};
		// An event's name is the longest of the three and a theme's the shortest.
		final int[] most = {280, 200, 160};
		int shown = 0;
		int wanted = 0;
		for (int i = 0; i < all.length; i++)
		{
			shown += all[i].isVisible() ? 1 : 0;
			wanted += all[i].isVisible() ? most[i] : 0;
		}
		final double scale = wanted == 0 ? 1 : Math.min(1, Math.max(0, width - (shown - 1) * PICKER_GAP) / (double) wanted);
		int px = x;
		for (int i = 0; i < all.length; i++)
		{
			if (all[i].isVisible())
			{
				final int w = (int) (most[i] * scale);
				all[i].setBounds(px, py, w, pickerHeight);
				px += w + PICKER_GAP;
			}
		}
	}

	@Override
	protected void paintComponent(Graphics g)
	{
		super.paintComponent(g);
		g.setColor(Brand.BORDER);
		g.fillRect(PAD_X, ruleY, ruleWidth, 1);
	}

	// ── Pieces ──────────────────────────────────────────────────────────────

	/** One of the band's figures: a small dim caption over a bold value, or over a button. */
	private static JPanel stat(String caption, JComponent value)
	{
		final JLabel label = caption(caption);
		label.setAlignmentX(Component.CENTER_ALIGNMENT);
		value.setAlignmentX(Component.CENTER_ALIGNMENT);

		final JPanel p = new JPanel();
		p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
		p.setOpaque(false);
		p.add(label);
		// A button is shorter than a figure; this puts it at the figure's middle.
		p.add(Box.createVerticalStrut(value instanceof HeaderButton ? 3 : 0));
		p.add(value);
		return p;
	}

	/** .stat-label: 0.6rem, uppercase, spaced out. */
	private static JLabel caption(String text)
	{
		final JLabel label = new JLabel(text.toUpperCase());
		label.setFont(Brand.tracked(Brand.site(false, 9.6), 0.1f));
		label.setForeground(Brand.TEXT_DIM);
		return label;
	}

	/** .stat-value: 1.3rem and bold. */
	private static JLabel statValue()
	{
		final JLabel l = new JLabel(" ");
		l.setFont(Brand.site(true, 20.8));
		l.setForeground(Brand.TEXT_MAIN);
		return l;
	}

	/** A captioned dropdown over one of the side panel's lists. */
	private static final class Picker<T> extends JPanel
	{
		private final JComboBox<T> box;

		Picker(String caption, ComboBoxModel<T> model, Runnable afterPick)
		{
			super(new BorderLayout(0, 3));
			setOpaque(false);
			box = new JComboBox<>(model);
			box.setFont(Brand.site(false, 12.5));
			Brand.dropdown(box);
			box.setPreferredSize(new Dimension(10, 24));
			box.getAccessibleContext().setAccessibleName(caption);
			box.addPopupMenuListener(new PopupMenuListener()
			{
				@Override
				public void popupMenuWillBecomeVisible(PopupMenuEvent e)
				{
				}

				@Override
				public void popupMenuWillBecomeInvisible(PopupMenuEvent e)
				{
					// Left here, the arrow keys would go on changing the team instead of
					// scrolling its board.
					SwingUtilities.invokeLater(afterPick);
				}

				@Override
				public void popupMenuCanceled(PopupMenuEvent e)
				{
				}
			});
			add(caption(caption), BorderLayout.NORTH);
			add(box, BorderLayout.CENTER);
		}
	}

	/**
	 * The codeword in its well, covered until it is clicked, as on the site, so that it is
	 * not on show to anyone looking over your shoulder or at your stream.
	 */
	private static final class CodewordBox extends JPanel
	{
		/** Longer than this and it is cut short, with the whole of it in the tooltip. */
		private static final int WIDEST = 200;

		private final JLabel word = statValue();
		private final Font big = word.getFont();
		private final Font small = Brand.site(false, 11.5);
		private final int height = word.getFontMetrics(big).getHeight();
		private String codeword;
		private boolean shown;

		CodewordBox()
		{
			super(new BorderLayout());
			setOpaque(false);
			word.setHorizontalAlignment(JLabel.CENTER);
			final Brand.RoundedPanel well = new Brand.RoundedPanel(Brand.BG_WELL, null);
			well.setLayout(new BorderLayout());
			well.setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 10));
			well.add(word, BorderLayout.CENTER);
			add(well, BorderLayout.CENTER);
			word.addMouseListener(new java.awt.event.MouseAdapter()
			{
				@Override
				public void mouseClicked(java.awt.event.MouseEvent e)
				{
					if (has())
					{
						shown = !shown;
						refresh();
					}
				}
			});
		}

		boolean has()
		{
			return codeword != null;
		}

		void show(String codeword)
		{
			this.codeword = codeword == null || codeword.trim().isEmpty() ? null : codeword.trim();
			refresh();
		}

		void refresh()
		{
			final boolean open = has() && shown;
			word.setFont(open ? big : small);
			word.setForeground(open ? Brand.TEXT_MAIN : Brand.TEXT_DIM);
			word.setText(open ? codeword : has() ? "Click to show" : "Not out yet");
			word.setToolTipText(open ? "<html>" + Text.escape(codeword) + "<br>Click to hide it.</html>"
				: has() ? "Only needed for submitting on the website. The plugin adds it to your screenshots for you."
				: "It appears here once the organiser releases it.");
			word.setCursor(java.awt.Cursor.getPredefinedCursor(has() ? java.awt.Cursor.HAND_CURSOR : java.awt.Cursor.DEFAULT_CURSOR));
			revalidate();
			repaint();
		}

		@Override
		public Dimension getPreferredSize()
		{
			return new Dimension(Math.max(90, Math.min(WIDEST, word.getPreferredSize().width + 20)), height);
		}

		@Override
		public Dimension getMaximumSize()
		{
			return getPreferredSize();
		}
	}
}
