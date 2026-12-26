package com.rsbingo;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import java.io.IOException;
import java.net.ConnectException;
import java.net.UnknownHostException;
import java.net.SocketTimeoutException;
import javax.net.ssl.SSLException;
import java.util.function.Consumer;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.OkHttpClient;
import okhttp3.RequestBody;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Everything said to the site. A board needs no credentials: the event code alone is what
 * grants a view, exactly as it does for the website's board pages. The account token goes
 * only with the two things that are about the account: its events and its preferences.
 *
 * Two calls write: {@link #submitItem} and {@link #submitClogItem} file a drop for review,
 * and {@link #savePreferences} changes the linked account's own preferences.
 */
@Slf4j
@Singleton
public class RsBingoApi
{
	private final OkHttpClient httpClient;
	private final Gson gson;

	// Package-private rather than private so PanelPreview can build one directly.
	@Inject
	RsBingoApi(OkHttpClient httpClient, Gson gson)
	{
		this.httpClient = httpClient;
		this.gson = gson;
	}

	public void fetchBoard(String baseUrl, String eventCode, String team,
						   Consumer<BoardModels.Board> onOk, Consumer<String> onError)
	{
		fetchBoard(baseUrl, eventCode, team, 0, onOk, onError);
	}

	/**
	 * @param team    null or empty for the event summary and team list only.
	 * @param tilePos board position whose player breakdown is wanted, or 0 for none.
	 *                Asking for it here rather than in a second call keeps a refresh
	 *                to one request whether or not a tile is open.
	 * @param onOk    called off the EDT — callers must marshal to Swing themselves.
	 */
	public void fetchBoard(String baseUrl, String eventCode, String team, int tilePos,
						   Consumer<BoardModels.Board> onOk, Consumer<String> onError)
	{
		final HttpUrl parsed = HttpUrl.parse(trimTrailingSlash(baseUrl) + "/plugin_board.php");
		if (parsed == null)
		{
			onError.accept("That site URL doesn't look right.");
			return;
		}

		final HttpUrl.Builder url = parsed.newBuilder().addQueryParameter("eventId", eventCode);
		if (team != null && !team.isEmpty())
		{
			url.addQueryParameter("team", team);
		}
		if (tilePos > 0)
		{
			url.addQueryParameter("tile", Integer.toString(tilePos));
		}

		final Request request = new Request.Builder().url(url.build()).get().build();

		httpClient.newCall(request).enqueue(new Callback()
		{
			@Override
			public void onFailure(Call call, IOException e)
			{
				log.warn("rs-bingo board fetch failed: {}", reason(e));
				log.debug("rs-bingo board fetch failed", e);
				onError.accept(describe(e));
			}

			@Override
			public void onResponse(Call call, Response response)
			{
				try (Response res = response)
				{
					final String body = res.body() == null ? "" : res.body().string();

					if (!res.isSuccessful())
					{
						// The endpoint reports its own reasons; surface them rather
						// than a bare status code.
						onError.accept(messageFor(res.code(), body));
						return;
					}

					final BoardModels.Board board = gson.fromJson(body, BoardModels.Board.class);
					if (board == null || board.eventId == null)
					{
						onError.accept("Unexpected response from the site.");
						return;
					}
					onOk.accept(board);
				}
				catch (JsonSyntaxException e)
				{
					onError.accept("Could not read the site's response.");
				}
				catch (IOException e)
				{
					onError.accept("Connection dropped while loading.");
				}
			}
		});
	}

	/**
	 * The site's colour themes. Failure is not surfaced to the user: the panel keeps
	 * the palette it ships with, which is the site's default anyway.
	 */
	public void fetchThemes(String baseUrl, Consumer<BoardModels.ThemeList> onOk)
	{
		final HttpUrl url = HttpUrl.parse(trimTrailingSlash(baseUrl) + "/plugin_themes.php");
		if (url == null)
		{
			return;
		}

		httpClient.newCall(new Request.Builder().url(url).get().build()).enqueue(new Callback()
		{
			@Override
			public void onFailure(Call call, IOException e)
			{
				log.debug("rs-bingo theme fetch failed", e);
			}

			@Override
			public void onResponse(Call call, Response response)
			{
				try (Response res = response)
				{
					if (!res.isSuccessful() || res.body() == null)
					{
						return;
					}
					final BoardModels.ThemeList list =
						gson.fromJson(res.body().string(), BoardModels.ThemeList.class);
					if (list != null && !list.themes.isEmpty())
					{
						onOk.accept(list);
					}
				}
				catch (JsonSyntaxException | IOException e)
				{
					log.debug("rs-bingo theme response unreadable", e);
				}
			}
		});
	}

	/**
	 * The events a linked account belongs to.
	 *
	 * The token goes in a header rather than the query string so it stays out of
	 * server access logs and proxy caches.
	 */
	public void fetchMyEvents(String baseUrl, String token,
							  Consumer<BoardModels.EventList> onOk, Consumer<String> onError)
	{
		final HttpUrl url = HttpUrl.parse(trimTrailingSlash(baseUrl) + "/plugin_events.php");
		if (url == null || token == null || token.trim().isEmpty())
		{
			return;
		}

		final Request request = new Request.Builder()
			.url(url)
			.header("X-Bingo-Token", token.trim())
			.get()
			.build();

		httpClient.newCall(request).enqueue(new Callback()
		{
			@Override
			public void onFailure(Call call, IOException e)
			{
				log.warn("rs-bingo event list failed: {}", reason(e));
				log.debug("rs-bingo event list failed", e);
				onError.accept(describe(e));
			}

			@Override
			public void onResponse(Call call, Response response)
			{
				try (Response res = response)
				{
					final String body = res.body() == null ? "" : res.body().string();
					if (!res.isSuccessful())
					{
						onError.accept(messageFor(res.code(), body));
						return;
					}
					final BoardModels.EventList list = gson.fromJson(body, BoardModels.EventList.class);
					if (list != null)
					{
						onOk.accept(list);
					}
				}
				catch (JsonSyntaxException e)
				{
					onError.accept("Could not read the site's response.");
				}
				catch (IOException e)
				{
					onError.accept("Connection dropped while loading events.");
				}
			}
		});
	}

	/** The linked account's preferences, and everything there is to rate. */
	public void fetchPreferences(String baseUrl, String token,
								 Consumer<Preferences.Page> onOk, Consumer<String> onError)
	{
		preferences(baseUrl, token, null, page ->
		{
			if (page.prefs == null || page.prefLevels.isEmpty())
			{
				onError.accept("Unexpected response from the site.");
				return;
			}
			onOk.accept(page);
		}, onError);
	}

	/**
	 * Replaces the linked account's preferences.
	 *
	 * @param onOk given them as the site stored them
	 */
	public void savePreferences(String baseUrl, String token, Preferences prefs,
								Consumer<Preferences> onOk, Consumer<String> onError)
	{
		// {"prefs": {...}}, the shape they arrive in.
		final String json = gson.toJson(java.util.Collections.singletonMap("prefs", prefs));
		preferences(baseUrl, token, RequestBody.create(MediaType.parse("application/json"), json), page ->
		{
			if (page.prefs == null)
			{
				onError.accept("Unexpected response from the site.");
				return;
			}
			onOk.accept(page.prefs);
		}, onError);
	}

	/** @param body what to save, or null to only ask. The token goes in a header, as for the events. */
	private void preferences(String baseUrl, String token, RequestBody body,
							 Consumer<Preferences.Page> onOk, Consumer<String> onError)
	{
		final HttpUrl url = HttpUrl.parse(trimTrailingSlash(baseUrl) + "/plugin_prefs.php");
		if (url == null || token == null || token.trim().isEmpty())
		{
			onError.accept("Set your account token in the plugin settings.");
			return;
		}

		final Request.Builder request = new Request.Builder().url(url).header("X-Bingo-Token", token.trim());
		httpClient.newCall((body == null ? request.get() : request.post(body)).build()).enqueue(new Callback()
		{
			@Override
			public void onFailure(Call call, IOException e)
			{
				log.warn("rs-bingo preferences failed: {}", reason(e));
				log.debug("rs-bingo preferences failed", e);
				onError.accept(describe(e));
			}

			@Override
			public void onResponse(Call call, Response response)
			{
				try (Response res = response)
				{
					final String text = res.body() == null ? "" : res.body().string();
					if (!res.isSuccessful())
					{
						onError.accept(res.code() == 404 ? "The site has no preferences to change yet."
							: messageFor(res.code(), text));
						return;
					}
					final Preferences.Page page = gson.fromJson(text, Preferences.Page.class);
					if (page == null)
					{
						onError.accept("Unexpected response from the site.");
						return;
					}
					onOk.accept(page);
				}
				catch (JsonSyntaxException e)
				{
					onError.accept("Could not read the site's response.");
				}
				catch (IOException e)
				{
					onError.accept("Connection dropped. Try again.");
				}
			}
		});
	}

	/**
	 * File a submission.
	 *
	 * Authorised by roster membership: the server checks the named player is on the
	 * named team of this event. No codeword or session is sent — see the note at the
	 * top of submit_item.php. Everything files as pending, so this cannot score
	 * anything on its own.
	 */
	public void submitItem(String baseUrl, String eventId, String team,
						   String player, int tilePos, int tileRefId, BoardModels.SubmitOption option,
						   byte[] png, Runnable onOk, Consumer<String> onError)
	{
		final HttpUrl url = HttpUrl.parse(trimTrailingSlash(baseUrl) + "/submit_item.php");
		if (url == null)
		{
			onError.accept("That site URL doesn't look right.");
			return;
		}

		// Matches what game.html posts, indices included, so a plugin submission is
		// indistinguishable from a website one once it lands.
		final String itemData = gson.toJson(new SubmissionItem(option));

		final RequestBody body = new MultipartBody.Builder()
			.setType(MultipartBody.FORM)
			.addFormDataPart("eventId", eventId)
			// Routing, not a credential: it tells the endpoint this is a client
			// submission with no browser session to present.
			.addFormDataPart("source", "plugin")
			.addFormDataPart("team", team)
			.addFormDataPart("player", player)
			.addFormDataPart("tileId", Integer.toString(tilePos))
			.addFormDataPart("tileRefId", Integer.toString(tileRefId))
			.addFormDataPart("itemData", itemData)
			.addFormDataPart("image", "proof.png",
				RequestBody.create(MediaType.parse("image/png"), png))
			.build();

		post(url, body, onOk, onError);
	}

	/**
	 * File a collection-log item. Same endpoint, same authorisation and the same
	 * "everything files as pending" rule as a tile item; what differs is that the
	 * item goes by its id alone, as game.html sends it — the server reads the name
	 * and the group off its own list, so nothing here can mislabel it.
	 */
	public void submitClogItem(String baseUrl, String eventId, String team, String player,
							   String clogItemId, byte[] png, Runnable onOk, Consumer<String> onError)
	{
		final HttpUrl url = HttpUrl.parse(trimTrailingSlash(baseUrl) + "/submit_item.php");
		if (url == null)
		{
			onError.accept("That site URL doesn't look right.");
			return;
		}

		final RequestBody body = new MultipartBody.Builder()
			.setType(MultipartBody.FORM)
			.addFormDataPart("eventId", eventId)
			.addFormDataPart("source", "plugin")
			.addFormDataPart("team", team)
			.addFormDataPart("player", player)
			.addFormDataPart("clogItemId", clogItemId)
			.addFormDataPart("image", "proof.png",
				RequestBody.create(MediaType.parse("image/png"), png))
			.build();

		post(url, body, onOk, onError);
	}

	/** Sends a submission and reports the endpoint's own verdict on it. */
	private void post(HttpUrl url, RequestBody body, Runnable onOk, Consumer<String> onError)
	{
		httpClient.newCall(new Request.Builder().url(url).post(body).build()).enqueue(new Callback()
		{
			@Override
			public void onFailure(Call call, IOException e)
			{
				log.warn("rs-bingo submission failed: {}", reason(e));
				log.debug("rs-bingo submission failed", e);
				onError.accept(describe(e));
			}

			@Override
			public void onResponse(Call call, Response response)
			{
				try (Response res = response)
				{
					final String text = res.body() == null ? "" : res.body().string();
					final SubmitResult result = gson.fromJson(text, SubmitResult.class);

					if (res.isSuccessful() && result != null && result.success)
					{
						onOk.run();
						return;
					}

					// The endpoint explains itself (wrong codeword, not on the team,
					// event not started); pass that through rather than a status code.
					String message = result == null ? null : (result.message != null ? result.message : result.error);
					if (message == null || message.isEmpty())
					{
						message = "Submission failed (" + res.code() + ").";
					}
					onError.accept(message);
				}
				catch (JsonSyntaxException e)
				{
					onError.accept("Could not read the site's response.");
				}
				catch (IOException e)
				{
					onError.accept("Connection dropped while submitting.");
				}
			}
		});
	}

	/** The itemData payload, shaped exactly as game.html's submission builds it. */
	private static class SubmissionItem
	{
		final String label;
		final int index;
		final String type;
		final int groupIndex;
		final int groupItemIndex;

		SubmissionItem(BoardModels.SubmitOption option)
		{
			this.label = option.label;
			this.index = option.index;
			this.type = option.type;
			this.groupIndex = option.groupIndex;
			this.groupItemIndex = option.itemIndex;
		}
	}

	private static class SubmitResult
	{
		boolean success;
		String message;
		String error;
	}

	/**
	 * Turn a transport failure into something a player can act on.
	 *
	 * Every one of these used to read "Could not reach the site", which is true but
	 * useless: a machine that cannot resolve the name, one behind a captive portal
	 * and one with a broken clock rejecting the certificate all looked identical,
	 * and the only way to tell them apart was to reproduce it yourself.
	 */
	/**
	 * One line naming what actually went wrong, for the client log.
	 *
	 * The panel's wording is for the player; this is for whoever they send their
	 * log to. "PKIX path building failed" and "certificate expired" both read as
	 * "secure connection failed" on screen but mean entirely different fixes, and
	 * at debug level neither was ever seen.
	 */
	private static String reason(IOException e)
	{
		final String message = e.getMessage();
		return e.getClass().getSimpleName() + (message == null ? "" : (": " + message));
	}

	private static String describe(IOException e)
	{
		final String host = HttpUrl.parse(RsBingoConfig.SITE_URL) != null
			? HttpUrl.parse(RsBingoConfig.SITE_URL).host()
			: RsBingoConfig.SITE_URL;

		if (e instanceof UnknownHostException)
		{
			return "Can't find " + host + ". Check your internet connection or DNS.";
		}
		if (e instanceof SocketTimeoutException)
		{
			return host + " timed out. It may be down, or your connection is blocking it.";
		}
		if (e instanceof SSLException)
		{
			// Antivirus first: on a home machine HTTPS scanning is far and away the
			// usual cause. It re-signs traffic with its own certificate, which the
			// browser trusts because the installer added it to Windows, and Java does
			// not because it keeps its own list.
			return "Secure connection to " + host + " failed. Usually antivirus HTTPS "
				+ "scanning, a VPN, or a wrong system clock.";
		}
		if (e instanceof ConnectException)
		{
			return "Connection to " + host + " was refused.";
		}
		return "Could not reach " + host + ".";
	}

	private String messageFor(int code, String body)
	{
		try
		{
			final ApiError err = gson.fromJson(body, ApiError.class);
			if (err != null && err.error != null && !err.error.isEmpty())
			{
				return err.error;
			}
		}
		catch (JsonSyntaxException ignored)
		{
			// fall through to the generic wording
		}

		if (code == 401)
		{
			return "Account token not accepted - re-link from the site.";
		}
		if (code == 404)
		{
			return "No event with that code.";
		}
		if (code == 429)
		{
			return "Too many requests - try again shortly.";
		}
		return "Site returned an error (" + code + ").";
	}

	private static String trimTrailingSlash(String s)
	{
		final String v = s == null ? "" : s.trim();
		return v.endsWith("/") ? v.substring(0, v.length() - 1) : v;
	}

	private static class ApiError
	{
		String error;
	}
}
