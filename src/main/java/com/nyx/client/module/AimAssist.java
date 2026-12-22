package com.nyx.client.module;

import java.util.List;
import java.util.Locale;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.SlimeEntity;
import net.minecraft.entity.passive.AnimalEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * AimAssist: smoothly moves the player's aim onto a valid target.
 * Runs once per rendered frame (frame mixin), so the motion is smooth at any FPS.
 * The ease is exponential and uses the real frame time, so the speed is the same
 * at 30, 60 or 240 FPS and the view never overshoots the target.
 * Runs on the client only. It does not send any packets by itself.
 */
public final class AimAssist {
	/** Ease rate in "close the whole angle per second" units at Smoothness 1 and 100. */
	private static final double MIN_EASE_RATE = 1.2;
	private static final double MAX_EASE_RATE = 17.2;
	/** Frame time used for the first frame after a pause, and its allowed range. */
	private static final double NOMINAL_FRAME_TIME = 1.0 / 144.0;
	private static final double MIN_FRAME_TIME = 0.001;
	private static final double MAX_FRAME_TIME = 0.05;
	/** Small drop below the target eyes, in blocks. */
	private static final double AIM_POINT_DROP = 0.05;

	/** Target kept while the mouse button is held (Require Mouse Down). */
	private static Entity lockedTarget;
	private static long lastFrameNanos;

	private AimAssist() {
	}

	/** Called once per rendered frame by the frame mixin, before the tick. */
	public static void onFrame(MinecraftClient client) {
		Module module = Modules.get(Modules.AIM_ASSIST);
		if (module == null || !module.isEnabled()) {
			reset();
			return;
		}

		ClientPlayerEntity player = client.player;
		ClientWorld world = client.world;
		if (player == null || world == null || client.interactionManager == null
				|| client.currentScreen != null || client.getOverlay() != null
				|| !client.isWindowFocused()
				|| !player.isAlive() || player.isSpectator()) {
			reset();
			return;
		}

		if (bool(module, "require_mouse_down") && !client.options.attackKey.isPressed()) {
			lockedTarget = null;
			lastFrameNanos = 0;
			return;
		}

		if (bool(module, "limit_items") && player.getMainHandStack().isEmpty()) {
			lockedTarget = null;
			lastFrameNanos = 0;
			return;
		}

		if (client.interactionManager.isBreakingBlock() && bool(module, "check_block_break")) {
			String whitelist = text(module, "break_blocks_whitelist");
			if (whitelist.isBlank() || !matchesList(player, whitelist)) {
				lastFrameNanos = 0;
				return;
			}
		}

		double maxDist = num(module, "distance");
		double maxAngle = num(module, "max_angle");

		Entity target = null;
		if (lockedTarget != null && isTargetValid(player, lockedTarget, module, maxDist, maxAngle, true)) {
			target = lockedTarget;
		} else {
			target = findTarget(player, world, module, maxDist, maxAngle);
		}
		lockedTarget = bool(module, "require_mouse_down") ? target : null;
		if (target == null) {
			lastFrameNanos = 0;
			return;
		}

		rotate(player, target, module);
	}

	/** Array list value: aim strength, the value of the Smoothness setting. */
	public static String strengthText() {
		Module module = Modules.get(Modules.AIM_ASSIST);
		if (module == null) return "";
		return String.valueOf(Math.round(num(module, "smoothness")));
	}

	/** Forgets the frame timer; the next frame eases with the nominal frame time. */
	private static void reset() {
		lockedTarget = null;
		lastFrameNanos = 0;
	}

	/* ---------- target selection ---------- */

	private static Entity findTarget(ClientPlayerEntity player, ClientWorld world, Module module,
			double maxDist, double maxAngle) {
		Box search = player.getBoundingBox().expand(maxDist);
		List<Entity> candidates = world.getOtherEntities(player, search, e -> true);

		Entity best = null;
		double bestScore = Double.MAX_VALUE;
		for (Entity e : candidates) {
			if (!isTargetValid(player, e, module, maxDist, maxAngle, false)) continue;
			double score = score(player, (LivingEntity) e, module);
			if (score < bestScore) {
				bestScore = score;
				best = e;
			}
		}
		return best;
	}

	private static boolean isTargetValid(ClientPlayerEntity player, Entity e, Module module,
			double maxDist, double maxAngle, boolean ignoreAngle) {
		if (e == null || e == player || e.isRemoved() || !e.isAlive()) return false;
		if (!(e instanceof LivingEntity living)) return false;

		if (e instanceof PlayerEntity targetPlayer) {
			if (!bool(module, "target_players")) return false;
			if (targetPlayer.isSpectator() || targetPlayer.isCreative()) return false;
		} else if (e instanceof HostileEntity || e instanceof SlimeEntity) {
			if (!bool(module, "target_mobs")) return false;
		} else if (e instanceof AnimalEntity) {
			if (!bool(module, "target_animals")) return false;
		} else {
			return false;
		}

		if (bool(module, "ignore_invisible") && e.isInvisible()) return false;
		if (bool(module, "ignore_naked") && isNaked(living)) return false;
		if (bool(module, "ignore_behind_walls") && !player.canSee(e)) return false;

		Vec3d eye = player.getEyePos();
		Vec3d aim = aimPoint(eye, living, mode(module, "target_area"));
		double dist = eye.distanceTo(aim);
		if (dist > maxDist) return false;

		if (!ignoreAngle) {
			double[] angles = anglesTo(eye, aim);
			double yawDelta = MathHelper.wrapDegrees(angles[0] - player.getYaw());
			double pitchDelta = MathHelper.wrapDegrees(angles[1] - player.getPitch());
			double angle = Math.hypot(yawDelta, pitchDelta);
			if (angle > maxAngle) return false;
		}
		return true;
	}

	private static double score(ClientPlayerEntity player, LivingEntity target, Module module) {
		Vec3d eye = player.getEyePos();
		Vec3d aim = aimPoint(eye, target, mode(module, "target_area"));
		double dist = eye.distanceTo(aim);
		String targetMode = mode(module, "target_mode");

		return switch (targetMode) {
			case "YAW" -> {
				double[] angles = anglesTo(eye, aim);
				double yawDelta = MathHelper.wrapDegrees(angles[0] - player.getYaw());
				double pitchDelta = MathHelper.wrapDegrees(angles[1] - player.getPitch());
				yield Math.hypot(yawDelta, pitchDelta);
			}
			case "ARMOR" -> target.getArmor() * 1000.0 + dist;
			case "HEALTH" -> target.getHealth() * 1000.0 + dist;
			case "THREAT" -> {
				double threat = 0;
				try {
					threat = target.getAttributeValue(EntityAttributes.ATTACK_DAMAGE);
				} catch (Exception ignored) {
					// No attack damage attribute on this entity.
				}
				ItemStack weapon = target.getMainHandStack();
				if (!weapon.isEmpty()) {
					Identifier id = Registries.ITEM.getId(weapon.getItem());
					String path = id.getPath();
					if (path.endsWith("_sword")) threat += 4.0;
					else if (path.endsWith("_axe")) threat += 5.0;
					else if (path.endsWith("_pickaxe") || path.endsWith("_shovel")) threat += 2.0;
				}
				yield -threat * 1000.0 + dist;
			}
			default -> dist; // DISTANCE
		};
	}

	private static boolean isNaked(LivingEntity entity) {
		return entity.getEquippedStack(EquipmentSlot.HEAD).isEmpty()
				&& entity.getEquippedStack(EquipmentSlot.CHEST).isEmpty()
				&& entity.getEquippedStack(EquipmentSlot.LEGS).isEmpty()
				&& entity.getEquippedStack(EquipmentSlot.FEET).isEmpty();
	}

	/** The point on the target that the view moves towards. */
	private static Vec3d aimPoint(Vec3d eye, LivingEntity target, String area) {
		Box box = target.getBoundingBox();
		return switch (area) {
			case "HEAD" -> new Vec3d(target.getX(), target.getEyeY() - AIM_POINT_DROP, target.getZ());
			case "FEET" -> new Vec3d(box.getCenter().x, box.minY + AIM_POINT_DROP, box.getCenter().z);
			case "CLOSEST" -> new Vec3d(
					clamp(eye.x, box.minX, box.maxX),
					clamp(eye.y, box.minY, box.maxY),
					clamp(eye.z, box.minZ, box.maxZ));
			default -> box.getCenter(); // BODY
		};
	}

	private static double[] anglesTo(Vec3d eye, Vec3d point) {
		double dx = point.x - eye.x;
		double dy = point.y - eye.y;
		double dz = point.z - eye.z;
		double horizontal = Math.sqrt(dx * dx + dz * dz);
		double yaw = Math.toDegrees(Math.atan2(-dx, dz));
		double pitch = Math.toDegrees(-Math.atan2(dy, horizontal));
		return new double[] {yaw, pitch};
	}

	/* ---------- aim rotation ---------- */

	private static void rotate(ClientPlayerEntity player, Entity target, Module module) {
		Vec3d eye = player.getEyePos();
		Vec3d aim = aimPoint(eye, (LivingEntity) target, mode(module, "target_area"));
		double[] angles = anglesTo(eye, aim);

		float yawDelta = (float) MathHelper.wrapDegrees(angles[0] - player.getYaw());
		float pitchDelta = (float) MathHelper.wrapDegrees(angles[1] - player.getPitch());

		boolean aimbot = "AIMBOT".equals(mode(module, "mode"));
		float fraction = aimbot ? 1.0f : (float) easeFraction(module, player, target);

		float newYaw = player.getYaw() + yawDelta * fraction;
		float newPitch = player.getPitch();
		if (bool(module, "aim_vertically")) {
			newPitch = MathHelper.clamp(player.getPitch() + pitchDelta * fraction, -90.0f, 90.0f);
		}

		player.setYaw(newYaw);
		player.setPitch(newPitch);
		// The camera interpolates between the last two tick values; writing those too
		// keeps the per-frame easing visible instead of stepping at 20 ticks per second.
		player.lastYaw = newYaw;
		player.lastPitch = newPitch;
	}

	/**
	 * Part of the remaining angle to close this frame. Exponential easing slows down
	 * as the view nears the target and never overshoots. The rate comes from the
	 * Smoothness setting and the real frame time, so motion is frame rate independent.
	 */
	private static double easeFraction(Module module, ClientPlayerEntity player, Entity target) {
		long now = System.nanoTime();
		double frameTime = lastFrameNanos == 0L
				? NOMINAL_FRAME_TIME
				: (now - lastFrameNanos) / 1.0E9;
		lastFrameNanos = now;
		frameTime = MathHelper.clamp(frameTime, MIN_FRAME_TIME, MAX_FRAME_TIME);

		double smoothness = MathHelper.clamp(num(module, "smoothness"), 1.0, 100.0);
		double rate = MIN_EASE_RATE + (smoothness / 100.0) * (MAX_EASE_RATE - MIN_EASE_RATE);
		if (bool(module, "strafe_increase") && isStrafing(player, target)) {
			rate *= 1.5;
		}
		return 1.0 - Math.exp(-rate * frameTime);
	}

	/* ---------- helpers ---------- */

	private static boolean isStrafing(ClientPlayerEntity player, Entity target) {
		if (player == null) return false;
		PlayerInput input = player.input.playerInput;
		if (input != null && (input.left() || input.right())) return true;
		if (target == null) return false;
		Vec3d velocity = target.getVelocity();
		return Math.hypot(velocity.x, velocity.z) > 0.1;
	}

	static boolean matchesList(ClientPlayerEntity player, String list) {
		ItemStack stack = player.getMainHandStack();
		int selectedSlot = player.getInventory().getSelectedSlot() + 1;
		String displayName = stack.isEmpty() ? "" : stack.getName().getString().toLowerCase(Locale.ROOT);
		Identifier id = stack.isEmpty() ? null : Registries.ITEM.getId(stack.getItem());
		String path = id == null ? "" : id.getPath().toLowerCase(Locale.ROOT);
		String fullId = id == null ? "" : id.toString().toLowerCase(Locale.ROOT);

		for (String raw : list.split(",")) {
			String token = raw.trim().toLowerCase(Locale.ROOT);
			if (token.isEmpty()) continue;

			if (token.startsWith("slot ")) {
				try {
					if (Integer.parseInt(token.substring(5).trim()) == selectedSlot) return true;
				} catch (NumberFormatException ignored) {
					// Not a number. Ignore this token.
				}
				continue;
			}
			if (token.equals("hand")) return true;
			if (token.equals("blocks")) {
				if (!stack.isEmpty() && stack.getItem() instanceof BlockItem) return true;
				continue;
			}
			if (token.equals("food")) {
				if (!stack.isEmpty() && stack.getComponents().contains(DataComponentTypes.FOOD)) return true;
				continue;
			}
			if (token.equals("swords")) {
				if (path.endsWith("_sword")) return true;
				continue;
			}
			if (token.equals("shovels")) {
				if (path.endsWith("_shovel")) return true;
				continue;
			}
			if (token.equals("axes")) {
				if (path.endsWith("_axe") && !path.endsWith("_pickaxe")) return true;
				continue;
			}
			if (token.equals("pickaxes")) {
				if (path.endsWith("_pickaxe")) return true;
				continue;
			}
			if (!displayName.isEmpty() && displayName.equals(token)) return true;
			if (!fullId.isEmpty() && (fullId.equals(token) || path.equals(token))) return true;
		}
		return false;
	}

	private static double clamp(double value, double min, double max) {
		return Math.max(min, Math.min(max, value));
	}

	private static boolean bool(Module module, String optionId) {
		Option o = module.getOption(optionId);
		return o != null && o.isEnabled();
	}

	private static double num(Module module, String optionId) {
		Option o = module.getOption(optionId);
		return o == null ? 0 : o.getValue();
	}

	private static String mode(Module module, String optionId) {
		Option o = module.getOption(optionId);
		return o == null ? "" : o.getMode();
	}

	private static String text(Module module, String optionId) {
		Option o = module.getOption(optionId);
		return o == null ? "" : o.getText();
	}
}
