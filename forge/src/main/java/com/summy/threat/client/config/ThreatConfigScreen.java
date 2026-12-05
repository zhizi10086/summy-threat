package com.summy.threat.client.config;

import com.summy.threat.SummyThreat;
import com.summy.threat.ThreatConfigSession;
import com.summy.threat.ThreatConfigSession.Scope;
import com.summy.threat.client.config.ThreatConfigEntries.Entry;
import com.summy.threat.client.config.ThreatConfigEntries.Group;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

public final class ThreatConfigScreen extends Screen {
	private static final String KEY = "gui.summy_threat.config.";
	private static final int BACKGROUND = 0xFF151A1D;
	private static final int TEXT = 0xFFF1F6F4;
	private static final int MUTED = 0xFFBECFCB;
	private static final int ERROR = 0xFFFFACA2;
	private static final int ROW_GAP = 1;
	private static final int BUTTON_HEIGHT = 21;
	private static final Palette PALETTE = new Palette(0xFF78E6AE, 0xFF202A2E, 0xFF283638, 0xFF294840, 0xFF526D6B);

	private final Screen parent;
	private final ThreatConfigSession session;
	private final List<Group> roots;
	private final List<Group> groups = new ArrayList<>();
	private final List<Entry> entries;
	private final Map<Entry, Draft> drafts = new LinkedHashMap<>();
	private final List<Placement> navigation = new ArrayList<>();
	private final List<Placement> editors = new ArrayList<>();
	private final List<Row> rows = new ArrayList<>();
	private final List<Label> labels = new ArrayList<>();
	private Group selected;
	private EditBox search;
	private Button apply;
	private Button discard;
	private Button resetAll;
	private Button up;
	private List<FormattedCharSequence> breadcrumb = List.of();
	private Component groupTooltip;
	private EnumDropdown dropdown;
	private Scrollbar dragging;
	private boolean narrow;
	private boolean showNavigation;
	private boolean refreshSearch;
	private boolean saving;
	private Component notice;
	private boolean saveFailed;
	private boolean chinese;
	private String query = "";
	private int left, right, top, bodyTop, contentTop, bodyBottom, navWidth, contentLeft;
	private int scroll, navScroll, contentHeight, navHeight;
	private Entry jumpTo;
	private Entry selectedEntry;

	public static Screen open(Minecraft game, Screen parent) {
		Scope scope = game.getSingleplayerServer() != null ? Scope.WORLD
				: game.getConnection() != null ? Scope.REMOTE : Scope.TEMPLATE;
		return new ThreatConfigScreen(parent, ThreatConfigSession.open(scope));
	}

	private ThreatConfigScreen(Screen parent, ThreatConfigSession session) {
		super(tr("title"));
		this.parent = parent;
		this.session = session;
		roots = ThreatConfigEntries.groups();
		for (Group group : roots) collect(group);
		entries = groups.stream().flatMap(group -> group.entries().stream()).toList();
		selected = roots.get(0);
	}

	private void collect(Group group) {
		groups.add(group);
		group.children().forEach(this::collect);
	}

	@Override
	protected void init() {
		closeDropdown(false);
		navigation.clear();
		editors.clear();
		rows.clear();
		labels.clear();
		refreshSearch = false;
		chinese = minecraft.getLanguageManager().getSelected().startsWith("zh_");
		int panelWidth = Math.min(920, width - 16);
		left = (width - panelWidth) / 2;
		right = left + panelWidth;
		top = Math.max(7, (height - 550) / 2);
		narrow = panelWidth < 440;
		navWidth = narrow ? panelWidth : Math.max(126, Math.min(178, panelWidth / 3));
		bodyTop = top + 57;
		bodyBottom = height - top - 46;
		dragging = null;
		contentLeft = narrow ? left : left + navWidth + 7;

		int navButton = narrow ? buttonWidth(tr("categories")) : 0;
		if (narrow) {
			addRenderableWidget(button(left + 1, top + 30, navButton, tr("categories"), Kind.NORMAL, b -> {
				showNavigation = !showNavigation;
				rebuildWidgets();
			}));
		}
		int searchLeft = left + 1 + (narrow ? navButton + 6 : 0);
		int clearWidth = buttonWidth(tr("clear_search"));
		search = addRenderableWidget(new EditBox(font, searchLeft, top + 30,
				right - searchLeft - clearWidth - 5, BUTTON_HEIGHT, tr("search")));
		search.setMaxLength(160);
		search.setHint(tr("search"));
		search.setValue(query);
		search.setResponder(value -> {
			query = value;
			selectedEntry = null;
			showNavigation = false;
			refreshSearch = true;
		});
		addRenderableWidget(button(right - clearWidth, top + 30, clearWidth, tr("clear_search"), Kind.NORMAL, b -> {
			search.setValue("");
			setFocused(search);
		}));

		int upWidth = buttonWidth(tr("up"));
		up = addRenderableWidget(button(right - upWidth - 9, bodyTop + 4, upWidth, tr("up"), Kind.NORMAL,
				b -> open(parentOf(selected), null)));
		if (!narrow || showNavigation) buildNavigation();
		buildContent();

		int applyWidth = buttonWidth(tr("apply"));
		int discardWidth = buttonWidth(tr("discard"));
		apply = addRenderableWidget(button(right - applyWidth, height - top - BUTTON_HEIGHT, applyWidth,
				tr("apply"), Kind.PRIMARY, b -> applyChanges()));
		discard = addRenderableWidget(button(apply.getX() - discardWidth - 6, apply.getY(), discardWidth,
				tr("discard"), Kind.NORMAL, b -> {
					drafts.clear();
					notice = tr("discarded");
					saveFailed = false;
					rebuildWidgets();
				}));
		int backWidth = buttonWidth(tr("back"));
		addRenderableWidget(button(left + 1, apply.getY(), backWidth, tr("back"), Kind.NORMAL, b -> onClose()));
		resetAll = addRenderableWidget(button(left + backWidth + 7, apply.getY(), buttonWidth(tr("reset_all")),
				tr("reset_all"), Kind.NORMAL, b -> confirmResetAll()));
		updateButtons();
	}

	private void buildNavigation() {
		if (narrow) {
			int columnWidth = (navWidth - 18) / 2;
			for (int i = 0; i < roots.size(); i++) {
				Group group = roots.get(i);
				Kind kind = selected.path().get(0).equals(group.path().get(0)) ? Kind.PRIMARY : Kind.NORMAL;
				Button button = new ThemedButton(left + 4 + i % 2 * (columnWidth + 4), 0, columnWidth,
						groupTitle(group), b -> open(group, null), kind, true, icon(group.path().get(0)), 19);
				place(navigation, button, 1 + i / 2 * 21, true);
			}
			navHeight = ((roots.size() + 1) / 2) * 21;
			navScroll = 0;
			updatePlacements(navigation, navScroll);
			return;
		}
		int y = 3;
		for (Group group : roots) {
			Kind kind = selected.path().get(0).equals(group.path().get(0)) ? Kind.PRIMARY : Kind.NORMAL;
			Button button = new ThemedButton(left + 4, 0, navWidth - 14, groupTitle(group),
					b -> open(group, null), kind, true, icon(group.path().get(0)));
			button.setTooltip(Tooltip.create(groupTitle(group)));
			place(navigation, button, y, true);
			y += BUTTON_HEIGHT + 3;
		}
		navHeight = y;
		navScroll = Mth.clamp(navScroll, 0, maxScroll(navHeight, bodyTop));
		updatePlacements(navigation, navScroll);
	}

	private void buildContent() {
		closeDropdown(false);
		for (Placement item : editors) {
			if (getFocused() == item.widget()) setFocused(null);
			removeWidget(item.widget());
		}
		editors.clear();
		rows.clear();
		labels.clear();
		int y = 5;
		int textLeft = contentLeft + 10;
		int bodyWidth = right - contentLeft - 22;
		up.visible = query.isBlank() && selected.path().size() > 1 && !(narrow && showNavigation);
		breadcrumb = query.isBlank() ? font.split(breadcrumb(selected.path()),
				Math.max(1, bodyWidth - (up.visible ? up.getWidth() + 4 : 0))) : List.of();
		contentTop = breadcrumb.isEmpty() ? bodyTop : bodyTop + 9
				+ Math.max(up.visible ? BUTTON_HEIGHT : 0, breadcrumb.size() * (font.lineHeight + 1));
		groupTooltip = null;
		if (query.isBlank()) {
			Component description = playerDescription(selected.translation(), selected.comment());
			if (description != null) {
				if (selected.children().isEmpty()) groupTooltip = description;
				else y = label(textLeft, y, description, bodyWidth, MUTED) + 8;
			}
			for (Entry entry : selected.entries()) y = addEntry(entry, y, bodyWidth);
			if (!selected.entries().isEmpty() && !selected.children().isEmpty()) y += 4;
			for (Group child : selected.children()) {
				Component title = groupTitle(child);
				Button link = new ThemedButton(textLeft, 0, bodyWidth, title,
						b -> open(child, null), Kind.NORMAL, true, ItemStack.EMPTY);
				place(editors, link, y, true);
				y += BUTTON_HEIGHT + 4;
			}
		} else {
			String[] words = query.toLowerCase(Locale.ROOT).strip().split("\\s+");
			List<Entry> results = groups.stream().flatMap(g -> g.entries().stream())
					.filter(entry -> matches(entry, words)).toList();
			y = label(textLeft, y, tr("result_count", results.size()), bodyWidth, PALETTE.accent()) + 5;
			for (Entry entry : results) y = addResult(entry, y, bodyWidth);
		}
		contentHeight = y + 5;
		if (jumpTo != null) {
			for (Row row : rows) {
				if (row.entry().equals(jumpTo)) {
					scroll = row.y() - 5;
					break;
				}
			}
			jumpTo = null;
		}
		scroll = Mth.clamp(scroll, 0, maxScroll(contentHeight, contentTop));
		updatePlacements(editors, scroll);
		if (narrow && showNavigation) {
			for (Placement item : editors) item.widget().visible = false;
		}
	}

	private int addEntry(Entry entry, int y, int bodyWidth) {
		int x = contentLeft + 10;
		int inner = x + 8;
		Object current = displayValue(entry);
		int controlWidth = Math.max(88, buttonWidth(tr("on")) + 10);
		int resetWidth = Math.max(buttonWidth(tr("reset")), buttonWidth(tr("at_default")));
		int available = bodyWidth - 16;
		if (current instanceof Enum<?> option) {
			for (Enum<?> choice : option.getDeclaringClass().getEnumConstants()) {
				controlWidth = Math.max(controlWidth, buttonWidth(dropdownLabel(choice)));
			}
			controlWidth = Math.min(controlWidth, Math.max(1, available - resetWidth - 5));
		}
		int titleWidth = available - controlWidth - resetWidth - 13;
		boolean stacked = titleWidth < 105;
		if (stacked) titleWidth = available;
		List<FormattedCharSequence> lines = font.split(settingTitle(entry), titleWidth);
		int lineSpacing = font.lineHeight + 2;
		int textHeight = lines.size() * lineSpacing - 2;
		int rowHeight = (stacked ? textHeight + BUTTON_HEIGHT + 3 : Math.max(textHeight, BUTTON_HEIGHT)) + 4;
		int textY = y + (stacked ? 2 : (rowHeight - textHeight) / 2);
		for (FormattedCharSequence line : lines) {
			labels.add(new Label(inner, textY, line, TEXT));
			textY += lineSpacing;
		}
		int editY = y + (stacked ? textHeight + 5 : (rowHeight - BUTTON_HEIGHT) / 2);
		int resetX = x + bodyWidth - 8 - resetWidth;
		int controlX = stacked ? inner : resetX - 5 - controlWidth;

		AbstractWidget control;
		if (current instanceof Boolean enabled) {
			control = button(controlX, 0, controlWidth, tr(enabled ? "on" : "off"),
					enabled ? Kind.SELECTED : Kind.NORMAL, b -> {
						boolean value = !Boolean.TRUE.equals(displayValue(entry));
						stage(entry, new Draft(null, value));
						b.setMessage(tr(value ? "on" : "off"));
						((ThemedButton) b).kind = value ? Kind.SELECTED : Kind.NORMAL;
					});
		} else if (current instanceof List<?> list) {
			control = button(controlX, 0, controlWidth, tr("list_count", list.size()), Kind.NORMAL,
					b -> minecraft.setScreen(new ListEditor(this, entry, listText((List<?>) displayValue(entry)))));
		} else if (current instanceof Enum<?> option) {
			var options = java.util.Arrays.stream(option.getDeclaringClass().getEnumConstants())
					.filter(entry::accepts).toList();
			control = button(controlX, 0, controlWidth, dropdownLabel(option), Kind.NORMAL,
					b -> dropdown = new EnumDropdown(entry, b, options));
		} else {
			EditBox field = new EditBox(font, controlX + 1, 0, controlWidth - 1, BUTTON_HEIGHT, entryTitle(entry));
			field.setMaxLength(current instanceof Number ? 40 : 320);
			field.setEditable(editable() && !saving);
			Draft pending = drafts.get(entry);
			field.setValue(pending != null && pending.text() != null ? pending.text() : String.valueOf(current));
			field.setResponder(value -> {
				Object parsed = entry.parseText(value);
				field.setTextColor(parsed == null ? ERROR : TEXT);
				stage(entry, new Draft(value, parsed));
			});
			field.setTextColor(invalid(entry) ? ERROR : TEXT);
			control = field;
		}
		if (control instanceof ThemedButton button) button.narrationContext = entryTitle(entry);
		control.setTooltip(Tooltip.create(entryDetails(entry)));
		place(editors, control, editY, editable());

		ThemedButton reset = button(resetX, 0, resetWidth, tr("at_default"), Kind.QUIET, b -> {
			stage(entry, new Draft(null, entry.spec().getDefault()));
			rebuildWidgets();
		});
		reset.narrationContext = entryTitle(entry);
		reset.setTooltip(Tooltip.create(tr("default_value", formattedValue(entry.spec().getDefault()))));
		place(editors, reset, editY, editable());

		rows.add(new Row(entry, control, reset, y, rowHeight, x, bodyWidth, inner + titleWidth,
				stacked ? editY : y + rowHeight));
		return y + rowHeight + ROW_GAP;
	}

	private int addResult(Entry entry, int y, int bodyWidth) {
		int x = contentLeft + 10;
		List<String> path = entry.path().subList(0, entry.path().size() - 1);
		Group group = findGroup(path);
		Button result = new ThemedButton(x, 0, bodyWidth, entryTitle(entry), b -> open(group, entry),
				Kind.NORMAL, true, ItemStack.EMPTY);
		result.setTooltip(Tooltip.create(entryDetails(entry)));
		place(editors, result, y, true);
		return label(x + 5, y + BUTTON_HEIGHT + 3, breadcrumb(path), bodyWidth - 10, MUTED) + 7;
	}

	private boolean matches(Entry entry, String[] words) {
		String corpus = (entryTitle(entry).getString() + " " + entry.key() + " "
				+ breadcrumb(entry.path().subList(0, entry.path().size() - 1)).getString()).toLowerCase(Locale.ROOT);
		for (String word : words) if (!corpus.contains(word)) return false;
		return true;
	}

	private int label(int x, int y, Component text, int available, int color) {
		for (FormattedCharSequence line : font.split(text, Math.max(1, available))) {
			labels.add(new Label(x, y, line, color));
			y += font.lineHeight + 2;
		}
		return y;
	}

	private void place(List<Placement> items, AbstractWidget widget, int y, boolean enabled) {
		widget.active = enabled && !saving;
		items.add(new Placement(addRenderableWidget(widget), y));
	}

	private void updatePlacements(List<Placement> items, int offset) {
		int top = items == navigation ? bodyTop : contentTop;
		for (Placement item : items) {
			AbstractWidget widget = item.widget();
			int y = top + item.y() - offset;
			widget.setY(y);
			widget.visible = y >= top && y + widget.getHeight() <= bodyBottom;
			if (!widget.visible && getFocused() == widget) setFocused(null);
		}
	}

	private Group parentOf(Group group) {
		List<String> path = group.path().subList(0, group.path().size() - 1);
		return findGroup(path);
	}

	private Group findGroup(List<String> path) {
		return groups.stream().filter(g -> g.path().equals(path)).findFirst().orElseThrow();
	}

	private void open(Group group, Entry entry) {
		if (!group.path().get(0).equals(selected.path().get(0))) navScroll = 0;
		selected = group;
		showNavigation = false;
		scroll = 0;
		query = "";
		jumpTo = entry;
		selectedEntry = entry;
		rebuildWidgets();
	}

	@Override
	public void setFocused(GuiEventListener focus) {
		super.setFocused(focus);
		if (focus == null) return;
		for (Row row : rows) {
			if (row.control() == focus || row.reset() == focus) {
				selectedEntry = row.entry();
				break;
			}
		}
	}

	private Object displayValue(Entry entry) {
		Draft draft = drafts.get(entry);
		return draft != null && draft.value() != null ? draft.value() : session.current(entry.path());
	}

	private boolean invalid(Entry entry) {
		Draft draft = drafts.get(entry);
		return draft != null && draft.value() == null;
	}

	private void stage(Entry entry, Draft draft) {
		selectedEntry = entry;
		if (Objects.equals(session.current(entry.path()), draft.value())) drafts.remove(entry);
		else drafts.put(entry, draft);
		notice = null;
		saveFailed = false;
		updateButtons();
	}

	private void closeDropdown(boolean returnFocus) {
		if (dropdown == null) return;
		EnumDropdown closing = dropdown;
		dropdown = null;
		if (closing.choices.contains(getFocused())) setFocused(null);
		closing.choices.forEach(this::removeWidget);
		if (returnFocus) setFocused(closing.trigger);
	}

	private boolean editable() {
		return switch (session.scope()) {
			case TEMPLATE -> minecraft.getConnection() == null && minecraft.getSingleplayerServer() == null;
			case WORLD -> minecraft.getSingleplayerServer() != null;
			default -> false;
		};
	}

	private void updateButtons() {
		if (apply == null || discard == null || resetAll == null) return;
		boolean canEdit = editable() && !saving;
		boolean valid = drafts.values().stream().noneMatch(draft -> draft.value() == null);
		apply.active = canEdit && !drafts.isEmpty() && valid;
		discard.active = !saving && !drafts.isEmpty();
		resetAll.active = canEdit && entries.stream().anyMatch(this::canReset);
		for (Row row : rows) {
			boolean changed = canReset(row.entry());
			row.reset().active = canEdit && changed;
			row.reset().setMessage(tr(changed ? "reset" : "at_default"));
			row.reset().kind = changed ? Kind.SELECTED : Kind.QUIET;
			if (!row.reset().active && getFocused() == row.reset()) setFocused(null);
		}
		if (!valid) apply.setTooltip(Tooltip.create(tr("invalid_drafts")));
		else apply.setTooltip(null);
	}

	private boolean canReset(Entry entry) {
		return invalid(entry) || !Objects.equals(displayValue(entry), entry.spec().getDefault());
	}

	private void confirmResetAll() {
		if (!resetAll.active) return;
		minecraft.setScreen(new ConfirmScreen(confirmed -> {
			if (confirmed && editable() && !saving) {
				// 重新生成默认值草稿，直接丢弃旧草稿中的改动和无效输入。
				drafts.clear();
				for (Entry entry : entries) {
					Object defaultValue = entry.spec().getDefault();
					if (!Objects.equals(defaultValue, session.current(entry.path()))) {
						drafts.put(entry, new Draft(null, defaultValue));
					}
				}
				saveFailed = false;
				notice = drafts.isEmpty() ? tr("all_defaults") : null;
			}
			minecraft.setScreen(this);
		}, tr("reset_all_title"), tr("reset_all_message"), tr("reset_all_confirm"), tr("cancel")));
	}

	private void applyChanges() {
		if (!apply.active) return;
		var game = minecraft;
		Map<List<String>, Object> updates = new LinkedHashMap<>();
		drafts.forEach((entry, draft) -> updates.put(entry.path(), draft.value()));
		saving = true;
		rebuildWidgets();
		Runnable save = () -> {
			boolean success;
			try {
				session.apply(updates);
				success = true;
			} catch (RuntimeException failure) {
				SummyThreat.LOGGER.error("Failed to save ST settings", failure);
				success = false;
			}
			boolean saved = success;
			game.execute(() -> {
				saving = false;
				saveFailed = !saved;
				if (saved) drafts.clear();
				notice = tr(saved ? "saved" : "save_failed");
				if (game.screen == this) rebuildWidgets();
			});
		};
		// 单人世界运行中由集成服务端写入，下一次游戏结算就能读取新值。
		var server = game.getSingleplayerServer();
		if (server == null) save.run();
		else server.execute(save);
	}

	@Override
	public void tick() {
		if (refreshSearch) {
			refreshSearch = false;
			scroll = 0;
			if (narrow) {
				for (Placement item : navigation) removeWidget(item.widget());
				navigation.clear();
			}
			buildContent();
			updateButtons();
		}
	}

	@Override
	public void onClose() {
		if (saving) return;
		if (drafts.isEmpty()) {
			minecraft.setScreen(parent);
		} else {
			minecraft.setScreen(new ConfirmScreen(discarded -> minecraft.setScreen(discarded ? parent : this),
					tr("confirm_title"), tr("confirm_message"), tr("discard"), tr("continue_editing")));
		}
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (dropdown != null) {
			switch (keyCode) {
				case GLFW.GLFW_KEY_ESCAPE -> closeDropdown(true);
				case GLFW.GLFW_KEY_UP -> dropdown.move(-1);
				case GLFW.GLFW_KEY_DOWN -> dropdown.move(1);
				case GLFW.GLFW_KEY_TAB -> dropdown.move(hasShiftDown() ? -1 : 1);
				case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_SPACE -> dropdown.choose(dropdown.focus);
				default -> { return false; }
			}
			return true;
		}
		if (hasControlDown() && keyCode == GLFW.GLFW_KEY_F) {
			setFocused(search);
			return true;
		}
		if (getFocused() != search && (keyCode == GLFW.GLFW_KEY_PAGE_UP || keyCode == GLFW.GLFW_KEY_PAGE_DOWN)) {
			moveScroll(narrow && showNavigation || navigation.stream().anyMatch(item -> item.widget() == getFocused()),
					(keyCode == GLFW.GLFW_KEY_PAGE_UP ? -1 : 1) * Math.max(20, bodyBottom - bodyTop - 15));
			return true;
		}
		boolean handled = super.keyPressed(keyCode, scanCode, modifiers);
		if (dropdown != null) dropdown.focusChoice(dropdown.focus);
		return handled;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double vertical) {
		if (dropdown != null) {
			if (vertical != 0 && dropdown.contains(mouseX, mouseY) && dropdown.maxOffset() > 0) {
				dropdown.scroll(vertical > 0 ? -1 : 1);
			}
			return true;
		}
		if (mouseX < left || mouseX >= right || mouseY < bodyTop || mouseY >= bodyBottom || vertical == 0) return false;
		return moveScroll(showNavigation || (!narrow && mouseX < contentLeft), (int) Math.round(-vertical * 28));
	}

	private boolean moveScroll(boolean nav, int amount) {
		if (nav) {
			int previous = navScroll;
			navScroll = Mth.clamp(navScroll + amount, 0, maxScroll(navHeight, bodyTop));
			updatePlacements(navigation, navScroll);
			return navScroll != previous;
		}
		int previous = scroll;
		scroll = Mth.clamp(scroll + amount, 0, maxScroll(contentHeight, contentTop));
		updatePlacements(editors, scroll);
		return scroll != previous;
	}

	private int maxScroll(int size, int top) {
		return Math.max(0, size - (bodyBottom - top));
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (dropdown != null) {
			if (button == 0) {
				// 点在菜单外只收起菜单，避免穿透到重置、应用或其他设置。
				for (ThemedButton choice : dropdown.choices) {
					if (choice.mouseClicked(mouseX, mouseY, button)) return true;
				}
				closeDropdown(true);
			}
			return true;
		}
		if (button == 0) {
			Scrollbar track = scrollbarAt(mouseX, mouseY);
			if (track != null) {
				dragging = track;
				dragScrollbar(mouseY);
				return true;
			}
		}
		boolean handled = super.mouseClicked(mouseX, mouseY, button);
		if (dropdown != null) dropdown.focusChoice(dropdown.focus);
		return handled;
	}

	@Override
	public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
		if (button == 0 && dragging != null) {
			dragScrollbar(mouseY);
			return true;
		}
		return super.mouseDragged(mouseX, mouseY, button, dx, dy);
	}

	@Override
	public boolean mouseReleased(double mouseX, double mouseY, int button) {
		if (button == 0 && dragging != null) {
			dragging = null;
			return true;
		}
		return super.mouseReleased(mouseX, mouseY, button);
	}

	private Scrollbar scrollbarAt(double x, double y) {
		if ((!narrow || showNavigation) && x >= left + navWidth - 9 && x < left + navWidth
				&& y >= bodyTop && y < bodyBottom && maxScroll(navHeight, bodyTop) > 0) {
			return new Scrollbar(true, bodyTop, navHeight, navScroll);
		}
		if (!(narrow && showNavigation) && x >= right - 9 && x < right
				&& y >= contentTop && y < bodyBottom && maxScroll(contentHeight, contentTop) > 0) {
			return new Scrollbar(false, contentTop, contentHeight, scroll);
		}
		return null;
	}

	private void dragScrollbar(double y) {
		int viewport = bodyBottom - dragging.top();
		int thumb = scrollbarThumb(viewport, dragging.total());
		double ratio = (y - dragging.top() - thumb / 2.0) / Math.max(1, viewport - thumb);
		int position = (int) Math.round(ratio * maxScroll(dragging.total(), dragging.top()));
		moveScroll(dragging.navigation(), position - (dragging.navigation() ? navScroll : scroll));
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		graphics.fill(0, 0, width, height, BACKGROUND);
		graphics.fill(left, top + 1, right, top + 3, PALETTE.accent());
		graphics.drawString(font, title, left + 2, top + 11, TEXT);
		Component scope = scopeLabel();
		int scopeX = right - font.width(scope) - 2;
		if (scopeX > left + font.width(title) + 12) graphics.drawString(font, scope, scopeX, top + 11, MUTED);
		boolean drawer = narrow && showNavigation;
		Component tooltip = null;
		if (!narrow || drawer) {
			graphics.fill(left, bodyTop, left + navWidth, bodyBottom, PALETTE.panel());
			scrollbar(graphics, left + navWidth - 6, new Scrollbar(true, bodyTop, navHeight, navScroll));
		}
		if (!drawer) {
			graphics.fill(contentLeft, bodyTop, right, bodyBottom, PALETTE.panel());
			int crumbY = bodyTop + 8;
			for (FormattedCharSequence line : breadcrumb) {
				graphics.drawString(font, line, contentLeft + 10, crumbY, PALETTE.accent(), false);
				crumbY += font.lineHeight + 1;
			}
			if (!breadcrumb.isEmpty()) {
				graphics.fill(contentLeft + 7, contentTop - 2, right - 8, contentTop - 1, PALETTE.edge());
				if (mouseX >= contentLeft + 10 && mouseX < (up.visible ? up.getX() - 4 : right - 9)
						&& mouseY >= bodyTop && mouseY < contentTop) tooltip = groupTooltip;
			}
			graphics.enableScissor(contentLeft, contentTop, right, bodyBottom);
			for (Row row : rows) {
				int y = contentTop + row.y() - scroll;
				if (y + row.height() < contentTop || y > bodyBottom) continue;
				boolean selected = row.entry().equals(selectedEntry);
				int rowRight = row.x() + row.width();
				int rowBottom = y + row.height();
				graphics.fill(row.x(), y, rowRight, rowBottom, selected ? PALETTE.selected() : PALETTE.row());
				if (selected) {
					graphics.renderOutline(row.x(), y, row.width(), row.height(), PALETTE.accent());
				}
				if (drafts.containsKey(row.entry())) {
					int edge = selected ? row.x() + 1 : row.x();
					graphics.fill(edge, y + 1, edge + 2, rowBottom - 1, invalid(row.entry()) ? ERROR : PALETTE.accent());
				}
				if (mouseX >= row.x() && mouseX < row.titleRight() && mouseY >= Math.max(y, contentTop)
						&& mouseY < bodyBottom && mouseY < contentTop + row.titleBottom() - scroll) {
					tooltip = entryDetails(row.entry());
				}
			}
			for (Label label : labels) {
				int y = contentTop + label.y() - scroll;
				if (y + font.lineHeight >= contentTop && y <= bodyBottom) {
					graphics.drawString(font, label.text(), label.x(), y, label.color(), false);
				}
			}
			graphics.disableScissor();
			scrollbar(graphics, right - 6, new Scrollbar(false, contentTop, contentHeight, scroll));
		}
		drawStatus(graphics);
		if (dropdown == null) {
			super.render(graphics, mouseX, mouseY, partialTick);
			if (tooltip != null) setTooltipForNextRenderPass(font.split(tooltip, Math.min(250, right - left - 16)));
		} else {
			super.render(graphics, -1, -1, partialTick);
			dropdown.render(graphics, mouseX, mouseY, partialTick);
		}
	}

	private static int scrollbarThumb(int viewport, int total) {
		return Math.min(viewport, Math.max(9, viewport * viewport / total));
	}

	private void scrollbar(GuiGraphics graphics, int x, Scrollbar track) {
		int viewport = bodyBottom - track.top();
		if (track.total() <= viewport || viewport < 1) return;
		int thumb = scrollbarThumb(viewport, track.total());
		int y = track.top() + track.position() * (viewport - thumb) / (track.total() - viewport);
		graphics.fill(x, track.top() + 1, x + 3, bodyBottom - 1, PALETTE.edge());
		graphics.fill(x, y, x + 3, y + thumb, PALETTE.accent());
	}

	private void drawStatus(GuiGraphics graphics) {
		long invalidCount = drafts.values().stream().filter(draft -> draft.value() == null).count();
		Component status;
		if (saving) status = tr("saving");
		else if (session.scope() == Scope.UNAVAILABLE) status = tr("unavailable");
		else if (!editable()) status = tr("remote");
		else if (invalidCount > 0) {
			status = tr("invalid_count", invalidCount);
			// 在底栏显示正在编辑的字段范围，避免输入途中改变行高。
			if (selectedEntry != null && invalid(selectedEntry) && !selectedEntry.range().isEmpty()) {
				status = status.copy().append("  ").append(tr("number_range", selectedEntry.range()));
			}
		}
		else if (!drafts.isEmpty()) status = tr("pending_count", drafts.size());
		else status = notice == null ? scopeLabel() : notice;
		int y = bodyBottom + 6;
		for (FormattedCharSequence line : font.split(status, right - left - 4)) {
			graphics.drawString(font, line, left + 2, y, invalidCount > 0 || saveFailed ? ERROR : MUTED, false);
			y += font.lineHeight;
		}
	}

	private static Component description(String translation) {
		String key = translation + ".description";
		return Language.getInstance().has(key) ? Component.translatable(key) : null;
	}

	private Component playerDescription(String translation, String comment) {
		Component translated = description(translation);
		if (translated != null) return translated;
		if (!chinese || comment == null) return null;
		// Loader 会给注释追加默认值与范围，界面改用本地化的提示。
		String text = String.join("\n", comment.lines().map(String::stripLeading).filter(line -> !line.startsWith("Range:")
				&& !line.startsWith("Default:") && !line.startsWith("Allowed Values:")).toList()).strip();
		return text.isBlank() ? null : Component.literal(text);
	}

	private static Component unit(Entry entry) {
		if (!(entry.spec().getDefault() instanceof Number) || entry.spec().getComment() == null) return null;
		String unit = ThreatConfigUnits.fromComment(entry.spec().getComment());
		return unit == null ? null : tr("unit." + unit);
	}

	private static Component settingTitle(Entry entry) {
		Component title = entryTitle(entry);
		Component unit = unit(entry);
		if (unit == null) return title;
		// 译名可能已带单位；只比对后缀，不改变译名、输入的数值或 TOML 注释。
		String name = Normalizer.normalize(title.getString(), Normalizer.Form.NFKC).strip();
		String folded = name.toLowerCase(Locale.ROOT);
		int start = name.lastIndexOf('(');
		String suffix = start >= 0 && name.endsWith(")") ? folded.substring(start + 1, folded.length() - 1).strip() : "";
		String expected = unit.getString().toLowerCase(Locale.ROOT);
		boolean present = suffix.equals(expected) || switch (expected) {
			case "%" -> folded.endsWith(" percent") || folded.endsWith("%") || folded.endsWith("百分比") || suffix.startsWith("% of ");
			case "刻", "ticks" -> suffix.equals("tick") || suffix.equals("ticks") || suffix.equals("刻");
			case "秒", "s" -> List.of("秒", "s", "sec", "second", "seconds").contains(suffix);
			case "格", "blocks" -> suffix.equals("格") || suffix.equals("block") || suffix.equals("blocks");
			case "点", "points" -> suffix.equals("点") || suffix.equals("point") || suffix.equals("points");
			case "倍", "×" -> suffix.equals("倍") || suffix.equals("×") || suffix.equals("x");
			case "百分点", "pp" -> folded.endsWith("百分点") || folded.endsWith(" percentage points")
					|| suffix.equals("pp") || suffix.equals("百分点");
			default -> false;
		};
		if (present) return title;
		return title.copy().append(" (").append(unit).append(")");
	}

	private Component breadcrumb(List<String> path) {
		StringBuilder text = new StringBuilder();
		for (int i = 1; i <= path.size(); i++) {
			if (i > 1) text.append(" / ");
			List<String> prefix = path.subList(0, i);
			text.append(groupTitle(findGroup(prefix)).getString());
		}
		return Component.literal(text.toString());
	}

	private static Component groupTitle(Group group) {
		String title = Component.translatable(group.translation()).getString().replaceFirst("^\\d{2} ", "");
		return Component.literal(title);
	}

	private static Component entryTitle(Entry entry) {
		return Component.translatable(entry.spec().getTranslationKey());
	}

	private Component entryDetails(Entry entry) {
		var detail = Component.empty();
		Component description = playerDescription(entry.spec().getTranslationKey(), entry.spec().getComment());
		if (description != null) detail.append(description).append("\n");
		else {
			Component unit = unit(entry);
			if (unit != null) detail.append(tr("unit_label", unit)).append("\n");
			if (unit != null && unit.getString().equals(tr("unit.ratio").getString())) {
				detail.append(tr("ratio_hint")).append("\n");
			}
		}
		detail.append(tr("default_value", formattedValue(entry.spec().getDefault())));
		if (!entry.range().isEmpty()) detail.append("\n").append(tr("number_range", entry.range()));
		if (!editable() && displayValue(entry) instanceof List<?> list && !list.isEmpty()) {
			detail.append("\n").append(Component.literal(listText(list)));
		}
		return detail.append("\n").append(Component.literal(entry.key()));
	}

	private Component scopeLabel() {
		return tr(switch (session.scope()) {
			case WORLD -> "world";
			case TEMPLATE -> "template";
			case REMOTE -> "remote";
			case UNAVAILABLE -> "unavailable";
		});
	}

	private static Component formattedValue(Object value) {
		if (value instanceof Boolean enabled) return tr(enabled ? "on" : "off");
		if (value instanceof List<?> list) return tr("list_count", list.size());
		if (value instanceof Enum<?> option) return tr("mode." + option.name().toLowerCase(Locale.ROOT));
		return Component.literal(value.toString());
	}

	private static Component dropdownLabel(Enum<?> value) {
		return formattedValue(value).copy().append(" ▾");
	}

	private static String listText(List<?> list) {
		return String.join("\n", list.stream().map(Object::toString).toList());
	}

	private static ItemStack icon(String root) {
		return new ItemStack(switch (root) {
			case "difficulty" -> Items.COMPASS;
			case "generation" -> Items.GRASS_BLOCK;
			case "growth" -> Items.EXPERIENCE_BOTTLE;
			case "defense" -> Items.SHIELD;
			case "skills" -> Items.BLAZE_POWDER;
			case "rewards" -> Items.CHEST;
			case "equipment" -> Items.AMETHYST_SHARD;
			case "potions" -> Items.GLASS_BOTTLE;
			default -> Items.WRITABLE_BOOK;
		});
	}

	private int buttonWidth(Component label) {
		return Math.max(48, font.width(label) + 14);
	}

	private ThemedButton button(int x, int y, int width, Component label, Kind kind, Button.OnPress action) {
		return new ThemedButton(x, y, width, label, action, kind, false, ItemStack.EMPTY);
	}

	private static Component tr(String key, Object... arguments) {
		return Component.translatable(KEY + key, arguments);
	}

	private record Palette(int accent, int panel, int row, int selected, int edge) {
	}

	private record Draft(String text, Object value) {
	}

	private record Placement(AbstractWidget widget, int y) {
	}

	private record Row(Entry entry, AbstractWidget control, ThemedButton reset, int y, int height, int x, int width,
					   int titleRight, int titleBottom) {
	}

	private record Scrollbar(boolean navigation, int top, int total, int position) {
	}

	private record Label(int x, int y, FormattedCharSequence text, int color) {
	}

	private enum Kind {
		NORMAL, SELECTED, PRIMARY, QUIET
	}

	private final class EnumDropdown {
		private static final int GAP = 2;
		private final Entry entry;
		private final Button trigger;
		private final List<? extends Enum<?>> options;
		private final List<ThemedButton> choices = new ArrayList<>();
		private final int x, y, menuWidth, visibleCount;
		private int focus, offset;

		private EnumDropdown(Entry entry, Button trigger, List<? extends Enum<?>> options) {
			this.entry = entry;
			this.trigger = trigger;
			this.options = options;
			int inset = 4;
			visibleCount = Math.min(options.size(), Math.max(1, (height - 2 * inset) / BUTTON_HEIGHT));
			int menuHeight = visibleCount * BUTTON_HEIGHT;
			int desiredWidth = options.stream().map(ThreatConfigScreen::formattedValue)
					.mapToInt(ThreatConfigScreen.this::buttonWidth).max().orElse(0);
			menuWidth = Math.min(width - 2 * inset, Math.max(trigger.getWidth(), desiredWidth));
			x = Mth.clamp(trigger.getX() + trigger.getWidth() - menuWidth, inset, width - menuWidth - inset);
			int below = trigger.getY() + trigger.getHeight() + GAP;
			int above = trigger.getY() - GAP - menuHeight;
			y = below + menuHeight <= height - inset ? below : above >= inset ? above : height - inset - menuHeight;
			focus = Math.max(0, options.indexOf(displayValue(entry)));
			for (int i = 0; i < options.size(); i++) {
				int index = i;
				var choice = new ThemedButton(x, 0, menuWidth, formattedValue(options.get(i)), b -> choose(index),
						i == focus ? Kind.PRIMARY : Kind.NORMAL, true, ItemStack.EMPTY);
				choice.narrationContext = entryTitle(entry);
				choices.add(addWidget(choice));
			}
		}

		private int maxOffset() {
			return options.size() - visibleCount;
		}

		private boolean contains(double mouseX, double mouseY) {
			return mouseX >= x && mouseX < x + menuWidth && mouseY >= y && mouseY < y + visibleCount * BUTTON_HEIGHT;
		}

		private void focusChoice(int index) {
			focus = index;
			offset = Mth.clamp(offset, Math.max(0, index - visibleCount + 1), Math.min(index, maxOffset()));
			for (int i = 0; i < choices.size(); i++) {
				ThemedButton choice = choices.get(i);
				choice.setY(y + (i - offset) * BUTTON_HEIGHT);
				choice.visible = i >= offset && i < offset + visibleCount;
			}
			setFocused(choices.get(focus));
		}

		private void move(int amount) {
			focusChoice(Math.floorMod(focus + amount, options.size()));
		}

		private void scroll(int amount) {
			offset = Mth.clamp(offset + amount, 0, maxOffset());
			focusChoice(Mth.clamp(focus, offset, offset + visibleCount - 1));
		}

		private void choose(int index) {
			Enum<?> choice = options.get(index);
			stage(entry, new Draft(null, choice));
			trigger.setMessage(dropdownLabel(choice));
			closeDropdown(true);
		}

		private void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
			// 输入框文字自带深度偏移，菜单整体抬高才能盖住后方控件的文字。
			graphics.pose().pushPose();
			graphics.pose().translate(0, 0, 200);
			graphics.fill(x - 2, y - 2, x + menuWidth + 2, y + visibleCount * BUTTON_HEIGHT + 2, BACKGROUND);
			for (ThemedButton choice : choices) choice.render(graphics, mouseX, mouseY, partialTick);
			graphics.pose().popPose();
		}
	}

	private final class ThemedButton extends Button {
		private Kind kind;
		private Component narrationContext;
		private final boolean alignLeft;
		private final ItemStack icon;

		private ThemedButton(int x, int y, int width, Component label, OnPress action,
							 Kind kind, boolean alignLeft, ItemStack icon) {
			this(x, y, width, label, action, kind, alignLeft, icon, BUTTON_HEIGHT);
		}

		private ThemedButton(int x, int y, int width, Component label, OnPress action,
							 Kind kind, boolean alignLeft, ItemStack icon, int height) {
			super(Button.builder(label, action).bounds(x, y, width, height));
			this.kind = kind;
			this.alignLeft = alignLeft;
			this.icon = icon;
		}

		@Override
		protected MutableComponent createNarrationMessage() {
			if (narrationContext == null) return super.createNarrationMessage();
			return wrapDefaultNarrationMessage(Component.empty().append(narrationContext).append(", ").append(getMessage()));
		}

		@Override
		protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
			int x = getX(), y = getY();
			boolean highlighted = isHoveredOrFocused() || kind != Kind.NORMAL;
			int border = (isHoveredOrFocused() && active) || kind == Kind.SELECTED ? PALETTE.accent() : PALETTE.edge();
			boolean primary = active && kind == Kind.PRIMARY;
			int fill = primary ? PALETTE.accent() : highlighted && active ? PALETTE.selected() : PALETTE.row();
			int color = primary ? BACKGROUND : active ? TEXT : MUTED;
			if (kind == Kind.QUIET) {
				graphics.drawCenteredString(font, getMessage(), x + getWidth() / 2, y + (getHeight() - 8) / 2, color);
				return;
			}
			graphics.fill(x, y, x + getWidth(), y + getHeight(), border);
			graphics.fill(x + 1, y + 1, x + getWidth() - 1, y + getHeight() - 1, fill);
			int indent = icon.isEmpty() ? 6 : 25;
			if (!icon.isEmpty()) graphics.renderItem(icon, x + 4, y + (getHeight() - 16) / 2);
			if (alignLeft && font.width(getMessage()) <= getWidth() - indent - 5) {
				graphics.drawString(font, getMessage(), x + indent, y + (getHeight() - 8) / 2, color, false);
			} else {
				renderScrollingString(graphics, font, getMessage(), x + indent, y,
						x + getWidth() - 5, y + getHeight(), color);
			}
		}
	}

	private static final class ListEditor extends Screen {
		private final ThreatConfigScreen owner;
		private final Entry entry;
		private final String original;
		private String text;
		private final Component hint;
		private int x, y, panelWidth;

		private ListEditor(ThreatConfigScreen owner, Entry entry, String text) {
			super(entryTitle(entry));
			this.owner = owner;
			this.entry = entry;
			this.original = text;
			this.text = text;
			this.hint = tr("list_hint", entry.key().endsWith(".entity_overrides")
					? "cataclysm:the_harbinger,,35000,0.15,12" : "minecraft:zombie");
		}

		@Override
		protected void init() {
			panelWidth = Math.min(510, width - 24);
			x = (width - panelWidth) / 2;
			y = Math.max(9, (height - 335) / 2);
			int topOfInput = y + 23 + font.split(hint, panelWidth - 6).size() * (font.lineHeight + 2);
			MultiLineEditBox input = addRenderableWidget(new MultiLineEditBox(font, x, topOfInput,
					panelWidth, Math.max(25, height - y - topOfInput - 40), Component.empty(), title));
			input.setValue(text);
			input.active = owner.editable();
			setInitialFocus(input);
			int apply = owner.buttonWidth(tr("done"));
			Button done = addRenderableWidget(owner.button(x + panelWidth - apply, height - y - BUTTON_HEIGHT,
					apply, tr("done"), Kind.PRIMARY, b -> {
						if (!text.equals(original)) owner.stage(entry, new Draft(null, listValues(text)));
						onClose();
					}));
			input.setValueListener(value -> {
				text = value;
				updateDone(done);
			});
			updateDone(done);
			addRenderableWidget(owner.button(x, height - y - BUTTON_HEIGHT, owner.buttonWidth(tr("cancel")),
					tr("cancel"), Kind.NORMAL, b -> onClose()));
		}

		private void updateDone(Button done) {
			done.active = owner.editable() && entry.accepts(listValues(text));
			done.setTooltip(done.active ? null : Tooltip.create(tr("invalid_list")));
		}

		private static List<String> listValues(String text) {
			return text.lines().map(String::strip).filter(line -> !line.isEmpty()).toList();
		}

		@Override
		public void onClose() {
			minecraft.setScreen(owner);
		}

		@Override
		public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
			graphics.fill(0, 0, width, height, BACKGROUND);
			graphics.drawString(font, title, x, y + 3, TEXT);
			int lineY = y + 17;
			for (FormattedCharSequence line : font.split(hint, panelWidth - 6)) {
				graphics.drawString(font, line, x, lineY, MUTED, false);
				lineY += font.lineHeight + 2;
			}
			super.render(graphics, mouseX, mouseY, partialTick);
		}
	}
}
