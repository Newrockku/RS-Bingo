package com.rsbingo;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import javax.imageio.ImageIO;
import javax.inject.Inject;
import javax.inject.Singleton;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Tile artwork, fetched once and kept.
 *
 * The board re-renders on every refresh and every card switch, so the two things
 * that matter here are that a repaint never triggers a second fetch of the same
 * image, and that a board full of art can't grow without bound. Images are scaled
 * down at decode time to the largest size the caller draws them at, and the cache
 * as a whole is held to {@link #MAX_BYTES} rather than the hundreds of megabytes
 * the originals would take.
 */
@Slf4j
@Singleton
class TileImageCache
{
	/**
	 * What the side panel's art is kept at. Sized for its largest consumer, which is the
	 * tile detail view's 165x110 box — not the ~50px board cell. At 96 the detail view
	 * was handed art already reduced past the size it needed and had no way to get it
	 * back.
	 */
	static final int MAX_DIM = 176;

	/**
	 * What the pop-out's art is kept at. Its tiles come out around 270px on a monitor
	 * the board fills, and the side panel's copy looked soft stretched over them.
	 */
	static final int LARGE_DIM = 288;

	/**
	 * What collection-log icons are kept at. They draw at about 30px, and a log can
	 * list hundreds of them; kept at MAX_DIM the big renders among them would cost
	 * 124KB each for a picture never drawn above 30px.
	 */
	static final int ICON_DIM = 64;

	/**
	 * The cache is bounded by memory rather than by entry count. A count was fine
	 * while every entry was tile art of roughly one size, but a collection log adds
	 * hundreds of small icons: at a 120-entry cap a 259-item log evicted itself on
	 * every refresh and refetched most of its pictures each minute. 40MB holds an 8x8
	 * board at both of the sizes above, a full log, and the items on the tiles.
	 */
	static final long MAX_BYTES = 40L * 1024 * 1024;

	/** Access-ordered LRU, guarded by {@code this}: fetches complete on OkHttp's threads. */
	private final LinkedHashMap<String, BufferedImage> cache = new LinkedHashMap<>(64, 0.75f, true);
	private long cachedBytes;

	/**
	 * Who is waiting on each picture being fetched, by cache key and guarded by
	 * {@code this}. The side panel and the pop-out ask for the same tile art at the same
	 * moment, and one item can be on several tiles; the second to ask used to be dropped,
	 * and drew nothing until the next refresh asked again.
	 */
	private final Map<String, List<Consumer<BufferedImage>>> waiting = new HashMap<>();

	/**
	 * URLs that permanently failed, so repaints stop asking. Recorded by URL, since a
	 * picture that is missing is missing at every size.
	 */
	private final Set<String> failed = ConcurrentHashMap.newKeySet();

	private final OkHttpClient httpClient;

	// Package-private rather than private so PanelPreview can build one directly.
	@Inject
	TileImageCache(OkHttpClient httpClient)
	{
		this.httpClient = httpClient;
	}

	/**
	 * @param onLoad run on the EDT if and when the image is available — immediately
	 *               for a cache hit, later for a fetch, never on failure.
	 */
	void get(String url, Consumer<BufferedImage> onLoad)
	{
		get(url, MAX_DIM, onLoad);
	}

	/**
	 * @param maxDim the largest the caller will draw it. Kept per size, so a small
	 *               icon and the detail view's larger copy of one picture do not
	 *               evict or degrade each other.
	 */
	void get(String url, int maxDim, Consumer<BufferedImage> onLoad)
	{
		if (url == null || url.isEmpty() || failed.contains(url))
		{
			return;
		}

		final int dim = Math.max(1, Math.min(LARGE_DIM, maxDim));
		final String key = dim == MAX_DIM ? url : (dim + "|" + url);

		final BufferedImage hit = cached(key);
		if (hit != null)
		{
			onLoad.accept(hit);
			return;
		}

		// A board of 100 cells paints repeatedly; only the first to ask should fetch.
		if (!joinQueue(key, onLoad))
		{
			return;
		}

		final HttpUrl parsed = HttpUrl.parse(url);
		if (parsed == null)
		{
			failed.add(url);
			leaveQueue(key);
			return;
		}

		httpClient.newCall(new Request.Builder().url(parsed).get().build()).enqueue(new Callback()
		{
			@Override
			public void onFailure(Call call, IOException e)
			{
				leaveQueue(key);
				log.debug("rs-bingo tile image failed: {}", url, e);
			}

			@Override
			public void onResponse(Call call, Response response)
			{
				try (Response res = response)
				{
					if (!res.isSuccessful() || res.body() == null)
					{
						// A missing image stays missing; don't ask again.
						failed.add(url);
						return;
					}

					final BufferedImage decoded = decodeScaled(res.body().byteStream(), dim);
					if (decoded == null)
					{
						failed.add(url);
						return;
					}

					store(key, decoded);
					for (Consumer<BufferedImage> waiter : leaveQueue(key))
					{
						SwingUtilities.invokeLater(() -> waiter.accept(decoded));
					}
				}
				catch (IOException e)
				{
					log.debug("rs-bingo tile image unreadable: {}", url, e);
				}
				finally
				{
					leaveQueue(key);
				}
			}
		});
	}

	/** @return whether this is the first to ask, and so the one that has to fetch it. */
	synchronized boolean joinQueue(String key, Consumer<BufferedImage> onLoad)
	{
		final boolean first = !waiting.containsKey(key);
		waiting.computeIfAbsent(key, k -> new ArrayList<>()).add(onLoad);
		return first;
	}

	/** Ends the wait for a picture, however it went, and hands back whoever was waiting. */
	synchronized List<Consumer<BufferedImage>> leaveQueue(String key)
	{
		final List<Consumer<BufferedImage>> waiters = waiting.remove(key);
		return waiters == null ? Collections.emptyList() : waiters;
	}

	synchronized BufferedImage cached(String key)
	{
		return cache.get(key);
	}

	/** Adds an image, then drops the least recently used until the cache fits again. */
	synchronized void store(String key, BufferedImage image)
	{
		final BufferedImage previous = cache.put(key, image);
		if (previous != null)
		{
			cachedBytes -= weigh(previous);
		}
		cachedBytes += weigh(image);

		final java.util.Iterator<Map.Entry<String, BufferedImage>> eldest = cache.entrySet().iterator();
		// Never evict the one just added, even if it alone is over budget: whoever
		// asked for it is about to draw it.
		while (cachedBytes > MAX_BYTES && cache.size() > 1 && eldest.hasNext())
		{
			final Map.Entry<String, BufferedImage> e = eldest.next();
			if (e.getKey().equals(key))
			{
				continue;
			}
			cachedBytes -= weigh(e.getValue());
			eldest.remove();
		}
	}

	synchronized long cachedBytes()
	{
		return cachedBytes;
	}

	synchronized int cachedCount()
	{
		return cache.size();
	}

	/** What a decoded image holds in memory: four bytes a pixel, however it was stored. */
	static long weigh(BufferedImage image)
	{
		return (long) image.getWidth() * image.getHeight() * 4;
	}

	private static BufferedImage decodeScaled(InputStream in, int maxDim) throws IOException
	{
		final BufferedImage src = ImageIO.read(in);
		if (src == null)
		{
			return null;
		}

		final int w = src.getWidth();
		final int h = src.getHeight();
		if (w <= 0 || h <= 0)
		{
			return null;
		}
		if (w <= maxDim && h <= maxDim)
		{
			return src;
		}

		final double scale = Math.min(maxDim / (double) w, maxDim / (double) h);
		final int tw = Math.max(1, (int) Math.round(w * scale));
		final int th = Math.max(1, (int) Math.round(h * scale));

		final BufferedImage out = new BufferedImage(tw, th, BufferedImage.TYPE_INT_ARGB);
		final Graphics2D g = out.createGraphics();
		try
		{
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
			g.drawImage(src, 0, 0, tw, th, null);
		}
		finally
		{
			g.dispose();
		}
		return out;
	}

	/**
	 * Turns a tile's stored image reference into a URL, following the same rule the
	 * website uses (game.html's {@code safeImgSrc}). There are three shapes and they
	 * are not interchangeable:
	 *
	 * <ul>
	 *   <li>an absolute URL — an organiser pasted a link; <b>refused</b>, see below</li>
	 *   <li>{@code events/<id>/images/x.png} — a per-event upload, already a full
	 *       path from the site root</li>
	 *   <li>anything else ({@code OFM055/x.png}, {@code default/x.png}) — a shared
	 *       gallery image, which lives under {@code images/}</li>
	 * </ul>
	 *
	 * Treating that third case as root-relative is what left most of a board blank:
	 * the paths 404 and the cells fall back to a plain fill.
	 *
	 * WebP is sent the long way round, through the site's converter — see
	 * {@link #CONVERTER}.
	 */
	static String resolve(String baseUrl, String img)
	{
		if (img == null || img.trim().isEmpty())
		{
			return null;
		}

		final String path = img.trim();
		if (path.contains("://") || path.startsWith("//"))
		{
			// An organiser can paste an absolute link into the tile editor, and the
			// website renders it. The plugin will not: this string arrives in an API
			// response, and a plugin may only contact addresses that are hardcoded or
			// entered by the user, never ones a server hands it. The tile keeps its
			// colour fill instead. Anything else here is a path on the site.
			//
			// "//host/x.png" is included: it currently resolves onto our own host
			// rather than off-site, but it is written as an absolute reference and
			// the rule is easier to trust when it has no exceptions.
			return null;
		}

		String base = baseUrl == null ? "" : baseUrl.trim();
		while (base.endsWith("/"))
		{
			base = base.substring(0, base.length() - 1);
		}

		if (path.startsWith("events/"))
		{
			return isWebp(path) ? convert(base, path) : base + "/" + path;
		}

		// Gallery images: the stored reference is relative to images/, and the
		// segments are rebuilt rather than concatenated because the filenames
		// contain spaces and quotes.
		final StringBuilder plain = new StringBuilder("images");
		final StringBuilder encoded = new StringBuilder(base).append("/images");
		for (String segment : path.replace('\\', '/').split("/"))
		{
			if (segment.isEmpty() || ".".equals(segment) || "..".equals(segment))
			{
				continue;
			}
			plain.append('/').append(segment);
			encoded.append('/').append(encodeSegment(segment));
		}

		return isWebp(path) ? convert(base, plain.toString()) : encoded.toString();
	}

	/**
	 * The site endpoint that re-encodes WebP as PNG.
	 *
	 * The JDK has no WebP reader, so those tiles decoded to null and drew as empty
	 * cells. Carrying a Java decoder meant shipping a third-party dependency, which
	 * the Plugin Hub bundles, hash-verifies and explicitly asks submitters to avoid;
	 * converting on the server keeps this plugin dependency-free. If the site cannot
	 * convert either, it returns the original and the tile is blank as it was before.
	 */
	private static final String CONVERTER = "/plugin_img.php?src=";

	private static boolean isWebp(String path)
	{
		return path.length() > 5 && path.regionMatches(true, path.length() - 5, ".webp", 0, 5);
	}

	/** Whole path in one query value, so the slashes are encoded along with it. */
	private static String convert(String base, String sitePath)
	{
		return base + CONVERTER + encodeSegment(sitePath);
	}

	/** Percent-encodes one path segment; gallery filenames contain spaces and quotes. */
	private static String encodeSegment(String segment)
	{
		try
		{
			return URLEncoder.encode(segment, StandardCharsets.UTF_8.name()).replace("+", "%20");
		}
		catch (UnsupportedEncodingException e)
		{
			return segment;
		}
	}
}
