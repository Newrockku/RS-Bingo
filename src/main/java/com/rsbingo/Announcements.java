package com.rsbingo;

/**
 * Which announcements have been closed.
 *
 * Kept by the announcement's own words, as the website keeps them: closing one hides that
 * text, and an organiser who edits it gets it seen again. Saved as one setting holding the
 * last one closed on each event, {@code NSM930:1f3a,RLDEMO:77b0}, newest first.
 */
final class Announcements
{
	/** Events remembered, so the setting cannot grow for ever. */
	private static final int KEPT = 20;

	private Announcements()
	{
	}

	static boolean dismissed(String saved, String eventId, String text)
	{
		final String mark = mark(eventId, text);
		for (String one : split(saved))
		{
			if (one.equals(mark))
			{
				return true;
			}
		}
		return false;
	}

	/** The setting's new value once this one is closed. */
	static String dismiss(String saved, String eventId, String text)
	{
		final StringBuilder out = new StringBuilder(mark(eventId, text));
		int kept = 1;
		for (String one : split(saved))
		{
			if (kept < KEPT && !one.isEmpty() && !one.startsWith(eventId + ":"))
			{
				out.append(',').append(one);
				kept++;
			}
		}
		return out.toString();
	}

	private static String mark(String eventId, String text)
	{
		return eventId + ":" + Integer.toHexString(text.hashCode());
	}

	private static String[] split(String saved)
	{
		return saved == null ? new String[0] : saved.split(",");
	}
}
