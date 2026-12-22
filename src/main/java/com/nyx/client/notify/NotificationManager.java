package com.nyx.client.notify;

import java.util.ArrayList;
import java.util.List;

import com.nyx.client.config.ConfigManager;
import com.nyx.client.gui.UiSound;
import com.nyx.client.hud.HudEditorScreen;
import com.nyx.client.hud.HudManager;
import com.nyx.client.module.Module;
import com.nyx.client.module.ModuleType;
import com.nyx.client.theme.ThemeManager;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/**
 * NYX notifications. Every notice is drawn on the HUD (top right by default) with a
 * short slide in and fade out, and plays the custom notify sound.
 * Settings live in the HUD settings page under NOTIFICATIONS.
 */
public final class NotificationManager {
	public enum Kind {
		INFO, SUCCESS, ERROR, WARN
	}

	private static final class Notice {
		final String title;
		final String message;
		final Kind kind;
		final long createdNanos;
		final long durationMs;

		Notice(String title, String message, Kind kind, long createdNanos, long durationMs) {
			this.title = title;
			this.message = message;
			this.kind = kind;
			this.createdNanos = createdNanos;
			this.durationMs = durationMs;
		}
	}

	private static final List<Notice> NOTICES = new ArrayList<>();
	private static final int MAX_NOTICES = 6;
	private static final int CARD_H = 26;
	private static final int CARD_GAP = 3;
	private static final int MIN_W = 96;

	private NotificationManager() {
	}

	/* ---------- config ---------- */

	private static boolean cfgBool(String key, boolean def) {
		Boolean v = ConfigManager.get().toggles.get(key);
		return v == null ? def : v;
	}

	private static double cfgNum(String key, double def) {
		Double v = ConfigManager.get().sliders.get(key);
		if (v == null || Double.isNaN(v) || Double.isInfinite(v)) return def;
		return v;
	}

	private static int cfgPos(String key, int def) {
		Integer v = ConfigManager.get().hudPos.get(key);
		return v == null ? def : v;
	}

	public static boolean enabled() {
		return cfgBool("hud.notifications.show", true);
	}

	public static boolean soundEnabled() {
		return cfgBool("hud.notifications.sound", true);
	}

	private static long durationMs() {
		double seconds = Math.max(1.0, Math.min(10.0, cfgNum("hud.notifications.duration", 4)));
		return Math.round(seconds * 1000.0);
	}

	/* ---------- push ---------- */

	public static void push(String title, String message, Kind kind) {
		long now = System.nanoTime();
		NOTICES.add(new Notice(title == null ? "" : title, message == null ? "" : message, kind, now, durationMs()));
		while (NOTICES.size() > MAX_NOTICES) NOTICES.remove(0);
		if (enabled() && soundEnabled()) UiSound.notifySound();
	}

	public static void info(String title, String message) {
		push(title, message, Kind.INFO);
	}

	public static void success(String title, String message) {
		push(title, message, Kind.SUCCESS);
	}

	public static void error(String title, String message) {
		push(title, message, Kind.ERROR);
	}

	public static void warn(String title, String message) {
		push(title, message, Kind.WARN);
	}

	/** Notice for a module that was turned on or off. Toggle modules only. */
	public static void moduleToggle(Module m) {
		if (m == null || m.getType() != ModuleType.TOGGLE) return;
		if (m.isEnabled()) success(m.getName(), "ENABLED");
		else info(m.getName(), "DISABLED");
	}

	/* ---------- colors ---------- */

	private static int kindColor(Kind kind, ThemeManager.Palette pal) {
		return switch (kind) {
			case SUCCESS -> 0xFF4ADE80;
			case ERROR -> 0xFFFF6B81;
			case WARN -> 0xFFFBBF24;
			default -> pal.accent;
		};
	}

	private static int withAlpha(int color, int alpha) {
		int a = Math.max(0, Math.min(255, alpha));
		return (a << 24) | (color & 0xFFFFFF);
	}

	private static int overrideColor() {
		String hex = ConfigManager.get().texts.get("hud.notifications.color");
		if (hex == null || hex.isEmpty()) return 0;
		return ThemeManager.parseHex(hex);
	}

	/* ---------- render ---------- */

	public static void renderHud(DrawContext ctx, MinecraftClient mc) {
		if (mc == null || mc.player == null || mc.world == null) return;
		boolean editor = mc.currentScreen instanceof HudEditorScreen;
		if (!enabled()) {
			setBounds(0, 0, 0, 0);
			return;
		}

		long now = System.nanoTime();
		if (!editor) {
			NOTICES.removeIf(n -> now - n.createdNanos > (long) n.durationMs * 1_000_000L);
		}

		List<Notice> shown = new ArrayList<>();
		if (NOTICES.isEmpty()) {
			if (!editor) {
				setBounds(0, 0, 0, 0);
				return;
			}
			// Editor placeholder so the element can be dragged when nothing is showing.
			Notice sample = new Notice("NOTIFICATIONS", "NO NEW NOTIFICATIONS", Kind.INFO, now, durationMs());
			shown.add(sample);
		} else {
			shown.addAll(NOTICES);
		}

		int maxW = MIN_W;
		for (Notice n : shown) {
			maxW = Math.max(maxW, cardWidth(mc, n));
		}
		int sw = mc.getWindow().getScaledWidth();
		int baseX = cfgPos("notifications.x", sw - maxW - 6);
		int baseY = cfgPos("notifications.y", 8);

		int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, maxX = 0, maxY = 0;
		for (int i = 0; i < shown.size(); i++) {
			Notice n = shown.get(i);
			long ageNs = Math.max(0L, now - n.createdNanos);
			long leftNs = n.durationMs * 1_000_000L - ageNs;
			if (!editor && leftNs <= 0) continue;
			// Slide in from the right over 150 ms, fade out over the last 400 ms.
			double in = Math.min(1.0, ageNs / 150_000_000.0);
			int slideX = (int) Math.round((1.0 - in) * (maxW + 10));
			int alpha = 255;
			if (!editor && leftNs < 400_000_000L) {
				alpha = (int) Math.max(0, Math.min(255, Math.round(255.0 * leftNs / 400_000_000.0)));
			}
			int x = baseX + slideX;
			int y = baseY + i * (CARD_H + CARD_GAP);
			drawNotice(ctx, mc, n, x, y, alpha);
			minX = Math.min(minX, x);
			minY = Math.min(minY, y);
			maxX = Math.max(maxX, x + maxW);
			maxY = Math.max(maxY, y + CARD_H);
		}
		if (minX == Integer.MAX_VALUE) setBounds(0, 0, 0, 0);
		else setBounds(minX, minY, maxX - minX, maxY - minY);
	}

	private static int cardWidth(MinecraftClient mc, Notice n) {
		int tw = mc.textRenderer.getWidth(n.title);
		int mw = mc.textRenderer.getWidth(n.message);
		return Math.max(MIN_W, Math.max(tw, mw) + 16);
	}

	private static void drawNotice(DrawContext ctx, MinecraftClient mc, Notice n, int x, int y, int alpha) {
		ThemeManager.Palette pal = ThemeManager.palette();
		int w = cardWidth(mc, n);
		boolean bgOn = cfgBool("hud.notifications.bg", true);
		boolean borderOn = cfgBool("hud.notifications.border", true);
		int override = overrideColor();
		int bar = override != 0 ? (0xFF000000 | (override & 0xFFFFFF)) : kindColor(n.kind, pal);
		int a = Math.max(0, Math.min(255, alpha));
		if (bgOn) {
			ctx.fill(x, y, x + w, y + CARD_H, withAlpha(pal.panel2, a * 205 / 255));
		}
		ctx.fill(x, y, x + 2, y + CARD_H, withAlpha(bar, a));
		if (borderOn) {
			ctx.fill(x, y, x + w, y + 1, withAlpha(pal.line2, a));
			ctx.fill(x, y + CARD_H - 1, x + w, y + CARD_H, withAlpha(pal.line2, a));
			ctx.fill(x, y, x + 1, y + CARD_H, withAlpha(pal.line2, a));
			ctx.fill(x + w - 1, y, x + w, y + CARD_H, withAlpha(pal.line2, a));
			ctx.fill(x, y, x + 2, y + CARD_H, withAlpha(bar, a));
		}
		ctx.drawText(mc.textRenderer, n.title, x + 7, y + 4, withAlpha(bar, a), true);
		ctx.drawText(mc.textRenderer, n.message, x + 7, y + 14, withAlpha(pal.text, a), false);
	}

	private static void setBounds(int x, int y, int w, int h) {
		for (int i = 0; i < HudManager.ELEMENTS.length; i++) {
			if (HudManager.ELEMENTS[i].equals("notifications")) {
				HudManager.setBounds(i, x, y, w, h);
				return;
			}
		}
	}
}
