package com.nyx.client.mixin

import com.nyx.client.module.HandAura
import com.nyx.client.module.Modules

import net.minecraft.client.network.AbstractClientPlayerEntity
import net.minecraft.client.render.command.OrderedRenderCommandQueue
import net.minecraft.client.render.item.HeldItemRenderer
import net.minecraft.client.util.math.MatrixStack
import net.minecraft.item.ItemStack
import net.minecraft.util.Hand

import org.spongepowered.asm.mixin.Mixin
import org.spongepowered.asm.mixin.injection.At
import org.spongepowered.asm.mixin.injection.Inject
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo

/**
 * Draws the Hand Aura particles in the hand's own matrix space at the end of
 * the vanilla first person item render, so they follow the hands.
 */
@Mixin(HeldItemRenderer::class)
open class HeldItemRendererMixin {

	@Inject(method = ["renderFirstPersonItem"], at = [At("TAIL")])
	private fun `nyx$handAura`(
		player: AbstractClientPlayerEntity, tickDelta: Float, swingProgress: Float, hand: Hand,
		swingProgress2: Float, itemStack: ItemStack, equipProgress: Float, matrices: MatrixStack,
		queue: OrderedRenderCommandQueue, light: Int, ci: CallbackInfo
	) {
		HandAura.onHand(matrices, hand, Modules.get(Modules.HAND_AURA))
	}
}
