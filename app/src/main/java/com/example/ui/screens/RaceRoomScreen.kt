package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.RacePose
import com.example.data.RaceRoom
import com.example.data.RacerState
import com.example.data.RunnerColor
import com.example.data.TrackDefinition
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.game.LocalRunnerPhysics
import com.example.game.RacePhysicsEngine
import com.example.game.StickmanRaceCanvas
import com.example.game.TrackGenerator
import com.example.game.TrackParticle
import com.example.game.VisualRunner
import com.example.ui.formatMillis
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.NeonLime
import com.example.ui.theme.NightBg
import com.example.ui.theme.NightSurface
import com.example.ui.theme.NightSurfaceVariant
import com.example.ui.theme.SolarCoral
import com.example.ui.theme.TrophyGold
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.random.Random

@Composable
fun MultiplayerRaceRoomScreen(
    currentUserId: String,
    profile: UserProfile?,
    roomState: UiState<RaceRoom?>,
    racers: List<RacerState>,
    onToggleReady: (String, Boolean) -> Unit,
    onStartCountdown: (String) -> Unit,
    onMarkRaceActive: (String) -> Unit,
    onPushTelemetry: (String, Double, Double, Double, Double, RacePose, Boolean, Long) -> Unit,
    onFinishRace: (String, Long) -> Unit,
    onLeaveRoom: () -> Unit,
) {
    BackHandler { onLeaveRoom() }

    when (roomState) {
        is UiState.Loading -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(NightBg),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = NeonLime)
            }
        }

        is UiState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(NightBg)
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = roomState.message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(onClick = onLeaveRoom) {
                        Text(stringResource(R.string.leave_room_button))
                    }
                }
            }
        }

        is UiState.Success -> {
            val room = roomState.data
            if (room == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(NightBg)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "Lobby closed by host.",
                            color = MaterialTheme.colorScheme.onBackground,
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(onClick = onLeaveRoom) {
                            Text("Back to Lobbies")
                        }
                    }
                }
                return
            }

            if (room.status == "waiting") {
                WaitingRoomLobby(
                    currentUserId = currentUserId,
                    room = room,
                    racers = racers,
                    onToggleReady = {
                        val me = racers.firstOrNull { it.userId == currentUserId }
                        onToggleReady(room.roomCode, me?.ready ?: false)
                    },
                    onStartRace = { onStartCountdown(room.roomCode) },
                    onLeaveRoom = onLeaveRoom,
                )
            } else {
                LiveRacePlayfield(
                    isSolo = false,
                    currentUserId = currentUserId,
                    displayName = profile?.displayName ?: "You",
                    runnerColor = RunnerColor.fromRaw(profile?.runnerColor),
                    track = TrackDefinition.fromId(room.trackId),
                    seed = room.trackSeed,
                    roomStatus = room.status,
                    isHost = room.hostId == currentUserId,
                    winnerName = room.winnerName,
                    remoteRacers = racers.filter { it.userId != currentUserId },
                    onTransitionToActive = { onMarkRaceActive(room.roomCode) },
                    onPushTelemetry = { prog, px, py, vx, pose, fin, timeMs ->
                        onPushTelemetry(room.roomCode, prog, px, py, vx, pose, fin, timeMs)
                    },
                    onFinish = { timeMs -> onFinishRace(room.roomCode, timeMs) },
                    onReplaySolo = null,
                    onLeave = onLeaveRoom,
                )
            }
        }
    }
}

@Composable
fun SoloPracticeRaceScreen(
    currentUserId: String,
    profile: UserProfile?,
    track: TrackDefinition,
    seed: Long,
    onFinishSolo: (Boolean, Long) -> Unit,
    onRestartSolo: (TrackDefinition) -> Unit,
    onLeave: () -> Unit,
) {
    BackHandler { onLeave() }

    LiveRacePlayfield(
        isSolo = true,
        currentUserId = currentUserId,
        displayName = profile?.displayName ?: "You",
        runnerColor = RunnerColor.fromRaw(profile?.runnerColor),
        track = track,
        seed = seed,
        roomStatus = "countdown",
        isHost = true,
        winnerName = null,
        remoteRacers = emptyList(),
        onTransitionToActive = {},
        onPushTelemetry = { _, _, _, _, _, _, _ -> },
        onFinish = { timeMs -> onFinishSolo(true, timeMs) },
        onReplaySolo = { onRestartSolo(track) },
        onLeave = onLeave,
    )
}

@Composable
private fun WaitingRoomLobby(
    currentUserId: String,
    room: RaceRoom,
    racers: List<RacerState>,
    onToggleReady: () -> Unit,
    onStartRace: () -> Unit,
    onLeaveRoom: () -> Unit,
) {
    val context = LocalContext.current
    val track = TrackDefinition.fromId(room.trackId)
    val isHost = room.hostId == currentUserId
    val me = racers.firstOrNull { it.userId == currentUserId }
    val allReady = racers.isNotEmpty() && racers.all { it.ready }
    var copiedBanner by remember { mutableStateOf(false) }

    LaunchedEffect(copiedBanner) {
        if (copiedBanner) {
            delay(1800)
            copiedBanner = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NightBg)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(
                        onClick = onLeaveRoom,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("leave_lobby_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.leave_room_button),
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    Text(
                        text = "Race Lobby",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Spacer(modifier = Modifier.width(48.dp))
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Room Code & Track Header Card
                Card(
                    colors = CardDefaults.cardColors(containerColor = NightSurface),
                    border = BorderStroke(1.dp, track.accentColor.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column {
                                Text(
                                    text = "ROOM CODE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = room.roomCode,
                                    style = MaterialTheme.typography.displaySmall,
                                    color = track.accentColor,
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    val clipboard =
                                        context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(
                                        ClipData.newPlainText("Room Code", room.roomCode)
                                    )
                                    copiedBanner = true
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("copy_room_code_button"),
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (copiedBanner) "Copied!" else "Copy")
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "${track.title} • ${track.lengthMeters.toInt()}m • ${room.memberUids.size}/${room.maxPlayers} Racers",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "Joined Runners",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f, fill = false),
                ) {
                    items(racers, key = { it.userId }) { racer ->
                        val color = RunnerColor.fromRaw(racer.runnerColor)
                        Card(
                            colors = CardDefaults.cardColors(containerColor = NightSurfaceVariant.copy(alpha = 0.7f)),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .background(color.hexColor)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = buildString {
                                                append(racer.displayName)
                                                if (racer.userId == room.hostId) append(" (Host)")
                                                if (racer.userId == currentUserId) append(" • You")
                                            },
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = color.label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = color.hexColor,
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = if (racer.ready) Icons.Filled.CheckCircle else Icons.Filled.HourglassTop,
                                    contentDescription = if (racer.ready) "Ready" else "Waiting",
                                    tint = if (racer.ready) NeonLime else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (isHost) {
                    Button(
                        onClick = onStartRace,
                        enabled = racers.isNotEmpty() && allReady,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeonLime,
                            contentColor = NightBg,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("start_race_button"),
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (racers.size < 2) "Start Race (Solo Host)" else stringResource(R.string.start_race_button),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                } else {
                    Button(
                        onClick = onToggleReady,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (me?.ready == true) NightSurfaceVariant else CyberCyan,
                            contentColor = if (me?.ready == true) Color.White else NightBg,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("ready_toggle_button"),
                    ) {
                        Text(
                            text = if (me?.ready == true) stringResource(R.string.unready_button) else stringResource(R.string.ready_button),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }

                OutlinedButton(
                    onClick = onLeaveRoom,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("leave_room_button"),
                ) {
                    Text(stringResource(R.string.leave_room_button))
                }
            }
        }
    }
}

private data class SmoothedRemoteRunner(
    var posX: Float = 0f,
    var posY: Float = 0f,
    var animPhase: Float = 0f,
)

@Composable
private fun LiveRacePlayfield(
    isSolo: Boolean,
    currentUserId: String,
    displayName: String,
    runnerColor: RunnerColor,
    track: TrackDefinition,
    seed: Long,
    roomStatus: String,
    isHost: Boolean,
    winnerName: String?,
    remoteRacers: List<RacerState>,
    onTransitionToActive: () -> Unit,
    onPushTelemetry: (Double, Double, Double, Double, RacePose, Boolean, Long) -> Unit,
    onFinish: (Long) -> Unit,
    onReplaySolo: (() -> Unit)?,
    onLeave: () -> Unit,
) {
    val obstacles = remember(track.id, seed) { TrackGenerator.generateObstacles(track, seed) }
    var localState by remember(seed) { mutableStateOf(LocalRunnerPhysics()) }
    var pacerState by remember(seed) { mutableStateOf(LocalRunnerPhysics()) }
    var particles by remember(seed) { mutableStateOf(emptyList<TrackParticle>()) }
    var countdownNumber by remember(seed) { mutableIntStateOf(3) }
    var isRacingLocally by remember(seed) { mutableStateOf(false) }
    var elapsedMs by remember(seed) { mutableLongStateOf(0L) }
    var hasReportedFinish by remember(seed) { mutableStateOf(false) }

    val remoteInterpolation = remember(seed) { mutableStateMapOf<String, SmoothedRemoteRunner>() }

    // Handle 3-2-1 countdown synchronization
    LaunchedEffect(roomStatus, seed) {
        if (roomStatus == "countdown" && !isRacingLocally) {
            for (n in 3 downTo 1) {
                countdownNumber = n
                delay(850L)
            }
            countdownNumber = 0
            isRacingLocally = true
            if (isHost && !isSolo) {
                onTransitionToActive()
            }
        } else if (roomStatus == "racing" || roomStatus == "finished") {
            countdownNumber = 0
            isRacingLocally = true
        }
    }

    // Main 60Hz Fixed-Frame Physics & Particle Loop
    LaunchedEffect(isRacingLocally, seed) {
        if (!isRacingLocally) return@LaunchedEffect
        var lastFrameNanos = 0L
        var raceStartMs = System.currentTimeMillis()
        var lastSyncMs = 0L

        while (true) {
            withFrameNanos { frameNanos ->
                if (lastFrameNanos == 0L) {
                    lastFrameNanos = frameNanos
                    raceStartMs = System.currentTimeMillis()
                    return@withFrameNanos
                }
                val dt = ((frameNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastFrameNanos = frameNanos
                val nowMs = System.currentTimeMillis()
                elapsedMs = nowMs - raceStartMs

                val prevPose = localState.pose
                localState = RacePhysicsEngine.step(localState, track, obstacles, dt, elapsedMs)

                if (isSolo) {
                    pacerState = RacePhysicsEngine.stepSoloPacer(pacerState, track, obstacles, dt, elapsedMs)
                }

                // Spawn dust / spark particles
                val mutableParticles = particles.mapNotNull { p ->
                    val newLife = p.life - dt
                    if (newLife <= 0f) null
                    else p.copy(
                        x = p.x + p.vx * dt,
                        y = p.y + p.vy * dt,
                        life = newLife,
                    )
                }.toMutableList()

                if (!localState.finished && (localState.boostTimer > 0f || localState.pose == RacePose.SLIDE || localState.pose != prevPose)) {
                    if (mutableParticles.size < 45) {
                        mutableParticles.add(
                            TrackParticle(
                                x = localState.posX - 10f,
                                y = localState.posY + 6f + Random.nextFloat() * 14f,
                                vx = -60f - Random.nextFloat() * 80f,
                                vy = 20f + Random.nextFloat() * 60f,
                                life = 0.35f,
                                maxLife = 0.35f,
                                color = if (localState.boostTimer > 0f) RunnerColor.LIME else runnerColor,
                                size = if (localState.boostTimer > 0f) 7f else 4.5f,
                            )
                        )
                    }
                }
                particles = mutableParticles

                // Smoothly interpolate remote opponents
                remoteRacers.forEach { remote ->
                    val smoothed = remoteInterpolation.getOrPut(remote.userId) {
                        SmoothedRemoteRunner(remote.posX.toFloat(), remote.posY.toFloat(), 0f)
                    }
                    val targetX = remote.posX.toFloat()
                    val targetY = remote.posY.toFloat()
                    smoothed.posX += (targetX - smoothed.posX) * (dt * 12f).coerceAtMost(1f)
                    smoothed.posY += (targetY - smoothed.posY) * (dt * 14f).coerceAtMost(1f)
                    smoothed.animPhase += dt * 12f
                }

                // Finish event
                if (localState.finished && !hasReportedFinish) {
                    hasReportedFinish = true
                    onFinish(localState.finishTimeMs)
                }

                // Throttled Firestore telemetry push (~140ms)
                if (!isSolo && !localState.finished && nowMs - lastSyncMs >= 140L) {
                    lastSyncMs = nowMs
                    val progress = (localState.posX / track.lengthMeters).coerceIn(0f, 1f).toDouble()
                    onPushTelemetry(
                        progress,
                        localState.posX.toDouble(),
                        localState.posY.toDouble(),
                        localState.velX.toDouble(),
                        localState.pose,
                        false,
                        0L,
                    )
                }
            }
        }
    }

    // Build visual runners list for Canvas
    val visualRunners = buildList {
        add(
            VisualRunner(
                userId = currentUserId,
                displayName = displayName,
                color = runnerColor,
                posX = localState.posX,
                posY = localState.posY,
                velX = localState.velX,
                pose = localState.pose,
                animPhase = localState.animPhase,
                isLocal = true,
                finished = localState.finished,
                finishTimeMs = localState.finishTimeMs,
                combo = localState.combo,
                boostActive = localState.boostTimer > 0f,
            )
        )
        if (isSolo) {
            add(
                VisualRunner(
                    userId = "pacer_bot",
                    displayName = "Pacer Bot",
                    color = RunnerColor.CYAN,
                    posX = pacerState.posX,
                    posY = pacerState.posY,
                    velX = pacerState.velX,
                    pose = pacerState.pose,
                    animPhase = pacerState.animPhase,
                    isLocal = false,
                    finished = pacerState.finished,
                    finishTimeMs = pacerState.finishTimeMs,
                    boostActive = pacerState.boostTimer > 0f,
                )
            )
        } else {
            remoteRacers.forEach { remote ->
                val smoothed = remoteInterpolation[remote.userId]
                add(
                    VisualRunner(
                        userId = remote.userId,
                        displayName = remote.displayName,
                        color = RunnerColor.fromRaw(remote.runnerColor),
                        posX = smoothed?.posX ?: remote.posX.toFloat(),
                        posY = smoothed?.posY ?: remote.posY.toFloat(),
                        velX = remote.velX.toFloat(),
                        pose = RacePose.fromRaw(remote.pose),
                        animPhase = smoothed?.animPhase ?: 0f,
                        isLocal = false,
                        finished = remote.finished,
                        finishTimeMs = remote.finishTimeMs,
                        boostActive = remote.velX > track.baseSpeed * 1.25,
                    )
                )
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NightBg),
    ) {
        // 60FPS 2D Stickman Race Track Canvas
        StickmanRaceCanvas(
            track = track,
            obstacles = obstacles,
            runners = visualRunners,
            particles = particles,
            cameraX = localState.posX,
            modifier = Modifier.fillMaxSize(),
        )

        // Top Race HUD + Live Minimap
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    color = Color(0xCC0B1020),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        IconButton(
                            onClick = onLeave,
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("race_exit_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Exit race",
                                tint = Color.White,
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Column {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.labelLarge,
                                color = track.accentColor,
                            )
                            Text(
                                text = formatMillis(if (localState.finished) localState.finishTimeMs else elapsedMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                            )
                        }
                    }
                }

                // Combo & Speed Badge
                Surface(
                    color = Color(0xCC0B1020),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (localState.combo > 0) {
                            Text(
                                text = "${localState.combo}x COMBO",
                                style = MaterialTheme.typography.labelSmall,
                                color = NeonLime,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Text(
                            text = "${(localState.velX / 10f).toInt()} km/h",
                            style = MaterialTheme.typography.labelSmall,
                            color = CyberCyan,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Live Track Minimap Progress Bar
            Surface(
                color = Color(0xBA0B1020),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    val myProg = (localState.posX / track.lengthMeters).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { myProg },
                        color = runnerColor.hexColor,
                        trackColor = Color(0xFF243156),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(4.dp)),
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        visualRunners.forEach { runner ->
                            val pct = ((runner.posX / track.lengthMeters) * 100f).toInt().coerceIn(0, 100)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(runner.color.hexColor)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "${runner.displayName.take(8)} $pct%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (runner.isLocal) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Countdown Overlay (3 - 2 - 1)
        if (!isRacingLocally) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x880B1020)),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (countdownNumber > 0) "$countdownNumber" else "GO!",
                        style = MaterialTheme.typography.displayLarge.copy(fontSize = 84.sp),
                        color = NeonLime,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Tap JUMP to leap & double-jump • SLIDE under lasers",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                    )
                }
            }
        }

        // Bottom Responsive Race Controls (SLIDE left, JUMP right)
        if (isRacingLocally && !localState.finished) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Button(
                    onClick = { localState = RacePhysicsEngine.triggerSlide(localState) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xDD1C2645),
                        contentColor = CyberCyan,
                    ),
                    border = BorderStroke(2.dp, CyberCyan),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .width(136.dp)
                        .height(68.dp)
                        .testTag("slide_control_button"),
                ) {
                    Icon(Icons.Filled.ArrowDownward, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.slide_control),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }

                Button(
                    onClick = { localState = RacePhysicsEngine.triggerJump(localState) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NeonLime,
                        contentColor = NightBg,
                    ),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .width(152.dp)
                        .height(68.dp)
                        .testTag("jump_control_button"),
                ) {
                    Icon(Icons.Filled.ArrowUpward, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.jump_control),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        // Finish Podium Overlay
        if (localState.finished) {
            val sortedStandings = visualRunners.sortedWith(
                compareByDescending<VisualRunner> { it.finished }
                    .thenBy { if (it.finished) it.finishTimeMs else Long.MAX_VALUE }
                    .thenByDescending { it.posX }
            )
            val myPlacement = sortedStandings.indexOfFirst { it.isLocal } + 1

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xAA0B1020))
                    .padding(22.dp),
                contentAlignment = Alignment.Center,
            ) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = NightSurface),
                    border = BorderStroke(1.5.dp, TrophyGold.copy(alpha = 0.7f)),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.widthIn(max = 460.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.EmojiEvents,
                            contentDescription = null,
                            tint = TrophyGold,
                            modifier = Modifier.size(44.dp),
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = when (myPlacement) {
                                1 -> "1st Place Victory!"
                                2 -> "2nd Place Finish!"
                                3 -> "3rd Place Finish!"
                                else -> "${myPlacement}th Place Finish"
                            },
                            style = MaterialTheme.typography.headlineMedium,
                            color = TrophyGold,
                        )
                        Text(
                            text = "Your Time: ${formatMillis(localState.finishTimeMs)}",
                            style = MaterialTheme.typography.titleMedium,
                            color = NeonLime,
                        )
                        if (!isSolo && !winnerName.isNullOrBlank()) {
                            Text(
                                text = "Race Winner: $winnerName",
                                style = MaterialTheme.typography.bodyMedium,
                                color = CyberCyan,
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        sortedStandings.forEachIndexed { idx, runner ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 5.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "#${idx + 1}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (idx == 0) TrophyGold else Color.White,
                                        modifier = Modifier.width(34.dp),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(runner.color.hexColor)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (runner.isLocal) "${runner.displayName} (You)" else runner.displayName,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = Color.White,
                                    )
                                }
                                Text(
                                    text = if (runner.finished) formatMillis(runner.finishTimeMs)
                                    else "${((runner.posX / track.lengthMeters) * 100f).toInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (runner.finished) NeonLime else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (onReplaySolo != null) {
                                OutlinedButton(
                                    onClick = onReplaySolo,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("replay_solo_button"),
                                ) {
                                    Icon(Icons.Filled.Replay, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Again")
                                }
                            }
                            Button(
                                onClick = onLeave,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = NeonLime,
                                    contentColor = NightBg,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("finish_return_lobby_button"),
                            ) {
                                Text("Back to Lobby")
                            }
                        }
                    }
                }
            }
        }
    }
}
