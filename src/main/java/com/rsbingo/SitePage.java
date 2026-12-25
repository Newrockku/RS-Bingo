package com.rsbingo;

import okhttp3.HttpUrl;

/**
 * The website's pages the full board links to. They open in the browser; the plugin does
 * not read them.
 *
 * An address is always the plugin's own hardcoded one with a page from this list, never
 * something a response or an organiser supplied.
 */
enum SitePage
{
	BOARD("Board", "This team's board on the website", "game.html", null),
	PROGRESS("Progress", "The event's progress charts on the website", "progress.html", null),
	FUN_FACTS("Fun facts", "The event's fun facts on the website", "fun_facts.html", null),
	/** game.html opens its "Tiles for you" list by itself when the address ends in this. */
	TILES_FOR_YOU("Tiles", "What you could do next for your team, on the website", "game.html", "tiles"),
	/** And its stream overlay settings for this one. */
	OVERLAY("Overlay", "Set up a stream overlay, on the website", "game.html", "overlay");

	final String label;
	final String tooltip;
	private final String file;
	private final String fragment;

	SitePage(String label, String tooltip, String file, String fragment)
	{
		this.label = label;
		this.tooltip = tooltip;
		this.file = file;
		this.fragment = fragment;
	}

	/** This page for the event and team being shown, or null when there is no address to be had. */
	String url(String siteUrl, BoardModels.Board board)
	{
		final HttpUrl page = HttpUrl.parse(siteUrl + "/" + file);
		if (page == null || board == null || board.eventId == null)
		{
			return null;
		}
		final HttpUrl.Builder url = page.newBuilder().addQueryParameter("eventId", board.eventId);
		if (board.team != null && !board.team.isEmpty())
		{
			url.addQueryParameter("team", board.team);
		}
		return url.fragment(fragment).build().toString();
	}
}
