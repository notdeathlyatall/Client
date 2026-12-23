package com.nyx.client.module;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

/**
 * TellyBridge: jumps for you while you move and places blocks under you in the air,
 * so you can bridge fast.
 *
 * <p>The jump is a normal upward velocity, the same as a real jump. Each block
 * placement is a normal block use on a real neighbour block, sent through
 * MinecraftClient's interaction manager. One block is placed per tick at most and
 * only at the floor level you jumped from, so no block is ever placed inside you.</p>
 */
public final class TellyBridge {
	/** Steps ahead of the player to place the landing block, nearest first. */
	private static final double[] STEPS = { 0.55, 0.0, -0.3 };
	private static long lastPlacedTick = -1L;
	private static long lastJumpTick = -1L;
	private static int standY = Integer.MIN_VALUE;
	private static BlockPos lastTarget = null;
	private static ClientPlayerEntity lastPlayer = null;
	private static Object lastWorld = null;

	private TellyBridge() {
	}

	/** Called once per rendered frame from the frame mixin. */
	public static void onFrame(MinecraftClient client) {
		Module m = Modules.get(Modules.TELLY_BRIDGE);
		if (m == null || !m.isEnabled() || client == null || client.player == null || client.world == null
				|| client.interactionManager == null || client.options == null
				|| client.currentScreen != null || client.getOverlay() != null || !client.isWindowFocused()
				|| !client.player.isAlive() || client.player.isSpectator()) {
			reset();
			return;
		}
		ClientPlayerEntity p = client.player;
		if (client.world != lastWorld || p != lastPlayer) {
			reset();
			lastWorld = client.world;
			lastPlayer = p;
		}
		if (p.getAbilities().flying || p.isGliding() || p.isTouchingWater()) return;
		Hand hand = GodBridge.blockHand(p);
		if (hand == null) return;
		long tick = p.age;
		double[] dir = GodBridge.moveDirection(client, p);

		if (p.isOnGround()) {
			standY = BlockPos.ofFloored(p.getX(), p.getY() - 0.01, p.getZ()).getY();
			// Jump only while you move, like a normal jump from the jump key.
			if (dir == null) return;
			if (tick == lastJumpTick) return;
			// Real jump, the same call the game uses for a jump.
			p.jump();
			lastJumpTick = tick;
			lastTarget = null;
			return;
		}
		if (standY == Integer.MIN_VALUE) return;
		// Wait until the jump is near its top, so the block goes under you.
		if (p.getVelocity().y > 0.32) return;
		if (tick == lastPlacedTick) return;

		if (dir == null) {
			// No movement key: follow the current horizontal velocity.
			Vec3d v = p.getVelocity();
			double len = Math.hypot(v.x, v.z);
			if (len < 0.01) return;
			dir = new double[] { v.x / len, v.z / len };
		}
		double dx = dir[0];
		double dz = dir[1];

		BlockPos target = null;
		for (double step : STEPS) {
			int tx = (int) Math.floor(p.getX() + dx * step);
			int tz = (int) Math.floor(p.getZ() + dz * step);
			BlockPos pos = new BlockPos(tx, standY, tz);
			if (!client.world.getBlockState(pos).isAir()) continue;
			if (!GodBridge.canPlaceAt(p, pos)) continue;
			target = pos;
			break;
		}
		if (target == null || target.equals(lastTarget)) return;
		if (GodBridge.placeBlock(client, p, hand, target)) {
			lastTarget = target;
			lastPlacedTick = tick;
		}
	}

	private static void reset() {
		lastPlacedTick = -1L;
		lastJumpTick = -1L;
		standY = Integer.MIN_VALUE;
		lastTarget = null;
		lastPlayer = null;
		lastWorld = null;
	}
}
