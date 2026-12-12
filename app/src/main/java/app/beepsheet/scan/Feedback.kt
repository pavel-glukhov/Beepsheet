package app.beepsheet.scan

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/** Beep and vibration for scan confirmations and duplicate alerts. */
class Feedback(context: Context) {
    private val tone: ToneGenerator? = try {
        ToneGenerator(AudioManager.STREAM_MUSIC, 90)
    } catch (_: RuntimeException) {
        null
    }

    private val vibrator: Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

    fun success(sound: Boolean, vibration: Boolean) {
        if (sound) tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 120)
        if (vibration) vibrator?.vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    fun error(sound: Boolean, vibration: Boolean) {
        if (sound) tone?.startTone(ToneGenerator.TONE_CDMA_ABBR_ALERT, 400)
        if (vibration) vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 250, 120, 250), -1))
    }

    fun release() {
        tone?.release()
    }
}

@Composable
fun rememberFeedback(): Feedback {
    val context = LocalContext.current
    val feedback = remember { Feedback(context.applicationContext) }
    DisposableEffect(feedback) { onDispose { feedback.release() } }
    return feedback
}
