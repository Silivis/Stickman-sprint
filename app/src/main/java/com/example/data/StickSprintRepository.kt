package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.random.Random

class StickSprintRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    // --- USER PROFILE & LEADERBOARD ---

    fun observeProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        if (uid != userId) throw IllegalStateException("Cross-user profile read blocked.")
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    suspend fun ensureProfileExists(defaultName: String): Result<UserProfile> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Not authenticated"))
        val userPath = "users/$uid"
        return try {
            val userRef = db.collection("users").document(uid)
            val snap = userRef.get().await()
            if (snap.exists()) {
                val existing = snap.toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: UserProfile(userId = uid)
                return Result.success(existing)
            }
            val safeName = sanitizeDisplayName(defaultName)
            val color = RunnerColor.entries.random().name
            val userPayload = mapOf(
                "userId" to uid,
                "displayName" to safeName,
                "runnerColor" to color,
                "racesPlayed" to 0L,
                "wins" to 0L,
                "bestTimeMs" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            userRef.set(userPayload).await()

            val lbPayload = mapOf(
                "userId" to uid,
                "displayName" to safeName,
                "runnerColor" to color,
                "wins" to 0L,
                "racesPlayed" to 0L,
                "bestTimeMs" to 0L,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            db.collection("leaderboard").document(uid).set(lbPayload).await()

            Result.success(
                UserProfile(
                    id = uid,
                    userId = uid,
                    displayName = safeName,
                    runnerColor = color,
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, userPath)
            Result.failure(e)
        }
    }

    suspend fun updateProfileCustomization(displayName: String, runnerColor: RunnerColor): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Not authenticated"))
        val safeName = sanitizeDisplayName(displayName)
        val userPath = "users/$uid"
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "displayName" to safeName,
                    "runnerColor" to runnerColor.name,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            val lbRef = db.collection("leaderboard").document(uid)
            val lbSnap = lbRef.get().await()
            if (lbSnap.exists()) {
                lbRef.update(
                    mapOf(
                        "displayName" to safeName,
                        "runnerColor" to runnerColor.name,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                lbRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to safeName,
                        "runnerColor" to runnerColor.name,
                        "wins" to 0L,
                        "racesPlayed" to 0L,
                        "bestTimeMs" to 0L,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, userPath)
            Result.failure(e)
        }
    }

    suspend fun recordRaceCompletion(
        won: Boolean,
        finishTimeMs: Long,
        currentProfile: UserProfile,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Not authenticated"))
        val userPath = "users/$uid"
        return try {
            val newRacesPlayed = (currentProfile.racesPlayed + 1L).coerceAtMost(1_000_000L)
            val newWins = (currentProfile.wins + if (won) 1L else 0L).coerceAtMost(newRacesPlayed)
            val clampedTime = finishTimeMs.coerceIn(1000L, 3_600_000L)
            val newBest = if (currentProfile.bestTimeMs <= 0L) {
                clampedTime
            } else {
                minOf(currentProfile.bestTimeMs, clampedTime)
            }

            db.collection("users").document(uid).update(
                mapOf(
                    "racesPlayed" to newRacesPlayed,
                    "wins" to newWins,
                    "bestTimeMs" to newBest,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            val lbRef = db.collection("leaderboard").document(uid)
            val lbSnap = lbRef.get().await()
            if (lbSnap.exists()) {
                lbRef.update(
                    mapOf(
                        "displayName" to sanitizeDisplayName(currentProfile.displayName),
                        "runnerColor" to RunnerColor.fromRaw(currentProfile.runnerColor).name,
                        "wins" to newWins,
                        "racesPlayed" to newRacesPlayed,
                        "bestTimeMs" to newBest,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                lbRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to sanitizeDisplayName(currentProfile.displayName),
                        "runnerColor" to RunnerColor.fromRaw(currentProfile.runnerColor).name,
                        "wins" to newWins,
                        "racesPlayed" to newRacesPlayed,
                        "bestTimeMs" to newBest,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, userPath)
            Result.failure(e)
        }
    }

    fun observeLeaderboard(): Flow<List<LeaderboardEntry>> = flow {
        val uid = requireUserId()
        val path = "leaderboard"
        emitAll(
            db.collection("leaderboard")
                .whereGreaterThanOrEqualTo("wins", 0L)
                .orderBy("wins", Query.Direction.DESCENDING)
                .limit(30)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        LeaderboardEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<LeaderboardEntry> { it.wins }
                            .thenBy { if (it.bestTimeMs <= 0L) Long.MAX_VALUE else it.bestTimeMs }
                    )
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    // --- MULTIPLAYER LOBBIES & REAL-TIME RACE ROOMS ---

    fun observePublicWaitingRaces(): Flow<List<RaceRoom>> = flow {
        val uid = requireUserId()
        val path = "races"
        emitAll(
            db.collection("races")
                .whereEqualTo("visibility", "public")
                .limit(30)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(RaceRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.status == "waiting" || it.status == "countdown" }
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeRaceRoom(raceId: String): Flow<RaceRoom?> = flow {
        val uid = requireUserId()
        val path = "races/$raceId"
        emitAll(
            db.collection("races").document(raceId)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(RaceRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    fun observeRacersForMembers(raceId: String, memberUids: List<String>): Flow<List<RacerState>> {
        val distinctUids = memberUids.filter { it.isNotBlank() }.distinct()
        if (distinctUids.isEmpty()) return flowOf(emptyList())

        val uid = auth.currentUser?.uid ?: return flowOf(emptyList())
        val racerFlows = distinctUids.map { memberUid ->
            val path = "races/$raceId/racers/$memberUid"
            db.collection("races").document(raceId)
                .collection("racers").document(memberUid)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(RacerState::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, path, uid)
                    emit(null)
                }
        }
        return combine(racerFlows) { array ->
            array.filterNotNull().sortedWith(
                compareByDescending<RacerState> { it.finished }
                    .thenBy { if (it.finished) it.finishTimeMs else Long.MAX_VALUE }
                    .thenByDescending { it.progress }
            )
        }
    }

    suspend fun createRaceRoom(
        profile: UserProfile,
        track: TrackDefinition,
        maxPlayers: Int,
        isPublic: Boolean,
    ): Result<String> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Not authenticated"))
        val code = generateRoomCode()
        val racePath = "races/$code"
        return try {
            val safeName = sanitizeDisplayName(profile.displayName)
            val safeMax = maxPlayers.coerceIn(2, 4).toLong()
            val seed = Random.nextInt(10000, 999999).toLong()
            val visibility = if (isPublic) "public" else "code"

            val roomPayload = mapOf(
                "roomCode" to code,
                "hostId" to uid,
                "hostName" to safeName,
                "trackId" to track.id,
                "trackSeed" to seed,
                "visibility" to visibility,
                "status" to "waiting",
                "maxPlayers" to safeMax,
                "memberUids" to listOf(uid),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            db.collection("races").document(code).set(roomPayload).await()

            val racerPayload = mapOf(
                "userId" to uid,
                "raceId" to code,
                "displayName" to safeName,
                "runnerColor" to RunnerColor.fromRaw(profile.runnerColor).name,
                "ready" to true,
                "progress" to 0.0,
                "posX" to 0.0,
                "posY" to 0.0,
                "velX" to 0.0,
                "pose" to RacePose.IDLE.name,
                "finished" to false,
                "finishTimeMs" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            db.collection("races").document(code)
                .collection("racers").document(uid)
                .set(racerPayload).await()

            Result.success(code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, racePath)
            Result.failure(e)
        }
    }

    suspend fun joinRaceRoom(roomCodeInput: String, profile: UserProfile): Result<String> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Not authenticated"))
        val code = roomCodeInput.trim().uppercase().replace(Regex("[^A-Z0-9]"), "")
        if (code.length < 4 || code.length > 12) {
            return Result.failure(IllegalArgumentException("Enter a valid 6-character room code."))
        }
        val racePath = "races/$code"
        return try {
            val raceRef = db.collection("races").document(code)
            db.runTransaction { tx ->
                val snap = tx.get(raceRef)
                if (!snap.exists()) {
                    throw IllegalStateException("Room $code not found.")
                }
                val status = snap.getString("status") ?: ""
                val maxPlayers = snap.getLong("maxPlayers") ?: 4L
                val existingMembers = (snap.get("memberUids") as? List<*>)
                    ?.filterIsInstance<String>()
                    ?: emptyList()

                if (!existingMembers.contains(uid)) {
                    if (status != "waiting") {
                        throw IllegalStateException("Race $code has already started.")
                    }
                    if (existingMembers.size >= maxPlayers) {
                        throw IllegalStateException("Room $code is already full.")
                    }
                    tx.update(
                        raceRef,
                        mapOf(
                            "memberUids" to existingMembers + uid,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }
            }.await()

            val racerRef = raceRef.collection("racers").document(uid)
            val existingRacer = racerRef.get().await()
            val safeName = sanitizeDisplayName(profile.displayName)
            val color = RunnerColor.fromRaw(profile.runnerColor).name
            if (!existingRacer.exists()) {
                racerRef.set(
                    mapOf(
                        "userId" to uid,
                        "raceId" to code,
                        "displayName" to safeName,
                        "runnerColor" to color,
                        "ready" to true,
                        "progress" to 0.0,
                        "posX" to 0.0,
                        "posY" to 0.0,
                        "velX" to 0.0,
                        "pose" to RacePose.IDLE.name,
                        "finished" to false,
                        "finishTimeMs" to 0L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, racePath)
            Result.failure(e)
        }
    }

    suspend fun toggleReady(raceId: String, ready: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Not authenticated"))
        val path = "races/$raceId/racers/$uid"
        return try {
            db.collection("races").document(raceId)
                .collection("racers").document(uid)
                .update(
                    mapOf(
                        "ready" to ready,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun startRaceCountdown(raceId: String): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Not authenticated"))
        val path = "races/$raceId"
        return try {
            db.collection("races").document(raceId).update(
                mapOf(
                    "status" to "countdown",
                    "countdownStartedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun transitionRaceToActive(raceId: String): Result<Unit> {
        auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Not authenticated"))
        val path = "races/$raceId"
        return try {
            db.collection("races").document(raceId).update(
                mapOf(
                    "status" to "racing",
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun pushRacerTelemetry(
        raceId: String,
        progress: Double,
        posX: Double,
        posY: Double,
        velX: Double,
        pose: RacePose,
        finished: Boolean,
        finishTimeMs: Long,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Not authenticated"))
        val path = "races/$raceId/racers/$uid"
        return try {
            db.collection("races").document(raceId)
                .collection("racers").document(uid)
                .update(
                    mapOf(
                        "progress" to progress.coerceIn(0.0, 1.0),
                        "posX" to posX.coerceIn(0.0, 200000.0),
                        "posY" to posY.coerceIn(-200.0, 5000.0),
                        "velX" to velX.coerceIn(0.0, 5000.0),
                        "pose" to pose.name,
                        "finished" to finished,
                        "finishTimeMs" to finishTimeMs.coerceIn(0L, 3_600_000L),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun claimRaceVictoryIfUnset(raceId: String, winnerName: String): Result<Boolean> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Not authenticated"))
        val path = "races/$raceId"
        return try {
            val raceRef = db.collection("races").document(raceId)
            val won = db.runTransaction { tx ->
                val snap = tx.get(raceRef)
                if (!snap.exists()) return@runTransaction false
                val status = snap.getString("status") ?: ""
                val existingWinner = snap.getString("winnerId")
                if (status != "finished" && existingWinner.isNullOrBlank()) {
                    tx.update(
                        raceRef,
                        mapOf(
                            "status" to "finished",
                            "winnerId" to uid,
                            "winnerName" to sanitizeDisplayName(winnerName),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                    true
                } else {
                    existingWinner == uid
                }
            }.await()
            Result.success(won)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun leaveRaceRoom(raceId: String, isHost: Boolean, status: String): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Not authenticated"))
        val raceRef = db.collection("races").document(raceId)
        return try {
            if (status == "waiting") {
                if (isHost) {
                    raceRef.collection("racers").document(uid).delete().await()
                    raceRef.delete().await()
                } else {
                    db.runTransaction { tx ->
                        val snap = tx.get(raceRef)
                        if (snap.exists() && snap.getString("status") == "waiting") {
                            val members = (snap.get("memberUids") as? List<*>)
                                ?.filterIsInstance<String>()
                                ?.filter { it != uid }
                                ?: emptyList()
                            tx.update(
                                raceRef,
                                mapOf(
                                    "memberUids" to members,
                                    "updatedAt" to FieldValue.serverTimestamp(),
                                )
                            )
                        }
                    }.await()
                    raceRef.collection("racers").document(uid).delete().await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "races/$raceId")
            Result.failure(e)
        }
    }

    private fun handleFlowError(
        error: Throwable,
        operationType: OperationType,
        path: String,
        expectedUid: String,
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }

    private fun sanitizeDisplayName(raw: String): String {
        val trimmed = raw.trim().replace(Regex("\\s+"), " ")
        val base = if (trimmed.length < 2) "Sprinter" else trimmed
        return base.take(30)
    }

    private fun generateRoomCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return buildString(6) {
            repeat(6) {
                append(chars[Random.nextInt(chars.length)])
            }
        }
    }
}
