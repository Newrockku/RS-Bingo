package com.rsbingo;

import java.awt.GridLayout;
import java.time.Instant;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextPane;
import net.runelite.client.ui.FontManager;

/**
 * The card over the side panel's board: which event it is, how long until it starts or
 * ends, how the team being viewed is doing, and the way into the full board. Everything
 * in it is centred, over a board that is.
 */
final class SummaryCard extends Brand.RoundedPanel
{
	/** Wraps rather than clips: event names are organiser-supplied and can be long. */
	private final JTextPane title = TileDetailPanel.centeredPane(FontManager.getRunescapeBoldFont(), Brand.TEXT_BRIGHT);
	private final JLabel countdown = line(Brand.TEXT_MAIN);
	/** Says a blank board is blank on purpose. See {@link #hiddenText}. */
	private final JLabel hidden = line(Brand.TEXT_DIM);
	private final JPanel stats = new JPanel(new GridLayout(1, 0));
	private final JLabel points = value();
	private final JLabel tiles = value();
	private final JLabel codeword = line(Brand.ACCENT);
	private final JPanel open;

	SummaryCard(Runnable onOpen)
	{
		super(Brand.BG_WELL, Brand.BORDER);
		setLayout(new StackLayout(5));
		setBorder(BorderFactory.createEmptyBorder(8, 8, 10, 8));
		setAlignmentX(LEFT_ALIGNMENT);

		title.setBorder(null);
		hidden.setIcon(Brand.lockIcon(8, Brand.TEXT_DIM));
		hidden.setIconTextGap(5);

		stats.setOpaque(false);
		stats.setBorder(BorderFactory.createEmptyBorder(3, 0, 3, 0));
		stats.add(stat("Points", points));
		stats.add(stat("Tiles", tiles));

		final JButton button = Brand.button("Open full board", Brand.TEXT_BRIGHT);
		button.setFont(FontManager.getRunescapeSmallFont());
		button.setBorder(BorderFactory.createEmptyBorder(5, 14, 5, 14));
		button.setToolTipText("The board as the website shows it, in a window of its own");
		button.addActionListener(e -> onOpen.run());
		open = Brand.centered(button);

		add(title);
		add(countdown);
		add(hidden);
		add(stats);
		add(codeword);
		add(open);
		setVisible(false);
	}

	/** @param board an event's summary, which has no team yet, or a team's board. Null for no event. */
	void show(BoardModels.Board board)
	{
		setVisible(board != null);
		if (board == null)
		{
			return;
		}
		TileDetailPanel.setCentered(title, board.name == null ? "" : board.name);

		final Instant now = Instant.now();
		say(countdown, Text.eventCountdown(board.startDate, board.endDate, now));
		say(hidden, board.hiddenTiles ? hiddenText(board.tilesReleaseAt, now) : null);

		// The server applies the website's own hide and release rules, so an event still
		// withholding its codeword sends nothing and this stays away.
		final String word = board.codeword == null ? "" : board.codeword.trim();
		say(codeword, word.isEmpty() ? null : "Codeword: " + word);

		stats.setVisible(board.team != null);
		open.setVisible(board.team != null);
		if (board.team != null)
		{
			int pts = 0;
			for (BoardModels.TeamSummary t : board.teams)
			{
				if (board.team.equals(t.name))
				{
					pts = t.points;
					break;
				}
			}
			points.setText(Text.thousands(pts));
			// The website's "Completed", which the full board shows too.
			tiles.setText(board.completedCount() + "/" + board.board.size());
		}
		revalidate();
		repaint();
	}

	/**
	 * An event can withhold its tiles until shortly before it starts. Left unexplained that
	 * looks exactly like a board that failed to load, which is how it was first reported.
	 */
	static String hiddenText(String releaseAt, Instant now)
	{
		final String when = Text.untilRelease(releaseAt, now);
		return when == null ? "Tiles hidden by the organiser" : "Tiles revealed in " + when;
	}

	private static void say(JLabel line, String text)
	{
		line.setText(text == null ? "" : text);
		line.setVisible(text != null);
	}

	private static JLabel line(java.awt.Color colour)
	{
		final JLabel l = new JLabel("", JLabel.CENTER);
		l.setFont(FontManager.getRunescapeSmallFont());
		l.setForeground(colour);
		return l;
	}

	private static JLabel value()
	{
		final JLabel l = new JLabel("", JLabel.CENTER);
		l.setFont(FontManager.getRunescapeBoldFont());
		l.setForeground(Brand.TEXT_BRIGHT);
		return l;
	}

	/** A figure under its caption, as in the website's team band. */
	private static JPanel stat(String caption, JLabel value)
	{
		final JLabel label = line(Brand.TEXT_DIM);
		label.setText(caption.toUpperCase());
		final JPanel p = new JPanel(new StackLayout(2));
		p.setOpaque(false);
		p.add(label);
		p.add(value);
		return p;
	}
}
