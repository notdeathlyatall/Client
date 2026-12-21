package com.nyx.client.module;

import com.nyx.client.mixin.KeyBindingAccessor;

import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;

import org.lwjgl.glfw.GLFW;

/**
 * Scaffold: helps bridging by managing the sneak key at block edges.
 *
 * LEGIT      - auto sneaks near edges while moving backwards. No auto placing.
 * GODBRIDGE  - auto sneaks near edges for diagonal bridging after manual blocks.
 * TELLYBRIDGE- auto sneaks near edges while jumping backwards after manual blocks.
 *
 * The module never places blocks. The sneak key is forced by KeyBindingMixin, so
 * the game sees normal sneaking. Every counter resets when bridging ends, the
 * module turns off, the world changes or the player changes.
 */
public final class Scaffold {
	private static boolean forceSneak = false;
	private static Object lastWorld = null;
	private static ClientPlayerEntity lastPlayer = null;

	// Placement tracking (survival: stack count drops; creative: block state changes)
	private static boolean trackedUse = false;
	private static int preUseBlocks = 0;
	private static BlockPos preTargetPos = null;
	private static BlockState preTargetState = null;
	private static BlockPos prePlacePos = null;
	private static BlockState prePlaceState = null;

	// Mode state
	private static long sneakUntilTick = 0;
	private static int manualPlaces = 0;
	private static boolean assistance = false;
	private static boolean hasStartY = false;
	private static double startY = 0;

	private Scaffold() {
	}

	/** Called once per rendered frame from the frame mixin. */
	public static void onFrame(MinecraftClient client) {
		Module m = Modules.get(Modules.SCAFFOLD);
		if (m == null || !m.isEnabled() || client == null
				|| client.player == null || client.world == null
				|| client.interactionManager == null || client.options == null
				|| client.currentScreen != null || client.getOverlay() != null
				|| !client.isWindowFocused()) {
			reset(client, m);
			return;
		}
		ClientPlayerEntity p = client.player;
		if (client.world != lastWorld || p != lastPlayer) {
			resetState();
			lastWorld = client.world;
			lastPlayer = p;
		}

		boolean holdingBlock = isPlaceable(p.getMainHandStack());
		boolean pitchOk = !bool(m, "pitch_check") || p.getPitch() >= num(m, "pitch_threshold");
		if (!holdingBlock || !pitchOk) {
			forceSneak = false;
			clearBridging();
			return;
		}

		boolean back = client.options.backKey.isPressed();
		boolean left = client.options.leftKey.isPressed();
		boolean right = client.options.rightKey.isPressed();
		boolean forward = client.options.forwardKey.isPressed();
		boolean sneakHeld = physicalDown(client, client.options.sneakKey);
		boolean rcHeld = physicalDown(client, client.options.useKey);

		// Movement direction on the XZ plane from the pressed keys and yaw.
		float yaw = (float) Math.toRadians(p.getYaw());
		double fwdX = -Math.sin(yaw), fwdZ = Math.cos(yaw);
		double leftX = Math.cos(yaw), leftZ = Math.sin(yaw);
		double dx = 0, dz = 0;
		if (forward) { dx += fwdX; dz += fwdZ; }
		if (back) { dx -= fwdX; dz -= fwdZ; }
		if (left) { dx += leftX; dz += leftZ; }
		if (right) { dx -= leftX; dz -= leftZ; }
		double len = Math.hypot(dx, dz);
		if (len > 0) {
			dx /= len;
			dz /= len;
		}
		boolean nearEdge = len > 0 && nearEdge(client, p, dx, dz);

		String mode = mode(m, "mode");
		long tick = p.age;

		if (mode.equals("GODBRIDGE")) {
			boolean bridging = back && len > 0;
			if (!bridging) {
				manualPlaces = 0;
				assistance = false;
				forceSneak = false;
				return;
			}
			int need = (int) Math.round(num(m, "god_activation_blocks"));
			if (manualPlaces >= need) assistance = true;
			forceSneak = assistance && nearEdge;
			return;
		}

		if (mode.equals("TELLYBRIDGE")) {
			boolean bridging = back && len > 0;
			if (!bridging) {
				manualPlaces = 0;
				assistance = false;
				hasStartY = false;
				forceSneak = false;
				return;
			}
			if (!hasStartY) {
				hasStartY = true;
				startY = p.getY();
			}
			int need = (int) Math.round(num(m, "telly_activation_blocks"));
			if (manualPlaces >= need) assistance = true;
			boolean rcOk = !bool(m, "telly_require_right_click") || (rcHeld && back);
			boolean yOk = p.getY() - startY <= num(m, "telly_y_increase") + 0.001;
			forceSneak = assistance && rcOk && yOk && nearEdge && p.isOnGround();
			return;
		}

		// LEGIT: manage sneaking while moving backwards. No automatic block placement.
		boolean bridging = back && nearEdge;
		boolean canWork = !bool(m, "require_sneak") || sneakHeld;
		if (!canWork) {
			forceSneak = false;
			sneakUntilTick = 0;
			return;
		}
		if (bridging) {
			forceSneak = true;
		} else if (tick < sneakUntilTick) {
			forceSneak = true;
		} else {
			forceSneak = false;
		}
	}

	/** Called at the start of MinecraftClient.doItemUse. */
	public static void onItemUsePre(MinecraftClient client) {
		trackedUse = false;
		Module m = Modules.get(Modules.SCAFFOLD);
		if (m == null || !m.isEnabled() || client == null || client.player == null || client.world == null) return;
		if (!isPlaceable(client.player.getMainHandStack())) return;
		trackedUse = true;
		preUseBlocks = countPlaceable(client.player);
		preTargetPos = null;
		preTargetState = null;
		prePlacePos = null;
		prePlaceState = null;
		if (client.crosshairTarget instanceof BlockHitResult hit) {
			preTargetPos = hit.getBlockPos().toImmutable();
			preTargetState = client.world.getBlockState(preTargetPos);
			prePlacePos = preTargetPos.offset(hit.getSide()).toImmutable();
			prePlaceState = client.world.getBlockState(prePlacePos);
		}
	}

	/** Called at the end of MinecraftClient.doItemUse. */
	public static void onItemUsePost(MinecraftClient client) {
		if (!trackedUse) return;
		trackedUse = false;
		Module m = Modules.get(Modules.SCAFFOLD);
		if (m == null || !m.isEnabled() || client == null || client.player == null || client.world == null
				|| client.options == null) return;
		boolean placed = countPlaceable(client.player) < preUseBlocks;
		if (!placed && preTargetPos != null) {
			placed = client.world.getBlockState(preTargetPos) != preTargetState;
		}
		if (!placed && prePlacePos != null) {
			BlockState now = client.world.getBlockState(prePlacePos);
			placed = now != prePlaceState && !now.isAir();
		}
		if (placed) handlePlacement(client, m);
	}

	private static void handlePlacement(MinecraftClient client, Module m) {
		ClientPlayerEntity p = client.player;
		if (p == null) return;
		boolean back = client.options.backKey.isPressed();
		boolean left = client.options.leftKey.isPressed();
		boolean right = client.options.rightKey.isPressed();
		boolean diagonal = back && (left || right);
		if (!back) return;
		String mode = mode(m, "mode");
		long tick = p.age;

		if (mode.equals("GODBRIDGE")) {
			if (!assistance) manualPlaces++;
			return;
		}
		if (mode.equals("TELLYBRIDGE")) {
			if (!assistance) manualPlaces++;
			return;
		}
		// LEGIT: stay sneaking for Sneak Delay ticks after the placement.
		if (bool(m, "require_sneak") && !physicalDown(client, client.options.sneakKey)) return;
		int delay = (int) Math.round(num(m, "sneak_delay"));
		long until = tick + delay;
		if (bool(m, "prevent_double_shift") && diagonal) {
			// Keep one sneak state for both blocks of the diagonal step.
			until = Math.max(until, tick + delay + 3);
		}
		sneakUntilTick = Math.max(sneakUntilTick, until);
		forceSneak = true;
	}

	/** True while the sneak binding must report as pressed because Scaffold forces it. */
	public static boolean isSneakForced(KeyBinding binding) {
		if (!forceSneak || binding == null) return false;
		MinecraftClient c = MinecraftClient.getInstance();
		return c != null && c.options != null && binding == c.options.sneakKey;
	}

	/** Block count HUD: show when the module and the Block Count option are on. */
	public static boolean shouldShowBlockCount() {
		Module m = Modules.get(Modules.SCAFFOLD);
		if (m == null) return false;
		MinecraftClient c = MinecraftClient.getInstance();
		if (c == null || c.player == null || c.world == null) return false;
		if (!m.isEnabled() && !(c.currentScreen instanceof com.nyx.client.hud.HudEditorScreen)) return false;
		Option o = m.getOption("block_count");
		return o == null || o.isEnabled();
	}

	/** Module card info: current placeable block count. */
	public static String infoText() {
		MinecraftClient c = MinecraftClient.getInstance();
		if (c == null || c.player == null) return null;
		return String.valueOf(countPlaceable(c.player));
	}

	/** Array list value: current placeable block count. */
	public static String blockCountText() {
		MinecraftClient c = MinecraftClient.getInstance();
		if (c == null || c.player == null) return "0";
		return String.valueOf(countPlaceable(c.player));
	}

	/** Counts placeable blocks in the main inventory and off hand. */
	public static int countPlaceable(ClientPlayerEntity player) {
		if (player == null) return 0;
		int total = 0;
		for (ItemStack stack : player.getInventory().getMainStacks()) {
			total += placeableIn(stack);
		}
		total += placeableIn(player.getOffHandStack());
		return total;
	}

	private static int placeableIn(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return 0;
		if (!(stack.getItem() instanceof BlockItem)) return 0;
		return stack.getCount();
	}

	private static boolean isPlaceable(ItemStack stack) {
		return stack != null && !stack.isEmpty() && stack.getItem() instanceof BlockItem;
	}

	private static boolean nearEdge(MinecraftClient client, ClientPlayerEntity p, double dx, double dz) {
		if (!p.isOnGround()) return false;
		if (client.world == null) return false;
		double tx = p.getX() + dx * 0.45;
		double tz = p.getZ() + dz * 0.45;
		BlockPos ahead = BlockPos.ofFloored(tx, p.getY() - 0.6, tz);
		return client.world.getBlockState(ahead).getCollisionShape(client.world, ahead).isEmpty();
	}

	private static boolean physicalDown(MinecraftClient client, KeyBinding binding) {
		if (binding == null) return false;
		InputUtil.Key key = ((KeyBindingAccessor) binding).nyx$getBoundKey();
		if (key == null) return false;
		if (key.getCategory() == InputUtil.Type.KEYSYM) {
			return InputUtil.isKeyPressed(client.getWindow(), key.getCode());
		}
		if (key.getCategory() == InputUtil.Type.MOUSE) {
			return GLFW.glfwGetMouseButton(client.getWindow().getHandle(), key.getCode()) == GLFW.GLFW_PRESS;
		}
		return binding.isPressed();
	}

	private static void clearBridging() {
		manualPlaces = 0;
		assistance = false;
		hasStartY = false;
		sneakUntilTick = 0;
	}

	private static void resetState() {
		forceSneak = false;
		trackedUse = false;
		clearBridging();
	}

	private static void reset(MinecraftClient client, Module m) {
		resetState();
		lastWorld = null;
		lastPlayer = null;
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
