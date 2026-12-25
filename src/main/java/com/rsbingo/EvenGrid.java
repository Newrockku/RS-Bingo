package com.rsbingo;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.LayoutManager;

/**
 * Square cells across the whole of the width it is given.
 *
 * GridLayout makes every cell the same whole number of pixels and leaves what is over as
 * a margin, up to six pixels on a 7-wide board, so the board stopped short of the cards
 * above and below it. Here the odd pixels are shared out, one to a cell, down as across.
 */
final class EvenGrid implements LayoutManager
{
	private final int cols;
	private final int gap;

	EvenGrid(int cols, int gap)
	{
		this.cols = Math.max(1, cols);
		this.gap = gap;
	}

	static double cell(int width, int cols, int gap)
	{
		return Math.max(8, (width - (cols - 1) * gap) / (double) cols);
	}

	static int heightFor(int width, int cols, int rows, int gap)
	{
		return (int) Math.round(rows * cell(width, cols, gap) + (rows - 1) * gap);
	}

	@Override
	public void layoutContainer(Container parent)
	{
		final Insets in = parent.getInsets();
		final double cell = cell(parent.getWidth() - in.left - in.right, cols, gap);
		for (int i = 0; i < parent.getComponentCount(); i++)
		{
			final double x = (i % cols) * (cell + gap);
			final double y = (i / cols) * (cell + gap);
			final int left = (int) Math.round(x);
			final int top = (int) Math.round(y);
			parent.getComponent(i).setBounds(in.left + left, in.top + top,
				(int) Math.round(x + cell) - left, (int) Math.round(y + cell) - top);
		}
	}

	@Override
	public Dimension preferredLayoutSize(Container parent)
	{
		final Insets in = parent.getInsets();
		final int rows = (parent.getComponentCount() + cols - 1) / cols;
		return new Dimension(parent.getWidth(),
			heightFor(parent.getWidth() - in.left - in.right, cols, rows, gap) + in.top + in.bottom);
	}

	@Override
	public Dimension minimumLayoutSize(Container parent)
	{
		return new Dimension(0, 0);
	}

	@Override
	public void addLayoutComponent(String name, Component c)
	{
	}

	@Override
	public void removeLayoutComponent(Component c)
	{
	}
}
