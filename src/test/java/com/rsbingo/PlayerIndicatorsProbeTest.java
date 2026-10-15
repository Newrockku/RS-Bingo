package com.rsbingo;

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Which of Player Indicators' settings governs a given player.
 *
 * We write a participant's name only when Player Indicators is not already
 * writing it, and that plugin decides by relationship rather than globally. Pick
 * the wrong setting and the answer is wrong in one direction or the other: a name
 * drawn twice, or a participant left unnamed.
 *
 * The order is Player Indicators' own, first match winning.
 */
public class PlayerIndicatorsProbeTest
{
	@Test
	public void friendBeatsEverythingElseWeCheck()
	{
		// A friend who is also in your clan and friends chat is still "friend".
		assertEquals("highlightFriends",
			PlayerIndicatorsProbe.highlightKeyFor(true, true, true, true));
	}

	@Test
	public void friendsChatBeatsTeamAndClan()
	{
		assertEquals("highlightFriendsChat",
			PlayerIndicatorsProbe.highlightKeyFor(false, true, true, true));
	}

	@Test
	public void teamBeatsClan()
	{
		// Player Indicators resolves the PvP team cape before clan membership.
		assertEquals("highlightTeamMembers",
			PlayerIndicatorsProbe.highlightKeyFor(false, false, true, true));
	}

	@Test
	public void clanWhenThatIsAllThereIs()
	{
		assertEquals("highlightClanMembers",
			PlayerIndicatorsProbe.highlightKeyFor(false, false, false, true));
	}

	/**
	 * A stranger on the roster. This is the case that matters most: it is the one
	 * setting Player Indicators ships switched off, so these are the participants
	 * whose names nobody else is drawing and which are therefore ours to write.
	 */
	@Test
	public void aStrangerFallsToOthers()
	{
		assertEquals("highlightOthers",
			PlayerIndicatorsProbe.highlightKeyFor(false, false, false, false));
	}

	/**
	 * PVP is the stock setting for strangers, and most of a bingo roster is
	 * strangers. Reading it as "Player Indicators draws this" left a whole event
	 * nameless anywhere outside the Wilderness, with our marks floating beside names
	 * that were never written.
	 */
	@Test
	public void pvpOnlyMeansDrawingOnlyInPvp()
	{
		assertFalse("in a bank, PVP draws nothing", PlayerIndicatorsProbe.draws("PVP", false));
		assertTrue("in the Wilderness it does", PlayerIndicatorsProbe.draws("PVP", true));
	}

	@Test
	public void theOtherTwoIgnoreWhereYouAre()
	{
		assertFalse(PlayerIndicatorsProbe.draws("DISABLED", false));
		assertFalse(PlayerIndicatorsProbe.draws("DISABLED", true));
		assertTrue(PlayerIndicatorsProbe.draws("ENABLED", false));
		assertTrue(PlayerIndicatorsProbe.draws("ENABLED", true));
	}

	/**
	 * A setting a later client adds. Standing aside costs a name; writing over it
	 * costs a legible screen, so an unknown value is read as drawing.
	 */
	@Test
	public void anUnknownSettingIsTreatedAsDrawing()
	{
		assertTrue(PlayerIndicatorsProbe.draws("SOMETHING_NEW", false));
		assertTrue(PlayerIndicatorsProbe.draws(null, false));
	}
}
