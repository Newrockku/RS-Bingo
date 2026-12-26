package com.rsbingo;

import com.google.gson.Gson;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import javax.imageio.ImageIO;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import net.runelite.client.ui.laf.RuneLiteLAF;
import okhttp3.OkHttpClient;

/**
 * Renders the side panel to PNG files without launching a RuneLite client.
 *
 * `./gradlew run` needs a full client, a login and a few minutes; this draws the
 * real panel — same components, same fonts, same live data — in a couple of
 * seconds, which is what you want when checking a layout change.
 *
 * <pre>
 *   ./gradlew preview -Pevent=NSM930
 *   ./gradlew preview -Pevent=NSM930 -Purl=http://localhost/bingotest -Ptile=5
 *   ./gradlew preview -Pevent=NSM930 -Pimages=false
 * </pre>
 *
 * Writes {@code board.png} and {@code tile.png} to {@code build/preview}. With a token,
 * {@code -Pprefs=raids} also writes {@code prefs.png}, with that kind unfolded.
 */
public class PanelPreview
{
	/** Enough for the board plus a long checklist; trimmed off in the PNG. */
	private static final int HEIGHT = 1000;

	public static void main(String[] args) throws Exception
	{
		final String url = property("rs.url", "https://rs-bingo.com");
		final String event = property("rs.event", "");
		final String team = property("rs.team", "");
		final boolean showImages = !"false".equalsIgnoreCase(property("rs.images", "true"));
		final int tileIndex = Integer.parseInt(property("rs.tile", "0"));
		final File out = new File(property("rs.out", "build/preview"));

		if (event.isEmpty())
		{
			System.err.println("No event code. Pass one: ./gradlew preview -Pevent=NSM930");
			System.exit(2);
		}

		if (!out.isDirectory() && !out.mkdirs())
		{
			System.err.println("Could not create " + out);
			System.exit(1);
		}

		// The client's own look: without it buttons and scroll bars are drawn as plain Java's.
		SwingUtilities.invokeAndWait(RuneLiteLAF::setup);

		final OkHttpClient http = new OkHttpClient();
		final RsBingoApi api = new RsBingoApi(http, new Gson());
		final TileImageCache images = new TileImageCache(http);

		final RsBingoConfig config = new RsBingoConfig()
		{
			@Override
			public String eventCode()
			{
				return event;
			}

			@Override
			public int refreshSeconds()
			{
				return 0;
			}

			@Override
			public boolean showTileImages()
			{
				return showImages;
			}

			@Override
			public String accountToken()
			{
				return property("rs.token", "");
			}

			@Override
			public String selectedTeam()
			{
				return team;
			}

			@Override
			public String boardZoom()
			{
				return property("rs.zoom", "");
			}

			@Override
			public String theme()
			{
				return property("rs.theme", "");
			}
		};

		// Palette has to be in place before the panel is built: components read Brand
		// at construction time, which is exactly why a live switch rebuilds the panel.
		final String themeKey = property("rs.theme", "");
		if (!themeKey.isEmpty())
		{
			final java.util.concurrent.CountDownLatch got = new java.util.concurrent.CountDownLatch(1);
			api.fetchThemes(url, list ->
			{
				for (BoardModels.Theme t : list.themes)
				{
					if (themeKey.equalsIgnoreCase(t.key))
					{
						Brand.applyPalette(t.vars);
						System.out.println("  theme: " + t.label + " (" + t.vars.get("--accent") + ")");
					}
				}
				got.countDown();
			});
			got.await(10, java.util.concurrent.TimeUnit.SECONDS);
		}

		final RsBingoPanel[] holder = new RsBingoPanel[1];
		// The latest board drawn, for the pop-out render.
		final AtomicReference<BoardModels.Board> latest = new AtomicReference<>();
		// The client always passes RsBingoConfig.SITE_URL here; this harness is the one
		// caller that passes anything else, so a local copy of the site can be rendered.
		SwingUtilities.invokeAndWait(() -> holder[0] = new RsBingoPanel(
			api, images, config, url, () -> { }, t -> { }, t -> { }, e -> { },
			latest::set, (key, value) -> { }, onFrame -> { }));
		final RsBingoPanel panel = holder[0];

		// There is no game client here, so the logged-in character has to be supplied
		// for the submit controls to appear at all.
		// Linked-account event list, if a token was supplied.
		final String token = property("rs.token", "");
		if (!token.isEmpty())
		{
			api.fetchMyEvents(url, token,
				list -> {
					panel.setMyEvents(list);
					System.out.println("  linked as " + list.username + ", " + list.events.size() + " events");
				},
				err -> System.out.println("  event list: " + err));
			Thread.sleep(1500);
		}

		// For the theme dropdown, as the plugin fills it at start-up.
		api.fetchThemes(url, panel::setThemes);

		final String asPlayer = property("rs.player", "");
		if (!asPlayer.isEmpty())
		{
			panel.setLocalPlayer(asPlayer);
		}

		// The panel needs a realised hierarchy for layout and font metrics to match
		// what the client shows. The window is never made visible.
		final JFrame frame = new JFrame("rs-bingo preview");
		SwingUtilities.invokeAndWait(() ->
		{
			// Undecorated, so the content pane is exactly the frame's width and the
			// panel renders at the width the client actually gives it: 242px, which is
			// PANEL_WIDTH and the room PluginPanel allows for a scroll bar of its own.
			frame.setUndecorated(true);
			frame.getContentPane().add(panel);
			// Width is overridable so the panel can be rendered at sidebar widths other
			// than that, which is where layout that is pinned to a constant rather than to
			// the width it is given shows up.
			// Height too: a collection log runs to thousands of pixels, and only what
			// fits in the frame is drawn.
			frame.setSize(Integer.parseInt(property("rs.width",
				String.valueOf(RsBingoPanel.PANEL_WIDTH + RsBingoPanel.SCROLLBAR_WIDTH))),
				Integer.parseInt(property("rs.height", String.valueOf(HEIGHT))));
			frame.addNotify();
			frame.validate();
		});

		// The panel reports fetch failures through its status line; here they should
		// end the run rather than leave it polling for a board that isn't coming.
		final AtomicReference<String> failure = new AtomicReference<>();
		api.fetchBoard(url, event, null, panel::showEvent, failure::set);

		if (!awaitTiles(panel, failure))
		{
			System.err.println(failure.get() != null
				? ("Could not load " + event + " from " + url + ": " + failure.get())
				: ("No board arrived from " + url + " for event " + event + "."));
			System.exit(1);
		}
		// Artwork lands asynchronously and there is no completion signal; give it a
		// moment to settle before drawing.
		Thread.sleep(showImages ? 2500 : 250);

		write(frame, panel, new File(out, "board.png"));

		final String kind = property("rs.prefs", "");
		if (!kind.isEmpty())
		{
			press(panel, JButton.class, b -> b.getText().startsWith("My preferences"));
			Thread.sleep(1500);
			press(panel, JLabel.class, l -> kind.equalsIgnoreCase(l.getText()));
			Thread.sleep(250);
			write(frame, panel, new File(out, "prefs.png"));
			press(panel, JButton.class, b -> b.getText().startsWith("< Back"));
		}

		// The pop-out window at a given size, e.g. -Ppopout=1400x1000. Built here rather
		// than through the panel's button so it is never shown on screen; with -Pclog,
		// that item is hovered and opened in it as well.
		final String popoutSize = property("rs.popout", "");
		if (!popoutSize.isEmpty() && latest.get() != null)
		{
			final String[] wh = popoutSize.toLowerCase().split("x");
			final BoardWindow[] window = new BoardWindow[1];
			SwingUtilities.invokeAndWait(() ->
			{
				window[0] = panel.buildPopout();
				window[0].setUndecorated(true);
				window[0].setSize(Integer.parseInt(wh[0].trim()), Integer.parseInt(wh[1].trim()));
				window[0].addNotify();
				window[0].validate();
			});
			Thread.sleep(showImages ? 3000 : 250);
			write(window[0], window[0].getContentPane(), new File(out, "popout.png"));

			final int popIndex = Integer.parseInt(property("rs.clog", "-1"));
			final List<ClogCell> popCells = find(window[0].getContentPane(), ClogCell.class);
			if (popIndex >= 0 && popIndex < popCells.size())
			{
				final ClogCell cell = popCells.get(popIndex);
				SwingUtilities.invokeAndWait(() ->
				{
					cell.dispatchEvent(new MouseEvent(cell, MouseEvent.MOUSE_ENTERED,
						System.currentTimeMillis(), 0, 5, 5, 0, false));
					cell.dispatchEvent(new MouseEvent(cell, MouseEvent.MOUSE_CLICKED,
						System.currentTimeMillis(), 0, 5, 5, 1, false));
				});
				Thread.sleep(showImages ? 1500 : 250);
				write(window[0], window[0].getContentPane(), new File(out, "popout_item.png"));
			}
			SwingUtilities.invokeAndWait(window[0]::dispose);
		}

		// Collection-log item view, by the item's place in the list under the board.
		// Taken before the tile, which would otherwise leave its card showing.
		final int clogIndex = Integer.parseInt(property("rs.clog", "-1"));
		final List<ClogCell> clogCells = find(panel, ClogCell.class);
		if (clogIndex >= 0 && clogIndex < clogCells.size())
		{
			final ClogCell cell = clogCells.get(clogIndex);
			SwingUtilities.invokeAndWait(() -> cell.dispatchEvent(new MouseEvent(
				cell, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0, 5, 5, 1, false)));
			Thread.sleep(showImages ? 1500 : 250);
			write(frame, panel, new File(out, "clog.png"));
		}

		final List<TileCell> cells = tileCells(panel);
		if (tileIndex >= 0 && tileIndex < cells.size())
		{
			final TileCell cell = cells.get(tileIndex);
			SwingUtilities.invokeAndWait(() -> cell.dispatchEvent(new MouseEvent(
				cell, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0, 5, 5, 1, false)));
			// Opening a tile fetches its player breakdown; wait for that round trip
			// rather than screenshotting a half-filled card.
			Thread.sleep(2000);
			write(frame, panel, new File(out, "tile.png"));
		}

		SwingUtilities.invokeAndWait(frame::dispose);
		System.out.println("Wrote " + out.getAbsolutePath());
		System.exit(0);
	}

	/** Presses the first of these on the panel: a button, or a label whose row is what listens. */
	private static <T extends javax.swing.JComponent> void press(RsBingoPanel panel, Class<T> type,
		java.util.function.Predicate<T> which) throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			for (T c : find(panel, type))
			{
				if (!which.test(c))
				{
					continue;
				}
				if (c instanceof JButton)
				{
					((JButton) c).doClick();
					return;
				}
				final Component row = c.getMouseListeners().length > 0 ? c : c.getParent();
				row.dispatchEvent(new MouseEvent(row, MouseEvent.MOUSE_PRESSED,
					System.currentTimeMillis(), 0, 2, 2, 1, false));
				return;
			}
			System.out.println("  nothing to press: " + type.getSimpleName());
		});
	}

	/** Depth-first layout: validate() alone stops at containers already marked valid. */
	private static void layout(Component c)
	{
		if (c instanceof Container)
		{
			final Container container = (Container) c;
			container.doLayout();
			for (Component child : container.getComponents())
			{
				layout(child);
			}
		}
	}

	/** Polls for the board to render, rather than guessing at a fixed delay. */
	private static boolean awaitTiles(RsBingoPanel panel, AtomicReference<String> failure) throws Exception
	{
		for (int i = 0; i < 100; i++)
		{
			if (!tileCells(panel).isEmpty())
			{
				return true;
			}
			if (failure.get() != null)
			{
				return false;
			}
			Thread.sleep(100);
		}
		return false;
	}

	private static List<TileCell> tileCells(RsBingoPanel panel)
	{
		return find(panel, TileCell.class);
	}

	private static <T extends Component> List<T> find(Component root, Class<T> type)
	{
		final List<T> found = new ArrayList<>();
		collect(root, type, found);
		return found;
	}

	private static <T extends Component> void collect(Component c, Class<T> type, List<T> found)
	{
		if (type.isInstance(c))
		{
			found.add(type.cast(c));
			return;
		}
		if (c instanceof Container)
		{
			for (Component child : ((Container) c).getComponents())
			{
				collect(child, type, found);
			}
		}
	}

	private static void write(JFrame frame, Component panel, File file) throws Exception
	{
		// The panel calls revalidate() as content arrives, but that only queues a
		// layout pass — and nothing pumps that queue for a frame that is never shown,
		// so the board's cells would keep zero bounds and paint nothing. Lay it out
		// synchronously instead.
		SwingUtilities.invokeAndWait(() -> layout(frame));

		final BufferedImage img = new BufferedImage(
			Math.max(1, panel.getWidth()), Math.max(1, panel.getHeight()), BufferedImage.TYPE_INT_RGB);

		SwingUtilities.invokeAndWait(() ->
		{
			final Graphics2D g = img.createGraphics();
			try
			{
				panel.printAll(g);
			}
			finally
			{
				g.dispose();
			}
		});

		ImageIO.write(img, "png", file);
		System.out.println("  " + file.getName() + "  " + img.getWidth() + "x" + img.getHeight());
	}

	private static String property(String key, String fallback)
	{
		final String v = System.getProperty(key);
		return (v == null || v.isEmpty()) ? fallback : v;
	}
}
