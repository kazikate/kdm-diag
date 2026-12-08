package com.kdm.diag

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import org.json.JSONObject
import java.io.File

// Piko'nun direct.db kopyasından SADECE senin gönderdiğin son 2 günün mesajlarını okur
// ve K-Direct deposuna ekler. Sadece zaten listede olan sohbetler için çalışır.
object DirectImporter {
    private const val KEEP_MS = 2L * 24 * 60 * 60 * 1000

    private fun bodyFor(type: String, text: String?): String? = when (type) {
        "text" -> text?.takeIf { it.isNotBlank() }
        "voice_media" -> "🎤 Sesli mesaj"
        "media", "raven_media", "animated_media" -> "📷 Medya"
        "xma_clip", "xma_reel_share", "xma_reel_mention" -> "🎬 Klip"
        "xma_media_share", "generic_xma", "xma_story_share" -> "↪ Paylaşım"
        "xma_link" -> "🔗 Bağlantı"
        "video_call_event" -> "📞 Arama"
        "action_log", "placeholder" -> null
        else -> "[$type]"
    }

    @Synchronized
    fun importMine(ctx: Context, sub: String) {
        if (sub != "a" && sub != "b") return
        val f = File(File(ctx.cacheDir, "direct_copy"), "$sub/direct.db")
        if (!f.exists()) return
        val prefs = ctx.getSharedPreferences(DmListener.PREFS, Context.MODE_PRIVATE)
        val myId = prefs.getString("my_id", "23423613750") ?: "23423613750"
        val store = Store.get(ctx)
        val names = HashMap<String, String>()
        for (c in store.chats()) names[c.thread] = c.name
        val cutoffUs = (System.currentTimeMillis() - KEEP_MS) * 1000
        var checked = 0
        try {
            val db = SQLiteDatabase.openDatabase(f.path, null, SQLiteDatabase.OPEN_READWRITE)
            try {
                db.rawQuery(
                    "SELECT thread_id, timestamp, message_type, text, CAST(message AS TEXT) " +
                        "FROM messages WHERE CAST(user_id AS TEXT) = ? " +
                        "AND timestamp >= $cutoffUs ORDER BY timestamp",
                    arrayOf(myId)
                ).use { c ->
                    while (c.moveToNext()) {
                        val thread = c.getString(0)?.filter { it.isDigit() } ?: continue
                        val name = names[thread] ?: continue
                        val ts = c.getLong(1) / 1000
                        val type = c.getString(2) ?: ""
                        val raw = c.getString(4) ?: continue
                        val js = try {
                            JSONObject(raw)
                        } catch (e: Exception) {
                            continue
                        }
                        val sender = js.opt("user_id")?.toString() ?: ""
                        val byMe = js.optBoolean("is_sent_by_viewer", false) || sender == myId
                        if (!byMe) continue
                        val body = bodyFor(type, c.getString(3)) ?: continue
                        store.add(thread, name, "Ben", body, ts, true)
                        checked++
                    }
                }
            } finally {
                db.close()
            }
            store.purge()
            DmListener.onChange?.invoke()
            DmListener.dlog("DIRECT güncellendi, benim mesaj satırı: $checked")
        } catch (e: Exception) {
            DmListener.dlog("IMPORT hata: ${e.message}")
        }
    }
}
