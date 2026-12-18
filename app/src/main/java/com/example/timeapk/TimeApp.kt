package com.example.timeapk

import androidx.activity.compose.BackHandler
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.timeapk.data.Event
import com.example.timeapk.ui.AppViewModelProvider
import com.example.timeapk.ui.common.FoldablePosture
import com.example.timeapk.ui.common.LocalAnimatedVisibilityScope
import com.example.timeapk.ui.common.LocalCustomCategories
import com.example.timeapk.ui.common.LocalSharedTransitionScope
import com.example.timeapk.ui.common.WindowWidthClass
import com.example.timeapk.ui.common.rememberFoldablePosture
import com.example.timeapk.ui.common.windowWidthClassFor
import com.example.timeapk.ui.detail.DetailScreen
import com.example.timeapk.ui.event.EventEntryScreen
import com.example.timeapk.ui.home.DeleteEventResult
import com.example.timeapk.ui.home.HomeScreen
import com.example.timeapk.ui.home.HomeViewModel
import com.example.timeapk.ui.settings.SettingsScreen
import com.example.timeapk.ui.settings.AppUpdateFlowHost
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import com.example.timeapk.ui.theme.AnimationSpecs
import com.example.timeapk.ui.theme.SongDesignTokens
import kotlinx.coroutines.launch

object Routes {
    const val Home = "Home"
    const val Add = "Add"
    const val Edit = "Edit/{eventId}"
    const val Detail = "Detail/{eventId}"
    const val Settings = "Settings"

    fun edit(eventId: Int) = "Edit/$eventId"
    fun detail(eventId: Int) = "Detail/$eventId"
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun TimeApp(
    navController: NavHostController = rememberNavController(),
    initialOpenEventId: Int? = null,
    onOpenEventIdConsumed: () -> Unit = {},
    initialOpenShareEventId: Int? = null,
    onOpenShareEventIdConsumed: () -> Unit = {},
    shortcutAction: String? = null,
    onShortcutConsumed: () -> Unit = {}
) {
    // Wide screens keep the list/detail side-by-side selection. Compact screens use the Detail
    // navigation destination instead, so the system back stack owns the detail page.
    var selectedEventIdForDetail by rememberSaveable { mutableStateOf<Int?>(null) }
    var pendingAutoOpenShareEventId by rememberSaveable { mutableStateOf<Int?>(null) }
    var openCalendarTransientToken by rememberSaveable { mutableIntStateOf(0) }
    val app = LocalContext.current.applicationContext as TimeApplication
    val customCategories by app.categoryRepository.getAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val screenWidthDp = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    val wideScreen = windowWidthClassFor(screenWidthDp) == WindowWidthClass.Expanded

    val homeViewModel: HomeViewModel = viewModel(factory = AppViewModelProvider.Factory)
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(app) {
        if (BuildConfig.DIRECT_APK_UPDATES_ENABLED) {
            withFrameNanos { }
            delay(1_500)
            app.checkForStartupUpdate()
        }
    }
    val deletedMessageTemplate = stringResource(R.string.event_deleted_named)
    val undoLabel = stringResource(R.string.action_undo)
    val calendarCleanupBlockedMessage = stringResource(R.string.calendar_cleanup_blocked)

    // Shared by the home long-press menu and the detail destination: delete, then offer undo.
    // The snackbar lives above the NavHost, so undo survives navigating back to the list.
    val deleteWithUndo: suspend (Event) -> Boolean = { deletedEvent ->
        when (homeViewModel.deleteEvent(deletedEvent)) {
            DeleteEventResult.Deleted -> {
                if (selectedEventIdForDetail == deletedEvent.id) selectedEventIdForDetail = null
                scope.launch {
                    var restoring = false
                    try {
                        val result = snackbarHostState.showSnackbar(
                            message = String.format(deletedMessageTemplate, deletedEvent.title),
                            actionLabel = undoLabel,
                            withDismissAction = true,
                            duration = SnackbarDuration.Short
                        )
                        if (result == SnackbarResult.ActionPerformed) {
                            restoring = true
                            homeViewModel.restoreEvent(deletedEvent)
                        }
                    } finally {
                        if (!restoring) homeViewModel.finishDeletionUndo(deletedEvent)
                    }
                }
                true
            }

            is DeleteEventResult.Blocked -> {
                scope.launch { snackbarHostState.showSnackbar(calendarCleanupBlockedMessage) }
                false
            }
        }
    }

    LaunchedEffect(initialOpenEventId) {
        initialOpenEventId?.let { id ->
            navController.navigate(Routes.Home) {
                popUpTo(Routes.Home) { inclusive = false }
                launchSingleTop = true
            }
            if (wideScreen) {
                selectedEventIdForDetail = id
            } else {
                navController.navigate(Routes.detail(id)) { launchSingleTop = true }
            }
            onOpenEventIdConsumed()
        }
    }
    LaunchedEffect(initialOpenShareEventId) {
        initialOpenShareEventId?.let { id ->
            pendingAutoOpenShareEventId = id
            navController.navigate(Routes.Home) {
                popUpTo(Routes.Home) { inclusive = false }
                launchSingleTop = true
            }
            if (wideScreen) {
                selectedEventIdForDetail = id
            } else {
                navController.navigate(Routes.detail(id)) { launchSingleTop = true }
            }
            onOpenShareEventIdConsumed()
        }
    }
    LaunchedEffect(shortcutAction) {
        val action = shortcutAction ?: return@LaunchedEffect
        navController.navigate(Routes.Home) {
            popUpTo(Routes.Home)
            launchSingleTop = true
        }
        selectedEventIdForDetail = null
        when (action) {
            AppShortcutManager.ADD_DATE -> {
                app.initialDateForAdd = null
                navController.navigate(Routes.Add) { launchSingleTop = true }
            }
            AppShortcutManager.OPEN_CALENDAR -> openCalendarTransientToken += 1
        }
        onShortcutConsumed()
    }
    val startDestination = Routes.Home
    val foldablePosture = rememberFoldablePosture()
    CompositionLocalProvider(LocalCustomCategories provides customCategories) {
        Box(Modifier.fillMaxSize()) {
            SharedTransitionLayout(Modifier.fillMaxSize()) {
                CompositionLocalProvider(LocalSharedTransitionScope provides this) {
                    NavHost(
                        navController = navController,
                        startDestination = startDestination,
                        enterTransition = { fadeIn(animationSpec = AnimationSpecs.mistDissolveTween()) },
                        exitTransition = { fadeOut(animationSpec = AnimationSpecs.mistDissolveTween()) },
                        popEnterTransition = { fadeIn(animationSpec = AnimationSpecs.mistDissolveTween()) },
                        popExitTransition = { fadeOut(animationSpec = AnimationSpecs.mistDissolveTween()) }
                    ) {
                        composable(
                            route = Routes.Home,
                            exitTransition = {
                                if (targetState.destination.route == Routes.Settings) {
                                    slideOutHorizontally(animationSpec = AnimationSpecs.lateralTweenIntOffset()) { -it / 4 } +
                                        fadeOut(animationSpec = AnimationSpecs.mistDissolveTween())
                                } else {
                                    fadeOut(animationSpec = AnimationSpecs.mistDissolveTween())
                                }
                            },
                            popEnterTransition = {
                                if (initialState.destination.route == Routes.Settings) {
                                    slideInHorizontally(animationSpec = AnimationSpecs.lateralTweenIntOffset()) { -it / 4 } +
                                        fadeIn(animationSpec = AnimationSpecs.mistDissolveTween())
                                } else {
                                    fadeIn(animationSpec = AnimationSpecs.mistDissolveTween())
                                }
                            }
                        ) {
                            CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                                BoxWithConstraints(Modifier.fillMaxSize()) {
                                    val containerWidth = maxWidth
                                    val twoPane = windowWidthClassFor(containerWidth) == WindowWidthClass.Expanded
                                    // Wide screens still show detail as a pane inside Home; back clears it first.
                                    BackHandler(enabled = twoPane && selectedEventIdForDetail != null) {
                                        selectedEventIdForDetail = null
                                    }
                                    LaunchedEffect(twoPane) {
                                        if (!twoPane) {
                                            selectedEventIdForDetail?.let { id ->
                                                selectedEventIdForDetail = null
                                                navController.navigate(Routes.detail(id)) { launchSingleTop = true }
                                            }
                                        }
                                    }
                                    val homeContent: @Composable (Modifier) -> Unit = { homeModifier ->
                                        HomeScreen(
                                            navigateToItemEntry = {
                                                AppShortcutManager.reportUsed(app, AppShortcutManager.SHORTCUT_ADD_DATE)
                                                navController.navigate(Routes.Add)
                                            },
                                            navigateToDetail = { id ->
                                                if (twoPane) {
                                                    selectedEventIdForDetail = id
                                                } else {
                                                    navController.navigate(Routes.detail(id)) { launchSingleTop = true }
                                                }
                                            },
                                            navigateToEdit = { id -> navController.navigate(Routes.edit(id)) },
                                            navigateToSettings = { navController.navigate(Routes.Settings) },
                                            navigateToItemEntryOnDate = { millis ->
                                                AppShortcutManager.reportUsed(app, AppShortcutManager.SHORTCUT_ADD_DATE)
                                                app.initialDateForAdd = millis
                                                navController.navigate(Routes.Add)
                                            },
                                            onDeleteEvent = { state -> deleteWithUndo(state.event) },
                                            selectedEventId = if (twoPane) selectedEventIdForDetail else null,
                                            twoPane = twoPane,
                                            modifier = homeModifier,
                                            viewModel = homeViewModel,
                                            transientCalendarToken = openCalendarTransientToken
                                        )
                                    }
                                    if (twoPane) {
                                        // 宽屏：左侧列表、右侧详情；未选中时右侧显示提示。
                                        val leftPaneRatio = when (foldablePosture) {
                                            is FoldablePosture.BookPosture -> foldablePosture.hingeRatio
                                            FoldablePosture.Normal -> 0.42f
                                        }
                                        Row(Modifier.fillMaxSize()) {
                                            homeContent(Modifier.width(containerWidth * leftPaneRatio).fillMaxHeight())
                                            Box(
                                                Modifier
                                                    .width(SongDesignTokens.BorderWidth.dp)
                                                    .fillMaxHeight()
                                                    .background(
                                                        MaterialTheme.colorScheme.outline.copy(
                                                            alpha = SongDesignTokens.BorderAlphaSoft
                                                        )
                                                    )
                                            )
                                            val detailId = selectedEventIdForDetail
                                            Box(Modifier.weight(1f).fillMaxHeight()) {
                                                if (detailId != null) {
                                                    DetailPane(
                                                        eventId = detailId,
                                                        allEventStatesFlow = homeViewModel.allHomeUiState,
                                                        allEvents = { app.repository.getEventFlow(detailId) },
                                                        onNavigateBack = { selectedEventIdForDetail = null },
                                                        onEditClick = {
                                                            selectedEventIdForDetail = null
                                                            navController.navigate(Routes.edit(detailId)) { launchSingleTop = true }
                                                        },
                                                        onArchiveChange = homeViewModel::setArchived,
                                                        onDeleteClick = { event ->
                                                            deleteWithUndo(event)
                                                        },
                                                        showBackButton = false,
                                                        autoOpenShare = pendingAutoOpenShareEventId == detailId,
                                                        onAutoOpenShareConsumed = {
                                                            if (pendingAutoOpenShareEventId == detailId) {
                                                                pendingAutoOpenShareEventId = null
                                                            }
                                                        },
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                } else {
                                                    Text(
                                                        text = stringResource(R.string.two_pane_placeholder),
                                                        style = MaterialTheme.typography.bodyLarge,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.align(Alignment.Center).padding(24.dp)
                                                    )
                                                }
                                            }
                                        }
                                    } else {
                                        homeContent(Modifier)
                                    }
                                }
                            }
                        }
                        composable(
                            route = Routes.Detail,
                            arguments = listOf(navArgument("eventId") { type = NavType.IntType }),
                            enterTransition = { fadeIn(animationSpec = AnimationSpecs.mistDissolveTween()) },
                            exitTransition = { fadeOut(animationSpec = AnimationSpecs.mistDissolveTween()) },
                            popEnterTransition = { fadeIn(animationSpec = AnimationSpecs.mistDissolveTween()) },
                            popExitTransition = { fadeOut(animationSpec = AnimationSpecs.mistDissolveTween()) }
                        ) { backStackEntry ->
                            CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                                val eventId = backStackEntry.arguments?.getInt("eventId") ?: 0
                                DetailPane(
                                    eventId = eventId,
                                    allEventStatesFlow = homeViewModel.allHomeUiState,
                                    allEvents = { app.repository.getEventFlow(eventId) },
                                    onNavigateBack = { navController.popBackStack() },
                                    onEditClick = {
                                        navController.navigate(Routes.edit(eventId)) {
                                            launchSingleTop = true
                                        }
                                    },
                                    onArchiveChange = homeViewModel::setArchived,
                                    onDeleteClick = { event -> deleteWithUndo(event) },
                                    showBackButton = true,
                                    autoOpenShare = pendingAutoOpenShareEventId == eventId,
                                    onAutoOpenShareConsumed = {
                                        if (pendingAutoOpenShareEventId == eventId) {
                                            pendingAutoOpenShareEventId = null
                                        }
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                        composable(
                            route = Routes.Settings,
                            enterTransition = {
                                slideInHorizontally(animationSpec = AnimationSpecs.lateralTweenIntOffset()) { it / 4 } +
                                    fadeIn(animationSpec = AnimationSpecs.mistDissolveTween())
                            },
                            exitTransition = {
                                slideOutHorizontally(animationSpec = AnimationSpecs.lateralTweenIntOffset()) { -it / 4 } +
                                    fadeOut(animationSpec = AnimationSpecs.mistDissolveTween())
                            },
                            popEnterTransition = {
                                slideInHorizontally(animationSpec = AnimationSpecs.lateralTweenIntOffset()) { -it / 4 } +
                                    fadeIn(animationSpec = AnimationSpecs.mistDissolveTween())
                            },
                            popExitTransition = {
                                slideOutHorizontally(animationSpec = AnimationSpecs.lateralTweenIntOffset()) { it / 4 } +
                                    fadeOut(animationSpec = AnimationSpecs.mistDissolveTween())
                            }
                        ) {
                            CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                                SettingsScreen(onNavigateBack = { navController.popBackStack() })
                            }
                        }
                        composable(
                            route = Routes.Add,
                            enterTransition = {
                                slideInVertically(animationSpec = AnimationSpecs.modalSheetTweenIntOffset()) { it / 6 } +
                                    fadeIn(animationSpec = AnimationSpecs.mistDissolveTween())
                            },
                            exitTransition = { fadeOut(animationSpec = AnimationSpecs.mistDissolveTween()) },
                            popEnterTransition = { fadeIn(animationSpec = AnimationSpecs.mistDissolveTween()) },
                            popExitTransition = {
                                slideOutVertically(animationSpec = AnimationSpecs.modalSheetTweenIntOffset()) { it / 6 } +
                                    fadeOut(animationSpec = AnimationSpecs.mistDissolveTween())
                            }
                        ) {
                            CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                                EventEntryScreen(
                                    eventId = null,
                                    navigateBack = { navController.popBackStack() }
                                )
                            }
                        }
                        composable(
                            route = Routes.Edit,
                            arguments = listOf(navArgument("eventId") { type = NavType.IntType }),
                            enterTransition = {
                                slideInVertically(animationSpec = AnimationSpecs.modalSheetTweenIntOffset()) { it / 6 } +
                                    fadeIn(animationSpec = AnimationSpecs.mistDissolveTween())
                            },
                            exitTransition = { fadeOut(animationSpec = AnimationSpecs.mistDissolveTween()) },
                            popEnterTransition = { fadeIn(animationSpec = AnimationSpecs.mistDissolveTween()) },
                            popExitTransition = {
                                slideOutVertically(animationSpec = AnimationSpecs.modalSheetTweenIntOffset()) { it / 6 } +
                                    fadeOut(animationSpec = AnimationSpecs.mistDissolveTween())
                            }
                        ) { backStackEntry ->
                            CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                                val eventId = backStackEntry.arguments?.getInt("eventId") ?: 0
                                EventEntryScreen(
                                    eventId = eventId,
                                    navigateBack = { navController.popBackStack() }
                                )
                            }
                        }
                    }
                }
            }
            AppUpdateFlowHost(app, snackbarHostState)
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .displayCutoutPadding()
                    .padding(bottom = 80.dp)
            )
        }
    }
}

/**
 * Detail body shared by the compact navigation destination and the wide-screen pane. It resolves
 * the live event row and the UI state so both layouts show the same data.
 */
@Composable
private fun DetailPane(
    eventId: Int,
    allEventStatesFlow: kotlinx.coroutines.flow.StateFlow<List<com.example.timeapk.ui.home.EventUiState>>,
    allEvents: () -> kotlinx.coroutines.flow.Flow<Event?>,
    onNavigateBack: () -> Unit,
    onEditClick: () -> Unit,
    onArchiveChange: (Int, Boolean) -> Unit,
    onDeleteClick: suspend (Event) -> Boolean,
    showBackButton: Boolean,
    autoOpenShare: Boolean = false,
    onAutoOpenShareConsumed: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val eventLoadState by produceState(
        initialValue = false to null as Event?,
        key1 = eventId
    ) {
        allEvents().collect { event -> value = true to event }
    }
    val initialEventState = remember(eventId) {
        allEventStatesFlow.value.firstOrNull { it.event.id == eventId }
    }
    val eventState by remember(eventId, allEventStatesFlow) {
        allEventStatesFlow
            .map { states -> states.firstOrNull { it.event.id == eventId } }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = initialEventState)
    val event = eventLoadState.second
    LaunchedEffect(autoOpenShare, eventState?.event?.id) {
        if (autoOpenShare && eventState != null) {
            delay(50)
            onAutoOpenShareConsumed()
        }
    }
    DetailScreen(
        eventState = eventState,
        eventMissing = eventLoadState.first && event == null,
        onNavigateBack = onNavigateBack,
        onEditClick = onEditClick,
        onArchiveChange = { archived -> onArchiveChange(eventId, archived) },
        onDeleteClick = {
            val deletedEvent = eventState?.event
            if (deletedEvent == null) false else onDeleteClick(deletedEvent)
        },
        showBackButton = showBackButton,
        autoOpenShare = autoOpenShare,
        modifier = modifier
    )
}
