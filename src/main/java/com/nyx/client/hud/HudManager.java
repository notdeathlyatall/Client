package com.nyx.client.hud;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.nyx.client.config.ConfigManager;
import com.nyx.client.config.NyxConfig;
import com.nyx.client.module.Category;
import com.nyx.client.module.Module;
import com.nyx.client.module.ModuleType;
import com.nyx.client.module.Modules;
import com.nyx.client.module.DonutRegions;
import com.nyx.client.module.Scaffold;
import com.nyx.client.notify.NotificationManager;
import com.nyx.client.theme.ThemeManager;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

/**
 * NYX HUD: FPS counter, ping counter, array list and the Donut SMP region map widget.
 * All state lives in the existing config maps (toggles/sliders/modes/texts/hudPos).
 */
public final class HudManager {
	public static final String[] ELEMENTS = { "fps", "ping", "arraylist", "map", "blockcount", "notifications" };
	public static final String[] ELEMENT_NAMES = { "FPS", "PING", "ARRAY LIST", "DONUT SMP MAP", "BLOCK COUNT", "NOTIFICATIONS" };

	/** Live bounds of each element, index matches ELEMENTS. Editor and hit tests use them. */
	public static final int[][] BOUNDS = { { 0, 0, 0, 0 }, { 0, 0, 0, 0 }, { 0, 0, 0, 0 }, { 0, 0, 0, 0 }, { 0, 0, 0, 0 }, { 0, 0, 0, 0 } };

	private static final Map<String, Integer> TEXT_WIDTH_CACHE = new HashMap<>();

	// Smooth value state
	private static int fpsFrameCounter = 0;
	private static int fpsTarget = 0;
	private static float fpsShown = 0;
	private static int pingTickCounter = 0;
	private static int pingTarget = -1;
	private static float pingShown = 0;
	private static boolean pingAvailable = false;
	private static String pingState = "N/A";
	private static long lastFrameNanos = 0;

	// Array list animation state
	private static final class Row {
		String text;
		Module module;
		float progress = 0;
		float y = 0;
		boolean started = false;
		int width = 0;
		int color = 0;
	}
	private static final List<Row> ROWS = new ArrayList<>();

	// Map image state
	private static final Identifier MAP_ID = Identifier.of("nyx", "donut_map");
	/** Built-in map image. It shows the 9 x 9 DonutSMP region grid. */
	private static final String BUNDLED_MAP = "/assets/nyx/textures/hud/donut_map.png";
	/** DonutSMP Overworld bounds: X and Z from -225000 to 225000. */
	private static final String DEFAULT_MAP_CAL = "-225000,225000,-225000,225000";
	/** One map colour per region name, read from the map image when it loads. */
	private static final int[] REGION_COLORS = new int[DonutRegions.REGION_NAMES.length];
	private static boolean mapTried = false;
	private static boolean mapLoaded = false;
	private static int mapTexW = 0, mapTexH = 0;

	private HudManager() {
	}

	/* ---------- config helpers ---------- */

	private static NyxConfig cfg() {
		return ConfigManager.get();
	}

		private static final Map<String, Boolean> DEF_BOOL = new HashMap<>();

	static {
		DEF_BOOL.put("hud.enabled", true);
		DEF_BOOL.put("hud.fps.show", true);
		DEF_BOOL.put("hud.ping.show", true);
		DEF_BOOL.put("hud.arraylist.show", true);
		DEF_BOOL.put("hud.map.show", true);
		DEF_BOOL.put("hud.fps.bg", true);
		DEF_BOOL.put("hud.fps.border", true);
		DEF_BOOL.put("hud.ping.bg", true);
		DEF_BOOL.put("hud.ping.border", true);
		DEF_BOOL.put("hud.ping.label", true);
		DEF_BOOL.put("hud.arraylist.bg", true);
		DEF_BOOL.put("hud.arraylist.border", false);
		DEF_BOOL.put("hud.arraylist.suffix", false);
		DEF_BOOL.put("hud.arraylist.catcolor", false);
		DEF_BOOL.put("hud.map.rounded", true);
		DEF_BOOL.put("hud.map.border", true);
		DEF_BOOL.put("hud.map.legend", true);
		DEF_BOOL.put("hud.blockcount.show", true);
		DEF_BOOL.put("hud.blockcount.bg", true);
		DEF_BOOL.put("hud.blockcount.border", true);
		DEF_BOOL.put("hud.notifications.show", true);
		DEF_BOOL.put("hud.notifications.bg", true);
		DEF_BOOL.put("hud.notifications.border", true);
		DEF_BOOL.put("hud.notifications.sound", true);
		DEF_BOOL.put("hud.editor.snap", true);
	}

	/** Boolean setting using its registered default. */
	public static boolean bool(String key) {
		return bool(key, DEF_BOOL.getOrDefault(key, false));
	}

	public static boolean bool(String key, boolean def) {
		Boolean v = cfg().toggles.get(key);
		if (v == null) {
			cfg().toggles.put(key, def);
			return def;
		}
		return v;
	}

	public static double num(String key, double def) {
		Double v = cfg().sliders.get(key);
		if (v == null || Double.isNaN(v) || Double.isInfinite(v)) {
			cfg().sliders.put(key, def);
			return def;
		}
		return v;
	}

	public static String mode(String key, String def) {
		String v = cfg().modes.get(key);
		if (v == null) {
			cfg().modes.put(key, def);
			return def;
		}
		return v;
	}

	public static String text(String key, String def) {
		String v = cfg().texts.get(key);
		return v == null ? def : v;
	}

	public static void setBool(String key, boolean v) {
		cfg().toggles.put(key, v);
		ConfigManager.save();
	}

	public static void setNum(String key, double v) {
		cfg().sliders.put(key, v);
		ConfigManager.save();
	}

	public static void setMode(String key, String v) {
		cfg().modes.put(key, v);
		ConfigManager.save();
	}

	public static void setText(String key, String v) {
		cfg().texts.put(key, v);
		ConfigManager.save();
	}

	private static int pos(String key, int def) {
		Integer v = cfg().hudPos.get(key);
		return v == null ? def : v;
	}

	public static void setPos(String key, int v) {
		cfg().hudPos.put(key, v);
	}

	public static boolean hudEnabled() {
		return bool("hud.enabled", true);
	}

	public static boolean show(String element) {
		return bool("hud." + element + ".show", true);
	}

	/** Reset one element position (and array list corner). */
	public static void resetElement(String element) {
		if (element.equals("arraylist")) {
			setMode("hud.arraylist.corner", "TOP_RIGHT");
			cfg().hudPos.remove("arraylist.x");
			cfg().hudPos.remove("arraylist.y");
		} else {
			cfg().hudPos.remove(element + ".x");
			cfg().hudPos.remove(element + ".y");
		}
		ConfigManager.save();
	}

	/** Reset all HUD positions. */
	public static void resetAll() {
		for (String el : ELEMENTS) {
			if (el.equals("arraylist")) {
				continue;
			}
			cfg().hudPos.remove(el + ".x");
			cfg().hudPos.remove(el + ".y");
		}
		setMode("hud.arraylist.corner", "TOP_RIGHT");
		cfg().hudPos.remove("arraylist.x");
		cfg().hudPos.remove("arraylist.y");
		ConfigManager.save();
	}

	/* ---------- color helpers ---------- */

	public static int op(int color, int pct) {
		int a = (color >>> 24) * Math.max(0, Math.min(100, pct)) / 100;
		return (a << 24) | (color & 0xFFFFFF);
	}

	/** Element color override: HEX from config, or the given theme color when empty. */
	private static int elemColor(String element, int themeColor) {
		String hex = text("hud." + element + ".color", "");
		if (hex != null && !hex.isEmpty()) {
			int c = ThemeManager.parseHex(hex);
			if (c != 0) return (themeColor & 0xFF000000) | (c & 0xFFFFFF);
		}
		return themeColor;
	}

	/* ---------- entry points ---------- */

	public static void renderHud(DrawContext ctx) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc == null || mc.player == null || mc.world == null) return;
		if (mc.options != null && mc.options.hudHidden) return;
		if (!(mc.currentScreen instanceof HudEditorScreen)) NotificationManager.renderHud(ctx, mc);
		if (!hudEnabled()) return;
		if (mc.currentScreen instanceof HudEditorScreen) return;
		renderAll(ctx, mc);
	}

	/** Draw every enabled HUD element and record their bounds. The editor calls this too. */
	public static void renderAll(DrawContext ctx, MinecraftClient mc) {
		long now = System.nanoTime();
		float dt = lastFrameNanos == 0 ? 0.016f : (now - lastFrameNanos) / 1_000_000_000f;
		lastFrameNanos = now;
		if (dt < 0 || dt > 0.1f) dt = 0.016f;

		if (show("fps")) renderFps(ctx, mc, dt);
		else clearBounds(0);
		if (show("ping")) renderPing(ctx, mc, dt);
		else clearBounds(1);
		if (show("arraylist")) renderArrayList(ctx, mc, dt);
		else clearBounds(2);
		if (show("map")) renderMap(ctx, mc);
		else clearBounds(3);
		if (show("blockcount") && Scaffold.shouldShowBlockCount()) renderBlockCount(ctx, mc);
		else clearBounds(4);
	}

	private static void clearBounds(int i) {
		BOUNDS[i][2] = 0;
		BOUNDS[i][3] = 0;
	}

	/* ---------- drawing helpers ---------- */

	private static int drawScaled(DrawContext ctx, String s, int x, int y, int color, float scale, boolean shadow) {
		MinecraftClient mc = MinecraftClient.getInstance();
		ctx.getMatrices().pushMatrix();
		ctx.getMatrices().translate((float) x, (float) y);
		ctx.getMatrices().scale(scale, scale);
		ctx.drawText(mc.textRenderer, s, 0, 0, color, shadow);
		ctx.getMatrices().popMatrix();
		return (int) Math.ceil(mc.textRenderer.getWidth(s) * scale);
	}

	private static int textWidth(String s, float scale) {
		return (int) Math.ceil(MinecraftClient.getInstance().textRenderer.getWidth(s) * scale);
	}

	private static void panelBox(DrawContext ctx, int x, int y, int w, int h, int bg, int border, boolean borderOn) {
		ctx.fill(x, y, x + w, y + h, bg);
		if (borderOn) {
			ctx.fill(x, y, x + w, y + 1, border);
			ctx.fill(x, y + h - 1, x + w, y + h, border);
			ctx.fill(x, y, x + 1, y + h, border);
			ctx.fill(x + w - 1, y, x + w, y + h, border);
		}
	}

	private static int globalOpacity() {
		return (int) Math.round(num("hud.opacity", 80));
	}

	private static float globalScale() {
		return (float) Math.max(0.5, Math.min(2.0, num("hud.scale", 1.0)));
	}

	/* ---------- FPS ---------- */

	private static void renderFps(DrawContext ctx, MinecraftClient mc, float dt) {
		int interval = (int) Math.max(1, num("hud.fps.interval", 2));
		if (++fpsFrameCounter >= interval) {
			fpsFrameCounter = 0;
			fpsTarget = mc.getCurrentFps();
		}
		fpsShown += (fpsTarget - fpsShown) * Math.min(1f, dt * 10f);
		int val = Math.round(fpsShown);
		String format = mode("hud.fps.format", "LABEL_FIRST");
		String label = "";
		String value = String.valueOf(val);
		if (format.equals("LABEL_FIRST")) label = "FPS: ";
		else if (format.equals("LABEL_LAST")) label = " FPS";

		ThemeManager.Palette pal = ThemeManager.palette();
		float s = globalScale();
		int textColor = elemColor("fps", pal.text);
		int accent = elemColor("fps", pal.accent);
		int pad = (int) Math.round(4 * s);
		int lw = label.isEmpty() ? 0 : textWidth(label, s);
		int vw = textWidth(value, s);
		int w = lw + vw + pad * 2;
		int h = (int) Math.ceil(9 * s) + pad * 2 - 2;
		int x = pos("fps.x", 6);
		int y = pos("fps.y", 6);
		if (format.equals("LABEL_LAST")) {
			// label goes after the value: "240 FPS"
			w = vw + lw + pad * 2;
		}
		int bg = op(elemColor("fps", pal.panel2), globalOpacity());
		int border = op(pal.line2, Math.min(100, globalOpacity() + 10));
		boolean bgOn = bool("hud.fps.bg", true);
		boolean borderOn = bool("hud.fps.border", true);
		if (bgOn || borderOn) {
			panelBox(ctx, x, y, w, h, bgOn ? bg : 0x00000000, border, borderOn);
		}
		int tx = x + pad;
		int ty = y + pad - 1;
		if (format.equals("VALUE_ONLY")) {
			drawScaled(ctx, value, tx, ty, accent, s, true);
		} else {
			drawScaled(ctx, label, tx, ty, textColor, s, true);
			int vx = format.equals("LABEL_FIRST") ? tx + lw : tx;
			drawScaled(ctx, value, vx, ty, accent, s, true);
			if (format.equals("LABEL_LAST")) drawScaled(ctx, label, vx + vw, ty, textColor, s, true);
		}
		setBounds(0, x, y, w, h);
	}

	/* ---------- Ping ---------- */

	private static void updatePing(MinecraftClient mc) {
		if (mc.isInSingleplayer()) {
			pingAvailable = false;
			pingState = "--";
			pingTarget = -1;
			return;
		}
		if (mc.getNetworkHandler() == null || mc.player == null) {
			pingAvailable = false;
			pingState = "N/A";
			pingTarget = -1;
			return;
		}
		PlayerListEntry entry = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
		if (entry == null) {
			pingAvailable = false;
			pingState = "N/A";
			pingTarget = -1;
			return;
		}
		pingAvailable = true;
		pingState = "";
		pingTarget = Math.max(0, entry.getLatency());
	}

	private static void renderPing(DrawContext ctx, MinecraftClient mc, float dt) {
		if (pingTickCounter-- <= 0) {
			pingTickCounter = 20; // refresh once per second
			updatePing(mc);
		}
		ThemeManager.Palette pal = ThemeManager.palette();
		float s = globalScale();
		String value;
		int accent = elemColor("ping", pal.accent);
		if (pingAvailable) {
			pingShown += (pingTarget - pingShown) * Math.min(1f, dt * 8f);
			value = Math.round(pingShown) + "ms";
		} else {
			value = pingState;
			accent = pal.muted;
		}
		boolean withLabel = bool("hud.ping.label", true);
		String label = withLabel ? "PING: " : "";
		int textColor = elemColor("ping", pal.text);
		int pad = (int) Math.round(4 * s);
		int lw = label.isEmpty() ? 0 : textWidth(label, s);
		int vw = textWidth(value, s);
		int w = lw + vw + pad * 2;
		int h = (int) Math.ceil(9 * s) + pad * 2 - 2;
		int x = pos("ping.x", 6);
		int y = pos("ping.y", 6 + (int) Math.ceil(22 * s));
		int bg = op(elemColor("ping", pal.panel2), globalOpacity());
		int border = op(pal.line2, Math.min(100, globalOpacity() + 10));
		boolean bgOn = bool("hud.ping.bg", true);
		boolean borderOn = bool("hud.ping.border", true);
		if (bgOn || borderOn) panelBox(ctx, x, y, w, h, bgOn ? bg : 0x00000000, border, borderOn);
		int tx = x + pad;
		int ty = y + pad - 1;
		if (withLabel) drawScaled(ctx, label, tx, ty, textColor, s, true);
		drawScaled(ctx, value, tx + lw, ty, accent, s, true);
		setBounds(1, x, y, w, h);
	}

	/* ---------- Array List ---------- */

	private static int categoryColor(Module m) {
		Category c = m.getCategory();
		return switch (c) {
			case COMBAT -> 0xFFFF6B81;
			case MOVEMENT -> 0xFF4ADE80;
			case RENDER -> 0xFF60A5FA;
			case VISUALS -> 0xFFE879F9;
			case UTILITY -> 0xFFFBBF24;
			case WORLD -> 0xFF34D399;
			case INVENTORY -> 0xFFF472B6;
			case NETWORK -> 0xFF22D3EE;
			case MINIGAMES -> 0xFFA78BFA;
			case MACRO -> 0xFFFB923C;
			default -> 0xFFCBD5E1;
		};
	}

	/** Value ids chosen for a module's array list suffix (config text hud.arraylist.values.<module>). */
	public static List<String> arrayValueIds(String moduleId) {
		String raw = text("hud.arraylist.values." + moduleId, "");
		List<String> out = new ArrayList<>();
		if (raw == null) return out;
		for (String part : raw.split(",")) {
			String t = part.trim();
			if (!t.isEmpty()) out.add(t);
		}
		return out;
	}

	public static boolean arrayValueSelected(String moduleId, String valueId) {
		return arrayValueIds(moduleId).contains(valueId);
	}

	public static void toggleArrayValue(String moduleId, String valueId) {
		List<String> ids = arrayValueIds(moduleId);
		if (!ids.remove(valueId)) ids.add(valueId);
		setText("hud.arraylist.values." + moduleId, String.join(",", ids));
	}

	private static String arraySuffix(Module m) {
		List<Module.Value> values = m.getValues();
		if (!values.isEmpty()) {
			List<String> selected = arrayValueIds(m.getId());
			if (!selected.isEmpty()) {
				StringBuilder sb = new StringBuilder();
				for (Module.Value v : values) {
					if (!selected.contains(v.id())) continue;
					String cur = v.current();
					if (cur == null || cur.isEmpty()) continue;
					if (sb.length() > 0) sb.append(", ");
					sb.append(cur);
				}
				if (sb.length() > 0) return " " + sb;
			}
		}
		if (!bool("hud.arraylist.suffix", false)) return "";
		String info = m.getInfo();
		if (info == null || info.isEmpty()) return "";
		return " " + info;
	}

	private static void renderArrayList(DrawContext ctx, MinecraftClient mc, float dt) {
		ThemeManager.Palette pal = ThemeManager.palette();
		float size = (float) Math.max(0.5, Math.min(1.5, num("hud.arraylist.size", 1.0))) * globalScale();
		int pad = (int) Math.round(num("hud.arraylist.pad", 5) * size);
		int gap = (int) Math.round(num("hud.arraylist.gap", 2) * size);
		int spacing = (int) Math.round(num("hud.spacing", 3) * size);
		int speed = (int) Math.round(num("hud.arraylist.speed", 5));
		float rate = Math.min(1f, dt * (2f + speed * 1.6f));
		boolean bgOn = bool("hud.arraylist.bg", true);
		boolean borderOn = bool("hud.arraylist.border", false);
		boolean catColor = bool("hud.arraylist.catcolor", false);
		int opacity = globalOpacity();
		int bg = op(elemColor("arraylist", pal.panel2), (int) (opacity * 0.9));
		int border = op(pal.line2, Math.min(100, opacity + 10));
		String overrideHex = text("hud.arraylist.color", "");
		int override = overrideHex == null || overrideHex.isEmpty() ? 0 : ThemeManager.parseHex(overrideHex);
		boolean hasOverride = override != 0;

		// Mark enabled modules
		Map<String, Boolean> active = ACTIVE;
		active.clear();
		for (Module m : Modules.all()) {
			if (m.getType() == ModuleType.TOGGLE && m.isEnabled()) active.put(m.getId(), Boolean.TRUE);
		}
		// Existing rows: update targets
		for (Row r : ROWS) {
			boolean on = active.containsKey(r.module.getId());
			String want = r.module.getName() + arraySuffix(r.module);
			if (!want.equals(r.text)) {
				r.text = want;
				r.width = textWidth(want, size);
			}
			r.progress += ((on ? 1f : 0f) - r.progress) * rate;
			if (!on && r.progress < 0.02f) r.progress = 0f;
		}
		ROWS.removeIf(r -> r.progress <= 0f && !active.containsKey(r.module.getId()));
		// New rows
		for (Module m : Modules.all()) {
			if (!active.containsKey(m.getId())) continue;
			boolean found = false;
			for (Row r : ROWS) {
				if (r.module == m) {
					found = true;
					break;
				}
			}
			if (!found) {
				Row r = new Row();
				r.module = m;
				r.text = m.getName() + arraySuffix(m);
				r.width = textWidth(r.text, size);
				ROWS.add(r);
			}
		}
		ROWS.sort(Comparator.comparingInt((Row r) -> r.width).reversed());

		int rowH = (int) Math.ceil(9 * size) + pad;
		String corner = mode("hud.arraylist.corner", "TOP_RIGHT");
		boolean custom = corner.equals("CUSTOM");
		boolean right = !custom && corner.endsWith("RIGHT");
		boolean bottom = !custom && corner.startsWith("BOTTOM");

		for (int i = 0; i < ROWS.size(); i++) {
			Row r = ROWS.get(i);
			if (!r.started) {
				r.started = true;
				r.y = bottom ? ROWS.size() - 1 : 0;
			}
			r.y += (i - r.y) * rate;
			r.color = hasOverride ? (override & 0xFFFFFF) : (catColor ? categoryColor(r.module) : (pal.accent & 0xFFFFFF));
		}

		int listW = 0;
		for (Row r : ROWS) listW = Math.max(listW, (int) (r.width * Math.min(1f, r.progress + 0.05f)));
		int maxW = 0;
		for (Row r : ROWS) maxW = Math.max(maxW, r.width + pad * 2);
		int totalH = ROWS.isEmpty() ? 0 : (int) ((ROWS.size() - 1) * (rowH + gap) + Math.min(rowH, (int) (rowH * maxProgress() + 1)) + (spacing - gap) * 0);
		if (totalH <= 0) totalH = rowH;
		int margin = 4;
		int anchorX = custom ? pos("arraylist.x", mc.getWindow().getScaledWidth() - maxW - 8) : (right ? mc.getWindow().getScaledWidth() - margin : margin);
		int anchorY;
		int topY;
		if (custom) {
			anchorY = pos("arraylist.y", 8);
			topY = anchorY;
		} else if (bottom) {
			int total = ROWS.isEmpty() ? 0 : ROWS.size() * rowH + (ROWS.size() - 1) * gap;
			topY = mc.getWindow().getScaledHeight() - margin - total;
			anchorY = mc.getWindow().getScaledHeight() - margin;
		} else {
			topY = margin;
			anchorY = margin;
		}
		int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, maxX = 0, maxY = 0;
		for (int i = 0; i < ROWS.size(); i++) {
			Row r = ROWS.get(i);
			float prog = Math.max(0f, Math.min(1f, r.progress));
			if (prog <= 0f) continue;
			int fullW = r.width + pad * 2;
			int w = Math.max(1, (int) (fullW * prog));
			int rowY = (int) Math.round(topY + r.y * (rowH + gap));
			int rowX = right ? anchorX - w : anchorX;
			int alpha = (int) (255 * Math.min(1f, prog * 1.6f));
			int c = (alpha << 24) | r.color;
			if (bgOn) panelBox(ctx, rowX, rowY, w, rowH, op(bg, alpha * 100 / 255 + 1), border, borderOn);
			int tx = right ? rowX + pad : rowX + pad;
			boolean fits = w >= r.width + pad;
			if (fits) {
				drawScaled(ctx, r.text, tx, rowY + (rowH - (int) Math.ceil(9 * size)) / 2 + 1, c, size, true);
			}
			minX = Math.min(minX, rowX);
			minY = Math.min(minY, rowY);
			maxX = Math.max(maxX, rowX + w);
			maxY = Math.max(maxY, rowY + rowH);
		}
		if (minX == Integer.MAX_VALUE) {
			clearBounds(2);
		} else {
			setBounds(2, minX, minY, maxX - minX, maxY - minY);
		}
	}

	private static final Map<String, Boolean> ACTIVE = new HashMap<>();

	private static float maxProgress() {
		float m = 0;
		for (Row r : ROWS) m = Math.max(m, r.progress);
		return m;
	}

	/* ---------- Donut SMP region map ---------- */

	private static Path mapPath() {
		return FabricLoader.getInstance().getConfigDir().resolve("nyx").resolve("donut_map.png");
	}

	private static void loadMapIfNeeded(MinecraftClient mc) {
		if (mapTried) return;
		mapTried = true;
		try {
			// A file in config/nyx/donut_map.png wins. Without it, use the built-in map.
			InputStream in;
			Path p = mapPath();
			if (Files.exists(p)) {
				in = Files.newInputStream(p);
			} else {
				in = HudManager.class.getResourceAsStream(BUNDLED_MAP);
			}
			if (in == null) {
				mapLoaded = false;
				return;
			}
			try (InputStream stream = in) {
				NativeImage img = NativeImage.read(stream);
				mapTexW = img.getWidth();
				mapTexH = img.getHeight();
				sampleRegionColors(img);
				NativeImageBackedTexture tex = new NativeImageBackedTexture(() -> "nyx_donut_map", img);
				mc.getTextureManager().registerTexture(MAP_ID, tex);
				mapLoaded = true;
			}
		} catch (Exception e) {
			mapLoaded = false;
		}
	}

	/** Called when the user clicks "reload map" in the editor. */
	public static void reloadMap(MinecraftClient mc) {
		if (mapLoaded) {
			mc.getTextureManager().destroyTexture(MAP_ID);
		}
		mapTried = false;
		mapLoaded = false;
		loadMapIfNeeded(mc);
	}

	private static void renderMap(DrawContext ctx, MinecraftClient mc) {
		loadMapIfNeeded(mc);
		ThemeManager.Palette pal = ThemeManager.palette();
		float gs = globalScale();
		int size = (int) Math.round(num("hud.map.size", 110) * gs);
		size = Math.max(40, Math.min(400, size));
		int mopacity = (int) Math.round(num("hud.map.opacity", 90));
		boolean rounded = bool("hud.map.rounded", true);
		boolean borderOn = bool("hud.map.border", true);
		int x = pos("map.x", mc.getWindow().getScaledWidth() - size - 8);
		int y = pos("map.y", 8);
		int bg = op(ThemeManager.mix(elemColor("map", pal.panel), 0xFF000000, 0.2f), (int) (globalOpacity() * mopacity / 100.0));
		int border = op(pal.line2, Math.min(100, globalOpacity() + 15));

		// Background
		ctx.fill(x, y, x + size, y + size, bg);
		if (mapLoaded && mapTexW > 0 && mapTexH > 0) {
			double zoom = Math.max(0.5, Math.min(4.0, num("hud.map.zoom", 1.0)));
			// Fit the whole picture inside the widget and keep the shape of the image.
			double fit = Math.min(size / (double) mapTexW, size / (double) mapTexH);
			int drawW = Math.max(1, (int) Math.round(mapTexW * fit * zoom));
			int drawH = Math.max(1, (int) Math.round(mapTexH * fit * zoom));
			int ox = x + (size - drawW) / 2;
			int oy = y + (size - drawH) / 2;
			if (zoom > 1.0 && mc.player != null) {
				// Zoomed in: pan the map so your dot stays in the middle.
				double[] uv = worldToMap(mc.player.getX(), mc.player.getZ());
				if (uv != null) {
					ox = (int) Math.round(x + size / 2.0 - uv[0] * drawW);
					oy = (int) Math.round(y + size / 2.0 - uv[1] * drawH);
					ox = Math.max(x + size - drawW, Math.min(x, ox));
					oy = Math.max(y + size - drawH, Math.min(y, oy));
				}
			}
			ctx.enableScissor(x, y, x + size, y + size);
			// A dynamic texture is not in the GUI sprite atlas, so draw it as a plain
			// texture with the full image size. drawGuiTexture would show the missing
			// purple-black texture for an id that is not a sprite.
			ctx.drawTexture(RenderPipelines.GUI_TEXTURED, MAP_ID, ox, oy, 0.0f, 0.0f, drawW, drawH, mapTexW, mapTexH);
			ctx.disableScissor();
			drawPlayerMarker(ctx, mc, x, y, size, ox, oy, drawW, drawH);
			drawRegionLabel(ctx, mc, x, y, size);
		} else {
			// Honest empty state: no map image provided yet.
			String l1 = "NO MAP IMAGE";
			String l2 = "PUT donut_map.png IN";
			String l3 = "config/nyx/";
			int c = elemColor("map", pal.muted);
			int cy = y + size / 2 - 14;
			ctx.drawText(mc.textRenderer, l1, x + (size - mc.textRenderer.getWidth(l1)) / 2, cy, c, false);
			if (size >= 110) {
				ctx.drawText(mc.textRenderer, l2, x + (size - mc.textRenderer.getWidth(l2)) / 2, cy + 11, pal.primaryDim | 0xFF000000, false);
				ctx.drawText(mc.textRenderer, l3, x + (size - mc.textRenderer.getWidth(l3)) / 2, cy + 21, pal.primaryDim | 0xFF000000, false);
			}
		}
		if (rounded) {
			int r = Math.min(6, size / 8);
			// Chop the four corners with the backdrop-less trick: draw 1px steps as transparent cutouts is not possible with fill;
			// instead draw small corner accents to soften the look.
			int edge = border;
			for (int i = 0; i < r; i++) {
				ctx.fill(x + i, y + i, x + i + 1, y + i + 1, edge);
				ctx.fill(x + size - i - 1, y + i, x + size - i, y + i + 1, edge);
				ctx.fill(x + i, y + size - i - 1, x + i + 1, y + size - i, edge);
				ctx.fill(x + size - i - 1, y + size - i - 1, x + size - i, y + size - i, edge);
			}
		}
		if (borderOn) {
			ctx.fill(x, y, x + size, y + 1, border);
			ctx.fill(x, y + size - 1, x + size, y + size, border);
			ctx.fill(x, y, x + 1, y + size, border);
			ctx.fill(x + size - 1, y, x + size, y + size, border);
		}
		if (bool("hud.map.legend", true) && mapLoaded) {
			drawRegionLegend(ctx, mc, x, y, size, bg, border);
		}
		setBounds(3, x, y, size, size);
	}

	/**
	 * Converts world X and Z to map positions (0..1, 0..1). The calibration comes from
	 * config text "hud.map.cal" = "minX,maxX,minZ,maxZ". The DonutSMP Overworld bounds
	 * (-225000..225000 on X and Z) are the default, so the dot works at once.
	 */
	private static double[] worldToMap(double px, double pz) {
		String cal = text("hud.map.cal", DEFAULT_MAP_CAL);
		if (cal == null || cal.isBlank()) cal = DEFAULT_MAP_CAL;
		String[] parts = cal.split(",");
		if (parts.length != 4) return null;
		double minX, maxX, minZ, maxZ;
		try {
			minX = Double.parseDouble(parts[0].trim());
			maxX = Double.parseDouble(parts[1].trim());
			minZ = Double.parseDouble(parts[2].trim());
			maxZ = Double.parseDouble(parts[3].trim());
		} catch (NumberFormatException e) {
			return null;
		}
		if (maxX <= minX || maxZ <= minZ) return null;
		double u = (px - minX) / (maxX - minX);
		double v = (pz - minZ) / (maxZ - minZ);
		if (u < 0 || u > 1 || v < 0 || v > 1) return null;
		return new double[] { u, v };
	}

	/** Reads one colour per region name from the map image: the centre of a cell with that name. */
	private static void sampleRegionColors(NativeImage img) {
		java.util.Arrays.fill(REGION_COLORS, 0);
		int w = img.getWidth();
		int h = img.getHeight();
		if (w <= 0 || h <= 0) return;
		for (int row = 0; row < DonutRegions.GRID; row++) {
			for (int col = 0; col < DonutRegions.GRID; col++) {
				int idx = DonutRegions.nameIndexAtCell(col, row);
				if (idx < 0 || idx >= REGION_COLORS.length || REGION_COLORS[idx] != 0) continue;
				int px = Math.min(w - 1, (int) ((col + 0.5) * w / DonutRegions.GRID));
				int py = Math.min(h - 1, (int) ((row + 0.5) * h / DonutRegions.GRID));
				int c = img.getColorArgb(px, py);
				if (c != 0) REGION_COLORS[idx] = 0xFF000000 | (c & 0xFFFFFF);
			}
		}
	}

	/** Colour legend under the map: one colour square and name for each region. */
	private static void drawRegionLegend(DrawContext ctx, MinecraftClient mc, int x, int y, int size, int bg, int border) {
		ThemeManager.Palette pal = ThemeManager.palette();
		int names = DonutRegions.REGION_NAMES.length;
		int lineH = 10;
		int top = y + size + 8;
		int totalH = names * lineH + 8;
		ctx.fill(x, top, x + size, top + totalH, bg);
		if (bool("hud.map.border", true)) {
			ctx.fill(x, top, x + size, top + 1, border);
			ctx.fill(x, top + totalH - 1, x + size, top + totalH, border);
			ctx.fill(x, top, x + 1, top + totalH, border);
			ctx.fill(x + size - 1, top, x + size, top + totalH, border);
		}
		for (int i = 0; i < names; i++) {
			int ly = top + 5 + i * lineH;
			int c = REGION_COLORS[i] != 0 ? REGION_COLORS[i] : pal.muted;
			ctx.fill(x + 4, ly, x + 12, ly + 8, 0xFF000000);
			ctx.fill(x + 5, ly + 1, x + 11, ly + 7, c);
			ctx.drawText(mc.textRenderer, DonutRegions.REGION_NAMES[i], x + 15, ly, elemColor("map", pal.text), false);
		}
	}

	/** Draws your position dot and a facing pointer on the map. */
	private static void drawPlayerMarker(DrawContext ctx, MinecraftClient mc, int x, int y, int size,
			int ox, int oy, int drawW, int drawH) {
		if (mc.player == null || drawW <= 0 || drawH <= 0) return;
		double[] uv = worldToMap(mc.player.getX(), mc.player.getZ());
		if (uv == null) return;
		int mx = ox + (int) Math.round(uv[0] * drawW);
		int my = oy + (int) Math.round(uv[1] * drawH);
		if (mx < x || mx > x + size || my < y || my > y + size) return;
		// Facing pointer: north (-Z) is up on the map, yaw 0 faces south (+Z).
		double yaw = Math.toRadians(mc.player.getYaw());
		double dx = -Math.sin(yaw);
		double dy = Math.cos(yaw);
		int drawCx = Math.max(x + 10, Math.min(x + size - 10, mx));
		int drawCy = Math.max(y + 10, Math.min(y + size - 10, my));
		// Black outline, then white and red, so the arrow is clear on every region colour.
		fillTriangle(ctx, drawCx, drawCy, dx, dy, 12.0, 5.5, 0xFF000000);
		fillTriangle(ctx, drawCx, drawCy, dx, dy, 10.0, 4.0, 0xFFFFFFFF);
		fillTriangle(ctx, drawCx, drawCy, dx, dy, 8.0, 2.3, 0xFFFF2D2D);
		// Position dot on top: dark ring, white ring and a red centre.
		ctx.fill(mx - 5, my - 5, mx + 6, my + 6, 0xFF000000);
		ctx.fill(mx - 4, my - 4, mx + 5, my + 5, 0xFFFFFFFF);
		ctx.fill(mx - 3, my - 3, mx + 4, my + 4, 0xFFFF2D2D);
		ctx.fill(mx - 1, my - 1, mx + 2, my + 2, 0xFFFFFFFF);
	}

	/** Fills a triangle that points from (cx, cy) in direction (dx, dy). */
	private static void fillTriangle(DrawContext ctx, int cx, int cy, double dx, double dy,
			double tip, double halfBase, int color) {
		double tx = cx + dx * tip, ty = cy + dy * tip;
		double bx = cx - dx * 2.0, by = cy - dy * 2.0;
		double px = -dy, py = dx;
		double x1 = bx + px * halfBase, y1 = by + py * halfBase;
		double x2 = bx - px * halfBase, y2 = by - py * halfBase;
		int minX = (int) Math.floor(Math.min(tx, Math.min(x1, x2)));
		int maxX = (int) Math.ceil(Math.max(tx, Math.max(x1, x2)));
		int minY = (int) Math.floor(Math.min(ty, Math.min(y1, y2)));
		int maxY = (int) Math.ceil(Math.max(ty, Math.max(y1, y2)));
		for (int py2 = minY; py2 <= maxY; py2++) {
			for (int px2 = minX; px2 <= maxX; px2++) {
				double sx = px2 + 0.5, sy = py2 + 0.5;
				double d1 = edge(tx, ty, x1, y1, sx, sy);
				double d2 = edge(x1, y1, x2, y2, sx, sy);
				double d3 = edge(x2, y2, tx, ty, sx, sy);
				boolean neg = d1 < 0 || d2 < 0 || d3 < 0;
				boolean pos = d1 > 0 || d2 > 0 || d3 > 0;
				if (!(neg && pos)) ctx.fill(px2, py2, px2 + 1, py2 + 1, color);
			}
		}
	}

	private static double edge(double ax, double ay, double bx, double by, double px, double py) {
		return (px - ax) * (by - ay) - (py - ay) * (bx - ax);
	}

	/** Shows which region you are in at the bottom of the map. */
	private static void drawRegionLabel(DrawContext ctx, MinecraftClient mc, int x, int y, int size) {
		if (mc.player == null) return;
		String label = DonutRegions.regionLabel(mc.player.getX(), mc.player.getZ());
		int textW = mc.textRenderer.getWidth(label);
		if (textW <= 0) return;
		float scale = Math.min(1.0f, (size - 8f) / textW);
		if (scale < 0.5f) scale = 0.5f;
		int drawW = (int) Math.ceil(textW * scale);
		int drawH = (int) Math.ceil(9 * scale);
		int bx = x + (size - drawW) / 2;
		int by = y + size - drawH - 4;
		ctx.fill(x + 1, by - 2, x + size - 1, y + size - 1, 0xB0000000);
		drawScaled(ctx, label, bx, by, 0xFFFFFFFF, scale, false);
	}

	/* ---------- Block count (Scaffold) ---------- */

	private static void renderBlockCount(DrawContext ctx, MinecraftClient mc) {
		if (mc.player == null) return;
		ThemeManager.Palette pal = ThemeManager.palette();
		float s = globalScale();
		int count = Scaffold.countPlaceable(mc.player);
		String label = "BLOCKS: ";
		String value = String.valueOf(count);
		int textColor = elemColor("blockcount", pal.text);
		int accent = elemColor("blockcount", pal.accent);
		int pad = (int) Math.round(4 * s);
		int lw = textWidth(label, s);
		int vw = textWidth(value, s);
		int w = lw + vw + pad * 2;
		int h = (int) Math.ceil(9 * s) + pad * 2 - 2;
		int sw = mc.getWindow().getScaledWidth();
		int sh = mc.getWindow().getScaledHeight();
		int x = pos("blockcount.x", (sw - w) / 2);
		int y = pos("blockcount.y", (sh - h) / 2);
		int bg = op(elemColor("blockcount", pal.panel2), globalOpacity());
		int border = op(pal.line2, Math.min(100, globalOpacity() + 10));
		boolean bgOn = bool("hud.blockcount.bg", true);
		boolean borderOn = bool("hud.blockcount.border", true);
		if (bgOn || borderOn) panelBox(ctx, x, y, w, h, bgOn ? bg : 0x00000000, border, borderOn);
		int tx = x + pad;
		int ty = y + pad - 1;
		drawScaled(ctx, label, tx, ty, textColor, s, true);
		drawScaled(ctx, value, tx + lw, ty, accent, s, true);
		setBounds(4, x, y, w, h);
	}

	public static void setBounds(int i, int x, int y, int w, int h) {
		BOUNDS[i][0] = x;
		BOUNDS[i][1] = y;
		BOUNDS[i][2] = w;
		BOUNDS[i][3] = h;
	}
}
