package com.moon.player

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject

data class TagOverride(val title: String, val artist: String, val album: String)

/** Native SQLite catalog (v2) with blacklist, recent plays, bookmarks, tag overrides, stats & JSON backup. */
class MoonDb private constructor(ctx: Context) : SQLiteOpenHelper(ctx, "moon_library.db", null, 2) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE songs (
                uri TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                artist TEXT NOT NULL,
                album TEXT NOT NULL,
                duration_ms INTEGER NOT NULL,
                fav INTEGER NOT NULL DEFAULT 0,
                path TEXT NOT NULL DEFAULT '',
                sort_order INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_songs_order ON songs(sort_order)")
        db.execSQL("CREATE INDEX idx_songs_fav ON songs(fav)")
        db.execSQL("CREATE TABLE playlists (id TEXT PRIMARY KEY, name TEXT NOT NULL, sort_order INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE TABLE playlist_items (playlist_id TEXT NOT NULL, uri TEXT NOT NULL, pos INTEGER NOT NULL, PRIMARY KEY (playlist_id, pos))")
        db.execSQL("CREATE TABLE plays (uri TEXT PRIMARY KEY, count INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE TABLE hidden (uri TEXT PRIMARY KEY)")
        db.execSQL("CREATE TABLE folders (uri TEXT PRIMARY KEY, pos INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE TABLE last_queue (pos INTEGER PRIMARY KEY, uri TEXT NOT NULL)")
        db.execSQL("CREATE TABLE meta (k TEXT PRIMARY KEY, v TEXT)")
        createV2Tables(db)
    }

    private fun createV2Tables(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS blacklist (folder TEXT PRIMARY KEY)")
        db.execSQL("CREATE TABLE IF NOT EXISTS recent_plays (uri TEXT PRIMARY KEY, played_at INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS bookmarks (uri TEXT PRIMARY KEY, pos_ms INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS custom_tags (uri TEXT PRIMARY KEY, title TEXT NOT NULL, artist TEXT NOT NULL, album TEXT NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS saf_lyrics (base_key TEXT PRIMARY KEY, uri TEXT NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            createV2Tables(db)
        }
    }

    fun migrateFromPrefsIfNeeded(ctx: Context) {
        if (getMeta("migrated_prefs") == "1") return
        val sp = ctx.getSharedPreferences("moon_library", Context.MODE_PRIVATE)
        if (!sp.contains("songs") && !sp.contains("playlists") && !sp.contains("plays")) {
            setMeta("migrated_prefs", "1")
            return
        }
        try {
            val songs = mutableListOf<Song>()
            val sArr = JSONArray(sp.getString("songs", "[]"))
            for (i in 0 until sArr.length()) {
                val o = sArr.getJSONObject(i)
                songs.add(
                    Song(
                        o.getString("uri"),
                        o.optString("title", "Unknown track"),
                        o.optString("artist", "Unknown artist"),
                        o.optString("album", ""),
                        o.optLong("dur", 0L),
                        o.optBoolean("fav", false),
                        o.optString("path", ""),
                    )
                )
            }
            if (songs.isNotEmpty()) replaceSongs(songs)

            val playlists = mutableListOf<Playlist>()
            val pArr = JSONArray(sp.getString("playlists", "[]"))
            for (i in 0 until pArr.length()) {
                val o = pArr.getJSONObject(i)
                val u = o.optJSONArray("uris") ?: JSONArray()
                playlists.add(
                    Playlist(
                        o.getString("id"),
                        o.optString("name", "Playlist"),
                        List(u.length()) { j -> u.getString(j) }
                    )
                )
            }
            if (playlists.isNotEmpty()) replacePlaylists(playlists)

            val playsObj = JSONObject(sp.getString("plays", "{}"))
            val playsMap = HashMap<String, Int>()
            playsObj.keys().forEach { k -> playsMap[k] = playsObj.getInt(k) }
            if (playsMap.isNotEmpty()) replacePlays(playsMap)

            val hArr = JSONArray(sp.getString("hidden", "[]"))
            val hiddenSet = MutableList(hArr.length()) { hArr.getString(it) }.toSet()
            if (hiddenSet.isNotEmpty()) replaceHidden(hiddenSet)

            val fArr = JSONArray(sp.getString("folders", "[]"))
            val folderList = List(fArr.length()) { fArr.getString(it) }
            if (folderList.isNotEmpty()) replaceFolders(folderList)

            val lqArr = JSONArray(sp.getString("last_queue", "[]"))
            val lqList = List(lqArr.length()) { lqArr.getString(it) }
            if (lqList.isNotEmpty()) {
                saveLastQueue(
                    lqList,
                    sp.getInt("last_queue_idx", 0),
                    sp.getString("last_title", null),
                    sp.getString("last_artist", null),
                )
            }
        } catch (_: Throwable) {
        }
        setMeta("migrated_prefs", "1")
    }

    fun getAllSongs(): List<Song> {
        val out = ArrayList<Song>()
        readableDatabase.rawQuery(
            "SELECT uri, title, artist, album, duration_ms, fav, path FROM songs ORDER BY sort_order ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    Song(
                        uri = c.getString(0),
                        title = c.getString(1),
                        artist = c.getString(2),
                        album = c.getString(3),
                        durationMs = c.getLong(4),
                        fav = c.getInt(5) != 0,
                        path = c.getString(6),
                    )
                )
            }
        }
        return out
    }

    fun replaceSongs(songs: List<Song>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("songs", null, null)
            val stmt = db.compileStatement(
                "INSERT OR REPLACE INTO songs(uri, title, artist, album, duration_ms, fav, path, sort_order) VALUES(?,?,?,?,?,?,?,?)"
            )
            songs.forEachIndexed { idx, s ->
                stmt.clearBindings()
                stmt.bindString(1, s.uri)
                stmt.bindString(2, s.title)
                stmt.bindString(3, s.artist)
                stmt.bindString(4, s.album)
                stmt.bindLong(5, s.durationMs)
                stmt.bindLong(6, if (s.fav) 1L else 0L)
                stmt.bindString(7, s.path)
                stmt.bindLong(8, idx.toLong())
                stmt.executeInsert()
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun getPlaylists(): List<Playlist> {
        val db = readableDatabase
        val itemsByPl = HashMap<String, MutableList<String>>()
        db.rawQuery("SELECT playlist_id, uri FROM playlist_items ORDER BY pos ASC", null).use { c ->
            while (c.moveToNext()) {
                itemsByPl.getOrPut(c.getString(0)) { mutableListOf() }.add(c.getString(1))
            }
        }
        val out = mutableListOf<Playlist>()
        db.rawQuery("SELECT id, name FROM playlists ORDER BY sort_order ASC", null).use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0)
                out.add(Playlist(id, c.getString(1), itemsByPl[id] ?: emptyList()))
            }
        }
        return out
    }

    fun replacePlaylists(list: List<Playlist>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("playlist_items", null, null)
            db.delete("playlists", null, null)
            val pStmt = db.compileStatement("INSERT OR REPLACE INTO playlists(id, name, sort_order) VALUES(?,?,?)")
            val iStmt = db.compileStatement("INSERT OR REPLACE INTO playlist_items(playlist_id, uri, pos) VALUES(?,?,?)")
            list.forEachIndexed { idx, pl ->
                pStmt.clearBindings()
                pStmt.bindString(1, pl.id)
                pStmt.bindString(2, pl.name)
                pStmt.bindLong(3, idx.toLong())
                pStmt.executeInsert()
                pl.uris.forEachIndexed { pos, uri ->
                    iStmt.clearBindings()
                    iStmt.bindString(1, pl.id)
                    iStmt.bindString(2, uri)
                    iStmt.bindLong(3, pos.toLong())
                    iStmt.executeInsert()
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun getPlays(): Map<String, Int> {
        val out = HashMap<String, Int>()
        readableDatabase.rawQuery("SELECT uri, count FROM plays", null).use { c ->
            while (c.moveToNext()) out[c.getString(0)] = c.getInt(1)
        }
        return out
    }

    fun upsertPlay(uri: String, count: Int) {
        val cv = ContentValues().apply {
            put("uri", uri)
            put("count", count)
        }
        writableDatabase.insertWithOnConflict("plays", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun replacePlays(map: Map<String, Int>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("plays", null, null)
            val stmt = db.compileStatement("INSERT OR REPLACE INTO plays(uri, count) VALUES(?,?)")
            for ((k, v) in map) {
                stmt.clearBindings()
                stmt.bindString(1, k)
                stmt.bindLong(2, v.toLong())
                stmt.executeInsert()
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    // ----- recent plays & stats -----
    fun recordRecentPlay(uri: String, nowMs: Long = System.currentTimeMillis()) {
        val cv = ContentValues().apply {
            put("uri", uri)
            put("played_at", nowMs)
        }
        writableDatabase.insertWithOnConflict("recent_plays", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getRecentUris(limit: Int = 50): List<String> {
        val out = mutableListOf<String>()
        readableDatabase.rawQuery(
            "SELECT uri FROM recent_plays ORDER BY played_at DESC LIMIT ?",
            arrayOf(limit.toString())
        ).use { c ->
            while (c.moveToNext()) out.add(c.getString(0))
        }
        return out
    }

    fun addListenMs(deltaMs: Long) {
        if (deltaMs <= 0L) return
        val cur = getMeta("total_listen_ms")?.toLongOrNull() ?: 0L
        setMeta("total_listen_ms", (cur + deltaMs).toString())
    }

    fun getTotalListenMs(): Long = getMeta("total_listen_ms")?.toLongOrNull() ?: 0L

    // ----- bookmarks (resume position) -----
    fun saveBookmark(uri: String, posMs: Long) {
        if (posMs <= 3000L) {
            writableDatabase.delete("bookmarks", "uri = ?", arrayOf(uri))
            return
        }
        val cv = ContentValues().apply {
            put("uri", uri)
            put("pos_ms", posMs)
        }
        writableDatabase.insertWithOnConflict("bookmarks", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getBookmark(uri: String): Long {
        readableDatabase.rawQuery("SELECT pos_ms FROM bookmarks WHERE uri = ?", arrayOf(uri)).use { c ->
            return if (c.moveToFirst()) c.getLong(0) else 0L
        }
    }

    // ----- blacklist folders -----
    fun getBlacklist(): Set<String> {
        val out = HashSet<String>()
        readableDatabase.rawQuery("SELECT folder FROM blacklist", null).use { c ->
            while (c.moveToNext()) out.add(c.getString(0))
        }
        return out
    }

    fun replaceBlacklist(folders: Set<String>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("blacklist", null, null)
            val stmt = db.compileStatement("INSERT OR REPLACE INTO blacklist(folder) VALUES(?)")
            for (f in folders) {
                stmt.clearBindings()
                stmt.bindString(1, f)
                stmt.executeInsert()
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    // ----- custom tag overrides -----
    fun getTagOverrides(): Map<String, TagOverride> {
        val out = HashMap<String, TagOverride>()
        readableDatabase.rawQuery("SELECT uri, title, artist, album FROM custom_tags", null).use { c ->
            while (c.moveToNext()) {
                out[c.getString(0)] = TagOverride(c.getString(1), c.getString(2), c.getString(3))
            }
        }
        return out
    }

    fun saveTagOverride(uri: String, title: String, artist: String, album: String) {
        val cv = ContentValues().apply {
            put("uri", uri)
            put("title", title)
            put("artist", artist)
            put("album", album)
        }
        writableDatabase.insertWithOnConflict("custom_tags", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    // ----- SAF sidecar .lrc URI cache -----
    fun putSafLyrics(entries: List<Pair<String, String>>) {
        if (entries.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            val stmt = db.compileStatement("INSERT OR REPLACE INTO saf_lyrics(base_key, uri) VALUES(?,?)")
            for ((k, u) in entries) {
                stmt.clearBindings()
                stmt.bindString(1, k)
                stmt.bindString(2, u)
                stmt.executeInsert()
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun getSafLyricUri(baseKey: String): String? {
        readableDatabase.rawQuery("SELECT uri FROM saf_lyrics WHERE base_key = ?", arrayOf(baseKey)).use { c ->
            return if (c.moveToFirst()) c.getString(0) else null
        }
    }

    fun getHidden(): Set<String> {
        val out = HashSet<String>()
        readableDatabase.rawQuery("SELECT uri FROM hidden", null).use { c ->
            while (c.moveToNext()) out.add(c.getString(0))
        }
        return out
    }

    fun replaceHidden(hidden: Set<String>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("hidden", null, null)
            val stmt = db.compileStatement("INSERT OR REPLACE INTO hidden(uri) VALUES(?)")
            for (u in hidden) {
                stmt.clearBindings()
                stmt.bindString(1, u)
                stmt.executeInsert()
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun getFolders(): List<String> {
        val out = mutableListOf<String>()
        readableDatabase.rawQuery("SELECT uri FROM folders ORDER BY pos ASC", null).use { c ->
            while (c.moveToNext()) out.add(c.getString(0))
        }
        return out
    }

    fun replaceFolders(folders: List<String>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("folders", null, null)
            val stmt = db.compileStatement("INSERT OR REPLACE INTO folders(uri, pos) VALUES(?,?)")
            folders.forEachIndexed { idx, f ->
                stmt.clearBindings()
                stmt.bindString(1, f)
                stmt.bindLong(2, idx.toLong())
                stmt.executeInsert()
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun saveLastQueue(uris: List<String>, index: Int, title: String?, artist: String?) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("last_queue", null, null)
            val stmt = db.compileStatement("INSERT INTO last_queue(pos, uri) VALUES(?,?)")
            uris.forEachIndexed { idx, u ->
                stmt.clearBindings()
                stmt.bindLong(1, idx.toLong())
                stmt.bindString(2, u)
                stmt.executeInsert()
            }
            putMetaTx(db, "last_queue_idx", index.toString())
            if (title != null) putMetaTx(db, "last_title", title)
            if (artist != null) putMetaTx(db, "last_artist", artist)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun saveLastIndex(index: Int, title: String?, artist: String?) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            putMetaTx(db, "last_queue_idx", index.toString())
            if (title != null) putMetaTx(db, "last_title", title)
            if (artist != null) putMetaTx(db, "last_artist", artist)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun getLastQueueUris(): Pair<List<String>, Int> {
        val uris = mutableListOf<String>()
        readableDatabase.rawQuery("SELECT uri FROM last_queue ORDER BY pos ASC", null).use { c ->
            while (c.moveToNext()) uris.add(c.getString(0))
        }
        val idx = getMeta("last_queue_idx")?.toIntOrNull() ?: 0
        return uris to idx
    }

    fun getMeta(key: String): String? {
        readableDatabase.rawQuery("SELECT v FROM meta WHERE k = ?", arrayOf(key)).use { c ->
            return if (c.moveToFirst()) c.getString(0) else null
        }
    }

    fun setMeta(key: String, value: String) {
        val cv = ContentValues().apply {
            put("k", key)
            put("v", value)
        }
        writableDatabase.insertWithOnConflict("meta", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun putMetaTx(db: SQLiteDatabase, key: String, value: String) {
        val cv = ContentValues().apply {
            put("k", key)
            put("v", value)
        }
        db.insertWithOnConflict("meta", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    // ----- Full JSON Backup / Restore -----
    fun exportBackupJson(): String {
        val root = JSONObject()
        root.put("version", 2)
        root.put("totalListenMs", getTotalListenMs())

        val pls = JSONArray()
        getPlaylists().forEach { pl ->
            val u = JSONArray()
            pl.uris.forEach { u.put(it) }
            pls.put(JSONObject().put("id", pl.id).put("name", pl.name).put("uris", u))
        }
        root.put("playlists", pls)

        val favs = JSONArray()
        getAllSongs().filter { it.fav }.forEach { favs.put(it.uri) }
        root.put("favorites", favs)

        val playsObj = JSONObject()
        getPlays().forEach { (k, v) -> playsObj.put(k, v) }
        root.put("plays", playsObj)

        val bl = JSONArray()
        getBlacklist().forEach { bl.put(it) }
        root.put("blacklist", bl)

        val tagsObj = JSONObject()
        getTagOverrides().forEach { (k, v) ->
            tagsObj.put(k, JSONObject().put("title", v.title).put("artist", v.artist).put("album", v.album))
        }
        root.put("tagOverrides", tagsObj)
        return root.toString(2)
    }

    fun importBackupJson(raw: String): Boolean {
        return try {
            val root = JSONObject(raw)
            if (root.has("totalListenMs")) {
                setMeta("total_listen_ms", root.optLong("totalListenMs", 0L).toString())
            }
            root.optJSONArray("playlists")?.let { arr ->
                val list = List(arr.length()) { i ->
                    val o = arr.getJSONObject(i)
                    val u = o.optJSONArray("uris") ?: JSONArray()
                    Playlist(o.getString("id"), o.optString("name", "Playlist"), List(u.length()) { j -> u.getString(j) })
                }
                replacePlaylists(list)
            }
            root.optJSONObject("plays")?.let { o ->
                val m = HashMap<String, Int>()
                o.keys().forEach { k -> m[k] = o.getInt(k) }
                replacePlays(m)
            }
            root.optJSONArray("blacklist")?.let { arr ->
                replaceBlacklist(List(arr.length()) { arr.getString(it) }.toSet())
            }
            root.optJSONObject("tagOverrides")?.let { o ->
                o.keys().forEach { k ->
                    val t = o.getJSONObject(k)
                    saveTagOverride(k, t.optString("title", ""), t.optString("artist", ""), t.optString("album", ""))
                }
            }
            root.optJSONArray("favorites")?.let { arr ->
                val favSet = List(arr.length()) { arr.getString(it) }.toSet()
                val updated = getAllSongs().map { s ->
                    val ov = getTagOverrides()[s.uri]
                    s.copy(
                        fav = s.fav || s.uri in favSet,
                        title = ov?.title?.ifBlank { s.title } ?: s.title,
                        artist = ov?.artist?.ifBlank { s.artist } ?: s.artist,
                        album = ov?.album ?: s.album,
                    )
                }
                replaceSongs(updated)
            }
            true
        } catch (_: Throwable) {
            false
        }
    }

    companion object {
        @Volatile private var instance: MoonDb? = null

        fun get(ctx: Context): MoonDb = instance ?: synchronized(this) {
            instance ?: MoonDb(ctx.applicationContext).also {
                it.migrateFromPrefsIfNeeded(ctx.applicationContext)
                instance = it
            }
        }
    }
}
