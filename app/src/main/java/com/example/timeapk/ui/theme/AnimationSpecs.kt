package com.example.timeapk.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset

object AnimationSpecs {
    const val DurationMicroMs = SongDesignTokens.MotionFastMs
    const val DurationSmallMs = SongDesignTokens.MotionNormalMs
    const val DurationMediumMs = SongDesignTokens.MotionSlowMs
    const val DurationHandscrollMs = 260
    const val DurationMistMs = 240

    @Volatile
    private var reducedMotionEnabled: Boolean = false

    val EaseOut = LinearOutSlowInEasing
    val EaseIn = FastOutSlowInEasing
    val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)

    private fun effectiveDuration(duration: Int): Int = if (reducedMotionEnabled) 0 else duration

    fun setReducedMotionEnabled(enabled: Boolean) {
        reducedMotionEnabled = enabled
    }

    fun responsiveScale(target: Float): Float = if (reducedMotionEnabled) 1f else target

    fun responsiveAlpha(target: Float): Float = if (reducedMotionEnabled) 1f else target

    fun microTween() = tween<Float>(effectiveDuration(DurationMicroMs), easing = EaseOut)

    fun smallTween() = tween<Float>(effectiveDuration(DurationSmallMs), easing = EaseOut)

    fun smallTweenDp() = tween<Dp>(effectiveDuration(DurationSmallMs), easing = EaseOut)

    fun smallTweenColor() = tween<androidx.compose.ui.graphics.Color>(effectiveDuration(DurationSmallMs), easing = EaseOut)

    fun mediumTween() = tween<Float>(effectiveDuration(DurationMediumMs), easing = EaseOut)

    fun mediumTweenIntOffset() = tween<IntOffset>(effectiveDuration(DurationMediumMs), easing = EaseOut)

    fun handscrollTween() = tween<Float>(effectiveDuration(DurationHandscrollMs), easing = EaseOut)

    fun handscrollTweenIntOffset() = tween<IntOffset>(effectiveDuration(DurationHandscrollMs), easing = EaseOut)

    fun lateralTweenIntOffset() = tween<IntOffset>(effectiveDuration(DurationHandscrollMs), easing = EmphasizedDecelerate)

    fun modalSheetTweenIntOffset() = tween<IntOffset>(effectiveDuration(DurationMediumMs), easing = EmphasizedDecelerate)

    fun mistDissolveTween() = tween<Float>(effectiveDuration(DurationMistMs), easing = EaseOut)

    private val springButtonDefault = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow
    )

    private val springSnappyDefault = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMedium
    )

    private val springGentleDefault = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessLow
    )

    private val springItemDefault = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessLow
    )

    private val springItemPlacementDefault = spring<IntOffset>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessLow
    )

    private val springButtonReduced = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessHigh
    )

    private val springItemReduced = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessHigh
    )

    private val springItemPlacementReduced = spring<IntOffset>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessHigh
    )

    val springButton: FiniteAnimationSpec<Float>
        get() = if (reducedMotionEnabled) springButtonReduced else springButtonDefault

    val springSnappy: FiniteAnimationSpec<Float>
        get() = if (reducedMotionEnabled) springButtonReduced else springSnappyDefault

    val springGentle: FiniteAnimationSpec<Float>
        get() = if (reducedMotionEnabled) springButtonReduced else springGentleDefault

    val springItem: FiniteAnimationSpec<Float>
        get() = if (reducedMotionEnabled) springItemReduced else springItemDefault

    val springItemPlacement: FiniteAnimationSpec<IntOffset>
        get() = if (reducedMotionEnabled) springItemPlacementReduced else springItemPlacementDefault
}
