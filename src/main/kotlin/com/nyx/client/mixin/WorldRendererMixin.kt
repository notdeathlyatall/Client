package com.nyx.client.mixin

import com.nyx.client.module.BackTrack

import net.minecraft.client.MinecraftClient
import net.minecraft.client.render.Camera
import net.minecraft.client.render.RenderTickCounter
import net.minecraft.client.render.WorldRenderer
import net.minecraft.client.util.memory.ObjectAllocator

import org.joml.Matrix4f
import org.joml.Vector4f
import org.spongepowered.asm.mixin.Mixin
import org.spongepowered.asm.mixin.injection.At
import org.spongepowered.asm.mixin.injection.Inject
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo

/**
 * Runs after the world render of each frame. At this point the world is in
 * the framebuffer and the frame's camera matrices are still known, so
 * BackTrack can draw its server position box at the right place.
 */
@Mixin(WorldRenderer::class)
open class WorldRendererMixin {

	@Inject(method = ["render"], at = [At("TAIL")])
	private fun `nyx$afterWorldRender`(
		allocator: ObjectAllocator, tickCounter: RenderTickCounter, thickFog: Boolean, camera: Camera,
		modelView: Matrix4f, rawProjection: Matrix4f, projection: Matrix4f, fogBuffer: Any,
		fogColor: Vector4f, thickFog2: Boolean, ci: CallbackInfo
	) {
		BackTrack.render(MinecraftClient.getInstance(), modelView)
	}
}
