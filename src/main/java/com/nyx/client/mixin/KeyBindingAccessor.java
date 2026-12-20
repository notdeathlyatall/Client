package com.nyx.client.mixin;

import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Gives SnapTap access to the key a binding is bound to, so it can check
 * whether that key is suppressed by a newer key of the same group.
 */
@Mixin(KeyBinding.class)
public interface KeyBindingAccessor {
	@Accessor("boundKey")
	InputUtil.Key nyx$getBoundKey();
}
