package com.rsbingo;

import com.google.gson.Gson;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * The collection log: pins the shape pb_clog() in plugin_board.php sends, and the
 * little the panel works out from it.
 *
 * The fixture is that function's real output for event ZJMJ67LZUD, team T1, cut
 * to five groups: CoX part done, DK's finished, Zulrah with one item awaiting
 * review, and two single items — one with no picture. Gson maps by field name, so
 * a rename on the PHP side would otherwise just draw an empty log.
 */
public class ClogTest
{
	private static BoardModels.Board sample()
	{
		final InputStream in = ClogTest.class.getResourceAsStream("/board_clog_sample.json");
		assertNotNull("board_clog_sample.json missing from test resources", in);
		return new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), BoardModels.Board.class);
	}

	@Test
	public void theLogAndItsTotalsParse()
	{
		final BoardModels.Board b = sample();
		assertTrue(b.hasClog());

		final BoardModels.Clog log = b.clog;
		assertEquals(7, log.itemsDone);
		assertEquals(19, log.itemsTotal);
		assertEquals(1, log.setsDone);
		assertEquals(9, log.itemPts);
		assertEquals(2, log.setPts);
		assertEquals(11, log.total);
		assertEquals(5, log.groups.size());
	}

	@Test
	public void groupsCarryTheirTallyAndBonus()
	{
		final List<BoardModels.ClogGroup> sets = sample().clog.sets();

		// Single items are not sets: three cards, not five.
		assertEquals(3, sets.size());

		final BoardModels.ClogGroup cox = sets.get(0);
		assertEquals("CoX", cox.name);
		assertEquals(3, cox.done);
		assertEquals(10, cox.items.size());
		assertEquals(3, cox.bonus);
		assertFalse(cox.complete);

		final BoardModels.ClogGroup dks = sets.get(1);
		assertEquals("DK's", dks.name);
		assertTrue(dks.complete);
		assertEquals(4, dks.done);
	}

	@Test
	public void singleItemsArePooledInAuthoredOrder()
	{
		final List<BoardModels.ClogItem> singles = sample().clog.singles();
		assertEquals(2, singles.size());
		assertEquals("a", singles.get(0).name);
		assertEquals("Dragon warhammer", singles.get(1).name);
	}

	@Test
	public void itemsCarryTheirStateAndWhoFilledIt()
	{
		final BoardModels.Clog log = sample().clog;

		final BoardModels.ClogItem kodai = log.sets().get(0).items.get(9);
		assertEquals("Kodai", kodai.name);
		assertTrue(kodai.obtained());
		assertEquals("Ironrockku", kodai.player);
		assertEquals(3, kodai.pts);
		assertEquals("events/ZJMJ67LZUD/images/Kodai_insignia.png", kodai.img);
		assertEquals("Obtained by Ironrockku", kodai.statusText());

		final BoardModels.ClogItem fang = log.sets().get(2).items.get(0);
		assertEquals("Tanzanite fang", fang.name);
		assertTrue(fang.pending());
		assertTrue(fang.alreadySubmitted());
		assertEquals("Submitted by Noc7ua - awaiting review", fang.statusText());

		// Untouched items carry no status at all, which is what keeps a big log small.
		final BoardModels.ClogItem tbow = log.sets().get(0).items.get(0);
		assertNull(tbow.status);
		assertFalse(tbow.alreadySubmitted());
		assertEquals("Not obtained yet", tbow.statusText());

		// No picture: no img field at all, not an empty string.
		assertNull(log.singles().get(0).img);
	}

	@Test
	public void anItemCanBeFoundAgainByIdAfterARefresh()
	{
		final BoardModels.Clog log = sample().clog;
		final BoardModels.ClogItem fang = log.sets().get(2).items.get(0);

		assertSame(fang, log.item(fang.id));
		assertEquals("Zulrah", log.groupOf(fang.id).name);

		// A single's group is its own one-item group, named as the site's modal names it.
		final BoardModels.ClogItem dwh = log.singles().get(1);
		assertTrue(log.groupOf(dwh.id).solo);
		assertEquals("Collection log", log.groupOf(dwh.id).displayName());

		// An item the organiser removed while it was open.
		assertNull(log.item("ci_gone"));
		assertNull(log.groupOf(null));
	}

	@Test
	public void initialsStandInForAMissingPicture()
	{
		assertEquals("A", item("a").initials());
		assertEquals("DW", item("Dragon warhammer").initials());
		assertEquals("TF", item("Torva full helm (damaged)").initials());
		assertEquals("?", item("   ").initials());
		assertEquals("?", item(null).initials());
	}

	@Test
	public void hiddenTilesHideTheLogToo()
	{
		// game.html withholds the log along with the tiles. The server already omits
		// it; this is the second line of defence if it ever does not.
		final BoardModels.Board b = sample();
		b.hiddenTiles = true;
		assertFalse(b.hasClog());
	}

	@Test
	public void aServerWithoutTheLogStillParses()
	{
		final BoardModels.Board b = new Gson().fromJson(
			"{\"eventId\":\"X\",\"board\":[],\"points\":{\"clogPts\":40,\"total\":40}}", BoardModels.Board.class);
		assertFalse(b.hasClog());
		// The old meaning: with no log items, clogPts is the slot bonus and nothing else.
		assertFalse(b.points.hasClogItems());
		assertEquals(40, b.points.clogSlotPts());
	}

	@Test
	public void pointsSplitTheLogWithoutCountingItTwice()
	{
		final BoardModels.Points p = sample().points;
		assertTrue(p.hasClogItems());
		assertEquals(9, p.clogItemPts);
		assertEquals(2, p.clogSetPts);
		assertEquals(1, p.clogSetsDone);

		// clogPts arrives as the log's whole contribution, so with no slot bonus on
		// this event there is nothing left over to print as one.
		assertEquals(11, p.clogPts);
		assertEquals(0, p.clogSlotPts());
		assertTrue(p.hasBonuses());

		// The rows the card prints must add up to the total it prints under them.
		assertEquals(p.total, p.tilePts + p.rowPts + p.colPts + p.diagPts
			+ p.clogSlotPts() + p.clogItemPts + p.clogSetPts);
	}

	@Test
	public void slotBonusIsWhatRemainsOfTheLogsPoints()
	{
		final BoardModels.Points p = new BoardModels.Points();
		p.clogItemsTotal = 20;
		p.clogItemPts = 9;
		p.clogSetPts = 2;
		p.clogPts = 61;
		assertEquals(50, p.clogSlotPts());

		// Never negative, whatever the server sends.
		p.clogPts = 5;
		assertEquals(0, p.clogSlotPts());
	}

	@Test
	public void picturesAreTonedForTheirState()
	{
		final BufferedImage red = new BufferedImage(2, 2, BufferedImage.TYPE_INT_ARGB);
		for (int x = 0; x < 2; x++)
		{
			for (int y = 0; y < 2; y++)
			{
				red.setRGB(x, y, 0xFFFF0000);
			}
		}

		final BoardModels.ClogItem got = item("x");
		got.status = "obtained";
		assertSame("an obtained item is drawn as it is", red, ClogCell.toned(red, got));

		// Not obtained: fully grey, half brightness, 60% opacity.
		final int px = ClogCell.toned(red, item("x")).getRGB(0, 0);
		final int a = (px >>> 24) & 0xff;
		final int r = (px >> 16) & 0xff;
		final int g = (px >> 8) & 0xff;
		final int b = px & 0xff;
		assertEquals(153, a);
		assertEquals(r, g);
		assertEquals(g, b);
		assertEquals(38, r);
	}

	private static BoardModels.ClogItem item(String name)
	{
		final BoardModels.ClogItem it = new BoardModels.ClogItem();
		it.id = "ci_test";
		it.name = name;
		return it;
	}
}
