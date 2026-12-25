package com.nyx.client.module;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Every module of the client, grouped by section.
 */
public final class Modules {
	public static final String AIM_ASSIST = "aim_assist";
	public static final String AUTO_CLICKER = "auto_clicker";
	public static final String SNAP_TAP = "snap_tap";
	public static final String BLOCK_HIT = "block_hit";
	public static final String TRIGGERBOT = "triggerbot";
	public static final String HIT_FLICK = "hit_flick";
	public static final String AUTO_MACE = "auto_mace";
	public static final String SPEAR_LUNGE = "spear_lunge";
	public static final String PEARL_CATCH = "pearl_catch";
	public static final String FREE_LOOK = "free_look";
	public static final String FREE_CAM = "free_cam";
	public static final String SCAFFOLD = "scaffold";
	public static final String BACK_TRACK = "back_track";
	public static final String HAND_AURA = "hand_aura";
	public static final String CUSTOM_SKY = "custom_sky";

	private static final List<Module> ALL = new ArrayList<>();

	static {
		// COMBAT
		ALL.add(Module.toggle(AIM_ASSIST, "AimAssist", "Moves your aim to a target.", Category.COMBAT)
				.value("strength", "STRENGTH", AimAssist::strengthText)
				.option(Option.mode("mode", "Mode", "AIMBOT: snaps straight onto the target. SMOOTH: eases the view towards the target and slows down as it gets close.", "SMOOTH", "AIMBOT"))
				.option(Option.toggle("require_mouse_down", "Require Mouse Down", "Only works while you hold left mouse button. The first target stays locked until you release it."))
				.option(Option.toggle("strafe_increase", "Strafe Increase", "Speeds up aim while you or the target strafe."))
				.option(Option.toggle("check_block_break", "Check Block Break", "Pauses while you break blocks, unless the held item is in the Break Blocks Whitelist."))
				.option(Option.text("break_blocks_whitelist", "Break Blocks Whitelist", "Items that keep AimAssist on while breaking blocks. Comma separated. Use display names, or swords, shovels, axes, pickaxes, blocks, hand, food, or slot <number>."))
				.option(Option.toggle("aim_vertically", "Aim Vertically", "Also moves your pitch up and down.", true))
				.option(Option.slider("smoothness", "Smoothness", "How fast the view closes the angle to the target. Low = slow and smooth, high = fast.", 1, 100, 1, 40, ""))
				.option(Option.slider("max_angle", "Max Angle", "Max angle from your crosshair that a target can be, in degrees.", 5, 180, 1, 90, " deg"))
				.option(Option.slider("distance", "Distance", "Max distance to a target.", 1.0, 8.0, 0.5, 4.5, "m"))
				.option(Option.toggle("limit_items", "Limit to Items", "Only aims while you hold an item in your hand. Off = aims with an empty hand too."))
				.option(Option.mode("target_area", "Target Area", "Where on the target the view aims. HEAD: eyes. BODY: hitbox middle. FEET: bottom of the hitbox. CLOSEST: closest point of the hitbox.", "HEAD", "BODY", "FEET", "CLOSEST"))
				.option(Option.mode("target_mode", "Target Mode", "How to choose when there are several targets.", "DISTANCE", "YAW", "ARMOR", "THREAT", "HEALTH"))
				.option(Option.toggle("target_players", "Target Players", "Treat players as valid targets.", true))
				.option(Option.toggle("target_mobs", "Target Mobs", "Treat hostile mobs as valid targets.", true))
				.option(Option.toggle("target_animals", "Target Animals", "Treat peaceful animals as valid targets."))
				.option(Option.toggle("ignore_invisible", "Ignore Invisible", "Ignore invisible targets.", true))
				.option(Option.toggle("ignore_naked", "Ignore Naked", "Ignore targets with no armor."))
				.option(Option.toggle("ignore_behind_walls", "Ignore Behind Walls", "Ignore targets you cannot see.", true)));

		// COMBAT
		ALL.add(Module.toggle(AUTO_CLICKER, "AutoClicker", "Automates clicking for you.", Category.COMBAT)
				.setInfo(AutoClicker::infoText)
				.value("cps", "CPS", AutoClicker::infoText)
				.value("left_cps", "LEFT CPS", AutoClicker::leftCpsText)
				.value("right_cps", "RIGHT CPS", AutoClicker::rightCpsText)
				.option(Option.toggle("left_click", "Left Click", "Generates left clicks while you hold the attack button.", true))
				.option(Option.toggle("right_click", "Right Click", "Also generates right clicks while you hold the use button."))
				.option(Option.toggle("hold_to_click", "Hold to Click", "Only clicks while you hold down the mouse button.", true))
				.option(Option.toggle("trigger_mode", "Trigger Mode", "Clicks only when your cursor is hovering over an entity."))
				.option(Option.number("left_cps_min", "Left Min CPS", "Type a number from 1 to 150. Slowest left click rate.", 1, 150, 8))
				.option(Option.number("left_cps_max", "Left Max CPS", "Type a number from 1 to 150. Fastest left click rate.", 1, 150, 12))
				.option(Option.number("right_cps_min", "Right Min CPS", "Type a number from 1 to 150. Slowest right click rate.", 1, 150, 8))
				.option(Option.number("right_cps_max", "Right Max CPS", "Type a number from 1 to 150. Fastest right click rate.", 1, 150, 12))
				.option(Option.mode("randomization", "Randomization", "How random the click rate is. NORMAL: small random timing noise. EXTRA: more noise plus short human-like pauses. EXTRA+: the strongest noise and longer pauses.", "NORMAL", "EXTRA", "EXTRA+"))
				.option(Option.toggle("jitter", "Jitter", "Moves your view a little on every click, like human jitter clicking."))
				.option(Option.toggle("break_blocks", "Break Blocks", "Pauses clicking while you break a block.", true))
				.option(Option.slider("break_blocks_delay", "Break Blocks Delay", "Random delay in ticks before clicking pauses on a block break.", 0, 20, 1, 4, ""))
				.option(Option.text("break_blocks_whitelist", "Break Blocks Whitelist", "Items that keep clicking while breaking blocks. Comma separated. Use display names, or swords, shovels, axes, pickaxes, blocks, hand, food, or slot <number>."))
				.option(Option.toggle("limit_items", "Limit to Items", "Only clicks while you hold the listed items. Empty list = any item in hand."))
				.option(Option.text("limit_items_list", "Limit Items List", "Items AutoClicker clicks with. Comma separated. Use display names, or swords, shovels, axes, pickaxes, blocks, hand, food, or slot <number>.")));


		// COMBAT
		ALL.add(Module.toggle(BLOCK_HIT, "BlockHit", "Blocks automatically with a sword. Works with manual clicks and AutoClicker.", Category.COMBAT)
				.value("chance", "CHANCE", BlockHit::chanceText)
				.option(Option.mode("mode", "Mode", "MANUAL: each attack has a chance to block hit. PREDICT: blocks before a nearby target's swing lands. AUTO: legacy mode, blocks on every attack.", "MANUAL", "PREDICT", "AUTO"))
				.option(Option.slider("chance", "Chance", "MANUAL: chance that an attack triggers a block hit.", 0, 100, 5, 100, "%"))
				.option(Option.slider("distance", "Distance", "Maximum distance to the target.", 1.0, 8.0, 0.5, 4.5, "m"))
				.option(Option.slider("max_hurt_time", "Max Hurt Time", "PREDICT: how early to block before the next hit, in ticks. Your ping is added.", 0, 20, 1, 10, "t"))
				.option(Option.slider("max_hold_time", "Max Hold Time", "Maximum duration of each block, in ticks.", 1, 20, 1, 5, "t"))
				.option(Option.toggle("require_attack_down", "Require Attack Down", "Only activates while the attack key is held."))
				.option(Option.toggle("recently_damaged", "Recently Damaged", "Only blocks shortly after you have taken damage."))
				.option(Option.toggle("lag", "Lag", "AUTO: keeps the block up longer after blocking, to maximize server side block time."))
				.option(Option.slider("delay", "Delay", "AUTO: how long the extra block hold lasts after blocking.", 0, 1000, 50, 250, "ms"))
				.option(Option.slider("angle", "Angle", "PREDICT: maximum angle to the target, in degrees.", 5, 180, 5, 90, " deg"))
				.option(Option.toggle("require_mouse_down", "Require Mouse Down", "Only activates while right click is held."))
				.option(Option.toggle("ignore_manual_block", "Ignore Manual Block", "Prevents your own right click from blocking, so you can hold right click to activate BlockHit.")));

		// COMBAT
		ALL.add(Module.toggle(TRIGGERBOT, "Triggerbot", "Attacks for you when your crosshair is over a valid target.", Category.COMBAT)
				.option(Option.toggle("target_players", "Target Players", "Treat players as valid targets.", true).group("TARGET SETTINGS"))
				.option(Option.toggle("target_mobs", "Target Mobs", "Treat hostile mobs as valid targets.", true).group("TARGET SETTINGS"))
				.option(Option.toggle("target_animals", "Target Animals", "Treat peaceful animals as valid targets.").group("TARGET SETTINGS"))
				.option(Option.toggle("ignore_invisible", "Ignore Invisible", "Ignore invisible targets.", true).group("TARGET SETTINGS"))
				.option(Option.toggle("ignore_naked", "Ignore Naked", "Ignore targets with no armor.").group("TARGET SETTINGS"))
				.option(Option.toggle("ignore_behind_walls", "Ignore Behind Walls", "Ignore targets you cannot see.", true).group("TARGET SETTINGS"))
				.option(Option.mode("randomization", "Randomization", "NORMAL: uses the timing settings below. EXTRA+: adds a random wait of 0 to 2 ticks before each attack.", "NORMAL", "EXTRA+"))
				.option(Option.slider("extra_delay", "Extra Delay", "Extra delay after the attack cooldown, in ticks. Negative values attack before the cooldown is complete. A valid mace smash skips the cooldown and this delay.", -10, 10, 1, 0, "t"))
				.option(Option.slider("mouse_over_delay", "Mouse Over Delay", "How long your crosshair must stay over a valid target before attacking, in ticks.", 0, 20, 1, 0, "t"))
				.option(Option.toggle("require_mouse_down", "Require Mouse Down", "Only works while you hold the attack button."))
				.option(Option.toggle("ignore_activation_click", "Ignore Activation Click", "Ignores the click that turned Triggerbot on. Turn Triggerbot on while you hold attack to ignore that click.", true))
				.option(Option.toggle("air_crits", "Air Crits", "Does not attack in the air unless the hit will be a crit (you are falling)."))
				.option(Option.toggle("shield_check", "Shield Check", "Does not attack players who are blocking with a shield.", true))
				.option(Option.toggle("select_first_hit", "Select First Hit", "Waits for the opponent to hit you before you attack them."))
				.option(Option.slider("target_miss_chance", "Target Miss Chance", "Chance to attack when the attack is ready even with no valid target, on purpose, so the attack misses.", 0, 100, 5, 0, "%"))
				.option(Option.slider("early_hit_chance", "Early Hit Chance", "Chance to attack earlier than the cooldown is ready.", 0, 100, 5, 0, "%"))
				.option(Option.toggle("limit_items", "Limit to Items", "Only attacks while you hold a listed item. Empty list = any item in hand."))
				.option(Option.text("limit_items_list", "Limit Items List", "Items Triggerbot attacks with. Comma separated. Use display names, or swords, shovels, axes, pickaxes, blocks, hand, food, or slot <number>.")));

		// COMBAT
		ALL.add(Module.toggle(HIT_FLICK, "HitFlick", "Flicks off and back onto a target during an attack to alter the knockback angle.", Category.COMBAT)
				.value("degrees", "DEGREES", HitFlick::degreesText)
				.option(Option.toggle("target_players", "Target Players", "Treat players as valid targets.", true).group("TARGET SETTINGS"))
				.option(Option.toggle("target_mobs", "Target Mobs", "Treat hostile mobs as valid targets.", true).group("TARGET SETTINGS"))
				.option(Option.toggle("target_animals", "Target Animals", "Treat peaceful animals as valid targets.").group("TARGET SETTINGS"))
				.option(Option.toggle("ignore_invisible", "Ignore Invisible", "Ignore invisible targets.", true).group("TARGET SETTINGS"))
				.option(Option.toggle("ignore_naked", "Ignore Naked", "Ignore targets with no armor.").group("TARGET SETTINGS"))
				.option(Option.toggle("ignore_behind_walls", "Ignore Behind Walls", "Ignore targets you cannot see.", true).group("TARGET SETTINGS"))
				.option(Option.slider("angle", "Angle", "Flick direction in degrees. 0 = no offset, 90 = right, 180 = toward the target, 270 = left.", 0, 360, 5, 90, " deg"))
				.option(Option.slider("flick_ticks", "Flick Ticks", "How many client ticks the camera stays at the flick angle. While it stays, the game itself keeps sending the flicked look in its normal movement packets, after the attack packet.", 1, 20, 1, 2, " t"))
				.option(Option.slider("chance", "Chance", "Chance that HitFlick starts on a valid attack.", 0, 100, 5, 100, "%"))
				.option(Option.slider("flick_delay", "Flick Delay", "Minimum delay between HitFlick attempts.", 0, 1000, 50, 100, "ms"))
				.option(Option.toggle("randomize_offset", "Randomize Offset", "Randomizes the Angle for each flick."))
				.option(Option.slider("randomize_offset_range", "Randomize Offset", "Max angle range around Angle. 10 = Angle plus or minus 5 degrees.", 0, 180, 5, 10, " deg").showWhen("randomize_offset", "ON"))
				.option(Option.toggle("strafe_invert", "Strafe Invert", "Flips the flick side when you strafe toward that side."))
				.option(Option.toggle("select_hits", "Select Hits", "Only starts a flick when the target is vulnerable."))
				.option(Option.toggle("blink", "Blink", "Holds outgoing packets during the flick and sends them when the attack is sent."))
				.option(Option.toggle("limit_items", "Limit to Items", "Only flicks while you hold a listed item. Empty list = any item in hand."))
				.option(Option.text("limit_items_list", "Limit Items List", "Items HitFlick works with. Comma separated. Use display names, or swords, shovels, axes, pickaxes, blocks, hand, food, or slot <number>.")));

		// UTILITY
		ALL.add(Module.toggle(AUTO_MACE, "AutoMace", "Selects and swaps to an appropriate mace when attacking, aims and attacks during a smash, and counters shields.", Category.UTILITY)
				.value("hit", "HIT", AutoMace::hitText)
				.option(Option.toggle("target_players", "Target Players", "Treat players as valid targets.", true).group("TARGET SETTINGS"))
				.option(Option.toggle("target_mobs", "Target Mobs", "Treat hostile mobs as valid targets.", true).group("TARGET SETTINGS"))
				.option(Option.toggle("target_animals", "Target Animals", "Treat peaceful animals as valid targets.").group("TARGET SETTINGS"))
				.option(Option.toggle("ignore_invisible", "Ignore Invisible", "Ignore invisible targets.", true).group("TARGET SETTINGS"))
				.option(Option.toggle("ignore_naked", "Ignore Naked", "Ignore targets with no armor.").group("TARGET SETTINGS"))
				.option(Option.toggle("ignore_behind_walls", "Ignore Behind Walls", "Ignore targets you cannot see.", true).group("TARGET SETTINGS"))
				.option(Option.toggle("aim", "Aim", "Aims at the nearest valid target while you are falling for a smash attack."))
				.option(Option.toggle("silent_aim", "Silent Aim", "Turns your view only for the attack and puts it back after. Your camera does not stay on the target.").showWhen("aim", "ON"))
				.option(Option.slider("aim_speed", "Aim Speed", "How fast the view closes the angle to the target each frame. Low = smooth, high = strong lock.", 1, 100, 1, 35, "%").showWhen("aim", "ON"))
				.option(Option.slider("aim_range", "Aim Range", "Max horizontal distance at which AutoMace looks for a target.", 1.0, 6.0, 0.5, 4.5, "m"))
				.option(Option.toggle("attack", "Attack", "Attacks a valid mace target automatically while you are falling.", true))
				.option(Option.toggle("catch", "Catch", "Only hits when the hit can land: the crosshair must be on the target, like Triggerbot. With Catch on, the mace is only selected when the hit can land. The mace is selected earlier when the target holds up a shield, so the counter is ready."))
				.option(Option.slider("max_clicks", "Max Clicks", "Most attacks in one fall, from 1 to 10. Each click waits for the full attack cooldown, so it never spams.", 1, 10, 1, 3, ""))
				.option(Option.slider("extra_delay", "Extra Delay", "Extra delay after the attack cooldown, in ticks. Negative values attack early.", -10, 10, 1, 0, "t"))
				.option(Option.toggle("auto_unequip_elytra", "Auto Unequip Elytra", "Swaps your Elytra for a chestplate when diving at a target, so the fall counts as a mace smash."))
				.option(Option.toggle("re_equip_elytra", "Re-equip Elytra", "Puts the Elytra back on after the smash.", true).showWhen("auto_unequip_elytra", "ON"))
				.option(Option.toggle("smash_only", "Smash Only", "Only swaps to a mace when the fall will count as a smash attack."))
				.option(Option.slider("min_fall_distance", "Minimum Fall Distance", "Minimum distance you must fall before AutoMace activates.", 0.0, 10.0, 0.5, 1.5, "m"))
				.option(Option.mode("mace_selection", "Mace Selection", "MANUAL: uses the Mace Type below. AUTO: picks the best mace for your fall distance and the target's armor.", "MANUAL", "AUTO"))
				.option(Option.mode("mace_type", "Mace Type", "Mace to use when Mace Selection is MANUAL: a Density mace, a Breach mace, or a normal mace with no Breach or Density.", "DENSITY", "BREACH", "NORMAL").showWhen("mace_selection", "MANUAL"))
				.option(Option.toggle("counter_shields", "Counter Shields", "Counters players who block with a shield."))
				.option(Option.toggle("stun_slam", "Stun Slam", "Hits with an axe to break the shield, then follows with a mace hit.", true).showWhen("counter_shields", "ON"))
				.option(Option.slider("stun_slam_chance", "Stun Slam Chance", "Chance that the stun slam sequence starts on a shielded target.", 0, 100, 5, 50, "%").showWhen("counter_shields", "ON"))
				.option(Option.slider("stun_slam_delay", "Stun Slam Delay", "Delay in ticks between the axe hit and the mace hit.", 0, 20, 1, 3, "t").showWhen("counter_shields", "ON"))
				.option(Option.toggle("shield_drain", "Shield Drain", "Repeatedly hits the shield with the mace while you fall to wear it down.").showWhen("counter_shields", "ON"))
				.option(Option.slider("shield_drain_cps", "Shield Drain CPS", "How many times per second the shield is hit.", 1, 20, 1, 5, "").showWhen("counter_shields", "ON"))
				.option(Option.toggle("notifications", "Notifications", "Shows a notification when a smash or stun slam fails.", true))
				.option(Option.toggle("limit_items", "Limit to Items", "Only works while you hold a listed item. Empty list = any item in hand."))
				.option(Option.text("limit_items_list", "Limit Items List", "Items AutoMace works with. Comma separated. Use display names, or swords, shovels, axes, pickaxes, blocks, hand, food, or slot <number>.")));

		// UTILITY
		ALL.add(Module.toggle(SPEAR_LUNGE, "SpearLunge", "Swaps to a spear with the Lunge enchantment and jabs with it when the module bind is pressed and your attack cooldown is charged. SpearLunge is available on Minecraft 1.21.11 and later.", Category.UTILITY)
				.option(Option.toggle("return_to_slot", "Return to Last Slot", "Swaps back to the slot you were holding before the lunge.", true))
				.option(Option.slider("return_delay", "Return Delay", "Delay before swapping back, in ticks.", 0, 40, 1, 10, " t").showWhen("return_to_slot", "ON"))
				.value("lunge", "LUNGE", SpearLunge::lungeText));

		// UTILITY
		ALL.add(Module.toggle(PEARL_CATCH, "PearlCatch", "Throws a wind charge and an ender pearl so the pearl catches the wind charge in the air, redirecting its flight. Press the module bind to start. Needs an ender pearl and a wind charge in your hotbar. Nothing is thrown if a catch is unlikely. After the sequence, PearlCatch restores your original hotbar slot and stays on, like SpearLunge.", Category.UTILITY)
				.value("state", "STATE", PearlCatch::stateText)
				.option(Option.mode("aim_mode", "Aim Mode", "UPWARD: throws the wind charge straight up, then throws the pearl up to catch it. CURRENT: throws the wind charge in the direction you are looking, then aims the pearl at it.", "UPWARD", "CURRENT"))
				.option(Option.slider("aim_speed", "Aim Speed", "How quickly PearlCatch aims the pearl throw. Low = slow, high = fast.", 1, 100, 1, 35, "%"))
				.option(Option.toggle("silent_aim", "Silent Aim", "Uses the Silent Aim system. Turns your view only for the throw and puts it back after."))
				.option(Option.slider("charge_delay", "Charge Delay", "How many ticks PearlCatch waits after throwing the wind charge before throwing the pearl.", 0, 20, 1, 6, "t"))
				.option(Option.toggle("notifications", "Notifications", "Shows a notification when a catch fails.", true)));

		// UTILITY
		ALL.add(Module.toggle(FREE_LOOK, "Free Look", "Lets you look around with the mouse while your body keeps the look it had when you turned Free Look on. Movement still follows the body.", Category.UTILITY)
				.value("active", "ACTIVE", FreeLook::activeText));

		// UTILITY
		ALL.add(Module.toggle(FREE_CAM, "Free Cam", "Detaches the camera from your body. The movement keys, Space and Shift move the camera and the mouse turns it. Your body stays still.", Category.UTILITY)
				.value("distance", "DISTANCE", FreeCam::distanceText)
				.option(Option.slider("speed", "Speed", "Camera move speed in blocks per second.", 1, 40, 1, 12, "m/s")));

		// MOVEMENT
		ALL.add(Module.toggle(SNAP_TAP, "Snap Tap", "While two opposite keys are held, only the key pressed last moves you.", Category.MOVEMENT)
				.value("active", "ACTIVE", SnapTap::activeText)
				.option(Option.toggle("left_right", "Left Right (A / D)", "Snap tap for the A and D keys.", true))
				.option(Option.toggle("forward_back", "Forward Back (W / S)", "Snap tap for the W and S keys.")));

		// UTILITY
		ALL.add(Module.toggle(SCAFFOLD, "Scaffold", "Sneaks for you near block edges in all directions. The GodBridge and TellyBridge modes place blocks for you instead.", Category.UTILITY)
				.setInfo(Scaffold::infoText)
				.value("blocks", "BLOCKS", Scaffold::blockCountText)
				.value("mode", "MODE", Scaffold::modeText)
				.option(Option.mode("mode", "Mode", "LEGIT: sneaks near block edges and never places blocks. GODBRIDGE: places blocks under your next step while you walk. TELLYBRIDGE: jumps for you while you move and places blocks under you in the air.", "LEGIT", "GODBRIDGE", "TELLYBRIDGE"))
				.option(Option.slider("edge_distance_min", "Edge Distance Min", "Smallest distance to the edge before Scaffold sneaks. Smaller = you can go further out. A new random value is used after each sneak.", 0.01, 1.3, 0.01, 0.4, ""))
				.option(Option.slider("edge_distance_max", "Edge Distance Max", "Largest distance to the edge before Scaffold sneaks. Smaller = you can go further out. A new random value is used after each sneak.", 0.01, 1.3, 0.01, 0.6, ""))
				.option(Option.toggle("conditional", "Conditional", "Scaffold only sneaks when the conditions below are true. Turn it off to sneak at every edge.", true))
				.option(Option.multi("conditions", "Conditions", "All selected conditions must be true: walking that way, holding blocks, standing on the ground, or holding the sneak key. With Sneak, Scaffold only works while you hold sneak, and then stops sneaking for you away from the edge.", "OnGround", "Left", "Right", "Forwards", "Backwards", "HoldingBlocks", "OnGround", "Sneak").group("CONDITIONAL").showWhen("conditional", "ON"))
				.option(Option.slider("pitch_min", "Pitch Min", "Only sneaks while you look within the Pitch range. Straight down = 90, straight up = -90.", -90, 90, 1, -90, " deg").group("CONDITIONAL").showWhen("conditional", "ON"))
				.option(Option.slider("pitch_max", "Pitch Max", "Only sneaks while you look within the Pitch range. Straight down = 90, straight up = -90.", -90, 90, 1, 90, " deg").group("CONDITIONAL").showWhen("conditional", "ON"))
				.option(Option.toggle("block_count", "Block Count", "Show the placeable block count HUD at the center of the screen.", true)));

		// NETWORK
		ALL.add(Module.toggle(BACK_TRACK, "BackTrack", "Delays the position updates of a player you attack while they move away, so your client sees the older server-side position. The updates are applied after the Latency. Press nothing: BackTrack arms itself when you attack.", Category.NETWORK)
				.option(Option.slider("latency", "Latency", "How long the position updates are delayed, in milliseconds.", 0, 1000, 50, 100, "ms"))
				.option(Option.slider("target_distance", "Target Distance", "Maximum distance to the target for the hold to start.", 1.0, 20.0, 0.5, 8.0, "m"))
				.option(Option.slider("cooldown", "Cooldown", "Seconds to wait before BackTrack can hold again after the last hold ended.", 0, 30, 1, 5, "s"))
				.option(Option.toggle("render_server_pos", "Render Server Pos", "Draws a box at the delayed server-side position while updates are held.", true))
				.option(Option.text("color", "Color", "Box color as hex. #RRGGBB or #AARRGGBB.", "#55FFFF")));

		// VISUALS
		ALL.add(Module.toggle(HAND_AURA, "Hand Aura", "Glowing particles around your first person hands. They follow the hands through swings and use animations. The particles are drawn in the hand's own matrix space.", Category.VISUALS)
				.option(Option.mode("style", "Style", "DEFAULT: soft orbit. FLAME: fast rising warm sparks. ELECTRIC: jittering blue white. MAGIC: slow purple spiral. PULSE: breathing light. NEBULA: slow drifting mixed hues.", "DEFAULT", "FLAME", "ELECTRIC", "MAGIC", "PULSE", "NEBULA"))
				.option(Option.mode("hands", "Hands", "Which hands get the aura.", "BOTH", "LEFT", "RIGHT"))
				.option(Option.slider("count", "Count", "How many particles orbit each hand.", 1, 64, 1, 24, ""))
				.option(Option.slider("spread", "Spread", "How far the particles float from the hand.", 0.05, 1.0, 0.05, 0.5, ""))
				.option(Option.slider("size", "Size", "Particle size.", 0.01, 1.0, 0.01, 0.2, ""))
				.option(Option.slider("speed", "Speed", "How fast the particles move.", 1, 100, 1, 35, "%"))
				.option(Option.slider("opacity", "Opacity", "Particle brightness. 0 = invisible.", 0, 100, 5, 80, "%"))
				.option(Option.toggle("rainbow", "Rainbow", "Cycles the hue over time instead of using the Color below.", true))
				.option(Option.text("color", "Color", "Particle color as hex, used when Rainbow is off. #RRGGBB or #AARRGGBB.", "#7F5FFF")));

		// VISUALS
		ALL.add(Module.toggle(CUSTOM_SKY, "Custom Sky", "Recolors the sky dome and the horizon, hides the sun or the moon, and draws a texture from config/nyx/sky/ over the sky. The overlay is sky aligned: it turns with the sky like the vanilla sun.", Category.VISUALS)
				.option(Option.mode("sky_mode", "Sky Mode", "OFF: vanilla sky. COLOR: one color. GRADIENT: Sky Color towards Horizon Color. SUNSET: warm colors that follow the day. NIGHT: dark night sky. NEBULA and GALAXY: slow hue cycles.", "OFF", "COLOR", "GRADIENT", "SUNSET", "NIGHT", "NEBULA", "GALAXY"))
				.option(Option.text("sky_color", "Sky Color", "Sky color as hex. #RRGGBB or #AARRGGBB.", "#3C6EF0"))
				.option(Option.text("sky_color_2", "Horizon Color", "Horizon color for the GRADIENT mode, as hex.", "#BFD8FF"))
				.option(Option.toggle("hide_sun", "Hide Sun", "The vanilla sun does not draw."))
				.option(Option.toggle("hide_moon", "Hide Moon", "The vanilla moon does not draw."))
				.option(Option.toggle("overlay", "Sky Overlay", "Draws a texture from config/nyx/sky/ over the sky."))
				.option(Option.text("overlay_texture", "Overlay Texture", "File name in config/nyx/sky/, for example sky.png. Empty = the first PNG in the folder.").showWhen("overlay", "ON"))
				.option(Option.slider("overlay_opacity", "Overlay Opacity", "How visible the overlay is.", 0, 100, 5, 100, "%").showWhen("overlay", "ON"))
				.option(Option.slider("overlay_scale", "Overlay Size", "How large the overlay is, in blocks.", 1, 100, 1, 10, "").showWhen("overlay", "ON"))
				.option(Option.slider("overlay_spin", "Overlay Spin", "Degrees per minute that the overlay turns with the sky. 0 = fixed.", 0, 360, 10, 30, "").showWhen("overlay", "ON")));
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
