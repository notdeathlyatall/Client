package com.nyx.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.nyx.client.NyxClient;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.SimpleOption;

/**
 * Fullbright: makes the gamma option read as 10.0 while the module is on.
 * The saved options file is not touched.
 */
@Mixin(SimpleOption.class)
public abstract class SimpleOptionMixin {
	@Inject(method = "getValue", at = @At("HEAD"), cancellable = true)
	private void nyx$fullbright(CallbackInfoReturnable<Object> cir) {
		SimpleOption<?> self = (SimpleOption<?>) (Object) this;
		MinecraftClient client = MinecraftClient.getInstance();
		if (client != null && client.options != null
				&& self == client.options.getGamma()
				&& NyxClient.isFullbright()) {
			cir.setReturnValue(10.0d);
		}
	}
}
