package com.nyx.client;

import java.util.LinkedHashMap;
import java.util.Map;

import com.nyx.client.config.ConfigManager;
import com.nyx.client.config.Keybind;
import com.nyx.client.config.NyxConfig;
import com.nyx.client.gui.ClickGuiScreen;
import com.nyx.client.gui.UiSound;
import com.nyx.client.hud.HudManager;
import com.nyx.client.module.AutoClicker;
import com.nyx.client.module.HitFlick;
import com.nyx.client.module.Module;
import com.nyx.client.module.ModuleType;
import com.nyx.client.module.Modules;
import com.nyx.client.module.Option;
import com.nyx.client.module.PearlCatch;
import com.nyx.client.module.SpearLunge;
import com.nyx.client.module.OptionType;
import com.nyx.client.notify.NotificationManager;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.util.InputUtil;

/**
 * NYX client entry point.
 * Loads the config, watches the menu key (Right Alt by default) and runs module ticks.
 */
public class NyxClient implements ClientModInitializer {
	public static final String MOD_ID = "nyx";

	private static boolean keyHeld = false;
	private static boolean suppressKey = false;
	private static final Map<String, Boolean> MODULE_KEY_HELD = new LinkedHashMap<>();

	@Override
	public void onInitializeClient() {
		UiSound.registerAll();
		ConfigManager.load();
		loadModules();

		ClientTickEvents.END_CLIENT_TICK.register(NyxClient::onEndTick);
		HudRenderCallback.EVENT.register((ctx, tickCounter) -> HudManager.renderHud(ctx));
	}

	/** After a key is bound in the GUI, ignore that key until it is released. */
	public static void suppressKeyUntilRelease() {
		suppressKey = true;
		keyHeld = true;
	}

	private static void onEndTick(MinecraftClient client) {
		AutoClicker.onTick();
		HitFlick.onTick(client);
		handleModuleKeys(client);

		boolean down = Keybind.isDown(client.getWindow(), ConfigManager.get().menuKey);

		if (suppressKey) {
			if (!down) suppressKey = false;
			keyHeld = down;
			return;
		}

		if (down && !keyHeld) {
			keyHeld = true;
			Screen current = client.currentScreen;
			if (current == null) {
				client.setScreen(new ClickGuiScreen());
			} else if (current instanceof ClickGuiScreen) {
				UiSound.close();
				client.setScreen(null);
			}
		} else if (!down) {
			keyHeld = false;
		}
	}

	/** Toggles modules when their bound key is pressed. Only runs in game with no screen open. */
	private static void handleModuleKeys(MinecraftClient client) {
		if (client.getWindow() == null) return;
		boolean canToggle = client.currentScreen == null && client.getOverlay() == null
				&& client.player != null && client.isWindowFocused();
		for (Module m : Modules.all()) {
			if (m.getType() != ModuleType.TOGGLE) continue;
			int key = ConfigManager.getModuleKey(m.getId());
			boolean down = key >= 0 && Keybind.isDown(client.getWindow(), key);
			boolean was = Boolean.TRUE.equals(MODULE_KEY_HELD.get(m.getId()));
			MODULE_KEY_HELD.put(m.getId(), down);
			if (down && !was && canToggle) {
				if (Modules.SPEAR_LUNGE.equals(m.getId())) {
					// SpearLunge uses its bind as a jab key while it is on.
					SpearLunge.trigger(client);
					continue;
				}
				if (Modules.PEARL_CATCH.equals(m.getId())) {
					// PearlCatch uses its bind as the start key while it is on.
					PearlCatch.trigger(client);
					continue;
				}
				m.toggle();
				saveAll();
				UiSound.toggle(m.isEnabled());
				NotificationManager.moduleToggle(m);
			}
		}
	}

	/* ---------- config <-> modules ---------- */

	public static void loadModules() {
		NyxConfig cfg = ConfigManager.get();
		for (Module m : Modules.all()) {
			switch (m.getType()) {
				case TOGGLE -> m.setEnabled(Boolean.TRUE.equals(cfg.toggles.get(m.getId())));
				case SLIDER -> {
					Double value = cfg.sliders.get(m.getId());
					m.setValue(value == null ? m.getDefaultValue() : value);
				}
				case MODE -> {
					String mode = cfg.modes.get(m.getId());
					if (mode != null) m.setMode(mode);
				}
			}
			for (Option o : m.getSettings()) {
				String key = m.getId() + "." + o.getId();
				switch (o.getType()) {
					case TOGGLE -> {
						Boolean value = cfg.toggles.get(key);
						if (value != null) o.setEnabled(value);
					}
					case SLIDER -> {
						Double value = cfg.sliders.get(key);
						if (value != null) o.setValue(value);
					}
					case MODE -> {
						String mode = cfg.modes.get(key);
						if (mode != null) o.setMode(mode);
					}
					case TEXT, NUMBER, MULTI -> {
						String value = cfg.texts.get(key);
						if (value != null) o.setText(value);
					}
				}
			}
		}
	}

	public static void saveAll() {
		NyxConfig cfg = ConfigManager.get();
		for (Module m : Modules.all()) {
			switch (m.getType()) {
				case TOGGLE -> cfg.toggles.put(m.getId(), m.isEnabled());
				case SLIDER -> cfg.sliders.put(m.getId(), m.getValue());
				case MODE -> cfg.modes.put(m.getId(), m.getMode());
			}
			for (Option o : m.getSettings()) {
				String key = m.getId() + "." + o.getId();
				switch (o.getType()) {
					case TOGGLE -> cfg.toggles.put(key, o.isEnabled());
					case SLIDER -> cfg.sliders.put(key, o.getValue());
					case MODE -> cfg.modes.put(key, o.getMode());
					case TEXT, NUMBER, MULTI -> cfg.texts.put(key, o.getText());
				}
			}
		}
		ConfigManager.save();
	}
}
