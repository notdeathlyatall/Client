package com.nyx.client.module

import java.nio.ByteBuffer
import java.util.Random

import com.nyx.client.render.NyxDraw

import net.minecraft.client.MinecraftClient
import net.minecraft.client.util.math.MatrixStack
import net.minecraft.util.Hand
import net.minecraft.util.math.MathHelper

import org.joml.Matrix4f
import org.joml.Vector3f
import org.joml.Vector4f

/**
 * Hand Aura: draws a glow of small particles around your first person hands.
 * The particles are drawn in the hand's own matrix space at the end of the
 * vanilla first person item render, so they follow the hands exactly through
 * swings, eating and place animations. They are world glow, not a screen
 * overlay.
 *
 * Styles change the motion and the colors: DEFAULT orbits softly, FLAME
 * rises fast in warm colors, ELECTRIC jitters in blue white, MAGIC spirals in
 * purple, PULSE breathes in size and light, NEBULA drifts slowly through many
 * hues.
 */
object HandAura {

	private val RANDOM = Random()

	// Per particle orbit state (main hand + off hand).
	private const val MAX_PARTICLES = 64
	private val SEED = FloatArray(MAX_PARTICLES) { RANDOM.nextFloat() }

	private var activeMain = false
	private var activeOff = false

	/** Called from the frame mixin so the state resets when the module turns off. */
	@JvmStatic
	fun onFrame(client: MinecraftClient?) {
		val m = Modules.get(Modules.HAND_AURA)
		if (m == null || !m.isEnabled) {
			activeMain = false
			activeOff = false
		}
	}

	/**
	 * Called at the end of HeldItemRenderer.renderFirstPersonItem. The matrix
	 * stack already holds the full hand transform (camera relative), so the
	 * particles are placed in hand space and baked into view space here.
	 */
	@JvmStatic
	fun onHand(matrices: MatrixStack?, hand: Hand, m: Module?) {
		if (m == null || !m.isEnabled || matrices == null) return
		val right = hand == Hand.MAIN_HAND
		val hands = BackTrack.mode(m, "hands")
		if (hands != "BOTH") {
			if (hands == "LEFT" && right) return
			if (hands == "RIGHT" && !right) return
		}
		if (right) activeMain = true else activeOff = true

		val time = (System.nanoTime() / 1_000_000_000f) * (MathHelper.clamp(BackTrack.num(m, "speed"), 1.0, 100.0).toFloat() / 10f)
		val size = MathHelper.clamp(BackTrack.num(m, "size"), 0.01, 1.0).toFloat() * 0.05f
		val spread = MathHelper.clamp(BackTrack.num(m, "spread"), 0.05, 1.0).toFloat() * 0.35f
		val count = MathHelper.clamp(BackTrack.num(m, "count"), 1.0, MAX_PARTICLES.toDouble()).toInt()
		val opacity = MathHelper.clamp(BackTrack.num(m, "opacity"), 0.0, 100.0).toFloat() / 100f
		val style = BackTrack.mode(m, "style")
		val baseColor = if (BackTrack.bool(m, "rainbow")) 0 else BackTrack.colorArgb(m, "color", 0xFF7F5FFF.toInt())

		val entry = matrices.peek()
		val buffer = ByteBuffer.allocate(count * 6 * 4 * 16)
		var quads = 0
		for (i in 0 until count) {
			val s = SEED[i]
			val pos = particlePosition(style, i, s, time, spread) ?: continue
			val argb = particleColor(style, baseColor, s, time, opacity)
			if ((argb ushr 24) == 0) continue
			quads += putCube(buffer, entry, pos[0], pos[1], pos[2], size, argb)
		}
		if (quads <= 0) return
		NyxDraw.drawQuads(buffer, quads, Matrix4f(), Vector4f(1f, 1f, 1f, 1f), NyxDraw.filledBoxPipeline())
	}

	/** Orbit position of one particle in hand space. */
	private fun particlePosition(style: String, i: Int, seed: Float, time: Float, spread: Float): FloatArray? {
		val angle = (seed * Math.PI * 2.0).toFloat() + time * 0.6f + i * 0.35f
		val ring = spread * (0.6f + 0.4f * sin(seed * 6.28f + time * 0.3f))
		var x = cos(angle) * ring
		var z = sin(angle) * ring
		val y: Float
		when (style) {
			"FLAME" -> {
				val life = (time * 1.4f + seed) % 1.0f
				y = -0.05f + life * 0.5f
				x *= 1.0f - life * 0.6f
				z *= 1.0f - life * 0.6f
			}
			"ELECTRIC" -> {
				y = sin(time * 4f + seed * 20f) * 0.06f
				x += (RANDOM.nextFloat() - 0.5f) * 0.02f
				z += (RANDOM.nextFloat() - 0.5f) * 0.02f
			}
			"MAGIC" -> {
				y = sin(seed * 6.28f + time * 0.8f) * 0.12f
				val spiral = ring * (0.4f + 0.6f * (0.5f + 0.5f * sin(time * 0.7f + seed * 3f)))
				x = cos(angle) * spiral
				z = sin(angle) * spiral
			}
			"PULSE" -> {
				val pulse = 0.5f + 0.5f * sin(time * 2.0f)
				y = sin(seed * 6.28f) * 0.05f
				x *= 0.7f + pulse * 0.6f
				z *= 0.7f + pulse * 0.6f
			}
			"NEBULA" -> {
				y = sin(seed * 12.56f + time * 0.2f) * spread * 0.4f
				val drift = ring * (0.5f + 0.5f * cos(time * 0.15f + seed * 5f))
				x = cos(angle * 0.5f) * drift
				z = sin(angle * 0.5f) * drift
			}
			else -> y = sin(seed * 6.28f + time) * 0.08f
		}
		return floatArrayOf(x, y, z)
	}

	/** Color of one particle. baseColor 0 means rainbow. */
	private fun particleColor(style: String, baseColor: Int, seed: Float, time: Float, opacity: Float): Int {
		var alpha = opacity
		var hue: Float
		var sat = 0.7f
		var bright: Float
		if (baseColor == 0) {
			hue = (seed + time * 0.05f) % 1.0f
		} else {
			hue = hueOf(baseColor)
		}
		bright = 0.9f
		when (style) {
			"FLAME" -> {
				sat = 0.95f
				bright = 0.85f + 0.15f * sin(seed * 10f + time * 3f)
				val life = (time * 1.4f + seed) % 1.0f
				alpha = opacity * (1.0f - life)
				hue = 0.02f + 0.08f * life
			}
			"ELECTRIC" -> {
				hue = 0.6f
				sat = 0.4f
				bright = 0.8f + 0.2f * RANDOM.nextFloat()
			}
			"MAGIC" -> {
				if (baseColor != 0) hue = hueOf(baseColor)
				hue += 0.1f * sin(seed * 6.28f + time)
				bright = 0.95f
			}
			"PULSE" -> {
				bright = 0.5f + 0.5f * sin(time * 2.0f + seed * 6.28f)
			}
			"NEBULA" -> {
				hue = (seed * 0.8f + time * 0.03f) % 1.0f
				sat = 0.8f
			}
		}
		val rgb = MathHelper.hsvToRgb(hue, sat, bright)
		val a = (MathHelper.clamp(alpha, 0f, 1f) * 255f).toInt()
		return (a shl 24) or (rgb and 0xFFFFFF)
	}

	/** Puts a small cube (6 faces) into the buffer. Returns the quad count added. */
	private fun putCube(
		buffer: ByteBuffer, entry: MatrixStack.Entry, x: Float, y: Float, z: Float, size: Float, argb: Int
	): Int {
		val h = size * 0.5f
		val corners = arrayOf(
			floatArrayOf(x - h, y - h, z - h), floatArrayOf(x + h, y - h, z - h),
			floatArrayOf(x + h, y + h, z - h), floatArrayOf(x - h, y + h, z - h),
			floatArrayOf(x - h, y - h, z + h), floatArrayOf(x + h, y - h, z + h),
			floatArrayOf(x + h, y + h, z + h), floatArrayOf(x - h, y + h, z + h)
		)
		val faces = arrayOf(
			intArrayOf(0, 1, 2, 3), intArrayOf(5, 4, 7, 6), intArrayOf(4, 0, 3, 7),
			intArrayOf(1, 5, 6, 2), intArrayOf(4, 5, 1, 0), intArrayOf(3, 2, 6, 7)
		)
		val out = Vector3f()
		for (face in faces) {
			for (idx in face) {
				val c = corners[idx]
				entry.positionMatrix.transformPosition(c[0], c[1], c[2], out)
				NyxDraw.putVertex(buffer, out.x, out.y, out.z, argb)
			}
		}
		return 6
	}

	/** Float wrappers for the 1.21.11 MathHelper trig (it takes doubles). */
	private fun sin(x: Float): Float = MathHelper.sin(x.toDouble())

	private fun cos(x: Float): Float = MathHelper.cos(x.toDouble())

	private fun hueOf(argb: Int): Float {
		val r = ((argb shr 16) and 0xFF) / 255f
		val g = ((argb shr 8) and 0xFF) / 255f
		val b = (argb and 0xFF) / 255f
		val max = Math.max(r, Math.max(g, b))
		val min = Math.min(r, Math.min(g, b))
		if (max == min) return 0f
		val d = max - min
		var h: Float
		if (max == r) h = ((g - b) / d) % 6f
		else if (max == g) h = (b - r) / d + 2f
		else h = (r - g) / d + 4f
		h /= 6f
		return if (h < 0) h + 1f else h
	}

	/** True when the module drew at least one hand this frame. */
	@JvmStatic
	fun drewHands(): Boolean = activeMain || activeOff
}
