package com.nyx.client.module

import java.nio.ByteBuffer

import com.nyx.client.render.NyxDraw

import net.minecraft.client.MinecraftClient
import net.minecraft.client.network.ClientPlayNetworkHandler
import net.minecraft.client.network.ClientPlayerEntity
import net.minecraft.entity.Entity
import net.minecraft.network.packet.s2c.play.EntityPositionS2CPacket
import net.minecraft.network.packet.s2c.play.EntityPositionSyncS2CPacket
import net.minecraft.network.packet.s2c.play.EntityS2CPacket
import net.minecraft.util.hit.EntityHitResult
import net.minecraft.util.math.Box

import org.joml.Matrix4f
import org.joml.Vector4f

/**
 * BackTrack: delays the position update packets of a player you attack while
 * they move away. While the packets are held, the client keeps showing the
 * target at the older server-side position, so your hits still register on
 * that position. The held packets are applied after the Latency, so the game
 * continues normally.
 *
 * The hold only starts when the target was attacked recently, is still in
 * the Target Distance, and moves away from you. After the hold ends, the
 * Cooldown blocks a new hold for a while.
 *
 * The incoming packets are held by a mixin on the play network handler.
 * Nothing is sent to the server by this module.
 */
object BackTrack {

	/** One held packet and the time when it must be applied. */
	private class HeldPacket(val packet: Any, val handler: ClientPlayNetworkHandler, val releaseAtMillis: Long)

	private val HELD = ArrayDeque<HeldPacket>()

	/** Safety cap so a broken connection cannot collect packets forever. */
	private const val MAX_HELD = 100

	private var targetId = -1
	private var lastAttackMillis = 0L
	private var holdStartMillis = 0L
	private var holdEndMillis = 0L

	/** Called from the doAttack mixin: remembers the entity you are attacking. */
	@JvmStatic
	fun onAttackStart(client: MinecraftClient?) {
		val player = client?.player ?: return
		val hit = client.crosshairTarget as? EntityHitResult ?: return
		val e = hit.entity ?: return
		if (e == player) return
		targetId = e.id
		lastAttackMillis = System.currentTimeMillis()
	}

	/** The configured Latency in milliseconds, for the network handler mixin. */
	@JvmStatic
	fun latencyMillis(): Long {
		val m = Modules.get(Modules.BACK_TRACK) ?: return 0L
		return Math.max(0L, Math.round(num(m, "latency")))
	}

	/**
	 * Asks the network handler mixin if this packet must be held. Only packets
	 * of the current target are held, only while the conditions are true.
	 */
	@JvmStatic
	fun shouldHold(client: MinecraftClient?, handler: ClientPlayNetworkHandler?, entityId: Int): Boolean {
		if (targetId < 0 || entityId != targetId) return false
		val m = Modules.get(Modules.BACK_TRACK) ?: return false
		if (!m.isEnabled) return false
		val p: ClientPlayerEntity = client?.player ?: return false
		val world = client.world ?: return false
		val now = System.currentTimeMillis()
		// The target must have been attacked recently (attack window = hold length).
		val latency = Math.max(0L, Math.round(num(m, "latency")))
		val window = Math.max(500L, latency + 500L)
		if (now - lastAttackMillis > window) return false
		val target = world.getEntityById(targetId) ?: return false
		if (target.isRemoved || !target.isAlive) return false
		// Target distance gate.
		val maxDistance = Math.max(1.0, num(m, "target_distance"))
		if (p.squaredDistanceTo(target) > maxDistance * maxDistance) return false
		// Only hold while the target moves away from you.
		val toTargetX = target.x - p.x
		val toTargetZ = target.z - p.z
		val len = Math.sqrt(toTargetX * toTargetX + toTargetZ * toTargetZ)
		if (len > 0.1) {
			val dot = (target.velocity.x * toTargetX + target.velocity.z * toTargetZ) / len
			if (dot < 0.2) return false
		}
		// Cooldown after the last hold ended.
		if (holdStartMillis == 0L && now - holdEndMillis < Math.round(num(m, "cooldown")) * 1000L) {
			return false
		}
		if (holdStartMillis == 0L) holdStartMillis = now
		return true
	}

	/** Stores a held packet. Called by the network handler mixin after the cancel. */
	@JvmStatic
	fun hold(handler: ClientPlayNetworkHandler, packet: Any, latencyMillis: Long) {
		if (HELD.size >= MAX_HELD) {
			HELD.removeFirstOrNull()?.let { apply(it) }
		}
		HELD.add(HeldPacket(packet, handler, System.currentTimeMillis() + Math.max(0L, latencyMillis)))
	}

	/** Applies all packets whose latency is over. Called once per frame. */
	@JvmStatic
	fun onFrame(client: MinecraftClient?) {
		val m = Modules.get(Modules.BACK_TRACK)
		if (m == null || !m.isEnabled) {
			if (HELD.isNotEmpty()) releaseAll()
			targetId = -1
			return
		}
		val now = System.currentTimeMillis()
		val it = HELD.iterator()
		while (it.hasNext()) {
			val hp = it.next()
			if (now >= hp.releaseAtMillis) {
				apply(hp)
				it.remove()
			}
		}
		if (holdStartMillis != 0L && HELD.isEmpty()) {
			holdEndMillis = now
			holdStartMillis = 0L
		}
		// Drop the target when it was not attacked for a while.
		val latency = Math.max(0L, Math.round(num(m, "latency")))
		if (targetId >= 0 && now - lastAttackMillis > Math.max(1000L, latency + 1000L)) {
			targetId = -1
		}
	}

	/** Drops everything and applies the held packets right away. */
	@JvmStatic
	fun releaseAll() {
		for (hp in HELD) apply(hp)
		HELD.clear()
		holdStartMillis = 0L
	}

	private fun apply(hp: HeldPacket) {
		try {
			when (val packet = hp.packet) {
				is EntityS2CPacket -> packet.apply(hp.handler)
				is EntityPositionS2CPacket -> packet.apply(hp.handler)
				is EntityPositionSyncS2CPacket -> packet.apply(hp.handler)
			}
		} catch (_: RuntimeException) {
			// The world can change while packets are held; drop the stale packet.
		}
	}

	/**
	 * Draws a box at the target's frozen (server-side) position while packets
	 * are held. Called at the end of WorldRenderer.render with the camera
	 * model-view matrix of the frame.
	 */
	@JvmStatic
	fun render(client: MinecraftClient?, modelView: Matrix4f) {
		val m = Modules.get(Modules.BACK_TRACK) ?: return
		if (!m.isEnabled) return
		val world = client?.world ?: return
		if (!bool(m, "render_server_pos")) return
		if (HELD.isEmpty() || targetId < 0) return
		val target = world.getEntityById(targetId) ?: return
		if (target.isRemoved) return
		val argb = colorArgb(m, "color", 0xFF55FFFF.toInt())
		val alpha = ((argb ushr 24) and 0xFF) / 255.0f * 0.35f
		val rgb = argb and 0x00FFFFFF
		val fill = (Math.round(alpha * 255f) shl 24) or rgb

		// Box corners, camera relative.
		val box: Box = target.boundingBox.expand(0.05)
		val camera = client.gameRenderer?.camera
		val cpos = camera?.cameraPos
		val cx = cpos?.x ?: 0.0
		val cy = cpos?.y ?: 0.0
		val cz = cpos?.z ?: 0.0
		val x0 = (box.minX - cx).toFloat()
		val y0 = (box.minY - cy).toFloat()
		val z0 = (box.minZ - cz).toFloat()
		val x1 = (box.maxX - cx).toFloat()
		val y1 = (box.maxY - cy).toFloat()
		val z1 = (box.maxZ - cz).toFloat()

		// Faces of the box: -Z, +Z, -X, +X, bottom, top.
		val faces = arrayOf(
			arrayOf(floatArrayOf(x0, y0, z0), floatArrayOf(x1, y0, z0), floatArrayOf(x1, y1, z0), floatArrayOf(x0, y1, z0)),
			arrayOf(floatArrayOf(x0, y0, z1), floatArrayOf(x1, y0, z1), floatArrayOf(x1, y1, z1), floatArrayOf(x0, y1, z1)),
			arrayOf(floatArrayOf(x0, y0, z0), floatArrayOf(x0, y0, z1), floatArrayOf(x0, y1, z1), floatArrayOf(x0, y1, z0)),
			arrayOf(floatArrayOf(x1, y0, z0), floatArrayOf(x1, y0, z1), floatArrayOf(x1, y1, z1), floatArrayOf(x1, y1, z0)),
			arrayOf(floatArrayOf(x0, y0, z0), floatArrayOf(x1, y0, z0), floatArrayOf(x1, y0, z1), floatArrayOf(x0, y0, z1)),
			arrayOf(floatArrayOf(x0, y1, z0), floatArrayOf(x1, y1, z0), floatArrayOf(x1, y1, z1), floatArrayOf(x0, y1, z1))
		)
		val buffer = ByteBuffer.allocate(6 * 4 * 16)
		for (face in faces) {
			for (v in face) NyxDraw.putVertex(buffer, v[0], v[1], v[2], fill)
		}
		NyxDraw.drawQuads(buffer, 6, modelView, Vector4f(1f, 1f, 1f, 1f), NyxDraw.filledBoxPipeline())
	}

	/** The held packet count. */
	@JvmStatic
	fun heldCount(): Int = HELD.size

	/** True while packets of the target are being held. */
	@JvmStatic
	fun isHolding(): Boolean = HELD.isNotEmpty()

	/** Reads a color option like "#RRGGBB" or "#AARRGGBB" as ARGB, with a fallback. */
	@JvmStatic
	fun colorArgb(m: Module, id: String, fallback: Int): Int {
		val o = m.getOption(id) ?: return fallback
		var t = o.text.trim()
		if (t.startsWith("#")) t = t.substring(1)
		return try {
			val parsed = t.toLong(16)
			when (t.length) {
				6 -> (0xFF000000L or parsed).toInt()
				8 -> parsed.toInt()
				else -> fallback
			}
		} catch (_: NumberFormatException) {
			fallback
		}
	}

	/** Safe world entity lookup helper for mixins. */
	@JvmStatic
	fun targetEntityId(): Int = targetId

	internal fun bool(m: Module, id: String): Boolean {
		val o = m.getOption(id) ?: return false
		return o.isEnabled
	}

	internal fun num(m: Module, id: String): Double {
		val o = m.getOption(id) ?: return 0.0
		return o.value
	}

	internal fun mode(m: Module, id: String): String {
		val o = m.getOption(id) ?: return ""
		return o.mode
	}

	internal fun text(m: Module, id: String): String {
		val o = m.getOption(id) ?: return ""
		return o.text
	}
}
