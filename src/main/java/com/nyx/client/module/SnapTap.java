package com.nyx.client.module;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

import com.nyx.client.mixin.KeyBindingAccessor;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.Window;

import org.lwjgl.glfw.GLFW;

/**
 * Snap Tap (last input priority) for ordinary keyboards.
 *
 * <p>A group is a pair of opposite keys, for example A and D. Once per rendered
 * frame the physical state of those keys is polled, and each group keeps a stack
 * of the keys that are currently held, oldest first. While more than one key of a
 * group is held, every key except the newest one is suppressed: the key binding
 * mixin reports those bindings as not pressed, so the game only sees the key
 * pressed last.</p>
 *
 * <p>Because the stack keeps the older keys, releasing the newest key promotes
 * the previous one in the same frame - the direction never dead-ends, and both
 * directions behave the same. Keyboard auto-repeat cannot reorder anything:
 * only a change from "not held" to "held" adds a key to the stack.</p>
 *
 * <p>Nothing here produces a synthetic key event: the game's own bindings are
 * read, the suppressed ones are simply excluded from the input for as long as
 * another key of their group is held. When the module is disabled, a screen or
 * the chat is open, the window loses focus or the world unloads, every
 * suppression is dropped at once so the original input behavior comes back.</p>
 */
public final class SnapTap {
	/** Keys of each group that are currently held, oldest first. One list per pair. */
	private static final List<Integer> stackLeftRight = new ArrayList<>();
	private static final List<Integer> stackForwardBack = new ArrayList<>();
	private static final Set<Integer> suppressed = new HashSet<>();
	private static boolean active;

	private SnapTap() {
	}

	public static boolean isActive() {
		return active;
	}

	/** Array list value: ACTIVE while Snap Tap runs, INACTIVE when it is paused. */
	public static String activeText() {
		return active ? "ACTIVE" : "INACTIVE";
	}

	/** True while this binding's key must be ignored because a newer key is held. */
	public static boolean isBindingSuppressed(KeyBinding binding) {
		if (!active || binding == null || suppressed.isEmpty()) {
			return false;
		}
		InputUtil.Key key = ((KeyBindingAccessor) binding).nyx$getBoundKey();
		return key != null
				&& key.getCategory() == InputUtil.Type.KEYSYM
				&& suppressed.contains(key.getCode());
	}

	/** Drops every held stack and suppression; the next frame starts clean. */
	private static void reset() {
		active = false;
		suppressed.clear();
		stackLeftRight.clear();
		stackForwardBack.clear();
	}

	/**
	 * Called once per rendered frame, before the game tick builds its movement
	 * input. Polling the keys at frame rate keeps the press order finer than the
	 * tick, which is also where real keyboard events arrive.
	 */
	public static void onFrame(MinecraftClient client) {
		Module module = Modules.get(Modules.SNAP_TAP);
		Window window = client.getWindow();
		if (module == null || !module.isEnabled()
				|| client.options == null || window == null
				|| client.player == null || client.world == null
				|| client.currentScreen != null || client.getOverlay() != null
				|| !client.isWindowFocused()) {
			reset();
			return;
		}

		active = true;
		suppressed.clear();

		// Two fixed groups: A/D (Left Right) and W/S (Forward Back). A group only
		// takes part while its toggle is on; a switched off group drops its state.
		suppressed.addAll(updateGroup(window, stackLeftRight,
				bool(module, "left_right"), GLFW.GLFW_KEY_A, GLFW.GLFW_KEY_D));
		suppressed.addAll(updateGroup(window, stackForwardBack,
				bool(module, "forward_back"), GLFW.GLFW_KEY_W, GLFW.GLFW_KEY_S));
	}

	/**
	 * Updates one group and returns the older keys that must be suppressed.
	 * Keys that were released only stop taking part; the older keys that are
	 * still held keep their order.
	 */
	private static List<Integer> updateGroup(Window window, List<Integer> stack,
			boolean enabled, int first, int second) {
		List<Integer> result = new ArrayList<>();
		if (!enabled) {
			stack.clear();
			return result;
		}

		// A key only counts as a new press when it was not held on the previous
		// frame, so auto-repeat and held keys cannot reorder the stack.
		for (Iterator<Integer> iterator = stack.iterator(); iterator.hasNext();) {
			int code = iterator.next();
			if (!InputUtil.isKeyPressed(window, code)) {
				iterator.remove();
			}
		}
		if (InputUtil.isKeyPressed(window, first) && !stack.contains(first)) {
			stack.add(first);
		}
		if (InputUtil.isKeyPressed(window, second) && !stack.contains(second)) {
			stack.add(second);
		}

		// Every held key except the newest one is suppressed, so a single held
		// key of a group is never touched and normal input stays intact.
		for (int held = 0; held < stack.size() - 1; held++) {
			result.add(stack.get(held));
		}
		return result;
	}

	private static boolean bool(Module module, String optionId) {
		Option o = module.getOption(optionId);
		return o != null && o.isEnabled();
	}
}
