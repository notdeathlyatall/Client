package com.nyx.client.module;

import java.util.ArrayDeque;
import java.util.Random;

import com.nyx.client.mixin.MouseAccessor;
import com.nyx.client.notify.NotificationManager;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.input.MouseInput;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.SlimeEntity;
import net.minecraft.entity.passive.AnimalEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import org.lwjgl.glfw.GLFW;

/**
 * AutoMace: picks the right mace for a smash, aims and attacks while falling,
 * swaps Elytra for a chestplate during a dive, and counters shields.
 *
 * <p>Hotbar mace swaps change the selected slot (the game sends the normal held-item
 * update). Armor swaps use normal inventory click actions on the player's own screen
 * handler, one click per tick so the server stays in sync. Attacks are ordinary
 * left-button clicks through the vanilla mouse handler, so Minecraft handles reach,
 * cooldown and packets as for a real click. Nothing is invented.</p>
 *
 * <p>Silent Aim turns the view only for the attack and puts the old view back after
 * about two ticks, so the camera does not stay on the target.</p>
 */
public final class AutoMace {
	private static final Random RANDOM = new Random();
	/** PlayerScreenHandler slot of the chest armor piece. */
	private static final int CHEST_SLOT = 6;
	/** Vanilla mace smash needs more than this fall distance. */
	private static final double SMASH_FALL_DISTANCE = 1.5;
	/** Melee reach used when checking an aimed target. */
	private static final double ATTACK_REACH = 3.2;

	private record SwapStep(int slot, int hotbar) {
	}

	private static ClientWorld lastWorld = null;
	private static ClientPlayerEntity lastPlayer = null;

	// Attack timing
	private static long lastAttackTick = -1L;
	private static long fullSinceTick = -1L;
	private static long lastShieldDrainNanos = 0L;

	// Stun slam state (1 = axe hit done, waiting for the mace hit)
	private static int stunPhase = 0;
	private static long stunNextTick = -1L;
	private static long stunDeadlineTick = -1L;
	private static int stunTargetId = -1;

	// Smash failure notification tracking
	private static boolean smashArmed = false;
	private static boolean smashHit = false;
	private static long lastNotifyMillis = 0L;
	/** Last mace attack result for the array list: "HIT", "MISS" or empty. */
	private static String lastHitResult = "";

	// Elytra swap state
	private static boolean unequipped = false;
	private static long unequipTick = -1L;
	private static final ArrayDeque<SwapStep> SWAPS = new ArrayDeque<>();
	private static long nextSwapTick = -1L;

	// Silent aim restore state
	private static boolean silentSaved = false;
	private static float silentYaw;
	private static float silentPitch;
	private static long silentRestoreNanos = 0L;

	private AutoMace() {
	}

	/** Array list value: last mace smash result, HIT or MISS. */
	public static String hitText() {
		return lastHitResult;
	}

	/** Called once per rendered frame from the frame mixin. */
	public static void onFrame(MinecraftClient client) {
		Module m = Modules.get(Modules.AUTO_MACE);
		if (m == null || !m.isEnabled() || client == null || client.player == null || client.world == null
				|| client.interactionManager == null || client.options == null
				|| client.currentScreen != null || client.getOverlay() != null
				|| !client.isWindowFocused()
				|| !client.player.isAlive() || client.player.isSpectator()) {
			resetRun(client);
			return;
		}
		ClientPlayerEntity p = client.player;
		if (client.world != lastWorld || p != lastPlayer) {
			resetRun(client);
			lastWorld = client.world;
			lastPlayer = p;
		}
		long tick = p.age;
		long nowNs = System.nanoTime();

		// Put the old view back after a silent aim attack.
		if (silentSaved && nowNs >= silentRestoreNanos) {
			p.setYaw(silentYaw);
			p.setPitch(silentPitch);
			p.lastYaw = silentYaw;
			p.lastPitch = silentPitch;
			silentSaved = false;
		}

		processSwaps(client, tick);
		boolean falling = !p.isOnGround() && !p.isClimbing() && !p.isTouchingWater() && !p.getAbilities().flying;
		boolean smashReady = falling && !p.isGliding() && p.fallDistance > SMASH_FALL_DISTANCE;
		double minFall = Math.max(0.0, num(m, "min_fall_distance"));
		boolean active = falling && p.fallDistance >= minFall;

		// Clear smash state after landing.
		if (!falling) {
			smashHit = false;
		}

		LivingEntity target = findTarget(client, p, m);

		// Auto unequip Elytra: swap for a chestplate while diving at a target.
		if (bool(m, "auto_unequip_elytra") && bool(m, "re_equip_elytra")
				&& unequipped && SWAPS.isEmpty() && !p.isGliding()
				&& (smashHit || p.isOnGround() || (unequipTick >= 0 && tick - unequipTick > 80))) {
			int elytraIdx = findInvSlot(p, AutoMace::isElytra);
			if (elytraIdx >= 0) {
				queueChestSwap(client, elytraIdx);
				unequipped = false;
				unequipTick = -1L;
			}
		}
		if (bool(m, "auto_unequip_elytra") && !unequipped && SWAPS.isEmpty()
				&& p.isGliding() && p.getVelocity().y < -0.1 && target != null
				&& horizontal(p, target) <= Math.max(1.0, num(m, "aim_range"))) {
			int chestIdx = findInvSlot(p, AutoMace::isChestplate);
			if (chestIdx >= 0) {
				queueChestSwap(client, chestIdx);
				unequipped = true;
				unequipTick = tick;
				p.stopGliding();
			}
		}

		// Limit to Items: only work while holding a listed item.
		if (bool(m, "limit_items")) {
			String list = text(m, "limit_items_list");
			boolean allowed = list.isBlank()
					? !p.getMainHandStack().isEmpty()
					: AimAssist.matchesList(p, list);
			if (!allowed) {
				failPendingSmash(m, "NO MACE HIT");
				return;
			}
		}

		// Do not start attacks while an inventory swap is still being sent.
		if (!SWAPS.isEmpty()) return;

		int maceSlot = chooseMaceSlot(p, m, target);
		boolean crosshairValid = client.crosshairTarget instanceof EntityHitResult hit
				&& isValidTarget(p, hit.getEntity(), m);
		boolean smashActive = active && !p.isGliding();

		if (bool(m, "smash_only") && !smashReady) {
			failPendingSmash(m, "NO SMASH");
			return;
		}

		if (!smashActive) {
			// Not falling for a smash: only select the right mace when a target is under the crosshair.
			if (crosshairValid && maceSlot >= 0 && !bool(m, "smash_only")) {
				selectSlot(p, maceSlot);
			}
			failPendingSmash(m, "SMASH MISSED");
			return;
		}
		if (p.fallDistance < minFall) {
			failPendingSmash(m, "FALL TOO SHORT");
			return;
		}
		if (maceSlot < 0) {
			notifyFail(m, "SMASH FAILED", "NO MACE IN HOTBAR");
			smashArmed = false;
			return;
		}

		// Select the chosen mace, but never during a stun slam follow-up.
		if (stunPhase == 0) selectSlot(p, maceSlot);

		boolean counterShields = bool(m, "counter_shields");
		boolean shieldBlocking = target != null && target.isBlocking() && counterShields;

		// Stun slam follow-up: wait the delay, then hit with the mace.
		if (stunPhase == 1) {
			if (tick > stunDeadlineTick) {
				stunPhase = 0;
				notifyFail(m, "STUN SLAM FAILED", "MACE HIT MISSED");
				return;
			}
			if (tick < stunNextTick) return;
			Entity e = client.world.getEntityById(stunTargetId);
			if (!(e instanceof LivingEntity living) || !isValidTarget(p, living, m)
					|| !p.canSee(living) || p.distanceTo(living) > 4.2) {
				stunPhase = 0;
				notifyFail(m, "STUN SLAM FAILED", "TARGET OUT OF RANGE");
				return;
			}
			int followSlot = chooseMaceSlot(p, m, living);
			if (followSlot < 0) {
				stunPhase = 0;
				notifyFail(m, "STUN SLAM FAILED", "NO MACE IN HOTBAR");
				return;
			}
			selectSlot(p, followSlot);
			aimAt(p, m, living, true);
			if (tick != lastAttackTick) {
				clickAttack(client);
				lastAttackTick = tick;
				fullSinceTick = -1L;
				lastHitResult = "HIT";
				if (smashReady) smashHit = true;
			}
			stunPhase = 0;
			return;
		}

		// Aim at the target while falling.
		LivingEntity attackTarget = null;
		if (crosshairValid) {
			Entity ce = ((EntityHitResult) client.crosshairTarget).getEntity();
			if (ce instanceof LivingEntity le) attackTarget = le;
		}
		if (bool(m, "aim") && target != null) {
			boolean silent = bool(m, "silent_aim");
			if (!silent) {
				aimAt(p, m, target, false);
				if (attackTarget == null) {
					double dx = target.getX() - p.getX();
					double dz = target.getZ() - p.getZ();
					if (Math.hypot(dx, dz) <= ATTACK_REACH && p.canSee(target)) attackTarget = target;
				}
			} else if (attackTarget == null) {
				double dx = target.getX() - p.getX();
				double dz = target.getZ() - p.getZ();
				if (Math.hypot(dx, dz) <= ATTACK_REACH && p.canSee(target)) attackTarget = target;
			}
		}

		if (attackTarget == null) {
			if (smashArmed) {
				notifyFail(m, "SMASH FAILED", "NO TARGET");
				smashArmed = false;
			}
			return;
		}
		if (smashReady) smashArmed = true;

		// Counter shields: stun slam or shield drain.
		if (attackTarget.isBlocking() && counterShields) {
			boolean doStun = bool(m, "stun_slam")
					&& RANDOM.nextDouble() * 100.0 < MathHelper.clamp(num(m, "stun_slam_chance"), 0.0, 100.0);
			if (doStun) {
				int axeSlot = findAxeSlot(p);
				if (axeSlot < 0) {
					notifyFail(m, "STUN SLAM FAILED", "NO AXE IN HOTBAR");
					smashArmed = false;
					return;
				}
				if (tick == lastAttackTick) return;
				selectSlot(p, axeSlot);
				if (bool(m, "aim")) aimAt(p, m, attackTarget, bool(m, "silent_aim"));
				clickAttack(client);
				lastAttackTick = tick;
				fullSinceTick = -1L;
				smashArmed = false;
				stunPhase = 1;
				stunTargetId = attackTarget.getId();
				int delay = Math.max(0, (int) Math.round(num(m, "stun_slam_delay")));
				stunNextTick = tick + delay;
				stunDeadlineTick = tick + delay + 20;
				return;
			}
			if (bool(m, "shield_drain")) {
				int cps = Math.max(1, Math.min(20, (int) Math.round(num(m, "shield_drain_cps"))));
				long interval = 1_000_000_000L / cps;
				if (tick == lastAttackTick || nowNs - lastShieldDrainNanos < interval) return;
				if (bool(m, "aim")) aimAt(p, m, attackTarget, bool(m, "silent_aim"));
				clickAttack(client);
				lastAttackTick = tick;
				lastShieldDrainNanos = nowNs;
				fullSinceTick = -1L;
				if (smashReady) {
					smashHit = true;
					smashArmed = false;
				}
				return;
			}
			// Counter Shields is on but neither counter is active: do not hit into the shield.
			return;
		}

		// Normal smash attack when Attack is on and the cooldown and Extra Delay allow it.
		if (!bool(m, "attack")) return;
		if (!attackReady(p, m, smashReady, tick)) return;
		if (tick == lastAttackTick) return;
		if (bool(m, "aim")) aimAt(p, m, attackTarget, bool(m, "silent_aim"));
		clickAttack(client);
		lastAttackTick = tick;
		fullSinceTick = -1L;
		lastHitResult = "HIT";
		if (smashReady) {
			smashHit = true;
			smashArmed = false;
		}
	}

	/** Called when the module stops or the player changes. */
	private static void resetRun(MinecraftClient client) {
		if (silentSaved && client != null && client.player != null) {
			client.player.setYaw(silentYaw);
			client.player.setPitch(silentPitch);
			client.player.lastYaw = silentYaw;
			client.player.lastPitch = silentPitch;
		}
		silentSaved = false;
		silentRestoreNanos = 0L;
		SWAPS.clear();
		nextSwapTick = -1L;
		stunPhase = 0;
		stunNextTick = -1L;
		stunDeadlineTick = -1L;
		stunTargetId = -1;
		smashArmed = false;
		smashHit = false;
		lastHitResult = "";
		unequipped = false;
		unequipTick = -1L;
		lastAttackTick = -1L;
		fullSinceTick = -1L;
		lastShieldDrainNanos = 0L;
		lastWorld = null;
		lastPlayer = null;
	}

	/* ---------- attack timing ---------- */

	private static boolean attackReady(ClientPlayerEntity p, Module m, boolean smashReady, long tick) {
		if (smashReady) return true;
		float progress = p.getAttackCooldownProgress(0.0f);
		float perTick = p.getAttackCooldownProgressPerTick();
		int extra = (int) Math.round(num(m, "extra_delay"));
		if (extra < 0) {
			return progress >= 1.0f - (-extra) * perTick - 0.002f;
		}
		if (progress < 1.0f) {
			fullSinceTick = -1L;
			return false;
		}
		if (fullSinceTick < 0L) fullSinceTick = tick;
		return tick - fullSinceTick >= extra;
	}

	/** One normal left-button press and release through the vanilla mouse handler. */
	private static void clickAttack(MinecraftClient client) {
		MouseAccessor accessor = (MouseAccessor) client.mouse;
		long handle = client.getWindow().getHandle();
		MouseInput input = new MouseInput(GLFW.GLFW_MOUSE_BUTTON_LEFT, 0);
		accessor.nyx$onMouseButton(handle, input, GLFW.GLFW_PRESS);
		accessor.nyx$onMouseButton(handle, input, GLFW.GLFW_RELEASE);
		if (GLFW.glfwGetMouseButton(handle, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS) {
			KeyBinding.setKeyPressed(InputUtil.Type.MOUSE.createFromCode(GLFW.GLFW_MOUSE_BUTTON_LEFT), true);
		}
	}

	/* ---------- aim ---------- */

	private static void aimAt(ClientPlayerEntity p, Module m, LivingEntity target, boolean silent) {
		Vec3d eye = p.getEyePos();
		Vec3d point = new Vec3d(target.getX(), target.getEyeY() - 0.05, target.getZ());
		double dx = point.x - eye.x;
		double dy = point.y - eye.y;
		double dz = point.z - eye.z;
		double horizontal = Math.sqrt(dx * dx + dz * dz);
		float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
		float pitch = (float) MathHelper.clamp(-Math.toDegrees(Math.atan2(dy, horizontal)), -90.0, 90.0);
		if (silent) {
			if (!silentSaved) {
				silentYaw = p.getYaw();
				silentPitch = p.getPitch();
				silentSaved = true;
			}
			silentRestoreNanos = System.nanoTime() + 110_000_000L;
		}
		p.setYaw(yaw);
		p.setPitch(pitch);
		p.lastYaw = yaw;
		p.lastPitch = pitch;
	}

	/* ---------- target selection ---------- */

	private static LivingEntity findTarget(MinecraftClient client, ClientPlayerEntity p, Module m) {
		double range = Math.max(1.0, num(m, "aim_range"));
		Box search = p.getBoundingBox().expand(range, range + 4.0, range);
		LivingEntity best = null;
		double bestDist = Double.MAX_VALUE;
		for (Entity e : client.world.getOtherEntities(p, search, e -> true)) {
			if (!isValidTarget(p, e, m)) continue;
			double d = horizontal(p, e);
			if (d > range) continue;
			if (d < bestDist) {
				bestDist = d;
				best = (LivingEntity) e;
			}
		}
		return best;
	}

	private static boolean isValidTarget(ClientPlayerEntity p, Entity e, Module m) {
		if (e == null || e == p || e.isRemoved() || !e.isAlive()) return false;
		if (!(e instanceof LivingEntity living)) return false;
		if (e instanceof PlayerEntity targetPlayer) {
			if (!bool(m, "target_players")) return false;
			if (targetPlayer.isSpectator() || targetPlayer.isCreative()) return false;
		} else if (e instanceof HostileEntity || e instanceof SlimeEntity) {
			if (!bool(m, "target_mobs")) return false;
		} else if (e instanceof AnimalEntity) {
			if (!bool(m, "target_animals")) return false;
		} else {
			return false;
		}
		if (bool(m, "ignore_invisible") && e.isInvisible()) return false;
		if (bool(m, "ignore_naked") && isNaked(living)) return false;
		if (bool(m, "ignore_behind_walls") && !p.canSee(e)) return false;
		return true;
	}

	private static boolean isNaked(LivingEntity entity) {
		return entity.getEquippedStack(EquipmentSlot.HEAD).isEmpty()
				&& entity.getEquippedStack(EquipmentSlot.CHEST).isEmpty()
				&& entity.getEquippedStack(EquipmentSlot.LEGS).isEmpty()
				&& entity.getEquippedStack(EquipmentSlot.FEET).isEmpty();
	}

	private static double horizontal(ClientPlayerEntity p, Entity e) {
		return Math.hypot(e.getX() - p.getX(), e.getZ() - p.getZ());
	}

	/* ---------- mace selection ---------- */

	private static int chooseMaceSlot(ClientPlayerEntity p, Module m, LivingEntity target) {
		boolean manual = "MANUAL".equals(mode(m, "mace_selection"));
		String wanted = mode(m, "mace_type");
		int bestSlot = -1;
		double bestScore = -1.0;
		for (int i = 0; i < 9; i++) {
			ItemStack stack = p.getInventory().getStack(i);
			if (!isMace(stack)) continue;
			int density = enchantLevel(stack, "density");
			int breach = enchantLevel(stack, "breach");
			if (manual) {
				boolean match = ("BREACH".equals(wanted) && breach > 0) || ("DENSITY".equals(wanted) && density > 0);
				double score = (match ? 1000.0 : 0.0) + density + breach;
				if (score > bestScore) {
					bestScore = score;
					bestSlot = i;
				}
				continue;
			}
			// Auto: density scales with fall distance, breach scales with target armor.
			double fall = Math.max(1.0, p.fallDistance);
			int armor = target == null ? 0 : target.getArmor();
			double score = Math.max(density * fall, breach * (2.0 + armor * 0.25)) + 0.01;
			if (score > bestScore) {
				bestScore = score;
				bestSlot = i;
			}
		}
		return bestSlot;
	}

	private static boolean isMace(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return false;
		String path = Registries.ITEM.getId(stack.getItem()).getPath();
		return path.equals("mace") || path.endsWith("_mace");
	}

	private static int enchantLevel(ItemStack stack, String name) {
		try {
			for (var entry : EnchantmentHelper.getEnchantments(stack).getEnchantmentEntries()) {
				String id = entry.getKey().getIdAsString();
				if (id.equals("minecraft:" + name) || id.endsWith(":" + name)) return entry.getIntValue();
			}
		} catch (Exception ignored) {
			// No enchantment data on this stack.
		}
		return 0;
	}

	private static int findAxeSlot(ClientPlayerEntity p) {
		for (int i = 0; i < 9; i++) {
			ItemStack stack = p.getInventory().getStack(i);
			if (stack.isEmpty()) continue;
			String path = Registries.ITEM.getId(stack.getItem()).getPath();
			if (path.endsWith("_axe") && !path.endsWith("_pickaxe")) return i;
		}
		return -1;
	}

	private static void selectSlot(ClientPlayerEntity p, int slot) {
		if (slot >= 0 && p.getInventory().getSelectedSlot() != slot) {
			p.getInventory().setSelectedSlot(slot);
		}
	}

	/* ---------- armor swaps (real inventory clicks) ---------- */

	private static int findInvSlot(ClientPlayerEntity p, java.util.function.Predicate<ItemStack> match) {
		for (int i = 0; i < 36; i++) {
			ItemStack stack = p.getInventory().getStack(i);
			if (stack.isEmpty()) continue;
			if (match.test(stack)) return i;
		}
		return -1;
	}

	private static int findEmptyHotbarSlot(ClientPlayerEntity p) {
		for (int i = 0; i < 9; i++) {
			if (p.getInventory().getStack(i).isEmpty()) return i;
		}
		return -1;
	}

	private static boolean isChestplate(ItemStack stack) {
		return Registries.ITEM.getId(stack.getItem()).getPath().endsWith("_chestplate");
	}

	private static boolean isElytra(ItemStack stack) {
		return Registries.ITEM.getId(stack.getItem()).getPath().equals("elytra");
	}

	/** Queues the click steps that move an item from inventory slot invIdx onto the chest slot. */
	private static void queueChestSwap(MinecraftClient client, int invIdx) {
		ClientPlayerEntity p = client.player;
		int hotbar;
		if (invIdx < 9) {
			hotbar = invIdx;
		} else {
			hotbar = findEmptyHotbarSlot(p);
			if (hotbar < 0) return;
			SWAPS.add(new SwapStep(invIdx, hotbar));
		}
		SWAPS.add(new SwapStep(CHEST_SLOT, hotbar));
	}

	private static void processSwaps(MinecraftClient client, long tick) {
		if (SWAPS.isEmpty()) return;
		if (tick <= nextSwapTick) return;
		ClientPlayerEntity p = client.player;
		if (p.currentScreenHandler != p.playerScreenHandler) {
			SWAPS.clear();
			return;
		}
		SwapStep step = SWAPS.poll();
		if (step != null) {
			client.interactionManager.clickSlot(p.playerScreenHandler.syncId, step.slot, step.hotbar,
					SlotActionType.SWAP, p);
			nextSwapTick = tick + 1L;
		}
	}

	/* ---------- failure notifications ---------- */

	private static void failPendingSmash(Module m, String reason) {
		if (!smashArmed) return;
		smashArmed = false;
		notifyFail(m, "SMASH FAILED", reason);
	}

	private static void notifyFail(Module m, String title, String message) {
		lastHitResult = "MISS";
		if (!bool(m, "notifications")) return;
		long now = System.currentTimeMillis();
		if (now - lastNotifyMillis < 1500L) return;
		lastNotifyMillis = now;
		NotificationManager.warn("AUTOMACE", title + " - " + message);
	}

	/* ---------- option helpers ---------- */

	private static boolean bool(Module m, String id) {
		Option o = m.getOption(id);
		return o != null && o.isEnabled();
	}

	private static double num(Module m, String id) {
		Option o = m.getOption(id);
		return o == null ? 0 : o.getValue();
	}

	private static String mode(Module m, String id) {
		Option o = m.getOption(id);
		return o == null ? "" : o.getMode();
	}

	private static String text(Module m, String id) {
		Option o = m.getOption(id);
		return o == null ? "" : o.getText();
	}
}
