package com.example.ui.screens

import android.content.pm.ActivityInfo
import android.media.MediaCodec
import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.UnrecognizedInputFormatException
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.CineDriveApp
import com.example.R
import com.example.data.auth.DriveTokenStore
import com.example.data.auth.findActivity
import com.example.data.model.DriveVideo
import com.example.data.model.formatTimestamp
import com.example.ui.components.QualityBadge
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CardSurfaceHigh
import com.example.ui.theme.CineRed
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SoftSilver
import com.example.ui.theme.SubtleBorder
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    queue: List<DriveVideo>,
    initialStartPositionMs: Long,
    defaultSpeed: Float,
    autoPlayNext: Boolean,
    onRefreshAuthToken: suspend () -> String?,
    onSaveProgress: (DriveVideo, Long, Long) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var currentIndex by remember { mutableIntStateOf(0) }
    val currentVideo = queue.getOrNull(currentIndex) ?: return
    val nextVideo = queue.getOrNull(currentIndex + 1)

    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var currentPosMs by remember { mutableLongStateOf(initialStartPositionMs.coerceAtLeast(0L)) }
    var durationMs by remember { mutableLongStateOf(currentVideo.durationMs.coerceAtLeast(0L)) }
    var bufferedPosMs by remember { mutableLongStateOf(0L) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPositionMs by remember { mutableLongStateOf(0L) }

    var showControls by remember { mutableStateOf(true) }
    var isLocked by remember { mutableStateOf(false) }
    var isLandscape by remember { mutableStateOf(false) }
    var playbackSpeed by remember { mutableFloatStateOf(defaultSpeed) }
    var showSpeedMenu by remember { mutableStateOf(false) }
    var resizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var seekFeedbackText by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showUpNextCountdown by remember { mutableStateOf(false) }
    var upNextSeconds by remember { mutableIntStateOf(5) }
    var hasRetriedAuth by remember { mutableStateOf(false) }
    var preferSoftwareDecoder by remember(currentIndex, currentVideo.id) { mutableStateOf(false) }
    var resumePositionAfterRebuildMs by remember(currentIndex, currentVideo.id) {
        mutableLongStateOf(if (currentIndex == 0) initialStartPositionMs.coerceAtLeast(0L) else 0L)
    }

    val latestSaveProgress by rememberUpdatedState(onSaveProgress)
    val latestRefreshAuth by rememberUpdatedState(onRefreshAuthToken)

    // Build ExoPlayer with TextureView-friendly RenderersFactory (decoder fallback + software retry on Error 0xe)
    val exoPlayer = remember(context, preferSoftwareDecoder) {
        val app = context.applicationContext as CineDriveApp
        val upstreamDataSourceFactory = OkHttpDataSource.Factory(app.sharedOkHttpClient)
            .setUserAgent("CineDrive-Android/1.0")
        val cacheDataSourceFactory = CacheDataSource.Factory()
            .setCache(app.mediaCache)
            .setUpstreamDataSourceFactory(upstreamDataSourceFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        val extractorsFactory = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
        val codecSelector = MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
            val defaults = MediaCodecSelector.DEFAULT.getDecoderInfos(
                mimeType,
                requiresSecureDecoder,
                requiresTunnelingDecoder
            )
            if (preferSoftwareDecoder) {
                defaults.sortedByDescending { info ->
                    val isSw = info.softwareOnly ||
                        !info.hardwareAccelerated ||
                        info.name.startsWith("c2.android.", ignoreCase = true) ||
                        info.name.startsWith("OMX.google.", ignoreCase = true)
                    if (isSw) 1 else 0
                }
            } else {
                defaults
            }
        }
        val renderersFactory = DefaultRenderersFactory(context)
            .setEnableDecoderFallback(true)
            .setMediaCodecSelector(codecSelector)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                15_000, // minBufferMs
                60_000, // maxBufferMs
                1_500,  // bufferForPlaybackMs (fast initial start)
                3_000   // bufferForPlaybackAfterRebufferMs
            )
            .setTargetBufferBytes(32 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
        ExoPlayer.Builder(context, renderersFactory)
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

    // Prepare media whenever video or decoder preference changes
    LaunchedEffect(currentIndex, currentVideo.id, exoPlayer) {
        val startPos = resumePositionAfterRebuildMs
        currentPosMs = startPos
        durationMs = currentVideo.durationMs.coerceAtLeast(0L)
        errorMessage = null
        showUpNextCountdown = false
        hasRetriedAuth = false
        if (DriveTokenStore.accessToken.value.isNullOrBlank()) {
            latestRefreshAuth()
        }
        val mediaItem = MediaItem.Builder()
            .setMediaId(currentVideo.id)
            .setUri(currentVideo.streamUrl)
            .build()
        exoPlayer.setMediaItem(mediaItem)
        if (startPos > 0L) {
            exoPlayer.seekTo(startPos)
        }
        exoPlayer.setPlaybackSpeed(playbackSpeed)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    // Immersive system bars & keep screen on
    DisposableEffect(view) {
        val activity = context.findActivity()
        val window = activity?.window
        if (window != null) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            val controller = WindowCompat.getInsetsController(window, view)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (window != null) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                WindowCompat.getInsetsController(window, view).show(WindowInsetsCompat.Type.systemBars())
            }
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Toggle landscape orientation
    LaunchedEffect(isLandscape) {
        val activity = context.findActivity()
        activity?.requestedOrientation = if (isLandscape) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Player listener & lifecycle cleanup
    DisposableEffect(exoPlayer, lifecycleOwner) {
        val playerListener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (!playing && exoPlayer.currentPosition > 0L) {
                    latestSaveProgress(
                        currentVideo,
                        exoPlayer.currentPosition,
                        exoPlayer.duration.coerceAtLeast(currentVideo.durationMs)
                    )
                }
            }

            override fun onPlaybackStateChanged(state: Int) {
                isBuffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) {
                    val d = exoPlayer.duration
                    if (d > 0L) durationMs = d
                    errorMessage = null
                } else if (state == Player.STATE_ENDED) {
                    val total = exoPlayer.duration.coerceAtLeast(currentVideo.durationMs)
                    latestSaveProgress(currentVideo, total, total)
                    if (autoPlayNext && nextVideo != null) {
                        upNextSeconds = 5
                        showUpNextCountdown = true
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val causes = generateSequence<Throwable>(error) { it.cause }.toList()
                val httpEx = causes.filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()
                val formatEx = causes.filterIsInstance<UnrecognizedInputFormatException>().firstOrNull()
                val isDecoderError = causes.any { it is MediaCodec.CodecException } ||
                    error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED

                if (isDecoderError && !preferSoftwareDecoder) {
                    resumePositionAfterRebuildMs = exoPlayer.currentPosition.coerceAtLeast(currentPosMs)
                    preferSoftwareDecoder = true
                    return
                }

                if (httpEx != null && (httpEx.responseCode == 401 || httpEx.responseCode == 403) && !hasRetriedAuth) {
                    hasRetriedAuth = true
                    val resumeAt = exoPlayer.currentPosition.coerceAtLeast(currentPosMs)
                    scope.launch {
                        val token = latestRefreshAuth()
                        if (!token.isNullOrBlank()) {
                            exoPlayer.seekTo(resumeAt)
                            exoPlayer.prepare()
                            exoPlayer.playWhenReady = true
                        } else {
                            errorMessage = "Google Drive authorization expired (HTTP ${httpEx.responseCode}). Please reconnect Drive."
                        }
                    }
                } else if (httpEx != null && httpEx.responseCode == 416 && !hasRetriedAuth) {
                    hasRetriedAuth = true
                    runCatching {
                        (context.applicationContext as CineDriveApp).mediaCache.removeResource(currentVideo.streamUrl)
                    }
                    exoPlayer.seekTo(0L)
                    exoPlayer.prepare()
                    exoPlayer.playWhenReady = true
                } else {
                    errorMessage = when {
                        httpEx != null -> {
                            val bodyPreview = runCatching {
                                httpEx.responseBody.decodeToString().take(180)
                            }.getOrNull().orEmpty()
                            when (httpEx.responseCode) {
                                403 -> "Google Drive denied download (HTTP 403). The file owner may have disabled downloads or reached a quota."
                                404 -> "Video file not found on Google Drive (HTTP 404)."
                                else -> "Drive HTTP ${httpEx.responseCode}${if (bodyPreview.isNotBlank()) ": $bodyPreview" else ""}"
                            }
                        }
                        formatEx != null -> "Unsupported video format or non-media response (${currentVideo.formatBadge})."
                        isDecoderError -> "Device video decoder could not play this ${currentVideo.qualityBadge} ${currentVideo.formatBadge} stream."
                        else -> causes.lastOrNull()?.localizedMessage
                            ?: error.localizedMessage
                            ?: "Unable to stream this video."
                    }
                    isBuffering = false
                }
            }
        }

        val lifecycleObserver = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    latestSaveProgress(
                        currentVideo,
                        exoPlayer.currentPosition,
                        exoPlayer.duration.coerceAtLeast(currentVideo.durationMs)
                    )
                    exoPlayer.pause()
                }
                else -> Unit
            }
        }

        exoPlayer.addListener(playerListener)
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        onDispose {
            latestSaveProgress(
                currentVideo,
                exoPlayer.currentPosition,
                exoPlayer.duration.coerceAtLeast(currentVideo.durationMs)
            )
            exoPlayer.removeListener(playerListener)
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            exoPlayer.release()
        }
    }

    // Periodic position polling + 8s Firestore progress checkpoint
    LaunchedEffect(exoPlayer, currentVideo.id) {
        var ticks = 0
        while (true) {
            if (!isScrubbing) {
                currentPosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            }
            bufferedPosMs = exoPlayer.bufferedPosition.coerceAtLeast(0L)
            val d = exoPlayer.duration
            if (d > 0L) durationMs = d

            ticks++
            if (ticks % 16 == 0 && exoPlayer.isPlaying && currentPosMs > 2000L) {
                latestSaveProgress(currentVideo, currentPosMs, durationMs)
            }
            delay(500L)
        }
    }

    // Auto-hide controls while playing
    LaunchedEffect(showControls, isPlaying, isLocked, showSpeedMenu) {
        if (showControls && isPlaying && !isLocked && !showSpeedMenu) {
            delay(3500L)
            showControls = false
        }
    }

    // Seek feedback badge auto-dismiss
    LaunchedEffect(seekFeedbackText) {
        if (seekFeedbackText != null) {
            delay(900L)
            seekFeedbackText = null
        }
    }

    // Up Next countdown
    LaunchedEffect(showUpNextCountdown) {
        if (showUpNextCountdown) {
            while (upNextSeconds > 0 && showUpNextCountdown) {
                delay(1000L)
                upNextSeconds--
            }
            if (showUpNextCountdown && nextVideo != null) {
                showUpNextCountdown = false
                currentIndex++
            }
        }
    }

    val exitPlayer: () -> Unit = {
        latestSaveProgress(
            currentVideo,
            exoPlayer.currentPosition,
            exoPlayer.duration.coerceAtLeast(currentVideo.durationMs)
        )
        onBack()
    }

    BackHandler(onBack = exitPlayer)

    val controlInsets = WindowInsets.displayCutout.union(WindowInsets.systemGestures)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(isLocked) {
                detectTapGestures(
                    onTap = { showControls = !showControls },
                    onDoubleTap = { offset ->
                        if (!isLocked) {
                            val halfWidth = size.width / 2f
                            if (offset.x < halfWidth) {
                                val target = (exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)
                                exoPlayer.seekTo(target)
                                currentPosMs = target
                                seekFeedbackText = "-10s"
                            } else {
                                val maxDur = exoPlayer.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
                                val target = (exoPlayer.currentPosition + 10_000L).coerceAtMost(maxDur)
                                exoPlayer.seekTo(target)
                                currentPosMs = target
                                seekFeedbackText = "+10s"
                            }
                        }
                    }
                )
            }
            .testTag("video_player_root")
    ) {
        AndroidView(
            factory = { ctx ->
                (LayoutInflater.from(ctx).inflate(R.layout.cinedrive_player_view, null) as PlayerView).apply {
                    player = exoPlayer
                    useController = false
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
            modifier = Modifier.fillMaxSize()
        )

        // Buffering spinner with status pill
        if (isBuffering && errorMessage == null) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator(
                    color = CineRed,
                    strokeWidth = 3.5.dp,
                    modifier = Modifier.size(52.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = ObsidianBlack.copy(alpha = 0.78f),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, SubtleBorder)
                ) {
                    val aheadSec = ((bufferedPosMs - currentPosMs) / 1000L).coerceAtLeast(0L)
                    val label = if (aheadSec > 0L) {
                        "Buffering stream (${aheadSec}s cached)..."
                    } else {
                        "Buffering stream..."
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = SoftSilver,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Double-tap seek feedback pill
        AnimatedVisibility(
            visible = seekFeedbackText != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Surface(
                color = ObsidianBlack.copy(alpha = 0.8f),
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, SubtleBorder)
            ) {
                Text(
                    text = seekFeedbackText.orEmpty(),
                    style = MaterialTheme.typography.headlineMedium,
                    color = CrispWhite,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
                )
            }
        }

        // Error overlay
        if (errorMessage != null) {
            Surface(
                color = ObsidianBlack.copy(alpha = 0.9f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, CineRed.copy(alpha = 0.6f)),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Streaming Error",
                        style = MaterialTheme.typography.titleLarge,
                        color = CrispWhite
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = SoftSilver
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(onClick = exitPlayer) {
                            Text("Back", color = CrispWhite)
                        }
                        Button(
                            onClick = {
                                errorMessage = null
                                hasRetriedAuth = false
                                scope.launch {
                                    latestRefreshAuth()
                                    exoPlayer.prepare()
                                    exoPlayer.playWhenReady = true
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CineRed)
                        ) {
                            Text("Retry Stream", color = CrispWhite)
                        }
                    }
                }
            }
        }

        // Up Next auto-play overlay
        if (showUpNextCountdown && nextVideo != null) {
            Surface(
                color = CardSurface.copy(alpha = 0.95f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, SubtleBorder),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .windowInsetsPadding(controlInsets)
                    .padding(20.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "UP NEXT IN ${upNextSeconds}S",
                        style = MaterialTheme.typography.labelMedium,
                        color = CineRed
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = nextVideo.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = CrispWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { showUpNextCountdown = false },
                            border = BorderStroke(1.dp, SubtleBorder)
                        ) {
                            Text("Cancel", color = SoftSilver)
                        }
                        Button(
                            onClick = {
                                showUpNextCountdown = false
                                currentIndex++
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CineRed)
                        ) {
                            Text("Play Next", color = CrispWhite)
                        }
                    }
                }
            }
        }

        // Controls Overlay
        AnimatedVisibility(
            visible = showControls && errorMessage == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                ObsidianBlack.copy(alpha = 0.78f),
                                ObsidianBlack.copy(alpha = 0.25f),
                                ObsidianBlack.copy(alpha = 0.85f)
                            )
                        )
                    )
                    .windowInsetsPadding(controlInsets)
            ) {
                if (isLocked) {
                    IconButton(
                        onClick = { isLocked = false },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(16.dp)
                            .testTag("player_unlock_button")
                    ) {
                        Surface(
                            color = CardSurface.copy(alpha = 0.85f),
                            shape = CircleShape,
                            border = BorderStroke(1.dp, SubtleBorder)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = "Unlock player controls",
                                tint = CrispWhite,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                } else {
                    // Top bar
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = exitPlayer,
                            modifier = Modifier.testTag("player_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Exit player",
                                tint = CrispWhite
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentVideo.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = CrispWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                QualityBadge(label = currentVideo.qualityBadge)
                                Text(
                                    text = currentVideo.formatBadge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SoftSilver
                                )
                            }
                        }

                        IconButton(
                            onClick = { isLocked = true },
                            modifier = Modifier.testTag("player_lock_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LockOpen,
                                contentDescription = "Lock controls",
                                tint = CrispWhite
                            )
                        }
                        IconButton(
                            onClick = { isLandscape = !isLandscape },
                            modifier = Modifier.testTag("player_rotate_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ScreenRotation,
                                contentDescription = "Toggle fullscreen orientation",
                                tint = CrispWhite
                            )
                        }
                    }

                    // Center transport controls
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalArrangement = Arrangement.spacedBy(28.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                val target = (exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)
                                exoPlayer.seekTo(target)
                                currentPosMs = target
                                seekFeedbackText = "-10s"
                            },
                            modifier = Modifier.testTag("player_rewind_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Replay10,
                                contentDescription = "Rewind 10 seconds",
                                tint = CrispWhite,
                                modifier = Modifier.size(34.dp)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(66.dp)
                                .clip(CircleShape)
                                .background(CineRed)
                                .clickable {
                                    if (exoPlayer.isPlaying) {
                                        exoPlayer.pause()
                                    } else {
                                        exoPlayer.play()
                                    }
                                }
                                .testTag("player_play_pause_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = CrispWhite,
                                modifier = Modifier.size(38.dp)
                            )
                        }

                        IconButton(
                            onClick = {
                                val maxDur = exoPlayer.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
                                val target = (exoPlayer.currentPosition + 10_000L).coerceAtMost(maxDur)
                                exoPlayer.seekTo(target)
                                currentPosMs = target
                                seekFeedbackText = "+10s"
                            },
                            modifier = Modifier.testTag("player_forward_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Forward10,
                                contentDescription = "Forward 10 seconds",
                                tint = CrispWhite,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }

                    // Bottom seek bar + quick actions
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        val effectiveDuration = durationMs.coerceAtLeast(1L)
                        val displayPos = if (isScrubbing) scrubPositionMs else currentPosMs
                        val bufferedFraction = (bufferedPosMs.toFloat() / effectiveDuration.toFloat()).coerceIn(0f, 1f)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = formatTimestamp(displayPos),
                                style = MaterialTheme.typography.labelMedium,
                                color = CrispWhite
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                LinearProgressIndicator(
                                    progress = { bufferedFraction },
                                    color = SoftSilver.copy(alpha = 0.45f),
                                    trackColor = CardSurfaceHigh.copy(alpha = 0.65f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp)
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                )
                                Slider(
                                    value = (displayPos.toFloat() / effectiveDuration.toFloat()).coerceIn(0f, 1f),
                                    onValueChange = { fraction ->
                                        isScrubbing = true
                                        scrubPositionMs = (fraction * effectiveDuration).toLong()
                                    },
                                    onValueChangeFinished = {
                                        exoPlayer.seekTo(scrubPositionMs)
                                        currentPosMs = scrubPositionMs
                                        isScrubbing = false
                                    },
                                    colors = SliderDefaults.colors(
                                        thumbColor = CineRed,
                                        activeTrackColor = CineRed,
                                        inactiveTrackColor = Color.Transparent
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("player_seek_slider")
                                )
                            }
                            Text(
                                text = formatTimestamp(durationMs),
                                style = MaterialTheme.typography.labelMedium,
                                color = SoftSilver
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box {
                                    PlayerPillButton(
                                        icon = Icons.Rounded.Speed,
                                        label = "${playbackSpeed}x",
                                        onClick = { showSpeedMenu = true },
                                        testTag = "player_speed_button"
                                    )
                                    DropdownMenu(
                                        expanded = showSpeedMenu,
                                        onDismissRequest = { showSpeedMenu = false },
                                        containerColor = CardSurface
                                    ) {
                                        listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = "${spd}x",
                                                        color = if (spd == playbackSpeed) CineRed else CrispWhite,
                                                        fontWeight = if (spd == playbackSpeed) FontWeight.Bold else FontWeight.Normal
                                                    )
                                                },
                                                onClick = {
                                                    playbackSpeed = spd
                                                    exoPlayer.setPlaybackSpeed(spd)
                                                    showSpeedMenu = false
                                                }
                                            )
                                        }
                                    }
                                }

                                val aspectLabel = when (resizeMode) {
                                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "Zoom"
                                    AspectRatioFrameLayout.RESIZE_MODE_FILL -> "Fill"
                                    else -> "Fit"
                                }
                                PlayerPillButton(
                                    icon = Icons.Rounded.AspectRatio,
                                    label = aspectLabel,
                                    onClick = {
                                        resizeMode = when (resizeMode) {
                                            AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                            AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                                            else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                                        }
                                    },
                                    testTag = "player_aspect_button"
                                )
                            }

                            if (nextVideo != null) {
                                PlayerPillButton(
                                    icon = Icons.Rounded.SkipNext,
                                    label = "Next",
                                    onClick = {
                                        latestSaveProgress(currentVideo, exoPlayer.currentPosition, durationMs)
                                        currentIndex++
                                    },
                                    testTag = "player_next_button"
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerPillButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        color = CardSurface.copy(alpha = 0.8f),
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, SubtleBorder),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = CrispWhite,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = CrispWhite
            )
        }
    }
}
