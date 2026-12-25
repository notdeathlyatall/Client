package com.nyx.client.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.lwjgl.glfw.GLFW;

import com.nyx.client.NyxClient;
import com.nyx.client.config.ConfigManager;
import com.nyx.client.config.Keybind;
import com.nyx.client.config.NyxConfig;
import com.nyx.client.friends.FriendsManager;
import com.nyx.client.module.Category;
import com.nyx.client.module.Module;
import com.nyx.client.module.ModuleType;
import com.nyx.client.module.Modules;
import com.nyx.client.module.Option;
import com.nyx.client.module.OptionType;
import com.nyx.client.notify.NotificationManager;
import com.nyx.client.theme.ThemeManager;
import com.nyx.client.hud.HudEditorScreen;
import com.nyx.client.hud.HudManager;
import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/**
 * NYX click GUI. Rounded glass window, dark translucent panels, pill switches and
 * soft sliders. Left sidebar = profile and sections. Right side = module cards or
 * the Settings page. All click areas come from the same layout rects, so the look
 * can change without changing how a control is used.
 */
public class ClickGuiScreen extends Screen {
	/* ---------- palette ---------- */

	private final ThemeManager.Palette pal = ThemeManager.palette();
	private String settingsPage = "general";
	private String editingThemeKey = null;
	private String editingThemeText = "";
	private String themeError = null;
	private String draggingThemeSlider = null;
	private double themeScroll = 0;
	private double maxThemeScroll = 0;
	private Rect themeClip = new Rect(0, 0, 0, 0);
	private final List<ThemeHit> themeHits = new ArrayList<>();
	private final List<ThemeHit> settingsTabHits = new ArrayList<>();
	private static final String[][] SETTINGS_TABS = { { "general", "GENERAL" }, { "theme", "THEME" }, { "hud", "HUD" }, { "friends", "FRIENDS" } };
	private final List<ThemeHit> hudHits = new ArrayList<>();
	private final java.util.Set<String> openHudSections = new java.util.HashSet<>();
	private String draggingHudSlider = null;
	private Rect soundRect = new Rect(0, 0, 0, 0);
	private Rect cfgNameRect = new Rect(0, 0, 0, 0);
	private Rect cfgSaveRect = new Rect(0, 0, 0, 0);
	private Rect cfgLoadRect = new Rect(0, 0, 0, 0);
	private boolean editingConfigName = false;
	private String cfgNameText = "";
	private String profileMsg = "";
	private boolean editingFriendAdd = false;
	private String friendAddText = "";
	private String friendsMsg = "";
	private final List<ThemeHit> friendsHits = new ArrayList<>();
	private Rect friendAddRect = new Rect(0, 0, 0, 0);
	private String lastHoverKey = "";
	private boolean hoverReady = false;

	private String hudEditKey = null;
	private String hudEditText = "";
	private static final Map<String, String[][]> HUD_MODES = new LinkedHashMap<>();
	private static final Map<String, double[]> HUD_SLIDERS = new LinkedHashMap<>();
	static {
		HUD_MODES.put("hud.fps.format", new String[][] { { "LABEL_FIRST", "FPS: 240" }, { "LABEL_LAST", "240 FPS" }, { "VALUE_ONLY", "240" } });
		HUD_MODES.put("hud.arraylist.corner", new String[][] { { "TOP_RIGHT", "TOP RIGHT" }, { "TOP_LEFT", "TOP LEFT" }, { "BOTTOM_RIGHT", "BOTTOM RIGHT" }, { "BOTTOM_LEFT", "BOTTOM LEFT" }, { "CUSTOM", "CUSTOM" } });
		HUD_SLIDERS.put("hud.scale", new double[] { 0.5, 2.0, 0.05 });
		HUD_SLIDERS.put("hud.opacity", new double[] { 20, 100, 1 });
		HUD_SLIDERS.put("hud.spacing", new double[] { 0, 8, 1 });
		HUD_SLIDERS.put("hud.fps.interval", new double[] { 1, 40, 1 });
		HUD_SLIDERS.put("hud.arraylist.size", new double[] { 0.5, 1.5, 0.05 });
		HUD_SLIDERS.put("hud.arraylist.gap", new double[] { 0, 6, 1 });
		HUD_SLIDERS.put("hud.arraylist.pad", new double[] { 2, 10, 1 });
		HUD_SLIDERS.put("hud.arraylist.speed", new double[] { 1, 10, 1 });
		HUD_SLIDERS.put("hud.map.size", new double[] { 60, 240, 4 });
		HUD_SLIDERS.put("hud.map.zoom", new double[] { 0.5, 4.0, 0.1 });
		HUD_SLIDERS.put("hud.map.opacity", new double[] { 20, 100, 1 });
		HUD_SLIDERS.put("hud.notifications.duration", new double[] { 1, 10, 1 });
	}


	private record ThemeHit(String kind, String arg, Rect r) {
	}

	private static final int TITLE_H = 26;
	private static final int FOOTER_H = 18;

	private record Rect(int x, int y, int w, int h) {
		boolean contains(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}

		int right() {
			return x + w;
		}

		int bottom() {
			return y + h;
		}
	}

	private record Tab(Category category, String view, boolean settings, String label) {
	}

	private record Card(Module module, int x, int y, int w, int h) {
		boolean contains(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}
	}

	private record SettingRect(Module module, Option option, int x, int y, int w, int h) {
		boolean contains(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}
	}

	private record KeybindRect(Module module, int x, int y, int w, int h) {
		boolean contains(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}
	}

	private final List<Tab> tabs = new ArrayList<>();
	private final List<Rect> navRects = new ArrayList<>();
	private final List<Card> cards = new ArrayList<>();
	private final List<SettingRect> settingRects = new ArrayList<>();
	private final List<KeybindRect> keybindRects = new ArrayList<>();

	private Category category = Category.COMBAT;
	private String view = "category";
	private String searchText = "";
	private boolean searchFocused = false;
	private Rect searchRect = new Rect(0, 0, 0, 0);
	private boolean showingSettings = false;
	private boolean listening = false;
	private Module dragging = null;
	private Option draggingOption = null;
	private Option editingOption = null;
	private Module expandedModule = null;
	private Module keybindListening = null;
	private double scroll = 0;
	private double maxScroll = 0;

	// Layout cache, rebuilt by updateLayout()
	private int winX, winY, winW, winH;
	private int titleTop, bodyTop, footerY;
	private int sidebarX, sidebarW, contentX, contentRight;
	private int listTop, listBottom;
	private Rect closeRect = new Rect(0, 0, 0, 0);
	private Rect rebindRect = new Rect(0, 0, 0, 0);
	private Rect resetRect = new Rect(0, 0, 0, 0);

	public ClickGuiScreen() {
		super(Text.literal("NYX Click GUI"));
		UiSound.open();
		for (Category c : Category.values()) tabs.add(new Tab(c, "category", false, c.title));
		tabs.add(new Tab(null, "all", false, "ALL"));
		tabs.add(new Tab(null, "enabled", false, "ENABLED"));
		tabs.add(new Tab(null, "favorites", false, "FAVORITES"));
		tabs.add(new Tab(null, "settings", true, "SETTINGS"));
	}

	public ClickGuiScreen(String page, boolean settings) {
		this();
		showingSettings = settings;
		settingsPage = page;
	}

	@Override
	public boolean shouldPause() {
		return false;
	}

	@Override
	public void close() {
		UiSound.close();
		super.close();
	}

	@Override
	public void removed() {
		finishEditing();
		finishThemeEdit();
		finishHudEdit();
		keybindListening = null;
		searchFocused = false;
		listening = false;
		dragging = null;
		draggingOption = null;
		super.removed();
	}

	/* ---------- labels ---------- */

	private static String keyName(int keyCode) {
		return Keybind.name(keyCode);
	}

	/* ---------- layout ---------- */

	private static int optionHeight(Option o) {
		return switch (o.getType()) {
			case TOGGLE -> 18;
			case SLIDER -> 26;
			case MODE -> 20;
			case TEXT, NUMBER -> 34;
			case MULTI -> 14 + 18 * Math.max(1, o.getChoices() == null ? 0 : o.getChoices().length);
		};
	}

	private static List<Option> visibleOptions(Module m) {
		List<Option> out = new ArrayList<>();
		for (Option o : m.getSettings()) {
			if (o.isVisible(m)) out.add(o);
		}
		return out;
	}

	/** Height of the visible options plus one header row for each new group. */
	private static int optionsHeight(Module m) {
		int h = 0;
		String lastGroup = "";
		for (Option o : m.getSettings()) {
			if (!o.isVisible(m)) continue;
			String g = o.getGroup();
			if (!g.isEmpty() && !g.equals(lastGroup)) h += 13;
			lastGroup = g;
			h += optionHeight(o);
		}
		return h;
	}

	private int cardHeight(Module m) {
		if (!m.getSettings().isEmpty()) {
			int h = 32;
			if (m == expandedModule) {
				h += 4 + optionsHeight(m) + 2 + 16 + 6;
			}
			return h;
		}
		return switch (m.getType()) {
			case TOGGLE -> 42;
			case SLIDER -> 54;
			case MODE -> 54;
		};
	}

	private void updateLayout() {
		winW = Math.min(604, this.width - 12);
		winH = Math.min(392, this.height - 12);
		winX = (this.width - winW) / 2;
		winY = (this.height - winH) / 2;

		titleTop = winY + 8;
		bodyTop = titleTop + TITLE_H + 4;
		footerY = winY + winH - 8 - FOOTER_H;

		sidebarX = winX + 10;
		sidebarW = winW < 500 ? 88 : 106;
		contentX = sidebarX + sidebarW + 12;
		contentRight = winX + winW - 12;
		int searchW = Math.min(156, Math.max(92, (contentRight - contentX) / 3));
		searchRect = new Rect(contentRight - 12 - searchW, bodyTop + 5, searchW, 16);
		listTop = bodyTop + 30;
		listBottom = footerY - 4;

		closeRect = new Rect(winX + winW - 10 - 6 - 16, titleTop + 3, 16, 16);

		// Sidebar profile card, then tabs: every tab except the pinned Settings tab, then Settings.
		navRects.clear();
		int navTop = bodyTop + 40;
		int navBottom = footerY - 10 - 20;
		int navCount = Math.max(0, tabs.size() - 1);
		int navStep = 22;
		int navH = 18;
		if (navCount > 0) {
			int avail = navBottom - 4 - navTop;
			navStep = Math.max(1, Math.min(22, avail / navCount));
			navH = Math.max(1, Math.min(18, navStep - 2));
		}
		int navY = navTop;
		for (int i = 0; i < navCount; i++) {
			navRects.add(new Rect(sidebarX, navY, sidebarW, navH));
			navY += navStep;
		}
		navRects.add(new Rect(sidebarX, navBottom, sidebarW, 22));

		cards.clear();
		settingRects.clear();
		keybindRects.clear();
		maxScroll = 0;
		rebindRect = new Rect(0, 0, 0, 0);
		resetRect = new Rect(0, 0, 0, 0);

		if (showingSettings) {
			int sx = contentX + 12;
			int sy = bodyTop + 50;
			int keyW = Math.min(150, Math.max(80, contentRight - 12 - sx - 20 - 62 - 10));
			rebindRect = new Rect(sx + 8, sy + 54, keyW + 2, 24);
			resetRect = new Rect(sx + 8 + keyW + 10, sy + 54, 62 + 2, 24);
			soundRect = new Rect(0, 0, 0, 0);
			cfgNameRect = new Rect(0, 0, 0, 0);
			cfgSaveRect = new Rect(0, 0, 0, 0);
			cfgLoadRect = new Rect(0, 0, 0, 0);
			return;
		}

		List<Module> mods = viewModules();
		int pad = 10;
		int innerX = contentX + pad;
		int innerW = contentRight - 8 - pad - innerX;
		int gap = 8;
		int cols = innerW >= 320 ? 2 : 1;
		int cardW = (innerW - gap * (cols - 1)) / cols;
		int rows = (mods.size() + cols - 1) / cols;

		int[] rowHeights = new int[rows];
		for (int i = 0; i < mods.size(); i++) {
			rowHeights[i / cols] = Math.max(rowHeights[i / cols], cardHeight(mods.get(i)));
		}
		int total = 0;
		for (int h : rowHeights) total += h;
		total += gap * Math.max(0, rows - 1);

		int viewH = listBottom - listTop;
		maxScroll = Math.max(0, total + 6 - viewH);
		scroll = Math.max(0, Math.min(scroll, maxScroll));

		int y = listTop - (int) Math.round(scroll);
		for (int r = 0; r < rows; r++) {
			for (int col = 0; col < cols; col++) {
				int idx = r * cols + col;
				if (idx >= mods.size()) break;
				Module m = mods.get(idx);
				int x = innerX + col * (cardW + gap);
				cards.add(new Card(m, x, y, cardW, cardHeight(m)));
				if (!m.getSettings().isEmpty() && m == expandedModule) {
					int ox = x + 6;
					int ow = cardW - 12;
					int oy = y + 32;
					String lastGroup = "";
					for (Option o : m.getSettings()) {
						if (!o.isVisible(m)) continue;
						String g = o.getGroup();
						if (!g.isEmpty() && !g.equals(lastGroup)) oy += 13;
						lastGroup = g;
						int oh = optionHeight(o);
						settingRects.add(new SettingRect(m, o, ox, oy, ow, oh));
						oy += oh;
					}
					keybindRects.add(new KeybindRect(m, ox, oy + 2, ow, 16));
				}
			}
			y += rowHeights[r] + gap;
		}
	}

	/** True while the mouse is inside the visible scrolling list area. */
	private boolean inList(double mx, double my) {
		return mx >= contentX && mx < contentRight && my >= listTop && my < listBottom;
	}

	private static boolean isFavorite(Module m) {
		return Boolean.TRUE.equals(ConfigManager.get().favorites.get(m.getId()));
	}

	private static List<Module> favoriteModules() {
		List<Module> out = new ArrayList<>();
		for (Module m : Modules.all()) if (isFavorite(m)) out.add(m);
		return out;
	}

	/** Modules for the active view, filtered by the search text. */
	private List<Module> viewModules() {
		List<Module> mods = switch (view) {
			case "all" -> new ArrayList<>(Modules.all());
			case "enabled" -> Modules.enabledModules();
			case "favorites" -> favoriteModules();
			default -> category == null ? new ArrayList<>() : Modules.byCategory(category);
		};
		String q = searchText.trim().toLowerCase(Locale.ROOT);
		if (q.isEmpty()) return mods;
		List<Module> out = new ArrayList<>();
		for (Module m : mods) {
			if (m.getName().toLowerCase(Locale.ROOT).contains(q) || m.getId().toLowerCase(Locale.ROOT).contains(q)) out.add(m);
		}
		return out;
	}

	/* ---------- render ---------- */

	@Override
	public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
		updateLayout();

		// Glass theme: vanilla menu blur runs once per frame (cached by the game),
		// then our translucent fills draw over the blurred world. When the game's
		// blur setting is 0 the blur call does nothing and the theme still works.
		if (ThemeManager.isGlass() && ThemeManager.blur() > 0 && this.client != null && this.client.world != null) {
			this.applyBlur(ctx);
		}
		// Soft dim over the world so the rounded glass window stands out.
		ctx.fill(0, 0, this.width, this.height, withAlpha(pal.backdrop, 176));

		drawWindow(ctx, mouseX, mouseY);
		updateHover(mouseX, mouseY);
	}

	/** Id of the element under the cursor, or empty when there is none. */
	private String hoverKeyAt(double mx, double my) {
		if (closeRect.contains(mx, my)) return "close";
		for (int i = 0; i < navRects.size(); i++) {
			if (navRects.get(i).contains(mx, my)) return "nav:" + i;
		}
		if (showingSettings) {
			for (ThemeHit h : settingsTabHits) {
				if (h.r.contains(mx, my)) return "stab:" + h.arg;
			}
			if (settingsPage.equals("theme")) {
				if (themeClip.contains(mx, my)) {
					for (ThemeHit h : themeHits) {
						if (h.r.contains(mx, my)) return "theme:" + h.kind + ":" + h.arg;
					}
				}
			} else if (settingsPage.equals("hud")) {
				if (themeClip.contains(mx, my)) {
					for (ThemeHit h : hudHits) {
						if (h.r.contains(mx, my)) return "hud:" + h.kind + ":" + h.arg;
					}
				}
			} else if (settingsPage.equals("friends")) {
				if (themeClip.contains(mx, my)) {
					for (ThemeHit h : friendsHits) {
						if (h.r.contains(mx, my)) return "fr:" + h.kind + ":" + h.arg;
					}
					if (friendAddRect.contains(mx, my)) return "fradd";
				}
			} else {
				if (rebindRect.contains(mx, my)) return "rebind";
				if (resetRect.contains(mx, my)) return "reset";
				if (soundRect.contains(mx, my)) return "snd";
				if (cfgNameRect.contains(mx, my)) return "cfgname";
				if (cfgSaveRect.contains(mx, my)) return "cfgsave";
				if (cfgLoadRect.contains(mx, my)) return "cfgload";
			}
			return "";
		}
		if (searchRect.contains(mx, my)) return "search";
		if (inList(mx, my)) {
			for (SettingRect r : settingRects) {
				if (!r.contains(mx, my)) continue;
				if (r.option.getType() == OptionType.MULTI) {
					int local = (int) Math.floor(my) - r.y - 14;
					return "opt:" + r.module.getId() + ":" + r.option.getId() + ":" + (local < 0 ? -1 : local / 18);
				}
				return "opt:" + r.module.getId() + ":" + r.option.getId();
			}
			for (KeybindRect r : keybindRects) {
				if (r.contains(mx, my)) return "kb:" + r.module.getId();
			}
			for (Card c : cards) {
				if (c.contains(mx, my)) return "card:" + c.module.getId();
			}
		}
		return "";
	}

	/** Plays the hover sound when the cursor moves onto a new element. */
	private void updateHover(double mx, double my) {
		String key = hoverKeyAt(mx, my);
		if (!hoverReady) {
			hoverReady = true;
			lastHoverKey = key;
			return;
		}
		if (key.equals(lastHoverKey)) return;
		lastHoverKey = key;
		if (key.isEmpty()) return;
		if (dragging != null || draggingOption != null || draggingThemeSlider != null || draggingHudSlider != null) return;
		UiSound.hover();
	}

	private void drawWindow(DrawContext ctx, int mouseX, int mouseY) {
		// Soft shadow layers, then the rounded glass window.
		roundRect(ctx, winX + 4, winY + 8, winW, winH, 18, withAlpha(pal.black, 46));
		roundRect(ctx, winX + 1, winY + 4, winW, winH, 16, withAlpha(pal.black, 70));
		roundRect(ctx, winX, winY, winW, winH, 14, withAlpha(pal.white, 36));
		roundRect(ctx, winX + 1, winY + 1, winW - 2, winH - 2, 13, withAlpha(pal.panel, 238));

		// Sidebar glass panel.
		int sideY = bodyTop - 2;
		int sideH = footerY - sideY - 2;
		roundRect(ctx, sidebarX - 2, sideY, sidebarW + 4, sideH, 12, withAlpha(pal.white, 18));
		roundRect(ctx, sidebarX - 1, sideY + 1, sidebarW + 2, sideH - 2, 11, withAlpha(pal.panel2, 205));

		int left = winX + 10;
		int right = winX + winW - 10;
		drawTitleBar(ctx, left, right, mouseX, mouseY);
		drawSidebar(ctx, mouseX, mouseY);
		drawContent(ctx, mouseX, mouseY);
		drawFooter(ctx, left, right);
	}

	private void drawTitleBar(DrawContext ctx, int left, int right, int mouseX, int mouseY) {
		int top = titleTop;
		// Logo mark
		int mx = left + 2;
		int my = top + 2;
		roundRect(ctx, mx, my, 16, 16, 5, pal.primary);
		roundRect(ctx, mx + 4, my + 4, 8, 8, 2, withAlpha(pal.white, 235));
		drawBold(ctx, "NYX", mx + 22, top + 4, pal.white, false);
		ctx.drawText(textRenderer, "CLICK GUI", mx + 22 + textRenderer.getWidth("NYX") + 5, top + 4, withAlpha(pal.white, 115), false);

		// Key chip
		String keyText = "KEY  " + keyName(ConfigManager.get().menuKey);
		int chipW = textRenderer.getWidth(keyText) + 14;
		int chipX = closeRect.x - 8 - chipW;
		if (chipX > mx + 120) {
			roundRect(ctx, chipX, top + 2, chipW, 18, 9, withAlpha(pal.white, 20));
			ctx.drawText(textRenderer, keyText, chipX + 7, top + 7, withAlpha(pal.white, 190), false);
		}

		// Close button
		boolean hover = closeRect.contains(mouseX, mouseY);
		roundRect(ctx, closeRect.x, closeRect.y, closeRect.w, closeRect.h, 8, hover ? pal.primary : withAlpha(pal.white, 22));
		int xw = textRenderer.getWidth("X");
		ctx.drawText(textRenderer, "X", closeRect.x + (closeRect.w - xw) / 2, closeRect.y + 4, hover ? pal.white : withAlpha(pal.white, 190), false);

		// Thin divider under the top bar.
		roundRect(ctx, left, top + TITLE_H - 1, right - left, 1, 0, withAlpha(pal.white, 16));
	}

	private void drawSidebar(DrawContext ctx, int mouseX, int mouseY) {
		// Profile card at the top of the sidebar.
		int px = sidebarX + 6;
		int py = bodyTop + 2;
		int avatar = 24;
		roundRect(ctx, px, py, avatar, avatar, 8, pal.primary);
		roundRect(ctx, px + 3, py + 3, avatar - 6, avatar - 6, 5, withAlpha(pal.accent, 130));
		String playerName = "PLAYER";
		if (client != null && client.getSession() != null) {
			playerName = client.getSession().getUsername();
		}
		if (playerName == null || playerName.isEmpty()) playerName = "PLAYER";
		String initial = playerName.substring(0, 1).toUpperCase(Locale.ROOT);
		drawBold(ctx, initial, px + (avatar - textRenderer.getWidth(initial)) / 2, py + 8, pal.white, false);
		drawBold(ctx, fitText(playerName.toUpperCase(Locale.ROOT), sidebarW - 42), px + avatar + 6, py + 3, pal.white, false);
		ctx.drawText(textRenderer, "NYX CLIENT", px + avatar + 6, py + 14, withAlpha(pal.white, 110), false);

		// Divider above the pinned Settings tab.
		Rect settingsRect = navRects.get(navRects.size() - 1);
		roundRect(ctx, sidebarX + 6, settingsRect.y - 7, sidebarW - 12, 1, 0, withAlpha(pal.white, 18));

		for (int i = 0; i < tabs.size(); i++) {
			Tab tab = tabs.get(i);
			Rect r = navRects.get(i);
			boolean active = tab.settings ? showingSettings
					: (!showingSettings && (tab.view.equals("category") ? category == tab.category : view.equals(tab.view)));
			boolean hover = r.contains(mouseX, mouseY);
			int color = active ? pal.white : (hover ? withAlpha(pal.white, 235) : withAlpha(pal.white, 140));

			if (active) {
				roundRect(ctx, r.x + 4, r.y, r.w - 8, r.h, 7, withAlpha(pal.primary, 95));
				roundRect(ctx, r.x + 4, r.y, r.w - 8, r.h, 7, withAlpha(pal.white, 26));
				roundRect(ctx, r.x + 6, r.y + r.h / 2 - 2, 4, 4, 2, pal.white);
			} else if (hover) {
				roundRect(ctx, r.x + 4, r.y, r.w - 8, r.h, 7, withAlpha(pal.white, 16));
			}

			int iconX = r.x + 13;
			int iconY = r.y + (r.h - 7) / 2;
			drawTabIcon(ctx, tab, iconX, iconY, color);
			int tx = iconX + 11;
			int ty = r.y + Math.max(2, (r.h - 8) / 2);
			String label = fitText(tab.label, r.right() - 5 - tx);
			if (active) drawBold(ctx, label, tx, ty, color, false);
			else ctx.drawText(textRenderer, label, tx, ty, color, false);
		}
	}

	private void drawContent(DrawContext ctx, int mouseX, int mouseY) {
		String title;
		int count;
		if (showingSettings) {
			title = "SETTINGS";
			count = -1;
		} else {
			title = switch (view) {
				case "all" -> "ALL MODULES";
				case "enabled" -> "ENABLED";
				case "favorites" -> "FAVORITES";
				default -> category == null ? "FAVORITES" : category.title;
			};
			count = viewModules().size();
		}
		// Big page title like the reference, with the module count in small light text.
		float titleScale = 1.35f;
		drawScaledText(ctx, title, contentX + 12, bodyTop + 5, pal.white, titleScale, true);
		if (count >= 0) {
			String sub = count + (count == 1 ? " MODULE" : " MODULES");
			int subX = contentX + 12 + (int) Math.ceil(textRenderer.getWidth(title) * titleScale) + 9;
			ctx.drawText(textRenderer, sub, subX, bodyTop + 9, withAlpha(pal.white, 110), false);
		}

		if (showingSettings) {
			drawSettings(ctx, mouseX, mouseY);
			return;
		}
		drawSearchBar(ctx, mouseX, mouseY);

		// Module cards, clipped to the list viewport.
		ctx.enableScissor(contentX, listTop, contentRight, listBottom);
		for (Card c : cards) {
			boolean hover = inList(mouseX, mouseY) && c.contains(mouseX, mouseY);
			drawCard(ctx, c, hover, mouseX, mouseY);
		}
		ctx.disableScissor();

		if (cards.isEmpty()) {
			String empty = "NO MODULES IN THIS SECTION";
			ctx.drawText(textRenderer, empty, contentX + (contentRight - contentX - textRenderer.getWidth(empty)) / 2,
					listTop + Math.max(8, (listBottom - listTop) / 2 - 6), withAlpha(pal.white, 120), false);
		}

		// Rounded scrollbar.
		if (maxScroll > 0) {
			int viewH = listBottom - listTop;
			int totalH = viewH + (int) maxScroll;
			int thumbH = Math.max(18, (int) ((long) viewH * viewH / totalH));
			int trackX = contentRight - 5;
			roundRect(ctx, trackX, listTop, 3, viewH, 2, withAlpha(pal.white, 22));
			int thumbY = listTop + (int) Math.round((viewH - thumbH) * (scroll / maxScroll));
			roundRect(ctx, trackX, thumbY, 3, thumbH, 2, withAlpha(pal.primary, 230));
		}
	}

	private void drawSearchBar(DrawContext ctx, int mouseX, int mouseY) {
		Rect r = searchRect;
		boolean hover = r.contains(mouseX, mouseY);
		roundRect(ctx, r.x, r.y, r.w, r.h, 9, searchFocused ? withAlpha(pal.primary, 140) : withAlpha(pal.white, hover ? 44 : 24));
		roundRect(ctx, r.x + 1, r.y + 1, r.w - 2, r.h - 2, 8, withAlpha(pal.panel3, 220));
		// Magnifier icon.
		int ix = r.x + 7, iy = r.y + 4;
		roundRect(ctx, ix, iy, 6, 6, 3, withAlpha(pal.white, 180));
		roundRect(ctx, ix + 1, iy + 1, 4, 4, 2, withAlpha(pal.panel3, 255));
		ctx.fill(ix + 5, iy + 5, ix + 7, iy + 7, withAlpha(pal.white, 180));
		boolean placeholder = searchText.isEmpty();
		String shown = searchFocused ? searchText + "_" : (placeholder ? "Search..." : searchText);
		ctx.drawText(textRenderer, fitText(shown, r.w - 38), r.x + 18, r.y + 4,
				(placeholder && !searchFocused) ? withAlpha(pal.white, 100) : pal.white, false);
		if (!searchText.isEmpty()) {
			String clear = "X";
			ctx.drawText(textRenderer, clear, r.right() - 10 - textRenderer.getWidth(clear), r.y + 4,
					hover ? pal.white : withAlpha(pal.white, 140), false);
		}
	}

	private void drawCard(DrawContext ctx, Card c, boolean hover, int mouseX, int mouseY) {
		Module m = c.module;
		boolean on = m.getType() == ModuleType.TOGGLE && m.isEnabled();
		boolean expanded = m == expandedModule && !m.getSettings().isEmpty();

		// Rounded glass card with a soft edge.
		roundRect(ctx, c.x, c.y, c.w, c.h, 9, withAlpha(pal.white, on || hover ? 48 : 20));
		roundRect(ctx, c.x + 1, c.y + 1, c.w - 2, c.h - 2, 8, withAlpha(on ? pal.cardOnBg : pal.panel2, on ? 240 : 208));
		if (on) roundRect(ctx, c.x + 1, c.y + 1, c.w - 2, c.h - 2, 8, withAlpha(pal.primary, 36));
		if (on) roundRect(ctx, c.x + 1, c.y + 8, 3, 13, 2, pal.primary);
		if (isFavorite(m)) roundRect(ctx, c.x + c.w - 12, c.y + 8, 5, 5, 3, pal.accent);

		if (expanded) {
			drawBold(ctx, m.getName().toUpperCase(Locale.ROOT), c.x + 10, c.y + 8, pal.white, false);
			String info = m.getInfo();
			if (info != null) {
				int ix = c.x + c.w - 10 - 26 - 6 - textRenderer.getWidth(info);
				ctx.drawText(textRenderer, info, ix, c.y + 8, withAlpha(pal.white, 130), false);
			}
			drawToggleSwitch(ctx, c, on);
			ctx.drawText(textRenderer, fitText(m.getDescription(), c.w - 20), c.x + 10, c.y + 20, withAlpha(pal.white, 130), false);
			String lastGroup = "";
			for (SettingRect r : settingRects) {
				if (r.module != m) continue;
				String g = r.option.getGroup();
				if (!g.isEmpty() && !g.equals(lastGroup)) {
					ctx.drawText(textRenderer, g, r.x + 4, r.y - 11, withAlpha(pal.white, 110), false);
				}
				lastGroup = g;
				drawOption(ctx, r, mouseX, mouseY);
			}
			for (KeybindRect kr : keybindRects) {
				if (kr.module == m) drawKeybind(ctx, kr, mouseX, mouseY);
			}
			return;
		}

		drawBold(ctx, m.getName().toUpperCase(Locale.ROOT), c.x + 10, c.y + 8, on ? pal.white : withAlpha(pal.white, 235), false);

		switch (m.getType()) {
			case TOGGLE -> {
				drawToggleSwitch(ctx, c, on);
				ctx.drawText(textRenderer, fitText(m.getDescription(), c.w - 20), c.x + 10, c.y + 21, withAlpha(pal.white, 130), false);
			}
			case SLIDER -> {
				String val = m.formatValue();
				ctx.drawText(textRenderer, val, c.x + c.w - 10 - textRenderer.getWidth(val), c.y + 8, pal.accent, false);
				ctx.drawText(textRenderer, fitText(m.getDescription(), c.w - 20), c.x + 10, c.y + 21, withAlpha(pal.white, 130), false);
				int tx = c.x + 10, tw = c.w - 20;
				drawSliderTrack(ctx, tx, c.y + 41, tw, (m.getValue() - m.getMin()) / (m.getMax() - m.getMin()));
			}
			case MODE -> {
				ctx.drawText(textRenderer, fitText(m.getDescription(), c.w - 20), c.x + 10, c.y + 21, withAlpha(pal.white, 130), false);
				int bx = c.x + 10, bw = c.w - 20, by = c.y + 33, bh = 16;
				roundRect(ctx, bx, by, bw, bh, 7, hover ? withAlpha(pal.white, 48) : withAlpha(pal.white, 26));
				roundRect(ctx, bx + 1, by + 1, bw - 2, bh - 2, 6, withAlpha(pal.panel3, 220));
				ctx.drawText(textRenderer, m.getMode(), bx + 7, by + 4, pal.white, false);
				String arrow = "v";
				ctx.drawText(textRenderer, arrow, bx + bw - 7 - textRenderer.getWidth(arrow), by + 4, withAlpha(pal.white, 140), false);
			}
		}
	}

	private void drawToggleSwitch(DrawContext ctx, Card c, boolean on) {
		drawSwitch(ctx, c.x + c.w - 34, c.y + 8, 24, 13, on);
	}

	/** Rounded pill switch: purple track when on, soft grey track when off, white knob. */
	private void drawSwitch(DrawContext ctx, int x, int y, int w, int h, boolean on) {
		roundRect(ctx, x, y, w, h, h / 2, on ? pal.primary : withAlpha(pal.white, 46));
		int kd = h - 4;
		int kx = on ? x + w - kd - 2 : x + 2;
		roundRect(ctx, kx, y + 2, kd, kd, kd / 2, pal.white);
	}

	/** Thin rounded slider track with a filled part and a white round knob. */
	private void drawSliderTrack(DrawContext ctx, int tx, int ty, int tw, double ratio) {
		ratio = Math.max(0.0, Math.min(1.0, ratio));
		roundRect(ctx, tx, ty, tw, 4, 2, withAlpha(pal.white, 46));
		int fillW = (int) Math.round(tw * ratio);
		if (fillW > 2) {
			roundRect(ctx, tx, ty, fillW, 4, 2, pal.primary);
			roundRect(ctx, tx, ty, Math.max(2, fillW / 2), 4, 2, pal.accent);
		}
		int kx = tx + (int) Math.round((tw - 8) * ratio);
		roundRect(ctx, kx, ty - 4, 8, 12, 5, withAlpha(pal.black, 90));
		roundRect(ctx, kx + 1, ty - 3, 6, 10, 4, pal.white);
	}

	private String fitText(String text, int width) {
		if (textRenderer == null) return text;
		if (textRenderer.getWidth(text) <= width) return text;
		String s = text;
		while (s.length() > 0 && textRenderer.getWidth(s + "..") > width) {
			s = s.substring(0, s.length() - 1);
		}
		return s + "..";
	}

	private void drawOption(DrawContext ctx, SettingRect r, int mouseX, int mouseY) {
		Option o = r.option;
		boolean hover = inList(mouseX, mouseY) && r.contains(mouseX, mouseY);
		boolean editing = o == editingOption;
		int x = r.x, y = r.y, w = r.w;

		switch (o.getType()) {
			case TOGGLE -> {
				boolean on = o.isEnabled();
				ctx.drawText(textRenderer, fitText(o.getName(), w - 40), x + 4, y + 4, on ? pal.white : withAlpha(pal.white, 190), false);
				drawSwitch(ctx, x + w - 30, y + 3, 24, 12, on);
			}
			case MODE -> {
				String value = o.getMode();
				int bw = Math.min(w - 8, textRenderer.getWidth(value) + 26);
				int bx = x + w - bw;
				ctx.drawText(textRenderer, fitText(o.getName(), Math.max(10, bw - 8)), x + 4, y + 5, withAlpha(pal.white, 160), false);
				roundRect(ctx, bx, y + 1, bw, 17, 6, hover ? withAlpha(pal.white, 48) : withAlpha(pal.white, 24));
				roundRect(ctx, bx + 1, y + 2, bw - 2, 15, 5, withAlpha(pal.panel3, 222));
				ctx.drawText(textRenderer, fitText(value, bw - 20), bx + 7, y + 5, pal.white, false);
				String arrow = "v";
				ctx.drawText(textRenderer, arrow, bx + bw - 6 - textRenderer.getWidth(arrow), y + 5, withAlpha(pal.white, 130), false);
			}
			case SLIDER -> {
				String val = o.formatValue();
				ctx.drawText(textRenderer, fitText(o.getName(), w - 68), x + 4, y + 2, withAlpha(pal.white, 160), false);
				ctx.drawText(textRenderer, val, x + w - 4 - textRenderer.getWidth(val), y + 2, pal.white, false);
				drawSliderTrack(ctx, x + 4, y + 15, w - 8, (o.getValue() - o.getMin()) / (o.getMax() - o.getMin()));
			}
			case TEXT -> {
				ctx.drawText(textRenderer, o.getName(), x + 4, y + 2, withAlpha(pal.white, 160), false);
				int bx = x + 4, by = y + 13, bw = w - 8, bh = 17;
				roundRect(ctx, bx, by, bw, bh, 6, editing ? withAlpha(pal.primary, 180) : withAlpha(pal.white, hover ? 44 : 24));
				roundRect(ctx, bx + 1, by + 1, bw - 2, bh - 2, 5, withAlpha(pal.panel3, 222));
				String shown = o.getText();
				boolean empty = shown.isEmpty();
				if (empty && !editing) shown = "Click to edit";
				if (editing) shown = shown + "_";
				ctx.drawText(textRenderer, fitText(shown, bw - 8), bx + 4, by + 4,
						(empty && !editing) ? withAlpha(pal.white, 100) : pal.white, false);
			}
			case NUMBER -> {
				ctx.drawText(textRenderer, o.getName(), x + 4, y + 2, withAlpha(pal.white, 160), false);
				int bx = x + 4, by = y + 13, bw = w - 8, bh = 17;
				roundRect(ctx, bx, by, bw, bh, 6, editing ? withAlpha(pal.primary, 180) : withAlpha(pal.white, hover ? 44 : 24));
				roundRect(ctx, bx + 1, by + 1, bw - 2, bh - 2, 5, withAlpha(pal.panel3, 222));
				String shown = o.getText();
				boolean empty = shown.isEmpty();
				if (empty && !editing) shown = "Type " + (long) o.getMin() + "-" + (long) o.getMax();
				if (editing) shown = shown + "_";
				ctx.drawText(textRenderer, fitText(shown, bw - 8), bx + 4, by + 4,
						(empty && !editing) ? withAlpha(pal.white, 100) : pal.white, false);
			}
			case MULTI -> {
				ctx.drawText(textRenderer, o.getName(), x + 4, y + 2, withAlpha(pal.white, 160), false);
				String[] choices = o.getChoices();
				if (choices == null) break;
				for (int i = 0; i < choices.length; i++) {
					int ry = y + 14 + i * 18;
					boolean on = o.isChoiceSelected(choices[i]);
					boolean rowHover = hover && mouseY >= ry && mouseY < ry + 18;
					if (rowHover) roundRect(ctx, x + 1, ry, w - 2, 16, 5, withAlpha(pal.white, 18));
					ctx.drawText(textRenderer, choices[i], x + 6, ry + 4, on ? pal.white : withAlpha(pal.white, 150), false);
					drawSwitch(ctx, x + w - 30, ry + 2, 24, 12, on);
				}
			}
		}
	}

	private void drawKeybind(DrawContext ctx, KeybindRect r, int mouseX, int mouseY) {
		Module m = r.module;
		boolean listening = keybindListening == m;
		int key = ConfigManager.getModuleKey(m.getId());
		ctx.drawText(textRenderer, "KEYBIND", r.x + 4, r.y + 4, withAlpha(pal.white, 150), false);
		int bw = Math.min(120, Math.max(70, r.w / 2));
		Rect box = new Rect(r.x + r.w - bw, r.y, bw, 16);
		boolean hover = inList(mouseX, mouseY) && box.contains(mouseX, mouseY);
		roundRect(ctx, box.x, box.y, box.w, box.h, 6, listening ? withAlpha(pal.primary, 200) : withAlpha(pal.white, hover ? 46 : 24));
		roundRect(ctx, box.x + 1, box.y + 1, box.w - 2, box.h - 2, 5, withAlpha(pal.panel3, 222));
		String shown = listening ? "PRESS KEY OR MOUSE" : (key < 0 ? "NONE" : keyName(key));
		ctx.drawText(textRenderer, fitText(shown, bw - 8), box.x + 4, box.y + 4,
				listening ? pal.white : (key < 0 ? withAlpha(pal.white, 100) : pal.white), false);
	}

	private void startEditing(Option o) {
		finishEditing();
		editingOption = o;
		listening = false;
		dragging = null;
		draggingOption = null;
	}

	private void finishEditing() {
		if (editingOption != null) {
			if (editingOption.getType() == OptionType.NUMBER) {
				// Snap the typed number back into its range.
				editingOption.setText(String.valueOf((long) Math.round(editingOption.getNumberValue())));
			}
			editingOption = null;
			NyxClient.saveAll();
		}
	}

	private void drawSettings(DrawContext ctx, int mouseX, int mouseY) {
		drawSettingsTabs(ctx, mouseX, mouseY);
		if (settingsPage.equals("theme")) {
			drawThemePage(ctx, mouseX, mouseY);
			return;
		}
		if (settingsPage.equals("hud")) {
			drawHudPage(ctx, mouseX, mouseY);
			return;
		}
		if (settingsPage.equals("friends")) {
			drawFriendsPage(ctx, mouseX, mouseY);
			return;
		}
		int sx = contentX + 12;
		int sy = bodyTop + 50;
		int sw = Math.max(160, contentRight - 12 - sx);
		int sh = 92;
		long t = System.currentTimeMillis();
		boolean pulse = (t / 400) % 2 == 0;

		ctx.fill(sx + 4, sy + 4, sx + sw + 4, sy + sh + 4, pal.black);
		ctx.fill(sx, sy, sx + sw, sy + sh, listening ? pal.primary : pal.line);
		ctx.fill(sx + 2, sy + 2, sx + sw - 2, sy + sh - 2, listening ? pal.cardOnBg : pal.panel2);
		if (listening) ctx.fill(sx + 2, sy + 2, sx + 4, sy + sh - 2, pal.primary);

		drawBold(ctx, "MENU KEY", sx + 10, sy + 10, pal.accent, true);
		ctx.drawText(textRenderer, "Opens and closes this menu. Default key: Right Alt.", sx + 10, sy + 24, pal.muted, false);

		if (listening) {
			ctx.drawText(textRenderer, "> PRESS ANY KEY OR MOUSE BUTTON TO BIND - ESC CANCELS", sx + 10, sy + 38, pulse ? pal.accent : pal.white, true);
		} else {
			ctx.drawText(textRenderer, "CURRENT: " + keyName(ConfigManager.get().menuKey) + "  -  DEFAULT: RIGHT ALT",
					sx + 10, sy + 38, pal.muted, false);
		}

		// Key button
		int keyW = rebindRect.w - 2;
		int bx = sx + 8;
		int by = sy + 54;
		int bh = 22;
		boolean keyHover = rebindRect.contains(mouseX, mouseY);
		ctx.fill(bx + 2, by + 2, bx + keyW + 2, by + bh + 2, pal.black);
		ctx.fill(bx - 2, by - 2, bx + keyW + 2, by + bh + 2, pal.black);
		int keyBorder = listening ? (pulse ? pal.accent : pal.primary) : pal.accent;
		int keyBg = listening ? (pulse ? pal.listenBgHi : pal.listenBg) : (keyHover ? pal.primary : pal.primaryLo);
		ctx.fill(bx, by, bx + keyW, by + bh, keyBorder);
		ctx.fill(bx + 2, by + 2, bx + keyW - 2, by + bh - 2, keyBg);
		String keyLabel = listening ? "PRESS KEY OR MOUSE..." : keyName(ConfigManager.get().menuKey);
		ctx.drawText(textRenderer, keyLabel, bx + (keyW - textRenderer.getWidth(keyLabel)) / 2, by + 7,
				pal.white, true);

		// Reset button
		int rx = bx + keyW + 10;
		int rw = 58;
		boolean resetHover = resetRect.contains(mouseX, mouseY);
		ctx.fill(rx + 2, by + 2, rx + rw + 2, by + bh + 2, pal.black);
		ctx.fill(rx - 2, by - 2, rx + rw + 2, by + bh + 2, pal.black);
		ctx.fill(rx, by, rx + rw, by + bh, resetHover ? pal.accent : pal.line2);
		ctx.fill(rx + 2, by + 2, rx + rw - 2, by + bh - 2, resetHover ? pal.accent : pal.panel3);
		String resetLabel = "RESET";
		ctx.drawText(textRenderer, resetLabel, rx + (rw - textRenderer.getWidth(resetLabel)) / 2, by + 7,
				resetHover ? pal.black : pal.muted, !resetHover);

		int rowY = sy + sh + 8;
		ctx.drawText(textRenderer, "UI SOUNDS", sx, rowY + 4, pal.muted, false);
		boolean sndOn = UiSound.enabled();
		Rect snd = new Rect(sx + sw - 42, rowY, 42, 16);
		boolean sndHover = snd.contains(mouseX, mouseY);
		ctx.fill(snd.x, snd.y, snd.right(), snd.bottom(), sndOn ? pal.primary : (sndHover ? pal.hover : pal.line));
		ctx.fill(snd.x + 1, snd.y + 1, snd.right() - 1, snd.bottom() - 1, sndOn ? pal.primaryDim : pal.panel2);
		String sndT = sndOn ? "ON" : "OFF";
		ctx.drawText(textRenderer, sndT, snd.x + (42 - textRenderer.getWidth(sndT)) / 2, snd.y + 4, sndOn ? pal.white : pal.muted, false);
		soundRect = snd;
		rowY += 22;
		ctx.drawText(textRenderer, "CONFIG PROFILE", sx, rowY + 4, pal.muted, false);
		int fx = sx + 100, fw = 92;
		cfgNameRect = new Rect(fx, rowY, fw, 16);
		boolean nameHover = cfgNameRect.contains(mouseX, mouseY);
		ctx.fill(cfgNameRect.x - 1, cfgNameRect.y - 1, cfgNameRect.right() + 1, cfgNameRect.bottom() + 1,
				editingConfigName ? pal.accent : (nameHover ? pal.hover : pal.line));
		ctx.fill(cfgNameRect.x, cfgNameRect.y, cfgNameRect.right(), cfgNameRect.bottom(), pal.chipBg);
		String shownName = editingConfigName ? cfgNameText + "_" : (cfgNameText.isEmpty() ? "CLICK TO NAME" : cfgNameText);
		ctx.drawText(textRenderer, shownName, cfgNameRect.x + 3, cfgNameRect.y + 4,
				(cfgNameText.isEmpty() && !editingConfigName) ? pal.primaryDim : pal.text, false);
		cfgSaveRect = new Rect(fx + fw + 6, rowY, 44, 16);
		cfgLoadRect = new Rect(fx + fw + 54, rowY, 44, 16);
		drawSmallButton(ctx, cfgSaveRect, "SAVE", mouseX, mouseY);
		drawSmallButton(ctx, cfgLoadRect, "LOAD", mouseX, mouseY);
		rowY += 21;
		ctx.drawText(textRenderer, profileMsg.isEmpty() ? "PROFILES: config/nyx/configs/<name>.json" : profileMsg, sx, rowY + 2,
				profileMsg.isEmpty() ? pal.primaryDim | 0xFF000000 : pal.accent, false);
	}

	private void drawSmallButton(DrawContext ctx, Rect r, String label, int mouseX, int mouseY) {
		boolean hover = r.contains(mouseX, mouseY);
		ctx.fill(r.x, r.y, r.right(), r.bottom(), hover ? pal.accent : pal.line2);
		ctx.fill(r.x + 1, r.y + 1, r.right() - 1, r.bottom() - 1, hover ? pal.primaryDim : pal.panel3);
		ctx.drawText(textRenderer, label, r.x + (r.w - textRenderer.getWidth(label)) / 2, r.y + 4, hover ? pal.white : pal.text, false);
	}

	private void drawFriendsPage(DrawContext ctx, int mouseX, int mouseY) {
		friendsHits.clear();
		int sx = contentX + 12;
		int sw = contentRight - 12 - sx;
		int clipTop = bodyTop + 48;
		themeClip = new Rect(contentX + 6, clipTop, contentRight - contentX - 8, footerY - 2 - clipTop);
		int y = clipTop + 2 - (int) themeScroll;
		ctx.enableScissor(themeClip.x, themeClip.y, themeClip.right(), themeClip.bottom());
		ctx.drawText(textRenderer, "ADD FRIEND (EXACT PLAYER NAME)", sx + 2, y + 4, pal.muted, false);
		int ax = sx + sw - 152;
		friendAddRect = new Rect(ax, y, 104, 16);
		boolean addHover = themeClip.contains(mouseX, mouseY) && friendAddRect.contains(mouseX, mouseY);
		ctx.fill(friendAddRect.x - 1, friendAddRect.y - 1, friendAddRect.right() + 1, friendAddRect.bottom() + 1,
				editingFriendAdd ? pal.accent : (addHover ? pal.hover : pal.line));
		ctx.fill(friendAddRect.x, friendAddRect.y, friendAddRect.right(), friendAddRect.bottom(), pal.chipBg);
		String shown = editingFriendAdd ? friendAddText + "_" : (friendAddText.isEmpty() ? "PLAYER NAME" : friendAddText);
		ctx.drawText(textRenderer, shown, friendAddRect.x + 3, friendAddRect.y + 4,
				(friendAddText.isEmpty() && !editingFriendAdd) ? pal.primaryDim : pal.text, false);
		Rect addBtn = new Rect(ax + 110, y, 42, 16);
		drawSmallButton(ctx, addBtn, "ADD", mouseX, mouseY);
		friendsHits.add(new ThemeHit("fadd", "", addBtn));
		y += 24;
		ctx.drawText(textRenderer, "FRIENDS", sx + 2, y, pal.muted, false);
		y += 12;
		List<String> friends = FriendsManager.list();
		if (friends.isEmpty()) {
			ctx.drawText(textRenderer, "NO FRIENDS YET. FRIENDS ARE IGNORED BY BLOCKHIT PREDICT.", sx + 2, y + 2,
					pal.primaryDim | 0xFF000000, false);
			y += 16;
		}
		for (String f : friends) {
			Rect row = new Rect(sx, y, sw, 16);
			ctx.fill(row.x, row.y, row.right(), row.bottom(), pal.panel2);
			ctx.fill(row.x, row.y, row.x + 2, row.bottom(), pal.primary);
			ctx.drawText(textRenderer, fitText(f.toUpperCase(Locale.ROOT), sw - 30), row.x + 7, row.y + 4, pal.text, false);
			Rect xr = new Rect(row.right() - 18, row.y, 16, 16);
			boolean hover = themeClip.contains(mouseX, mouseY) && xr.contains(mouseX, mouseY);
			ctx.fill(xr.x, xr.y, xr.right(), xr.bottom(), hover ? pal.accent : pal.line2);
			ctx.drawText(textRenderer, "X", xr.x + 5, xr.y + 4, hover ? pal.black : pal.text, false);
			friendsHits.add(new ThemeHit("fremove", f, xr));
			y += 19;
		}
		y += 4;
		ctx.drawText(textRenderer, friendsMsg.isEmpty() ? "FRIENDS ARE SAVED IN config/nyx.json" : friendsMsg, sx + 2, y + 2,
				friendsMsg.isEmpty() ? pal.primaryDim | 0xFF000000 : pal.accent, false);
		y += 16;
		ctx.disableScissor();
		int total = y - (clipTop + 2) + (int) themeScroll;
		maxThemeScroll = Math.max(0, total - (themeClip.h - 2));
		themeScroll = Math.max(0, Math.min(themeScroll, maxThemeScroll));
	}

	private void handleFriendsClick(double mx, double my) {
		boolean inClip = themeClip.contains(mx, my);
		for (ThemeHit h : friendsHits) {
			if (!inClip || !h.r.contains(mx, my)) continue;
			if (h.kind.equals("fremove")) {
				FriendsManager.remove(h.arg);
				friendsMsg = "REMOVED: " + h.arg.toUpperCase(Locale.ROOT);
				UiSound.click();
				NotificationManager.info("FRIENDS", "REMOVED " + h.arg.toUpperCase(Locale.ROOT));
				return;
			}
			if (h.kind.equals("fadd")) {
				applyFriendAdd();
				return;
			}
		}
		if (inClip && friendAddRect.contains(mx, my)) {
			editingFriendAdd = true;
			UiSound.click();
			return;
		}
		if (editingFriendAdd) applyFriendAdd();
	}

	private void applyFriendAdd() {
		String n = friendAddText.trim();
		if (FriendsManager.add(n)) {
			friendsMsg = "ADDED: " + n.toUpperCase(Locale.ROOT);
			friendAddText = "";
			UiSound.click();
			NotificationManager.success("FRIENDS", "ADDED " + n.toUpperCase(Locale.ROOT));
		} else {
			friendsMsg = "ENTER A VALID PLAYER NAME";
			UiSound.error();
			NotificationManager.error("FRIENDS", "ENTER A PLAYER NAME");
		}
		editingFriendAdd = false;
	}

	/* ---------- HUD settings page ---------- */

	private int hudSection(DrawContext ctx, String id, String title, int sx, int y, int sw, int mouseX, int mouseY) {
		boolean open = openHudSections.contains(id);
		Rect r = new Rect(sx, y, sw, 16);
		boolean hover = themeClip.contains(mouseX, mouseY) && r.contains(mouseX, mouseY);
		ctx.fill(r.x, r.y, r.right(), r.bottom(), hover ? pal.hover : pal.line);
		ctx.fill(r.x + 1, r.y + 1, r.right() - 1, r.bottom() - 1, pal.panel2);
		ctx.drawText(textRenderer, (open ? "- " : "+ ") + title, r.x + 6, r.y + 4, open ? pal.accent : pal.text, false);
		hudHits.add(new ThemeHit("hudsection", id, r));
		return y + 18;
	}

	private int hudToggle(DrawContext ctx, String key, String label, int sx, int y, int sw, int mouseX, int mouseY) {
		boolean on = HudManager.bool(key);
		ctx.drawText(textRenderer, label, sx + 8, y + 4, pal.muted, false);
		Rect r = new Rect(sx + sw - 42, y, 42, 16);
		boolean hover = themeClip.contains(mouseX, mouseY) && r.contains(mouseX, mouseY);
		ctx.fill(r.x, r.y, r.right(), r.bottom(), on ? pal.primary : (hover ? pal.hover : pal.line));
		ctx.fill(r.x + 1, r.y + 1, r.right() - 1, r.bottom() - 1, on ? pal.primaryDim : pal.panel2);
		String t = on ? "ON" : "OFF";
		ctx.drawText(textRenderer, t, r.x + (42 - textRenderer.getWidth(t)) / 2, r.y + 4, on ? pal.white : pal.muted, false);
		hudHits.add(new ThemeHit("hudtoggle", key, r));
		return y + 18;
	}

	private int hudCycle(DrawContext ctx, String key, String label, int sx, int y, int sw, int mouseX, int mouseY) {
		String[][] modes = HUD_MODES.get(key);
		String cur = HudManager.mode(key, modes[0][0]);
		String shown = modes[0][1];
		for (String[] m : modes) if (m[0].equals(cur)) shown = m[1];
		ctx.drawText(textRenderer, label, sx + 8, y + 4, pal.muted, false);
		int bw = textRenderer.getWidth(shown) + 20;
		Rect r = new Rect(sx + sw - bw, y, bw, 16);
		boolean hover = themeClip.contains(mouseX, mouseY) && r.contains(mouseX, mouseY);
		ctx.fill(r.x, r.y, r.right(), r.bottom(), hover ? pal.hover : pal.line);
		ctx.fill(r.x + 1, r.y + 1, r.right() - 1, r.bottom() - 1, hover ? pal.panel3 : pal.panel2);
		ctx.drawText(textRenderer, "< " + shown + " >", r.x + 5, r.y + 4, hover ? pal.accent : pal.text, false);
		hudHits.add(new ThemeHit("hudcycle", key, r));
		return y + 18;
	}

	private int hudSlider(DrawContext ctx, String key, String label, int sx, int y, int sw, int mouseX, int mouseY) {
		double[] spec = HUD_SLIDERS.get(key);
		double v = HudManager.num(key, spec[0]);
		ctx.drawText(textRenderer, label, sx + 8, y + 4, pal.muted, false);
		int bw = 110, bh = 16;
		int bx = sx + sw - bw;
		Rect bar = new Rect(bx, y, bw, bh);
		boolean hover = themeClip.contains(mouseX, mouseY) && bar.contains(mouseX, mouseY);
		ctx.fill(bx - 1, y - 1, bx + bw + 1, y + bh + 1, hover ? pal.accent : pal.line2);
		ctx.fill(bx, y, bx + bw, y + bh, pal.panel2);
		double ratio = (v - spec[0]) / Math.max(0.0001, spec[1] - spec[0]);
		int fillW = (int) Math.round((bw - 8) * Math.max(0, Math.min(1, ratio)));
		if (fillW > 0) {
			ctx.fill(bx + 3, y + 6, bx + 3 + fillW, y + 10, pal.primaryLo);
			ctx.fill(bx + 3, y + 6, bx + 3 + fillW, y + 7, pal.primary);
		}
		int kx = bx + 3 + fillW - 2;
		ctx.fill(kx, y + 3, kx + 4, y + 13, hover ? pal.accent : pal.primary);
		String val = spec[2] < 1 ? String.format(Locale.ROOT, "%.2f", v) : String.valueOf(Math.round(v));
		if (key.equals("hud.opacity") || key.equals("hud.map.opacity")) val = Math.round(v) + "%";
		ctx.drawText(textRenderer, val, sx + sw - 110 - 5 - textRenderer.getWidth(val), y + 4, pal.primaryDim | 0xFF000000, false);
		hudHits.add(new ThemeHit("hudslider", key, bar));
		return y + 18;
	}

	private int hudHex(DrawContext ctx, String key, String label, int sx, int y, int sw, int mouseX, int mouseY) {
		ctx.drawText(textRenderer, label, sx + 8, y + 4, pal.muted, false);
		int bw = 70, bh = 16;
		Rect box = new Rect(sx + sw - bw, y, bw, bh);
		boolean editing = key.equals(hudEditKey);
		boolean hover = themeClip.contains(mouseX, mouseY) && box.contains(mouseX, mouseY);
		String cur = HudManager.text(key, "");
		int color = cur == null || cur.isEmpty() ? ThemeManager.palette().panel2 : ThemeManager.parseHex(cur);
		if (color == 0) color = pal.panel2;
		ctx.fill(box.x - 1, box.y - 1, box.right() + 1, box.bottom() + 1, editing ? pal.accent : (hover ? pal.hover : pal.line));
		ctx.fill(box.x, box.y, box.right(), box.bottom(), ThemeManager.mix(color, 0xFF000000, 0.25f));
		boolean dark = (((color >> 16) & 255) * 299 + ((color >> 8) & 255) * 587 + (color & 255) * 114) < 128000;
		String shown = editing ? hudEditText + "_" : (cur == null || cur.isEmpty() ? "AUTO" : cur);
		ctx.drawText(textRenderer, shown, box.x + 4, box.y + 4, dark ? 0xFFF5F5F5 : 0xFF101010, false);
		hudHits.add(new ThemeHit("hudhex", key, box));
		return y + 18;
	}

	private int hudArrayValue(DrawContext ctx, Module m, Module.Value v, int sx, int y, int sw, int mouseX, int mouseY) {
		boolean on = HudManager.arrayValueSelected(m.getId(), v.getId());
		String label = (m.getName() + " // " + v.getLabel()).toUpperCase(Locale.ROOT);
		ctx.drawText(textRenderer, label, sx + 8, y + 4, on ? pal.text : pal.muted, false);
		Rect r = new Rect(sx + sw - 42, y, 42, 16);
		boolean hover = themeClip.contains(mouseX, mouseY) && r.contains(mouseX, mouseY);
		ctx.fill(r.x, r.y, r.right(), r.bottom(), on ? pal.primary : (hover ? pal.hover : pal.line));
		ctx.fill(r.x + 1, r.y + 1, r.right() - 1, r.bottom() - 1, on ? pal.primaryDim : pal.panel2);
		String t = on ? "ON" : "OFF";
		ctx.drawText(textRenderer, t, r.x + (42 - textRenderer.getWidth(t)) / 2, r.y + 4, on ? pal.white : pal.muted, false);
		hudHits.add(new ThemeHit("arrval", m.getId() + ":" + v.getId(), r));
		return y + 18;
	}

	private void drawHudPage(DrawContext ctx, int mouseX, int mouseY) {
		hudHits.clear();
		int sx = contentX + 12;
		int sw = contentRight - 12 - sx;
		int clipTop = bodyTop + 48;
		themeClip = new Rect(contentX + 6, clipTop, contentRight - contentX - 8, footerY - 2 - clipTop);
		int y = clipTop + 2 - (int) themeScroll;
		ctx.enableScissor(themeClip.x, themeClip.y, themeClip.right(), themeClip.bottom());

		y = hudToggle(ctx, "hud.enabled", "HUD ENABLED", sx, y, sw, mouseX, mouseY);
		y = hudSlider(ctx, "hud.scale", "GLOBAL SCALE", sx, y, sw, mouseX, mouseY);
		y = hudSlider(ctx, "hud.opacity", "GLOBAL OPACITY", sx, y, sw, mouseX, mouseY);
		y = hudSlider(ctx, "hud.spacing", "ELEMENT SPACING", sx, y, sw, mouseX, mouseY);

		Rect ed = new Rect(sx, y + 3, 96, 18);
		boolean hov = themeClip.contains(mouseX, mouseY) && ed.contains(mouseX, mouseY);
		ctx.fill(ed.x, ed.y, ed.right(), ed.bottom(), hov ? pal.accent : pal.primary);
		ctx.fill(ed.x + 1, ed.y + 1, ed.right() - 1, ed.bottom() - 1, pal.primaryDim);
		String edl = "HUD EDITOR";
		ctx.drawText(textRenderer, edl, ed.x + (96 - textRenderer.getWidth(edl)) / 2, ed.y + 5, hov ? pal.white : pal.text, false);
		hudHits.add(new ThemeHit("hudbtn", "editor", ed));
		Rect rs = new Rect(sx + 102, y + 3, 84, 18);
		boolean hov2 = themeClip.contains(mouseX, mouseY) && rs.contains(mouseX, mouseY);
		ctx.fill(rs.x, rs.y, rs.right(), rs.bottom(), hov2 ? pal.accent : pal.line2);
		ctx.fill(rs.x + 1, rs.y + 1, rs.right() - 1, rs.bottom() - 1, hov2 ? pal.primaryDim : pal.panel3);
		String rsl = "RESET HUD";
		ctx.drawText(textRenderer, rsl, rs.x + (84 - textRenderer.getWidth(rsl)) / 2, rs.y + 5, hov2 ? pal.white : pal.text, false);
		hudHits.add(new ThemeHit("hudbtn", "reset", rs));
		ctx.drawText(textRenderer, "EDITOR: DRAG, G=SNAP, R=RESET ALL", sx + 192, y + 8, pal.muted, false);
		y += 24;

		y = hudSection(ctx, "fps", "FPS COUNTER", sx, y, sw, mouseX, mouseY);
		if (openHudSections.contains("fps")) {
			y = hudToggle(ctx, "hud.fps.show", "SHOW FPS", sx, y, sw, mouseX, mouseY);
			y = hudCycle(ctx, "hud.fps.format", "FORMAT", sx, y, sw, mouseX, mouseY);
			y = hudSlider(ctx, "hud.fps.interval", "UPDATE INTERVAL (FRAMES)", sx, y, sw, mouseX, mouseY);
			y = hudToggle(ctx, "hud.fps.bg", "BACKGROUND", sx, y, sw, mouseX, mouseY);
			y = hudToggle(ctx, "hud.fps.border", "BORDER", sx, y, sw, mouseX, mouseY);
			y = hudHex(ctx, "hud.fps.color", "TEXT COLOR (HEX, EMPTY = THEME)", sx, y, sw, mouseX, mouseY);
		}
		y = hudSection(ctx, "ping", "PING COUNTER", sx, y, sw, mouseX, mouseY);
		if (openHudSections.contains("ping")) {
			y = hudToggle(ctx, "hud.ping.show", "SHOW PING", sx, y, sw, mouseX, mouseY);
			y = hudToggle(ctx, "hud.ping.label", "PING LABEL", sx, y, sw, mouseX, mouseY);
			y = hudToggle(ctx, "hud.ping.bg", "BACKGROUND", sx, y, sw, mouseX, mouseY);
			y = hudToggle(ctx, "hud.ping.border", "BORDER", sx, y, sw, mouseX, mouseY);
			y = hudHex(ctx, "hud.ping.color", "TEXT COLOR (HEX, EMPTY = THEME)", sx, y, sw, mouseX, mouseY);
		}
		y = hudSection(ctx, "arraylist", "ARRAY LIST", sx, y, sw, mouseX, mouseY);
		if (openHudSections.contains("arraylist")) {
			y = hudToggle(ctx, "hud.arraylist.show", "SHOW ARRAY LIST", sx, y, sw, mouseX, mouseY);
			y = hudCycle(ctx, "hud.arraylist.corner", "ALIGNMENT", sx, y, sw, mouseX, mouseY);
			y = hudSlider(ctx, "hud.arraylist.size", "TEXT SIZE", sx, y, sw, mouseX, mouseY);
			y = hudSlider(ctx, "hud.arraylist.gap", "ITEM GAP", sx, y, sw, mouseX, mouseY);
			y = hudSlider(ctx, "hud.arraylist.pad", "PADDING", sx, y, sw, mouseX, mouseY);
			y = hudSlider(ctx, "hud.arraylist.speed", "ANIMATION SPEED", sx, y, sw, mouseX, mouseY);
			y = hudToggle(ctx, "hud.arraylist.bg", "MODULE BACKGROUND", sx, y, sw, mouseX, mouseY);
			y = hudToggle(ctx, "hud.arraylist.border", "BORDER", sx, y, sw, mouseX, mouseY);
			y = hudToggle(ctx, "hud.arraylist.suffix", "SHOW SUFFIX", sx, y, sw, mouseX, mouseY);
			ctx.drawText(textRenderer, "ARRAY LIST VALUES (CLICK TO ADD OR REMOVE)", sx + 8, y + 4, pal.muted, false);
			y += 12;
			for (Module vm : Modules.all()) {
				for (Module.Value v : vm.getValues()) {
					y = hudArrayValue(ctx, vm, v, sx, y, sw, mouseX, mouseY);
				}
			}
			y = hudToggle(ctx, "hud.arraylist.catcolor", "CATEGORY COLORS", sx, y, sw, mouseX, mouseY);
			y = hudHex(ctx, "hud.arraylist.color", "TEXT COLOR OVERRIDE (HEX)", sx, y, sw, mouseX, mouseY);
		}
		y = hudSection(ctx, "map", "DONUT SMP REGION MAP", sx, y, sw, mouseX, mouseY);
		if (openHudSections.contains("map")) {
			y = hudToggle(ctx, "hud.map.show", "SHOW MAP", sx, y, sw, mouseX, mouseY);
			y = hudSlider(ctx, "hud.map.size", "MAP SIZE", sx, y, sw, mouseX, mouseY);
			y = hudSlider(ctx, "hud.map.zoom", "ZOOM", sx, y, sw, mouseX, mouseY);
			y = hudSlider(ctx, "hud.map.opacity", "MAP OPACITY", sx, y, sw, mouseX, mouseY);
			y = hudToggle(ctx, "hud.map.rounded", "ROUNDED CORNERS", sx, y, sw, mouseX, mouseY);
			y = hudToggle(ctx, "hud.map.border", "BORDER", sx, y, sw, mouseX, mouseY);
			y = hudToggle(ctx, "hud.map.legend", "COLOR LEGEND", sx, y, sw, mouseX, mouseY);
			y = hudHex(ctx, "hud.map.color", "MAP TINT/COLOR (HEX)", sx, y, sw, mouseX, mouseY);
			ctx.drawText(textRenderer, "MAP: BUILT-IN DONUT SMP REGION MAP. RED DOT = YOUR POSITION.", sx + 8, y + 4, pal.primaryDim | 0xFF000000, false);
			y += 12;
			ctx.drawText(textRenderer, "OPTIONAL: config/nyx/donut_map.png OVERRIDES THE MAP. F5 IN EDITOR RELOADS.", sx + 8, y + 4, pal.primaryDim | 0xFF000000, false);
			y += 16;
		}
		y = hudSection(ctx, "blockcount", "BLOCK COUNT", sx, y, sw, mouseX, mouseY);
		if (openHudSections.contains("blockcount")) {
			y = hudToggle(ctx, "hud.blockcount.show", "SHOW BLOCK COUNT", sx, y, sw, mouseX, mouseY);
			y = hudToggle(ctx, "hud.blockcount.bg", "BACKGROUND", sx, y, sw, mouseX, mouseY);
			y = hudToggle(ctx, "hud.blockcount.border", "BORDER", sx, y, sw, mouseX, mouseY);
			y = hudHex(ctx, "hud.blockcount.color", "TEXT COLOR (HEX)", sx, y, sw, mouseX, mouseY);
			ctx.drawText(textRenderer, "BLOCK COUNT: GENERAL > BLOCK COUNT IN SCAFFOLD", sx + 8, y + 4, pal.primaryDim | 0xFF000000, false);
			y += 16;
		}
		y = hudSection(ctx, "notifications", "NOTIFICATIONS", sx, y, sw, mouseX, mouseY);
		if (openHudSections.contains("notifications")) {
			y = hudToggle(ctx, "hud.notifications.show", "SHOW NOTIFICATIONS", sx, y, sw, mouseX, mouseY);
			y = hudSlider(ctx, "hud.notifications.duration", "SHOW TIME (SECONDS)", sx, y, sw, mouseX, mouseY);
			y = hudToggle(ctx, "hud.notifications.sound", "NOTIFICATION SOUND", sx, y, sw, mouseX, mouseY);
			y = hudToggle(ctx, "hud.notifications.bg", "BACKGROUND", sx, y, sw, mouseX, mouseY);
			y = hudToggle(ctx, "hud.notifications.border", "BORDER", sx, y, sw, mouseX, mouseY);
			y = hudHex(ctx, "hud.notifications.color", "TITLE COLOR (HEX, EMPTY = AUTO)", sx, y, sw, mouseX, mouseY);
			ctx.drawText(textRenderer, "MODULE ON/OFF, CONFIGS, FRIENDS AND ALERTS SHOW HERE", sx + 8, y + 4, pal.primaryDim | 0xFF000000, false);
			y += 16;
		}
		ctx.disableScissor();
		int total = y - (clipTop + 2) + (int) themeScroll;
		maxThemeScroll = Math.max(0, total - (themeClip.h - 2));
		themeScroll = Math.max(0, Math.min(themeScroll, maxThemeScroll));
	}

	private void handleHudClick(double mx, double my) {
		boolean inClip = themeClip.contains(mx, my);
		for (ThemeHit h : hudHits) {
			if (!inClip || !h.r.contains(mx, my)) continue;
			switch (h.kind) {
				case "hudsection" -> {
					finishHudEdit();
					UiSound.click();
					if (!openHudSections.remove(h.arg)) openHudSections.add(h.arg);
				}
				case "hudtoggle" -> {
					finishHudEdit();
					boolean nv = !HudManager.bool(h.arg);
					HudManager.setBool(h.arg, nv);
					UiSound.toggle(nv);
				}
				case "hudcycle" -> {
					finishHudEdit();
					String[][] modes = HUD_MODES.get(h.arg);
					String cur = HudManager.mode(h.arg, modes[0][0]);
					int idx = 0;
					for (int i = 0; i < modes.length; i++) if (modes[i][0].equals(cur)) idx = i;
					HudManager.setMode(h.arg, modes[(idx + 1) % modes.length][0]);
					UiSound.click();
				}
				case "hudslider" -> {
					finishHudEdit();
					draggingHudSlider = h.arg;
					setHudSliderFromMouse(h, mx);
					UiSound.click();
				}
				case "hudhex" -> {
					if (!h.arg.equals(hudEditKey)) {
						finishHudEdit();
						hudEditKey = h.arg;
						hudEditText = HudManager.text(h.arg, "");
						themeError = null;
						UiSound.click();
					}
				}
				case "hudbtn" -> {
					finishHudEdit();
					if (h.arg.equals("editor")) {
						close();
						if (this.client != null) this.client.setScreen(new HudEditorScreen());
					} else {
						HudManager.resetAll();
						UiSound.click();
					}
				}
				case "arrval" -> {
					finishHudEdit();
					int idx = h.arg.indexOf(':');
					if (idx > 0) {
						HudManager.toggleArrayValue(h.arg.substring(0, idx), h.arg.substring(idx + 1));
						UiSound.click();
					}
				}
				default -> {
				}
			}
			return;
		}
		finishHudEdit();
	}

	private void setHudSliderFromMouse(ThemeHit h, double mx) {
		double[] spec = HUD_SLIDERS.get(h.kind.equals("hudslider") ? h.arg : "");
		if (spec == null) return;
		double ratio = (mx - h.r.x) / Math.max(1, h.r.w);
		ratio = Math.max(0, Math.min(1, ratio));
		double v = spec[0] + ratio * (spec[1] - spec[0]);
		v = Math.round(v / spec[2]) * spec[2];
		v = Math.max(spec[0], Math.min(spec[1], v));
		HudManager.setNum(h.arg, v);
	}

	private void finishHudEdit() {
		if (hudEditKey == null) return;
		String txt = hudEditText.trim();
		if (txt.isEmpty()) {
			HudManager.setText(hudEditKey, "");
			themeError = null;
		} else {
			String hex = txt.startsWith("#") ? txt.substring(1) : txt;
			if (ThemeManager.parseHex(hex) == 0) {
				themeError = "BAD HEX - USE 6 OR 8 HEX DIGITS";
				UiSound.error();
			} else {
				HudManager.setText(hudEditKey, hex.toUpperCase(Locale.ROOT));
				themeError = null;
			}
		}
		hudEditKey = null;
		hudEditText = "";
	}

	private void drawSettingsTabs(DrawContext ctx, int mouseX, int mouseY) {
		settingsTabHits.clear();
		int x = contentX + 12;
		int y = bodyTop + 30;
		for (String[] t : SETTINGS_TABS) {
			int w = textRenderer.getWidth(t[1]) + 18;
			Rect r = new Rect(x, y, w, 17);
			boolean active = settingsPage.equals(t[0]);
			boolean hover = r.contains(mouseX, mouseY);
			roundRect(ctx, r.x, r.y, r.w, r.h, 8, active ? pal.primary : withAlpha(pal.white, hover ? 44 : 24));
			roundRect(ctx, r.x + 1, r.y + 1, r.w - 2, r.h - 2, 7, active ? withAlpha(pal.primary, 235) : withAlpha(pal.panel2, 210));
			ctx.drawText(textRenderer, t[1], r.x + 9, r.y + 5, active ? pal.white : withAlpha(pal.white, 190), false);
			settingsTabHits.add(new ThemeHit("settings", t[0], r));
			x += w + 6;
		}
	}

	private void drawThemePage(DrawContext ctx, int mouseX, int mouseY) {
		themeHits.clear();
		int sx = contentX + 12;
		int sw = contentRight - 12 - sx;
		int clipTop = bodyTop + 48;
		themeClip = new Rect(contentX + 6, clipTop, contentRight - contentX - 8, footerY - 2 - clipTop);
		int y = clipTop + 2 - (int) themeScroll;
		ctx.enableScissor(themeClip.x, themeClip.y, themeClip.right(), themeClip.bottom());

		ctx.drawText(textRenderer, "PRESET THEMES", sx, y, pal.muted, false);
		y += 11;
		int cols = 4, gap = 4;
		int cw = (sw - gap * (cols - 1)) / cols;
		for (int i = 0; i < ThemeManager.PRESET_IDS.length; i++) {
			int col = i % cols, row = i / cols;
			Rect r = new Rect(sx + col * (cw + gap), y + row * 20, cw, 18);
			String id = ThemeManager.PRESET_IDS[i];
			boolean active = id.equals(ThemeManager.currentId());
			boolean hover = themeClip.contains(mouseX, mouseY) && r.contains(mouseX, mouseY);
			ctx.fill(r.x, r.y, r.right(), r.bottom(), active ? pal.primary : (hover ? pal.hover : pal.line));
			ctx.fill(r.x + 1, r.y + 1, r.right() - 1, r.bottom() - 1, active ? pal.primaryDim : pal.panel2);
			String nm = ThemeManager.PRESET_NAMES[i];
			ctx.drawText(textRenderer, nm, r.x + (cw - textRenderer.getWidth(nm)) / 2, r.y + 5,
					active ? pal.white : (hover ? pal.text : pal.muted), false);
			themeHits.add(new ThemeHit("preset", id, r));
		}
		y += 3 * 20 + 6;

		ctx.drawText(textRenderer, "CUSTOM COLORS", sx, y, pal.muted, false);
		y += 11;
		int ggap = 6;
		int cellW = (sw - ggap) / 2;
		for (int i = 0; i <= ThemeManager.CUSTOM_KEYS.length; i++) {
			int col = i % 2, row = i / 2;
			Rect cell = new Rect(sx + col * (cellW + ggap), y + row * 20, cellW, 18);
			if (i == ThemeManager.CUSTOM_KEYS.length) {
				boolean on = ThemeManager.customGlass();
				boolean hover = themeClip.contains(mouseX, mouseY) && cell.contains(mouseX, mouseY);
				Rect r = new Rect(cell.x, cell.y + 1, cellW, 16);
				ctx.fill(r.x, r.y, r.right(), r.bottom(), on ? pal.primary : (hover ? pal.hover : pal.line));
				ctx.fill(r.x + 1, r.y + 1, r.right() - 1, r.bottom() - 1, on ? pal.primaryDim : pal.panel2);
				ctx.drawText(textRenderer, "GLASS (CUSTOM): " + (on ? "ON" : "OFF"), r.x + 4, r.y + 4,
						on ? pal.white : pal.muted, false);
				themeHits.add(new ThemeHit("glass", "", r));
				continue;
			}
			String key = ThemeManager.CUSTOM_KEYS[i];
			ctx.drawText(textRenderer, ThemeManager.CUSTOM_LABELS[i], cell.x, cell.y + 5, pal.muted, false);
			int bw = 70, bh = 16;
			Rect box = new Rect(cell.right() - bw, cell.y + 1, bw, bh);
			boolean editing = key.equals(editingThemeKey);
			boolean hover = themeClip.contains(mouseX, mouseY) && box.contains(mouseX, mouseY);
			int color = ThemeManager.customColor(key);
			ctx.fill(box.x - 1, box.y - 1, box.right() + 1, box.bottom() + 1,
					editing ? pal.accent : (hover ? pal.hover : pal.line));
			ctx.fill(box.x, box.y, box.right(), box.bottom(), ThemeManager.mix(color, 0xFF000000, 0.25f));
			boolean dark = (((color >> 16) & 255) * 299 + ((color >> 8) & 255) * 587 + (color & 255) * 114) < 128000;
			String shown = editing ? editingThemeText + "_" : ThemeManager.customHex(key);
			ctx.drawText(textRenderer, shown, box.x + 4, box.y + 4, dark ? 0xFFF5F5F5 : 0xFF101010, false);
			themeHits.add(new ThemeHit("color", key, box));
		}
		y += 5 * 20 + 2;

		y = drawThemeSlider(ctx, "opacity", "OPACITY", ThemeManager.opacity(), 100, sx, y, sw, mouseX, mouseY, false);
		y = drawThemeSlider(ctx, "blur", ThemeManager.isGlass() ? "BLUR" : "BLUR (GLASS ONLY)", ThemeManager.blur(), 10,
				sx, y, sw, mouseX, mouseY, false);

		Rect rb = new Rect(sx, y + 3, 116, 18);
		boolean hover = themeClip.contains(mouseX, mouseY) && rb.contains(mouseX, mouseY);
		ctx.fill(rb.x, rb.y, rb.right(), rb.bottom(), hover ? pal.accent : pal.line2);
		ctx.fill(rb.x + 1, rb.y + 1, rb.right() - 1, rb.bottom() - 1, hover ? pal.primaryDim : pal.panel3);
		String rl = "RESET TO DEFAULT";
		ctx.drawText(textRenderer, rl, rb.x + (116 - textRenderer.getWidth(rl)) / 2, rb.y + 5, hover ? pal.white : pal.text, false);
		themeHits.add(new ThemeHit("reset", "", rb));
		String note = themeError != null ? themeError : "LIVE PREVIEW - AUTO-SAVED";
		ctx.drawText(textRenderer, note, sx + 122, rb.y + 5, themeError != null ? pal.accent : pal.muted, false);
		y += 29;
		ctx.disableScissor();

		int total = y - (clipTop + 2) + (int) themeScroll;
		maxThemeScroll = Math.max(0, total - (themeClip.h - 2));
		themeScroll = Math.max(0, Math.min(themeScroll, maxThemeScroll));
	}

	private int drawThemeSlider(DrawContext ctx, String id, String label, int value, int max, int sx, int y, int sw,
			int mouseX, int mouseY, boolean disabled) {
		String val = id.equals("opacity") ? value + "%" : String.valueOf(value);
		ctx.drawText(textRenderer, label + "  " + val, sx, y + 4, pal.muted, false);
		int bw = 110, bh = 16;
		int bx = sx + sw - bw;
		Rect bar = new Rect(bx, y, bw, bh);
		boolean hover = themeClip.contains(mouseX, mouseY) && bar.contains(mouseX, mouseY);
		ctx.fill(bx - 1, y - 1, bx + bw + 1, y + bh + 1, hover ? pal.accent : pal.line2);
		ctx.fill(bx, y, bx + bw, y + bh, pal.panel2);
		int fillW = (int) Math.round((bw - 8) * (value / (double) Math.max(1, max)));
		if (fillW > 0) {
			ctx.fill(bx + 3, y + 6, bx + 3 + fillW, y + 10, pal.primaryLo);
			ctx.fill(bx + 3, y + 6, bx + 3 + fillW, y + 7, pal.primary);
		}
		int kx = bx + 3 + fillW - 2;
		ctx.fill(kx, y + 3, kx + 4, y + 13, hover ? pal.accent : pal.primary);
		themeHits.add(new ThemeHit(id, "", bar));
		return y + 20;
	}

	private void handleThemeClick(double mx, double my) {
		boolean inClip = themeClip.contains(mx, my);
		for (ThemeHit h : themeHits) {
			if (!inClip || !h.r.contains(mx, my)) continue;
			switch (h.kind) {
				case "preset" -> {
					finishThemeEdit();
					ThemeManager.applyPreset(h.arg);
					UiSound.click();
					themeError = null;
				}
				case "color" -> {
					if (!h.arg.equals(editingThemeKey)) {
						finishThemeEdit();
						editingThemeKey = h.arg;
						editingThemeText = ThemeManager.customHex(h.arg);
						themeError = null;
						UiSound.click();
					}
				}
				case "glass" -> {
					finishThemeEdit();
					ThemeManager.setCustomGlass(!ThemeManager.customGlass());
					themeError = null;
					UiSound.toggle(ThemeManager.customGlass());
				}
				case "opacity", "blur" -> {
					finishThemeEdit();
					draggingThemeSlider = h.kind;
					setThemeSliderFromMouse(h, mx);
					UiSound.click();
				}
				case "reset" -> {
					finishThemeEdit();
					ThemeManager.resetToDefault();
					UiSound.click();
					themeError = null;
				}
				default -> {
				}
			}
			return;
		}
		finishThemeEdit();
	}

	private void setThemeSliderFromMouse(ThemeHit h, double mx) {
		double ratio = (mx - h.r.x) / Math.max(1, h.r.w);
		ratio = Math.max(0, Math.min(1, ratio));
		if (h.kind.equals("opacity")) ThemeManager.setOpacity((int) Math.round(ratio * 100));
		else ThemeManager.setBlur((int) Math.round(ratio * 10));
	}

	private void finishThemeEdit() {
		if (editingThemeKey == null) return;
		if (!ThemeManager.setCustomHex(editingThemeKey, editingThemeText)) {
			themeError = "BAD HEX - USE 6 OR 8 HEX DIGITS";
			UiSound.error();
		} else {
			themeError = null;
		}
		editingThemeKey = null;
		editingThemeText = "";
	}

	private void drawFooter(DrawContext ctx, int left, int right) {
		roundRect(ctx, left, footerY, right - left, 1, 0, withAlpha(pal.white, 16));
		boolean on = (System.currentTimeMillis() / 600) % 2 == 0;
		roundRect(ctx, left + 2, footerY + 7, 5, 5, 3, on ? pal.primary : withAlpha(pal.primary, 100));
		ctx.drawText(textRenderer, "READY", left + 11, footerY + 5, withAlpha(pal.white, 130), false);

		if (keybindListening != null) {
			String hint = "KEYBIND // PRESS A KEY OR MOUSE BUTTON  ESC = CANCEL  BACKSPACE = CLEAR";
			ctx.drawText(textRenderer, hint, right - 2 - textRenderer.getWidth(hint), footerY + 5, pal.accent, false);
			return;
		}
		if (editingThemeKey != null || hudEditKey != null) {
			String hint = editingThemeKey != null ? "HEX // ENTER = APPLY  ESC = CANCEL" : "HUD COLOR HEX // ENTER = APPLY  EMPTY = AUTO";
			ctx.drawText(textRenderer, hint, right - 2 - textRenderer.getWidth(hint), footerY + 5, pal.accent, false);
			return;
		}
		if (editingOption != null) {
			String hint = "TEXT // ENTER = DONE  ESC = CANCEL";
			ctx.drawText(textRenderer, hint, right - 2 - textRenderer.getWidth(hint), footerY + 5, pal.accent, false);
			return;
		}

		if (searchFocused) {
			String hint = "SEARCH // TYPE TO FILTER  ESC = CLEAR";
			ctx.drawText(textRenderer, hint, right - 2 - textRenderer.getWidth(hint), footerY + 5, pal.accent, false);
			return;
		}

		String keybind = "KEYBIND: " + keyName(ConfigManager.get().menuKey);
		ctx.drawText(textRenderer, keybind, right - 2 - textRenderer.getWidth(keybind), footerY + 5, withAlpha(pal.white, 140), false);
	}

	/* ---------- rounded glass helpers ---------- */

	private static int withAlpha(int color, int alpha) {
		return (color & 0xFFFFFF) | ((alpha & 0xFF) << 24);
	}

	/** Filled rounded rectangle, drawn as one horizontal fill per pixel row. */
	private static void roundRect(DrawContext ctx, int x, int y, int w, int h, int radius, int color) {
		if (w <= 0 || h <= 0) return;
		int r = Math.max(0, Math.min(radius, Math.min(w, h) / 2));
		if (r == 0) {
			ctx.fill(x, y, x + w, y + h, color);
			return;
		}
		for (int i = 0; i < h; i++) {
			int inset = 0;
			if (i < r) {
				double d = r - 0.5 - i;
				inset = (int) Math.round(r - Math.sqrt(Math.max(0.0, (double) r * r - d * d)));
			} else if (i >= h - r) {
				double d = r - 0.5 - (h - 1 - i);
				inset = (int) Math.round(r - Math.sqrt(Math.max(0.0, (double) r * r - d * d)));
			}
			ctx.fill(x + inset, y + i, x + w - inset, y + i + 1, color);
		}
	}

	/** Draws text at a larger scale, for page titles and headings. */
	private void drawScaledText(DrawContext ctx, String text, int x, int y, int color, float scale, boolean bold) {
		var matrices = ctx.getMatrices();
		matrices.pushMatrix();
		matrices.translate((float) x, (float) y);
		matrices.scale(scale, scale);
		if (bold) drawBold(ctx, text, 0, 0, color, false);
		else ctx.drawText(textRenderer, text, 0, 0, color, false);
		matrices.popMatrix();
	}

	/** Small 7x7 pixel icon for a sidebar tab. */
	private void drawTabIcon(DrawContext ctx, Tab tab, int x, int y, int color) {
		String[] icon = tabIcon(tab);
		for (int row = 0; row < icon.length; row++) {
			String line = icon[row];
			for (int col = 0; col < line.length(); col++) {
				if (line.charAt(col) == '#') ctx.fill(x + col, y + row, x + col + 1, y + row + 1, color);
			}
		}
	}

	private static String[] tabIcon(Tab tab) {
		if (tab.settings) return new String[] { ".#.#.#.", "#######", ".#...#.", "#..#..#", ".#...#.", "#######", ".#.#.#." };
		if (!tab.view.equals("category")) {
			return switch (tab.view) {
				case "all" -> new String[] { "###.###", "###.###", "###.###", ".......", "###.###", "###.###", "###.###" };
				case "enabled" -> new String[] { ".......", "......#", ".....##", "#...##.", "##.##..", ".###...", "..#...." };
				case "favorites" -> new String[] { "...#...", "..#.#..", "#######", ".#####.", "..###..", ".##.##.", "#.....#" };
				default -> new String[] { ".......", ".......", "...#...", "..###..", ".#####.", ".......", "......." };
			};
		}
		if (tab.category == null) return new String[] { ".......", "..###..", ".#####.", ".#####.", ".#####.", "..###..", "......." };
		return switch (tab.category) {
			case COMBAT -> new String[] { "......#", ".....##", "....##.", "...##..", "#.##...", ".##....", "##....." };
			case MOVEMENT -> new String[] { "...#...", "..###..", ".#####.", "###.###", "...#...", "...#...", "...#..." };
			case RENDER -> new String[] { ".......", "..###..", ".#...#.", "#..#..#", ".#...#.", "..###..", "......." };
			case VISUALS -> new String[] { "...#...", ".#.#.#.", "..###..", "###.###", "..###..", ".#.#.#.", "...#..." };
			case UTILITY -> new String[] { "...#...", "...#...", ".#####.", "#######", ".#####.", "...#...", "...#..." };
			case WORLD -> new String[] { ".#####.", "#..#..#", "#.###.#", "#..#..#", "#.###.#", "#..#..#", ".#####." };
			case INVENTORY -> new String[] { "#######", "#.....#", "#.###.#", "#.....#", "#######", "#.....#", "#######" };
			case NETWORK -> new String[] { "......#", "......#", "...#..#", "...#..#", "#..#..#", "#..#..#", "#######" };
			case MINIGAMES -> new String[] { ".......", ".#####.", "#..#..#", "#.###.#", "#..#..#", ".#####.", "......." };
			case MACRO -> new String[] { "##.....", "####...", "######.", "#######", "######.", "####...", "##....." };
			case OTHER -> new String[] { ".......", ".##.##.", ".##.##.", ".......", ".##.##.", ".##.##.", "......." };
			case DONUTSMP -> new String[] { ".#####.", "##...##", "#.....#", "#.....#", "#.....#", "##...##", ".#####." };
		};
	}

	private void drawBold(DrawContext ctx, String text, int x, int y, int color, boolean shadow) {
		ctx.drawText(textRenderer, Text.literal(text).formatted(Formatting.BOLD), x, y, color, shadow);
	}

	/* ---------- input ---------- */

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		updateLayout();

		// While a bind or the menu key is being captured, a mouse button becomes the bind.
		if (keybindListening != null || listening) {
			int button = click.button();
			if (button >= 0 && button <= Keybind.MAX_MOUSE_BUTTON) {
				int code = Keybind.mouseCode(button);
				if (keybindListening != null) {
					ConfigManager.setModuleKey(keybindListening.getId(), code);
					keybindListening = null;
				} else {
					ConfigManager.get().menuKey = code;
					ConfigManager.save();
					listening = false;
				}
				NyxClient.suppressKeyUntilRelease();
				UiSound.click();
			}
			return true;
		}

		// Middle click on a module card toggles its favorite mark.
		if (click.button() == 2) {
			if (inList(click.x(), click.y())) {
				for (Card c : cards) {
					if (c.contains(click.x(), click.y())) {
						NyxConfig cfg = ConfigManager.get();
						if (isFavorite(c.module)) cfg.favorites.remove(c.module.getId());
						else cfg.favorites.put(c.module.getId(), Boolean.TRUE);
						ConfigManager.save();
						UiSound.favorite();
						return true;
					}
				}
			}
			return true;
		}
		// Right click on a module card opens or closes its settings.
		if (click.button() == 1) {
			double rx = click.x();
			double ry = click.y();
			if (inList(rx, ry)) {
				for (KeybindRect r : keybindRects) {
					if (r.contains(rx, ry)) {
						finishEditing();
						ConfigManager.setModuleKey(r.module.getId(), -1);
						keybindListening = null;
						UiSound.click();
						return true;
					}
				}
				for (Card c : cards) {
					if (c.contains(rx, ry) && !c.module.getSettings().isEmpty()) {
						expandedModule = (expandedModule == c.module) ? null : c.module;
						listening = false;
						dragging = null;
						draggingOption = null;
						finishEditing();
						UiSound.click();
						return true;
					}
				}
			}
			return true;
		}
		if (click.button() != 0) return super.mouseClicked(click, doubled);

		double mx = click.x();
		double my = click.y();

		// Keybind row in an expanded module card.
		if (inList(mx, my)) {
			for (KeybindRect r : keybindRects) {
				if (r.contains(mx, my)) {
					finishEditing();
					keybindListening = (keybindListening == r.module) ? null : r.module;
					UiSound.click();
					return true;
				}
			}
		}
		if (keybindListening != null) keybindListening = null;

		if (editingOption != null) {
			boolean onEditor = false;
			for (SettingRect r : settingRects) {
				if (r.option == editingOption && r.contains(mx, my)) {
					onEditor = true;
					break;
				}
			}
			if (!onEditor) finishEditing();
		}

		// Click outside the window closes the menu.
		boolean inWindow = mx >= winX && mx < winX + winW && my >= winY && my < winY + winH;
		if (!inWindow) {
			close();
			return true;
		}
		if (closeRect.contains(mx, my)) {
			close();
			return true;
		}
		if (my < bodyTop) return true;

		// Sidebar tabs
		for (int i = 0; i < navRects.size(); i++) {
			if (navRects.get(i).contains(mx, my)) {
				Tab tab = tabs.get(i);
				listening = false;
				searchFocused = false;
				dragging = null;
				UiSound.click();
				if (tab.settings) {
					showingSettings = true;
				} else {
					showingSettings = false;
					category = tab.category;
					view = tab.view;
					scroll = 0;
					expandedModule = null;
				}
				return true;
			}
		}

		// Search bar (module views only).
		if (!showingSettings && searchRect.contains(mx, my)) {
			if (!searchText.isEmpty() && mx >= searchRect.right() - 18) {
				searchText = "";
			} else {
				finishEditing();
				keybindListening = null;
				searchFocused = true;
			}
			UiSound.click();
			return true;
		}
		searchFocused = false;

		if (mx < contentX || mx >= contentRight || my >= footerY) return true;

		if (showingSettings) {
			for (ThemeHit h : settingsTabHits) {
				if (h.r.contains(mx, my)) {
					if (!h.arg.equals(settingsPage)) {
						finishThemeEdit();
						finishHudEdit();
						editingConfigName = false;
						editingFriendAdd = false;
						UiSound.click();
						settingsPage = h.arg;
						themeScroll = 0;
						listening = false;
					}
					return true;
				}
			}
			if (settingsPage.equals("theme")) {
				handleThemeClick(mx, my);
				return true;
			}
			if (settingsPage.equals("hud")) {
				handleHudClick(mx, my);
				return true;
			}
			if (settingsPage.equals("friends")) {
				handleFriendsClick(mx, my);
				return true;
			}
			if (soundRect.contains(mx, my)) {
				editingConfigName = false;
				boolean on = !UiSound.enabled();
				if (on) {
					ConfigManager.get().toggles.put("ui.sounds", true);
					ConfigManager.save();
					UiSound.toggle(true);
				} else {
					UiSound.toggle(false);
					ConfigManager.get().toggles.put("ui.sounds", false);
					ConfigManager.save();
				}
				return true;
			}
			if (cfgNameRect.contains(mx, my)) {
				editingConfigName = true;
				listening = false;
				UiSound.click();
				return true;
			}
			if (cfgSaveRect.contains(mx, my) || cfgLoadRect.contains(mx, my)) {
				editingConfigName = false;
				if (cfgSaveRect.contains(mx, my)) {
					boolean ok = ConfigManager.saveProfile(cfgNameText);
					profileMsg = ok ? "CONFIG SAVED: " + ConfigManager.sanitizeProfileName(cfgNameText) : "ENTER A CONFIG NAME";
					if (ok) {
						UiSound.click();
						NotificationManager.success("CONFIG", "SAVED " + ConfigManager.sanitizeProfileName(cfgNameText));
					} else {
						UiSound.error();
						NotificationManager.error("CONFIG", "ENTER A CONFIG NAME");
					}
				} else {
					boolean ok = ConfigManager.loadProfile(cfgNameText);
					profileMsg = ok ? "CONFIG LOADED: " + ConfigManager.sanitizeProfileName(cfgNameText) : "CONFIG NOT FOUND";
					if (ok) {
						NyxClient.loadModules();
						UiSound.click();
						NotificationManager.success("CONFIG", "LOADED " + ConfigManager.sanitizeProfileName(cfgNameText));
					} else {
						UiSound.error();
						NotificationManager.error("CONFIG", "NOT FOUND");
					}
				}
				return true;
			}
			editingConfigName = false;
			if (rebindRect.contains(mx, my)) {
				listening = !listening;
				UiSound.click();
			} else if (resetRect.contains(mx, my)) {
				listening = false;
				ConfigManager.get().menuKey = GLFW.GLFW_KEY_RIGHT_ALT;
				ConfigManager.save();
				UiSound.click();
			} else if (listening) {
				listening = false;
			}
			return true;
		}

		if (inList(mx, my)) {
			for (SettingRect r : settingRects) {
				if (!r.contains(mx, my)) continue;
				Option o = r.option;
				switch (o.getType()) {
					case TOGGLE -> {
						o.toggle();
						UiSound.toggle(o.isEnabled());
						NyxClient.saveAll();
					}
					case MODE -> {
						o.cycleMode();
						UiSound.click();
						NyxClient.saveAll();
					}
					case MULTI -> {
						String[] choices = o.getChoices();
						int local = (int) Math.floor(my) - r.y - 14;
						if (choices != null && local >= 0) {
							int idx = local / 18;
							if (idx >= 0 && idx < choices.length) {
								o.toggleChoice(choices[idx]);
								UiSound.toggle(o.isChoiceSelected(choices[idx]));
								NyxClient.saveAll();
							}
						}
					}
					case SLIDER -> {
						draggingOption = o;
						setOptionSliderFromMouse(o, r, mx);
					}
					case TEXT, NUMBER -> {
						if (editingOption != o) startEditing(o);
					}
				}
				return true;
			}
			for (Card c : cards) {
				if (!c.contains(mx, my)) continue;
				Module m = c.module;
				if (!m.getSettings().isEmpty() && my > c.y + 28) continue;
				switch (m.getType()) {
					case TOGGLE -> {
						m.toggle();
						UiSound.toggle(m.isEnabled());
						NotificationManager.moduleToggle(m);
						NyxClient.saveAll();
					}
					case MODE -> {
						m.cycleMode();
						UiSound.click();
						NyxClient.saveAll();
					}
					case SLIDER -> {
						dragging = m;
						setSliderFromMouse(m, c, mx);
					}
				}
				return true;
			}
		}
		return true;
	}

	@Override
	public boolean mouseDragged(Click click, double offsetX, double offsetY) {
		if (draggingThemeSlider != null) {
			for (ThemeHit h : themeHits) {
				if (h.kind.equals(draggingThemeSlider)) {
					setThemeSliderFromMouse(h, click.x());
					return true;
				}
			}
		}
		if (draggingHudSlider != null) {
			for (ThemeHit h : hudHits) {
				if (h.kind.equals("hudslider") && h.arg.equals(draggingHudSlider)) {
					setHudSliderFromMouse(h, click.x());
					return true;
				}
			}
		}
		if (draggingOption != null) {
			updateLayout();
			for (SettingRect r : settingRects) {
				if (r.option == draggingOption) {
					setOptionSliderFromMouse(draggingOption, r, click.x());
					return true;
				}
			}
		}
		if (dragging != null) {
			updateLayout();
			for (Card c : cards) {
				if (c.module == dragging) {
					setSliderFromMouse(dragging, c, click.x());
					return true;
				}
			}
		}
		return super.mouseDragged(click, offsetX, offsetY);
	}

	@Override
	public boolean mouseReleased(Click click) {
		if (draggingThemeSlider != null) {
			draggingThemeSlider = null;
			UiSound.slider();
			return true;
		}
		if (draggingHudSlider != null) {
			draggingHudSlider = null;
			UiSound.slider();
			return true;
		}
		if (draggingOption != null) {
			draggingOption = null;
			NyxClient.saveAll();
			UiSound.slider();
			return true;
		}
		if (dragging != null) {
			dragging = null;
			NyxClient.saveAll();
			UiSound.slider();
			return true;
		}
		return super.mouseReleased(click);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		if (showingSettings && (settingsPage.equals("theme") || settingsPage.equals("hud"))) {
			if (themeClip.contains(mouseX, mouseY)) {
				double before = themeScroll;
				themeScroll = Math.max(0, Math.min(maxThemeScroll, themeScroll - verticalAmount * 16));
				if (themeScroll != before) UiSound.scroll();
				return true;
			}
			return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
		}
		if (!showingSettings && inList(mouseX, mouseY)) {
			double before = scroll;
			scroll = Math.max(0, Math.min(maxScroll, scroll - verticalAmount * 18));
			if (scroll != before) UiSound.scroll();
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
	}

	private void setSliderFromMouse(Module m, Card c, double mx) {
		int tx = c.x + 8;
		int tw = c.w - 16;
		double ratio = (mx - (tx + 2)) / Math.max(1, tw - 4);
		ratio = Math.max(0, Math.min(1, ratio));
		m.setValue(m.getMin() + ratio * (m.getMax() - m.getMin()));
	}

	@Override
	public boolean charTyped(CharInput input) {
		if (searchFocused) {
			int cp = input.codepoint();
			boolean printable = cp >= 32 && cp != 127 && input.isValidChar();
			if (printable) {
				String ch = new String(Character.toChars(cp));
				if (searchText.length() < 32) {
					searchText += ch;
					UiSound.type();
				}
			}
			return true;
		}
		if (editingConfigName || editingFriendAdd) {
			int cp = input.codepoint();
			boolean letter = (cp >= 'a' && cp <= 'z') || (cp >= 'A' && cp <= 'Z') || (cp >= '0' && cp <= '9');
			boolean extra = cp == '_' || (editingConfigName && cp == '-');
			if (letter || extra) {
				boolean added = false;
				if (editingConfigName && cfgNameText.length() < 20) {
					cfgNameText += (char) cp;
					added = true;
				}
				if (editingFriendAdd && friendAddText.length() < 16) {
					friendAddText += (char) cp;
					added = true;
				}
				if (added) UiSound.type();
			}
			return true;
		}
		if (hudEditKey != null) {
			int cp = input.codepoint();
			boolean ok = (cp >= '0' && cp <= '9') || (cp >= 'a' && cp <= 'f') || (cp >= 'A' && cp <= 'F') || cp == '#';
			if (ok && hudEditText.length() < 9) {
				hudEditText += (char) cp;
				UiSound.type();
			}
			return true;
		}
		if (editingThemeKey != null) {
			int cp = input.codepoint();
			boolean ok = (cp >= '0' && cp <= '9') || (cp >= 'a' && cp <= 'f') || (cp >= 'A' && cp <= 'F') || cp == '#';
			if (ok && editingThemeText.length() < 9) {
				editingThemeText += (char) cp;
				UiSound.type();
			}
			return true;
		}
		if (editingOption != null) {
			int cp = input.codepoint();
			boolean printable = cp >= 32 && cp != 127 && input.isValidChar();
			if (printable) {
				String ch = new String(Character.toChars(cp));
				if (editingOption.getType() == OptionType.NUMBER) {
					// Number fields take digits only, three of them (the max is 150).
					if (ch.charAt(0) >= '0' && ch.charAt(0) <= '9'
							&& editingOption.getText().length() < 3) {
						editingOption.setText(editingOption.getText() + ch);
						UiSound.type();
					}
				} else if (editingOption.getText().length() < 200) {
					editingOption.setText(editingOption.getText() + ch);
					UiSound.type();
				}
			}
			return true;
		}
		return super.charTyped(input);
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		if (searchFocused) {
			if (input.isEscape()) {
				if (!searchText.isEmpty()) searchText = "";
				else searchFocused = false;
				return true;
			}
			int key = input.key();
			if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
				searchFocused = false;
				return true;
			}
			if (key == GLFW.GLFW_KEY_BACKSPACE) {
				if (!searchText.isEmpty()) searchText = searchText.substring(0, searchText.length() - 1);
				return true;
			}
			return true;
		}
		if (keybindListening != null) {
			if (input.isEscape()) {
				keybindListening = null;
				return true;
			}
			int key = input.key();
			if (key == GLFW.GLFW_KEY_BACKSPACE || key == GLFW.GLFW_KEY_DELETE) {
				ConfigManager.setModuleKey(keybindListening.getId(), -1);
				keybindListening = null;
				return true;
			}
			int code = InputUtil.fromKeyCode(input).getCode();
			ConfigManager.setModuleKey(keybindListening.getId(), code);
			keybindListening = null;
			NyxClient.suppressKeyUntilRelease();
			UiSound.click();
			return true;
		}
		if (editingConfigName || editingFriendAdd) {
			if (input.isEscape()) {
				editingConfigName = false;
				editingFriendAdd = false;
				return true;
			}
			int key = input.key();
			if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
				if (editingFriendAdd) applyFriendAdd();
				else editingConfigName = false;
				return true;
			}
			if (key == GLFW.GLFW_KEY_BACKSPACE) {
				if (editingConfigName && !cfgNameText.isEmpty()) cfgNameText = cfgNameText.substring(0, cfgNameText.length() - 1);
				if (editingFriendAdd && !friendAddText.isEmpty()) friendAddText = friendAddText.substring(0, friendAddText.length() - 1);
				return true;
			}
			return true;
		}
		if (hudEditKey != null) {
			if (input.isEscape()) {
				hudEditKey = null;
				hudEditText = "";
				return true;
			}
			int key = input.key();
			if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
				finishHudEdit();
				return true;
			}
			if (key == GLFW.GLFW_KEY_BACKSPACE) {
				if (!hudEditText.isEmpty()) hudEditText = hudEditText.substring(0, hudEditText.length() - 1);
				return true;
			}
			return true;
		}
		if (editingThemeKey != null) {
			if (input.isEscape()) {
				editingThemeKey = null;
				editingThemeText = "";
				return true;
			}
			int key = input.key();
			if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
				finishThemeEdit();
				return true;
			}
			if (key == GLFW.GLFW_KEY_BACKSPACE) {
				if (!editingThemeText.isEmpty()) editingThemeText = editingThemeText.substring(0, editingThemeText.length() - 1);
				return true;
			}
			return true;
		}
		if (editingOption != null) {
			if (input.isEscape()) {
				finishEditing();
				return true;
			}
			int key = input.key();
			if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
				finishEditing();
				return true;
			}
			if (key == GLFW.GLFW_KEY_BACKSPACE) {
				String text = editingOption.getText();
				if (!text.isEmpty()) {
					editingOption.setText(text.substring(0, text.length() - 1));
				}
				return true;
			}
			return true;
		}

		if (input.isEscape()) {
			if (listening) {
				listening = false;
			} else {
				close();
			}
			return true;
		}

		if (listening) {
			int key = InputUtil.fromKeyCode(input).getCode();
			ConfigManager.get().menuKey = key;
			ConfigManager.save();
			listening = false;
			NyxClient.suppressKeyUntilRelease();
			UiSound.click();
			return true;
		}
		return super.keyPressed(input);
	}

	private void setOptionSliderFromMouse(Option o, SettingRect r, double mx) {
		int tx = r.x + 2;
		int tw = r.w - 4;
		double ratio = (mx - (tx + 1)) / Math.max(1, tw - 2);
		ratio = Math.max(0, Math.min(1, ratio));
		o.setValue(o.getMin() + ratio * (o.getMax() - o.getMin()));
	}
}
