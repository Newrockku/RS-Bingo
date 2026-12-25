package com.rsbingo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import java.awt.Component;
import java.awt.Container;
import java.awt.Rectangle;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.text.JTextComponent;
import okhttp3.OkHttpClient;
import org.junit.Before;
import org.junit.Test;

/** The side panel's board view: what is in it, and that its parts line up. */
public class SidePanelTest
{
	/** What the client gives a panel, and the width the plugin is laid out for. */
	private static final int[] WIDTHS = {242, 225};

	private RsBingoPanel panel;

	@Before
	public void build() throws Exception
	{
		final OkHttpClient http = new OkHttpClient();
		final RsBingoConfig config = new RsBingoConfig()
		{
			@Override
			public boolean showTileImages()
			{
				return false;
			}
		};
		SwingUtilities.invokeAndWait(() -> panel = new RsBingoPanel(new RsBingoApi(http, new Gson()), new TileImageCache(http),
			config, "http://localhost", () -> { }, t -> { }, t -> { }, e -> { }, b -> { }, (k, v) -> { }, f -> { }));
	}

	private static BoardModels.Board board(String more)
	{
		final StringBuilder tiles = new StringBuilder();
		for (int i = 1; i <= 49; i++)
		{
			tiles.append(i == 1 ? "" : ",").append("{\"pos\":").append(i).append(",\"title\":\"Tile ").append(i)
				.append("\",\"done\":").append(i <= 3).append('}');
		}
		return new Gson().fromJson("{\"eventId\":\"DEMO01\",\"name\":\"A demo event with quite a long name to it\",\"format\":\"Hybrid\","
			+ "\"cols\":7,\"rows\":7,\"startDate\":\"2999-01-01T00:00:00Z\",\"team\":\"Red\",\"teams\":[{\"name\":\"Blue\",\"points\":2000},"
			+ "{\"name\":\"Red\",\"points\":1250,\"players\":[\"One\",\"Two\",\"Three\",\"Four\",\"Five\"]}],"
			+ "\"board\":[" + tiles + "]" + more + "}", BoardModels.Board.class);
	}

	private void show(BoardModels.Board board, int width) throws Exception
	{
		panel.showBoard(board);
		settle(width);
	}

	private void settle(int width) throws Exception
	{
		SwingUtilities.invokeAndWait(() -> panel.setSize(width, 900));
		for (int i = 0; i < 3; i++)
		{
			SwingUtilities.invokeAndWait(() -> layout(panel));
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

	private List<String> words()
	{
		final List<String> out = new ArrayList<>();
		find(panel, JLabel.class).forEach(l -> out.add(l.getText()));
		find(panel, JTextComponent.class).forEach(l -> out.add(l.getText()));
		return out;
	}

	private Rectangle at(Component c)
	{
		return SwingUtilities.convertRectangle(c.getParent(), c.getBounds(), panel);
	}

	@Test
	public void theCardSaysHowTheTeamIsDoing() throws Exception
	{
		show(board(",\"codeword\":\"swordfish\""), 242);
		assertTrue(words().toString(), words().containsAll(Arrays.asList(
			"A demo event with quite a long name to it", "1,250", "3/49", "Codeword: swordfish")));
	}

	/** What someone who has just installed it sees. */
	@Test
	public void aPanelWithNoEventIsNotFullOfEmptyBoxes() throws Exception
	{
		settle(242);
		assertEquals(new ArrayList<String>(), find(panel, JLabel.class).stream().map(JLabel::getText)
			.filter(t -> !t.isEmpty()).collect(java.util.stream.Collectors.toList()));
		assertTrue(find(panel, Brand.RoundedPanel.class).isEmpty());
	}

	/** An event's summary comes first, with no team yet and so nothing to count. */
	@Test
	public void anEventWithoutATeamYetHasNoFigures() throws Exception
	{
		final BoardModels.Board summary = board("");
		summary.team = null;
		final SummaryCard card = new SummaryCard(() -> { });
		card.show(summary);
		assertTrue(card.isVisible());
		assertTrue("no way into a board that is not there", find(card, JButton.class).isEmpty());
		card.show(null);
		assertFalse(card.isVisible());
	}

	@Test
	public void theFullBoardButtonIsInTheMiddle() throws Exception
	{
		for (int width : WIDTHS)
		{
			show(board(""), width);
			final Rectangle button = at(find(find(panel, SummaryCard.class).get(0), JButton.class).get(0));
			assertEquals(width / 2.0, button.getCenterX(), 1);
		}
	}

	/** The dropdowns, the card, the board and the lists all start and stop at the same place. */
	@Test
	public void everythingSharesOnePairOfEdges() throws Exception
	{
		for (int width : WIDTHS)
		{
			show(board(""), width);
			final Rectangle card = at(find(panel, SummaryCard.class).get(0));
			assertEquals("as much on the left as on the right", card.x, width - card.x - card.width);
			final List<TileCell> tiles = find(panel, TileCell.class);
			assertEquals(49, tiles.size());
			assertEquals(card.x, at(tiles.get(0)).x);
			assertEquals(card.x + card.width, at(tiles.get(6)).x + at(tiles.get(6)).width);
			for (JComboBox<?> box : find(panel, JComboBox.class))
			{
				assertEquals(card.x + card.width, at(box).x + at(box).width);
			}
		}
	}

	/** A dropdown set up by hand keeps the client's grey arrow, in every theme. The one for submitting did. */
	@Test
	public void everyDropdownIsInTheThemesColours() throws Exception
	{
		show(board(""), 242);
		for (int i = 0; i < 2; i++)
		{
			final List<JComboBox<?>> boxes = new ArrayList<>();
			dropdowns(panel, boxes);
			assertEquals("event, team, theme and the drop to submit", 4, boxes.size());
			for (JComboBox<?> box : boxes)
			{
				final Object style = box.getClientProperty("FlatLaf.style");
				assertTrue("left as the client draws it", style instanceof java.util.Map);
				assertEquals(Brand.ACCENT, ((java.util.Map<?, ?>) style).get("buttonArrowColor"));
				assertEquals(Brand.BG_WELL, ((java.util.Map<?, ?>) style).get("buttonBackground"));
			}
			panel.reskin();
			settle(242);
		}
	}

	/** The hidden ones too, which is what the submit box is until a tile is open. */
	private static void dropdowns(Component in, List<JComboBox<?>> out)
	{
		if (in instanceof JComboBox)
		{
			out.add((JComboBox<?>) in);
		}
		else if (in instanceof Container)
		{
			for (Component c : ((Container) in).getComponents())
			{
				dropdowns(c, out);
			}
		}
	}

	@Test
	public void tilesAreSquareToAPixelAndNeverTouch()
	{
		for (int cols = 3; cols <= 12; cols++)
		{
			for (int width = 209; width <= 226; width++)
			{
				final JPanel grid = new JPanel(new EvenGrid(cols, 3));
				for (int i = 0; i < cols * cols; i++)
				{
					grid.add(new JPanel());
				}
				grid.setSize(width, EvenGrid.heightFor(width, cols, cols, 3));
				grid.doLayout();
				assertEquals(grid.getHeight(), grid.getPreferredSize().height);
				for (int i = 0; i < grid.getComponentCount(); i++)
				{
					final Rectangle r = grid.getComponent(i).getBounds();
					assertTrue(cols + " in " + width + ": " + r, Math.abs(r.width - r.height) <= 1);
					if (i % cols > 0)
					{
						final Rectangle before = grid.getComponent(i - 1).getBounds();
						final int gap = r.x - before.x - before.width;
						assertTrue(cols + " in " + width + ": gap " + gap, gap >= 2 && gap <= 4);
					}
				}
				final Rectangle last = grid.getComponent(cols * cols - 1).getBounds();
				assertEquals(width, last.x + last.width);
				assertEquals(grid.getHeight(), last.y + last.height);
			}
		}
	}

	/**
	 * The panel is rebuilt with the theme, and its board came back a row short until
	 * something else made Swing think again. Only in a window: without one Swing remembers
	 * no sizes, so it has none to get wrong.
	 */
	@Test
	public void theWholeBoardIsThereAfterAThemeChange() throws Exception
	{
		org.junit.Assume.assumeFalse(java.awt.GraphicsEnvironment.isHeadless());
		for (int width : WIDTHS)
		{
			SwingUtilities.invokeAndWait(() ->
			{
				final javax.swing.JFrame frame = new javax.swing.JFrame();
				frame.setUndecorated(true);
				frame.getContentPane().add(panel);
				frame.setSize(width, 900);
				frame.addNotify();
				frame.validate();
			});
			show(board(""), width);
			for (int i = 0; i < 3; i++)
			{
				panel.reskin();
				panel.reskin();
				settle(width);
				final List<TileCell> tiles = find(panel, TileCell.class);
				final Rectangle last = at(tiles.get(48));
				final JLabel under = find(panel, JLabel.class).stream().filter(l -> "STANDINGS".equals(l.getText())).findFirst().get();
				assertTrue(width + ": " + last + " runs into " + at(under), last.y + last.height <= at(under).y);
				assertEquals(at(tiles.get(0)).height, last.height, 1);
			}
		}
	}

	/** Your own name is what you look for, so it is not somewhere in a list of fifty. */
	@Test
	public void youComeFirstInTheTeam() throws Exception
	{
		show(board(""), 242);
		panel.setLocalPlayer("Four");
		settle(242);
		final List<JLabel> names = new ArrayList<>();
		for (JLabel l : find(panel, JLabel.class))
		{
			if (Arrays.asList("One", "Two", "Three", "Four  (you)", "Five").contains(l.getText()))
			{
				names.add(l);
			}
		}
		assertEquals(5, names.size());
		assertEquals("Four  (you)", names.get(0).getText());
		assertEquals("two to a row", at(names.get(1)).y, at(names.get(2)).y);
		assertTrue(at(names.get(0)).y < at(names.get(1)).y);
	}

	/** The line for loading and errors takes no room while there is nothing to say. */
	@Test
	public void aRefreshSaysNothingAndAnErrorGoesWhenItIsOver() throws Exception
	{
		show(board(""), 242);
		final int top = at(find(panel, SummaryCard.class).get(0)).y;
		panel.setStatus("Something went wrong and it takes more than one line to say what that was.");
		settle(242);
		final JTextArea said = find(panel, JTextArea.class).stream().filter(t -> t.getText().startsWith("Something")).findFirst().get();
		assertTrue("wrapped, not cut", said.getHeight() > 2 * said.getFontMetrics(said.getFont()).getHeight() - 4);
		assertTrue(at(find(panel, SummaryCard.class).get(0)).y > top);
		show(board(""), 242);
		assertEquals(top, at(find(panel, SummaryCard.class).get(0)).y);
	}

	@Test
	public void clearingTheEventLeavesNothingOfItBehind() throws Exception
	{
		show(board(""), 242);
		panel.clearBoard();
		settle(242);
		assertTrue(find(panel, SummaryCard.class).isEmpty());
		assertTrue(find(panel, TileCell.class).isEmpty());
		assertTrue(find(panel, JComboBox.class).isEmpty());
		assertFalse(words().toString(), words().contains("Blue") || words().contains("One") || words().contains("STANDINGS"));
	}

	/** The code is for reading out to somebody, so it is always in the tooltip. */
	@Test
	public void eventsAreListedByNameUnlessTwoShareOne()
	{
		final JComboBox<BoardModels.EventSummary> box = new JComboBox<>();
		RsBingoPanel.showEventNames(box);
		final BoardModels.EventSummary first = event("DEMO01", "A demo");
		box.addItem(first);
		assertEquals("A demo", shown(box, first));
		assertEquals("Event code: DEMO01", box.getToolTipText());

		final BoardModels.EventSummary unnamed = event("DEMO02", null);
		box.addItem(unnamed);
		assertTrue(shown(box, unnamed).contains("DEMO02"));
		assertEquals("A demo", shown(box, first));

		final BoardModels.EventSummary same = event("DEMO03", "A demo");
		box.addItem(same);
		assertTrue(shown(box, first).contains("DEMO01"));
		assertTrue(shown(box, same).contains("DEMO03"));
	}

	private static BoardModels.EventSummary event(String id, String name)
	{
		final BoardModels.EventSummary e = new BoardModels.EventSummary();
		e.eventId = id;
		e.name = name;
		return e;
	}

	private static String shown(JComboBox<BoardModels.EventSummary> box, BoardModels.EventSummary e)
	{
		return ((JLabel) box.getRenderer().getListCellRendererComponent(new javax.swing.JList<>(), e, 0, false, false)).getText();
	}

	/** At fourteen pixels wide, one side a shade off the other is plain to see. */
	@Test
	public void theLockIsTheSameOnBothSides()
	{
		for (int width = 8; width <= 32; width += 2)
		{
			final java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(
				width, Brand.lockHeight(width), java.awt.image.BufferedImage.TYPE_INT_ARGB);
			final java.awt.Graphics2D g = img.createGraphics();
			Brand.lock(g, 0, 0, width);
			g.dispose();
			boolean hole = false;
			for (int y = 0; y < img.getHeight(); y++)
			{
				for (int x = 0; x < width / 2; x++)
				{
					assertEquals(width + " wide, at " + x + "," + y, img.getRGB(x, y) >>> 24, img.getRGB(width - 1 - x, y) >>> 24, 2);
				}
				hole |= y > img.getHeight() / 2 && img.getRGB(width / 2, y) >>> 24 == 0;
			}
			assertTrue(width + " wide has a keyhole", hole);
			assertTrue("stands on its box", img.getRGB(width / 2, img.getHeight() - 1) >>> 24 > 200);
		}
	}

	@Test
	public void hiddenTilesSayWhenTheyComeOut()
	{
		final Instant now = Instant.parse("2027-01-01T10:00:00Z");
		assertEquals("Tiles revealed in 1d 9h", SummaryCard.hiddenText("2027-01-02T19:00:00Z", now));
		assertEquals("Tiles hidden by the organiser", SummaryCard.hiddenText(null, now));
	}
}
