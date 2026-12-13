package com.zepinto.trauteia

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** What the song in the hummer's ears is doing. */
enum class Audio {
    /** Nothing asked for yet (no headphones: the song does not start by itself). */
    IDLE,
    LOADING,
    PLAYING,
    /** The 30 seconds are over. */
    ENDED,
    /** No network, or Deezer has no preview of this song: hum it from memory. */
    FAILED,
}

/**
 * Where the 30 second previews come from: Deezer's public API, asked for the track when its song comes up. The
 * address of a preview only works for some minutes, so it is never stored.
 */
object Deezer {
    fun previewUrl(song: Song): String? {
        val direct = runCatching { get("https://api.deezer.com/track/${song.id}")?.optString("preview") }.getOrNull()
        if (!direct.isNullOrBlank()) return direct
        // the track may have been withdrawn or replaced: look the song up by name
        val q = URLEncoder.encode("artist:\"${song.artist}\" track:\"${song.title}\"", "UTF-8")
        val found = runCatching { get("https://api.deezer.com/search?limit=5&q=$q")?.optJSONArray("data") }.getOrNull() ?: return null
        for (i in 0 until found.length()) {
            val preview = found.optJSONObject(i)?.optString("preview")
            if (!preview.isNullOrBlank()) return preview
        }
        return null
    }

    private fun get(address: String): JSONObject? {
        val c = URL(address).openConnection() as HttpURLConnection
        return try {
            c.connectTimeout = 6000
            c.readTimeout = 6000
            if (c.responseCode != 200) null else JSONObject(c.inputStream.bufferedReader().use { it.readText() })
        } finally {
            c.disconnect()
        }
    }
}

/** Plays the preview of one song at a time. All calls and all [onState] callbacks are on the main thread. */
class SongPlayer(private val scope: CoroutineScope, private val onState: (Audio) -> Unit) {
    private var player: MediaPlayer? = null
    private var loading: Job? = null
    private var song: Song? = null
    private var ready = false

    /** Start [song] from the beginning; if it is the one already loaded, it just plays again. */
    fun play(song: Song) {
        val p = player
        if (p != null && ready && this.song?.id == song.id) {
            runCatching { p.seekTo(0); p.start() }.onSuccess { onState(Audio.PLAYING) }.onFailure { load(song) }
        } else {
            load(song)
        }
    }

    private fun load(song: Song) {
        stop()
        this.song = song
        onState(Audio.LOADING)
        loading = scope.launch {
            val url = withContext(Dispatchers.IO) { Deezer.previewUrl(song) }
            if (url == null) {
                onState(Audio.FAILED)
                return@launch
            }
            runCatching {
                player = MediaPlayer().apply {
                    setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                    setOnPreparedListener { if (player === it) { ready = true; it.start(); onState(Audio.PLAYING) } }
                    setOnCompletionListener { if (player === it) onState(Audio.ENDED) }
                    setOnErrorListener { mp, _, _ -> if (player === mp) { stop(); onState(Audio.FAILED) }; true }
                    setDataSource(url)
                    prepareAsync()
                }
            }.onFailure {
                stop()
                onState(Audio.FAILED)
            }
        }
    }

    /** Silence, keeping the song loaded so that it can be played again at once. */
    fun pause() {
        val p = player ?: return
        if (ready) runCatching { if (p.isPlaying) { p.pause(); onState(Audio.ENDED) } }
    }

    fun stop() {
        loading?.cancel()
        loading = null
        player?.let { runCatching { it.release() } }
        player = null
        ready = false
        song = null
    }
}

/** Tells whether the sound goes to headphones (wired or wireless), so that only the hummer hears the song. */
class Headphones(context: Context, private val onChange: (Boolean) -> Unit) {
    private val manager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>?) = onChange(connected())
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>?) = onChange(connected())
    }

    init {
        manager.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
    }

    fun connected(): Boolean = manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.type in types }

    fun release() = manager.unregisterAudioDeviceCallback(callback)

    private val types = buildSet {
        add(AudioDeviceInfo.TYPE_WIRED_HEADSET)
        add(AudioDeviceInfo.TYPE_WIRED_HEADPHONES)
        add(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
        add(AudioDeviceInfo.TYPE_USB_HEADSET)
        add(AudioDeviceInfo.TYPE_HEARING_AID)
        if (Build.VERSION.SDK_INT >= 31) add(AudioDeviceInfo.TYPE_BLE_HEADSET)
    }
}
