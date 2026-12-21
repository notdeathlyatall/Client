package com.nyx.client.gui;

import com.nyx.client.config.ConfigManager;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;

/**
 * Small UI sounds. Controlled by the "UI SOUNDS" toggle in Settings > GENERAL.
 */
public final class UiSound {
	private UiSound() {
	}

	public static boolean enabled() {
		Boolean v = ConfigManager.get().toggles.get("ui.sounds");
		return v == null || v;
	}

	public static void click() {
		play(SoundEvents.UI_BUTTON_CLICK, 1.0f);
	}

	public static void toggle(boolean on) {
		play(SoundEvents.UI_BUTTON_CLICK, on ? 1.35f : 0.8f);
	}

	public static void favorite() {
		play(SoundEvents.UI_BUTTON_CLICK, 1.7f);
		play(SoundEvents.UI_BUTTON_CLICK, 2.0f);
	}

	private static void play(net.minecraft.registry.entry.RegistryEntry<SoundEvent> event, float pitch) {
		if (!enabled()) return;
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc == null || mc.player == null) return;
		mc.getSoundManager().play(PositionedSoundInstance.ui(event, pitch));
	}
}
