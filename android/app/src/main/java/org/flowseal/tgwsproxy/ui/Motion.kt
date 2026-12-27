package org.flowseal.tgwsproxy.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

// Short one-shot animations only; all of them are instant in battery saving mode.

/** A [millis] long tween, or no animation at all while battery saving is on. */
fun <T> motion(millis: Int = 220, delay: Int = 0): FiniteAnimationSpec<T> =
    if (PowerSave.active) snap() else tween(millis, delayMillis = delay)

/** Shrinks to [to] while [source] is pressed. Put it before clip and background. */
@Composable
fun Modifier.pressScale(source: InteractionSource, to: Float = 0.96f): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && !PowerSave.active) to else 1f, motion(110), label = "press")
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** Fades and lifts a card into place when it first appears; [delay] staggers neighbours. */
@Composable
fun Modifier.appear(delay: Int = 0): Modifier {
    val progress = remember { Animatable(if (PowerSave.active) 1f else 0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(260, delayMillis = delay)) }
    return graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * 14.dp.toPx()
    }
}
