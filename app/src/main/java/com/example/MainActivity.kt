package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.data.auth.DriveAuthManager
import com.example.data.drive.DriveRepository
import com.example.data.firestore.ServerLibraryRepository
import com.example.data.firestore.WatchDataRepository
import com.example.data.model.DriveVideo
import com.example.data.prefs.PlayerPreferencesRepository
import com.example.ui.CineDriveViewModel
import com.example.ui.DriveConnectionState
import com.example.ui.components.SeriesEpisodesBottomSheet
import com.example.ui.components.VideoDetailBottomSheet
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.FoldersScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MyListScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.ProfileSelectionScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CineDriveTheme
import com.example.ui.theme.CineRed
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.MutedAsh
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SoftSilver
import com.example.ui.theme.SubtleBorder
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
sealed interface AppRoute {
    @Serializable
    data object Home : AppRoute

    @Serializable
    data object Folders : AppRoute

    @Serializable
    data object Search : AppRoute

    @Serializable
    data object MyList : AppRoute

    @Serializable
    data class Player(
        val videoId: String,
        val startPositionMs: Long = 0L
    ) : AppRoute
}

data class TopLevelTab(
    val route: AppRoute,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val TOP_LEVEL_TABS = listOf(
    TopLevelTab(AppRoute.Home, R.string.nav_home, Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
    TopLevelTab(AppRoute.Folders, R.string.nav_browse, Icons.Rounded.Folder, Icons.Outlined.Folder, "nav_folders"),
    TopLevelTab(AppRoute.Search, R.string.nav_search, Icons.Rounded.Search, Icons.Outlined.Search, "nav_search"),
    TopLevelTab(AppRoute.MyList, R.string.nav_mylist, Icons.Rounded.Bookmark, Icons.Outlined.BookmarkBorder, "nav_mylist")
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CineDriveTheme {
                CineDriveRoot()
            }
        }
    }
}

@Composable
fun CineDriveRoot() {
    val context = LocalContext.current
    val isFirebaseInitialized = remember(context) {
        FirebaseApp.getApps(context).isNotEmpty() || runCatching {
            FirebaseApp.initializeApp(context) != null
        }.getOrDefault(false)
    }

    if (!isFirebaseInitialized) {
        MissingFirebaseConfigScreen()
        return
    }

    var currentUser by remember { mutableStateOf<FirebaseUser?>(Firebase.auth.currentUser) }
    var isAttemptingAutoSignIn by remember { mutableStateOf(currentUser == null) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
            if (auth.currentUser != null) {
                isAttemptingAutoSignIn = false
            }
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (Firebase.auth.currentUser == null) {
            DriveAuthManager.attemptAutoSignIn(context)
        }
        isAttemptingAutoSignIn = false
    }

    when {
        isAttemptingAutoSignIn -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianBlack),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = CineRed)
            }
        }

        currentUser == null -> {
            AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
        }

        else -> {
            val user = currentUser!!
            key(user.uid) {
                AuthenticatedCineDriveApp(user = user)
            }
        }
    }
}

@Composable
private fun MissingFirebaseConfigScreen() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = CardSurface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, SubtleBorder),
            modifier = Modifier.widthIn(max = 460.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Firebase Config Missing",
                    style = MaterialTheme.typography.headlineMedium,
                    color = CrispWhite,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "This APK was built without google-services.json. Add the GOOGLE_SERVICES_JSON secret in GitHub Actions and re-run the build, or install the APK built directly from AI Studio.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SoftSilver,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun AuthenticatedCineDriveApp(user: FirebaseUser) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val viewModel: CineDriveViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) as CineDriveApp
                CineDriveViewModel(
                    currentUserId = user.uid,
                    userEmail = user.email,
                    isEmailVerified = user.isEmailVerified,
                    defaultProfileName = user.displayName
                        ?.substringBefore(' ')
                        ?.trim()
                        ?.take(30)
                        ?.ifBlank { "Main Viewer" } ?: "Main Viewer",
                    driveRepository = DriveRepository.createDefault(app.sharedOkHttpClient),
                    watchRepository = WatchDataRepository(app),
                    serverRepository = ServerLibraryRepository(app),
                    prefsRepository = PlayerPreferencesRepository(app)
                )
            }
        }
    )

    val profilesState by viewModel.profilesState.collectAsStateWithLifecycle()
    val activeProfile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val libraryState by viewModel.libraryState.collectAsStateWithLifecycle()
    val isUsingSharedServer by viewModel.isUsingSharedServerCatalog.collectAsStateWithLifecycle()
    val serverConfig by viewModel.serverConfig.collectAsStateWithLifecycle()
    val isServerSyncing by viewModel.isServerSyncing.collectAsStateWithLifecycle()
    val isMakingStreamable by viewModel.isMakingStreamable.collectAsStateWithLifecycle()
    val pendingWriteConsent by viewModel.pendingWriteConsent.collectAsStateWithLifecycle()
    val folderStack by viewModel.folderStack.collectAsStateWithLifecycle()
    val folderBrowserState by viewModel.folderBrowserState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedFilter by viewModel.selectedFilter.collectAsStateWithLifecycle()
    val catalogEntries by viewModel.catalogEntries.collectAsStateWithLifecycle()
    val detailVideo by viewModel.detailVideo.collectAsStateWithLifecycle()
    val selectedSeries by viewModel.selectedSeries.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val continueWatching by viewModel.continueWatchingEntries.collectAsStateWithLifecycle()
    val myListVideos by viewModel.myListVideos.collectAsStateWithLifecycle()
    val watchlistIds by viewModel.watchlistIds.collectAsStateWithLifecycle()
    val progressMap by viewModel.progressMap.collectAsStateWithLifecycle()
    val playerPrefs by viewModel.playerPreferences.collectAsStateWithLifecycle()

    val consentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        viewModel.onConsentIntentResult(context, activityResult.data)
    }

    val writeConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        viewModel.onWriteConsentIntentResult(context, activityResult.data)
    }

    LaunchedEffect(user.uid) {
        viewModel.connectDrive(context)
    }

    LaunchedEffect(pendingWriteConsent) {
        val intent = pendingWriteConsent ?: return@LaunchedEffect
        viewModel.clearPendingWriteConsent()
        writeConsentLauncher.launch(IntentSenderRequest.Builder(intent.intentSender).build())
    }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    val launchConsentPrompt: () -> Unit = {
        val state = connectionState
        if (state is DriveConnectionState.NeedsConsent) {
            consentLauncher.launch(IntentSenderRequest.Builder(state.pendingIntent.intentSender).build())
        } else {
            viewModel.connectDrive(context)
        }
    }

    val currentProfile = activeProfile
    if (currentProfile == null) {
        Scaffold(
            containerColor = ObsidianBlack,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                ProfileSelectionScreen(
                    profilesState = profilesState,
                    userEmail = user.email,
                    onSelectProfile = { viewModel.selectProfile(it) },
                    onCreateProfile = { name, avatarIndex, kidsMode ->
                        viewModel.createProfile(name, avatarIndex, kidsMode)
                    },
                    onUpdateProfile = { id, name, avatarIndex, kidsMode ->
                        viewModel.updateProfile(id, name, avatarIndex, kidsMode)
                    },
                    onDeleteProfile = { id ->
                        viewModel.deleteProfile(id)
                    },
                    onSignOut = {
                        scope.launch {
                            DriveAuthManager.signOut(context)
                        }
                    }
                )
            }
        }
        return
    }

    key(currentProfile.id) {
        val navController = rememberNavController()
        val backStackEntry by navController.currentBackStackEntryAsState()
        val currentDestination = backStackEntry?.destination
        val isPlayerRoute = currentDestination?.hasRoute<AppRoute.Player>() == true

        var pendingPlayAfterConsent by remember { mutableStateOf<Pair<DriveVideo, Long>?>(null) }

        LaunchedEffect(connectionState, pendingPlayAfterConsent) {
            val pending = pendingPlayAfterConsent
            if (connectionState is DriveConnectionState.Connected && pending != null) {
                pendingPlayAfterConsent = null
                navController.navigate(
                    AppRoute.Player(videoId = pending.first.id, startPositionMs = pending.second)
                )
            }
        }

        val navigateToPlayer: (DriveVideo, Long) -> Unit = { video, startMs ->
            viewModel.showVideoDetails(null)
            if (connectionState is DriveConnectionState.NeedsConsent) {
                pendingPlayAfterConsent = video to startMs
                launchConsentPrompt()
            } else {
                navController.navigate(AppRoute.Player(videoId = video.id, startPositionMs = startMs))
            }
        }

        val selectedDetail = detailVideo
        if (selectedDetail != null) {
            VideoDetailBottomSheet(
                video = selectedDetail,
                progress = progressMap[selectedDetail.id],
                inWatchlist = watchlistIds.contains(selectedDetail.id),
                onDismiss = { viewModel.showVideoDetails(null) },
                onPlay = { startPos -> navigateToPlayer(selectedDetail, startPos) },
                onToggleWatchlist = { viewModel.toggleWatchlist(selectedDetail) }
            )
        }

        val activeSeries = selectedSeries
        if (activeSeries != null) {
            SeriesEpisodesBottomSheet(
                series = activeSeries,
                progressMap = progressMap,
                onDismiss = { viewModel.closeSeries() },
                onPlayEpisode = { episodeVideo, startPos ->
                    viewModel.closeSeries()
                    navigateToPlayer(episodeVideo, startPos)
                }
            )
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBlack)
        ) {
            val useRail = maxWidth >= 600.dp && !isPlayerRoute

            Scaffold(
                containerColor = ObsidianBlack,
                contentWindowInsets = if (isPlayerRoute) WindowInsets(0, 0, 0, 0) else WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (!isPlayerRoute && !useRail) {
                        NavigationBar(
                            containerColor = ElevatedSlate,
                            tonalElevation = 0.dp
                        ) {
                            TOP_LEVEL_TABS.forEach { tab ->
                                val selected = currentDestination?.hasRoute(tab.route::class) == true
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(tab.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(tab.labelRes)) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = CrispWhite,
                                        selectedTextColor = CrispWhite,
                                        indicatorColor = CineRed.copy(alpha = 0.25f),
                                        unselectedIconColor = MutedAsh,
                                        unselectedTextColor = SoftSilver
                                    ),
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail(
                            containerColor = ElevatedSlate
                        ) {
                            TOP_LEVEL_TABS.forEach { tab ->
                                val selected = currentDestination?.hasRoute(tab.route::class) == true
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(tab.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(tab.labelRes)) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = CrispWhite,
                                        selectedTextColor = CrispWhite,
                                        indicatorColor = CineRed.copy(alpha = 0.25f),
                                        unselectedIconColor = MutedAsh,
                                        unselectedTextColor = SoftSilver
                                    ),
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = AppRoute.Home,
                        enterTransition = {
                            androidx.compose.animation.fadeIn(
                                androidx.compose.animation.core.tween(180)
                            )
                        },
                        exitTransition = {
                            androidx.compose.animation.fadeOut(
                                androidx.compose.animation.core.tween(180)
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        composable<AppRoute.Home> {
                            HomeScreen(
                                activeProfile = currentProfile,
                                connectionState = connectionState,
                                libraryState = libraryState,
                                continueWatching = continueWatching,
                                myListVideos = myListVideos,
                                watchlistIds = watchlistIds,
                                progressMap = progressMap,
                                isUsingSharedServer = isUsingSharedServer,
                                isServerAdmin = viewModel.isServerAdmin,
                                isServerSyncing = isServerSyncing,
                                onSwitchProfile = { viewModel.switchProfile() },
                                onGrantDriveAccess = launchConsentPrompt,
                                onRetryConnect = { viewModel.connectDrive(context) },
                                onRefreshLibrary = { viewModel.refreshLibrary(context) },
                                onPlayVideo = navigateToPlayer,
                                onOpenDetails = { viewModel.showVideoDetails(it) },
                                onToggleWatchlist = { viewModel.toggleWatchlist(it) },
                                onDismissContinueWatching = { viewModel.removeFromContinueWatching(it) },
                                catalogEntries = catalogEntries,
                                onOpenSeries = { viewModel.openSeries(it.id) }
                            )
                        }

                        composable<AppRoute.Folders> {
                            FoldersScreen(
                                connectionState = connectionState,
                                isUsingSharedServer = isUsingSharedServer,
                                folderStack = folderStack,
                                folderBrowserState = folderBrowserState,
                                progressMap = progressMap,
                                onGrantDriveAccess = launchConsentPrompt,
                                onOpenFolder = { viewModel.openFolder(it, context) },
                                onBreadcrumbClick = { viewModel.navigateToBreadcrumb(it, context) },
                                onNavigateUp = { viewModel.navigateFolderUp(context) },
                                onPlayVideo = navigateToPlayer,
                                onOpenDetails = { viewModel.showVideoDetails(it) }
                            )
                        }

                        composable<AppRoute.Search> {
                            SearchScreen(
                                libraryState = libraryState,
                                searchQuery = searchQuery,
                                selectedFilter = selectedFilter,
                                progressMap = progressMap,
                                onQueryChange = { viewModel.updateSearchQuery(it) },
                                onSelectFilter = { viewModel.selectFilter(it) },
                                onOpenDetails = { viewModel.showVideoDetails(it) },
                                catalogEntries = catalogEntries,
                                onOpenSeries = { viewModel.openSeries(it.id) }
                            )
                        }

                        composable<AppRoute.MyList> {
                            MyListScreen(
                                activeProfile = currentProfile,
                                userEmail = user.email,
                                userDisplayName = user.displayName,
                                connectionState = connectionState,
                                isServerAdmin = viewModel.isServerAdmin,
                                serverConfig = serverConfig,
                                isServerSyncing = isServerSyncing,
                                isMakingStreamable = isMakingStreamable,
                                myListVideos = myListVideos,
                                progressMap = progressMap,
                                playerPrefs = playerPrefs,
                                onSwitchProfile = { viewModel.switchProfile() },
                                onSyncServerNow = { viewModel.syncServerNow(context) },
                                onMakeAllStreamable = { viewModel.makeAllServerVideosStreamable(context) },
                                onGrantDriveAccess = launchConsentPrompt,
                                onSetDefaultSpeed = { viewModel.setDefaultSpeed(it) },
                                onSetAutoPlayNext = { viewModel.setAutoPlayNext(it) },
                                onOpenDetails = { viewModel.showVideoDetails(it) },
                                onPlayVideo = navigateToPlayer,
                                onSignOut = {
                                    scope.launch {
                                        DriveAuthManager.signOut(context)
                                    }
                                }
                            )
                        }

                        composable<AppRoute.Player> { entry ->
                            val route = entry.toRoute<AppRoute.Player>()
                            val video = viewModel.findVideoById(route.videoId)
                            if (video == null) {
                                LaunchedEffect(Unit) { navController.popBackStack() }
                            } else {
                                val queue = remember(video.id) { viewModel.buildPlaybackQueueFor(video) }
                                PlayerScreen(
                                    queue = queue,
                                    initialStartPositionMs = route.startPositionMs,
                                    defaultSpeed = playerPrefs.defaultPlaybackSpeed,
                                    autoPlayNext = playerPrefs.autoPlayNext,
                                    onRefreshAuthToken = { viewModel.ensureFreshAccessToken(context) },
                                    onSaveProgress = { vid, pos, dur -> viewModel.savePlaybackProgress(vid, pos, dur) },
                                    onBack = { navController.popBackStack() }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
