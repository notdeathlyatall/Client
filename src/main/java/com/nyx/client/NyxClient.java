package com.nyx.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.nyx.client.config.ConfigManager;
import com.nyx.client.config.NyxConfig;
import com.nyx.client.gui.ClickGuiScreen;
import com.nyx.client.module.Module;
import com.nyx.client.module.ModuleType;
import com.nyx.client.module.Modules;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;

/**
 * NYX client entry point.
 * Loads the config, watches the menu key (Right Alt by default) and draws the module HUD.
 */
public class NyxClient implements ClientModInitializer {
	public static final String MOD_ID = "nyx";

	private static boolean keyHeld = false;
	private static boolean suppressKey = false;

	@Override
	public void onInitializeClient() {
		ConfigManager.load();
		loadModules();

		ClientTickEvents.END_CLIENT_TICK.register(NyxClient::onEndTick);
		HudElementRegistry.attachElementAfter(VanillaHudElements.MISC_OVERLAYS,
				Identifier.of(MOD_ID, "module_list"), NyxClient::renderModuleList);
	}

	/** True when the Fullbright module is on. Read by the gamma mixin. */
	public static boolean isFullbright() {
		Module m = Modules.get(Modules.FULLBRIGHT);
		return m != null && m.isEnabled();
	}

	/** After a key is bound in the GUI, ignore that key until it is released. */
	public static void suppressKeyUntilRelease() {
		suppressKey = true;
		keyHeld = true;
	}

	private static void onEndTick(MinecraftClient client) {
		boolean down = InputUtil.isKeyPressed(client.getWindow(), ConfigManager.get().menuKey);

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
				client.setScreen(null);
			}
		} else if (!down) {
			keyHeld = false;
		}
	}

	/** Draws the active modules in the top right corner. Style comes from the HUD Style module. */
	private static void renderModuleList(DrawContext context, RenderTickCounter tickCounter) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client == null || client.player == null || client.options.hudHidden) return;

		Module hud = Modules.get(Modules.HUD_STYLE);
		if (hud == null) return;
		String style = hud.getMode();
		if ("OFF".equals(style)) return;

		List<Module> active = Modules.enabledModules();
		if (active.isEmpty()) return;

		List<String> lines = new ArrayList<>();
		for (Module m : active) {
			String name = m.getName().toUpperCase(Locale.ROOT);
			if ("FULL".equals(style)) name = name + " [" + m.getCategory().title + "]";
			lines.add(name);
		}
		lines.sort((a, b) -> Integer.compare(client.textRenderer.getWidth(b), client.textRenderer.getWidth(a)));

		int right = client.getWindow().getScaledWidth() - 4;
		int y = 4;
		for (String line : lines) {
			int width = client.textRenderer.getWidth(line);
			int x = right - width - 6;
			context.fill(x, y, right, y + 12, 0xD8050208);
			context.fill(right - 2, y, right, y + 12, 0xFFA855F7);
			context.drawText(client.textRenderer, line, x + 3, y + 2, 0xFFEFE6FF, false);
			y += 12;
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
		}
		ConfigManager.save();
	}
}
