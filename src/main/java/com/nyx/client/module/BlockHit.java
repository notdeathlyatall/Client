package com.nyx.client.module;

import java.util.Random;

import com.nyx.client.friends.FriendsManager;
import com.nyx.client.mixin.MouseAccessor;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.input.MouseInput;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.Registries;
import net.minecraft.util.math.Vec3d;

import org.lwjgl.glfw.GLFW;

/**
 * BlockHit: automatically raises a sword block for a short moment.
 * Works with real clicks and with AutoClicker clicks (both go through doAttack).
 *
 * MODES
 *  MANUAL  - every successful attack has a chance to trigger a block hit.
 *  PREDICT - blocks before a nearby target's swing lands, gated by hurt time + ping.
 *  AUTO    - legacy behaviour: blocks on each attack, holds the block longer with Lag.
 *
 * The block is a normal right-button press/release handed to the vanilla mouse handler,
 * so the game sends regular use-item packets. No custom packets are made up.
 */
public final class BlockHit {
	private static final Random random = new Random();
	private static boolean blocking = false;
	private static long blockUntil = 0;
	private static long lastDamageMillis = 0;
	private static float lastHealth = -1;

	private BlockHit() {
	}

	public static void onFrame(MinecraftClient client) {
		Module m = Modules.get(Modules.BLOCK_HIT);
		if (m == null || !m.isEnabled() || client.player == null || client.world == null
				|| client.currentScreen != null || !client.isWindowFocused()) {
			release(client);
			return;
		}
		long now = System.currentTimeMillis();
		ClientPlayerEntity p = client.player;
		if (p.hurtTime > 0) lastDamageMillis = now;
		if (lastHealth >= 0 && p.getHealth() < lastHealth) lastDamageMillis = now;
		lastHealth = p.getHealth();

		if (blocking) {
			if (!holdingSword(client) || now >= blockUntil) release(client);
			return;
		}
		if (!holdingSword(client)) return;
		if (blockedByCommon(client, m, now)) return;

		String mode = mode(m, "mode");
		if (mode.equals("PREDICT")) {
			LivingEntity target = nearestTarget(client, m);
			if (target == null) return;
			int pingTicks = pingTicks(client);
			int maxHurt = (int) Math.round(num(m, "max_hurt_time"));
			if (p.hurtTime > maxHurt + pingTicks) return;
			if (target.handSwinging || target.handSwingProgress > 0.15f) {
				startBlock(client, m, now);
			}
		}
	}

	/** Called after a successful vanilla attack (manual click or AutoClicker click). */
	public static void onAttack(MinecraftClient client) {
		Module m = Modules.get(Modules.BLOCK_HIT);
		if (m == null || !m.isEnabled() || client.player == null || client.world == null
				|| client.currentScreen != null || !client.isWindowFocused()) return;
		if (blocking || !holdingSword(client)) return;
		long now = System.currentTimeMillis();
		if (blockedByCommon(client, m, now)) return;
		String mode = mode(m, "mode");
		if (mode.equals("PREDICT")) return;
		if (mode.equals("MANUAL")) {
			double chance = num(m, "chance");
			if (random.nextDouble() * 100.0 >= chance) return;
		}
		// AUTO: legacy mode, always block on attack.
		startBlock(client, m, now);
	}

	/** Array list value: the Chance setting value. */
	public static String chanceText() {
		Module m = Modules.get(Modules.BLOCK_HIT);
		if (m == null) return "";
		return Math.round(num(m, "chance")) + "%";
	}

	/** True when the user's own right-click must be ignored (Ignore manual block option). */
	public static boolean cancelManualUse() {
		Module m = Modules.get(Modules.BLOCK_HIT);
		if (m == null || !m.isEnabled() || blocking) return false;
		MinecraftClient client = MinecraftClient.getInstance();
		if (client.player == null || client.currentScreen != null) return false;
		if (!bool(m, "ignore_manual_block")) return false;
		return holdingSword(client);
	}

	private static boolean blockedByCommon(MinecraftClient client, Module m, long now) {
		if (bool(m, "require_attack_down") && !client.options.attackKey.isPressed()) return true;
		if (bool(m, "require_mouse_down")
				&& !net.minecraft.client.util.InputUtil.isKeyPressed(client.getWindow(), GLFW.GLFW_MOUSE_BUTTON_RIGHT)) {
			return true;
		}
		if (bool(m, "recently_damaged") && now - lastDamageMillis > 3000) return true;
		return false;
	}

	private static void startBlock(MinecraftClient client, Module m, long now) {
		if (!holdingSword(client)) return;
		int holdTicks = (int) Math.max(1, Math.round(num(m, "max_hold_time")));
		long holdMs = holdTicks * 50L;
		// Lag (AUTO mode): keep the block up longer after the hit to maximize server-side block time.
		if (mode(m, "mode").equals("AUTO") && bool(m, "lag")) {
			holdMs += (long) Math.round(num(m, "delay"));
		}
		blocking = true;
		blockUntil = now + holdMs;
		MouseAccessor accessor = (MouseAccessor) client.mouse;
		long handle = client.getWindow().getHandle();
		accessor.nyx$onMouseButton(handle, new MouseInput(GLFW.GLFW_MOUSE_BUTTON_RIGHT, 0), GLFW.GLFW_PRESS);
	}

	private static void release(MinecraftClient client) {
		if (!blocking) return;
		blocking = false;
		if (client == null) return;
		MouseAccessor accessor = (MouseAccessor) client.mouse;
		long handle = client.getWindow().getHandle();
		accessor.nyx$onMouseButton(handle, new MouseInput(GLFW.GLFW_MOUSE_BUTTON_RIGHT, 0), GLFW.GLFW_RELEASE);
	}

	private static boolean holdingSword(MinecraftClient client) {
		if (client.player == null) return false;
		var stack = client.player.getMainHandStack();
		if (stack.isEmpty()) return false;
		return Registries.ITEM.getId(stack.getItem()).getPath().endsWith("_sword");
	}

	private static int pingTicks(MinecraftClient client) {
		if (client.player == null || client.getNetworkHandler() == null) return 0;
		PlayerListEntry e = client.getNetworkHandler().getPlayerListEntry(client.player.getUuid());
		if (e == null) return 0;
		return Math.max(0, e.getLatency()) / 50;
	}

	/** Nearest player within Distance and Angle that is not a friend. Used by Predict. */
	private static LivingEntity nearestTarget(MinecraftClient client, Module m) {
		double maxDist = num(m, "distance");
		double maxAngle = num(m, "angle");
		Vec3d eye = client.player.getEyePos();
		Vec3d look = client.player.getRotationVec(1.0f).normalize();
		LivingEntity best = null;
		double bestDist = Double.MAX_VALUE;
		for (PlayerEntity p : client.world.getPlayers()) {
			if (p == client.player || p.isInvisible() || p.isDead()) continue;
			if (FriendsManager.isFriend(client, p)) continue;
			double d = client.player.squaredDistanceTo(p);
			if (d > maxDist * maxDist) continue;
			Vec3d to = p.getEyePos().subtract(eye).normalize();
			double angle = Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, look.dotProduct(to)))));
			if (angle > maxAngle) continue;
			if (d < bestDist) {
				bestDist = d;
				best = p;
			}
		}
		return best;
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
