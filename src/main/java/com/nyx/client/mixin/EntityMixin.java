package com.nyx.client.mixin;

import com.nyx.client.module.FreeCam;
import com.nyx.client.module.FreeLook;

import net.minecraft.entity.Entity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Sends the mouse look of the player to FreeCam or FreeLook while they are on,
 * so the player body keeps its real yaw and pitch.
 */
@Mixin(Entity.class)
public abstract class EntityMixin {
	@Inject(method = "changeLookDirection(DD)V", at = @At("HEAD"), cancellable = true)
	private void nyx$changeLookDirection(double cursorDeltaX, double cursorDeltaY, CallbackInfo ci) {
		Entity self = (Entity) (Object) this;
		if (FreeCam.captureLook(self, cursorDeltaX, cursorDeltaY)
				|| FreeLook.captureLook(self, cursorDeltaX, cursorDeltaY)) {
			ci.cancel();
		}
	}
}
