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
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.random.Random

class ArcadeRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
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

    fun observeProfile(userId: String): Flow<PlayerProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            PlayerProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeGameStats(userId: String): Flow<List<GameStat>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/gameStats"
        emitAll(
            db.collection("users").document(uid).collection("gameStats")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        GameStat::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMatchHistory(userId: String): Flow<List<MatchRecord>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/matchHistory"
        emitAll(
            db.collection("users").document(uid).collection("matchHistory")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(25)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        MatchRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeWaitingRooms(): Flow<List<MatchRoom>> = flow {
        val uid = requireUserId()
        val path = "matchRooms"
        emitAll(
            db.collection("matchRooms")
                .whereEqualTo("status", "waiting")
                .whereEqualTo("isPrivate", false)
                .limit(20)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        MatchRoom::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMyRooms(userId: String): Flow<List<MatchRoom>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "matchRooms"
        emitAll(
            db.collection("matchRooms")
                .whereArrayContains("memberUids", uid)
                .limit(10)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        MatchRoom::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeGlobalLeaderboard(): Flow<List<LeaderboardEntry>> = flow {
        val uid = requireUserId()
        val path = "leaderboards"
        emitAll(
            db.collection("leaderboards")
                .orderBy("arcadeXp", Query.Direction.DESCENDING)
                .limit(25)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        LeaderboardEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeIncomingInvites(userId: String): Flow<List<FriendInvite>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "friendInvites"
        emitAll(
            db.collection("friendInvites")
                .whereEqualTo("toUid", uid)
                .limit(15)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FriendInvite::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).filter { it.status == "pending" }
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMatchRoom(roomId: String): Flow<MatchRoom?> = flow {
        val uid = requireUserId()
        val path = "matchRooms/$roomId"
        emitAll(
            db.collection("matchRooms").document(roomId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            MatchRoom::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createMatchRoom(
        gameKey: GameKey,
        hostDisplayName: String,
        initialBoardPayload: String,
        isPrivate: Boolean = false,
        invitedUids: List<String> = emptyList()
    ): Result<String> {
        require(gameKey == GameKey.LUDO || gameKey == GameKey.CARROM) {
            "Online multiplayer rooms support Ludo and Carrom."
        }
        var docPath = "matchRooms/unknown"
        return try {
            val uid = requireUserId()
            val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
            val roomCode = (1..6).map { chars[Random.nextInt(chars.length)] }.joinToString("")
            val ref = db.collection("matchRooms").document(roomCode)
            docPath = ref.path
            val safeHost = hostDisplayName.trim().ifEmpty { "Player 1" }.take(40)
            val safeInvited = invitedUids.map { it.trim() }.filter { it.isNotBlank() && it != uid }.distinct().take(6)
            val payload = mapOf(
                "roomCode" to roomCode,
                "gameKey" to gameKey.id,
                "hostUid" to uid,
                "hostName" to safeHost,
                "guestUid" to "",
                "guestName" to "",
                "memberUids" to listOf(uid),
                "isPrivate" to isPrivate,
                "invitedUids" to safeInvited,
                "status" to "waiting",
                "turnSeat" to 1L,
                "winnerSeat" to 0L,
                "boardPayload" to initialBoardPayload.take(12000),
                "statusMessage" to if (isPrivate) {
                    "$safeHost opened a private ${gameKey.title} room"
                } else {
                    "$safeHost opened a ${gameKey.title} table"
                },
                "moveSeq" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(roomCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun joinMatchRoom(
        roomCode: String,
        guestDisplayName: String
    ): Result<MatchRoom> {
        val cleanCode = roomCode.trim().uppercase()
        var docPath = "matchRooms/$cleanCode"
        return try {
            val uid = requireUserId()
            require(cleanCode.matches(Regex("^[A-Za-z0-9_\\-]{4,12}$"))) {
                "Enter a valid 4–12 character room code."
            }
            val ref = db.collection("matchRooms").document(cleanCode)
            docPath = ref.path
            val snap = ref.get().await()
            if (!snap.exists()) {
                return Result.failure(IllegalStateException("Room $cleanCode was not found."))
            }
            val room = snap.toObject(MatchRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("Invalid room data."))

            if (uid in room.memberUids) {
                return Result.success(room)
            }
            if (room.status != "waiting") {
                return Result.failure(IllegalStateException("Room $cleanCode is already in progress or closed."))
            }
            val safeGuest = guestDisplayName.trim().ifEmpty { "Challenger" }.take(40)
            ref.update(
                mapOf(
                    "guestUid" to uid,
                    "guestName" to safeGuest,
                    "memberUids" to listOf(room.hostUid, uid),
                    "status" to "active",
                    "statusMessage" to "$safeGuest joined! ${room.hostName}'s turn.",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            val updated = ref.get().await().toObject(MatchRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: room.copy(guestUid = uid, guestName = safeGuest, status = "active")
            Result.success(updated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateMatchRoomState(
        roomCode: String,
        turnSeat: Long,
        winnerSeat: Long,
        status: String,
        boardPayload: String,
        statusMessage: String,
        moveSeq: Long
    ): Result<Unit> {
        val docPath = "matchRooms/$roomCode"
        return try {
            requireUserId()
            db.collection("matchRooms").document(roomCode).update(
                mapOf(
                    "turnSeat" to turnSeat.coerceIn(1L, 2L),
                    "winnerSeat" to winnerSeat.coerceIn(0L, 2L),
                    "status" to status,
                    "boardPayload" to boardPayload.take(12000),
                    "statusMessage" to statusMessage.take(120),
                    "moveSeq" to moveSeq.coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteMatchRoom(roomCode: String): Result<Unit> {
        val docPath = "matchRooms/$roomCode"
        return try {
            requireUserId()
            db.collection("matchRooms").document(roomCode).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun sendFriendInvite(
        toUid: String,
        fromName: String,
        roomCode: String,
        gameKey: GameKey
    ): Result<Unit> {
        val ref = db.collection("friendInvites").document()
        return try {
            val uid = requireUserId()
            val cleanTo = toUid.trim()
            require(cleanTo.isNotBlank() && cleanTo != uid) { "Enter a valid friend UID (different from yours)." }
            val payload = mapOf(
                "fromUid" to uid,
                "fromName" to fromName.trim().ifEmpty { "Player" }.take(40),
                "toUid" to cleanTo,
                "roomCode" to roomCode.trim().uppercase().take(12),
                "gameKey" to gameKey.id,
                "status" to "pending",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun respondFriendInvite(inviteId: String, accept: Boolean): Result<Unit> {
        val docPath = "friendInvites/$inviteId"
        return try {
            requireUserId()
            db.collection("friendInvites").document(inviteId).update(
                mapOf(
                    "status" to if (accept) "accepted" else "declined",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun ensureProfileExists(defaultDisplayName: String): Result<Unit> {
        var docPath = "users/unknown"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
            docPath = ref.path
            val snap = ref.get().await()
            if (!snap.exists()) {
                val safeName = defaultDisplayName.trim().ifEmpty { "Arcade Player" }.take(60)
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "avatarColor" to "amber",
                    "avatarIcon" to AvatarIcon.CROWN.id,
                    "boardTheme" to BoardTheme.MAHOGANY.id,
                    "totalMatchesPlayed" to 0L,
                    "totalWins" to 0L,
                    "arcadeXp" to 0L,
                    "soundEnabled" to true,
                    "hapticsEnabled" to true,
                    "achievements" to emptyList<String>(),
                    "dailyStreak" to 0L,
                    "lastDailyDate" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
                syncLeaderboardDoc(uid, safeName, "amber", AvatarIcon.CROWN.id, 0L, 0L, 0L, 0L)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateProfilePreferences(
        displayName: String,
        avatarColor: String,
        soundEnabled: Boolean,
        hapticsEnabled: Boolean,
        avatarIcon: AvatarIcon = AvatarIcon.CROWN,
        boardTheme: BoardTheme = BoardTheme.MAHOGANY
    ): Result<Unit> {
        var docPath = "users/unknown"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
            docPath = ref.path
            val safeName = displayName.trim().ifEmpty { "Arcade Player" }.take(60)
            val safeColor = if (avatarColor in setOf("amber", "emerald", "cobalt", "crimson", "violet")) {
                avatarColor
            } else "amber"

            ref.update(
                mapOf(
                    "displayName" to safeName,
                    "avatarColor" to safeColor,
                    "avatarIcon" to avatarIcon.id,
                    "boardTheme" to boardTheme.id,
                    "soundEnabled" to soundEnabled,
                    "hapticsEnabled" to hapticsEnabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val snap = ref.get().await()
            val xp = snap.getLong("arcadeXp") ?: 0L
            val wins = snap.getLong("totalWins") ?: 0L
            val played = snap.getLong("totalMatchesPlayed") ?: 0L
            syncLeaderboardDoc(uid, safeName, safeColor, avatarIcon.id, xp, wins, played, 0L)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    private suspend fun syncLeaderboardDoc(
        uid: String,
        displayName: String,
        avatarColor: String,
        avatarIcon: String,
        arcadeXp: Long,
        totalWins: Long,
        totalMatchesPlayed: Long,
        candidateBestScore: Long
    ) {
        val lbRef = db.collection("leaderboards").document(uid)
        val existingBest = runCatching { lbRef.get().await().getLong("bestScore") ?: 0L }.getOrDefault(0L)
        lbRef.set(
            mapOf(
                "userId" to uid,
                "displayName" to displayName.take(60).ifBlank { "Arcade Player" },
                "avatarColor" to avatarColor,
                "avatarIcon" to avatarIcon,
                "arcadeXp" to arcadeXp.coerceIn(0L, 5_000_000L),
                "totalWins" to totalWins.coerceIn(0L, 100_000L),
                "totalMatchesPlayed" to totalMatchesPlayed.coerceIn(0L, 200_000L),
                "bestScore" to maxOf(existingBest, candidateBestScore).coerceIn(0L, 2_000_000L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun recordMatchResult(
        gameKey: GameKey,
        modeLabel: String,
        score: Long,
        outcome: MatchOutcome,
        levelReached: Long = 1L,
        durationSeconds: Long = 0L,
        unlockedAchievements: List<String> = emptyList(),
        dailyStreak: Long? = null,
        lastDailyDate: String? = null
    ): Result<Unit> {
        var activePath = "users/unknown"
        return try {
            val uid = requireUserId()
            val safeScore = score.coerceIn(0L, 2_000_000L)
            val safeLevel = levelReached.coerceIn(1L, 10_000L)
            val safeDuration = durationSeconds.coerceAtLeast(0L)
            val safeMode = modeLabel.trim().ifEmpty { gameKey.subtitle }.take(50)
            val isWin = outcome == MatchOutcome.WIN
            val xpGain = when (outcome) {
                MatchOutcome.WIN -> 100L + (safeScore / 20L).coerceAtMost(150L)
                MatchOutcome.COMPLETED -> 60L + (safeScore / 25L).coerceAtMost(120L)
                MatchOutcome.LOSS -> 30L
            }

            val userRef = db.collection("users").document(uid)
            val statRef = userRef.collection("gameStats").document(gameKey.id)
            val historyRef = userRef.collection("matchHistory").document()

            activePath = userRef.path
            val profileSnap = userRef.get().await()
            val currentTotalMatches = profileSnap.getLong("totalMatchesPlayed") ?: 0L
            val currentTotalWins = profileSnap.getLong("totalWins") ?: 0L
            val currentXp = profileSnap.getLong("arcadeXp") ?: 0L
            val displayName = profileSnap.getString("displayName")
                ?: auth.currentUser?.displayName?.take(60)?.ifBlank { "Arcade Player" }
                ?: "Arcade Player"
            val avatarColor = profileSnap.getString("avatarColor") ?: "amber"
            val avatarIcon = profileSnap.getString("avatarIcon") ?: AvatarIcon.CROWN.id

            @Suppress("UNCHECKED_CAST")
            val existingAch = (profileSnap.get("achievements") as? List<String>).orEmpty()
            val mergedAch = (existingAch + unlockedAchievements).distinct().take(32)
            val nextDailyStreak = dailyStreak ?: (profileSnap.getLong("dailyStreak") ?: 0L)
            val nextDailyDate = lastDailyDate ?: (profileSnap.getString("lastDailyDate") ?: "")

            activePath = statRef.path
            val statSnap = statRef.get().await()

            val batch = db.batch()
            val nextMatches = currentTotalMatches + 1L
            val nextWins = currentTotalWins + if (isWin) 1L else 0L
            val nextXp = currentXp + xpGain

            if (profileSnap.exists()) {
                batch.update(
                    userRef,
                    mapOf(
                        "totalMatchesPlayed" to nextMatches,
                        "totalWins" to nextWins,
                        "arcadeXp" to nextXp,
                        "achievements" to mergedAch,
                        "dailyStreak" to nextDailyStreak,
                        "lastDailyDate" to nextDailyDate,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.set(
                    userRef,
                    mapOf(
                        "userId" to uid,
                        "displayName" to displayName,
                        "avatarColor" to avatarColor,
                        "avatarIcon" to avatarIcon,
                        "boardTheme" to BoardTheme.MAHOGANY.id,
                        "totalMatchesPlayed" to 1L,
                        "totalWins" to if (isWin) 1L else 0L,
                        "arcadeXp" to xpGain,
                        "soundEnabled" to true,
                        "hapticsEnabled" to true,
                        "achievements" to mergedAch,
                        "dailyStreak" to nextDailyStreak,
                        "lastDailyDate" to nextDailyDate,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            if (statSnap.exists()) {
                val prevHigh = statSnap.getLong("highScore") ?: 0L
                val prevLevel = statSnap.getLong("bestLevel") ?: 1L
                val prevMatches = statSnap.getLong("matchesPlayed") ?: 0L
                val prevWins = statSnap.getLong("wins") ?: 0L
                val prevStreak = statSnap.getLong("currentStreak") ?: 0L
                val prevBestStreak = statSnap.getLong("bestStreak") ?: 0L

                val newStreak = if (isWin || outcome == MatchOutcome.COMPLETED) prevStreak + 1L else 0L
                batch.update(
                    statRef,
                    mapOf(
                        "highScore" to maxOf(prevHigh, safeScore),
                        "bestLevel" to maxOf(prevLevel, safeLevel),
                        "matchesPlayed" to prevMatches + 1L,
                        "wins" to prevWins + if (isWin || outcome == MatchOutcome.COMPLETED) 1L else 0L,
                        "currentStreak" to newStreak,
                        "bestStreak" to maxOf(prevBestStreak, newStreak),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                val wonOrCleared = if (isWin || outcome == MatchOutcome.COMPLETED) 1L else 0L
                batch.set(
                    statRef,
                    mapOf(
                        "userId" to uid,
                        "gameKey" to gameKey.id,
                        "highScore" to safeScore,
                        "bestLevel" to safeLevel,
                        "matchesPlayed" to 1L,
                        "wins" to wonOrCleared,
                        "currentStreak" to wonOrCleared,
                        "bestStreak" to wonOrCleared,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            activePath = historyRef.path
            batch.set(
                historyRef,
                mapOf(
                    "userId" to uid,
                    "gameKey" to gameKey.id,
                    "modeLabel" to safeMode,
                    "score" to safeScore,
                    "outcome" to outcome.id,
                    "durationSeconds" to safeDuration,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()
            runCatching {
                syncLeaderboardDoc(uid, displayName, avatarColor, avatarIcon, nextXp, nextWins, nextMatches, safeScore)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, activePath)
            Result.failure(e)
        }
    }
}
