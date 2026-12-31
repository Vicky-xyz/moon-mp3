package com.moon.player

import android.app.PendingIntent
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/** Background MediaLibraryService with Android Auto browse tree + Bluetooth/Headset auto-resume. */
@OptIn(UnstableApi::class)
class PlaybackService : MediaLibraryService() {
    private var session: MediaLibrarySession? = null
    private var btReceiver: BroadcastReceiver? = null

    private fun browsableItem(id: String, title: String, mediaType: Int): MediaItem =
        MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .setMediaType(mediaType)
                    .build()
            )
            .build()

    private val libraryCallback = object : MediaLibrarySession.Callback {
        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val root = browsableItem("root", "Moon", MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
            return Futures.immediateFuture(LibraryResult.ofItem(root, params))
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val songs = Library.load(this@PlaybackService)
            val items: List<MediaItem> = when {
                parentId == "root" -> listOf(
                    browsableItem("all", "All Songs (${songs.size})", MediaMetadata.MEDIA_TYPE_FOLDER_MIXED),
                    browsableItem("fav", "Favorites", MediaMetadata.MEDIA_TYPE_FOLDER_MIXED),
                    browsableItem("playlists", "Playlists", MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS),
                    browsableItem("albums", "Albums", MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS),
                    browsableItem("artists", "Artists", MediaMetadata.MEDIA_TYPE_FOLDER_ARTISTS),
                )
                parentId == "all" -> songs.map { it.toMediaItem() }
                parentId == "fav" -> songs.filter { it.fav }.map { it.toMediaItem() }
                parentId == "playlists" -> Library.loadPlaylists(this@PlaybackService).map {
                    browsableItem("pl:${it.id}", it.name, MediaMetadata.MEDIA_TYPE_PLAYLIST)
                }
                parentId.startsWith("pl:") -> {
                    val plId = parentId.removePrefix("pl:")
                    val byUri = songs.associateBy { it.uri }
                    Library.loadPlaylists(this@PlaybackService)
                        .firstOrNull { it.id == plId }
                        ?.uris?.mapNotNull { byUri[it]?.toMediaItem() }
                        ?: emptyList()
                }
                parentId == "albums" -> songs.groupBy { it.album.ifBlank { "Unknown Album" } }.keys.sorted().map {
                    browsableItem("alb:$it", it, MediaMetadata.MEDIA_TYPE_ALBUM)
                }
                parentId.startsWith("alb:") -> {
                    val alb = parentId.removePrefix("alb:")
                    songs.filter { it.album.ifBlank { "Unknown Album" } == alb }.map { it.toMediaItem() }
                }
                parentId == "artists" -> songs.groupBy { it.artist.ifBlank { "Unknown artist" } }.keys.sorted().map {
                    browsableItem("art:$it", it, MediaMetadata.MEDIA_TYPE_ARTIST)
                }
                parentId.startsWith("art:") -> {
                    val art = parentId.removePrefix("art:")
                    songs.filter { it.artist.ifBlank { "Unknown artist" } == art }.map { it.toMediaItem() }
                }
                else -> emptyList()
            }
            val start = (page * pageSize).coerceAtMost(items.size)
            val end = (start + pageSize).coerceAtMost(items.size)
            return Futures.immediateFuture(LibraryResult.ofItemList(ImmutableList.copyOf(items.subList(start, end)), params))
        }
    }

    override fun onCreate() {
        super.onCreate()
        val provider = DefaultMediaNotificationProvider.Builder(this).build()
        provider.setSmallIcon(R.drawable.ic_notif_disc)
        setMediaNotificationProvider(provider)

        val player = PlayerHolder.get(this)
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val s = MediaLibrarySession.Builder(this, player, libraryCallback)
            .setSessionActivity(open)
            .build()
        session = s
        addSession(s)

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val sp = context.getSharedPreferences("moon_settings", Context.MODE_PRIVATE)
                if (sp.getInt("btautoplay", 0) != 1) return
                val connected = when (intent.action) {
                    BluetoothDevice.ACTION_ACL_CONNECTED -> true
                    AudioManager.ACTION_HEADSET_PLUG -> intent.getIntExtra("state", 0) == 1
                    else -> false
                }
                if (connected) {
                    val pl = PlayerHolder.get(context)
                    if (pl.mediaItemCount == 0) {
                        val (q, idx) = Library.loadLastQueue(context)
                        if (q.isNotEmpty()) {
                            pl.setMediaItems(q.map { it.toMediaItem() }, idx.coerceIn(0, q.lastIndex), 0L)
                            pl.prepare()
                        }
                    }
                    if (pl.mediaItemCount > 0 && !pl.isPlaying) {
                        pl.play()
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(AudioManager.ACTION_HEADSET_PLUG)
        }
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        btReceiver = receiver
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = PlayerHolder.peek()
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        btReceiver?.let { try { unregisterReceiver(it) } catch (_: Throwable) {} }
        btReceiver = null
        session?.release()
        session = null
        val p = PlayerHolder.peek()
        if (p != null && !p.isPlaying) {
            PlayerHolder.release()
        }
        super.onDestroy()
    }

    companion object {
        fun start(ctx: Context) {
            val intent = Intent(ctx, PlaybackService::class.java)
            try {
                ContextCompat.startForegroundService(ctx, intent)
            } catch (_: Throwable) {
                try { ctx.startService(intent) } catch (_: Throwable) {}
            }
        }
    }
}
