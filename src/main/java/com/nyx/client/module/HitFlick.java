package com.nyx.client.module;

import java.util.Random;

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
 * HitFlick: turns the real camera away for a moment when you attack, then turns
 * it back onto the target. Works for manual clicks and for generated clicks
 * (AutoClicker, Triggerbot, AutoMace) because all of them go through
 * MinecraftClient.doAttack.
 *
 * beforeAttack runs at the HEAD of doAttack: it rolls the chance and turns the
 * camera yaw by the Angle. The attack packet goes out right after that, while
 * the server still knows the old look that points at the target, so the hitbox
 * check passes. The game itself sends the flicked view in its normal movement
 * packet at the end of the tick. The view stays flicked for at least two client
 * ticks, then onFrame puts it back and the game sends the way back in its
 * normal movement packet.
 *
 * <p>1.21.11 note: MinecraftClient.doAttack() returns false for entity hits
 * (it only returns true when a block breaks). So afterAttack must not put the
 * view back when the return value is false. On 1.21.11 that would remove the
 * flick in the same call and the camera would never move. The flick is only
 * ended by the tick counter in onFrame / onTick.</p>
 *
 * <p>No movement packet is sent by this module, and lastYaw / lastPitch are
 * never set by hand, so the number of movement packets stays at the normal one
 * per tick and the timer check stays clean.</p>
 */
public final class HitFlick {
	private static final Random RANDOM = new Random();

	private static boolean flickActive = false;
	private static boolean blinkStarted = false;
	private static float savedYaw;
	private static float savedPitch;
	private static long flickTick = 0L;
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
		// Turn the real camera now. lastYaw and lastPitch are left alone, so the
		// game sends this look itself in its normal movement packet at the end of
		// the tick, after the attack packet.
		p.setYaw(savedYaw + (float) angle);

		flickActive = true;
		lastAttemptMillis = nowMs;
		flickTick = p.age;
		if (bool(m, "blink")) {
			Blink.begin();
			blinkStarted = true;
		}
	}

	/**
	 * Called after doAttack. Flushes Blink. The flick is kept on every attack:
	 * on 1.21.11 doAttack returns false for entity hits, so the return value
	 * must not drop the flick (that removed the camera turn at once). onFrame
	 * puts the view back after Flick Ticks.
	 */
	public static void afterAttack(MinecraftClient client, boolean attacked) {
		if (blinkStarted) {
			blinkStarted = false;
			Blink.flush();
		}
	}

	/** Called once per rendered frame. Puts the view back after a flick. */
	public static void onFrame(MinecraftClient client) {
		if (!flickActive) return;
		Module m = Modules.get(Modules.HIT_FLICK);
		ClientPlayerEntity p = client == null ? null : client.player;
		// Flick Ticks: how many client ticks the camera stays at the flick
		// angle. Longer holds keep the flicked look on the server for longer,
		// because the game keeps sending the flicked look in its movement
		// packets while the camera is turned.
		long holdTicks = m == null ? 2L : Math.max(1L, Math.round(num(m, "flick_ticks")));
		if (p == null || m == null || !m.isEnabled()
				|| p.age < flickTick || p.age >= flickTick + holdTicks) {
			restore(p);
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
		flickTick = 0L;
	}

	private static void restore(ClientPlayerEntity p) {
		if (!flickActive) return;
		flickActive = false;
		if (blinkStarted) {
			blinkStarted = false;
			Blink.cancel();
		}
		if (p == null) return;
		// Put the camera back. lastYaw and lastPitch stay as the game left them,
		// so the game sends the way back in its normal movement packet.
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
