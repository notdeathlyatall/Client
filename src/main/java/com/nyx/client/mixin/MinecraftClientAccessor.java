package com.nyx.client.mixin;

import net.minecraft.client.MinecraftClient;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Gives AutoClicker access to the vanilla miss timer, so a generated click is
 * not thrown away by the 10 tick penalty after a swing that hit nothing.
 */
@Mixin(MinecraftClient.class)
public interface MinecraftClientAccessor {
	@Accessor("attackCooldown")
	void nyx$setAttackCooldown(int value);
}
