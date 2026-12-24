package com.nyx.client.mixin;

import com.nyx.client.module.FreeCam;
import com.nyx.client.module.Scaffold;
import com.nyx.client.module.SnapTap;

import net.minecraft.client.option.KeyBinding;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * While SnapTap holds a newer key of a group, the older keys of that group are
 * reported as not pressed, so the game only sees the key pressed last.
 */
@Mixin(KeyBinding.class)
public abstract class KeyBindingMixin {
	@Inject(method = "isPressed()Z", at = @At("HEAD"), cancellable = true)
	private void nyx$snapTapSuppress(CallbackInfoReturnable<Boolean> cir) {
		KeyBinding self = (KeyBinding) (Object) this;
		if (SnapTap.isBindingSuppressed(self)) {
			cir.setReturnValue(false);
		} else if (FreeCam.isBindingSuppressed(self)) {
			cir.setReturnValue(false);
		} else if (Scaffold.isSneakForced(self)) {
			cir.setReturnValue(true);
		}
	}
}
