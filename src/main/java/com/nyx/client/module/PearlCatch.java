package com.nyx.client.module;

import com.nyx.client.mixin.MouseAccessor;
import com.nyx.client.notify.NotificationManager;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.input.MouseInput;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.projectile.WindChargeEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import org.lwjgl.glfw.GLFW;

/**
 * PearlCatch: throws a wind charge and an ender pearl so the pearl catches the
 * wind charge in the air and gets redirected.
 *
 * <p>Press the module bind while PearlCatch is on. It saves your slot, picks
 * the wind charge slot and throws, waits Charge Delay ticks, then aims the
 * pearl at the real wind charge in the air and throws. Because it tracks the
 * real wind charge, a throw that goes a little to the side still gets caught.
 * The wind charge is slower than the pearl (drag 0.95 against 0.99), so the
 * pearl catches up to it. The catch is computed from the real game physics:</p>
 *
 * <ul>
 * <li>pearl: gravity 0.03, drag 0.99, speed 1.5</li>
 * <li>wind charge: no gravity, drag 0.95, speed 1.5</li>
 * </ul>
 *
 * <p>When the pearl is out, PearlCatch restores your slot and goes back to
 * idle, but it stays on like SpearLunge. Press the bind again to run it again.
 * Nothing is thrown when no catch is likely.</p>
 *
 * <p>Every throw is a normal right click through the vanilla mouse handler.
 * The aim turns your real view, or snaps and restores it when Silent Aim is on.</p>
 */
public final class PearlCatch {
	private enum Phase {
		IDLE, WIND, CHARGE, AIM, DONE
	}

	private static final double PEARL_SPEED = 1.5;
	private static final double PEARL_DRAG = 0.99;
	private static final double PEARL_GRAVITY = 0.03;
	private static final double WIND_SPEED = 1.5;
	private static final double WIND_DRAG = 0.95;
	/** Gravity drop after j pearl ticks, per unit of no vertical speed. */
	private static final double PEARL_GRAVITY_TERM = PEARL_GRAVITY * PEARL_DRAG / (1.0 - PEARL_DRAG);
	/** Longest pearl flight we look at, in ticks. Upward catches need about 40. */
	private static final int MAX_PEARL_TICKS = 80;
	/** Largest miss distance along the pearl line that we still accept, in blocks. */
	private static final double CATCH_MARGIN = 0.7;
	private static final float UPWARD_PITCH = -89.5f;
	private static final double MIN_RATE = 4.0;
	private static final double MAX_RATE = 30.0;

	private static Phase phase = Phase.IDLE;
	private static long phaseStart = -1L;
	private static int savedSlot = -1;
	private static int pearlSlot = -1;
	private static int chargeSlot = -1;
	private static float windTargetYaw;
	private static Vec3d windPos0 = null;
	private static Vec3d windVel0 = null;
	private static int windThrowAge = 0;
	private static ClientPlayerEntity lastPlayer = null;
	private static net.minecraft.client.world.ClientWorld lastWorld = null;
	private static WindChargeEntity trackedWind = null;
	private static long lastFailMillis = 0L;
	private static long lastAimFrameNanos = 0L;

	// Silent Aim state
	private static boolean silentSaved = false;
	private static float silentYaw;
	private static float silentPitch;
	private static long silentRestoreNanos = 0L;

	private PearlCatch() {
	}

	/** Array list value: WIND, CHARGE, AIM or DONE while the sequence runs. */
	public static String stateText() {
		return switch (phase) {
			case WIND -> "WIND";
			case CHARGE -> "CHARGE";
			case AIM -> "AIM";
			case DONE -> "DONE";
			default -> "";
		};
	}

	/** Starts the sequence. Called when the module bind is pressed while PearlCatch is on. */
	public static void trigger(MinecraftClient client) {
		Module m = Modules.get(Modules.PEARL_CATCH);
		if (m == null || !m.isEnabled() || phase != Phase.IDLE || client == null || client.player == null
				|| client.world == null || client.interactionManager == null
				|| client.currentScreen != null || client.getOverlay() != null || !client.isWindowFocused()
				|| !client.player.isAlive() || client.player.isSpectator()) {
			return;
		}
		ClientPlayerEntity p = client.player;
		pearlSlot = findSlot(p, Items.ENDER_PEARL);
		chargeSlot = findSlot(p, Items.WIND_CHARGE);
		if (pearlSlot < 0) {
			notifyFail(m, "NO ENDER PEARL");
			return;
		}
		if (chargeSlot < 0) {
			notifyFail(m, "NO WIND CHARGE");
			return;
		}
		boolean upward = "UPWARD".equals(mode(m, "aim_mode"));
		int delay = Math.max(0, (int) Math.round(num(m, "charge_delay")));
		Vec3d windDir = upward
				? directionFromAngles(p.getYaw(), UPWARD_PITCH)
				: lookVector(p);
		Vec3d windStart = new Vec3d(p.getX(), p.getEyeY(), p.getZ());
		Vec3d windVel = windDir.multiply(WIND_SPEED).add(shooterMovement(p));
		if (!canCatch(client, p, windStart, windVel, delay)) {
			notifyFail(m, "CATCH UNLIKELY");
			return;
		}
		savedSlot = p.getInventory().getSelectedSlot();
		lastPlayer = p;
		lastWorld = client.world;
		trackedWind = null;
		phaseStart = p.age;
		if (upward) {
			windTargetYaw = p.getYaw();
			phase = Phase.WIND;
		} else {
			throwWind(client, p, m, windDir);
		}
	}

	/** Called once per rendered frame from the frame mixin. */
	public static void onFrame(MinecraftClient client) {
		Module m = Modules.get(Modules.PEARL_CATCH);
		if (m == null || !m.isEnabled() || client == null || client.player == null || client.world == null
				|| client.interactionManager == null || client.currentScreen != null || client.getOverlay() != null
				|| !client.isWindowFocused() || !client.player.isAlive() || client.player.isSpectator()) {
			if (phase != Phase.IDLE) stop(client, null);
			return;
		}
		ClientPlayerEntity p = client.player;
		if (p != lastPlayer || client.world != lastWorld) {
			stop(client, null);
			lastPlayer = p;
			lastWorld = client.world;
		}
		// Put the old view back after a silent aim throw.
		if (silentSaved && System.nanoTime() >= silentRestoreNanos) {
			p.setYaw(silentYaw);
			p.setPitch(silentPitch);
			silentSaved = false;
		}
		if (phase == Phase.IDLE) return;
		long tick = p.age;
		switch (phase) {
			case WIND -> {
				if (silent(m)) {
					snap(p, windTargetYaw, UPWARD_PITCH);
					throwWind(client, p, m, lookVector(p));
				} else {
					ease(p, m, windTargetYaw, UPWARD_PITCH);
					if (Math.abs(MathHelper.wrapDegrees(windTargetYaw - p.getYaw())) <= 1.5f
							&& Math.abs(UPWARD_PITCH - p.getPitch()) <= 1.5f) {
						throwWind(client, p, m, lookVector(p));
					} else if (tick > phaseStart + 20L) {
						fail(client, p, m, "THROW FAILED");
					}
				}
			}
			case CHARGE -> {
				if (tick >= phaseStart) {
					phase = Phase.AIM;
					phaseStart = tick;
				}
			}
			case AIM -> {
				Vec3d[] wind = currentWindState(client, p);
				if (wind == null) {
					if (tick > phaseStart + 8L) fail(client, p, m, "WIND CHARGE LOST");
					return;
				}
				float[] aim = solvePearlAim(client, p, wind[0], wind[1]);
				if (aim == null) {
					if (tick > phaseStart + 6L) fail(client, p, m, "CATCH UNLIKELY");
					return;
				}
				if (silent(m)) {
					snap(p, aim[0], aim[1]);
					throwPearl(client, p, m);
				} else {
					ease(p, m, aim[0], aim[1]);
					if (Math.abs(MathHelper.wrapDegrees(aim[0] - p.getYaw())) <= 1.5f
							&& Math.abs(aim[1] - p.getPitch()) <= 1.5f) {
						throwPearl(client, p, m);
					} else if (tick > phaseStart + 30L) {
						fail(client, p, m, "NO CATCH");
					}
				}
			}
			case DONE -> {
				if (tick >= phaseStart + 4L) {
					restoreSlot(p);
					resetState();
				}
			}
			default -> {
			}
		}
	}

	/* ---------- sequence ---------- */

	private static void throwWind(MinecraftClient client, ClientPlayerEntity p, Module m, Vec3d dir) {
		if (chargeSlot < 0 || chargeSlot > 8) {
			fail(client, p, m, "NO WIND CHARGE");
			return;
		}
		p.getInventory().setSelectedSlot(chargeSlot);
		windPos0 = new Vec3d(p.getX(), p.getEyeY(), p.getZ());
		windVel0 = dir.normalize().multiply(WIND_SPEED).add(shooterMovement(p));
		windThrowAge = p.age;
		trackedWind = null;
		clickUse(client);
		int delay = Math.max(0, (int) Math.round(num(m, "charge_delay")));
		phase = Phase.CHARGE;
		phaseStart = p.age + delay;
	}

	private static void throwPearl(MinecraftClient client, ClientPlayerEntity p, Module m) {
		if (pearlSlot < 0 || pearlSlot > 8) {
			fail(client, p, m, "NO ENDER PEARL");
			return;
		}
		p.getInventory().setSelectedSlot(pearlSlot);
		clickUse(client);
		phase = Phase.DONE;
		phaseStart = p.age;
	}

	private static void fail(MinecraftClient client, ClientPlayerEntity p, Module m, String message) {
		notifyFail(m, message);
		if (p != null) restoreSlot(p);
		stop(client, p);
	}

	/** Ends the sequence: put the slot and the view back, then clear all state. */
	private static void stop(MinecraftClient client, ClientPlayerEntity p) {
		ClientPlayerEntity pl = p != null ? p : (client == null ? null : client.player);
		if (pl != null) {
			restoreSlot(pl);
			if (silentSaved) {
				pl.setYaw(silentYaw);
				pl.setPitch(silentPitch);
				silentSaved = false;
			}
		}
		resetState();
	}

	private static void restoreSlot(ClientPlayerEntity p) {
		if (savedSlot >= 0 && savedSlot <= 8) {
			p.getInventory().setSelectedSlot(savedSlot);
		}
	}

	private static void resetState() {
		phase = Phase.IDLE;
		phaseStart = -1L;
		savedSlot = -1;
		pearlSlot = -1;
		chargeSlot = -1;
		windPos0 = null;
		windVel0 = null;
		windThrowAge = 0;
		trackedWind = null;
		silentSaved = false;
		silentRestoreNanos = 0L;
		lastAimFrameNanos = 0L;
	}

	/* ---------- aim ---------- */

	private static void snap(ClientPlayerEntity p, float yaw, float pitch) {
		if (!silentSaved) {
			silentYaw = p.getYaw();
			silentPitch = p.getPitch();
			silentSaved = true;
		}
		silentRestoreNanos = System.nanoTime() + 110_000_000L;
		p.setYaw(yaw);
		p.setPitch(pitch);
	}

	private static void ease(ClientPlayerEntity p, Module m, float targetYaw, float targetPitch) {
		float fraction = easeFraction(m);
		if (fraction <= 0.0f) return;
		float yawDelta = MathHelper.wrapDegrees(targetYaw - p.getYaw());
		float pitchDelta = (float) MathHelper.wrapDegrees(targetPitch - p.getPitch());
		p.setYaw(p.getYaw() + yawDelta * fraction);
		p.setPitch(MathHelper.clamp(p.getPitch() + pitchDelta * fraction, -90.0f, 90.0f));
	}

	private static float easeFraction(Module m) {
		long now = System.nanoTime();
		double frameTime = lastAimFrameNanos == 0L ? 0.016 : (now - lastAimFrameNanos) / 1_000_000_000.0;
		lastAimFrameNanos = now;
		frameTime = MathHelper.clamp(frameTime, 0.001, 0.1);
		double speed = MathHelper.clamp(num(m, "aim_speed"), 1.0, 100.0);
		double curved = Math.pow(speed / 100.0, 0.85);
		double rate = MIN_RATE + curved * (MAX_RATE - MIN_RATE);
		return (float) Math.max(0.0, Math.min(1.0, 1.0 - Math.exp(-rate * frameTime)));
	}

	/* ---------- physics ---------- */

	/**
	 * Rough check before the wind charge is thrown: can a pearl thrown after
	 * Charge Delay ticks still catch the predicted wind charge? Uses the same
	 * physics and solver as the real throw.
	 */
	private static boolean canCatch(MinecraftClient client, ClientPlayerEntity p, Vec3d windStart, Vec3d windVel,
			int delayTicks) {
		Vec3d pos = windStart;
		Vec3d vel = windVel;
		for (int i = 0; i < delayTicks; i++) {
			vel = vel.multiply(WIND_DRAG);
			Vec3d next = pos.add(vel);
			if (!clearLine(client, p, pos, next)) return false;
			pos = next;
		}
		return solvePearlAim(client, p, pos, vel) != null;
	}

	/**
	 * Finds the view that puts the pearl on the wind charge. The pearl leaves
	 * (x, eyeY - 0.1, z) with speed 1.5 in the aim direction plus your own
	 * movement, and drags 0.99 with gravity 0.03 after every tick. The wind
	 * charge drags 0.95 with no gravity. The pearl sweep of tick j covers the
	 * distance range from its reach at j-1 ticks to its reach at j ticks, so a
	 * wind charge inside that range is hit during tick j. Returns { yaw, pitch }
	 * or null when no catch is likely.
	 */
	private static float[] solvePearlAim(MinecraftClient client, ClientPlayerEntity p, Vec3d windPos, Vec3d windVel) {
		Vec3d spawn = new Vec3d(p.getX(), p.getEyeY() - 0.1, p.getZ());
		Vec3d move = shooterMovement(p);
		Vec3d wPos = windPos;
		Vec3d wVel = windVel;
		float[] best = null;
		double bestErr = Double.MAX_VALUE;
		for (int j = 1; j <= MAX_PEARL_TICKS; j++) {
			wVel = wVel.multiply(WIND_DRAG);
			Vec3d prev = wPos;
			wPos = wPos.add(wVel);
			if (!clearLine(client, p, prev, wPos)) break;
			double s = pearlScale(j);
			double sPrev = pearlScale(j - 1);
			double reach = PEARL_SPEED * s;
			double reachPrev = PEARL_SPEED * sPrev;
			Vec3d center = spawn.add(move.multiply(s)).add(0.0, pearlDrop(j), 0.0);
			Vec3d delta = wPos.subtract(center);
			double d = delta.length();
			if (d < 1e-4) continue;
			double err;
			if (d > reach) {
				err = d - reach;
			} else if (d < reachPrev) {
				err = reachPrev - d;
			} else {
				err = 0.0;
			}
			if (err < bestErr - 1e-9) {
				if (!clearLine(client, p, spawn, wPos)) continue;
				bestErr = err;
				best = anglesFromDir(delta.multiply(1.0 / d));
				if (bestErr <= 0.05) break;
			}
		}
		return bestErr <= CATCH_MARGIN ? best : null;
	}

	/** Sum of 0.99^k for k = 1..j: the pearl distance per unit of start speed after j ticks. */
	private static double pearlScale(int j) {
		return PEARL_DRAG * (1.0 - Math.pow(PEARL_DRAG, j)) / (1.0 - PEARL_DRAG);
	}

	/** Gravity drop of the pearl after j ticks, without vertical start speed. */
	private static double pearlDrop(int j) {
		return -PEARL_GRAVITY_TERM * (j - pearlScale(j));
	}

	/** The movement the game adds to a thrown projectile: your own movement, no Y while on ground. */
	private static Vec3d shooterMovement(ClientPlayerEntity p) {
		Vec3d v = p.getVelocity();
		return new Vec3d(v.x, p.isOnGround() ? 0.0 : v.y, v.z);
	}

	private static boolean clearLine(MinecraftClient client, ClientPlayerEntity p, Vec3d from, Vec3d to) {
		HitResult hit = client.world.raycast(new RaycastContext(from, to,
				RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, p));
		return hit == null || hit.getType() == HitResult.Type.MISS;
	}

	private static float[] anglesFromDir(Vec3d dir) {
		double horizontal = Math.sqrt(dir.x * dir.x + dir.z * dir.z);
		float yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
		float pitch = (float) MathHelper.clamp(-Math.toDegrees(Math.atan2(dir.y, horizontal)), -90.0, 90.0);
		return new float[] { yaw, pitch };
	}

	private static Vec3d directionFromAngles(float yawDeg, float pitchDeg) {
		double yaw = Math.toRadians(yawDeg);
		double pitch = Math.toRadians(pitchDeg);
		return new Vec3d(-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch));
	}

	private static Vec3d lookVector(ClientPlayerEntity p) {
		return directionFromAngles(p.getYaw(), p.getPitch());
	}

	/**
	 * Position and speed of the wind charge now. The real client entity is used
	 * when it has arrived from the server; until then (and as a fallback) the
	 * throw is simulated from the saved start state.
	 */
	private static Vec3d[] currentWindState(MinecraftClient client, ClientPlayerEntity p) {
		if (trackedWind != null && trackedWind.isAlive() && trackedWind.getEntityWorld() == client.world) {
			return new Vec3d[] {
					new Vec3d(trackedWind.getX(), trackedWind.getY(), trackedWind.getZ()),
					trackedWind.getVelocity() };
		}
		if (windPos0 == null || windVel0 == null) return null;
		int elapsed = Math.max(0, p.age - windThrowAge);
		if (elapsed > 120) return null;
		Vec3d pos = windPos0;
		Vec3d vel = windVel0;
		for (int i = 0; i < elapsed; i++) {
			vel = vel.multiply(WIND_DRAG);
			pos = pos.add(vel);
		}
		WindChargeEntity found = findWind(client, pos);
		if (found != null) {
			trackedWind = found;
			return new Vec3d[] { new Vec3d(found.getX(), found.getY(), found.getZ()), found.getVelocity() };
		}
		return new Vec3d[] { pos, vel };
	}

	private static WindChargeEntity findWind(MinecraftClient client, Vec3d near) {
		Box box = new Box(near.x - 8.0, near.y - 8.0, near.z - 8.0, near.x + 8.0, near.y + 8.0, near.z + 8.0);
		WindChargeEntity best = null;
		double bestDist = Double.MAX_VALUE;
		for (WindChargeEntity e : client.world.getEntitiesByClass(WindChargeEntity.class, box, e -> e.isAlive())) {
			double d = e.squaredDistanceTo(near.x, near.y, near.z);
			if (d < bestDist) {
				bestDist = d;
				best = e;
			}
		}
		return best;
	}

	/* ---------- helpers ---------- */

	private static int findSlot(ClientPlayerEntity p, Item item) {
		for (int i = 0; i < 9; i++) {
			ItemStack stack = p.getInventory().getStack(i);
			if (stack != null && !stack.isEmpty() && stack.getItem() == item) return i;
		}
		return -1;
	}

	/** One normal right-button press and release through the vanilla mouse handler. */
	private static void clickUse(MinecraftClient client) {
		MouseAccessor accessor = (MouseAccessor) client.mouse;
		long handle = client.getWindow().getHandle();
		MouseInput input = new MouseInput(GLFW.GLFW_MOUSE_BUTTON_RIGHT, 0);
		accessor.nyx$onMouseButton(handle, input, GLFW.GLFW_PRESS);
		accessor.nyx$onMouseButton(handle, input, GLFW.GLFW_RELEASE);
	}

	private static void notifyFail(Module m, String message) {
		if (!bool(m, "notifications")) return;
		long now = System.currentTimeMillis();
		if (now - lastFailMillis < 1000L) return;
		lastFailMillis = now;
		NotificationManager.warn("PEARLCATCH", message);
	}

	private static boolean silent(Module m) {
		return bool(m, "silent_aim");
	}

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
}
