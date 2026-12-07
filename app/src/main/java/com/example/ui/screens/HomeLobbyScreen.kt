package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.SportsScore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.auth.signOut
import com.example.data.LeaderboardEntry
import com.example.data.RacePose
import com.example.data.RaceRoom
import com.example.data.RunnerColor
import com.example.data.TrackDefinition
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.game.StickmanRaceCanvas
import com.example.game.TrackGenerator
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

private enum class HomeTab {
    RACE,
    STANDINGS,
    RUNNER,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeLobbyScreen(
    currentUserId: String,
    profileState: UiState<UserProfile>,
    leaderboardState: UiState<List<LeaderboardEntry>>,
    publicRoomsState: UiState<List<RaceRoom>>,
    isBusy: Boolean,
    actionMessage: String?,
    onClearMessage: () -> Unit,
    onCreateRoom: (TrackDefinition, Int, Boolean) -> Unit,
    onJoinRoom: (String) -> Unit,
    onLaunchSolo: (TrackDefinition) -> Unit,
    onSaveProfile: (String, RunnerColor) -> Unit,
) {
    var selectedTab by rememberSaveable { mutableStateOf(HomeTab.RACE) }
    var showCreateSheet by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    LaunchedEffect(actionMessage) {
        if (actionMessage != null) {
            snackbarHostState.showSnackbar(actionMessage)
            onClearMessage()
        }
    }

    val profile = (profileState as? UiState.Success)?.data

    Scaffold(
        containerColor = NightBg,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            NavigationBar(
                containerColor = NightSurface,
                tonalElevation = 0.dp,
                modifier = Modifier.navigationBarsPadding(),
            ) {
                NavigationBarItem(
                    selected = selectedTab == HomeTab.RACE,
                    onClick = { selectedTab = HomeTab.RACE },
                    icon = {
                        Icon(
                            imageVector = if (selectedTab == HomeTab.RACE) Icons.AutoMirrored.Filled.DirectionsRun else Icons.Outlined.SportsScore,
                            contentDescription = stringResource(R.string.tab_race),
                        )
                    },
                    label = { Text(stringResource(R.string.tab_race)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = NightBg,
                        selectedTextColor = NeonLime,
                        indicatorColor = NeonLime,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                    modifier = Modifier.testTag("nav_race_tab"),
                )
                NavigationBarItem(
                    selected = selectedTab == HomeTab.STANDINGS,
                    onClick = { selectedTab = HomeTab.STANDINGS },
                    icon = {
                        Icon(
                            imageVector = if (selectedTab == HomeTab.STANDINGS) Icons.Filled.EmojiEvents else Icons.Outlined.EmojiEvents,
                            contentDescription = stringResource(R.string.tab_leaderboard),
                        )
                    },
                    label = { Text(stringResource(R.string.tab_leaderboard)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = NightBg,
                        selectedTextColor = NeonLime,
                        indicatorColor = NeonLime,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                    modifier = Modifier.testTag("nav_standings_tab"),
                )
                NavigationBarItem(
                    selected = selectedTab == HomeTab.RUNNER,
                    onClick = { selectedTab = HomeTab.RUNNER },
                    icon = {
                        Icon(
                            imageVector = if (selectedTab == HomeTab.RUNNER) Icons.Filled.Person else Icons.Outlined.Person,
                            contentDescription = stringResource(R.string.tab_garage),
                        )
                    },
                    label = { Text(stringResource(R.string.tab_garage)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = NightBg,
                        selectedTextColor = NeonLime,
                        indicatorColor = NeonLime,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                    modifier = Modifier.testTag("nav_runner_tab"),
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize()
            ) {
                // Top Header Bar
                TopProfileBar(
                    profile = profile,
                    onSignOut = { signOut(credentialManager, scope) },
                )

                when (selectedTab) {
                    HomeTab.RACE -> RaceHubContent(
                        publicRoomsState = publicRoomsState,
                        isBusy = isBusy,
                        onOpenCreateSheet = { showCreateSheet = true },
                        onJoinRoom = onJoinRoom,
                        onLaunchSolo = onLaunchSolo,
                    )

                    HomeTab.STANDINGS -> StandingsContent(
                        currentUserId = currentUserId,
                        leaderboardState = leaderboardState,
                    )

                    HomeTab.RUNNER -> RunnerGarageContent(
                        profile = profile,
                        isBusy = isBusy,
                        onSaveProfile = onSaveProfile,
                    )
                }
            }
        }
    }

    if (showCreateSheet) {
        CreateRoomBottomSheet(
            isBusy = isBusy,
            onDismiss = { showCreateSheet = false },
            onCreate = { track, maxPlayers, isPublic ->
                showCreateSheet = false
                onCreateRoom(track, maxPlayers, isPublic)
            },
        )
    }
}

@Composable
private fun TopProfileBar(
    profile: UserProfile?,
    onSignOut: () -> Unit,
) {
    val runnerColor = RunnerColor.fromRaw(profile?.runnerColor)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(runnerColor.hexColor.copy(alpha = 0.2f))
                    .border(2.dp, runnerColor.hexColor, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.DirectionsRun,
                    contentDescription = null,
                    tint = runnerColor.hexColor,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = if (profile != null) "${profile.displayName} • ${profile.wins}W" else "Loading runner...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = runnerColor.hexColor,
                )
            }
        }

        IconButton(
            onClick = onSignOut,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("sign_out_button"),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Logout,
                contentDescription = stringResource(R.string.sign_out_button),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RaceHubContent(
    publicRoomsState: UiState<List<RaceRoom>>,
    isBusy: Boolean,
    onOpenCreateSheet: () -> Unit,
    onJoinRoom: (String) -> Unit,
    onLaunchSolo: (TrackDefinition) -> Unit,
) {
    var codeInput by rememberSaveable { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Primary Multiplayer CTA Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = NightSurface),
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, NeonLime.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(NeonLime.copy(alpha = 0.14f), CyberCyan.copy(alpha = 0.08f))
                            )
                        )
                        .padding(18.dp)
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "CROSS-DEVICE MULTIPLAYER",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NeonLime,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Sprint Against Live Rivals",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            Icon(
                                imageVector = Icons.Filled.Groups,
                                contentDescription = null,
                                tint = NeonLime,
                                modifier = Modifier.size(34.dp),
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Button(
                            onClick = onOpenCreateSheet,
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("create_room_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NeonLime,
                                contentColor = NightBg,
                            ),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.create_room),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }
        }

        // Join by 6-Character Room Code Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = NightSurface),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.join_by_code),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedTextField(
                            value = codeInput,
                            onValueChange = { raw ->
                                codeInput = raw.uppercase().filter { it.isLetterOrDigit() }.take(8)
                            },
                            placeholder = { Text(stringResource(R.string.room_code_hint)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Characters,
                                imeAction = ImeAction.Go,
                            ),
                            keyboardActions = KeyboardActions(
                                onGo = { if (codeInput.length >= 4 && !isBusy) onJoinRoom(codeInput) }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("room_code_input"),
                        )
                        FilledTonalButton(
                            onClick = { onJoinRoom(codeInput) },
                            enabled = codeInput.length >= 4 && !isBusy,
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("join_code_button"),
                        ) {
                            Text(stringResource(R.string.join_button))
                        }
                    }
                }
            }
        }

        // Open Public Lobbies Section
        item {
            Text(
                text = stringResource(R.string.open_lobbies),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 4.dp),
            )
        }

        when (publicRoomsState) {
            is UiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = NeonLime)
                    }
                }
            }

            is UiState.Error -> {
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = publicRoomsState.message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }
            }

            is UiState.Success -> {
                val rooms = publicRoomsState.data
                if (rooms.isEmpty()) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = NightSurface),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Public,
                                    contentDescription = null,
                                    tint = CyberCyan,
                                    modifier = Modifier.size(34.dp),
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = stringResource(R.string.no_open_lobbies),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                } else {
                    items(rooms, key = { it.roomCode }) { room ->
                        PublicRoomCard(
                            room = room,
                            enabled = !isBusy && room.status == "waiting" && room.memberUids.size < room.maxPlayers,
                            onJoin = { onJoinRoom(room.roomCode) },
                        )
                    }
                }
            }
        }

        // Solo Practice Tracks Section
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.solo_practice),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = "Warm up against a live Track Pacer stickman before entering multiplayer.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        items(TrackDefinition.entries, key = { it.id }) { track ->
            SoloTrackCard(
                track = track,
                onPlay = { onLaunchSolo(track) },
            )
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun PublicRoomCard(
    room: RaceRoom,
    enabled: Boolean,
    onJoin: () -> Unit,
) {
    val track = TrackDefinition.fromId(room.trackId)
    Card(
        colors = CardDefaults.cardColors(containerColor = NightSurface),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, track.accentColor.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("public_room_card_${room.roomCode}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = track.accentColor.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text(
                            text = room.roomCode,
                            style = MaterialTheme.typography.labelSmall,
                            color = track.accentColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Host: ${room.hostName} • ${room.memberUids.size}/${room.maxPlayers} Runners",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Button(
                onClick = onJoin,
                enabled = enabled,
                colors = ButtonDefaults.buttonColors(
                    containerColor = track.accentColor,
                    contentColor = NightBg,
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("join_public_room_${room.roomCode}"),
            ) {
                Text(if (room.status == "waiting") "Join" else "Racing")
            }
        }
    }
}

@Composable
private fun SoloTrackCard(
    track: TrackDefinition,
    onPlay: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = NightSurfaceVariant.copy(alpha = 0.72f)),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay)
            .testTag("solo_track_${track.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(track.accentColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Speed,
                        contentDescription = null,
                        tint = track.accentColor,
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "${track.lengthMeters.toInt()}m • ${track.subtitle}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            OutlinedButton(
                onClick = onPlay,
                border = BorderStroke(1.dp, track.accentColor),
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = track.accentColor,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Run", color = track.accentColor)
            }
        }
    }
}

@Composable
private fun StandingsContent(
    currentUserId: String,
    leaderboardState: UiState<List<LeaderboardEntry>>,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp),
    ) {
        Text(
            text = "Global Standings",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = "Ranked by multiplayer race victories and fastest finish times",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(14.dp))

        when (leaderboardState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = NeonLime)
                }
            }

            is UiState.Error -> {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = leaderboardState.message,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }

            is UiState.Success -> {
                val entries = leaderboardState.data
                if (entries.isEmpty()) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = NightSurface),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.EmojiEvents,
                                contentDescription = null,
                                tint = TrophyGold,
                                modifier = Modifier.size(40.dp),
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "No finishes recorded yet. Win a race to claim #1!",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 16.dp),
                    ) {
                        itemsIndexed(entries, key = { _, item -> item.userId }) { index, entry ->
                            val isMe = entry.userId == currentUserId
                            val color = RunnerColor.fromRaw(entry.runnerColor)
                            val rankColor = when (index) {
                                0 -> TrophyGold
                                1 -> CyberCyan
                                2 -> SolarCoral
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isMe) NightSurfaceVariant else NightSurface
                                ),
                                border = if (isMe) BorderStroke(1.5.dp, NeonLime) else null,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "#${index + 1}",
                                            style = MaterialTheme.typography.titleLarge,
                                            color = rankColor,
                                            modifier = Modifier.width(40.dp),
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clip(CircleShape)
                                                .background(color.hexColor)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                            Text(
                                                text = if (isMe) "${entry.displayName} (You)" else entry.displayName,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            Text(
                                                text = "${entry.racesPlayed} races • Best: ${formatMillis(entry.bestTimeMs)}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    Surface(
                                        color = rankColor.copy(alpha = 0.16f),
                                        shape = RoundedCornerShape(10.dp),
                                    ) {
                                        Text(
                                            text = "${entry.wins} WINS",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = rankColor,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RunnerGarageContent(
    profile: UserProfile?,
    isBusy: Boolean,
    onSaveProfile: (String, RunnerColor) -> Unit,
) {
    var nameInput by remember(profile?.displayName) {
        mutableStateOf(profile?.displayName ?: "Sprinter")
    }
    var selectedColor by remember(profile?.runnerColor) {
        mutableStateOf(RunnerColor.fromRaw(profile?.runnerColor))
    }

    // Animated live stickman preview
    var previewPhase by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(16L)
            previewPhase++
        }
    }
    val previewObstacles = remember { TrackGenerator.generateObstacles(TrackDefinition.STADIUM, 101L) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = "Runner Garage",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )

        // Live 2D Animated Stickman Preview Box
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(175.dp)
                .clip(RoundedCornerShape(20.dp))
                .border(1.dp, selectedColor.hexColor.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
        ) {
            val animX = (previewPhase * 3.5f) % 1400f
            StickmanRaceCanvas(
                track = TrackDefinition.STADIUM,
                obstacles = previewObstacles,
                runners = listOf(
                    VisualRunner(
                        userId = "preview",
                        displayName = nameInput.ifBlank { "Sprinter" },
                        color = selectedColor,
                        posX = animX,
                        posY = 0f,
                        velX = 350f,
                        pose = RacePose.RUN,
                        animPhase = previewPhase * 0.22f,
                        isLocal = true,
                        finished = false,
                        finishTimeMs = 0L,
                        boostActive = true,
                    )
                ),
                particles = emptyList(),
                cameraX = animX,
            )
        }

        // Career Stats Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            StatMiniCard(
                label = "WINS",
                value = "${profile?.wins ?: 0}",
                accent = TrophyGold,
                modifier = Modifier.weight(1f),
            )
            StatMiniCard(
                label = "RACES",
                value = "${profile?.racesPlayed ?: 0}",
                accent = CyberCyan,
                modifier = Modifier.weight(1f),
            )
            StatMiniCard(
                label = "BEST",
                value = formatMillis(profile?.bestTimeMs ?: 0L),
                accent = NeonLime,
                modifier = Modifier.weight(1f),
            )
        }

        OutlinedTextField(
            value = nameInput,
            onValueChange = { nameInput = it.take(30) },
            label = { Text("Runner Name") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("runner_name_input"),
        )

        Text(
            text = "Neon Stickman Suit",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            RunnerColor.entries.forEach { colorOption ->
                val isSelected = selectedColor == colorOption
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(colorOption.hexColor)
                        .border(
                            width = if (isSelected) 3.dp else 1.dp,
                            color = if (isSelected) Color.White else Color.Transparent,
                            shape = CircleShape,
                        )
                        .clickable { selectedColor = colorOption }
                        .testTag("color_option_${colorOption.name}"),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = colorOption.label,
                            tint = NightBg,
                        )
                    }
                }
            }
        }

        Button(
            onClick = { onSaveProfile(nameInput, selectedColor) },
            enabled = !isBusy && nameInput.trim().length >= 2,
            colors = ButtonDefaults.buttonColors(
                containerColor = NeonLime,
                contentColor = NightBg,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("save_profile_button"),
        ) {
            Text(
                text = stringResource(R.string.save_profile_button),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun StatMiniCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = NightSurface),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = accent,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateRoomBottomSheet(
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onCreate: (TrackDefinition, Int, Boolean) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTrack by remember { mutableStateOf(TrackDefinition.STADIUM) }
    var maxPlayers by remember { mutableIntStateOf(4) }
    var isPublic by remember { mutableStateOf(true) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NightSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "Create Multiplayer Race",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Text(
                text = "Select Track",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TrackDefinition.entries.forEach { track ->
                    FilterChip(
                        selected = selectedTrack == track,
                        onClick = { selectedTrack = track },
                        label = { Text(track.title.split(" ").first()) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = track.accentColor,
                            selectedLabelColor = NightBg,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("select_track_${track.id}"),
                    )
                }
            }

            Text(
                text = "Max Racers",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                listOf(2, 3, 4).forEach { count ->
                    FilterChip(
                        selected = maxPlayers == count,
                        onClick = { maxPlayers = count },
                        label = { Text("$count Players") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CyberCyan,
                            selectedLabelColor = NightBg,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize(),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (isPublic) Icons.Filled.Public else Icons.Filled.Lock,
                        contentDescription = null,
                        tint = if (isPublic) NeonLime else SolarCoral,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (isPublic) "Public Open Lobby" else "Private Code-Only Room",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (isPublic) "Anyone can join from Live Lobbies" else "Only friends with the 6-char code can join",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Switch(
                    checked = isPublic,
                    onCheckedChange = { isPublic = it },
                )
            }

            Button(
                onClick = { onCreate(selectedTrack, maxPlayers, isPublic) },
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = NeonLime,
                    contentColor = NightBg,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("confirm_create_room_button"),
            ) {
                Text(
                    text = "Launch Lobby",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}
