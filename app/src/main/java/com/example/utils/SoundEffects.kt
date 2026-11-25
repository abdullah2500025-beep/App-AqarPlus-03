package com.example.utils

import android.content.Context
import android.media.MediaPlayer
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
}
