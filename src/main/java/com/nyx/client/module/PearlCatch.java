package com.nyx.client.module;

import com.nyx.client.NyxClient;
import com.nyx.client.mixin.MouseAccessor;
import com.nyx.client.notify.NotificationManager;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.input.MouseInput;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.projectile.thrown.EnderPearlEntity;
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
 * PearlCatch: throws an ender pearl and a wind charge so the pearl catches the
 * wind charge in the air and gets redirected.
 *
 * <p>Press the module bind while PearlCatch is on. It saves your slot, picks the
 * pearl slot and throws, waits Charge Delay ticks, then aims the wind charge at
 * the real pearl in the air and throws. Because it tracks the real pearl, a
 * throw that goes a little to the side still gets caught. When the wind charge
 * is out, PearlCatch restores your slot and turns itself off. Nothing is
 * thrown when no intercept is likely.</p>
 *
 * <p>Every throw is a normal right click through the vanilla mouse handler.
 * The aim turns your real view, or snaps and restores it when Silent Aim is on.</p>
 */
public final class PearlCatch {
	private enum Phase {
		IDLE, PEARL, CHARGE, AIM, DONE
	}

	private static final double PEARL_SPEED = 1.5;
	private static final double PEARL_DRAG = 0.97;
	private static final double PEARL_GRAVITY = 0.03;
	private static final double WIND_SPEED = 1.5;
	private static final double WIND_DRAG = 0.95;
	private static final int MAX_TICKS = 45;
	private static final float UPWARD_PITCH = -89.5f;
	private static final double MIN_RATE = 4.0;
	private static final double MAX_RATE = 30.0;

	private static Phase phase = Phase.IDLE;
	private static long phaseStart = -1L;
	private static int savedSlot = -1;
	private static int pearlSlot = -1;
	private static int chargeSlot = -1;
	private static float pearlTargetYaw;
	private static ClientPlayerEntity lastPlayer = null;
	private static net.minecraft.client.world.ClientWorld lastWorld = null;
	private static EnderPearlEntity trackedPearl = null;
	private static long lastFailMillis = 0L;
	private static long lastAimFrameNanos = 0L;

	// Silent Aim state
	private static boolean silentSaved = false;
	private static float silentYaw;
	private static float silentPitch;
	private static long silentRestoreNanos = 0L;

	private PearlCatch() {
	}

	/** Array list value: PEARL, CHARGE, AIM or DONE while the sequence runs. */
	public static String stateText() {
		return switch (phase) {
			case PEARL -> "PEARL";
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
		Vec3d eye = p.getEyePos();
		Vec3d pearlVel = upward ? new Vec3d(0, PEARL_SPEED, 0) : lookVector(p).multiply(PEARL_SPEED);
		if (!canCatch(client, p, eye, eye, pearlVel, delay)) {
			notifyFail(m, "CATCH UNLIKELY");
			return;
		}
		savedSlot = p.getInventory().getSelectedSlot();
		lastPlayer = p;
		lastWorld = client.world;
		trackedPearl = null;
		phaseStart = p.age;
		if (upward) {
			phase = Phase.PEARL;
			pearlTargetYaw = p.getYaw();
		} else {
			throwPearl(client, p, m);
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
			case PEARL -> {
				if (silent(m)) {
					snap(p, pearlTargetYaw, UPWARD_PITCH);
					throwPearl(client, p, m);
				} else {
					ease(p, m, pearlTargetYaw, UPWARD_PITCH);
					if (Math.abs(MathHelper.wrapDegrees(pearlTargetYaw - p.getYaw())) <= 1.5f
							&& Math.abs(UPWARD_PITCH - p.getPitch()) <= 1.5f) {
						throwPearl(client, p, m);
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
				EnderPearlEntity pearl = findPearl(client, p);
				if (pearl == null) {
					if (tick > phaseStart + 12L) fail(client, p, m, "PEARL LOST");
					return;
				}
				float[] aim = solveIntercept(client, p, pearl);
				if (aim == null) {
					fail(client, p, m, "CATCH UNLIKELY");
					return;
				}
				if (silent(m)) {
					snap(p, aim[0], aim[1]);
					throwCharge(client, p, m);
				} else {
					ease(p, m, aim[0], aim[1]);
					if (Math.abs(MathHelper.wrapDegrees(aim[0] - p.getYaw())) <= 1.5f
							&& Math.abs(aim[1] - p.getPitch()) <= 1.5f) {
						throwCharge(client, p, m);
					} else if (tick > phaseStart + 30L) {
						fail(client, p, m, "NO CATCH");
					}
				}
			}
			case DONE -> {
				if (tick >= phaseStart + 4L) {
					restoreSlot(p);
					m.setEnabled(false);
					NotificationManager.moduleToggle(m);
					NyxClient.saveAll();
					resetState();
				}
			}
			default -> {
			}
		}
	}

	/* ---------- sequence ---------- */

	private static void throwPearl(MinecraftClient client, ClientPlayerEntity p, Module m) {
		if (pearlSlot < 0 || pearlSlot > 8) {
			fail(client, p, m, "NO ENDER PEARL");
			return;
		}
		p.getInventory().setSelectedSlot(pearlSlot);
		clickUse(client);
		trackedPearl = null;
		int delay = Math.max(0, (int) Math.round(num(m, "charge_delay")));
		phaseStart = p.age + delay;
		phase = Phase.CHARGE;
	}

	private static void throwCharge(MinecraftClient client, ClientPlayerEntity p, Module m) {
		if (chargeSlot < 0 || chargeSlot > 8) {
			fail(client, p, m, "NO WIND CHARGE");
			return;
		}
		p.getInventory().setSelectedSlot(chargeSlot);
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
		trackedPearl = null;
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
	 * Finds the aim that puts the wind charge on the real pearl. The pearl path is
	 * simulated tick by tick from its current position and speed, so a pearl that
	 * went to the side is still caught. Returns { yaw, pitch } or null.
	 */
	private static float[] solveIntercept(MinecraftClient client, ClientPlayerEntity p, EnderPearlEntity pearl) {
		Vec3d eye = p.getEyePos();
		Vec3d pos = new Vec3d(pearl.getX(), pearl.getY(), pearl.getZ());
		Vec3d vel = pearl.getVelocity();
		for (int t = 1; t <= MAX_TICKS; t++) {
			vel = vel.multiply(PEARL_DRAG);
			vel = vel.add(0.0, -PEARL_GRAVITY, 0.0);
			pos = pos.add(vel);
			double reach = reachDistance(t);
			if (pos.squaredDistanceTo(eye) <= reach * reach && clearLine(client, p, eye, pos)) {
				return anglesTo(eye, pos);
			}
		}
		return null;
	}

	/** Rough check before the pearl is thrown: can a wind charge still reach the predicted pearl? */
	private static boolean canCatch(MinecraftClient client, ClientPlayerEntity p, Vec3d eye, Vec3d start,
			Vec3d vel, int delayTicks) {
		Vec3d pos = start;
		for (int t = 1; t <= MAX_TICKS; t++) {
			vel = vel.multiply(PEARL_DRAG);
			vel = vel.add(0.0, -PEARL_GRAVITY, 0.0);
			pos = pos.add(vel);
			int n = t - delayTicks;
			if (n < 1) continue;
			double reach = reachDistance(n);
			if (pos.squaredDistanceTo(eye) <= reach * reach && clearLine(client, p, eye, pos)) return true;
		}
		return false;
	}

	/** Max distance a wind charge covers in t ticks, with its drag. */
	private static double reachDistance(int ticks) {
		double total = 0.0;
		double v = WIND_SPEED;
		for (int i = 0; i < ticks; i++) {
			total += v;
			v *= WIND_DRAG;
		}
		return total;
	}

	private static boolean clearLine(MinecraftClient client, ClientPlayerEntity p, Vec3d from, Vec3d to) {
		HitResult hit = client.world.raycast(new RaycastContext(from, to,
				RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, p));
		return hit == null || hit.getType() == HitResult.Type.MISS;
	}

	private static float[] anglesTo(Vec3d eye, Vec3d point) {
		double dx = point.x - eye.x;
		double dy = point.y - eye.y;
		double dz = point.z - eye.z;
		double horizontal = Math.sqrt(dx * dx + dz * dz);
		float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
		float pitch = (float) MathHelper.clamp(-Math.toDegrees(Math.atan2(dy, horizontal)), -90.0, 90.0);
		return new float[] { yaw, pitch };
	}

	private static Vec3d lookVector(ClientPlayerEntity p) {
		double yaw = Math.toRadians(p.getYaw());
		double pitch = Math.toRadians(p.getPitch());
		return new Vec3d(-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch));
	}

	private static EnderPearlEntity findPearl(MinecraftClient client, ClientPlayerEntity p) {
		if (trackedPearl != null && trackedPearl.isAlive() && trackedPearl.getEntityWorld() == client.world) {
			return trackedPearl;
		}
		Box box = p.getBoundingBox().expand(48.0, 48.0, 48.0);
		EnderPearlEntity best = null;
		double bestDist = Double.MAX_VALUE;
		for (EnderPearlEntity e : client.world.getEntitiesByClass(EnderPearlEntity.class, box, e -> e.isAlive())) {
			double d = e.squaredDistanceTo(p);
			if (d < bestDist) {
				bestDist = d;
				best = e;
			}
		}
		trackedPearl = best;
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
