package com.rsbingo;

import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.Client;
import net.runelite.api.Player;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.config.ConfigManager;

/**
 * Whether RuneLite's own Player Indicators is already writing a player's name
 * above their head.
 *
 * This plugin offers the same thing in a team's colour, which is worth having for
 * someone running nothing else — and worth staying out of the way of for the many
 * people who are. Two overlays writing the same name at the same coordinates do
 * not blend; they interleave frame by frame and the name looks like it is
 * vibrating. So the name here is a fallback, and this is what decides whether the
 * fallback is needed.
 *
 * It works by reading Player Indicators' own settings, which are not API: the keys
 * below are its config field names and could be renamed by a client update without
 * any warning to us. Everything is therefore written to fail soft — an unreadable
 * or unrecognised setting is treated as its stock default, and the worst outcome
 * of being wrong is a name drawn twice or not at all, never an exception into the
 * render loop.
 *
 * Deliberately asked per player rather than once: Player Indicators decides by
 * relationship, so with stock settings it names a clan member but not a stranger,
 * and a bingo roster routinely holds both.
 */
@Singleton
class PlayerIndicatorsProbe
{
	/** Where RuneLite records which plugins are switched on. */
	private static final String RUNELITE_GROUP = "runelite";

	/** PluginManager's key for a plugin is its class name, lowercased. */
	private static final String PLUGIN_KEY = "playerindicatorsplugin";

	private static final String GROUP = "playerindicators";
	private static final String NAME_POSITION = "playerNamePosition";

	/**
	 * The one highlight setting that is off out of the box. Every other kind of
	 * player Player Indicators can name is named by default, so an absent key means
	 * "on" for all of them and "off" for this.
	 */
	private static final String OTHERS = "highlightOthers";

	private final Client client;
	private final ConfigManager configManager;

	@Inject
	PlayerIndicatorsProbe(Client client, ConfigManager configManager)
	{
		this.client = client;
		this.configManager = configManager;
	}

	/**
	 * True when Player Indicators is switched on, set to draw names, and set to
	 * highlight this particular player right now.
	 *
	 * "Right now" is the whole difficulty. Each kind of player gets one of three
	 * settings — off, on, or PvP-only — and PVP is the stock answer for strangers,
	 * which is what most of a bingo roster is. Reading PVP as "it draws" leaves
	 * everyone in that crowd nameless everywhere outside the Wilderness, with our
	 * marks floating beside names that were never written.
	 */
	boolean drawsNameFor(Player player)
	{
		if (player == null || !pluginEnabled())
		{
			return false;
		}

		if ("DISABLED".equals(setting(NAME_POSITION, "ABOVE_HEAD")))
		{
			return false;
		}

		final String key = highlightKeyFor(
			player.isFriend(), player.isFriendsChatMember(), sameTeam(player), player.isClanMember());
		final String value = setting(key, OTHERS.equals(key) ? "PVP" : "ENABLED");

		return draws(value, inPvp());
	}

	/**
	 * Whether one highlight setting is drawing, given where you are standing.
	 *
	 * Anything unrecognised is read as drawing. A setting this does not know about
	 * is most likely one added by a client update, and standing aside from it costs
	 * a name while writing over it costs a legible screen.
	 */
	static boolean draws(String value, boolean inPvp)
	{
		if ("DISABLED".equals(value))
		{
			return false;
		}
		if ("PVP".equals(value))
		{
			return inPvp;
		}
		return true;
	}

	/**
	 * The two varbits Player Indicators itself consults for "this counts as PvP":
	 * the Wilderness, and the special-attack orb that PvP worlds put up.
	 */
	private boolean inPvp()
	{
		// Through gameval.VarbitID, not the api.Varbits of the same numbers: that
		// class is deprecated and the Plugin Hub's packager refuses a submission
		// that touches it.
		return client.getVarbitValue(VarbitID.INSIDE_WILDERNESS) == 1
			|| client.getVarbitValue(VarbitID.PVP_AREA_CLIENT) == 1;
	}

	/**
	 * Which highlight setting governs a player standing in this relationship to you,
	 * in the order Player Indicators resolves them — the first match wins, so a
	 * friend who is also a clan member is named under the friend setting.
	 *
	 * Its party-member case is missing here, which sits above all of these. Reading
	 * party membership means pulling in the party service for a case that only
	 * arises inside a RuneLite party, and getting it wrong costs one doubled name.
	 */
	static String highlightKeyFor(boolean friend, boolean friendsChat, boolean team, boolean clan)
	{
		if (friend)
		{
			return "highlightFriends";
		}
		if (friendsChat)
		{
			return "highlightFriendsChat";
		}
		if (team)
		{
			return "highlightTeamMembers";
		}
		if (clan)
		{
			return "highlightClanMembers";
		}
		return OTHERS;
	}

	/** A PvP team cape shared with you, which is what Player Indicators means by team. */
	private boolean sameTeam(Player player)
	{
		final Player local = client.getLocalPlayer();
		return local != null && player.getTeam() != 0 && local.getTeam() == player.getTeam();
	}

	private boolean pluginEnabled()
	{
		// Absent means Player Indicators has never been touched, and it ships enabled.
		return !"false".equals(configManager.getConfiguration(RUNELITE_GROUP, PLUGIN_KEY));
	}

	private String setting(String key, String fallback)
	{
		final String raw = configManager.getConfiguration(GROUP, key);
		return raw == null || raw.isEmpty() ? fallback : raw;
	}
}
