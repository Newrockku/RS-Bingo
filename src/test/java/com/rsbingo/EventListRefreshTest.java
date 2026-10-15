package com.rsbingo;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * When the event dropdown may be rebuilt.
 *
 * The list is polled on the refresh cycle so an event created on the site turns
 * up without restarting the plugin. Nearly every poll returns what is already on
 * screen, and rebuilding regardless would shut the dropdown under anyone who had
 * it open — so "unchanged" has to mean exactly that, and no more.
 */
public class EventListRefreshTest
{
	private static BoardModels.EventList listOf(String... pairs)
	{
		final BoardModels.EventList list = new BoardModels.EventList();
		final List<BoardModels.EventSummary> events = new ArrayList<>();
		for (int i = 0; i < pairs.length; i += 2)
		{
			final BoardModels.EventSummary e = new BoardModels.EventSummary();
			e.eventId = pairs[i];
			e.name = pairs[i + 1];
			events.add(e);
		}
		list.events = events;
		return list;
	}

	private static List<String> labelsOf(BoardModels.EventList list)
	{
		final List<String> out = new ArrayList<>();
		for (BoardModels.EventSummary e : list.events)
		{
			out.add(e.toString());
		}
		return out;
	}

	@Test
	public void anUnchangedListLeavesTheDropdownAlone()
	{
		final BoardModels.EventList list = listOf("NSM930", "Summer", "OFM055", "Winter");
		assertTrue(RsBingoPanel.sameEventLabels(labelsOf(list), list));
	}

	@Test
	public void aNewEventRebuilds()
	{
		final BoardModels.EventList before = listOf("NSM930", "Summer");
		final BoardModels.EventList after = listOf("NSM930", "Summer", "NEW001", "Autumn");
		assertFalse(RsBingoPanel.sameEventLabels(labelsOf(before), after));

		// And a removed one.
		assertFalse(RsBingoPanel.sameEventLabels(labelsOf(after), before));
	}

	/** The code is unchanged, so comparing ids alone would leave a stale name up. */
	@Test
	public void aRenameRebuilds()
	{
		final BoardModels.EventList before = listOf("NSM930", "Summer Bingo");
		final BoardModels.EventList after = listOf("NSM930", "Summer Bingo 2026");
		assertFalse(RsBingoPanel.sameEventLabels(labelsOf(before), after));
	}

	/** Order is part of it: the site sorts these, and the dropdown must follow. */
	@Test
	public void areorderRebuilds()
	{
		final BoardModels.EventList before = listOf("AAA111", "One", "BBB222", "Two");
		final BoardModels.EventList after = listOf("BBB222", "Two", "AAA111", "One");
		assertFalse(RsBingoPanel.sameEventLabels(labelsOf(before), after));
	}

	@Test
	public void emptyCases()
	{
		final BoardModels.EventList empty = listOf();
		assertTrue("an account with no events stays hidden, not rebuilt every pass",
			RsBingoPanel.sameEventLabels(new ArrayList<>(), empty));

		// A failed fetch must not be mistaken for "unchanged".
		assertFalse(RsBingoPanel.sameEventLabels(Arrays.asList("Summer  (NSM930)"), null));

		// First populate: the box is empty, the list is not.
		assertFalse(RsBingoPanel.sameEventLabels(
			new ArrayList<>(), listOf("NSM930", "Summer")));
	}
}
