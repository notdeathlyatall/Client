package com.nyx.client.mixin;

import com.nyx.client.module.AimAssist;
import com.nyx.client.module.AutoClicker;
import com.nyx.client.module.AutoMace;
import com.nyx.client.module.BackTrack;
import com.nyx.client.module.HitFlick;
import com.nyx.client.module.BlockHit;
import com.nyx.client.module.FreeCam;
import com.nyx.client.module.FreeLook;
import com.nyx.client.module.HandAura;
import com.nyx.client.module.PearlCatch;
import com.nyx.client.module.CustomSky;
import com.nyx.client.module.Scaffold;
import com.nyx.client.module.SnapTap;
import com.nyx.client.module.SpearLunge;
import com.nyx.client.module.Triggerbot;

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
		SpearLunge.onFrame(client);
		FreeLook.onFrame(client);
		FreeCam.onFrame(client);
		PearlCatch.onFrame(client);
		Triggerbot.onFrame(client);
		AutoMace.onFrame(client);
		HitFlick.onFrame(client);
		BackTrack.onFrame(client);
		HandAura.onFrame(client);
		CustomSky.onFrame(client);
	}

	@Inject(method = "doAttack()Z", at = @At("RETURN"))
	private void nyx$afterAttack(CallbackInfoReturnable<Boolean> cir) {
		MinecraftClient client = MinecraftClient.getInstance();
		HitFlick.afterAttack(client, cir.getReturnValueZ());
		if (cir.getReturnValueZ()) {
			BlockHit.onAttack(client);
		}
	}

	@Inject(method = "doItemUse()V", at = @At("HEAD"), cancellable = true)
	private void nyx$beforeItemUse(CallbackInfo ci) {
		if (FreeCam.isActive()) {
			ci.cancel();
			return;
		}
		if (BlockHit.cancelManualUse()) {
			ci.cancel();
		}
	}

	@Inject(method = "doAttack()Z", at = @At("HEAD"))
	private void nyx$beforeAttack(CallbackInfoReturnable<Boolean> cir) {
		if (FreeCam.isActive()) {
			// The camera is away from the body, so an attack would not match your look.
			cir.setReturnValue(false);
			return;
		}
		if (AutoClicker.consumeGeneratedAttack()) {
			// A click that was just generated must not be cut down by the 10 tick
			// penalty vanilla applies after a swing that hit nothing.
			((MinecraftClientAccessor) (Object) this).nyx$setAttackCooldown(0);
		}
		BackTrack.onAttackStart(MinecraftClient.getInstance());
		HitFlick.beforeAttack(MinecraftClient.getInstance());
	}
}
