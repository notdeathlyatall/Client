package com.nyx.client.module;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Every module of the client, grouped by section.
 */
public final class Modules {
	public static final String AIM_ASSIST = "aim_assist";

	private static final List<Module> ALL = new ArrayList<>();

	static {
		// COMBAT
		ALL.add(Module.toggle(AIM_ASSIST, "AimAssist", "Moves your aim to a target.", Category.COMBAT)
				.option(Option.mode("mode", "Mode", "Aiming behavior. SIMPLE: light smooth aim. ADAPTIVE: tracks with adaptive speed.", "SIMPLE", "ADAPTIVE"))
				.option(Option.toggle("require_mouse_down", "Require Mouse Down", "Only works while you hold left mouse button. The first target stays locked until you release it."))
				.option(Option.toggle("strafe_increase", "Strafe Increase", "Speeds up aim while you or the target strafe."))
				.option(Option.toggle("check_block_break", "Check Block Break", "Pauses while you break blocks, unless the held item is in the Break Blocks Whitelist."))
				.option(Option.text("break_blocks_whitelist", "Break Blocks Whitelist", "Items that keep AimAssist on while breaking blocks. Comma separated. Use display names, or swords, shovels, axes, pickaxes, blocks, hand, food, or slot <number>."))
				.option(Option.toggle("aim_vertically", "Aim Vertically", "Also moves your pitch up and down.", true))
				.option(Option.slider("vertical_speed", "Vertical Speed", "Speed of vertical aim adjustment.", 0.1, 10.0, 0.1, 3.0, ""))
				.option(Option.slider("horizontal_speed", "Horizontal Speed", "Speed of horizontal aim adjustment.", 0.1, 10.0, 0.1, 3.0, ""))
				.option(Option.slider("max_angle", "Max Angle", "Max angle from your crosshair that a target can be, in degrees.", 5, 180, 1, 90, " deg"))
				.option(Option.slider("distance", "Distance", "Max distance to a target.", 1.0, 8.0, 0.5, 4.5, "m"))
				.option(Option.text("limit_items", "Limit to Items", "Only works while the held item is in this list. Comma separated. Use display names, or swords, shovels, axes, pickaxes, blocks, hand, food, or slot <number>."))
				.option(Option.mode("target_area", "Target Area", "Aim point on the target hitbox. CENTER: hitbox center. CLOSEST: closest point on the hitbox.", "CENTER", "CLOSEST"))
				.option(Option.mode("target_mode", "Target Mode", "How to choose when there are several targets.", "DISTANCE", "YAW", "ARMOR", "THREAT", "HEALTH"))
				.option(Option.toggle("target_players", "Target Players", "Treat players as valid targets.", true))
				.option(Option.toggle("target_mobs", "Target Mobs", "Treat hostile mobs as valid targets.", true))
				.option(Option.toggle("target_animals", "Target Animals", "Treat peaceful animals as valid targets."))
				.option(Option.toggle("ignore_invisible", "Ignore Invisible", "Ignore invisible targets.", true))
				.option(Option.toggle("ignore_naked", "Ignore Naked", "Ignore targets with no armor."))
				.option(Option.toggle("ignore_behind_walls", "Ignore Behind Walls", "Ignore targets you cannot see.", true)));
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
