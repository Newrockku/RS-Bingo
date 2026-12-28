package com.rsbingo;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.Toolkit;
import java.awt.event.ActionEvent;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.ComboBoxModel;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import net.runelite.client.ui.FontManager;
import net.runelite.client.util.ImageUtil;

/**
 * The full board in a window of its own, for a second monitor or a big screen: the
 * board at full size with the collection log framed around it, as the website shows
 * it, and a column on the right where a clicked tile or log item opens.
 *
 * It holds no state of its own beyond what is open and how big the board is drawn. The
 * side panel owns the board, the lists behind the dropdowns and the refresh timer, and
 * hands this every board it draws, so the two always show the same thing. Submitting
 * works here too, through the side panel's submitter, which is what knows whether you are
 * on the team being viewed.
 */
class BoardWindow extends JFrame
{
	/** What the window needs of the side panel. */
	interface Host
	{
		/** The panel's own dropdown lists, selection and all, not copies of them. */
		ComboBoxModel<BoardModels.EventSummary> events();

		ComboBoxModel<BoardModels.TeamSummary> teams();

		ComboBoxModel<BoardModels.Theme> themes();

		/** Fetch the board again, which brings an opened tile's per-player breakdown. */
		void refresh();

		/** Save one of the window's hidden settings, named in {@link RsBingoConfig}. */
		void remember(String key, String value);

		/** Open an address in the reader's browser. */
		void browse(String url);
	}

	private static final String CARD_HINT = "hint";
	private static final String CARD_TILE = "tile";
	private static final String CARD_CLOG = "clog";

	private final TileImageCache images;
	private final RsBingoConfig config;
	private final String siteUrl;
	private final TileDetailPanel.Submitter submitter;
	private final Host host;

	private BoardModels.Board board;
	/** What the right-hand column is showing; at most one of these is set. */
	private Integer openTilePos;
	private String openItemId;
	private BoardZoom zoom;
	/** The announcements closed so far, as {@link Announcements} saves them. */
	private String dismissed;

	/** The event's name and the window's buttons. */
	private WindowHeading heading;
	/** game.html's team band: who, which event and theme, then where they stand. */
	private TeamBand band;
	private AnnouncementBar announcement;
	private HiddenNotice hiddenNotice;
	/** Shown in the right-hand column while nothing is open. */
	private JTextArea hint;
	private FramedBoard framed;
	private BoardScroller scroller;
	private ZoomBar zoomBar;
	private final CardLayout cards = new CardLayout();
	private JPanel side;
	private TileDetailPanel tileDetail;
	private JScrollPane tileScroll;
	private ClogItemPanel itemDetail;
	private JScrollPane itemScroll;

	BoardWindow(TileImageCache images, RsBingoConfig config, String siteUrl,
				TileDetailPanel.Submitter submitter, Host host)
	{
		super("RS-Bingo");
		this.images = images;
		this.config = config;
		this.siteUrl = siteUrl;
		this.submitter = submitter;
		this.host = host;
		this.zoom = BoardZoom.parse(config.boardZoom());
		this.dismissed = config.dismissedAnnouncements();

		setIconImage(ImageUtil.loadImageResource(RsBingoPlugin.class, "/panel_icon.png"));
		setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
		// Tall enough that a full header still leaves some board under it.
		setMinimumSize(new Dimension(640, 600));
		buildUi();
		bindZoomKeys();
		// The board has the keyboard to start with, for its arrow and page keys.
		addWindowListener(new WindowAdapter()
		{
			@Override
			public void windowOpened(WindowEvent e)
			{
				framed.requestFocusInWindow();
			}
		});
	}

	/** A browser's keys: Ctrl with +, - and 0. On the root pane, which outlives a theme change. */
	private void bindZoomKeys()
	{
		final int ctrl = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
		// "+" is Shift and "=" on most keyboards, a key of its own on some, and another
		// on the number pad.
		bind("bigger", () -> scroller.step(true), KeyStroke.getKeyStroke(KeyEvent.VK_EQUALS, ctrl),
			KeyStroke.getKeyStroke(KeyEvent.VK_EQUALS, ctrl | KeyEvent.SHIFT_DOWN_MASK),
			KeyStroke.getKeyStroke(KeyEvent.VK_PLUS, ctrl), KeyStroke.getKeyStroke(KeyEvent.VK_ADD, ctrl));
		bind("smaller", () -> scroller.step(false), KeyStroke.getKeyStroke(KeyEvent.VK_MINUS, ctrl),
			KeyStroke.getKeyStroke(KeyEvent.VK_SUBTRACT, ctrl));
		bind("width", () -> scroller.zoom(BoardZoom.WIDTH), KeyStroke.getKeyStroke(KeyEvent.VK_0, ctrl),
			KeyStroke.getKeyStroke(KeyEvent.VK_NUMPAD0, ctrl));
	}

	private void bind(String name, Runnable run, KeyStroke... keys)
	{
		final String action = "rsbingo-" + name;
		for (KeyStroke key : keys)
		{
			getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(key, action);
		}
		getRootPane().getActionMap().put(action, new AbstractAction()
		{
			@Override
			public void actionPerformed(ActionEvent e)
			{
				run.run();
			}
		});
	}

	private void zoomed(BoardZoom to)
	{
		zoomBar.show(to, framed.showingPercent());
		if (!to.equals(zoom))
		{
			zoom = to;
			host.remember(RsBingoConfig.BOARD_ZOOM, to.key());
		}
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

		// ── header: the event's name, then what the site has over its board ──
		// The site's type, at its sizes. See Brand.site() for why not the RuneScape fonts.
		zoomBar = new ZoomBar(() -> scroller.zoom(BoardZoom.WHOLE), () -> scroller.zoom(BoardZoom.WIDTH),
			() -> scroller.step(false), () -> scroller.step(true));
		heading = new WindowHeading(zoomBar, this::openPage);
		band = new TeamBand(host, this::openPage, this::goTo, () -> framed.requestFocusInWindow());
		announcement = new AnnouncementBar(this::closeAnnouncement);
		hiddenNotice = new HiddenNotice();

		final JPanel header = new JPanel(new StackLayout(10));
		header.setBackground(Brand.BG_BODY);
		header.setBorder(BorderFactory.createEmptyBorder(12, FramedBoard.MARGIN, 0, FramedBoard.MARGIN));
		header.add(heading);
		header.add(band);
		header.add(announcement);
		header.add(hiddenNotice);

		framed = new FramedBoard(images, config, siteUrl, this::openTile, item -> openItem(item.id));
		framed.setFocusable(true);
		scroller = new BoardScroller(framed, zoom, this::zoomed);
		// The figure follows the window while the whole board is being fitted to it.
		scroller.addComponentListener(new ComponentAdapter()
		{
			@Override
			public void componentResized(ComponentEvent e)
			{
				zoomBar.show(zoom, framed.showingPercent());
			}
		});

		// ── right: whatever was clicked, at the side panel's own width ──────
		tileDetail = new TileDetailPanel(images, config, siteUrl, submitter);
		tileScroll = RsBingoPanel.scrolling(tileDetail);
		itemDetail = new ClogItemPanel(images, config, siteUrl, submitter, this::openItem);
		itemScroll = RsBingoPanel.scrolling(itemDetail);

		hint = Brand.wrapping(FontManager.getRunescapeSmallFont(), Brand.TEXT_DIM);
		Brand.setWrapped(hint, "Click a tile to see it here.");
		hint.setBorder(BorderFactory.createEmptyBorder(4, 4, 0, 4 + Brand.SCROLLBAR));
		final JPanel hintCard = new JPanel(new BorderLayout());
		hintCard.setBackground(Brand.BG_TILE);
		hintCard.add(hint, BorderLayout.NORTH);

		side = new Brand.RoundedPanel(Brand.BG_TILE, null);
		side.setLayout(cards);
		// The detail views were laid out for the side panel, so they get the width they have
		// there, whatever the card's own padding, rather than being stretched. Their scroll
		// bar, always there, makes up the rest of the right-hand padding.
		final int pad = 10;
		side.setPreferredSize(new Dimension(Brand.PANEL_WIDTH - Brand.SCROLLBAR * 2 + pad * 2, 0));
		side.setBorder(BorderFactory.createEmptyBorder(pad, pad, pad, pad - Brand.SCROLLBAR));
		side.add(hintCard, CARD_HINT);
		side.add(RsBingoPanel.underBack(this::closeDetail, tileScroll), CARD_TILE);
		side.add(RsBingoPanel.underBack(this::closeDetail, itemScroll), CARD_CLOG);

		// A card like the header's: its right edge under theirs, its top level with the
		// first row of tiles, and clear of the scroll bar beside it.
		final JPanel column = new JPanel(new BorderLayout());
		column.setOpaque(false);
		column.setBorder(BorderFactory.createEmptyBorder(FramedBoard.MARGIN, 10, FramedBoard.MARGIN, FramedBoard.MARGIN));
		column.add(side, BorderLayout.CENTER);

		root.add(header, BorderLayout.NORTH);
		root.add(scroller, BorderLayout.CENTER);
		root.add(column, BorderLayout.EAST);
		setContentPane(root);
		cards.show(side, CARD_HINT);
	}

	/** Draw this board, keeping an open tile or item open, as a refresh does in the side panel. */
	void showBoard(BoardModels.Board board)
	{
		// Another event starts afresh. Another team does not: seeing how each team is doing
		// on the tile that is open is a reason to go through them.
		final boolean another = this.board != null && !java.util.Objects.equals(this.board.eventId, board.eventId);
		if (another)
		{
			openTilePos = null;
			openItemId = null;
			band.setCodewordShown(false);
		}
		this.board = board;
		setTitle(board.name == null || board.name.isEmpty() ? "RS-Bingo" : ("RS-Bingo - " + board.name));
		heading.setTitle(board.name);
		heading.setStatus("");
		band.show(board);
		showAnnouncement();
		hiddenNotice.show(board);
		framed.show(board);
		if (another)
		{
			validate();
			scroller.moveTo(new Point(0, 0));
		}
		zoomBar.show(zoom, framed.showingPercent());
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

	/** Repaint in the newly applied palette, keeping what was open and where the board was scrolled to. */
	void reskin()
	{
		final Point at = scroller.getViewport().getViewPosition();
		final boolean codewordShown = band.codewordShown();
		band.release();
		buildUi();
		band.setCodewordShown(codewordShown);
		if (board != null)
		{
			showBoard(board);
		}
		validate();
		scroller.moveTo(at);
		if (isFocused())
		{
			framed.requestFocusInWindow();
		}
		repaint();
	}

	@Override
	public void dispose()
	{
		band.release();
		super.dispose();
	}

	/** What the side panel is busy with, or why it could not. The next board clears it. */
	void setStatus(String text)
	{
		heading.setStatus(text);
	}

	private void openPage(SitePage page)
	{
		final String url = page.url(siteUrl, board);
		if (url != null)
		{
			host.browse(url);
		}
	}

	/** The announcement, unless these very words were closed before; the site keeps to the same rule. */
	private void showAnnouncement()
	{
		final String text = board.announcement == null ? "" : board.announcement.trim();
		announcement.show(text.isEmpty() || Announcements.dismissed(dismissed, board.eventId, text) ? null : text);
	}

	private void closeAnnouncement()
	{
		if (board != null && board.announcement != null)
		{
			dismissed = Announcements.dismiss(dismissed, board.eventId, board.announcement.trim());
			host.remember(RsBingoConfig.DISMISSED_ANNOUNCEMENTS, dismissed);
			showAnnouncement();
		}
	}

	/** A square on the map was clicked: open its tile and bring it into view. */
	private void goTo(BoardModels.BoardTile tile)
	{
		if (!board.hiddenTiles)
		{
			openTile(tile);
		}
		scroller.reveal(framed.tileBounds(tile.pos));
	}

	/** The tile open here, if any, so the side panel's refetch can ask for its breakdown. */
	Integer openTilePos()
	{
		return openTilePos;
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
		framed.requestFocusInWindow();
		tileDetail.show(tile, b);
		cards.show(side, CARD_TILE);
		SwingUtilities.invokeLater(() -> tileScroll.getVerticalScrollBar().setValue(0));

		// As in the side panel: the board fetch carries no per-player breakdown, so ask
		// for this tile's now. The refetch lands back here through showBoard().
		if (b.team != null && !tile.rates.isEmpty() && tile.players.isEmpty())
		{
			host.refresh();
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
