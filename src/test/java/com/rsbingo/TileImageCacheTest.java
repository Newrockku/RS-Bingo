package com.rsbingo;

import java.awt.image.BufferedImage;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * The cache is bounded by memory, not by count: a collection log adds hundreds of
 * small icons, and a count cap sized for tile art evicted them on every refresh.
 */
public class TileImageCacheTest
{
	private static BufferedImage square(int side)
	{
		return new BufferedImage(side, side, BufferedImage.TYPE_INT_ARGB);
	}

	@Test
	public void aWholeLogOfIconsFitsAlongsideTheBoard()
	{
		final TileImageCache cache = new TileImageCache(null);

		// A 7x7 board of full-size art, then 300 icons at the size the log keeps them.
		for (int i = 0; i < 49; i++)
		{
			cache.store("tile" + i, square(TileImageCache.MAX_DIM));
		}
		for (int i = 0; i < 300; i++)
		{
			cache.store("icon" + i, square(TileImageCache.ICON_DIM));
		}

		assertEquals("nothing evicted", 349, cache.cachedCount());
		assertTrue(cache.cachedBytes() <= TileImageCache.MAX_BYTES);
	}

	/** The side panel and the pop-out each keep their own size of the same art. */
	@Test
	public void aBigBoardFitsAtBothSizesWithItsLog()
	{
		final TileImageCache cache = new TileImageCache(null);
		for (int i = 0; i < 64; i++)
		{
			cache.store("tile" + i, square(TileImageCache.MAX_DIM));
			cache.store("large" + i, square(TileImageCache.LARGE_DIM));
		}
		for (int i = 0; i < 500; i++)
		{
			cache.store("icon" + i, square(TileImageCache.ICON_DIM));
		}
		assertEquals("nothing evicted", 628, cache.cachedCount());
	}

	@Test
	public void overBudgetDropsTheLeastRecentlyUsed()
	{
		final TileImageCache cache = new TileImageCache(null);
		final long each = TileImageCache.weigh(square(TileImageCache.MAX_DIM));
		final int fits = (int) (TileImageCache.MAX_BYTES / each);

		for (int i = 0; i < fits; i++)
		{
			cache.store("k" + i, square(TileImageCache.MAX_DIM));
		}
		// Touch the oldest, so it is no longer the least recently used.
		assertNotNull(cache.cached("k0"));

		cache.store("new", square(TileImageCache.MAX_DIM));

		assertNotNull(cache.cached("k0"));
		assertNull("k1 was the least recently used", cache.cached("k1"));
		assertNotNull(cache.cached("new"));
		assertTrue(cache.cachedBytes() <= TileImageCache.MAX_BYTES);
	}

	@Test
	public void replacingAnEntryDoesNotCountItTwice()
	{
		final TileImageCache cache = new TileImageCache(null);
		cache.store("a", square(10));
		cache.store("a", square(10));
		assertEquals(TileImageCache.weigh(square(10)), cache.cachedBytes());
	}

	@Test
	public void theImageJustStoredIsKeptEvenWhenItAloneIsOverBudget()
	{
		final TileImageCache cache = new TileImageCache(null);
		cache.store("small", square(10));
		final int side = (int) Math.sqrt(TileImageCache.MAX_BYTES / 4.0) + 10;
		cache.store("huge", square(side));

		assertNotNull("whoever asked for it is about to draw it", cache.cached("huge"));
		assertNull(cache.cached("small"));
	}

	/** The panel and the pop-out ask for the same art together; both have to get it. */
	@Test
	public void everyoneWhoAskedForAPictureGetsIt()
	{
		final TileImageCache cache = new TileImageCache(null);
		final java.util.List<String> got = new java.util.ArrayList<>();
		assertTrue("the first to ask fetches it", cache.joinQueue("a", img -> got.add("panel")));
		assertFalse("the second only waits", cache.joinQueue("a", img -> got.add("pop-out")));
		cache.leaveQueue("a").forEach(w -> w.accept(square(1)));
		assertEquals(java.util.Arrays.asList("panel", "pop-out"), got);
		assertTrue("nobody is told twice", cache.leaveQueue("a").isEmpty());
		assertTrue("and it can be asked for again", cache.joinQueue("a", img -> { }));
	}
}
