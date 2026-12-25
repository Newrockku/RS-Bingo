package com.rsbingo;

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** The pop-out's sizes: what is remembered, and what - and + step to. */
public class BoardZoomTest
{
	@Test
	public void nothingSavedFillsTheWidth()
	{
		for (String saved : new String[]{null, "", "  ", "nonsense", "0", "-5", "9999", "100.5"})
		{
			assertEquals("from " + saved, BoardZoom.WIDTH, BoardZoom.parse(saved));
		}
	}

	@Test
	public void whatIsSavedComesBack()
	{
		for (BoardZoom z : new BoardZoom[]{BoardZoom.WHOLE, BoardZoom.WIDTH, BoardZoom.bigger(100), BoardZoom.smaller(100)})
		{
			assertEquals(z, BoardZoom.parse(z.key()));
		}
		assertTrue(BoardZoom.parse("whole").whole());
		assertFalse(BoardZoom.parse("100").whole());
		assertTrue(BoardZoom.parse("100").fillsWidth());
	}

	@Test
	public void stepsGoFromWhatIsShowing()
	{
		assertEquals("110", BoardZoom.bigger(100).key());
		assertEquals("90", BoardZoom.smaller(100).key());
		// The whole board at 53% of the width: the sizes either side of that.
		assertEquals("67", BoardZoom.bigger(53).key());
		assertEquals("50", BoardZoom.smaller(53).key());
	}

	@Test
	public void stepsStopAtTheEnds()
	{
		assertEquals("200", BoardZoom.bigger(200).key());
		assertEquals("25", BoardZoom.smaller(25).key());
		assertEquals("25", BoardZoom.smaller(10).key());
	}
}
