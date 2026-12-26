package com.example.data

import android.content.Context
import com.example.R
import com.example.model.AvatarStyle
import com.example.model.CallRoom
import com.example.model.RoomMode
import com.example.model.RoomStatus
import com.example.model.UserProfile
import com.example.model.Utterance
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import java.security.SecureRandom

class AuthRequiredException(
    message: String = "Please sign in with Google to continue.",
) : IllegalStateException(message)

class BolRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val random = SecureRandom()

    private fun requireUserId(): String =
        auth.currentUser?.uid ?: throw AuthRequiredException()

    private fun friendlyError(error: Throwable, fallback: String): Throwable {
        val fsError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        return when (fsError?.code) {
            FirebaseFirestoreException.Code.UNAUTHENTICATED ->
                AuthRequiredException("Your session expired. Please sign in with Google again.")
            FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                IllegalStateException("Access denied by database rules. Please sign out and sign in again.")
            FirebaseFirestoreException.Code.UNAVAILABLE,
            FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
                IllegalStateException("Network unavailable or timed out. Check your internet connection and try again.")
            else -> if (error.message.isNullOrBlank()) IllegalStateException(fallback, error) else error
        }
    }

    fun generateRoomCode(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return buildString(6) {
            repeat(6) {
                append(alphabet[random.nextInt(alphabet.length)])
            }
        }
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(firestoreError ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveUserProfile(
        displayName: String,
        spokenLanguage: String,
        targetLanguage: String,
        avatarStyle: AvatarStyle,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(AuthRequiredException())
        val path = "users/$uid"
        return try {
            val cleanName = displayName.trim().take(50).ifBlank { "Speaker" }
            withTimeout(PROFILE_TIMEOUT_MS) {
                val docRef = db.collection("users").document(uid)
                val existing = docRef.get().await()
                if (existing.exists()) {
                    docRef.update(
                        mapOf(
                            "displayName" to cleanName,
                            "spokenLanguage" to spokenLanguage,
                            "targetLanguage" to targetLanguage,
                            "avatarStyle" to avatarStyle.name,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                } else {
                    docRef.set(
                        mapOf(
                            "userId" to uid,
                            "displayName" to cleanName,
                            "spokenLanguage" to spokenLanguage,
                            "targetLanguage" to targetLanguage,
                            "avatarStyle" to avatarStyle.name,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: TimeoutCancellationException) {
            Result.failure(IllegalStateException("Saving profile timed out. Please check your connection."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(friendlyError(e, "Could not save your profile."))
        }
    }

    fun observeRecentRooms(userId: String): Flow<List<CallRoom>> = flow {
        val path = "rooms"
        emitAll(
            db.collection("rooms")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CallRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
                        .take(12)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeRoom(roomCode: String): Flow<CallRoom?> = flow {
        val code = roomCode.trim().uppercase()
        val path = "rooms/$code"
        emitAll(
            db.collection("rooms").document(code)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(CallRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser != null) {
                        handleFirestoreError(firestoreError ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeUtterances(roomCode: String, userId: String): Flow<List<Utterance>> = flow {
        val code = roomCode.trim().uppercase()
        val path = "rooms/$code/utterances"
        emitAll(
            db.collection("rooms").document(code)
                .collection("utterances")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Utterance::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createRoom(
        hostName: String,
        spokenLang: String,
        targetLang: String,
        avatarStyle: AvatarStyle,
        mode: RoomMode,
    ): Result<CallRoom> {
        var docPath = "rooms"
        return try {
            val uid = requireUserId()
            val cleanName = hostName.trim().take(50).ifBlank { "Speaker" }
            val code = generateRoomCode()
            val status = if (mode == RoomMode.LIVE_ROOM) RoomStatus.WAITING else RoomStatus.ACTIVE
            docPath = "rooms/$code"
            val payload = mapOf(
                "roomCode" to code,
                "hostId" to uid,
                "memberUids" to listOf(uid),
                "hostName" to cleanName,
                "hostSpokenLang" to spokenLang,
                "hostTargetLang" to targetLang,
                "hostAvatar" to avatarStyle.name,
                "mode" to mode.name,
                "status" to status.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            withTimeout(ROOM_TIMEOUT_MS) {
                db.collection("rooms").document(code).set(payload).await()
            }
            val created = CallRoom(
                id = code,
                roomCode = code,
                hostId = uid,
                memberUids = listOf(uid),
                hostName = cleanName,
                hostSpokenLang = spokenLang,
                hostTargetLang = targetLang,
                hostAvatar = avatarStyle.name,
                mode = mode.name,
                status = status.name,
            )
            Result.success(created)
        } catch (e: TimeoutCancellationException) {
            Result.failure(IllegalStateException("Room creation timed out. Check your internet connection and try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(friendlyError(e, "Could not create room."))
        }
    }

    suspend fun joinRoom(
        rawCode: String,
        guestName: String,
        spokenLang: String,
        targetLang: String,
        avatarStyle: AvatarStyle,
    ): Result<CallRoom> {
        val code = rawCode.trim().uppercase()
        val path = "rooms/$code"
        return try {
            val uid = requireUserId()
            require(code.matches(Regex("^[A-Z0-9]{6}$"))) { "Enter a valid 6-character room code." }
            val docRef = db.collection("rooms").document(code)
            val snap = withTimeout(ROOM_TIMEOUT_MS) { docRef.get().await() }
            if (!snap.exists()) {
                return Result.failure(IllegalArgumentException("Room $code was not found."))
            }
            val room = snap.toObject(CallRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("Could not read room $code."))

            if (room.status == RoomStatus.ENDED.name) {
                return Result.failure(IllegalStateException("Room $code has already ended."))
            }

            if (uid in room.memberUids) {
                return Result.success(room)
            }

            if (room.mode != RoomMode.LIVE_ROOM.name || room.status != RoomStatus.WAITING.name || room.guestId != null) {
                return Result.failure(IllegalStateException("Room $code is already full."))
            }

            val cleanName = guestName.trim().take(50).ifBlank { "Guest" }
            val updatedMembers = listOf(room.hostId, uid)
            withTimeout(ROOM_TIMEOUT_MS) {
                docRef.update(
                    mapOf(
                        "guestId" to uid,
                        "memberUids" to updatedMembers,
                        "guestName" to cleanName,
                        "guestSpokenLang" to spokenLang,
                        "guestTargetLang" to targetLang,
                        "guestAvatar" to avatarStyle.name,
                        "status" to RoomStatus.ACTIVE.name,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }

            Result.success(
                room.copy(
                    guestId = uid,
                    memberUids = updatedMembers,
                    guestName = cleanName,
                    guestSpokenLang = spokenLang,
                    guestTargetLang = targetLang,
                    guestAvatar = avatarStyle.name,
                    status = RoomStatus.ACTIVE.name,
                )
            )
        } catch (e: TimeoutCancellationException) {
            Result.failure(IllegalStateException("Joining room timed out. Check your internet connection and try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(friendlyError(e, "Could not join room $code."))
        }
    }

    suspend fun updateParticipantSettings(
        room: CallRoom,
        spokenLang: String,
        targetLang: String,
        avatarStyle: AvatarStyle,
    ): Result<Unit> {
        val code = room.roomCode.uppercase()
        val path = "rooms/$code"
        return try {
            val uid = requireUserId()
            if (room.status == RoomStatus.ENDED.name) return Result.success(Unit)
            val updates = if (uid == room.hostId) {
                mapOf(
                    "hostSpokenLang" to spokenLang,
                    "hostTargetLang" to targetLang,
                    "hostAvatar" to avatarStyle.name,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            } else {
                mapOf(
                    "guestSpokenLang" to spokenLang,
                    "guestTargetLang" to targetLang,
                    "guestAvatar" to avatarStyle.name,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            }
            withTimeout(ROOM_TIMEOUT_MS) {
                db.collection("rooms").document(code).update(updates).await()
            }
            Result.success(Unit)
        } catch (e: TimeoutCancellationException) {
            Result.failure(IllegalStateException("Updating call settings timed out. Check your connection."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(friendlyError(e, "Could not update call settings."))
        }
    }

    suspend fun endRoom(roomCode: String): Result<Unit> {
        val code = roomCode.trim().uppercase()
        val path = "rooms/$code"
        return try {
            requireUserId()
            withTimeout(ROOM_TIMEOUT_MS) {
                db.collection("rooms").document(code).update(
                    mapOf(
                        "status" to RoomStatus.ENDED.name,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: TimeoutCancellationException) {
            Result.failure(IllegalStateException("Ending call timed out. Check your connection."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(friendlyError(e, "Could not end room."))
        }
    }

    suspend fun postUtterance(
        room: CallRoom,
        senderName: String,
        senderAvatar: AvatarStyle,
        sourceLang: String,
        targetLang: String,
        originalText: String,
        translatedText: String,
    ): Result<Unit> {
        val code = room.roomCode.uppercase()
        var path = "rooms/$code/utterances"
        return try {
            val uid = requireUserId()
            val cleanOriginal = originalText.trim().take(2000).ifBlank { return Result.success(Unit) }
            val cleanTranslated = translatedText.trim().take(2000).ifBlank { return Result.success(Unit) }
            val cleanName = senderName.trim().take(50).ifBlank { "Speaker" }
            val docRef = db.collection("rooms").document(code).collection("utterances").document()
            path = docRef.path
            val payload = mapOf(
                "senderId" to uid,
                "senderName" to cleanName,
                "senderAvatar" to senderAvatar.name,
                "memberUids" to room.memberUids,
                "sourceLang" to sourceLang,
                "targetLang" to targetLang,
                "originalText" to cleanOriginal,
                "translatedText" to cleanTranslated,
                "createdAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(friendlyError(e, "Failed to send caption."))
        }
    }

    private companion object {
        const val PROFILE_TIMEOUT_MS = 12_000L
        const val ROOM_TIMEOUT_MS = 15_000L
    }
}
