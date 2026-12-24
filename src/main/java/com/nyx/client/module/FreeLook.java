package com.nyx.client.module;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;

/**
 * Free Look: while the module is on, the mouse turns only the camera. Your body
 * keeps the look it had when Free Look was turned on, and your movement still
 * follows the body.
 *
 * <p>The mouse look is taken from the look handler before the player turns, and
 * goes into the camera angles of this module. The camera mixin paints those
 * angles on the camera. Your real yaw and pitch never change, so the server sees
 * the same look as before.</p>
 */
public final class FreeLook {
	private static boolean active = false;
	private static float camYaw = 0f;
	private static float camPitch = 0f;

	private FreeLook() {
	}

	/** Array list value: ACTIVE while the module runs. */
	public static String activeText() {
		return active ? "ACTIVE" : "";
	}

	/** Called once per rendered frame from the frame mixin. */
	public static void onFrame(MinecraftClient client) {
		Module m = Modules.get(Modules.FREE_LOOK);
		boolean on = m != null && m.isEnabled() && client != null && client.player != null
				&& client.world != null && client.player.isAlive();
		if (!on) {
			active = false;
			return;
		}
		if (!active) {
			camYaw = client.player.getYaw();
			camPitch = client.player.getPitch();
		}
		active = true;
	}

	/** Takes a mouse look for the camera. Returns true when the look was used here. */
	public static boolean captureLook(Entity self, double deltaX, double deltaY) {
		if (!active || self == null || self != MinecraftClient.getInstance().player) return false;
		if (FreeCam.isActive()) return false;
		camYaw += (float) (deltaX * 0.15);
		camPitch = MathHelper.clamp(camPitch + (float) (deltaY * 0.15), -90.0f, 90.0f);
		return true;
	}

	/** True when Free Look must set the camera rotation this frame. */
	public static boolean overrideCamera(ClientPlayerEntity p) {
		if (!active || p == null || p != MinecraftClient.getInstance().player) return false;
		return !FreeCam.isActive();
	}

	/** Camera yaw for Free Look, applied by CameraMixin. */
	public static float cameraYaw() {
		return camYaw;
	}

	/** Camera pitch for Free Look, applied by CameraMixin. */
	public static float cameraPitch() {
		return camPitch;
	}
}
