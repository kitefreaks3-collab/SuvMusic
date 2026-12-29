package com.suvojeet.suvmusic.studio

import android.app.Application
import android.content.Intent
import android.media.audiofx.AudioEffect
import android.provider.Settings
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import com.suvojeet.suvmusic.data.SessionManager
import com.suvojeet.suvmusic.player.NativeSpatialAudio
import com.suvojeet.suvmusic.player.PhoneEffectSession
import com.suvojeet.suvmusic.player.SpatialAudioProcessor
import com.suvojeet.suvmusic.player.musicAttributes
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class PhoneAudioTest {
    @Test fun musicIsEligibleForSystemProcessing() {
        val attrs = musicAttributes()
        assertEquals(C.USAGE_MEDIA, attrs.usage)
        assertEquals(C.AUDIO_CONTENT_TYPE_MUSIC, attrs.contentType)
        assertEquals(C.SPATIALIZATION_BEHAVIOR_AUTO, attrs.spatializationBehavior)
    }

    @Test fun modePreservesSavedEffectsAndRespectsExplicitChoices() {
        val prefs = mutablePreferencesOf()
        val phone = booleanPreferencesKey("use_phone_audio_effects")
        val ar = booleanPreferencesKey("audio_ar_enabled")
        assertTrue(SessionManager.playbackEffects(prefs, true).phone)
        assertFalse(SessionManager.playbackEffects(prefs, false).phone)
        prefs[ar] = true
        prefs[booleanPreferencesKey("volume_boost_enabled")] = true
        prefs[booleanPreferencesKey("volume_normalization_enabled")] = true
        val old = SessionManager.playbackEffects(prefs, true)
        assertTrue(old.spatial && old.boost && old.normalize && !old.phone)
        prefs[phone] = true
        val bypass = SessionManager.playbackEffects(prefs, true)
        assertTrue(bypass.phone)
        assertFalse(bypass.spatial || bypass.boost || bypass.normalize)
        prefs[phone] = false
        assertEquals(old, SessionManager.playbackEffects(prefs, true))
    }

    @Test fun phoneModeAndKaraokeUseMixerEvenWithSavedOffloadPreference() {
        val prefs = mutablePreferencesOf(booleanPreferencesKey("audio_offload_enabled") to true)
        assertFalse(SessionManager.playbackEffects(prefs, true).canOffload(false))
        prefs[booleanPreferencesKey("use_phone_audio_effects")] = false
        val app = SessionManager.playbackEffects(prefs, true)
        assertTrue(app.canOffload(false))
        assertFalse(app.canOffload(true))
    }

    @Test fun pcmPassesUnchangedAndUsesOnePitchStage() {
        var reads = 0
        val dsp = SpatialAudioProcessor(NativeSpatialAudio()) { reads++; 0f }
        dsp.setSpatialEnabled(true)
        dsp.setPlaybackParams(1.2f)
        dsp.phoneEffects = true
        dsp.configure(AudioProcessor.AudioFormat(48000, 2, C.ENCODING_PCM_16BIT))
        dsp.flush()
        val samples = ByteArray(2048) { (it * 13).toByte() }
        fun pass(): ByteArray {
            val input = ByteBuffer.allocateDirect(samples.size).order(ByteOrder.nativeOrder())
            input.put(samples)
            input.flip()
            dsp.queueInput(input)
            assertFalse(input.hasRemaining())
            val output = dsp.output
            return ByteArray(output.remaining()).also { output.get(it) }
        }
        assertArrayEquals(samples, pass())
        assertEquals(0, reads)
        assertEquals(1.2f, dsp.media3Pitch, 0f)
        dsp.setCenterReduction(80)
        assertFalse(samples.contentEquals(pass()))
        assertEquals(0, reads)
        dsp.phoneEffects = false
        assertEquals(1f, dsp.media3Pitch, 0f)
        pass()
        assertEquals(1, reads)
    }

    @Test fun routesAndShutdownBalanceValidSessions() {
        val events = mutableListOf<Intent>()
        val session = PhoneEffectSession("studio.test") { events.add(it) }
        session.update(false, 12)
        session.update(true, 0)
        session.update(true, -1)
        assertTrue(events.isEmpty())
        session.update(true, 13)
        session.update(true, 13)
        session.update(true, 26)
        session.update(false, 26)
        session.update(true, 51)
        session.update(true, 0)
        session.update(true, 52)
        session.close()
        session.close()
        assertEquals(listOf(13, 13, 26, 26, 51, 51, 52, 52),
            events.map { it.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, -1) })
        events.forEachIndexed { i, intent ->
            assertEquals(if (i % 2 == 0) AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION
                else AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION, intent.action)
            assertEquals("studio.test", intent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME))
            assertEquals(AudioEffect.CONTENT_TYPE_MUSIC, intent.getIntExtra(AudioEffect.EXTRA_CONTENT_TYPE, -1))
        }
    }

    @Test fun blockedEffectBroadcastCanRetryWithoutBreakingPlayback() {
        var attempts = 0
        val session = PhoneEffectSession("studio.test") {
            if (++attempts == 1) throw SecurityException("unavailable")
        }
        session.update(true, 3)
        session.update(true, 3)
        session.close()
        assertEquals(3, attempts)
    }

    @Test fun shortcutFallsBackToSystemSoundOnlyIfNeeded() {
        val app = Intent("test.moto.audio")
        val launches = mutableListOf<String?>()
        assertTrue(openAudioSettings(app) { launches.add(it.action) })
        assertTrue(openAudioSettings(null) { launches.add(it.action) })
        assertTrue(openAudioSettings(app) {
            if (it === app) throw SecurityException()
            launches.add(it.action)
        })
        assertEquals(listOf(app.action, Settings.ACTION_SOUND_SETTINGS, Settings.ACTION_SOUND_SETTINGS), launches)
        assertFalse(openAudioSettings(null) { throw android.content.ActivityNotFoundException() })
    }
}
