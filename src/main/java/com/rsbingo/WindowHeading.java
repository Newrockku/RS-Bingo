package com.rsbingo;

import java.awt.Dimension;
import java.util.function.Consumer;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;

/**
 * The full board's top line: the event's name as the site's page heading, what the plugin
 * is busy with, the website's pages, and the size controls. In a narrow window the last
 * two go on a line of their own.
 */
final class WindowHeading extends JPanel
{
	private static final int GAP = 18;
	private static final int LINE_GAP = 8;
	/** The name's share of the line below which the buttons move out of its way. */
	private static final int TITLE_MIN = 240;

	private final JLabel title = new JLabel(" ");
	private final JLabel status = new JLabel();
	private final JPanel links = new JPanel();
	private final ZoomBar zoomBar;

	WindowHeading(ZoomBar zoomBar, Consumer<SitePage> onOpen)
	{
		this.zoomBar = zoomBar;
		setLayout(null);
		setOpaque(false);

		title.setFont(Brand.tracked(Brand.site(true, 19), 0.08f));
		title.setForeground(Brand.TEXT_BRIGHT);
		status.setFont(Brand.site(false, 12));
		status.setForeground(Brand.TEXT_DIM);

		links.setLayout(new BoxLayout(links, BoxLayout.X_AXIS));
		links.setOpaque(false);
		final JLabel caption = new JLabel("On the website");
		caption.setFont(Brand.site(false, 11.5));
		caption.setForeground(Brand.TEXT_DIM);
		links.add(caption);
		links.add(Box.createHorizontalStrut(8));
		for (SitePage page : new SitePage[]{SitePage.BOARD, SitePage.PROGRESS, SitePage.FUN_FACTS})
		{
			links.add(HeaderButton.plain(page.label, page.tooltip, () -> onOpen.accept(page)));
			links.add(Box.createHorizontalStrut(4));
		}

		add(title);
		add(status);
		add(links);
		add(zoomBar);
	}

	void setTitle(String name)
	{
		title.setText(name == null || name.isEmpty() ? " " : name.toUpperCase());
		title.setToolTipText(name);
		revalidate();
	}

	/** "Loading PvMr…", or why it could not. Empty once a board is up. */
	void setStatus(String text)
	{
		status.setText(text);
		// Cut short with an ellipsis where it does not fit, and errors rarely do.
		status.setToolTipText(text == null || text.isEmpty() ? null : text);
		revalidate();
		repaint();
	}

	@Override
	public Dimension getPreferredSize()
	{
		return new Dimension(getWidth(), arrange(false));
	}

	@Override
	public void doLayout()
	{
		arrange(true);
	}

	private int arrange(boolean place)
	{
		final int width = getWidth();
		final Dimension l = links.getPreferredSize();
		final Dimension z = zoomBar.getPreferredSize();
		final Dimension t = title.getPreferredSize();
		final int buttons = l.width + GAP + z.width;
		final boolean oneLine = width - buttons - GAP >= TITLE_MIN;
		final int buttonHeight = Math.max(l.height, z.height);
		final int line = oneLine ? Math.max(t.height, buttonHeight) : t.height;
		if (place)
		{
			final int room = oneLine ? width - buttons - GAP : width;
			final int titleWidth = Math.min(t.width, room);
			title.setBounds(2, (line - t.height) / 2, titleWidth, t.height);
			final Dimension s = status.getPreferredSize();
			status.setBounds(titleWidth + 14, (line - s.height) / 2 + 1, Math.max(0, room - titleWidth - 14), s.height);

			final int y = oneLine ? 0 : line + LINE_GAP;
			final int h = oneLine ? line : buttonHeight;
			links.setBounds(oneLine ? width - buttons : 0, y + (h - l.height) / 2, l.width, l.height);
			zoomBar.setBounds(width - z.width, y + (h - z.height) / 2, z.width, z.height);
		}
		return oneLine ? line : line + LINE_GAP + buttonHeight;
	}
}
