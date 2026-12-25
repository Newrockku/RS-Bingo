package com.rsbingo;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.LayoutManager;

/**
 * Children one under another, each at the full width and as tall as it needs to be at
 * that width.
 *
 * Swing's own layouts ask a child how tall it would like to be before saying how wide it
 * will be, which a wrapped text or a row that breaks in two cannot answer. Here the width
 * comes first.
 */
final class StackLayout implements LayoutManager
{
	private final int gap;

	StackLayout(int gap)
	{
		this.gap = gap;
	}

	@Override
	public Dimension preferredLayoutSize(Container parent)
	{
		return new Dimension(parent.getWidth(), arrange(parent, false));
	}

	@Override
	public Dimension minimumLayoutSize(Container parent)
	{
		return new Dimension(0, 0);
	}

	@Override
	public void layoutContainer(Container parent)
	{
		arrange(parent, true);
	}

	/** @return the height it all takes, insets included */
	private int arrange(Container parent, boolean place)
	{
		final Insets in = parent.getInsets();
		final int width = Math.max(0, parent.getWidth() - in.left - in.right);
		int y = in.top;
		boolean first = true;
		for (Component c : parent.getComponents())
		{
			if (!c.isVisible())
			{
				continue;
			}
			y += first ? 0 : gap;
			first = false;
			if (c.getWidth() != width)
			{
				c.setSize(width, c.getHeight());
			}
			final int height = c.getPreferredSize().height;
			if (place)
			{
				c.setBounds(in.left, y, width, height);
			}
			y += height;
		}
		return y + in.bottom;
	}

	@Override
	public void addLayoutComponent(String name, Component comp)
	{
	}

	@Override
	public void removeLayoutComponent(Component comp)
	{
	}
}
