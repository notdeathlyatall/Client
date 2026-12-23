package com.nyx.client.module;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;

import com.nyx.client.mixin.MinecraftClientAccessor;

/**
 * SpearLunge: swaps to a spear with the Lunge enchantment and jabs with it when
 * the module bind is pressed and the attack cooldown is charged.
 *
 * <p>The jab itself is the vanilla action: a normal left-button press goes through
 * MinecraftClient.doAttack, which for a spear sends the real STAB action and lets
 * the Lunge enchantment dash you forward. Nothing is invented here.</p>
 *
 * <p>After the jab, Return to Last Slot swaps back to the held slot after the
 * Return Delay. The spear keeps a Lunge enchantment, so a plain spear is ignored.</p>
 */
public final class SpearLunge {
	private static int returnSlot = -1;
	private static long returnTick = -1L;
	private static long lastLungeTick = -1L;
	private static ClientPlayerEntity lastPlayer = null;
	private static net.minecraft.client.world.ClientWorld lastWorld = null;
	private static long lastFailMillis = 0L;
	private static long lungeUntilTick = -1L;

	private SpearLunge() {
	}

	/** Array list value: "LUNGE" right after a lunge, empty otherwise. */
	public static String lungeText() {
		Module m = Modules.get(Modules.SPEAR_LUNGE);
		if (m == null || !m.isEnabled() || lastPlayer == null) return "";
		return lastPlayer.age <= lungeUntilTick ? "LUNGE" : "";
	}

	/** Called when the module bind is pressed while the module is enabled. */
	public static void trigger(MinecraftClient client) {
		Module m = Modules.get(Modules.SPEAR_LUNGE);
		if (m == null || !m.isEnabled() || client == null || client.player == null || client.world == null
				|| client.interactionManager == null
				|| client.currentScreen != null || client.getOverlay() != null || !client.isWindowFocused()
				|| !client.player.isAlive() || client.player.isSpectator()) {
			return;
		}
		ClientPlayerEntity p = client.player;
		long tick = p.age;
		if (lastLungeTick >= 0 && tick - lastLungeTick < 2) return;
		// The user rule: only jab when the attack cooldown is charged.
		if (p.getAttackCooldownProgress(0.0f) < 1.0f) return;

		boolean swapped = false;
		if (isLungeSpear(p.getMainHandStack())) {
			// Already holding a Lunge spear: nothing to swap, nothing to return to.
			returnSlot = -1;
			returnTick = -1L;
		} else {
			int spearSlot = findSpearSlot(p);
			if (spearSlot < 0) {
				notifyFail("NO SPEAR WITH LUNGE");
				return;
			}
			int oldSlot = p.getInventory().getSelectedSlot();
			p.getInventory().setSelectedSlot(spearSlot);
			swapped = true;
			if (bool(m, "return_to_slot")) {
				returnSlot = oldSlot;
				int delay = Math.max(0, (int) Math.round(num(m, "return_delay")));
				returnTick = tick + delay;
			} else {
				returnSlot = -1;
				returnTick = -1L;
			}
		}

		// Clear the vanilla miss timer so the jab always goes through.
		((MinecraftClientAccessor) client).nyx$setAttackCooldown(0);
		clickAttack(client);
		lastLungeTick = tick;
		lungeUntilTick = tick + 12L;
		lastPlayer = p;
		lastWorld = client.world;
		if (!swapped) {
			returnSlot = -1;
			returnTick = -1L;
		}
	}

	/** Called once per rendered frame. Handles the swap back to the old slot. */
	public static void onFrame(MinecraftClient client) {
		Module m = Modules.get(Modules.SPEAR_LUNGE);
		if (m == null || !m.isEnabled() || client == null || client.player == null || client.world == null) {
			reset();
			return;
		}
		ClientPlayerEntity p = client.player;
		if (p != lastPlayer || client.world != lastWorld) {
			reset();
			return;
		}
		if (returnSlot < 0 || returnTick < 0) return;
		if (p.age < returnTick) return;
		if (returnSlot < 0 || returnSlot > 8) {
			reset();
			return;
		}
		p.getInventory().setSelectedSlot(returnSlot);
		reset();
	}

	private static void reset() {
		returnSlot = -1;
		returnTick = -1L;
		lastLungeTick = -1L;
		lungeUntilTick = -1L;
		lastPlayer = null;
		lastWorld = null;
	}

	private static void notifyFail(String message) {
		long now = System.currentTimeMillis();
		if (now - lastFailMillis < 1500L) return;
		lastFailMillis = now;
		com.nyx.client.notify.NotificationManager.warn("SPEARLUNGE", message);
	}

	/** Hotbar slot of the spear with the highest Lunge level. */
	private static int findSpearSlot(ClientPlayerEntity p) {
		int best = -1;
		int bestLevel = 0;
		for (int i = 0; i < 9; i++) {
			ItemStack stack = p.getInventory().getStack(i);
			if (!isLungeSpear(stack)) continue;
			int level = enchantLevel(stack, "lunge");
			if (level > bestLevel) {
				bestLevel = level;
				best = i;
			}
		}
		return best;
	}

	private static boolean isLungeSpear(ItemStack stack) {
		return !isSpear(stack) ? false : enchantLevel(stack, "lunge") > 0;
	}

	private static boolean isSpear(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return false;
		return Registries.ITEM.getId(stack.getItem()).getPath().endsWith("_spear");
	}

	private static int enchantLevel(ItemStack stack, String name) {
		try {
			for (var entry : EnchantmentHelper.getEnchantments(stack).getEnchantmentEntries()) {
				String id = entry.getKey().getIdAsString();
				if (id.equals("minecraft:" + name) || id.endsWith(":" + name)) return entry.getIntValue();
			}
		} catch (Exception ignored) {
			// No enchantment data on this stack.
		}
		return 0;
	}

	/** One normal left-button press and release through the vanilla mouse handler. */
	private static void clickAttack(MinecraftClient client) {
		com.nyx.client.mixin.MouseAccessor accessor = (com.nyx.client.mixin.MouseAccessor) client.mouse;
		long handle = client.getWindow().getHandle();
		net.minecraft.client.input.MouseInput input =
				new net.minecraft.client.input.MouseInput(org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT, 0);
		accessor.nyx$onMouseButton(handle, input, org.lwjgl.glfw.GLFW.GLFW_PRESS);
		accessor.nyx$onMouseButton(handle, input, org.lwjgl.glfw.GLFW.GLFW_RELEASE);
	}

	private static boolean bool(Module m, String id) {
		Option o = m.getOption(id);
		return o != null && o.isEnabled();
	}

	private static double num(Module m, String id) {
		Option o = m.getOption(id);
		return o == null ? 0 : o.getValue();
	}
}
