package com.rsbingo;

import java.awt.Dimension;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;

/**
 * The pop-out's size controls: the whole board, as wide as the window, or a step
 * smaller or bigger than what is showing.
 */
final class ZoomBar extends JPanel
{
	private final HeaderButton whole;
	private final HeaderButton width;
	private final JLabel percent;

	ZoomBar(Runnable onWhole, Runnable onWidth, Runnable onSmaller, Runnable onBigger)
	{
		setLayout(new BoxLayout(this, BoxLayout.X_AXIS));
		setOpaque(false);

		whole = HeaderButton.plain("Whole board", "Fit the whole board in the window", onWhole);
		width = HeaderButton.plain("Fill width", "Make the tiles fill the window's width (Ctrl and 0)", onWidth);
		final HeaderButton smaller = HeaderButton.plain("\u2212", "Smaller (Ctrl and -)", onSmaller);
		final HeaderButton bigger = HeaderButton.plain("+", "Bigger (Ctrl and +, or Ctrl and the mouse wheel)", onBigger);

		percent = new JLabel("100%", SwingConstants.CENTER);
		percent.setFont(Brand.site(false, 11.5));
		percent.setForeground(Brand.TEXT_DIM);
		// Room for the widest figure, so the buttons do not shift as it changes.
		final Dimension size = new Dimension(
			percent.getFontMetrics(percent.getFont()).stringWidth("200%") + 10, percent.getPreferredSize().height);
		percent.setPreferredSize(size);
		percent.setMinimumSize(size);
		percent.setMaximumSize(size);

		add(whole);
		add(Box.createHorizontalStrut(4));
		add(width);
		add(Box.createHorizontalStrut(12));
		add(smaller);
		add(percent);
		add(bigger);
	}

	/** @param showing the size on screen, in percent of the window's width */
	void show(BoardZoom zoom, int showing)
	{
		whole.choose(zoom.whole());
		width.choose(zoom.fillsWidth());
		percent.setText(showing + "%");
	}
}
