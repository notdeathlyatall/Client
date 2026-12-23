package com.nyx.client.module;

import java.util.Random;

import com.nyx.client.mixin.KeyBindingAccessor;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;

import org.lwjgl.glfw.GLFW;

/**
 * Scaffold (legit): sneaks for you when you get close to the edge of a block.
 * It works in all directions and never places blocks.
 *
 * The sneak key is forced by KeyBindingMixin, so the game sees normal sneaking.
 * The edge distance is picked at random from the Edge Distance Min..Max range
 * after each sneak. Conditions (direction keys, holding blocks, on ground,
 * holding sneak) and the pitch range can limit when it works.
 */
public final class Scaffold {
	private static final Random RANDOM = new Random();

	private static boolean forceSneak = false;
	private static Object lastWorld = null;
	private static ClientPlayerEntity lastPlayer = null;

	// Current random edge distance and sneak state
	private static float currentEdgeDistance = -1f;
	private static double lastEdgeMin = Double.NaN;
	private static double lastEdgeMax = Double.NaN;
	private static boolean wasSneaking = false;
	private static boolean sneakCaptured = false;
	private static double lastDx = 0.0;
	private static double lastDz = 0.0;

	private Scaffold() {
	}

	/** Called once per rendered frame from the frame mixin. */
	public static void onFrame(MinecraftClient client) {
		Module m = Modules.get(Modules.SCAFFOLD);
		if (m == null || !m.isEnabled() || client == null
				|| client.player == null || client.world == null
				|| client.options == null
				|| client.currentScreen != null || client.getOverlay() != null
				|| !client.isWindowFocused()) {
			reset();
			return;
		}
		ClientPlayerEntity p = client.player;
		if (client.world != lastWorld || p != lastPlayer) {
			reset();
			lastWorld = client.world;
			lastPlayer = p;
			rollEdgeDistance(m);
		}

		String scaffoldMode = mode(m, "mode");
		if (!"LEGIT".equals(scaffoldMode)) {
			// GodBridge and TellyBridge modes place blocks instead of sneaking.
			forceSneak = false;
			wasSneaking = false;
			sneakCaptured = false;
			if ("GODBRIDGE".equals(scaffoldMode)) {
				GodBridge.tick(client);
			} else if ("TELLYBRIDGE".equals(scaffoldMode)) {
				TellyBridge.tick(client);
			}
			return;
		}

		// Pick a new random edge distance when the range changes.
		double emin = num(m, "edge_distance_min");
		double emax = num(m, "edge_distance_max");
		if (emin != lastEdgeMin || emax != lastEdgeMax) {
			lastEdgeMin = emin;
			lastEdgeMax = emax;
			rollEdgeDistance(m);
		}

		boolean originalSneak = physicalDown(client, client.options.sneakKey);
		boolean forward = client.options.forwardKey.isPressed();
		boolean back = client.options.backKey.isPressed();
		boolean left = client.options.leftKey.isPressed();
		boolean right = client.options.rightKey.isPressed();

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
		boolean moving = len > 0;
		if (moving) {
			dx /= len;
			dz /= len;
			lastDx = dx;
			lastDz = dz;
		} else if (lastDx != 0.0 || lastDz != 0.0) {
			// Keys released (for example S or W): keep the last walking direction, so
			// Scaffold keeps checking the edge and stays crouched while you stand there.
			dx = lastDx;
			dz = lastDz;
		} else {
			dx = fwdX;
			dz = fwdZ;
		}

		boolean conditionsMet = conditionsMet(m, client, p, forward, back, left, right, originalSneak, moving);
		boolean active = conditionsMet && !p.getAbilities().flying
				&& closeToEdge(client, p, dx, dz, currentEdgeDistance);

		boolean controlsSneak = controlsSneak(m);
		if (!controlsSneak) {
			sneakCaptured = false;
		} else {
			if (!sneakCaptured && active && originalSneak) sneakCaptured = true;
			if (sneakCaptured && !originalSneak) sneakCaptured = false;
		}

		boolean override = conditionsMet && controlsSneak && (active || sneakCaptured);
		boolean sneaking = override ? active : (originalSneak || active);
		forceSneak = sneaking;

		// Pick a new random edge distance after each sneak cycle.
		if (sneaking) {
			wasSneaking = true;
		} else if (wasSneaking) {
			wasSneaking = false;
			rollEdgeDistance(m);
		}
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

	/** Array list value: Scaffold mode: LEGIT, GODBRIDGE or TELLYBRIDGE. */
	public static String modeText() {
		Module m = Modules.get(Modules.SCAFFOLD);
		Option o = m == null ? null : m.getOption("mode");
		String mode = o == null ? null : o.getMode();
		return mode == null || mode.isEmpty() ? "LEGIT" : mode;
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

	private static boolean controlsSneak(Module m) {
		if (!bool(m, "conditional")) return false;
		Option o = m.getOption("conditions");
		return o != null && o.isChoiceSelected("Sneak");
	}

	private static boolean conditionsMet(Module m, MinecraftClient client, ClientPlayerEntity p,
			boolean forward, boolean back, boolean left, boolean right, boolean sneak, boolean moving) {
		if (!bool(m, "conditional")) return true;

		float pitch = Math.max(-90f, Math.min(90f, p.getPitch()));
		float pmin = (float) Math.min(num(m, "pitch_min"), num(m, "pitch_max"));
		float pmax = (float) Math.max(num(m, "pitch_min"), num(m, "pitch_max"));
		if (pitch < pmin || pitch > pmax) return false;

		Option o = m.getOption("conditions");
		if (o == null) return true;
		for (String choice : o.getSelectedChoices()) {
			switch (choice) {
				case "Left" -> {
					// Direction conditions only count while a movement key is down.
					// After you let go, the last direction is used and the crouch stays.
					if (moving && !left) return false;
				}
				case "Right" -> {
					if (moving && !right) return false;
				}
				case "Forwards" -> {
					if (moving && !forward) return false;
				}
				case "Backwards" -> {
					if (moving && !back) return false;
				}
				case "HoldingBlocks" -> {
					if (!isPlaceable(p.getMainHandStack()) && !isPlaceable(p.getOffHandStack())) return false;
				}
				case "OnGround" -> {
					if (!p.isOnGround()) return false;
				}
				case "Sneak" -> {
					if (!sneak) return false;
				}
				default -> {
				}
			}
		}
		return true;
	}

	/**
	 * True when the ground ends within edgeDistance along the movement direction.
	 * Checks points on the leading edge of the player box, spread sideways.
	 */
	private static boolean closeToEdge(MinecraftClient client, ClientPlayerEntity p,
			double dx, double dz, float edgeDistance) {
		if (!p.isOnGround() || client.world == null) return false;
		Box box = p.getBoundingBox();
		double halfW = (box.maxX - box.minX) / 2.0;
		double halfD = (box.maxZ - box.minZ) / 2.0;
		// Distance from the player center to the leading box edge, plus the edge distance.
		double reach = Math.abs(dx) * halfW + Math.abs(dz) * halfD + edgeDistance;
		double cx = p.getX() + dx * reach;
		double cz = p.getZ() + dz * reach;
		double lx = -dz, lz = dx; // sideways axis
		double lat = Math.abs(dx) > Math.abs(dz) ? halfD : halfW;
		double[] offsets = { -1.0, -0.5, 0.0, 0.5, 1.0 };
		for (double t : offsets) {
			double px = cx + lx * t * lat;
			double pz = cz + lz * t * lat;
			BlockPos below = BlockPos.ofFloored(px, p.getY() - 0.1, pz);
			if (client.world.getBlockState(below).getCollisionShape(client.world, below).isEmpty()) {
				return true;
			}
		}
		return false;
	}

	private static void rollEdgeDistance(Module m) {
		double lo = Math.min(num(m, "edge_distance_min"), num(m, "edge_distance_max"));
		double hi = Math.max(num(m, "edge_distance_min"), num(m, "edge_distance_max"));
		double span = Math.max(0, hi - lo);
		currentEdgeDistance = (float) (lo + RANDOM.nextDouble() * span);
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

	private static void reset() {
		forceSneak = false;
		wasSneaking = false;
		sneakCaptured = false;
		lastWorld = null;
		lastPlayer = null;
		lastEdgeMin = Double.NaN;
		lastEdgeMax = Double.NaN;
		currentEdgeDistance = -1f;
		lastDx = 0.0;
		lastDz = 0.0;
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
		return o == null ? "LEGIT" : o.getMode();
	}
}
