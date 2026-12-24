package com.nyx.client.module;

import java.util.ArrayDeque;
import java.util.Random;

import com.nyx.client.mixin.MinecraftClientAccessor;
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
 * <p>The aim moves with the rendered frame time, so the view closes the angle smoothly
 * at any frame rate. Silent Aim turns the view only for the attack and puts the old
 * view back after about two ticks.</p>
 */
public final class AutoMace {
	private static final Random RANDOM = new Random();
	/** PlayerScreenHandler slot of the chest armor piece. */
	private static final int CHEST_SLOT = 6;
	/** Vanilla mace smash needs more than this fall distance. */
	private static final double SMASH_FALL_DISTANCE = 1.5;
	/** Melee reach used when checking an aimed target. */
	private static final double ATTACK_REACH = 3.2;
	/** Frame ease values, same curve as AimAssist. */
	private static final double MIN_EASE_RATE = 1.2;
	private static final double MAX_EASE_RATE = 17.2;
	private static final double NOMINAL_FRAME_TIME = 1.0 / 144.0;
	private static final double MIN_FRAME_TIME = 0.001;
	private static final double MAX_FRAME_TIME = 0.05;
	/** One dive may hit the shield this many times at most. */
	private static final int MAX_DRAIN_HITS = 10;
	/** Ticks to wait before the next Elytra swap attempt. */
	private static final long SWAP_COOLDOWN_TICKS = 15L;

	private record SwapStep(int slot, int hotbar) {
	}

	private static ClientWorld lastWorld = null;
	private static ClientPlayerEntity lastPlayer = null;

	// Attack timing
	private static long lastAttackTick = -1L;
	private static long fullSinceTick = -1L;
	private static long lastShieldDrainNanos = 0L;
	private static int diveAttacks = 0;
	private static int drainHits = 0;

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
	private static long swapQueuedTick = -1L;
	private static boolean swappedForChestplate = false;
	private static final ArrayDeque<SwapStep> SWAPS = new ArrayDeque<>();
	private static long nextSwapTick = -1L;

	// Aim state
	private static long lastAimFrameNanos = 0L;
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
			silentSaved = false;
		}

		processSwaps(client, tick);
		boolean onGround = p.isOnGround();
		boolean falling = !onGround && !p.isClimbing() && !p.isTouchingWater() && !p.getAbilities().flying;
		boolean smashReady = falling && !p.isGliding() && p.fallDistance > SMASH_FALL_DISTANCE;
		double minFall = Math.max(0.0, num(m, "min_fall_distance"));
		boolean active = falling && p.fallDistance >= minFall;

		// Clear per-dive counters and smash state after landing.
		if (onGround) {
			diveAttacks = 0;
			drainHits = 0;
			smashHit = false;
		}

		double aimRange = Math.max(1.0, num(m, "aim_range"));
		LivingEntity target = findTarget(client, p, m);
		boolean nearTarget = target != null && horizontal(p, target) <= aimRange
				&& Math.abs(target.getEyeY() - p.getEyeY()) <= 4.5;

		// Auto Elytra swap: only while diving at a valid target that is close and visible.
		boolean diving = p.isGliding() && p.getVelocity().y < -0.1;
		ItemStack chest = p.getEquippedStack(EquipmentSlot.CHEST);
		if (isElytra(chest) && swappedForChestplate && !bool(m, "re_equip_elytra")) {
			swappedForChestplate = false;
		}
		if (bool(m, "auto_unequip_elytra") && bool(m, "re_equip_elytra")
				&& swappedForChestplate && canQueueSwap(tick) && SWAPS.isEmpty()
				&& !p.isGliding() && onGround && !isElytra(chest)) {
			int elytraIdx = findInvSlot(p, AutoMace::isElytra);
			if (elytraIdx >= 0) {
				queueChestSwap(p, elytraIdx);
				swappedForChestplate = false;
				swapQueuedTick = tick;
				p.stopGliding();
			}
		}
		if (bool(m, "auto_unequip_elytra") && isElytra(chest) && !swappedForChestplate
				&& canQueueSwap(tick) && SWAPS.isEmpty() && diving
				&& nearTarget && p.canSee(target)) {
			int plateIdx = findInvSlot(p, AutoMace::isChestplate);
			if (plateIdx >= 0) {
				queueChestSwap(p, plateIdx);
				swappedForChestplate = true;
				swapQueuedTick = tick;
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

		boolean crosshairValid = client.crosshairTarget instanceof EntityHitResult hit
				&& isValidTarget(p, hit.getEntity(), m);
		LivingEntity crosshairEntity = null;
		if (crosshairValid) {
			Entity ce = ((EntityHitResult) client.crosshairTarget).getEntity();
			if (ce instanceof LivingEntity le) crosshairEntity = le;
		}
		int maceSlot = chooseMaceSlot(p, m, target, falling);
		boolean smashActive = active && !p.isGliding();

		if (bool(m, "smash_only") && !smashReady) {
			failPendingSmash(m, "NO SMASH");
			return;
		}

		// Stun slam follow-up: wait the delay, then hit with the mace.
		if (stunPhase == 1) {
			if (!smashActive) {
				stunPhase = 0;
				return;
			}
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
			if (!catchAllows(client, m, living)) return;
			if (tick == lastAttackTick) return;
			int followSlot = chooseMaceSlot(p, m, living, falling);
			if (followSlot < 0) {
				stunPhase = 0;
				notifyFail(m, "STUN SLAM FAILED", "NO MACE IN HOTBAR");
				return;
			}
			selectSlot(p, followSlot);
			if (bool(m, "aim")) aimAt(p, m, living, bool(m, "silent_aim"), smashReady, client);
			((MinecraftClientAccessor) client).nyx$setAttackCooldown(0);
			clickAttack(client);
			lastAttackTick = tick;
			fullSinceTick = -1L;
			lastHitResult = "HIT";
			diveAttacks++;
			if (smashReady) {
				smashHit = true;
				smashArmed = false;
			}
			stunPhase = 0;
			return;
		}

		if (!smashActive) {
			// Not falling for a smash: never change the held item.
			failPendingSmash(m, "SMASH MISSED");
			return;
		}
		if (p.fallDistance < minFall) {
			failPendingSmash(m, "FALL TOO SHORT");
			return;
		}
		if (diveAttacks >= maxClicks(m)) {
			failPendingSmash(m, "CLICK LIMIT");
			return;
		}

		// Aim at the target while falling. The view moves smoothly per frame.
		LivingEntity attackTarget = crosshairEntity;
		if (bool(m, "aim") && target != null) {
			boolean silent = bool(m, "silent_aim");
			if (!silent) {
				aimAt(p, m, target, false, smashReady, client);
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

		// Mace swap rules. Close means the target is near you (near its head).
		boolean closeNow = target != null && horizontal(p, target) <= aimRange
				&& Math.abs(target.getEyeY() - p.getEyeY()) <= 4.5;
		boolean canHitNow = crosshairValid && crosshairEntity == attackTarget;
		boolean shieldUp = attackTarget.isBlocking();
		// With Catch on, swap to the mace only when the hit can land, like a
		// plain hit check. With a shield up, swap earlier (while only close) so
		// the shield counter is ready before the hit.
		boolean swapNow = bool(m, "catch")
				? (canHitNow || (shieldUp && closeNow))
				: (closeNow || canHitNow);
		if (maceSlot >= 0 && swapNow) {
			selectSlot(p, maceSlot);
		} else if (maceSlot < 0) {
			notifyFail(m, "SMASH FAILED", "NO MACE IN HOTBAR");
			smashArmed = false;
			return;
		}

		// Counter shields: stun slam or shield drain.
		boolean counterShields = bool(m, "counter_shields");
		if (attackTarget.isBlocking() && counterShields) {
			boolean stunSelected = bool(m, "stun_slam");
			boolean doStun = stunSelected
					&& RANDOM.nextDouble() * 100.0 < MathHelper.clamp(num(m, "stun_slam_chance"), 0.0, 100.0);
			if (doStun) {
				// Stun Slam needs the crosshair on the shielded target.
				if (crosshairEntity != attackTarget) return;
				int axeSlot = findAxeSlot(p);
				if (axeSlot < 0) {
					notifyFail(m, "STUN SLAM FAILED", "NO AXE IN HOTBAR");
					smashArmed = false;
					return;
				}
				if (tick == lastAttackTick) return;
				selectSlot(p, axeSlot);
				if (bool(m, "aim")) aimAt(p, m, attackTarget, bool(m, "silent_aim"), smashReady, client);
				// Clear the click timer so the axe hit goes out now.
				((MinecraftClientAccessor) client).nyx$setAttackCooldown(0);
				clickAttack(client);
				lastAttackTick = tick;
				fullSinceTick = -1L;
				diveAttacks++;
				smashArmed = false;
				stunPhase = 1;
				stunTargetId = attackTarget.getId();
				int delay = Math.max(0, (int) Math.round(num(m, "stun_slam_delay")));
				stunNextTick = tick + delay;
				stunDeadlineTick = tick + delay + 20;
				return;
			}
			if (bool(m, "shield_drain") && drainHits < MAX_DRAIN_HITS && drainHits < maxClicks(m)) {
				int cps = Math.max(1, Math.min(20, (int) Math.round(num(m, "shield_drain_cps"))));
				long interval = 1_000_000_000L / cps;
				if (tick == lastAttackTick || nowNs - lastShieldDrainNanos < interval) return;
				if (!attackReady(p, m, tick)) return;
				if (!catchAllows(client, m, attackTarget)) return;
				if (bool(m, "aim")) aimAt(p, m, attackTarget, bool(m, "silent_aim"), smashReady, client);
				((MinecraftClientAccessor) client).nyx$setAttackCooldown(0);
				clickAttack(client);
				lastAttackTick = tick;
				lastShieldDrainNanos = nowNs;
				fullSinceTick = -1L;
				drainHits++;
				diveAttacks++;
				if (smashReady) {
					smashHit = true;
					smashArmed = false;
				}
				return;
			}
			// Counter Shields is on but neither counter is available: do not hit into the shield.
			return;
		}

		// Normal smash attack when Attack is on and the cooldown and Extra Delay allow it.
		if (!bool(m, "attack")) return;
		if (!attackReady(p, m, tick)) return;
		if (tick == lastAttackTick) return;
		if (!catchAllows(client, m, attackTarget)) return;
		if (bool(m, "aim")) aimAt(p, m, attackTarget, bool(m, "silent_aim"), smashReady, client);
		clickAttack(client);
		lastAttackTick = tick;
		fullSinceTick = -1L;
		lastHitResult = "HIT";
		diveAttacks++;
		if (smashReady) {
			smashHit = true;
			smashArmed = false;
		}
	}

	private static int maxClicks(Module m) {
		return MathHelper.clamp((int) Math.round(num(m, "max_clicks")), 1, 10);
	}

	private static boolean canQueueSwap(long tick) {
		return swapQueuedTick < 0L || tick - swapQueuedTick >= SWAP_COOLDOWN_TICKS;
	}

	/** Called when the module stops or the player changes. */
	private static void resetRun(MinecraftClient client) {
		if (silentSaved && client != null && client.player != null) {
			client.player.setYaw(silentYaw);
			client.player.setPitch(silentPitch);
		}
		silentSaved = false;
		silentRestoreNanos = 0L;
		lastAimFrameNanos = 0L;
		SWAPS.clear();
		nextSwapTick = -1L;
		swapQueuedTick = -1L;
		swappedForChestplate = false;
		stunPhase = 0;
		stunNextTick = -1L;
		stunDeadlineTick = -1L;
		stunTargetId = -1;
		smashArmed = false;
		smashHit = false;
		lastHitResult = "";
		diveAttacks = 0;
		drainHits = 0;
		lastAttackTick = -1L;
		fullSinceTick = -1L;
		lastShieldDrainNanos = 0L;
		lastWorld = null;
		lastPlayer = null;
	}

	/**
	 * Catch: like TriggerBot, only click while the crosshair is on this target right
	 * now. With Aim on, the hit waits until the view has turned onto the target.
	 */
	private static boolean catchAllows(MinecraftClient client, Module m, LivingEntity target) {
		if (!bool(m, "catch")) return true;
		return client.crosshairTarget instanceof EntityHitResult hit && hit.getEntity() == target;
	}

	/* ---------- attack timing ---------- */

	/**
	 * True only when the vanilla attack cooldown is fully charged and Extra Delay
	 * allows the click. A mace smash does not skip the cooldown, so the clicks stay
	 * at the normal rate and never spam.
	 */
	private static boolean attackReady(ClientPlayerEntity p, Module m, long tick) {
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

	private static void aimAt(ClientPlayerEntity p, Module m, LivingEntity target, boolean silent,
			boolean smashReady, MinecraftClient client) {
		Vec3d eye = p.getEyePos();
		Vec3d point = new Vec3d(target.getX(), target.getEyeY() - 0.05, target.getZ());
		double dx = point.x - eye.x;
		double dy = point.y - eye.y;
		double dz = point.z - eye.z;
		double horizontal = Math.sqrt(dx * dx + dz * dz);
		float targetYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
		float targetPitch = (float) MathHelper.clamp(-Math.toDegrees(Math.atan2(dy, horizontal)), -90.0, 90.0);
		if (silent) {
			if (!silentSaved) {
				silentYaw = p.getYaw();
				silentPitch = p.getPitch();
				silentSaved = true;
			}
			silentRestoreNanos = System.nanoTime() + 110_000_000L;
			p.setYaw(targetYaw);
			p.setPitch(targetPitch);
			return;
		}
		// Frame-based ease: close a fixed share of the remaining angle per frame.
		float fraction = easeFraction(m, p, smashReady);
		if (fraction <= 0.0f) return;
		float yawDelta = MathHelper.wrapDegrees(targetYaw - p.getYaw());
		float pitchDelta = (float) MathHelper.wrapDegrees(targetPitch - p.getPitch());
		float newYaw = p.getYaw() + yawDelta * fraction;
		float newPitch = MathHelper.clamp(p.getPitch() + pitchDelta * fraction, -90.0f, 90.0f);
		// Let the game send this view itself in its normal movement packet, so the
		// server always has the same look as the client when the attack lands.
		p.setYaw(newYaw);
		p.setPitch(newPitch);
	}

	/**
	 * Ease rate from Aim Speed, using the real frame time so the motion is the same
	 * at any frame rate. A ready smash doubles the rate for a strong lock.
	 */
	private static float easeFraction(Module m, ClientPlayerEntity p, boolean smashReady) {
		long now = System.nanoTime();
		double frameTime = lastAimFrameNanos == 0L
				? NOMINAL_FRAME_TIME
				: (now - lastAimFrameNanos) / 1_000_000_000.0;
		lastAimFrameNanos = now;
		frameTime = MathHelper.clamp(frameTime, MIN_FRAME_TIME, MAX_FRAME_TIME);
		double speed = MathHelper.clamp(num(m, "aim_speed"), 1.0, 100.0);
		double curved = Math.pow(speed / 100.0, 0.85);
		double rate = MIN_EASE_RATE + curved * (MAX_EASE_RATE - MIN_EASE_RATE);
		if (smashReady) rate *= 2.0;
		return (float) Math.max(0.0, Math.min(1.0, 1.0 - Math.exp(-rate * frameTime)));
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

	/**
	 * Hotbar slot of the best mace for this moment, or -1 when no mace fits.
	 * MANUAL + DENSITY picks nothing while not falling. MANUAL + BREACH always works.
	 * MANUAL + NORMAL wants a mace with no Density and no Breach, in any state.
	 * AUTO uses the real fall distance and only picks Breach maces when not falling.
	 */
	private static int chooseMaceSlot(ClientPlayerEntity p, Module m, LivingEntity target, boolean falling) {
		boolean manual = "MANUAL".equals(mode(m, "mace_selection"));
		String wanted = mode(m, "mace_type");
		if (manual && "DENSITY".equals(wanted) && !falling) return -1;
		int bestSlot = -1;
		double bestScore = -1.0;
		for (int i = 0; i < 9; i++) {
			ItemStack stack = p.getInventory().getStack(i);
			if (!isMace(stack)) continue;
			int density = enchantLevel(stack, "density");
			int breach = enchantLevel(stack, "breach");
			if (manual) {
				if ("DENSITY".equals(wanted)) {
					if (density <= 0) continue;
					double score = density * 10.0;
					if (score > bestScore) {
						bestScore = score;
						bestSlot = i;
					}
				} else if ("BREACH".equals(wanted)) {
					if (breach <= 0) continue;
					double score = (falling ? 0.0 : 5.0) + breach;
					if (score > bestScore) {
						bestScore = score;
						bestSlot = i;
					}
				} else {
					// NORMAL: a plain mace with no Density and no Breach.
					if (density > 0 || breach > 0) continue;
					if (bestSlot < 0) {
						bestScore = 1.0;
						bestSlot = i;
					}
				}
				continue;
			}
			// Auto: when not falling only a Breach mace makes sense.
			if (!falling) {
				if (breach <= 0) continue;
				double score = 5.0 + breach + (target == null ? 0.0 : target.getArmor() * 0.05);
				if (score > bestScore) {
					bestScore = score;
					bestSlot = i;
				}
				continue;
			}
			// Falling: density scales with fall distance, breach scales with target armor.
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
	private static void queueChestSwap(ClientPlayerEntity p, int invIdx) {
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
