package com.nyx.client.config;

import java.util.Locale;

import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.Window;

import org.lwjgl.glfw.GLFW;

/**
 * Keybind codes. A keyboard key uses its GLFW key code (0 and up). A mouse button
 * uses {@link #MOUSE_BASE} plus its GLFW mouse button code, so left, right, middle
 * and side buttons live in the same int as keyboard keys. Settings and the menu
 * key both use this format.
 */
public final class Keybind {
	/** Mouse button codes start here: MOUSE_BASE + GLFW mouse button (0 = left). */
	public static final int MOUSE_BASE = 1000;
	/** Last mouse button that can be bound (GLFW has buttons 0 to 7). */
	public static final int MAX_MOUSE_BUTTON = 7;

	private Keybind() {
	}

	/** True when the code is a mouse button. */
	public static boolean isMouse(int code) {
		return code >= MOUSE_BASE && code <= MOUSE_BASE + MAX_MOUSE_BUTTON;
	}

	/** Keybind code for a GLFW mouse button. */
	public static int mouseCode(int button) {
		return MOUSE_BASE + button;
	}

	/** GLFW mouse button for a mouse keybind code. */
	public static int mouseButton(int code) {
		return code - MOUSE_BASE;
	}

	/** True while the bound keyboard key or mouse button is held down. */
	public static boolean isDown(Window window, int code) {
		if (window == null || code < 0) return false;
		if (isMouse(code)) {
			return GLFW.glfwGetMouseButton(window.getHandle(), mouseButton(code)) == GLFW.GLFW_PRESS;
		}
		return InputUtil.isKeyPressed(window, code);
	}

	/** Name shown in the GUI, for example "RIGHT ALT", "MOUSE LEFT" or "MOUSE 4". */
	public static String name(int code) {
		if (code < 0) return "NONE";
		if (isMouse(code)) {
			int button = mouseButton(code);
			return switch (button) {
				case GLFW.GLFW_MOUSE_BUTTON_LEFT -> "MOUSE LEFT";
				case GLFW.GLFW_MOUSE_BUTTON_RIGHT -> "MOUSE RIGHT";
				case GLFW.GLFW_MOUSE_BUTTON_MIDDLE -> "MOUSE MIDDLE";
				default -> "MOUSE " + (button + 1);
			};
		}
		try {
			String name = InputUtil.Type.KEYSYM.createFromCode(code).getLocalizedText().getString();
			return name.toUpperCase(Locale.ROOT);
		} catch (Exception e) {
			return "KEY " + code;
		}
	}
}
