package com.example.game

import com.example.data.RacePose
import com.example.data.RunnerColor
import com.example.data.TrackDefinition
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

enum class ObstacleKind {
    HURDLE,
    OVERHEAD_BEAM,
    SPEED_PAD,
    SPRINGBOARD,
    PLATFORM,
}

data class TrackObstacle(
    val id: Int,
    val kind: ObstacleKind,
    val x: Float,
    val width: Float,
    val bottomY: Float,
    val height: Float,
)

data class TrackParticle(
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val life: Float,
    val maxLife: Float,
    val color: RunnerColor,
    val size: Float = 5f,
)

data class LocalRunnerPhysics(
    val posX: Float = 0f,
    val posY: Float = 0f,
    val velX: Float = 0f,
    val velY: Float = 0f,
    val pose: RacePose = RacePose.IDLE,
    val jumpsUsed: Int = 0,
    val slideTimer: Float = 0f,
    val stumbleTimer: Float = 0f,
    val boostTimer: Float = 0f,
    val combo: Int = 0,
    val animPhase: Float = 0f,
    val finished: Boolean = false,
    val finishTimeMs: Long = 0L,
    val clearedObstacleIds: Set<Int> = emptySet(),
    val hitObstacleIds: Set<Int> = emptySet(),
)

data class VisualRunner(
    val userId: String,
    val displayName: String,
    val color: RunnerColor,
    val posX: Float,
    val posY: Float,
    val velX: Float,
    val pose: RacePose,
    val animPhase: Float,
    val isLocal: Boolean,
    val finished: Boolean,
    val finishTimeMs: Long,
    val combo: Int = 0,
    val boostActive: Boolean = false,
)

object TrackGenerator {
    fun generateObstacles(track: TrackDefinition, seed: Long): List<TrackObstacle> {
        val rng = Random(seed)
        val list = mutableListOf<TrackObstacle>()
        var cursorX = 240f
        var id = 0
        val finishX = track.lengthMeters

        while (cursorX < finishX - 180f) {
            val roll = rng.nextFloat()
            val spacingBase = when (track) {
                TrackDefinition.STADIUM -> 195f
                TrackDefinition.ROOFTOP -> 185f
                TrackDefinition.GAUNTLET -> 175f
            }
            val spacing = spacingBase + rng.nextFloat() * 105f

            val obstacle = when {
                roll < 0.34f -> TrackObstacle(
                    id = id++,
                    kind = ObstacleKind.HURDLE,
                    x = cursorX,
                    width = 26f,
                    bottomY = 0f,
                    height = 46f,
                )
                roll < 0.58f -> TrackObstacle(
                    id = id++,
                    kind = ObstacleKind.OVERHEAD_BEAM,
                    x = cursorX,
                    width = 56f,
                    bottomY = 42f,
                    height = 58f,
                )
                roll < 0.74f -> TrackObstacle(
                    id = id++,
                    kind = ObstacleKind.SPEED_PAD,
                    x = cursorX,
                    width = 70f,
                    bottomY = 0f,
                    height = 10f,
                )
                roll < 0.88f -> TrackObstacle(
                    id = id++,
                    kind = ObstacleKind.SPRINGBOARD,
                    x = cursorX,
                    width = 48f,
                    bottomY = 0f,
                    height = 14f,
                )
                else -> TrackObstacle(
                    id = id++,
                    kind = ObstacleKind.PLATFORM,
                    x = cursorX,
                    width = 145f,
                    bottomY = 74f,
                    height = 14f,
                )
            }
            list.add(obstacle)
            cursorX += obstacle.width + spacing
        }
        return list
    }
}

object RacePhysicsEngine {
    private const val GRAVITY = -1550f
    private const val JUMP_VELOCITY = 560f
    private const val DOUBLE_JUMP_VELOCITY = 500f
    private const val SPRING_VELOCITY = 760f
    private const val STAND_HEIGHT = 76f
    private const val SLIDE_HEIGHT = 34f
    private const val RUNNER_HALF_WIDTH = 14f

    fun triggerJump(state: LocalRunnerPhysics): LocalRunnerPhysics {
        if (state.finished || state.stumbleTimer > 0.25f) return state
        return when {
            state.jumpsUsed == 0 -> state.copy(
                velY = JUMP_VELOCITY,
                jumpsUsed = 1,
                slideTimer = 0f,
                pose = RacePose.JUMP,
            )
            state.jumpsUsed == 1 -> state.copy(
                velY = DOUBLE_JUMP_VELOCITY,
                jumpsUsed = 2,
                slideTimer = 0f,
                pose = RacePose.DOUBLE_JUMP,
            )
            else -> state
        }
    }

    fun triggerSlide(state: LocalRunnerPhysics): LocalRunnerPhysics {
        if (state.finished || state.stumbleTimer > 0.2f) return state
        return if (state.posY <= 2f) {
            // Slight crouch-sprint burst on ground slide
            state.copy(
                slideTimer = 0.62f,
                pose = RacePose.SLIDE,
            )
        } else {
            // Fast-fall slam in mid-air so players can recover quicker
            state.copy(
                velY = min(state.velY, -460f),
                slideTimer = 0.45f,
            )
        }
    }

    fun step(
        state: LocalRunnerPhysics,
        track: TrackDefinition,
        obstacles: List<TrackObstacle>,
        dt: Float,
        elapsedMs: Long,
    ): LocalRunnerPhysics {
        if (state.finished) {
            val decelVel = max(0f, state.velX - 420f * dt)
            return state.copy(
                posX = min(track.lengthMeters + 60f, state.posX + decelVel * dt),
                posY = max(0f, state.posY + state.velY * dt),
                velX = decelVel,
                velY = if (state.posY > 0f) state.velY + GRAVITY * dt else 0f,
                pose = RacePose.FINISH,
                animPhase = state.animPhase + dt * 4f,
            )
        }

        val clampedDt = dt.coerceIn(0.001f, 0.05f)
        var stumbleTimer = max(0f, state.stumbleTimer - clampedDt)
        var boostTimer = max(0f, state.boostTimer - clampedDt)
        var slideTimer = max(0f, state.slideTimer - clampedDt)
        var combo = state.combo

        val comboBonus = combo.coerceAtMost(6) * 14f
        val boostBonus = if (boostTimer > 0f) 155f else 0f
        val targetVelX = when {
            stumbleTimer > 0f -> track.baseSpeed * 0.42f
            slideTimer > 0f -> (track.baseSpeed + comboBonus + boostBonus) * 1.04f
            else -> track.baseSpeed + comboBonus + boostBonus
        }

        val accel = if (targetVelX > state.velX) 720f else 900f
        val newVelX = if (abs(targetVelX - state.velX) <= accel * clampedDt) {
            targetVelX
        } else if (targetVelX > state.velX) {
            state.velX + accel * clampedDt
        } else {
            state.velX - accel * clampedDt
        }

        val newPosX = state.posX + newVelX * clampedDt
        var newVelY = state.velY + GRAVITY * clampedDt
        var newPosY = state.posY + newVelY * clampedDt
        var jumpsUsed = state.jumpsUsed

        // Platform landing check
        var landedOnPlatform = false
        for (obs in obstacles) {
            if (obs.kind == ObstacleKind.PLATFORM) {
                val withinX = newPosX + RUNNER_HALF_WIDTH >= obs.x && newPosX - RUNNER_HALF_WIDTH <= obs.x + obs.width
                val platformTop = obs.bottomY + obs.height
                if (withinX && state.posY >= platformTop - 8f && newPosY <= platformTop && newVelY <= 0f) {
                    newPosY = platformTop
                    newVelY = 0f
                    jumpsUsed = 0
                    landedOnPlatform = true
                    break
                }
            }
        }

        if (!landedOnPlatform && newPosY <= 0f) {
            newPosY = 0f
            newVelY = 0f
            jumpsUsed = 0
        }

        // Obstacle collisions & triggers
        val runnerHeight = if (slideTimer > 0f && newPosY <= 5f) SLIDE_HEIGHT else STAND_HEIGHT
        val runnerTop = newPosY + runnerHeight
        val runnerLeft = newPosX - RUNNER_HALF_WIDTH
        val runnerRight = newPosX + RUNNER_HALF_WIDTH

        val cleared = state.clearedObstacleIds.toMutableSet()
        val hit = state.hitObstacleIds.toMutableSet()

        for (obs in obstacles) {
            if (obs.x > newPosX + 90f) break
            if (obs.x + obs.width < newPosX - 60f) {
                if (obs.kind in listOf(ObstacleKind.HURDLE, ObstacleKind.OVERHEAD_BEAM) &&
                    obs.id !in cleared && obs.id !in hit
                ) {
                    cleared.add(obs.id)
                    combo = (combo + 1).coerceAtMost(6)
                }
                continue
            }

            val overlapX = runnerRight > obs.x + 4f && runnerLeft < obs.x + obs.width - 4f
            val obsTop = obs.bottomY + obs.height
            val overlapY = runnerTop > obs.bottomY + 4f && newPosY < obsTop - 4f

            if (overlapX && overlapY) {
                when (obs.kind) {
                    ObstacleKind.SPEED_PAD -> {
                        if (obs.id !in cleared) {
                            cleared.add(obs.id)
                            boostTimer = max(boostTimer, 1.35f)
                            combo = (combo + 1).coerceAtMost(6)
                        }
                    }
                    ObstacleKind.SPRINGBOARD -> {
                        if (obs.id !in cleared) {
                            cleared.add(obs.id)
                            newVelY = SPRING_VELOCITY
                            newPosY = max(newPosY, obsTop + 2f)
                            jumpsUsed = 1
                            slideTimer = 0f
                        }
                    }
                    ObstacleKind.HURDLE, ObstacleKind.OVERHEAD_BEAM -> {
                        if (obs.id !in hit) {
                            hit.add(obs.id)
                            stumbleTimer = 0.55f
                            boostTimer = 0f
                            combo = 0
                        }
                    }
                    ObstacleKind.PLATFORM -> Unit
                }
            }
        }

        val isFinished = newPosX >= track.lengthMeters
        val newPose = when {
            isFinished -> RacePose.FINISH
            stumbleTimer > 0f -> RacePose.STUMBLE
            newPosY > 4f && jumpsUsed >= 2 -> RacePose.DOUBLE_JUMP
            newPosY > 4f -> RacePose.JUMP
            slideTimer > 0f -> RacePose.SLIDE
            else -> RacePose.RUN
        }

        val speedRatio = (newVelX / track.baseSpeed).coerceIn(0.5f, 1.8f)
        return state.copy(
            posX = min(newPosX, track.lengthMeters),
            posY = newPosY,
            velX = newVelX,
            velY = newVelY,
            pose = newPose,
            jumpsUsed = jumpsUsed,
            slideTimer = slideTimer,
            stumbleTimer = stumbleTimer,
            boostTimer = boostTimer,
            combo = combo,
            animPhase = state.animPhase + clampedDt * 12.5f * speedRatio,
            finished = isFinished,
            finishTimeMs = if (isFinished) elapsedMs.coerceAtLeast(1000L) else 0L,
            clearedObstacleIds = cleared,
            hitObstacleIds = hit,
        )
    }

    /**
     * AI Pacer for Solo Time Trial mode so single-player practice still feels like a competitive 2D race.
     */
    fun stepSoloPacer(
        pacer: LocalRunnerPhysics,
        track: TrackDefinition,
        obstacles: List<TrackObstacle>,
        dt: Float,
        elapsedMs: Long,
    ): LocalRunnerPhysics {
        if (pacer.finished) return step(pacer, track, obstacles, dt, elapsedMs)
        var next = pacer
        val lookAhead = obstacles.firstOrNull { it.x > pacer.posX && it.x - pacer.posX < 85f }
        if (lookAhead != null) {
            when (lookAhead.kind) {
                ObstacleKind.HURDLE -> if (pacer.posY <= 2f) next = triggerJump(next)
                ObstacleKind.OVERHEAD_BEAM -> if (pacer.posY <= 2f && pacer.slideTimer <= 0f) next = triggerSlide(next)
                else -> Unit
            }
        }
        return step(next, track, obstacles, dt, elapsedMs)
    }
}
