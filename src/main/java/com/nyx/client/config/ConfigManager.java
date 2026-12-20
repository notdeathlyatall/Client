package com.nyx.client.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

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
				if (loaded.menuKey < 0) loaded.menuKey = org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_ALT;
				config = loaded;
			}
		} catch (Exception e) {
			// A broken file must not stop the game. Start fresh and overwrite it on next save.
			config = new NyxConfig();
		}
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
