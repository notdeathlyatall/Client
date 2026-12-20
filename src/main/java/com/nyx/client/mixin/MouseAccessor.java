package com.nyx.client.mixin;

import net.minecraft.client.Mouse;
import net.minecraft.client.input.MouseInput;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Gives AutoClicker access to {@code Mouse#onMouseButton}, the private method
 * the GLFW mouse callback routes every real button press and release through.
 */
@Mixin(Mouse.class)
public interface MouseAccessor {
	@Invoker("onMouseButton")
	void nyx$onMouseButton(long window, MouseInput input, int action);
}
