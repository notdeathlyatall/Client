package com.nyx.client.render

import java.nio.ByteBuffer
import java.util.OptionalDouble
import java.util.OptionalInt

import com.mojang.blaze3d.buffers.GpuBuffer
import com.mojang.blaze3d.pipeline.RenderPipeline
import com.mojang.blaze3d.systems.RenderPass
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.textures.GpuTextureView
import com.mojang.blaze3d.vertex.VertexFormat

import net.minecraft.client.MinecraftClient
import net.minecraft.client.gl.GpuSampler
import net.minecraft.client.gl.RenderPipelines
import net.minecraft.client.gl.Framebuffer
import net.minecraft.client.render.VertexFormats

import org.joml.Matrix4f
import org.joml.Matrix4fc
import org.joml.Vector3f
import org.joml.Vector4f
import org.joml.Vector4fc

/**
 * Small immediate draw helper for NYX overlays. It follows the same pattern
 * the vanilla 1.21.11 sky renderer uses: build the vertices into a
 * [GpuBuffer], open a render pass on the main framebuffer, bind the default
 * and dynamic uniforms, then draw quads through the shared sequential index
 * buffer. Buffers are closed right after the draw.
 */
object NyxDraw {

	/** Puts one POSITION_COLOR vertex (16 bytes) into the buffer. */
	@JvmStatic
	fun putVertex(b: ByteBuffer, x: Float, y: Float, z: Float, argb: Int) {
		b.putFloat(x).putFloat(y).putFloat(z)
		b.put(((argb shr 16) and 0xFF).toByte())
		b.put(((argb shr 8) and 0xFF).toByte())
		b.put((argb and 0xFF).toByte())
		b.put(((argb shr 24) and 0xFF).toByte())
	}

	/** Puts one POSITION_TEX_COLOR vertex (20 bytes) into the buffer. */
	@JvmStatic
	fun putVertex(b: ByteBuffer, x: Float, y: Float, z: Float, u: Float, v: Float, argb: Int) {
		b.putFloat(x).putFloat(y).putFloat(z)
		b.putFloat(u).putFloat(v)
		b.put(((argb shr 16) and 0xFF).toByte())
		b.put(((argb shr 8) and 0xFF).toByte())
		b.put((argb and 0xFF).toByte())
		b.put(((argb shr 24) and 0xFF).toByte())
	}

	/** Draws quads (4 vertices per quad, POSITION_COLOR). Vertices must already be in view space. */
	@JvmStatic
	fun drawQuads(
		vertices: ByteBuffer, quadCount: Int, modelView: Matrix4fc?, tint: Vector4fc?, pipeline: RenderPipeline?
	) = draw(vertices, quadCount, modelView, tint, pipeline, null, null)

	/** Draws quads (POSITION_TEX_COLOR) with a bound texture at Sampler0. */
	@JvmStatic
	fun drawTexturedQuads(
		vertices: ByteBuffer, quadCount: Int, modelView: Matrix4fc?, tint: Vector4fc?,
		pipeline: RenderPipeline?, texture: GpuTextureView?, sampler: Any?
	) = draw(vertices, quadCount, modelView, tint, pipeline, texture, sampler)

	private fun draw(
		vertices: ByteBuffer, quadCount: Int, modelView: Matrix4fc?, tint: Vector4fc?,
		pipeline: RenderPipeline?, texture: GpuTextureView?, sampler: Any?
	) {
		if (quadCount <= 0 || pipeline == null) return
		val client = MinecraftClient.getInstance()
		val framebuffer: Framebuffer? = client?.framebuffer
		if (framebuffer == null || framebuffer.colorAttachmentView == null) return

		vertices.position(0)
		val vertexBuffer = RenderSystem.getDevice().createBuffer(
			{ "NYX vertex buffer" },
			GpuBuffer.USAGE_VERTEX or GpuBuffer.USAGE_COPY_DST, vertices
		)
		try {
			val shape = RenderSystem.getSequentialBuffer(VertexFormat.DrawMode.QUADS)
			val indexBuffer = shape.getIndexBuffer(quadCount)
			val dynamicUniforms = RenderSystem.getDynamicUniforms().write(
				modelView ?: Matrix4f(),
				tint ?: Vector4f(1f, 1f, 1f, 1f),
				Vector3f(), Matrix4f()
			)
			val pass: RenderPass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
				{ "NYX overlay" },
				framebuffer.colorAttachmentView, OptionalInt.empty(),
				framebuffer.depthAttachmentView, OptionalDouble.empty()
			)
			try {
				pass.setPipeline(pipeline)
				RenderSystem.bindDefaultUniforms(pass)
				pass.setUniform("DynamicTransforms", dynamicUniforms)
				if (texture != null && sampler is GpuSampler) {
					pass.bindTexture("Sampler0", texture, sampler)
				}
				pass.setVertexBuffer(0, vertexBuffer)
				pass.setIndexBuffer(indexBuffer, shape.indexType)
				pass.drawIndexed(0, 0, quadCount * 6, 1)
			} finally {
				pass.close()
			}
		} finally {
			vertexBuffer.close()
		}
	}

	/** A safe default pipeline for POSITION_COLOR quads (used for boxes and particles). */
	@JvmStatic
	fun filledBoxPipeline(): RenderPipeline = RenderPipelines.DEBUG_FILLED_BOX

	/** A safe default pipeline for POSITION_TEX_COLOR celestial quads (used for the sky overlay). */
	@JvmStatic
	fun celestialPipeline(): RenderPipeline = RenderPipelines.POSITION_TEX_COLOR_CELESTIAL
}
