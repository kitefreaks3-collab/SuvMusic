package com.suvojeet.suvmusic.player

import android.content.Intent
import android.media.audiofx.AudioEffect
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C

/** Let Android choose processing for this media route. Do not label stereo as spatial content. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal fun musicAttributes(): AudioAttributes =
    AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
        .setSpatializationBehavior(C.SPATIALIZATION_BEHAVIOR_AUTO)
        .build()

/**
 * Main-thread bridge for Android effect controllers. The OEM decides whether
 * to handle these broadcasts. Never attach an effect to global session zero.
 */
internal class PhoneEffectSession(
    private val packageName: String,
    private val broadcast: (Intent) -> Unit
) {
    private var opened = 0

    fun update(enabled: Boolean, sessionId: Int) {
        val next = if (enabled && sessionId > 0) sessionId else 0
        if (next == opened) return
        close()
        if (next > 0 && send(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION, next)) {
            opened = next
        }
    }

    fun close() {
        if (opened == 0) return
        send(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION, opened)
        opened = 0
    }

    private fun send(action: String, id: Int): Boolean {
        val intent = Intent(action)
            .putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
            .putExtra(AudioEffect.EXTRA_AUDIO_SESSION, id)
            .putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
        return try {
            broadcast(intent)
            true
        } catch (e: RuntimeException) {
            android.util.Log.w("PhoneEffectSession", "System effect controller unavailable", e)
            false
        }
    }
}
