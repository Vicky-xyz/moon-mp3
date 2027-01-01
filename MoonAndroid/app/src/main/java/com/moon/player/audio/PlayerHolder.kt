package com.moon.player

import android.content.Context
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.media.audiofx.Visualizer
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.moon.player.online.InnerTubeClient
import com.moon.player.online.StreamDataSourceFactory
import com.moon.player.online.StreamResolver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/** Shared ExoPlayer + Dual-ExoPlayer crossfade + A-B loop + Bookmarks + Listening Stats + Rust DSP. */
object PlayerHolder {
    private var player: ExoPlayer? = null
    private var xfadePlayer: ExoPlayer? = null
    private var xfading = false
    private var xfadeTargetIdx = C.INDEX_UNSET
    private var xfadeSourceMediaId: String? = null

    private var eq: Equalizer? = null
    private var boost: BassBoost? = null
    private var virtualizerFx: Virtualizer? = null
    private var loudnessFx: LoudnessEnhancer? = null

    private var eqPreset = 0
    private var customEqBands = floatArrayOf(0f, 0f, 0f, 0f, 0f)
    private var boostStrength = 0
    private var virtualizerStrength = 0
    private var loudnessGainMb = 0
    private var replayGainEnabled = true
    @Volatile var resumeEnabled = true
    @Volatile private var currentReplayGainDb: Float? = null

    private var countedId: String? = null
    private var lastTrackId: String? = null
    private var lastRetriedMediaId: String? = null
    var halWarning by mutableStateOf<String?>(null)
    private var listenAccumMs = 0L
    private var scope: CoroutineScope = newScope()
    private var volumeJob: Job? = null
    private var vizJob: Job? = null
    private var appCtx: Context? = null

    // A-B Loop state
    var loopAMs by mutableLongStateOf(-1L)
    var loopBMs by mutableLongStateOf(-1L)

    var vizLevels by mutableStateOf(FloatArray(32))
    @Volatile var vizVisible = true
        set(value) {
            field = value
            syncVizLoop()
        }
    private var viz: Visualizer? = null
    private var vizWanted = false
    private var fft = ByteArray(0)
    private val smooth = FloatArray(32)

    fun peek(): ExoPlayer? = player

    var fadeMs by mutableLongStateOf(0L)
    var sleepEndAt by mutableLongStateOf(0L)
    var sleepAtTrackEnd by mutableStateOf(false)
    var sleepEnded by mutableIntStateOf(0)

    private fun newScope() = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private fun mediaAudioAttrs(): AudioAttributes = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
        .build()

    fun setLoopA() {
        val p = player ?: return
        loopAMs = p.currentPosition.coerceAtLeast(0L)
        if (loopBMs in 0..loopAMs) loopBMs = -1L
    }

    fun setLoopB() {
        val p = player ?: return
        val pos = p.currentPosition.coerceAtLeast(0L)
        if (loopAMs < 0L) loopAMs = 0L
        if (pos > loopAMs + 500L) loopBMs = pos
    }

    fun clearLoop() {
        loopAMs = -1L
        loopBMs = -1L
    }

    @OptIn(UnstableApi::class)
    fun get(ctx: Context): ExoPlayer {
        player?.let { return it }
        appCtx = ctx.applicationContext
        if (!scope.isActive) scope = newScope()
        val msf = DefaultMediaSourceFactory(StreamDataSourceFactory.create(ctx.applicationContext))
        val p = ExoPlayer.Builder(ctx.applicationContext)
            .setMediaSourceFactory(msf)
            .setAudioAttributes(mediaAudioAttrs(), true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        p.pauseAtEndOfMediaItems = false
        p.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                rebuildEffects()
                rebuildVisualizer()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!isPlaying) {
                    cancelCrossfade()
                    saveCurrentBookmark(p)
                } else {
                    p.currentMediaItem?.mediaId?.let { id ->
                        appCtx?.let { Library.recordRecentPlayAsync(it, id) }
                    }
                }
                refreshWidget()
                syncVolumeLoop()
                syncVizLoop()
            }

            override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
                refreshWidget()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                clearLoop()
                if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_SEEK) {
                    cancelCrossfade()
                }
                // Save bookmark for previous track if user switched away mid-track
                val prevId = lastTrackId
                if (prevId != null && prevId != mediaItem?.mediaId && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    appCtx?.let { Library.saveBookmarkAsync(it, prevId, 0L) }
                }
                lastTrackId = mediaItem?.mediaId

                // Restore bookmark if enabled and starting from 0
                val newId = mediaItem?.mediaId
                if (resumeEnabled && newId != null && reason != Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    val saved = appCtx?.let { Library.getBookmark(it, newId) } ?: 0L
                    if (saved > 5_000L && p.currentPosition < 2_000L) {
                        p.seekTo(saved)
                    }
                }
                if (newId != null) {
                    appCtx?.let { Library.recordRecentPlayAsync(it, newId) }
                }

                refreshWidget()
                appCtx?.let { Library.saveLastIndex(it, p.currentMediaItemIndex, mediaItem) }
                val auto = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                    reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT
                if (sleepAtTrackEnd && auto) {
                    p.pause()
                    sleepAtTrackEnd = false
                    sleepEnded += 1
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val id = p.currentMediaItem?.mediaId ?: return
                if (InnerTubeClient.isOnlineUri(id) && lastRetriedMediaId != id) {
                    lastRetriedMediaId = id
                    StreamResolver.invalidate(InnerTubeClient.extractVideoId(id))
                    p.prepare()
                    p.play()
                }
            }
        })
        player = p
        rebuildEffects()
        syncVolumeLoop()
        syncVizLoop()
        return p
    }

    private fun saveCurrentBookmark(p: ExoPlayer) {
        if (!resumeEnabled) return
        val id = p.currentMediaItem?.mediaId ?: return
        val pos = p.currentPosition
        val dur = p.duration
        if (dur > 30_000L && pos in 5_000L..(dur - 8_000L)) {
            appCtx?.let { Library.saveBookmarkAsync(it, id, pos) }
        } else if (dur > 0L && pos >= dur - 8_000L) {
            appCtx?.let { Library.saveBookmarkAsync(it, id, 0L) }
        }
    }

    @OptIn(UnstableApi::class)
    private fun getOrCreateXfadePlayer(): ExoPlayer? {
        xfadePlayer?.let { return it }
        val ctx = appCtx ?: return null
        val msf = DefaultMediaSourceFactory(StreamDataSourceFactory.create(ctx))
        val xp = ExoPlayer.Builder(ctx)
            .setMediaSourceFactory(msf)
            .setAudioAttributes(mediaAudioAttrs(), false)
            .setHandleAudioBecomingNoisy(false)
            .build()
        xfadePlayer = xp
        return xp
    }

    fun cancelCrossfade() {
        if (!xfading && xfadePlayer == null) return
        xfading = false
        xfadeTargetIdx = C.INDEX_UNSET
        xfadeSourceMediaId = null
        try {
            xfadePlayer?.stop()
            xfadePlayer?.clearMediaItems()
        } catch (_: Throwable) {
        }
    }

    fun release() {
        player?.let { saveCurrentBookmark(it) }
        cancelCrossfade()
        clearLoop()
        volumeJob?.cancel()
        volumeJob = null
        vizJob?.cancel()
        vizJob = null
        scope.cancel()
        try { viz?.release() } catch (_: Throwable) {}
        try { eq?.release() } catch (_: Throwable) {}
        try { boost?.release() } catch (_: Throwable) {}
        try { virtualizerFx?.release() } catch (_: Throwable) {}
        try { loudnessFx?.release() } catch (_: Throwable) {}
        try { xfadePlayer?.release() } catch (_: Throwable) {}
        try { player?.release() } catch (_: Throwable) {}
        viz = null
        eq = null
        boost = null
        virtualizerFx = null
        loudnessFx = null
        xfadePlayer = null
        player = null
        countedId = null
    }

    fun startSleep(minutes: Int) {
        sleepAtTrackEnd = false
        sleepEndAt = SystemClock.elapsedRealtime() + minutes * 60_000L
        syncVolumeLoop()
    }

    fun sleepAtEndOfTrack() {
        sleepEndAt = 0L
        sleepAtTrackEnd = true
        syncVolumeLoop()
    }

    fun cancelSleep() {
        sleepEndAt = 0L
        sleepAtTrackEnd = false
        syncVolumeLoop()
    }

    fun setTrackReplayGain(db: Float?) {
        currentReplayGainDb = db
        applyLoudnessAndReplayGain()
    }

    fun setEffects(
        preset: Int,
        bass: Int,
        virtualizer: Int = virtualizerStrength,
        loudnessMb: Int = loudnessGainMb,
        customEq: List<Float>? = null,
        replayGainOn: Boolean = replayGainEnabled,
    ) {
        eqPreset = preset
        boostStrength = bass.coerceIn(0, 1000)
        virtualizerStrength = virtualizer.coerceIn(0, 1000)
        loudnessGainMb = loudnessMb.coerceIn(0, 2000)
        replayGainEnabled = replayGainOn
        if (customEq != null && customEq.size == 5) {
            customEqBands = customEq.toFloatArray()
        }
        rebuildEffects()
    }

    private fun replayGainLinearScale(): Float {
        if (!replayGainEnabled) return 1f
        val db = currentReplayGainDb ?: return 1f
        return if (db < 0f) 10.0.pow(db.coerceAtLeast(-12f) / 20.0).toFloat().coerceIn(0.25f, 1f) else 1f
    }

    private fun totalLoudnessMb(): Int {
        val rgBoostMb = if (replayGainEnabled) {
            val db = currentReplayGainDb ?: 0f
            if (db > 0f) (db.coerceAtMost(9f) * 100f).toInt() else 0
        } else 0
        val maxSafeMb = if (eqPreset != 0 || boostStrength > 500) 1400 else 2000
        return (loudnessGainMb + rgBoostMb).coerceIn(0, maxSafeMb)
    }

    private fun applyLoudnessAndReplayGain() {
        val targetMb = totalLoudnessMb()
        try {
            loudnessFx?.let { fx ->
                fx.setTargetGain(targetMb)
                fx.enabled = targetMb > 0
            }
        } catch (_: Throwable) {
        }
        val p = player ?: return
        if (!xfading && sleepEndAt == 0L) {
            val base = replayGainLinearScale()
            if (abs(p.volume - base) > 0.01f) p.volume = base
        }
    }

    private fun refreshWidget() {
        try { appCtx?.let { MoonWidget.update(it) } } catch (_: Throwable) {}
    }

    fun setVisualizer(on: Boolean) {
        vizWanted = on
        rebuildVisualizer()
    }

    private fun rebuildVisualizer() {
        try { viz?.release() } catch (_: Throwable) {}
        viz = null
        if (!vizWanted) {
            syncVizLoop()
            return
        }
        val p = player ?: return
        val id = p.audioSessionId
        if (id == C.AUDIO_SESSION_ID_UNSET) return
        try {
            val v = Visualizer(id)
            val range = Visualizer.getCaptureSizeRange()
            v.setCaptureSize(1024.coerceIn(range[0], range[1]))
            v.setEnabled(true)
            fft = ByteArray(v.captureSize)
            viz = v
        } catch (_: Throwable) {
        }
        syncVizLoop()
    }

    private fun syncVizLoop() {
        val p = player
        val shouldRun = p != null && viz != null && vizVisible && p.isPlaying
        if (!shouldRun) {
            vizJob?.cancel()
            vizJob = null
            return
        }
        if (vizJob?.isActive == true) return
        vizJob = scope.launch {
            while (isActive) {
                delay(40)
                val v = viz ?: break
                val pl = player ?: break
                if (!vizVisible || !pl.isPlaying) break
                if (v.getFft(fft) != Visualizer.SUCCESS) continue
                vizLevels = MoonCore.processFft(fft, smooth)
            }
        }
    }

    private fun syncVolumeLoop() {
        val p = player
        val shouldRun = p != null && (p.isPlaying || sleepEndAt > 0L)
        if (!shouldRun) {
            volumeJob?.cancel()
            volumeJob = null
            cancelCrossfade()
            if (p != null) {
                val base = replayGainLinearScale()
                if (abs(p.volume - base) > 0.01f) p.volume = base
            }
            return
        }
        if (volumeJob?.isActive == true) return
        volumeJob = scope.launch {
            while (isActive) {
                delay(60)
                val pl = player ?: break
                val cur = pl.currentMediaItem?.mediaId
                val posMs = pl.currentPosition
                val durMs = pl.duration

                // A-B Loop enforcement
                if (pl.isPlaying && loopAMs >= 0L && loopBMs > loopAMs && posMs >= loopBMs) {
                    pl.seekTo(loopAMs)
                    continue
                }

                // Listening stats accumulation (flush every 5s)
                if (pl.isPlaying) {
                    listenAccumMs += 60L
                    if (listenAccumMs >= 5_000L) {
                        val delta = listenAccumMs
                        listenAccumMs = 0L
                        appCtx?.let { Library.addListenMsAsync(it, delta) }
                    }
                }

                if (posMs < 3_000L) {
                    countedId = null
                } else if (cur != null && cur != countedId && pl.isPlaying && posMs > 15_000L) {
                    countedId = cur
                    appCtx?.let { Library.incPlayAsync(it, cur) }
                }

                val sleepLeft = if (sleepEndAt > 0L) sleepEndAt - SystemClock.elapsedRealtime() else -1L
                val sleepScale = if (sleepLeft in 1..7_999) (sleepLeft / 8000f).coerceIn(0f, 1f) else 1f
                if (sleepEndAt > 0L && sleepLeft <= 0L) {
                    cancelCrossfade()
                    pl.pause()
                    sleepEndAt = 0L
                    sleepEnded += 1
                    pl.volume = replayGainLinearScale()
                    continue
                }

                val baseVol = replayGainLinearScale() * sleepScale

                val remaining = if (durMs > 0L) durMs - posMs else -1L
                if (fadeMs > 0L && pl.isPlaying && loopBMs < 0L && durMs > fadeMs * 2 && remaining in 1..fadeMs && pl.hasNextMediaItem() && !sleepAtTrackEnd) {
                    if (!xfading || xfadeSourceMediaId != cur) {
                        val nextIdx = pl.nextMediaItemIndex
                        if (nextIdx != C.INDEX_UNSET) {
                            val nextItem = pl.getMediaItemAt(nextIdx)
                            val xp = getOrCreateXfadePlayer()
                            if (xp != null) {
                                xfading = true
                                xfadeTargetIdx = nextIdx
                                xfadeSourceMediaId = cur
                                xp.playbackParameters = pl.playbackParameters
                                xp.volume = 0f
                                xp.setMediaItem(nextItem, 0L)
                                xp.prepare()
                                xp.play()
                            }
                        }
                    }
                    if (xfading) {
                        val t = (1f - remaining.toFloat() / fadeMs.toFloat()).coerceIn(0f, 1f)
                        val outGain = cos(t * PI / 2.0).toFloat().coerceIn(0f, 1f)
                        val inGain = sin(t * PI / 2.0).toFloat().coerceIn(0f, 1f)
                        pl.volume = baseVol * outGain
                        xfadePlayer?.volume = baseVol * inGain
                        if (remaining <= 180L && xfadeTargetIdx != C.INDEX_UNSET) {
                            val handoffPos = xfadePlayer?.currentPosition?.coerceAtLeast(0L) ?: 0L
                            val targetIdx = xfadeTargetIdx
                            cancelCrossfade()
                            pl.volume = baseVol
                            pl.seekTo(targetIdx, handoffPos)
                        }
                    }
                } else {
                    if (xfading) cancelCrossfade()
                    val targetVol = if (fadeMs > 0L) baseVol else MoonCore.computeVolume(posMs, durMs, 0L, sleepLeft, pl.isPlaying) * replayGainLinearScale()
                    if (abs(pl.volume - targetVol) > 0.01f) pl.volume = targetVol
                }

                if (!pl.isPlaying && sleepEndAt == 0L) break
            }
        }
    }

    private fun rebuildEffects() {
        val p = player ?: return
        val id = p.audioSessionId
        if (id == C.AUDIO_SESSION_ID_UNSET) return
        try { eq?.release() } catch (_: Throwable) {}
        try { boost?.release() } catch (_: Throwable) {}
        try { virtualizerFx?.release() } catch (_: Throwable) {}
        try { loudnessFx?.release() } catch (_: Throwable) {}
        eq = null; boost = null; virtualizerFx = null; loudnessFx = null

        try {
            val e = Equalizer(0, id)
            val n = e.numberOfBands.toInt()
            val range = e.bandLevelRange
            val bands = if (eqPreset < 0) {
                MoonCore.interpolateCustomEq(customEqBands, n, range[0].toInt(), range[1].toInt())
            } else {
                MoonCore.interpolateEq(eqPreset, n, range[0].toInt(), range[1].toInt())
            }
            for (b in bands.indices) e.setBandLevel(b.toShort(), bands[b].toShort())
            e.enabled = true
            eq = e
        } catch (_: Throwable) {}

        try {
            val bb = BassBoost(0, id)
            if (bb.strengthSupported) {
                bb.setStrength(boostStrength.coerceIn(0, 1000).toShort())
                bb.enabled = boostStrength > 0
            }
            boost = bb
        } catch (_: Throwable) {}

        try {
            @Suppress("DEPRECATION")
            val virt = Virtualizer(0, id)
            if (virt.strengthSupported) {
                virt.setStrength(virtualizerStrength.coerceIn(0, 1000).toShort())
                virt.enabled = virtualizerStrength > 0
            }
            virtualizerFx = virt
        } catch (_: Throwable) {}

        try {
            val le = LoudnessEnhancer(id)
            val targetMb = totalLoudnessMb()
            le.setTargetGain(targetMb)
            le.enabled = targetMb > 0
            loudnessFx = le
        } catch (_: Throwable) {}

        applyLoudnessAndReplayGain()
    }
}
