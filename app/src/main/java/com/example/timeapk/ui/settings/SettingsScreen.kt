package com.example.timeapk.ui.settings

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.timeapk.R
import com.example.timeapk.ui.common.WindowWidthClass
import com.example.timeapk.ui.common.windowWidthClassFor
import com.example.timeapk.ui.theme.AnimationSpecs
import com.example.timeapk.ui.theme.InkRuleLine
import com.example.timeapk.ui.theme.SongDesignTokens
import com.example.timeapk.ui.theme.SongLineIcon
import com.example.timeapk.ui.theme.SongLineIconKind
import com.example.timeapk.ui.theme.SongPaperSurface
import kotlinx.coroutines.CancellationException

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var currentCategoryName by rememberSaveable { mutableStateOf<String?>(null) }
    val currentCategory = currentCategoryName?.let { name ->
        SettingsCategory.entries.firstOrNull { it.name == name }
    }
    val snackbarHostState = remember { SnackbarHostState() }
    var backSwipeProgress by remember { mutableFloatStateOf(0f) }
    val smoothBackProgress by animateFloatAsState(
        targetValue = backSwipeProgress,
        animationSpec = AnimationSpecs.springSnappy,
        label = "settingsPredictiveBack"
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val widthClass = windowWidthClassFor(maxWidth)
        val isExpanded = widthClass == WindowWidthClass.Expanded
        val activeExpandedCategory = currentCategory ?: SettingsCategory.APPEARANCE

        PredictiveBackHandler(enabled = !isExpanded && currentCategory != null) { progressFlow ->
            try {
                progressFlow.collect { backEvent ->
                    backSwipeProgress = backEvent.progress.coerceIn(0f, 1f)
                }
                backSwipeProgress = 0f
                currentCategoryName = null
            } catch (cancelled: CancellationException) {
                backSwipeProgress = 0f
                throw cancelled
            }
        }

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = {
                SnackbarHost(snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = MaterialTheme.colorScheme.inverseSurface,
                        contentColor = MaterialTheme.colorScheme.inverseOnSurface
                    )
                }
            },
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        val titleRes = if (!isExpanded && currentCategory != null) {
                            currentCategory.titleRes
                        } else {
                            R.string.settings_title
                        }
                        Text(
                            text = stringResource(titleRes),
                            style = MaterialTheme.typography.titleLarge
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = {
                                if (!isExpanded && currentCategory != null) {
                                    backSwipeProgress = 0f
                                    currentCategoryName = null
                                } else {
                                    onNavigateBack()
                                }
                            }
                        ) {
                            SongLineIcon(
                                kind = SongLineIconKind.Back,
                                contentDescription = stringResource(R.string.nav_back),
                                tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.78f)
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        titleContentColor = MaterialTheme.colorScheme.onBackground,
                        actionIconContentColor = MaterialTheme.colorScheme.onBackground,
                        navigationIconContentColor = MaterialTheme.colorScheme.onBackground
                    )
                )
            }
        ) { innerPadding ->
            val contentModifier = modifier
                .fillMaxSize()
                .padding(innerPadding)
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                .background(MaterialTheme.colorScheme.background)

            if (isExpanded) {
                Row(modifier = contentModifier) {
                    Column(
                        modifier = Modifier
                            .width(360.dp)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                    ) {
                        SettingsCategoryList(
                            onCategoryClick = { currentCategoryName = it.name },
                            selectedCategory = activeExpandedCategory
                        )
                    }
                    VerticalInkRuleLine()
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        SettingsSubScreenContent(
                            category = activeExpandedCategory,
                            snackbarHostState = snackbarHostState,
                            modifier = Modifier
                                .widthIn(max = SongDesignTokens.ContentMaxWidth.dp)
                                .fillMaxWidth()
                        )
                    }
                }
            } else {
                Box(
                    modifier = contentModifier,
                    contentAlignment = Alignment.TopCenter
                ) {
                    AnimatedContent(
                        targetState = currentCategory,
                        transitionSpec = {
                            val forward = targetState != null && initialState == null
                            val enterOffset = { fullWidth: Int -> if (forward) fullWidth / 4 else -fullWidth / 4 }
                            val exitOffset = { fullWidth: Int -> if (forward) -fullWidth / 4 else fullWidth / 4 }
                            (slideInHorizontally(
                                animationSpec = AnimationSpecs.lateralTweenIntOffset(),
                                initialOffsetX = enterOffset
                            ) + fadeIn(animationSpec = AnimationSpecs.mistDissolveTween()))
                                .togetherWith(
                                    slideOutHorizontally(
                                        animationSpec = AnimationSpecs.lateralTweenIntOffset(),
                                        targetOffsetX = exitOffset
                                    ) + fadeOut(animationSpec = AnimationSpecs.mistDissolveTween())
                                )
                        },
                        modifier = Modifier
                            .widthIn(max = SongDesignTokens.ContentMaxWidth.dp)
                            .fillMaxWidth(),
                        label = "settingsNavigation"
                    ) { targetCategory ->
                        if (targetCategory == null) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                            ) {
                                SettingsCategoryList(
                                    onCategoryClick = {
                                        backSwipeProgress = 0f
                                        currentCategoryName = it.name
                                    }
                                )
                            }
                        } else {
                            SettingsSubScreenContent(
                                category = targetCategory,
                                snackbarHostState = snackbarHostState,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        val progress = if (backSwipeProgress > 0f) {
                                            backSwipeProgress
                                        } else {
                                            smoothBackProgress
                                        }
                                        translationX = progress * 48.dp.toPx()
                                        alpha = 1f - progress * 0.18f
                                    }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VerticalInkRuleLine(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = SongDesignTokens.RuleAlpha)
) {
    val thickness = SongDesignTokens.RuleLineWidth.dp
    val pixel = with(LocalDensity.current) { 1.toDp() }
    Canvas(
        modifier = modifier
            .fillMaxHeight()
            .width(maxOf(thickness, pixel))
    ) {
        drawLine(
            color = color,
            start = Offset(center.x, 0f),
            end = Offset(center.x, size.height),
            strokeWidth = thickness.toPx()
        )
    }
}

@Composable
private fun SettingsSubScreenContent(
    category: SettingsCategory,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier
) {
    when (category) {
        SettingsCategory.APPEARANCE -> AppearanceSettingsContent(
            modifier = modifier
        )
        SettingsCategory.WIDGET -> WidgetSettingsContent(
            modifier = modifier
        )
        SettingsCategory.DISPLAY -> DisplaySettingsContent(
            modifier = modifier
        )
        SettingsCategory.CATEGORIES -> CategoryManagementContent(
            snackbarHostState = snackbarHostState,
            modifier = modifier
        )
        SettingsCategory.REMINDERS -> ReminderSettingsContent(
            modifier = modifier
        )
        SettingsCategory.MILESTONES -> MilestoneNodesSettingsContent(
            modifier = modifier
        )
        SettingsCategory.DATA -> DataSettingsContent(
            snackbarHostState = snackbarHostState,
            modifier = modifier
        )
        SettingsCategory.ABOUT -> AboutSettingsContent(
            snackbarHostState = snackbarHostState,
            modifier = modifier
        )
    }
}

@Composable
fun SettingsCategoryList(
    onCategoryClick: (SettingsCategory) -> Unit,
    modifier: Modifier = Modifier,
    selectedCategory: SettingsCategory? = null
) {
    Column(
        modifier = modifier
            .widthIn(max = SongDesignTokens.ContentMaxWidth.dp)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.Top
    ) {
        val summaries = rememberSettingsCategorySummaries()
        SettingsSectionGroup.entries.forEachIndexed { groupIndex, group ->
            val entries = SettingsCategory.entries.filter { it.group == group }
            Text(
                text = stringResource(group.titleRes),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(top = if (groupIndex == 0) 0.dp else 16.dp, bottom = 6.dp)
                    .semantics { heading() }
            )
            SongPaperSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(SongDesignTokens.RadiusMd.dp),
                backgroundColor = MaterialTheme.colorScheme.surface,
                borderColor = MaterialTheme.colorScheme.outline.copy(alpha = SongDesignTokens.BorderAlphaSoft)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    entries.forEachIndexed { entryIndex, category ->
                        SettingsCategoryRow(
                            category = category,
                            onClick = { onCategoryClick(category) },
                            selected = category == selectedCategory,
                            summary = summaries[category]
                        )
                        if (entryIndex < entries.lastIndex) {
                            InkRuleLine(modifier = Modifier.padding(start = 50.dp, end = 14.dp))
                        }
                    }
                }
            }
        }
    }
}
