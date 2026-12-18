package com.example.data.firestore

import android.content.Context
import com.example.R
import com.example.data.model.DriveCatalogScanResult
import com.example.data.model.DriveVideo
import com.example.data.model.ServerConfig
import com.example.data.model.ServerFolder
import com.example.data.model.ServerFolderDraft
import com.example.data.model.ServerVideo
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class ServerLibraryRepository(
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
            ?: throw IllegalStateException("User must be signed in with Google before accessing the CineDrive server.")
    }

    fun observeServerConfig(): Flow<ServerConfig?> = flow {
        val uid = requireUserId()
        val path = "$COLLECTION_CONFIG/$DOC_MAIN_CONFIG"
        emitAll(
            db.collection(COLLECTION_CONFIG).document(DOC_MAIN_CONFIG)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        ServerConfig::class.java,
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
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeServerVideos(): Flow<List<DriveVideo>> = flow {
        val uid = requireUserId()
        val path = COLLECTION_CATALOG
        emitAll(
            db.collection(COLLECTION_CATALOG)
                .whereEqualTo("visibility", VISIBILITY_SERVER_STOCK)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ServerVideo::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                        .map { it.toDriveVideo() }
                        .sortedByDescending { it.modifiedTime.orEmpty() }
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

    fun observeServerFolders(): Flow<List<ServerFolder>> = flow {
        val uid = requireUserId()
        val path = COLLECTION_FOLDERS
        emitAll(
            db.collection(COLLECTION_FOLDERS)
                .whereEqualTo("visibility", VISIBILITY_SERVER_STOCK)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ServerFolder::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                        .sortedBy { it.name.lowercase() }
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

    suspend fun publishServerCatalog(
        scanResult: DriveCatalogScanResult,
        serverName: String = DEFAULT_SERVER_NAME
    ): Result<ServerConfig> {
        val configRef = db.collection(COLLECTION_CONFIG).document(DOC_MAIN_CONFIG)
        return try {
            val uid = requireUserId()
            val validVideos = scanResult.videos.filter { VALID_ID_REGEX.matches(it.id) }
            val validFolders = scanResult.folders.filter { VALID_ID_REGEX.matches(it.folderId) }

            val existingCatalogIds = db.collection(COLLECTION_CATALOG)
                .whereEqualTo("visibility", VISIBILITY_SERVER_STOCK)
                .get()
                .await()
                .documents
                .mapTo(HashSet()) { it.id }

            val existingFolderIds = db.collection(COLLECTION_FOLDERS)
                .whereEqualTo("visibility", VISIBILITY_SERVER_STOCK)
                .get()
                .await()
                .documents
                .mapTo(HashSet()) { it.id }

            val configExists = configRef.get().await().exists()

            val operations = mutableListOf<BatchOp>()

            val incomingVideoIds = HashSet<String>(validVideos.size)
            for (video in validVideos) {
                incomingVideoIds.add(video.id)
                val docRef = db.collection(COLLECTION_CATALOG).document(video.id)
                val safeRawName = video.rawName.ifBlank { video.title }.ifBlank { "video" }.take(300)
                val safeTitle = video.title.ifBlank { safeRawName }.take(300)
                val safeMime = video.mimeType.ifBlank { "video/mp4" }.take(120)
                val safeThumb = video.thumbnailLink?.takeIf { it.isNotBlank() }?.take(1000)
                val safeModified = video.modifiedTime?.takeIf { it.isNotBlank() }?.take(64)
                val safeParentId = video.parents.firstOrNull()
                    ?.takeIf { it.isNotBlank() && VALID_ID_REGEX.matches(it) }
                    ?.take(128)
                val safeFolderName = video.folderName?.takeIf { it.isNotBlank() }?.take(120)

                if (existingCatalogIds.contains(video.id)) {
                    val updateMap = mutableMapOf<String, Any>(
                        "rawName" to safeRawName,
                        "title" to safeTitle,
                        "mimeType" to safeMime,
                        "sizeBytes" to video.sizeBytes.coerceAtLeast(0L),
                        "durationMs" to video.durationMs.coerceAtLeast(0L),
                        "width" to video.width.coerceAtLeast(0).toLong(),
                        "height" to video.height.coerceAtLeast(0).toLong(),
                        "publicStreamable" to video.publicStreamable,
                        "visibility" to VISIBILITY_SERVER_STOCK,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (safeThumb != null) updateMap["thumbnailLink"] = safeThumb
                    if (safeModified != null) updateMap["modifiedTime"] = safeModified
                    if (safeParentId != null) updateMap["parentFolderId"] = safeParentId
                    if (safeFolderName != null) updateMap["folderName"] = safeFolderName
                    operations.add(BatchOp.Update(docRef, updateMap))
                } else {
                    val createMap = mapOf(
                        "driveFileId" to video.id,
                        "rawName" to safeRawName,
                        "title" to safeTitle,
                        "mimeType" to safeMime,
                        "thumbnailLink" to safeThumb,
                        "sizeBytes" to video.sizeBytes.coerceAtLeast(0L),
                        "durationMs" to video.durationMs.coerceAtLeast(0L),
                        "width" to video.width.coerceAtLeast(0).toLong(),
                        "height" to video.height.coerceAtLeast(0).toLong(),
                        "modifiedTime" to safeModified,
                        "parentFolderId" to safeParentId,
                        "folderName" to safeFolderName,
                        "publicStreamable" to video.publicStreamable,
                        "visibility" to VISIBILITY_SERVER_STOCK,
                        "ownerUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                    operations.add(BatchOp.Set(docRef, createMap))
                }
            }

            for (staleVideoId in existingCatalogIds - incomingVideoIds) {
                if (VALID_ID_REGEX.matches(staleVideoId)) {
                    operations.add(BatchOp.Delete(db.collection(COLLECTION_CATALOG).document(staleVideoId)))
                }
            }

            val incomingFolderIds = HashSet<String>(validFolders.size)
            for (folder: ServerFolderDraft in validFolders) {
                incomingFolderIds.add(folder.folderId)
                val docRef = db.collection(COLLECTION_FOLDERS).document(folder.folderId)
                val safeName = folder.name.ifBlank { "Folder" }.take(150)
                val safeParent = folder.parentId
                    .takeIf { it.isNotBlank() && VALID_ID_REGEX.matches(it) }
                    ?.take(128) ?: "root"
                val safeModified = folder.modifiedTime?.takeIf { it.isNotBlank() }?.take(64)

                if (existingFolderIds.contains(folder.folderId)) {
                    val updateMap = mutableMapOf<String, Any>(
                        "name" to safeName,
                        "parentId" to safeParent,
                        "visibility" to VISIBILITY_SERVER_STOCK,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (safeModified != null) updateMap["modifiedTime"] = safeModified
                    operations.add(BatchOp.Update(docRef, updateMap))
                } else {
                    val createMap = mapOf(
                        "folderId" to folder.folderId,
                        "name" to safeName,
                        "parentId" to safeParent,
                        "modifiedTime" to safeModified,
                        "visibility" to VISIBILITY_SERVER_STOCK,
                        "ownerUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                    operations.add(BatchOp.Set(docRef, createMap))
                }
            }

            for (staleFolderId in existingFolderIds - incomingFolderIds) {
                if (VALID_ID_REGEX.matches(staleFolderId)) {
                    operations.add(BatchOp.Delete(db.collection(COLLECTION_FOLDERS).document(staleFolderId)))
                }
            }

            val safeServerName = serverName.ifBlank { DEFAULT_SERVER_NAME }.take(80)
            val safeRootId = scanResult.rootFolderId
                .takeIf { it.isNotBlank() && VALID_ID_REGEX.matches(it) }
                ?.take(128) ?: "root"
            val safeRootName = scanResult.rootFolderName.ifBlank { "All My Drive" }.take(120)
            val totalCount = validVideos.size.toLong()
            val streamableCount = validVideos.count { it.publicStreamable }.toLong()

            if (configExists) {
                operations.add(
                    BatchOp.Update(
                        configRef,
                        mapOf(
                            "serverName" to safeServerName,
                            "rootFolderId" to safeRootId,
                            "rootFolderName" to safeRootName,
                            "scanAllDrive" to scanResult.scanAllDrive,
                            "videoCount" to totalCount,
                            "streamableCount" to streamableCount,
                            "visibility" to VISIBILITY_SERVER_STOCK,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                )
            } else {
                operations.add(
                    BatchOp.Set(
                        configRef,
                        mapOf(
                            "adminUid" to uid,
                            "serverName" to safeServerName,
                            "rootFolderId" to safeRootId,
                            "rootFolderName" to safeRootName,
                            "scanAllDrive" to scanResult.scanAllDrive,
                            "videoCount" to totalCount,
                            "streamableCount" to streamableCount,
                            "visibility" to VISIBILITY_SERVER_STOCK,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                )
            }

            for (chunk in operations.chunked(BATCH_CHUNK_SIZE)) {
                val batch = db.batch()
                chunk.forEach { op ->
                    when (op) {
                        is BatchOp.Set -> batch.set(op.ref, op.data)
                        is BatchOp.Update -> batch.update(op.ref, op.data)
                        is BatchOp.Delete -> batch.delete(op.ref)
                    }
                }
                batch.commit().await()
            }

            Result.success(
                ServerConfig(
                    id = DOC_MAIN_CONFIG,
                    adminUid = uid,
                    serverName = safeServerName,
                    rootFolderId = safeRootId,
                    rootFolderName = safeRootName,
                    scanAllDrive = scanResult.scanAllDrive,
                    videoCount = totalCount,
                    streamableCount = streamableCount,
                    visibility = VISIBILITY_SERVER_STOCK
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, configRef.path)
            Result.failure(e)
        }
    }

    private sealed interface BatchOp {
        data class Set(val ref: DocumentReference, val data: Map<String, Any?>) : BatchOp
        data class Update(val ref: DocumentReference, val data: Map<String, Any>) : BatchOp
        data class Delete(val ref: DocumentReference) : BatchOp
    }

    companion object {
        const val SERVER_ADMIN_EMAIL = "sayantanb2000@gmail.com"
        const val COLLECTION_CONFIG = "serverConfig"
        const val DOC_MAIN_CONFIG = "main"
        const val COLLECTION_CATALOG = "serverCatalog"
        const val COLLECTION_FOLDERS = "serverFolders"
        const val VISIBILITY_SERVER_STOCK = "server_stock"
        const val DEFAULT_SERVER_NAME = "CineDrive Server"
        private const val BATCH_CHUNK_SIZE = 200
        private val VALID_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")
    }
}
