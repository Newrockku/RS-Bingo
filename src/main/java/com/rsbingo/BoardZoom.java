package com.rsbingo;

/**
 * How big the pop-out draws the board: the whole of it in the window, or a share of
 * the size at which it fills the window's width.
 *
 * The width is the yardstick because it is what the website does with a board, and
 * because it means the same thing on every board and every monitor. 100% is always
 * "as wide as the window", whatever the number of columns.
 */
final class BoardZoom
{
	/** Everything at once, with nothing to scroll. */
	static final BoardZoom WHOLE = new BoardZoom(0);
	/** As wide as the window, scrolling down for the rest, as the website shows it. */
	static final BoardZoom WIDTH = new BoardZoom(100);

	/** The sizes the - and + buttons stop at, in percent of the window's width. */
	private static final int[] STEPS = {25, 33, 50, 67, 80, 90, 100, 110, 125, 150, 175, 200};
	private static final String WHOLE_KEY = "whole";

	/** Zero for {@link #WHOLE}. */
	private final int percent;

	private BoardZoom(int percent)
	{
		this.percent = percent;
	}

	/** From the saved setting. Anything else, and nothing saved, is {@link #WIDTH}. */
	static BoardZoom parse(String saved)
	{
		final String v = saved == null ? "" : saved.trim();
		if (WHOLE_KEY.equals(v))
		{
			return WHOLE;
		}
		try
		{
			final int p = Integer.parseInt(v);
			return p >= STEPS[0] && p <= STEPS[STEPS.length - 1] ? new BoardZoom(p) : WIDTH;
		}
		catch (NumberFormatException e)
		{
			return WIDTH;
		}
	}

	/** What {@link #parse} reads back. */
	String key()
	{
		return whole() ? WHOLE_KEY : String.valueOf(percent);
	}

	boolean whole()
	{
		return percent == 0;
	}

	boolean fillsWidth()
	{
		return percent == 100;
	}

	/** Share of the window's width, 1 for all of it. Not meaningful for {@link #WHOLE}. */
	double share()
	{
		return percent / 100.0;
	}

	/**
	 * The next size up.
	 *
	 * @param showing the percentage on screen now, which for the whole board is
	 *                whatever the window's shape made it
	 */
	static BoardZoom bigger(int showing)
	{
		for (int step : STEPS)
		{
			if (step > showing)
			{
				return new BoardZoom(step);
			}
		}
		return new BoardZoom(STEPS[STEPS.length - 1]);
	}

	/** The next size down. */
	static BoardZoom smaller(int showing)
	{
		for (int i = STEPS.length - 1; i >= 0; i--)
		{
			if (STEPS[i] < showing)
			{
				return new BoardZoom(STEPS[i]);
			}
		}
		return new BoardZoom(STEPS[0]);
	}

	@Override
	public boolean equals(Object o)
	{
		return o instanceof BoardZoom && ((BoardZoom) o).percent == percent;
	}

	@Override
	public int hashCode()
	{
		return percent;
	}

	@Override
	public String toString()
	{
		return key();
	}
}
