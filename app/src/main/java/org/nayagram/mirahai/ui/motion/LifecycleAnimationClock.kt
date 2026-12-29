package org.nayagram.mirahai.ui.motion

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * Provides elapsed animation time in seconds that automatically pauses whenever
 * the host Lifecycle drops below STARTED (e.g., app backgrounded / screen off),
 * reducing battery and GPU usage.
 */
@Composable
fun rememberLifecycleAnimationTime(
    active: Boolean = true,
    targetFps: Int = 60
): State<Float> {
    val lifecycleOwner = LocalLifecycleOwner.current
    var isStarted by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            isStarted = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val timeSec = remember { mutableFloatStateOf(0f) }
    val minFrameNanos = remember(targetFps) {
        val clamped = targetFps.coerceIn(15, 60)
        1_000_000_000L / clamped
    }

    LaunchedEffect(active, isStarted, minFrameNanos) {
        if (!active || !isStarted) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nanos ->
                if (lastNanos == 0L) {
                    lastNanos = nanos
                } else {
                    val deltaNanos = nanos - lastNanos
                    if (deltaNanos >= minFrameNanos) {
                        val dt = (deltaNanos / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                        lastNanos = nanos
                        timeSec.floatValue += dt
                    }
                }
            }
        }
    }
    return timeSec
}
