package com.rsbingo;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.FriendsChatManager;
import net.runelite.api.FriendsChatMember;
import net.runelite.api.Player;
import net.runelite.api.Point;
import net.runelite.api.clan.ClanChannel;
import net.runelite.api.clan.ClanChannelMember;
import net.runelite.api.clan.ClanSettings;
import net.runelite.api.clan.ClanTitle;
import net.runelite.client.game.ChatIconManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.OverlayUtil;

/**
 * A team colour over the head of every event participant on screen.
 *
 * The chat marks say who is on which team when they speak; this says it while
 * they are standing in front of you, which is the other half of the same
 * question during an event.
 *
 * The mark comes with the player's name beside it, in the same colour — but only
 * where nothing else is already writing that name. Plenty of people run RuneLite's
 * Player Indicators, which writes it at these very coordinates, and two overlays
 * writing the same string in the same place interleave frame by frame rather than
 * overlapping cleanly. {@link PlayerIndicatorsProbe} is what decides, per player.
 *
 * The two go together rather than switching separately because the mark is placed
 * against the name: {@code getCanvasTextLocation} gives the name's left edge, which
 * for a long name is well left of the player. With no name drawn at all the mark
 * has nothing to sit beside and simply floats out to the side of whoever it
 * belongs to.
 */
class TeamOverheadOverlay extends Overlay
{
	/**
	 * Clearance above the model, in the same units as {@link Player#getLogicalHeight()}.
	 * Enough to clear a player's name and the client's own overhead icons rather
	 * than landing on top of them.
	 */
	private static final int CLEARANCE = 40;

	/** Space between the swatch and whatever is drawn to its right. */
	private static final int GAP = 2;

	/**
	 * The gap Player Indicators leaves between a rank icon and the name
	 * (its own ACTOR_HORIZONTAL_TEXT_MARGIN). Mirrored so our mark lands flush
	 * against the icon rather than a pixel into it.
	 */
	private static final int RANK_MARGIN = 1;

	private final Client client;
	private final TeamChatIcons teams;
	private final RsBingoConfig config;
	private final ChatIconManager chatIconManager;
	private final PlayerIndicatorsProbe playerIndicators;

	@Inject
	TeamOverheadOverlay(Client client, TeamChatIcons teams, RsBingoConfig config,
		ChatIconManager chatIconManager, PlayerIndicatorsProbe playerIndicators)
	{
		this.client = client;
		this.teams = teams;
		this.config = config;
		this.chatIconManager = chatIconManager;
		this.playerIndicators = playerIndicators;

		setPosition(OverlayPosition.DYNAMIC);
		// With the scene rather than over the interface, so the marks are hidden by
		// an open bank or inventory tab exactly as the players under them are.
		setLayer(OverlayLayer.ABOVE_SCENE);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		if (!config.overheadTeamIcons())
		{
			return null;
		}

		// Through the world view rather than Client.getPlayers(), which is deprecated
		// and which the hub's packager reports as such.
		for (Player player : client.getTopLevelWorldView().players())
		{
			if (player == null)
			{
				continue;
			}

			// Never your own character: you know which team you are on, and that is
			// the most crowded space on screen already.
			if (player == client.getLocalPlayer())
			{
				continue;
			}

			if (player.getName() == null)
			{
				continue;
			}

			// Asked once and reused: the colour is the one the badge is built from, so
			// a name written in it matches the mark rather than merely resembling it.
			final Color colour = teams.overheadColour(player.getName());
			if (colour == null)
			{
				continue;
			}

			final BufferedImage swatch = teams.overheadSwatch(player.getName());
			if (swatch == null)
			{
				continue;
			}

			// The name is ours to write only when nothing else is writing it. Asked per
			// player because Player Indicators decides by relationship: with its stock
			// settings it names a clan member but not a stranger, and a roster holds
			// both.
			final boolean writeName = !playerIndicators.drawsNameFor(player);

			// Sanitised, and the clearance matched, because Player Indicators asks this
			// same question in exactly this form. The position only lines up with the
			// name it is drawing if the string measured is the string drawn.
			final String name = net.runelite.client.util.Text.sanitize(player.getName());

			// Positioned against where the name is drawn, not against the model.
			// getCanvasImageLocation centres an image on the height it is given, while
			// a name is placed by its baseline, so asking both for the same height put
			// the swatch above the name rather than beside it.
			//
			// Null off-screen, and for a player the client has not placed yet.
			final Point at = player.getCanvasTextLocation(graphics, name,
				player.getLogicalHeight() + CLEARANCE);
			if (at == null)
			{
				continue;
			}

			// The name first, so that the mark is placed against something already on
			// screen whether we drew it or another plugin did.
			if (writeName)
			{
				// Through OverlayUtil for the drop shadow every other overhead name in
				// the client has: team colours are picked to tell each other apart, not
				// to stay legible against grass, sand and snow in turn.
				OverlayUtil.renderTextLocation(graphics, at, name, colour);
			}

			// Left of everything already drawn in front of the name, centred on the
			// letters themselves.
			//
			// Vertically: measured off the font rather than nudged off the baseline by
			// a constant. The old constant was picked against a swatch of one
			// particular height, so it silently went wrong the moment the badges
			// changed size and the mark began to hang low against the name. Capital
			// letters run from the baseline up to the ascent, so their middle is half
			// an ascent above it, whatever either the font or the badge is sized at.
			// Horizontally: stepped over Player Indicators' rank icon, but only when it
			// is the one drawing the name. That plugin renders the icon as part of the
			// name, so if we are writing the name then it is not, the icon is not there
			// either, and reserving room for it would leave a hole instead.
			final int rankWidth = writeName ? 0 : rankIconWidth(player, name);

			final int ascent = graphics.getFontMetrics().getAscent();
			graphics.drawImage(swatch,
				at.getX() - rankWidth - swatch.getWidth() - GAP,
				at.getY() - (ascent / 2) - (swatch.getHeight() / 2),
				null);
		}

		return null;
	}

	/**
	 * How much room is already taken immediately left of the name, from the rank icon
	 * RuneLite's Player Indicators draws there. Zero when there is none.
	 *
	 * That plugin anchors to the same place we do — getCanvasTextLocation of the name
	 * at logical height + 40 — and then puts the rank icon just left of it, which is
	 * exactly where our mark goes. Without accounting for it, ours was drawn first
	 * and the rank icon landed on top, hiding it for anyone in a clan.
	 *
	 * Friends chat is checked before the clan, matching the order Player Indicators
	 * resolves them, so the one measured here is the one actually drawn.
	 *
	 * This only knows about the stock rank icons. A third-party plugin that draws its
	 * own marks in the same place cannot be measured, and the mark will sit over
	 * whatever it puts there.
	 */
	private int rankIconWidth(Player player, String name)
	{
		if (player.isFriendsChatMember())
		{
			final FriendsChatManager friends = client.getFriendsChatManager();
			final FriendsChatMember member = friends == null ? null : friends.findByName(name);
			final BufferedImage icon = member == null
				? null : chatIconManager.getRankImage(member.getRank());
			if (icon != null)
			{
				return icon.getWidth() + RANK_MARGIN;
			}
		}

		if (player.isClanMember())
		{
			final ClanChannel channel = client.getClanChannel();
			final ClanSettings settings = client.getClanSettings();
			final ClanChannelMember member = channel == null ? null : channel.findMember(name);
			final ClanTitle title = (member == null || settings == null)
				? null : settings.titleForRank(member.getRank());
			final BufferedImage icon = title == null
				? null : chatIconManager.getRankImage(title);
			if (icon != null)
			{
				return icon.getWidth() + RANK_MARGIN;
			}
		}

		return 0;
	}
}
