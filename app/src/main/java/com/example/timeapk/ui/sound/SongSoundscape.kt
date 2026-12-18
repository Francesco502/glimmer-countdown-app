package com.example.timeapk.ui.sound

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import androidx.annotation.RawRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.timeapk.R
import com.example.timeapk.TimeApplication
import java.util.EnumMap
import java.util.concurrent.ConcurrentHashMap

enum class SongSoundEffect(
    @param:RawRes val rawResId: Int,
    val volume: Float
) {
    Action(rawResId = R.raw.song_foley_tap, volume = 0.24f),
    PageTurn(rawResId = R.raw.song_foley_paper, volume = 0.22f),
    Commit(rawResId = R.raw.song_foley_commit, volume = 0.26f),
    SealStamp(rawResId = R.raw.song_foley_seal, volume = 0.28f)
}

class SongSoundController internal constructor(
    private val context: Context?,
    private val enabled: Boolean
) {
    fun play(effect: SongSoundEffect) {
        if (!enabled) return
        val appContext = context ?: return
        SongSoundscape.play(appContext, effect, enabled = true)
    }

    fun preview(effect: SongSoundEffect) {
        val appContext = context ?: return
        SongSoundscape.preview(appContext, effect)
    }
}

@Composable
fun rememberSongSoundscape(): SongSoundController {
    val context = LocalContext.current.applicationContext
    val app = context as? TimeApplication
    if (app == null) {
        return remember(context) { SongSoundController(context = context, enabled = false) }
    }
    val enabled by app.userPrefs.songSoundEnabledFlow.collectAsStateWithLifecycle(initialValue = false)
    return remember(context, enabled) {
        SongSoundController(context = context, enabled = enabled)
    }
}

object SongSoundscape {
    private const val MAX_STREAMS = 3
    private val lock = Any()
    @Volatile
    private var soundPool: SoundPool? = null
    private val effectToSampleId = EnumMap<SongSoundEffect, Int>(SongSoundEffect::class.java)
    private val loadedSampleIds = ConcurrentHashMap.newKeySet<Int>()
    @Volatile
    private var pendingEffect: SongSoundEffect? = null

    fun ensureInitialized(context: Context) {
        if (soundPool != null) return
        val appContext = context.applicationContext ?: context
        synchronized(lock) {
            if (soundPool != null) return
            runCatching {
                val pool = SoundPool.Builder()
                    .setMaxStreams(MAX_STREAMS)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .build()
                pool.setOnLoadCompleteListener { loadedPool, sampleId, status ->
                    if (status != 0) return@setOnLoadCompleteListener
                    loadedSampleIds.add(sampleId)
                    val pending = pendingEffect
                    if (pending != null && effectToSampleId[pending] == sampleId) {
                        pendingEffect = null
                        runCatching {
                            loadedPool.play(sampleId, pending.volume, pending.volume, 1, 0, 1f)
                        }
                    }
                }
                SongSoundEffect.entries.forEach { effect ->
                    val sampleId = pool.load(appContext, effect.rawResId, 1)
                    if (sampleId > 0) {
                        effectToSampleId[effect] = sampleId
                    }
                }
                soundPool = pool
            }
        }
    }

    fun play(context: Context, effect: SongSoundEffect, enabled: Boolean) {
        if (!enabled) return
        trigger(context, effect)
    }

    fun preview(context: Context, effect: SongSoundEffect) {
        trigger(context, effect)
    }

    private fun trigger(context: Context, effect: SongSoundEffect) {
        if (!isRingerModeNormal(context)) return
        ensureInitialized(context)
        val pool = soundPool ?: return
        val sampleId = effectToSampleId[effect] ?: return
        if (!loadedSampleIds.contains(sampleId)) {
            pendingEffect = effect
            return
        }
        runCatching {
            pool.play(sampleId, effect.volume, effect.volume, 1, 0, 1f)
        }
    }

    private fun isRingerModeNormal(context: Context): Boolean {
        return runCatching {
            val audioManager = context.getSystemService(AudioManager::class.java)
                ?: return@runCatching true
            audioManager.ringerMode == AudioManager.RINGER_MODE_NORMAL
        }.getOrDefault(false)
    }
}
