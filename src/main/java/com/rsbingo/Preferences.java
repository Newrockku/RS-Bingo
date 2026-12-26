package com.rsbingo;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * What an account likes to do, exactly as plugin_prefs.php sends it and takes it back: a
 * level for each kind of content, and one for any boss or skill rated on its own.
 */
class Preferences
{
	static final String NEUTRAL = "neutral";

	/** Kind to level. One that is not here is neutral. */
	Map<String, String> categories = new HashMap<>();
	/** Boss or skill to level. One that is not here follows its kind. */
	Map<String, String> items = new HashMap<>();
	boolean newContent = true;
	/** Whether teammates see what this account loves and likes. Never the rest. */
	boolean share;

	Preferences copy()
	{
		final Preferences p = new Preferences();
		p.categories = new HashMap<>(categories);
		p.items = new HashMap<>(items);
		p.newContent = newContent;
		p.share = share;
		return p;
	}

	String kind(String key)
	{
		return categories.getOrDefault(key, NEUTRAL);
	}

	void rateKind(String key, String level)
	{
		if (NEUTRAL.equals(level))
		{
			categories.remove(key);
			return;
		}
		categories.put(key, level);
	}

	/** @param level null to follow its kind again. Neutral is a rating like any other here. */
	void rateItem(String id, String level)
	{
		if (level == null)
		{
			items.remove(id);
			return;
		}
		items.put(id, level);
	}

	@Override
	public boolean equals(Object o)
	{
		if (!(o instanceof Preferences))
		{
			return false;
		}
		final Preferences p = (Preferences) o;
		return newContent == p.newContent && share == p.share && categories.equals(p.categories) && items.equals(p.items);
	}

	@Override
	public int hashCode()
	{
		return Objects.hash(categories, items, newContent, share);
	}

	/** The whole answer: the preferences, and everything there is to rate. */
	static class Page
	{
		Preferences prefs;
		/** False for an account that has never saved any. */
		boolean prefsSaved;
		List<String> prefLevels = new ArrayList<>();
		List<Kind> prefCategories = new ArrayList<>();
		List<Method> prefMethods = new ArrayList<>();
	}

	static class Kind
	{
		String key;
		String label;
		String hint;
	}

	/** One boss or skill. */
	static class Method
	{
		String id;
		String label;
		String category;
	}
}
