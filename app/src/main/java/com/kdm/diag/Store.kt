package com.kdm.diag

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Handler
import android.os.Looper

data class Chat(val thread: String, val name: String, val last: String, val ts: Long)
data class Msg(val sender: String, val body: String, val ts: Long, val mine: Boolean)

class Store private constructor(private val app: Context) :
    SQLiteOpenHelper(app, "kdm.db", null, 1) {

    companion object {
        private const val KEEP_MS = 2L * 24 * 60 * 60 * 1000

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
                "UNIQUE(thread, sender, body, ts))"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    @Synchronized
    fun add(thread: String, chat: String, sender: String, body: String, ts: Long, mine: Boolean) {
        val cv = ContentValues().apply {
            put("thread", thread)
            put("chat", chat)
            put("sender", sender)
            put("body", body)
            put("ts", ts)
            put("mine", if (mine) 1 else 0)
        }
        writableDatabase.insertWithOnConflict("msg", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
        schedulePush()
    }

    @Synchronized
    fun purge() {
        val limit = System.currentTimeMillis() - KEEP_MS
        writableDatabase.delete("msg", "ts < ?", arrayOf(limit.toString()))
    }

    @Synchronized
    fun clear() {
        writableDatabase.delete("msg", null, null)
        schedulePush()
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
            "SELECT sender, body, ts, mine FROM msg WHERE thread = ? ORDER BY ts ASC",
            arrayOf(thread)
        ).use { c ->
            while (c.moveToNext()) {
                out.add(Msg(c.getString(0), c.getString(1), c.getLong(2), c.getInt(3) == 1))
            }
        }
        return out
    }
    }
