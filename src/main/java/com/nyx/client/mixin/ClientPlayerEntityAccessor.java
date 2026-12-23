package com.nyx.client.mixin;

import net.minecraft.client.network.ClientPlayerEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Gives HitFlick access to the vanilla movement packet sender, so a flicked
 * view is sent to the server as a normal rotation packet with valid state.
 */
@Mixin(ClientPlayerEntity.class)
public interface ClientPlayerEntityAccessor {
	@Invoker("sendMovementPackets")
	void nyx$sendMovementPackets();
}
