package com.rsbingo;

import com.google.gson.Gson;
import java.awt.Component;
import java.awt.Rectangle;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import okhttp3.OkHttpClient;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * The pop-out's board area at sizes a window can actually be dragged to: every log
 * item placed, none on the board or past the edge, and the board square.
 */
public class FramedBoardTest
{
	private static BoardModels.Board sample()
	{
		return new Gson().fromJson(new InputStreamReader(
			FramedBoardTest.class.getResourceAsStream("/board_clog_sample.json"), StandardCharsets.UTF_8),
			BoardModels.Board.class);
	}

	/** Pictures off, so nothing is fetched. */
	private static final RsBingoConfig NO_IMAGES = new RsBingoConfig()
	{
		@Override
		public boolean showTileImages()
		{
			return false;
		}
	};

	private static FramedBoard framed(BoardModels.Board board, int w, int h)
	{
		final FramedBoard f = new FramedBoard(new TileImageCache(new OkHttpClient()), NO_IMAGES,
			"https://rs-bingo.com", t -> { }, i -> { });
		f.show(board);
		f.setSize(w, h);
		f.doLayout();
		return f;
	}

	private static <T extends Component> List<T> children(FramedBoard f, Class<T> type)
	{
		final List<T> out = new ArrayList<>();
		for (Component c : f.getComponents())
		{
			if (type.isInstance(c))
			{
				out.add(type.cast(c));
			}
		}
		return out;
	}

	@Test
	public void logItemsSurroundTheBoardAtAnySize()
	{
		final BoardModels.Board board = sample();
		for (int[] size : new int[][]{{640, 480}, {1000, 800}, {1920, 1040}, {700, 1200}})
		{
			final FramedBoard f = framed(board, size[0], size[1]);
			assertTrue(f.framesLog());

			final List<ClogCell> cells = children(f, ClogCell.class);
			assertEquals(19, cells.size());

			final List<SiteTile> tiles = children(f, SiteTile.class);
			assertEquals(board.board.size(), tiles.size());
			final Rectangle grid = f.boardBounds();
			final String at = size[0] + "x" + size[1];
			assertEquals(at, grid.width, grid.height, 1);
			for (SiteTile t : tiles)
			{
				assertTrue(at + ": tile " + t.tile().pos + " off the board", grid.contains(t.getBounds()));
			}

			final Rectangle whole = new Rectangle(0, 0, size[0], size[1]);
			for (ClogCell c : cells)
			{
				final Rectangle r = c.getBounds();
				assertTrue(at + ": " + c.item().id + " has no size", r.width > 0 && r.height > 0);
				assertFalse(at + ": " + c.item().id + " on the board", r.intersects(grid));
				assertTrue(at + ": " + c.item().id + " off the edge", whole.contains(r));
			}
		}
	}

	@Test
	public void hiddenTilesMeanNoLogAndJustTheBoard()
	{
		final BoardModels.Board board = sample();
		board.hiddenTiles = true;
		final FramedBoard f = framed(board, 1000, 800);
		assertFalse(f.framesLog());
		assertTrue(children(f, ClogCell.class).isEmpty());
	}

	@Test
	public void withoutALogTheBoardFillsTheSpace()
	{
		final BoardModels.Board board = sample();
		board.clog = null;
		final FramedBoard f = framed(board, 1000, 800);
		assertFalse(f.framesLog());

		final Rectangle grid = f.boardBounds();
		// The height is the limit: everything but the margins.
		assertTrue("board only " + grid.height + "px tall", grid.height >= 800 - 40);
	}

	@Test
	public void tilesAreSquareWithEvenGutters()
	{
		final BoardModels.Board board = sample();
		// No log, so the board has the window to itself and its tiles are big. The
		// sample lists two squares; fill the rest so every square has a tile.
		board.clog = null;
		while (board.board.size() < board.cols * board.rows)
		{
			final BoardModels.BoardTile t = new BoardModels.BoardTile();
			t.pos = board.board.size() + 1;
			t.empty = true;
			board.board.add(t);
		}
		final FramedBoard f = framed(board, 1400, 1000);
		final List<SiteTile> tiles = children(f, SiteTile.class);
		final int cols = board.cols;
		final Rectangle first = tiles.get(0).getBounds();
		for (int i = 0; i < tiles.size(); i++)
		{
			final Rectangle r = tiles.get(i).getBounds();
			assertEquals("tile " + i + " square", r.width, r.height, 1);
			assertEquals("tile " + i + " same size", first.width, r.width, 1);
			if (i % cols > 0)
			{
				final Rectangle left = tiles.get(i - 1).getBounds();
				// The site's 10px gutter, at a size where tiles are well over 160px.
				assertEquals("gutter before tile " + i, 10, r.x - (left.x + left.width), 1);
			}
		}
	}
}
