package com.nyx.client.module;

import java.util.Random;

import com.nyx.client.mixin.ClientPlayerEntityAccessor;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.SlimeEntity;
import net.minecraft.entity.passive.AnimalEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.MathHelper;

/**
 * HitFlick: flicks the view away and back onto the target during an attack to
 * change the knockback angle. Works for manual clicks and for generated clicks
 * (AutoClicker, Triggerbot) because all of them go through MinecraftClient.doAttack.
 *
 * beforeAttack runs at the HEAD of doAttack: it rolls the chance, turns the real
 * camera by the Angle and lets the game send that turn as a normal movement packet.
 * afterAttack runs at the RETURN of doAttack: on a hit the camera stays flicked for
 * a short hold, then onFrame puts it back and the game sends the way back as a
 * normal movement packet. On a failed attack the view is put back at once. No raw
 * movement packet is built here, so the server never gets invalid movement data.
 * Blink holds outgoing packets during the flick and flushes them at once.
 */
public final class HitFlick {
	private static final Random RANDOM = new Random();
	/** Shortest time the view stays at the flick angle (about one tick). */
	private static final long MIN_HOLD_NANOS = 50_000_000L;

	private static boolean flickActive = false;
	private static boolean blinkStarted = false;
	private static float savedYaw;
	private static float savedPitch;
	private static long flickUntilNanos = 0L;
	private static long lastAttemptMillis = 0L;

	private HitFlick() {
	}

	/** Array list value: the configured flick angle in degrees. */
	public static String degreesText() {
		Module m = Modules.get(Modules.HIT_FLICK);
		if (m == null) return "";
		return Math.round(num(m, "angle")) + "°";
	}

	/** Called before doAttack. May turn the view for the attack. */
	public static void beforeAttack(MinecraftClient client) {
		Module m = Modules.get(Modules.HIT_FLICK);
		if (m == null || !m.isEnabled() || client == null || client.player == null || client.world == null
				|| client.interactionManager == null || client.options == null
				|| client.currentScreen != null || client.getOverlay() != null || !client.isWindowFocused()
				|| !client.player.isAlive() || client.player.isSpectator()) {
			return;
		}
		if (flickActive) return;
		ClientPlayerEntity p = client.player;
		long nowMs = System.currentTimeMillis();
		long delay = Math.max(0L, Math.round(num(m, "flick_delay")));
		if (nowMs - lastAttemptMillis < delay) return;

		if (bool(m, "limit_items")) {
			String list = text(m, "limit_items_list");
			boolean allowed = list.isBlank()
					? !p.getMainHandStack().isEmpty()
					: AimAssist.matchesList(p, list);
			if (!allowed) return;
		}

		Entity target = crosshairTarget(client, p, m);
		if (!(target instanceof LivingEntity living)) return;

		// Select Hits: only flick when the target can take damage now.
		if (bool(m, "select_hits") && (living.hurtTime > 0 || living.isBlocking())) return;

		double chance = MathHelper.clamp(num(m, "chance"), 0.0, 100.0);
		if (chance <= 0.0 || RANDOM.nextDouble() * 100.0 >= chance) return;

		double angle = normalize(num(m, "angle"));
		if (bool(m, "randomize_offset")) {
			double range = Math.max(0.0, num(m, "randomize_offset_range"));
			angle = normalize(angle + (RANDOM.nextDouble() - 0.5) * range);
		}
		// Strafe Invert: flip the side when the strafe key points the same way as the flick.
		if (bool(m, "strafe_invert") && p.input != null && p.input.playerInput != null) {
			boolean strafeRight = p.input.playerInput.right();
			boolean strafeLeft = p.input.playerInput.left();
			boolean flickRight = angle > 0.0 && angle < 180.0;
			boolean flickLeft = angle > 180.0 && angle < 360.0;
			if ((strafeRight && flickRight) || (strafeLeft && flickLeft)) {
				angle = normalize(angle + 180.0);
			}
		}
		if (angle == 0.0) return;

		savedYaw = p.getYaw();
		savedPitch = p.getPitch();
		float newYaw = savedYaw + (float) angle;
		// Turn the camera for the flick. lastYaw and lastPitch are left alone, so the
		// game sees a real view change and sends it as a normal rotation packet.
		p.setYaw(newYaw);
		p.setPitch(savedPitch);

		flickActive = true;
		lastAttemptMillis = nowMs;
		flickUntilNanos = System.nanoTime() + Math.max(MIN_HOLD_NANOS, delay * 1_000_000L);
		// Ask the vanilla movement sender to send the flicked view BEFORE the attack
		// goes out, so the knockback is pushed along the flicked angle. The game builds
		// the packet itself (rotation only, real position and ground state), so the
		// server never gets an invalid movement packet.
		try {
			((ClientPlayerEntityAccessor) p).nyx$sendMovementPackets();
		} catch (Exception ignored) {
			// Connection not ready: the next move packet carries the angle.
		}
		if (bool(m, "blink")) {
			Blink.begin();
			blinkStarted = true;
		}
	}

	/** Called after doAttack with its result. Flushes Blink and keeps or drops the flick. */
	public static void afterAttack(MinecraftClient client, boolean attacked) {
		if (blinkStarted) {
			blinkStarted = false;
			Blink.flush();
		}
		if (!flickActive) return;
		if (!attacked) {
			restore(client == null ? null : client.player);
			return;
		}
		// A hit: keep the flick angle for the hold time and let the attack-packet go out.
		Module m = Modules.get(Modules.HIT_FLICK);
		long delay = m == null ? 0L : Math.max(0L, Math.round(num(m, "flick_delay")));
		flickUntilNanos = System.nanoTime() + Math.max(MIN_HOLD_NANOS, delay * 1_000_000L);
	}

	/** Called once per rendered frame. Puts the view back after a flick. */
	public static void onFrame(MinecraftClient client) {
		if (!flickActive) return;
		Module m = Modules.get(Modules.HIT_FLICK);
		if (client == null || client.player == null || m == null || !m.isEnabled()
				|| System.nanoTime() >= flickUntilNanos) {
			restore(client == null ? null : client.player);
		}
	}

	/** Called once per client tick as a fallback restore when no frame is drawn. */
	public static void onTick(MinecraftClient client) {
		onFrame(client);
	}

	/** Drops an active flick and stops packet holding (used when the module turns off). */
	public static void reset() {
		if (blinkStarted) {
			blinkStarted = false;
			Blink.cancel();
		}
		flickActive = false;
		flickUntilNanos = 0L;
	}

	private static void restore(ClientPlayerEntity p) {
		if (!flickActive) return;
		flickActive = false;
		if (blinkStarted) {
			blinkStarted = false;
			Blink.cancel();
		}
		if (p == null) return;
		// Put the camera back. lastYaw and lastPitch stay as the game left them after
		// the flick packet, so the next tick sends the way back as a normal rotation packet.
		p.setYaw(savedYaw);
		p.setPitch(savedPitch);
	}

	private static double normalize(double angle) {
		double a = angle % 360.0;
		if (a < 0) a += 360.0;
		return a;
	}

	private static Entity crosshairTarget(MinecraftClient client, ClientPlayerEntity p, Module m) {
		if (!(client.crosshairTarget instanceof EntityHitResult hit)) return null;
		Entity e = hit.getEntity();
		if (e == null || e == p || e.isRemoved() || !e.isAlive()) return null;
		if (!(e instanceof LivingEntity living)) return null;
		if (e instanceof PlayerEntity targetPlayer) {
			if (!bool(m, "target_players")) return null;
			if (targetPlayer.isSpectator() || targetPlayer.isCreative()) return null;
		} else if (e instanceof HostileEntity || e instanceof SlimeEntity) {
			if (!bool(m, "target_mobs")) return null;
		} else if (e instanceof AnimalEntity) {
			if (!bool(m, "target_animals")) return null;
		} else {
			return null;
		}
		if (bool(m, "ignore_invisible") && e.isInvisible()) return null;
		if (bool(m, "ignore_naked") && isNaked(living)) return null;
		if (bool(m, "ignore_behind_walls") && !p.canSee(e)) return null;
		return e;
	}

	private static boolean isNaked(LivingEntity entity) {
		return entity.getEquippedStack(EquipmentSlot.HEAD).isEmpty()
				&& entity.getEquippedStack(EquipmentSlot.CHEST).isEmpty()
				&& entity.getEquippedStack(EquipmentSlot.LEGS).isEmpty()
				&& entity.getEquippedStack(EquipmentSlot.FEET).isEmpty();
	}

	private static boolean bool(Module m, String id) {
		Option o = m.getOption(id);
		return o != null && o.isEnabled();
	}

	private static double num(Module m, String id) {
		Option o = m.getOption(id);
		return o == null ? 0 : o.getValue();
	}

	private static String text(Module m, String id) {
		Option o = m.getOption(id);
		return o == null ? "" : o.getText();
	}
}
