package com.nyx.client.mixin;

import com.nyx.client.module.Blink;

import io.netty.channel.ChannelFutureListener;

import net.minecraft.network.ClientConnection;
import net.minecraft.network.packet.Packet;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Holds outgoing packets while Blink is active. The packets are sent in order
 * as soon as Blink flushes them; nothing is dropped or changed.
 */
@Mixin(ClientConnection.class)
public abstract class ClientConnectionMixin {
	@Inject(method = "send(Lnet/minecraft/network/packet/Packet;Lio/netty/channel/ChannelFutureListener;Z)V", at = @At("HEAD"), cancellable = true)
	private void nyx$blinkHold(Packet<?> packet, ChannelFutureListener listener, boolean flush, CallbackInfo ci) {
		if (Blink.queue((ClientConnection) (Object) this, packet, listener)) {
			ci.cancel();
		}
	}
}
