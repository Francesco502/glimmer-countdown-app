package com.example.timeapk.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import com.example.timeapk.ui.theme.AnimationSpecs
import com.example.timeapk.ui.theme.SongDesignTokens

/**
 * 统一按压反馈：保持轻微尺度变化，主要依靠墨色和细线状态表达按下。
 */
@Composable
fun rememberPressScale(
    scaleDown: Float = SongDesignTokens.PressScaleSubtle,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() }
): Pair<Modifier, MutableInteractionSource> {
    val isPressed = interactionSource.collectIsPressedAsState().value
    val scale = animateFloatAsState(
        targetValue = if (isPressed) AnimationSpecs.responsiveScale(scaleDown) else 1f,
        animationSpec = AnimationSpecs.springButton,
        label = "pressScale"
    ).value
    val modifier = Modifier.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
    return modifier to interactionSource
}
