package com.sour.duoremote.ui.streaming

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * Direct haptic/sound feedback for the custom keyboard and pointer controls.
 *
 * The generic feedbackAction only fires on click (release) and uses Compose's light
 * TextHandleMove haptic; on the Duo that is barely perceptible. This helper drives the real
 * Vibrator on pointer-down with a short one-shot pulse, and keeps optional key click routed
 * through the system key-click sound.
 */
class KeyboardFeedback(context: Context) {
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Vibrator::class.java)
    }
    private val audioManager = context.getSystemService(AudioManager::class.java)

    fun tap(hapticEnabled: Boolean, soundEnabled: Boolean) {
        vibrate(hapticEnabled, 12L)
        click(soundEnabled)
    }

    fun repeatTick(hapticEnabled: Boolean, soundEnabled: Boolean) {
        vibrate(hapticEnabled, 8L)
        click(soundEnabled)
    }

    fun click(soundEnabled: Boolean) {
        if (!soundEnabled) return
        runCatching { audioManager?.playSoundEffect(AudioManager.FX_KEY_CLICK) }
    }

    private fun vibrate(enabled: Boolean, durationMs: Long) {
        if (!enabled) return
        val device = vibrator ?: return
        if (!device.hasVibrator()) return
        runCatching {
            device.vibrate(
                VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE),
            )
        }
    }
}

@Composable
fun rememberKeyboardFeedback(): KeyboardFeedback {
    val context = LocalContext.current
    return remember(context) { KeyboardFeedback(context.applicationContext) }
}
