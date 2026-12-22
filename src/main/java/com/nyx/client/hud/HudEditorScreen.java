package com.nyx.client.hud;

import org.lwjgl.glfw.GLFW;

import com.nyx.client.config.ConfigManager;
import com.nyx.client.gui.ClickGuiScreen;
import com.nyx.client.gui.UiSound;
import com.nyx.client.notify.NotificationManager;
import com.nyx.client.theme.ThemeManager;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;

/**
 * HUD edit mode. Drag elements, resize the map with its corner handle,
 * G = snap to grid, R = reset all, right click = reset one element.
 */
public class HudEditorScreen extends Screen {
	private final ThemeManager.Palette pal = ThemeManager.palette();
	private String dragElement = null;
	private boolean resizing = false;
	private double grabDX = 0, grabDY = 0;
	private int guideX = -1, guideY = -1;
	private final java.util.List<int[]> headerHits = new java.util.ArrayList<>();
	private String lastHoverKey = "";
	private boolean hoverReady = false;

	public HudEditorScreen() {
		super(Text.literal("NYX HUD Editor"));
		UiSound.open();
	}

	@Override
	public boolean shouldPause() {
		return false;
	}

	@Override
	public void close() {
		ConfigManager.save();
		if (this.client != null) this.client.setScreen(new ClickGuiScreen("hud", true));
	}

	@Override
	public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
		ctx.fill(0, 0, this.width, this.height, 0xA0050208);
		// Grid
		int grid = 16;
		for (int gx = 0; gx < width; gx += grid) ctx.fill(gx, 0, gx + 1, height, 0x14FFFFFF);
		for (int gy = 0; gy < height; gy += grid) ctx.fill(0, gy, width, gy + 1, 0x14FFFFFF);

		HudManager.renderAll(ctx, this.client);
		NotificationManager.renderHud(ctx, this.client);

		boolean snap = HudManager.bool("hud.editor.snap", true);
		guideX = -1;
		guideY = -1;

		for (int i = 0; i < HudManager.ELEMENTS.length; i++) {
			int[] b = HudManager.BOUNDS[i];
			if (b[2] <= 0 || b[3] <= 0) continue;
			boolean selected = HudManager.ELEMENTS[i].equals(dragElement);
			int c = selected ? pal.accent : pal.primary;
			// Outline
			ctx.fill(b[0] - 1, b[1] - 1, b[0] + b[2] + 1, b[1], c);
			ctx.fill(b[0] - 1, b[1] + b[3], b[0] + b[2] + 1, b[1] + b[3] + 1, c);
			ctx.fill(b[0] - 1, b[1], b[0], b[1] + b[3], c);
			ctx.fill(b[0] + b[2], b[1], b[0] + b[2] + 1, b[1] + b[3], c);
			// Label
			String label = HudManager.ELEMENT_NAMES[i];
			int lw = textRenderer.getWidth(label) + 6;
			ctx.fill(b[0] - 1, b[1] - 12, b[0] - 1 + lw, b[1] - 1, selected ? pal.primaryDim : pal.panel2);
			ctx.drawText(textRenderer, label, b[0] + 2, b[1] - 10, selected ? pal.white : pal.accent, false);

			if (HudManager.ELEMENTS[i].equals("map")) {
				// Resize handle (bottom right)
				int hx = b[0] + b[2] - 7, hy = b[1] + b[3] - 7;
				ctx.fill(hx, hy, hx + 7, hy + 7, pal.primary);
				ctx.fill(hx + 1, hy + 1, hx + 6, hy + 6, pal.accent);
			}
			if (selected) {
				int cx = b[0] + b[2] / 2;
				int cy = b[1] + b[3] / 2;
				if (Math.abs(cx - width / 2) <= 8) guideX = width / 2;
				if (Math.abs(cy - height / 2) <= 8) guideY = height / 2;
			}
		}

		// Screen center guides
		if (guideX >= 0) {
			ctx.fill(guideX, 0, guideX + 1, height, pal.accent);
			hookSnapCenter();
		}
		if (guideY >= 0) ctx.fill(0, guideY, width, guideY + 1, pal.accent);

		// Header bar
		headerHits.clear();
		ctx.fill(0, 0, width, 20, 0xE80D0616);
		ctx.fill(0, 20, width, 21, pal.line2);
		ctx.drawText(textRenderer, "HUD EDITOR  //  DRAG TO MOVE  -  CORNER HANDLE RESIZES MAP  -  RIGHT CLICK RESETS ELEMENT",
				8, 6, pal.accent, false);
		String hint = "R: RESET ALL   ESC: DONE";
		int hx = width - 8 - textRenderer.getWidth(hint);
		ctx.drawText(textRenderer, hint, hx, 6, pal.muted, false);
		String gridLabel = "GRID SNAP: " + (snap ? "ON" : "OFF") + " (G)";
		int gw = textRenderer.getWidth(gridLabel) + 10;
		int gx = hx - 8 - gw;
		java.util.List<int[]> hits = new java.util.ArrayList<>();
		boolean hoverGrid = mouseX >= gx && mouseX < gx + gw && mouseY >= 2 && mouseY < 18;
		ctx.fill(gx, 2, gx + gw, 18, hoverGrid ? pal.accent : pal.line2);
		ctx.fill(gx + 1, 3, gx + gw - 1, 17, snap ? pal.primaryDim : pal.panel2);
		ctx.drawText(textRenderer, gridLabel, gx + 5, 6, hoverGrid ? pal.white : pal.text, false);
		headerHits.add(new int[] { gx, 2, gw, 16 });
		updateHover(mouseX, mouseY);
	}

	/** Id of the element under the cursor, or empty when there is none. */
	private String hoverKeyAt(double mx, double my) {
		for (int i = 0; i < headerHits.size(); i++) {
			int[] h = headerHits.get(i);
			if (mx >= h[0] && mx < h[0] + h[2] && my >= h[1] && my < h[1] + h[3]) return "head:" + i;
		}
		int idx = topElementAt(mx, my);
		return idx < 0 ? "" : "el:" + HudManager.ELEMENTS[idx];
	}

	private void updateHover(double mx, double my) {
		String key = hoverKeyAt(mx, my);
		if (!hoverReady) {
			hoverReady = true;
			lastHoverKey = key;
			return;
		}
		if (key.equals(lastHoverKey)) return;
		lastHoverKey = key;
		if (key.isEmpty() || dragElement != null) return;
		UiSound.hover();
	}

	// Center snap target: the editor clamps positions against the screen center alignment.
	private int snapCenterX = -1, snapCenterY = -1;

	private void hookSnapCenter() {
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		double mx = click.x(), my = click.y();
		for (int[] h : headerHits) {
			if (mx >= h[0] && mx < h[0] + h[2] && my >= h[1] && my < h[1] + h[3]) {
				boolean on = !HudManager.bool("hud.editor.snap", true);
				HudManager.setBool("hud.editor.snap", on);
				UiSound.toggle(on);
				return true;
			}
		}
		int idx = topElementAt(mx, my);
		if (idx < 0) return true;
		String el = HudManager.ELEMENTS[idx];
		if (click.button() == 1) {
			HudManager.resetElement(el);
			UiSound.click();
			return true;
		}
		if (click.button() != 0) return true;
		int[] b = HudManager.BOUNDS[idx];
		if (el.equals("map") && mx >= b[0] + b[2] - 9 && my >= b[1] + b[3] - 9) {
			dragElement = el;
			resizing = true;
			UiSound.click();
			return true;
		}
		dragElement = el;
		resizing = false;
		grabDX = mx - b[0];
		grabDY = my - b[1];
		UiSound.click();
		return true;
	}

	@Override
	public boolean mouseDragged(Click click, double offsetX, double offsetY) {
		if (dragElement == null) return true;
		int idx = indexOf(dragElement);
		if (idx < 0) return true;
		double mx = click.x(), my = click.y();
		int sw = this.width, sh = this.height;
		boolean snap = HudManager.bool("hud.editor.snap", true);
		int grid = 8;
		if (dragElement.equals("map") && resizing) {
			int[] b = HudManager.BOUNDS[idx];
			int target = (int) Math.max(mx - b[0], my - b[1]) + 1;
			target = Math.max(40, target);
			if (snap) target = Math.round(target / (float) grid) * grid;
			int maxSize = Math.min(sw, sh);
			target = Math.min(target, maxSize);
			// Map size slider excludes global scale; store raw size = target / globalScale.
			float gs = (float) Math.max(0.5, Math.min(2.0, HudManager.num("hud.scale", 1.0)));
			HudManager.setNum("hud.map.size", Math.max(40, Math.min(400, Math.round(target / gs / 4f) * 4)));
			return true;
		}
		int[] b = HudManager.BOUNDS[idx];
		int w = b[2], h = b[3];
		int nx = (int) Math.round(mx - grabDX);
		int ny = (int) Math.round(my - grabDY);
		if (snap) {
			nx = Math.round(nx / (float) grid) * grid;
			ny = Math.round(ny / (float) grid) * grid;
		}
		nx = Math.max(0, Math.min(sw - w, nx));
		ny = Math.max(0, Math.min(sh - h, ny));
		// Center guides
		if (Math.abs(nx + w / 2 - sw / 2) <= 6) nx = sw / 2 - w / 2;
		if (Math.abs(ny + h / 2 - sh / 2) <= 6) ny = sh / 2 - h / 2;
		if (dragElement.equals("arraylist")) {
			HudManager.setMode("hud.arraylist.corner", "CUSTOM");
			HudManager.setPos("arraylist.x", nx);
			HudManager.setPos("arraylist.y", ny);
		} else {
			HudManager.setPos(dragElement + ".x", nx);
			HudManager.setPos(dragElement + ".y", ny);
		}
		return true;
	}

	@Override
	public boolean mouseReleased(Click click) {
		if (dragElement != null) UiSound.slider();
		dragElement = null;
		resizing = false;
		ConfigManager.save();
		return true;
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		if (input.isEscape()) {
			close();
			return true;
		}
		int key = input.key();
		if (key == GLFW.GLFW_KEY_G) {
			boolean on = !HudManager.bool("hud.editor.snap", true);
			HudManager.setBool("hud.editor.snap", on);
			UiSound.toggle(on);
			return true;
		}
		if (key == GLFW.GLFW_KEY_R) {
			HudManager.resetAll();
			UiSound.click();
			return true;
		}
		if (key == GLFW.GLFW_KEY_F5) {
			HudManager.reloadMap(this.client);
			UiSound.click();
			return true;
		}
		return super.keyPressed(input);
	}

	private static int indexOf(String el) {
		for (int i = 0; i < HudManager.ELEMENTS.length; i++) {
			if (HudManager.ELEMENTS[i].equals(el)) return i;
		}
		return -1;
	}

	private int topElementAt(double mx, double my) {
		for (int i = HudManager.ELEMENTS.length - 1; i >= 0; i--) {
			int[] b = HudManager.BOUNDS[i];
			if (b[2] <= 0 || b[3] <= 0) continue;
			if (mx >= b[0] - 2 && mx <= b[0] + b[2] + 2 && my >= b[1] - 2 && my <= b[1] + b[3] + 2) return i;
		}
		return -1;
	}
}
