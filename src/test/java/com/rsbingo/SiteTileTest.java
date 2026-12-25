package com.rsbingo;

import com.google.gson.Gson;
import okhttp3.OkHttpClient;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * The pop-out's site-style tiles: the figures they print, which have to be the ones
 * game.html prints for the same board.
 */
public class SiteTileTest
{
	private static final RsBingoConfig NO_IMAGES = new RsBingoConfig()
	{
		@Override
		public boolean showTileImages()
		{
			return false;
		}
	};

	private static BoardModels.Board board(String json)
	{
		return new Gson().fromJson(json, BoardModels.Board.class);
	}

	private static SiteTile tile(BoardModels.Board b, int index)
	{
		return new SiteTile(b.board.get(index), b, new TileImageCache(new OkHttpClient()),
			NO_IMAGES, "https://rs-bingo.com", () -> { });
	}

	/** Four Showdown tiles: two share a title, one has reached nothing, one is maxed. */
	private static final String SHOWDOWN = "{\"format\":\"Showdown\",\"cols\":2,\"rows\":2,\"numTiers\":5,"
		+ "\"board\":["
		+ "{\"pos\":1,\"title\":\"Raids\",\"tier\":1,\"maxTier\":5,\"earned\":150,\"score\":1500,\"tierThreshold\":1000},"
		+ "{\"pos\":2,\"title\":\"Raids\",\"tier\":3,\"maxTier\":5,\"earned\":325,\"score\":3250,\"tierThreshold\":1000},"
		+ "{\"pos\":3,\"title\":\"Slayer\",\"tier\":0,\"maxTier\":5,\"earned\":0,\"score\":400,\"tierThreshold\":1000},"
		+ "{\"pos\":4,\"title\":\"\",\"tier\":5,\"maxTier\":5,\"earned\":400,\"score\":5232000,\"tierThreshold\":1000000}]}";

	@Test
	public void earnedPointsAreTheServersOwn()
	{
		final BoardModels.Board b = board(SHOWDOWN);
		// Same title, different figures: each tile shows its own.
		assertEquals(Integer.valueOf(150), tile(b, 0).earned());
		assertEquals(Integer.valueOf(325), tile(b, 1).earned());
		assertEquals(Integer.valueOf(0), tile(b, 2).earned());
		assertEquals(Integer.valueOf(400), tile(b, 3).earned());
	}

	@Test
	public void earnedIsBlankFromAnOlderServerAndZeroWithoutTags()
	{
		final BoardModels.Board b = board(SHOWDOWN);
		// A server that predates the field: a blank box, not a guess.
		b.board.get(0).earned = null;
		assertNull(tile(b, 0).earned());
		// No tags, no score: game.html shows 0 whatever the breakdown paid.
		b.board.get(1).score = null;
		b.board.get(1).tierThreshold = null;
		assertEquals(Integer.valueOf(0), tile(b, 1).earned());
	}

	@Test
	public void barShowsProgressWithinTheCurrentTier()
	{
		final BoardModels.Board b = board(SHOWDOWN);
		// 1500 at 1000 a tier: T1, and halfway to T2.
		assertEquals(50.0, tile(b, 0).barPercent(), 1e-9);
		assertEquals("500 / 1K", tile(b, 0).scoreText());
		assertEquals(25.0, tile(b, 1).barPercent(), 1e-9);
		assertEquals(40.0, tile(b, 2).barPercent(), 1e-9);
		// Top tier: full, with what is over the last threshold beside it, as the site.
		assertEquals(100.0, tile(b, 3).barPercent(), 1e-9);
		assertEquals("232K / 1M", tile(b, 3).scoreText());
	}

	/** The count on a slot: the site's size on a big tile, and readable on a small one. */
	@Test
	public void itemCountsStayReadable()
	{
		// "4/4" is about one and a half times as wide as its font size.
		final double em = 1.5;
		// A strip slot is 12cqw. On a 400px tile the site's own size is the bigger.
		assertEquals(3.8 * 4, SiteTile.countSize(48, 4, em), 1e-9);
		// On a 260px tile and down it is held at 11px, while that fits.
		assertEquals(11, SiteTile.countSize(12 * 2.6, 2.6, em), 1e-9);
		// On a 138px tile the site's size would be 5px. All the slot has room for instead.
		final double small = SiteTile.countSize(12 * 1.38, 1.38, em);
		assertTrue("only " + small + "px", small > 7);
		assertTrue("wider than its slot", small * em <= 12 * 1.38);
		// Never smaller than the site's, however long the text.
		assertEquals(3.8 * 1.38, SiteTile.countSize(12 * 1.38, 1.38, 4), 1e-9);
	}

	@Test
	public void completedCountsEverySquareAsTheSiteDoes()
	{
		final BoardModels.Board b = board(SHOWDOWN);
		// Only the maxed tile; done is the checklist on Showdown and is not consulted.
		b.board.get(0).done = true;
		assertEquals(1, b.completedCount());
		assertTrue(b.board.get(3).completeOn(b));
		assertFalse(b.board.get(0).completeOn(b));
	}

	@Test
	public void hybridTilesShowWhatTheyAreWorthFromTheStart()
	{
		final BoardModels.Board b = board("{\"format\":\"Hybrid\",\"cols\":2,\"rows\":1,\"board\":["
			+ "{\"pos\":1,\"title\":\"Beasts\",\"tileType\":\"showdown\",\"points\":10,\"done\":true,"
			+ "\"score\":110000,\"tierThreshold\":100000},"
			+ "{\"pos\":2,\"title\":\"Zenytes\",\"tileType\":\"blackout\",\"points\":10,\"done\":false}]}");
		// Finished or not, as game.html: there are no tiers to have paid part of it.
		assertEquals(Integer.valueOf(10), tile(b, 0).earned());
		assertEquals(Integer.valueOf(10), tile(b, 1).earned());
		b.board.get(0).done = false;
		assertEquals(Integer.valueOf(10), tile(b, 0).earned());
		b.board.get(0).done = true;

		assertEquals(100.0, tile(b, 0).barPercent(), 1e-9);
		// Over the one threshold by 10K, which is what the site's bar is labelled with.
		assertEquals("10K / 100K", tile(b, 0).scoreText());
		assertEquals(1, b.completedCount());
	}

	@Test
	public void theStatusBoxSaysHowFarAlongEachKindOfTileIs()
	{
		final BoardModels.Board b = board("{\"format\":\"Hybrid\",\"cols\":3,\"rows\":2,\"board\":["
			+ "{\"pos\":1,\"title\":\"Hats\",\"tileType\":\"blackout\",\"points\":20,\"collected\":4,\"required\":10},"
			+ "{\"pos\":2,\"title\":\"Fish\",\"tileType\":\"blackout\",\"points\":10,"
			+ "\"xp\":{\"skill\":\"fishing\",\"collected\":11234567,\"required\":25000000}},"
			+ "{\"pos\":3,\"title\":\"Fish\",\"tileType\":\"blackout\",\"points\":10,"
			+ "\"xp\":{\"skill\":\"fishing\",\"collected\":100,\"required\":25000000}},"
			+ "{\"pos\":4,\"title\":\"Done\",\"tileType\":\"blackout\",\"points\":10,\"done\":true,\"collected\":3,\"required\":3},"
			+ "{\"pos\":5,\"title\":\"Beasts\",\"tileType\":\"showdown\",\"points\":20,\"score\":5,\"tierThreshold\":100000},"
			+ "{\"pos\":6,\"title\":\"Beasts\",\"tileType\":\"showdown\",\"points\":20,\"done\":true,\"score\":100000,\"tierThreshold\":100000}]}");
		assertEquals("4/10", tile(b, 0).statusText());
		assertEquals(40.0, tile(b, 0).barPercent(), 1e-9);
		assertEquals("44%", tile(b, 1).statusText());
		assertEquals("<1%", tile(b, 2).statusText());
		assertNull("a tick", tile(b, 3).statusText());
		assertEquals(1, tile(b, 4).statusText().length());
		assertNull("a tick", tile(b, 5).statusText());
		assertEquals("T1", tile(board(SHOWDOWN), 0).statusText());
	}

	@Test
	public void longNamesTakeASecondLineBeforeTheyLoseAnything()
	{
		final java.awt.Font font = Brand.site(true, 11);
		final java.awt.font.FontRenderContext frc = new java.awt.font.FontRenderContext(null, true, true);
		assertEquals(java.util.Arrays.asList("Cabbages!"), SiteTile.nameLines("Cabbages!", font, frc, 150));
		assertEquals(java.util.Arrays.asList("Nineteen Cabbages", "And Potatoes"),
			SiteTile.nameLines("Nineteen Cabbages And Potatoes", font, frc, 150));
		final java.util.List<String> cut = SiteTile.nameLines("Something Far Too Long For Either Of The Two Lines It Gets", font, frc, 100);
		assertEquals(2, cut.size());
		assertTrue(cut.get(1).endsWith("…") || cut.get(1).endsWith("..."));
	}
	@Test
	public void numbersAreShortenedAsTheSiteShortensThem()
	{
		assertEquals("1M", SiteTile.shortNumber(1_000_000));
		assertEquals("1.5M", SiteTile.shortNumber(1_500_000));
		assertEquals("10M", SiteTile.shortNumber(10_000_000));
		assertEquals("285K", SiteTile.shortNumber(284_600));
		assertEquals("1K", SiteTile.shortNumber(1_000));
		assertEquals("422.5", SiteTile.shortNumber(422.5));
		assertEquals("0", SiteTile.shortNumber(0));
	}
}
