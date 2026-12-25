package com.nyx.client.mixin

import com.nyx.client.module.CustomSky

import net.minecraft.client.render.SkyRendering
import net.minecraft.client.util.math.MatrixStack
import net.minecraft.util.math.ColorHelper
import net.minecraft.world.MoonPhase

import org.spongepowered.asm.mixin.Mixin
import org.spongepowered.asm.mixin.injection.At
import org.spongepowered.asm.mixin.injection.Inject
import org.spongepowered.asm.mixin.injection.ModifyArg
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo

/**
 * Recolors the sky dome and the glowing horizon, hides the vanilla sun and
 * moon, and draws the Custom Sky overlay texture at the end of the top sky
 * render. The overlay uses the same sky model view, so it stays aligned with
 * the sky and the camera.
 */
@Mixin(SkyRendering::class)
open class SkyRenderingMixin {

	@ModifyArg(
		method = ["renderTopSky"],
		at = [At(
			value = "INVOKE",
			target = "Lnet/minecraft/util/math/ColorHelper;toRgbaVector(I)Lorg/joml/Vector4f;"
		)]
	)
	private fun `nyx$topSkyColor`(original: Int): Int {
		val custom = CustomSky.topSkyColorArgb()
		return if (custom < 0) original else custom
	}

	@ModifyArg(
		method = ["renderGlowingSky"],
		at = [At(
			value = "INVOKE",
			target = "Lnet/minecraft/util/math/ColorHelper;toRgbaVector(I)Lorg/joml/Vector4f;"
		)]
	)
	private fun `nyx$horizonColor`(original: Int): Int {
		val custom = CustomSky.horizonColorArgb()
		return if (custom < 0) original else custom
	}

	@Inject(method = ["renderSun"], at = [At("HEAD")], cancellable = true)
	private fun `nyx$hideSun`(tickDelta: Float, matrices: MatrixStack, ci: CallbackInfo) {
		if (CustomSky.hideSun()) ci.cancel()
	}

	@Inject(method = ["renderMoon"], at = [At("HEAD")], cancellable = true)
	private fun `nyx$hideMoon`(phase: MoonPhase, tickDelta: Float, matrices: MatrixStack, ci: CallbackInfo) {
		if (CustomSky.hideMoon()) ci.cancel()
	}

	@Inject(method = ["renderTopSky"], at = [At("TAIL")])
	private fun `nyx$overlay`(original: Int, ci: CallbackInfo) {
		CustomSky.renderOverlay()
	}
}
