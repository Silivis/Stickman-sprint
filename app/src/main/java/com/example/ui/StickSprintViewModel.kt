package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.LeaderboardEntry
import com.example.data.RacePose
import com.example.data.RaceRoom
import com.example.data.RacerState
import com.example.data.RunnerColor
import com.example.data.StickSprintRepository
import com.example.data.TrackDefinition
import com.example.data.UiState
import com.example.data.UserProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ActiveSession {
    data object Lobby : ActiveSession
    data class MultiplayerRoom(val raceId: String) : ActiveSession
    data class SoloPractice(val track: TrackDefinition, val seed: Long) : ActiveSession
}

@OptIn(ExperimentalCoroutinesApi::class)
class StickSprintViewModel(
    private val repository: StickSprintRepository,
    val currentUserId: String,
    initialDisplayName: String,
) : ViewModel() {

    private val _session = MutableStateFlow<ActiveSession>(ActiveSession.Lobby)
    val session: StateFlow<ActiveSession> = _session.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    val profileState: StateFlow<UiState<UserProfile>> = repository.observeProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile>> { profile ->
            if (profile != null) UiState.Success(profile)
            else UiState.Loading
        }
        .catch { error ->
            val fsError = unwrapFirestoreError(error)
            if (fsError == null && error is CancellationException) throw error
            val root = fsError ?: error
            Log.w(TAG, "Profile observation failed", root)
            emit(UiState.Error(root.message ?: "Failed to load profile"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading,
        )

    val leaderboardState: StateFlow<UiState<List<LeaderboardEntry>>> = repository.observeLeaderboard()
        .map<List<LeaderboardEntry>, UiState<List<LeaderboardEntry>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = unwrapFirestoreError(error)
            if (fsError == null && error is CancellationException) throw error
            val root = fsError ?: error
            Log.w(TAG, "Leaderboard observation failed", root)
            emit(UiState.Error(root.message ?: "Failed to load leaderboard"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading,
        )

    val publicRoomsState: StateFlow<UiState<List<RaceRoom>>> = repository.observePublicWaitingRaces()
        .map<List<RaceRoom>, UiState<List<RaceRoom>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = unwrapFirestoreError(error)
            if (fsError == null && error is CancellationException) throw error
            val root = fsError ?: error
            Log.w(TAG, "Public rooms observation failed", root)
            emit(UiState.Error(root.message ?: "Failed to load open rooms"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading,
        )

    val activeRoomState: StateFlow<UiState<RaceRoom?>> = _session
        .map { (it as? ActiveSession.MultiplayerRoom)?.raceId }
        .distinctUntilChanged()
        .flatMapLatest { raceId ->
            if (raceId == null) {
                flowOf(UiState.Success(null))
            } else {
                repository.observeRaceRoom(raceId)
                    .map<RaceRoom?, UiState<RaceRoom?>> { UiState.Success(it) }
                    .catch { error ->
                        val fsError = unwrapFirestoreError(error)
                        if (fsError == null && error is CancellationException) throw error
                        val root = fsError ?: error
                        Log.w(TAG, "Race room observation failed", root)
                        emit(UiState.Error(root.message ?: "Lost connection to room"))
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Success(null),
        )

    val activeRacersState: StateFlow<List<RacerState>> = activeRoomState
        .map { state ->
            val room = (state as? UiState.Success)?.data
            if (room == null) null else room.roomCode to room.memberUids
        }
        .distinctUntilChanged()
        .flatMapLatest { pair ->
            if (pair == null) flowOf(emptyList())
            else repository.observeRacersForMembers(pair.first, pair.second)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList(),
        )

    init {
        viewModelScope.launch {
            val result = repository.ensureProfileExists(initialDisplayName)
            result.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Failed to initialize runner profile"
            }
        }
    }

    fun clearMessage() {
        _actionMessage.value = null
    }

    fun saveProfileCustomization(displayName: String, color: RunnerColor) {
        if (displayName.trim().length < 2) {
            _actionMessage.value = "Runner name must be at least 2 characters."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            repository.updateProfileCustomization(displayName, color)
                .onSuccess { _actionMessage.value = "Runner profile saved!" }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Failed to save profile" }
            _isBusy.value = false
        }
    }

    fun createMultiplayerRoom(track: TrackDefinition, maxPlayers: Int, isPublic: Boolean) {
        val profile = (profileState.value as? UiState.Success)?.data ?: run {
            _actionMessage.value = "Profile still loading, please wait."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            repository.createRaceRoom(profile, track, maxPlayers, isPublic)
                .onSuccess { code ->
                    _session.value = ActiveSession.MultiplayerRoom(code)
                }
                .onFailure { err ->
                    _actionMessage.value = err.localizedMessage ?: "Unable to create room"
                }
            _isBusy.value = false
        }
    }

    fun joinMultiplayerRoom(roomCode: String) {
        val profile = (profileState.value as? UiState.Success)?.data ?: run {
            _actionMessage.value = "Profile still loading, please wait."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            repository.joinRaceRoom(roomCode, profile)
                .onSuccess { code ->
                    _session.value = ActiveSession.MultiplayerRoom(code)
                }
                .onFailure { err ->
                    _actionMessage.value = err.localizedMessage ?: "Could not join room"
                }
            _isBusy.value = false
        }
    }

    fun launchSoloPractice(track: TrackDefinition) {
        val seed = System.currentTimeMillis() % 900000L + 10000L
        _session.value = ActiveSession.SoloPractice(track = track, seed = seed)
    }

    fun toggleReady(raceId: String, currentReady: Boolean) {
        viewModelScope.launch {
            repository.toggleReady(raceId, !currentReady)
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Failed to update ready state" }
        }
    }

    fun startCountdown(raceId: String) {
        viewModelScope.launch {
            repository.startRaceCountdown(raceId)
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Failed to start race" }
        }
    }

    fun markRaceActive(raceId: String) {
        viewModelScope.launch {
            repository.transitionRaceToActive(raceId)
        }
    }

    fun pushTelemetry(
        raceId: String,
        progress: Double,
        posX: Double,
        posY: Double,
        velX: Double,
        pose: RacePose,
        finished: Boolean,
        finishTimeMs: Long,
    ) {
        viewModelScope.launch {
            repository.pushRacerTelemetry(
                raceId = raceId,
                progress = progress,
                posX = posX,
                posY = posY,
                velX = velX,
                pose = pose,
                finished = finished,
                finishTimeMs = finishTimeMs,
            )
        }
    }

    fun finishMultiplayerRace(raceId: String, finishTimeMs: Long) {
        val profile = (profileState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            repository.pushRacerTelemetry(
                raceId = raceId,
                progress = 1.0,
                posX = TrackDefinition.fromId(
                    (activeRoomState.value as? UiState.Success)?.data?.trackId
                ).lengthMeters.toDouble(),
                posY = 0.0,
                velX = 0.0,
                pose = RacePose.FINISH,
                finished = true,
                finishTimeMs = finishTimeMs,
            )
            val won = repository.claimRaceVictoryIfUnset(raceId, profile.displayName)
                .getOrDefault(false)
            repository.recordRaceCompletion(
                won = won,
                finishTimeMs = finishTimeMs,
                currentProfile = profile,
            )
        }
    }

    fun finishSoloPractice(wonAgainstPacer: Boolean, finishTimeMs: Long) {
        val profile = (profileState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            // Solo mode updates bestTimeMs & racesPlayed without inflating multiplayer wins
            repository.recordRaceCompletion(
                won = false,
                finishTimeMs = finishTimeMs,
                currentProfile = profile,
            )
            if (wonAgainstPacer) {
                _actionMessage.value = "You beat the Track Pacer in ${formatMillis(finishTimeMs)}!"
            }
        }
    }

    fun leaveActiveSession() {
        val current = _session.value
        _session.value = ActiveSession.Lobby
        if (current is ActiveSession.MultiplayerRoom) {
            val room = (activeRoomState.value as? UiState.Success)?.data
            val isHost = room?.hostId == currentUserId
            val status = room?.status ?: "waiting"
            viewModelScope.launch {
                repository.leaveRaceRoom(current.raceId, isHost, status)
            }
        }
    }

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? {
        return generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
    }

    private companion object {
        const val TAG = "StickSprintVM"
    }
}

fun formatMillis(ms: Long): String {
    if (ms <= 0L) return "--.--s"
    val secs = ms / 1000L
    val hundredths = (ms % 1000L) / 10L
    return String.format("%d.%02ds", secs, hundredths)
}
