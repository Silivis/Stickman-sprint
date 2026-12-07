package com.example.data

import androidx.annotation.Keep
import androidx.compose.ui.graphics.Color
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.NeonLime
import com.example.ui.theme.PlasmaViolet
import com.example.ui.theme.SolarCoral
import com.example.ui.theme.TrophyGold
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class RunnerColor(val label: String, val hexColor: Color) {
    LIME("Electric Lime", NeonLime),
    CYAN("Cyber Cyan", CyberCyan),
    CORAL("Solar Coral", SolarCoral),
    VIOLET("Plasma Violet", PlasmaViolet),
    GOLD("Trophy Gold", TrophyGold);

    companion object {
        fun fromRaw(raw: String?): RunnerColor {
            return entries.firstOrNull { it.name == raw } ?: LIME
        }
    }
}

enum class RacePose {
    IDLE,
    RUN,
    JUMP,
    DOUBLE_JUMP,
    SLIDE,
    STUMBLE,
    FINISH;

    companion object {
        fun fromRaw(raw: String?): RacePose {
            return entries.firstOrNull { it.name == raw } ?: RUN
        }
    }
}

enum class TrackDefinition(
    val id: String,
    val title: String,
    val subtitle: String,
    val lengthMeters: Float,
    val baseSpeed: Float,
    val obstacleDensity: Float,
    val accentColor: Color,
) {
    STADIUM(
        id = "stadium",
        title = "Stadium Dash",
        subtitle = "Clean hurdles & rhythm speed pads",
        lengthMeters = 1800f,
        baseSpeed = 350f,
        obstacleDensity = 1.0f,
        accentColor = NeonLime,
    ),
    ROOFTOP(
        id = "rooftop",
        title = "Rooftop Rush",
        subtitle = "Skyline gaps & springboard vaults",
        lengthMeters = 2400f,
        baseSpeed = 385f,
        obstacleDensity = 1.15f,
        accentColor = CyberCyan,
    ),
    GAUNTLET(
        id = "gauntlet",
        title = "Neon Gauntlet",
        subtitle = "Low laser beams & turbo boost chains",
        lengthMeters = 3000f,
        baseSpeed = 420f,
        obstacleDensity = 1.3f,
        accentColor = SolarCoral,
    );

    companion object {
        fun fromId(id: String?): TrackDefinition {
            return entries.firstOrNull { it.id == id } ?: STADIUM
        }
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Sprinter",
    val runnerColor: String = RunnerColor.LIME.name,
    val racesPlayed: Long = 0L,
    val wins: Long = 0L,
    val bestTimeMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class LeaderboardEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Sprinter",
    val runnerColor: String = RunnerColor.LIME.name,
    val wins: Long = 0L,
    val racesPlayed: Long = 0L,
    val bestTimeMs: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class RaceRoom(
    @DocumentId val id: String = "",
    val roomCode: String = "",
    val hostId: String = "",
    val hostName: String = "",
    val trackId: String = TrackDefinition.STADIUM.id,
    val trackSeed: Long = 42199L,
    val visibility: String = "public",
    val status: String = "waiting",
    val maxPlayers: Long = 4L,
    val memberUids: List<String> = emptyList(),
    val winnerId: String? = null,
    val winnerName: String? = null,
    val countdownStartedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class RacerState(
    @DocumentId val id: String = "",
    val userId: String = "",
    val raceId: String = "",
    val displayName: String = "Sprinter",
    val runnerColor: String = RunnerColor.LIME.name,
    val ready: Boolean = false,
    val progress: Double = 0.0,
    val posX: Double = 0.0,
    val posY: Double = 0.0,
    val velX: Double = 0.0,
    val pose: String = RacePose.IDLE.name,
    val finished: Boolean = false,
    val finishTimeMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)
