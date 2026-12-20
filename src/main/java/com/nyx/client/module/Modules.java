package com.nyx.client.module;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Every module of the client, grouped by section.
 */
public final class Modules {
	public static final String FULLBRIGHT = "fullbright";
	public static final String HUD_STYLE = "hud_style";

	private static final List<Module> ALL = new ArrayList<>();

	static {
		// COMBAT
		ALL.add(Module.toggle("kill_aura", "Kill Aura", "Hits nearby entities.", Category.COMBAT));
		ALL.add(Module.slider("reach", "Reach", "Sets your hit range.", Category.COMBAT, 3.0, 6.0, 0.1, 4.2, "m"));
		ALL.add(Module.toggle("criticals", "Criticals", "Turns hits into critical hits.", Category.COMBAT));
		ALL.add(Module.slider("auto_clicker", "Auto Clicker", "Clicks for you.", Category.COMBAT, 1, 20, 1, 9, " cps"));

		// MOVEMENT
		ALL.add(Module.toggle("sprint", "Sprint", "Always sprint.", Category.MOVEMENT));
		ALL.add(Module.toggle("flight", "Flight", "Lets you fly in survival.", Category.MOVEMENT));
		ALL.add(Module.slider("speed", "Speed", "Boosts your walk speed.", Category.MOVEMENT, 1.0, 10.0, 0.5, 3.0, "x"));
		ALL.add(Module.toggle("no_fall", "No Fall", "Cancels fall damage.", Category.MOVEMENT));

		// PLAYER
		ALL.add(Module.toggle("auto_tool", "Auto Tool", "Swaps to the best tool.", Category.PLAYER));
		ALL.add(Module.toggle("fast_place", "Fast Place", "Removes the place delay.", Category.PLAYER));
		ALL.add(Module.toggle("inventory_walk", "Inventory Walk", "Walk with the inventory open.", Category.PLAYER));

		// RENDER
		ALL.add(Module.toggle(FULLBRIGHT, "Fullbright", "Lights up dark areas.", Category.RENDER));
		ALL.add(Module.toggle("esp", "ESP", "Outlines entities.", Category.RENDER));
		ALL.add(Module.toggle("tracers", "Tracers", "Draws lines to entities.", Category.RENDER));
		ALL.add(Module.mode(HUD_STYLE, "HUD Style", "Shows active modules on screen.", Category.RENDER, "MINIMAL", "FULL", "OFF"));

		// MISC
		ALL.add(Module.toggle("anti_afk", "Anti AFK", "Keeps you from timing out.", Category.MISC));
		ALL.add(Module.toggle("spammer", "Spammer", "Repeats a chat message.", Category.MISC));
		ALL.add(Module.toggle("fake_player", "Fake Player", "Spawns a dummy player.", Category.MISC));
	}

	private Modules() {
	}

	public static List<Module> all() {
		return Collections.unmodifiableList(ALL);
	}

	public static List<Module> byCategory(Category category) {
		List<Module> list = new ArrayList<>();
		for (Module m : ALL) {
			if (m.getCategory() == category) list.add(m);
		}
		return list;
	}

	public static Module get(String id) {
		for (Module m : ALL) {
			if (m.getId().equals(id)) return m;
		}
		return null;
	}

	public static List<Module> enabledModules() {
		List<Module> list = new ArrayList<>();
		for (Module m : ALL) {
			if (m.getType() == ModuleType.TOGGLE && m.isEnabled()) list.add(m);
		}
		return list;
	}
}
