package com.rsbingo;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.Dimension;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import net.runelite.client.ui.FontManager;
import net.runelite.client.util.ImageUtil;

/**
 * The full board in a window of its own, for a second monitor or a big screen: the
 * board at full size with the collection log framed around it, as the website shows
 * it, and a column on the right where a clicked tile or log item opens.
 *
 * It holds no state of its own beyond what is open. The side panel owns the board,
 * the team and the refresh timer, and hands this every board it draws, so the two
 * always show the same thing. Submitting works here too, through the side panel's
 * submitter, which is what knows whether you are on the team being viewed.
 */
class BoardWindow extends JFrame
{
	private static final String CARD_HINT = "hint";
	private static final String CARD_TILE = "tile";
	private static final String CARD_CLOG = "clog";

	private final TileImageCache images;
	private final RsBingoConfig config;
	private final String siteUrl;
	private final TileDetailPanel.Submitter submitter;
	/** Asks the side panel to refetch, so an opened tile gets its per-player breakdown. */
	private final Runnable onWantsBreakdown;

	private BoardModels.Board board;
	/** What the right-hand column is showing; at most one of these is set. */
	private Integer openTilePos;
	private String openItemId;

	/** The event's name, as the site's page heading. */
	private JLabel title;
	/** game.html's team band: who, then where they stand. */
	private JLabel teamName;
	private JLabel roster;
	private JLabel pointsValue;
	private JLabel completedValue;
	private JLabel logValue;
	private JPanel logStat;
	/** Shown in the right-hand column while nothing is open. */
	private JTextArea hint;
	private FramedBoard framed;
	private final CardLayout cards = new CardLayout();
	private JPanel side;
	private TileDetailPanel tileDetail;
	private JScrollPane tileScroll;
	private ClogItemPanel itemDetail;
	private JScrollPane itemScroll;

	BoardWindow(TileImageCache images, RsBingoConfig config, String siteUrl,
				TileDetailPanel.Submitter submitter, Runnable onWantsBreakdown)
	{
		super("RS-Bingo");
		this.images = images;
		this.config = config;
		this.siteUrl = siteUrl;
		this.submitter = submitter;
		this.onWantsBreakdown = onWantsBreakdown;

		setIconImage(ImageUtil.loadImageResource(RsBingoPlugin.class, "/panel_icon.png"));
		setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
		setMinimumSize(new Dimension(640, 480));
		buildUi();
	}

	/**
	 * Builds the window's contents from the current palette. Called again on a theme
	 * change, for the same reason the side panel rebuilds: components bake colours in
	 * when they are made.
	 */
	private void buildUi()
	{
		final JPanel root = new JPanel(new BorderLayout());
		root.setBackground(Brand.BG_BODY);

		// ── header: the event's name, then the site's team band ─────────────
		// The site's type, at its sizes: the heading, then 1.1rem and 0.8rem for the
		// team and its players. See Brand.site() for why not the RuneScape fonts here.
		title = new JLabel(" ");
		title.setFont(tracked(Brand.site(true, 19), 0.08f));
		title.setForeground(Brand.TEXT_BRIGHT);
		title.setBorder(BorderFactory.createEmptyBorder(0, 2, 10, 0));

		teamName = new JLabel(" ");
		teamName.setFont(Brand.site(true, 17.6));
		teamName.setForeground(Brand.TEXT_BRIGHT);
		roster = new JLabel(" ");
		roster.setFont(Brand.site(false, 12.8));
		roster.setForeground(Brand.TEXT_DIM);
		roster.setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 0));

		// Name on the left, the roster taking whatever is left and cut short with an
		// ellipsis, as the site's #team-roster is.
		final JPanel who = new JPanel(new BorderLayout());
		who.setOpaque(false);
		who.add(teamName, BorderLayout.WEST);
		who.add(roster, BorderLayout.CENTER);

		pointsValue = statValue();
		completedValue = statValue();
		logValue = statValue();
		logStat = stat("Coll. Log", logValue);
		final JPanel stats = new JPanel();
		stats.setLayout(new BoxLayout(stats, BoxLayout.X_AXIS));
		stats.setOpaque(false);
		stats.add(stat("Points", pointsValue));
		stats.add(Box.createHorizontalStrut(15));
		stats.add(stat("Completed", completedValue));
		stats.add(Box.createHorizontalStrut(15));
		stats.add(logStat);

		final Brand.RoundedPanel band = new Brand.RoundedPanel(Brand.BG_TILE, null);
		band.setLayout(new BorderLayout(16, 0));
		band.setBorder(BorderFactory.createEmptyBorder(10, 20, 10, 20));
		band.add(who, BorderLayout.CENTER);
		band.add(stats, BorderLayout.EAST);

		final JPanel header = new JPanel(new BorderLayout());
		header.setBackground(Brand.BG_BODY);
		header.setBorder(BorderFactory.createEmptyBorder(12, 14, 0, 14));
		header.add(title, BorderLayout.NORTH);
		header.add(band, BorderLayout.CENTER);

		framed = new FramedBoard(images, config, siteUrl, this::openTile, item -> openItem(item.id));

		// ── right: whatever was clicked, at the side panel's own width ──────
		tileDetail = new TileDetailPanel(images, config, siteUrl, submitter, this::closeDetail);
		tileScroll = RsBingoPanel.scrolling(tileDetail);
		itemDetail = new ClogItemPanel(images, config, siteUrl, submitter, this::closeDetail, this::openItem);
		itemScroll = RsBingoPanel.scrolling(itemDetail);

		hint = Brand.wrapping(FontManager.getRunescapeSmallFont(), Brand.TEXT_DIM);
		Brand.setWrapped(hint, "Click a tile to see it here.");
		hint.setBorder(BorderFactory.createEmptyBorder(8, 4, 0, 4));
		final JPanel hintCard = new JPanel(new BorderLayout());
		hintCard.setBackground(Brand.BG_TILE);
		hintCard.add(hint, BorderLayout.NORTH);

		side = new JPanel(cards);
		side.setBackground(Brand.BG_TILE);
		// The detail views were laid out for the side panel, so they get its width and
		// insets here rather than being stretched.
		side.setPreferredSize(new Dimension(Brand.PANEL_WIDTH, 0));
		side.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createMatteBorder(0, 1, 0, 0, Brand.BORDER),
			BorderFactory.createEmptyBorder(6, Brand.PAD, 6, Brand.PAD)));
		side.add(hintCard, CARD_HINT);
		side.add(tileScroll, CARD_TILE);
		side.add(itemScroll, CARD_CLOG);

		root.add(header, BorderLayout.NORTH);
		root.add(framed, BorderLayout.CENTER);
		root.add(side, BorderLayout.EAST);
		setContentPane(root);
		cards.show(side, CARD_HINT);
	}

	/** Draw this board, keeping an open tile or item open, as a refresh does in the side panel. */
	void showBoard(BoardModels.Board board)
	{
		this.board = board;
		setTitle(board.name == null || board.name.isEmpty() ? "RS-Bingo" : ("RS-Bingo - " + board.name));
		title.setText(board.name == null || board.name.isEmpty() ? " " : board.name.toUpperCase());
		showTeam(board);
		framed.show(board);
		Brand.setWrapped(hint, board.hiddenTiles
			? "The organiser is keeping the tiles hidden for now."
			: framed.framesLog()
				? "Click a tile or a collection-log item to see it here."
				: "Click a tile to see it here.");

		final BoardModels.BoardTile tile = findTile(board, openTilePos);
		final BoardModels.ClogItem item = board.hasClog() ? board.clog.item(openItemId) : null;
		if (tile != null)
		{
			tileDetail.show(tile, board);
			cards.show(side, CARD_TILE);
		}
		else if (item != null)
		{
			itemDetail.show(item, board.clog.groupOf(openItemId), board);
			cards.show(side, CARD_CLOG);
		}
		else
		{
			// Also where a tile or item the organiser removed while it was open lands.
			openTilePos = null;
			openItemId = null;
			cards.show(side, CARD_HINT);
		}
	}

	/** Repaint in the newly applied palette, keeping what was open. */
	void reskin()
	{
		buildUi();
		if (board != null)
		{
			showBoard(board);
		}
		revalidate();
		repaint();
	}

	/** The tile open here, if any, so the side panel's refetch can ask for its breakdown. */
	Integer openTilePos()
	{
		return openTilePos;
	}

	/**
	 * The team band, filled in as game.html fills its own: the team and its players,
	 * then Points, Completed (over every square, as the site counts) and, on an event
	 * with a collection log, how much of it the team has.
	 */
	private void showTeam(BoardModels.Board board)
	{
		BoardModels.TeamSummary team = null;
		for (BoardModels.TeamSummary t : board.teams)
		{
			if (t.name != null && t.name.equals(board.team))
			{
				team = t;
				break;
			}
		}
		teamName.setText(board.team == null || board.team.isEmpty() ? " " : board.team);
		roster.setText(team == null || team.players.isEmpty() ? " " : String.join(", ", team.players));
		pointsValue.setText(Text.thousands(team == null ? 0 : team.points));
		completedValue.setText(board.completedCount() + "/" + board.board.size());
		logStat.setVisible(board.hasClog());
		if (board.hasClog())
		{
			logValue.setText(board.clog.itemsDone + "/" + board.clog.itemsTotal);
		}
	}

	/** One of the band's figures: a small dim caption over a bold value. */
	private static JPanel stat(String caption, JLabel value)
	{
		// 0.6rem, uppercase, spaced out, over a 1.3rem figure.
		final JLabel label = new JLabel(caption.toUpperCase());
		label.setFont(tracked(Brand.site(false, 9.6), 0.1f));
		label.setForeground(Brand.TEXT_DIM);
		label.setAlignmentX(Component.CENTER_ALIGNMENT);
		value.setAlignmentX(Component.CENTER_ALIGNMENT);

		final JPanel p = new JPanel();
		p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
		p.setOpaque(false);
		p.add(label);
		p.add(value);
		return p;
	}

	private static JLabel statValue()
	{
		final JLabel l = new JLabel(" ");
		l.setFont(Brand.site(true, 20.8));
		l.setForeground(Brand.TEXT_MAIN);
		return l;
	}

	/** Letter-spaced, as the site's uppercase headings and captions are. */
	private static java.awt.Font tracked(java.awt.Font font, float tracking)
	{
		return font.deriveFont(java.util.Collections.singletonMap(java.awt.font.TextAttribute.TRACKING, tracking));
	}

	private void openTile(BoardModels.BoardTile tile)
	{
		final BoardModels.Board b = board;
		if (b == null)
		{
			return;
		}
		openTilePos = tile.pos;
		openItemId = null;
		tileDetail.show(tile, b);
		cards.show(side, CARD_TILE);
		SwingUtilities.invokeLater(() -> tileScroll.getVerticalScrollBar().setValue(0));

		// As in the side panel: the board fetch carries no per-player breakdown, so ask
		// for this tile's now. The refetch lands back here through showBoard().
		if (b.team != null && !tile.rates.isEmpty() && tile.players.isEmpty())
		{
			onWantsBreakdown.run();
		}
	}

	/** Also how the item view moves between the items of one set. */
	private void openItem(String itemId)
	{
		final BoardModels.Board b = board;
		final BoardModels.ClogItem item = b != null && b.hasClog() ? b.clog.item(itemId) : null;
		if (item == null)
		{
			return;
		}
		openTilePos = null;
		openItemId = itemId;
		itemDetail.show(item, b.clog.groupOf(itemId), b);
		cards.show(side, CARD_CLOG);
		SwingUtilities.invokeLater(() -> itemScroll.getVerticalScrollBar().setValue(0));
	}

	private void closeDetail()
	{
		openTilePos = null;
		openItemId = null;
		cards.show(side, CARD_HINT);
	}

	private static BoardModels.BoardTile findTile(BoardModels.Board board, Integer pos)
	{
		if (pos == null)
		{
			return null;
		}
		for (BoardModels.BoardTile t : board.board)
		{
			if (t.pos == pos && !t.empty)
			{
				return t;
			}
		}
		return null;
	}
}
