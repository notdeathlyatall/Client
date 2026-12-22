package com.nyx.client.gui;

import com.nyx.client.config.ConfigManager;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

/**
 * Custom NYX UI sounds. Files are in assets/nyx/sounds/ui/*.ogg and listed in
 * assets/nyx/sounds.json. Controlled by the "UI SOUNDS" toggle in Settings > GENERAL.
 */
public final class UiSound {
	private static final SoundEvent HOVER = event("ui.hover");
	private static final SoundEvent CLICK = event("ui.click");
	private static final SoundEvent TOGGLE_ON = event("ui.toggle_on");
	private static final SoundEvent TOGGLE_OFF = event("ui.toggle_off");
	private static final SoundEvent FAVORITE = event("ui.favorite");
	private static final SoundEvent OPEN = event("ui.open");
	private static final SoundEvent CLOSE = event("ui.close");
	private static final SoundEvent SCROLL = event("ui.scroll");
	private static final SoundEvent SLIDER = event("ui.slider");
	private static final SoundEvent TYPE = event("ui.type");
	private static final SoundEvent ERROR = event("ui.error");
	private static final SoundEvent NOTIFY = event("ui.notify");

	private UiSound() {
	}

	private static SoundEvent event(String path) {
		return SoundEvent.of(Identifier.of("nyx", path));
	}

	public static boolean enabled() {
		Boolean v = ConfigManager.get().toggles.get("ui.sounds");
		return v == null || v;
	}

	/** Soft blip when the cursor moves onto an element. */
	public static void hover() {
		play(HOVER, 1.0f);
	}

	/** Element click. */
	public static void click() {
		play(CLICK, 1.0f);
	}

	/** Rising tone when something turns on, falling tone when it turns off. */
	public static void toggle(boolean on) {
		play(on ? TOGGLE_ON : TOGGLE_OFF, 1.0f);
	}

	/** Three-note sparkle for favorites. */
	public static void favorite() {
		play(FAVORITE, 1.0f);
	}

	/** Rising sweep when a NYX screen opens. */
	public static void open() {
		play(OPEN, 1.0f);
	}

	/** Falling sweep when a NYX screen closes. */
	public static void close() {
		play(CLOSE, 1.0f);
	}

	/** Tiny tick for scrolling. */
	public static void scroll() {
		play(SCROLL, 1.0f);
	}

	/** Tick when a slider is released. */
	public static void slider() {
		play(SLIDER, 1.0f);
	}

	/** Quiet key tick for text input. */
	public static void type() {
		play(TYPE, 1.0f);
	}

	/** Low double pulse for wrong input. */
	public static void error() {
		play(ERROR, 1.0f);
	}

	/** Rising notification chime for NYX notifications. */
	public static void notifySound() {
		play(NOTIFY, 1.0f);
	}

	private static void play(SoundEvent event, float pitch) {
		if (!enabled()) return;
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc == null || mc.player == null) return;
		mc.getSoundManager().play(PositionedSoundInstance.ui(event, pitch));
	}
}
