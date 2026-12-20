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
 * Runs on the client only. It does not send any packets by itself.
 */
public final class AimAssist {
	/** Target kept while the mouse button is held (Require Mouse Down). */
	private static Entity lockedTarget;

	private AimAssist() {
	}

	public static void onTick(MinecraftClient client) {
		Module module = Modules.get(Modules.AIM_ASSIST);
		if (module == null || !module.isEnabled()) {
			lockedTarget = null;
			return;
		}

		ClientPlayerEntity player = client.player;
		ClientWorld world = client.world;
		if (player == null || world == null || client.interactionManager == null
				|| client.currentScreen != null || !player.isAlive() || player.isSpectator()) {
			lockedTarget = null;
			return;
		}

		boolean requireMouse = bool(module, "require_mouse_down");
		if (requireMouse) {
			if (!client.options.attackKey.isPressed()) {
				lockedTarget = null;
				return;
			}
		} else {
			lockedTarget = null;
		}

		if (bool(module, "limit_items") && player.getMainHandStack().isEmpty()) {
			lockedTarget = null;
			return;
		}

		if (client.interactionManager.isBreakingBlock() && bool(module, "check_block_break")) {
			String whitelist = text(module, "break_blocks_whitelist");
			if (whitelist.isBlank() || !matchesList(player, whitelist)) return;
		}

		double maxDist = num(module, "distance");
		double maxAngle = num(module, "max_angle");

		Entity target = null;
		if (lockedTarget != null && isTargetValid(player, lockedTarget, module, maxDist, maxAngle, true)) {
			target = lockedTarget;
		} else {
			target = findTarget(player, world, module, maxDist, maxAngle);
		}
		lockedTarget = requireMouse ? target : null;
		if (target == null) return;

		rotate(player, target, module);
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

	private static Vec3d aimPoint(Vec3d eye, LivingEntity target, String area) {
		Box box = target.getBoundingBox();
		if ("CLOSEST".equals(area)) {
			return new Vec3d(
					clamp(eye.x, box.minX, box.maxX),
					clamp(eye.y, box.minY, box.maxY),
					clamp(eye.z, box.minZ, box.maxZ));
		}
		return box.getCenter();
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

		double yawDelta = MathHelper.wrapDegrees(angles[0] - player.getYaw());
		double pitchDelta = MathHelper.wrapDegrees(angles[1] - player.getPitch());

		double hSpeed = num(module, "horizontal_speed");
		double vSpeed = num(module, "vertical_speed");
		if (bool(module, "strafe_increase") && isStrafing(player, target)) {
			hSpeed *= 1.5;
			vSpeed *= 1.5;
		}

		boolean adaptive = "ADAPTIVE".equals(mode(module, "mode"));
		float yawStep = step(adaptive, yawDelta, hSpeed);
		player.setYaw(player.getYaw() + yawStep);

		if (bool(module, "aim_vertically")) {
			float pitchStep = step(adaptive, pitchDelta, vSpeed);
			player.setPitch(MathHelper.clamp(player.getPitch() + pitchStep, -90.0f, 90.0f));
		}
	}

	/** One movement step in degrees for this tick. */
	private static float step(boolean adaptive, double delta, double speed) {
		if (adaptive) {
			// Proportional: faster when far from the target, slower when close.
			double factor = Math.min(1.0, 0.12 + speed * 0.05);
			double limit = speed * 1.8;
			return (float) Math.max(-limit, Math.min(limit, delta * factor));
		}
		return (float) Math.max(-speed, Math.min(speed, delta));
	}

	private static boolean isStrafing(ClientPlayerEntity player, Entity target) {
		PlayerInput input = player.input.playerInput;
		if (input != null && (input.left() || input.right())) return true;
		Vec3d velocity = target.getVelocity();
		return Math.hypot(velocity.x, velocity.z) > 0.1;
	}

	/* ---------- item lists ---------- */

	/**
	 * Checks a comma separated list against the item in the main hand and the selected hotbar slot.
	 * Supports display names, item ids, and the terms swords, shovels, axes, pickaxes, blocks, hand, food,
	 * and "slot <number>".
	 */
	private static boolean matchesList(ClientPlayerEntity player, String list) {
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

	/* ---------- helpers ---------- */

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
