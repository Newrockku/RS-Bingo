package com.rsbingo;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.client.game.ChatIconManager;
import net.runelite.client.util.ImageUtil;

/**
 * Team colours beside the names of event participants in chat.
 *
 * Who is on which team is otherwise invisible in game: the panel knows the roster,
 * but a line of clan chat does not say whether the person speaking is on your team
 * or racing you. This marks every participant's name with their team's colour,
 * using the same rotation the board uses for regions so a colour means the same
 * thing in both places.
 */
@Singleton
class TeamChatIcons
{
	/**
	 * The event's team colours, taken from the organiser's team badges.
	 *
	 * Fixed rather than rotated off the theme accent like the board's regions are:
	 * a team's colour is the same for everyone in the event, so it cannot depend on
	 * which theme each player happens to have chosen. Teams beyond the eighth wrap
	 * round, which is also what the badges do.
	 */
	private static final Color[] TEAM_COLOURS = {
		new Color(0x417CD5), // 1 blue
		new Color(0xD83D63), // 2 crimson
		new Color(0xFFAF52), // 3 amber
		new Color(0x4BC78B), // 4 green
		new Color(0xF96D42), // 5 orange
		new Color(0x9265E7), // 6 purple
		new Color(0x89585A), // 7 maroon
		new Color(0xEBDBF6), // 8 lavender
	};

	/**
	 * The room a chat mark may take. The badge is fitted into this rather than drawn
	 * at it (see {@link #badge}), so the figure is a ceiling, not the size on screen.
	 * In the same range as the client's own rank icons, so it does not push the line
	 * height out.
	 */
	private static final int SIZE = 12;

	/** Above a head there is room, and it is read at a glance rather than up close. */
	private static final int OVERHEAD_SIZE = 14;

	/**
	 * Blank columns on the right of a chat mark, holding the badge off the first
	 * letter of the name. The client draws the icon hard against what follows it.
	 */
	private static final int CHAT_GAP = 3;

	private final ChatIconManager chatIconManager;

	/** Team name -> the id ChatIconManager gave us. Registered once, recoloured in place. */
	private final Map<String, Integer> iconIds = new HashMap<>();

	/** Team name -> its position in the stable ordering, which decides its colour. */
	private final Map<String, Integer> teamOrder = new HashMap<>();

	/** Team name -> the larger swatch drawn over a player, built on first use. */
	private final Map<String, BufferedImage> overheads = new HashMap<>();

	/** Normalised player name -> team name. */
	private volatile Map<String, String> players = Collections.emptyMap();

	/**
	 * The {@code <img=N>} indices this plugin owns.
	 *
	 * Kept so our marks can be taken back out of a message that has already been
	 * written — switching events has to clear the previous event's marks, and the
	 * only way to tell ours from the client's is to know our own numbers.
	 */
	private volatile java.util.Set<Integer> ourIndices = Collections.emptySet();

	@Inject
	TeamChatIcons(ChatIconManager chatIconManager)
	{
		this.chatIconManager = chatIconManager;
	}

	/**
	 * Take the rosters from a board response.
	 *
	 * A team's colour is its own team number — the 1-8 the event assigns, which is
	 * what names the organiser's badges, so Team 1 is the Team 1 colour wherever it
	 * sits in the table. The list arrives sorted by points, so position in it says
	 * nothing; ordering by that would have recoloured both teams the moment one
	 * overtook the other.
	 *
	 * Teams on an older event with no number fall back to name order, which is at
	 * least stable, rather than to the order they arrived in.
	 *
	 * Who actually gets marked comes from {@link #rosterOf}, which is empty unless
	 * the event is running. The teams below are registered either way, so the colours
	 * are ready the moment it opens and the marks can still be lifted once it closes.
	 */
	boolean setRoster(BoardModels.Board board)
	{
		if (board == null || board.teams.isEmpty())
		{
			return false;
		}

		final Map<String, Integer> numbered = new LinkedHashMap<>();
		final List<String> unnumbered = new ArrayList<>();
		for (BoardModels.TeamSummary team : board.teams)
		{
			if (team.name == null || team.name.trim().isEmpty())
			{
				continue;
			}
			final String name = team.name.trim();
			if (team.number >= 1)
			{
				numbered.put(name, team.number - 1);
			}
			else
			{
				unnumbered.add(name);
			}
		}
		unnumbered.sort(String.CASE_INSENSITIVE_ORDER);

		final Map<String, String> byPlayer = rosterOf(board);

		synchronized (this)
		{
			teamOrder.clear();
			overheads.clear();
			teamOrder.putAll(numbered);
			for (int i = 0; i < unnumbered.size(); i++)
			{
				teamOrder.put(unnumbered.get(i), i);
			}
			applyColours();
		}

		// Reported so the caller can leave the chat alone on a refresh that changed
		// nothing, which is most of them.
		final boolean changed = !byPlayer.equals(players);
		players = byPlayer;
		return changed;
	}

	/**
	 * Who to mark, as normalised name -> team, from a board response.
	 *
	 * Empty while the event is not running. A mark answers "who around me is in this
	 * with me", which has no meaning before the event opens or after it has finished,
	 * and an event left selected in the panel would otherwise keep marking people for
	 * as long as the client stayed open.
	 *
	 * Emptying the roster rather than tearing the icons down is deliberate: the teams
	 * stay registered, so {@link #stripOwnIcons} can still recognise and lift the
	 * marks already sitting in the chat backlog. Dropping the registrations would
	 * leave those stranded with nothing able to identify them.
	 */
	static Map<String, String> rosterOf(BoardModels.Board board)
	{
		if (board == null || !board.isRunning())
		{
			return Collections.emptyMap();
		}

		final Map<String, String> byPlayer = new LinkedHashMap<>();
		for (BoardModels.TeamSummary team : board.teams)
		{
			if (team.name == null)
			{
				continue;
			}
			final String teamName = team.name.trim();
			for (String player : team.players)
			{
				final String key = normalise(player);
				if (!key.isEmpty())
				{
					byPlayer.put(key, teamName);
				}
			}
		}
		return byPlayer;
	}

	/** Registers what is missing and recolours what is not. */
	private void applyColours()
	{
		for (Map.Entry<String, Integer> entry : teamOrder.entrySet())
		{
			final BufferedImage image = chatMark(entry.getValue());
			final Integer existing = iconIds.get(entry.getKey());
			if (existing == null)
			{
				iconIds.put(entry.getKey(), chatIconManager.registerChatIcon(image));
			}
			else
			{
				// Reusing the id rather than registering again: every registration is
				// permanent for the session, so re-registering would grow the client's
				// icon table for as long as the client runs.
				chatIconManager.updateChatIcon(existing, image);
			}
		}

		// Every team registered this session, not the ones on the event now open.
		// These indices are how stripOwnIcons tells our marks from the client's, and
		// the chat still holds lines marked for whatever was open when they arrived.
		// Narrowing this to the current event left those unrecognisable, so switching
		// event added a second mark beside the first instead of replacing it.
		ourIndices = ownIndices(iconIds.values(), chatIconManager::chatIconIndex);
	}

	/**
	 * The chat-icon indices behind a set of registration ids.
	 *
	 * Separated from the registering above so the span of what we will strip can be
	 * pinned without a running client, that span being the thing that went wrong.
	 */
	static java.util.Set<Integer> ownIndices(
		java.util.Collection<Integer> ids, java.util.function.IntUnaryOperator toIndex)
	{
		final java.util.Set<Integer> out = new java.util.HashSet<>();
		for (Integer id : ids)
		{
			if (id != null)
			{
				out.add(toIndex.applyAsInt(id));
			}
		}
		return out;
	}

	/** A message with this plugin's marks taken back out, leaving the client's alone. */
	String stripOwnIcons(String text)
	{
		return stripIcons(text, ourIndices);
	}

	/**
	 * Removes only the {@code <img=N>} tags whose index is in the given set.
	 *
	 * Everything else is copied through untouched, which is the whole point: the
	 * client's own account-type and rank icons live in the same string and must
	 * survive, as must anything that merely looks like a tag.
	 */
	static String stripIcons(String text, java.util.Set<Integer> indices)
	{
		if (text == null || text.isEmpty() || indices.isEmpty() || text.indexOf("<img=") < 0)
		{
			return text;
		}

		final StringBuilder out = new StringBuilder(text.length());
		int at = 0;
		while (at < text.length())
		{
			final int open = text.indexOf("<img=", at);
			if (open < 0)
			{
				out.append(text, at, text.length());
				break;
			}
			final int close = text.indexOf('>', open);
			if (close < 0)
			{
				out.append(text, at, text.length());
				break;
			}

			out.append(text, at, open);
			final String digits = text.substring(open + 5, close);
			Integer index = null;
			try
			{
				index = Integer.valueOf(digits.trim());
			}
			catch (NumberFormatException ignored)
			{
				// Not a number, so not one of ours — keep it as it is.
			}
			if (index == null || !indices.contains(index))
			{
				out.append(text, open, close + 1);
			}
			at = close + 1;
		}
		return out.toString();
	}

	/**
	 * The name with the sender's team icon added, or null when they are not in the
	 * event and the name should be left exactly as it is.
	 */
	String decorate(String name)
	{
		if (name == null || name.isEmpty())
		{
			return null;
		}

		final String team = players.get(normalise(stripTags(name)));
		if (team == null)
		{
			return null;
		}

		final Integer id;
		synchronized (this)
		{
			id = iconIds.get(team);
		}
		if (id == null)
		{
			return null;
		}

		return insertIcon(name, chatIconManager.chatIconIndex(id));
	}

	/**
	 * Puts the icon after any the client has already put there, so an ironman badge
	 * keeps its place and ours sits between it and the name rather than replacing it.
	 */
	static String insertIcon(String name, int iconIndex)
	{
		int at = 0;
		while (at < name.length() && name.charAt(at) == '<')
		{
			final int close = name.indexOf('>', at);
			if (close < 0)
			{
				break;
			}
			at = close + 1;
		}
		return name.substring(0, at) + "<img=" + iconIndex + ">" + name.substring(at);
	}

	/**
	 * A broadcast with the subject's team icon added, or null to leave it alone.
	 *
	 * A drop broadcast names the player inside the message rather than in the name
	 * field — "Hurt Dark received a drop: Twisted bow" — so the icon has to be
	 * placed in the text. Only a name standing on its own counts, so an item or a
	 * boss that happens to contain someone's name is not marked.
	 */
	String decorateBroadcast(String message)
	{
		if (message == null || message.isEmpty() || players.isEmpty())
		{
			return null;
		}

		// Case and non-breaking spaces are folded without changing any character's
		// position, so an index into this is an index into the original.
		final String haystack = message.replace(' ', ' ').toLowerCase(java.util.Locale.ROOT);

		String bestTeam = null;
		int bestAt = -1;
		int bestLength = 0;

		for (Map.Entry<String, String> entry : players.entrySet())
		{
			final String name = entry.getKey();
			int at = haystack.indexOf(name);
			while (at >= 0)
			{
				if (standsAlone(haystack, at, name.length())
					&& (bestAt < 0 || at < bestAt || (at == bestAt && name.length() > bestLength)))
				{
					bestTeam = entry.getValue();
					bestAt = at;
					bestLength = name.length();
				}
				at = haystack.indexOf(name, at + 1);
			}
		}

		if (bestTeam == null)
		{
			return null;
		}

		final Integer id;
		synchronized (this)
		{
			id = iconIds.get(bestTeam);
		}
		if (id == null)
		{
			return null;
		}

		return message.substring(0, bestAt)
			+ "<img=" + chatIconManager.chatIconIndex(id) + ">"
			+ message.substring(bestAt);
	}

	/**
	 * Whether the match is a whole name rather than part of a longer word. The
	 * character before may also be '>', which is where a colour tag ends.
	 */
	static boolean standsAlone(String text, int at, int length)
	{
		if (at > 0)
		{
			final char before = text.charAt(at - 1);
			if (before != '>' && !Character.isWhitespace(before))
			{
				return false;
			}
		}
		final int after = at + length;
		if (after < text.length())
		{
			final char c = text.charAt(after);
			return !Character.isLetterOrDigit(c);
		}
		return true;
	}

	/**
	 * The swatch to draw above a player's head, or null when they are not in the
	 * event. Larger than the chat one, which is sized to sit inside a line of text.
	 */
	BufferedImage overheadSwatch(String playerName)
	{
		final String team = players.get(normalise(stripTags(playerName == null ? "" : playerName)));
		if (team == null)
		{
			return null;
		}

		synchronized (this)
		{
			final Integer order = teamOrder.get(team);
			if (order == null)
			{
				return null;
			}
			return overheads.computeIfAbsent(team, t -> mark(order, OVERHEAD_SIZE));
		}
	}

	/**
	 * The colour of a player's team, or null when they are not in the event.
	 *
	 * The same colour the badge is built from, so a name written in it reads as
	 * belonging to the mark beside it rather than as a second, unrelated signal.
	 */
	Color overheadColour(String playerName)
	{
		final String team = players.get(normalise(stripTags(playerName == null ? "" : playerName)));
		if (team == null)
		{
			return null;
		}

		synchronized (this)
		{
			final Integer order = teamOrder.get(team);
			return order == null ? null : teamColour(order);
		}
	}

	/** Drops the client's markup, leaving the name itself. */
	static String stripTags(String name)
	{
		return name.replaceAll("<[^>]*>", "");
	}

	/**
	 * Names are compared case-insensitively and with the client's non-breaking
	 * spaces turned back into ordinary ones — the website stores "Hurt Dark" where
	 * the client reports "Hurt Dark", and they are the same player.
	 */
	static String normalise(String name)
	{
		return name == null ? "" : name.replace(' ', ' ').trim().toLowerCase();
	}

	/**
	 * Whether two spellings name the same character, by {@link #normalise}'s rule.
	 *
	 * For the panel's checks against the logged-in character. It used to compare the
	 * client's name with equalsIgnoreCase, which never matched anyone with a space in
	 * their name: they got no submit controls, no "(you)" in the roster, and their
	 * own team was not picked for them.
	 */
	static boolean sameName(String a, String b)
	{
		final String key = normalise(a);
		return !key.isEmpty() && key.equals(normalise(b));
	}

	private static BufferedImage swatch(Color colour)
	{
		return swatch(colour, SIZE);
	}

	/**
	 * The organiser's badge for a team, at the largest size that fits what was asked
	 * for without distorting it, or null when there is none to load.
	 *
	 * The badges are pixel art a few pixels across, so the only scales that keep them
	 * looking like what the organiser drew are whole multiples: anything else lands a
	 * five-pixel block on four-and-a-bit pixels, and the gaps between the quarters
	 * smear into grey. So the badge is enlarged by whole steps only, and a request
	 * for a size that isn't a multiple gets the next one down rather than a blurred
	 * fit. Callers size themselves off the image they get back.
	 *
	 * The one case with no whole step is a badge already larger than the space, which
	 * is the one place a smooth shrink beats dropping samples.
	 */
	private static BufferedImage badge(int order, int size)
	{
		final int number = Math.floorMod(order, TEAM_COLOURS.length) + 1;
		final BufferedImage source =
			ImageUtil.loadImageResource(TeamChatIcons.class, "/team_" + number + ".png");
		if (source == null)
		{
			return null;
		}

		final int from = Math.max(source.getWidth(), source.getHeight());
		final int steps = from > 0 ? size / from : 0;
		final int to = steps >= 1 ? from * steps : size;

		final BufferedImage scaled = new BufferedImage(to, to, BufferedImage.TYPE_INT_ARGB);
		final Graphics2D g = scaled.createGraphics();
		try
		{
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, steps >= 1
				? RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR
				: RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
			g.drawImage(source, 0, 0, to, to, null);
		}
		finally
		{
			g.dispose();
		}
		return scaled;
	}

	/** The badge, or a plain colour square if the badge could not be loaded. */
	private static BufferedImage mark(int order, int size)
	{
		final BufferedImage badge = badge(order, size);
		return badge != null ? badge : swatch(teamColour(order), size);
	}

	/**
	 * The chat mark: the badge with empty space on its right.
	 *
	 * The client draws a chat icon hard against the next character, so without this
	 * the badge touches the first letter of the name. The client's own account-type
	 * icons carry their spacing inside the image for the same reason, and doing it
	 * here rather than inserting a space after the tag keeps the name itself exactly
	 * what the server sent — a space in there would travel into every name
	 * comparison the rest of this class makes.
	 */
	private static BufferedImage chatMark(int order)
	{
		final BufferedImage badge = mark(order, SIZE);
		final BufferedImage padded = new BufferedImage(
			badge.getWidth() + CHAT_GAP, badge.getHeight(), BufferedImage.TYPE_INT_ARGB);
		final Graphics2D g = padded.createGraphics();
		try
		{
			g.drawImage(badge, 0, 0, null);
		}
		finally
		{
			g.dispose();
		}
		return padded;
	}

	/** The badge colour for a team's position in the ordering, wrapping past the eighth. */
	static Color teamColour(int order)
	{
		return TEAM_COLOURS[Math.floorMod(order, TEAM_COLOURS.length)];
	}

	/** A rounded square in the team's colour, outlined so it reads on any background. */
	private static BufferedImage swatch(Color colour, int size)
	{
		final BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
		final Graphics2D g = image.createGraphics();
		try
		{
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			// An outline, because the same colour has to carry over a bright chat
			// background and a dark scene without picking a second palette.
			g.setColor(new Color(0, 0, 0, 170));
			g.fillRoundRect(0, 0, size - 1, size - 1, size / 3, size / 3);
			g.setColor(colour);
			g.fillRoundRect(1, 1, size - 3, size - 3, size / 4, size / 4);
		}
		finally
		{
			g.dispose();
		}
		return image;
	}
}
