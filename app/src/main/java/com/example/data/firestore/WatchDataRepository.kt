package com.example.data.firestore

import android.content.Context
import com.example.R
import com.example.data.model.CineProfile
import com.example.data.model.DriveVideo
import com.example.data.model.WatchProgress
import com.example.data.model.WatchlistItem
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

class WatchDataRepository(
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

    fun observeProfiles(userId: String): Flow<List<CineProfile>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val path = "users/$uid/profiles"
        emitAll(
            db.collection("users").document(uid).collection("profiles")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CineProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createProfile(
        name: String,
        avatarIndex: Int,
        kidsMode: Boolean = false
    ): Result<CineProfile> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/profiles"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(40)
            require(cleanName.isNotEmpty()) { "Profile name cannot be empty" }
            val safeAvatar = avatarIndex.coerceIn(0, 7)

            val docRef = db.collection("users").document(uid)
                .collection("profiles").document()
            docPath = docRef.path

            val payload = mapOf(
                "name" to cleanName,
                "avatarIndex" to safeAvatar.toLong(),
                "kidsMode" to kidsMode,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(
                CineProfile(
                    id = docRef.id,
                    name = cleanName,
                    avatarIndex = safeAvatar.toLong(),
                    kidsMode = kidsMode
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        profileId: String,
        name: String,
        avatarIndex: Int,
        kidsMode: Boolean
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/profiles/$profileId"
        return try {
            val uid = requireUserId()
            require(profileId.isNotBlank() && profileId.length <= 128)
            val cleanName = name.trim().take(40)
            require(cleanName.isNotEmpty()) { "Profile name cannot be empty" }
            val safeAvatar = avatarIndex.coerceIn(0, 7)

            val docRef = db.collection("users").document(uid)
                .collection("profiles").document(profileId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "name" to cleanName,
                    "avatarIndex" to safeAvatar.toLong(),
                    "kidsMode" to kidsMode,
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

    suspend fun deleteProfile(profileId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/profiles/$profileId"
        return try {
            val uid = requireUserId()
            require(profileId.isNotBlank() && profileId.length <= 128)
            val profileRef = db.collection("users").document(uid)
                .collection("profiles").document(profileId)
            docPath = profileRef.path

            val progressDocs = profileRef.collection("watchProgress").get().await()
            val watchlistDocs = profileRef.collection("watchlist").get().await()
            val batch = db.batch()
            progressDocs.documents.forEach { batch.delete(it.reference) }
            watchlistDocs.documents.forEach { batch.delete(it.reference) }
            batch.delete(profileRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    fun observeWatchProgress(userId: String, profileId: String): Flow<List<WatchProgress>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        require(profileId.isNotBlank())
        val path = "users/$uid/profiles/$profileId/watchProgress"
        emitAll(
            db.collection("users").document(uid)
                .collection("profiles").document(profileId)
                .collection("watchProgress")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        WatchProgress::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeWatchlist(userId: String, profileId: String): Flow<List<WatchlistItem>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        require(profileId.isNotBlank())
        val path = "users/$uid/profiles/$profileId/watchlist"
        emitAll(
            db.collection("users").document(uid)
                .collection("profiles").document(profileId)
                .collection("watchlist")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        WatchlistItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveWatchProgress(
        profileId: String,
        video: DriveVideo,
        positionMs: Long,
        durationMs: Long
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/profiles/$profileId/watchProgress/${video.id}"
        return try {
            val uid = requireUserId()
            require(profileId.isNotBlank() && profileId.length <= 128) { "Invalid profile ID" }
            require(video.id.isNotBlank() && video.id.length <= 128) { "Invalid video ID" }
            val safePosition = positionMs.coerceAtLeast(0L)
            val safeDuration = durationMs.coerceAtLeast(0L)
            val completed = safeDuration > 0L && safePosition >= (safeDuration * 0.92).toLong()
            val safeTitle = video.title.ifBlank { "Untitled Video" }.take(300)
            val safeMime = video.mimeType.ifBlank { "video/mp4" }.take(120)
            val safeThumb = video.thumbnailLink?.take(1000)

            val docRef = db.collection("users").document(uid)
                .collection("profiles").document(profileId)
                .collection("watchProgress").document(video.id)
            docPath = docRef.path

            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                val updatePayload = mutableMapOf<String, Any>(
                    "title" to safeTitle,
                    "mimeType" to safeMime,
                    "positionMs" to safePosition,
                    "durationMs" to safeDuration,
                    "completed" to completed,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safeThumb != null) {
                    updatePayload["thumbnailLink"] = safeThumb
                }
                docRef.update(updatePayload).await()
            } else {
                val createPayload = mapOf(
                    "driveFileId" to video.id,
                    "title" to safeTitle,
                    "mimeType" to safeMime,
                    "thumbnailLink" to safeThumb,
                    "positionMs" to safePosition,
                    "durationMs" to safeDuration,
                    "completed" to completed,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(createPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun removeWatchProgress(profileId: String, videoId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/profiles/$profileId/watchProgress/$videoId"
        return try {
            val uid = requireUserId()
            require(profileId.isNotBlank() && profileId.length <= 128)
            require(videoId.isNotBlank() && videoId.length <= 128)
            val docRef = db.collection("users").document(uid)
                .collection("profiles").document(profileId)
                .collection("watchProgress").document(videoId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setWatchlistStatus(
        profileId: String,
        video: DriveVideo,
        add: Boolean
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/profiles/$profileId/watchlist/${video.id}"
        return try {
            val uid = requireUserId()
            require(profileId.isNotBlank() && profileId.length <= 128)
            require(video.id.isNotBlank() && video.id.length <= 128)
            val docRef = db.collection("users").document(uid)
                .collection("profiles").document(profileId)
                .collection("watchlist").document(video.id)
            docPath = docRef.path

            if (add) {
                val safeTitle = video.title.ifBlank { "Untitled Video" }.take(300)
                val safeMime = video.mimeType.ifBlank { "video/mp4" }.take(120)
                val safeThumb = video.thumbnailLink?.take(1000)
                val existingSnap = docRef.get().await()
                if (existingSnap.exists()) {
                    val updatePayload = mutableMapOf<String, Any>(
                        "title" to safeTitle,
                        "mimeType" to safeMime,
                        "sizeBytes" to video.sizeBytes.coerceAtLeast(0L),
                        "durationMs" to video.durationMs.coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (safeThumb != null) {
                        updatePayload["thumbnailLink"] = safeThumb
                    }
                    docRef.update(updatePayload).await()
                } else {
                    val createPayload = mapOf(
                        "driveFileId" to video.id,
                        "title" to safeTitle,
                        "mimeType" to safeMime,
                        "thumbnailLink" to safeThumb,
                        "sizeBytes" to video.sizeBytes.coerceAtLeast(0L),
                        "durationMs" to video.durationMs.coerceAtLeast(0L),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                    docRef.set(createPayload).await()
                }
            } else {
                docRef.delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }
}
