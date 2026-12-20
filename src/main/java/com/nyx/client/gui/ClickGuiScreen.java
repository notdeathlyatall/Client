package com.nyx.client.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.lwjgl.glfw.GLFW;

import com.nyx.client.NyxClient;
import com.nyx.client.config.ConfigManager;
import com.nyx.client.module.Category;
import com.nyx.client.module.Module;
import com.nyx.client.module.ModuleType;
import com.nyx.client.module.Modules;
import com.nyx.client.module.Option;
import com.nyx.client.module.OptionType;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/**
 * NYX click GUI. Purple and black, hard pixel edges, Minecraft's pixel font.
 * Left sidebar = sections. Right side = module cards or the Settings page.
 */
public class ClickGuiScreen extends Screen {
	/* ---------- palette ---------- */
	private static final int BLACK = 0xFF000000;
	private static final int PANEL = 0xFF0D0616;
	private static final int PANEL2 = 0xFF130A1F;
	private static final int PANEL3 = 0xFF1A0D2B;
	private static final int LINE = 0xFF33184F;
	private static final int LINE2 = 0xFF4A2470;
	private static final int PURPLE = 0xFFA855F7;
	private static final int PURPLE_HI = 0xFFDCB8FF;
	private static final int PURPLE_LO = 0xFF7C3AED;
	private static final int PURPLE_DIM = 0xFF3B1D5E;
	private static final int TEXT = 0xFFEFE6FF;
	private static final int MUTED = 0xFFA58CC4;
	private static final int OFF = 0xFF241536;
	private static final int WHITE = 0xFFFFFFFF;
	private static final int DIM = 0xE8050208;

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

	private record Tab(Category category, boolean settings, String label) {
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

	private final List<Tab> tabs = new ArrayList<>();
	private final List<Rect> navRects = new ArrayList<>();
	private final List<Card> cards = new ArrayList<>();
	private final List<SettingRect> settingRects = new ArrayList<>();

	private Category category = Category.COMBAT;
	private boolean showingSettings = false;
	private boolean listening = false;
	private Module dragging = null;
	private Option draggingOption = null;
	private Option editingOption = null;
	private Module expandedModule = null;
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
		for (Category c : Category.values()) tabs.add(new Tab(c, false, c.title));
		tabs.add(new Tab(null, true, "SETTINGS"));
	}

	@Override
	public boolean shouldPause() {
		return false;
	}

	@Override
	public void removed() {
		finishEditing();
		listening = false;
		dragging = null;
		draggingOption = null;
		super.removed();
	}

	/* ---------- labels ---------- */

	private static String keyName(int keyCode) {
		try {
			String name = InputUtil.Type.KEYSYM.createFromCode(keyCode).getLocalizedText().getString();
			return name.toUpperCase(Locale.ROOT);
		} catch (Exception e) {
			return "KEY " + keyCode;
		}
	}

	/* ---------- layout ---------- */

	private static int optionHeight(Option o) {
		return switch (o.getType()) {
			case TOGGLE -> 18;
			case SLIDER -> 26;
			case MODE -> 20;
			case TEXT, NUMBER -> 34;
		};
	}

	private int cardHeight(Module m) {
		if (!m.getSettings().isEmpty()) {
			int h = 28;
			if (m == expandedModule) {
				h += 4;
				for (Option o : m.getSettings()) h += optionHeight(o);
				h += 4;
			}
			return h;
		}
		return switch (m.getType()) {
			case TOGGLE -> 42;
			case SLIDER -> 54;
			case MODE -> 50;
		};
	}

	private void updateLayout() {
		winW = Math.min(548, this.width - 12);
		winH = Math.min(338, this.height - 12);
		winX = (this.width - winW) / 2;
		winY = (this.height - winH) / 2;

		titleTop = winY + 3;
		bodyTop = titleTop + TITLE_H + 2;
		footerY = winY + winH - 3 - FOOTER_H;

		sidebarX = winX + 3;
		sidebarW = winW < 460 ? 82 : 92;
		contentX = sidebarX + sidebarW + 2;
		contentRight = winX + winW - 3;
		listTop = bodyTop + 30;
		listBottom = footerY - 2;

		closeRect = new Rect(winX + winW - 3 - 8 - 14, titleTop + 6, 14, 14);

		// Sidebar tabs
		navRects.clear();
		int navY = bodyTop + 8;
		for (int i = 0; i < Category.values().length; i++) {
			navRects.add(new Rect(sidebarX, navY, sidebarW, 22));
			navY += 24;
		}
		navRects.add(new Rect(sidebarX, footerY - 8 - 22, sidebarW, 22));

		cards.clear();
		settingRects.clear();
		maxScroll = 0;
		rebindRect = new Rect(0, 0, 0, 0);
		resetRect = new Rect(0, 0, 0, 0);

		if (showingSettings) {
			int sx = contentX + 12;
			int sy = bodyTop + 34;
			int keyW = Math.min(150, Math.max(80, contentRight - 12 - sx - 20 - 62 - 10));
			rebindRect = new Rect(sx + 8, sy + 54, keyW + 2, 24);
			resetRect = new Rect(sx + 8 + keyW + 10, sy + 54, 62 + 2, 24);
			return;
		}

		List<Module> mods = Modules.byCategory(category);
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
					for (Option o : m.getSettings()) {
						int oh = optionHeight(o);
						settingRects.add(new SettingRect(m, o, ox, oy, ow, oh));
						oy += oh;
					}
				}
			}
			y += rowHeights[r] + gap;
		}
	}

	/** True while the mouse is inside the visible scrolling list area. */
	private boolean inList(double mx, double my) {
		return mx >= contentX && mx < contentRight && my >= listTop && my < listBottom;
	}

	/* ---------- render ---------- */

	@Override
	public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
		updateLayout();

		// Hard dark backdrop. No blur and no smooth fade.
		ctx.fill(0, 0, this.width, this.height, DIM);

		drawWindow(ctx, mouseX, mouseY);
	}

	private void drawWindow(DrawContext ctx, int mouseX, int mouseY) {
		int left = winX + 3;
		int right = winX + winW - 3;
		int innerTop = winY + 3;
		int innerBottom = winY + winH - 3;

		// Hard offset shadows: purple rim first, then black.
		ctx.fill(winX + 9, winY + 9, winX + winW + 9, winY + winH + 9, PURPLE_DIM);
		ctx.fill(winX + 6, winY + 6, winX + winW + 6, winY + winH + 6, BLACK);
		// Frame: black ring, purple border, black inner line, dark panel.
		ctx.fill(winX - 3, winY - 3, winX + winW + 3, winY + winH + 3, BLACK);
		ctx.fill(winX, winY, winX + winW, winY + winH, PURPLE_LO);
		ctx.fill(winX + 2, winY + 2, winX + winW - 2, winY + winH - 2, BLACK);
		ctx.fill(left, innerTop, right, innerBottom, PANEL);

		drawTitleBar(ctx, left, right, mouseX, mouseY);
		drawSidebar(ctx, mouseX, mouseY);
		drawContent(ctx, mouseX, mouseY);
		drawFooter(ctx, left, right);
	}

	private void drawTitleBar(DrawContext ctx, int left, int right, int mouseX, int mouseY) {
		int top = titleTop;
		int bottom = titleTop + TITLE_H;

		// Pixel checkerboard
		for (int gy = top; gy < bottom; gy += 4) {
			for (int gx = left; gx < right; gx += 4) {
				boolean light = (((gx - left) / 4) + ((gy - top) / 4)) % 2 == 0;
				ctx.fill(gx, gy, Math.min(gx + 4, right), Math.min(gy + 4, bottom),
						light ? 0xFF1B0C30 : 0xFF120820);
			}
		}
		ctx.fill(left, bottom, right, bodyTop, PURPLE_LO);

		// Pixel mark
		int mx = left + 11;
		int my = top + 9;
		ctx.fill(mx + 1, my + 1, mx + 9, my + 9, BLACK);
		ctx.fill(mx, my, mx + 8, my + 8, PURPLE);
		ctx.fill(mx + 4, my + 4, mx + 8, my + 8, PURPLE_LO);

		drawBold(ctx, "NYX // CLICK GUI", mx + 13, top + 9, PURPLE_HI, true);

		// Key chip
		String keyText = "KEY // " + keyName(ConfigManager.get().menuKey);
		int chipW = textRenderer.getWidth(keyText) + 8;
		int chipX = closeRect.x - 8 - chipW;
		int chipY = top + 6;
		if (chipX > mx + 13 + 110) {
			ctx.fill(chipX - 1, chipY - 1, chipX + chipW + 1, chipY + 15, BLACK);
			ctx.fill(chipX, chipY, chipX + chipW, chipY + 14, 0xFF0A0412);
			ctx.drawText(textRenderer, keyText, chipX + 4, chipY + 3, PURPLE_HI, false);
		}

		// Close button
		boolean hover = closeRect.contains(mouseX, mouseY);
		ctx.fill(closeRect.x, closeRect.y, closeRect.right(), closeRect.bottom(), hover ? PURPLE_HI : LINE2);
		ctx.fill(closeRect.x + 1, closeRect.y + 1, closeRect.right() - 1, closeRect.bottom() - 1, hover ? PURPLE : 0xFF0A0412);
		int xw = textRenderer.getWidth("X");
		ctx.drawText(textRenderer, "X", closeRect.x + (14 - xw) / 2, closeRect.y + 3, hover ? BLACK : PURPLE_HI, false);
	}

	private void drawSidebar(DrawContext ctx, int mouseX, int mouseY) {
		ctx.fill(sidebarX, bodyTop, sidebarX + sidebarW, footerY, PANEL2);
		ctx.fill(sidebarX + sidebarW, bodyTop, sidebarX + sidebarW + 2, footerY, LINE);

		// Divider above the pinned Settings tab
		Rect settingsRect = navRects.get(navRects.size() - 1);
		ctx.fill(sidebarX, settingsRect.y - 8, sidebarX + sidebarW, settingsRect.y - 6, LINE);

		for (int i = 0; i < tabs.size(); i++) {
			Tab tab = tabs.get(i);
			Rect r = navRects.get(i);
			boolean active = tab.settings ? showingSettings : (!showingSettings && category == tab.category);
			boolean hover = r.contains(mouseX, mouseY);

			if (active) {
				ctx.fill(r.x, r.y, r.right(), r.bottom(), PURPLE_DIM);
				ctx.fill(r.x, r.y, r.x + 3, r.bottom(), PURPLE);
			} else if (hover) {
				ctx.fill(r.x, r.y, r.right(), r.bottom(), PANEL3);
			}

			int blip = active ? PURPLE_HI : (hover ? TEXT : MUTED);
			ctx.fill(r.x + 10, r.y + 9, r.x + 14, r.y + 13, blip);

			int color = active ? WHITE : (hover ? TEXT : MUTED);
			if (active) {
				drawBold(ctx, tab.label, r.x + 19, r.y + 7, color, true);
			} else {
				ctx.drawText(textRenderer, tab.label, r.x + 19, r.y + 7, color, true);
			}
		}
	}

	private void drawContent(DrawContext ctx, int mouseX, int mouseY) {
		// Header
		String title = showingSettings ? "SETTINGS" : category.title;
		int count = Modules.byCategory(category).size();
		String sub = showingSettings ? "CLIENT CONFIG" : count + (count == 1 ? " MODULE" : " MODULES");
		drawBold(ctx, title, contentX + 12, bodyTop + 9, PURPLE_HI, true);
		ctx.drawText(textRenderer, sub, contentRight - 12 - textRenderer.getWidth(sub), bodyTop + 10, MUTED, false);
		ctx.fill(contentX + 10, bodyTop + 22, contentRight - 10, bodyTop + 24, LINE);

		if (showingSettings) {
			drawSettings(ctx, mouseX, mouseY);
			return;
		}

		// Module cards, clipped to the list viewport
		ctx.enableScissor(contentX, listTop, contentRight, listBottom);
		for (Card c : cards) {
			boolean hover = inList(mouseX, mouseY) && c.contains(mouseX, mouseY);
			drawCard(ctx, c, hover, mouseX, mouseY);
		}
		ctx.disableScissor();

		if (cards.isEmpty()) {
			String empty = "NO MODULES IN THIS SECTION";
			ctx.drawText(textRenderer, empty, contentX + (contentRight - contentX - textRenderer.getWidth(empty)) / 2,
					listTop + Math.max(8, (listBottom - listTop) / 2 - 6), MUTED, false);
		}

		// Scrollbar
		if (maxScroll > 0) {
			int viewH = listBottom - listTop;
			int totalH = viewH + (int) maxScroll;
			int thumbH = Math.max(14, (int) ((long) viewH * viewH / totalH));
			int trackX = contentRight - 8;
			ctx.fill(trackX, listTop, trackX + 4, listBottom, 0xFF0A0410);
			int thumbY = listTop + (int) Math.round((viewH - thumbH) * (scroll / maxScroll));
			ctx.fill(trackX, thumbY, trackX + 4, thumbY + thumbH, PURPLE_DIM);
			ctx.fill(trackX, thumbY, trackX + 1, thumbY + thumbH, PURPLE_LO);
		}
	}

	private void drawCard(DrawContext ctx, Card c, boolean hover, int mouseX, int mouseY) {
		Module m = c.module;
		boolean on = m.getType() == ModuleType.TOGGLE && m.isEnabled();

		// Hard shadow
		ctx.fill(c.x + 3, c.y + 3, c.x + c.w + 3, c.y + c.h + 3, BLACK);
		// 2px border, inner fill
		ctx.fill(c.x, c.y, c.x + c.w, c.y + c.h, on ? PURPLE : (hover ? LINE2 : LINE));
		ctx.fill(c.x + 2, c.y + 2, c.x + c.w - 2, c.y + c.h - 2, on ? 0xFF150A24 : PANEL2);
		if (on) ctx.fill(c.x + 2, c.y + 2, c.x + 4, c.y + c.h - 2, PURPLE);

		if (!m.getSettings().isEmpty()) {
			drawBold(ctx, m.getName().toUpperCase(Locale.ROOT), c.x + 8, c.y + 6, on ? WHITE : TEXT, true);
			String info = m.getInfo();
			if (info != null) {
				int ix = c.x + c.w - 8 - 24 - 4 - textRenderer.getWidth(info);
				ctx.drawText(textRenderer, info, ix, c.y + 6, MUTED, false);
			}
			drawToggleSwitch(ctx, c, on);
			ctx.drawText(textRenderer, m.getDescription(), c.x + 8, c.y + 17, MUTED, false);
			if (m == expandedModule) {
				for (SettingRect r : settingRects) {
					if (r.module == m) drawOption(ctx, r, mouseX, mouseY);
				}
			}
			return;
		}

		drawBold(ctx, m.getName().toUpperCase(Locale.ROOT), c.x + 8, c.y + 6, on ? WHITE : TEXT, true);

		switch (m.getType()) {
			case TOGGLE -> {
				int sw = 22, sh = 11;
				int sx = c.x + c.w - 8 - sw;
				int sy = c.y + 6;
				ctx.fill(sx - 1, sy - 1, sx + sw + 1, sy + sh + 1, on ? PURPLE_HI : BLACK);
				ctx.fill(sx, sy, sx + sw, sy + sh, on ? PURPLE_LO : OFF);
				int kx = on ? sx + sw - 3 - 7 : sx + 3;
				int ky = sy + 2;
				ctx.fill(kx - 1, ky - 1, kx + 8, ky + 8, BLACK);
				ctx.fill(kx, ky, kx + 7, ky + 7, on ? WHITE : MUTED);
				ctx.fill(kx, ky, kx + 7, ky + 1, on ? PURPLE_HI : 0xFFCDBBE6);
				ctx.drawText(textRenderer, m.getDescription(), c.x + 8, c.y + 19, MUTED, false);
			}
			case SLIDER -> {
				String val = m.formatValue();
				ctx.drawText(textRenderer, val, c.x + c.w - 8 - textRenderer.getWidth(val), c.y + 6, PURPLE_HI, true);
				ctx.drawText(textRenderer, m.getDescription(), c.x + 8, c.y + 18, MUTED, false);

				int tx = c.x + 8, tw = c.w - 16, ty = c.y + 36, th = 6;
				ctx.fill(tx - 1, ty - 1, tx + tw + 1, ty + th + 1, BLACK);
				for (int bx = 0, i = 0; bx < tw; bx += 4, i++) {
					ctx.fill(tx + bx, ty, tx + Math.min(bx + 4, tw), ty + th, i % 2 == 0 ? LINE2 : 0xFF28153F);
				}
				double ratio = (m.getValue() - m.getMin()) / (m.getMax() - m.getMin());
				int fillW = (int) Math.round(tw * ratio);
				if (fillW > 0) {
					ctx.fill(tx, ty, tx + fillW, ty + th, PURPLE_LO);
					ctx.fill(tx, ty, tx + fillW, ty + 1, PURPLE);
				}
				int kx = tx + (int) Math.round((tw - 4) * ratio);
				ctx.fill(kx - 1, ty - 3, kx + 5, ty + 9, BLACK);
				ctx.fill(kx, ty - 2, kx + 4, ty + 8, PURPLE_HI);
				ctx.fill(kx, ty - 2, kx + 4, ty - 1, WHITE);
			}
			case MODE -> {
				ctx.drawText(textRenderer, m.getDescription(), c.x + 8, c.y + 18, MUTED, false);
				int bx = c.x + 8, bw = c.w - 16, by = c.y + 31, bh = 14;
				ctx.fill(bx - 1, by - 1, bx + bw + 1, by + bh + 1, hover ? PURPLE : LINE2);
				ctx.fill(bx, by, bx + bw, by + bh, hover ? PANEL3 : 0xFF0A0412);
				ctx.drawText(textRenderer, m.getMode(), bx + 5, by + 3, PURPLE_HI, true);
				String arrows = "< >";
				ctx.drawText(textRenderer, arrows, bx + bw - 5 - textRenderer.getWidth(arrows), by + 3, MUTED, false);
			}
		}
	}

	private void drawToggleSwitch(DrawContext ctx, Card c, boolean on) {
		int sw = 22, sh = 11;
		int sx = c.x + c.w - 8 - sw;
		int sy = c.y + 6;
		ctx.fill(sx - 1, sy - 1, sx + sw + 1, sy + sh + 1, on ? PURPLE_HI : BLACK);
		ctx.fill(sx, sy, sx + sw, sy + sh, on ? PURPLE_LO : OFF);
		int kx = on ? sx + sw - 3 - 7 : sx + 3;
		int ky = sy + 2;
		ctx.fill(kx - 1, ky - 1, kx + 8, ky + 8, BLACK);
		ctx.fill(kx, ky, kx + 7, ky + 7, on ? WHITE : MUTED);
		ctx.fill(kx, ky, kx + 7, ky + 1, on ? PURPLE_HI : 0xFFCDBBE6);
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
				ctx.drawText(textRenderer, o.getName(), x + 2, y + 5, on ? TEXT : MUTED, false);
				int bx = x + w - 12, by = y + 4;
				ctx.fill(bx - 1, by - 1, bx + 10, by + 10, on ? PURPLE_HI : (hover ? LINE2 : LINE));
				ctx.fill(bx, by, bx + 9, by + 9, on ? PURPLE : OFF);
				if (on) ctx.fill(bx + 2, by + 2, bx + 7, by + 7, PURPLE_HI);
			}
			case MODE -> {
				ctx.drawText(textRenderer, o.getName(), x + 2, y + 6, MUTED, false);
				String arrows = "< >";
				int aw = textRenderer.getWidth(arrows);
				ctx.drawText(textRenderer, arrows, x + w - 2 - aw, y + 6, MUTED, false);
				String value = o.getMode();
				ctx.drawText(textRenderer, value, x + w - 2 - aw - 4 - textRenderer.getWidth(value), y + 6,
						hover ? PURPLE_HI : TEXT, true);
			}
			case SLIDER -> {
				ctx.drawText(textRenderer, o.getName(), x + 2, y + 4, MUTED, false);
				String val = o.formatValue();
				ctx.drawText(textRenderer, val, x + w - 2 - textRenderer.getWidth(val), y + 4, PURPLE_HI, true);
				int tx = x + 2, tw = w - 4, ty = y + 17, th = 5;
				ctx.fill(tx - 1, ty - 1, tx + tw + 1, ty + th + 1, BLACK);
				ctx.fill(tx, ty, tx + tw, ty + th, LINE2);
				double ratio = (o.getValue() - o.getMin()) / (o.getMax() - o.getMin());
				int fillW = (int) Math.round(tw * ratio);
				if (fillW > 0) ctx.fill(tx, ty, tx + fillW, ty + th, PURPLE_LO);
				int kx = tx + (int) Math.round((tw - 3) * ratio);
				ctx.fill(kx - 1, ty - 3, kx + 4, ty + th + 3, BLACK);
				ctx.fill(kx, ty - 2, kx + 3, ty + th + 2, hover ? PURPLE_HI : PURPLE);
			}
			case TEXT -> {
				ctx.drawText(textRenderer, o.getName(), x + 2, y + 3, MUTED, false);
				int bx = x + 2, by = y + 14, bw = w - 4, bh = 16;
				ctx.fill(bx - 1, by - 1, bx + bw + 1, by + bh + 1, editing ? PURPLE_HI : (hover ? LINE2 : LINE));
				ctx.fill(bx, by, bx + bw, by + bh, 0xFF0A0412);
				String shown = o.getText();
				boolean empty = shown.isEmpty();
				if (empty && !editing) shown = "CLICK TO EDIT";
				if (editing) shown = shown + "_";
				ctx.drawText(textRenderer, fitText(shown, bw - 6), bx + 3, by + 4,
						(empty && !editing) ? PURPLE_DIM : TEXT, false);
			}
			case NUMBER -> {
				ctx.drawText(textRenderer, o.getName(), x + 2, y + 3, MUTED, false);
				int bx = x + 2, by = y + 14, bw = w - 4, bh = 16;
				ctx.fill(bx - 1, by - 1, bx + bw + 1, by + bh + 1, editing ? PURPLE_HI : (hover ? LINE2 : LINE));
				ctx.fill(bx, by, bx + bw, by + bh, 0xFF0A0412);
				String shown = o.getText();
				boolean empty = shown.isEmpty();
				if (empty && !editing) shown = "TYPE " + (long) o.getMin() + "-" + (long) o.getMax();
				if (editing) shown = shown + "_";
				ctx.drawText(textRenderer, fitText(shown, bw - 6), bx + 3, by + 4,
						(empty && !editing) ? PURPLE_DIM : TEXT, false);
			}
		}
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
		int sx = contentX + 12;
		int sy = bodyTop + 34;
		int sw = Math.max(160, contentRight - 12 - sx);
		int sh = 92;
		long t = System.currentTimeMillis();
		boolean pulse = (t / 400) % 2 == 0;

		ctx.fill(sx + 4, sy + 4, sx + sw + 4, sy + sh + 4, BLACK);
		ctx.fill(sx, sy, sx + sw, sy + sh, listening ? PURPLE : LINE);
		ctx.fill(sx + 2, sy + 2, sx + sw - 2, sy + sh - 2, listening ? 0xFF150A24 : PANEL2);
		if (listening) ctx.fill(sx + 2, sy + 2, sx + 4, sy + sh - 2, PURPLE);

		drawBold(ctx, "MENU KEY", sx + 10, sy + 10, PURPLE_HI, true);
		ctx.drawText(textRenderer, "Opens and closes this menu. Default key: Right Alt.", sx + 10, sy + 24, MUTED, false);

		if (listening) {
			ctx.drawText(textRenderer, "> PRESS ANY KEY TO BIND - ESC TO CANCEL", sx + 10, sy + 38, pulse ? PURPLE_HI : WHITE, true);
		} else {
			ctx.drawText(textRenderer, "CURRENT: " + keyName(ConfigManager.get().menuKey) + "  -  DEFAULT: RIGHT ALT",
					sx + 10, sy + 38, MUTED, false);
		}

		// Key button
		int keyW = rebindRect.w - 2;
		int bx = sx + 8;
		int by = sy + 54;
		int bh = 22;
		boolean keyHover = rebindRect.contains(mouseX, mouseY);
		ctx.fill(bx + 2, by + 2, bx + keyW + 2, by + bh + 2, BLACK);
		ctx.fill(bx - 2, by - 2, bx + keyW + 2, by + bh + 2, BLACK);
		int keyBorder = listening ? (pulse ? PURPLE_HI : PURPLE) : PURPLE_HI;
		int keyBg = listening ? (pulse ? 0xFF54208A : 0xFF2A0F45) : (keyHover ? PURPLE : PURPLE_LO);
		ctx.fill(bx, by, bx + keyW, by + bh, keyBorder);
		ctx.fill(bx + 2, by + 2, bx + keyW - 2, by + bh - 2, keyBg);
		String keyLabel = listening ? "PRESS A KEY..." : keyName(ConfigManager.get().menuKey);
		ctx.drawText(textRenderer, keyLabel, bx + (keyW - textRenderer.getWidth(keyLabel)) / 2, by + 7,
				WHITE, true);

		// Reset button
		int rx = bx + keyW + 10;
		int rw = 58;
		boolean resetHover = resetRect.contains(mouseX, mouseY);
		ctx.fill(rx + 2, by + 2, rx + rw + 2, by + bh + 2, BLACK);
		ctx.fill(rx - 2, by - 2, rx + rw + 2, by + bh + 2, BLACK);
		ctx.fill(rx, by, rx + rw, by + bh, resetHover ? PURPLE_HI : LINE2);
		ctx.fill(rx + 2, by + 2, rx + rw - 2, by + bh - 2, resetHover ? PURPLE_HI : PANEL3);
		String resetLabel = "RESET";
		ctx.drawText(textRenderer, resetLabel, rx + (rw - textRenderer.getWidth(resetLabel)) / 2, by + 7,
				resetHover ? BLACK : MUTED, !resetHover);

		ctx.drawText(textRenderer, "TIP // ESC also closes this menu. Click the dark area to close it.",
				sx, sy + sh + 10, MUTED, false);
	}

	private void drawFooter(DrawContext ctx, int left, int right) {
		ctx.fill(left, footerY, right, footerY + 2, LINE);
		ctx.fill(left, footerY + 2, right, winY + winH - 3, PANEL2);

		boolean on = (System.currentTimeMillis() / 600) % 2 == 0;
		ctx.fill(left + 9, footerY + 8, left + 13, footerY + 12, on ? PURPLE : PURPLE_DIM);
		ctx.drawText(textRenderer, "READY", left + 18, footerY + 6, MUTED, false);

		if (editingOption != null) {
			String hint = "TEXT // ENTER = DONE  ESC = CANCEL";
			ctx.drawText(textRenderer, hint, right - 10 - textRenderer.getWidth(hint), footerY + 6, PURPLE_HI, false);
			return;
		}

		String keybind = "KEYBIND: " + keyName(ConfigManager.get().menuKey);
		ctx.drawText(textRenderer, keybind, right - 10 - textRenderer.getWidth(keybind), footerY + 6, MUTED, false);
	}

	private void drawBold(DrawContext ctx, String text, int x, int y, int color, boolean shadow) {
		ctx.drawText(textRenderer, Text.literal(text).formatted(Formatting.BOLD), x, y, color, shadow);
	}

	/* ---------- input ---------- */

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		updateLayout();

		// Right click on a module card opens or closes its settings.
		if (click.button() == 1) {
			double rx = click.x();
			double ry = click.y();
			if (inList(rx, ry)) {
				for (Card c : cards) {
					if (c.contains(rx, ry) && !c.module.getSettings().isEmpty()) {
						expandedModule = (expandedModule == c.module) ? null : c.module;
						listening = false;
						dragging = null;
						draggingOption = null;
						finishEditing();
						return true;
					}
				}
			}
			return true;
		}
		if (click.button() != 0) return super.mouseClicked(click, doubled);

		double mx = click.x();
		double my = click.y();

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
				dragging = null;
				if (tab.settings) {
					showingSettings = true;
				} else {
					showingSettings = false;
					category = tab.category;
					scroll = 0;
					expandedModule = null;
				}
				return true;
			}
		}

		if (mx < contentX || mx >= contentRight || my >= footerY) return true;

		if (showingSettings) {
			if (rebindRect.contains(mx, my)) {
				listening = !listening;
			} else if (resetRect.contains(mx, my)) {
				listening = false;
				ConfigManager.get().menuKey = GLFW.GLFW_KEY_RIGHT_ALT;
				ConfigManager.save();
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
						NyxClient.saveAll();
					}
					case MODE -> {
						o.cycleMode();
						NyxClient.saveAll();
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
						NyxClient.saveAll();
					}
					case MODE -> {
						m.cycleMode();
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
		if (draggingOption != null) {
			draggingOption = null;
			NyxClient.saveAll();
			return true;
		}
		if (dragging != null) {
			dragging = null;
			NyxClient.saveAll();
			return true;
		}
		return super.mouseReleased(click);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		if (!showingSettings && inList(mouseX, mouseY)) {
			scroll = Math.max(0, Math.min(maxScroll, scroll - verticalAmount * 18));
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
					}
				} else if (editingOption.getText().length() < 200) {
					editingOption.setText(editingOption.getText() + ch);
				}
			}
			return true;
		}
		return super.charTyped(input);
	}

	@Override
	public boolean keyPressed(KeyInput input) {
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
