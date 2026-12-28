package com.rsbingo;

import java.awt.BorderLayout;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import net.runelite.client.ui.FontManager;

/**
 * The linked account's preferences: what the site's editor and the Discord bot's
 * /bingo-preferences change, changed here instead.
 *
 * One object for as long as the plugin runs. A theme change calls {@link #redraw()} rather
 * than making another, and the panel's refresh never touches it, so ratings not saved yet
 * are still there after either.
 */
class PrefsPanel extends JPanel
{
	/** Where preferences come from and go. Callbacks may arrive on any thread. */
	interface Account
	{
		void load(Consumer<Preferences.Page> onOk, Consumer<String> onError);

		void save(Preferences prefs, Consumer<Preferences> onOk, Consumer<String> onError);
	}

	private final Account account;
	private final Runnable onBack;
	/** Told whenever {@link #unsaved()} may have changed. */
	private final Runnable onChange;

	/** What there is to rate; null until it has loaded. */
	private Preferences.Page page;
	/** As the site has them, and as they are on screen. */
	private Preferences saved;
	private Preferences draft;
	/** Kinds whose bosses and skills are listed. */
	private final Set<String> open = new HashSet<>();
	private boolean saving;
	private String note = "";
	/** Goes up when the account changes, so an answer about the last one is dropped. */
	private int asked;

	private JTextArea message;
	private JButton save;

	PrefsPanel(Account account, Runnable onBack, Runnable onChange)
	{
		this.account = account;
		this.onBack = onBack;
		this.onChange = onChange;
		setLayout(new BorderLayout());
	}

	/** Changes that saving would keep. */
	boolean unsaved()
	{
		return draft != null && !draft.equals(saved);
	}

	/** Fetch them, as they may have been changed on the site or in Discord. Ratings not saved yet are left alone. */
	void load()
	{
		if (unsaved() || saving)
		{
			return;
		}
		note = page == null ? "Loading…" : "";
		redraw();
		final int now = asked;
		account.load(
			got -> SwingUtilities.invokeLater(() ->
			{
				if (now != asked || unsaved() || saving)
				{
					return;
				}
				page = got;
				saved = got.prefs;
				draft = got.prefs.copy();
				note = "";
				redraw();
			}),
			error -> SwingUtilities.invokeLater(() ->
			{
				if (now == asked)
				{
					say(error);
				}
			}));
	}

	/** Another account's token, or none: nothing of the last one's may show, or be saved to this one. */
	void forget()
	{
		asked++;
		page = null;
		saved = null;
		draft = null;
		saving = false;
		note = "";
		open.clear();
		redraw();
		onChange.run();
	}

	private void save()
	{
		if (draft == null || saving)
		{
			return;
		}
		saving = true;
		say("Saving…");
		final int now = asked;
		final Preferences sent = draft.copy();
		account.save(sent,
			kept -> SwingUtilities.invokeLater(() ->
			{
				if (now != asked)
				{
					return;
				}
				saving = false;
				page.prefsSaved = true;
				saved = kept;
				if (draft.equals(sent))
				{
					draft = kept.copy();
				}
				say(unsaved() ? "Not saved yet." : "Saved.");
				onChange.run();
			}),
			error -> SwingUtilities.invokeLater(() ->
			{
				if (now == asked)
				{
					saving = false;
					say(error);
				}
			}));
	}

	private void changed()
	{
		if (!saving)
		{
			say(unsaved() ? "Not saved yet." : "");
		}
		onChange.run();
	}

	private void say(String text)
	{
		note = text;
		Brand.setWrapped(message, text);
		message.setVisible(!text.isEmpty());
		save.setVisible(page != null);
		// Someone new has nothing saved, so the defaults shown are theirs to save too.
		save.setEnabled(page != null && !saving && (unsaved() || !page.prefsSaved));
		revalidate();
		repaint();
	}

	/** Everything again, in the current colours, at the place it was scrolled to. */
	void redraw()
	{
		removeAll();
		setBackground(Brand.BG_TILE);

		// Outside what scrolls, as Save is, so the way back is in reach from anywhere in the list.
		final JButton back = Brand.button("< Back to board", Brand.TEXT_BRIGHT);
		back.setFont(Brand.bold(14f));
		back.addActionListener(e -> onBack.run());
		final JPanel top = new JPanel(new StackLayout(0));
		top.setBackground(Brand.BG_TILE);
		top.setBorder(BorderFactory.createEmptyBorder(0, 0, 6, Brand.SCROLLBAR));
		top.add(back);

		final JPanel body = new JPanel(new StackLayout(6));
		body.setBackground(Brand.BG_TILE);
		body.add(words("Your preferences", Brand.bold(16f), Brand.TEXT_BRIGHT));

		if (page != null)
		{
			body.add(words("They sort the tiles suggested to you on rs-bingo.com and by the Discord bot, on every event. "
				+ "Love and Like move things up, Dislike moves them down, and Never leaves them out.", Brand.TEXT_DIM));

			body.add(tick("Let teammates see what I love and like",
				"So they know who to group up with. They never see what you dislike or won't do.",
				draft.share, on -> draft.share = on));
			body.add(tick("Suggest things I've never done", null, draft.newContent, on -> draft.newContent = on));

			for (Preferences.Kind kind : page.prefCategories)
			{
				body.add(kind(kind));
			}
		}

		save = Brand.button("Save preferences", Brand.TEXT_BRIGHT);
		save.setFont(Brand.bold(14f));
		save.addActionListener(e -> save());
		message = words("", Brand.TEXT_MAIN);

		// Outside what scrolls, so it is always in reach of a long list.
		final JPanel foot = new JPanel(new StackLayout(4));
		foot.setBackground(Brand.BG_TILE);
		foot.setBorder(BorderFactory.createEmptyBorder(6, 0, 6, Brand.SCROLLBAR));
		foot.add(message);
		foot.add(save);

		final int at = scroll == null ? 0 : scroll.getVerticalScrollBar().getValue();
		scroll = RsBingoPanel.scrolling(body);
		add(top, BorderLayout.NORTH);
		add(scroll, BorderLayout.CENTER);
		add(foot, BorderLayout.SOUTH);
		say(note);
		final javax.swing.JScrollPane made = scroll;
		SwingUtilities.invokeLater(() -> made.getVerticalScrollBar().setValue(at));
	}

	private javax.swing.JScrollPane scroll;

	/** A kind's own level, and under it, once unfolded, each boss or skill in it. */
	private JComponent kind(Preferences.Kind kind)
	{
		final JPanel well = new Brand.RoundedPanel(Brand.BG_WELL, Brand.BORDER);
		well.setLayout(new StackLayout(4));
		well.setBorder(BorderFactory.createEmptyBorder(6, Brand.PAD + 2, 6, Brand.PAD + 2));

		final List<Preferences.Method> methods = page.prefMethods.stream()
			.filter(m -> kind.key.equals(m.category)).collect(Collectors.toList());
		final boolean unfolded = open.contains(kind.key);

		final JLabel name = label(kind.label, Brand.TEXT_BRIGHT);
		final JLabel count = label("", Brand.TEXT_DIM);
		final Runnable tally = () ->
		{
			final long set = methods.stream().filter(m -> draft.items.containsKey(m.id)).count();
			count.setText(methods.isEmpty() ? "" : set > 0 ? set + " of " + methods.size() + " set" : String.valueOf(methods.size()));
		};
		tally.run();
		final JPanel head = new JPanel(new BorderLayout(Brand.ROW_GAP, 0));
		head.setOpaque(false);
		head.add(name, BorderLayout.CENTER);
		head.add(count, BorderLayout.EAST);
		if (!methods.isEmpty())
		{
			name.setIcon(new RsBingoPanel.FoldArrow(unfolded));
			name.setIconTextGap(5);
			head.setToolTipText(unfolded ? "Hide the list" : "Rate each one on its own");
			onPress(head, () ->
			{
				if (!open.remove(kind.key))
				{
					open.add(kind.key);
				}
				redraw();
			});
		}
		well.add(head);

		if (kind.hint != null && !kind.hint.isEmpty())
		{
			well.add(words(kind.hint, Brand.TEXT_DIM));
		}
		well.add(new LevelBar(page.prefLevels, draft.kind(kind.key), level ->
		{
			draft.rateKind(kind.key, level);
			changed();
		}));

		if (unfolded)
		{
			final JTextArea how = words("Rate any that are different. The rest follow the buttons above.", Brand.TEXT_DIM);
			how.setBorder(BorderFactory.createEmptyBorder(4, 0, 0, 0));
			well.add(how);
			for (Preferences.Method m : methods)
			{
				well.add(item(m, tally));
			}
		}
		return well;
	}

	private JComponent item(Preferences.Method m, Runnable tally)
	{
		final JLabel clear = label("Clear", Brand.ACCENT);
		clear.setToolTipText("Follow the rest again");
		clear.setVisible(draft.items.containsKey(m.id));

		final LevelBar bar = new LevelBar(page.prefLevels, draft.items.get(m.id), level ->
		{
			draft.rateItem(m.id, level);
			clear.setVisible(true);
			tally.run();
			changed();
		});
		onPress(clear, () ->
		{
			draft.rateItem(m.id, null);
			bar.set(null);
			clear.setVisible(false);
			tally.run();
			changed();
		});

		final JPanel head = new JPanel(new BorderLayout(Brand.ROW_GAP, 0));
		head.setOpaque(false);
		final JLabel name = label(m.label, Brand.TEXT_MAIN);
		name.setToolTipText(Text.escape(m.label));
		head.add(name, BorderLayout.CENTER);
		head.add(clear, BorderLayout.EAST);

		final JPanel row = new JPanel(new StackLayout(2));
		row.setOpaque(false);
		row.setBorder(BorderFactory.createEmptyBorder(4, 0, 0, 0));
		row.add(head);
		row.add(bar);
		return row;
	}

	/** A tick box whose words wrap, and can be pressed too. */
	private JComponent tick(String text, String hint, boolean on, Consumer<Boolean> set)
	{
		final JCheckBox box = new JCheckBox();
		box.setSelected(on);
		box.setOpaque(false);
		box.setBorder(null);
		box.setVerticalAlignment(javax.swing.SwingConstants.TOP);
		box.getAccessibleContext().setAccessibleName(text);
		box.addActionListener(e ->
		{
			set.accept(box.isSelected());
			changed();
		});

		final JPanel words = new JPanel(new StackLayout(1));
		words.setOpaque(false);
		final JTextArea main = words(text, Brand.TEXT_MAIN);
		words.add(main);
		onPress(main, box::doClick);
		if (hint != null)
		{
			final JTextArea under = words(hint, Brand.TEXT_DIM);
			words.add(under);
			onPress(under, box::doClick);
		}

		final int left = box.getPreferredSize().width + 5;
		final JPanel row = new JPanel(null)
		{
			@Override
			public void doLayout()
			{
				words.setBounds(left, 0, getWidth() - left, getHeight());
				box.setBounds(0, 0, left, box.getPreferredSize().height);
			}

			/** The words wrap at what the box leaves them, so they need that width before they can say how tall they are. */
			@Override
			public Dimension getPreferredSize()
			{
				words.setSize((getWidth() > 0 ? getWidth() : Brand.CONTENT_WIDTH) - left, words.getHeight());
				return new Dimension(getWidth(), Math.max(box.getPreferredSize().height, words.getPreferredSize().height));
			}
		};
		row.setOpaque(false);
		row.add(box);
		row.add(words);
		return row;
	}

	private static JTextArea words(String text, java.awt.Color colour)
	{
		return words(text, FontManager.getRunescapeSmallFont(), colour);
	}

	/** Text that wraps. Given a size from the start: with none, it answers for one line however narrow it is. */
	private static JTextArea words(String text, java.awt.Font font, java.awt.Color colour)
	{
		final JTextArea area = Brand.wrapping(font, colour);
		Brand.setWrapped(area, text);
		return area;
	}

	private static JLabel label(String text, java.awt.Color colour)
	{
		final JLabel l = new JLabel();
		l.putClientProperty("html.disable", Boolean.TRUE);
		l.setText(text);
		l.setFont(FontManager.getRunescapeSmallFont());
		l.setForeground(colour);
		return l;
	}

	private static void onPress(JComponent c, Runnable run)
	{
		c.setCursor(new Cursor(Cursor.HAND_CURSOR));
		c.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mousePressed(MouseEvent e)
			{
				run.run();
			}
		});
	}
}
