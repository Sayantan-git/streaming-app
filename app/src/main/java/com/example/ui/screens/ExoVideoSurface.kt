package com.example.ui.screens

import android.media.MediaCodec
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.UnrecognizedInputFormatException
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.ui.PlayerView
import com.example.CineDriveApp
import com.example.R
import com.example.data.auth.DriveTokenStore
import com.example.data.model.DriveVideo
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

interface PlayerEngineController {
    fun play()
    fun pause()
    fun seekTo(positionMs: Long)
    fun setSpeed(speed: Float)
    fun retryPrepare()
    fun currentPositionMs(): Long
    fun durationMs(): Long
    fun isPlaying(): Boolean
}

@OptIn(UnstableApi::class)
fun shouldRetryWithSoftwareFfmpeg(error: PlaybackException): Boolean {
    val causes = generateSequence<Throwable>(error) { it.cause }.toList()
    if (causes.any { it is HttpDataSource.InvalidResponseCodeException }) {
        return false
    }
    if (causes.any { it is MediaCodec.CodecException || it is UnrecognizedInputFormatException }) {
        return true
    }
    return when (error.errorCode) {
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
        PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED,
        PlaybackException.ERROR_CODE_VIDEO_FRAME_PROCESSOR_INIT_FAILED,
        PlaybackException.ERROR_CODE_VIDEO_FRAME_PROCESSING_FAILED -> true
        else -> false
    }
}

@OptIn(UnstableApi::class)
@Composable
fun ExoVideoSurface(
    video: DriveVideo,
    preferSoftwareFfmpeg: Boolean,
    startPositionMs: Long,
    playbackSpeed: Float,
    resizeMode: Int,
    onRefreshAuthToken: suspend () -> String?,
    onControllerReady: (PlayerEngineController) -> Unit,
    onPlayingChanged: (Boolean) -> Unit,
    onBufferingChanged: (Boolean) -> Unit,
    onPositionUpdate: (positionMs: Long, durationMs: Long, bufferedMs: Long) -> Unit,
    onEnded: () -> Unit,
    onRequestSoftwareFfmpeg: (resumePositionMs: Long) -> Unit,
    onError: (String) -> Unit,
    onSaveProgress: (DriveVideo, Long, Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var hasRetriedAuth by remember(video.id, preferSoftwareFfmpeg) { mutableStateOf(false) }

    val latestRefreshAuth by rememberUpdatedState(onRefreshAuthToken)
    val latestSaveProgress by rememberUpdatedState(onSaveProgress)
    val latestPlayingChanged by rememberUpdatedState(onPlayingChanged)
    val latestBufferingChanged by rememberUpdatedState(onBufferingChanged)
    val latestPositionUpdate by rememberUpdatedState(onPositionUpdate)
    val latestEnded by rememberUpdatedState(onEnded)
    val latestRequestSoftwareFfmpeg by rememberUpdatedState(onRequestSoftwareFfmpeg)
    val latestError by rememberUpdatedState(onError)

    val exoPlayer = remember(context, preferSoftwareFfmpeg) {
        val app = context.applicationContext as CineDriveApp
        val upstreamDataSourceFactory = OkHttpDataSource.Factory(app.sharedOkHttpClient)
            .setUserAgent("CineDrive-Android/1.0")
        val cacheDataSourceFactory = CacheDataSource.Factory()
            .setCache(app.mediaCache)
            .setUpstreamDataSourceFactory(upstreamDataSourceFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        val extractorsFactory = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)

        val extensionMode = if (preferSoftwareFfmpeg) {
            DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
        } else {
            DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
        }
        val renderersFactory = NextRenderersFactory(context)
            .setExtensionRendererMode(extensionMode)
            .setEnableDecoderFallback(true)

        val trackSelector = DefaultTrackSelector(context).apply {
            parameters = buildUponParameters()
                .setExceedRendererCapabilitiesIfNecessary(false)
                .setExceedVideoConstraintsIfNecessary(false)
                .setExceedAudioConstraintsIfNecessary(false)
                .build()
        }
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 60_000, 1_500, 3_000)
            .setTargetBufferBytes(32 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        ExoPlayer.Builder(context, renderersFactory)
            .setTrackSelector(trackSelector)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(context, extractorsFactory)
                    .setDataSourceFactory(cacheDataSourceFactory)
            )
            .setLoadControl(loadControl)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true
            )
            .build()
    }

    LaunchedEffect(exoPlayer) {
        onControllerReady(
            object : PlayerEngineController {
                override fun play() {
                    exoPlayer.play()
                }
                override fun pause() {
                    exoPlayer.pause()
                }
                override fun seekTo(positionMs: Long) {
                    exoPlayer.seekTo(positionMs.coerceAtLeast(0L))
                }
                override fun setSpeed(speed: Float) {
                    exoPlayer.setPlaybackSpeed(speed)
                }
                override fun retryPrepare() {
                    hasRetriedAuth = false
                    scope.launch {
                        latestRefreshAuth()
                        exoPlayer.prepare()
                        exoPlayer.playWhenReady = true
                    }
                }
                override fun currentPositionMs(): Long = exoPlayer.currentPosition.coerceAtLeast(0L)
                override fun durationMs(): Long = exoPlayer.duration.coerceAtLeast(0L)
                override fun isPlaying(): Boolean = exoPlayer.isPlaying
            }
        )
    }

    DisposableEffect(exoPlayer, lifecycleOwner) {
        val playerListener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                latestPlayingChanged(playing)
                if (!playing && exoPlayer.currentPosition > 0L) {
                    latestSaveProgress(
                        video,
                        exoPlayer.currentPosition,
                        exoPlayer.duration.coerceAtLeast(video.durationMs)
                    )
                }
            }

            override fun onPlaybackStateChanged(state: Int) {
                latestBufferingChanged(state == Player.STATE_BUFFERING)
                if (state == Player.STATE_ENDED) {
                    val total = exoPlayer.duration.coerceAtLeast(video.durationMs)
                    latestSaveProgress(video, total, total)
                    latestEnded()
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                val videoGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }
                if (videoGroups.isNotEmpty() && videoGroups.none { it.isSelected }) {
                    val resumeAt = exoPlayer.currentPosition.coerceAtLeast(startPositionMs)
                    if (!preferSoftwareFfmpeg) {
                        exoPlayer.stop()
                        latestRequestSoftwareFfmpeg(resumeAt)
                    } else {
                        latestBufferingChanged(false)
                        latestError("No playable video decoder available for ${video.formatBadge}.")
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val causes = generateSequence<Throwable>(error) { it.cause }.toList()
                val httpEx = causes.filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()

                if (!preferSoftwareFfmpeg && shouldRetryWithSoftwareFfmpeg(error)) {
                    val resumeAt = exoPlayer.currentPosition.coerceAtLeast(startPositionMs)
                    exoPlayer.stop()
                    latestRequestSoftwareFfmpeg(resumeAt)
                    return
                }

                if (httpEx != null && (httpEx.responseCode == 401 || httpEx.responseCode == 403) && !hasRetriedAuth) {
                    hasRetriedAuth = true
                    val resumeAt = exoPlayer.currentPosition.coerceAtLeast(startPositionMs)
                    scope.launch {
                        val token = latestRefreshAuth()
                        if (!token.isNullOrBlank()) {
                            exoPlayer.seekTo(resumeAt)
                            exoPlayer.prepare()
                            exoPlayer.playWhenReady = true
                        } else {
                            latestBufferingChanged(false)
                            latestError("Google Drive authorization expired (HTTP ${httpEx.responseCode}). Please reconnect Drive.")
                        }
                    }
                } else if (httpEx != null && httpEx.responseCode == 416 && !hasRetriedAuth) {
                    hasRetriedAuth = true
                    runCatching {
                        (context.applicationContext as CineDriveApp).mediaCache.removeResource(video.streamUrl)
                    }
                    exoPlayer.seekTo(0L)
                    exoPlayer.prepare()
                    exoPlayer.playWhenReady = true
                } else {
                    val message = when {
                        httpEx != null -> {
                            val bodyPreview = runCatching {
                                httpEx.responseBody.decodeToString().take(180)
                            }.getOrNull().orEmpty()
                            when (httpEx.responseCode) {
                                403 -> "Google Drive denied streaming (HTTP 403). The owner may need to enable 'Anyone with the link' sharing or check quota."
                                404 -> "Video unavailable on Google Drive (HTTP 404). Make sure the server owner shared it as 'Anyone with the link (Viewer)'."
                                else -> "Drive HTTP ${httpEx.responseCode}${if (bodyPreview.isNotBlank()) ": $bodyPreview" else ""}"
                            }
                        }
                        else -> causes.lastOrNull()?.localizedMessage
                            ?: error.localizedMessage
                            ?: "Unable to stream this video."
                    }
                    latestBufferingChanged(false)
                    latestError(message)
                }
            }
        }

        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                latestSaveProgress(
                    video,
                    exoPlayer.currentPosition,
                    exoPlayer.duration.coerceAtLeast(video.durationMs)
                )
                exoPlayer.pause()
            }
        }

        exoPlayer.addListener(playerListener)
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        onDispose {
            latestSaveProgress(
                video,
                exoPlayer.currentPosition,
                exoPlayer.duration.coerceAtLeast(video.durationMs)
            )
            exoPlayer.removeListener(playerListener)
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            exoPlayer.release()
        }
    }

    LaunchedEffect(video.id, exoPlayer) {
        val startPos = startPositionMs.coerceAtLeast(0L)
        hasRetriedAuth = false
        latestBufferingChanged(true)
        if (DriveTokenStore.accessToken.value.isNullOrBlank()) {
            latestRefreshAuth()
        }
        val mediaItem = MediaItem.Builder()
            .setMediaId(video.id)
            .setUri(video.streamUrl)
            .build()
        exoPlayer.setMediaItem(mediaItem)
        if (startPos > 0L) {
            exoPlayer.seekTo(startPos)
        }
        exoPlayer.setPlaybackSpeed(playbackSpeed)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    LaunchedEffect(exoPlayer, video.id) {
        var ticks = 0
        while (true) {
            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
            val buffered = exoPlayer.bufferedPosition.coerceAtLeast(0L)
            val dur = exoPlayer.duration.takeIf { it > 0L } ?: video.durationMs
            latestPositionUpdate(pos, dur, buffered)
            ticks++
            if (ticks % 16 == 0 && exoPlayer.isPlaying && pos > 2000L) {
                latestSaveProgress(video, pos, dur)
            }
            delay(500L)
        }
    }

    AndroidView(
        factory = { ctx ->
            (LayoutInflater.from(ctx).inflate(R.layout.cinedrive_player_view, null) as PlayerView).apply {
                player = exoPlayer
                useController = false
                setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                this.resizeMode = resizeMode
                keepScreenOn = true
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
        },
        update = { playerView ->
            if (playerView.player !== exoPlayer) {
                playerView.player = exoPlayer
            }
            playerView.resizeMode = resizeMode
        },
        modifier = modifier
    )
}
