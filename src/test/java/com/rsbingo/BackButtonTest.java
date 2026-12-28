package com.rsbingo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import java.awt.Component;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.awt.LayoutManager2;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import javax.swing.JButton;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import okhttp3.OkHttpClient;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;

/** "Back to board" is on screen however far down an open tile or collection-log item is scrolled. */
public class BackButtonTest
{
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
		panel.showBoard(board());
		SwingUtilities.invokeAndWait(() -> { });
	}

	/** A tile with a lot to say, and a log with a long set: each outruns the room it gets here. */
	static BoardModels.Board board()
	{
		final StringBuilder items = new StringBuilder();
		for (int i = 0; i < 90; i++)
		{
			items.append(i == 0 ? "" : ",").append("{\"id\":\"i").append(i).append("\",\"name\":\"Item ").append(i).append("\",\"pts\":5}");
		}
		return new Gson().fromJson("{\"eventId\":\"DEMO01\",\"name\":\"Demo\",\"format\":\"Hybrid\",\"cols\":1,\"rows\":1,\"team\":\"Red\","
			+ "\"teams\":[{\"name\":\"Red\",\"points\":1}],\"board\":[{\"pos\":1,\"title\":\"A tile\",\"description\":\""
			+ String.join(" ", Collections.nCopies(150, "Words that go on")) + "\"}],"
			+ "\"clog\":{\"itemsDone\":0,\"itemsTotal\":90,\"groups\":[{\"id\":\"g\",\"name\":\"A long set\",\"bonus\":10,"
			+ "\"items\":[" + items + "]}]}}", BoardModels.Board.class);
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

	/** Nothing here is in a window, so nothing tells a layout that keeps sizes that they have changed. */
	private static void forgetSizes(Component c)
	{
		if (c instanceof Container)
		{
			final Container in = (Container) c;
			if (in.getLayout() instanceof LayoutManager2)
			{
				((LayoutManager2) in.getLayout()).invalidateLayout(in);
			}
			for (Component child : in.getComponents())
			{
				forgetSizes(child);
			}
		}
	}

	private static void settle(Component root, int width, int height) throws Exception
	{
		for (int i = 0; i < 3; i++)
		{
			SwingUtilities.invokeAndWait(() ->
			{
				root.setSize(width, height);
				forgetSizes(root);
				layout(root);
			});
		}
	}

	/** Everything of a type, or only what can be seen: CardLayout hides the cards behind the one showing. */
	private static <T extends Component> List<T> find(Component in, Class<T> type, boolean seen)
	{
		final List<T> out = new ArrayList<>();
		if (seen && !in.isVisible())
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
				out.addAll(find(c, type, seen));
			}
		}
		return out;
	}

	private static List<JButton> backs(Component root)
	{
		return find(root, JButton.class, true).stream()
			.filter(b -> "< Back to board".equals(b.getText())).collect(Collectors.toList());
	}

	private static void click(Component c) throws Exception
	{
		SwingUtilities.invokeAndWait(() -> c.dispatchEvent(
			new MouseEvent(c, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0, 5, 5, 1, false)));
		// Opening something puts it back to its top, once it is laid out.
		SwingUtilities.invokeAndWait(() -> { });
	}

	private static void staysPutAndGoesBack(Component root, Class<? extends Component> view, int width, int height) throws Exception
	{
		settle(root, width, height);
		assertEquals("it is open", 1, find(root, view, true).size());
		assertEquals("one way back", 1, backs(root).size());
		final JButton back = backs(root).get(0);
		SwingUtilities.invokeAndWait(() ->
		{
			final JScrollPane list = (JScrollPane) SwingUtilities.getAncestorOfClass(JScrollPane.class, find(root, view, true).get(0));
			final JScrollBar bar = list.getVerticalScrollBar();
			final Rectangle around = SwingUtilities.convertRectangle(list.getParent(), list.getBounds(), root);
			for (int at : new int[]{0, bar.getMaximum()})
			{
				bar.setValue(at);
				final Rectangle where = SwingUtilities.convertRectangle(back.getParent(), back.getBounds(), root);
				assertTrue("at " + at + ": " + where, new Rectangle(root.getSize()).contains(where));
				assertFalse("over what scrolls: " + where + " " + around, where.intersects(around));
				assertEquals("starts where the rest does", around.x, where.x);
				assertEquals("and stops there too", around.x + around.width - Brand.SCROLLBAR, where.x + where.width);
			}
			assertTrue("it did scroll", bar.getValue() > 0);
			back.doClick();
		});
		assertTrue("back on the board", find(root, view, true).isEmpty());
		assertTrue(backs(root).isEmpty());
	}

	@Test
	public void inTheSidePanel() throws Exception
	{
		settle(panel, 242, 900);
		click(find(panel, TileCell.class, true).get(0));
		staysPutAndGoesBack(panel, TileDetailPanel.class, 242, 340);

		click(find(panel, ClogCell.class, false).get(0));
		staysPutAndGoesBack(panel, ClogItemPanel.class, 242, 340);
	}

	@Test
	public void inTheFullBoard() throws Exception
	{
		Assume.assumeFalse("a window needs a screen", GraphicsEnvironment.isHeadless());
		final BoardWindow[] window = new BoardWindow[1];
		SwingUtilities.invokeAndWait(() -> window[0] = panel.buildPopout());
		try
		{
			final Container content = window[0].getContentPane();
			settle(content, 1000, 560);
			click(find(content, SiteTile.class, true).get(0));
			staysPutAndGoesBack(content, TileDetailPanel.class, 1000, 560);

			click(find(content, ClogCell.class, false).get(0));
			staysPutAndGoesBack(content, ClogItemPanel.class, 1000, 560);
		}
		finally
		{
			SwingUtilities.invokeAndWait(window[0]::dispose);
		}
	}
}
