package com.nyx.client.module;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.Random;

import com.nyx.client.mixin.MinecraftClientAccessor;
import com.nyx.client.mixin.MouseAccessor;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.input.MouseInput;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.Window;
import net.minecraft.entity.Entity;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.MathHelper;

import org.lwjgl.glfw.GLFW;

/**
 * AutoClicker: generates left/right clicks while the matching mouse button is held.
 *
 * <p>Clicks go through {@code Mouse#onMouseButton} - the private method the GLFW
 * mouse callback routes every real press and release through - so the game sees an
 * ordinary press/release pair. Vanilla then handles the click itself, which means
 * reach, attack charge and item cooldowns behave exactly as they do for a real
 * mouse. Nothing is sent to the server that a real click would not send.</p>
 *
 * <p>The rate climbs a CPS ladder instead of jumping around at random: while a
 * button is held it climbs from the minimum to the maximum one CPS per step, then
 * eases back down in steps of one or two CPS and climbs again. Each click gets a
 * small timing noise, so the measured CPS stays inside [min, max]. The
 * Randomization mode sets how much noise and how many human-like pauses there are.</p>
 */
public final class AutoClicker {
	private static final long NANOS_PER_SECOND = 1_000_000_000L;
	/** Time between two steps of the CPS ladder. The ladder reaches max CPS in about one second. */
	private static final long RAMP_STEP_NANOS = 120_000_000L;
	private static final long RAMP_STEP_JITTER_NANOS = 60_000_000L;
	/** Upper bound on ladder steps per frame so a long stall cannot skip the ramp. */
	private static final int MAX_RAMP_STEPS_PER_FRAME = 8;
	/** Upper bound on clicks one frame may queue, so a stall cannot burst. */
	private static final int MAX_CLICKS_PER_FRAME = 64;

	private static final Random random = new Random();
	/** Increments once per client tick; used to allow one right click per tick. */
	private static long tickSerial;
	/** Left clicks queued into the current tick that still need their miss timer cleared. */
	private static int pendingGeneratedAttacks;
	/** Nano times of the clicks of the last second, for the live CPS readout. */
	private static final Deque<Long> clickTimes = new ArrayDeque<>();

	/** Break Blocks Delay state: random wait (in ticks) before clicks pause. */
	private static boolean breakDelayArmed;
	private static long breakDelayUntilTick;
	/** Randomization pause: clicks stop until this time, then carry on. */
	private static long pauseUntil;

	private static final Clicker left = new Clicker(GLFW.GLFW_MOUSE_BUTTON_LEFT);
	private static final Clicker right = new Clicker(GLFW.GLFW_MOUSE_BUTTON_RIGHT);

	private AutoClicker() {
	}

	/** Called once per client tick, after the tick has processed its input. */
	public static void onTick() {
		tickSerial++;
		// Every click queued for this tick has been handled by now. Dropping any mark
		// left over keeps a later physical click on the normal vanilla miss penalty.
		pendingGeneratedAttacks = 0;
	}

	/**
	 * Called once per rendered frame by the frame mixin. A frame is where real mouse
	 * events arrive, so this is also where generated clicks get a sub-tick timing.
	 */
	public static void onFrame(MinecraftClient client) {
		Module module = Modules.get(Modules.AUTO_CLICKER);
		if (module == null || !module.isEnabled()
				|| client.player == null || client.world == null
				|| client.interactionManager == null
				|| client.currentScreen != null || client.getOverlay() != null
				|| !client.isWindowFocused()) {
			reset();
			return;
		}

		long now = System.nanoTime();
		boolean blockedByBreak = breakBlocksPause(client, module);
		if (bool(module, "limit_items")) {
			// Limit to Items: click only with a listed item. An empty list means any
			// item in hand, like the AimAssist toggle of the same name.
			String list = text(module, "limit_items_list");
			boolean allowed = list.isBlank()
					? !client.player.getMainHandStack().isEmpty()
					: AimAssist.matchesList(client.player, list);
			if (!allowed) {
				reset();
				return;
			}
		}

		// Holding the use button (blocking with a shield, eating, right-clicking an
		// item) only pauses the use button itself. The attack button keeps its own
		// ladder and its own timer, exactly like a real mouse.
		boolean usingItem = client.player.isUsingItem();
		boolean onTarget = triggerModeOk(client, module);

		handleButton(client, module, left, bool(module, "left_click"), onTarget,
				blockedByBreak, now);
		handleButton(client, module, right, bool(module, "right_click"), onTarget,
				blockedByBreak || usingItem, now);
	}

	/** Clears timers and ladder state; the next hold starts again at the minimum CPS. */
	private static void reset() {
		left.reset();
		right.reset();
		pendingGeneratedAttacks = 0;
		breakDelayArmed = false;
		pauseUntil = 0L;
	}

	/**
	 * Consumed by the doAttack mixin right before a swing is checked, so a generated
	 * click is not thrown away by the vanilla miss timer.
	 */
	public static boolean consumeGeneratedAttack() {
		if (pendingGeneratedAttacks <= 0) {
			return false;
		}
		pendingGeneratedAttacks--;
		return true;
	}

	/** Live click rate of the last second, shown on the module card. */
	public static String infoText() {
		Module module = Modules.get(Modules.AUTO_CLICKER);
		if (module == null || !module.isEnabled()) {
			return null;
		}
		long now = System.nanoTime();
		while (!clickTimes.isEmpty() && now - clickTimes.peekFirst() > NANOS_PER_SECOND) {
			clickTimes.pollFirst();
		}
		return String.format(Locale.ROOT, "%.1f CPS", (double) clickTimes.size());
	}

	/** Array list value: left click CPS range, for example "10-20". */
	public static String leftCpsText() {
		return cpsRangeText("left_cps");
	}

	/** Array list value: right click CPS range, for example "10-20". */
	public static String rightCpsText() {
		return cpsRangeText("right_cps");
	}

	private static String cpsRangeText(String prefix) {
		Module module = Modules.get(Modules.AUTO_CLICKER);
		if (module == null) return "";
		int low = (int) MathHelper.clamp(numOpt(module, prefix + "_min"), 1.0, 150.0);
		int high = (int) MathHelper.clamp(numOpt(module, prefix + "_max"), low, 150.0);
		return low + "-" + high;
	}

	private static void handleButton(MinecraftClient client, Module module, Clicker clicker,
			boolean enabled, boolean onTarget, boolean blocked, long now) {
		boolean held = isButtonDown(client, clicker.button);
		if (!held) {
			// Released: stop and drop the state so the next hold starts at the minimum CPS.
			clicker.reset();
			return;
		}
		if (!enabled || blocked || !onTarget
				|| (bool(module, "hold_to_click") && !held)) {
			// Paused, not released: keep the ladder and timers so the rate carries on
			// where it left off instead of restarting at the minimum.
			return;
		}

		// Each button has its own typed CPS range (1 to 150).
		boolean leftButton = clicker.button == GLFW.GLFW_MOUSE_BUTTON_LEFT;
		String prefix = leftButton ? "left_cps" : "right_cps";
		int low = (int) MathHelper.clamp(numOpt(module, prefix + "_min"), 1.0, 150.0);
		int high = (int) MathHelper.clamp(numOpt(module, prefix + "_max"), low, 150.0);

		if (!clicker.started) {
			clicker.start(low, now);
		}
		clicker.ramp(now, low, high);

		// Every generated press goes into vanilla's key-press queue and is handled by
		// the game's own attack/use loops. This lets both buttons run up to the max CPS
		// (150), not only one click per tick.
		int budget = MAX_CLICKS_PER_FRAME;
		while (budget-- > 0 && now >= clicker.nextClick) {
			if (now < pauseUntil) {
				break;
			}
			click(client, module, clicker.button);
			clicker.lastClickSerial = tickSerial;
			clicker.nextClick = now + nextInterval(clicker.cps, low, high);
			maybePause(module, now);
		}
	}

	/**
	 * Delivers one click the same way the OS would: a press immediately followed by a
	 * release, both handed to the client's mouse handler.
	 */
	private static void click(MinecraftClient client, Module module, int button) {
		MouseAccessor accessor = (MouseAccessor) client.mouse;
		long handle = client.getWindow().getHandle();
		MouseInput input = new MouseInput(button, 0);
		accessor.nyx$onMouseButton(handle, input, GLFW.GLFW_PRESS);
		accessor.nyx$onMouseButton(handle, input, GLFW.GLFW_RELEASE);

		// A physically held button stays down between clicks. Restoring that state makes
		// block breaking and held item use continue exactly as they do for a real mouse;
		// it does not queue another click.
		if (isButtonDown(client, button)) {
			KeyBinding.setKeyPressed(InputUtil.Type.MOUSE.createFromCode(button), true);
		}

		if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
			// Vanilla stops attacking for 10 ticks after a swing that hit nothing, which
			// would cut a 20 CPS setting down to 2 swings per second. Clearing the timer
			// now lets the queued click be processed by the tick, and the doAttack mixin
			// clears it again for each further click of the tick.
			pendingGeneratedAttacks++;
			((MinecraftClientAccessor) client).nyx$setAttackCooldown(0);
			if (bool(module, "jitter")) {
				jitter(client.player);
			}
		}
		while (clickTimes.size() > 0 && clickTimes.size() >= 512) {
			clickTimes.pollFirst();
		}
		clickTimes.addLast(System.nanoTime());
	}

	/** Small cursor shake while clicking, like a human jitter click. */
	private static void jitter(ClientPlayerEntity player) {
		float yaw = (random.nextFloat() - 0.5f) * 1.2f;
		float pitch = (random.nextFloat() - 0.5f) * 0.8f;
		float newYaw = player.getYaw() + yaw;
		float newPitch = MathHelper.clamp(player.getPitch() + pitch, -90.0f, 90.0f);
		player.setYaw(newYaw);
		player.setPitch(newPitch);
		player.lastYaw = newYaw;
		player.lastPitch = newPitch;
	}

	/**
	 * Randomization mode EXTRA and EXTRA+ stop clicking for a short random moment now
	 * and then, like a hand hesitating. The chance is per click, so pauses are rare.
	 */
	private static void maybePause(Module module, long now) {
		String mode = mode(module, "randomization");
		double chance = switch (mode) {
			case "EXTRA" -> 0.006;
			case "EXTRA+" -> 0.012;
			default -> 0.0;
		};
		if (chance <= 0.0 || random.nextDouble() >= chance) {
			return;
		}
		long min = "EXTRA+".equals(mode) ? 120_000_000L : 80_000_000L;
		long max = "EXTRA+".equals(mode) ? 600_000_000L : 250_000_000L;
		pauseUntil = now + min + (long) (random.nextDouble() * (max - min));
	}

	/**
	 * Interval to the next click for the current rung of the ladder, with a little
	 * timing noise. The result is clamped so the rate can never leave [min, max].
	 */
	private static long nextInterval(double cps, int minCps, int maxCps) {
		long fastest = NANOS_PER_SECOND / maxCps;
		long slowest = NANOS_PER_SECOND / minCps;
		double base = NANOS_PER_SECOND / Math.max(0.5, cps);
		double noise = switch (mode(Modules.get(Modules.AUTO_CLICKER), "randomization")) {
			case "EXTRA" -> 0.10;
			case "EXTRA+" -> 0.16;
			default -> 0.04;
		};
		double jitter = 1.0 + (random.nextDouble() * 2.0 - 1.0) * noise;
		long nanos = (long) (base * jitter);
		return Math.max(fastest, Math.min(slowest, nanos));
	}

	/**
	 * Break Blocks: pause clicking while a block is being broken. The Break Blocks
	 * Delay first waits a random number of ticks, and the Break Blocks Whitelist
	 * keeps clicking while a listed item is held.
	 */
	private static boolean breakBlocksPause(MinecraftClient client, Module module) {
		if (!bool(module, "break_blocks")) {
			breakDelayArmed = false;
			return false;
		}
		boolean breaking = client.interactionManager.isBreakingBlock();
		if (!breaking) {
			breakDelayArmed = false;
			return false;
		}
		if (!breakDelayArmed) {
			breakDelayArmed = true;
			int delay = (int) MathHelper.clamp(num(module, "break_blocks_delay"), 0.0, 20.0);
			breakDelayUntilTick = tickSerial + (delay <= 0 ? 0 : random.nextInt(delay + 1));
		}
		if (tickSerial < breakDelayUntilTick) {
			return false;
		}
		String whitelist = text(module, "break_blocks_whitelist");
		if (whitelist.isBlank()) {
			return true;
		}
		return !AimAssist.matchesList(client.player, whitelist);
	}

	/** Trigger Mode: click only when the crosshair is over an entity. */
	private static boolean triggerModeOk(MinecraftClient client, Module module) {
		if (!bool(module, "trigger_mode")) {
			return true;
		}
		if (!(client.crosshairTarget instanceof EntityHitResult hit)) {
			return false;
		}
		Entity entity = hit.getEntity();
		return entity != null && entity != client.player;
	}

	private static boolean isButtonDown(MinecraftClient client, int button) {
		Window window = client.getWindow();
		return window != null && GLFW.glfwGetMouseButton(window.getHandle(), button) == GLFW.GLFW_PRESS;
	}

	private static boolean bool(Module module, String optionId) {
		Option o = module.getOption(optionId);
		return o != null && o.isEnabled();
	}

	private static double num(Module module, String optionId) {
		Option o = module.getOption(optionId);
		return o == null ? 0 : o.getValue();
	}

	private static double numOpt(Module module, String optionId) {
		Option o = module.getOption(optionId);
		return o == null ? 0 : o.getNumberValue();
	}

	private static String mode(Module module, String optionId) {
		Option o = module == null ? null : module.getOption(optionId);
		return o == null ? "" : o.getMode();
	}

	private static String text(Module module, String optionId) {
		Option o = module.getOption(optionId);
		return o == null ? "" : o.getText();
	}

	/** Per-button timing and CPS-ladder state. */
	private static final class Clicker {
		private final int button;
		private boolean started;
		private boolean climbing = true;
		private double cps;
		private long nextRamp;
		private long nextClick;
		private long lastClickSerial = -1L;

		private Clicker(int button) {
			this.button = button;
		}

		private void start(int minCps, long now) {
			this.started = true;
			this.cps = minCps;
			this.climbing = true;
			this.nextRamp = now + RAMP_STEP_NANOS;
			this.nextClick = now;
		}

		/**
		 * Moves the target CPS along the ladder in about eight steps from min to max.
		 * For example 8 to 150 reaches 150 in about one second, so a high CPS setting
		 * works right away instead of staying near the minimum for a long time.
		 */
		private void ramp(long now, int minCps, int maxCps) {
			int steps = 0;
			while (now >= nextRamp && steps++ < MAX_RAMP_STEPS_PER_FRAME) {
				if (maxCps <= minCps) {
					cps = minCps;
				} else if (climbing) {
					double step = Math.max(1.0, (maxCps - minCps) / 8.0);
					cps = Math.min(maxCps, cps + step);
					if (cps >= maxCps) {
						cps = maxCps;
						climbing = false;
					}
				} else {
					double step = Math.max(1.0, (maxCps - minCps) / 8.0) * (1.0 + random.nextDouble() * 0.5);
					cps = Math.max(minCps, cps - step);
					if (cps <= minCps) {
						cps = minCps;
						climbing = true;
					}
				}
				nextRamp += RAMP_STEP_NANOS + (long) (random.nextDouble() * RAMP_STEP_JITTER_NANOS);
			}
			cps = Math.max(minCps, Math.min(maxCps, cps));
		}

		private void reset() {
			started = false;
			lastClickSerial = -1L;
			climbing = true;
			cps = 0.0;
			nextRamp = 0L;
			nextClick = 0L;
		}
	}
}
