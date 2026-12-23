package com.rsbingo;

import java.awt.Component;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.SwingConstants;
import net.runelite.client.ui.FontManager;

/**
 * One collection-log item, swapped in over the board the way a tile is: game.html's
 * collection-log modal, section for section.
 *
 * Name, its set, the picture, who has it, what it is worth; then the rest of its set
 * with this one outlined, what finishing the set pays, and the submit controls.
 */
class ClogItemPanel extends JPanel
{
	/** The site gives the picture 130px of height; this is what a 225px panel spares. */
	private static final int PICTURE = 96;

	private final TileImageCache images;
	private final RsBingoConfig config;
	private final String siteUrl;
	private final TileDetailPanel.Submitter submitter;
	private final Consumer<String> onOpenItem;

	private final javax.swing.JTextPane title;
	private final JLabel setName = new JLabel();
	private final JLabel imageLabel = new JLabel();
	private final JTextArea status = Brand.wrapping(FontManager.getRunescapeSmallFont(), Brand.TEXT_DIM);
	private final JLabel worth = new JLabel();

	private final JLabel setHeading = Brand.sectionLabel("Set");
	private final JPanel setWell = Brand.well();
	private final JPanel setCells = Brand.section();
	private final JTextArea bonus = Brand.wrapping(FontManager.getRunescapeSmallFont(), Brand.TEXT_MAIN);

	private final JLabel submitHeading = Brand.sectionLabel("Submit");
	private final JPanel submitWell = Brand.well();
	private final JLabel submitAs = new JLabel();
	private final JButton submitButton = Brand.button("Take screenshot & submit", Brand.ACCENT);
	private final JPanel submitGap = TileDetailPanel.spacer(6);
	private final JTextArea submitStatus = Brand.wrapping(FontManager.getRunescapeSmallFont(), Brand.TEXT_MAIN);

	private BoardModels.ClogItem showing;
	private BoardModels.ClogGroup showingGroup;

	/**
	 * The item a submission was sent for, from the click until a board arrives that
	 * shows it as submitted. A refresh lands every minute and redraws this view in
	 * place; without this it re-enabled the button mid-upload — or in the gap between
	 * a successful upload and the board catching up — and offered the item twice.
	 */
	private String submittingId;

	/**
	 * @param onOpenItem switches the view to another item, by id, when one of the
	 *                   set's cells is clicked
	 */
	ClogItemPanel(TileImageCache images, RsBingoConfig config, String siteUrl,
				  TileDetailPanel.Submitter submitter, Runnable onBack, Consumer<String> onOpenItem)
	{
		this.images = images;
		this.config = config;
		this.siteUrl = siteUrl;
		this.submitter = submitter;
		this.onOpenItem = onOpenItem;

		setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
		setBackground(Brand.BG_TILE);
		setBorder(BorderFactory.createEmptyBorder(6, Brand.PAD, 10, Brand.PAD));

		final JButton back = Brand.button("< Back to board", Brand.TEXT_BRIGHT);
		back.setFont(Brand.bold(14f));
		back.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));
		back.setAlignmentX(Component.LEFT_ALIGNMENT);
		back.addActionListener(e -> onBack.run());

		title = TileDetailPanel.centeredPane(Brand.bold(15f), Brand.TEXT_BRIGHT);

		setName.setFont(FontManager.getRunescapeSmallFont());
		setName.setForeground(Brand.TEXT_DIM);

		imageLabel.setHorizontalAlignment(SwingConstants.CENTER);
		imageLabel.setBorder(BorderFactory.createEmptyBorder(6, 0, 8, 0));

		worth.setFont(Brand.bold(13f));
		worth.setForeground(Brand.ACCENT);

		bonus.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));
		setWell.add(setCells);
		setWell.add(bonus);

		submitAs.setFont(FontManager.getRunescapeSmallFont());
		submitAs.setForeground(Brand.TEXT_DIM);
		submitButton.setFont(FontManager.getRunescapeSmallFont());
		submitButton.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
		submitButton.addActionListener(e -> onSubmitClicked());
		for (JComponent c : new JComponent[]{submitAs, submitGap, submitButton, submitStatus})
		{
			c.setAlignmentX(Component.LEFT_ALIGNMENT);
			submitWell.add(c);
		}

		add(back);
		add(Box.createVerticalStrut(12));
		add(title);
		add(Brand.centered(setName));
		add(Brand.centered(imageLabel));
		add(status);
		add(Box.createVerticalStrut(2));
		add(Brand.centered(worth));
		add(setHeading);
		add(setWell);
		add(submitHeading);
		add(submitWell);
	}

	void show(BoardModels.ClogItem item, BoardModels.ClogGroup group, BoardModels.Board board)
	{
		final boolean sameItem = showing != null && item.id != null && item.id.equals(showing.id);
		showing = item;
		showingGroup = group;

		TileDetailPanel.setCentered(title, item.displayName());
		setName.setText(group == null ? "Collection log" : group.displayName());

		applyPicture(item, sameItem);

		Brand.setWrapped(status, item.statusText());
		status.setForeground(item.obtained() ? Brand.COMPLETED : item.pending() ? Brand.ACCENT : Brand.TEXT_DIM);
		status.setFont(item.obtained() ? Brand.bold(12f) : FontManager.getRunescapeSmallFont());
		centreText(status);

		worth.setText(item.pts + (item.pts == 1 ? " PT" : " PTS"));

		buildSet(item, group);
		buildSubmit(item, board);

		revalidate();
		repaint();
	}

	/**
	 * The picture, scaled to fill the box. Small sprites stay pixel art rather than
	 * smearing, as the site renders them; a refresh of the same item keeps the one
	 * already shown rather than blanking it until the cache answers.
	 */
	private void applyPicture(BoardModels.ClogItem item, boolean sameItem)
	{
		final String url = config.showTileImages() ? TileImageCache.resolve(siteUrl, item.img) : null;
		if (url == null)
		{
			imageLabel.setIcon(null);
			imageLabel.setVisible(false);
			return;
		}
		imageLabel.setVisible(true);
		if (!sameItem)
		{
			imageLabel.setIcon(null);
		}
		final String wanted = item.id;
		images.get(url, img ->
		{
			// The cache may answer after the reader has already moved to another item.
			if (showing != null && wanted != null && wanted.equals(showing.id))
			{
				imageLabel.setIcon(new ImageIcon(fit(img, PICTURE)));
			}
		});
	}

	/** The rest of the set, this item outlined, and what finishing the set pays. */
	private void buildSet(BoardModels.ClogItem item, BoardModels.ClogGroup group)
	{
		setCells.removeAll();
		final boolean isSet = group != null && !group.solo && group.items.size() > 0;
		setHeading.setVisible(isSet);
		setWell.setVisible(isSet);
		if (!isSet)
		{
			return;
		}

		setHeading.setText((group.displayName() + "  " + group.done + "/" + group.items.size()).toUpperCase());

		final List<ClogCell> cells = new ArrayList<>();
		for (BoardModels.ClogItem it : group.items)
		{
			cells.add(new ClogCell(it, group, images, config, siteUrl,
				it.id != null && it.id.equals(item.id), clicked -> onOpenItem.accept(clicked.id)));
		}
		setCells.add(ClogCell.grid(cells, Brand.CONTENT_WIDTH - (Brand.PAD + 2) * 2));

		final boolean pays = group.bonus > 0;
		bonus.setVisible(pays);
		if (pays)
		{
			Brand.setWrapped(bonus, group.complete
				? ("Set complete: +" + Text.thousands(group.bonus) + " pts")
				: ("Complete the set for +" + Text.thousands(group.bonus) + " pts"));
			bonus.setForeground(group.complete ? Brand.COMPLETED : Brand.TEXT_MAIN);
		}
	}

	/**
	 * Offered only to someone on the viewed team, only for an item nobody has sent
	 * yet, and only while the event is running — the same three tests the site
	 * applies before showing its submit button.
	 */
	private void buildSubmit(BoardModels.ClogItem item, BoardModels.Board board)
	{
		final String as = submitter.submittingAs();
		final boolean eligible = as != null && !item.alreadySubmitted();

		// While this item's submission is in hand it is still "not obtained" as far as
		// this board knows, and the status line is carrying the upload. Leave both be.
		if (submittingId != null)
		{
			if (eligible && submittingId.equals(item.id))
			{
				return;
			}
			submittingId = null;
		}

		submitHeading.setVisible(eligible);
		submitWell.setVisible(eligible);
		if (!eligible)
		{
			return;
		}

		submitAs.setText("as " + as);
		final String closed = board.submissionsClosedReason();
		submitGap.setVisible(closed == null);
		submitButton.setVisible(closed == null);
		submitButton.setEnabled(true);
		Brand.setWrapped(submitStatus, closed == null ? "" : closed);
	}

	private void onSubmitClicked()
	{
		final BoardModels.ClogItem item = showing;
		if (item == null || item.id == null || submittingId != null)
		{
			return;
		}
		submittingId = item.id;
		submitButton.setEnabled(false);
		Brand.setWrapped(submitStatus, "Capturing…");

		// Both callbacks can land after the reader has moved to another item; they only
		// touch the view while it is still showing the item they were about.
		submitter.submitClog(item, showingGroup,
			message ->
			{
				if (stillShowing(item))
				{
					Brand.setWrapped(submitStatus, message);
				}
			},
			filed ->
			{
				// Filed: the button stays off until the refreshed board shows the item
				// awaiting review, which hides this section altogether.
				if (!filed && item.id.equals(submittingId))
				{
					submittingId = null;
					if (stillShowing(item))
					{
						submitButton.setEnabled(true);
					}
				}
			});
	}

	private boolean stillShowing(BoardModels.ClogItem item)
	{
		return showing != null && item.id != null && item.id.equals(showing.id);
	}

	/** A JTextArea cannot centre its lines; one short line can at least be inset to sit centred. */
	private static void centreText(JTextArea area)
	{
		final int textWidth = area.getFontMetrics(area.getFont()).stringWidth(area.getText());
		final int inset = Math.max(0, (Brand.CONTENT_WIDTH - textWidth) / 2);
		area.setBorder(BorderFactory.createEmptyBorder(0, inset, 0, 0));
		area.setSize(Brand.CONTENT_WIDTH, Short.MAX_VALUE);
	}

	/**
	 * Scale to fill a square box, keeping the aspect ratio. Item sprites are ~30px
	 * pixel art: blown up with smoothing they turn to mush, so anything being
	 * enlarged uses nearest-neighbour — the site's {@code image-rendering: pixelated}
	 * for pictures under 80px.
	 */
	static BufferedImage fit(BufferedImage src, int box)
	{
		final double scale = Math.min(box / (double) src.getWidth(), box / (double) src.getHeight());
		final double whole = scale >= 1 ? Math.floor(scale) : scale;
		final int w = Math.max(1, (int) Math.round(src.getWidth() * whole));
		final int h = Math.max(1, (int) Math.round(src.getHeight() * whole));
		if (w == src.getWidth() && h == src.getHeight())
		{
			return src;
		}
		final BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		final Graphics2D g = out.createGraphics();
		try
		{
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, whole > 1
				? RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR
				: RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			g.drawImage(src, 0, 0, w, h, null);
		}
		finally
		{
			g.dispose();
		}
		return out;
	}
}
