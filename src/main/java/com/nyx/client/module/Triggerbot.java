package com.nyx.client.module;

import java.util.Random;

import com.nyx.client.mixin.MouseAccessor;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.input.MouseInput;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.SlimeEntity;
import net.minecraft.entity.passive.AnimalEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.MathHelper;

import org.lwjgl.glfw.GLFW;

/**
 * Triggerbot: attacks for you when your crosshair is over a valid target.
 *
 * <p>The click is a normal left-button press and release given to the vanilla mouse
 * handler, the same way AutoClicker clicks. The game then handles the attack itself,
 * so reach, cooldown and packets behave as for a real click.</p>
 *
 * <p>Attack timing follows the real attack cooldown: Extra Delay adds ticks after
 * the cooldown is full, or attacks a few ticks early when it is negative. A valid
 * mace smash skips the cooldown and the extra delay. Target Miss Chance and Early
 * Hit Chance add intentional miss or early attacks.</p>
 */
public final class Triggerbot {
	private static final Random random = new Random();

	private static Object lastWorld = null;
	private static ClientPlayerEntity lastPlayer = null;

	// Activation tracking (Ignore Activation Click)
	private static boolean wasEnabled = false;
	private static boolean ignoreUntilRelease = false;

	// Mouse Over Delay tracking
	private static Entity hoverTarget = null;
	private static long hoverStartNanos = 0L;

	// Once per tick random rolls
	private static long lastRollTick = -1L;
	private static boolean earlyRoll = false;
	private static boolean missRoll = false;

	// Cooldown timing state
	private static long fullSinceTick = -1L;
	private static long randReadyTick = -1L;
	private static long lastClickTick = -1L;

	private Triggerbot() {
	}

	/** Called once per rendered frame from the frame mixin. */
	public static void onFrame(MinecraftClient client) {
		Module m = Modules.get(Modules.TRIGGERBOT);
		if (m == null || !m.isEnabled()) {
			wasEnabled = false;
			resetRun();
			return;
		}
		if (client == null || client.player == null || client.world == null
				|| client.interactionManager == null || client.options == null
				|| client.currentScreen != null || client.getOverlay() != null
				|| !client.isWindowFocused()
				|| !client.player.isAlive() || client.player.isSpectator()) {
			resetRun();
			return;
		}
		ClientPlayerEntity p = client.player;
		if (client.world != lastWorld || p != lastPlayer) {
			resetRun();
			lastWorld = client.world;
			lastPlayer = p;
		}

		boolean attackDown = client.options.attackKey.isPressed();

		// Ignore Activation Click: the attack key was already held when the module turned on.
		if (!wasEnabled) {
			wasEnabled = true;
			if (attackDown && bool(m, "ignore_activation_click")) ignoreUntilRelease = true;
		}
		if (ignoreUntilRelease && !attackDown) {
			ignoreUntilRelease = false;
			return;
		}
		if (ignoreUntilRelease) return;

		if (bool(m, "require_mouse_down") && !attackDown) {
			clearHover();
			return;
		}

		// Limit to Items: attack only with a listed item. Empty list = any item in hand.
		if (bool(m, "limit_items")) {
			String list = text(m, "limit_items_list");
			boolean allowed = list.isBlank()
					? !p.getMainHandStack().isEmpty()
					: AimAssist.matchesList(p, list);
			if (!allowed) {
				clearHover();
				return;
			}
		}

		// Air Crits: in the air, attack only when the hit will be a crit (falling).
		if (bool(m, "air_crits") && !willCrit(p)) {
			clearHover();
			return;
		}

		long tick = p.age;
		if (tick == lastClickTick) return;
		long nowNs = System.nanoTime();

		// Random rolls once per client tick.
		if (tick != lastRollTick) {
			lastRollTick = tick;
			double earlyChance = MathHelper.clamp(num(m, "early_hit_chance"), 0.0, 100.0);
			double missChance = MathHelper.clamp(num(m, "target_miss_chance"), 0.0, 100.0);
			earlyRoll = earlyChance > 0.0 && random.nextDouble() * 100.0 < earlyChance;
			missRoll = missChance > 0.0 && random.nextDouble() * 100.0 < missChance;
		}

		// Attack readiness from the real attack cooldown, Extra Delay and mace smash.
		float progress = p.getAttackCooldownProgress(0.0f);
		float perTick = p.getAttackCooldownProgressPerTick();
		int extra = (int) Math.round(num(m, "extra_delay"));
		boolean baseReady;
		if (isMaceSmash(p)) {
			// A valid mace smash skips the normal cooldown and the extra delay.
			baseReady = true;
		} else if (extra < 0) {
			baseReady = progress >= 1.0f - (-extra) * perTick - 0.002f;
		} else if (progress < 1.0f) {
			fullSinceTick = -1L;
			baseReady = false;
		} else {
			if (fullSinceTick < 0L) fullSinceTick = tick;
			baseReady = tick - fullSinceTick >= extra;
		}

		// Randomization EXTRA+: wait a random 0 to 2 extra ticks before the click.
		if (baseReady && "EXTRA+".equals(mode(m, "randomization"))) {
			if (randReadyTick < 0L) randReadyTick = tick + random.nextInt(3);
			if (tick < randReadyTick) baseReady = false;
		} else if (!baseReady) {
			randReadyTick = -1L;
		}

		Entity target = validTarget(client, p, m);
		if (target == null) {
			clearHover();
			// Target Miss Chance: attack on purpose with no valid target.
			if (baseReady && missRoll) {
				clickAttack(client);
				markClicked(p);
			}
			return;
		}

		// Mouse Over Delay: the crosshair must stay on this target for a while.
		if (target != hoverTarget) {
			hoverTarget = target;
			hoverStartNanos = nowNs;
		}
		long needMs = Math.max(0L, Math.round(num(m, "mouse_over_delay"))) * 50L;
		long overMs = (nowNs - hoverStartNanos) / 1_000_000L;
		if (overMs < needMs) return;

		if (!baseReady && !earlyRoll) return;

		clickAttack(client);
		markClicked(p);
		clearHover();
	}

	private static Entity validTarget(MinecraftClient client, ClientPlayerEntity p, Module m) {
		if (!(client.crosshairTarget instanceof EntityHitResult hit)) return null;
		Entity e = hit.getEntity();
		if (e == null || e == p || e.isRemoved() || !e.isAlive()) return null;
		if (!(e instanceof LivingEntity living)) return null;

		if (e instanceof PlayerEntity targetPlayer) {
			if (!bool(m, "target_players")) return null;
			if (targetPlayer.isSpectator() || targetPlayer.isCreative()) return null;
			// Shield Check: do not attack players who are blocking with a shield.
			if (bool(m, "shield_check") && targetPlayer.isBlocking()) return null;
			// Select First Hit: wait until the opponent hits you first.
			if (bool(m, "select_first_hit") && p.getLastAttacker() != targetPlayer) return null;
		} else if (e instanceof HostileEntity || e instanceof SlimeEntity) {
			if (!bool(m, "target_mobs")) return null;
		} else if (e instanceof AnimalEntity) {
			if (!bool(m, "target_animals")) return null;
		} else {
			return null;
		}

		if (bool(m, "ignore_invisible") && e.isInvisible()) return null;
		if (bool(m, "ignore_naked") && isNaked(living)) return null;
		if (bool(m, "ignore_behind_walls") && !p.canSee(e)) return null;
		return e;
	}

	private static boolean willCrit(ClientPlayerEntity p) {
		if (p.isOnGround()) return true;
		return !p.isClimbing() && !p.isTouchingWater()
				&& p.fallDistance > 0.0 && p.getVelocity().y < 0.0
				&& !p.hasStatusEffect(StatusEffects.BLINDNESS);
	}

	private static boolean isNaked(LivingEntity entity) {
		return entity.getEquippedStack(EquipmentSlot.HEAD).isEmpty()
				&& entity.getEquippedStack(EquipmentSlot.CHEST).isEmpty()
				&& entity.getEquippedStack(EquipmentSlot.LEGS).isEmpty()
				&& entity.getEquippedStack(EquipmentSlot.FEET).isEmpty();
	}

	private static boolean isMaceSmash(ClientPlayerEntity p) {
		ItemStack stack = p.getMainHandStack();
		if (stack.isEmpty()) return false;
		String path = Registries.ITEM.getId(stack.getItem()).getPath();
		if (!path.equals("mace") && !path.endsWith("_mace")) return false;
		return !p.isOnGround() && p.fallDistance > 1.5;
	}

	/** One normal left-button press and release through the vanilla mouse handler. */
	private static void clickAttack(MinecraftClient client) {
		MouseAccessor accessor = (MouseAccessor) client.mouse;
		long handle = client.getWindow().getHandle();
		MouseInput input = new MouseInput(GLFW.GLFW_MOUSE_BUTTON_LEFT, 0);
		accessor.nyx$onMouseButton(handle, input, GLFW.GLFW_PRESS);
		accessor.nyx$onMouseButton(handle, input, GLFW.GLFW_RELEASE);
		// A physically held button stays down between clicks, like AutoClicker.
		if (GLFW.glfwGetMouseButton(handle, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS) {
			KeyBinding.setKeyPressed(InputUtil.Type.MOUSE.createFromCode(GLFW.GLFW_MOUSE_BUTTON_LEFT), true);
		}
	}

	private static void markClicked(ClientPlayerEntity p) {
		lastClickTick = p.age;
		fullSinceTick = -1L;
		randReadyTick = -1L;
	}

	private static void clearHover() {
		hoverTarget = null;
		hoverStartNanos = 0L;
	}

	private static void resetRun() {
		ignoreUntilRelease = false;
		clearHover();
		lastRollTick = -1L;
		earlyRoll = false;
		missRoll = false;
		fullSinceTick = -1L;
		randReadyTick = -1L;
		lastClickTick = -1L;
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

	private static String text(Module m, String id) {
		Option o = m.getOption(id);
		return o == null ? "" : o.getText();
	}
}
