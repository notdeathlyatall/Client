package com.nyx.client.module;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

/**
 * GodBridge: places blocks under your next step while you walk, so you can bridge
 * without looking down.
 *
 * <p>Every placement is a normal block use on a real neighbour block, sent through
 * MinecraftClient's interaction manager, so the server sees the same packets as a
 * right click. One block is placed per tick at most. You still walk with your own
 * keys; the module only puts the floor in front of you.</p>
 */
public final class GodBridge {
	/** Steps ahead of the player to try, nearest first. */
	private static final double[] STEPS = { 1.0, 1.5, 0.6 };

	private static long lastPlacedTick = -1L;
	private static BlockPos lastTarget = null;
	private static ClientPlayerEntity lastPlayer = null;
	private static Object lastWorld = null;

	private GodBridge() {
	}

	/** Called once per rendered frame from the frame mixin. */
	public static void onFrame(MinecraftClient client) {
		Module m = Modules.get(Modules.GOD_BRIDGE);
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
		if (p.getAbilities().flying || p.isGliding() || p.isTouchingWater() || !p.isOnGround()) return;
		Hand hand = blockHand(p);
		if (hand == null) return;
		long tick = p.age;
		if (tick == lastPlacedTick) return;

		double[] dir = moveDirection(client, p);
		if (dir == null) {
			lastTarget = null;
			return;
		}
		double dx = dir[0];
		double dz = dir[1];

		BlockPos feet = BlockPos.ofFloored(p.getX(), p.getY() - 0.01, p.getZ());
		int floorY = feet.getY();
		BlockPos target = null;
		for (double step : STEPS) {
			int tx = (int) Math.floor(p.getX() + dx * step);
			int tz = (int) Math.floor(p.getZ() + dz * step);
			BlockPos pos = new BlockPos(tx, floorY, tz);
			if (pos.equals(feet)) continue;
			if (!client.world.getBlockState(pos).isAir()) continue;
			if (!canPlaceAt(p, pos)) continue;
			target = pos;
			break;
		}
		if (target == null || target.equals(lastTarget)) return;
		if (placeBlock(client, p, hand, target)) {
			lastTarget = target;
			lastPlacedTick = tick;
		}
	}

	/** Walking direction from the movement keys, or null when no key is held. */
	static double[] moveDirection(MinecraftClient client, ClientPlayerEntity p) {
		float yaw = (float) Math.toRadians(p.getYaw());
		double fwdX = -Math.sin(yaw), fwdZ = Math.cos(yaw);
		double leftX = Math.cos(yaw), leftZ = Math.sin(yaw);
		double dx = 0, dz = 0;
		if (client.options.forwardKey.isPressed()) {
			dx += fwdX;
			dz += fwdZ;
		}
		if (client.options.backKey.isPressed()) {
			dx -= fwdX;
			dz -= fwdZ;
		}
		if (client.options.leftKey.isPressed()) {
			dx += leftX;
			dz += leftZ;
		}
		if (client.options.rightKey.isPressed()) {
			dx -= leftX;
			dz -= leftZ;
		}
		double len = Math.hypot(dx, dz);
		if (len < 0.001) return null;
		return new double[] { dx / len, dz / len };
	}

	/**
	 * The hand that holds blocks. When neither hand has blocks, a hotbar slot with
	 * blocks is selected and used. Returns null when you have no blocks.
	 */
	static Hand blockHand(ClientPlayerEntity p) {
		if (isPlaceable(p.getMainHandStack())) return Hand.MAIN_HAND;
		if (isPlaceable(p.getOffHandStack())) return Hand.OFF_HAND;
		int best = -1;
		int bestCount = 0;
		for (int i = 0; i < 9; i++) {
			ItemStack stack = p.getInventory().getStack(i);
			if (!isPlaceable(stack)) continue;
			if (stack.getCount() > bestCount) {
				bestCount = stack.getCount();
				best = i;
			}
		}
		if (best < 0) return null;
		p.getInventory().setSelectedSlot(best);
		return Hand.MAIN_HAND;
	}

	static boolean isPlaceable(ItemStack stack) {
		return stack != null && !stack.isEmpty() && stack.getItem() instanceof BlockItem;
	}

	/** True when the spot is free and no block would be placed inside the player. */
	static boolean canPlaceAt(ClientPlayerEntity p, BlockPos pos) {
		Box blockBox = new Box(pos);
		return !p.getBoundingBox().intersects(blockBox);
	}

	/**
	 * Places one block at target by clicking a real neighbour face: the block below
	 * first, then the four sides. Uses the normal interaction manager call.
	 */
	static boolean placeBlock(MinecraftClient client, ClientPlayerEntity p, Hand hand, BlockPos target) {
		BlockPos below = target.down();
		if (isSolid(client, below)) {
			return click(client, p, hand, below, Direction.UP);
		}
		for (Direction d : Direction.Type.HORIZONTAL) {
			BlockPos neighbour = target.offset(d.getOpposite());
			if (isSolid(client, neighbour)) {
				return click(client, p, hand, neighbour, d);
			}
		}
		return false;
	}

	private static boolean isSolid(MinecraftClient client, BlockPos pos) {
		return !client.world.getBlockState(pos).getCollisionShape(client.world, pos).isEmpty();
	}

	private static boolean click(MinecraftClient client, ClientPlayerEntity p, Hand hand,
			BlockPos neighbour, Direction face) {
		Vec3d hit = new Vec3d(
				neighbour.getX() + 0.5 + face.getOffsetX() * 0.5,
				neighbour.getY() + 0.5 + face.getOffsetY() * 0.5,
				neighbour.getZ() + 0.5 + face.getOffsetZ() * 0.5);
		if (p.getEyePos().squaredDistanceTo(hit) > 4.3 * 4.3) return false;
		BlockHitResult result = new BlockHitResult(hit, face, neighbour, false);
		ActionResult action = client.interactionManager.interactBlock(p, hand, result);
		if (action == null || !action.isAccepted()) return false;
		p.swingHand(hand);
		return true;
	}

	private static void reset() {
		lastPlacedTick = -1L;
		lastTarget = null;
		lastPlayer = null;
		lastWorld = null;
	}
}
