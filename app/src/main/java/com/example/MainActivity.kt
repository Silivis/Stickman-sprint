package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.StickSprintRepository
import com.example.data.UiState
import com.example.ui.ActiveSession
import com.example.ui.StickSprintViewModel
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.HomeLobbyScreen
import com.example.ui.screens.MultiplayerRaceRoomScreen
import com.example.ui.screens.SoloPracticeRaceScreen
import com.example.ui.theme.StickSprintTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            StickSprintTheme {
                StickSprintApp()
            }
        }
    }
}

@Composable
fun StickSprintApp() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        val uid = user.uid
        val initialName = user.displayName?.takeIf { it.isNotBlank() } ?: "Sprinter"
        key(uid) {
            AuthenticatedStickSprintShell(
                currentUserId = uid,
                initialDisplayName = initialName,
            )
        }
    }
}

@Composable
private fun AuthenticatedStickSprintShell(
    currentUserId: String,
    initialDisplayName: String,
) {
    val viewModel: StickSprintViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                StickSprintViewModel(
                    repository = StickSprintRepository(db),
                    currentUserId = currentUserId,
                    initialDisplayName = initialDisplayName,
                )
            }
        },
    )

    val session by viewModel.session.collectAsStateWithLifecycle()
    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val leaderboardState by viewModel.leaderboardState.collectAsStateWithLifecycle()
    val publicRoomsState by viewModel.publicRoomsState.collectAsStateWithLifecycle()
    val activeRoomState by viewModel.activeRoomState.collectAsStateWithLifecycle()
    val activeRacers by viewModel.activeRacersState.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()

    val profile = (profileState as? UiState.Success)?.data

    when (val currentSession = session) {
        is ActiveSession.Lobby -> {
            HomeLobbyScreen(
                currentUserId = currentUserId,
                profileState = profileState,
                leaderboardState = leaderboardState,
                publicRoomsState = publicRoomsState,
                isBusy = isBusy,
                actionMessage = actionMessage,
                onClearMessage = viewModel::clearMessage,
                onCreateRoom = viewModel::createMultiplayerRoom,
                onJoinRoom = viewModel::joinMultiplayerRoom,
                onLaunchSolo = viewModel::launchSoloPractice,
                onSaveProfile = viewModel::saveProfileCustomization,
            )
        }

        is ActiveSession.MultiplayerRoom -> {
            MultiplayerRaceRoomScreen(
                currentUserId = currentUserId,
                profile = profile,
                roomState = activeRoomState,
                racers = activeRacers,
                onToggleReady = viewModel::toggleReady,
                onStartCountdown = viewModel::startCountdown,
                onMarkRaceActive = viewModel::markRaceActive,
                onPushTelemetry = viewModel::pushTelemetry,
                onFinishRace = viewModel::finishMultiplayerRace,
                onLeaveRoom = viewModel::leaveActiveSession,
            )
        }

        is ActiveSession.SoloPractice -> {
            SoloPracticeRaceScreen(
                currentUserId = currentUserId,
                profile = profile,
                track = currentSession.track,
                seed = currentSession.seed,
                onFinishSolo = viewModel::finishSoloPractice,
                onRestartSolo = viewModel::launchSoloPractice,
                onLeave = viewModel::leaveActiveSession,
            )
        }
    }
}
