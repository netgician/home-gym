package com.netgician.homegym

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** One rest timer for the whole app. The phone buzzes when it runs out. */
object RestTimer {
    private val _endAt = MutableStateFlow<Long?>(null)
    val endAt: StateFlow<Long?> = _endAt

    fun start(seconds: Int) {
        if (seconds > 0) _endAt.value = SystemClock.elapsedRealtime() + seconds * 1000L
    }

    fun add(seconds: Int) {
        _endAt.value = _endAt.value?.plus(seconds * 1000L)
    }

    fun stop() {
        _endAt.value = null
    }
}

/** Seconds left on the rest timer, or null when it isn't running. */
@Composable
fun rememberRestRemaining(): Int? {
    val endAt by RestTimer.endAt.collectAsState()
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    val context = LocalContext.current
    LaunchedEffect(endAt) {
        val end = endAt ?: return@LaunchedEffect
        while (true) {
            now = SystemClock.elapsedRealtime()
            if (now >= end) {
                buzz(context)
                RestTimer.stop()
                break
            }
            delay(200)
        }
    }
    val end = endAt ?: return null
    return ((end - now + 999) / 1000).toInt().coerceAtLeast(0)
}

private fun buzz(context: Context) {
    val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }
    vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 350, 150, 350, 150, 350), -1))
}
