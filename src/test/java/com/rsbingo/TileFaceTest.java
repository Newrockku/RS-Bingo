package com.rsbingo;

import com.google.gson.Gson;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * An item tile's slots have to land where the site puts them. The fixture is the site's
 * own js/tile-face.js and css/tile-face.css, laid out by a browser on a 1000px tile and
 * measured: one entry per shape of tile, with and without a picture. If the site's tile
 * changes, measure it again and update {@link TileFace} until this passes.
 */
public class TileFaceTest
{
	private static class Fixture
	{
		List<Case> cases;
		List<List<String>> slugs;
	}

	private static class Case
	{
		int singles;
		List<Integer> sets;
		int pick;
		boolean art;
		/** Null where the site draws no slots at all. */
		Double slot;
		boolean folded;
		List<double[]> xy;
		Double or;

		@Override
		public String toString()
		{
			return singles + " items, sets " + sets + (pick == 1 ? " (either)" : "") + (art ? ", picture" : ", no picture");
		}
	}

	private static Fixture fixture()
	{
		return new Gson().fromJson(new InputStreamReader(
			TileFaceTest.class.getResourceAsStream("/tile_face_layouts.json"), StandardCharsets.UTF_8), Fixture.class);
	}

	private static TileFace face(Case c)
	{
		final BoardModels.BoardTile t = new BoardModels.BoardTile();
		for (int i = 0; i < c.singles; i++)
		{
			t.items.add(item("s" + i, false, false));
		}
		for (int g = 0; g < c.sets.size(); g++)
		{
			final BoardModels.TileGroup group = new BoardModels.TileGroup();
			group.name = (c.pick == 1 && g > 0 ? "OR " : "") + "Set " + g;
			group.logic = "all";
			for (int i = 0; i < c.sets.get(g); i++)
			{
				group.items.add(groupItem("g" + g + "x" + i, false));
			}
			t.groups.add(group);
		}
		return new TileFace(t);
	}

	private static BoardModels.TileItem item(String label, boolean approved, boolean pending)
	{
		final BoardModels.TileItem i = new BoardModels.TileItem();
		i.label = label;
		i.approved = approved;
		i.pending = pending;
		return i;
	}

	private static BoardModels.TileGroupItem groupItem(String label, boolean approved)
	{
		final BoardModels.TileGroupItem i = new BoardModels.TileGroupItem();
		i.label = label;
		i.approved = approved;
		return i;
	}

	@Test
	public void slotsLandWhereTheSitePutsThem()
	{
		final List<Case> cases = fixture().cases;
		assertTrue("fixture is there", cases.size() > 60);
		for (Case c : cases)
		{
			final TileFace face = face(c);
			if (c.slot == null)
			{
				assertTrue(c + ": nothing under the picture", c.art && !face.worthDrawingUnderArt());
				continue;
			}
			final TileFace.Layout l = face.layout(c.art, c.or == null ? 0 : c.or);
			assertEquals(c + ": slot size", c.slot, l.slot, 1e-6);
			assertEquals(c + ": folded", c.folded, l.folded);
			assertEquals(c + ": slots", c.xy.size(), l.slots.size());
			final double top = l.trays.isEmpty() || !face.singles.isEmpty() ? 0 : l.trays.get(0).y;
			for (int i = 0; i < c.xy.size(); i++)
			{
				assertEquals(c + ": slot " + i + " across", c.xy.get(i)[0], l.slots.get(i).x, 0.06);
				assertEquals(c + ": slot " + i + " down", c.xy.get(i)[1], l.slots.get(i).y - top, 0.06);
			}
		}
	}

	@Test
	public void iconsAreNamedAsTheSiteNamesThem()
	{
		for (List<String> pair : fixture().slugs)
		{
			assertEquals(pair.get(1).isEmpty() ? null : "items/" + pair.get(1) + ".png", TileFace.iconPath(pair.get(0)));
		}
		assertEquals("https://rs-bingo.com/images/items/cook-s-apron.png",
			TileImageCache.resolve("https://rs-bingo.com", TileFace.iconPath("Cook's apron")));
	}

	@Test
	public void theSameItemSeveralTimesIsOneSlotWithACount()
	{
		final BoardModels.BoardTile t = new BoardModels.BoardTile();
		t.items.add(item("Bronze bar", true, false));
		t.items.add(item("bronze  bar", true, false));
		t.items.add(item("Bronze bar", false, true));
		t.items.add(item("Bronze bar", false, false));
		t.items.add(item("Leather gloves", true, false));
		final TileFace face = new TileFace(t);
		assertEquals(2, face.slots().size());
		final TileFace.Slot shard = face.singles.get(0);
		assertEquals("Bronze bar: 2 of 4, 1 awaiting review", shard.tooltip());
		assertFalse(shard.done());
		assertEquals("BB", shard.initials());
		assertEquals("Leather gloves: collected", face.singles.get(1).tooltip());
	}

	@Test
	public void aSetIsDoneAtItsOwnTarget()
	{
		final BoardModels.BoardTile t = new BoardModels.BoardTile();
		final BoardModels.TileGroup group = new BoardModels.TileGroup();
		group.logic = "any2";
		group.items.add(groupItem("A", true));
		group.items.add(groupItem("B", false));
		group.items.add(groupItem("C", false));
		t.groups.add(group);
		// An empty group takes no room, and does not make the next one an alternative.
		t.groups.add(new BoardModels.TileGroup());
		assertFalse(new TileFace(t).sets.get(0).done());
		group.items.get(2).approved = true;
		final TileFace face = new TileFace(t);
		assertTrue(face.sets.get(0).done());
		assertEquals(1, face.sets.size());
		assertFalse(face.eitherSet);
	}

	@Test
	public void oneItemUnderItsOwnPictureIsNotRepeatedUntilItIsSentIn()
	{
		final BoardModels.BoardTile t = new BoardModels.BoardTile();
		t.items.add(item("Bronze dagger", false, false));
		assertFalse(new TileFace(t).worthDrawingUnderArt());
		t.items.get(0).pending = true;
		assertTrue(new TileFace(t).worthDrawingUnderArt());
	}

	@Test
	public void bigNumbersAreShortenedAsTheSiteShortensThem()
	{
		assertEquals("25M", TileFace.shortNumber(25_000_000));
		assertEquals("11.2M", TileFace.shortNumber(11_234_567));
		assertEquals("1.23M", TileFace.shortNumber(1_234_567));
		assertEquals("4M", TileFace.shortNumber(4_000_000));
		assertEquals("285K", TileFace.shortNumber(285_999));
		assertEquals("9,999", TileFace.shortNumber(9_999.7));
		assertNull(TileFace.iconPath(null));
		assertNotNull(TileFace.iconPath("x"));
	}
}
