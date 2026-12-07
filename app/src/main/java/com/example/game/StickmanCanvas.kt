package com.example.game

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.example.data.RacePose
import com.example.data.TrackDefinition
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.NeonLime
import com.example.ui.theme.NightBg
import com.example.ui.theme.SolarCoral
import com.example.ui.theme.TrophyGold
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun StickmanRaceCanvas(
    track: TrackDefinition,
    obstacles: List<TrackObstacle>,
    runners: List<VisualRunner>,
    particles: List<TrackParticle>,
    cameraX: Float,
    modifier: Modifier = Modifier,
) {
    val textMeasurer = rememberTextMeasurer()

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val groundScreenY = h * 0.77f
        val worldScale = (h / 340f).coerceIn(0.85f, 2.2f)
        val cameraScreenOriginX = w * 0.24f

        // 1. Sky & Stadium Backdrop
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    NightBg,
                    Color(0xFF131D38),
                    Color(0xFF1A284A),
                )
            )
        )

        drawParallaxStadium(
            cameraX = cameraX,
            width = w,
            groundY = groundScreenY,
            accent = track.accentColor,
        )

        // 2. Track Floor & Lane Markings
        drawTrackFloor(
            cameraX = cameraX,
            width = w,
            height = h,
            groundY = groundScreenY,
            worldScale = worldScale,
            accent = track.accentColor,
        )

        // 3. Finish Line Arch
        val finishScreenX = cameraScreenOriginX + (track.lengthMeters - cameraX) * worldScale
        if (finishScreenX in -120f..(w + 140f)) {
            drawFinishArch(
                screenX = finishScreenX,
                groundY = groundScreenY,
                scale = worldScale,
            )
        }

        // 4. Obstacles & Boost Pads
        for (obs in obstacles) {
            val screenX = cameraScreenOriginX + (obs.x - cameraX) * worldScale
            val screenW = obs.width * worldScale
            if (screenX + screenW < -40f || screenX > w + 40f) continue
            drawObstacle(
                obs = obs,
                screenX = screenX,
                groundY = groundScreenY,
                scale = worldScale,
            )
        }

        // 5. Particles
        for (p in particles) {
            val px = cameraScreenOriginX + (p.x - cameraX) * worldScale
            val py = groundScreenY - p.y * worldScale
            val alpha = (p.life / p.maxLife).coerceIn(0f, 1f)
            drawCircle(
                color = p.color.hexColor.copy(alpha = alpha * 0.85f),
                radius = p.size * worldScale * 0.55f,
                center = Offset(px, py),
            )
        }

        // 6. Remote runners first, local runner on top
        val sortedRunners = runners.sortedBy { if (it.isLocal) 1 else 0 }
        for ((idx, runner) in sortedRunners.withIndex()) {
            val laneOffsetY = if (runner.isLocal) 0f else (idx % 3) * 3f
            val rx = cameraScreenOriginX + (runner.posX - cameraX) * worldScale
            val ry = groundScreenY - runner.posY * worldScale + laneOffsetY

            if (rx < -45f) {
                drawOffscreenMarker(
                    textMeasurer = textMeasurer,
                    runner = runner,
                    isAhead = false,
                    y = (groundScreenY - 75f * worldScale).coerceAtLeast(32f),
                    canvasWidth = w,
                )
                continue
            }
            if (rx > w + 45f) {
                drawOffscreenMarker(
                    textMeasurer = textMeasurer,
                    runner = runner,
                    isAhead = true,
                    y = (groundScreenY - 75f * worldScale).coerceAtLeast(32f),
                    canvasWidth = w,
                )
                continue
            }

            drawStickmanRunner(
                runner = runner,
                screenX = rx,
                footY = ry,
                scale = worldScale,
                textMeasurer = textMeasurer,
            )
        }
    }
}

private fun DrawScope.drawParallaxStadium(
    cameraX: Float,
    width: Float,
    groundY: Float,
    accent: Color,
) {
    // Distant skyline silhouettes
    val skylineOffset = -(cameraX * 0.14f) % 180f
    var x = skylineOffset - 180f
    var i = 0
    while (x < width + 180f) {
        val bh = 45f + ((i * 37) % 70)
        val bw = 42f + ((i * 19) % 28)
        drawRect(
            color = Color(0xFF0E162B),
            topLeft = Offset(x, groundY - bh - 26f),
            size = Size(bw, bh + 26f),
        )
        // Tiny lit windows
        if (i % 2 == 0) {
            drawRect(
                color = accent.copy(alpha = 0.18f),
                topLeft = Offset(x + 8f, groundY - bh - 14f),
                size = Size(bw * 0.45f, 4f),
            )
        }
        x += 76f
        i++
    }

    // Stadium spotlight beams
    val beamOffset = -(cameraX * 0.35f) % 420f
    var bx = beamOffset - 210f
    while (bx < width + 420f) {
        val beamPath = Path().apply {
            moveTo(bx, 0f)
            lineTo(bx + 36f, 0f)
            lineTo(bx + 150f, groundY)
            lineTo(bx - 60f, groundY)
            close()
        }
        drawPath(
            path = beamPath,
            brush = Brush.verticalGradient(
                colors = listOf(accent.copy(alpha = 0.08f), Color.Transparent),
                startY = 0f,
                endY = groundY,
            ),
        )
        bx += 420f
    }

    // Horizon glow line
    drawLine(
        color = accent.copy(alpha = 0.35f),
        start = Offset(0f, groundY - 2f),
        end = Offset(width, groundY - 2f),
        strokeWidth = 2f,
    )
}

private fun DrawScope.drawTrackFloor(
    cameraX: Float,
    width: Float,
    height: Float,
    groundY: Float,
    worldScale: Float,
    accent: Color,
) {
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF1D2847), Color(0xFF0E1528)),
            startY = groundY,
            endY = height,
        ),
        topLeft = Offset(0f, groundY),
        size = Size(width, height - groundY),
    )

    // Top track neon edge
    drawLine(
        color = accent,
        start = Offset(0f, groundY),
        end = Offset(width, groundY),
        strokeWidth = 3.5f,
    )

    // Scrolling distance hash marks
    val stepWorld = 80f
    val firstMark = ((cameraX / stepWorld).toInt() - 2) * stepWorld
    var worldMark = firstMark
    val originX = width * 0.24f
    while (true) {
        val sx = originX + (worldMark - cameraX) * worldScale
        if (sx > width + 60f) break
        if (sx >= -60f) {
            drawLine(
                color = Color(0xFF334678),
                start = Offset(sx, groundY + 12f),
                end = Offset(sx - 18f, height),
                strokeWidth = 2f,
            )
        }
        worldMark += stepWorld
    }
}

private fun DrawScope.drawFinishArch(
    screenX: Float,
    groundY: Float,
    scale: Float,
) {
    val archHeight = 148f * scale
    val postWidth = 10f * scale
    // Posts
    drawRect(
        color = TrophyGold,
        topLeft = Offset(screenX - postWidth / 2f, groundY - archHeight),
        size = Size(postWidth, archHeight),
    )
    // Checkered banner
    val bannerW = 46f * scale
    val bannerH = 26f * scale
    val cols = 4
    val rows = 2
    val cellW = bannerW / cols
    val cellH = bannerH / rows
    for (r in 0 until rows) {
        for (c in 0 until cols) {
            val isWhite = (r + c) % 2 == 0
            drawRect(
                color = if (isWhite) Color.White else Color(0xFF111827),
                topLeft = Offset(
                    screenX - bannerW / 2f + c * cellW,
                    groundY - archHeight + r * cellH
                ),
                size = Size(cellW, cellH),
            )
        }
    }
    // Checkered finish tape across track
    drawLine(
        color = TrophyGold.copy(alpha = 0.8f),
        start = Offset(screenX, groundY - 48f * scale),
        end = Offset(screenX, groundY),
        strokeWidth = 3f * scale,
    )
}

private fun DrawScope.drawObstacle(
    obs: TrackObstacle,
    screenX: Float,
    groundY: Float,
    scale: Float,
) {
    val w = obs.width * scale
    val h = obs.height * scale
    val bottomScreenY = groundY - obs.bottomY * scale
    val topScreenY = bottomScreenY - h

    when (obs.kind) {
        ObstacleKind.HURDLE -> {
            // Left & right upright legs
            drawLine(
                color = Color(0xFF94A3B8),
                start = Offset(screenX + 4f * scale, groundY),
                end = Offset(screenX + 8f * scale, topScreenY),
                strokeWidth = 4f * scale,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = Color(0xFF94A3B8),
                start = Offset(screenX + w - 4f * scale, groundY),
                end = Offset(screenX + w - 8f * scale, topScreenY),
                strokeWidth = 4f * scale,
                cap = StrokeCap.Round,
            )
            // High-visibility coral hurdle crossbar
            drawRoundRect(
                color = SolarCoral,
                topLeft = Offset(screenX, topScreenY),
                size = Size(w, 12f * scale),
                cornerRadius = CornerRadius(4f * scale, 4f * scale),
            )
            drawRoundRect(
                color = Color.White.copy(alpha = 0.7f),
                topLeft = Offset(screenX + 4f * scale, topScreenY + 3f * scale),
                size = Size(w - 8f * scale, 4f * scale),
                cornerRadius = CornerRadius(2f * scale, 2f * scale),
            )
        }

        ObstacleKind.OVERHEAD_BEAM -> {
            // Laser emitter ceiling support + danger barrier (must SLIDE under!)
            drawLine(
                color = Color(0xFF64748B),
                start = Offset(screenX + w / 2f, topScreenY - 70f * scale),
                end = Offset(screenX + w / 2f, topScreenY),
                strokeWidth = 4f * scale,
            )
            drawRoundRect(
                color = Color(0xFFFF2E63),
                topLeft = Offset(screenX, topScreenY),
                size = Size(w, h),
                cornerRadius = CornerRadius(6f * scale, 6f * scale),
            )
            drawRoundRect(
                color = Color.White.copy(alpha = 0.65f),
                topLeft = Offset(screenX + 6f * scale, topScreenY + h - 8f * scale),
                size = Size(w - 12f * scale, 3f * scale),
                cornerRadius = CornerRadius(2f * scale, 2f * scale),
            )
        }

        ObstacleKind.SPEED_PAD -> {
            drawRoundRect(
                color = NeonLime.copy(alpha = 0.25f),
                topLeft = Offset(screenX, groundY - 8f * scale),
                size = Size(w, 8f * scale),
                cornerRadius = CornerRadius(4f * scale, 4f * scale),
            )
            // Three forward chevrons
            for (c in 0..2) {
                val cx = screenX + (12f + c * 20f) * scale
                val cy = groundY - 4f * scale
                val chevron = Path().apply {
                    moveTo(cx - 5f * scale, cy - 6f * scale)
                    lineTo(cx + 5f * scale, cy)
                    lineTo(cx - 5f * scale, cy + 4f * scale)
                }
                drawPath(
                    path = chevron,
                    color = NeonLime,
                    style = Stroke(width = 3f * scale, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
        }

        ObstacleKind.SPRINGBOARD -> {
            drawRoundRect(
                color = CyberCyan,
                topLeft = Offset(screenX, topScreenY),
                size = Size(w, h),
                cornerRadius = CornerRadius(5f * scale, 5f * scale),
            )
            drawLine(
                color = Color.White,
                start = Offset(screenX + 6f * scale, topScreenY + 3f * scale),
                end = Offset(screenX + w - 6f * scale, topScreenY + 3f * scale),
                strokeWidth = 2.5f * scale,
                cap = StrokeCap.Round,
            )
        }

        ObstacleKind.PLATFORM -> {
            drawRoundRect(
                color = Color(0xFF28375E),
                topLeft = Offset(screenX, topScreenY),
                size = Size(w, h),
                cornerRadius = CornerRadius(5f * scale, 5f * scale),
            )
            drawLine(
                color = CyberCyan,
                start = Offset(screenX + 2f * scale, topScreenY + 2f * scale),
                end = Offset(screenX + w - 2f * scale, topScreenY + 2f * scale),
                strokeWidth = 3f * scale,
                cap = StrokeCap.Round,
            )
        }
    }
}

private fun DrawScope.drawStickmanRunner(
    runner: VisualRunner,
    screenX: Float,
    footY: Float,
    scale: Float,
    textMeasurer: TextMeasurer,
) {
    val bodyColor = runner.color.hexColor
    val strokeW = (if (runner.isLocal) 4.8f else 3.8f) * scale
    val headRadius = 9.5f * scale

    // Ground shadow
    val heightAboveGround = 0f // local shadow scale handled via visual cue
    drawOval(
        color = Color.Black.copy(alpha = 0.28f),
        topLeft = Offset(screenX - 15f * scale, footY - 3f * scale),
        size = Size(30f * scale, 6f * scale),
    )

    // Boost aura lines
    if (runner.boostActive) {
        for (i in 0..2) {
            val ly = footY - (18f + i * 16f) * scale
            drawLine(
                color = bodyColor.copy(alpha = 0.6f),
                start = Offset(screenX - (22f + i * 7f) * scale, ly),
                end = Offset(screenX - 8f * scale, ly),
                strokeWidth = 2.5f * scale,
                cap = StrokeCap.Round,
            )
        }
    }

    val phase = runner.animPhase
    val hip: Offset
    val shoulder: Offset
    val headCenter: Offset
    val kneeL: Offset
    val footL: Offset
    val kneeR: Offset
    val footR: Offset
    val elbowL: Offset
    val handL: Offset
    val elbowR: Offset
    val handR: Offset

    when (runner.pose) {
        RacePose.SLIDE -> {
            // Low aerodynamic baseball-style parkour slide
            hip = Offset(screenX - 6f * scale, footY - 12f * scale)
            shoulder = Offset(screenX - 20f * scale, footY - 22f * scale)
            headCenter = Offset(screenX - 24f * scale, footY - 31f * scale)
            kneeL = Offset(screenX + 10f * scale, footY - 10f * scale)
            footL = Offset(screenX + 25f * scale, footY - 4f * scale)
            kneeR = Offset(screenX + 4f * scale, footY - 16f * scale)
            footR = Offset(screenX + 16f * scale, footY - 6f * scale)
            elbowL = Offset(screenX - 12f * scale, footY - 26f * scale)
            handL = Offset(screenX - 2f * scale, footY - 28f * scale)
            elbowR = Offset(screenX - 28f * scale, footY - 14f * scale)
            handR = Offset(screenX - 34f * scale, footY - 8f * scale)
        }

        RacePose.JUMP, RacePose.DOUBLE_JUMP -> {
            val tuck = if (runner.pose == RacePose.DOUBLE_JUMP) sin(phase * 1.4f) * 6f * scale else 0f
            hip = Offset(screenX - 2f * scale, footY - 30f * scale)
            shoulder = Offset(screenX + 6f * scale, footY - 56f * scale)
            headCenter = Offset(screenX + 10f * scale, footY - 68f * scale)
            kneeL = Offset(screenX + 12f * scale, footY - 20f * scale + tuck)
            footL = Offset(screenX + 6f * scale, footY - 7f * scale + tuck)
            kneeR = Offset(screenX - 10f * scale, footY - 18f * scale - tuck)
            footR = Offset(screenX - 20f * scale, footY - 9f * scale - tuck)
            elbowL = Offset(screenX + 16f * scale, footY - 50f * scale)
            handL = Offset(screenX + 22f * scale, footY - 62f * scale)
            elbowR = Offset(screenX - 6f * scale, footY - 48f * scale)
            handR = Offset(screenX - 16f * scale, footY - 54f * scale)
        }

        RacePose.STUMBLE -> {
            val wobble = sin(phase * 2.2f) * 8f * scale
            hip = Offset(screenX - 4f * scale, footY - 24f * scale)
            shoulder = Offset(screenX + 4f * scale + wobble, footY - 48f * scale)
            headCenter = Offset(screenX + 8f * scale + wobble, footY - 60f * scale)
            kneeL = Offset(screenX + 6f * scale, footY - 13f * scale)
            footL = Offset(screenX + 10f * scale, footY)
            kneeR = Offset(screenX - 10f * scale, footY - 12f * scale)
            footR = Offset(screenX - 14f * scale, footY)
            elbowL = Offset(screenX + 15f * scale, footY - 40f * scale)
            handL = Offset(screenX + 24f * scale, footY - 32f * scale)
            elbowR = Offset(screenX - 12f * scale, footY - 42f * scale)
            handR = Offset(screenX - 20f * scale, footY - 34f * scale)
        }

        RacePose.FINISH -> {
            // Victory hands up!
            hip = Offset(screenX, footY - 30f * scale)
            shoulder = Offset(screenX + 1f * scale, footY - 57f * scale)
            headCenter = Offset(screenX + 1f * scale, footY - 70f * scale)
            kneeL = Offset(screenX - 6f * scale, footY - 15f * scale)
            footL = Offset(screenX - 9f * scale, footY)
            kneeR = Offset(screenX + 7f * scale, footY - 15f * scale)
            footR = Offset(screenX + 10f * scale, footY)
            elbowL = Offset(screenX - 12f * scale, footY - 66f * scale)
            handL = Offset(screenX - 16f * scale, footY - 82f * scale)
            elbowR = Offset(screenX + 13f * scale, footY - 66f * scale)
            handR = Offset(screenX + 17f * scale, footY - 82f * scale)
        }

        RacePose.IDLE -> {
            val bob = sin(phase * 0.4f) * 2f * scale
            hip = Offset(screenX, footY - 30f * scale + bob)
            shoulder = Offset(screenX + 4f * scale, footY - 56f * scale + bob)
            headCenter = Offset(screenX + 5f * scale, footY - 68f * scale + bob)
            kneeL = Offset(screenX - 5f * scale, footY - 15f * scale)
            footL = Offset(screenX - 8f * scale, footY)
            kneeR = Offset(screenX + 7f * scale, footY - 15f * scale)
            footR = Offset(screenX + 9f * scale, footY)
            elbowL = Offset(screenX + 12f * scale, footY - 46f * scale + bob)
            handL = Offset(screenX + 18f * scale, footY - 38f * scale + bob)
            elbowR = Offset(screenX - 6f * scale, footY - 46f * scale + bob)
            handR = Offset(screenX - 10f * scale, footY - 38f * scale + bob)
        }

        RacePose.RUN -> {
            // Dynamic articulated sprinting cycle
            val legSwing = sin(phase)
            val legSwingOpp = sin(phase + PI.toFloat())
            val bounce = abs(cos(phase)) * 3.5f * scale
            hip = Offset(screenX, footY - 29f * scale - bounce)
            shoulder = Offset(screenX + 9f * scale, footY - 55f * scale - bounce)
            headCenter = Offset(screenX + 12f * scale, footY - 67f * scale - bounce)

            kneeL = Offset(hip.x + legSwing * 14f * scale, hip.y + 14f * scale)
            footL = Offset(
                kneeL.x + (legSwing * 10f - 6f) * scale,
                footY - (if (legSwing > 0f) legSwing * 7f else 0f) * scale
            )

            kneeR = Offset(hip.x + legSwingOpp * 14f * scale, hip.y + 14f * scale)
            footR = Offset(
                kneeR.x + (legSwingOpp * 10f - 6f) * scale,
                footY - (if (legSwingOpp > 0f) legSwingOpp * 7f else 0f) * scale
            )

            elbowL = Offset(shoulder.x + legSwingOpp * 12f * scale, shoulder.y + 12f * scale)
            handL = Offset(elbowL.x + 9f * scale, elbowL.y - 6f * scale)

            elbowR = Offset(shoulder.x + legSwing * 12f * scale, shoulder.y + 12f * scale)
            handR = Offset(elbowR.x + 9f * scale, elbowR.y - 6f * scale)
        }
    }

    // Back limbs slightly darker for depth
    val backColor = bodyColor.copy(alpha = 0.72f)

    // Back arm & back leg
    drawLine(backColor, shoulder, elbowR, strokeWidth = strokeW * 0.9f, cap = StrokeCap.Round)
    drawLine(backColor, elbowR, handR, strokeWidth = strokeW * 0.85f, cap = StrokeCap.Round)
    drawLine(backColor, hip, kneeR, strokeWidth = strokeW, cap = StrokeCap.Round)
    drawLine(backColor, kneeR, footR, strokeWidth = strokeW * 0.9f, cap = StrokeCap.Round)

    // Torso
    drawLine(bodyColor, hip, shoulder, strokeWidth = strokeW * 1.15f, cap = StrokeCap.Round)

    // Trailing headband scarf
    val scarfWave = sin(phase * 1.6f) * 4f * scale
    val scarfPath = Path().apply {
        moveTo(headCenter.x - 5f * scale, headCenter.y - 2f * scale)
        quadraticTo(
            headCenter.x - 16f * scale,
            headCenter.y - 4f * scale + scarfWave,
            headCenter.x - 27f * scale,
            headCenter.y + 2f * scale - scarfWave,
        )
    }
    drawPath(
        path = scarfPath,
        color = bodyColor,
        style = Stroke(width = 3.2f * scale, cap = StrokeCap.Round),
    )

    // Head
    drawCircle(
        color = Color(0xFF0B1020),
        radius = headRadius,
        center = headCenter,
    )
    drawCircle(
        color = bodyColor,
        radius = headRadius,
        center = headCenter,
        style = Stroke(width = strokeW * 0.85f),
    )

    // Front leg & front arm
    drawLine(bodyColor, hip, kneeL, strokeWidth = strokeW, cap = StrokeCap.Round)
    drawLine(bodyColor, kneeL, footL, strokeWidth = strokeW * 0.9f, cap = StrokeCap.Round)
    drawLine(bodyColor, shoulder, elbowL, strokeWidth = strokeW * 0.9f, cap = StrokeCap.Round)
    drawLine(bodyColor, elbowL, handL, strokeWidth = strokeW * 0.85f, cap = StrokeCap.Round)

    // Runner Nameplate Tag above head
    val tagText = if (runner.isLocal) "YOU" else runner.displayName.take(10)
    val measured = textMeasurer.measure(
        text = tagText,
        style = TextStyle(
            color = if (runner.isLocal) Color(0xFF0B1020) else Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
        ),
    )
    val padX = 7f * scale
    val padY = 2.5f * scale
    val boxW = measured.size.width + padX * 2f
    val boxH = measured.size.height + padY * 2f
    val boxTopLeft = Offset(
        headCenter.x - boxW / 2f,
        headCenter.y - headRadius - boxH - 8f * scale,
    )
    drawRoundRect(
        color = if (runner.isLocal) bodyColor else Color(0xCC131B31),
        topLeft = boxTopLeft,
        size = Size(boxW, boxH),
        cornerRadius = CornerRadius(6f, 6f),
    )
    drawText(
        textLayoutResult = measured,
        topLeft = Offset(boxTopLeft.x + padX, boxTopLeft.y + padY),
    )
}

private fun DrawScope.drawOffscreenMarker(
    textMeasurer: TextMeasurer,
    runner: VisualRunner,
    isAhead: Boolean,
    y: Float,
    canvasWidth: Float,
) {
    val label = if (isAhead) "${runner.displayName.take(7)} ▶" else "◀ ${runner.displayName.take(7)}"
    val measured = textMeasurer.measure(
        text = label,
        style = TextStyle(
            color = runner.color.hexColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
        ),
    )
    val boxW = measured.size.width + 14f
    val boxH = measured.size.height + 8f
    val boxX = if (isAhead) canvasWidth - boxW - 10f else 10f
    drawRoundRect(
        color = Color(0xCC0B1020),
        topLeft = Offset(boxX, y),
        size = Size(boxW, boxH),
        cornerRadius = CornerRadius(8f, 8f),
    )
    drawText(
        textLayoutResult = measured,
        topLeft = Offset(boxX + 7f, y + 4f),
    )
}
