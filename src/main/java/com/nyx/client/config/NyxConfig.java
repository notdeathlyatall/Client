package com.nyx.client.config;

import java.util.LinkedHashMap;
import java.util.Map;

import org.lwjgl.glfw.GLFW;

/**
 * Saved client state. Written to config/nyx.json.
 */
public class NyxConfig {
	/** GLFW key code that opens and closes the click GUI. Right Alt by default. */
	public int menuKey = GLFW.GLFW_KEY_RIGHT_ALT;

	public Map<String, Boolean> toggles = new LinkedHashMap<>();
	public Map<String, Double> sliders = new LinkedHashMap<>();
	public Map<String, String> modes = new LinkedHashMap<>();
	public Map<String, String> texts = new LinkedHashMap<>();

	public ThemeConfig theme = new ThemeConfig();

	/** HUD element positions in GUI-scaled screen pixels. */
	public Map<String, Integer> hudPos = new LinkedHashMap<>();

	/** Favorite modules (module id -> true). */
	public Map<String, Boolean> favorites = new LinkedHashMap<>();

	/** Per-module keybinds (module id -> GLFW key code). Missing = no keybind. */
	public Map<String, Integer> moduleKeys = new LinkedHashMap<>();

	/** Saved theme state: selected preset, custom HEX colors, opacity, blur. */
	public static class ThemeConfig {
		public String preset = "default";
		public Map<String, String> customColors = new LinkedHashMap<>();
		public int opacity = 100;
		public int blur = 6;
		public boolean glass = false;
	}
}
