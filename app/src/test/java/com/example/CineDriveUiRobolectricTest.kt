package com.example

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.runtime.LaunchedEffect
import androidx.test.core.app.ApplicationProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.data.model.CineProfile
import com.example.data.model.DriveVideo
import com.example.data.model.SeriesGroup
import com.example.data.model.SeriesGrouping
import com.example.data.model.CatalogEntry
import com.example.data.model.ServerConfig
import com.example.data.model.cleanVideoTitle
import com.example.data.prefs.PlayerPreferences
import com.example.ui.DriveConnectionState
import com.example.ui.LibraryFeedState
import com.example.ui.ProfilesUiState
import com.example.ui.components.SeriesEpisodesBottomSheet
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MyListScreen
import com.example.ui.screens.PlayerEngineController
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.ProfileSelectionScreen
import com.example.ui.screens.VideoEngineSlotCallbacks
import com.example.ui.screens.prefersSoftwareFfmpegEngine
import com.example.ui.screens.shouldRetryWithSoftwareFfmpeg
import com.example.ui.theme.CineDriveTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CineDriveUiRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun sampleMp4(id: String = "v1", title: String = "Dune Part Two") = DriveVideo(
        id = id,
        rawName = "$title.mp4",
        title = title,
        mimeType = "video/mp4",
        sizeBytes = 1_800_000_000L,
        thumbnailLink = null,
        durationMs = 7_200_000L,
        width = 1920,
        height = 1080,
        modifiedTime = "2026-12-01T10:00:00Z",
        parents = emptyList()
    )

    private fun sampleMkv(id: String = "v2", title: String = "Blade Runner 1080p") = DriveVideo(
        id = id,
        rawName = "$title.mkv",
        title = title,
        mimeType = "video/x-matroska",
        sizeBytes = 2_400_000_000L,
        thumbnailLink = null,
        durationMs = 7_200_000L,
        width = 1920,
        height = 1080,
        modifiedTime = "2026-12-01T10:00:00Z",
        parents = emptyList()
    )

    @Test
    fun `profile selection renders profiles selects one and creates a new kids profile`() {
        var selected: CineProfile? = null
        var createdTuple: Triple<String, Int, Boolean>? = null
        val profiles = listOf(
            CineProfile(id = "p1", name = "Sayantan", avatarIndex = 0L, kidsMode = false),
            CineProfile(id = "p2", name = "Guest", avatarIndex = 1L, kidsMode = false)
        )

        composeTestRule.setContent {
            CineDriveTheme {
                ProfileSelectionScreen(
                    profilesState = ProfilesUiState.Ready(profiles),
                    userEmail = "viewer@example.com",
                    onSelectProfile = { selected = it },
                    onCreateProfile = { name, avatar, kids ->
                        createdTuple = Triple(name, avatar, kids)
                    },
                    onUpdateProfile = { _, _, _, _ -> },
                    onDeleteProfile = {},
                    onSignOut = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Who's Watching?").assertIsDisplayed()
        composeTestRule.onNodeWithTag("profile_tile_p1").performClick()
        composeTestRule.waitForIdle()
        assertEquals("p1", selected?.id)

        composeTestRule.onNodeWithTag("profiles_grid")
            .performScrollToNode(hasTestTag("add_profile_tile"))
        composeTestRule.onNodeWithTag("add_profile_tile").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("profile_name_input").performTextInput("Family Kids")
        composeTestRule.onNodeWithTag("avatar_color_2").performClick()
        composeTestRule.onNodeWithTag("kids_mode_switch").performClick()
        composeTestRule.onNodeWithTag("save_profile_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals(Triple("Family Kids", 2, true), createdTuple)
    }

    @Test
    fun `player screen controls auto fallback mkv routing lock unlock and error recovery work cleanly`() {
        val v1 = sampleMp4(id = "mp4_1", title = "Dune Part Two")
        val v2 = sampleMkv(id = "mkv_2", title = "Arrival")
        var backCalled = false
        var savedCount = 0
        var lastSetSpeed = 1.0f
        var latestSlot: VideoEngineSlotCallbacks? = null

        val fakeController = object : PlayerEngineController {
            var posMs = 12_000L
            var playing = true
            override fun play() { playing = true }
            override fun pause() { playing = false }
            override fun seekTo(positionMs: Long) { posMs = positionMs }
            override fun setSpeed(speed: Float) { lastSetSpeed = speed }
            override fun retryPrepare() {}
            override fun currentPositionMs(): Long = posMs
            override fun durationMs(): Long = 7_200_000L
            override fun isPlaying(): Boolean = playing
        }

        composeTestRule.setContent {
            CineDriveTheme {
                PlayerScreen(
                    queue = listOf(v1, v2),
                    initialStartPositionMs = 12_000L,
                    defaultSpeed = 1.0f,
                    autoPlayNext = true,
                    onRefreshAuthToken = { "mock_token" },
                    onSaveProgress = { _, _, _ -> savedCount++ },
                    onBack = { backCalled = true },
                    videoSurfaceOverride = { slot ->
                        latestSlot = slot
                        LaunchedEffect(slot.video.id, slot.preferSoftwareFfmpeg) {
                            slot.onControllerReady(fakeController)
                            slot.onBufferingChanged(false)
                            slot.onPlayingChanged(true)
                            slot.onPositionUpdate(slot.startPositionMs, 7_200_000L, slot.startPositionMs + 30_000L)
                        }
                    }
                )
            }
        }
        composeTestRule.waitForIdle()

        // MP4 starts in Auto (hardware-first with automatic FFmpeg support)
        composeTestRule.onNodeWithTag("video_player_root").assertIsDisplayed()
        composeTestRule.onNodeWithText("Dune Part Two").assertIsDisplayed()
        composeTestRule.onNodeWithTag("player_engine_button").assertTextContains("Auto")

        // Cycle aspect ratio Fit -> Zoom
        composeTestRule.onNodeWithTag("player_aspect_button").assertTextContains("Fit")
        composeTestRule.onNodeWithTag("player_aspect_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("player_aspect_button").assertTextContains("Zoom")

        // Switch playback speed
        composeTestRule.onNodeWithTag("player_speed_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("1.5x").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1.5f, lastSetSpeed)

        // Simulate automatic fallback from Auto to FFmpeg priority at 42s
        composeTestRule.runOnUiThread {
            latestSlot?.onRequestSoftwareFfmpeg(42_000L)
        }
        composeTestRule.waitForIdle()
        assertTrue(latestSlot?.preferSoftwareFfmpeg == true)
        assertEquals(42_000L, latestSlot?.startPositionMs)
        composeTestRule.onNodeWithTag("player_engine_button").assertTextContains("FFmpeg")

        // Lock then unlock player controls
        composeTestRule.onNodeWithTag("player_lock_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("player_unlock_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("player_unlock_button").performClick()
        composeTestRule.waitForIdle()

        // Advance to MKV video in queue -> starts directly in FFmpeg priority mode
        composeTestRule.onNodeWithTag("player_next_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Arrival").assertIsDisplayed()
        composeTestRule.onNodeWithTag("player_engine_button").assertTextContains("FFmpeg")

        // Manual switch back to Auto and verify error overlay offers FFmpeg Mode button
        composeTestRule.onNodeWithTag("player_engine_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("player_engine_button").assertTextContains("Auto")

        composeTestRule.runOnUiThread {
            latestSlot?.onError("Simulated codec failure")
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Streaming Error").assertIsDisplayed()
        composeTestRule.onNodeWithText("FFmpeg Mode").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("player_engine_button").assertTextContains("FFmpeg")

        // Exit player and verify progress saved
        composeTestRule.onNodeWithTag("player_back_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(backCalled)
        assertTrue(savedCount >= 1)
    }

    @Test
    fun `prefersSoftwareFfmpegEngine routes mkv to FFmpeg and mp4 to Auto`() {
        assertTrue(sampleMkv().prefersSoftwareFfmpegEngine())
        assertFalse(sampleMp4().prefersSoftwareFfmpegEngine())
    }

    @OptIn(UnstableApi::class)
    @Test
    fun `shouldRetryWithSoftwareFfmpeg triggers on decoder and container errors but not HTTP errors`() {
        val decoderEx = PlaybackException(
            "Decoder init failed",
            null,
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED
        )
        val audioEx = PlaybackException(
            "Audio init failed",
            null,
            PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED
        )
        val mkvEx = PlaybackException(
            "Container unsupported",
            null,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED
        )
        val httpEx = PlaybackException(
            "Drive returned 403",
            HttpDataSource.InvalidResponseCodeException(
                403,
                "Forbidden",
                null,
                emptyMap(),
                DataSpec(Uri.EMPTY),
                ByteArray(0)
            ),
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS
        )

        assertTrue(shouldRetryWithSoftwareFfmpeg(decoderEx))
        assertTrue(shouldRetryWithSoftwareFfmpeg(audioEx))
        assertTrue(shouldRetryWithSoftwareFfmpeg(mkvEx))
        assertFalse(shouldRetryWithSoftwareFfmpeg(httpEx))
    }

    @Test
    fun `auth screen surfaces cancellation error and reveals classic google sign in fallback`() {
        composeTestRule.setContent {
            CineDriveTheme {
                AuthScreen(
                    onAuthSuccess = {},
                    signInOverride = {
                        Result.failure(GetCredentialCancellationException("Activity is cancelled by the user."))
                    }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("google_sign_in_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("google_sign_in_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("auth_error_banner").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("classic_google_sign_in_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `home screen renders shared server stock immediately for other email accounts before drive consent`() {
        val v1 = sampleMp4(id = "srv_1", title = "Server Stock Movie")
        val v2 = sampleMkv(id = "srv_2", title = "Server Stock 4K")
        var grantClicked = false

        val dummyIntent = PendingIntent.getActivity(
            ApplicationProvider.getApplicationContext(),
            0,
            Intent(),
            PendingIntent.FLAG_IMMUTABLE
        )

        composeTestRule.setContent {
            CineDriveTheme {
                HomeScreen(
                    activeProfile = CineProfile(id = "p1", name = "Friend Phone", avatarIndex = 1L, kidsMode = false),
                    connectionState = DriveConnectionState.NeedsConsent(dummyIntent),
                    libraryState = LibraryFeedState.Ready(listOf(v1, v2)),
                    continueWatching = emptyList(),
                    myListVideos = emptyList(),
                    watchlistIds = emptySet(),
                    progressMap = emptyMap(),
                    isUsingSharedServer = true,
                    isServerAdmin = false,
                    isServerSyncing = false,
                    onSwitchProfile = {},
                    onGrantDriveAccess = { grantClicked = true },
                    onRetryConnect = {},
                    onRefreshLibrary = {},
                    onPlayVideo = { _, _ -> },
                    onOpenDetails = {},
                    onToggleWatchlist = {},
                    onDismissContinueWatching = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("hero_banner_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("Server Stock Movie").assertIsDisplayed()
        composeTestRule.onNodeWithTag("playback_access_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("banner_allow_playback_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(grantClicked)
    }

    @Test
    fun `my list screen shows folder-locked server sync and share controls for server owner`() {
        var syncClicked = false
        var makeStreamableClicked = false

        composeTestRule.setContent {
            CineDriveTheme {
                MyListScreen(
                    activeProfile = CineProfile(id = "p_host", name = "Host", avatarIndex = 0L, kidsMode = false),
                    userEmail = "sayantanb2000@gmail.com",
                    userDisplayName = "Sayantan",
                    connectionState = DriveConnectionState.Connected,
                    isServerAdmin = true,
                    serverConfig = ServerConfig(
                        id = "main",
                        serverName = "CineDrive Server",
                        rootFolderId = com.example.data.drive.DriveRepository.TARGET_FOLDER_ID,
                        rootFolderName = "Cinema Library",
                        scanAllDrive = false,
                        videoCount = 12L,
                        streamableCount = 4L
                    ),
                    isServerSyncing = false,
                    isMakingStreamable = false,
                    myListVideos = emptyList(),
                    progressMap = emptyMap(),
                    playerPrefs = PlayerPreferences(),
                    onSwitchProfile = {},
                    onSyncServerNow = { syncClicked = true },
                    onMakeAllStreamable = { makeStreamableClicked = true },
                    onGrantDriveAccess = {},
                    onSetDefaultSpeed = {},
                    onSetAutoPlayNext = {},
                    onOpenDetails = {},
                    onPlayVideo = { _, _ -> },
                    onSignOut = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("my_list_screen")
            .performScrollToNode(hasTestTag("drive_server_card"))
        composeTestRule.onNodeWithTag("drive_server_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("12 videos in stock • 4 ready for other phones (Cinema Library)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Locked to folder ID: ${com.example.data.drive.DriveRepository.TARGET_FOLDER_ID}")
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("All My Drive").assertDoesNotExist()

        composeTestRule.onNodeWithTag("sync_server_button").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("make_streamable_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertTrue(syncClicked)
        assertTrue(makeStreamableClicked)
    }

    @Test
    fun `home screen groups Panchayat episodes into single series card and opens ordered episode list`() {
        val ep3 = DriveVideo(
            id = "p_ep3",
            rawName = "Panchayat.S01E03.1080p.mkv",
            title = cleanVideoTitle("Panchayat.S01E03.1080p.mkv"),
            mimeType = "video/x-matroska",
            sizeBytes = 600_000_000L,
            thumbnailLink = null,
            durationMs = 1_900_000L,
            width = 1920,
            height = 1080,
            modifiedTime = "2026-12-12T10:00:00Z",
            parents = emptyList(),
            folderName = "Panchayat"
        )
        val ep1 = ep3.copy(
            id = "p_ep1",
            rawName = "Panchayat.S01E01.1080p.mkv",
            title = cleanVideoTitle("Panchayat.S01E01.1080p.mkv"),
            modifiedTime = "2026-12-10T10:00:00Z"
        )
        val ep2 = ep3.copy(
            id = "p_ep2",
            rawName = "Panchayat.S01E02.1080p.mkv",
            title = cleanVideoTitle("Panchayat.S01E02.1080p.mkv"),
            modifiedTime = "2026-12-11T10:00:00Z"
        )
        val standalone = sampleMp4(id = "mov_solo", title = "Dune Part Two")
        val allVideos = listOf(standalone, ep3, ep1, ep2)
        val entries = SeriesGrouping.groupCatalog(allVideos)
        var openedSeries: SeriesGroup? = null

        composeTestRule.setContent {
            CineDriveTheme {
                HomeScreen(
                    activeProfile = CineProfile(id = "p1", name = "Viewer", avatarIndex = 0L, kidsMode = false),
                    connectionState = DriveConnectionState.Connected,
                    libraryState = LibraryFeedState.Ready(allVideos),
                    continueWatching = emptyList(),
                    myListVideos = emptyList(),
                    watchlistIds = emptySet(),
                    progressMap = emptyMap(),
                    isUsingSharedServer = true,
                    isServerAdmin = false,
                    isServerSyncing = false,
                    onSwitchProfile = {},
                    onGrantDriveAccess = {},
                    onRetryConnect = {},
                    onRefreshLibrary = {},
                    onPlayVideo = { _, _ -> },
                    onOpenDetails = {},
                    onToggleWatchlist = {},
                    onDismissContinueWatching = {},
                    catalogEntries = entries,
                    onOpenSeries = { openedSeries = it }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("home_catalog_list")
            .performScrollToNode(hasTestTag("series_card_panchayat"))
        composeTestRule.onNodeWithTag("series_card_panchayat").assertIsDisplayed()
        composeTestRule.onNodeWithTag("series_card_panchayat").performClick()
        composeTestRule.waitForIdle()

        assertEquals("Panchayat", openedSeries?.title)
        assertEquals(listOf(1, 2, 3), openedSeries?.episodes?.map { it.episodeNumber })
    }

    @Test
    fun `series episodes sheet lists Panchayat episodes 1 2 3 in order and plays selected episode`() {
        val ep3 = DriveVideo(
            id = "p_ep3",
            rawName = "Panchayat.S01E03.1080p.mkv",
            title = cleanVideoTitle("Panchayat.S01E03.1080p.mkv"),
            mimeType = "video/x-matroska",
            sizeBytes = 600_000_000L,
            thumbnailLink = null,
            durationMs = 1_900_000L,
            width = 1920,
            height = 1080,
            modifiedTime = "2026-12-12T10:00:00Z",
            parents = emptyList()
        )
        val ep1 = ep3.copy(id = "p_ep1", rawName = "Panchayat.S01E01.1080p.mkv", title = cleanVideoTitle("Panchayat.S01E01.1080p.mkv"))
        val ep2 = ep3.copy(id = "p_ep2", rawName = "Panchayat.S01E02.1080p.mkv", title = cleanVideoTitle("Panchayat.S01E02.1080p.mkv"))
        val panchayatGroup = (SeriesGrouping.groupCatalog(listOf(ep3, ep2, ep1)).single() as CatalogEntry.Series).group

        var playedVideoId: String? = null
        composeTestRule.setContent {
            CineDriveTheme {
                SeriesEpisodesBottomSheet(
                    series = panchayatGroup,
                    progressMap = emptyMap(),
                    onDismiss = {},
                    onPlayEpisode = { video, _ -> playedVideoId = video.id }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("series_episodes_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithTag("series_episodes_list")
            .performScrollToNode(hasTestTag("episode_row_p_ep1"))
        composeTestRule.onNodeWithTag("episode_row_p_ep1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("series_episodes_list")
            .performScrollToNode(hasTestTag("episode_row_p_ep3"))
        composeTestRule.onNodeWithTag("episode_row_p_ep3").assertIsDisplayed()
        composeTestRule.onNodeWithTag("series_episodes_list")
            .performScrollToNode(hasTestTag("episode_row_p_ep2"))
        composeTestRule.onNodeWithTag("episode_row_p_ep2").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertEquals("p_ep2", playedVideoId)
    }
}
