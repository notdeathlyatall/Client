package com.nyx.client.module;

import java.util.Locale;

import com.nyx.client.mixin.KeyBindingAccessor;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.Window;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import org.lwjgl.glfw.GLFW;

/**
 * Free Cam: while the module is on, the camera leaves your body. The movement
 * keys, Space and Shift move the camera and the mouse turns it. Your body stays
 * where it is: the movement keys are reported as not pressed, and the mouse look
 * goes to the camera, not to your body. Attacks and item use are blocked while
 * the camera is away from your body.
 */
public final class FreeCam {
	private static final double MAX_DISTANCE = 64.0;

	private static boolean active = false;
	private static Vec3d pos = Vec3d.ZERO;
	private static float camYaw = 0f;
	private static float camPitch = 0f;
	private static long lastFrameNanos = 0L;

	private FreeCam() {
	}

	public static boolean isActive() {
		return active;
	}

	/** Array list value: distance from your body to the camera, for example "4.2m". */
	public static String distanceText() {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (!active || mc == null || mc.player == null) return "";
		return String.format(Locale.ROOT, "%.1fm", pos.distanceTo(mc.player.getEntityPos()));
	}

	/** Called once per rendered frame from the frame mixin. */
	public static void onFrame(MinecraftClient client) {
		Module m = Modules.get(Modules.FREE_CAM);
		if (m == null || !m.isEnabled() || client == null || client.player == null || client.world == null) {
			active = false;
			lastFrameNanos = 0L;
			return;
		}
		ClientPlayerEntity p = client.player;
		long now = System.nanoTime();
		double dt = lastFrameNanos == 0L ? 0.016 : (now - lastFrameNanos) / 1_000_000_000.0;
		lastFrameNanos = now;
		dt = Math.max(0.0, Math.min(0.1, dt));
		if (!active) {
			active = true;
			pos = p.getEyePos();
			camYaw = p.getYaw();
			camPitch = p.getPitch();
			dt = 0.0;
		}
		if (client.currentScreen != null || client.getOverlay() != null || !client.isWindowFocused()) return;
		Window window = client.getWindow();
		if (window == null) return;
		double speed = Math.max(1.0, num(m, "speed"));
		double dist = speed * dt;
		if (dist <= 0.0) return;

		double yawRad = Math.toRadians(camYaw);
		double pitchRad = Math.toRadians(camPitch);
		double fx = -Math.sin(yawRad) * Math.cos(pitchRad);
		double fy = -Math.sin(pitchRad);
		double fz = Math.cos(yawRad) * Math.cos(pitchRad);
		double rx = -Math.cos(yawRad);
		double rz = -Math.sin(yawRad);
		double dx = 0, dy = 0, dz = 0;
		if (keyDown(window, client.options.forwardKey)) {
			dx += fx;
			dy += fy;
			dz += fz;
		}
		if (keyDown(window, client.options.backKey)) {
			dx -= fx;
			dy -= fy;
			dz -= fz;
		}
		if (keyDown(window, client.options.leftKey)) {
			dx -= rx;
			dz -= rz;
		}
		if (keyDown(window, client.options.rightKey)) {
			dx += rx;
			dz += rz;
		}
		if (keyDown(window, client.options.jumpKey)) dy += 1.0;
		if (keyDown(window, client.options.sneakKey)) dy -= 1.0;
		double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
		if (len > 0.0001) {
			pos = pos.add(dx / len * dist, dy / len * dist, dz / len * dist);
		}
		Vec3d eye = p.getEyePos();
		if (pos.distanceTo(eye) > MAX_DISTANCE) {
			Vec3d dir = pos.subtract(eye).normalize();
			pos = eye.add(dir.multiply(MAX_DISTANCE));
		}
	}

	/** Takes a mouse look for the camera. Returns true when the look was used here. */
	public static boolean captureLook(Entity self, double deltaX, double deltaY) {
		if (!active || self == null || self != MinecraftClient.getInstance().player) return false;
		camYaw += (float) (deltaX * 0.15);
		camPitch = MathHelper.clamp(camPitch + (float) (deltaY * 0.15), -90.0f, 90.0f);
		return true;
	}

	/** True when Free Cam must set the camera this frame. */
	public static boolean overrideCamera(ClientPlayerEntity p) {
		return active && p != null && p == MinecraftClient.getInstance().player;
	}

	/** Camera position for Free Cam, applied by CameraMixin. */
	public static Vec3d cameraPos() {
		return pos;
	}

	/** Camera yaw for Free Cam, applied by CameraMixin. */
	public static float cameraYaw() {
		return camYaw;
	}

	/** Camera pitch for Free Cam, applied by CameraMixin. */
	public static float cameraPitch() {
		return camPitch;
	}

	/** True for the body movement keys while the camera moves instead of the body. */
	public static boolean isBindingSuppressed(KeyBinding binding) {
		if (!active || binding == null) return false;
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc == null || mc.options == null) return false;
		return binding == mc.options.forwardKey || binding == mc.options.backKey
				|| binding == mc.options.leftKey || binding == mc.options.rightKey
				|| binding == mc.options.jumpKey || binding == mc.options.sneakKey
				|| binding == mc.options.sprintKey;
	}

	private static boolean keyDown(Window window, KeyBinding binding) {
		if (binding == null) return false;
		InputUtil.Key key = ((KeyBindingAccessor) binding).nyx$getBoundKey();
		if (key == null) return false;
		if (key.getCategory() == InputUtil.Type.MOUSE) {
			return GLFW.glfwGetMouseButton(window.getHandle(), key.getCode()) == GLFW.GLFW_PRESS;
		}
		return InputUtil.isKeyPressed(window, key.getCode());
	}

	private static double num(Module m, String id) {
		Option o = m.getOption(id);
		return o == null ? 0 : o.getValue();
	}
}
