package com.rsbingo;

import java.awt.BorderLayout;
import javax.swing.BorderFactory;
import javax.swing.JLabel;

/** game.html's line over a board the organiser has not released yet: that it is hidden, and until when. */
final class HiddenNotice extends Brand.RoundedPanel
{
	private final JLabel text = new JLabel(" ", Brand.lockIcon(12, Brand.TEXT_MAIN), JLabel.CENTER);

	HiddenNotice()
	{
		super(Brand.blend(Brand.BG_TILE, Brand.ACCENT, 0.08f), Brand.blend(Brand.BG_BODY, Brand.ACCENT, 0.25f));
		setLayout(new BorderLayout());
		setBorder(BorderFactory.createEmptyBorder(8, 14, 8, 14));
		text.setFont(Brand.site(false, 13));
		text.setForeground(Brand.TEXT_MAIN);
		text.setIconTextGap(6);
		add(text, BorderLayout.CENTER);
		setVisible(false);
	}

	void show(BoardModels.Board board)
	{
		if (board.hiddenTiles)
		{
			text.setText(words(Text.moment(board.tilesReleaseAt, java.time.ZoneId.systemDefault(), java.util.Locale.getDefault())));
		}
		setVisible(board.hiddenTiles);
	}

	private static String words(String when)
	{
		final String bright = String.format("<b style='color:#%06x'>", Brand.TEXT_BRIGHT.getRGB() & 0xffffff);
		return "<html>" + bright + "The board is hidden.</b> " + (when == null
			? "Check back when the event is about to start."
			: "Tiles will be revealed on " + bright + Text.escape(when) + "</b>.") + "</html>";
	}
}
