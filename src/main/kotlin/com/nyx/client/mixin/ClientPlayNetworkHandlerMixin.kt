package com.nyx.client.mixin

import com.nyx.client.module.BackTrack

import net.minecraft.client.MinecraftClient
import net.minecraft.client.network.ClientPlayNetworkHandler
import net.minecraft.network.packet.s2c.play.EntityPositionS2CPacket
import net.minecraft.network.packet.s2c.play.EntityPositionSyncS2CPacket
import net.minecraft.network.packet.s2c.play.EntityS2CPacket

import org.spongepowered.asm.mixin.Mixin
import org.spongepowered.asm.mixin.injection.At
import org.spongepowered.asm.mixin.injection.Inject
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo

/**
 * Holds the incoming position packets of the BackTrack target so the client
 * keeps showing the older server-side position. The packets are applied later
 * by BackTrack.onFrame in the same order the server sent them.
 */
@Mixin(ClientPlayNetworkHandler::class)
open class ClientPlayNetworkHandlerMixin {

	@Inject(method = ["onEntity"], at = [At("HEAD")], cancellable = true)
	private fun `nyx$holdEntity`(packet: EntityS2CPacket, ci: CallbackInfo) {
		val world = MinecraftClient.getInstance().world
		val entity = world?.let { packet.getEntity(it) }
		holdTarget(packet, entity?.id ?: -1, ci)
	}

	@Inject(method = ["onEntityPosition"], at = [At("HEAD")], cancellable = true)
	private fun `nyx$holdEntityPosition`(packet: EntityPositionS2CPacket, ci: CallbackInfo) {
		holdTarget(packet, packet.entityId(), ci)
	}

	@Inject(method = ["onEntityPositionSync"], at = [At("HEAD")], cancellable = true)
	private fun `nyx$holdEntityPositionSync`(packet: EntityPositionSyncS2CPacket, ci: CallbackInfo) {
		holdTarget(packet, packet.id(), ci)
	}

	private fun holdTarget(packet: Any, entityId: Int, ci: CallbackInfo) {
		val client = MinecraftClient.getInstance()
		val handler = this as ClientPlayNetworkHandler
		if (BackTrack.shouldHold(client, handler, entityId)) {
			ci.cancel()
			BackTrack.hold(handler, packet, BackTrack.latencyMillis())
		}
	}
}
