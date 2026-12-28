package com.rsbingo;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.GridLayout;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ComboBoxModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.Scrollable;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingUtilities;
import javax.swing.JTextArea;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.util.LinkBrowser;

/**
 * Side panel: event code, team dropdown, the board grid, and — swapped in over it —
 * a tile's detail view.
 */
class RsBingoPanel extends PluginPanel
{
	private static final String CARD_BOARD = "board";
	private static final String CARD_TILE = "tile";
	private static final String CARD_CLOG = "clog";
	private static final String CARD_PREFS = "prefs";

	private static final int CELL_GAP = 3;
	/** Panel width less this class's insets and the scrollbar. */
	private static final int GRID_WIDTH = PANEL_WIDTH - (Brand.SCROLLBAR * 2);

	private final RsBingoApi api;
	private final RsBingoConfig config;

	/** Hardcoded in the client; see the constructor. */
	private final String siteUrl;
	private final Runnable onEventCodeChanged;
	private final Consumer<String> onTeamSelected;
	private final Consumer<BoardModels.Theme> onThemeSelected;
	/** Writes one of the full board's own hidden settings: its key, then its value. */
	private final BiConsumer<String, String> onRemember;
	private final Consumer<String> onEventSelected;

	/** Told about every board that arrives, whichever request fetched it. */
	private final Consumer<BoardModels.Board> onBoardLoaded;
	private final ScreenshotSource screenshots;

	/** Grabs the next rendered game frame. Supplied by the plugin, which has DrawManager. */
	interface ScreenshotSource
	{
		void capture(Consumer<java.awt.Image> onFrame);
	}
	private final TileImageCache images;

	private final JComboBox<BoardModels.TeamSummary> teamBox = new JComboBox<>();
	/**
	 * What is loading, or what went wrong; out of the way when there is nothing to say.
	 * Wraps rather than clips: a JLabel cut "Secure connection to rs-bingo.com failed. Check your system
	 * clock..." off at "Ch...", hiding every part that said what to do.
	 */
	private final JTextArea statusLabel = Brand.wrapping(FontManager.getRunescapeSmallFont(), Brand.TEXT_DIM);
	/**
	 * The board. Paints each region's perimeter itself, after its cells have drawn.
	 *
	 * It has to be done here rather than in TileCell because the outline goes *around*
	 * the tiles, in the gutter between them — space that belongs to this panel and
	 * that no cell can paint into. Drawing it inside the cells instead put the line on
	 * top of the artwork and made two adjacent regions share one doubled edge.
	 */
	private final JPanel grid = new JPanel()
	{
		@Override
		protected void paintChildren(Graphics g)
		{
			super.paintChildren(g);
			paintRegionOutlines(g, gridBoard, this, CELL_GAP);
		}

		/**
		 * Height derived from the width this actually got, not from a constant.
		 *
		 * GRID_WIDTH assumes a 225px panel, and the client gives it more. Pinning the
		 * grid to the assumption left it narrower than the wells beneath it, with the
		 * shortfall showing as dead space down the right-hand side. EvenGrid already
		 * divides whatever width it is given; only the height has to follow, or the
		 * cells stop being square.
		 */
		@Override
		public Dimension getPreferredSize()
		{
			final int w = getWidth() > 0 ? getWidth() : GRID_WIDTH;
			return new Dimension(w, gridHeightFor(w));
		}

		@Override
		public Dimension getMaximumSize()
		{
			// Unbounded width so BoxLayout stretches it to the viewport instead of
			// leaving it at its preferred size and aligning it left.
			return gridCols <= 0
				? super.getMaximumSize()
				: new Dimension(Integer.MAX_VALUE, gridHeightFor(getWidth() > 0 ? getWidth() : GRID_WIDTH));
		}
	};

	/** Board shape currently laid out, for the sizing above. 0 when empty. */
	private int gridCols;
	private int gridRows;
	/** {@link #REGION_PAD}, on a board that has regions to outline. */
	private int gridPad;

	/** The square-cell height implied by a given grid width. */
	private int gridHeightFor(int width)
	{
		if (gridCols <= 0 || gridRows <= 0)
		{
			return 0;
		}
		return EvenGrid.heightFor(width - gridPad * 2, gridCols, gridRows, CELL_GAP) + gridPad * 2;
	}

	/** The board currently drawn in {@link #grid}, for its region painting. */
	private BoardModels.Board gridBoard;

	/**
	 * Empty the board and let it collapse again.
	 *
	 * buildBoard() pins the grid's size to keep its cells square, so clearing it
	 * without releasing that would leave an empty grid still holding a board's worth
	 * of space. Dropping the board reference with it also stops the region painter
	 * drawing against a layout that is no longer there.
	 */
	private void clearGrid()
	{
		gridBoard = null;
		gridCols = 0;
		gridRows = 0;
		grid.removeAll();
		grid.setPreferredSize(null);
		grid.setMaximumSize(null);
		grid.setBorder(null);
	}

	/**
	 * Region perimeter stroke. One pixel, because two of them have to fit side by
	 * side in a {@link #CELL_GAP}-wide gutter without touching.
	 */
	private static final int REGION_EDGE = 1;

	/**
	 * How far outside its own cells a region draws its perimeter.
	 *
	 * Each region hugs its own tiles rather than centring the line in the shared
	 * gutter. Centred, two neighbouring regions computed the same coordinates and
	 * painted over each other: only the second colour survived, and at 2px the
	 * stroke bled onto both cells so the boundary looked like one thick line of
	 * indeterminate owner. Hugging leaves a clear pixel between them, so a shared
	 * border reads as two lines — one per region, each in its own colour.
	 */
	private static final int REGION_INSET = 1;

	/** Margin around the grid so an edge tile's outline has somewhere to sit. */
	static final int REGION_PAD = 3;

	/**
	 * Each region's perimeter, drawn in the gutters around its tiles.
	 *
	 * A side is drawn only where the neighbouring square holds a different region, so
	 * a group of tiles reads as one enclosed area rather than a set of boxed ones. The
	 * line sits in the gap just outside its own cells, which is why it surrounds the
	 * tiles instead of sitting on their artwork — and why adjacent cells of the same
	 * region produce no line at all between them.
	 *
	 * Static so the pop-out board, whose gutters grow with its tiles, draws the same.
	 *
	 * @param grid    the container holding the board's {@link TileCell}s
	 * @param cellGap the gutter between its cells
	 */
	static void paintRegionOutlines(Graphics graphics, BoardModels.Board b, java.awt.Container grid, int cellGap)
	{
		if (b == null || !b.hasRegions())
		{
			return;
		}

		final Graphics2D g = (Graphics2D) graphics.create();
		try
		{
			// Off: these are axis-aligned hairlines, and antialiasing only blurs them.
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
			g.setStroke(new java.awt.BasicStroke(REGION_EDGE));

			final int cols = Math.max(1, b.cols);
			final int rows = Math.max(1, b.rows);
			final int o = REGION_INSET;

			for (int i = 0; i < grid.getComponentCount(); i++)
			{
				final java.awt.Component comp = grid.getComponent(i);
				if (!(comp instanceof TileCell))
				{
					continue;
				}
				final BoardModels.BoardTile t = ((TileCell) comp).tile();
				final int idx = b.regionIndex(t.region);
				if (idx < 0)
				{
					continue;
				}

				final java.awt.Rectangle r = comp.getBounds();
				final int row = (t.pos - 1) / cols;
				final int col = (t.pos - 1) % cols;
				final int x1 = r.x - o;
				final int y1 = r.y - o;
				final int x2 = r.x + r.width + o - 1;
				final int y2 = r.y + r.height + o - 1;

				final boolean up = sameRegion(b, t.region, row - 1, col, rows, cols);
				final boolean down = sameRegion(b, t.region, row + 1, col, rows, cols);
				final boolean left = sameRegion(b, t.region, row, col - 1, rows, cols);
				final boolean right = sameRegion(b, t.region, row, col + 1, rows, cols);

				// Reach across the gutter towards neighbours in the same region, and
				// stop short of ones in another. Hugging its own cells leaves each edge
				// ending REGION_INSET short of the gutter's far side, so two tiles in
				// one region left an unpainted pixel between their edges and the
				// perimeter came out dashed. Extending only towards its own kind keeps
				// that pixel from being claimed where two regions meet.
				final int reach = Math.max(0, cellGap - (REGION_INSET * 2));
				final int ex1 = x1 - (left ? reach : 0);
				final int ex2 = x2 + (right ? reach : 0);
				final int ey1 = y1 - (up ? reach : 0);
				final int ey2 = y2 + (down ? reach : 0);

				g.setColor(Brand.regionColor(idx));
				if (!up) g.drawLine(ex1, y1, ex2, y1);
				if (!down) g.drawLine(ex1, y2, ex2, y2);
				if (!left) g.drawLine(x1, ey1, x1, ey2);
				if (!right) g.drawLine(x2, ey1, x2, ey2);
			}
		}
		finally
		{
			g.dispose();
		}
	}

	/** Whether the square at this row/col carries the region named. */
	private static boolean sameRegion(BoardModels.Board b, String region, int row, int col,
		int rows, int cols)
	{
		if (row < 0 || row >= rows || col < 0 || col >= cols)
		{
			return false;
		}
		return region != null && !region.isEmpty()
			&& region.equals(b.regionAt(row * cols + col + 1));
	}

	/**
	 * Everything below is rebuilt by {@link #buildUi()} on a theme change: these
	 * components bake the palette in when they are created, so they are recreated
	 * rather than recoloured. The panel object itself never changes, which is what
	 * keeps the sidebar open.
	 */
	private JPanel eventRow;
	private JPanel teamRow;
	private JPanel themeRow;
	/** Only there with an account linked: preferences belong to one. */
	private JButton prefsButton;
	private SummaryCard summary;
	private JLabel standingsHeading;
	private JPanel standingsWell;
	private JPanel standings;
	private JLabel rosterHeading;
	private JLabel pointsHeading;
	private JPanel pointsWell;
	private JPanel pointsBreakdown;
	private JPanel rosterWell;
	private JPanel roster;

	/**
	 * The collection log, listed under the board. The website arranges it around the
	 * board instead, but that frame needs its items at 30px or more and here it would
	 * leave them about 7px across — the site itself falls back to this list well
	 * before that width.
	 *
	 * The heading folds it away: a big log runs to thousands of pixels and would
	 * otherwise push the standings out of reach.
	 */
	private JPanel clogHeader;
	private JLabel clogTitle;
	private JLabel clogSummary;
	private JPanel clogContent;
	/** Survives a theme rebuild and a refresh, which both redraw the list. */
	private boolean clogCollapsed;

	/** Populated from the site, so a theme added there needs no plugin change. */
	private final JComboBox<BoardModels.Theme> themeBox = new JComboBox<>();

	/**
	 * The events a linked account belongs to. Hidden entirely until an account token
	 * is set, because without one the plugin has no idea who is playing and the event
	 * code in settings is the only way in.
	 */
	private final JComboBox<BoardModels.EventSummary> eventBox = new JComboBox<>();

	/**
	 * The logged-in character, once the client reports one. Used to pick the team you
	 * are actually on and to mark you in the roster — the one thing the panel knows
	 * that the website cannot.
	 */
	private String localPlayer;
	private final CardLayout cards = new CardLayout();
	private JPanel deck;
	private TileDetailPanel detail;
	/** Held so opening a tile can rewind it to the top. */
	private JScrollPane detailScroll;
	private ClogItemPanel clogDetail;
	private JScrollPane clogScroll;

	/** Not rebuilt with the rest: see {@link PrefsPanel}. */
	private final PrefsPanel prefs;
	/** Whether they are showing. Whatever was open underneath stays open. */
	private boolean prefsOpen;

	private BoardModels.Board current;
	/** Guards the team dropdown's listener while we repopulate it. */
	private boolean populating;
	/**
	 * Which tile the detail view is showing, or null when the grid is up. The
	 * refresh timer uses this to redraw an open tile in place instead of throwing
	 * the reader back to the board every minute.
	 */
	private Integer openTilePos;

	/**
	 * The collection-log item being looked at, by id, or null. Kept for the same
	 * reason as {@link #openTilePos}, and never set at the same time as it: only one
	 * card shows at once.
	 */
	private String openClogItemId;

	/** The full board in a window of its own, while it is open. Handed every board drawn here. */
	private BoardWindow popout;
	/** Where the window was when last closed, so reopening it puts it back. Kept for the session. */
	private Rectangle popoutBounds;

	/**
	 * @param siteUrl the address every request goes to. Always
	 *                {@link RsBingoConfig#SITE_URL} in the client; a parameter only so
	 *                the preview harness can render against a local copy of the site.
	 */
	RsBingoPanel(RsBingoApi api, TileImageCache images, RsBingoConfig config, String siteUrl,
				 Runnable onEventCodeChanged, Consumer<String> onTeamSelected,
				 Consumer<BoardModels.Theme> onThemeSelected, Consumer<String> onEventSelected,
				 Consumer<BoardModels.Board> onBoardLoaded, BiConsumer<String, String> onRemember,
				 ScreenshotSource screenshots)
	{
		super(false);
		this.api = api;
		this.images = images;
		this.config = config;
		this.siteUrl = siteUrl;
		this.onEventCodeChanged = onEventCodeChanged;
		this.onTeamSelected = onTeamSelected;
		this.onThemeSelected = onThemeSelected;
		this.onEventSelected = onEventSelected;
		this.onBoardLoaded = onBoardLoaded;
		this.onRemember = onRemember;
		this.screenshots = screenshots;

		this.prefs = new PrefsPanel(new PrefsPanel.Account()
		{
			@Override
			public void load(Consumer<Preferences.Page> onOk, Consumer<String> onError)
			{
				api.fetchPreferences(siteUrl, config.accountToken(), onOk, onError);
			}

			@Override
			public void save(Preferences changed, Consumer<Preferences> onOk, Consumer<String> onError)
			{
				api.savePreferences(siteUrl, config.accountToken(), changed, onOk, onError);
			}
		}, this::closePrefs, this::namePrefsButton);

		// Listeners are attached once, here. buildUi() runs again on every theme
		// change and must not add a second copy of any of them.
		teamBox.addActionListener(e ->
		{
			if (populating)
			{
				return;
			}
			final BoardModels.TeamSummary sel = (BoardModels.TeamSummary) teamBox.getSelectedItem();
			if (sel != null && sel.name != null)
			{
				// A deliberate team switch starts at the board, not on whichever tile
				// happened to be open for the previous team.
				openTilePos = null;
				openClogItemId = null;
				closePrefs();
				onTeamSelected.accept(sel.name);
				loadTeam(sel.name);
			}
		});

		eventBox.addActionListener(e ->
		{
			if (populating)
			{
				return;
			}
			final BoardModels.EventSummary sel = (BoardModels.EventSummary) eventBox.getSelectedItem();
			if (sel != null && sel.eventId != null && !sel.eventId.equalsIgnoreCase(eventCode()))
			{
				// Switching events invalidates the team saved for the previous one;
				// preferredTeam() falls back to the player's own team or the leader.
				openTilePos = null;
				openClogItemId = null;
				closePrefs();
				onEventSelected.accept(sel.eventId);
			}
		});

		themeBox.addActionListener(e ->
		{
			if (populating)
			{
				return;
			}
			final BoardModels.Theme sel = (BoardModels.Theme) themeBox.getSelectedItem();
			if (sel != null && sel.key != null && !sel.key.equals(config.theme()))
			{
				onThemeSelected.accept(sel);
			}
		});

		showEventNames(eventBox);
		buildUi();
	}

	/**
	 * Builds the panel's contents from the current palette.
	 *
	 * Called again whenever the theme changes. Swapping the whole panel out from
	 * under the navigation button worked, but collapsed the sidebar every time —
	 * rebuilding in place keeps the button, and the panel, exactly where they are.
	 */
	private void buildUi()
	{
		removeAll();

		setLayout(new BorderLayout());
		setBackground(Brand.BG_TILE);
		// The scroll bar has the right-hand margin to itself, and the left is as wide, so
		// everything in the panel shares one pair of edges.
		setBorder(BorderFactory.createEmptyBorder(8, Brand.SCROLLBAR, 0, 0));

		// ── controls: they stay put while everything below them scrolls ─────
		// Your own events first: this is the fastest way in when an account is linked.
		eventRow = picker("Event", eventBox);
		teamRow = picker("Team", teamBox);
		themeRow = picker("Theme", themeBox);
		showPickers();
		prefsButton = Brand.button("", Brand.TEXT_BRIGHT);
		prefsButton.setFont(FontManager.getRunescapeSmallFont());
		prefsButton.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
		prefsButton.setToolTipText("What you love, like or won't do, for the tiles suggested to you");
		prefsButton.addActionListener(e -> openPrefs());
		prefsButton.setVisible(linked());
		namePrefsButton();
		statusLabel.setForeground(Brand.TEXT_MAIN);
		statusLabel.setBorder(BorderFactory.createEmptyBorder(4, 2, 0, 2));
		statusLabel.setVisible(!statusLabel.getText().isEmpty());

		final JPanel controls = new JPanel(new StackLayout(4));
		controls.setBackground(Brand.BG_TILE);
		controls.setBorder(BorderFactory.createEmptyBorder(0, 0, 8, Brand.SCROLLBAR));
		for (JComponent c : new JComponent[]{eventRow, teamRow, themeRow, prefsButton, statusLabel})
		{
			controls.add(c);
		}

		summary = new SummaryCard(this::openPopout);
		summary.show(current);

		// ── board grid, then what the site shows around it ──────────────────
		grid.setBackground(Brand.BG_TILE);

		standingsHeading = Brand.sectionLabel("Standings");
		standingsWell = Brand.well();
		standings = Brand.section();
		standingsWell.add(standings);
		rosterHeading = Brand.sectionLabel("Team");
		rosterWell = Brand.well();
		roster = Brand.section();
		rosterWell.add(roster);

		pointsHeading = Brand.sectionLabel("Points");
		pointsWell = Brand.well();
		pointsBreakdown = Brand.section();
		pointsWell.add(pointsBreakdown);

		buildClogHeader();
		clogContent = Brand.section();
		clogHeader.setVisible(false);
		clogContent.setVisible(false);

		// Width first, then height: the board is as tall as its width makes it.
		final JPanel boardCard = new JPanel(new StackLayout(0));
		boardCard.setBackground(Brand.BG_TILE);

		// The log goes straight under the board: on the site it surrounds the board,
		// and under it is the nearest this width allows.
		for (JComponent c : new JComponent[]{summary, grid, clogHeader, clogContent, standingsHeading, standingsWell,
			rosterHeading, rosterWell, pointsHeading, pointsWell})
		{
			boardCard.add(c);
			if (c == summary)
			{
				boardCard.add(Box.createVerticalStrut(6));
			}
		}

		detail = new TileDetailPanel(images, config, siteUrl, submitter);
		detailScroll = scrolling(detail);
		clogDetail = new ClogItemPanel(images, config, siteUrl, submitter, this::openClogItem);
		clogScroll = scrolling(clogDetail);

		deck = new JPanel(cards);
		deck.setBackground(Brand.BG_TILE);
		// Every card scrolls: a 7x7 board and a long item checklist each outrun the
		// panel's height, and PluginPanel(false) provides no scrolling of its own.
		deck.add(scrolling(boardCard), CARD_BOARD);
		deck.add(underBack(this::closeTile, detailScroll), CARD_TILE);
		deck.add(underBack(this::closeClogItem, clogScroll), CARD_CLOG);
		prefs.redraw();
		deck.add(prefs, CARD_PREFS);

		add(controls, BorderLayout.NORTH);
		add(deck, BorderLayout.CENTER);

		showCard(CARD_BOARD);
		if (current == null)
		{
			clearLists();
		}
	}

	/** Puts a card up, unless the preferences are: a refresh must not take someone away from those. */
	private void showCard(String card)
	{
		cards.show(deck, prefsOpen ? CARD_PREFS : card);
	}

	private void openPrefs()
	{
		prefsOpen = true;
		showCard(CARD_PREFS);
		prefs.load();
	}

	/** Back to what was there before. Ratings not saved yet are kept for next time. */
	private void closePrefs()
	{
		prefsOpen = false;
		showCard(openTilePos != null ? CARD_TILE : openClogItemId != null ? CARD_CLOG : CARD_BOARD);
	}

	/** The button that opens them, which says when some are waiting to be saved. */
	private void namePrefsButton()
	{
		prefsButton.setText(prefs.unsaved() ? "My preferences (not saved)" : "My preferences");
	}

	private boolean linked()
	{
		return config.accountToken() != null && !config.accountToken().trim().isEmpty();
	}

	/** The account token was set, replaced or taken out. */
	void accountChanged()
	{
		SwingUtilities.invokeLater(() ->
		{
			prefs.forget();
			prefsButton.setVisible(linked());
			if (prefsOpen)
			{
				closePrefs();
			}
			revalidate();
			repaint();
		});
	}

	/** No event: no headings over empty boxes, and nothing of the last one's. */
	private void clearLists()
	{
		buildStandings(new BoardModels.Board(), null);
		buildRoster(null);
		buildPoints(null);
		buildClog(null);
	}

	/**
	 * Files submissions on behalf of the tile view.
	 *
	 * Gating lives here because this is what knows the roster: the logged-in
	 * character must be on the team currently being viewed. Viewing another team's
	 * board offers no submit controls at all, since a submission is recorded against
	 * a team and filing one for a team you are not on would simply be wrong.
	 */
	private final TileDetailPanel.Submitter submitter = new TileDetailPanel.Submitter()
	{
		@Override
		public String submittingAs()
		{
			if (localPlayer == null || current == null || current.team == null)
			{
				return null;
			}
			final BoardModels.TeamSummary team = teamNamed(current, current.team);
			if (team == null)
			{
				return null;
			}
			for (String player : team.players)
			{
				if (TeamChatIcons.sameName(localPlayer, player))
				{
					// Return the roster's spelling: submit_item.php matches it exactly.
					return player;
				}
			}
			return null;
		}

		@Override
		public boolean canSubmit()
		{
			// Being on the team is the whole authorisation. The codeword is only
			// stamped onto the screenshot, so a withheld one must not block anyone.
			return submittingAs() != null;
		}

		@Override
		public void submit(BoardModels.BoardTile tile, BoardModels.SubmitOption option,
						   Consumer<String> onStatus)
		{
			final String as = submittingAs();
			if (as == null || current == null)
			{
				onStatus.accept("You are not on this team.");
				return;
			}

			final BoardModels.Board board = current;
			captureAndSend(board, as, option.label, onStatus, filed -> { },
				(png, onOk, onError) -> api.submitItem(siteUrl, board.eventId,
					board.team, as, tile.pos, tile.id, option, png, onOk, onError));
		}

		@Override
		public void submitClog(BoardModels.ClogItem item, BoardModels.ClogGroup group,
							   Consumer<String> onStatus, Consumer<Boolean> onDone)
		{
			final String as = submittingAs();
			if (as == null || current == null || item.id == null)
			{
				onStatus.accept("You are not on this team.");
				onDone.accept(false);
				return;
			}

			// Named as the site's submission form names it, set first, so the reviewer
			// sees "CoX: Twisted bow" on the screenshot rather than a bare item.
			final String label = group == null || group.solo || group.name == null || group.name.isEmpty()
				? item.displayName()
				: (group.name + ": " + item.displayName());

			final BoardModels.Board board = current;
			captureAndSend(board, as, label, onStatus, onDone,
				(png, onOk, onError) -> api.submitClogItem(siteUrl, board.eventId,
					board.team, as, item.id, png, onOk, onError));
		}
	};

	/**
	 * What the pop-out asks of this panel. Its dropdowns are given these very lists, so a
	 * pick in either place is a pick in both and is acted on once, by the listeners the
	 * constructor puts on this panel's own.
	 */
	private final BoardWindow.Host popoutHost = new BoardWindow.Host()
	{
		@Override
		public ComboBoxModel<BoardModels.EventSummary> events()
		{
			return eventBox.getModel();
		}

		@Override
		public ComboBoxModel<BoardModels.TeamSummary> teams()
		{
			return teamBox.getModel();
		}

		@Override
		public ComboBoxModel<BoardModels.Theme> themes()
		{
			return themeBox.getModel();
		}

		@Override
		public void refresh()
		{
			refreshCurrentTeam();
		}

		@Override
		public void remember(String key, String value)
		{
			onRemember.accept(key, value);
		}

		@Override
		public void browse(String url)
		{
			LinkBrowser.browse(url);
		}
	};

	/** The upload half of a submission, once the screenshot is in hand. */
	private interface Upload
	{
		void send(byte[] png, Runnable onOk, Consumer<String> onError);
	}

	/**
	 * Screenshot, stamp, upload, then refetch the board so the item shows its pending
	 * "?" at once.
	 *
	 * The frame arrives on the client thread; everything after it is network work,
	 * and the callbacks have to land back on the EDT. The board is captured up front
	 * so a refresh landing mid-upload cannot change which event the stamp names.
	 */
	private void captureAndSend(BoardModels.Board board, String as, String label,
								Consumer<String> onStatus, Consumer<Boolean> onDone, Upload upload)
	{
		screenshots.capture(frame ->
		{
			final byte[] png = ProofShot.stamp(frame, board.name, codeword(), as, label);
			if (png == null)
			{
				SwingUtilities.invokeLater(() ->
				{
					onStatus.accept("Could not capture the screen.");
					onDone.accept(false);
				});
				return;
			}

			SwingUtilities.invokeLater(() -> onStatus.accept("Uploading…"));
			upload.send(png,
				() -> SwingUtilities.invokeLater(() ->
				{
					onStatus.accept("Submitted - awaiting review.");
					onDone.accept(true);
					refreshCurrentTeam();
				}),
				error -> SwingUtilities.invokeLater(() ->
				{
					onStatus.accept(error);
					onDone.accept(false);
				}));
		});
	}

	/** The event's codeword, once the site has released it. */
	private String codeword()
	{
		if (current == null || current.codeword == null || current.codeword.trim().isEmpty())
		{
			return null;
		}
		return current.codeword.trim();
	}

	/** A dropdown with its name beside it. */
	private static JPanel picker(String name, JComboBox<?> box)
	{
		box.setPreferredSize(new Dimension(10, 24));
		Brand.dropdown(box);
		box.setFont(FontManager.getRunescapeSmallFont());
		box.getAccessibleContext().setAccessibleName(name);

		final JLabel label = new JLabel(name.toUpperCase());
		label.setFont(FontManager.getRunescapeSmallFont());
		label.setForeground(Brand.TEXT_DIM);
		// One width for all of them, so the dropdowns line up.
		label.setPreferredSize(new Dimension(36, 24));

		final JPanel row = new JPanel(new BorderLayout(4, 0));
		row.setOpaque(false);
		row.setBorder(BorderFactory.createEmptyBorder(0, 2, 0, 0));
		row.add(label, BorderLayout.WEST);
		row.add(box, BorderLayout.CENTER);
		return row;
	}

	/** A dropdown with nothing in it is left out. */
	private void showPickers()
	{
		eventRow.setVisible(eventBox.getItemCount() > 0);
		teamRow.setVisible(teamBox.getItemCount() > 0);
		themeRow.setVisible(themeBox.getItemCount() > 0);
	}

	/**
	 * Events by name, with their codes in the tooltips. Beside the name there was no room
	 * for one: it pushed the name into an ellipsis and was cut short itself. It is still
	 * shown for events that share a name, which nothing else tells apart.
	 */
	static void showEventNames(JComboBox<BoardModels.EventSummary> box)
	{
		final javax.swing.ListCellRenderer<? super BoardModels.EventSummary> usual = box.getRenderer();
		box.setRenderer((list, event, index, selected, focused) ->
		{
			final java.awt.Component c = usual.getListCellRendererComponent(list, event, index, selected, focused);
			if (event != null && c instanceof JLabel)
			{
				((JLabel) c).setToolTipText("Event code: " + event.eventId);
				if (event.name != null && !event.name.isEmpty() && !sharesItsName(box, event))
				{
					((JLabel) c).setText(event.name);
				}
			}
			return c;
		});
		box.addItemListener(e ->
		{
			final BoardModels.EventSummary event = (BoardModels.EventSummary) box.getSelectedItem();
			box.setToolTipText(event == null ? null : "Event code: " + event.eventId);
		});
	}

	private static boolean sharesItsName(JComboBox<BoardModels.EventSummary> box, BoardModels.EventSummary event)
	{
		for (int i = 0; i < box.getItemCount(); i++)
		{
			final BoardModels.EventSummary other = box.getItemAt(i);
			if (other != event && event.name.equals(other.name))
			{
				return true;
			}
		}
		return false;
	}

	/**
	 * Repaints the panel in the newly applied palette and redraws whatever it was
	 * showing, so a theme change costs no network round trip.
	 */
	void reskin()
	{
		SwingUtilities.invokeLater(() ->
		{
			final BoardModels.Board showing = current;
			buildUi();
			revalidate();
			repaint();
			if (popout != null)
			{
				popout.reskin();
			}

			if (showing == null)
			{
				return;
			}

			// A board with no team is the event summary: teams and standings, no
			// tiles. Redrawing that through showBoard paints an empty grid and
			// "0/0 tiles" over whatever was there. It happens on first open, where
			// the themes arrive between the summary and the team's board, and it
			// used to stick, because the refresh timer had no team to re-fetch.
			// Going back through showEvent picks a team and asks for its board.
			if (showing.team == null)
			{
				showEvent(showing);
				return;
			}

			showBoard(showing);
		});
	}

	static JScrollPane scrolling(JComponent content)
	{
		final JScrollPane sp = new JScrollPane(new VerticalContent(content),
			ScrollPaneConstants.VERTICAL_SCROLLBAR_ALWAYS,
			ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
		sp.setVerticalScrollBar(new SlimScrollBar());
		sp.setBorder(BorderFactory.createEmptyBorder());
		sp.getViewport().setBackground(Brand.BG_TILE);
		sp.setBackground(Brand.BG_TILE);
		return sp;
	}

	/**
	 * The way back to the board, to go above a list that scrolls so it is in reach from
	 * anywhere in it.
	 *
	 * Outlined in the accent rather than the border colour: it is the only way out, and
	 * against BG_WELL a border-coloured outline is nearly the same value as the panel behind
	 * it, so the control read as a caption strip rather than something to press.
	 */
	static JPanel backRow(Runnable onBack)
	{
		final JButton back = Brand.button("< Back to board", Brand.TEXT_BRIGHT);
		back.setFont(Brand.bold(14f));
		back.addActionListener(e -> onBack.run());

		final JPanel row = new JPanel(new StackLayout(0));
		row.setBackground(Brand.BG_TILE);
		// In line with what scrolls, which stops short of its scroll bar.
		row.setBorder(BorderFactory.createEmptyBorder(0, 0, 6, Brand.SCROLLBAR));
		row.add(back);
		return row;
	}

	/** Something that scrolls, under a way back that does not. */
	static JPanel underBack(Runnable onBack, JScrollPane scroll)
	{
		final JPanel view = new JPanel(new BorderLayout());
		view.setBackground(Brand.BG_TILE);
		view.add(backRow(onBack), BorderLayout.NORTH);
		view.add(scroll, BorderLayout.CENTER);
		return view;
	}

	/**
	 * Scrolled content that takes the viewport's width instead of its own preferred
	 * width.
	 *
	 * Without this a plain panel keeps whatever width its widest child asked for,
	 * and since there is no horizontal scrollbar the overflow is simply cut off —
	 * tag lists and descriptions lost their right-hand edge mid-word.
	 */
	private static class VerticalContent extends JPanel implements Scrollable
	{
		VerticalContent(JComponent view)
		{
			// Content keeps its natural height and scrolls, rather than being stretched
			// down the panel.
			setLayout(new StackLayout(0));
			setBackground(Brand.BG_TILE);
			add(view);
		}

		/**
		 * The viewport asks how tall this is before giving it the width that decides it, and
		 * the answer used to be for the last width it had. So it looks that up itself.
		 */
		@Override
		public Dimension getPreferredSize()
		{
			final java.awt.Container viewport = getParent();
			if (viewport != null && viewport.getWidth() > 0 && viewport.getWidth() != getWidth())
			{
				setSize(viewport.getWidth(), getHeight());
			}
			return super.getPreferredSize();
		}

		@Override
		public Dimension getPreferredScrollableViewportSize()
		{
			return getPreferredSize();
		}

		@Override
		public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction)
		{
			return 16;
		}

		@Override
		public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction)
		{
			return visible.height;
		}

		@Override
		public boolean getScrollableTracksViewportWidth()
		{
			return true;
		}

		@Override
		public boolean getScrollableTracksViewportHeight()
		{
			return false;
		}
	}

	/**
	 * The event being viewed. Read from the config rather than a field in the panel:
	 * the code is a setting, not board data, and having it in both places meant the
	 * panel's copy could overwrite one typed into RuneLite's settings.
	 */
	private String eventCode()
	{
		final String code = config.eventCode();
		return code == null ? "" : code.trim().toUpperCase();
	}

	void setStatus(String text)
	{
		SwingUtilities.invokeLater(() ->
		{
			say(text);
			if (popout != null)
			{
				popout.setStatus(text);
			}
		});
	}

	/** The panel's own line, without the pop-out's. */
	private void say(String text)
	{
		Brand.setWrapped(statusLabel, text == null ? "" : text);
		statusLabel.setVisible(text != null && !text.isEmpty());
		revalidate();
	}

	/** Event summary + team list; selects a team and loads its board. */
	void showEvent(BoardModels.Board board)
	{
		SwingUtilities.invokeLater(() ->
		{
			current = board;
			openTilePos = null;
			openClogItemId = null;
			onBoardLoaded.accept(board);
			// Only until its team's board is asked for, below, if it has a team at all.
			say(board.teams.isEmpty() ? "This event has no teams yet." : "");

			populating = true;
			teamBox.removeAllItems();
			for (BoardModels.TeamSummary t : board.teams)
			{
				teamBox.addItem(t);
			}

			// Prefer the team last viewed, so reopening the client lands where you
			// left off rather than on whoever is top of the table today.
			final BoardModels.TeamSummary preferred = preferredTeam(board);
			if (preferred != null)
			{
				teamBox.setSelectedItem(preferred);
			}
			populating = false;
			showPickers();

			buildStandings(board, preferred == null ? null : preferred.name);
			buildRoster(preferred);
			buildPoints(null);
			buildClog(null);
			summary.show(board);

			clearGrid();
			grid.revalidate();
			grid.repaint();
			showCard(CARD_BOARD);

			if (preferred != null && preferred.name != null)
			{
				loadTeam(preferred.name);
			}
		});
	}

	/** Every team, ranked, with the one being viewed picked out. */
	private void buildStandings(BoardModels.Board board, String viewing)
	{
		standings.removeAll();
		final boolean any = !board.teams.isEmpty();
		standingsHeading.setVisible(any);
		standingsWell.setVisible(any);

		int rank = 0;
		for (BoardModels.TeamSummary team : board.teams)
		{
			rank++;
			final boolean mine = team.name != null && team.name.equalsIgnoreCase(viewing);
			standings.add(Brand.valueRow(
				rank + ". " + (team.name == null ? "" : team.name),
				String.valueOf(team.points),
				mine ? Brand.TEXT_BRIGHT : Brand.TEXT_DIM,
				mine ? Brand.ACCENT : Brand.TEXT_MAIN,
				mine ? picked() : null));
		}
	}

	/** Behind the row that is yours: the team being viewed, and your own name on it. */
	private static java.awt.Color picked()
	{
		return Brand.blend(Brand.BG_WELL, Brand.ACCENT, 0.28f);
	}

	/**
	 * Where the team's total came from, itemised as the website's points tooltip
	 * does it: tile points, each line bonus that applies, the collection-log bonus,
	 * a total, then the per-tile contributions.
	 *
	 * The server sends this already summed and sorted, so nothing here re-derives a
	 * number that appears elsewhere in the panel.
	 */
	private void buildPoints(BoardModels.Points points)
	{
		pointsBreakdown.removeAll();

		final boolean any = points != null;
		pointsHeading.setVisible(any);
		pointsWell.setVisible(any);
		if (!any)
		{
			return;
		}

		pointsBreakdown.add(pointsRow("Tile pts", Text.thousands(points.tilePts), false));

		// Off Showdown the site names the count of completed lines rather than a flat
		// bonus, because two completed rows pay twice.
		if (points.rowPts != 0)
		{
			pointsBreakdown.add(pointsRow(points.isShowdown ? "Row bonus" : "Rows (x" + points.rows + ")",
				"+" + Text.thousands(points.rowPts), false));
		}
		if (points.colPts != 0)
		{
			pointsBreakdown.add(pointsRow(points.isShowdown ? "Col bonus" : "Cols (x" + points.cols + ")",
				"+" + Text.thousands(points.colPts), false));
		}
		if (points.diagPts != 0)
		{
			pointsBreakdown.add(pointsRow(points.isShowdown ? "Diag bonus" : "Diags (x" + points.diags + ")",
				"+" + Text.thousands(points.diagPts), false));
		}
		// With log items on the event, "Coll. Log" alone would not say which of the
		// log's scores it is; the site splits it into slots, items and sets.
		if (points.hasClogItems())
		{
			if (points.clogSlotPts() != 0)
			{
				pointsBreakdown.add(pointsRow("Log slots", "+" + Text.thousands(points.clogSlotPts()), false));
			}
			pointsBreakdown.add(pointsRow("Log items (" + points.clogItemsDone + "/" + points.clogItemsTotal + ")",
				"+" + Text.thousands(points.clogItemPts), false));
			if (points.clogSetPts != 0)
			{
				pointsBreakdown.add(pointsRow("Log sets (x" + points.clogSetsDone + ")",
					"+" + Text.thousands(points.clogSetPts), false));
			}
		}
		else if (points.clogPts != 0)
		{
			pointsBreakdown.add(pointsRow("Coll. Log", "+" + Text.thousands(points.clogPts), false));
		}

		// The site prints a total only when something was added to the tile points;
		// otherwise the total is the line above it and says nothing new.
		if (points.hasBonuses())
		{
			pointsBreakdown.add(Box.createVerticalStrut(2));
			pointsBreakdown.add(pointsRow("Total", Text.thousands(points.total), true));
		}

		if (!points.tiles.isEmpty())
		{
			pointsBreakdown.add(Box.createVerticalStrut(6));
			final JLabel caption = new JLabel("Tile breakdown");
			caption.setFont(FontManager.getRunescapeSmallFont());
			caption.setForeground(Brand.TEXT_DIM);
			caption.setAlignmentX(LEFT_ALIGNMENT);
			caption.setBorder(BorderFactory.createEmptyBorder(0, 0, 2, 0));
			pointsBreakdown.add(caption);

			for (BoardModels.PointsTile tile : points.tiles)
			{
				pointsBreakdown.add(Brand.valueRow(
					tile.label == null ? "" : tile.label,
					Text.thousands(tile.pts),
					Brand.TEXT_DIM, Brand.TEXT_MAIN, null));
			}
		}
	}

	private JPanel pointsRow(String label, String value, boolean total)
	{
		return Brand.valueRow(label, value,
			total ? Brand.TEXT_BRIGHT : Brand.TEXT_MAIN,
			total ? Brand.TEXT_BRIGHT : Brand.ACCENT,
			null);
	}

	/**
	 * Who is on the selected team: the logged-in character first, then everyone else two to
	 * a row. One to a row, a clan's team ran to a thousand pixels and buried the points.
	 */
	private void buildRoster(BoardModels.TeamSummary team)
	{
		roster.removeAll();
		final boolean any = team != null && !team.players.isEmpty();
		rosterHeading.setVisible(any);
		rosterWell.setVisible(any);

		if (!any)
		{
			return;
		}

		rosterHeading.setText(("Team (" + team.players.size() + ")").toUpperCase());

		final JPanel others = new JPanel(new GridLayout(0, 2, Brand.ROW_GAP, 0));
		others.setOpaque(false);
		others.setAlignmentX(LEFT_ALIGNMENT);
		for (String player : team.players)
		{
			if (!TeamChatIcons.sameName(localPlayer, player))
			{
				others.add(name(player, Brand.TEXT_MAIN));
				continue;
			}
			// Marked with a filled row rather than by colour alone. The accent is not
			// reliably brighter than the body text: on Slate the text is near-white
			// (#dcddde) and the accent is a mid blue (#7289da), so the highlighted
			// name came out *dimmer* than everyone else's. A background reads as
			// "this one" whatever hue a theme picks.
			final JLabel you = name(player + "  (you)", Brand.TEXT_BRIGHT);
			you.setOpaque(true);
			you.setBackground(picked());
			you.setMaximumSize(new Dimension(Integer.MAX_VALUE, you.getPreferredSize().height));
			roster.add(you);
			roster.add(Box.createVerticalStrut(2));
		}
		roster.add(others);
	}

	/** One name. Game names fit; anything longer an organiser typed is cut short, with the rest in the tooltip. */
	private static JLabel name(String text, java.awt.Color colour)
	{
		final JLabel l = new JLabel(text);
		l.putClientProperty("html.disable", Boolean.TRUE);
		l.setFont(FontManager.getRunescapeSmallFont());
		l.setForeground(colour);
		l.setBorder(BorderFactory.createEmptyBorder(2, 4, 2, 0));
		if (text.length() > 14)
		{
			l.setToolTipText(Text.escape(text));
		}
		return l;
	}

	private static BoardModels.TeamSummary teamNamed(BoardModels.Board board, String name)
	{
		for (BoardModels.TeamSummary t : board.teams)
		{
			if (t.name != null && t.name.equalsIgnoreCase(name))
			{
				return t;
			}
		}
		return null;
	}

	/**
	 * Whether the dropdown already holds exactly this list, in this order.
	 *
	 * Compares the label the dropdown actually draws, so a renamed event counts as a
	 * change — the code alone would miss it and leave the old name on screen.
	 */
	private boolean sameEvents(BoardModels.EventList list)
	{
		final List<String> showing = new ArrayList<>();
		for (int i = 0; i < eventBox.getItemCount(); i++)
		{
			showing.add(eventBox.getItemAt(i).toString());
		}
		return sameEventLabels(showing, list);
	}

	/** The comparison itself, free of Swing so it can be exercised directly. */
	static boolean sameEventLabels(List<String> showing, BoardModels.EventList list)
	{
		if (list == null || list.events.size() != showing.size())
		{
			return false;
		}
		for (int i = 0; i < showing.size(); i++)
		{
			if (!showing.get(i).equals(list.events.get(i).toString()))
			{
				return false;
			}
		}
		return true;
	}

	/**
	 * Offers the linked account's events in the panel's dropdown, selecting whichever
	 * one is currently loaded. Hidden when the account has no events, rather than
	 * showing an empty control.
	 */
	void setMyEvents(BoardModels.EventList list)
	{
		SwingUtilities.invokeLater(() ->
		{
			// Rebuilt only when it would actually read differently. This is polled on
			// the refresh cycle so a newly created event turns up on its own, and on
			// almost every one of those the answer is the same list as last time —
			// tearing the dropdown down regardless would shut it in the face of
			// anyone who happened to have it open at the time.
			if (sameEvents(list))
			{
				return;
			}

			populating = true;
			eventBox.removeAllItems();

			final String loaded = eventCode();
			for (BoardModels.EventSummary event : list.events)
			{
				eventBox.addItem(event);
				if (event.eventId != null && event.eventId.equalsIgnoreCase(loaded))
				{
					eventBox.setSelectedItem(event);
				}
			}
			// Nothing loaded yet: open the first event rather than asking for a code
			// the dropdown is already holding. Linking an account is meant to replace
			// typing codes, and an empty board next to a full list of your own events
			// is the plugin withholding something it plainly has.
			BoardModels.EventSummary autoSelect = null;
			if ((loaded == null || loaded.trim().isEmpty()) && !list.events.isEmpty())
			{
				autoSelect = list.events.get(0);
				eventBox.setSelectedItem(autoSelect);
			}
			populating = false;

			showPickers();
			revalidate();
			repaint();

			// Outside the populating guard: this writes the code to the config, which
			// is what actually loads the board.
			if (autoSelect != null && autoSelect.eventId != null)
			{
				onEventSelected.accept(autoSelect.eventId);
			}
		});
	}

	/**
	 * Offers the site's themes in the panel's dropdown, selecting the saved one.
	 * Called once the list arrives; until then the switcher stays hidden rather than
	 * showing an empty control.
	 */
	void setThemes(BoardModels.ThemeList list)
	{
		SwingUtilities.invokeLater(() ->
		{
			populating = true;
			themeBox.removeAllItems();

			final String saved = config.theme() == null || config.theme().isEmpty()
				? list.defaultKey
				: config.theme();

			for (BoardModels.Theme theme : list.themes)
			{
				themeBox.addItem(theme);
				if (theme.key != null && theme.key.equals(saved))
				{
					themeBox.setSelectedItem(theme);
				}
			}
			populating = false;

			showPickers();
			revalidate();
		});
	}

	/**
	 * Tells the panel which character is logged in, so it can pick that player's team
	 * and mark them in the roster. Safe to call before a board has loaded.
	 */
	void setLocalPlayer(String name)
	{
		SwingUtilities.invokeLater(() ->
		{
			if (name == null || name.equals(localPlayer))
			{
				return;
			}
			localPlayer = name;

			// Redraw everything this feeds, not just the roster: the name decides
			// whether the open tile offers submit controls, and it usually arrives a
			// tick or two after a board is already on screen. No refetch — this
			// redraws the board already held.
			if (current != null)
			{
				showBoard(current);
			}
		});
	}

	private BoardModels.TeamSummary preferredTeam(BoardModels.Board board)
	{
		if (board.teams.isEmpty())
		{
			return null;
		}

		// An explicit choice wins; it is the one thing the user actually asked for.
		final String saved = config.selectedTeam() == null ? "" : config.selectedTeam().trim();
		if (!saved.isEmpty())
		{
			final BoardModels.TeamSummary chosen = teamNamed(board, saved);
			if (chosen != null)
			{
				return chosen;
			}
		}

		// Otherwise the team the logged-in character is actually on, which is almost
		// always the one they want and saves them hunting through the dropdown.
		if (localPlayer != null)
		{
			for (BoardModels.TeamSummary t : board.teams)
			{
				for (String player : t.players)
				{
					if (TeamChatIcons.sameName(localPlayer, player))
					{
						return t;
					}
				}
			}
		}

		return board.teams.get(0);
	}

	/** A team's board. */
	void showBoard(BoardModels.Board board)
	{
		SwingUtilities.invokeLater(() ->
		{
			current = board;
			onBoardLoaded.accept(board);

			say("");
			summary.show(board);
			buildStandings(board, board.team);
			buildRoster(teamNamed(board, board.team));
			buildPoints(board.points);
			buildClog(board);

			final int cols = Math.max(1, board.cols);
			final int rows = Math.max(1, board.rows);

			// Square cells at any board size.
			//
			// The cells divide the width they are given, whatever they would prefer, and
			// the height follows from it. A floor on their size used to make a 9x9 board
			// want more height than its width gave it, and its cells came out 20x24.
			// Small cells on the largest boards are unavoidable in a panel this narrow.
			gridBoard = board;
			gridCols = cols;
			gridRows = rows;
			grid.removeAll();
			grid.setLayout(new EvenGrid(cols, CELL_GAP));
			// Room for a region outline on an edge tile, which sits outside the cell. A
			// board without them goes right to the edges of the cards around it.
			gridPad = board.hasRegions() ? REGION_PAD : 0;
			grid.setBorder(BorderFactory.createEmptyBorder(gridPad, gridPad, gridPad, gridPad));
			// Sizes come from the overrides on the field; setting them here would pin
			// the grid to a width it may not be given.
			grid.setPreferredSize(null);
			grid.setMaximumSize(null);

			// Only a hint for the cells' preferred size, which nothing holds them to.
			final int cell = (int) EvenGrid.cell(GRID_WIDTH - gridPad * 2, cols, CELL_GAP);
			for (BoardModels.BoardTile tile : board.board)
			{
				grid.add(new TileCell(tile, board, images, config, siteUrl, cell,
					() -> openTile(tile, board)));
			}
			grid.revalidate();
			grid.repaint();

			// A refresh landing while a tile is open should update that tile, not
			// yank the reader back to the grid.
			final BoardModels.BoardTile open = findTile(board, openTilePos);
			final BoardModels.ClogItem openItem = board.hasClog() ? board.clog.item(openClogItemId) : null;
			if (open != null)
			{
				openClogItemId = null;
				detail.show(open, board);

				// Show the card as well as filling it. On a refresh the tile card is
				// already up so this changes nothing, but a theme change rebuilds the
				// deck from scratch and it comes back showing the board — the detail
				// was being updated behind a grid the reader had not asked for.
				showCard(CARD_TILE);
			}
			else if (openItem != null)
			{
				openTilePos = null;
				clogDetail.show(openItem, board.clog.groupOf(openClogItemId), board);
				showCard(CARD_CLOG);
			}
			else
			{
				// Also where an item removed by the organiser while open lands.
				openTilePos = null;
				openClogItemId = null;
				showCard(CARD_BOARD);
			}

			if (popout != null)
			{
				popout.showBoard(board);
			}
		});
	}

	/**
	 * Open the full board in its own window, or bring it forward if it is already
	 * open. Sized to the screen the client is on and centred over it the first time;
	 * after that it goes back wherever it was last closed.
	 */
	private void openPopout()
	{
		if (popout != null)
		{
			popout.setExtendedState(popout.getExtendedState() & ~java.awt.Frame.ICONIFIED);
			popout.toFront();
			popout.requestFocus();
			return;
		}

		final BoardWindow window = buildPopout();
		window.addWindowListener(new java.awt.event.WindowAdapter()
		{
			@Override
			public void windowClosed(java.awt.event.WindowEvent e)
			{
				popoutBounds = window.getBounds();
				if (popout == window)
				{
					popout = null;
				}
			}
		});

		if (popoutBounds != null)
		{
			window.setBounds(popoutBounds);
		}
		else
		{
			final java.awt.GraphicsConfiguration gc = getGraphicsConfiguration();
			final Rectangle screen = gc == null
				? new Rectangle(0, 0, 1280, 900)
				: gc.getBounds();
			final java.awt.Insets taskbar = gc == null
				? new java.awt.Insets(0, 0, 0, 0)
				: java.awt.Toolkit.getDefaultToolkit().getScreenInsets(gc);
			final int usableW = screen.width - taskbar.left - taskbar.right;
			final int usableH = screen.height - taskbar.top - taskbar.bottom;
			// Roughly square board area, plus the detail column.
			final int h = Math.max(480, Math.min(1000, usableH - 80));
			final int w = Math.max(640, Math.min(usableW - 80, h + Brand.PANEL_WIDTH));
			window.setSize(w, h);
			window.setLocationRelativeTo(SwingUtilities.getWindowAncestor(this));
		}

		popout = window;
		window.setVisible(true);
	}

	/** The window as it opens, on the board being shown. Apart from opening it, so it can be drawn without. */
	BoardWindow buildPopout()
	{
		final BoardWindow window = new BoardWindow(images, config, siteUrl, submitter, popoutHost);
		if (current != null && current.team != null)
		{
			window.showBoard(current);
		}
		return window;
	}

	/** Close the pop-out, if open. For the plugin's shutdown and for a cleared event. */
	void closePopout()
	{
		SwingUtilities.invokeLater(() ->
		{
			if (popout != null)
			{
				popout.dispose();
				popout = null;
			}
		});
	}

	/** The heading row: a fold arrow and the title on the left, the tally on the right. */
	private void buildClogHeader()
	{
		clogTitle = new JLabel("COLLECTION LOG");
		clogTitle.setFont(FontManager.getRunescapeSmallFont());
		clogTitle.setForeground(Brand.ACCENT);
		clogTitle.setIconTextGap(5);

		clogSummary = new JLabel();
		clogSummary.setFont(FontManager.getRunescapeSmallFont());
		clogSummary.setForeground(Brand.TEXT_DIM);

		clogHeader = new JPanel(new BorderLayout(Brand.ROW_GAP, 0))
		{
			@Override
			public Dimension getMaximumSize()
			{
				return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
			}
		};
		clogHeader.setOpaque(false);
		// The section labels' own spacing, so this reads as one of them.
		clogHeader.setBorder(BorderFactory.createEmptyBorder(10, Brand.PAD - 2, 4, Brand.PAD - 2));
		clogHeader.add(clogTitle, BorderLayout.WEST);
		clogHeader.add(clogSummary, BorderLayout.EAST);
		clogHeader.setCursor(new java.awt.Cursor(java.awt.Cursor.HAND_CURSOR));
		clogHeader.setToolTipText("Show or hide the collection log");
		clogHeader.addMouseListener(new java.awt.event.MouseAdapter()
		{
			@Override
			public void mouseClicked(java.awt.event.MouseEvent e)
			{
				clogCollapsed = !clogCollapsed;
				buildClog(current);
			}
		});
	}

	/**
	 * The collection log, as the site lists it under the board on a narrow screen:
	 * one card per boss or raid with its tally, then the single items pooled in one
	 * "Other items" card.
	 *
	 * Folded, the cards are not built at all — on a 259-item log that is most of
	 * what a refresh would otherwise redraw.
	 */
	private void buildClog(BoardModels.Board board)
	{
		clogContent.removeAll();

		final boolean any = board != null && board.hasClog();
		clogHeader.setVisible(any);
		clogContent.setVisible(any && !clogCollapsed);
		if (!any)
		{
			clogContent.revalidate();
			return;
		}

		final BoardModels.Clog log = board.clog;
		clogTitle.setIcon(new FoldArrow(!clogCollapsed));
		clogSummary.setText(log.itemsDone + "/" + log.itemsTotal + "  ·  " + Text.thousands(log.total) + " pts");

		if (!clogCollapsed)
		{
			for (BoardModels.ClogGroup group : log.sets())
			{
				clogContent.add(clogCard(log, group.name, group.items, group, group.done, group.complete));
				clogContent.add(Box.createVerticalStrut(4));
			}

			final List<BoardModels.ClogItem> singles = log.singles();
			if (!singles.isEmpty())
			{
				int done = 0;
				for (BoardModels.ClogItem it : singles)
				{
					if (it.obtained())
					{
						done++;
					}
				}
				clogContent.add(clogCard(log, "Other items", singles, null, done, false));
			}
		}

		clogContent.revalidate();
		clogContent.repaint();
	}

	/**
	 * One set's card: its name and tally, then its items. A finished set takes the
	 * completed border, as the site marks it.
	 *
	 * @param group null for the pooled single items, whose own groups are looked up
	 *              per item so each cell's tooltip and detail view are still right
	 */
	private JPanel clogCard(BoardModels.Clog log, String name, List<BoardModels.ClogItem> items,
							BoardModels.ClogGroup group, int done, boolean complete)
	{
		final JPanel card = new Brand.RoundedPanel(Brand.BG_WELL, complete ? Brand.COMPLETED : Brand.BORDER);
		card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
		card.setBorder(BorderFactory.createEmptyBorder(4, Brand.PAD + 2, 6, Brand.PAD + 2));
		card.setAlignmentX(LEFT_ALIGNMENT);

		final JPanel head = Brand.valueRow(name == null ? "" : name, done + "/" + items.size(),
			complete ? Brand.COMPLETED : Brand.TEXT_MAIN, complete ? Brand.COMPLETED : Brand.ACCENT, null);
		// The row's own side padding would inset the name from the cells beneath it.
		head.setBorder(BorderFactory.createEmptyBorder(0, 0, 4, 0));
		card.add(head);

		final List<ClogCell> cells = new ArrayList<>();
		for (BoardModels.ClogItem it : items)
		{
			final BoardModels.ClogGroup owner = group != null ? group : log.groupOf(it.id);
			cells.add(new ClogCell(it, owner, images, config, siteUrl, false, clicked -> openClogItem(clicked.id)));
		}
		card.add(ClogCell.grid(cells, GRID_WIDTH - (Brand.PAD + 2) * 2));
		return card;
	}

	/** A small triangle, pointing down while the section is open. Drawn, because the
	 *  RuneScape fonts carry no arrow glyphs. */
	static class FoldArrow implements javax.swing.Icon
	{
		private final boolean open;

		FoldArrow(boolean open)
		{
			this.open = open;
		}

		@Override
		public void paintIcon(java.awt.Component c, Graphics graphics, int x, int y)
		{
			final Graphics2D g = (Graphics2D) graphics.create();
			try
			{
				g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
				g.setColor(Brand.ACCENT);
				final java.awt.Polygon p = new java.awt.Polygon();
				if (open)
				{
					p.addPoint(x, y + 2);
					p.addPoint(x + 8, y + 2);
					p.addPoint(x + 4, y + 7);
				}
				else
				{
					p.addPoint(x + 2, y);
					p.addPoint(x + 7, y + 4);
					p.addPoint(x + 2, y + 8);
				}
				g.fillPolygon(p);
			}
			finally
			{
				g.dispose();
			}
		}

		@Override
		public int getIconWidth()
		{
			return 8;
		}

		@Override
		public int getIconHeight()
		{
			return 9;
		}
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

	private void openTile(BoardModels.BoardTile tile, BoardModels.Board board)
	{
		openTilePos = tile.pos;
		openClogItemId = null;
		detail.show(tile, board);
		showCard(CARD_TILE);

		// A newly opened tile starts at its title, not wherever the last one was left.
		// Deferred so it runs after the swapped-in card has been laid out.
		SwingUtilities.invokeLater(() -> detailScroll.getVerticalScrollBar().setValue(0));

		// The board fetch carries no per-player breakdown, so ask for this tile's now
		// that it is open. showBoard() redraws the open tile in place when it lands,
		// which is the same path the refresh timer uses.
		if (board.team != null && !tile.rates.isEmpty() && tile.players.isEmpty())
		{
			loadTeam(board.team);
		}
	}

	private void closeTile()
	{
		openTilePos = null;
		showCard(CARD_BOARD);
	}

	/**
	 * A collection-log item, swapped in over the board like a tile. Also how the
	 * item view moves between the items of one set.
	 *
	 * No fetch: unlike a tile's player breakdown, everything the item view shows
	 * came with the board.
	 */
	private void openClogItem(String itemId)
	{
		final BoardModels.Board board = current;
		final BoardModels.ClogItem item = board != null && board.hasClog() ? board.clog.item(itemId) : null;
		if (item == null)
		{
			return;
		}
		openTilePos = null;
		openClogItemId = itemId;
		clogDetail.show(item, board.clog.groupOf(itemId), board);
		showCard(CARD_CLOG);
		SwingUtilities.invokeLater(() -> clogScroll.getVerticalScrollBar().setValue(0));
	}

	/** Back to the board — at the place in the log the reader left, which its own
	 *  scroll pane has kept. */
	private void closeClogItem()
	{
		openClogItemId = null;
		showCard(CARD_BOARD);
	}

	private void loadTeam(String team)
	{
		final String code = eventCode();
		if (code.isEmpty())
		{
			return;
		}
		// Only said when what is showing is about to change: the minute's refresh would
		// otherwise flash it, and nudge the board down and back, all evening.
		if (current == null || !team.equals(current.team))
		{
			setStatus("Loading " + team + "…");
		}
		// Ask for the open tile's player breakdown in the same request. The server
		// only sends it for this one tile, which is what keeps the response small.
		// The side panel's open tile comes first; failing that, the pop-out's.
		Integer pos = openTilePos;
		if (pos == null && popout != null)
		{
			pos = popout.openTilePos();
		}
		api.fetchBoard(siteUrl, code, team, pos == null ? 0 : pos,
			this::showBoard, this::setStatus);
	}

	/** Re-fetch the team currently selected, if any. Used by the refresh timer. */
	void refreshCurrentTeam()
	{
		if (current == null)
		{
			return;
		}

		// Falls back to the dropdown when what is loaded is the event summary, which
		// carries no team. Without this the timer gave up on exactly the state it
		// most needed to repair, and the panel sat empty until a team was picked by
		// hand.
		String team = current.team;
		if (team == null)
		{
			final BoardModels.TeamSummary selected = (BoardModels.TeamSummary) teamBox.getSelectedItem();
			team = selected == null ? null : selected.name;
		}

		if (team != null && !team.isEmpty())
		{
			loadTeam(team);
		}
	}

	void clearBoard()
	{
		SwingUtilities.invokeLater(() ->
		{
			current = null;
			openTilePos = null;
			openClogItemId = null;
			summary.show(null);
			populating = true;
			teamBox.removeAllItems();
			populating = false;
			showPickers();
			clearGrid();
			clearLists();
			grid.revalidate();
			grid.repaint();
			showCard(CARD_BOARD);

			// No event, so nothing for the pop-out to show.
			if (popout != null)
			{
				popout.dispose();
				popout = null;
			}
		});
	}
}
