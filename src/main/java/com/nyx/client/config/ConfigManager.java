package com.nyx.client.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import com.nyx.client.theme.ThemeManager;

import net.fabricmc.loader.api.FabricLoader;

/**
 * Loads and saves the client config file.
 */
public final class ConfigManager {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static NyxConfig config = new NyxConfig();

	private ConfigManager() {
	}

	public static NyxConfig get() {
		return config;
	}

	private static Path configPath() {
		return FabricLoader.getInstance().getConfigDir().resolve("nyx.json");
	}

	public static void load() {
		Path path = configPath();
		if (!Files.exists(path)) {
			config = new NyxConfig();
			ThemeManager.load();
			return;
		}

		try {
			String json = Files.readString(path, StandardCharsets.UTF_8);
			NyxConfig loaded = GSON.fromJson(json, NyxConfig.class);
			if (loaded == null) {
				config = new NyxConfig();
			} else {
				if (loaded.toggles == null) loaded.toggles = new java.util.LinkedHashMap<>();
				if (loaded.sliders == null) loaded.sliders = new java.util.LinkedHashMap<>();
				if (loaded.modes == null) loaded.modes = new java.util.LinkedHashMap<>();
				if (loaded.texts == null) loaded.texts = new java.util.LinkedHashMap<>();
				if (loaded.hudPos == null) loaded.hudPos = new java.util.LinkedHashMap<>();
				if (loaded.menuKey < 0) loaded.menuKey = org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_ALT;
				if (loaded.theme == null) loaded.theme = new NyxConfig.ThemeConfig();
				if (loaded.theme.customColors == null) loaded.theme.customColors = new java.util.LinkedHashMap<>();
				if (loaded.theme.preset == null) loaded.theme.preset = "default";
				loaded.theme.opacity = Math.max(0, Math.min(100, loaded.theme.opacity));
				loaded.theme.blur = Math.max(0, Math.min(10, loaded.theme.blur));
				config = loaded;
			}
		} catch (Exception e) {
			// A broken file must not stop the game. Start fresh and overwrite it on next save.
			config = new NyxConfig();
		}
		ThemeManager.load();
	}

	public static void save() {
		Path path = configPath();
		try {
			Files.createDirectories(path.getParent());
			Files.writeString(path, GSON.toJson(config), StandardCharsets.UTF_8);
		} catch (IOException e) {
			System.err.println("[nyx] Could not save config: " + e.getMessage());
		}
	}
}
