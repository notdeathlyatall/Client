package com.nyx.client.module

import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale
import java.util.OptionalDouble

import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.textures.AddressMode
import com.mojang.blaze3d.textures.FilterMode

import com.nyx.client.render.NyxDraw

import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.MinecraftClient
import net.minecraft.client.texture.NativeImage
import net.minecraft.client.texture.NativeImageBackedTexture
import net.minecraft.util.Identifier
import net.minecraft.util.math.MathHelper

import org.joml.Matrix4f
import org.joml.Vector3f
import org.joml.Vector4f

/**
 * Custom Sky: recolors the sky dome, the glowing horizon, and lets you hide
 * the sun and the moon. You can also draw one texture from config/nyx/sky/
 * over the sky. The overlay is sky aligned: it turns with the sky and moves
 * with the camera like the vanilla sun and moon.
 *
 * Sky modes: COLOR uses one color, GRADIENT blends the sky color into a
 * second color towards the horizon, SUNSET and NIGHT are ready made color
 * sets, NEBULA and GALAXY cycle hues over time.
 *
 * Textures are loaded once and cached. Settings apply live.
 */
object CustomSky {

	private val SKY_DIR: Path = FabricLoader.getInstance().configDir.resolve("nyx").resolve("sky")
	private val TEXTURES = HashMap<String, NativeImageBackedTexture>()
	private var sampler: net.minecraft.client.gl.GpuSampler? = null

	/** Time based color cycles for NEBULA and GALAXY. */
	private val startMillis = System.currentTimeMillis()

	/** Called from the frame mixin. Clears the cache when the module turns off. */
	@JvmStatic
	fun onFrame(client: MinecraftClient?) {
		val m = Modules.get(Modules.CUSTOM_SKY)
		if (m == null || !m.isEnabled) {
			if (TEXTURES.isNotEmpty()) unloadAll(client)
		}
	}

	/* ---------- colors ---------- */

	/** ARGB color for the top sky, or -1 when vanilla should draw it. */
	@JvmStatic
	fun topSkyColorArgb(): Int {
		val m = Modules.get(Modules.CUSTOM_SKY) ?: return -1
		if (!m.isEnabled) return -1
		return when (BackTrack.mode(m, "sky_mode")) {
			"COLOR", "GRADIENT" -> BackTrack.colorArgb(m, "sky_color", 0xFF3C6EF0.toInt())
			"SUNSET" -> blend(0xFF2A3B66.toInt(), 0xFFFF9A5C.toInt(), dayCurve())
			"NIGHT" -> 0xFF05070F.toInt()
			"NEBULA" -> hueCycle(0.75f, 0.2f)
			"GALAXY" -> hueCycle(0.55f, 0.1f)
			else -> -1
		}
	}

	/** ARGB color for the glowing horizon, or -1 when vanilla should draw it. */
	@JvmStatic
	fun horizonColorArgb(): Int {
		val m = Modules.get(Modules.CUSTOM_SKY) ?: return -1
		if (!m.isEnabled) return -1
		return when (BackTrack.mode(m, "sky_mode")) {
			"COLOR" -> BackTrack.colorArgb(m, "sky_color", 0xFF3C6EF0.toInt())
			"GRADIENT" -> BackTrack.colorArgb(m, "sky_color_2", 0xFFBFD8FF.toInt())
			"SUNSET" -> 0xFFFFB27A.toInt()
			"NIGHT" -> 0xFF0A1020.toInt()
			"NEBULA" -> hueCycle(0.85f, 0.35f)
			"GALAXY" -> hueCycle(0.7f, 0.25f)
			else -> -1
		}
	}

	/** True when the vanilla sun must not draw. */
	@JvmStatic
	fun hideSun(): Boolean {
		val m = Modules.get(Modules.CUSTOM_SKY) ?: return false
		return m.isEnabled && BackTrack.bool(m, "hide_sun")
	}

	/** True when the vanilla moon must not draw. */
	@JvmStatic
	fun hideMoon(): Boolean {
		val m = Modules.get(Modules.CUSTOM_SKY) ?: return false
		return m.isEnabled && BackTrack.bool(m, "hide_moon")
	}

	/* ---------- overlay ---------- */

	/**
	 * Draws the overlay texture over the sky. Called at the end of
	 * SkyRendering.renderTopSky, so the model view matrix is the sky view.
	 */
	@JvmStatic
	fun renderOverlay() {
		val m = Modules.get(Modules.CUSTOM_SKY) ?: return
		if (!m.isEnabled || !BackTrack.bool(m, "overlay")) return
		val name = BackTrack.text(m, "overlay_texture").trim()
		val texture = getTexture(name) ?: return
		val view = texture.glTextureView ?: return

		val opacity = MathHelper.clamp(BackTrack.num(m, "overlay_opacity"), 0.0, 100.0).toFloat() / 100f
		val scale = MathHelper.clamp(BackTrack.num(m, "overlay_scale"), 1.0, 100.0).toFloat()
		val spin = MathHelper.clamp(BackTrack.num(m, "overlay_spin"), 0.0, 360.0).toFloat()

		val now = System.currentTimeMillis() - startMillis
		val angle = spin * (now / 1000f) / 60f
		val radius = scale

		val modelView = Matrix4f(RenderSystem.getModelViewMatrix())
		modelView.rotate(Math.toRadians(angle.toDouble()).toFloat(), Vector3f(0f, 0f, 1f))

		// One big quad in front of the camera inside the sky dome.
		val buffer = ByteBuffer.allocate(4 * 20)
		NyxDraw.putVertex(buffer, -radius, -radius, -radius * 4f, 0f, 0f, -0x1)
		NyxDraw.putVertex(buffer, radius, -radius, -radius * 4f, 1f, 0f, -0x1)
		NyxDraw.putVertex(buffer, radius, radius, -radius * 4f, 1f, 1f, -0x1)
		NyxDraw.putVertex(buffer, -radius, radius, -radius * 4f, 0f, 1f, -0x1)
		NyxDraw.drawTexturedQuads(
			buffer, 1, modelView, Vector4f(1f, 1f, 1f, opacity),
			NyxDraw.celestialPipeline(), view, getSampler()
		)
	}

	/** Lists the PNG files in config/nyx/sky/. */
	@JvmStatic
	fun listTextures(): List<String> {
		val names = ArrayList<String>()
		try {
			if (Files.isDirectory(SKY_DIR)) {
				Files.list(SKY_DIR).use { stream ->
					stream.filter { p -> p.fileName.toString().lowercase(Locale.ROOT).endsWith(".png") }
						.map { p -> p.fileName.toString() }
						.sorted()
						.forEach(names::add)
				}
			}
		} catch (_: IOException) {
		}
		return names
	}

	private fun getTexture(name: String): NativeImageBackedTexture? {
		var key = name
		if (key.isBlank()) {
			val all = listTextures()
			if (all.isEmpty()) return null
			key = all[0]
		}
		TEXTURES[key]?.let { return it }
		val loaded = load(key) ?: return null
		TEXTURES[key] = loaded
		return loaded
	}

	private fun load(name: String): NativeImageBackedTexture? {
		val file = SKY_DIR.resolve(name)
		if (!Files.isRegularFile(file)) return null
		return try {
			Files.newInputStream(file).use { input ->
				val image = NativeImage.read(input)
				val texture = NativeImageBackedTexture({ "NYX sky overlay" }, image)
				val manager = MinecraftClient.getInstance()?.textureManager
				manager?.registerTexture(Identifier.of("nyx", "sky/" + name.lowercase(Locale.ROOT)), texture)
				texture
			}
		} catch (_: IOException) {
			null
		}
	}

	private fun unloadAll(client: MinecraftClient?) {
		val manager = client?.textureManager
		for ((key, texture) in TEXTURES) {
			if (manager != null) {
				try {
					manager.destroyTexture(Identifier.of("nyx", "sky/" + key.lowercase(Locale.ROOT)))
				} catch (_: RuntimeException) {
				}
			}
			texture.close()
		}
		TEXTURES.clear()
	}

	private fun getSampler(): net.minecraft.client.gl.GpuSampler {
		return sampler ?: RenderSystem.getDevice().createSampler(
			AddressMode.REPEAT, AddressMode.REPEAT,
			FilterMode.LINEAR, FilterMode.LINEAR, 0, OptionalDouble.empty()
		).also { sampler = it }
	}

	/* ---------- helpers ---------- */

	private fun dayCurve(): Float {
		val world = MinecraftClient.getInstance()?.world ?: return 0.5f
		// Day time 0..1 (0 = sunrise, 0.25 = noon, 0.75 = sunset).
		val angle = (world.timeOfDay % 24000L).toFloat() / 24000f
		// 0 = noon bright, 1 = sunset edges.
		return MathHelper.clamp(Math.abs(angle - 0.25f) * 4f, 0f, 1f)
	}

	private fun blend(a: Int, b: Int, t: Float): Int {
		val ar = (a shr 16) and 0xFF
		val ag = (a shr 8) and 0xFF
		val ab = a and 0xFF
		val br = (b shr 16) and 0xFF
		val bg = (b shr 8) and 0xFF
		val bb = b and 0xFF
		val r = (ar + (br - ar) * t).toInt()
		val g = (ag + (bg - ag) * t).toInt()
		val bl = (ab + (bb - ab) * t).toInt()
		return -0x1000000 or (r shl 16) or (g shl 8) or bl
	}

	private fun hueCycle(baseHue: Float, spread: Float): Int {
		val time = (System.currentTimeMillis() - startMillis) / 1000f
		var hue = (baseHue + MathHelper.sin((time * 0.05).toDouble()) * spread) % 1f
		if (hue < 0) hue += 1f
		val rgb = MathHelper.hsvToRgb(hue, 0.6f, 0.35f)
		return -0x1000000 or (rgb and 0xFFFFFF)
	}

	internal fun text(m: Module, id: String): String {
		val o = m.getOption(id) ?: return ""
		return o.text
	}
}
