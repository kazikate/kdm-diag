package com.kdm.diag

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Handler
import android.os.Looper

data class Chat(val thread: String, val name: String, val last: String, val ts: Long)
data class Msg(
    val sender: String,
    val body: String,
    val ts: Long,
    val mine: Boolean,
    val liked: Boolean = false
)

class Store private constructor(private val app: Context) :
    SQLiteOpenHelper(app, "kdm.db", null, 2) {

    companion object {
        private const val KEEP_MS = 2L * 24 * 60 * 60 * 1000
        private const val AVATAR_REFRESH_MS = 6L * 60 * 60 * 1000

        @Volatile
        private var inst: Store? = null

        fun get(ctx: Context): Store =
            inst ?: synchronized(this) {
                inst ?: Store(ctx.applicationContext).also { inst = it }
            }
    }

    private val handler = Handler(Looper.getMainLooper())
    private val pushTask = Runnable { WatchSync.push(app) }

    private fun schedulePush() {
        handler.removeCallbacks(pushTask)
        handler.postDelayed(pushTask, 400)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE msg (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "thread TEXT NOT NULL, " +
                "chat TEXT NOT NULL, " +
                "sender TEXT NOT NULL, " +
                "body TEXT NOT NULL, " +
                "ts INTEGER NOT NULL, " +
                "mine INTEGER NOT NULL, " +
                "liked INTEGER NOT NULL DEFAULT 0)"
        )
        db.execSQL("CREATE INDEX msg_thread ON msg(thread, ts)")
        db.execSQL(
            "CREATE TABLE avatar (" +
                "thread TEXT PRIMARY KEY, " +
                "img BLOB NOT NULL, " +
                "ts INTEGER NOT NULL)"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS msg")
        db.execSQL("DROP TABLE IF EXISTS avatar")
        onCreate(db)
    }

    @Synchronized
    fun add(thread: String, chat: String, sender: String, body: String, ts: Long, mine: Boolean) {
        val db = writableDatabase
        // Aynı sohbette aynı metin 5 sn içinde varsa tekrar sayılır (gönderen adı yok sayılır)
        db.rawQuery(
            "SELECT 1 FROM msg WHERE thread = ? AND body = ? AND mine = ? " +
                "AND ts BETWEEN ? AND ? LIMIT 1",
            arrayOf(
                thread, body, if (mine) "1" else "0",
                (ts - 5000).toString(), (ts + 5000).toString()
            )
        ).use { c -> if (c.moveToFirst()) return }

        val cv = ContentValues().apply {
            put("thread", thread)
            put("chat", chat)
            put("sender", sender)
            put("body", body)
            put("ts", ts)
            put("mine", if (mine) 1 else 0)
        }
        db.insert("msg", null, cv)
        schedulePush()
    }

    @Synchronized
    fun markLastReceivedLiked(thread: String) {
        writableDatabase.execSQL(
            "UPDATE msg SET liked = 1 WHERE id = (" +
                "SELECT id FROM msg WHERE thread = ? AND mine = 0 ORDER BY ts DESC LIMIT 1)",
            arrayOf(thread)
        )
        schedulePush()
    }

    @Synchronized
    fun purge() {
        val db = writableDatabase
        val limit = System.currentTimeMillis() - KEEP_MS
        db.delete("msg", "ts < ?", arrayOf(limit.toString()))
        db.execSQL("DELETE FROM avatar WHERE thread NOT IN (SELECT DISTINCT thread FROM msg)")
    }

    @Synchronized
    fun clear() {
        val db = writableDatabase
        db.delete("msg", null, null)
        db.delete("avatar", null, null)
        schedulePush()
    }

    @Synchronized
    fun avatarStale(thread: String): Boolean {
        readableDatabase.rawQuery(
            "SELECT ts FROM avatar WHERE thread = ?", arrayOf(thread)
        ).use { c ->
            if (!c.moveToFirst()) return true
            return System.currentTimeMillis() - c.getLong(0) > AVATAR_REFRESH_MS
        }
    }

    @Synchronized
    fun setAvatar(thread: String, img: ByteArray) {
        val cv = ContentValues().apply {
            put("thread", thread)
            put("img", img)
            put("ts", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict(
            "avatar", null, cv, SQLiteDatabase.CONFLICT_REPLACE
        )
        schedulePush()
    }

    @Synchronized
    fun avatar(thread: String): ByteArray? {
        readableDatabase.rawQuery(
            "SELECT img FROM avatar WHERE thread = ?", arrayOf(thread)
        ).use { c ->
            return if (c.moveToFirst()) c.getBlob(0) else null
        }
    }

    @Synchronized
    fun chats(): List<Chat> {
        val out = ArrayList<Chat>()
        readableDatabase.rawQuery(
            "SELECT thread, chat, body, MAX(ts) FROM msg GROUP BY thread ORDER BY MAX(ts) DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                out.add(Chat(c.getString(0), c.getString(1), c.getString(2), c.getLong(3)))
            }
        }
        return out
    }

    @Synchronized
    fun messages(thread: String): List<Msg> {
        val out = ArrayList<Msg>()
        readableDatabase.rawQuery(
            "SELECT sender, body, ts, mine, liked FROM msg WHERE thread = ? ORDER BY ts ASC",
            arrayOf(thread)
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    Msg(
                        c.getString(0), c.getString(1), c.getLong(2),
                        c.getInt(3) == 1, c.getInt(4) == 1
                    )
                )
            }
        }
        return out
    }
    }
