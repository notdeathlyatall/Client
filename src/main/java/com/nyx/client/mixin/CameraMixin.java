package com.nyx.client.mixin;

import com.nyx.client.module.FreeCam;
import com.nyx.client.module.FreeLook;

import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * After the camera updates for the frame, FreeCam or FreeLook can put its own
 * position and rotation on the camera. The setters are shadows of the real
 * Camera methods, so the game finds them in every version of the mappings.
 */
@Mixin(Camera.class)
public abstract class CameraMixin {
	@Shadow
	protected abstract void setRotation(float yaw, float pitch);

	@Shadow
	protected abstract void setPos(double x, double y, double z);

	@Inject(method = "update(Lnet/minecraft/world/World;Lnet/minecraft/entity/Entity;ZZF)V", at = @At("TAIL"))
	private void nyx$afterCameraUpdate(World world, Entity focusedEntity, boolean thirdPerson,
			boolean inverseView, float tickDelta, CallbackInfo ci) {
		if (!(focusedEntity instanceof ClientPlayerEntity p)) return;
		if (FreeCam.overrideCamera(p)) {
			Vec3d pos = FreeCam.cameraPos();
			setPos(pos.x, pos.y, pos.z);
			setRotation(FreeCam.cameraYaw(), FreeCam.cameraPitch());
			return;
		}
		if (FreeLook.overrideCamera(p)) {
			setRotation(FreeLook.cameraYaw(), FreeLook.cameraPitch());
		}
	}
}
