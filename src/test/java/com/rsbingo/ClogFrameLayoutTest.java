package com.rsbingo;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * The pop-out's collection-log frame has to put every item where the website does.
 *
 * The fixture is the live site's own BingoUtils.clogFrameLayout run over event
 * ZJMJ67LZUD's 259-item log at several board widths, plus variants with pinned
 * sides, a small log and one too big to fit (ids shortened). If bingo-utils.js
 * changes its layout, regenerate the fixture from it and this port has to follow.
 */
public class ClogFrameLayoutTest
{
	private static final double EPS = 1e-6;

	static class Case
	{
		String name;
		int boardCols;
		List<BoardModels.ClogGroup> groups;
		Expected expected;
	}

	static class Expected
	{
		double cols;
		double rows;
		int depth;
		int cellsPerTile;
		Board board;
		List<ExpectedCell> cells;
		List<ExpectedPlate> plates;
	}

	static class Board
	{
		double x;
		double y;
		double size;
	}

	static class ExpectedCell
	{
		double x;
		double y;
		String item;
		String group;
	}

	static class ExpectedPlate
	{
		double x;
		double y;
		String group;
		String edges;
	}

	private static List<Case> cases()
	{
		final InputStream in = ClogFrameLayoutTest.class.getResourceAsStream("/clog_frame_layouts.json");
		assertNotNull("clog_frame_layouts.json missing from test resources", in);
		return new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8),
			new TypeToken<List<Case>>() { }.getType());
	}

	@Test
	public void matchesTheWebsiteForEveryCase()
	{
		final List<Case> cases = cases();
		assertEquals(6, cases.size());
		for (Case c : cases)
		{
			check(c);
		}
	}

	@Test
	public void aLogTooBigForTheBoardHasNoFrame()
	{
		for (Case c : cases())
		{
			if (c.expected == null)
			{
				assertNull(c.name, ClogFrameLayout.of(c.groups, c.boardCols));
				return;
			}
		}
		throw new AssertionError("fixture has no case that does not fit");
	}

	@Test
	public void noLogNoFrame()
	{
		assertNull(ClogFrameLayout.of(null, 4));
		assertNull(ClogFrameLayout.of(new java.util.ArrayList<>(), 4));
	}

	@Test
	public void everyItemIsPlacedOnceAndClearOfTheBoard()
	{
		for (Case c : cases())
		{
			final ClogFrameLayout l = ClogFrameLayout.of(c.groups, c.boardCols);
			if (l == null)
			{
				continue;
			}
			int items = 0;
			for (BoardModels.ClogGroup g : c.groups)
			{
				items += g.items.size();
			}
			assertEquals(c.name, items, l.cells.size());

			final java.util.Set<String> seen = new java.util.HashSet<>();
			for (ClogFrameLayout.Cell cell : l.cells)
			{
				assertTrue(c.name + ": " + cell.item.id + " placed twice", seen.add(cell.item.id));
				final boolean overlapsBoard = cell.x + 1 > l.boardX && cell.x < l.boardX + l.boardSize
					&& cell.y + 1 > l.boardY && cell.y < l.boardY + l.boardSize;
				assertTrue(c.name + ": " + cell.item.id + " sits on the board", !overlapsBoard);
				assertTrue(c.name + ": " + cell.item.id + " outside the frame",
					cell.x >= -EPS && cell.y >= -EPS && cell.x + 1 <= l.cols + EPS && cell.y + 1 <= l.rows + EPS);
			}
		}
	}

	private static void check(Case c)
	{
		final ClogFrameLayout l = ClogFrameLayout.of(c.groups, c.boardCols);
		final Expected e = c.expected;
		if (e == null)
		{
			assertNull(c.name, l);
			return;
		}
		assertNotNull(c.name, l);

		assertEquals(c.name + " cols", e.cols, l.cols, EPS);
		assertEquals(c.name + " rows", e.rows, l.rows, EPS);
		assertEquals(c.name + " depth", e.depth, l.depth);
		assertEquals(c.name + " cellsPerTile", e.cellsPerTile, l.cellsPerTile);
		assertEquals(c.name + " board x", e.board.x, l.boardX, EPS);
		assertEquals(c.name + " board y", e.board.y, l.boardY, EPS);
		assertEquals(c.name + " board size", e.board.size, l.boardSize, EPS);

		// Same items in the same places, in the same order.
		assertEquals(c.name + " cells", e.cells.size(), l.cells.size());
		for (int i = 0; i < e.cells.size(); i++)
		{
			final ExpectedCell want = e.cells.get(i);
			final ClogFrameLayout.Cell got = l.cells.get(i);
			final String at = c.name + " cell " + i + " (" + want.item + ")";
			assertEquals(at, want.item, got.item.id);
			assertEquals(at, want.group, got.group.id);
			assertEquals(at + " x", want.x, got.x, EPS);
			assertEquals(at + " y", want.y, got.y, EPS);
		}

		assertEquals(c.name + " plates", e.plates.size(), l.plates.size());
		final Map<String, String> edgesAt = new HashMap<>();
		for (ClogFrameLayout.Plate p : l.plates)
		{
			edgesAt.put(spot(p.x, p.y), (p.top ? "T" : "") + (p.right ? "R" : "") + (p.bottom ? "B" : "") + (p.left ? "L" : ""));
		}
		for (ExpectedPlate p : e.plates)
		{
			assertEquals(c.name + " plate at " + spot(p.x, p.y) + " of " + p.group, p.edges, edgesAt.get(spot(p.x, p.y)));
		}
	}

	private static String spot(double x, double y)
	{
		return Math.round(x * 100) + "," + Math.round(y * 100);
	}
}
