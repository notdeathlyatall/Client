package com.nyx.client.module

import com.nyx.client.mixin.MouseAccessor
import com.nyx.client.notify.NotificationManager

import net.minecraft.client.MinecraftClient
import net.minecraft.client.input.MouseInput
import net.minecraft.client.network.ClientPlayerEntity
import net.minecraft.item.Item
import net.minecraft.item.Items
import net.minecraft.util.math.MathHelper
import net.minecraft.util.math.Vec3d
import net.minecraft.world.RaycastContext

import org.lwjgl.glfw.GLFW

/**
 * PearlCatch: throws an ender pearl first, then a wind charge that meets the
 * pearl in the air and gets caught by it, so the pearl is redirected.
 *
 * Press the module bind while PearlCatch is on. It saves your slot, picks the
 * pearl slot and throws, waits Charge Delay ticks, then aims the wind charge
 * at the point where the pearl will be at the same time and throws.
 *
 * Pearl first, wind charge second:
 * - pearl: speed 1.5, drag 0.99, gravity 0.03
 * - wind charge: speed 1.5, drag 0.95, no gravity
 *
 * The wind charge covers less ground over time than the pearl, so the wind
 * charge is aimed at the pearl's future position and catches it from behind.
 * The catch is predicted with the real game physics. The wind charge starts
 * at Charge Delay ticks of pearl age. For a catch at pearl age t the wind
 * charge has flown t - delay ticks.
 *
 * Nothing is thrown when no catch is likely. When the sequence ends,
 * PearlCatch restores your slot and stays on like SpearLunge. Press the bind
 * again to run it again. Every throw is a normal right click through the
 * vanilla mouse handler. The aim turns your real view, or snaps and restores
 * it when Silent Aim is on.
 */
object PearlCatch {
	private enum class Phase {
		IDLE, PEARL, CHARGE, AIM, DONE
	}

	private const val PEARL_SPEED = 1.5
	private const val PEARL_DRAG = 0.99
	private const val PEARL_GRAVITY = 0.03
	private const val WIND_SPEED = 1.5
	private const val WIND_DRAG = 0.95
	/** Gravity drop after j pearl ticks, per unit of no vertical speed. */
	private const val PEARL_GRAVITY_TERM = PEARL_GRAVITY * PEARL_DRAG / (1.0 - PEARL_DRAG)
	/** Longest pearl flight we look at, in ticks. Upward catches need about 40. */
	private const val MAX_PEARL_TICKS = 80
	/** Largest miss distance between the wind reach and the pearl that we accept, in blocks. */
	private const val CATCH_MARGIN = 0.7
	private const val UPWARD_PITCH = -89.5f
	private const val MIN_RATE = 4.0
	private const val MAX_RATE = 30.0

	private var phase = Phase.IDLE
	private var phaseStart = -1L
	private var savedSlot = -1
	private var pearlSlot = -1
	private var chargeSlot = -1
	private var pearlTargetYaw = 0f
	private var pearlTargetPitch = 0f
	private var pearlSpawn: Vec3d? = null
	private var pearlV0: Vec3d? = null
	private var pearlThrowAge = 0
	private var chargeTargetYaw = 0f
	private var chargeTargetPitch = 0f
	private var lastPlayer: ClientPlayerEntity? = null
	private var lastWorld: net.minecraft.client.world.ClientWorld? = null
	private var lastFailMillis = 0L
	private var lastAimFrameNanos = 0L

	// Silent Aim state
	private var silentSaved = false
	private var silentYaw = 0f
	private var silentPitch = 0f
	private var silentRestoreNanos = 0L

	/** Array list value: PEARL, CHARGE, AIM or DONE while the sequence runs. */
	@JvmStatic
	fun stateText(): String = when (phase) {
		Phase.PEARL -> "PEARL"
		Phase.CHARGE -> "CHARGE"
		Phase.AIM -> "AIM"
		Phase.DONE -> "DONE"
		else -> ""
	}

	/** Starts the sequence. Called when the module bind is pressed while PearlCatch is on. */
	@JvmStatic
	fun trigger(client: MinecraftClient?) {
		val m = Modules.get(Modules.PEARL_CATCH)
		val p = client?.player
		if (m == null || !m.isEnabled || phase != Phase.IDLE || client == null || p == null
			|| client.world == null || client.interactionManager == null
			|| client.currentScreen != null || client.getOverlay() != null || !client.isWindowFocused
			|| !p.isAlive || p.isSpectator
		) {
			return
		}
		pearlSlot = findSlot(p, Items.ENDER_PEARL)
		chargeSlot = findSlot(p, Items.WIND_CHARGE)
		if (pearlSlot < 0) {
			notifyFail(m, "NO ENDER PEARL")
			return
		}
		if (chargeSlot < 0) {
			notifyFail(m, "NO WIND CHARGE")
			return
		}
		val upward = BackTrack.mode(m, "aim_mode") == "UPWARD"
		val delay = Math.max(0, Math.round(BackTrack.num(m, "charge_delay")).toInt())
		pearlTargetYaw = p.yaw
		pearlTargetPitch = if (upward) UPWARD_PITCH else p.pitch
		val pearlDir = directionFromAngles(pearlTargetYaw, pearlTargetPitch)
		val pearlStart = spawnPoint(p)
		val pearlVel = pearlDir.multiply(PEARL_SPEED).add(shooterMovement(p))
		if (!canCatch(client, p, pearlStart, pearlVel, spawnPoint(p), shooterMovement(p), delay)) {
			notifyFail(m, "CATCH UNLIKELY")
			return
		}
		savedSlot = p.inventory.selectedSlot
		lastPlayer = p
		lastWorld = client.world
		phaseStart = p.age.toLong()
		phase = Phase.PEARL
	}

	/** Called once per rendered frame from the frame mixin. */
	@JvmStatic
	fun onFrame(client: MinecraftClient?) {
		val m = Modules.get(Modules.PEARL_CATCH)
		val p = client?.player
		if (m == null || !m.isEnabled || client == null || p == null || client.world == null
			|| client.interactionManager == null || client.currentScreen != null || client.getOverlay() != null
			|| !client.isWindowFocused || !p.isAlive || p.isSpectator
		) {
			if (phase != Phase.IDLE) stop(client, null)
			return
		}
		if (p !== lastPlayer || client.world !== lastWorld) {
			stop(client, null)
			lastPlayer = p
			lastWorld = client.world
		}
		// Put the old view back after a silent aim throw.
		if (silentSaved && System.nanoTime() >= silentRestoreNanos) {
			p.setYaw(silentYaw)
			p.setPitch(silentPitch)
			silentSaved = false
		}
		if (phase == Phase.IDLE) return
		val tick = p.age.toLong()
		when (phase) {
			Phase.PEARL -> {
				if (silent(m)) {
					snap(p, pearlTargetYaw, pearlTargetPitch)
					throwPearl(client, p, m)
				} else {
					ease(p, m, pearlTargetYaw, pearlTargetPitch)
					if (Math.abs(MathHelper.wrapDegrees(pearlTargetYaw - p.yaw)) <= 1.5f
						&& Math.abs(pearlTargetPitch - p.pitch) <= 1.5f
					) {
						throwPearl(client, p, m)
					} else if (tick > phaseStart + 20L) {
						fail(client, p, m, "THROW FAILED")
					}
				}
			}
			Phase.CHARGE -> {
				if (tick >= phaseStart) {
					phase = Phase.AIM
					phaseStart = tick
				}
			}
			Phase.AIM -> {
				val delay = Math.max(0, Math.round(BackTrack.num(m, "charge_delay")).toInt())
				val aim = solveWindAim(client, p, delay)
				if (aim == null) {
					if (tick > phaseStart + 6L) fail(client, p, m, "CATCH UNLIKELY")
					return
				}
				chargeTargetYaw = aim[0]
				chargeTargetPitch = aim[1]
				if (silent(m)) {
					snap(p, aim[0], aim[1])
					throwWind(client, p, m)
				} else {
					ease(p, m, aim[0], aim[1])
					if (Math.abs(MathHelper.wrapDegrees(aim[0] - p.yaw)) <= 1.5f
						&& Math.abs(aim[1] - p.pitch) <= 1.5f
					) {
						throwWind(client, p, m)
					} else if (tick > phaseStart + 30L) {
						fail(client, p, m, "NO CATCH")
					}
				}
			}
			Phase.DONE -> {
				if (tick >= phaseStart + 4L) {
					restoreSlot(p)
					resetState()
				}
			}
			else -> {}
		}
	}

	/* ---------- sequence ---------- */

	private fun throwPearl(client: MinecraftClient, p: ClientPlayerEntity, m: Module) {
		if (pearlSlot < 0 || pearlSlot > 8) {
			fail(client, p, m, "NO ENDER PEARL")
			return
		}
		p.inventory.setSelectedSlot(pearlSlot)
		pearlSpawn = spawnPoint(p)
		pearlV0 = lookVector(p).multiply(PEARL_SPEED).add(shooterMovement(p))
		pearlThrowAge = p.age
		clickUse(client)
		val delay = Math.max(0, Math.round(BackTrack.num(m, "charge_delay")).toInt())
		phase = Phase.CHARGE
		phaseStart = (p.age + delay).toLong()
	}

	private fun throwWind(client: MinecraftClient, p: ClientPlayerEntity, m: Module) {
		if (chargeSlot < 0 || chargeSlot > 8) {
			fail(client, p, m, "NO WIND CHARGE")
			return
		}
		p.inventory.setSelectedSlot(chargeSlot)
		clickUse(client)
		phase = Phase.DONE
		phaseStart = p.age.toLong()
	}

	private fun fail(client: MinecraftClient?, p: ClientPlayerEntity?, m: Module, message: String) {
		notifyFail(m, message)
		if (p != null) restoreSlot(p)
		stop(client, p)
	}

	/** Ends the sequence: put the slot and the view back, then clear all state. */
	private fun stop(client: MinecraftClient?, p: ClientPlayerEntity?) {
		val pl = p ?: client?.player
		if (pl != null) {
			restoreSlot(pl)
			if (silentSaved) {
				pl.setYaw(silentYaw)
				pl.setPitch(silentPitch)
				silentSaved = false
			}
		}
		resetState()
	}

	private fun restoreSlot(p: ClientPlayerEntity) {
		if (savedSlot in 0..8) {
			p.inventory.setSelectedSlot(savedSlot)
		}
	}

	private fun resetState() {
		phase = Phase.IDLE
		phaseStart = -1L
		savedSlot = -1
		pearlSlot = -1
		chargeSlot = -1
		pearlSpawn = null
		pearlV0 = null
		pearlThrowAge = 0
		silentSaved = false
		silentRestoreNanos = 0L
		lastAimFrameNanos = 0L
	}

	/* ---------- aim ---------- */

	private fun snap(p: ClientPlayerEntity, yaw: Float, pitch: Float) {
		if (!silentSaved) {
			silentYaw = p.yaw
			silentPitch = p.pitch
			silentSaved = true
		}
		silentRestoreNanos = System.nanoTime() + 110_000_000L
		p.setYaw(yaw)
		p.setPitch(pitch)
	}

	private fun ease(p: ClientPlayerEntity, m: Module, targetYaw: Float, targetPitch: Float) {
		val fraction = easeFraction(m)
		if (fraction <= 0.0f) return
		val yawDelta = MathHelper.wrapDegrees(targetYaw - p.yaw)
		val pitchDelta = MathHelper.wrapDegrees(targetPitch - p.pitch)
		p.setYaw(p.yaw + yawDelta * fraction)
		p.setPitch(MathHelper.clamp(p.pitch + pitchDelta * fraction, -90.0f, 90.0f))
	}

	private fun easeFraction(m: Module): Float {
		val now = System.nanoTime()
		var frameTime = if (lastAimFrameNanos == 0L) 0.016 else (now - lastAimFrameNanos) / 1_000_000_000.0
		lastAimFrameNanos = now
		frameTime = MathHelper.clamp(frameTime, 0.001, 0.1)
		val speed = MathHelper.clamp(BackTrack.num(m, "aim_speed"), 1.0, 100.0)
		val curved = Math.pow(speed / 100.0, 0.85)
		val rate = MIN_RATE + curved * (MAX_RATE - MIN_RATE)
		return Math.max(0.0, Math.min(1.0, 1.0 - Math.exp(-rate * frameTime))).toFloat()
	}

	/* ---------- physics ---------- */

	/**
	 * Rough check before the pearl is thrown: can a wind charge thrown after
	 * Charge Delay ticks still meet the predicted pearl? Uses the same physics
	 * and solver as the real throw.
	 */
	private fun canCatch(
		client: MinecraftClient, p: ClientPlayerEntity, pearlStart: Vec3d, pearlVel: Vec3d,
		windStart: Vec3d, windMove: Vec3d, delayTicks: Int
	): Boolean {
		return solveCatch(client, p, pearlStart, pearlVel, 0, windStart, windMove, delayTicks) != null
	}

	/**
	 * Finds the wind charge direction that meets the pearl. The pearl is at
	 * P(t) = pearlStart + pearlVel * S99(t) + (0, drop(t), 0) at pearl age t.
	 * A wind charge thrown now has flown tau = t - currentPearlAge - delay? No:
	 * the wind charge is thrown now, at pearl age pearlAgeNow, so at pearl age
	 * t it has flown tau = t - pearlAgeNow ticks and covers 1.5 * S95(tau).
	 * The error is the gap between that reach and the distance to the pearl.
	 * Returns { yaw, pitch } or null when no catch is likely.
	 */
	private fun solveWindAim(client: MinecraftClient, p: ClientPlayerEntity, delayTicks: Int): FloatArray? {
		val start = pearlSpawn ?: return null
		val vel = pearlV0 ?: return null
		val ageNow = p.age - pearlThrowAge
		return solveCatch(client, p, start, vel, ageNow, spawnPoint(p), shooterMovement(p), delayTicks)
	}

	private fun solveCatch(
		client: MinecraftClient, p: ClientPlayerEntity, pearlStart: Vec3d, pearlVel: Vec3d,
		pearlAgeNow: Int, windStart: Vec3d, windMove: Vec3d, delayTicks: Int
	): FloatArray? {
		val world = client.world ?: return null
		var best: FloatArray? = null
		var bestErr = Double.MAX_VALUE
		val firstAge = Math.max(pearlAgeNow + 1, delayTicks + 1)
		for (t in firstAge..MAX_PEARL_TICKS) {
			val tau = t - delayTicks
			if (tau <= 0) continue
			val pearlPos = pearlStart.add(pearlVel.multiply(pearlScale(t))).add(0.0, pearlDrop(t), 0.0)
			val delta = pearlPos.subtract(windStart)
			val dist = delta.length()
			// The wind charge reach is measured from the start speed (movement adds a little).
			val covered = WIND_SPEED * windScale(tau)
			val err = Math.max(0.0, dist - covered)
			if (err < bestErr - 1e-9) {
				if (!clearLine(client, p, pearlStart, pearlPos, world)) continue
				if (!clearLine(client, p, windStart, pearlPos, world)) continue
				if (dist < 1e-4) continue
				bestErr = err
				best = anglesFromDir(delta.multiply(1.0 / dist))
				if (bestErr <= 0.05) break
			}
		}
		return if (bestErr <= CATCH_MARGIN) best else null
	}

	/** Sum of 0.99^k for k = 1..j: the pearl distance per unit of start speed after j ticks. */
	private fun pearlScale(j: Int): Double {
		return PEARL_DRAG * (1.0 - Math.pow(PEARL_DRAG, j.toDouble())) / (1.0 - PEARL_DRAG)
	}

	/** Sum of 0.95^k for k = 1..j: the wind charge distance per unit of start speed after j ticks. */
	private fun windScale(j: Int): Double {
		return WIND_DRAG * (1.0 - Math.pow(WIND_DRAG, j.toDouble())) / (1.0 - WIND_DRAG)
	}

	/** Gravity drop of the pearl after j ticks, without vertical start speed. */
	private fun pearlDrop(j: Int): Double {
		return -PEARL_GRAVITY_TERM * (j - pearlScale(j))
	}

	/** Where a thrown item starts: the eye height minus 0.1, like the vanilla projectile spawn. */
	private fun spawnPoint(p: ClientPlayerEntity): Vec3d {
		return Vec3d(p.x, p.eyeY - 0.1, p.z)
	}

	/** The movement the game adds to a thrown projectile: your own movement, no Y while on ground. */
	private fun shooterMovement(p: ClientPlayerEntity): Vec3d {
		val v = p.velocity
		return Vec3d(v.x, if (p.isOnGround) 0.0 else v.y, v.z)
	}

	private fun clearLine(
		client: MinecraftClient, p: ClientPlayerEntity, from: Vec3d, to: Vec3d,
		world: net.minecraft.client.world.ClientWorld
	): Boolean {
		val hit = world.raycast(RaycastContext(from, to, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, p))
		return hit == null || hit.type == net.minecraft.util.hit.HitResult.Type.MISS
	}

	private fun anglesFromDir(dir: Vec3d): FloatArray {
		val horizontal = Math.sqrt(dir.x * dir.x + dir.z * dir.z)
		val yaw = Math.toDegrees(Math.atan2(-dir.x, dir.z)).toFloat()
		val pitch = MathHelper.clamp(-Math.toDegrees(Math.atan2(dir.y, horizontal)), -90.0, 90.0).toFloat()
		return floatArrayOf(yaw, pitch)
	}

	private fun directionFromAngles(yawDeg: Float, pitchDeg: Float): Vec3d {
		val yaw = Math.toRadians(yawDeg.toDouble())
		val pitch = Math.toRadians(pitchDeg.toDouble())
		return Vec3d(-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch))
	}

	private fun lookVector(p: ClientPlayerEntity): Vec3d = directionFromAngles(p.yaw, p.pitch)

	/* ---------- helpers ---------- */

	private fun findSlot(p: ClientPlayerEntity, item: Item): Int {
		for (i in 0..8) {
			val stack = p.inventory.getStack(i)
			if (stack != null && !stack.isEmpty && stack.item === item) return i
		}
		return -1
	}

	/** One normal right-button press and release through the vanilla mouse handler. */
	private fun clickUse(client: MinecraftClient) {
		val accessor = client.mouse as MouseAccessor
		val handle = client.window.handle
		val input = MouseInput(GLFW.GLFW_MOUSE_BUTTON_RIGHT, 0)
		accessor.`nyx$onMouseButton`(handle, input, GLFW.GLFW_PRESS)
		accessor.`nyx$onMouseButton`(handle, input, GLFW.GLFW_RELEASE)
	}

	private fun notifyFail(m: Module, message: String) {
		if (!BackTrack.bool(m, "notifications")) return
		val now = System.currentTimeMillis()
		if (now - lastFailMillis < 1000L) return
		lastFailMillis = now
		NotificationManager.warn("PEARLCATCH", message)
	}

	private fun silent(m: Module): Boolean = BackTrack.bool(m, "silent_aim")
}
