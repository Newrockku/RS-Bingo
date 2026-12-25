package com.rsbingo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Rectangle;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import javax.swing.ComboBoxModel;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import org.junit.Test;

/** What the full board has over its tiles: the team band, the announcement, the links and the map. */
public class WindowHeaderTest
{
	private static final String SITE = "https://rs-bingo.com";

	/** Lists of its own, and a note of everything asked of it. */
	private static class FakeHost implements BoardWindow.Host
	{
		final DefaultComboBoxModel<BoardModels.EventSummary> events = new DefaultComboBoxModel<>();
		final DefaultComboBoxModel<BoardModels.TeamSummary> teams = new DefaultComboBoxModel<>();
		final DefaultComboBoxModel<BoardModels.Theme> themes = new DefaultComboBoxModel<>();

		@Override
		public ComboBoxModel<BoardModels.EventSummary> events()
		{
			return events;
		}

		@Override
		public ComboBoxModel<BoardModels.TeamSummary> teams()
		{
			return teams;
		}

		@Override
		public ComboBoxModel<BoardModels.Theme> themes()
		{
			return themes;
		}

		@Override
		public void refresh()
		{
		}

		@Override
		public void remember(String key, String value)
		{
		}

		@Override
		public void browse(String url)
		{
		}
	}

	private static BoardModels.Board board(String more)
	{
		return new Gson().fromJson("{\"eventId\":\"DEMO01\",\"name\":\"Demo\",\"format\":\"Hybrid\",\"cols\":3,\"rows\":2,"
			+ "\"team\":\"Red & Blue\",\"teams\":[{\"name\":\"Red & Blue\",\"points\":1250,\"players\":[\"One\",\"Two\"]},"
			+ "{\"name\":\"Green\",\"points\":5}],"
			+ "\"board\":[{\"pos\":1,\"title\":\"First\",\"done\":true},{\"pos\":2,\"title\":\"Second\"},{\"pos\":3,\"empty\":true},"
			+ "{\"pos\":4,\"title\":\"Fourth\"},{\"pos\":5,\"title\":\"Fifth\"},{\"pos\":6,\"title\":\"Sixth\"}]" + more + "}",
			BoardModels.Board.class);
	}

	private static FakeHost host()
	{
		final FakeHost host = new FakeHost();
		final BoardModels.Board b = board("");
		b.teams.forEach(host.teams::addElement);
		final BoardModels.Theme theme = new BoardModels.Theme();
		theme.key = "a";
		theme.label = "A theme";
		host.themes.addElement(theme);
		return host;
	}

	private static TeamBand band(FakeHost host, BoardModels.Board board, int width)
	{
		final TeamBand band = new TeamBand(host, page -> { }, tile -> { }, () -> { });
		band.show(board);
		settle(band, width);
		return band;
	}

	private static void settle(Component c, int width)
	{
		c.setSize(width, 10);
		c.setSize(width, c.getPreferredSize().height);
		layout(c);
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

	private static <T extends Component> List<T> find(Component in, Class<T> type)
	{
		final List<T> out = new ArrayList<>();
		if (type.isInstance(in))
		{
			out.add(type.cast(in));
		}
		if (in instanceof Container)
		{
			for (Component c : ((Container) in).getComponents())
			{
				if (c.isVisible())
				{
					out.addAll(find(c, type));
				}
			}
		}
		return out;
	}

	private static List<String> words(Component in)
	{
		final List<String> out = new ArrayList<>();
		for (JLabel l : find(in, JLabel.class))
		{
			out.add(l.getText());
		}
		return out;
	}

	// ── Links ───────────────────────────────────────────────────────────────

	@Test
	public void linksCarryTheEventAndTheTeam()
	{
		final BoardModels.Board b = board("");
		assertEquals(SITE + "/game.html?eventId=DEMO01&team=Red%20%26%20Blue", SitePage.BOARD.url(SITE, b));
		assertEquals(SITE + "/game.html?eventId=DEMO01&team=Red%20%26%20Blue#tiles", SitePage.TILES_FOR_YOU.url(SITE, b));
		assertEquals(SITE + "/game.html?eventId=DEMO01&team=Red%20%26%20Blue#overlay", SitePage.OVERLAY.url(SITE, b));
		assertEquals(SITE + "/progress.html?eventId=DEMO01&team=Red%20%26%20Blue", SitePage.PROGRESS.url(SITE, b));
		b.team = null;
		assertEquals(SITE + "/fun_facts.html?eventId=DEMO01", SitePage.FUN_FACTS.url(SITE, b));
	}

	/** Nothing a server sends can point a link anywhere but the plugin's own address. */
	@Test
	public void linksNeverLeaveTheSite()
	{
		final BoardModels.Board b = board("");
		b.eventId = "//elsewhere.example/?x=";
		b.team = "@elsewhere.example#";
		for (SitePage page : SitePage.values())
		{
			final okhttp3.HttpUrl url = okhttp3.HttpUrl.parse(page.url(SITE, b));
			assertEquals("rs-bingo.com", url.host());
			assertEquals("https", url.scheme());
			assertEquals(b.team, url.queryParameter("team"));
		}
		assertNull("nothing loaded, nowhere to go", SitePage.BOARD.url(SITE, null));
	}

	// ── Announcements ───────────────────────────────────────────────────────

	@Test
	public void aClosedAnnouncementStaysClosedUntilItChanges()
	{
		assertFalse(Announcements.dismissed("", "DEMO01", "Hello"));
		assertFalse(Announcements.dismissed(null, "DEMO01", "Hello"));
		final String saved = Announcements.dismiss(null, "DEMO01", "Hello");
		assertTrue(Announcements.dismissed(saved, "DEMO01", "Hello"));
		assertFalse("edited, so it is shown again", Announcements.dismissed(saved, "DEMO01", "Hello!"));
		assertFalse("the same words on another event", Announcements.dismissed(saved, "OTHER1", "Hello"));
	}

	@Test
	public void eachEventRemembersItsLastOne()
	{
		String saved = Announcements.dismiss("", "DEMO01", "First");
		saved = Announcements.dismiss(saved, "OTHER1", "Theirs");
		saved = Announcements.dismiss(saved, "DEMO01", "Second");
		assertTrue(Announcements.dismissed(saved, "DEMO01", "Second"));
		assertFalse("replaced by the newer one", Announcements.dismissed(saved, "DEMO01", "First"));
		assertTrue(Announcements.dismissed(saved, "OTHER1", "Theirs"));
		for (int i = 0; i < 60; i++)
		{
			saved = Announcements.dismiss(saved, "EVENT" + i, "Words");
		}
		assertEquals("the setting stops growing", 20, saved.split(",").length);
		assertTrue(Announcements.dismissed(saved, "EVENT59", "Words"));
	}

	@Test
	public void theAnnouncementIsAsTallAsItsWordsAndNoTallerThanItsLimit()
	{
		final AnnouncementBar bar = new AnnouncementBar(() -> { });
		assertFalse("nothing to say, nothing shown", bar.isVisible());
		bar.show("One line");
		assertTrue(bar.isVisible());
		bar.setSize(900, 10);
		final int one = bar.getPreferredSize().height;
		bar.show("One line\n\nand two more under it");
		final int three = bar.getPreferredSize().height;
		assertTrue(one + " then " + three, three > one);
		bar.show(String.join("\n", java.util.Collections.nCopies(60, "A very long announcement")));
		assertTrue("the board must stay in sight", bar.getPreferredSize().height <= 160);
		bar.show(null);
		assertFalse(bar.isVisible());
	}

	/** Organisers type these; markup in one is words, not formatting. */
	@Test
	public void theAnnouncementIsPlainText()
	{
		final AnnouncementBar bar = new AnnouncementBar(() -> { });
		bar.show("<html><b>Hi</b>");
		assertEquals("<html><b>Hi</b>", find(bar, JTextArea.class).get(0).getText());
	}

	@Test
	public void theAnnouncementsCrossClosesIt()
	{
		final int[] closed = new int[1];
		final AnnouncementBar bar = new AnnouncementBar(() -> closed[0]++);
		bar.show("Hello");
		find(bar, JButton.class).stream().filter(b -> b.getToolTipText() != null).findFirst().get().doClick();
		assertEquals(1, closed[0]);
	}

	@Test
	public void aBoardFromAnOlderSiteHasNoAnnouncement()
	{
		assertNull(board("").announcement);
		assertEquals("Hi\nthere", board(",\"announcement\":\"Hi\\nthere\"").announcement);
	}

	// ── The team band ───────────────────────────────────────────────────────

	@Test
	public void theBandSaysWhoAndHowTheyAreDoing()
	{
		final List<String> said = words(band(host(), board(""), 1200));
		assertTrue(said.toString(), said.containsAll(Arrays.asList("Red & Blue", "One, Two", "1,250", "1/6")));
		assertFalse("no collection log on this event", said.contains("COLL. LOG"));
	}

	@Test
	public void theLogsTallyIsShownWhereThereIsOne()
	{
		final String log = ",\"clog\":{\"itemsDone\":3,\"itemsTotal\":40,\"groups\":[{\"id\":\"g\",\"name\":\"Demo\","
			+ "\"items\":[{\"id\":\"i\",\"name\":\"Demo item\"}]}]}";
		assertTrue(words(band(host(), board(log), 1200)).containsAll(Arrays.asList("COLL. LOG", "3/40")));
	}

	@Test
	public void anEmptyDropdownIsLeftOut()
	{
		final FakeHost host = host();
		final TeamBand band = band(host, board(""), 1200);
		assertEquals("team and theme", 2, find(band, JComboBox.class).size());

		final BoardModels.EventSummary e = new BoardModels.EventSummary();
		e.eventId = "DEMO01";
		e.name = "Demo";
		host.events.addElement(e);
		band.show(board(""));
		assertEquals("the event joins them once there is a list", 3, find(band, JComboBox.class).size());
	}

	/** The dropdowns are views of the side panel's own lists, so the two cannot disagree. */
	@Test
	public void pickingInTheWindowPicksInThePanel()
	{
		final FakeHost host = host();
		final JComboBox<BoardModels.TeamSummary> panels = new JComboBox<>(host.teams);
		final List<Object> picked = new ArrayList<>();
		panels.addActionListener(e -> picked.add(panels.getSelectedItem().toString()));

		final JComboBox<?> windows = find(band(host, board(""), 1200), JComboBox.class).get(0);
		windows.setSelectedIndex(1);
		assertEquals("acted on once", Arrays.asList((Object) "Green"), picked);
		panels.setSelectedIndex(0);
		assertEquals("Red & Blue", windows.getSelectedItem().toString());
	}

	/** The lists outlive the band, which is rebuilt with every theme. */
	@Test
	public void aDiscardedBandLetsGoOfTheLists()
	{
		final FakeHost host = host();
		final int before = host.teams.getListDataListeners().length;
		band(host, board(""), 1200).release();
		assertEquals(before, host.teams.getListDataListeners().length);
		assertEquals(before, host.events.getListDataListeners().length);
		assertEquals(before, host.themes.getListDataListeners().length);
		assertEquals("and leaves what is in them alone", 2, host.teams.getSize());
	}

	@Test
	public void theCodewordIsCoveredUntilAskedFor()
	{
		final TeamBand band = band(host(), board(",\"codeword\":\"swordfish\""), 1200);
		assertFalse(words(band).contains("swordfish"));
		assertTrue(words(band).contains("Click to show"));
		band.setCodewordShown(true);
		assertTrue(words(band).contains("swordfish"));
	}

	@Test
	public void theCodewordsPlaceGoesWhenThereIsNoneToCome()
	{
		assertTrue("before the start one may still be coming",
			words(band(host(), board(",\"startDate\":\"2999-01-01T00:00:00Z\""), 1200)).contains("Not out yet"));
		assertFalse("an event that has started without one has none",
			words(band(host(), board(",\"startDate\":\"2020-01-01T00:00:00Z\""), 1200)).contains("CODEWORD"));
	}

	/** As the website leaves out its own button. */
	@Test
	public void tilesForYouIsLeftOutWhileTheBoardIsHidden()
	{
		assertTrue(words(band(host(), board(""), 1200)).contains("FOR YOU"));
		assertFalse(words(band(host(), board(",\"hiddenTiles\":true"), 1200)).contains("FOR YOU"));
	}

	/** Nothing overlaps or runs off the end, at any width the window can have. */
	@Test
	public void theBandFitsEveryWidth()
	{
		final BoardModels.Board b = board(",\"codeword\":\"swordfish\"");
		final FakeHost host = host();
		final BoardModels.EventSummary e = new BoardModels.EventSummary();
		e.eventId = "DEMO01";
		e.name = "An event with rather a long name to it";
		host.events.addElement(e);
		int shortest = Integer.MAX_VALUE;
		int tallest = 0;
		for (int width = 590; width <= 2600; width += 35)
		{
			final TeamBand band = band(host, b, width);
			shortest = Math.min(shortest, band.getHeight());
			tallest = Math.max(tallest, band.getHeight());
			final List<Rectangle> placed = new ArrayList<>();
			for (Component c : band.getComponents())
			{
				if (!c.isVisible() || c.getWidth() == 0)
				{
					continue;
				}
				final Rectangle r = c.getBounds();
				assertTrue(width + ": " + r + " is outside", new Rectangle(0, 0, width, band.getHeight()).contains(r));
				for (Rectangle other : placed)
				{
					assertFalse(width + ": " + r + " is over " + other, r.intersects(other));
				}
				placed.add(r);
			}
		}
		assertTrue("one row when wide, two when not", tallest > shortest);
	}

	// ── The map ─────────────────────────────────────────────────────────────

	@Test
	public void theMapFindsTheTileUnderThePointer()
	{
		final MiniMap map = new MiniMap(tile -> { });
		map.show(board(""));
		for (int pos : new int[]{1, 2, 4, 5, 6})
		{
			final Rectangle r = map.square(pos);
			assertEquals(pos, map.tileAt(r.x + 1, r.y + 1).pos);
			assertEquals(pos, map.tileAt(r.x + r.width - 1, r.y + r.height - 1).pos);
		}
		final Rectangle empty = map.square(3);
		assertNull("nothing on this square", map.tileAt(empty.x + 5, empty.y + 5));
		assertNull(map.tileAt(0, 0));
		final Dimension size = map.getPreferredSize();
		assertNull(map.tileAt(size.width + 5, 8));
		assertNull(map.tileAt(8, size.height + 5));
		assertEquals("three across, two down", new Dimension(3 * 12 - 2 + 10, 2 * 12 - 2 + 10), size);
	}

	// ── Layout and times ────────────────────────────────────────────────────

	/** The width is settled before the height is asked for, which is what wrapped text needs. */
	@Test
	public void stackedChildrenGetTheirWidthFirst()
	{
		final JPanel stack = new JPanel(new StackLayout(10));
		final JPanel flowing = new JPanel(null)
		{
			@Override
			public Dimension getPreferredSize()
			{
				// The same area whatever its shape, as text is.
				return new Dimension(getWidth(), 20_000 / Math.max(1, getWidth()));
			}
		};
		final JPanel gone = new JPanel();
		gone.setVisible(false);
		final JPanel last = new JPanel(null);
		last.setPreferredSize(new Dimension(5, 30));
		stack.add(flowing);
		stack.add(gone);
		stack.add(last);
		stack.setSize(400, 0);
		assertEquals(50 + 10 + 30, stack.getPreferredSize().height);
		stack.setSize(200, 0);
		assertEquals(100 + 10 + 30, stack.getPreferredSize().height);
		stack.doLayout();
		assertEquals(new Rectangle(0, 110, 200, 30), last.getBounds());
	}

	/** The site has sent the release time both ways, and only one of them reads on Java 11. */
	@Test
	public void theReleaseTimeIsReadWithEitherEnding()
	{
		final Instant now = Instant.parse("2027-01-01T10:00:00Z");
		assertEquals("1d 9h", Text.untilRelease("2027-01-02T19:00:00Z", now));
		assertEquals("1d 9h", Text.untilRelease("2027-01-02T19:00:00+00:00", now));
		assertNull(Text.untilRelease("2026-12-31T19:00:00+00:00", now));
		assertNull(Text.untilRelease("soon", now));

		final String said = Text.moment("2027-01-02T19:00:00+00:00", ZoneId.of("America/New_York"), Locale.US);
		assertNotNull(said);
		// Newer Javas put a narrow space before PM.
		assertEquals("Jan 2, 2027, 2:00 PM", said.replace('\u202f', ' '));
		assertNull(Text.moment(null, ZoneId.of("UTC"), Locale.US));
	}
}
