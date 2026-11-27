package com.example.utils

import android.content.Context
import android.media.MediaPlayer
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.R

object SoundEffects {
    fun playPaymentSound(context: Context) {
        runCatching {
            val appContext = context.applicationContext
            val player = MediaPlayer.create(appContext, R.raw.payment) ?: return
            player.setOnCompletionListener { mp ->
                runCatching { mp.release() }
            }
            player.setOnErrorListener { mp, _, _ ->
                runCatching { mp.release() }
                true
            }
            player.start()
        }
    }

    @Suppress("DEPRECATION")
    fun triggerReversalVibration(context: Context) {
        runCatching {
            val appContext = context.applicationContext
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator
            } else {
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator != null && vibrator.hasVibrator()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val effect = VibrationEffect.createWaveform(longArrayOf(0L, 45L, 45L, 80L), -1)
                    vibrator.vibrate(effect)
                } else {
                    vibrator.vibrate(90L)
                }
            }
        }
    }
}
