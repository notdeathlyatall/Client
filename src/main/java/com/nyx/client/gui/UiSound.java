package com.nyx.client.gui;

import java.util.ArrayList;
import java.util.List;

import com.nyx.client.config.ConfigManager;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

/**
 * Custom NYX UI sounds. Files are in assets/nyx/sounds/ui/*.ogg and listed in
 * assets/nyx/sounds.json. The sound events are registered in the vanilla sound
 * event registry, so the game can always resolve them. Controlled by the
 * "UI SOUNDS" toggle in Settings > GENERAL.
 */
public final class UiSound {
	private static final List<SoundEvent> REGISTERED = new ArrayList<>();
	private static boolean registered = false;

	private static SoundEvent HOVER;
	private static SoundEvent CLICK;
	private static SoundEvent TOGGLE_ON;
	private static SoundEvent TOGGLE_OFF;
	private static SoundEvent FAVORITE;
	private static SoundEvent OPEN;
	private static SoundEvent CLOSE;
	private static SoundEvent SCROLL;
	private static SoundEvent SLIDER;
	private static SoundEvent TYPE;
	private static SoundEvent ERROR;
	private static SoundEvent NOTIFY;

	private UiSound() {
	}

	/** Registers all sound events. Called once when the client starts. */
	public static void registerAll() {
		if (registered) return;
		registered = true;
		HOVER = register("ui.hover");
		CLICK = register("ui.click");
		TOGGLE_ON = register("ui.toggle_on");
		TOGGLE_OFF = register("ui.toggle_off");
		FAVORITE = register("ui.favorite");
		OPEN = register("ui.open");
		CLOSE = register("ui.close");
		SCROLL = register("ui.scroll");
		SLIDER = register("ui.slider");
		TYPE = register("ui.type");
		ERROR = register("ui.error");
		NOTIFY = register("ui.notify");
	}

	private static SoundEvent register(String path) {
		Identifier id = Identifier.of("nyx", path);
		SoundEvent event = SoundEvent.of(id);
		try {
			// The event also works without a registry entry. If the registry is already
			// frozen at client start, keep the plain event so sounds still play.
			Registry.register(Registries.SOUND_EVENT, id, event);
		} catch (Throwable ignored) {
			// Registry closed: SoundEvent.of resolves the sound by its id.
		}
		REGISTERED.add(event);
		return event;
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
		if (!registered || event == null) return;
		if (!enabled()) return;
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc == null) return;
		mc.getSoundManager().play(PositionedSoundInstance.ui(event, pitch));
	}
}
