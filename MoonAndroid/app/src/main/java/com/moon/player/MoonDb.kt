package com.moon.player

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject

/** Native SQLite catalog replacing SharedPreferences JSON for fast 5,000+ track libraries. */
class MoonDb private constructor(ctx: Context) : SQLiteOpenHelper(ctx, "moon_library.db", null, 1) {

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
        db.execSQL(
            """
            CREATE TABLE playlists (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                sort_order INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE playlist_items (
                playlist_id TEXT NOT NULL,
                uri TEXT NOT NULL,
                pos INTEGER NOT NULL,
                PRIMARY KEY (playlist_id, pos)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE TABLE plays (uri TEXT PRIMARY KEY, count INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE TABLE hidden (uri TEXT PRIMARY KEY)")
        db.execSQL("CREATE TABLE folders (uri TEXT PRIMARY KEY, pos INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE TABLE last_queue (pos INTEGER PRIMARY KEY, uri TEXT NOT NULL)")
        db.execSQL("CREATE TABLE meta (k TEXT PRIMARY KEY, v TEXT)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // v1 initial schema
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
