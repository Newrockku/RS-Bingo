package com.rsbingo;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;

@ConfigGroup(RsBingoConfig.GROUP)
public interface RsBingoConfig extends Config
{
	String GROUP = "rsbingo";
	String BOARD_ZOOM = "boardZoom";
	String DISMISSED_ANNOUNCEMENTS = "dismissedAnnouncements";

	/**
	 * The one address this plugin ever contacts. Deliberately a constant and not a
	 * setting: a plugin may only talk to addresses that are hardcoded or typed by
	 * the user, so there is nothing here for a config value — or a server response —
	 * to redirect.
	 */
	String SITE_URL = "https://rs-bingo.com";

	@ConfigItem(
		keyName = "eventCode",
		name = "Event code",
		description = "The event ID from the organiser, e.g. NSM930. Leave blank to hide the board.",
		position = 1
	)
	default String eventCode()
	{
		return "";
	}

	@ConfigItem(
		keyName = "refreshSeconds",
		name = "Refresh (seconds)",
		description = "How often to re-fetch the board. 0 disables automatic refresh.",
		position = 3
	)
	default int refreshSeconds()
	{
		return 60;
	}

	/**
	 * Links this client to a site account so the panel can list the events you are
	 * in and change your preferences. Minted at /plugin_link.php while signed in with
	 * Discord.
	 *
	 * Narrowly scoped by design: it lists your events, reads and saves your own
	 * preferences, and nothing else. Optional — the plugin works without it, given an
	 * event code.
	 */
	@ConfigItem(
		keyName = "accountToken",
		name = "Account token",
		description = "Paste from the site's Link RuneLite plugin page to list your events "
			+ "and change your preferences here. Optional; leave blank and enter event codes by hand.",
		secret = true,
		position = 1
	)
	default String accountToken()
	{
		return "";
	}

	@ConfigItem(
		keyName = "chatTeamIcons",
		name = "Team icons in chat",
		description = "Mark event participants in chat with their team's colour.",
		position = 5
	)
	default boolean chatTeamIcons()
	{
		return true;
	}

	@ConfigItem(
		keyName = "dropTeamIcons",
		name = "Team icons on drops",
		description = "Mark participants named in drop and loot broadcasts.",
		position = 6
	)
	default boolean dropTeamIcons()
	{
		return true;
	}

	@ConfigItem(
		keyName = "overheadTeamIcons",
		name = "Team marks above players",
		description = "Draw a participant's team colour over their head in game, with "
			+ "their name beside it in the same colour. The name is left to whatever "
			+ "already draws one - RuneLite's Player Indicators, say - and only written "
			+ "here when nothing else is writing it.",
		position = 7
	)
	default boolean overheadTeamIcons()
	{
		return true;
	}

	@ConfigItem(
		keyName = "showTileImages",
		name = "Show tile images",
		description = "Draw each tile's artwork. Turn off to save bandwidth - a board's "
			+ "art can run to several MB the first time it loads.",
		position = 4
	)
	default boolean showTileImages()
	{
		return true;
	}

	/**
	 * Written by the panel's theme dropdown. The list itself comes from the site, so
	 * this is a key rather than an enum — adding a theme to js/themes.js is enough to
	 * make it selectable here, with no plugin change.
	 */
	@ConfigItem(
		keyName = "theme",
		name = "Theme",
		description = "Remembers the colour theme picked in the panel.",
		hidden = true,
		position = 6
	)
	default String theme()
	{
		return "";
	}

	/**
	 * Written by the panel's dropdown, not typed by hand — it exists so reopening
	 * the client returns to the team you were watching rather than whichever one is
	 * top of the table that day.
	 */
	@ConfigItem(
		keyName = "selectedTeam",
		name = "Selected team",
		description = "Remembers the team picked in the panel.",
		hidden = true,
		position = 5
	)
	default String selectedTeam()
	{
		return "";
	}

	/** Written by the full board's size buttons; see {@link BoardZoom#parse}. */
	@ConfigItem(
		keyName = BOARD_ZOOM,
		name = "Full board size",
		description = "Remembers how big the full board was last drawn.",
		hidden = true,
		position = 8
	)
	default String boardZoom()
	{
		return "";
	}

	/** Written when an announcement is closed; see {@link Announcements}. */
	@ConfigItem(
		keyName = DISMISSED_ANNOUNCEMENTS,
		name = "Closed announcements",
		description = "Remembers which announcements were closed on the full board.",
		hidden = true,
		position = 9
	)
	default String dismissedAnnouncements()
	{
		return "";
	}
}
