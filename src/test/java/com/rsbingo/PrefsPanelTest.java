package com.rsbingo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.sun.net.httpserver.HttpServer;
import java.awt.Component;
import java.awt.Container;
import java.awt.event.MouseEvent;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import okhttp3.OkHttpClient;
import org.junit.Before;
import org.junit.Test;

/** Changing the linked account's preferences from the side panel. */
public class PrefsPanelTest
{
	private static final String PAGE = "{\"success\":true,\"prefs\":{\"categories\":{\"raids\":\"love\"},"
		+ "\"items\":{\"boss:tob\":\"never\"},\"newContent\":true,\"share\":false},\"prefsSaved\":true,"
		+ "\"prefLevels\":[\"love\",\"like\",\"neutral\",\"dislike\",\"never\"],\"prefCategories\":["
		+ "{\"key\":\"raids\",\"label\":\"Raids\",\"hint\":\"Chambers, Theatre, Tombs and the rest of them\"},"
		+ "{\"key\":\"solo\",\"label\":\"Solo bosses\",\"hint\":\"\"}],\"prefMethods\":["
		+ "{\"id\":\"boss:cox\",\"label\":\"Chambers of Xeric\",\"category\":\"raids\"},"
		+ "{\"id\":\"boss:tob\",\"label\":\"Theatre of Blood\",\"category\":\"raids\"},"
		+ "{\"id\":\"boss:zulrah\",\"label\":\"Zulrah\",\"category\":\"solo\"}]}";

	/** The site, holding on to every question until the test answers it. */
	private static class Site implements PrefsPanel.Account
	{
		final List<Consumer<Preferences.Page>> loads = new ArrayList<>();
		final List<Preferences> sent = new ArrayList<>();
		final List<Consumer<Preferences>> saves = new ArrayList<>();
		final List<Consumer<String>> failures = new ArrayList<>();

		@Override
		public void load(Consumer<Preferences.Page> onOk, Consumer<String> onError)
		{
			loads.add(onOk);
			failures.add(onError);
		}

		@Override
		public void save(Preferences prefs, Consumer<Preferences> onOk, Consumer<String> onError)
		{
			sent.add(prefs);
			saves.add(onOk);
			failures.add(onError);
		}
	}

	private String token;
	private final Site site = new Site();
	private PrefsPanel prefs;
	private RsBingoPanel panel;

	@Before
	public void build() throws Exception
	{
		token = "a-token";
		final OkHttpClient http = new OkHttpClient();
		final RsBingoConfig config = new RsBingoConfig()
		{
			@Override
			public boolean showTileImages()
			{
				return false;
			}

			@Override
			public String accountToken()
			{
				return token;
			}
		};
		final RsBingoApi api = new RsBingoApi(http, new Gson())
		{
			@Override
			public void fetchPreferences(String url, String with, Consumer<Preferences.Page> onOk, Consumer<String> onError)
			{
				site.load(onOk, onError);
			}

			@Override
			public void savePreferences(String url, String with, Preferences p, Consumer<Preferences> onOk, Consumer<String> onError)
			{
				site.save(p, onOk, onError);
			}
		};
		SwingUtilities.invokeAndWait(() ->
		{
			prefs = new PrefsPanel(site, () -> { }, () -> { });
			prefs.redraw();
			panel = new RsBingoPanel(api, new TileImageCache(http), config, "http://localhost",
				() -> { }, t -> { }, t -> { }, e -> { }, b -> { }, (k, v) -> { }, f -> { });
		});
	}

	private static Preferences.Page page()
	{
		return new Gson().fromJson(PAGE, Preferences.Page.class);
	}

	private void answer(int load) throws Exception
	{
		site.loads.get(load).accept(page());
		settle(prefs, 226);
	}

	private void loaded() throws Exception
	{
		SwingUtilities.invokeAndWait(prefs::load);
		answer(0);
	}

	private static void settle(Component c, int width) throws Exception
	{
		SwingUtilities.invokeAndWait(() -> c.setSize(width, 900));
		for (int i = 0; i < 3; i++)
		{
			SwingUtilities.invokeAndWait(() -> layout(c));
		}
	}

	private static void layout(Component c)
	{
		if (c instanceof Container)
		{
			((Container) c).doLayout();
			for (Component child : ((Container) c).getComponents())
			{
				layout(child);
			}
		}
	}

	/** What can be seen: CardLayout hides the cards behind the one showing. */
	private static <T extends Component> List<T> find(Component in, Class<T> type)
	{
		final List<T> out = new ArrayList<>();
		if (!in.isVisible())
		{
			return out;
		}
		if (type.isInstance(in))
		{
			out.add(type.cast(in));
		}
		if (in instanceof Container)
		{
			for (Component c : ((Container) in).getComponents())
			{
				out.addAll(find(c, type));
			}
		}
		return out;
	}

	private static List<String> levels(Component in)
	{
		return find(in, LevelBar.class).stream().map(LevelBar::level).collect(Collectors.toList());
	}

	private static JButton button(Component in, String starts)
	{
		return find(in, JButton.class).stream().filter(b -> b.getText().startsWith(starts)).findFirst().orElse(null);
	}

	private static void click(Component in, String starts) throws Exception
	{
		SwingUtilities.invokeAndWait(() -> button(in, starts).doClick());
		SwingUtilities.invokeAndWait(() -> { });
	}

	private static void press(Component c, int x) throws Exception
	{
		SwingUtilities.invokeAndWait(() -> c.dispatchEvent(
			new MouseEvent(c, MouseEvent.MOUSE_PRESSED, System.currentTimeMillis(), 0, x, 5, 1, false)));
	}

	/** Press a level, by its place in the row. */
	private static void rate(Component in, int bar, int level) throws Exception
	{
		final LevelBar b = find(in, LevelBar.class).get(bar);
		press(b, (b.edges()[level] + b.edges()[level + 1]) / 2);
	}

	private static void unfold(Component in, String kind) throws Exception
	{
		final JLabel label = find(in, JLabel.class).stream().filter(l -> kind.equals(l.getText())).findFirst().get();
		press(label.getParent(), 3);
		settle(in, in.getWidth());
	}

	private static String said(Component in)
	{
		return find(in, javax.swing.JTextArea.class).stream().map(javax.swing.JTextArea::getText).collect(Collectors.joining("|"));
	}

	@Test
	public void showsWhatIsSaved() throws Exception
	{
		loaded();
		assertEquals(Arrays.asList("love", "neutral"), levels(prefs));
		assertFalse("sharing", find(prefs, JCheckBox.class).get(0).isSelected());
		assertTrue("new content", find(prefs, JCheckBox.class).get(1).isSelected());
		assertFalse("nothing to save", button(prefs, "Save").isEnabled());
		unfold(prefs, "Raids");
		assertEquals("one with no level of its own has none lit", Arrays.asList("love", null, "never", "neutral"), levels(prefs));
	}

	@Test
	public void savesTheWholeSet() throws Exception
	{
		loaded();
		unfold(prefs, "Raids");
		rate(prefs, 1, 1);
		rate(prefs, 3, 3);
		SwingUtilities.invokeAndWait(() -> find(prefs, JCheckBox.class).get(0).doClick());
		assertTrue(said(prefs), said(prefs).contains("Not saved yet."));
		assertTrue(prefs.unsaved());
		click(prefs, "Save");
		assertEquals("{\"categories\":{\"raids\":\"love\",\"solo\":\"dislike\"},\"items\":{\"boss:cox\":\"like\",\"boss:tob\":\"never\"},"
			+ "\"newContent\":true,\"share\":true}", sorted(site.sent.get(0)));
		assertFalse("one save at a time", button(prefs, "Save").isEnabled());
		site.saves.get(0).accept(site.sent.get(0));
		SwingUtilities.invokeAndWait(() -> { });
		assertTrue(said(prefs), said(prefs).contains("Saved."));
		assertFalse(prefs.unsaved());
	}

	/** As it is sent, with the maps in a fixed order. */
	private static String sorted(Preferences p)
	{
		final Preferences copy = p.copy();
		copy.categories = new java.util.TreeMap<>(p.categories);
		copy.items = new java.util.TreeMap<>(p.items);
		return new Gson().toJson(copy);
	}

	@Test
	public void neutralIsNoRatingForAKindButIsOneForABoss() throws Exception
	{
		loaded();
		unfold(prefs, "Raids");
		rate(prefs, 0, 2);
		rate(prefs, 1, 2);
		click(prefs, "Save");
		assertEquals(Collections.emptyMap(), site.sent.get(0).categories);
		assertEquals("neutral", site.sent.get(0).items.get("boss:cox"));
	}

	@Test
	public void clearFollowsTheKindAgain() throws Exception
	{
		loaded();
		unfold(prefs, "Raids");
		final List<JLabel> clears = find(prefs, JLabel.class).stream().filter(l -> "Clear".equals(l.getText())).collect(Collectors.toList());
		assertEquals("only where there is something to clear", 1, clears.size());
		press(clears.get(0), 2);
		assertNull(levels(prefs).get(2));
		click(prefs, "Save");
		assertEquals(Collections.emptyMap(), site.sent.get(0).items);
	}

	@Test
	public void aFailedSaveKeepsTheRatings() throws Exception
	{
		loaded();
		rate(prefs, 1, 0);
		click(prefs, "Save");
		site.failures.get(1).accept("Too many requests - try again shortly.");
		SwingUtilities.invokeAndWait(() -> { });
		assertTrue(said(prefs), said(prefs).contains("Too many requests"));
		assertEquals(Arrays.asList("love", "love"), levels(prefs));
		assertTrue("to try again", button(prefs, "Save").isEnabled());
	}

	@Test
	public void ratedWhileSavingIsNotLost() throws Exception
	{
		loaded();
		rate(prefs, 1, 0);
		click(prefs, "Save");
		rate(prefs, 1, 4);
		site.saves.get(0).accept(site.sent.get(0));
		SwingUtilities.invokeAndWait(() -> { });
		assertEquals(Arrays.asList("love", "never"), levels(prefs));
		assertTrue(prefs.unsaved());
		assertTrue(button(prefs, "Save").isEnabled());
	}

	/** Someone new sees sharing on, and can save that without touching anything. */
	@Test
	public void someoneNewCanSaveWhatIsShown() throws Exception
	{
		SwingUtilities.invokeAndWait(prefs::load);
		final Preferences.Page fresh = page();
		fresh.prefs = new Preferences();
		fresh.prefs.share = true;
		fresh.prefsSaved = false;
		site.loads.get(0).accept(fresh);
		settle(prefs, 226);
		assertTrue(button(prefs, "Save").isEnabled());
		click(prefs, "Save");
		assertTrue(site.sent.get(0).share);
	}

	@Test
	public void anotherAccountNeverSeesTheLastOnes() throws Exception
	{
		SwingUtilities.invokeAndWait(prefs::load);
		SwingUtilities.invokeAndWait(prefs::forget);
		answer(0);
		assertEquals("an answer for the last account is dropped", Collections.emptyList(), levels(prefs));
		assertNull(button(prefs, "Save"));

		SwingUtilities.invokeAndWait(prefs::load);
		answer(1);
		rate(prefs, 1, 0);
		click(prefs, "Save");
		SwingUtilities.invokeAndWait(prefs::forget);
		site.saves.get(0).accept(site.sent.get(0));
		SwingUtilities.invokeAndWait(() -> { });
		assertEquals(Collections.emptyList(), levels(prefs));
		assertFalse(prefs.unsaved());
	}

	@Test
	public void itFitsThePanel() throws Exception
	{
		loaded();
		unfold(prefs, "Raids");
		// The panel's two widths, less its left margin.
		for (int width : new int[]{234, 217})
		{
			// Built afresh and laid out once, as the client does it. A second pass hides
			// text that was measured before it was told its width.
			SwingUtilities.invokeAndWait(() ->
			{
				prefs.redraw();
				prefs.setSize(width, 900);
				layout(prefs);
			});
			for (LevelBar bar : find(prefs, LevelBar.class))
			{
				assertEquals("the last button ends where the row does", bar.getWidth(), bar.edges()[5]);
				for (int i = 0; i < 5; i++)
				{
					final int word = bar.getFontMetrics(bar.getFont()).stringWidth(LevelBar.word(page().prefLevels.get(i)));
					assertTrue(width + ": " + page().prefLevels.get(i), bar.edges()[i + 1] - bar.edges()[i] >= word + 2);
				}
			}
			for (javax.swing.JTextArea text : find(prefs, javax.swing.JTextArea.class))
			{
				assertEquals(width + ", cut short or with a gap under it: " + text.getText(),
					text.getPreferredSize().height, text.getHeight());
			}
		}
	}

	/** The way back and Save are both on screen however far down the list is scrolled. */
	@Test
	public void backAndSaveStayPutWhileTheListScrolls() throws Exception
	{
		loaded();
		unfold(prefs, "Raids");
		SwingUtilities.invokeAndWait(() ->
		{
			prefs.setSize(226, 260);
			layout(prefs);
			layout(prefs);
			final javax.swing.JScrollPane list = find(prefs, javax.swing.JScrollPane.class).get(0);
			final javax.swing.JScrollBar bar = list.getVerticalScrollBar();
			for (int at : new int[]{0, bar.getMaximum()})
			{
				bar.setValue(at);
				for (String name : new String[]{"< Back", "Save"})
				{
					final JButton b = button(prefs, name);
					final java.awt.Rectangle where = SwingUtilities.convertRectangle(b.getParent(), b.getBounds(), prefs);
					assertTrue(name + " at " + at + ": " + where, new java.awt.Rectangle(prefs.getSize()).contains(where));
					assertFalse(name + " covers the list", where.intersects(list.getBounds()));
				}
			}
			assertTrue("the list did scroll", bar.getValue() > 0);
		});
	}

	// ── in the side panel ──

	private static BoardModels.Board board()
	{
		return new Gson().fromJson("{\"eventId\":\"DEMO01\",\"name\":\"Demo\",\"format\":\"Hybrid\",\"cols\":1,\"rows\":1,\"team\":\"Red\","
			+ "\"teams\":[{\"name\":\"Red\",\"points\":1}],\"board\":[{\"pos\":1,\"title\":\"Tile\"}]}", BoardModels.Board.class);
	}

	@Test
	public void theButtonIsThereOnlyWithAnAccountLinked() throws Exception
	{
		assertTrue(button(panel, "My preferences") != null);
		token = "";
		panel.accountChanged();
		settle(panel, 242);
		assertNull(button(panel, "My preferences"));
		token = "another";
		panel.accountChanged();
		settle(panel, 242);
		assertTrue(button(panel, "My preferences") != null);
	}

	@Test
	public void aRefreshAndAThemeLeaveThemUpAndUnsaved() throws Exception
	{
		panel.showBoard(board());
		settle(panel, 242);
		click(panel, "My preferences");
		site.loads.get(0).accept(page());
		settle(panel, 242);
		rate(panel, 1, 0);
		assertTrue(button(panel, "My preferences (not saved)") != null);

		panel.showBoard(board());
		settle(panel, 242);
		assertEquals(Arrays.asList("love", "love"), levels(panel));
		panel.reskin();
		settle(panel, 242);
		settle(panel, 242);
		assertEquals(Arrays.asList("love", "love"), levels(panel));
		assertTrue(find(panel, TileCell.class).isEmpty());

		click(panel, "< Back");
		settle(panel, 242);
		assertEquals("the board is back", 1, find(panel, TileCell.class).size());
		click(panel, "My preferences (not saved)");
		settle(panel, 242);
		assertEquals("and so are the ratings", Arrays.asList("love", "love"), levels(panel));
		assertEquals("without asking the site over them", 1, site.loads.size());
	}

	@Test
	public void theyOpenOverATileAndGoBackToIt() throws Exception
	{
		panel.showBoard(board());
		settle(panel, 242);
		final TileCell cell = find(panel, TileCell.class).get(0);
		SwingUtilities.invokeAndWait(() -> cell.dispatchEvent(
			new MouseEvent(cell, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0, 5, 5, 1, false)));
		settle(panel, 242);
		assertEquals(1, find(panel, TileDetailPanel.class).size());
		click(panel, "My preferences");
		settle(panel, 242);
		assertEquals(0, find(panel, TileDetailPanel.class).size());
		click(panel, "< Back");
		settle(panel, 242);
		assertEquals(1, find(panel, TileDetailPanel.class).size());
	}

	// ── what is said to the site ──

	@Test
	public void theTokenGoesInAHeaderAndNowhereElse() throws Exception
	{
		final BlockingQueue<String> got = new LinkedBlockingQueue<>();
		final HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
		server.createContext("/", exchange ->
		{
			final String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
			got.add(exchange.getRequestMethod() + " " + exchange.getRequestURI() + " "
				+ exchange.getRequestHeaders().getFirst("X-Bingo-Token") + " " + body);
			final boolean known = "a-token".equals(exchange.getRequestHeaders().getFirst("X-Bingo-Token"));
			final byte[] out = (known ? PAGE : "{\"success\":false,\"error\":\"Account token not accepted.\"}").getBytes(StandardCharsets.UTF_8);
			exchange.sendResponseHeaders(known ? 200 : 401, out.length);
			exchange.getResponseBody().write(out);
			exchange.close();
		});
		server.start();
		try
		{
			final String url = "http://localhost:" + server.getAddress().getPort() + "/";
			final RsBingoApi api = new RsBingoApi(new OkHttpClient(), new Gson());
			final BlockingQueue<Object> answers = new LinkedBlockingQueue<>();

			api.fetchPreferences(url, " a-token ", answers::add, answers::add);
			assertEquals(3, ((Preferences.Page) answers.poll(10, TimeUnit.SECONDS)).prefMethods.size());
			assertEquals("GET /plugin_prefs.php a-token ", got.poll(10, TimeUnit.SECONDS));

			final Preferences mine = new Preferences();
			mine.rateItem("boss:tob", "love");
			api.savePreferences(url, "a-token", mine, answers::add, answers::add);
			assertEquals("love", ((Preferences) answers.poll(10, TimeUnit.SECONDS)).kind("raids"));
			final String post = got.poll(10, TimeUnit.SECONDS);
			assertTrue(post, post.startsWith("POST /plugin_prefs.php a-token {"));
			final JsonObject body = new Gson().fromJson(post.substring(post.indexOf('{')), JsonObject.class).getAsJsonObject("prefs");
			assertEquals("{}", body.get("categories").toString());
			assertEquals("{\"boss:tob\":\"love\"}", body.get("items").toString());
			assertFalse(body.get("share").getAsBoolean());

			api.fetchPreferences(url, "old", answers::add, answers::add);
			assertEquals("Account token not accepted.", answers.poll(10, TimeUnit.SECONDS));
			got.clear();
			api.fetchPreferences(url, " ", answers::add, answers::add);
			assertTrue(answers.poll(10, TimeUnit.SECONDS).toString().startsWith("Set your account token"));
			assertTrue("nothing is asked without one", got.isEmpty());
		}
		finally
		{
			server.stop(0);
		}
	}
}
