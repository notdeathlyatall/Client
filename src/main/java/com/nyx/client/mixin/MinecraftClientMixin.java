package com.nyx.client.mixin;

import com.nyx.client.module.AimAssist;
import com.nyx.client.module.AutoClicker;
import com.nyx.client.module.BlockHit;
import com.nyx.client.module.Scaffold;
import com.nyx.client.module.SnapTap;

import net.minecraft.client.MinecraftClient;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Runs the per-frame work once per rendered frame, so the eased aim motion, the
 * generated clicks and the snap tap keys all follow the real input rate instead
 * of stepping at 20 ticks per second. Also clears the vanilla miss timer for
 * each generated AutoClicker swing.
 */
@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {
	@Inject(method = "render(Z)V", at = @At("HEAD"))
	private void nyx$onFrame(boolean tick, CallbackInfo ci) {
		MinecraftClient client = MinecraftClient.getInstance();
		AimAssist.onFrame(client);
		AutoClicker.onFrame(client);
		BlockHit.onFrame(client);
		Scaffold.onFrame(client);
		SnapTap.onFrame(client);
	}

	@Inject(method = "doAttack()Z", at = @At("RETURN"))
	private void nyx$afterAttack(CallbackInfoReturnable<Boolean> cir) {
		if (cir.getReturnValueZ()) {
			BlockHit.onAttack(MinecraftClient.getInstance());
		}
	}

	@Inject(method = "doItemUse()V", at = @At("HEAD"), cancellable = true)
	private void nyx$beforeItemUse(CallbackInfo ci) {
		Scaffold.onItemUsePre(MinecraftClient.getInstance());
		if (BlockHit.cancelManualUse()) {
			ci.cancel();
		}
	}

	@Inject(method = "doItemUse()V", at = @At("RETURN"))
	private void nyx$afterItemUse(CallbackInfo ci) {
		Scaffold.onItemUsePost(MinecraftClient.getInstance());
	}

	@Inject(method = "doAttack()Z", at = @At("HEAD"))
	private void nyx$beforeAttack(CallbackInfoReturnable<Boolean> cir) {
		if (AutoClicker.consumeGeneratedAttack()) {
			// A click that was just generated must not be cut down by the 10 tick
			// penalty vanilla applies after a swing that hit nothing.
			((MinecraftClientAccessor) (Object) this).nyx$setAttackCooldown(0);
		}
	}
}
