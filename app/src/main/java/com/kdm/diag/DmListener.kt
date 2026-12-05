package com.kdm.diag

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DmListener : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName != "com.instagram.android") return
        val sb = StringBuilder()
        try {
            val n = sbn.notification
            val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
            sb.append("[$time] id=${sbn.id} tag=${sbn.tag}\n")
            sb.append("Grup özeti: ${(n.flags and Notification.FLAG_GROUP_SUMMARY) != 0}\n")
            sb.append("Başlık: ${n.extras.getCharSequence(Notification.EXTRA_TITLE)}\n")
            sb.append("Metin: ${n.extras.getCharSequence(Notification.EXTRA_TEXT)}\n")

            var found = false

            val acts = n.actions
            sb.append("Normal eylem sayısı: ${acts?.size ?: 0}\n")
            acts?.forEach { a ->
                val c = a.remoteInputs?.size ?: 0
                if (c > 0) found = true
                sb.append("  - ${a.title} | yanıt kutusu: $c\n")
            }

            val wear = NotificationCompat.WearableExtender(n).actions
            sb.append("Saat eylem sayısı: ${wear.size}\n")
            wear.forEach { a ->
                val c = a.remoteInputs?.size ?: 0
                if (c > 0) found = true
                sb.append("  - ${a.title} | yanıt kutusu: $c\n")
            }

            try {
                sb.append("Extras anahtarları:\n")
                n.extras.keySet().forEach { k -> sb.append("    $k\n") }
            } catch (e: Exception) {
                sb.append("  (anahtarlar okunamadı)\n")
            }

            sb.append(
                if (found) "SONUÇ: YANIT EYLEMİ VAR\n"
                else "SONUÇ: yanıt eylemi YOK\n"
            )
        } catch (e: Exception) {
            sb.append("HATA: ${e.message}\n")
        }
        sb.append("--------\n")

        val prefs = getSharedPreferences("diag", MODE_PRIVATE)
        val old = prefs.getString("log", "") ?: ""
        prefs.edit().putString("log", (sb.toString() + old).take(8000)).apply()
    }
}
