package com.nyx.client.theme;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.nyx.client.config.ConfigManager;
import com.nyx.client.config.NyxConfig;

/**
 * Central theme store. Every GUI color comes from here.
 * Presets and the custom theme share the same palette pipeline.
 */
public final class ThemeManager {
	/** Live palette. ClickGuiScreen and the HUD read these fields every frame. */
	public static final class Palette {
		public int black, backdrop, panel, panel2, panel3, line, line2, hover, selected;
		public int primary, accent, primaryLo, primaryDim, text, muted, off, white;
		public int chipBg, cardOnBg, trackAlt, checkA, checkB, listenBg, listenBgHi, scrollTrack, knobHi, border2;
		public int argb(int key) {
			return switch (key) {
				case 0 -> black; case 1 -> backdrop; case 2 -> panel; case 3 -> panel2; case 4 -> panel3;
				case 5 -> line; case 6 -> line2; case 7 -> hover; case 8 -> selected; case 9 -> primary;
				case 10 -> accent; case 11 -> primaryLo; case 12 -> primaryDim; case 13 -> text; case 14 -> muted;
				case 15 -> off; case 16 -> white; case 17 -> chipBg; case 18 -> cardOnBg; case 19 -> trackAlt;
				case 20 -> checkA; case 21 -> checkB; case 22 -> listenBg; case 23 -> listenBgHi;
				case 24 -> scrollTrack; case 25 -> knobHi; default -> border2;
			};
		}
	}

	public static final int BLACK = 0, BACKDROP = 1, PANEL = 2, PANEL2 = 3, PANEL3 = 4, LINE = 5, LINE2 = 6,
			HOVER = 7, SELECTED = 8, PRIMARY = 9, ACCENT = 10, PRIMARY_LO = 11, PRIMARY_DIM = 12, TEXT = 13,
			MUTED = 14, OFF = 15, WHITE = 16, CHIP_BG = 17, CARD_ON_BG = 18, TRACK_ALT = 19, CHECK_A = 20,
			CHECK_B = 21, LISTEN_BG = 22, LISTEN_BG_HI = 23, SCROLL_TRACK = 24, KNOB_HI = 25, BORDER2 = 26;
	public static final int KEY_COUNT = 27;

	/** Default (original) palette. Must stay pixel-identical to the old hardcoded GUI colors. */
	private static final int[] DEFAULT = {
			0xFF000000, 0xE8050208, 0xFF0D0616, 0xFF130A1F, 0xFF1A0D2B, 0xFF33184F, 0xFF4A2470,
			0xFF4A2470, 0xFFA855F7, 0xFFA855F7, 0xFFDCB8FF, 0xFF7C3AED, 0xFF3B1D5E, 0xFFEFE6FF,
			0xFFA58CC4, 0xFF241536, 0xFFFFFFFF, 0xFF0A0412, 0xFF150A24, 0xFF28153F, 0xFF1B0C30,
			0xFF120820, 0xFF2A0F45, 0xFF54208A, 0xFF0A0410, 0xFFCDBBE6, 0xFF4A2470
	};

	public record Preset(String id, String name, int[] colors, boolean glass, int opacity, int blur) {
	}

	/** Custom color keys shown in Settings > Theme. */
	public static final String[] CUSTOM_KEYS = { "primary", "secondary", "accent", "background", "panel", "text",
			"border", "hover", "selected" };
	public static final String[] CUSTOM_LABELS = { "PRIMARY", "SECONDARY", "ACCENT", "BACKGROUND", "PANEL", "TEXT",
			"BORDER", "HOVER", "SELECTED" };
	/** Default values of the custom keys (Default preset). */
	private static final int[] CUSTOM_DEFAULTS = { 0xFFA855F7, 0xFF130A1F, 0xFFDCB8FF, 0xE8050208, 0xFF0D0616,
			0xFFEFE6FF, 0xFF33184F, 0xFF4A2470, 0xFFA855F7 };

	public static final String[] PRESET_IDS = { "default", "glass", "dark", "midnight", "amoled", "light", "purple",
			"blue", "red", "green", "sunset", "custom" };
	public static final String[] PRESET_NAMES = { "DEFAULT", "GLASS", "DARK", "MIDNIGHT", "AMOLED", "LIGHT", "PURPLE",
			"BLUE", "RED", "GREEN", "SUNSET", "CUSTOM" };

	private static final Map<String, Preset> PRESETS = new LinkedHashMap<>();
	private static final Palette PAL = new Palette();
	private static final Map<String, Integer> custom = new LinkedHashMap<>();
	private static String currentId = "default";
	private static int opacity = 100;
	private static int blur = 6;
	private static boolean customGlass = false;
	private static int[] currentColors = DEFAULT;

	static {
		PRESETS.put("default", new Preset("default", "DEFAULT", DEFAULT, false, 100, 0));
		PRESETS.put("glass", new Preset("glass", "GLASS", palette(DEFAULT,
				0xFF20142E, 0xFF281A3A, 0xFF32224A, 0xFF7C5AB0, 0xFF9C7AD0, 0xFFA855F7, 0xFFDCB8FF, 0xFF8B5CF6,
				0xFF4B2D78, 0xFFF5EEFF, 0xFFB9A3D6, 0xFF2E1E45, 0xFF120A1C, 0xFFFFFFFF, 0xE6120A1C, 0xFF1F1233,
				0xFF2A1A40, 0xFF3A2A55, 0xFF281A3A, 0xFF3C2A5C, 0xFF33234D, 0xFF3C2A5C, 0xFF211432, 0xFFE8DCFF,
				0xFF9C7AD0), true, 55, 6));
		PRESETS.put("dark", new Preset("dark", "DARK", palette(DEFAULT,
				0xFF15171C, 0xFF1B1E25, 0xFF22262F, 0xFF353A45, 0xFF4A5160, 0xFF8B93A7, 0xFFD7DCE8, 0xFF6B7490,
				0xFF343B4D, 0xFFE5E7EB, 0xFF9AA2B1, 0xFF262B33, 0xFF05070C, 0xFFFFFFFF, 0xF0101318, 0xFF1E222B,
				0xFF282D38, 0xFF353B47, 0xFF2A2F3A, 0xFF343A47, 0xFF343B4D, 0xFF333A48, 0xFF343B4D, 0xFF1E222B,
				0xFFE0E4EA, 0xFF4A5160), false, 100, 0));
		PRESETS.put("midnight", new Preset("midnight", "MIDNIGHT", palette(DEFAULT,
				0xFF0B1020, 0xFF101830, 0xFF152042, 0xFF24356B, 0xFF34509E, 0xFF3B82F6, 0xFF93C5FD, 0xFF1D4ED8,
				0xFF16244D, 0xFFE0EAFF, 0xFF8FA3D0, 0xFF131C38, 0xFF02040E, 0xFFFFFFFF, 0xE80A1020, 0xFF101830,
				0xFF152042, 0xFF24356B, 0xFF101830, 0xFF1A2A50, 0xFF16244D, 0xFF152042, 0xFF16244D, 0xFF101830,
				0xFFC7D8FF, 0xFF34509E), false, 100, 0));
		PRESETS.put("amoled", new Preset("amoled", "AMOLED", palette(DEFAULT,
				0xFF000000, 0xFF060608, 0xFF0C0C10, 0xFF1B1B22, 0xFF2C2C38, 0xFF8B5CF6, 0xFFC4B5FD, 0xFF5B21B6,
				0xFF1C1024, 0xFFF3F4F6, 0xFF8B8B96, 0xFF101014, 0xFF000000, 0xFFFFFFFF, 0xF0000000, 0xFF08080B,
				0xFF0E0E13, 0xFF18181F, 0xFF14141A, 0xFF1E1E28, 0xFF14141A, 0xFF1C1024, 0xFF1A1024, 0xFF08080B,
				0xFFEDEDF2, 0xFF2C2C38), false, 100, 0));
		PRESETS.put("light", new Preset("light", "LIGHT", palette(DEFAULT,
				0xFFF3F4F6, 0xFFE9EBF0, 0xFFDFE3EA, 0xFFC3C9D4, 0xFF9AA3B2, 0xFF7C3AED, 0xFF6D28D9, 0xFF5B21B6,
				0xFFD8CCF5, 0xFF1F2430, 0xFF5C6576, 0xFFD5D9E2, 0xFFF0F1F5, 0xFFFFFFFF, 0xCC2A2438, 0xFFF7F8FA,
				0xFFEEF0F5, 0xFFC3C9D4, 0xFFE4E7EE, 0xFFD9DEE8, 0xFFE9ECF2, 0xFFEDE9F7, 0xFFD8CCF5, 0xFFE9EBF0,
				0xFF4B3F6B, 0xFF9AA3B2), false, 100, 0));
		PRESETS.put("purple", new Preset("purple", "PURPLE", palette(DEFAULT,
				0xFF150A24, 0xFF1D0F30, 0xFF261440, 0xFF4A2470, 0xFF6B35A8, 0xFFB06CFF, 0xFFE4CCFF, 0xFF8B3FF0,
				0xFF4A2470, 0xFFF2E8FF, 0xFFB79CD8, 0xFF2C1747, 0xFF0A0412, 0xFFFFFFFF, 0xE80A0412, 0xFF1B0D2E,
				0xFF261440, 0xFF3A1E5E, 0xFF301848, 0xFF462466, 0xFF4A2470, 0xFF3E2060, 0xFF4A2470, 0xFF1D0F30,
				0xFFE0CCFF, 0xFF6B35A8), false, 100, 0));
		PRESETS.put("blue", new Preset("blue", "BLUE", palette(DEFAULT,
				0xFF0A1626, 0xFF0F1F36, 0xFF162B4A, 0xFF254878, 0xFF3A6BB0, 0xFF38BDF8, 0xFFBAE6FD, 0xFF0284C7,
				0xFF123A5C, 0xFFE6F4FF, 0xFF8FB4D6, 0xFF17304F, 0xFF020812, 0xFFFFFFFF, 0xE8020812, 0xFF0F1F36,
				0xFF162B4A, 0xFF254878, 0xFF162B4A, 0xFF203F66, 0xFF1B4068, 0xFF17304F, 0xFF1A3A5E, 0xFF0F1F36,
				0xFFCDEBFF, 0xFF254878), false, 100, 0));
		PRESETS.put("red", new Preset("red", "RED", palette(DEFAULT,
				0xFF1F0A0A, 0xFF2B0F10, 0xFF3A1416, 0xFF6B2428, 0xFF9B3A40, 0xFFEF4444, 0xFFFECACA, 0xFFB91C1C,
				0xFF5C1A1E, 0xFFFFEEEE, 0xFFD8A0A0, 0xFF3D1518, 0xFF0E0303, 0xFFFFFFFF, 0xE80E0303, 0xFF2B0F10,
				0xFF3A1416, 0xFF6B2428, 0xFF3A1416, 0xFF7A2A2E, 0xFF6B2428, 0xFF5C1A1E, 0xFF6B2428, 0xFF2B0F10,
				0xFFF5CFCF, 0xFF6B2428), false, 100, 0));
		PRESETS.put("green", new Preset("green", "GREEN", palette(DEFAULT,
				0xFF081A10, 0xFF0D2618, 0xFF133422, 0xFF216042, 0xFF2E8B5C, 0xFF22C55E, 0xFFBBF7D0, 0xFF15803D,
				0xFF14432A, 0xFFE8FFF0, 0xFF8FC4A6, 0xFF153C27, 0xFF020C06, 0xFFFFFFFF, 0xE8020C06, 0xFF0D2618,
				0xFF133422, 0xFF216042, 0xFF133422, 0xFF1C4E35, 0xFF1B5636, 0xFF153C27, 0xFF1A4A30, 0xFF0D2618,
				0xFFD4F7E2, 0xFF216042), false, 100, 0));
		PRESETS.put("sunset", new Preset("sunset", "SUNSET", palette(DEFAULT,
				0xFF1F1020, 0xFF2A1630, 0xFF361B3E, 0xFF6E3A5C, 0xFF9C5080, 0xFFFB923C, 0xFFFED7AA, 0xFFEA580C,
				0xFF6B2A3F, 0xFFFFF1E6, 0xFFD8A89C, 0xFF401F4A, 0xFF12060C, 0xFFFFFFFF, 0xE812060C, 0xFF2A1630,
				0xFF361B3E, 0xFF6E3A5C, 0xFF3A1D42, 0xFF7A3D66, 0xFF5C2A46, 0xFF6B2A3F, 0xFF7A3D66, 0xFF2A1630,
				0xFFF5D9C0, 0xFF6E3A5C), false, 100, 0));
		rebuild();
	}

	private ThemeManager() {
	}

	/** Build a palette from base colors and overrides in a fixed order. */
	private static int[] palette(int[] base, int... v) {
		int[] c = base.clone();
		if (v.length >= 25) {
			c[PANEL] = v[0]; c[PANEL2] = v[1]; c[PANEL3] = v[2]; c[LINE] = v[3]; c[LINE2] = v[4];
			c[PRIMARY] = v[5]; c[ACCENT] = v[6]; c[PRIMARY_LO] = v[7]; c[PRIMARY_DIM] = v[8];
			c[TEXT] = v[9]; c[MUTED] = v[10]; c[OFF] = v[11]; c[BACKDROP] = v[12]; c[WHITE] = v[13];
			c[CHIP_BG] = v[15]; c[CARD_ON_BG] = v[16]; c[TRACK_ALT] = v[17]; c[CHECK_A] = v[18];
			c[CHECK_B] = v[19]; c[LISTEN_BG] = v[20]; c[LISTEN_BG_HI] = v[21];
			c[SCROLL_TRACK] = v[22]; c[KNOB_HI] = v[23]; c[HOVER] = v[24]; c[SELECTED] = v[5];
			c[BORDER2] = v[4];
		}
		return c;
	}

	public static Palette palette() {
		return PAL;
	}

	public static int get(int key) {
		return PAL.argb(key);
	}

	public static List<Preset> presets() {
		return new ArrayList<>(PRESETS.values());
	}

	public static String currentId() {
		return currentId;
	}

	public static boolean isGlass() {
		if ("custom".equals(currentId)) return customGlass;
		Preset p = PRESETS.get(currentId);
		return p != null && p.glass();
	}

	public static int blur() {
		return blur;
	}

	public static int opacity() {
		return opacity;
	}

	public static boolean customGlass() {
		return customGlass;
	}

	public static void applyPreset(String id) {
		if (!PRESETS.containsKey(id)) id = "default";
		currentId = id;
		if ("custom".equals(id)) {
			opacity = 100;
		}
		rebuild();
		save();
	}

	public static void resetToDefault() {
		custom.clear();
		customGlass = false;
		blur = 6;
		opacity = 100;
		currentId = "default";
		rebuild();
		save();
	}

	/** HEX string (RRGGBB or AARRGGBB) of a custom key, or its default. */
	public static String customHex(String key) {
		int c = custom.containsKey(key) ? custom.get(key) : defaultOf(key);
		return String.format(Locale.ROOT, "%06X", c & 0xFFFFFF);
	}

	public static int customColor(String key) {
		return custom.containsKey(key) ? custom.get(key) : defaultOf(key);
	}

	private static int defaultOf(String key) {
		for (int i = 0; i < CUSTOM_KEYS.length; i++) if (CUSTOM_KEYS[i].equals(key)) return CUSTOM_DEFAULTS[i];
		return 0xFFA855F7;
	}

	/** Set a custom color from a typed HEX string. Returns true if the text was valid. */
	public static boolean setCustomHex(String key, String text) {
		int c = parseHex(text);
		if (c == 0) return false;
		custom.put(key, c);
		currentId = "custom";
		rebuild();
		save();
		return true;
	}

	/** Parse RRGGBB, #RRGGBB, AARRGGBB or #AARRGGBB. Returns 0 if invalid. */
	public static int parseHex(String text) {
		if (text == null) return 0;
		String s = text.trim();
		if (s.startsWith("#")) s = s.substring(1);
		if (s.length() == 6) s = "FF" + s;
		if (s.length() != 8) return 0;
		try {
			return (int) Long.parseLong(s, 16);
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	public static void setOpacity(int value) {
		opacity = Math.max(0, Math.min(100, value));
		rebuild();
		save();
	}

	public static void setBlur(int value) {
		blur = Math.max(0, Math.min(10, value));
		rebuild();
		save();
	}

	public static void setCustomGlass(boolean on) {
		customGlass = on;
		if (on) currentId = "custom";
		rebuild();
		save();
	}

	/** Rebuild the live palette from the active preset or the custom colors. */
	public static void rebuild() {
		int[] c;
		boolean useCustom = "custom".equals(currentId);
		if (useCustom) {
			c = buildCustom();
		} else {
			Preset p = PRESETS.get(currentId);
			if (p == null) p = PRESETS.get("default");
			c = p.colors().clone();
		}
		int alphaPct = useCustom ? opacity : 100;
		if (!useCustom) {
			Preset p = PRESETS.get(currentId);
			alphaPct = p == null ? 100 : p.opacity();
		}
		boolean glass = isGlass();
		c[SELECTED] = useCustom ? customColor("selected") : c[PRIMARY];
		if (useCustom) {
			for (int i = 0; i < CUSTOM_KEYS.length; i++) {
				if ("selected".equals(CUSTOM_KEYS[i]) && !custom.containsKey("selected")) c[SELECTED] = customColor("primary");
			}
		}
		currentColors = c;
		int[] out = c.clone();
		if (alphaPct < 100) {
			int[] surface = { BACKDROP, PANEL, PANEL2, PANEL3, LINE, LINE2, HOVER, OFF, CHIP_BG, CARD_ON_BG,
					TRACK_ALT, CHECK_A, CHECK_B, LISTEN_BG, LISTEN_BG_HI, SCROLL_TRACK, PRIMARY_DIM, SELECTED,
					BORDER2, BLACK };
			for (int k : surface) out[k] = withAlpha(out[k], alphaPct);
		}
		if (glass) out[BORDER2] = withAlpha(mix(out[BORDER2], 0xFFFFFFFF, 0.25f), 100);
		for (int i = 0; i < KEY_COUNT; i++) setField(i, out[i]);
	}

	private static int[] buildCustom() {
		int panel = customColor("panel");
		int secondary = customColor("secondary");
		int primary = customColor("primary");
		int accent = customColor("accent");
		int text = customColor("text");
		int border = customColor("border");
		int background = customColor("background");
		int[] c = DEFAULT.clone();
		c[BACKDROP] = background;
		c[PANEL] = panel;
		c[PANEL2] = custom.containsKey("secondary") ? secondary : mix(panel, 0xFFFFFFFF, 0.05f);
		c[PANEL3] = custom.containsKey("secondary") ? mix(secondary, 0xFFFFFFFF, 0.06f) : mix(panel, 0xFFFFFFFF, 0.1f);
		c[PRIMARY] = primary;
		c[ACCENT] = accent;
		c[PRIMARY_LO] = custom.containsKey("primary") ? darken(primary, 0.25f) : c[PRIMARY_LO];
		c[PRIMARY_DIM] = custom.containsKey("primary") ? mix(primary, panel, 0.6f) : c[PRIMARY_DIM];
		c[TEXT] = text;
		c[MUTED] = custom.containsKey("text") ? mix(text, panel, 0.45f) : c[MUTED];
		c[LINE] = border;
		c[LINE2] = custom.containsKey("border") ? lighten(border, 0.22f) : c[LINE2];
		c[HOVER] = custom.containsKey("hover") ? customColor("hover") : c[LINE2];
		c[SELECTED] = custom.containsKey("selected") ? customColor("selected") : primary;
		c[CHIP_BG] = darken(panel, 0.3f);
		c[CARD_ON_BG] = mix(panel, c[SELECTED], 0.14f);
		c[TRACK_ALT] = lighten(panel, 0.08f);
		c[CHECK_A] = lighten(panel, 0.08f);
		c[CHECK_B] = darken(panel, 0.2f);
		c[LISTEN_BG] = mix(panel, c[PRIMARY], 0.25f);
		c[LISTEN_BG_HI] = mix(panel, c[PRIMARY], 0.55f);
		c[SCROLL_TRACK] = darken(panel, 0.3f);
		c[KNOB_HI] = c[ACCENT];
		c[BORDER2] = c[LINE2];
		return c;
	}

	private static void setField(int key, int v) {
		switch (key) {
			case 0 -> PAL.black = v; case 1 -> PAL.backdrop = v; case 2 -> PAL.panel = v; case 3 -> PAL.panel2 = v;
			case 4 -> PAL.panel3 = v; case 5 -> PAL.line = v; case 6 -> PAL.line2 = v; case 7 -> PAL.hover = v;
			case 8 -> PAL.selected = v; case 9 -> PAL.primary = v; case 10 -> PAL.accent = v;
			case 11 -> PAL.primaryLo = v; case 12 -> PAL.primaryDim = v; case 13 -> PAL.text = v;
			case 14 -> PAL.muted = v; case 15 -> PAL.off = v; case 16 -> PAL.white = v; case 17 -> PAL.chipBg = v;
			case 18 -> PAL.cardOnBg = v; case 19 -> PAL.trackAlt = v; case 20 -> PAL.checkA = v;
			case 21 -> PAL.checkB = v; case 22 -> PAL.listenBg = v; case 23 -> PAL.listenBgHi = v;
			case 24 -> PAL.scrollTrack = v; case 25 -> PAL.knobHi = v; default -> PAL.border2 = v;
		}
	}

	/* ---------- color math ---------- */

	public static int withAlpha(int color, int pct) {
		int a = (color >>> 24) * pct / 100;
		return (a << 24) | (color & 0xFFFFFF);
	}

	public static int mix(int a, int b, float t) {
		int aa = a >>> 24, ba = b >>> 24;
		int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
		int g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
		int bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
		int al = (int) (aa * (1 - t) + ba * t);
		return (al << 24) | (r << 16) | (g << 8) | bl;
	}

	public static int lighten(int c, float t) {
		return (c & 0xFF000000) | (mix(c, 0xFFFFFFFF, t) & 0xFFFFFF);
	}

	public static int darken(int c, float t) {
		return (c & 0xFF000000) | (mix(c, 0xFF000000, t) & 0xFFFFFF);
	}

	/* ---------- persistence ---------- */

	public static void load() {
		NyxConfig.ThemeConfig t = ConfigManager.get().theme;
		if (t == null) {
			applyPreset("default");
			return;
		}
		custom.clear();
		if (t.customColors != null) {
			for (Map.Entry<String, String> e : t.customColors.entrySet()) {
				int c = parseHex(e.getValue());
				if (c != 0) custom.put(e.getKey(), c);
			}
		}
		opacity = Math.max(0, Math.min(100, t.opacity));
		blur = Math.max(0, Math.min(10, t.blur));
		customGlass = t.glass;
		currentId = PRESETS.containsKey(t.preset) ? t.preset : "default";
		rebuild();
	}

	/** Write the theme state into the config object. Call ConfigManager.save() after. */
	public static void writeToConfig() {
		NyxConfig.ThemeConfig t = ConfigManager.get().theme;
		if (t == null) {
			t = new NyxConfig.ThemeConfig();
			ConfigManager.get().theme = t;
		}
		t.preset = currentId;
		t.opacity = opacity;
		t.blur = blur;
		t.glass = customGlass;
		t.customColors = new LinkedHashMap<>();
		for (Map.Entry<String, Integer> e : custom.entrySet()) {
			t.customColors.put(e.getKey(), String.format(Locale.ROOT, "%08X", e.getValue()));
		}
	}

	public static void save() {
		writeToConfig();
		ConfigManager.save();
	}
}
