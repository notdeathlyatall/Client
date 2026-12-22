package com.nyx.client.module;

import java.util.ArrayList;
import java.util.List;

import io.netty.channel.ChannelFutureListener;

import net.minecraft.network.ClientConnection;
import net.minecraft.network.packet.Packet;

/**
 * Holds outgoing packets for a very short moment (one attack) and sends them
 * together when the hold ends. Used by HitFlick's Blink option.
 * All held packets are real client packets; they are only delayed.
 */
public final class Blink {
	private record Entry(ClientConnection connection, Packet<?> packet, ChannelFutureListener listener) {
	}

	private static final List<Entry> QUEUE = new ArrayList<>();
	private static boolean holding = false;
	private static boolean flushing = false;

	private Blink() {
	}

	public static void begin() {
		holding = true;
	}

	/** Called by the connection mixin. Returns true when the packet must be held. */
	public static boolean queue(ClientConnection connection, Packet<?> packet, ChannelFutureListener listener) {
		if (!holding || flushing) return false;
		QUEUE.add(new Entry(connection, packet, listener));
		return true;
	}

	/** Sends every held packet in order and stops holding. */
	public static void flush() {
		holding = false;
		if (QUEUE.isEmpty()) return;
		List<Entry> copy = new ArrayList<>(QUEUE);
		QUEUE.clear();
		flushing = true;
		try {
			for (Entry e : copy) {
				e.connection.send(e.packet, e.listener);
			}
		} finally {
			flushing = false;
		}
	}

	/** Drops the hold and sends what was held, so no packet is lost. */
	public static void cancel() {
		holding = false;
		if (QUEUE.isEmpty()) return;
		flush();
	}

	public static boolean isHolding() {
		return holding;
	}
}
