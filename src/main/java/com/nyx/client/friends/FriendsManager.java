package com.nyx.client.friends;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.nyx.client.config.ConfigManager;
import com.nyx.client.config.NyxConfig;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;

/**
 * Friends list. Names are stored in config/nyx.json (text key "friends.list").
 * Friends are ignored as BlockHit / Predict targets.
 */
public final class FriendsManager {
	private FriendsManager() {
	}

	public static List<String> list() {
		List<String> out = new ArrayList<>();
		String raw = ConfigManager.get().texts.get("friends.list");
		if (raw == null || raw.isBlank()) return out;
		for (String s : raw.split(",")) {
			String t = s.trim();
			if (!t.isEmpty()) out.add(t);
		}
		return out;
	}

	private static void store(List<String> names) {
		NyxConfig cfg = ConfigManager.get();
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < names.size(); i++) {
			if (i > 0) sb.append(',');
			sb.append(names.get(i));
		}
		cfg.texts.put("friends.list", sb.toString());
		ConfigManager.save();
	}

	public static boolean add(String name) {
		if (name == null) return false;
		String n = name.trim();
		if (n.isEmpty() || n.length() > 16) return false;
		List<String> l = list();
		for (String s : l) if (s.equalsIgnoreCase(n)) return false;
		l.add(n);
		store(l);
		return true;
	}

	public static void remove(String name) {
		List<String> l = list();
		l.removeIf(s -> s.equalsIgnoreCase(name));
		store(l);
	}

	public static boolean isFriend(String name) {
		if (name == null) return false;
		for (String s : list()) if (s.equalsIgnoreCase(name)) return true;
		return false;
	}

	public static boolean isFriend(MinecraftClient client, PlayerEntity player) {
		if (player == null) return false;
		String profile = player.getGameProfile() == null ? null : player.getGameProfile().name();
		String display = player.getName().getString();
		return isFriend(profile) || isFriend(display);
	}

	public static String displayList() {
		List<String> l = list();
		if (l.isEmpty()) return "NO FRIENDS YET";
		return String.join(", ", l).toUpperCase(Locale.ROOT);
	}
}
