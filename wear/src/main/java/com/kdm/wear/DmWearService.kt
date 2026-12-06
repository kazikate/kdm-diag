package com.kdm.wear

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.app.Notification
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.WearableListenerService
import org.json.JSONArray

// Uygulama kapalıyken de çalışır: telefondan /state verisi gelince yeni mesaj için
// saatte yerel bildirim açar. Resmi Instagram bildirimine bağımlı olmaz.
class DmWearService : WearableListenerService() {

    companion object {
        private const val CHANNEL = "kdm_dm"
        private const val PREFS = "kdm_wear"
        private const val KEY_LAST = "last_notified_ts"
        private const val FRESH_MS = 90_000L
    }

    override fun onDataChanged(events: DataEventBuffer) {
        for (e in events) {
            if (e.type != DataEvent.TYPE_CHANGED) continue
            if (e.dataItem.uri.path != "/state") continue
            try {
                val json = DataMapItem.fromDataItem(e.dataItem).dataMap.getString("json")
                    ?: continue
                handleState(json)
            } catch (ex: Exception) {
                // sessizce geç
            }
        }
    }

    private fun handleState(json: String) {
        val prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val lastNotified = prefs.getLong(KEY_LAST, 0L)
        val now = System.currentTimeMillis()
        var newest = lastNotified

        val arr = JSONArray(json)
        for (i in 0 until arr.length()) {
            val chat = arr.getJSONObject(i)
            val thread = chat.getString("t")
            val name = chat.getString("n")
            val ms = chat.getJSONArray("msgs")

            // Bu sohbette bildirimi henüz gösterilmemiş, bana ait olmayan mesajlar
            val fresh = ArrayList<String>()
            var chatNewest = 0L
            for (j in 0 until ms.length()) {
                val m = ms.getJSONObject(j)
                if (m.getBoolean("m")) continue
                val ts = m.getLong("ts")
                val isNew = if (lastNotified == 0L) now - ts < FRESH_MS else ts > lastNotified
                if (isNew) {
                    fresh.add(m.getString("b"))
                    if (ts > chatNewest) chatNewest = ts
                }
            }
            if (fresh.isEmpty()) continue
            if (chatNewest > newest) newest = chatNewest
            notifyChat(thread, name, fresh.joinToString("\n"))
        }
        if (newest > lastNotified) prefs.edit().putLong(KEY_LAST, newest).apply()
    }

    private fun notifyChat(thread: String, name: String, body: String) {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Mesajlar", NotificationManager.IMPORTANCE_HIGH)
            )
        }
        val open = PendingIntent.getActivity(
            this,
            thread.hashCode(),
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentTitle(name)
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_MESSAGE)
            .build()
        nm.notify(thread.hashCode(), n)
    }
}
