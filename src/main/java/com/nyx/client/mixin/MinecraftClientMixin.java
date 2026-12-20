package com.nyx.client.mixin;

import com.nyx.client.module.AimAssist;

import net.minecraft.client.MinecraftClient;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Runs AimAssist once per rendered frame, so the eased aim motion is smooth
 * at any frame rate instead of stepping at 20 ticks per second.
 */
@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {
	@Inject(method = "render(Z)V", at = @At("HEAD"))
	private void nyx$onFrame(boolean tick, CallbackInfo ci) {
		AimAssist.onFrame(MinecraftClient.getInstance());
	}
}
