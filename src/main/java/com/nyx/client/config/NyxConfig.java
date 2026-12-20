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
}
