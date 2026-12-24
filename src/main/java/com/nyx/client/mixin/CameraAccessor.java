package com.nyx.client.mixin;

import net.minecraft.client.render.Camera;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Gives FreeLook and FreeCam access to the camera position and rotation setters,
 * so they can point the camera without touching the player.
 */
@Mixin(Camera.class)
public interface CameraAccessor {
	@Invoker("setRotation")
	void nyx$setRotation(float yaw, float pitch);

	@Invoker("setPos(DDD)V")
	void nyx$setPos(double x, double y, double z);
}
