package com.nyx.client.mixin;

import com.nyx.client.module.FreeCam;
import com.nyx.client.module.FreeLook;

import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * After the camera updates for the frame, FreeCam or FreeLook can put its own
 * position and rotation on the camera.
 */
@Mixin(Camera.class)
public abstract class CameraMixin {
	@Inject(method = "update(Lnet/minecraft/world/World;Lnet/minecraft/entity/Entity;ZZF)V", at = @At("TAIL"))
	private void nyx$afterCameraUpdate(World world, Entity focusedEntity, boolean thirdPerson,
			boolean inverseView, float tickDelta, CallbackInfo ci) {
		if (!(focusedEntity instanceof ClientPlayerEntity p)) return;
		CameraAccessor cam = (CameraAccessor) (Object) this;
		if (FreeCam.overrideCamera(p, cam)) return;
		FreeLook.overrideCamera(p, cam);
	}
}
