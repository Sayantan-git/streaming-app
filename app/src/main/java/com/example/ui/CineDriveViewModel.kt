package com.example.ui

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.auth.DriveAuthManager
import com.example.data.auth.DriveAuthResult
import com.example.data.drive.DriveAuthExpiredException
import com.example.data.drive.DriveRepository
import com.example.data.firestore.WatchDataRepository
import com.example.data.model.CineProfile
import com.example.data.model.DriveFolder
import com.example.data.model.DriveFolderContents
import com.example.data.model.DriveVideo
import com.example.data.model.WatchProgress
import com.example.data.model.WatchlistItem
import com.example.data.prefs.PlayerPreferences
import com.example.data.prefs.PlayerPreferencesRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface DriveConnectionState {
    data object Checking : DriveConnectionState
    data class NeedsConsent(val pendingIntent: PendingIntent) : DriveConnectionState
    data object Connected : DriveConnectionState
    data class Error(val message: String) : DriveConnectionState
}

sealed interface ProfilesUiState {
    data object Loading : ProfilesUiState
    data class Ready(val profiles: List<CineProfile>) : ProfilesUiState
    data class Error(val message: String) : ProfilesUiState
}

sealed interface LibraryFeedState {
    data object Loading : LibraryFeedState
    data class Ready(val videos: List<DriveVideo>) : LibraryFeedState
    data class Error(val message: String) : LibraryFeedState
}

sealed interface FolderBrowserState {
    data object Loading : FolderBrowserState
    data class Ready(val contents: DriveFolderContents) : FolderBrowserState
    data class Error(val message: String) : FolderBrowserState
}

data class FolderBreadcrumb(
    val id: String,
    val name: String
)

enum class VideoFilter(val label: String) {
    ALL("All"),
    HD_4K("4K & HD"),
    FEATURES("Long Form"),
    CLIPS("Clips"),
    MP4("MP4"),
    MKV("MKV")
}

data class ContinueWatchingEntry(
    val video: DriveVideo,
    val progress: WatchProgress
)

@OptIn(ExperimentalCoroutinesApi::class)
class CineDriveViewModel(
    private val currentUserId: String,
    private val defaultProfileName: String,
    private val driveRepository: DriveRepository,
    private val watchRepository: WatchDataRepository,
    private val prefsRepository: PlayerPreferencesRepository
) : ViewModel() {

    private val _connectionState = MutableStateFlow<DriveConnectionState>(DriveConnectionState.Checking)
    val connectionState: StateFlow<DriveConnectionState> = _connectionState.asStateFlow()

    private val _libraryState = MutableStateFlow<LibraryFeedState>(LibraryFeedState.Loading)
    val libraryState: StateFlow<LibraryFeedState> = _libraryState.asStateFlow()

    private val _folderStack = MutableStateFlow(
        listOf(FolderBreadcrumb(DriveRepository.TARGET_FOLDER_ID, DriveRepository.TARGET_FOLDER_NAME))
    )
    val folderStack: StateFlow<List<FolderBreadcrumb>> = _folderStack.asStateFlow()

    private val _folderBrowserState = MutableStateFlow<FolderBrowserState>(FolderBrowserState.Loading)
    val folderBrowserState: StateFlow<FolderBrowserState> = _folderBrowserState.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedFilter = MutableStateFlow(VideoFilter.ALL)
    val selectedFilter: StateFlow<VideoFilter> = _selectedFilter.asStateFlow()

    private val _detailVideo = MutableStateFlow<DriveVideo?>(null)
    val detailVideo: StateFlow<DriveVideo?> = _detailVideo.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _selectedProfileId = MutableStateFlow<String?>(null)
    private var seededDefaultProfile = false

    val profilesState: StateFlow<ProfilesUiState> = watchRepository.observeProfiles(currentUserId)
        .map<List<CineProfile>, ProfilesUiState> { list ->
            if (list.isEmpty() && !seededDefaultProfile) {
                seededDefaultProfile = true
                viewModelScope.launch {
                    watchRepository.createProfile(
                        name = defaultProfileName.ifBlank { "Main Viewer" }.take(30),
                        avatarIndex = 0,
                        kidsMode = false
                    )
                }
            }
            ProfilesUiState.Ready(list)
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing profiles", rootError)
            emit(ProfilesUiState.Error(rootError.localizedMessage ?: "Failed to load viewer profiles"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = ProfilesUiState.Loading
        )

    val activeProfile: StateFlow<CineProfile?> = combine(
        profilesState,
        _selectedProfileId
    ) { state, selectedId ->
        if (selectedId == null) null
        else (state as? ProfilesUiState.Ready)?.profiles?.firstOrNull { it.id == selectedId }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = null
    )

    val playerPreferences: StateFlow<PlayerPreferences> = prefsRepository.preferences
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = PlayerPreferences()
        )

    val watchProgressList: StateFlow<List<WatchProgress>> = _selectedProfileId
        .flatMapLatest { profileId ->
            if (profileId.isNullOrBlank()) {
                flowOf(emptyList())
            } else {
                watchRepository.observeWatchProgress(currentUserId, profileId)
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val rootError = firestoreError ?: error
                        Log.w(TAG, "Error observing watchProgress", rootError)
                        emit(emptyList())
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    val watchlistItems: StateFlow<List<WatchlistItem>> = _selectedProfileId
        .flatMapLatest { profileId ->
            if (profileId.isNullOrBlank()) {
                flowOf(emptyList())
            } else {
                watchRepository.observeWatchlist(currentUserId, profileId)
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val rootError = firestoreError ?: error
                        Log.w(TAG, "Error observing watchlist", rootError)
                        emit(emptyList())
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    val watchlistIds: StateFlow<Set<String>> = watchlistItems
        .map { items -> items.map { it.driveFileId }.toSet() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptySet()
        )

    val progressMap: StateFlow<Map<String, WatchProgress>> = watchProgressList
        .map { list -> list.associateBy { it.driveFileId } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyMap()
        )

    val continueWatchingEntries: StateFlow<List<ContinueWatchingEntry>> = combine(
        libraryState,
        watchProgressList
    ) { lib, progress ->
        val videoMap = (lib as? LibraryFeedState.Ready)?.videos?.associateBy { it.id }.orEmpty()
        progress.filter { !it.completed && it.positionMs > 2000L }
            .mapNotNull { wp ->
                val video = videoMap[wp.driveFileId] ?: if (lib is LibraryFeedState.Loading) {
                    DriveVideo(
                        id = wp.driveFileId,
                        rawName = wp.title,
                        title = wp.title,
                        mimeType = wp.mimeType,
                        sizeBytes = 0L,
                        thumbnailLink = wp.thumbnailLink,
                        durationMs = wp.durationMs,
                        width = 0,
                        height = 0,
                        modifiedTime = null,
                        parents = emptyList()
                    )
                } else null
                video?.let { ContinueWatchingEntry(it, wp) }
            }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = emptyList()
    )

    val myListVideos: StateFlow<List<DriveVideo>> = combine(
        libraryState,
        watchlistItems
    ) { lib, saved ->
        val videoMap = (lib as? LibraryFeedState.Ready)?.videos?.associateBy { it.id }.orEmpty()
        saved.map { item ->
            videoMap[item.driveFileId] ?: DriveVideo(
                id = item.driveFileId,
                rawName = item.title,
                title = item.title,
                mimeType = item.mimeType,
                sizeBytes = item.sizeBytes,
                thumbnailLink = item.thumbnailLink,
                durationMs = item.durationMs,
                width = 0,
                height = 0,
                modifiedTime = null,
                parents = emptyList()
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = emptyList()
    )

    fun selectProfile(profile: CineProfile) {
        _selectedProfileId.value = profile.id
    }

    fun switchProfile() {
        _detailVideo.value = null
        _selectedProfileId.value = null
    }

    fun createProfile(name: String, avatarIndex: Int, kidsMode: Boolean, autoSelect: Boolean = true) {
        viewModelScope.launch {
            watchRepository.createProfile(name, avatarIndex, kidsMode)
                .onSuccess { created ->
                    if (autoSelect) {
                        _selectedProfileId.value = created.id
                    }
                    _statusBanner.value = "Created profile \"${created.name}\""
                }
                .onFailure {
                    _statusBanner.value = it.localizedMessage ?: "Failed to create profile"
                }
        }
    }

    fun updateProfile(profileId: String, name: String, avatarIndex: Int, kidsMode: Boolean) {
        viewModelScope.launch {
            watchRepository.updateProfile(profileId, name, avatarIndex, kidsMode)
                .onSuccess { _statusBanner.value = "Updated profile" }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Failed to update profile" }
        }
    }

    fun deleteProfile(profileId: String) {
        viewModelScope.launch {
            if (_selectedProfileId.value == profileId) {
                _selectedProfileId.value = null
            }
            watchRepository.deleteProfile(profileId)
                .onSuccess { _statusBanner.value = "Deleted profile" }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Failed to delete profile" }
        }
    }

    fun connectDrive(context: Context) {
        viewModelScope.launch {
            _connectionState.value = DriveConnectionState.Checking
            when (val res = DriveAuthManager.authorizeDriveAccess(context)) {
                is DriveAuthResult.Authorized -> {
                    _connectionState.value = DriveConnectionState.Connected
                    loadLibraryAndRoot(context)
                }
                is DriveAuthResult.NeedsConsent -> {
                    _connectionState.value = DriveConnectionState.NeedsConsent(res.pendingIntent)
                }
                is DriveAuthResult.Error -> {
                    _connectionState.value = DriveConnectionState.Error(res.message)
                }
            }
        }
    }

    fun onConsentIntentResult(context: Context, intentData: Intent?) {
        viewModelScope.launch {
            when (val res = DriveAuthManager.handleAuthorizationResultIntent(context, intentData)) {
                is DriveAuthResult.Authorized -> {
                    _connectionState.value = DriveConnectionState.Connected
                    loadLibraryAndRoot(context)
                }
                is DriveAuthResult.Error -> {
                    _connectionState.value = DriveConnectionState.Error(res.message)
                }
                is DriveAuthResult.NeedsConsent -> {
                    _connectionState.value = DriveConnectionState.NeedsConsent(res.pendingIntent)
                }
            }
        }
    }

    suspend fun ensureFreshAccessToken(context: Context): String? {
        return when (val res = DriveAuthManager.authorizeDriveAccess(context)) {
            is DriveAuthResult.Authorized -> {
                _connectionState.value = DriveConnectionState.Connected
                res.accessToken
            }
            is DriveAuthResult.NeedsConsent -> {
                _connectionState.value = DriveConnectionState.NeedsConsent(res.pendingIntent)
                null
            }
            is DriveAuthResult.Error -> {
                _connectionState.value = DriveConnectionState.Error(res.message)
                null
            }
        }
    }

    fun refreshLibrary(context: Context) {
        viewModelScope.launch {
            loadLibraryAndRoot(context)
        }
    }

    private suspend fun loadLibraryAndRoot(context: Context) {
        _libraryState.value = LibraryFeedState.Loading
        val result = driveRepository.fetchTargetFolderVideos()
        result.fold(
            onSuccess = { videos ->
                _libraryState.value = LibraryFeedState.Ready(videos)
                loadFolder(_folderStack.value.last().id, context)
            },
            onFailure = { error ->
                if (error is DriveAuthExpiredException) {
                    val refreshed = ensureFreshAccessToken(context)
                    if (refreshed != null) {
                        val retry = driveRepository.fetchTargetFolderVideos()
                        retry.fold(
                            onSuccess = { videos ->
                                _libraryState.value = LibraryFeedState.Ready(videos)
                                loadFolder(_folderStack.value.last().id, context)
                            },
                            onFailure = { retryErr ->
                                _libraryState.value = LibraryFeedState.Error(
                                    retryErr.localizedMessage ?: "Failed to load folder videos"
                                )
                            }
                        )
                    } else {
                        _libraryState.value = LibraryFeedState.Error("Google Drive authorization required")
                    }
                } else {
                    _libraryState.value = LibraryFeedState.Error(
                        error.localizedMessage ?: "Unable to fetch videos from the Drive folder"
                    )
                }
            }
        )
    }

    fun openFolder(folder: DriveFolder, context: Context) {
        val updated = _folderStack.value + FolderBreadcrumb(folder.id, folder.name)
        _folderStack.value = updated
        viewModelScope.launch { loadFolder(folder.id, context) }
    }

    fun navigateToBreadcrumb(index: Int, context: Context) {
        val stack = _folderStack.value
        if (index < 0 || index >= stack.size) return
        _folderStack.value = stack.take(index + 1)
        viewModelScope.launch { loadFolder(stack[index].id, context) }
    }

    fun navigateFolderUp(context: Context): Boolean {
        val stack = _folderStack.value
        if (stack.size <= 1) return false
        val newStack = stack.dropLast(1)
        _folderStack.value = newStack
        viewModelScope.launch { loadFolder(newStack.last().id, context) }
        return true
    }

    private suspend fun loadFolder(folderId: String, context: Context) {
        _folderBrowserState.value = FolderBrowserState.Loading
        driveRepository.fetchFolderContents(folderId).fold(
            onSuccess = { contents ->
                _folderBrowserState.value = FolderBrowserState.Ready(contents)
            },
            onFailure = { err ->
                if (err is DriveAuthExpiredException) {
                    if (ensureFreshAccessToken(context) != null) {
                        driveRepository.fetchFolderContents(folderId).fold(
                            onSuccess = { _folderBrowserState.value = FolderBrowserState.Ready(it) },
                            onFailure = { retryErr ->
                                _folderBrowserState.value = FolderBrowserState.Error(
                                    retryErr.localizedMessage ?: "Failed to load folder"
                                )
                            }
                        )
                    }
                } else {
                    _folderBrowserState.value = FolderBrowserState.Error(
                        err.localizedMessage ?: "Failed to load folder"
                    )
                }
            }
        )
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectFilter(filter: VideoFilter) {
        _selectedFilter.value = filter
    }

    fun showVideoDetails(video: DriveVideo?) {
        _detailVideo.value = video
    }

    fun toggleWatchlist(video: DriveVideo) {
        val profileId = _selectedProfileId.value ?: return
        viewModelScope.launch {
            val currentlySaved = watchlistIds.value.contains(video.id)
            watchRepository.setWatchlistStatus(profileId, video, !currentlySaved)
                .onSuccess {
                    _statusBanner.value = if (!currentlySaved) {
                        "Added \"${video.title}\" to My List"
                    } else {
                        "Removed from My List"
                    }
                }
                .onFailure {
                    _statusBanner.value = "Could not update My List"
                }
        }
    }

    fun savePlaybackProgress(video: DriveVideo, positionMs: Long, durationMs: Long) {
        val profileId = _selectedProfileId.value ?: return
        viewModelScope.launch {
            watchRepository.saveWatchProgress(profileId, video, positionMs, durationMs)
        }
    }

    fun removeFromContinueWatching(videoId: String) {
        val profileId = _selectedProfileId.value ?: return
        viewModelScope.launch {
            watchRepository.removeWatchProgress(profileId, videoId)
        }
    }

    fun setDefaultSpeed(speed: Float) {
        viewModelScope.launch { prefsRepository.setDefaultSpeed(speed) }
    }

    fun setAutoPlayNext(enabled: Boolean) {
        viewModelScope.launch { prefsRepository.setAutoPlayNext(enabled) }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun findVideoById(videoId: String): DriveVideo? {
        val libVideos = (libraryState.value as? LibraryFeedState.Ready)?.videos.orEmpty()
        val folderVideos = (folderBrowserState.value as? FolderBrowserState.Ready)?.contents?.videos.orEmpty()
        val listVideos = myListVideos.value
        val continueVideos = continueWatchingEntries.value.map { it.video }
        return (libVideos + folderVideos + listVideos + continueVideos)
            .firstOrNull { it.id == videoId }
    }

    fun buildPlaybackQueueFor(video: DriveVideo): List<DriveVideo> {
        val folderVideos = (folderBrowserState.value as? FolderBrowserState.Ready)?.contents?.videos.orEmpty()
        val libVideos = (libraryState.value as? LibraryFeedState.Ready)?.videos.orEmpty()
        val sourceList = if (folderVideos.any { it.id == video.id }) folderVideos else libVideos
        val rest = sourceList.filter { it.id != video.id }
        return listOf(video) + rest
    }

    private companion object {
        const val TAG = "CineDriveVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
